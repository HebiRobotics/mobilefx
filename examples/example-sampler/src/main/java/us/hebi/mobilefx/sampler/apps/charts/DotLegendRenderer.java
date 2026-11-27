package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import javafx.scene.canvas.Canvas;

/**
 * A dot in the series' color in the legend, which chart-fx.css sizes, where chart-fx draws a line
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
class DotLegendRenderer extends BasicDataSetRenderer {

    DotLegendRenderer(DataSet... dataSets) {
        super(dataSets);
    }

    @Override
    public boolean drawLegendSymbol(DataSetNode style, Canvas canvas) {
        var gc = canvas.getGraphicsContext2D();
        gc.setFill(style.getLineColor());
        gc.fillOval(0, 0, canvas.getWidth(), canvas.getHeight());
        return true;
    }

}
