package us.hebi.mobile.pictures;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * The system's camera app for one picture, which is stored as a JPEG in a directory of the app;
 * for a live preview or a recording use MobileCamera. On Android the module brings a content
 * provider that the camera app writes its picture through, its authority is the application id
 * plus ".mobile.pictures". On iOS the app's Info.plist needs an NSCameraUsageDescription.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobilePictures {

    static {
        System.loadLibrary("mobile_pictures");
    }

    /**
     * @return whether the phone has a camera that takePicture can show the system's screen for.
     * False in the iOS simulator, and on iOS while the app's Info.plist has no NSCameraUsageDescription
     */
    public static boolean isAvailable() {
        return canTakePictureNative();
    }

    /**
     * Shows the system's camera screen over the app, from any thread, and stores the picture the
     * user takes as picture-&lt;epoch millis&gt;.jpg in the directory, next to what is there.
     * On Android an app whose manifest has the camera permission, as with mobile-camera, gets no
     * screen until that is granted, so it asks with MobileCamera.requestCameraPermission() first.
     *
     * @param directory an existing directory of the app
     * @return the picture, completed on the host's main thread. Null when the user took none,
     * and completed already when no camera could be shown, as while another camera is up
     */
    public static CompletableFuture<Path> takePicture(Path directory) {
        Objects.requireNonNull(directory, "directory");
        long millis = System.currentTimeMillis();
        Path picture = directory.toAbsolutePath().resolve("picture-" + millis + ".jpg");
        while (Files.exists(picture)) {
            picture = picture.resolveSibling("picture-" + ++millis + ".jpg");
        }
        CompletableFuture<Path> result = new CompletableFuture<>();
        long request;
        synchronized (requests) {
            request = ++lastRequest;
            requests.put(request, result);
        }
        if (!takePictureNative(picture.toString(), request)) {
            onPicture(request, null);
        }
        return result;
    }

    // Upcall on the host's main thread, once per takePictureNative that returned true. A null path is no picture
    private static void onPicture(long request, String path) {
        CompletableFuture<Path> result;
        synchronized (requests) {
            result = requests.remove(request);
        }
        if (result != null) {
            result.complete(path == null ? null : Path.of(path));
        }
    }

    // see src/main/native/android/mobile_pictures.c and ios/mobile_pictures.m
    private static native boolean canTakePictureNative();

    // false when no camera is shown, onPicture is not called then
    private static native boolean takePictureNative(String path, long request);

    private MobilePictures() {
    }

    private static final Map<Long, CompletableFuture<Path>> requests = new HashMap<>();
    private static long lastRequest; // guarded by requests

}
