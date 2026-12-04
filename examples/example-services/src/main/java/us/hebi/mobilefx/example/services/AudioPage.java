package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.incubator.audio.AudioFormat;
import us.hebi.mobile.incubator.audio.AudioRecording;
import us.hebi.mobile.incubator.audio.AudioRecording.Encoding;
import us.hebi.mobile.incubator.audio.MobileAudio;
import us.hebi.mobile.incubator.audio.MobileAudio.FormatListener;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;

import java.io.IOException;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * MobileAudio: asks for the microphone and starts 48 kHz mono on a reader thread. It shows the frames, the peak level,
 * the dropped frames, and the format, and meanwhile records the capture into a WAV or an AAC file. The capture stops
 * when the page leaves the scene.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
class AudioPage extends VBox {

    AudioPage() {
        super(24);
        Button ask = new Button("Ask for microphone");
        ask.setOnAction(event -> MobileAudio.requestPermission().thenAcceptAsync(
                status -> say("microphone " + status), Platform::runLater));
        Button start = new Button("Start 48 kHz");
        start.setOnAction(event -> start());
        Button stop = new Button("Stop");
        stop.setOnAction(event -> stop());
        wav.setOnAction(event -> record(Encoding.WAV, "audio.wav"));
        aac.setOnAction(event -> record(Encoding.AAC, "audio.m4a"));
        Button end = new Button("End recording");
        end.setOnAction(event -> endRecording());
        Button pause = new Button("Pause recording");
        pause.setOnAction(event -> {
            AudioRecording current = recording;
            if (current == null) {
                say("not recording");
            } else if (current.isPaused()) {
                current.resume();
                pause.setText("Pause recording");
                say("resumed");
            } else {
                current.pause();
                pause.setText("Resume recording");
                say("paused");
            }
        });

        showCapture();
        said.setWrapText(true);
        said.setText((MobileAudio.isAvailable() ? "microphone available" : "microphone not available")
                + ", permission " + MobileAudio.checkPermission());
        getChildren().addAll(new FlowPane(12, 12, ask, start, stop, wav, aac, pause, end), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stop();
            }
        });
    }

    private void start() {
        stop();
        AudioFormat format = MobileAudio.start(new AudioFormat(48_000, 1));
        if (format == null) {
            say("microphone not started, permission " + MobileAudio.checkPermission());
            return;
        }
        say("started " + format);
        showCapture();
        MobileAudio.addListener(changed, Platform::runLater);
        reader = new Thread(this::read, "services-audio");
        reader.setDaemon(true);
        reader.start();
    }

    private void stop() {
        endRecording();
        if (reader != null) {
            reader.interrupt();
            reader = null;
        }
        MobileAudio.removeListener(changed);
        MobileAudio.stop();
        showCapture();
    }

    // Record needs a running capture
    private void showCapture() {
        boolean stopped = MobileAudio.getFormat() == null;
        wav.setDisable(stopped);
        aac.setDisable(stopped);
    }

    // The reader thread, which shows about every second what came, until the capture stops
    private void read() {
        ShortBuffer samples = ShortBuffer.allocate(4800);
        long frames = 0;
        int peak = 0;
        long shown = System.nanoTime();
        while (!Thread.currentThread().isInterrupted()) {
            samples.clear();
            int count = MobileAudio.read(samples, 100, TimeUnit.MILLISECONDS);
            if (count < 0) {
                return;
            }
            for (int i = 0; i < count; i++) {
                peak = Math.max(peak, Math.abs(samples.get(i)));
            }
            frames += count;
            if (System.nanoTime() - shown > 1_000_000_000L) {
                AudioRecording recorded = recording;
                String text = frames + " frames, peak " + peak + ", dropped " + MobileAudio.getDroppedFrames()
                        + ", " + MobileAudio.getFormat() + (recorded == null ? "" : ", " + recorded.getFile().getFileName()
                        + (recorded.isRecording() ? " " : " ended at ") + recorded.getDurationNanos() / 1_000_000 + " ms");
                Platform.runLater(() -> say(text));
                shown = System.nanoTime();
                peak = 0;
            }
        }
    }

    private void record(Encoding encoding, String name) {
        endRecording();
        try {
            recording = MobileAudio.record(MobilePlatform.getTempDirectory().resolve(name), encoding);
            say("recording " + recording.getFile());
        } catch (IllegalStateException | MobileServiceException e) {
            say("not recording: " + e.getMessage());
        }
    }

    private void endRecording() {
        AudioRecording ended = recording;
        if (ended == null) {
            return;
        }
        recording = null;
        try {
            ended.close();
            say("recorded " + ended.getDurationNanos() / 1_000_000 + " ms, " + size(ended.getFile()) + " bytes, dropped "
                    + ended.getDroppedFrames() + ", " + ended.getFile());
        } catch (MobileServiceException e) {
            say("recording failed: " + e.getMessage());
        }
    }

    private static long size(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return -1;
        }
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private final Button wav = new Button("Record WAV");
    private final Button aac = new Button("Record AAC");
    private final FormatListener changed = format -> {
        say("the system changed the capture to " + format);
        showCapture();
    };
    private Thread reader;
    private volatile AudioRecording recording;

}
