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
 * The system's camera app for one picture, which is stored as a JPEG in a directory of the app.
 * For a live preview or a recording, use MobileCamera. On Android the module adds a content
 * provider, through which the camera app writes its picture. Its authority is the application id
 * plus ".mobile.pictures". On iOS the app's Info.plist needs an NSCameraUsageDescription.
 * <p>
 * Each method says which thread it calls back on. MobilePlatform's class doc explains how to move a
 * future to another thread. In the background Android has no activity to show the camera over, so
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
     * manifest has no camera permission, since in that case the system's camera app needs none.
     * BLOCKED on iOS once the user denied it, since iOS asks only once. DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        return getPermission().check();
    }

    /**
     * Asks the user for the camera. The system shows its question only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() returns after the question. Already
     * completed when the user is not asked and on the desktop (DENIED), otherwise completed on the
     * host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return getPermission().request();
    }

    /**
     * Shows the system's camera screen over the app, from any thread, and stores the picture the
     * user takes as picture-&lt;epoch millis&gt;.jpg in the directory, next to the existing files.
     * Without the permission there is no screen, so the app asks with requestPermission() first.
     *
     * @param directory an existing directory of the app
     * @return the picture, completed on the host's main thread. Null when the user took none, and
     * already completed when no camera could be shown, such as while another camera is up or on the desktop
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
            completePicture(request, null);
        }
        return result;
    }

    private static void completePicture(long request, Path picture) {
        CompletableFuture<Path> result = requests.remove(request);
        if (result != null) {
            result.complete(picture);
        }
    }

    // Upcall on the host's main thread, once per takePicture0 that returned 1. A null path means no picture
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPicture(IsolateThread thread, long request, CCharPointer path) {
        completePicture(request, path.isNull() ? null : Path.of(CTypeConversion.toJavaString(path)));
    }

    // On Android the camera permission is only needed if the manifest of the app has it. The manifest is only read once
    private static MobilePermission getPermission() {
        if (!MobilePlatform.isAndroid()) {
            return IOS_CAMERA;
        }
        MobilePermission permission = androidCamera;
        if (permission == null) {
            androidCamera = permission = requestsCamera0() != 0 ? MobilePermission.ofAndroid(CAMERA) : MobilePermission.ofAndroid();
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
        MobileNatives.requireLinked();
        return 0;
    }

    // 0 when no camera is shown. In that case onPicture is not called
    private static int takePicture0(CCharPointer path, long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    // Android only: 1 when the app's manifest has the camera permission
    private static int requestsCamera0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0() {
        MobileNatives.requireLinked();
        return PermissionStatus.DENIED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows later
    private static int request0(long request) {
        MobileNatives.requireLinked();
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
    private static int takePicture0(CCharPointer path, long request) {
        return MobilePicturesUpcalls.takePicture(path, request);
    }

}

// see META-INF/mobile/native/android/mobile_pictures.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobilePictures.class)
final class MobilePicturesAndroid {

    @Substitute
    @CFunction("mobile_pictures_declares_camera_permission")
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
    @CFunction("mobile_pictures_request_permission")
    private static native int request0(long request);

}
