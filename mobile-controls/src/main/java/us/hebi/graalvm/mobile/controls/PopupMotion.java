package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Transition;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.PopupControl;
import javafx.scene.transform.Scale;
import javafx.stage.PopupWindow;
import javafx.stage.WindowEvent;

/**
 * The open motion of the stock menus and lists that drop from a control: UIMenu's spring from the
 * control on iOS, Material 3's vertical expansion from the control's edge on Android. Only the root
 * of the popup's scene moves, and only while opening, JavaFX hides a popup from too many places.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class PopupMotion {

    /**
     * Once per popup window, with its style classes set, i.e. when it first shows
     */
    static void follow(PopupWindow popup) {
        if (popup instanceof ContextMenu || popup instanceof PopupControl control && control.getStyleClass().contains("combo-box-popup")) {
            popup.addEventHandler(WindowEvent.WINDOW_SHOWN, event -> open(popup));
            popup.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> stop(popup));
        }
    }

    private static void open(PopupWindow popup) {
        stop(popup);
        Parent root = popup.getScene().getRoot();
        if (!Motion.isOn(root)) {
            return;
        }
        boolean material = MobileTheme.getPlatform() == MobileOs.ANDROID;
        var scale = new Scale();
        root.getTransforms().add(scale);
        root.getProperties().put(PopupMotion.class, scale);
        Animation animation;
        if (material) {
            animation = new Transition() {
                {
                    setCycleDuration(Motion.MENU_EXPAND);
                    setInterpolator(Motion.ENTER);
                }

                @Override
                protected void interpolate(double fraction) {
                    show(popup, root, scale, MATERIAL_FROM, fraction, false);
                }
            };
        } else {
            var spring = new SpringTransition(PRECISION, value -> show(popup, root, scale, IOS_FROM, value, true));
            spring.set(0);
            spring.animateTo(Motion.MENU, 1);
            animation = spring;
        }
        show(popup, root, scale, material ? MATERIAL_FROM : IOS_FROM, 0, !material);
        // a scaled menu repaints every row and its shadow each frame (~15 ms for 26 rows on the S20), a cached one scales a texture
        root.setCacheHint(CacheHint.SCALE);
        root.setCache(true);
        animation.setOnFinished(event -> stop(popup));
        popup.getProperties().put(PopupMotion.class, animation);
        animation.play();
    }

    // from the start (0) to the rest (1), placed in every pulse as a choice box moves its menu after it showed
    private static void show(PopupWindow popup, Parent root, Scale scale, double from, double progress, boolean both) {
        double width = root.getLayoutBounds().getWidth();
        double height = root.getLayoutBounds().getHeight();
        Bounds control = controlBounds(popup);
        boolean above = control != null && control.getCenterY() > height / 2;
        double factor = from + (1 - from) * progress;
        scale.setPivotX(control == null ? 0 : Math.min(width, Math.max(0, control.getCenterX())));
        scale.setPivotY(above ? height : 0);
        scale.setX(both ? factor : 1);
        scale.setY(factor);
        root.setOpacity(Math.min(1, Math.max(0, progress)));
    }

    // In the popup's scene without the motion's scale, null for a popup without a control, e.g. one shown from a window
    private static Bounds controlBounds(PopupWindow popup) {
        Node control = popup instanceof PopupControl styled && styled.getStyleableParent() instanceof Node node ? node : popup.getOwnerNode();
        if (control == null || control.getScene() == null || control == control.getScene().getRoot()) {
            return null;
        }
        Bounds onScreen = control.localToScreen(control.getLayoutBounds());
        return onScreen == null ? null : new BoundingBox(onScreen.getMinX() - popup.getX() - popup.getScene().getX(),
                onScreen.getMinY() - popup.getY() - popup.getScene().getY(), onScreen.getWidth(), onScreen.getHeight());
    }

    private static void stop(PopupWindow popup) {
        if (popup.getProperties().remove(PopupMotion.class) instanceof Animation animation) {
            animation.setOnFinished(null);
            animation.stop();
        }
        Parent root = popup.getScene().getRoot();
        if (root.getProperties().remove(PopupMotion.class) instanceof Scale scale) {
            root.getTransforms().remove(scale);
        }
        root.setOpacity(1);
        root.setCache(false);
        root.setCacheHint(CacheHint.DEFAULT);
    }

    private PopupMotion() {
    }

    private static final double IOS_FROM = 0.6;
    private static final double MATERIAL_FROM = 0.5;
    private static final double PRECISION = 0.002;

}
