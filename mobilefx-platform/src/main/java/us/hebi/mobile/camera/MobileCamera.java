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
 * Shows a live preview of the back camera, records videos, and takes still pictures. The preview is a native view
 * below the scene of the app. Videos are H.264 mp4 files (1920x1080, 8 Mbit/s) with an optional AAC track from the
 * microphone, and the listener receives the capture time of every frame in the file. MobilePictures is the simpler
 * choice for a single picture from the camera app of the system.
 * <p>
 * The module adds the CAMERA permission on Android and the camera usage description on iOS. RECORD_AUDIO and the
 * microphone usage description are only added if the app uses {@link #startRecording} or
 * {@link #requestMicrophonePermission()}.
 * <p>
 * In the background the camera stops:
 * <ul>
 * <li>iOS: the system interrupts the camera, which is reported to the failure listeners. A call to stopRecording()
 * keeps the app alive until the file is complete.</li>
 * <li>Android: an interrupted camera opens again when the activity it started in resumes. The camera stops for good
 * when that activity is destroyed.</li>
 * </ul>
 * Each method says which thread it calls back on. The Javadoc of MobilePlatform explains how to move a future to
 * another thread.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileCamera {

    /**
     * Receives the frames of a recording. The methods are called on the camera thread of the system (the capture queue
     * on iOS), so they must not block or call stopRecording.
     */
    public interface RecordingListener {

        /**
         * Called once when the first frame is in the file, before the first call of onFrame
         *
         * @param rotationDegrees clockwise rotation that is stored in the mp4 for the players
         * @param audio           whether the file has an audio track from the microphone. This is false if audio was
         *                        requested without the permission
         */
        void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio);

        /**
         * @param frame a frame that is in the file. The same object is reused for every call, so it is only valid until
         *              the next call
         */
        void onFrame(Frame frame);

    }

    /**
     * The reason why the camera stopped delivering frames, or why a start or a recording failed. The error code of the
     * system is in the system log.
     */
    public enum Failure {

        /**
         * iOS only: the app may not use the camera, e.g., because the user revoked the permission while the camera was
         * running. Android reports {@link #INTERNAL}.
         */
        PERMISSION_MISSING,

        /**
         * Another app or a phone call is using the camera. The camera continues once the session gets it back on iOS,
         * and when the activity resumes on Android.
         */
        IN_USE,

        /**
         * iOS only: the camera is gone (AVErrorDeviceWasDisconnected or AVErrorDeviceNotConnected)
         */
        DISCONNECTED,

        /**
         * The system paused the camera because the app is in the background or the system is under pressure. On Android
         * this can also mean that a client with a higher priority took the camera, or that the activity was destroyed.
         * <p>
         * The camera resumes automatically. On Android this happens when the activity resumes, so not while the
         * activity stays in front (split screen). After the activity was destroyed, the app has to call startPreview()
         * again.
         */
        INTERRUPTED,

        /**
         * Any other error of the system or the module, e.g., a recording without a running camera
         */
        INTERNAL

    }

    /**
     * The clock of a frame timestamp
     */
    public enum TimestampSource {

        /**
         * The same clock as MobilePlatform.clockNanos()
         */
        CLOCK,

        /**
         * An unknown clock. The timestamps can only be compared within the same recording.
         */
        UNKNOWN

    }

    /**
     * One frame of a recording
     */
    public static final class Frame {

        /**
         * @return [ns] start of the exposure as reported by the system (SENSOR_TIMESTAMP on Android, presentation time
         * on iOS)
         */
        public long getTimestampNanos() {
            return timestampNanos;
        }

        /**
         * @return the clock of getTimestampNanos(). All frames of a recording have the same one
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
     * Whether the app may start the camera. Can be called from any thread. On iOS the result is BLOCKED as soon as the
     * user has denied the permission, because iOS asks only once. On the desktop it is DENIED.
     */
    public static PermissionStatus checkPermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_CAMERA : IOS_CAMERA).check();
    }

    /**
     * Asks the user for the camera permission. The system no longer asks once the permission is granted or blocked.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The future may already be completed,
     *         e.g., if the permission is granted or on the desktop (DENIED). Otherwise it completes on the platform
     *         thread, see MobilePlatform
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_CAMERA : IOS_CAMERA).request();
    }

    /**
     * Whether recordings can have audio. The results are the same as for {@link #checkPermission()}.
     */
    public static PermissionStatus checkMicrophonePermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_MICROPHONE : IOS_MICROPHONE).check();
    }

    /**
     * Asks the user for the microphone permission, which is needed for recordings with audio. Works like
     * {@link #requestPermission()}.
     */
    public static CompletableFuture<PermissionStatus> requestMicrophonePermission() {
        return (MobilePlatform.isAndroid() ? ANDROID_MICROPHONE : IOS_MICROPHONE).request();
    }

    /**
     * Starts the back camera and the preview, which run until stopPreview(). The preview is visible wherever the handle
     * from getPreview() is placed. Has to be called on the FX thread.
     *
     * @return false if nothing was started because there is no back camera, no permission, or (on Android) no activity
     * in front. A start that fails later is reported to the failure listeners
     */
    public static boolean startPreview() {
        return isAvailable() && checkPermission().isGranted() && start0() != 0;
    }

    /**
     * Stops the camera and the preview. Does nothing if the camera is not running. Call stopRecording() first if a
     * recording is running. Has to be called on the FX thread.
     */
    public static void stopPreview() {
        stop0();
    }

    /**
     * Returns the native view that shows the preview. NativeViewHandle.setFrame places it in scene px. By default the
     * whole frame is visible, with empty bars if the view has a different shape, see {@link #setPreviewFill(boolean)}.
     * <p>
     * Every call returns the same handle until it is closed, and the next call then creates a new view. The caller has
     * to close the handle once the preview is no longer shown. On the desktop the handle does nothing.
     */
    public static synchronized NativeViewHandle getPreview() {
        if (preview == null || preview.isClosed()) {
            preview = NativeViewHandle.of(preview0());
        }
        return preview;
    }

    /**
     * Sets whether the preview fills the whole view. The frame is then cropped at the center instead of getting empty
     * bars. This applies to the current preview and to all later ones. Can be called from any thread. Does nothing on
     * the desktop.
     */
    public static void setPreviewFill(boolean fill) {
        setPreviewFill0(fill ? 1 : 0);
    }

    /**
     * @param listener called when the camera stopped delivering frames, or when a start or a recording failed. A
     *                 running recording still needs stopRecording() to finish the file
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the
     *                 reporting thread. The reporting thread is a thread of the system or the caller of
     *                 startRecording, so the listener must not block
     */
    public static void addFailureListener(Consumer<Failure> listener, Executor executor) {
        failureListeners.add(listener, Objects.requireNonNull(executor, "executor"));
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeFailureListener(Consumer<Failure> listener) {
        failureListeners.remove(listener);
    }

    /**
     * Records the running camera into an H.264 mp4 file until stopRecording() is called. Only one file can be recorded
     * at a time. The file stores the display rotation at the time of the call.
     * <p>
     * A recording that cannot start is reported to the failure listeners. On the desktop this is always INTERNAL.
     *
     * @param file  replaced if it exists
     * @param fps   frame rate of the camera, which also stays after the recording. The camera runs at 30 fps before
     *              the first recording
     * @param audio adds an AAC track from the microphone, which is only in use during the recording. Without the
     *              permission the file has no audio track, and onStarted reports that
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
     * Finishes the file and returns once it is complete. This takes up to a few 100 ms, and at most 5 s. Does nothing
     * if there is no recording. Must not be called from a listener.
     */
    public static void stopRecording() {
        stopRecording0();
        recordingListener = null;
    }

    /**
     * Takes a JPEG picture with the running camera. The pixels are upright for the display rotation at the time of the
     * call, so the file has no EXIF rotation. The method can be called again before the previous picture is complete.
     *
     * @param file replaced if it exists
     * @return the file once it is complete. Completes on the camera thread of the system. Fails with an
     * IllegalStateException if the preview is not running, which includes the desktop. Fails with a
     * MobileServiceException of reason FAILED if the capture failed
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

    // Upcall on the camera thread of the natives, which they attach to the isolate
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
            // there is no Java frame below that could catch it, since the natives call this directly
            System.getLogger("mobile-camera").log(System.Logger.Level.ERROR, "the recording listener threw", t);
        }
    }

    // Upcall on the camera thread of the natives, once per frame in the file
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

    // Upcall on the native thread that wrote the file. errorOrNull is "not running" if the camera stopped first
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
    private static final Frame frame = new Frame(); // only used on the camera thread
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

    // Answers with onStarted once the first frame is written, then onFrame per frame. Returns 0 without a running
    // camera. The caller reports this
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

    // Answers with onStill. Returns 0 without a running camera. The caller reports this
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
