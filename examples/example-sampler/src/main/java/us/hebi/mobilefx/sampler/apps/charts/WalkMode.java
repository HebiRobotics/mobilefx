package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.AxisMode;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.plugins.Zoomer;
import javafx.animation.AnimationTimer;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.sampler.apps.charts.RandomWalkDataSet.MinMaxLineRenderer;

import java.text.NumberFormat;
import java.util.Locale;

import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.addZoomer;
import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.card;
import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.labels;

/**
 * The Live Charts' walk mode: a random walk of 1M points streaming at up to 500 kHz, zoomable down to single samples
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class WalkMode extends ChartMode {

    WalkMode() {
        var x = new DefaultNumericAxis("Sample", null);
        x.setTickLabelFormatter(labels(WalkMode::formatSampleIndex));
        var y = new DefaultNumericAxis("Value", null);
        y.setAutoRangePadding(0.08);
        chart = new XYChart(x, y);
        chart.setTitle("1M-point random walk");
        chart.getRenderers().setAll(new MinMaxLineRenderer(data));
        zoomer = addZoomer(chart, AxisMode.XY);

        card = card(chart);
        chart.getStyleClass().add("walk-chart");

        ratePicker.setMaxWidth(Double.MAX_VALUE);
        ratePicker.setSelectedIndex(1); // 100 kHz
        ratePicker.selectedIndexProperty().addListener((obs, old, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                rateHz = RATES_HZ[idx.intValue()];
                data.setRateHz(rateHz);
            }
        });

        var rateRow = new ListItem("Stream rate (Hz)");
        rateRow.setContent(ratePicker);
        var resetRow = ListItem.disclosure("Reset view & walk", "Restore zoom and 1M points", this::reset);
        setControls(new ListGroup("1M Points", rateRow, resetRow));
    }

    @Override
    Node getChart() {
        return card;
    }

    @Override
    boolean isRunning() {
        return timer != null;
    }

    @Override
    void start() {
        data.setRateHz(rateHz);
        data.startWorker();
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                data.drainToChart();
            }
        };
        timer.start();
    }

    @Override
    void stop() {
        data.stopWorker();
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    XYChart getWalkChart() {
        return chart;
    }

    Zoomer getWalkZoomer() {
        return zoomer;
    }

    RandomWalkDataSet getWalkData() {
        return data;
    }

    private void reset() {
        zoomer.zoomOrigin();
        data.fillInitial();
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

    private static final int[] RATES_HZ = {10_000, 100_000, 500_000};

    private final RandomWalkDataSet data = new RandomWalkDataSet("Random walk");
    private final XYChart chart;
    private final Zoomer zoomer;
    private final StackPane card;
    private final SegmentedControl ratePicker = new SegmentedControl("10k", "100k", "500k");

    private int rateHz = RATES_HZ[1];
    private AnimationTimer timer;

}
