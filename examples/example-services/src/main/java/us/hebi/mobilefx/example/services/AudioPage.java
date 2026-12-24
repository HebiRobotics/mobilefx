package us.hebi.mobilefx.example.services;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.incubator.audio.AudioFormat;
import us.hebi.mobile.incubator.audio.AudioRecording;
import us.hebi.mobile.incubator.audio.AudioRecording.Encoding;
import us.hebi.mobile.incubator.audio.MobileAudio;
import us.hebi.mobile.incubator.audio.MobileAudio.FormatListener;
import us.hebi.mobile.incubator.audio.SoundClip;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;

import java.io.IOException;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Shows the calls of {@code MobileAudio} and {@code SoundClip}. Everything stops when the page leaves the scene.
 * <p>
 * {@code MobileAudio} asks for the microphone and captures 48 kHz mono. A reader thread shows the number of frames, the
 * peak level, the dropped frames, and the format. The capture can also be recorded into a WAV or an AAC file.
 * <p>
 * {@code SoundClip} loads a WAV and an MP3 from the class path and shows the load times. Each sound can be played once.
 * The WAV can also be played on the left or the right, or eight times at once at rising rates. The MP3 can be played in
 * a loop. The page shows the time taken by the play calls, and 2 s later whether the clips are still playing.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
@Reachable(resources = {"tone.wav", "tone.mp3"})
class AudioPage extends VBox {

    AudioPage() {
        super(24);
        Button ask = new Button("Ask for microphone");
        ask.setOnAction(event -> MobileAudio.requestPermission().thenAcceptAsync(
                status -> showResult("microphone " + status), Platform::runLater));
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
                showResult("not recording");
            } else if (current.isPaused()) {
                current.resume();
                pause.setText("Pause recording");
                showResult("resumed");
            } else {
                current.pause();
                pause.setText("Resume recording");
                showResult("paused");
            }
        });

        updateRecordButtons();
        said.setWrapText(true);
        said.setText((MobileAudio.isAvailable() ? "microphone available" : "microphone not available")
                + ", permission " + MobileAudio.checkPermission());
        Button load = new Button("Load sounds");
        load.setOnAction(event -> loadSounds());
        Button playWav = new Button("Play WAV");
        playWav.setOnAction(event -> play("wav", wavClip, 1));
        Button playMp3 = new Button("Play MP3");
        playMp3.setOnAction(event -> play("mp3", mp3Clip, 1));
        Button left = new Button("Play left");
        left.setOnAction(event -> playPanned(-1));
        Button right = new Button("Play right");
        right.setOnAction(event -> playPanned(1));
        Button overlap = new Button("Play 8 overlapping");
        overlap.setOnAction(event -> play("wav", wavClip, 8));
        Button loop = new Button("Loop MP3");
        loop.setOnAction(event -> loop());
        Button stopSounds = new Button("Stop sounds");
        stopSounds.setOnAction(event -> stopSounds());
        played.setOnFinished(event -> showResult("2 s later: wav playing " + isPlaying(wavClip) + ", mp3 playing " + isPlaying(mp3Clip)));

        getChildren().addAll(new FlowPane(12, 12, ask, start, stop, wav, aac, pause, end),
                new FlowPane(12, 12, load, playWav, playMp3, left, right, overlap, loop, stopSounds), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stop();
                closeSounds();
            }
        });
    }

    private void loadSounds() {
        closeSounds();
        try {
            long start = System.nanoTime();
            wavClip = SoundClip.load(AudioPage.class.getResource("tone.wav"));
            long loadedWav = System.nanoTime();
            mp3Clip = SoundClip.load(AudioPage.class.getResource("tone.mp3"));
            showResult("sounds loaded, wav in " + (loadedWav - start) / 1_000_000 + " ms, mp3 in " + (System.nanoTime() - loadedWav) / 1_000_000 + " ms");
        } catch (IOException | MobileServiceException e) {
            showResult("sounds not loaded: " + e.getMessage());
        }
    }

    // each play is a little faster than the one before, so overlapping sounds can be told apart
    private void play(String name, SoundClip clip, int times) {
        if (clip == null) {
            showResult("sounds not loaded");
            return;
        }
        long start = System.nanoTime();
        for (int i = 0; i < times; i++) {
            clip.play(clip.getVolume(), 0, 1 + 0.1 * i, 0, 0);
        }
        long micros = (System.nanoTime() - start) / 1000;
        showResult(times + " " + name + " plays in " + micros + " us, playing " + clip.isPlaying());
        played.playFromStart();
    }

    private void playPanned(double pan) {
        if (wavClip == null) {
            showResult("sounds not loaded");
            return;
        }
        wavClip.play(wavClip.getVolume(), 0, 1, pan, 0);
        showResult("wav with pan " + pan + ", playing " + wavClip.isPlaying());
    }

    private void loop() {
        if (mp3Clip == null) {
            showResult("sounds not loaded");
            return;
        }
        mp3Clip.setCycleCount(SoundClip.INDEFINITE);
        mp3Clip.play();
        mp3Clip.setCycleCount(1);
        showResult("looping mp3, playing " + mp3Clip.isPlaying());
        played.playFromStart();
    }

    private void stopSounds() {
        if (wavClip != null) {
            wavClip.stop();
        }
        if (mp3Clip != null) {
            mp3Clip.stop();
        }
        showResult("stopped, wav playing " + isPlaying(wavClip) + ", mp3 playing " + isPlaying(mp3Clip));
    }

    private void closeSounds() {
        played.stop();
        if (wavClip != null) {
            wavClip.close();
            wavClip = null;
        }
        if (mp3Clip != null) {
            mp3Clip.close();
            mp3Clip = null;
        }
    }

    private static boolean isPlaying(SoundClip clip) {
        return clip != null && clip.isPlaying();
    }

    private void start() {
        stop();
        AudioFormat format = MobileAudio.start(new AudioFormat(48_000, 1));
        if (format == null) {
            showResult("microphone not started, permission " + MobileAudio.checkPermission());
            return;
        }
        showResult("started " + format);
        updateRecordButtons();
        MobileAudio.addFormatListener(changed, Platform::runLater);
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
        MobileAudio.removeFormatListener(changed);
        MobileAudio.stop();
        updateRecordButtons();
    }

    // recording needs a running capture
    private void updateRecordButtons() {
        boolean stopped = MobileAudio.getFormat() == null;
        wav.setDisable(stopped);
        aac.setDisable(stopped);
    }

    // Runs on the reader thread until the capture stops. It shows the received samples about once a second.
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
                Platform.runLater(() -> showResult(text));
                shown = System.nanoTime();
                peak = 0;
            }
        }
    }

    private void record(Encoding encoding, String name) {
        endRecording();
        try {
            recording = MobileAudio.record(MobilePlatform.getTempDirectory().resolve(name), encoding);
            showResult("recording " + recording.getFile());
        } catch (IllegalStateException | MobileServiceException e) {
            showResult("not recording: " + e.getMessage());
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
            showResult("recorded " + ended.getDurationNanos() / 1_000_000 + " ms, " + getSize(ended.getFile()) + " bytes, dropped "
                    + ended.getDroppedFrames() + ", " + ended.getFile());
        } catch (MobileServiceException e) {
            showResult("recording failed: " + e.getMessage());
        }
    }

    private static long getSize(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return -1;
        }
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private final Button wav = new Button("Record WAV");
    private final Button aac = new Button("Record AAC");
    private final FormatListener changed = format -> {
        showResult("the system changed the capture to " + format);
        updateRecordButtons();
    };
    private final PauseTransition played = new PauseTransition(Duration.seconds(2));
    private SoundClip wavClip;
    private SoundClip mp3Clip;
    private Thread reader;
    private volatile AudioRecording recording;

}
