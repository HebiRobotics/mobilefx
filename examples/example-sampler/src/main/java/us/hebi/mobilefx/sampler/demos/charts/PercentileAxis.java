package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.axes.AxisLabelOverlapPolicy;
import io.fair_acc.chartfx.axes.spi.AxisRange;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.dataset.spi.fastutil.DoubleArrayList;
import javafx.util.StringConverter;

/**
 * Log-percentile X-axis mapping percentile {@code p} in {@code [0, 100)} to {@code x = 1 / (1 - p / 100)}, so each
 * decade adds another nine (0, 50, 90, 99, 99.9, 99.99, ...).
 */
final class PercentileAxis extends DefaultNumericAxis {

    PercentileAxis() {
        super("Percentile", "%");
        setLogAxis(true);
        setLogarithmBase(10);
        setMinorTickCount(0);
        setForceZeroInRange(false);
        setAutoUnitScaling(false);
        setOverlapPolicy(AxisLabelOverlapPolicy.SKIP_ALT);
        setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return formatPercentile(fromAxisX(value.doubleValue()));
            }

            @Override
            public Number fromString(String string) {
                throw new UnsupportedOperationException();
            }
        });
    }

    static double toAxisX(double percentile) {
        double clamped = Math.min(Math.max(percentile, 0.0), 99.99999);
        return 1.0 / (1.0 - clamped / 100.0);
    }

    static double fromAxisX(double x) {
        if (x <= 1.0) {
            return 0.0;
        }
        return 100.0 - (100.0 / x);
    }

    static String formatPercentile(double percentile) {
        if (percentile <= 0.0001) {
            return "0";
        }
        if (Math.abs(percentile - 50.0) < 0.01) {
            return "50";
        }
        if (Math.abs(percentile - 90.0) < 0.01) {
            return "90";
        }
        if (Math.abs(percentile - 99.0) < 0.001) {
            return "99";
        }
        if (Math.abs(percentile - 99.9) < 0.0001) {
            return "99.9";
        }
        if (Math.abs(percentile - 99.99) < 0.00001) {
            return "99.99";
        }
        if (Math.abs(percentile - 99.999) < 0.000001) {
            return "99.999";
        }
        if (percentile >= 99.99) {
            return String.format(java.util.Locale.ROOT, "%.3f", percentile);
        }
        if (percentile >= 99.0) {
            return String.format(java.util.Locale.ROOT, "%.2f", percentile);
        }
        return String.format(java.util.Locale.ROOT, "%.1f", percentile);
    }

    @Override
    protected AxisRange computeRange(double minValue, double maxValue, double axisLength, double labelSize) {
        var range = super.computeRange(minValue, maxValue, axisLength, labelSize);
        double max = Math.max(range.getMax(), 100.0);
        double nextDecade = Math.pow(10.0, Math.ceil(Math.log10(max)));
        range.setMin(Math.max(range.getMin(), 1.0));
        range.setMax(Math.max(nextDecade, 100.0) * RANGE_PADDING);
        return range;
    }

    @Override
    protected void calculateMajorTickValues(AxisRange axisRange, DoubleArrayList tickValues) {
        double min = axisRange.getLowerBound();
        double max = axisRange.getUpperBound();
        tickValues.clear();
        if (min >= max) {
            tickValues.add(Math.max(1.0, min));
            return;
        }
        if (1.0 >= min && 1.0 <= max) {
            tickValues.add(1.0); // 0%
        }
        if (2.0 >= min && 2.0 <= max) {
            tickValues.add(2.0); // 50%
        }
        double decade = 10.0;
        while (decade <= max) {
            if (decade >= min) {
                tickValues.add(decade);
            }
            decade *= 10.0;
        }
    }

    @Override
    protected void calculateMinorTickValues(DoubleArrayList tickValues) {
        tickValues.clear();
    }

    private static final double RANGE_PADDING = 1.15;

}
