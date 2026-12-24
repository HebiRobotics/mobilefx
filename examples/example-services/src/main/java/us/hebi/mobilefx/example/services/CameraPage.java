package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.camera.MobileCamera.RecordingListener;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.camera.CameraView;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Shows the calls of {@code MobileCamera}. It asks for the camera and the microphone, and shows the preview on a gray
 * region of the page. It can record into camera.mp4 in the temp directory, with or without audio. The label shows the
 * number of frames and the gap between the last two frame timestamps.
 * <p>
 * When the page leaves the scene, the camera stops, the preview closes, and the file gets deleted.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class CameraPage extends VBox {

    CameraPage() {
        super(24);
        Button askCamera = new Button("Ask camera");
        askCamera.setOnAction(event -> MobileCamera.requestPermission().thenAcceptAsync(
                status -> showResult("camera " + status), Platform::runLater));
        Button askMicrophone = new Button("Ask microphone");
        askMicrophone.setOnAction(event -> MobileCamera.requestMicrophonePermission().thenAcceptAsync(
                status -> showResult("microphone " + status), Platform::runLater));
        Button start = new Button("Start");
        start.setOnAction(event -> {
            if (!MobileCamera.startPreview()) {
                showResult("camera not started, permission " + MobileCamera.checkPermission());
                return;
            }
            preview.setVisible(true);
            showResult("camera started");
        });
        Button stop = new Button("Stop");
        stop.setOnAction(event -> {
            MobileCamera.stopRecording();
            MobileCamera.stopPreview();
            preview.setVisible(false);
            showResult("camera stopped");
        });
        Button record = new Button("Record");
        record.setOnAction(event -> record(false));
        Button recordAudio = new Button("Record with audio");
        recordAudio.setOnAction(event -> record(true));
        Button stopRecording = new Button("Stop recording");
        stopRecording.setOnAction(event -> {
            MobileCamera.stopRecording();
            FrameStats recorded = frames;
            MobileCamera.TimestampSource source = recorded.getTimestampSource();
            showResult("recording stopped after " + recorded.getFrameCount() + " frames, " + describeSize()
                    + (source == null ? "" : ", timestamps from " + source)
                    + (source != MobileCamera.TimestampSource.CLOCK ? ""
                    : ", last frame " + (MobilePlatform.clockNanos() - recorded.getLastTimestampNanos()) / 1_000_000 + " ms ago"));
        });

        placeholder.setMinHeight(240);
        placeholder.setStyle("-fx-background-color: gray;");
        preview.setVisible(false);

        said.setWrapText(true);
        said.setText(MobileCamera.isAvailable() ? "camera available" : "camera not available");
        getChildren().addAll(new FlowPane(12, 12, askCamera, askMicrophone, start, stop, record, recordAudio, stopRecording),
                new StackPane(placeholder, preview), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                MobileCamera.stopRecording();
                MobileCamera.stopPreview();
                preview.close();
                MobileCamera.removeFailureListener(failureListener);
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    System.out.println("services: could not remove " + file + ": " + e);
                }
            } else {
                MobileCamera.addFailureListener(failureListener, Platform::runLater);
            }
        });
    }

    private void record(boolean audio) {
        frames = new FrameStats();
        MobileCamera.startRecording(file, 30, audio, frames);
        showResult("recording to " + file + (audio ? " with audio" : " without audio"));
    }

    private String describeSize() {
        try {
            return Files.size(file) + " bytes";
        } catch (IOException e) {
            return "no file (" + e + ")";
        }
    }

    /**
     * The frame timestamps of a single recording, added on the camera thread
     */
    private final class FrameStats implements RecordingListener {

        @Override
        public void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio) {
            String thread = Thread.currentThread().getName();
            Platform.runLater(() -> showResult("started " + width + "x" + height + " " + fps + " fps, rotation "
                    + rotationDegrees + (audio ? ", audio" : ", no audio") + ", thread " + thread));
        }

        @Override
        public synchronized void onFrame(MobileCamera.Frame frame) {
            long nanos = frame.getTimestampNanos();
            source = frame.getTimestampSource();
            count++;
            long gapNanos = lastNanos == 0 ? 0 : nanos - lastNanos;
            lastNanos = nanos;
            if (shownNanos == 0) {
                shownNanos = nanos; // the label still shows the text from onStarted
            } else if (nanos - shownNanos >= SHOW_INTERVAL_NANOS) {
                shownNanos = nanos;
                String text = count + " frames, last gap " + gapNanos / 1_000_000 + " ms";
                Platform.runLater(() -> showResult(text));
            }
        }

        synchronized int getFrameCount() {
            return count;
        }

        synchronized long getLastTimestampNanos() {
            return lastNanos;
        }

        synchronized MobileCamera.TimestampSource getTimestampSource() {
            return source;
        }

        private int count;
        private long lastNanos;
        private long shownNanos;
        private MobileCamera.TimestampSource source;

    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private static final long SHOW_INTERVAL_NANOS = 500_000_000L;

    private final Path file = MobilePlatform.getTempDirectory().resolve("camera.mp4");
    private final Label said = new Label();
    private final Region placeholder = new Region();
    private final CameraView preview = new CameraView();
    private final Consumer<MobileCamera.Failure> failureListener = failure -> showResult("camera failed: " + failure);
    private FrameStats frames = new FrameStats();

}
