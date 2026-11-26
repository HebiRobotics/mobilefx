package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.Chart;
import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.Axis;
import io.fair_acc.chartfx.plugins.ChartPlugin;
import io.fair_acc.dataset.DataSet;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.util.Locale;
import java.util.function.DoubleFunction;

/**
 * Mobile-first touch interaction plugin for ChartFX {@link XYChart}s.
 * <ul>
 *     <li><b>Two-finger pinch &amp; pan:</b> zooms anchored at the fingers' midpoint and pans smoothly while consuming
 *     touch events so an enclosing {@code ScrollPane} does not jitter.</li>
 *     <li><b>One-finger horizontal pan (when zoomed):</b> pans the zoomed X-axis while letting vertical drags scroll
 *     the page. When unzoomed, single-finger drags pass through untouched to the {@code ScrollPane}.</li>
 *     <li><b>Long-press + drag crosshair:</b> holding one finger for 250 ms reveals a Prism fast-path vertical hairline
 *     ({@link Region}) and floating readout pill ({@link Label}) snapped to the nearest data point.</li>
 *     <li><b>Double-tap:</b> resets zoom and re-enables auto-ranging.</li>
 *     <li><b>Desktop bonus:</b> mouse-wheel / trackpad zoom and double-click reset.</li>
 * </ul>
 */
public final class TouchChartPlugin extends ChartPlugin {

    public enum AxisMode {
        X_ONLY,
        XY
    }

    public TouchChartPlugin(AxisMode mode) {
        this.mode = mode;
        setAddButtonsToToolBar(false);

        crosshairLine.getStyleClass().add("touch-chart-crosshair");
        crosshairLine.setManaged(false);
        crosshairLine.setMouseTransparent(true);
        crosshairLine.setVisible(false);

        readoutPill.getStyleClass().add("touch-chart-readout");
        readoutPill.setManaged(false);
        readoutPill.setMouseTransparent(true);
        readoutPill.setVisible(false);

        getChartChildren().addAll(crosshairLine, readoutPill);

        longPressTimer.setOnFinished(event -> {
            if (singleFingerDown && !moved && !twoFingers) {
                scrubbing = true;
                updateCrosshair(pressSceneX);
            }
        });

        chartProperty().addListener((obs, oldChart, newChart) -> {
            if (oldChart != null) {
                detach(oldChart);
            }
            if (newChart != null) {
                attach(newChart);
            }
        });
    }

    public void setXFormatter(DoubleFunction<String> formatter) {
        this.xFormatter = formatter != null ? formatter : TouchChartPlugin::defaultFormat;
    }

    public void setYFormatter(DoubleFunction<String> formatter) {
        this.yFormatter = formatter != null ? formatter : TouchChartPlugin::defaultFormat;
    }

    public BooleanProperty zoomedProperty() {
        return zoomed;
    }

    public boolean isZoomed() {
        return zoomed.get();
    }

    /** Restores auto-ranging on the managed axes and hides the crosshair. */
    public void resetZoom() {
        var xy = xyChart();
        if (xy == null) {
            return;
        }
        xy.getXAxis().setAutoRanging(true);
        if (mode == AxisMode.XY) {
            xy.getYAxis().setAutoRanging(true);
        }
        zoomed.set(false);
        hideCrosshair();
    }

    private void attach(Chart chart) {
        var plot = chart.getPlotArea();
        plot.addEventHandler(TouchEvent.ANY, touchHandler);
        plot.addEventHandler(MouseEvent.MOUSE_PRESSED, mousePressedHandler);
        plot.addEventHandler(MouseEvent.MOUSE_DRAGGED, mouseDraggedHandler);
        plot.addEventHandler(MouseEvent.MOUSE_RELEASED, mouseReleasedHandler);
        plot.addEventHandler(ScrollEvent.SCROLL, scrollHandler);
        plot.addEventHandler(ZoomEvent.ZOOM, zoomHandler);
    }

    private void detach(Chart chart) {
        longPressTimer.stop();
        hideCrosshair();
        var plot = chart.getPlotArea();
        plot.removeEventHandler(TouchEvent.ANY, touchHandler);
        plot.removeEventHandler(MouseEvent.MOUSE_PRESSED, mousePressedHandler);
        plot.removeEventHandler(MouseEvent.MOUSE_DRAGGED, mouseDraggedHandler);
        plot.removeEventHandler(MouseEvent.MOUSE_RELEASED, mouseReleasedHandler);
        plot.removeEventHandler(ScrollEvent.SCROLL, scrollHandler);
        plot.removeEventHandler(ZoomEvent.ZOOM, zoomHandler);
    }

    private void onTouch(TouchEvent event) {
        if (event.getEventType() == TouchEvent.TOUCH_PRESSED && event.getTouchCount() == 1) {
            twoFingers = false;
            fingers = 0;
        }
        int count = 0;
        double cx = 0;
        double cy = 0;
        for (TouchPoint point : event.getTouchPoints()) {
            if (point.getState() != TouchPoint.State.RELEASED) {
                count++;
                cx += point.getSceneX();
                cy += point.getSceneY();
            }
        }
        if (count >= 2) {
            longPressTimer.stop();
            hideCrosshair();
            cx /= count;
            cy /= count;
            double spreadX = 0;
            double spreadY = 0;
            double spread = 0;
            for (TouchPoint point : event.getTouchPoints()) {
                if (point.getState() != TouchPoint.State.RELEASED) {
                    double dx = point.getSceneX() - cx;
                    double dy = point.getSceneY() - cy;
                    spreadX += Math.abs(dx);
                    spreadY += Math.abs(dy);
                    spread += Math.hypot(dx, dy);
                }
            }
            if (count == fingers && spread > MIN_SPREAD && lastSpread > MIN_SPREAD) {
                double factor = spread / lastSpread;
                boolean zoomX = true;
                boolean zoomY = mode == AxisMode.XY;
                // Directional pinch when XY is enabled: mostly horizontal -> X, mostly vertical -> Y
                if (mode == AxisMode.XY) {
                    if (spreadX > spreadY * 1.8) {
                        zoomY = false;
                    } else if (spreadY > spreadX * 1.8) {
                        zoomX = false;
                    }
                }
                panAndZoom(cx - lastCenterX, cy - lastCenterY, cx, cy, zoomX ? factor : 1.0, zoomY ? factor : 1.0);
            }
            twoFingers = true;
            lastCenterX = cx;
            lastCenterY = cy;
            lastSpread = spread;
            event.consume();
        } else if (twoFingers && count == 0) {
            twoFingers = false;
        }
        fingers = count;
    }

    private void onMousePressed(MouseEvent event) {
        singleFingerDown = true;
        moved = false;
        panning = false;
        scrubbing = false;
        pressSceneX = lastMouseX = event.getSceneX();
        pressSceneY = lastMouseY = event.getSceneY();
        longPressTimer.playFromStart();
    }

    private void onMouseDragged(MouseEvent event) {
        double dx = event.getSceneX() - lastMouseX;
        double dy = event.getSceneY() - lastMouseY;
        lastMouseX = event.getSceneX();
        lastMouseY = event.getSceneY();

        double totalDx = lastMouseX - pressSceneX;
        double totalDy = lastMouseY - pressSceneY;
        if (!moved && Math.hypot(totalDx, totalDy) > TAP_SLOP) {
            moved = true;
            longPressTimer.stop();
        }
        if (twoFingers) {
            event.consume();
            return;
        }
        if (scrubbing) {
            updateCrosshair(event.getSceneX());
            event.consume();
            return;
        }
        // Only pan with a single finger when zoomed in AND drag is predominantly horizontal (so vertical scroll still works)
        if (zoomed.get() && moved) {
            if (!panning && Math.abs(totalDx) > Math.abs(totalDy) * 1.3) {
                panning = true;
            }
            if (panning) {
                panAndZoom(dx, mode == AxisMode.XY ? dy : 0, event.getSceneX(), event.getSceneY(), 1.0, 1.0);
                event.consume();
            }
        }
    }

    private void onMouseReleased(MouseEvent event) {
        longPressTimer.stop();
        singleFingerDown = false;
        if (scrubbing) {
            scrubbing = false;
            hideCrosshair();
            event.consume();
            return;
        }
        if (panning) {
            panning = false;
            event.consume();
            return;
        }
        if (!moved && !twoFingers && event.getClickCount() == 2) {
            resetZoom();
            event.consume();
        }
    }

    private void onScroll(ScrollEvent event) {
        if (!event.isDirect() && !event.isInertia() && event.getDeltaY() != 0) {
            double factor = Math.exp(event.getDeltaY() * WHEEL_ZOOM);
            panAndZoom(0, 0, event.getSceneX(), event.getSceneY(), factor, mode == AxisMode.XY ? factor : 1.0);
            event.consume();
        }
    }

    private void onZoom(ZoomEvent event) {
        if (!event.isDirect() && !event.isInertia() && event.getZoomFactor() > 0) {
            double f = event.getZoomFactor();
            panAndZoom(0, 0, event.getSceneX(), event.getSceneY(), f, mode == AxisMode.XY ? f : 1.0);
            event.consume();
        }
    }

    private void panAndZoom(double panDx, double panDy, double anchorSceneX, double anchorSceneY, double zoomX, double zoomY) {
        var xy = xyChart();
        if (xy == null) {
            return;
        }
        var xAxis = xy.getXAxis();
        var yAxis = xy.getYAxis();
        Point2D anchor = sceneToPlot(xy, anchorSceneX, anchorSceneY);
        if (anchor == null) {
            return;
        }

        if (zoomX != 1.0 || panDx != 0.0) {
            applyAxisTransform(xAxis, anchor.getX(), panDx, zoomX, true);
            zoomed.set(true);
        }
        if (mode == AxisMode.XY && (zoomY != 1.0 || panDy != 0.0)) {
            applyAxisTransform(yAxis, anchor.getY(), panDy, zoomY, false);
            zoomed.set(true);
        }
    }

    private static void applyAxisTransform(Axis axis, double anchorDisplay, double panDeltaDisplay, double zoomFactor, boolean horizontal) {
        double min = axis.getMin();
        double max = axis.getMax();
        if (!Double.isFinite(min) || !Double.isFinite(max) || max <= min) {
            return;
        }
        double length = axis.getLength();
        if (length <= 1.0) {
            return;
        }
        axis.setAutoRanging(false);

        if (axis.isLogAxis()) {
            double logMin = Math.log10(Math.max(min, 1e-12));
            double logMax = Math.log10(Math.max(max, 1e-12));
            double logSpan = logMax - logMin;
            if (logSpan <= 1e-9) {
                return;
            }
            double frac = Math.clamp(anchorDisplay / length, 0.0, 1.0);
            double anchorLog = logMin + frac * logSpan;
            double newSpan = Math.clamp(logSpan / zoomFactor, 0.05, 12.0);
            double panLog = (panDeltaDisplay / length) * newSpan;
            double newLogMin = Math.max(0.0, anchorLog - frac * newSpan - panLog);
            double newLogMax = newLogMin + newSpan;
            axis.set(Math.pow(10.0, newLogMin), Math.pow(10.0, newLogMax));
            return;
        }

        double span = max - min;
        double anchorVal = axis.getValueForDisplay(anchorDisplay);
        if (!Double.isFinite(anchorVal)) {
            anchorVal = (min + max) * 0.5;
        }
        double newSpan = Math.max(span / zoomFactor, 1e-9);
        double frac = (anchorVal - min) / span;
        double panVal = (panDeltaDisplay / length) * newSpan * (horizontal ? -1.0 : 1.0);
        double newMin = anchorVal - frac * newSpan + panVal;
        double newMax = newMin + newSpan;
        axis.set(newMin, newMax);
    }

    private void updateCrosshair(double sceneX) {
        var xy = xyChart();
        if (xy == null) {
            return;
        }
        var plot = xy.getPlotArea();
        Point2D local = plot.sceneToLocal(sceneX, 0);
        double plotW = plot.getWidth();
        double plotH = plot.getHeight();
        if (plotW <= 1 || plotH <= 1) {
            return;
        }
        double x = Math.clamp(local.getX(), 0, plotW);
        crosshairLine.resizeRelocate(Math.round(x), 0, 1, plotH);
        crosshairLine.setVisible(true);

        double xVal = xy.getXAxis().getValueForDisplay(x);
        var text = new StringBuilder(xFormatter.apply(xVal));
        for (var renderer : xy.getRenderers()) {
            for (var node : renderer.getDatasetNodes()) {
                if (!node.isVisible()) {
                    continue;
                }
                var ds = node.getDataSet();
                if (ds == null || ds.getDataCount() == 0) {
                    continue;
                }
                int idx = Math.clamp(ds.getIndex(DataSet.DIM_X, xVal), 0, ds.getDataCount() - 1);
                double yVal = ds.get(DataSet.DIM_Y, idx);
                if (Double.isFinite(yVal)) {
                    text.append(" · ").append(ds.getName()).append(" ").append(yFormatter.apply(yVal));
                }
            }
        }
        readoutPill.setText(text.toString());
        readoutPill.autosize();
        double pillW = readoutPill.prefWidth(-1);
        double pillH = readoutPill.prefHeight(-1);
        double pillX = Math.clamp(x - pillW * 0.5, 4, Math.max(4, plotW - pillW - 4));
        readoutPill.resizeRelocate(Math.round(pillX), 4, pillW, pillH);
        readoutPill.setVisible(true);
    }

    private void hideCrosshair() {
        crosshairLine.setVisible(false);
        readoutPill.setVisible(false);
    }

    private static Point2D sceneToPlot(XYChart xy, double sceneX, double sceneY) {
        Node xNode = (Node) xy.getXAxis();
        Node yNode = (Node) xy.getYAxis();
        Bounds xb = xNode.getLayoutBounds();
        Bounds yb = yNode.getLayoutBounds();
        if (xb.getWidth() <= 0 || yb.getHeight() <= 0) {
            return null;
        }
        double x = xNode.sceneToLocal(sceneX, sceneY).getX();
        double y = yNode.sceneToLocal(sceneX, sceneY).getY();
        return new Point2D(x, y);
    }

    private XYChart xyChart() {
        return getChart() instanceof XYChart xy ? xy : null;
    }

    private static String defaultFormat(double value) {
        if (!Double.isFinite(value)) {
            return "-";
        }
        double abs = Math.abs(value);
        if (abs >= 1000) {
            return String.format(Locale.ROOT, "%.0f", value);
        }
        if (abs >= 10) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static final double TAP_SLOP = 8.0;
    private static final double MIN_SPREAD = 12.0;
    private static final double WHEEL_ZOOM = 0.003;

    private final AxisMode mode;
    private final BooleanProperty zoomed = new SimpleBooleanProperty(false);
    private final Region crosshairLine = new Region();
    private final Label readoutPill = new Label();
    private final PauseTransition longPressTimer = new PauseTransition(Duration.millis(250));

    private DoubleFunction<String> xFormatter = TouchChartPlugin::defaultFormat;
    private DoubleFunction<String> yFormatter = TouchChartPlugin::defaultFormat;

    private final EventHandler<TouchEvent> touchHandler = this::onTouch;
    private final EventHandler<MouseEvent> mousePressedHandler = this::onMousePressed;
    private final EventHandler<MouseEvent> mouseDraggedHandler = this::onMouseDragged;
    private final EventHandler<MouseEvent> mouseReleasedHandler = this::onMouseReleased;
    private final EventHandler<ScrollEvent> scrollHandler = this::onScroll;
    private final EventHandler<ZoomEvent> zoomHandler = this::onZoom;

    private boolean singleFingerDown;
    private boolean moved;
    private boolean panning;
    private boolean scrubbing;
    private boolean twoFingers;
    private int fingers;
    private double pressSceneX;
    private double pressSceneY;
    private double lastMouseX;
    private double lastMouseY;
    private double lastCenterX;
    private double lastCenterY;
    private double lastSpread;

}
