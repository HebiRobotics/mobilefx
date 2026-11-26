package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.dataset.DataSet;
import io.fair_acc.dataset.events.ChartBits;
import io.fair_acc.dataset.spi.AbstractDataSet;
import io.fair_acc.dataset.utils.DoubleCircularBuffer;

/**
 * The last samples of one series, as Scope's ChartTrace: points go in without a notification and the chart hears of
 * them once per frame through publish
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class Trace extends AbstractDataSet<Trace> {

    Trace(String name, int capacity) {
        super(name, 2);
        x = new DoubleCircularBuffer(capacity);
        y = new DoubleCircularBuffer(capacity);
    }

    void add(double xValue, double yValue) {
        x.put(xValue);
        y.put(yValue);
    }

    /** Takes the new range and tells the chart about the points added since the last call */
    void publish() {
        recomputeLimits(DIM_X);
        recomputeLimits(DIM_Y);
        fireInvalidated(ChartBits.DataSetData);
    }

    void clear() {
        x.reset();
        y.reset();
        publish();
    }

    @Override
    public double get(int dimIndex, int index) {
        return dimIndex == DIM_X ? x.get(index) : y.get(index);
    }

    @Override
    public int getDataCount() {
        return x.available();
    }

    @Override
    public DataSet set(DataSet other, boolean copy) {
        throw new UnsupportedOperationException("Trace::set");
    }

    private final DoubleCircularBuffer x;
    private final DoubleCircularBuffer y;

}
