package us.hebi.mobile.pictures;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The system's camera app for one picture, which is stored as a JPEG in a directory of the app;
 * for a live preview or a recording use MobileCamera. On Android the module brings a content
 * provider that the camera app writes its picture through, its authority is the application id
 * plus ".mobile.pictures". On iOS the app's Info.plist needs an NSCameraUsageDescription.
 * <p>
 * Each method names the thread it calls back on, MobilePlatform's class doc has how to move a
 * future to another. In the background Android has no activity to show the camera over,
 * takePicture then completes with null at once.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobilePictures {

    /**
     * @return whether the phone has a camera that takePicture can show the system's screen for.
     * False in the iOS simulator, and on iOS while the app's Info.plist has no NSCameraUsageDescription
     */
    public static boolean isAvailable() {
        return isAvailableNative() != 0;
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
        long request = lastRequest.incrementAndGet();
        requests.put(request, result);
        int shown;
        try (CTypeConversion.CCharPointerHolder pathChars = CTypeConversion.toCString(picture.toString())) {
            shown = takePictureNative(pathChars.get(), request);
        }
        if (shown == 0) {
            pictureDone(request, null);
        }
        return result;
    }

    // Upcall on the host's main thread, once per takePictureNative that returned 1. A null path is no picture
    @CEntryPoint(name = "mobile_pictures_on_picture")
    static void onPicture(IsolateThread thread, long request, CCharPointer path) {
        pictureDone(request, path.isNull() ? null : Path.of(CTypeConversion.toJavaString(path)));
    }

    private static void pictureDone(long request, Path picture) {
        CompletableFuture<Path> result = requests.remove(request);
        if (result != null) {
            result.complete(picture);
        }
    }

    // see src/main/native/android/mobile_pictures.c and ios/mobile_pictures.m
    @CFunction("mobile_pictures_is_available")
    private static native int isAvailableNative();

    // 0 when no camera is shown, onPicture is not called then
    @CFunction("mobile_pictures_take_picture")
    private static native int takePictureNative(CCharPointer path, long request);

    private MobilePictures() {
    }

    private static final Map<Long, CompletableFuture<Path>> requests = new ConcurrentHashMap<>();
    private static final AtomicLong lastRequest = new AtomicLong();

}
