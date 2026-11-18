package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.camera.MobileCamera.RecordingListener;
import us.hebi.mobile.platform.MobilePlatform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * mobile-camera: asks for the camera and the microphone, runs the camera with its preview on a
 * gray region of the page and records it into the temp directory's camera.mp4, with or without
 * audio, showing the count of frame times and the gap between the last two. The camera stops
 * and the file goes when the page leaves the scene.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class CameraPage extends VBox {

    CameraPage() {
        super(24);
        Button askCamera = new Button("Ask camera");
        askCamera.setOnAction(event -> MobileCamera.requestPermission().thenAcceptAsync(
                status -> say("camera " + status), Platform::runLater));
        Button askMicrophone = new Button("Ask microphone");
        askMicrophone.setOnAction(event -> MobileCamera.requestMicrophonePermission().thenAcceptAsync(
                status -> say("microphone " + status), Platform::runLater));
        Button start = new Button("Start");
        start.setOnAction(event -> {
            if (!MobileCamera.startPreview()) {
                say("camera not started, permission " + MobileCamera.checkPermission());
                return;
            }
            running = true;
            placePreview();
            MobileCamera.getPreview().setShown(true);
            say("camera started");
        });
        Button stop = new Button("Stop");
        stop.setOnAction(event -> {
            running = false;
            MobileCamera.stopRecording();
            MobileCamera.stopPreview();
            MobileCamera.getPreview().setShown(false);
            say("camera stopped");
        });
        Button record = new Button("Record");
        record.setOnAction(event -> record(false));
        Button recordAudio = new Button("Record with audio");
        recordAudio.setOnAction(event -> record(true));
        Button stopRecording = new Button("Stop recording");
        stopRecording.setOnAction(event -> {
            MobileCamera.stopRecording();
            Frames recorded = frames;
            say("recording stopped after " + recorded.count() + " frames, " + size() + (recorded.count() == 0 ? ""
                    : ", last frame " + (MobileCamera.getClockNanos() - recorded.lastNanos()) / 1_000_000 + " ms ago"));
        });

        placeholder.setMinHeight(240);
        placeholder.setStyle("-fx-background-color: gray;");
        placeholder.layoutBoundsProperty().addListener(observable -> placePreview());
        placeholder.localToSceneTransformProperty().addListener(observable -> placePreview());

        said.setWrapText(true);
        said.setText(MobileCamera.isAvailable() ? "camera available" : "camera not available");
        getChildren().addAll(new FlowPane(12, 12, askCamera, askMicrophone, start, stop, record, recordAudio, stopRecording),
                placeholder, said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                running = false;
                MobileCamera.stopRecording();
                MobileCamera.stopPreview();
                MobileCamera.getPreview().setShown(false);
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

    private void placePreview() {
        if (!running) {
            return;
        }
        Bounds bounds = placeholder.localToScene(placeholder.getLayoutBounds());
        MobileCamera.getPreview().setFrame(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
    }

    private void record(boolean audio) {
        frames = new Frames();
        MobileCamera.startRecording(file, 30, audio, frames);
        say("recording to " + file + (audio ? " with audio" : " without audio"));
    }

    private String size() {
        try {
            return Files.size(file) + " bytes";
        } catch (IOException e) {
            return "no file (" + e + ")";
        }
    }

    /**
     * The frame times of one recording. Filled on the camera's thread
     */
    private final class Frames implements RecordingListener {

        @Override
        public void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio) {
            String thread = Thread.currentThread().getName();
            Platform.runLater(() -> say("started " + width + "x" + height + " " + fps + " fps, rotation "
                    + rotationDegrees + (audio ? ", audio" : ", no audio") + ", thread " + thread));
        }

        @Override
        public synchronized void onFrame(MobileCamera.Frame frame) {
            long nanos = frame.getClockNanos();
            count++;
            long gapNanos = lastNanos == 0 ? 0 : nanos - lastNanos;
            lastNanos = nanos;
            if (shownNanos == 0) {
                shownNanos = nanos; // leaves the label to onStarted
            } else if (nanos - shownNanos >= SHOW_INTERVAL_NANOS) {
                shownNanos = nanos;
                String text = count + " frames, last gap " + gapNanos / 1_000_000 + " ms";
                Platform.runLater(() -> say(text));
            }
        }

        synchronized int count() {
            return count;
        }

        synchronized long lastNanos() {
            return lastNanos;
        }

        private int count;
        private long lastNanos;
        private long shownNanos;

    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private static final long SHOW_INTERVAL_NANOS = 500_000_000L;

    private final Path file = MobilePlatform.getTempDirectory().resolve("camera.mp4");
    private final Label said = new Label();
    private final Region placeholder = new Region();
    private final Consumer<MobileCamera.Failure> failureListener = failure -> say("camera failed: " + failure);
    private boolean running;
    private Frames frames = new Frames();

}
