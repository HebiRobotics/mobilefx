package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.audio.AudioFormat;
import us.hebi.mobile.audio.MobileAudio;
import us.hebi.mobile.audio.MobileAudio.FormatListener;

import java.nio.ShortBuffer;

/**
 * MobileAudio: asks for the microphone, starts 48 kHz mono on a reader thread and shows the
 * frames, the peak level, the dropped frames and the format. The capture stops when the page
 * leaves the scene.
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

        said.setWrapText(true);
        said.setText((MobileAudio.isAvailable() ? "microphone available" : "microphone not available")
                + ", permission " + MobileAudio.checkPermission());
        getChildren().addAll(new FlowPane(12, 12, ask, start, stop), said);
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
        MobileAudio.addListener(changed, Platform::runLater);
        reader = new Thread(this::read, "services-audio");
        reader.setDaemon(true);
        reader.start();
    }

    private void stop() {
        if (reader != null) {
            reader.interrupt();
            reader = null;
        }
        MobileAudio.removeListener(changed);
        MobileAudio.stop();
    }

    // The reader thread, which shows about every second what came, until the capture stops
    private void read() {
        ShortBuffer samples = ShortBuffer.allocate(4800);
        long frames = 0;
        int peak = 0;
        long shown = System.nanoTime();
        while (!Thread.currentThread().isInterrupted() && MobileAudio.getFormat() != null) {
            samples.clear();
            int count = MobileAudio.read(samples, 100_000_000L);
            for (int i = 0; i < count; i++) {
                peak = Math.max(peak, Math.abs(samples.get(i)));
            }
            frames += count;
            if (System.nanoTime() - shown > 1_000_000_000L) {
                String text = frames + " frames, peak " + peak + ", dropped " + MobileAudio.getDroppedFrames()
                        + ", " + MobileAudio.getFormat();
                Platform.runLater(() -> say(text));
                shown = System.nanoTime();
                peak = 0;
            }
        }
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private final FormatListener changed = format -> say("the system changed the capture to " + format);
    private Thread reader;

}
