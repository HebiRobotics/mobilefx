package us.hebi.mobile.files;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CCharPointerPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongToIntFunction;

/**
 * The system's share sheet for files of the app or a text, and its document and photo pickers,
 * which copy what the user picks into a directory of the app. None needs a permission. On
 * Android the module brings a content provider that the receivers of a share read the files
 * through, its authority is the application id plus ".mobile.files".
 * <p>
 * Each method names the thread it calls back on, MobilePlatform's class doc has how to move a
 * future to another. In the background Android has no activity to show anything over, a share then
 * does nothing and a pick completes empty at once.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileFiles {

    /**
     * @return whether files can be shared and picked. False on Android when the app's manifest
     * lacks the module's provider, which the generated library's manifest brings, and on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Shows the system's share sheet over the app, from any thread. Returns at once and does not
     * tell whether the user sent the files anywhere.
     *
     * @param files   existing files. On Android only ones in the app's data directory, which the
     *                support, documents, cache and temp directories of MobilePlatform are in, others
     *                reach no receiver. Nothing is shown there while the app has no activity in front
     * @param subject for receivers that have one, mail for example, may be empty
     */
    public static void shareFiles(List<Path> files, String subject) {
        if (files.isEmpty()) {
            return;
        }
        String[] paths = new String[files.size()];
        for (int i = 0; i < paths.length; i++) {
            paths[i] = files.get(i).toAbsolutePath().toString();
        }
        try (CTypeConversion.CCharPointerPointerHolder pathChars = MobileNatives.toCStrings(paths);
             CTypeConversion.CCharPointerHolder subjectChars = MobileNatives.toCString(subject == null ? "" : subject)) {
            share0(pathChars.get(), paths.length, subjectChars.get());
        }
    }

    /**
     * Shows the system's share sheet for a text, a link for example, as shareFiles does for files.
     * Needs no provider on Android.
     *
     * @param subject for receivers that have one, mail for example, may be empty
     */
    public static void shareText(String text, String subject) {
        Objects.requireNonNull(text, "text");
        try (CTypeConversion.CCharPointerHolder textChars = MobileNatives.toCString(text);
             CTypeConversion.CCharPointerHolder subjectChars = MobileNatives.toCString(subject == null ? "" : subject)) {
            shareText0(textChars.get(), subjectChars.get());
        }
    }

    /**
     * Shows the system's document picker over the app, from any thread, and copies the documents
     * the user picks into the directory under their own names. A file of that name is replaced,
     * two documents of one name in one pick both stay, the second as name-1.txt.
     *
     * @param directory  an existing directory of the app
     * @param extensions without the dot and in any case, "hrdf" for example. Documents with
     *                   another one are not copied, and iOS does not let the user pick them.
     *                   An empty list takes any file
     * @return the copies, completed on the host's main thread and never exceptionally. A document
     * that could not be copied is left out. Empty on a cancel and when no picker could be shown,
     * completed already on Android without an activity in front and on the desktop, later on iOS
     * while another picker is up
     */
    public static CompletableFuture<List<Path>> pickFiles(Path directory, List<String> extensions) {
        Objects.requireNonNull(directory, "directory");
        Objects.requireNonNull(extensions, "extensions");
        String[] wanted = new String[extensions.size()];
        for (int i = 0; i < wanted.length; i++) {
            wanted[i] = extensions.get(i).toLowerCase(Locale.ROOT);
        }
        return startPick(request -> {
            try (CTypeConversion.CCharPointerHolder directoryChars = MobileNatives.toCString(directory.toAbsolutePath().toString());
                 CTypeConversion.CCharPointerPointerHolder extensionChars = MobileNatives.toCStrings(wanted)) {
                return pick0(directoryChars.get(), extensionChars.get(), wanted.length, request);
            }
        });
    }

    /**
     * Shows the system's photo picker over the app, from any thread, and copies the photos the user
     * picks into the directory as pickFiles does, under the names they have in the library where the
     * system tells them. iOS hands over a HEIC photo as JPEG, since JavaFX cannot read HEIC.
     * Needs no permission to the photo library.
     *
     * @param directory an existing directory of the app
     * @param maxCount  how many photos the user may pick, 1 for a single one. Android's photo picker
     *                  has a lower limit of its own, MediaStore.getPickImagesMaxLimit. Where Android
     *                  has no photo picker, before 13 without the system update that brings it, the
     *                  document picker for images picks instead and only the first maxCount are copied
     * @return the copies, completed as pickFiles' are
     */
    public static CompletableFuture<List<Path>> pickPhotos(Path directory, int maxCount) {
        Objects.requireNonNull(directory, "directory");
        if (maxCount < 1) {
            throw new IllegalArgumentException("maxCount must be at least 1: " + maxCount);
        }
        return startPick(request -> {
            try (CTypeConversion.CCharPointerHolder directoryChars = MobileNatives.toCString(directory.toAbsolutePath().toString())) {
                return pickPhotos0(directoryChars.get(), maxCount, request);
            }
        });
    }

    // Completes the pick at once when show returns 0
    private static CompletableFuture<List<Path>> startPick(LongToIntFunction show) {
        Pick pick = new Pick();
        long request = lastPick.incrementAndGet();
        picks.put(request, pick);
        if (show.applyAsInt(request) == 0) {
            pickDone(request);
        }
        return pick.result;
    }

    private static final class Pick {
        final List<Path> copies = new ArrayList<>(); // main thread
        final CompletableFuture<List<Path>> result = new CompletableFuture<>();
    }

    // Upcall on the host's main thread, once per copy and before onPickDone
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPicked(IsolateThread thread, long request, CCharPointer path) {
        Pick pick = picks.get(request);
        if (pick != null) {
            pick.copies.add(Path.of(CTypeConversion.toJavaString(path)));
        }
    }

    // Upcall on the host's main thread, once per pick0 or pickPhotos0 that returned 1
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPickDone(IsolateThread thread, long request) {
        pickDone(request);
    }

    private static void pickDone(long request) {
        Pick pick = picks.remove(request);
        if (pick != null) {
            pick.result.complete(Collections.unmodifiableList(pick.copies));
        }
    }

    private MobileFiles() {
    }

    private static final Map<Long, Pick> picks = new ConcurrentHashMap<>();
    private static final AtomicLong lastPick = new AtomicLong();

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.missing();
        return 0;
    }

    // 0 when no picker is shown, onPickDone is not called then
    private static int pick0(CCharPointer directory, CCharPointerPointer extensions, int count, long request) {
        MobileNatives.missing();
        return 0;
    }

    // 0 when no picker is shown, onPickDone is not called then
    private static int pickPhotos0(CCharPointer directory, int maxCount, long request) {
        MobileNatives.missing();
        return 0;
    }

    private static void share0(CCharPointerPointer paths, int count, CCharPointer subject) {
        MobileNatives.missing();
    }

    private static void shareText0(CCharPointer text, CCharPointer subject) {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobile_files.c and ios/mobile_files.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileFiles.class)
final class MobileFilesSubstitutions {

    @Substitute
    @CFunction("mobile_files_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_files_share")
    private static native void share0(CCharPointerPointer paths, int count, CCharPointer subject);

    @Substitute
    @CFunction("mobile_files_share_text")
    private static native void shareText0(CCharPointer text, CCharPointer subject);

    @Substitute
    private static int pick0(CCharPointer directory, CCharPointerPointer extensions, int count, long request) {
        return MobileFilesUpcalls.pick(directory, extensions, count, request);
    }

    @Substitute
    private static int pickPhotos0(CCharPointer directory, int maxCount, long request) {
        return MobileFilesUpcalls.pickPhotos(directory, maxCount, request);
    }

}
