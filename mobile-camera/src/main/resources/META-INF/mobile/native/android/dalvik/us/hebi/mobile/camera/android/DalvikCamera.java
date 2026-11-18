package us.hebi.mobile.camera.android;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.media.MediaCodec;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.Range;
import android.view.Display;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import us.hebi.mobile.platform.android.MobileHost;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.io.File;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The Android API calls of MobileCamera, called by the image through JNI (mobile_camera.c):
 * Camera2 with a MediaRecorder on a persistent surface (H.264 mp4, AAC from the microphone when
 * asked for), the SENSOR_TIMESTAMP of every frame sent to the recorder through nativeFrame, and a
 * SurfaceTexture for the preview, which a TextureView in a NativeViewHandle shows. Camera work runs
 * on its own thread, views on the UI thread. The structure follows Google's Camera2Video sample.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class DalvikCamera {

    // FEATURE_CAMERA is the camera facing away from the screen
    static boolean isAvailable(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA);
    }

    // The camera stays with the activity it started in, whose end stops it. False without one
    static boolean start() {
        Activity activity = MobileHost.current();
        if (activity == null) {
            Log.e(TAG, "no activity to run the camera in");
            return false;
        }
        if (instance != null) {
            return true;
        }
        final DalvikCamera camera = new DalvikCamera(activity);
        instance = camera;
        activity.getApplication().registerActivityLifecycleCallbacks(camera.lifecycle);
        // the camera streams into the texture whether or not a preview shows it
        final Surface surface = new Surface(texture());
        camera.handler.post(new Runnable() {
            @Override
            public void run() {
                camera.open(surface);
            }
        });
        return true;
    }

    static void stop() {
        final DalvikCamera camera = instance;
        if (camera == null) {
            return;
        }
        instance = null;
        camera.activity.getApplication().unregisterActivityLifecycleCallbacks(camera.lifecycle);
        camera.handler.post(new Runnable() {
            @Override
            public void run() {
                camera.close();
            }
        });
    }

    // A new preview view of the shared texture, the id of its NativeViewHandle in the image
    static int preview() {
        return MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                return new PreviewView(activity);
            }
        });
    }

    // Fill or fit for the shown preview and every later one
    static void setPreviewFill(boolean fill) {
        previewFill = fill;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                if (previewView != null) {
                    previewView.updateTransform();
                }
            }
        });
    }

    /**
     * Without the microphone permission the video has no audio, nativeStarted says so
     *
     * @return false without a running camera
     */
    static boolean startRecording(final String path, final int fps, boolean audio) {
        final DalvikCamera camera = instance;
        if (camera == null) {
            return false;
        }
        final boolean withAudio = audio && isGranted(camera.activity, Manifest.permission.RECORD_AUDIO);
        camera.handler.post(new Runnable() {
            @Override
            public void run() {
                camera.startRecorder(path, fps, withAudio);
            }
        });
        return true;
    }

    /**
     * Blocks until the file is complete
     */
    static void stopRecording() {
        final DalvikCamera camera = instance;
        if (camera == null) {
            return;
        }
        final CountDownLatch done = new CountDownLatch(1);
        camera.handler.post(new Runnable() {
            @Override
            public void run() {
                camera.stopRecorder(done);
            }
        });
        try {
            if (!done.await(STOP_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                Log.e(TAG, "the recorder did not stop in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private DalvikCamera(Activity activity) {
        this.activity = activity;
        this.cameras = (CameraManager) activity.getSystemService(Context.CAMERA_SERVICE);
        HandlerThread thread = new HandlerThread("mobile-camera");
        thread.start();
        this.handler = new Handler(thread.getLooper());
    }

    // The camera's preview stream, created on the first thread that needs it, which outlives the
    // cameras and the views that show it
    private static synchronized SurfaceTexture texture() {
        if (texture == null) {
            texture = new SurfaceTexture(false);
            texture.setDefaultBufferSize(WIDTH, HEIGHT);
        }
        return texture;
    }

    /* UI thread */

    // Shows the shared texture, the whole frame letterboxed or cropped to fill, for the display's
    // rotation
    private static final class PreviewView extends TextureView {

        PreviewView(Context context) {
            super(context);
            setClickable(false);
            setFocusable(false);
            setSurfaceTextureListener(new SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                }

                @Override
                public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
                }

                @Override
                public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                    return false; // the texture outlives the view
                }

                @Override
                public void onSurfaceTextureUpdated(SurfaceTexture texture) {
                }
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (getSurfaceTexture() != texture()) {
                setSurfaceTexture(texture());
            }
            previewView = this;
        }

        @Override
        protected void onDetachedFromWindow() {
            if (previewView == this) {
                previewView = null;
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            updateTransform();
        }

        void updateTransform() {
            Display display = getDisplay();
            if (getWidth() > 0 && getHeight() > 0 && display != null) {
                setTransform(previewTransform(getWidth(), getHeight(), display.getRotation(), previewFill));
            }
        }

    }

    // Aspect fit of the camera image, the whole frame letterboxed, or with fill aspect fill, cropped at
    // the center. The SurfaceTexture shows it upright for portrait but stretched to the view, and not
    // rotated for the display. After Google's Camera2Basic, which fills.
    private static Matrix previewTransform(int width, int height, int rotation, boolean fill) {
        Matrix matrix = new Matrix();
        float cx = width / 2f;
        float cy = height / 2f;
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            RectF view = new RectF(0, 0, width, height);
            RectF buffer = new RectF(0, 0, HEIGHT, WIDTH);
            buffer.offset(cx - buffer.centerX(), cy - buffer.centerY());
            matrix.setRectToRect(view, buffer, Matrix.ScaleToFit.FILL);
            float byHeight = (float) height / HEIGHT;
            float byWidth = (float) width / WIDTH;
            float scale = fill ? Math.max(byHeight, byWidth) : Math.min(byHeight, byWidth);
            matrix.postScale(scale, scale, cx, cy);
            matrix.postRotate(90 * (rotation - 2), cx, cy);
        } else {
            float byWidth = (float) width / HEIGHT;
            float byHeight = (float) height / WIDTH;
            float scale = fill ? Math.max(byWidth, byHeight) : Math.min(byWidth, byHeight);
            matrix.setScale(HEIGHT * scale / width, WIDTH * scale / height, cx, cy);
            if (rotation == Surface.ROTATION_180) {
                matrix.postRotate(180, cx, cy);
            }
        }
        return matrix;
    }

    private int displayRotation() {
        return activity.getWindowManager().getDefaultDisplay().getRotation();
    }

    /* Camera thread */

    private void open(Surface previewSurface) {
        if (instance != this) {
            previewSurface.release();
            return;
        }
        this.previewSurface = previewSurface;
        try {
            for (String id : cameras.getCameraIdList()) {
                CameraCharacteristics characteristics = cameras.getCameraCharacteristics(id);
                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
                    Integer source = characteristics.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE);
                    realtimeTimestamps = source != null && source == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME;
                    Log.i(TAG, "camera " + id + " sensor orientation " + sensorOrientation
                            + ", timestamp source " + (realtimeTimestamps ? "REALTIME" : "UNKNOWN"));
                    cameras.openCamera(id, deviceCallback, handler);
                    return;
                }
            }
            fail("no back camera", -1);
        } catch (CameraAccessException | SecurityException e) {
            Log.e(TAG, "could not open the camera", e);
            fail("open", -2);
        }
    }

    private final CameraDevice.StateCallback deviceCallback = new CameraDevice.StateCallback() {

        @Override
        public void onOpened(CameraDevice opened) {
            if (instance != DalvikCamera.this) {
                opened.close();
                return;
            }
            device = opened;
            createSession();
        }

        @Override
        public void onDisconnected(CameraDevice disconnected) {
            disconnected.close();
            device = null;
            nativeFailed("camera-interrupted");
        }

        @Override
        public void onError(CameraDevice failed, int error) {
            failed.close();
            device = null;
            fail("device error", error);
        }

    };

    // The recorder surface is persistent so that one session serves preview and recording. It
    // takes its size from a recorder that was prepared once.
    private void createSession() {
        try {
            recorderSurface = MediaCodec.createPersistentInputSurface();
            File dummy = new File(activity.getCacheDir(), "camera-prepare.mp4");
            MediaRecorder prepared = newRecorder(dummy.getAbsolutePath(), 30, 0, false);
            prepared.release();
            dummy.delete();
            texture().setDefaultBufferSize(WIDTH, HEIGHT); // a TextureView sets its own size on it
            device.createCaptureSession(Arrays.asList(previewSurface, recorderSurface), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession configured) {
                    session = configured;
                    repeat(false, 30);
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession failed) {
                    fail("session configuration", -3);
                }
            }, handler);
        } catch (Exception e) {
            Log.e(TAG, "could not create the session", e);
            fail("session", -4);
        }
    }

    private MediaRecorder newRecorder(String path, int fps, int orientationHint, boolean audio) throws Exception {
        MediaRecorder recorder = new MediaRecorder();
        if (audio) {
            // CAMCORDER is the microphone that points like the camera, where there are several
            recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
        }
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        if (audio) {
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(1);
            recorder.setAudioSamplingRate(AUDIO_SAMPLE_RATE);
            recorder.setAudioEncodingBitRate(AUDIO_BIT_RATE);
        }
        recorder.setOutputFile(path);
        recorder.setVideoEncodingBitRate(BIT_RATE);
        recorder.setVideoFrameRate(fps);
        recorder.setVideoSize(WIDTH, HEIGHT);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setInputSurface(recorderSurface);
        recorder.setOrientationHint(orientationHint);
        recorder.setMaxFileSize(MAX_FILE_BYTES);
        recorder.prepare();
        return recorder;
    }

    // Returns the sequence id, -1 when it failed
    private int repeat(boolean record, int fps) {
        try {
            CaptureRequest.Builder request = device.createCaptureRequest(record
                    ? CameraDevice.TEMPLATE_RECORD : CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(previewSurface);
            if (record) {
                request.addTarget(recorderSurface);
                request.setTag(RECORD);
            }
            request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, new Range<Integer>(fps, fps));
            return session.setRepeatingRequest(request.build(), captureCallback, handler);
        } catch (CameraAccessException | IllegalStateException e) {
            Log.e(TAG, "could not set the repeating request", e);
            fail("request", -5);
            return -1;
        }
    }

    private void startRecorder(String path, int fps, boolean audio) {
        if (session == null) {
            fail("no session for a video", -6);
            return;
        }
        // clockwise from the back camera's sensor to the display, as the players should rotate it
        int rotation = (sensorOrientation - 90 * displayRotation() + 360) % 360;
        try {
            recorder = newRecorder(path, fps, rotation, audio);
            recorder.start();
        } catch (Exception e) {
            Log.e(TAG, "could not start the recorder for " + path, e);
            recorder = null;
            fail("recorder", -7);
            return;
        }
        videoFps = fps;
        videoRotation = rotation;
        videoAudio = audio;
        firstFrame = true;
        recordSequence = repeat(true, fps);
    }

    private void stopRecorder(final CountDownLatch done) {
        if (recorder == null) {
            done.countDown();
            return;
        }
        // the captures in flight still reach the encoder, the recorder stops once the camera
        // reports the last of them (onCaptureSequenceCompleted), or after a timeout
        stopped = done;
        repeat(false, videoFps);
        handler.postDelayed(finishRecorder, DRAIN_TIMEOUT_MILLIS);
    }

    private final Runnable finishRecorder = new Runnable() {
        @Override
        public void run() {
            handler.removeCallbacks(this);
            if (recorder == null) {
                return;
            }
            try {
                recorder.stop();
            } catch (RuntimeException e) {
                Log.e(TAG, "recorder stopped without frames", e);
            }
            recorder.release();
            recorder = null;
            stopped.countDown();
        }
    };

    private final CameraCaptureSession.CaptureCallback captureCallback = new CameraCaptureSession.CaptureCallback() {

        @Override
        public void onCaptureStarted(CameraCaptureSession session, CaptureRequest request, long timestamp, long frameNumber) {
            // the closest look at elapsedRealtimeNanos when the camera's own clock is unknown
            if (request.getTag() == RECORD && firstFrame && !realtimeTimestamps) {
                unknownClockOffset = SystemClock.elapsedRealtimeNanos() - timestamp;
            }
        }

        @Override
        public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request, TotalCaptureResult result) {
            if (request.getTag() != RECORD || recorder == null) {
                return;
            }
            Long timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP);
            if (timestamp == null) {
                return;
            }
            if (firstFrame) {
                firstFrame = false;
                nativeStarted(WIDTH, HEIGHT, videoFps, videoRotation, videoAudio);
            }
            nativeFrame(realtimeTimestamps ? timestamp : timestamp + unknownClockOffset);
        }

        @Override
        public void onCaptureSequenceCompleted(CameraCaptureSession session, int sequenceId, long frameNumber) {
            if (sequenceId == recordSequence && stopped != null) {
                finishRecorder.run();
            }
        }

        @Override
        public void onCaptureSequenceAborted(CameraCaptureSession session, int sequenceId) {
            onCaptureSequenceCompleted(session, sequenceId, -1);
        }

    };

    private void close() {
        if (recorder != null) {
            recorder.release();
            recorder = null;
        }
        if (session != null) {
            session.close();
            session = null;
        }
        if (device != null) {
            device.close();
            device = null;
        }
        if (recorderSurface != null) {
            recorderSurface.release();
            recorderSurface = null;
        }
        if (previewSurface != null) {
            previewSurface.release();
            previewSurface = null;
        }
        handler.getLooper().quitSafely();
    }

    // A recreated activity starts without the preview, the image hears of it and can start the camera again
    private final Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {

        @Override
        public void onActivityDestroyed(Activity destroyed) {
            if (destroyed == activity && instance == DalvikCamera.this) {
                stop();
                nativeFailed("camera-interrupted");
            }
        }

        @Override
        public void onActivityCreated(Activity created, Bundle savedInstanceState) {
        }

        @Override
        public void onActivityStarted(Activity started) {
        }

        @Override
        public void onActivityResumed(Activity resumed) {
        }

        @Override
        public void onActivityPaused(Activity paused) {
        }

        @Override
        public void onActivityStopped(Activity stopped) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity saved, Bundle outState) {
        }

    };

    private void fail(String what, int code) {
        Log.e(TAG, "camera failed: " + what + " (" + code + ")");
        nativeFailed("camera-error " + code);
    }

    private static boolean isGranted(Activity activity, String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    // Call MobileCamera.onStarted, onFrame and onFailed in the image (mobile_camera.c)
    private static native void nativeStarted(int width, int height, int fps, int rotationDegrees, boolean audio);

    private static native void nativeFrame(long nanos);

    private static native void nativeFailed(String reason);

    private final Activity activity;
    private final CameraManager cameras;
    private final Handler handler;

    // camera thread
    private Surface previewSurface;
    private Surface recorderSurface;
    private CameraDevice device;
    private CameraCaptureSession session;
    private MediaRecorder recorder;
    private int sensorOrientation;
    private boolean realtimeTimestamps;
    private long unknownClockOffset;
    private boolean firstFrame;
    private int videoFps;
    private int videoRotation;
    private boolean videoAudio;
    private int recordSequence = -1;
    private CountDownLatch stopped;

    private static volatile DalvikCamera instance;
    private static SurfaceTexture texture; // texture()
    private static volatile boolean previewFill; // setPreviewFill()
    private static PreviewView previewView; // UI thread, the attached one

    private static final String TAG = "mobile-camera";
    private static final Object RECORD = "record";
    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;
    private static final int BIT_RATE = 8_000_000; // [bit/s] ~60 MB per minute
    private static final int AUDIO_BIT_RATE = 64_000; // [bit/s] mono speech
    private static final int AUDIO_SAMPLE_RATE = 48_000; // [Hz]
    private static final long MAX_FILE_BYTES = 2_000_000_000L;
    private static final long STOP_TIMEOUT_MILLIS = 5000;
    private static final long DRAIN_TIMEOUT_MILLIS = 1000;

}
