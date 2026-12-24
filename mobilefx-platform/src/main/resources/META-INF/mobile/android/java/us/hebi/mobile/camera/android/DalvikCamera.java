package us.hebi.mobile.camera.android;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.ExifInterface;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaCodec;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.util.Range;
import android.util.Size;
import android.view.Display;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import us.hebi.mobile.platform.android.MobileHost;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The Android API calls of MobileCamera, called by the image through JNI (mobile_camera.c). Videos are recorded with
 * Camera2 and a MediaRecorder on a persistent surface (H.264 mp4, with AAC from the microphone if requested), and
 * nativeFrame passes on the SENSOR_TIMESTAMP of every frame that was sent to the recorder. The preview is a
 * SurfaceTexture that is shown by a TextureView in a NativeViewHandle.
 * <p>
 * The camera calls run on a separate thread, and the views on the UI thread. The structure follows the Camera2Video
 * sample from Google.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public final class DalvikCamera {

    // FEATURE_CAMERA is the camera facing away from the screen
    static boolean isAvailable(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA);
    }

    // The camera belongs to the activity it started in and stops when that activity is destroyed. Returns false
    // without an activity
    static boolean start() {
        Activity activity = MobileHost.getCurrentActivity();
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
        final Surface surface = new Surface(getTexture());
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

    // Creates a view that shows the shared texture and returns the id for a NativeViewHandle in the image
    static int createPreview() {
        return MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                return new PreviewView(activity);
            }
        }, null);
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
     * Without the microphone permission the video has no audio, and nativeStarted says so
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
     * Blocks until the file is complete, but at most 5 s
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

    // False without a running camera, otherwise nativeStill answers on the camera thread
    static boolean takeStill(final String path, final long request) {
        final DalvikCamera camera = instance;
        if (camera == null) {
            return false;
        }
        camera.handler.post(new Runnable() {
            @Override
            public void run() {
                camera.captureStill(path, request);
            }
        });
        return true;
    }

    private DalvikCamera(Activity activity) {
        this.activity = activity;
        this.cameras = (CameraManager) activity.getSystemService(Context.CAMERA_SERVICE);
        HandlerThread thread = new HandlerThread("mobile-camera");
        thread.start();
        this.handler = new Handler(thread.getLooper());
    }

    // The preview stream of the camera. It is created on the first thread that needs it, and it outlives the cameras
    // and the views that show it
    private static synchronized SurfaceTexture getTexture() {
        if (texture == null) {
            texture = new SurfaceTexture(false);
            texture.setDefaultBufferSize(WIDTH, HEIGHT);
        }
        return texture;
    }

    /* UI thread */

    // Shows the shared texture for the rotation of the display, with the whole frame letterboxed or cropped to fill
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
            if (getSurfaceTexture() != getTexture()) {
                setSurfaceTexture(getTexture());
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
                setTransform(computePreviewTransform(getWidth(), getHeight(), display.getRotation(), previewFill));
            }
        }

    }

    // Shows the whole frame letterboxed (aspect fit), or crops it at the center to fill the view (aspect fill). The
    // SurfaceTexture is upright in portrait, but it is stretched to the view and not rotated for the display. Based on
    // Camera2Basic from Google, which always fills.
    private static Matrix computePreviewTransform(int width, int height, int rotation, boolean fill) {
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

    private int getDisplayRotation() {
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
                    stillSize = findLargestStillSize(characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP));
                    Log.i(TAG, "camera " + id + " sensor orientation " + sensorOrientation
                            + ", timestamp source " + (realtimeTimestamps ? "REALTIME" : "UNKNOWN"));
                    cameras.openCamera(id, deviceCallback, handler);
                    opening = true;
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
            opening = false;
            if (instance != DalvikCamera.this) {
                opened.close();
                return;
            }
            device = opened;
            createSession();
        }

        @Override
        public void onDisconnected(CameraDevice disconnected) {
            opening = false;
            disconnected.close();
            device = null;
            session = null; // closed with its device
            failPendingStills();
            interrupted = true;
            if (instance == DalvikCamera.this) {
                nativeFailed("camera-interrupted");
            }
        }

        @Override
        public void onError(CameraDevice failed, int error) {
            opening = false;
            failed.close();
            device = null;
            session = null;
            failPendingStills();
            // another client took the camera, or the system blocks it in the background
            interrupted = error == ERROR_CAMERA_IN_USE || error == ERROR_MAX_CAMERAS_IN_USE || error == ERROR_CAMERA_DISABLED;
            fail("device error", error);
        }

        // the last notification of a stopped camera, so the thread can quit afterwards
        @Override
        public void onClosed(CameraDevice closed) {
            if (instance != DalvikCamera.this) {
                handler.getLooper().quitSafely();
            }
        }

    };

    // The recorder surface is persistent, so one session serves the preview and the recording, and a reopened camera
    // can use the same surface again. The surface takes its size from a recorder that was prepared once.
    private void createSession() {
        try {
            if (recorderSurface == null) {
                recorderSurface = MediaCodec.createPersistentInputSurface();
                File dummy = new File(activity.getCacheDir(), "camera-prepare.mp4");
                MediaRecorder prepared = createRecorder(dummy.getAbsolutePath(), 30, 0, false);
                prepared.release();
                dummy.delete();
            }
            getTexture().setDefaultBufferSize(WIDTH, HEIGHT); // a TextureView sets its own size on it
            configureSession(stillSize);
        } catch (Exception e) {
            Log.e(TAG, "could not create the session", e);
            fail("session", -4);
        }
    }

    // Falls back to stills of the video size if the camera does not accept a session with larger ones
    private void configureSession(final Size still) throws CameraAccessException {
        stillReader = ImageReader.newInstance(still.getWidth(), still.getHeight(), ImageFormat.JPEG, 2);
        stillReader.setOnImageAvailableListener(stillListener, handler);
        device.createCaptureSession(Arrays.asList(previewSurface, recorderSurface, stillReader.getSurface()),
                new CameraCaptureSession.StateCallback() {
            @Override
            public void onConfigured(CameraCaptureSession configured) {
                // The camera stopped in the meantime. A session that is not closed would post to the finished thread
                // when it is finalized
                if (device == null) {
                    configured.close();
                    return;
                }
                session = configured;
                startRepeatingRequest(false, 30);
            }

            @Override
            public void onConfigureFailed(CameraCaptureSession failed) {
                if (stillReader != null) {
                    stillReader.close();
                    stillReader = null;
                }
                if (still.getWidth() == WIDTH && still.getHeight() == HEIGHT || device == null) {
                    fail("session configuration", -3);
                    return;
                }
                Log.w(TAG, "no session with " + still + " stills, trying " + WIDTH + "x" + HEIGHT);
                try {
                    configureSession(new Size(WIDTH, HEIGHT));
                } catch (Exception e) {
                    Log.e(TAG, "could not create the session", e);
                    fail("session", -4);
                }
            }
        }, handler);
    }

    // The largest JPEG size up to 3840x2160 with the aspect ratio of the video, or the video size if there is none
    private static Size findLargestStillSize(StreamConfigurationMap map) {
        Size largest = new Size(WIDTH, HEIGHT);
        Size[] sizes = map == null ? null : map.getOutputSizes(ImageFormat.JPEG);
        if (sizes == null) {
            return largest;
        }
        for (Size size : sizes) {
            boolean aspect = (long) size.getWidth() * HEIGHT == (long) size.getHeight() * WIDTH;
            if (aspect && size.getWidth() <= MAX_STILL_WIDTH && size.getWidth() > largest.getWidth()) {
                largest = size;
            }
        }
        return largest;
    }

    private MediaRecorder createRecorder(String path, int fps, int orientationHint, boolean audio) throws Exception {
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
    private int startRepeatingRequest(boolean record, int fps) {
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
        // the clockwise rotation from the sensor of the back camera to the display, which players should apply
        int rotation = (sensorOrientation - 90 * getDisplayRotation() + 360) % 360;
        try {
            recorder = createRecorder(path, fps, rotation, audio);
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
        recordSequence = startRepeatingRequest(true, fps);
    }

    private void captureStill(String path, long request) {
        if (session == null || stillReader == null) {
            nativeStill(request, "not running");
            return;
        }
        try {
            CaptureRequest.Builder still = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            still.addTarget(previewSurface); // or the preview stalls
            still.addTarget(stillReader.getSurface());
            // clockwise from the sensor to the display, as for a recording
            still.set(CaptureRequest.JPEG_ORIENTATION, (sensorOrientation - 90 * getDisplayRotation() + 360) % 360);
            still.set(CaptureRequest.JPEG_QUALITY, (byte) JPEG_QUALITY);
            still.setTag(STILL);
            session.capture(still.build(), captureCallback, handler);
        } catch (CameraAccessException | IllegalStateException e) {
            Log.e(TAG, "could not capture a still", e);
            nativeStill(request, e.toString());
            return;
        }
        stills.add(new PendingStill(path, request));
    }

    // The images of the reader arrive in the order of the captures
    private final ImageReader.OnImageAvailableListener stillListener = new ImageReader.OnImageAvailableListener() {
        @Override
        public void onImageAvailable(ImageReader reader) {
            Image image = reader.acquireNextImage();
            if (image == null) {
                return;
            }
            PendingStill still = stills.poll();
            if (still == null) {
                image.close();
                return;
            }
            String error = null;
            try {
                writeJpeg(takeBytes(image), still.path);
            } catch (Throwable e) {
                Log.e(TAG, "could not write the still", e);
                error = e.toString();
            }
            nativeStill(still.request, error);
        }
    };

    // Closes the image right away, so the reader can take the next still while this one is rotated
    private static byte[] takeBytes(Image image) {
        try {
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            return bytes;
        } finally {
            image.close();
        }
    }

    // Writes upright pixels with a normal orientation tag, since viewers such as JavaFX's Image ignore the tag.
    // Mirrored tags stay as they are, but Camera2 does not set them
    private static void writeJpeg(byte[] bytes, String path) throws IOException {
        ExifInterface exif = new ExifInterface(new ByteArrayInputStream(bytes));
        int degrees = getTaggedRotation(exif);
        Bitmap upright = degrees == 0 ? null : rotate(bytes, degrees);
        if (upright == null) {
            try (FileOutputStream out = new FileOutputStream(path)) {
                out.write(bytes);
            }
            return;
        }
        int width = upright.getWidth();
        int height = upright.getHeight();
        try (FileOutputStream out = new FileOutputStream(path)) {
            if (!upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                throw new IOException("could not encode the still");
            }
        } finally {
            upright.recycle();
        }
        try {
            copyExif(exif, path, width, height);
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "kept the still without its EXIF tags: " + e);
        }
    }

    // Clockwise degrees of the EXIF orientation, which Camera2 may set instead of turning the pixels
    private static int getTaggedRotation(ExifInterface exif) {
        switch (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                return 90;
            case ExifInterface.ORIENTATION_ROTATE_180:
                return 180;
            case ExifInterface.ORIENTATION_ROTATE_270:
                return 270;
            default:
                return 0;
        }
    }

    // Bitmap.compress writes no EXIF, so this copies the tags of the original to the turned still, with a normal
    // orientation
    private static void copyExif(ExifInterface original, String path, int width, int height) throws IOException {
        ExifInterface written = new ExifInterface(path);
        for (String tag : KEPT_EXIF_TAGS) {
            String value = original.getAttribute(tag);
            if (value != null) {
                written.setAttribute(tag, value);
            }
        }
        written.setAttribute(ExifInterface.TAG_ORIENTATION, String.valueOf(ExifInterface.ORIENTATION_NORMAL));
        if (original.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION) != null) {
            written.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, String.valueOf(width));
        }
        if (original.getAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION) != null) {
            written.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, String.valueOf(height));
        }
        written.saveAttributes();
    }

    private static Bitmap rotate(byte[] jpeg, int degrees) throws IOException {
        Bitmap sensor = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        if (sensor == null) {
            throw new IOException("could not decode the still");
        }
        Bitmap upright = null;
        try {
            Matrix matrix = new Matrix();
            matrix.postRotate(degrees);
            upright = Bitmap.createBitmap(sensor, 0, 0, sensor.getWidth(), sensor.getHeight(), matrix, false);
            return upright;
        } finally {
            if (upright != sensor) {
                sensor.recycle();
            }
        }
    }

    private static final class PendingStill {

        PendingStill(String path, long request) {
            this.path = path;
            this.request = request;
        }

        final String path;
        final long request;

    }

    private void stopRecorder(final CountDownLatch done) {
        if (recorder == null) {
            done.countDown();
            return;
        }
        if (session == null) { // the camera was taken, no captures reach the encoder
            stopped = done;
            finishRecorder.run();
            return;
        }
        // The captures in flight still reach the encoder. The recorder stops once the camera reports the last capture
        // (onCaptureSequenceCompleted), or after a timeout
        stopped = done;
        startRepeatingRequest(false, videoFps);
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
            nativeFrame(timestamp, realtimeTimestamps ? 0 : 1);
        }

        // the reader gets no image for a still that failed without one, so the failure is reported here
        @Override
        public void onCaptureFailed(CameraCaptureSession session, CaptureRequest request, CaptureFailure failure) {
            if (request.getTag() != STILL || failure.wasImageCaptured()) {
                return;
            }
            PendingStill still = stills.poll();
            if (still != null) {
                nativeStill(still.request, "capture failed (" + failure.getReason() + ")");
            }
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
        boolean notifies = device != null || opening; // in that case onClosed of the device quits the thread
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
        if (stillReader != null) {
            stillReader.close();
            stillReader = null;
        }
        for (PendingStill still : stills) {
            nativeStill(still.request, "not running");
        }
        stills.clear();
        if (recorderSurface != null) {
            recorderSurface.release();
            recorderSurface = null;
        }
        if (previewSurface != null) {
            previewSurface.release();
            previewSurface = null;
        }
        if (!notifies) {
            handler.getLooper().quitSafely();
        }
    }

    // Opens the device and session of an interrupted camera again, on the same preview surface. A
    // recording that was running gets no more frames and still needs stopRecording()
    private void reopen() {
        if (!interrupted || instance != this) {
            return;
        }
        interrupted = false;
        open(previewSurface);
    }

    // The stills of a gone device fail at once, and a reopened device gets a new reader
    private void failPendingStills() {
        if (stillReader != null) {
            stillReader.close();
            stillReader = null;
        }
        for (PendingStill still : stills) {
            nativeStill(still.request, "not running");
        }
        stills.clear();
    }

    // An interrupted camera opens again when its activity resumes, since iOS also resumes the camera automatically. A
    // recreated activity starts without the preview, so the image gets a failure and can start the camera again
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
            if (resumed == activity && instance == DalvikCamera.this) {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        reopen();
                    }
                });
            }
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
        if (instance == this) { // late callbacks of a stopped camera report nothing
            nativeFailed("camera-error " + code);
        }
    }

    private static boolean isGranted(Activity activity, String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    // Call MobileCamera.onStarted, onFrame, onFailed, and onStill in the image (mobile_camera.c)
    private static native void nativeStarted(int width, int height, int fps, int rotationDegrees, boolean audio);

    private static native void nativeFrame(long timestampNanos, int source);

    private static native void nativeFailed(String reason);

    private static native void nativeStill(long request, String error);

    private final Activity activity;
    private final CameraManager cameras;
    private final Handler handler;

    // camera thread
    private Surface previewSurface;
    private Surface recorderSurface;
    private CameraDevice device;
    private boolean opening; // openCamera called, no onOpened or onError yet
    private boolean interrupted; // the system took the device, reopen() on the next resume
    private CameraCaptureSession session;
    private MediaRecorder recorder;
    private int sensorOrientation;
    private boolean realtimeTimestamps;
    private boolean firstFrame;
    private int videoFps;
    private int videoRotation;
    private boolean videoAudio;
    private int recordSequence = -1;
    private CountDownLatch stopped;
    private Size stillSize;
    private ImageReader stillReader;
    private final ArrayDeque<PendingStill> stills = new ArrayDeque<PendingStill>(); // captured, waiting for their image

    private static volatile DalvikCamera instance;
    private static SurfaceTexture texture; // texture()
    private static volatile boolean previewFill; // setPreviewFill()
    private static PreviewView previewView; // UI thread, the attached one

    private static final String TAG = "mobile-camera";
    private static final Object RECORD = "record";
    private static final Object STILL = "still";
    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;
    private static final int MAX_STILL_WIDTH = 3840; // 4K UHD
    private static final int JPEG_QUALITY = 95; // [0-100] also when a still is turned upright
    private static final int BIT_RATE = 8_000_000; // [bit/s] ~60 MB per minute
    private static final int AUDIO_BIT_RATE = 64_000; // [bit/s] mono speech
    private static final int AUDIO_SAMPLE_RATE = 48_000; // [Hz]
    private static final long MAX_FILE_BYTES = 2_000_000_000L;
    private static final long STOP_TIMEOUT_MILLIS = 5000;
    private static final long DRAIN_TIMEOUT_MILLIS = 1000;

    // The tags for the capture time, the camera, and GPS that a rotated still keeps. Tags about the layout of the JPEG
    // are left out. ExifInterface passes ExposureTime, FNumber, DigitalZoomRatio, and SubjectDistance as decimals and
    // truncates them to x/10000 on the copy, so 1/8000 s comes out as 1/10000 s
    private static final String[] KEPT_EXIF_TAGS = {
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_SOFTWARE,
            ExifInterface.TAG_IMAGE_UNIQUE_ID,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_APERTURE_VALUE,
            ExifInterface.TAG_MAX_APERTURE_VALUE,
            ExifInterface.TAG_SHUTTER_SPEED_VALUE,
            ExifInterface.TAG_BRIGHTNESS_VALUE,
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
            ExifInterface.TAG_EXPOSURE_PROGRAM,
            ExifInterface.TAG_EXPOSURE_MODE,
            ExifInterface.TAG_ISO_SPEED_RATINGS,
            ExifInterface.TAG_METERING_MODE,
            ExifInterface.TAG_LIGHT_SOURCE,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
            ExifInterface.TAG_SCENE_CAPTURE_TYPE,
            ExifInterface.TAG_SENSING_METHOD,
            ExifInterface.TAG_SUBJECT_DISTANCE,
            ExifInterface.TAG_SUBJECT_DISTANCE_RANGE,
            ExifInterface.TAG_COLOR_SPACE,
            ExifInterface.TAG_GPS_VERSION_ID,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_GPS_IMG_DIRECTION,
            ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
            ExifInterface.TAG_GPS_SPEED,
            ExifInterface.TAG_GPS_SPEED_REF,
            ExifInterface.TAG_GPS_DOP,
    };

}
