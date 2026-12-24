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
 * Opens the camera app of the system for a single picture, which is stored as a JPEG in a directory of the app.
 * MobileCamera provides a live preview and recordings.
 * <p>
 * On Android the module adds a content provider, and the camera app writes the picture through this provider. The
 * authority of the provider is the application id plus ".mobile.pictures". On iOS the Info.plist of the app needs an
 * NSCameraUsageDescription.
 * <p>
 * Each method says which thread it calls back on. The Javadoc of MobilePlatform explains how to move a future to
 * another thread. In the background Android has no activity that could show the camera, so takePicture immediately
 * completes with null.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobilePictures {

    /**
     * @return whether takePicture can show a camera on this phone. False in the iOS simulator, on iOS if the Info.plist
     * of the app has no NSCameraUsageDescription, and on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether the app may use the camera for takePicture. Can be called from any thread.
     * <ul>
     * <li>Android: GRANTED if the manifest of the app does not have the camera permission, because the camera app of
     * the system then needs none</li>
     * <li>iOS: BLOCKED as soon as the user has denied the permission, because iOS asks only once</li>
     * <li>Desktop: DENIED</li>
     * </ul>
     */
    public static PermissionStatus checkPermission() {
        return getPermission().check();
    }

    /**
     * Asks the user for the camera permission. The system no longer asks once the permission is granted or blocked.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The future may already be completed,
     * e.g., if the permission is granted or on the desktop (DENIED). Otherwise it completes on the main thread of the
     * host
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return getPermission().request();
    }

    /**
     * Shows the camera screen of the system on top of the app and stores the picture in the directory. The name of the
     * file is picture-&lt;epoch millis&gt;.jpg, and existing files are never replaced. Can be called from any thread.
     * <p>
     * Apps should call requestPermission() first. On Android no camera is shown if the manifest of the app has the
     * camera permission and the user has not granted it.
     *
     * @param directory an existing directory of the app
     * @return the picture, or null if the user did not take one or if no camera could be shown, e.g., on the desktop or
     *         because another camera is already open. The future may already be completed if no camera could be shown.
     *         Otherwise it completes on the platform thread, see MobilePlatform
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

    // Upcall on the main thread of the host, once per takePicture0 that returned 1. A null path means no picture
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

    // Android only: 1 when the manifest of the app has the camera permission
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
