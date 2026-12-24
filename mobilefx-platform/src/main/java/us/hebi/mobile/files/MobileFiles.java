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
 * Opens the share sheet, the document picker, and the photo picker of the system. The share sheet shares files of the
 * app or a text, and the pickers copy the selected files into a directory of the app. None of them needs a permission.
 * <p>
 * On Android the module adds a content provider, and the receivers of a share read the files through this provider. The
 * authority of the provider is the application id plus ".mobile.files".
 * <p>
 * Each method says which thread it calls back on. The Javadoc of MobilePlatform explains how to move a future to
 * another thread. In the background Android has no activity that could show a sheet or a picker. A share then does
 * nothing, and a pick immediately completes with an empty list.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileFiles {

    /**
     * @return whether files can be shared and picked. False on the desktop, and on Android if the manifest of the app
     * does not have the content provider of this module. The manifest of the generated library adds the provider
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Shows the share sheet of the system on top of the app. The method returns immediately and does not report whether
     * the user sent the files. Can be called from any thread. On Android nothing is shown if the app has no activity in
     * front.
     *
     * @param files   existing files. On Android the receivers can only read files in the data directory of the app,
     *                which contains the support, documents, cache, and temp directories of MobilePlatform
     * @param subject for receivers that have a subject, such as mail. May be empty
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
     * Shows the share sheet of the system for a text, such as a link. Works like {@link #shareFiles}, but does not need
     * the content provider on Android.
     *
     * @param subject for receivers that have a subject, such as mail. May be empty
     */
    public static void shareText(String text, String subject) {
        Objects.requireNonNull(text, "text");
        try (CTypeConversion.CCharPointerHolder textChars = MobileNatives.toCString(text);
             CTypeConversion.CCharPointerHolder subjectChars = MobileNatives.toCString(subject == null ? "" : subject)) {
            shareText0(textChars.get(), subjectChars.get());
        }
    }

    /**
     * Shows the document picker of the system on top of the app and copies the selected documents into the directory.
     * Can be called from any thread.
     * <p>
     * The copies keep the names of the documents and replace existing files with the same name. If two documents in one
     * pick have the same name, the second one is stored as name-1.txt.
     *
     * @param directory  an existing directory of the app
     * @param extensions accepted extensions without the dot, such as "hrdf". The case does not matter.
     *                   Documents with another extension are not copied, and the picker on iOS grays out files that the
     *                   system knows to have another type. An empty list accepts any file
     * @return the copies without the documents that could not be copied. The list is empty if the user canceled or if
     *         no picker could be shown. Completes on the platform thread, see MobilePlatform and never fails. Already
     *         completed on the desktop and on Android without an activity in front. If another picker is open on iOS,
     *         the empty list arrives later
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
     * Shows the photo picker of the system on top of the app and copies the selected photos into the directory like
     * {@link #pickFiles}. Can be called from any thread. Needs no permission for the photo library.
     * <p>
     * The copies keep the names of the photos in the library if the system reports them. iOS converts HEIC photos to
     * JPEG, since JavaFX cannot read HEIC.
     * <p>
     * Android 13 and later have a photo picker, and Android 11 and 12 get one with a system update. Android phones
     * without one show the document picker for images, where users can select more than maxCount photos if maxCount is
     * above 1. Only the first maxCount are copied.
     *
     * @param directory an existing directory of the app
     * @param maxCount  how many photos the user may pick, at least 1. The photo picker on Android also has an upper
     *                  limit, see MediaStore.getPickImagesMaxLimit
     * @return the copies, completed like in {@link #pickFiles}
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
            completePick(request);
        }
        return pick.result;
    }

    private static final class Pick {
        final List<Path> copies = new ArrayList<>(); // main thread
        final CompletableFuture<List<Path>> result = new CompletableFuture<>();
    }

    // Upcall on the main thread of the host, once per copy and before onPickDone
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPicked(IsolateThread thread, long request, CCharPointer path) {
        Pick pick = picks.get(request);
        if (pick != null) {
            pick.copies.add(Path.of(CTypeConversion.toJavaString(path)));
        }
    }

    // Upcall on the main thread of the host, once per pick0 or pickPhotos0 that returned 1
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPickDone(IsolateThread thread, long request) {
        completePick(request);
    }

    private static void completePick(long request) {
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
        MobileNatives.requireLinked();
        return 0;
    }

    // 0 when no picker is shown. In that case onPickDone is not called
    private static int pick0(CCharPointer directory, CCharPointerPointer extensions, int count, long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    // 0 when no picker is shown. In that case onPickDone is not called
    private static int pickPhotos0(CCharPointer directory, int maxCount, long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void share0(CCharPointerPointer paths, int count, CCharPointer subject) {
        MobileNatives.requireLinked();
    }

    private static void shareText0(CCharPointer text, CCharPointer subject) {
        MobileNatives.requireLinked();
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
