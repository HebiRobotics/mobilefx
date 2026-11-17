package us.hebi.mobile.pictures;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.internal.PendingRequests;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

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
     * False in the iOS simulator, on iOS while the app's Info.plist has no NSCameraUsageDescription,
     * and on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether takePicture may show the camera, from any thread. GRANTED on Android while the app's
     * manifest has no camera permission, as the system's camera app needs none then. BLOCKED on iOS
     * once the user denied it, as iOS asks only once. DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        return permission().check();
    }

    /**
     * Asks the user for the camera. The system shows its question only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() answers after the question. Completed
     * already where nobody is asked and on the desktop (DENIED), otherwise on the host's main
     * thread on Android and on a thread of AVFoundation on iOS
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return permission().request();
    }

    /**
     * Shows the system's camera screen over the app, from any thread, and stores the picture the
     * user takes as picture-&lt;epoch millis&gt;.jpg in the directory, next to what is there.
     * Without the permission there is no screen, so the app asks with requestPermission() first.
     *
     * @param directory an existing directory of the app
     * @return the picture, completed on the host's main thread. Null when the user took none,
     * and completed already when no camera could be shown, as while another camera is up or on the desktop
     */
    public static CompletableFuture<Path> takePicture(Path directory) {
        Objects.requireNonNull(directory, "directory");
        long millis = System.currentTimeMillis();
        Path picture = directory.toAbsolutePath().resolve("picture-" + millis + ".jpg");
        while (Files.exists(picture)) {
            picture = picture.resolveSibling("picture-" + ++millis + ".jpg");
        }
        CompletableFuture<Path> result = new CompletableFuture<>();
        long request = requests.add(result);
        int shown;
        try (CTypeConversion.CCharPointerHolder pathChars = MobileNatives.toCString(picture.toString())) {
            shown = takePicture0(pathChars.get(), request);
        }
        if (shown == 0) {
            pictureDone(request, null);
        }
        return result;
    }

    private static void pictureDone(long request, Path picture) {
        CompletableFuture<Path> result = requests.remove(request);
        if (result != null) {
            result.complete(picture);
        }
    }

    // Upcall on the host's main thread, once per takePicture0 that returned 1. A null path is no picture
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_pictures_on_picture")
    static void onPicture(IsolateThread thread, long request, CCharPointer path) {
        pictureDone(request, path.isNull() ? null : Path.of(CTypeConversion.toJavaString(path)));
    }

    // Android's camera app needs the permission only from an app whose manifest has it, read once
    private static MobilePermission permission() {
        if (!MobilePlatform.isAndroid()) {
            return IOS_CAMERA;
        }
        MobilePermission permission = androidCamera;
        if (permission == null) {
            androidCamera = permission = requestsCamera0() != 0 ? MobilePermission.android(CAMERA) : MobilePermission.android();
        }
        return permission;
    }

    private MobilePictures() {
    }

    private static final PendingRequests<Path> requests = new PendingRequests<>();
    private static final String CAMERA = "android.permission.CAMERA";
    private static final MobilePermission IOS_CAMERA = MobilePermission.of(MobilePictures::permission0, MobilePictures::request0);
    private static volatile MobilePermission androidCamera;

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.missing();
        return 0;
    }

    // 0 when no camera is shown, onPicture is not called then
    private static int takePicture0(CCharPointer path, long request) {
        MobileNatives.missing();
        return 0;
    }

    // Android only: 1 when the app's manifest has the camera permission
    private static int requestsCamera0() {
        MobileNatives.missing();
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0() {
        MobileNatives.missing();
        return PermissionStatus.DENIED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows
    private static int request0(long request) {
        MobileNatives.missing();
        return 0;
    }

}

// see META-INF/mobile/native/android/mobile_pictures.c and ios/mobile_pictures.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobilePictures.class)
final class MobilePicturesSubstitutions {

    @Substitute
    @CFunction("mobile_pictures_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_pictures_take_picture")
    private static native int takePicture0(CCharPointer path, long request);

}

// see META-INF/mobile/native/android/mobile_pictures.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobilePictures.class)
final class MobilePicturesAndroid {

    @Substitute
    @CFunction("mobile_pictures_requests_camera")
    private static native int requestsCamera0();

}

// see META-INF/mobile/native/ios/mobile_pictures.m
@Platforms(Platform.IOS.class)
@TargetClass(MobilePictures.class)
final class MobilePicturesIos {

    @Substitute
    @CFunction("mobile_pictures_permission")
    private static native int permission0();

    @Substitute
    @CFunction("mobile_pictures_request")
    private static native int request0(long request);

}
