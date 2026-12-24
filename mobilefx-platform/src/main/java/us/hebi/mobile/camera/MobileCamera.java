package us.hebi.mobile.camera;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobile.platform.internal.Listeners;

import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * The back camera with a preview in a native view above the app's, and recordings of it into
 * H.264 mp4 files (1920x1080, 8 Mbit/s), with an AAC track from the microphone if requested. For
 * one picture from the system's camera app, use MobilePictures. Every frame in a file reports its
 * capture time. The module adds Android's CAMERA and RECORD_AUDIO permissions and the camera
 * and microphone usage descriptions of iOS.
 * <p>
 * Each method says which thread it calls back on. MobilePlatform's class doc explains how to move a
 * future to another thread. In the background iOS interrupts the camera, which is reported to the
 * failure listener, and a stopRecording() then keeps the app alive until the file is complete. On
 * Android the camera stops with the activity it started in, and an interrupted camera opens again
 * the next time that activity resumes.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileCamera {

    /**
     * Called on the OS's thread for the camera, the capture queue of iOS and the camera thread
     * of Android, so neither call may block or call stopRecording
     */
    public interface RecordingListener {

        /**
         * Called once when the first frame is in the file, before its onFrame
         *
         * @param rotationDegrees clockwise, as stored in the mp4 for the players
         * @param audio           the file has a track from the microphone. False when it was
         *                        requested without the permission
         */
        void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio);

        /**
         * @param frame a frame that is in the file. The same object every time, valid until the
         *              next call
         */
        void onFrame(Frame frame);

    }

    /**
     * Why the camera stopped delivering, or why a start or a recording failed. The system's log has
     * the system's code
     */
    public enum Failure {

        /**
         * The camera is not permitted. On iOS also when the user revokes it while running
         */
        PERMISSION_MISSING,

        /**
         * Another app or a phone call has the camera, on iOS until the session gets it back, and on
         * Android until the activity resumes next
         */
        IN_USE,

        /**
         * The camera is gone, on iOS AVErrorDeviceWasDisconnected or AVErrorDeviceNotConnected
         */
        DISCONNECTED,

        /**
         * The system paused the camera because the app is in the background or the system is under
         * pressure. On Android also because the activity is gone or a client of higher priority took
         * it. Both platforms resume on their own. Android resumes when the activity resumes next, so
         * not while it stays in front (split screen). A gone activity needs another startPreview()
         */
        INTERRUPTED,

        /**
         * Any other error of the system or the module, e.g. a recording without a running camera
         */
        INTERNAL

    }

    /**
     * Time source of a frame's timestamp
     */
    public enum TimestampSource {

        /**
         * Same clock as MobilePlatform.clockNanos()
         */
        CLOCK,

        /**
         * Unknown time source. Only comparable with frames within the same recording
         */
        UNKNOWN

    }

    /**
     * One frame of a recording
     */
    public static final class Frame {

        /**
         * @return [ns] start of exposure as reported by the system (Android SENSOR_TIMESTAMP, iOS
         * presentation time)
         */
        public long getTimestampNanos() {
            return timestampNanos;
        }

        /**
         * @return time source of getTimestampNanos(), the same for all frames of a recording
         */
        public TimestampSource getTimestampSource() {
            return source;
        }

        private Frame() {
        }

        private long timestampNanos;
        private TimestampSource source;

    }

    /**
     * @return whether the phone has a back camera, regardless of the permission. False on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether the camera may be started, from any thread. BLOCKED on iOS once the user denied it,
     * since iOS asks only once. DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_CAMERA : IOS_CAMERA).check();
    }

    /**
     * Asks the user for the camera. The system shows its question only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() returns after the question. Already
     * completed when the user is not asked and on the desktop (DENIED), otherwise completed on
     * the host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_CAMERA : IOS_CAMERA).request();
    }

    /**
     * Whether recordings may have audio, like checkPermission()
     */
    public static PermissionStatus checkMicrophonePermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_MICROPHONE : IOS_MICROPHONE).check();
    }

    /**
     * Asks the user for the microphone like requestPermission(), for recordings with audio
     */
    public static CompletableFuture<PermissionStatus> requestMicrophonePermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_MICROPHONE : IOS_MICROPHONE).request();
    }

    /**
     * Runs the back camera and its preview until stopPreview(). The preview shows where its handle
     * from getPreview() places it. A start that fails later is reported to the failure listener. Call
     * on the FX thread, as stopPreview().
     *
     * @return false without a back camera or the permission, and on Android without an activity
     * in front. In that case nothing starts
     */
    public static boolean startPreview() {
        return isAvailable() && checkPermission().isGranted() && start0() != 0;
    }

    /**
     * Does nothing while not running. A recording has to be stopped first. Call on the FX thread
     */
    public static void stopPreview() {
        stop0();
    }

    /**
     * The preview, the whole frame letterboxed unless setPreviewFill(true). setFrame places it in
     * scene px. The same view for the app's life until its close(), then a new one. The caller closes it
     * once the preview is no longer shown. On the desktop a handle that does nothing
     */
    public static synchronized NativeViewHandle getPreview() {
        if (preview == null || preview.isClosed()) {
            preview = NativeViewHandle.of(preview0());
        }
        return preview;
    }

    /**
     * Aspect fill instead of fit: the preview is covered edge to edge and the frame cropped at the
     * center, for the current preview and every later one. From any thread. Does nothing on the desktop
     */
    public static void setPreviewFill(boolean fill) {
        setPreviewFill0(fill ? 1 : 0);
    }

    /**
     * @param listener called when the camera stopped delivering or a start or a recording
     *                 failed. A running recording still needs stopRecording() to finish its
     *                 file
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 reporting thread. That is a thread of the OS or the caller of startRecording, so
     *                 the listener must not block
     */
    public static void addFailureListener(Consumer<Failure> listener, Executor executor) {
        failureListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeFailureListener(Consumer<Failure> listener) {
        failureListeners.remove(listener);
    }

    /**
     * Records the running camera into an H.264 mp4 until stopRecording(), one file at a time. The
     * rotation of the display at this call is stored in the file. A recording that cannot start
     * is reported to the failure listener, as INTERNAL on the desktop where isAvailable() is false.
     *
     * @param file  replaced if it exists
     * @param fps   the camera's frame rate from here on, 30 before the first recording
     * @param audio adds an AAC track from the microphone, which is in use only during the
     *              recording. Without the permission the file has none, and onStarted says so
     */
    public static void startRecording(Path file, int fps, boolean audio, RecordingListener listener) {
        recordingListener = Objects.requireNonNull(listener, "listener");
        int running = 0;
        if (isAvailable()) {
            try (CTypeConversion.CCharPointerHolder pathChars = MobileNatives.toCString(file.toAbsolutePath().toString())) {
                running = startRecording0(pathChars.get(), fps, audio ? 1 : 0);
            }
        }
        if (running == 0) {
            notifyFailureListeners(Failure.INTERNAL);
        }
    }

    /**
     * Finishes the file and returns once it is complete, which takes up to a few 100 ms and at
     * most 5 s. Does nothing while not recording. Do not call it from a listener
     */
    public static void stopRecording() {
        stopRecording0();
        recordingListener = null;
    }

    /**
     * A JPEG of the running camera at this call, upright for the rotation of the display at this
     * call in its pixels, with no EXIF rotation. Several may be in flight.
     *
     * @param file replaced if it exists
     * @return file once it is complete, on the OS's thread for the camera. Fails with an
     * IllegalStateException while the preview is not running and on the desktop, where
     * isAvailable() is false, and with a MobileServiceException of reason FAILED when the capture failed
     */
    public static CompletableFuture<Path> takePicture(Path file) {
        if (!isAvailable()) {
            return CompletableFuture.failedFuture(new IllegalStateException(NOT_RUNNING));
        }
        Still still = new Still(file);
        long request = stillRequests.incrementAndGet();
        stills.put(request, still);
        int running;
        try (CTypeConversion.CCharPointerHolder pathChars = MobileNatives.toCString(file.toAbsolutePath().toString())) {
            running = takeStill0(pathChars.get(), request);
        }
        if (running == 0) {
            stills.remove(request);
            still.future.completeExceptionally(new IllegalStateException(NOT_RUNNING));
        }
        return still.future;
    }

    // Upcall on the OS's thread for the camera, which the natives attach to the isolate
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onStarted(IsolateThread thread, int width, int height, int fps, int rotationDegrees, int audio) {
        RecordingListener current = recordingListener;
        if (current == null) {
            return;
        }
        try {
            current.onStarted(width, height, fps, rotationDegrees, audio != 0);
        } catch (Throwable t) {
            // the OS's thread has no Java frame below to catch it
            System.getLogger("mobile-camera").log(System.Logger.Level.ERROR, "the recording listener threw", t);
        }
    }

    // Upcall on the OS's thread for the camera, once per frame in the file
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onFrame(IsolateThread thread, long timestampNanos, int source) {
        RecordingListener current = recordingListener;
        if (current == null) {
            return;
        }
        try {
            frame.timestampNanos = timestampNanos;
            frame.source = SOURCES[source];
            current.onFrame(frame);
        } catch (Throwable t) {
            System.getLogger("mobile-camera").log(System.Logger.Level.ERROR, "the recording listener threw", t);
        }
    }

    // Upcall on whichever thread noticed
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onFailed(IsolateThread thread, CCharPointer reason) {
        notifyFailureListeners(toFailure(CTypeConversion.toJavaString(reason)));
    }

    // Upcall on the OS's thread that wrote the file, errorOrNull "not running" when the camera stopped first
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onStill(IsolateThread thread, long request, CCharPointer errorOrNull) {
        Still still = stills.remove(request);
        if (still == null) {
            return;
        }
        String error = errorOrNull.isNull() ? null : CTypeConversion.toJavaString(errorOrNull);
        if (error == null) {
            still.future.complete(still.file);
        } else if (error.equals(NOT_RUNNING)) {
            still.future.completeExceptionally(new IllegalStateException(NOT_RUNNING));
        } else {
            still.future.completeExceptionally(new MobileServiceException(Reason.FAILED, "no still for " + still.file + ": " + error));
        }
    }

    // The natives send "camera-error code" and "camera-interrupted code". Android's interruption has no code
    private static Failure toFailure(String reason) {
        int space = reason.indexOf(' ');
        String event = space < 0 ? reason : reason.substring(0, space);
        long code = space < 0 ? 0 : Long.parseLong(reason.substring(space + 1));
        boolean android = MobilePlatform.isAndroid();
        if (event.equals("camera-interrupted")) {
            // AudioDeviceInUseByAnotherClient (a phone call) and VideoDeviceInUseByAnotherClient
            return !android && (code == 2 || code == 3) ? Failure.IN_USE : Failure.INTERRUPTED;
        }
        if (android) {
            // ERROR_CAMERA_IN_USE and ERROR_MAX_CAMERAS_IN_USE, ERROR_CAMERA_DISABLED also in the background
            switch ((int) code) {
                case 1:
                case 2:
                    return Failure.IN_USE;
                case 3:
                    return Failure.INTERRUPTED;
                default:
                    return Failure.INTERNAL;
            }
        }
        switch ((int) code) {
            case -11852: // AVErrorApplicationIsNotAuthorizedToUseDevice
                return Failure.PERMISSION_MISSING;
            case -11804: // AVErrorDeviceAlreadyUsedByAnotherSession
            case -11815: // AVErrorDeviceInUseByAnotherApplication
                return Failure.IN_USE;
            case -11808: // AVErrorDeviceWasDisconnected
            case -11814: // AVErrorDeviceNotConnected
                return Failure.DISCONNECTED;
            case -11837: // AVErrorDeviceIsNotAvailableInBackground
                return Failure.INTERRUPTED;
            default:
                return Failure.INTERNAL;
        }
    }

    private static void notifyFailureListeners(Failure failure) {
        failureListeners.deliver(listener -> listener.accept(failure));
    }

    private static final class Still {

        Still(Path file) {
            this.file = file;
        }

        final Path file;
        final CompletableFuture<Path> future = new CompletableFuture<>();

    }

    private MobileCamera() {
    }

    private static final String CAMERA = "android.permission.CAMERA";
    private static final String RECORD_AUDIO = "android.permission.RECORD_AUDIO";
    private static final MobilePermission ANDROID_CAMERA = MobilePermission.ofAndroid(CAMERA);
    private static final MobilePermission ANDROID_MICROPHONE = MobilePermission.ofAndroid(RECORD_AUDIO);
    private static final MobilePermission IOS_CAMERA = MobilePermission.of(() -> permission0(0), request -> request0(0, request));
    private static final MobilePermission IOS_MICROPHONE = MobilePermission.of(() -> permission0(1), request -> request0(1, request));
    private static volatile RecordingListener recordingListener;
    private static NativeViewHandle preview; // getPreview()
    private static final Frame frame = new Frame(); // the camera's thread
    private static final TimestampSource[] SOURCES = TimestampSource.values();
    private static final Listeners<Consumer<Failure>> failureListeners = new Listeners<>();
    private static final String NOT_RUNNING = "not running";
    private static final AtomicLong stillRequests = new AtomicLong();
    private static final Map<Long, Still> stills = new ConcurrentHashMap<>(); // by request, until onStill

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // 0 without an activity to show the preview in
    private static int start0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Answers with onStarted once the first frame is written, then onFrame per frame. Returns 0 without
    // a running camera, which the caller reports
    private static int startRecording0(CCharPointer path, int fps, int audio) {
        MobileNatives.requireLinked();
        return 0;
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0(int microphone) {
        MobileNatives.requireLinked();
        return PermissionStatus.DENIED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows later
    private static int request0(int microphone, long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    // Answers with onStill. Returns 0 without a running camera, which the caller reports
    private static int takeStill0(CCharPointer path, long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void stop0() {
        MobileNatives.requireLinked();
    }

    // The id of a new view for NativeViewHandle
    private static int preview0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Blocks until the file is complete
    private static void stopRecording0() {
        MobileNatives.requireLinked();
    }

    private static void setPreviewFill0(int fill) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobile_camera.c and ios/mobile_camera.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileCamera.class)
final class MobileCameraSubstitutions {

    @Substitute
    @CFunction("mobile_camera_is_available")
    private static native int isAvailable0();

    @Substitute
    private static int start0() {
        return MobileCameraUpcalls.start();
    }

    @Substitute
    @CFunction("mobile_camera_stop")
    private static native void stop0();

    @Substitute
    @CFunction("mobile_camera_create_preview")
    private static native int preview0();

    @Substitute
    @CFunction("mobile_camera_start_recording")
    private static native int startRecording0(CCharPointer path, int fps, int audio);

    @Substitute
    @CFunction("mobile_camera_stop_recording")
    private static native void stopRecording0();

    @Substitute
    @CFunction("mobile_camera_take_still")
    private static native int takeStill0(CCharPointer path, long request);

    @Substitute
    @CFunction("mobile_camera_set_preview_fill")
    private static native void setPreviewFill0(int fill);

}

// see META-INF/mobile/native/ios/mobile_camera.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileCamera.class)
final class MobileCameraIos {

    @Substitute
    @CFunction("mobile_camera_permission")
    private static native int permission0(int microphone);

    @Substitute
    @CFunction("mobile_camera_request_permission")
    private static native int request0(int microphone, long request);

}
