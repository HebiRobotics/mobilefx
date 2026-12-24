package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Side;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Scale;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * A menu in the scene, on the menu layer of the {@link MobileRoot} above the control that opens it, in place of the
 * stock ContextMenu's window. On iOS it is UIMenu over its button. On Android it is Material 3's menu below the
 * button, or above it without room. It stays inside the root, the safe area, and above the keyboard, and scrolls
 * where it is taller than that. It follows its control when a page scrolls.
 * <p>
 * A press beside it closes it and goes no further. The exception is a box's list of values in the Android theme,
 * which passes the press on as the exposed dropdown menu does. The menu takes no focus. A ComboBox's list and a
 * DatePicker's calendar show in it in place of rows. So does an app's ContextMenu at a point of a node
 * ({@link Menus#show}).
 * <p>
 * On iOS a long press on a control lifts it as UIContextMenuInteraction does, with the menu below or above its
 * preview ({@link Menus#setPreview}). Compose's menu has no lift, so on Android the menu opens at the finger. The
 * container's fill and shadow are a node of their own under the rows that renders once per size, so a row that
 * lights up repaints no shadow.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class SceneMenu extends Region implements BackClosable {

    // Menus.show's, also the root's for the ContextMenu of a control
    static void show(ContextMenu menu, Node anchor, double sceneX, double sceneY) {
        show(menu, anchor, new Point2D(sceneX, sceneY), false);
    }

    // for Menus.show at a node, placed like the menu of a MenuButton
    static void show(ContextMenu menu, Node anchor) {
        show(menu, anchor, null, false);
    }

    /**
     * As show, for a long press on the control. On iOS the control is lifted out of the page with the menu at its
     * preview.
     */
    static void showLifted(ContextMenu menu, Control control, double sceneX, double sceneY) {
        show(menu, control, new Point2D(sceneX, sceneY), true);
    }

    // at the point in the scene, or placed at the anchor when the point is null
    private static void show(ContextMenu menu, Node anchor, Point2D scene, boolean lifts) {
        var root = MobileRoot.of(anchor);
        if (root == null && scene == null) {
            menu.show(anchor, Side.BOTTOM, 0, 0);
            return;
        }
        if (root == null) {
            var onScreen = anchor.localToScreen(anchor.sceneToLocal(scene));
            if (onScreen != null) {
                menu.show(anchor, onScreen.getX(), onScreen.getY());
            }
            return;
        }
        // as the stock show
        if (menu.getItems().isEmpty()) {
            return;
        }
        // its last one fires onHidden before the next onShowing, also on its way out
        if (menu.getProperties().get(SceneMenu.class) instanceof SceneMenu last && last.root != null) {
            last.close();
            last.removeFromLayer();
        }
        boolean ios = MobileTheme.getPlatform().isIos();
        var lift = lifts && ios && anchor instanceof Control control ? new ContextMenuLift(control) : null;
        var shown = new SceneMenu(anchor, false, () -> {
        }, menu, lift == null && scene != null ? anchor.sceneToLocal(scene) : null, lift);
        menu.getProperties().put(SceneMenu.class, shown);
        Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
        shown.show(root, menu.getItems(), -1, ios && lift == null);
        Event.fireEvent(menu, new WindowEvent(menu, WindowEvent.WINDOW_SHOWN));
    }

    /**
     * @param opener   the control the menu belongs to and is placed at
     * @param dropDown a box's list of values, at least as wide as the box, instead of a menu of actions
     * @param onClose  when the menu closes other than through {@link #close}, for the control to follow
     */
    SceneMenu(Region opener, boolean dropDown, Runnable onClose) {
        this(opener, dropDown, onClose, null, null, null);
    }

    private SceneMenu(Node opener, boolean dropDown, Runnable onClose, ContextMenu model, Point2D at, ContextMenuLift lift) {
        this.opener = opener;
        this.dropDown = dropDown;
        this.onClose = onClose;
        this.model = model;
        this.at = at;
        this.lift = lift;
        getStyleClass().add("scene-menu");
        // a press beside the card goes to what is under it, unless the scrim takes it
        setPickOnBounds(false);
        scrim.getStyleClass().add("scrim");
        // UIKit's "Dismiss popup" over the dimming view, as a screen reader cannot tap outside
        scrim.setAccessibleRole(AccessibleRole.BUTTON);
        scrim.setAccessibleText(Messages.get("popup.dismiss"));
        scrim.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            event.consume();
            hide();
        });
        // a finger from the scrim does not scroll the page
        scrim.addEventHandler(ScrollEvent.ANY, ScrollEvent::consume);
        surface.getStyleClass().add("menu-surface");
        surface.setCache(true);
        surface.setCacheHint(CacheHint.SPEED);
        surface.setMouseTransparent(true);
        card.getStyleClass().add("context-menu");
        if (model != null) {
            for (String styleClass : model.getStyleClass()) {
                if (!styleClass.equals("context-menu")) {
                    card.getStyleClass().add(styleClass);
                }
            }
        }
        card.setAccessibleRole(AccessibleRole.CONTEXT_MENU);
        frame.setAutoSizeChildren(false);
        frame.getTransforms().add(scale);
        getChildren().addAll(scrim, frame);
        if (lift != null) {
            // the scrim dims while the preview lies between it and the rows
            pseudoClassStateChanged(LIFTED, true);
            getChildren().add(1, lift.getPreview());
        }
    }

    /**
     * Shows the items on the root's menu layer in place of the menu already on that layer
     *
     * @param selected the index of the item in the middle of a menu that scrolls, -1 for its start
     * @param over     lies over the opener from the edge of what the theme draws of it, as UIMenu does, instead of
     *                 below or above it
     */
    void show(MobileRoot root, List<? extends MenuItem> items, int selected, boolean over) {
        hideOtherMenus(root);
        rows.setItems(items);
        rows.reveal(selected);
        showOn(root, over);
    }

    /**
     * Shows a ComboBox's list or a DatePicker's calendar in place of rows, in the container of their stock popup. The
     * node stays in the menu after the hide until something else takes it, such as the stock popup.
     */
    void show(MobileRoot root, Region content, boolean over) {
        hideOtherMenus(root);
        this.content = content;
        if (content.getParent() != card) {
            // the themes' rules for a list and a calendar hang on the stock popup's style class
            card.getStyleClass().setAll("combo-box-popup");
            card.getChildren().setAll(content);
            if (content instanceof CalendarView) {
                surface.getStyleClass().setAll("menu-surface", "calendar-surface");
            }
        }
        showOn(root, over);
    }

    // There is one menu per root. This menu is replaced as well if it is still closing.
    private void hideOtherMenus(MobileRoot root) {
        for (Node overlay : root.getLayer(MobileRoot.Layer.MENU).copyChildren()) {
            if (overlay instanceof SceneMenu menu && menu != this) {
                menu.hide();
                // the page's blur belongs to one lift at a time, also while one goes back
                if (menu.lift != null) {
                    menu.removeFromLayer();
                }
            }
        }
        if (this.root != null) {
            removeFromLayer();
        }
    }

    private void showOn(MobileRoot root, boolean over) {
        this.root = root;
        this.over = over;
        showing = true;
        android = MobileTheme.getPlatform().isAndroid();
        // Android's exposed dropdown menu passes a tap beside it on, and a scrim would take it
        scrim.setVisible(!(android && dropDown));
        // placed in the next layout pass, after the opener, well before a finger moves past the slop onto a row
        requestLayout();
        if (lift != null) {
            lift.lift(root);
        }
        MobileRoot.inheritStyle(this, opener);
        root.show(MobileRoot.Layer.MENU, this);
        opener.localToSceneTransformProperty().addListener(openerMoved);
        opener.layoutBoundsProperty().addListener(openerMoved);
        opener.sceneProperty().addListener(openerMoved);
        // none for a root that is in no scene yet
        filtered = scrim.isVisible() ? null : getScene();
        if (filtered != null) {
            filtered.addEventFilter(MouseEvent.MOUSE_PRESSED, pressedInScene);
        }
        appear();
    }

    @Override
    public boolean isShowing() {
        return showing;
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        // a screen reader comes to "Dismiss popup" after the rows, as to UIKit's
        if (attribute == AccessibleAttribute.CHILDREN) {
            return FXCollections.observableArrayList(frame, scrim);
        }
        // the title of Compose's popup window, as a DropdownMenu is one
        Object pane = MobileRoot.queryPaneAttribute(attribute, Messages.get("pane.popup"));
        return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    /**
     * Closes it as back, a navigation, and a press beside the menu do
     */
    @Override
    public void hide() {
        if (showing) {
            close();
            onClose.run();
        }
    }

    /**
     * Fades out on Android, shrinks back toward its control on iOS, and leaves the layer
     */
    void close() {
        if (!showing) {
            return;
        }
        showing = false;
        if (model != null) {
            Event.fireEvent(model, new WindowEvent(model, WindowEvent.WINDOW_HIDING));
        }
        // what is under a menu that leaves takes the next touch
        setMouseTransparent(true);
        opener.localToSceneTransformProperty().removeListener(openerMoved);
        opener.layoutBoundsProperty().removeListener(openerMoved);
        opener.sceneProperty().removeListener(openerMoved);
        if (filtered != null) {
            filtered.removeEventFilter(MouseEvent.MOUSE_PRESSED, pressedInScene);
            filtered = null;
        }
        stopMotion();
        if (!Motion.isAnimated(this)) {
            removeFromLayer();
            return;
        }
        // with cross-fade it only fades
        boolean shrinks = !android && !Motion.isCrossFade(this);
        if (lift != null && shrinks) {
            // the preview springs back into the control's place while the menu shrinks into it
            lift.startReturn();
            var spring = new SpringTransition(PRECISION, value -> apply(value, value));
            spring.setValue(frame.getOpacity());
            spring.animateTo(0, Motion.MENU);
            play(spring, this::removeFromLayer);
            return;
        }
        double from = frame.getOpacity();
        Spring effects = android ? Motion.Token.FAST_EFFECTS.getSpring(scheme.get(), this) : null;
        var fade = Motion.createTransition(
                Motion.computeDuration(effects, android ? dropDown ? Motion.DROPDOWN_CLOSE : Motion.MENU_CLOSE : Motion.IOS_MENU_CLOSE),
                Motion.createCurve(effects, android ? Interpolator.LINEAR : Motion.IOS_MENU_CLOSING),
                fraction -> apply(shrinks ? 1 - fraction : 1, from * (1 - fraction)));
        play(fade, this::removeFromLayer);
    }

    /**
     * Lights the row under a finger that went down outside the menu, such as on the button that opened it
     *
     * @param sceneX of the finger, as sceneY
     */
    void highlightRowAt(double sceneX, double sceneY) {
        rows.highlightRowAt(sceneX, sceneY);
    }

    /**
     * Chooses the row that such a finger lifts on, like a tap on it
     */
    void chooseRowAt(double sceneX, double sceneY) {
        rows.chooseRowAt(sceneX, sceneY);
    }

    // the container with its padding, as large as the stock menu
    Region getCard() {
        return card;
    }

    private void removeFromLayer() {
        stopMotion();
        stopResize();
        rows.dispose();
        if (root != null) {
            root.hide(MobileRoot.Layer.MENU, this);
            root = null;
            if (model != null) {
                model.getProperties().remove(SceneMenu.class, this);
                Event.fireEvent(model, new WindowEvent(model, WindowEvent.WINDOW_HIDDEN));
            }
        }
        if (lift != null) {
            lift.restore();
        }
        setMouseTransparent(false);
        apply(1, 1);
    }

    // Closes a menu without a scrim after a press outside. A press on the opener does not count, because the opener
    // closes the menu itself.
    private void onScenePressed(MouseEvent event) {
        for (Node node = event.getTarget() instanceof Node target ? target : null; node != null; node = node.getParent()) {
            if (node == this || node == opener) {
                return;
            }
        }
        hide();
    }

    // an opener that left the scene closes the menu, such as a row that the app recreated
    private void onOpenerMoved() {
        if (opener.getScene() != getScene()) {
            hide();
        } else {
            requestLayout();
        }
    }

    // UIMenu springs out of the control, and the menu of Material 3 expands from the edge at the control
    private void appear() {
        stopMotion();
        if (!Motion.isAnimated(this)) {
            apply(1, 1);
            return;
        }
        if (Motion.isCrossFade(this)) {
            // With cross-fade the menu fades in instead of growing. UIMenu was not measured with this setting.
            var fade = Motion.createTransition(Motion.CROSS_FADE, Interpolator.LINEAR, fraction -> apply(1, fraction));
            apply(1, 0);
            play(fade, this::stopMotion);
        } else if (android && Motion.Token.FAST_SPATIAL.getSpring(scheme.get(), this) != null) {
            // DropdownMenu in Compose uses FastSpatial for the size and FastEffects for the opacity
            var size = Motion.Token.FAST_SPATIAL.getSpring(scheme.get(), this);
            var opacity = Motion.Token.FAST_EFFECTS.getSpring(scheme.get(), this);
            double sizeSeconds = Motion.computeDuration(size).toSeconds();
            double opacitySeconds = Motion.computeDuration(opacity).toSeconds();
            var sizeCurve = Motion.createCurve(size);
            var opacityCurve = Motion.createCurve(opacity);
            var expand = new Transition() {
                {
                    setCycleDuration(Duration.seconds(Math.max(sizeSeconds, opacitySeconds)));
                    setInterpolator(Interpolator.LINEAR);
                }

                @Override
                protected void interpolate(double fraction) {
                    double seconds = fraction * getCycleDuration().toSeconds();
                    apply(sizeCurve.interpolate(0.0, 1.0, Math.min(1, seconds / sizeSeconds)),
                            opacityCurve.interpolate(0.0, 1.0, Math.min(1, seconds / opacitySeconds)));
                }
            };
            apply(0, 0);
            play(expand, this::stopMotion);
        } else if (android) {
            var expand = Motion.createTransition(Motion.MENU_EXPAND, Motion.ENTER, fraction -> apply(fraction, fraction));
            apply(0, 0);
            play(expand, this::stopMotion);
        } else {
            var spring = new SpringTransition(PRECISION, value -> apply(value, value));
            spring.setValue(0);
            spring.animateTo(1, Motion.MENU);
            apply(0, 0);
            play(spring, this::stopMotion);
        }
    }

    // Other rows replaced the current ones, e.g., for a submenu. The height of the card changes with the spring of
    // UIMenu, FastSpatial in Compose, or the expansion of Views. With cross-fade it changes immediately, because the
    // rows fade anyway.
    private void animateHeight() {
        stopResize();
        resizeFrom = card.getHeight();
        if (!Motion.isAnimated(this) || Motion.isCrossFade(this) || resizeFrom <= 0) {
            return;
        }
        if (android) {
            var size = Motion.Token.FAST_SPATIAL.getSpring(scheme.get(), this);
            var curve = size == null ? Motion.ENTER : Motion.createCurve(size);
            var duration = size == null ? Motion.MENU_EXPAND : Motion.computeDuration(size);
            resize = Motion.createTransition(duration, Interpolator.LINEAR, fraction -> setResizeProgress(curve.interpolate(0.0, 1.0, fraction)));
        } else {
            var spring = new SpringTransition(PRECISION, this::setResizeProgress);
            spring.setValue(0);
            spring.animateTo(1, Motion.MENU);
            resize = spring;
        }
        setResizeProgress(0);
        resize.setOnFinished(event -> stopResize());
        resize.play();
    }

    private void setResizeProgress(double progress) {
        resizeProgress = progress;
        requestLayout();
    }

    private void stopResize() {
        if (resize != null) {
            resize.setOnFinished(null);
            resize.stop();
            resize = null;
            requestLayout();
        }
    }

    private void play(Animation animation, Runnable onFinished) {
        motion = animation;
        // A scaled menu repaints every row each frame (~15 ms for 26 rows on the S20). A cached one scales a texture.
        frame.setCacheHint(CacheHint.SCALE);
        frame.setCache(true);
        if (lift != null) {
            lift.setMoving(true);
        }
        animation.setOnFinished(event -> onFinished.run());
        animation.play();
    }

    private void stopMotion() {
        if (motion != null) {
            motion.setOnFinished(null);
            motion.stop();
            motion = null;
        }
        frame.setCache(false);
        frame.setCacheHint(CacheHint.DEFAULT);
        if (lift != null) {
            lift.setMoving(false);
        }
    }

    /**
     * @param size    from the start (0) to the rest (1), may pass it with the spring
     * @param opacity of the menu
     */
    private void apply(double size, double opacity) {
        boolean views = android && scheme.get() == MobileTheme.AndroidMotion.VIEWS;
        double from = views ? MATERIAL_FROM : android ? COMPOSE_FROM : IOS_FROM;
        double factor = from + (1 - from) * size;
        scale.setX(views ? 1 : factor);
        scale.setY(factor);
        frame.setOpacity(Math.min(1, Math.max(0, opacity)));
        if (lift != null) {
            double dim = Math.min(1, Math.max(0, opacity));
            lift.setProgress(size, dim);
            scrim.setOpacity(dim);
        }
    }

    // the part of the root that the system bars and the keyboard do not cover
    private Bounds computeArea() {
        double minX = 0;
        double minY = 0;
        double maxX = getWidth();
        double maxY = getHeight();
        var scene = getScene();
        var safe = MobileTheme.getSafeArea(opener);
        if (scene != null) {
            var inScene = Nodes.getSceneBounds(this);
            minX += Math.max(0, safe.getLeft() - inScene.getMinX());
            minY += Math.max(0, safe.getTop() - inScene.getMinY());
            maxX -= Math.max(0, inScene.getMaxX() - (scene.getWidth() - safe.getRight()));
            maxY -= Math.max(0, inScene.getMaxY() - (scene.getHeight() - safe.getBottom()));
        }
        if (root != null) {
            maxY = Math.min(maxY, getHeight() - root.getKeyboardOverlap());
        }
        return new BoundingBox(minX, minY, Math.max(0, maxX - minX), Math.max(0, maxY - minY));
    }

    // Over the opener from its far edge toward the middle of the area, as UIMenu. Otherwise below it where the menu
    // fits, then above where it fits. Compose's menu fits only where it stays 48 px inside the area. Without room it
    // centers on the top edge of the opener where that fits. Otherwise it lies 48 px in from the edge of the area, on
    // the side of the opener. A menu taller than the area inside those margins is centered. It scrolls only when it is
    // taller than the whole area. Other menus lie on the side with more room and scroll there.
    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        // read, so the next move invalidates it again
        opener.getLocalToSceneTransform();
        if (opener.getScene() != getScene() || getScene() == null) {
            return;
        }
        // a ContextMenu starts at its point, which moves with its node
        var box = sceneToLocal(opener.localToScene(at != null ? new BoundingBox(at.getX(), at.getY(), 0, 0) : opener.getLayoutBounds()));
        var drawn = at == null && opener instanceof Region control ? sceneToLocal(opener.localToScene(Skins.getDrawnBounds(control))) : box;
        var area = computeArea();
        // A list is at least as wide as the box, like for a ComboBox, up to the max width of the theme. The list of a
        // ComboBox and the calendar have a separate max width.
        double maxWidth = content == null ? card.maxWidth(-1) : card.snappedLeftInset() + content.maxWidth(-1) + card.snappedRightInset();
        double width = Math.max(card.minWidth(-1), Math.min(Math.max(card.prefWidth(-1), dropDown ? box.getWidth() : 0), maxWidth));
        // inside the area's margins, where a calendar's days shrink
        width = Math.min(width, Math.max(0, area.getWidth() - 2 * TextMenu.MARGIN));
        // a calendar's height may follow its width
        double given = card.getContentBias() == null ? -1 : width;
        double height = card.prefHeight(given);
        if (lift != null) {
            placeLifted(box, area, width, height);
            return;
        }
        double below = area.getMaxY() - box.getMaxY();
        double above = box.getMinY() - area.getMinY();
        // an exposed dropdown menu stays on its side, as in Compose
        double margin = android && !over && !dropDown ? VERTICAL_MARGIN : 0;
        boolean fitsBelow = height <= below - margin && (margin == 0 || box.getMaxY() - area.getMinY() >= margin);
        boolean fitsAbove = height <= above - margin && (margin == 0 || area.getMaxY() - box.getMinY() >= margin);
        boolean down = over ? box.getCenterY() < area.getMinY() + area.getHeight() / 2
                : fitsBelow || !fitsAbove && below >= above;
        boolean edge = margin > 0 && !fitsBelow && !fitsAbove;
        height = computeAnimatedHeight(height);
        // Rows and lists scroll if there is not enough room. A calendar can't shrink, so it covers the field rather
        // than the bars.
        double room = over || edge ? area.getHeight() : Math.max(0, down ? below : above);
        height = Math.max(Math.min(height, room), card.minHeight(given));
        // UIMenu over a control in the trailing half ends at its trailing edge
        boolean trailing = over && box.getCenterX() > area.getMinX() + area.getWidth() / 2;
        double x = Math.max(area.getMinX() + TextMenu.MARGIN,
                Math.min(trailing ? box.getMaxX() - width : box.getMinX(), area.getMaxX() - TextMenu.MARGIN - width));
        double y = Math.max(area.getMinY(), Math.min(down ? box.getMaxY() : box.getMinY() - height, area.getMaxY() - height));
        if (over) {
            y = Math.max(area.getMinY(), Math.min(down ? drawn.getMinY() : drawn.getMaxY() - height, area.getMaxY() - height));
        } else if (edge) {
            double top = area.getMinY() + VERTICAL_MARGIN;
            double bottom = area.getMaxY() - VERTICAL_MARGIN - height;
            double centered = box.getMinY() - height / 2;
            y = height >= area.getHeight() - 2 * VERTICAL_MARGIN ? area.getMinY() + (area.getHeight() - height) / 2
                    : centered >= top && centered <= bottom ? centered
                    : box.getCenterY() < area.getMinY() + area.getHeight() / 2 ? top : bottom;
        }
        place(x, y, width, height, box);
    }

    // Below the lifted preview where the menu fits, otherwise above it. Otherwise on the side with more room, with the
    // preview moved away from it as far as the area allows, at the preview's edge on its side of the area. The app's
    // preview moves sideways into the area too, while a picture stays over its control.
    private void placeLifted(Bounds source, Bounds area, double width, double height) {
        var preview = lift.placePreview(source, area.getWidth());
        double shiftX = !lift.isCustom() ? 0
                : Math.max(area.getMinX() - preview.getMinX(), Math.min(0, area.getMaxX() - preview.getMaxX()));
        double shift = Math.max(area.getMinY() - preview.getMinY(), Math.min(0, area.getMaxY() - preview.getMaxY()));
        double below = area.getMaxY() - preview.getMaxY() - shift - LIFT_GAP;
        double above = preview.getMinY() + shift - LIFT_GAP - area.getMinY();
        boolean down = height <= below || height > above && below >= above;
        double room = down ? below : above;
        if (height > room) {
            double move = Math.min(height - room, Math.max(0, (down ? above : below) + LIFT_GAP));
            shift += down ? -move : move;
            room += move;
        }
        lift.setShift(shiftX, shift);
        var box = new BoundingBox(preview.getMinX() + shiftX, preview.getMinY() + shift, preview.getWidth(), preview.getHeight());
        height = Math.max(Math.min(computeAnimatedHeight(height), Math.max(0, room)), card.minHeight(-1));
        boolean leading = box.getCenterX() < area.getMinX() + area.getWidth() / 2;
        double x = Math.max(area.getMinX() + TextMenu.MARGIN,
                Math.min(leading ? box.getMinX() : box.getMaxX() - width, area.getMaxX() - TextMenu.MARGIN - width));
        place(x, down ? box.getMaxY() + LIFT_GAP : box.getMinY() - LIFT_GAP - height, width, height, box);
    }

    // the height of the card while it changes to the height of the new rows
    private double computeAnimatedHeight(double height) {
        return resize == null ? height : resizeFrom + (height - resizeFrom) * resizeProgress;
    }

    private void place(double x, double y, double width, double height, Bounds box) {
        x = snapPositionX(x);
        y = snapPositionY(y);
        width = snapSizeX(width);
        height = snapSizeY(height);
        surface.resizeRelocate(0, 0, width, height);
        card.resizeRelocate(0, 0, width, height);
        frame.setLayoutX(x);
        frame.setLayoutY(y);
        rows.setCornerRadius(Math.max(0, getCornerRadius() - card.snappedBottomInset()));
        // grows from the middle of the control along the menu, and from the edge of the menu that is next to the
        // control
        scale.setPivotX(Math.min(width, Math.max(0, box.getCenterX() - x)));
        scale.setPivotY(box.getCenterY() - y > height / 2 ? height : 0);
    }

    private double getCornerRadius() {
        var background = surface.getBackground();
        return background == null || background.getFills().isEmpty() ? 0
                : background.getFills().get(0).getRadii().getBottomLeftHorizontalRadius();
    }

    private final Node opener;
    private final boolean dropDown;
    private final Runnable onClose;
    // the ContextMenu whose items show, which gets the events its window would fire, null for a control's own menu
    private final ContextMenu model;
    // where it starts in the opener's coordinates, null for the opener's bounds
    private final Point2D at;
    // a control's lift out of the page on iOS, null for a menu that opens over the page as it is
    private final ContextMenuLift lift;
    private final Region scrim = new Region() {
        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (action == AccessibleAction.FIRE) {
                hide();
            } else {
                super.executeAccessibleAction(action, parameters);
            }
        }
    };
    private final Region surface = new Region();
    private final MenuRows rows = new MenuRows(item -> hide(), this::animateHeight);
    private final StackPane card = new StackPane(rows);
    // what the open and close motion moves
    private final Group frame = new Group(surface, card);
    private final Scale scale = new Scale();
    private final InvalidationListener openerMoved = observable -> onOpenerMoved();
    private final EventHandler<MouseEvent> pressedInScene = this::onScenePressed;
    private MobileRoot root;
    // the list or calendar in place of the rows, null for a menu of items
    private Region content;
    // the scene that has the filter while the menu shows without a scrim
    private Scene filtered;
    private boolean showing;
    private boolean over;
    private boolean android;
    private Animation motion;
    // the card's height after a submenu's rows took the place of the last ones, stepped by the tests
    Animation resize;
    // [px] the card's height before, and how far it went toward the rows' own
    private double resizeFrom;
    private double resizeProgress;
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);

    // the style class of a section's caption
    static final String TITLE = "title";
    private static final PseudoClass LIFTED = PseudoClass.getPseudoClass("lifted");
    // the key of a control's preview in its properties
    // [px] between the lifted preview and the menu, not measured
    private static final double LIFT_GAP = 8;
    // Compose's MenuVerticalMargin from the top and bottom of the window's visible frame
    private static final double VERTICAL_MARGIN = 48;
    private static final double IOS_FROM = 0.6;
    // Compose's DropdownMenu (ClosedScaleTarget) on both axes. Views' popup unfolds from half its height.
    private static final double COMPOSE_FROM = 0.8;
    private static final double MATERIAL_FROM = 0.5;
    private static final double PRECISION = 0.002;
    private static final CssMetaData<SceneMenu, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(menu -> menu.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            SCHEME);

}
