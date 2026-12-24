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
 * Lifts a control out of the page on iOS while the ContextMenu of the control is open. A preview of the control grows a
 * little in place, while everything below the menu layer blurs and dims. The preview moves back as the menu closes.
 * <p>
 * By default the preview is a picture of the control with a shadow in the same shape. A preview set by the app
 * ({@link Menus#setPreview}) also gets a platter with the fill and the corners of the menu. The control stays in place
 * with an opacity of 0, so it keeps the focus. The press on the control ends right before the lift
 * ({@link ContextMenuPress}).
 * <p>
 * The blurred content is cached together with the blur, so at rest it renders only once unless something in it changes.
 * It gets the previous effect and cache settings back when the lift ends.
 * <p>
 * Similar to UIContextMenuInteraction in UIKit.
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

    // the moving platter, which the menu places between the scrim and the rows
    StackPane getPreview() {
        return preview;
    }

    // whether the app set the preview, instead of a picture of the control
    boolean isCustom() {
        return custom != null;
    }

    /**
     * Blurs the content and the layers of the root below the menus, hides the control, and shows the preview in its
     * place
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
     * Makes the preview move back toward the place and the size of the control
     */
    void startReturn() {
        returning = true;
        update();
    }

    /**
     * Shows the control again and removes the blur. Further calls do nothing.
     */
    void restore() {
        for (BlurredNode each : blurred) {
            each.node.setEffect(each.effect);
            each.node.setCache(each.cache);
            each.node.setCacheHint(each.hint);
        }
        blurred.clear();
        if (hidden) {
            // Set the value immediately and then restore the origin of the theme, so the theme rules can dim the
            // control on a press again. The value of the theme follows in the next CSS pass without a fade.
            owner.setOpacity(opacity);
            ((StyleableProperty<Number>) owner.opacityProperty()).applyStyle(opacityOrigin, opacity);
            Gestures.skipNextFades(owner);
            hidden = false;
        }
        preview.getChildren().clear();
    }

    /**
     * Places the preview at rest over the control. The picture is as large as the control. A preview set by the app has
     * its preferred size and is centered on the control, but it is at most as wide as the area of the menu.
     *
     * @param source   the bounds of the control in the menu
     * @param maxWidth [px] the width of the menu area
     * @return the bounds of the lifted preview without a shift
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
     * @param progress from the place of the control (0) to the lift (1), can go above 1 with the spring
     * @param dim      the amount of blur below the menus from none (0) to full (1), the same as the opacity of the
     *                 scrim
     */
    void setProgress(double progress, double dim) {
        this.progress = progress;
        for (BlurredNode each : blurred) {
            each.blur.setRadius(BLUR_RADIUS * dim);
        }
        update();
    }

    // While the preview moves, only the cached picture is scaled. At rest the preview is rendered again at the final
    // size.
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

    // the effect and the cache settings of a node before the blur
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
    // the preview set by the app, null for a picture of the control
    private final Node custom;
    private final StackPane preview = new StackPane();
    private final List<BlurredNode> blurred = new ArrayList<>();
    // whether the lift hid the control, and its opacity before
    private boolean hidden;
    private double opacity;
    private StyleOrigin opacityOrigin;
    // the scale at which the preview fits into the place of the control, and whether it is moving back
    private double rest = 1;
    private boolean returning;
    private double progress;
    // [px]
    private double shiftX;
    private double shiftY;

    // the scale of the lifted picture, not measured
    static final double LIFT_SCALE = 1.04;
    // [px] the radius of the blur at the full dim, not measured
    static final double BLUR_RADIUS = 20;

}
