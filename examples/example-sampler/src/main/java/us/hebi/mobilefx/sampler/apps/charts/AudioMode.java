package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.AxisMode;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.plugins.Zoomer;
import io.fair_acc.chartfx.ui.geometry.Side;
import io.fair_acc.chartfx.ui.layout.ChartPane;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.incubator.audio.AudioFormat;
import us.hebi.mobile.incubator.audio.MobileAudio;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.sampler.apps.charts.AudioDataSet.AudioWaveRenderer;

import java.nio.ShortBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.addZoomer;
import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.createCard;

/**
 * The audio mode of the Live Charts. It shows the 48 kHz waveform of the microphone above its spectrogram, or the
 * reason why there is none.
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class AudioMode extends ChartMode {

    static final int TARGET_SAMPLE_RATE = 48_000;
    static final int MAX_DRAIN = 16_384;

    /** The platform support, the permission, and the capture start of the microphone. Tests replace this. */
    interface Microphone {

        boolean isSupported();

        PermissionStatus checkPermission();

        CompletableFuture<PermissionStatus> requestPermission();

        /** Starts capture and returns the actual sample rate, 0 if unavailable */
        int start(int sampleRate);

    }

    AudioMode(Microphone microphone, BooleanSupplier shouldRun, Runnable pause) {
        this.microphone = microphone;
        this.shouldRun = shouldRun;
        this.pause = pause;
        if (microphone.isSupported()) {
            allow.setOnAction(event -> askForMicrophone());
            settings.setOnAction(event -> MobilePlatform.openAppSettings());
            missing = new EmptyState(Icons.MIC_OFF, "No access to the microphone", null);
        } else {
            missing = new EmptyState(Icons.MIC_OFF, "No microphone on the desktop", "Audio capture needs a phone.");
        }

        var audioX = new DefaultNumericAxis("Time", "s");
        // Relative to full scale and without SI prefixes for small values. chart-fx may round the tick unit past the
        // end of the range, or so close to it that the label gets clipped. This happens with three labels at a larger
        // text size on a phone. The smaller unit then shows a label on either side of 0.
        var audioY = new DefaultNumericAxis("Amplitude", "FS") {
            @Override
            public double computePreferredTickUnit(double axisLength) {
                double unit = super.computePreferredTickUnit(axisLength);
                return unit <= 0.8 * getMax() ? unit : computeTickUnit(getMax() / 2.5);
            }
        };
        audioY.setAutoRangePadding(0.05);
        audioChart = new XYChart(audioX, audioY);
        audioChart.setTitle("Microphone");
        // no legend, because there is only one series and the title already names it
        audioChart.setLegendVisible(false);
        audioChart.getRenderers().setAll(new AudioWaveRenderer(audioData));
        audioZoomer = addZoomer(audioChart, AxisMode.XY);
        spectrogramChart = spectrogram.createChart();
        spectrogramChart.setTitle("Spectrogram");
        spectrogramZoomer = addZoomer(spectrogramChart, AxisMode.XY, spectrogram::zoomOut);
        // the extra width that the other chart has beside its plot, see alignPlots
        addLeftInset(audioChart, audioLeftInset);
        addLeftInset(spectrogramChart, spectrogramLeftInset);
        audioChart.getAxesAndCanvasPane().addSide(Side.RIGHT, audioRightInset);
        spectrogram.showPreview(AudioDataSet.createPreview(Spectrogram.WINDOW), audioData.getSampleRate());

        audioCard = createCard(audioChart);
        spectrogramCard = createCard(spectrogramChart);
        column = createColumn();

        resetRow = ListItem.disclosure("Reset waveform", "Restore zoom and preview wave", this::reset);
        setControls(new ListGroup("48 kHz Audio", sourceRow, resetRow));
    }

    @Override
    Node getChart() {
        return column;
    }

    @Override
    void setSelected(boolean selected) {
        this.selected = selected;
        updateAvailable();
    }

    @Override
    void onShow() {
        if (microphone.isSupported()) {
            MobilePlatform.addAppStateListener(onAppState, Platform::runLater);
        }
        updateAvailable();
    }

    @Override
    void onHide() {
        MobilePlatform.removeAppStateListener(onAppState);
    }

    @Override
    boolean isRunning() {
        return timer != null || permissionPending;
    }

    @Override
    void start() {
        startWithPermission();
    }

    @Override
    void stop() {
        permissionPending = false;
        MobileAudio.stop();
        audioData.stop();
        spectrogram.stop();
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        updateSource();
    }

    XYChart getAudioChart() {
        return audioChart;
    }

    Zoomer getAudioZoomer() {
        return audioZoomer;
    }

    Spectrogram getSpectrogram() {
        return spectrogram;
    }

    XYChart getSpectrogramChart() {
        return spectrogramChart;
    }

    private void reset() {
        // a reset pauses, and the preview replaces the running capture
        pause.run();
        audioZoomer.zoomOrigin();
        spectrogramZoomer.zoomOrigin();
        audioData.loadPreview();
        spectrogram.showPreview(AudioDataSet.createPreview(Spectrogram.WINDOW), audioData.getSampleRate());
    }

    private void startWithPermission() {
        if (microphone.checkPermission().isGranted()) {
            startCapture();
            return;
        }
        permissionPending = true;
        microphone.requestPermission().thenAccept(status -> Platform.runLater(() -> {
            if (!permissionPending) {
                return;
            }
            permissionPending = false;
            updateRefusal(status, true);
            updateAvailable();
            if (status.isGranted() && shouldRun.getAsBoolean() && selected) {
                startCapture();
            } else {
                pause.run();
            }
        }));
    }

    private void startCapture() {
        int rate = microphone.start(TARGET_SAMPLE_RATE);
        if (rate <= 0) {
            pause.run();
            Snackbar.show(audioChart, "Audio input is not available");
            return;
        }
        audioData.start(rate);
        spectrogram.start(rate);
        updateSource();
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                drainSamples.clear();
                int n = MobileAudio.read(drainSamples, 0, TimeUnit.MILLISECONDS);
                if (n < 0) {
                    pause.run();
                    return;
                }
                for (int i = 0; i < n; i++) {
                    drainScratch[i] = drainSamples.get(i) / 32768f;
                }
                if (n > 0) {
                    audioData.append(drainScratch, n);
                    spectrogram.append(drainScratch, n);
                }
                audioData.advance(now);
                spectrogram.update();
            }
        };
        timer.start();
    }

    private void updateSource() {
        sourceRow.setValue(MobileAudio.getFormat() != null ? "Microphone" : isAvailable() ? "Preview" : "None");
    }

    private boolean isAvailable() {
        return microphone.isSupported() && refusal == null;
    }

    // Remembers a refusal until the access is granted. DENIED only counts as a refusal if it is the answer to a
    // request. A check also returns DENIED if the user was never asked, and then Start can still ask.
    private void updateRefusal(PermissionStatus status, boolean answer) {
        if (status.isGranted()) {
            refusal = null;
        } else if (answer || status == PermissionStatus.BLOCKED) {
            refusal = status;
        }
    }

    // asks again from the empty state, and shows the waveform once the access is granted
    private void askForMicrophone() {
        microphone.requestPermission().thenAccept(status -> Platform.runLater(() -> {
            updateRefusal(status, true);
            updateAvailable();
        }));
    }

    // Shows the waveform if the microphone is allowed, or if Start can still ask for it. Otherwise, the reason replaces
    // the charts, and Start is disabled. On a phone there is also a button to allow the microphone.
    private void updateAvailable() {
        if (microphone.isSupported()) {
            updateRefusal(microphone.checkPermission(), false);
            boolean blocked = refusal == PermissionStatus.BLOCKED;
            missing.setText(blocked ? "Allow the microphone in the app's settings to see its waveform." : "Allow the microphone to see its waveform.");
            missing.setAction(blocked ? settings : allow);
        }
        boolean available = isAvailable();
        Node child = available ? audioChart : missing;
        if (audioCard.getChildren().getFirst() != child) {
            audioCard.getChildren().setAll(child);
            // a single card with the reason replaces both charts
            column.getChildren().setAll(available ? List.of(audioCard, spectrogramCard) : List.of(audioCard));
        }
        setCanRun(available);
        resetRow.setDisable(!available);
        updateSource();
    }

    // the column of the audio mode, with the waveform card above the spectrogram card
    private VBox createColumn() {
        audioChart.getStyleClass().add("audio-chart");
        spectrogramChart.getStyleClass().add("spectrogram-chart");
        var stack = new VBox(audioCard, spectrogramCard) {
            // Lays out the cards here, because the waveform is laid out before the spectrogram. If the spectrogram
            // requested a new layout of the waveform, the request would get lost in this pass.
            @Override
            protected void layoutChildren() {
                super.layoutChildren();
                audioCard.layout();
                spectrogramCard.layout();
                if (alignPlots()) {
                    audioCard.layout();
                    spectrogramCard.layout();
                }
            }
        };
        // both cards get the same share of the height
        VBox.setVgrow(audioCard, Priority.ALWAYS);
        VBox.setVgrow(spectrogramCard, Priority.ALWAYS);
        stack.getStyleClass().add("charts-stack");
        VBox.setVgrow(stack, Priority.ALWAYS);
        return stack;
    }

    // Lines up the edges of both plots. The chart with the narrower y axis gets the missing width on the left, and the
    // waveform gets the width of the color bar on the right. Returns true if an inset changed.
    private boolean alignPlots() {
        double wider = ((Region) spectrogramChart.getYAxis()).getWidth() - ((Region) audioChart.getYAxis()).getWidth();
        double audioLeft = Math.max(0, wider);
        double spectrogramLeft = Math.max(0, -wider);
        double audioRight = spectrogram.getColorBar().getWidth();
        if (audioLeft == audioLeftInset.getPrefWidth() && spectrogramLeft == spectrogramLeftInset.getPrefWidth()
                && audioRight == audioRightInset.getPrefWidth()) {
            return false;
        }
        audioLeftInset.setPrefWidth(audioLeft);
        spectrogramLeftInset.setPrefWidth(spectrogramLeft);
        audioRightInset.setPrefWidth(audioRight);
        return true;
    }

    // adds the inset at the left edge of the chart, before the y axis that chart-fx added first. The axis labels then
    // stay beside the plot.
    private static void addLeftInset(XYChart chart, Region inset) {
        chart.getAxesAndCanvasPane().getChildren().addFirst(inset);
        ChartPane.setSide(inset, Side.LEFT);
    }

    static final Microphone NATIVE_MICROPHONE = new Microphone() {

        @Override
        public boolean isSupported() {
            // only the microphone of a phone. The chart does not use the audio input of a desktop.
            return MobilePlatform.isMobile();
        }

        @Override
        public PermissionStatus checkPermission() {
            return MobileAudio.checkPermission();
        }

        @Override
        public CompletableFuture<PermissionStatus> requestPermission() {
            return MobileAudio.requestPermission();
        }

        @Override
        public int start(int sampleRate) {
            AudioFormat format = MobileAudio.start(new AudioFormat(sampleRate, 1));
            return format == null ? 0 : format.getSampleRate();
        }

    };

    private final Microphone microphone;
    private final BooleanSupplier shouldRun;
    private final Runnable pause;
    private final AudioDataSet audioData = new AudioDataSet("48 kHz PCM");
    // the permission may have changed in the settings when the user returns to the app
    private final Consumer<AppState> onAppState = state -> {
        if (state == AppState.ACTIVE) {
            updateAvailable();
        }
    };
    private final ShortBuffer drainSamples = ShortBuffer.allocate(MAX_DRAIN);
    private final float[] drainScratch = new float[MAX_DRAIN];
    private final Spectrogram spectrogram = new Spectrogram();

    private final XYChart audioChart;
    private final XYChart spectrogramChart;
    private final Zoomer audioZoomer;
    private final Zoomer spectrogramZoomer;

    private final ListItem sourceRow = new ListItem("Input source");
    private final ListItem resetRow;

    private final StackPane audioCard;
    private final StackPane spectrogramCard;
    private final VBox column;
    private final Region audioLeftInset = new Region();
    private final Region audioRightInset = new Region();
    private final Region spectrogramLeftInset = new Region();
    private final EmptyState missing;
    private final Button allow = new Button("Allow");
    private final Button settings = new Button("Open Settings");

    private boolean selected;
    private boolean permissionPending;
    private PermissionStatus refusal;
    private AnimationTimer timer;

}
