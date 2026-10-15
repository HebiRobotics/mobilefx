package us.hebi.mobile.camera;

import org.graalvm.nativeimage.Platform;
import us.hebi.mobile.platform.MobilePlatform;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The back camera with a preview in a native view above the app's, and recordings of it into
 * H.264 mp4 files (1920x1080, 8 Mbit/s) with an AAC track from the microphone when asked for; for
 * one picture from the system's camera app use MobilePictures. Every frame in a file reports its
 * capture time. The module brings Android's CAMERA and RECORD_AUDIO permissions and the camera
 * and microphone usage descriptions of iOS.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class MobileCamera {

    static {
        System.loadLibrary("mobile_camera");
    }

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
     * One frame of a recording
     */
    public static final class Frame {

        /**
         * @return [ns] start of exposure on the getClockNanos() clock
         */
        public long getNanos() {
            return nanos;
        }

        private Frame() {
        }

        private long nanos;

    }

    /**
     * @return whether the phone has a back camera. Says nothing about the permission
     */
    public static boolean isAvailable() {
        return isAvailableNative();
    }

    /**
     * Asks the user for the camera. The system shows its question only the first time.
     *
     * @return whether the camera may be started. Completed already where nobody is asked,
     * otherwise on the host's main thread on Android and on a thread of the OS on iOS
     */
    public static CompletableFuture<Boolean> requestCameraPermission() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            return MobilePlatform.requestPermissions(CAMERA);
        }
        return request(false);
    }

    /**
     * Asks the user for the microphone like requestCameraPermission(), for recordings with audio
     */
    public static CompletableFuture<Boolean> requestMicrophonePermission() {
        if (Platform.includedIn(Platform.ANDROID.class)) {
            return MobilePlatform.requestPermissions(RECORD_AUDIO);
        }
        return request(true);
    }

    /**
     * Runs the back camera and its preview until stop(). Needs the permission, and on Android an
     * activity in front. The preview is hidden until setPreviewBounds places it.
     */
    public static void start() {
        startNative();
    }

    /**
     * Does nothing while not running. A recording has to be stopped first
     */
    public static void stop() {
        stopNative();
    }

    /**
     * Places the preview above the scene, the whole frame letterboxed. Call after every start(),
     * and again when the scene's layout or the display's rotation changes.
     *
     * @param x     [scene px] like the other three, which are points on iOS and dp on Android
     * @param width zero hides the preview, as does a zero height
     */
    public static void setPreviewBounds(double x, double y, double width, double height) {
        setPreviewBoundsNative(x, y, width, height);
    }

    /**
     * @param listener hears that the camera stopped delivering or that a start or a recording
     *                 failed, on whichever thread reports it: "camera-error code" for an error
     *                 (-1 without a running camera) and "camera-interrupted code" for a phone
     *                 call or the app in the background, on Android without a code. The codes
     *                 are the system's or the module's. A running recording still needs
     *                 stopRecording() to finish its file. Null for none
     */
    public static void setFailureListener(Consumer<String> listener) {
        failureListener = listener;
    }

    /**
     * Records the running camera into an H.264 mp4 until stopRecording(), one file at a time. The
     * rotation of the display at this call is stored in the file.
     *
     * @param file  replaced if it exists
     * @param fps   the camera's frame rate from here on, 30 before the first recording
     * @param audio adds an AAC track from the microphone, which is in use only while this
     *              records. Without the permission the file has none and onStarted says so
     */
    public static void startRecording(Path file, int fps, boolean audio, RecordingListener listener) {
        recordingListener = Objects.requireNonNull(listener, "listener");
        startRecordingNative(file.toAbsolutePath().toString(), fps, audio);
    }

    /**
     * Finishes the file and returns once it is complete, which takes up to a few 100 ms and at
     * most 5 s. Does nothing while not recording. Not from a listener
     */
    public static void stopRecording() {
        stopRecordingNative();
        recordingListener = null;
    }

    /**
     * @return [ns] now on the clock of the frame times, which is fixed per system:
     * mach_absolute_time in ns on iOS and elapsedRealtimeNanos on Android
     */
    public static long getClockNanos() {
        return getClockNanosNative();
    }

    // iOS only
    private static CompletableFuture<Boolean> request(boolean microphone) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        List<CompletableFuture<Boolean>> requests = microphone ? microphoneRequests : cameraRequests;
        synchronized (requests) {
            requests.add(result);
        }
        requestNative(microphone);
        return result;
    }

    // Upcall on the OS's thread for the camera, which the natives attach to the image
    private static void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio) {
        RecordingListener current = recordingListener;
        if (current == null) {
            return;
        }
        try {
            current.onStarted(width, height, fps, rotationDegrees, audio);
        } catch (Throwable t) {
            // the OS's thread has no Java frame below to catch it
            t.printStackTrace();
        }
    }

    // Upcall on the OS's thread for the camera, once per frame in the file
    private static void onFrame(long nanos) {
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
    private static void onFailed(String reason) {
        Consumer<String> current = failureListener;
        if (current == null) {
            return;
        }
        try {
            current.accept(reason);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    // Upcall of iOS, once per requestNative: on the caller's thread when the user decided before
    private static void onRequestAnswered(boolean microphone, boolean granted) {
        List<CompletableFuture<Boolean>> requests = microphone ? microphoneRequests : cameraRequests;
        List<CompletableFuture<Boolean>> answered;
        synchronized (requests) {
            answered = new ArrayList<>(requests);
            requests.clear();
        }
        for (CompletableFuture<Boolean> request : answered) {
            request.complete(granted);
        }
    }

    // see src/main/native/android/mobile_camera.c and ios/mobile_camera.m
    private static native boolean isAvailableNative();

    private static native void startNative();

    private static native void stopNative();

    private static native void setPreviewBoundsNative(double x, double y, double width, double height);

    // Answers with onStarted once the first frame is written, then onFrame per frame
    private static native void startRecordingNative(String path, int fps, boolean audio);

    // Blocks until the file is complete
    private static native void stopRecordingNative();

    private static native long getClockNanosNative();

    // iOS only: answers with onRequestAnswered
    private static native void requestNative(boolean microphone);

    private MobileCamera() {
    }

    private static final String CAMERA = "android.permission.CAMERA";
    private static final String RECORD_AUDIO = "android.permission.RECORD_AUDIO";
    private static final List<CompletableFuture<Boolean>> cameraRequests = new ArrayList<>();
    private static final List<CompletableFuture<Boolean>> microphoneRequests = new ArrayList<>();
    private static volatile RecordingListener recordingListener;
    private static final Frame frame = new Frame(); // the camera's thread
    private static volatile Consumer<String> failureListener;

}
