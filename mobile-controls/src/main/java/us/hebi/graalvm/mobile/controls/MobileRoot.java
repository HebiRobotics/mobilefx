package us.hebi.graalvm.mobile.controls;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.util.EnumMap;
import java.util.Map;

/**
 * Root of the scene: the app as its content, usually a {@link Shell}, and above it one layer each for
 * sheets, dialogs, popovers, snackbars, menus and tooltips, in that order. A layer is unmanaged and so a
 * layout root of its own: an overlay that shows, moves or resizes never lays out the content, and the
 * content never lays out an overlay. An empty layer has no background and is not picked, so a touch goes
 * through to the content. A control finds its root with {@link #of}.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class MobileRoot extends Region {

    // bottom to top
    enum Layer {SHEET, DIALOG, POPOVER, SNACKBAR, MENU, TOOLTIP}

    public MobileRoot() {
        getStyleClass().add("mobile-root");
        for (Layer layer : Layer.values()) {
            var region = new LayerRegion();
            layers.put(layer, region);
            getChildren().add(region);
        }
        // a tooltip never takes a tap
        layers.get(Layer.TOOLTIP).setMouseTransparent(true);
        content.addListener((obs, old, node) -> {
            if (old != null) {
                getChildren().remove(old);
            }
            if (node != null) {
                getChildren().add(0, node);
            }
        });
        keyboard.addListener(obs -> layOutOverlays());
    }

    public MobileRoot(Node content) {
        this();
        setContent(content);
    }

    /**
     * The nearest root above the node or the node itself, null without one
     */
    public static MobileRoot of(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof MobileRoot root) {
                return root;
            }
        }
        return null;
    }

    /**
     * The app, which fills the root and gives it its minimum, preferred and maximum size
     */
    public ObjectProperty<Node> contentProperty() {
        return content;
    }

    public Node getContent() {
        return content.get();
    }

    public void setContent(Node content) {
        this.content.set(content);
    }

    /**
     * Shows an app's own overlay above sheets and dialogs and below menus and tooltips. It gets the root's
     * size and places what it shows in its layoutChildren, the keyboard through {@link #getKeyboard}. With
     * pickOnBounds false a touch goes through to what is below where it draws nothing. Back leaves it alone.
     */
    public void showOverlay(Region overlay) {
        show(Layer.POPOVER, overlay);
    }

    public void hideOverlay(Region overlay) {
        hide(Layer.POPOVER, overlay);
    }

    /**
     * Closes the topmost tooltip, menu, popover, dialog or sheet, a snackbar stays
     *
     * @return false when none showed
     */
    public boolean back() {
        for (Layer layer : BACK_ORDER) {
            var children = layers.get(layer).children();
            for (int i = children.size() - 1; i >= 0; i--) {
                if (children.get(i) instanceof Overlay overlay && overlay.isShowing()) {
                    overlay.close();
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Tells the overlays about the keyboard in step with the system's own animation
     *
     * @param height [px] the keyboard's overlap of the scene from its bottom edge, 0 when it hides
     */
    public void setKeyboard(double height, Duration duration, Interpolator curve) {
        if (keyboardMotion != null) {
            keyboardMotion.stop();
            keyboardMotion = null;
        }
        if (!Motion.isOn(this) || duration.lessThanOrEqualTo(Duration.ZERO)) {
            keyboard.set(height);
            return;
        }
        keyboardMotion = new Timeline(new KeyFrame(duration, new KeyValue(keyboard, height, curve)));
        keyboardMotion.setOnFinished(e -> keyboardMotion = null);
        keyboardMotion.play();
    }

    /**
     * [px] how far the keyboard covers the root right now, also during its animation
     */
    public double getKeyboard() {
        double height = keyboard.get();
        var scene = getScene();
        if (height <= 0 || scene == null) {
            return height;
        }
        // the keyboard covers the scene below the root first, e.g. the safe area the app pads the scene by
        double below = scene.getHeight() - localToScene(getLayoutBounds()).getMaxY();
        return Math.max(0, height - below);
    }

    // on top of the layer's other overlays
    void show(Layer layer, Node overlay) {
        var children = layers.get(layer).children();
        if (!children.contains(overlay)) {
            children.add(overlay);
        }
    }

    void hide(Layer layer, Node overlay) {
        layers.get(layer).children().remove(overlay);
    }

    Region getLayer(Layer layer) {
        return layers.get(layer);
    }

    // an overlay places itself by the keyboard, and its layer would not lay it out again at the same size
    private void layOutOverlays() {
        for (LayerRegion layer : layers.values()) {
            for (Node overlay : layer.children()) {
                if (overlay instanceof Parent parent) {
                    parent.requestLayout();
                }
            }
        }
    }

    @Override
    protected void layoutChildren() {
        double x = snappedLeftInset();
        double y = snappedTopInset();
        double width = getWidth() - x - snappedRightInset();
        double height = getHeight() - y - snappedBottomInset();
        for (Node child : getChildren()) {
            child.resizeRelocate(x, y, width, height);
        }
    }

    @Override
    public Orientation getContentBias() {
        return getContent() == null ? null : getContent().getContentBias();
    }

    @Override
    protected double computeMinWidth(double height) {
        return snappedLeftInset() + snappedRightInset() + (getContent() == null ? 0 : getContent().minWidth(height));
    }

    @Override
    protected double computeMinHeight(double width) {
        return snappedTopInset() + snappedBottomInset() + (getContent() == null ? 0 : getContent().minHeight(width));
    }

    @Override
    protected double computePrefWidth(double height) {
        return snappedLeftInset() + snappedRightInset() + (getContent() == null ? 0 : getContent().prefWidth(height));
    }

    @Override
    protected double computePrefHeight(double width) {
        return snappedTopInset() + snappedBottomInset() + (getContent() == null ? 0 : getContent().prefHeight(width));
    }

    @Override
    protected double computeMaxWidth(double height) {
        return getContent() == null ? Double.MAX_VALUE
                : snappedLeftInset() + snappedRightInset() + getContent().maxWidth(height);
    }

    @Override
    protected double computeMaxHeight(double width) {
        return getContent() == null ? Double.MAX_VALUE
                : snappedTopInset() + snappedBottomInset() + getContent().maxHeight(width);
    }

    // Each overlay gets the layer's size minus its padding and places what it shows itself. Without
    // children it has nothing to lay out, style or pick.
    private static final class LayerRegion extends Region {

        LayerRegion() {
            setManaged(false);
            setPickOnBounds(false);
        }

        ObservableList<Node> children() {
            return getChildren();
        }

        @Override
        protected void layoutChildren() {
            double x = snappedLeftInset();
            double y = snappedTopInset();
            double width = getWidth() - x - snappedRightInset();
            double height = getHeight() - y - snappedBottomInset();
            for (Node child : getChildren()) {
                child.resizeRelocate(x, y, width, height);
            }
        }

    }

    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");
    private final Map<Layer, LayerRegion> layers = new EnumMap<>(Layer.class);
    private final DoubleProperty keyboard = new SimpleDoubleProperty();
    private Timeline keyboardMotion;

    // top to bottom, back leaves a snackbar alone as Android's does
    private static final Layer[] BACK_ORDER = {Layer.TOOLTIP, Layer.MENU, Layer.POPOVER, Layer.DIALOG, Layer.SHEET};

}
