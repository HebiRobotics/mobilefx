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
import us.hebi.mobile.platform.CStrings;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.PermissionStatus;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * The back camera with a preview in a native view above the app's, and recordings of it into
 * H.264 mp4 files (1920x1080, 8 Mbit/s) with an AAC track from the microphone when asked for; for
 * one picture from the system's camera app use MobilePictures. Every frame in a file reports its
 * capture time. The module brings Android's CAMERA and RECORD_AUDIO permissions and the camera
 * and microphone usage descriptions of iOS.
 * <p>
 * Each method names the thread it calls back on, MobilePlatform's class doc has how to move a
 * future to another. In the background iOS interrupts the camera, which the failure listener hears,
 * and a stopRecording() then keeps the app alive until the file is complete. On Android the camera
 * stops with the activity it started in.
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
         * The first frame is in the file, called once before its onFrame
         *
         * @param rotationDegrees clockwise, as stored in the mp4 for the players
         * @param audio           the file has a track from the microphone, false when it was
         *                        asked for without the permission
         */
        void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio);

        /**
         * @param frame a frame that is in the file. The same object every time, valid until the
         *              next call
         */
        void onFrame(Frame frame);

    }

    /**
     * Why the camera stopped delivering or a start or a recording failed. The system's log has the
     * system's code
     */
    public enum Failure {

        /**
         * The camera is not permitted, on iOS also when the user takes it away while running
         */
        PERMISSION_MISSING,

        /**
         * Another app or a phone call has the camera, on iOS until the session gets it back
         */
        IN_USE,

        /**
         * The camera is gone, on iOS AVErrorDeviceWasDisconnected or AVErrorDeviceNotConnected
         */
        DISCONNECTED,

        /**
         * The system paused the camera: the app in the background or the system under pressure, on
         * Android also the activity gone or a client of higher priority. Android needs another
         * startPreview(), iOS resumes on its own
         */
        INTERRUPTED,

        /**
         * Any other error of the system or the module, e.g. a recording without a running camera
         */
        INTERNAL

    }

    /**
     * One frame of a recording
     */
    public static final class Frame {

        /**
         * @return [ns] start of exposure on MobilePlatform.clockNanos()
         */
        public long getClockNanos() {
            return nanos;
        }

        private Frame() {
        }

        private long nanos;

    }

    /**
     * @return whether the phone has a back camera. Says nothing about the permission. False on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Whether the camera may be started, from any thread. BLOCKED on iOS once the user denied it,
     * as iOS asks only once. DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        return MobilePlatform.checkAndroidPermission(CAMERA);
    }

    /**
     * Asks the user for the camera. The system shows its question only the first time.
     *
     * @return GRANTED, otherwise what checkPermission() answers after the question. Completed
     * already where nobody is asked and on the desktop, otherwise on the host's main thread on
     * Android and on a thread of the OS on iOS
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        if (MobilePlatform.isAndroid()) {
            return MobilePlatform.requestAndroidPermissions(CAMERA);
        }
        return request(false);
    }

    /**
     * Whether recordings may have audio, like checkPermission()
     */
    public static PermissionStatus checkMicrophonePermission() {
        return MobilePlatform.checkAndroidPermission(RECORD_AUDIO);
    }

    /**
     * Asks the user for the microphone like requestPermission(), for recordings with audio
     */
    public static CompletableFuture<PermissionStatus> requestMicrophonePermission() {
        if (MobilePlatform.isAndroid()) {
            return MobilePlatform.requestAndroidPermissions(RECORD_AUDIO);
        }
        return request(true);
    }

    /**
     * Runs the back camera and its preview until stopPreview(). The preview is hidden until
     * setPreviewBounds places it. A start that fails later tells the failure listener.
     *
     * @return false without a back camera or the permission, and on Android without an activity
     * in front, and nothing starts
     */
    public static boolean startPreview() {
        if (!isAvailable() || checkPermission() != PermissionStatus.GRANTED) {
            return false;
        }
        return start0() != 0;
    }

    /**
     * Does nothing while not running. A recording has to be stopped first
     */
    public static void stopPreview() {
        stop0();
    }

    /**
     * Places the preview above the scene, the whole frame letterboxed. Call after every
     * startPreview(), and again when the scene's layout or the display's rotation changes.
     *
     * @param x [scene px] like the other three, which are points on iOS and dp on Android
     */
    public static void setPreviewBounds(double x, double y, double width, double height) {
        setPreviewBounds0(x, y, width, height);
    }

    /**
     * Hides the preview while the camera keeps running, until setPreviewBounds places it again
     */
    public static void hidePreview() {
        setPreviewBounds0(0, 0, 0, 0);
    }

    /**
     * @param listener hears that the camera stopped delivering or that a start or a recording
     *                 failed. A running recording still needs stopRecording() to finish its
     *                 file. Replaces the previous one
     * @param executor runs the listener
     */
    public static void setFailureListener(Consumer<Failure> listener, Executor executor) {
        failureListener = new Registration(listener, Objects.requireNonNull(executor, "executor"));
    }

    /**
     * @param listener like the other's, called on whichever thread reports it, a thread of the OS
     *                 or the caller of startRecording, so it must not block. Null for none
     */
    public static void setFailureListener(Consumer<Failure> listener) {
        failureListener = listener == null ? null : new Registration(listener, null);
    }

    /**
     * Records the running camera into an H.264 mp4 until stopRecording(), one file at a time. The
     * rotation of the display at this call is stored in the file. Throws on the desktop, where
     * isAvailable() is false.
     *
     * @param file  replaced if it exists
     * @param fps   the camera's frame rate from here on, 30 before the first recording
     * @param audio adds an AAC track from the microphone, which is in use only while this
     *              records. Without the permission the file has none and onStarted says so
     */
    public static void startRecording(Path file, int fps, boolean audio, RecordingListener listener) {
        recordingListener = Objects.requireNonNull(listener, "listener");
        int running;
        try (CTypeConversion.CCharPointerHolder pathChars = CStrings.toCString(file.toAbsolutePath().toString())) {
            running = startRecording0(pathChars.get(), fps, audio ? 1 : 0);
        }
        if (running == 0) {
            failed(Failure.INTERNAL);
        }
    }

    /**
     * Finishes the file and returns once it is complete, which takes up to a few 100 ms and at
     * most 5 s. Does nothing while not recording. Not from a listener
     */
    public static void stopRecording() {
        stopRecording0();
        recordingListener = null;
    }

    /**
     * @return [ns] now on the clock of the frame times, MobilePlatform.clockNanos()
     */
    public static long getClockNanos() {
        return MobilePlatform.clockNanos();
    }

    // iOS and the desktop
    private static CompletableFuture<PermissionStatus> request(boolean microphone) {
        CompletableFuture<PermissionStatus> result = new CompletableFuture<>();
        List<CompletableFuture<PermissionStatus>> requests = microphone ? microphoneRequests : cameraRequests;
        synchronized (requests) {
            requests.add(result);
        }
        int answer = request0(microphone ? 1 : 0);
        if (answer >= 0) {
            requestAnswered(microphone, answer != 0);
        }
        return result;
    }

    // Upcall on the OS's thread for the camera, which the natives attach to the image
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_camera_on_started")
    static void onStarted(IsolateThread thread, int width, int height, int fps, int rotationDegrees, int audio) {
        RecordingListener current = recordingListener;
        if (current == null) {
            return;
        }
        try {
            current.onStarted(width, height, fps, rotationDegrees, audio != 0);
        } catch (Throwable t) {
            // the OS's thread has no Java frame below to catch it
            t.printStackTrace();
        }
    }

    // Upcall on the OS's thread for the camera, once per frame in the file
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_camera_on_frame")
    static void onFrame(IsolateThread thread, long nanos) {
        RecordingListener current = recordingListener;
        if (current == null) {
            return;
        }
        try {
            frame.nanos = nanos;
            current.onFrame(frame);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    // Upcall on whichever thread noticed
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_camera_on_failed")
    static void onFailed(IsolateThread thread, CCharPointer reason) {
        failed(toFailure(CTypeConversion.toJavaString(reason)));
    }

    // The natives send "camera-error code" and "camera-interrupted code", Android's interruption without one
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
            // ERROR_CAMERA_IN_USE and ERROR_MAX_CAMERAS_IN_USE
            return code == 1 || code == 2 ? Failure.IN_USE : Failure.INTERNAL;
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

    private static void failed(Failure failure) {
        Registration current = failureListener;
        if (current == null) {
            return;
        }
        try {
            current.deliver(() -> current.listener.accept(failure));
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static final class Registration {

        Registration(Consumer<Failure> listener, Executor executor) {
            this.listener = Objects.requireNonNull(listener, "listener");
            this.executor = executor;
        }

        void deliver(Runnable call) {
            if (executor == null) {
                call.run();
            } else {
                executor.execute(call);
            }
        }

        final Consumer<Failure> listener;
        final Executor executor; // null runs it directly

    }

    // Upcall of iOS on a queue of AVFoundation, once per request0 that returned -1
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_camera_on_request_answered")
    static void onRequestAnswered(IsolateThread thread, int microphone, int granted) {
        requestAnswered(microphone != 0, granted != 0);
    }

    private static void requestAnswered(boolean microphone, boolean granted) {
        List<CompletableFuture<PermissionStatus>> requests = microphone ? microphoneRequests : cameraRequests;
        List<CompletableFuture<PermissionStatus>> answered;
        synchronized (requests) {
            answered = new ArrayList<>(requests);
            requests.clear();
        }
        PermissionStatus status = granted ? PermissionStatus.GRANTED
                : microphone ? checkMicrophonePermission() : checkPermission();
        for (CompletableFuture<PermissionStatus> request : answered) {
            request.complete(status);
        }
    }

    private MobileCamera() {
    }

    private static final String CAMERA = "android.permission.CAMERA";
    private static final String RECORD_AUDIO = "android.permission.RECORD_AUDIO";
    private static final List<CompletableFuture<PermissionStatus>> cameraRequests = new ArrayList<>();
    private static final List<CompletableFuture<PermissionStatus>> microphoneRequests = new ArrayList<>();
    private static volatile RecordingListener recordingListener;
    private static final Frame frame = new Frame(); // the camera's thread
    private static volatile Registration failureListener;

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        return 0;
    }

    // 0 without an activity to show the preview in
    private static int start0() {
        return 0;
    }

    // Answers with onStarted once the first frame is written, then onFrame per frame. 0 without a
    // running camera, which the caller reports
    private static int startRecording0(CCharPointer path, int fps, int audio) {
        throw new IllegalStateException("no camera, see isAvailable()");
    }

    // iOS only: the earlier answer, otherwise -1 and onRequestAnswered follows
    private static int request0(int microphone) {
        return 0;
    }

    private static void stop0() {
    }

    private static void setPreviewBounds0(double x, double y, double width, double height) {
    }

    // Blocks until the file is complete
    private static void stopRecording0() {
    }

}

// see src/main/native/android/mobile_camera.c and ios/mobile_camera.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileCamera.class)
final class MobileCameraSubstitutions {

    @Substitute
    @CFunction("mobile_camera_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_camera_start")
    private static native int start0();

    @Substitute
    @CFunction("mobile_camera_stop")
    private static native void stop0();

    @Substitute
    @CFunction("mobile_camera_set_preview_bounds")
    private static native void setPreviewBounds0(double x, double y, double width, double height);

    @Substitute
    @CFunction("mobile_camera_start_recording")
    private static native int startRecording0(CCharPointer path, int fps, int audio);

    @Substitute
    @CFunction("mobile_camera_stop_recording")
    private static native void stopRecording0();

}

// see src/main/native/ios/mobile_camera.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileCamera.class)
final class MobileCameraIos {

    @Substitute
    @CFunction("mobile_camera_request")
    private static native int request0(int microphone);

}
