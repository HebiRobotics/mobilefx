package us.hebi.graalvm.mobile.files;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * The system's share sheet for files of the app or a text, and its document picker, which copies
 * what the user picks into a directory of the app. Neither needs a permission. On Android the
 * module brings a content provider that the receivers of a share read the files through, its
 * authority is the application id plus ".mobile.files".
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileFiles {

    static {
        System.loadLibrary("mobile_files");
    }

    /**
     * @return whether files can be shared and picked. False on Android when the app's manifest
     * lacks the module's provider, which the generated library's manifest brings
     */
    public static boolean isAvailable() {
        return isAvailableNative();
    }

    /**
     * Shows the system's share sheet over the app, from any thread. Returns at once and does not
     * tell whether the user sent the files anywhere.
     *
     * @param files   existing files. On Android only ones in the app's data directory, which the
     *                files, documents, cache and tmp directories of MobilePlatform are in, others
     *                reach no receiver. Nothing is shown there while the app has no activity in front
     * @param subject for receivers that have one, mail for example, may be empty
     */
    public static void share(List<Path> files, String subject) {
        if (files.isEmpty()) {
            return;
        }
        String[] paths = new String[files.size()];
        for (int i = 0; i < paths.length; i++) {
            paths[i] = files.get(i).toAbsolutePath().toString();
        }
        shareNative(paths, subject == null ? "" : subject);
    }

    /**
     * Shows the system's share sheet for a text, a link for example, as share does for files. Needs
     * no provider on Android.
     *
     * @param subject for receivers that have one, mail for example, may be empty
     */
    public static void share(String text, String subject) {
        Objects.requireNonNull(text, "text");
        shareTextNative(text, subject == null ? "" : subject);
    }

    /**
     * Shows the system's document picker over the app, from any thread, and copies the documents
     * the user picks into the directory under their own names. A file of that name is replaced,
     * two documents of one name in one pick both stay, the second as name-1.txt.
     *
     * @param directory  an existing directory of the app
     * @param extensions without the dot and in any case, "hrdf" for example. Documents with
     *                   another one are not copied, and iOS does not let the user pick them.
     *                   Empty takes every document
     * @return the copies, completed on the host's main thread. Empty when the user picked
     * nothing, and completed already when no picker could be shown, as while another one is up
     * on iOS
     */
    public static CompletableFuture<List<Path>> pick(Path directory, List<String> extensions) {
        Objects.requireNonNull(directory, "directory");
        String[] wanted = new String[extensions.size()];
        for (int i = 0; i < wanted.length; i++) {
            wanted[i] = extensions.get(i).toLowerCase(Locale.ROOT);
        }
        Pick pick = new Pick();
        long request;
        synchronized (picks) {
            request = ++lastPick;
            picks.put(request, pick);
        }
        if (!pickNative(directory.toAbsolutePath().toString(), wanted, request)) {
            onPickDone(request);
        }
        return pick.result;
    }

    private static final class Pick {
        final List<Path> copies = new ArrayList<>(); // main thread
        final CompletableFuture<List<Path>> result = new CompletableFuture<>();
    }

    // Upcall on the host's main thread, once per copy and before onPickDone
    private static void onPicked(long request, String path) {
        Pick pick;
        synchronized (picks) {
            pick = picks.get(request);
        }
        if (pick != null) {
            pick.copies.add(Path.of(path));
        }
    }

    // Upcall on the host's main thread, once per pickNative that returned true
    private static void onPickDone(long request) {
        Pick pick;
        synchronized (picks) {
            pick = picks.remove(request);
        }
        if (pick != null) {
            pick.result.complete(List.copyOf(pick.copies));
        }
    }

    // see src/main/native/android/mobile_files.c and ios/mobile_files.m
    private static native boolean isAvailableNative();

    private static native void shareNative(String[] paths, String subject);

    private static native void shareTextNative(String text, String subject);

    // false when no picker is shown, onPickDone is not called then
    private static native boolean pickNative(String directory, String[] extensions, long request);

    private MobileFiles() {
    }

    private static final Map<Long, Pick> picks = new HashMap<>();
    private static long lastPick; // guarded by picks

}
