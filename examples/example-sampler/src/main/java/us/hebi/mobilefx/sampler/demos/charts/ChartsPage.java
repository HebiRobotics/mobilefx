package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.Axis;
import io.fair_acc.chartfx.axes.AxisMode;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.plugins.Zoomer;
import io.fair_acc.chartfx.ui.geometry.Side;
import io.fair_acc.chartfx.ui.layout.ChartPane;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.demos.charts.AudioDataSet.AudioWaveRenderer;
import us.hebi.mobilefx.sampler.demos.charts.RandomWalkDataSet.MinMaxLineRenderer;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * The Live Charts demo: a 48 kHz microphone waveform, a random walk of 1M points and live PID tuning.
 * <p>
 * The waveform needs a phone that allows the microphone, the desktop and a refused permission show why in its place.
 * The walk streams at up to 500 kHz and zooms down to single samples. PID steps the position loop of hebi-charts'
 * example 05 at 200 Hz over the last 5 s, a segmented control picking its gains, target or plant below the chart, and
 * where the phone has a gyroscope PID | Phone IMU switches to its x, y and z. Each mode opens on a preview, runs only
 * when started and stops its thread, capture or sensor and its timer when paused, switched or hidden.
 */
@Reachable(resources = "charts.css")
@Reachable(condition = io.fair_acc.chartfx.Chart.class, classes = {
        io.fair_acc.chartfx.Chart.class,
        io.fair_acc.chartfx.XYChart.class,
        io.fair_acc.chartfx.axes.spi.AbstractAxis.class,
        io.fair_acc.chartfx.axes.spi.AbstractAxisParameter.class,
        io.fair_acc.chartfx.axes.spi.DefaultNumericAxis.class,
        io.fair_acc.chartfx.legend.spi.DefaultLegend.class,
        io.fair_acc.chartfx.legend.spi.DefaultLegend.LegendItem.class,
        io.fair_acc.chartfx.renderer.spi.AbstractErrorDataSetRendererParameter.class,
        io.fair_acc.chartfx.renderer.spi.AbstractPointReducingRenderer.class,
        io.fair_acc.chartfx.renderer.spi.AbstractRenderer.class,
        io.fair_acc.chartfx.renderer.spi.AbstractRendererXY.class,
        io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer.class,
        io.fair_acc.chartfx.renderer.spi.ErrorDataSetRenderer.class,
        io.fair_acc.chartfx.renderer.spi.GridRenderer.class,
        io.fair_acc.chartfx.ui.css.DataSetNode.class,
        io.fair_acc.chartfx.ui.css.DataSetNodeParameter.class,
        io.fair_acc.chartfx.ui.layout.TitleLabel.class,
        io.fair_acc.chartfx.ui.css.TextStyle.class,
        MinMaxLineRenderer.class,
        AudioWaveRenderer.class,
        PidData.DotLegendRenderer.class,
}, resources = {
        "/io/fair_acc/chartfx/chart.css",
        // TODO: remove when chart-fx's Zoomer no longer builds its hidden toolbar's icons; ikonli loads every pack's font
        "/META-INF/resources/ikonli/0.0.0/fonts/ikonli.ttf",
        "/META-INF/resources/fontawesome/4.7.0/fonts/fontawesome-webfont.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-brands-400.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-regular-400.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-solid-900.ttf"
})
public final class ChartsPage extends Page {

    public static Shell create() {
        return create(NATIVE_MICROPHONE);
    }

    static Shell create(Microphone microphone) {
        var shell = new Shell();
        shell.getStylesheets().addAll(CHART_STYLESHEET, STYLESHEET);
        shell.addTab("Live Charts", Icons.SETTINGS, new ChartsPage(microphone));
        return shell;
    }

    /** The microphone's platform support, permission and capture start, which the tests replace */
    interface Microphone {

        boolean isSupported();

        PermissionStatus checkPermission();

        CompletableFuture<PermissionStatus> requestPermission();

        /** Starts capture and returns the actual sample rate, 0 if unavailable */
        int start(int sampleRate);

    }

    ChartsPage(Microphone microphone) {
        super("Live Charts");
        this.microphone = microphone;
        if (microphone.isSupported()) {
            audioAllow.setOnAction(event -> askForMicrophone());
            audioSettings.setOnAction(event -> MobilePlatform.openAppSettings());
            audioMissing = new EmptyState(Icons.MIC_OFF, "No access to the microphone", null);
        } else {
            audioMissing = new EmptyState(Icons.MIC_OFF, "No microphone on the desktop", "Audio capture needs a phone.");
        }

        var walkX = new DefaultNumericAxis("Sample", null);
        walkX.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return formatSampleIndex(value.doubleValue());
            }

            @Override
            public Number fromString(String string) {
                throw new UnsupportedOperationException();
            }
        });
        var walkY = new DefaultNumericAxis("Value", null);
        walkY.setAutoRangePadding(0.08);
        walkChart = new XYChart(walkX, walkY);
        walkChart.setTitle("1M-point random walk");
        walkChart.getRenderers().setAll(new MinMaxLineRenderer(walkData));
        walkChart.getPlotArea().setTriggerDistance(0);
        walkZoomer = addZoomer(walkChart, AxisMode.XY);

        var audioX = new DefaultNumericAxis("Time", "s");
        // relative to full scale, without SI prefixes on its small values, and with a label on either side of 0 where
        // chart-fx rounds the unit past the range's end, as with three labels at a phone's larger text
        var audioY = new DefaultNumericAxis("Amplitude", "FS") {
            @Override
            public double computePreferredTickUnit(double axisLength) {
                double unit = super.computePreferredTickUnit(axisLength);
                return unit <= getMax() ? unit : computeTickUnit(getMax() / 2.5);
            }
        };
        audioY.setAutoRangePadding(0.05);
        audioChart = new XYChart(audioX, audioY);
        audioChart.setTitle("Microphone");
        // its one series, which the title names
        audioChart.setLegendVisible(false);
        audioChart.getRenderers().setAll(new AudioWaveRenderer(audioData));
        audioChart.getPlotArea().setTriggerDistance(0);
        audioZoomer = addZoomer(audioChart, AxisMode.XY);
        spectrogramChart = spectrogram.createChart();
        spectrogramChart.setTitle("Spectrogram");
        // beside each chart's plot what the other one has more there, see alignPlots
        addLeftInset(audioChart, audioLeftInset);
        addLeftInset(spectrogramChart, spectrogramLeftInset);
        audioChart.getAxesAndCanvasPane().addSide(Side.RIGHT, audioRightInset);
        spectrogram.showPreview(AudioDataSet.preview(SpectrogramView.WINDOW), audioData.getSampleRate());

        var pidY = new DefaultNumericAxis();
        pidY.setAutoRangePadding(0.1);
        pidRenderer.setDrawMarker(false);
        pidChart = new XYChart(new DefaultNumericAxis(), pidY);
        pidChart.getRenderers().setAll(pidRenderer);
        pidChart.getPlotArea().setTriggerDistance(0);
        pidResponse.setContent(pidChart);
        // the chart alone, without the line of an empty title above it
        pidResponse.getTitleLabel().setManaged(false);
        pidCard = new ListGroup(null, pidHeader, pidResponse);

        chartsPane.getStyleClass().add("charts-pane");
        walkCard = card(walkChart);
        walkChart.getStyleClass().add("walk-chart");
        audioCard = card(audioChart);
        spectrogramCard = card(spectrogramChart);
        audioColumn = audioColumn();
        pidChart.getStyleClass().add("pid-chart");
        // in landscape the chart takes the height beside the controls, which scroll on their own
        VBox.setVgrow(pidChart, Priority.ALWAYS);
        VBox.setVgrow(pidResponse, Priority.ALWAYS);
        VBox.setVgrow(pidResponse.getParent(), Priority.ALWAYS);
        VBox.setVgrow(pidCard, Priority.ALWAYS);

        mode.setMaxWidth(Double.MAX_VALUE);
        mode.setSelectedIndex(MODE_AUDIO);
        mode.selectedIndexProperty().addListener((obs, old, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                switchMode(idx.intValue());
            }
        });

        ratePicker.setMaxWidth(Double.MAX_VALUE);
        ratePicker.setSelectedIndex(1); // 100 kHz
        ratePicker.selectedIndexProperty().addListener((obs, old, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                walkRateHz = WALK_RATES_HZ[idx.intValue()];
                walkData.setRateHz(walkRateHz);
            }
        });

        var rateRow = new ListItem("Stream rate (kHz)");
        rateRow.setContent(ratePicker);
        var resetWalkRow = ListItem.disclosure("Reset view & walk", "Restore zoom and 1M points", this::resetWalk);
        walkControls = new ListGroup("1M Points", rateRow, resetWalkRow);

        resetAudioRow = ListItem.disclosure("Reset waveform", "Restore zoom and preview wave", this::resetAudio);
        audioControls = new ListGroup("48 kHz Audio", audioSourceRow, resetAudioRow);

        var simulation = pidData.getSimulation();
        setpoint.valueProperty().addListener((obs, old, value) -> {
            simulation.setTarget(value.doubleValue());
            loadPidPreview();
        });
        autoFlip.addListener((obs, old, value) -> {
            simulation.setAutoFlip(value);
            loadPidPreview();
        });
        iClamp.addListener((obs, old, value) -> {
            simulation.setIClamp(value);
            loadPidPreview();
        });
        var pidTarget = new ListGroup("Target",
                ListItem.slider("Setpoint", setpoint, ChartsPage::oneDecimal),
                ListItem.toggle("Auto flip", autoFlip));
        var gains = new ListGroup("PID gains",
                pidSlider("Kp", 0, 100, 5, simulation::setKp),
                pidSlider("Ki", 0, 50, 0, simulation::setKi),
                pidSlider("Kd", 0, 10, 0, simulation::setKd),
                ListItem.toggle("i Clamp", iClamp));
        var system = new ListGroup("System",
                pidSlider("Mass", 0.01, 1, 0.5, simulation::setMass),
                pidSlider("Damping", 0, 5, 1, simulation::setDamping),
                pidSlider("Stiffness", 0, 20, 0, simulation::setStiffness));
        pidGroups = new ListGroup[]{gains, pidTarget, system};
        pidSource.setMaxWidth(Double.MAX_VALUE);
        pidSource.setSelectedIndex(SOURCE_LOOP);
        pidSource.selectedIndexProperty().addListener((obs, old, index) -> setImu(index.intValue() == SOURCE_IMU));
        pidSegments.setMaxWidth(Double.MAX_VALUE);
        pidSegments.setSelectedIndex(0);
        pidSegments.selectedIndexProperty().addListener((obs, old, index) -> {
            if (index.intValue() >= 0 && currentMode == MODE_PID) {
                controls.getChildren().set(1, pidGroups[index.intValue()]);
            }
        });
        if (MobileSensors.isAvailable(Sensor.GYROSCOPE)) {
            showPidSource();
        }
        // a finished run in the chart from the start, which Run replaces
        loadPidPreview();

        // in landscape Run sits at the top of the controls, where the floating one would cover a slider
        columnRun.getStyleClass().add(Styles.FILLED);
        columnRun.setMaxWidth(Double.MAX_VALUE);
        columnRun.textProperty().bind(run.textProperty());
        columnRun.graphicProperty().bind(run.iconProperty().map(Icon::create));
        columnRun.setOnAction(event -> toggle());

        tabs.getStyleClass().add("tabs");
        tabs.getChildren().setAll(columnRun, mode, pidSource, pidSegments);
        controls.getChildren().setAll(tabs, audioControls);
        // the charts alone give height where the page fits the screen, the controls keep theirs
        controls.setMinHeight(Region.USE_PREF_SIZE);

        scroll = Page.groupedScrollPane(column);
        var layout = new HBox(scroll);
        layout.getStyleClass().addAll("charts-demo", Styles.GROUPED);

        HBox.setHgrow(chartsPane, Priority.ALWAYS);
        VBox.setVgrow(chartsPane, Priority.ALWAYS);
        // in portrait the charts take the height the controls leave, down to their minimum, below which the page scrolls
        scroll.setFitToHeight(true);

        chartsPane.getChildren().setAll(audioColumn);
        column.getChildren().setAll(chartsPane, controls);
        updateTabs();

        layout.layoutBoundsProperty().addListener((obs, old, bounds) -> {
            boolean nowLandscape = bounds.getWidth() > bounds.getHeight();
            if (nowLandscape != landscape) {
                landscape = nowLandscape;
                applyOrientation(layout);
            }
            // a phone in landscape, where the two audio cards need every pixel of height for their plots
            layout.pseudoClassStateChanged(SHORT, bounds.getHeight() < SHORT_HEIGHT);
        });
        HBox.setHgrow(scroll, Priority.ALWAYS);
        setContent(layout);
        setScroller(scroll);
        setFab(run);

        updateAudioAvailable();

        // stop when the window hides or closes
        showing = layout.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        showing.addListener(obs -> update());
    }

    @Override
    public void onShow() {
        shown = true;
        if (microphone.isSupported()) {
            MobilePlatform.addAppStateListener(onAppState, Platform::runLater);
        }
        updateAudioAvailable();
        update();
    }

    @Override
    public void onHide() {
        shown = false;
        MobilePlatform.removeAppStateListener(onAppState);
        update();
    }

    XYChart getWalkChart() {
        return walkChart;
    }

    XYChart getAudioChart() {
        return audioChart;
    }

    Zoomer getWalkZoomer() {
        return walkZoomer;
    }

    Zoomer getAudioZoomer() {
        return audioZoomer;
    }

    SegmentedControl getMode() {
        return mode;
    }

    FloatingActionButton getRun() {
        return run;
    }

    Button getColumnRun() {
        return columnRun;
    }

    boolean isRunning() {
        return timer != null;
    }

    boolean isWorkerRunning() {
        return walkData.isWorkerRunning() || NativeAudioInput.isRunning() || spectrogram.isRunning();
    }

    SpectrogramView getSpectrogram() {
        return spectrogram;
    }

    RandomWalkDataSet getWalkData() {
        return walkData;
    }

    XYChart getPidChart() {
        return pidChart;
    }

    SegmentedControl getPidSegments() {
        return pidSegments;
    }

    SegmentedControl getPidSource() {
        return pidSource;
    }

    Slider getSetpoint() {
        return setpoint;
    }

    ListItem getPidHeader() {
        return pidHeader;
    }

    PidData getPidData() {
        return pidData;
    }

    // PID | Phone IMU above the PID mode's controls, where the phone has a gyroscope
    void showPidSource() {
        pidSourceShown = true;
        updateTabs();
    }

    private void switchMode(int index) {
        // a switch pauses
        wanted = false;
        update();
        currentMode = index;
        Node chartNode = switch (index) {
            case MODE_WALK -> walkCard;
            case MODE_PID -> pidCard;
            default -> audioColumn;
        };
        Node controlGroup = switch (index) {
            case MODE_WALK -> walkControls;
            case MODE_PID -> pidGroups[pidSegments.getSelectedIndex()];
            default -> audioControls;
        };
        chartsPane.getChildren().setAll(chartNode);
        chartsPane.pseudoClassStateChanged(PID, index == MODE_PID);
        // in portrait PID's chart keeps its height so the y axis keeps its ticks, and the page scrolls
        scroll.setFitToHeight(index != MODE_PID);
        controls.getChildren().set(1, controlGroup);
        updateTabs();
        updateAudioAvailable();
    }

    private void applyOrientation(HBox layout) {
        if (landscape) {
            column.getChildren().setAll(controls);
            layout.getChildren().setAll(chartsPane, scroll);
            HBox.setHgrow(scroll, null);
            scroll.setPrefWidth(CONTROLS_WIDTH);
            setFab(null);
        } else {
            layout.getChildren().setAll(scroll);
            column.getChildren().setAll(chartsPane, controls);
            HBox.setHgrow(scroll, Priority.ALWAYS);
            scroll.setPrefWidth(Region.USE_COMPUTED_SIZE);
            setFab(run);
        }
        pidCard.getRows().setAll(landscape ? List.of(pidResponse) : List.of(pidHeader, pidResponse));
        updateTabs();
        layout.pseudoClassStateChanged(LANDSCAPE, landscape);
    }

    // Run in landscape, in the PID mode its source where there is a gyroscope and its groups for the loop
    private void updateTabs() {
        setShown(columnRun, landscape);
        setShown(pidSource, currentMode == MODE_PID && pidSourceShown);
        setShown(pidSegments, currentMode == MODE_PID && !isImu());
    }

    // the gyroscope's traces in place of the loop's, the loop's controls hidden, the new source running if the old one was
    private void setImu(boolean on) {
        if (timer != null) {
            stop();
        }
        pidRenderer.getDatasets().setAll(on
                ? List.of(pidData.getImuX(), pidData.getImuY(), pidData.getImuZ())
                : List.of(pidData.getTarget(), pidData.getState()));
        pidHeader.setSubtitle(on ? IMU_SUBTITLE : PID_SUBTITLE);
        updateTabs();
        for (var group : pidGroups) {
            setShown(group, !on);
        }
        if (!on && !wanted) {
            loadPidPreview();
        }
        update();
    }

    private boolean isImu() {
        return pidSource.getSelectedIndex() == SOURCE_IMU;
    }

    // a finished run of the settings in the chart while stopped
    private void loadPidPreview() {
        if (timer != null || isImu()) {
            return;
        }
        pidData.loadPreview();
    }

    private void resetWalk() {
        walkZoomer.zoomOrigin();
        walkData.fillInitial();
    }

    private void resetAudio() {
        // a reset pauses, the preview in place of the running capture
        wanted = false;
        update();
        audioZoomer.zoomOrigin();
        audioData.loadPreview();
        spectrogram.showPreview(AudioDataSet.preview(SpectrogramView.WINDOW), audioData.getSampleRate());
    }

    private void toggle() {
        wanted = !wanted;
        update();
    }

    private void update() {
        boolean shouldRun = wanted && shown && showing.getValue();
        if (shouldRun && timer == null && !audioPermissionPending) {
            start();
        } else if (!shouldRun && (timer != null || audioPermissionPending)) {
            audioPermissionPending = false;
            stop();
        }
        run.setIcon(wanted ? Icons.STOP : Icons.PLAY);
        run.setText(wanted ? "Stop" : "Run");
    }

    private void start() {
        if (currentMode == MODE_WALK) {
            walkData.setRateHz(walkRateHz);
            walkData.startWorker();
            timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    walkData.drainToChart();
                }
            };
            timer.start();
        } else if (currentMode == MODE_PID) {
            if (isImu()) {
                startImu();
            } else {
                startPid();
            }
        } else {
            startAudioWithPermission();
        }
    }

    // a fresh run at 200 Hz, the setpoint following a flip
    private void startPid() {
        pidData.reset();
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                if (start < 0) {
                    start = now;
                }
                pidData.sample((now - start) / 1e9);
                setpoint.setValue(pidData.getSimulation().getTarget());
            }

            private long start = -1;

        };
        timer.start();
    }

    // the gyroscope's samples published once per frame
    private void startImu() {
        pidData.resetImu();
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                pidData.drainImu();
            }

        };
        timer.start();
        MobileSensors.start(Sensor.GYROSCOPE, PidData.HZ, (nanos, x, y, z, unused) -> pidData.onImuSample(nanos, x, y, z));
    }

    private void startAudioWithPermission() {
        if (microphone.checkPermission() == PermissionStatus.GRANTED) {
            startAudioCapture();
            return;
        }
        audioPermissionPending = true;
        microphone.requestPermission().thenAccept(status -> Platform.runLater(() -> {
            if (!audioPermissionPending) {
                return;
            }
            audioPermissionPending = false;
            notePermission(status, true);
            updateAudioAvailable();
            if (status == PermissionStatus.GRANTED && wanted && shown && showing.getValue() && currentMode == MODE_AUDIO) {
                startAudioCapture();
            } else {
                wanted = false;
                update();
            }
        }));
    }

    private void startAudioCapture() {
        int rate = microphone.start(NativeAudioInput.TARGET_SAMPLE_RATE);
        if (rate <= 0) {
            wanted = false;
            update();
            Snackbar.show(audioChart, "Audio input is not available");
            return;
        }
        audioData.start(rate);
        spectrogram.start(rate);
        updateAudioSource();
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                int n = NativeAudioInput.drain(audioDrainScratch);
                if (n > 0) {
                    audioData.append(audioDrainScratch, n);
                    spectrogram.append(audioDrainScratch, n);
                }
                audioData.advance(now);
                spectrogram.update();
            }
        };
        timer.start();
    }

    private void stop() {
        walkData.stopWorker();
        NativeAudioInput.stop();
        audioData.stop();
        spectrogram.stop();
        MobileSensors.stop(Sensor.GYROSCOPE);
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        if (currentMode == MODE_AUDIO) {
            updateAudioSource();
        }
    }

    private void updateAudioSource() {
        audioSourceRow.setValue(NativeAudioInput.isRunning() ? "Microphone" : isAudioAvailable() ? "Preview" : "None");
    }

    private boolean isAudioAvailable() {
        return microphone.isSupported() && audioRefusal == null;
    }

    // a request's DENIED or BLOCKED answer or a check's BLOCKED counts until a grant; a check's DENIED is also the
    // status before the first question, which leaves Run to ask
    private void notePermission(PermissionStatus status, boolean answer) {
        if (status == PermissionStatus.GRANTED) {
            audioRefusal = null;
        } else if (answer || status == PermissionStatus.BLOCKED) {
            audioRefusal = status;
        }
    }

    // asks again from the empty state, a grant puts the waveform back
    private void askForMicrophone() {
        microphone.requestPermission().thenAccept(status -> Platform.runLater(() -> {
            notePermission(status, true);
            updateAudioAvailable();
        }));
    }

    // the waveform where the microphone may capture or Run may ask for it, else the reason and its way out in the chart's
    // place and Run disabled in Audio
    private void updateAudioAvailable() {
        if (microphone.isSupported()) {
            notePermission(microphone.checkPermission(), false);
            boolean blocked = audioRefusal == PermissionStatus.BLOCKED;
            audioMissing.setText(blocked ? "Allow the microphone in the app's settings to see its waveform." : "Allow the microphone to see its waveform.");
            audioMissing.setAction(blocked ? audioSettings : audioAllow);
        }
        boolean available = isAudioAvailable();
        Node child = available ? audioChart : audioMissing;
        if (audioCard.getChildren().getFirst() != child) {
            audioCard.getChildren().setAll(child);
            // the reason on one card in place of both
            audioColumn.getChildren().setAll(available ? List.of(audioCard, spectrogramCard) : List.of(audioCard));
        }
        run.setDisable(currentMode == MODE_AUDIO && !available);
        columnRun.setDisable(run.isDisable());
        resetAudioRow.setDisable(!available);
        updateAudioSource();
    }

    // the waveform's card above the spectrogram's, the column the audio mode shows
    private VBox audioColumn() {
        audioChart.getStyleClass().add("audio-chart");
        spectrogramChart.getStyleClass().add("spectrogram-chart");
        var column = new VBox(audioCard, spectrogramCard) {
            // the cards laid out here, as a request from the spectrogram's layout to the waveform's, laid out before
            // it, would get lost in this pass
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
        // the same share of the height for both
        VBox.setVgrow(audioCard, Priority.ALWAYS);
        VBox.setVgrow(spectrogramCard, Priority.ALWAYS);
        column.getStyleClass().add("charts-stack");
        VBox.setVgrow(column, Priority.ALWAYS);
        return column;
    }

    // the wider y axis' extra width left of the other chart's y axis and the color bar's right of the waveform's plot,
    // so both plots' edges line up, true if an inset changed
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

    // at the chart's left edge, before the y axis that chart-fx added first, so the axis' labels stay beside the plot
    private static void addLeftInset(XYChart chart, Region inset) {
        chart.getAxesAndCanvasPane().getChildren().addFirst(inset);
        ChartPane.setSide(inset, Side.LEFT);
    }

    // grouped thousands or millions without an exponent, e.g. -800k
    static String formatSampleIndex(double value) {
        long index = Math.round(value);
        var format = NumberFormat.getIntegerInstance(Locale.ROOT);
        if (Math.abs(index) >= 1_000_000) {
            return format.format(index / 1e6) + "M";
        } else if (Math.abs(index) >= 1_000) {
            return format.format(index / 1e3) + "k";
        }
        return format.format(index);
    }

    // a settings row whose slider sets the simulation's value, from the start, and redraws its run while stopped
    private ListItem pidSlider(String title, double min, double max, double value, DoubleConsumer setter) {
        var slider = new Slider(min, max, value);
        setter.accept(value);
        slider.valueProperty().addListener((obs, old, now) -> {
            setter.accept(now.doubleValue());
            loadPidPreview();
        });
        return ListItem.slider(title, slider, max <= 1 ? ChartsPage::twoDecimals : ChartsPage::oneDecimal);
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String twoDecimals(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    static StackPane card(XYChart chart) {
        var card = new StackPane(chart);
        card.getStyleClass().add("chart-card");
        VBox.setVgrow(card, Priority.ALWAYS);
        return card;
    }

    // as Scope's ChartFxUtil.newZoomer, a mostly horizontal drag zooms into an X band and a mostly vertical one into a
    // Y band, and as touch has no secondary click a double tap or a long press zooms all the way out
    static Zoomer addZoomer(XYChart chart, AxisMode mode) {
        var autoRanging = chart.getAxes().stream().filter(Axis::isAutoRanging).toList();
        var zoomer = new Zoomer(mode) {
            // the oldest zoom only has the axes of the first drag's mode
            @Override
            public boolean zoomOrigin() {
                boolean zoomed = super.zoomOrigin();
                for (Axis axis : autoRanging) {
                    zoomed |= !axis.isAutoRanging();
                    axis.setAutoRanging(true);
                }
                clear();
                return zoomed;
            }
        };
        zoomer.setZoomScrollFilter(event -> false);
        zoomer.setAutoZoomEnabled(mode == AxisMode.XY);
        zoomer.setAddButtonsToToolBar(false);
        zoomer.setSliderVisible(false);
        zoomer.setZoomOriginMouseFilter(event -> false);
        chart.getPlugins().add(zoomer);
        var plot = chart.getPlotArea();
        // the canvas' pane, as the plot area picks only on its children
        Gestures.area(chart.getCanvas().getParent()).onDoubleTap(at -> zoomer.zoomOrigin()).onLongPress(() -> {
            // ends the band the press started, which would otherwise follow the finger
            Event.fireEvent(plot, new MouseEvent(MouseEvent.MOUSE_RELEASED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, false, false, false, false, false, true, null));
            zoomer.zoomOrigin();
        });
        Scrolling.ownsDrags(plot);
        return zoomer;
    }

    static final String STYLESHEET = ChartsPage.class.getResource("charts.css").toExternalForm();
    static final String CHART_STYLESHEET = MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm();
    private static final Microphone NATIVE_MICROPHONE = new Microphone() {

        @Override
        public boolean isSupported() {
            return NativeAudioInput.isSupported();
        }

        @Override
        public PermissionStatus checkPermission() {
            return NativeAudioInput.checkPermission();
        }

        @Override
        public CompletableFuture<PermissionStatus> requestPermission() {
            return NativeAudioInput.requestPermission();
        }

        @Override
        public int start(int sampleRate) {
            return NativeAudioInput.start(sampleRate);
        }

    };
    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final PseudoClass PID = PseudoClass.getPseudoClass("pid");
    private static final PseudoClass SHORT = PseudoClass.getPseudoClass("short");
    private static final double SHORT_HEIGHT = 480;
    static final double CONTROLS_WIDTH = 300;

    private static final int MODE_AUDIO = 0;
    private static final int MODE_WALK = 1;
    private static final int MODE_PID = 2;
    private static final int SOURCE_LOOP = 0;
    private static final int SOURCE_IMU = 1;
    private static final String PID_SUBTITLE = "200 Hz mass-spring-damper";
    private static final String IMU_SUBTITLE = "Gyroscope x, y, z at 200 Hz (rad/s)";
    private static final int[] WALK_RATES_HZ = {10_000, 100_000, 500_000};

    private final RandomWalkDataSet walkData = new RandomWalkDataSet("Random walk");
    private final AudioDataSet audioData = new AudioDataSet("48 kHz PCM");
    private final Microphone microphone;
    // a permission changed in the settings counts on the return to the app
    private final Consumer<AppState> onAppState = state -> {
        if (state == AppState.ACTIVE) {
            updateAudioAvailable();
        }
    };
    private final float[] audioDrainScratch = new float[NativeAudioInput.MAX_DRAIN];
    private final SpectrogramView spectrogram = new SpectrogramView();
    private final PidData pidData = new PidData();
    private final PidData.DotLegendRenderer pidRenderer = new PidData.DotLegendRenderer(pidData.getTarget(), pidData.getState());

    private final XYChart walkChart;
    private final XYChart audioChart;
    private final XYChart pidChart;
    private final XYChart spectrogramChart;
    private final Zoomer walkZoomer;
    private final Zoomer audioZoomer;

    private final ListItem audioSourceRow = new ListItem("Input source");
    private final ListItem resetAudioRow;

    private final StackPane walkCard;
    private final StackPane audioCard;
    private final StackPane spectrogramCard;
    private final VBox audioColumn;
    private final Region audioLeftInset = new Region();
    private final Region audioRightInset = new Region();
    private final Region spectrogramLeftInset = new Region();
    private final EmptyState audioMissing;
    private final Button audioAllow = new Button("Allow");
    private final Button audioSettings = new Button("Open Settings");
    private final ListItem pidHeader = new ListItem("Position loop", PID_SUBTITLE);
    private final ListItem pidResponse = new ListItem();
    private final ListGroup pidCard;
    private final VBox chartsPane = new VBox();

    private final SegmentedControl mode = new SegmentedControl("Audio", "1M Walk", "PID");
    private final SegmentedControl ratePicker = new SegmentedControl("10", "100", "500");
    private final ListGroup walkControls;
    private final ListGroup audioControls;
    private final SegmentedControl pidSource = new SegmentedControl("PID", "Phone IMU");
    private final SegmentedControl pidSegments = new SegmentedControl("Gains", "Target", "System");
    private final ListGroup[] pidGroups;
    private final Slider setpoint = new Slider(-5, 5, 1);
    private final BooleanProperty autoFlip = new SimpleBooleanProperty(true);
    private final BooleanProperty iClamp = new SimpleBooleanProperty(true);

    private final VBox tabs = new VBox();
    private final VBox controls = new VBox();
    private final VBox column = new VBox();
    private final ScrollPane scroll;
    private final FloatingActionButton run = new FloatingActionButton(Icons.PLAY, "Run", this::toggle);
    private final Button columnRun = new Button();
    private final ObservableValue<Boolean> showing;

    private int currentMode = MODE_AUDIO;
    private int walkRateHz = WALK_RATES_HZ[1];
    private boolean pidSourceShown;
    private boolean landscape;
    private boolean wanted;
    private boolean shown;
    private boolean audioPermissionPending;
    private PermissionStatus audioRefusal;
    private AnimationTimer timer;

}
