package us.hebi.mobilefx.controls;

import javafx.css.StyleOrigin;
import javafx.css.StyleableProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Control;
import javafx.scene.effect.Effect;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;

import java.util.ArrayList;
import java.util.List;

/**
 * The lift of a control's ContextMenu on iOS, as UIContextMenuInteraction's. A preview of the control grows a little
 * in the control's place while what lies under the menu layer blurs and dims. It goes back into that place as the
 * menu closes. A picture of the control has only a shadow in its own shape. The app's own preview
 * ({@link Menus#setPreview}) also gets a platter with the menu's fill and corners. The control stays in its place at
 * opacity 0, so it keeps its focus, and its press ended at once before the lift ({@link ContextMenuPress}). What the
 * lift blurs is cached with the blur, so the blurred content renders once at rest unless something in it changes. When
 * the lift ends, that content goes back to its own effect and cache.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
final class ContextMenuLift {

    ContextMenuLift(Control owner) {
        this.owner = owner;
        custom = Menus.getPreview(owner);
        preview.getStyleClass().add("preview");
        if (custom != null) {
            preview.getStyleClass().add("custom");
        }
        preview.setMouseTransparent(true);
        preview.setCache(true);
    }

    // the platter that moves, shown by the menu between its scrim and its rows
    StackPane getPreview() {
        return preview;
    }

    // whether it lifts the app's own preview rather than a picture of the control
    boolean isCustom() {
        return custom != null;
    }

    /**
     * Blurs the content and the layers of the root below its menus, hides the control and shows its preview in its
     * place, starting from the size the press shrank it to
     */
    void lift(MobileRoot root) {
        if (custom != null) {
            preview.getChildren().setAll(custom);
        } else {
            var window = owner.getScene().getWindow();
            var parameters = new SnapshotParameters();
            parameters.setFill(Color.TRANSPARENT);
            parameters.setTransform(Transform.scale(window == null ? 1 : window.getRenderScaleX(), window == null ? 1 : window.getRenderScaleY()));
            var picture = new ImageView(owner.snapshot(parameters, null));
            picture.setFitWidth(owner.getLayoutBounds().getWidth());
            picture.setFitHeight(owner.getLayoutBounds().getHeight());
            preview.getChildren().setAll(picture);
        }
        var menus = root.getLayer(MobileRoot.Layer.MENU);
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child == menus) {
                break;
            }
            if (child.isVisible() && !(child instanceof MobileRoot.LayerRegion layer && layer.getNodes().isEmpty())) {
                var each = new BlurredNode(child);
                blurred.add(each);
                child.setEffect(each.blur);
                child.setCacheHint(CacheHint.DEFAULT);
                child.setCache(true);
            }
        }
        opacity = owner.getOpacity();
        opacityOrigin = ((StyleableProperty<?>) owner.opacityProperty()).getStyleOrigin();
        owner.setOpacity(0);
        hidden = true;
    }

    /**
     * Moves back toward the control's place and size from now on
     */
    void startReturn() {
        returning = true;
        update();
    }

    /**
     * Shows the control again and restores what was blurred, once
     */
    void restore() {
        for (BlurredNode each : blurred) {
            each.node.setEffect(each.effect);
            each.node.setCache(each.cache);
            each.node.setCacheHint(each.hint);
        }
        blurred.clear();
        if (hidden) {
            // the value at once, then the theme's origin back, so its rules dim the control on a press again. The
            // theme's own value comes in the next CSS pass without a fade
            owner.setOpacity(opacity);
            ((StyleableProperty<Number>) owner.opacityProperty()).applyStyle(opacityOrigin, opacity);
            Gestures.skipNextFades(owner);
            hidden = false;
        }
        preview.getChildren().clear();
    }

    /**
     * Places the preview at rest over the control's place. The picture is as large as the control. The app's own
     * preview has its preferred size around the control's middle, at most as wide as the menu's area
     *
     * @param source the control's bounds in the menu
     * @param maxWidth [px] of the menu's area
     * @return where the lifted preview is without a shift
     */
    Bounds placePreview(Bounds source, double maxWidth) {
        double width = custom == null ? source.getWidth() : preview.snapSizeX(Math.min(preview.prefWidth(-1), maxWidth));
        double height = custom == null ? source.getHeight() : preview.snapSizeY(preview.prefHeight(width));
        preview.resizeRelocate(source.getCenterX() - width / 2, source.getCenterY() - height / 2, width, height);
        if (custom != null && width > 0 && height > 0) {
            rest = Math.min(1, Math.min(source.getWidth() / width, source.getHeight() / height));
        }
        double lifted = custom == null ? LIFT_SCALE : 1;
        update();
        return new BoundingBox(source.getCenterX() - width * lifted / 2, source.getCenterY() - height * lifted / 2,
                width * lifted, height * lifted);
    }

    /**
     * @param shiftX [px] how far the lifted preview moves right to stay inside the area of the menu
     * @param shiftY [px] how far the lifted preview moves down to make room for the menu
     */
    void setShift(double shiftX, double shiftY) {
        this.shiftX = shiftX;
        this.shiftY = shiftY;
        update();
    }

    /**
     * @param progress from the control's place (0) to the lift (1), may pass 1 with the spring
     * @param dim of what lies under the menus, from none (0) to the full blur (1), as the scrim's
     */
    void setProgress(double progress, double dim) {
        this.progress = progress;
        for (BlurredNode each : blurred) {
            each.blur.setRadius(BLUR_RADIUS * dim);
        }
        update();
    }

    // a cached picture scales while it moves. At rest it renders again at its size
    void setMoving(boolean moving) {
        preview.setCacheHint(moving ? CacheHint.SCALE : CacheHint.DEFAULT);
    }

    private void update() {
        double to = custom == null ? LIFT_SCALE : 1;
        // the picture starts from the size the press shrank the control to
        double from = custom == null && !returning ? ContextMenuPress.PRESS_SCALE : rest;
        double scale = from + (to - from) * progress;
        preview.setScaleX(scale);
        preview.setScaleY(scale);
        preview.setTranslateX(shiftX * progress);
        preview.setTranslateY(shiftY * progress);
    }

    // what a node under the menus had before its blur
    private static final class BlurredNode {

        BlurredNode(Node node) {
            this.node = node;
            effect = node.getEffect();
            cache = node.isCache();
            hint = node.getCacheHint();
        }

        final Node node;
        final Effect effect;
        final boolean cache;
        final CacheHint hint;
        final GaussianBlur blur = new GaussianBlur(BLUR_RADIUS);

    }

    private final Control owner;
    // the app's own preview, null for the picture
    private final Node custom;
    private final StackPane preview = new StackPane();
    private final List<BlurredNode> blurred = new ArrayList<>();
    // whether the lift hid the control, and its opacity before
    private boolean hidden;
    private double opacity;
    private StyleOrigin opacityOrigin;
    // the scale of the control's place, and whether the preview goes back to it
    private double rest = 1;
    private boolean returning;
    private double progress;
    // [px]
    private double shiftX;
    private double shiftY;

    // the picture over the control, not measured
    static final double LIFT_SCALE = 1.04;
    // [px] of the blur under the dim, not measured
    static final double BLUR_RADIUS = 20;

}
