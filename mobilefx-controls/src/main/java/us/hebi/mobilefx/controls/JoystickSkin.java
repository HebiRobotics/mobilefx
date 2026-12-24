package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Shows the base ("base") and the thumb ("thumb") of a {@link Joystick}, both sized by the stylesheet. A transparent
 * area on top follows one finger by its touch point ({@link Drag}).
 * <p>
 * The middle of the thumb can reach the rim of the base. With an axis lock (":horizontal", ":vertical") the base is a
 * pill, and the whole thumb stays inside. The joystick is ":active" while it is held. After a release the thumb springs
 * back to the middle, or jumps with reduced motion. A dynamic stick disappears immediately.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = Joystick.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class JoystickSkin extends MotionSkin<Joystick> {

    public JoystickSkin(Joystick control) {
        super(control);
        base.getStyleClass().add("base");
        thumb.getStyleClass().add("thumb");
        for (Region part : new Region[]{base, thumb, area}) {
            part.setManaged(false);
        }
        base.setMouseTransparent(true);
        thumb.setMouseTransparent(true);
        drag = Drag.install(area, new Drag.DragListener() {
            @Override
            public void onPressed(Point2D local) {
                press(local);
            }

            @Override
            public void onDragged(Point2D local) {
                move(local);
            }

            @Override
            public void onReleased() {
                release();
            }
        });
        Scrolling.claimDrags(area);
        getChildren().addAll(base, thumb, area);
        registerChangeListener(control.dynamicProperty(), obs -> {
            drag.cancel();
            getSkinnable().requestLayout();
        });
        registerChangeListener(control.disabledProperty(), obs -> drag.cancel());
        // the base is unmanaged, so it does not request a layout when the stylesheet changes the size
        registerChangeListener(control.axisProperty(), obs -> {
            updateAxisStates();
            getSkinnable().requestLayout();
        });
        registerChangeListener(control.activeProperty(), obs -> control.pseudoClassStateChanged(Gestures.ACTIVE, control.isActive()));
        updateAxisStates();
        onCanceled = event -> drag.cancel();
        control.addEventFilter(Gestures.CANCELED, onCanceled);
    }

    @Override
    public void dispose() {
        var stick = getSkinnable();
        stick.removeEventFilter(Gestures.CANCELED, onCanceled);
        drag.cancel();
        stick.pseudoClassStateChanged(HORIZONTAL, false);
        stick.pseudoClassStateChanged(VERTICAL, false);
        super.dispose();
    }

    // the base is a pill along the locked axis
    private void updateAxisStates() {
        var stick = getSkinnable();
        stick.pseudoClassStateChanged(HORIZONTAL, stick.getAxis() == Joystick.Axis.HORIZONTAL);
        stick.pseudoClassStateChanged(VERTICAL, stick.getAxis() == Joystick.Axis.VERTICAL);
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + Skins.computeWidth(base) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Skins.computeHeight(base) + bottomInset;
    }

    // the area of a dynamic stick grows, and the area of a fixed stick is as large as the base
    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().isDynamic() ? Double.MAX_VALUE : computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().isDynamic() ? Double.MAX_VALUE : computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        area.resizeRelocate(0, 0, getSkinnable().getWidth(), getSkinnable().getHeight());
        if (!getSkinnable().isDynamic()) {
            centerX = x + width / 2;
            centerY = y + height / 2;
        }
        base.resize(snapSizeX(Skins.computeWidth(base)), snapSizeY(Skins.computeHeight(base)));
        thumb.resize(snapSizeX(Skins.computeWidth(thumb)), snapSizeY(Skins.computeHeight(thumb)));
        placeParts();
    }

    // places the parts without a layout, because a press or a lift would otherwise show one pulse later
    private void placeParts() {
        base.relocate(snapPositionX(centerX - base.getWidth() / 2), snapPositionY(centerY - base.getHeight() / 2));
        placeThumb();
        boolean shown = !getSkinnable().isDynamic() || drag.isActive();
        base.setVisible(shown);
        thumb.setVisible(shown);
    }

    private void placeThumb() {
        double factor = back.get();
        thumb.relocate(snapPositionX(centerX + offsetX * factor - thumb.getWidth() / 2),
                snapPositionY(centerY + offsetY * factor - thumb.getHeight() / 2));
    }

    // a dynamic stick moves under the finger, as far as the base fits inside the control
    private void press(Point2D local) {
        var stick = getSkinnable();
        if (stick.isDisabled()) {
            return;
        }
        if (stick.isDynamic()) {
            var insets = stick.getInsets();
            double halfWidth = Skins.computeWidth(base) / 2;
            double halfHeight = Skins.computeHeight(base) / 2;
            centerX = clampInside(local.getX(), insets.getLeft() + halfWidth, stick.getWidth() - insets.getRight() - halfWidth);
            centerY = clampInside(local.getY(), insets.getTop() + halfHeight, stick.getHeight() - insets.getBottom() - halfHeight);
        }
        insideDeadZone = true;
        atRim = false;
        move(local);
        placeParts();
    }

    private static double clampInside(double value, double min, double max) {
        return min <= max ? Math.clamp(value, min, max) : (min + max) / 2;
    }

    private void move(Point2D local) {
        var stick = getSkinnable();
        if (!drag.isActive() || stick.isDisabled()) {
            return;
        }
        double dx = stick.getAxis() == Joystick.Axis.VERTICAL ? 0 : local.getX() - centerX;
        double dy = stick.getAxis() == Joystick.Axis.HORIZONTAL ? 0 : local.getY() - centerY;
        double reach = computeReach();
        double distance = Math.hypot(dx, dy);
        if (distance > reach) {
            dx *= reach / distance;
            dy *= reach / distance;
            distance = reach;
        }
        offsetX = dx;
        offsetY = dy;
        back.set(1);
        placeThumb();

        double deadZone = stick.getDeadZone();
        double fraction = reach > 0 ? distance / reach : 0;
        double magnitude = fraction <= deadZone ? 0 : (fraction - deadZone) / (1 - deadZone);
        double x = distance > 0 ? magnitude * dx / distance : 0;
        double y = distance > 0 ? -magnitude * dy / distance : 0;
        stick.setValues(x, y, true);

        boolean inside = magnitude == 0;
        if (insideDeadZone && !inside && deadZone > 0 && stick.isHapticFeedback()) {
            MobileTheme.playHaptic(MobileTheme.Haptic.SELECTION);
        }
        insideDeadZone = inside;
        if (!atRim && fraction >= 1 && stick.isHapticFeedback()) {
            MobileTheme.playHaptic(MobileTheme.Haptic.THRESHOLD);
        }
        atRim = fraction >= 1 || atRim && fraction > RIM_REARM;
    }

    // the values change to 0 immediately, and the thumb follows
    private void release() {
        var stick = getSkinnable();
        stick.setValues(0, 0, false);
        if (stick.isDynamic() || isReduced()) {
            back.set(0);
        } else {
            back.animateTo(0);
        }
        placeParts();
    }

    // The distance from the middle to the rim of the base, or to the closest side if the base is not round. In the pill
    // of an axis lock the thumb stays inside, like the handle of a slider. On a round base without the pill it reaches
    // the rim.
    private double computeReach() {
        double width = Skins.computeWidth(base);
        double height = Skins.computeHeight(base);
        return switch (getSkinnable().getAxis()) {
            case BOTH -> Math.min(width, height) / 2;
            case HORIZONTAL -> width > height ? (width - height) / 2 : width / 2;
            case VERTICAL -> height > width ? (height - width) / 2 : height / 2;
        };
    }

    private final Region base = new Region();
    private final Region thumb = new Region();
    // covers the base and the thumb, and receives the touches
    private final Region area = new Region();
    private final Drag drag;
    private final EventHandler<Event> onCanceled;
    // A factor for the offset of the thumb. It is 1 while pressed and goes to 0 after the release, so the thumb springs
    // back from where it was.
    private final AnimatedValue back = createAnimatedValue(Motion.JOYSTICK, Motion.MEDIUM, Motion.STANDARD, Motion.Token.FAST_SPATIAL, PRECISION,
            factor -> placeThumb());
    private double centerX;
    private double centerY;
    // [px] from the middle of the base to the middle of the thumb
    private double offsetX;
    private double offsetY;
    private boolean insideDeadZone = true;
    private boolean atRim;

    // After leaving the rim, the thumb has to come back this far before it can tick again. This way a finger that
    // trembles at the rim only ticks once. Not measured.
    private static final double RIM_REARM = 0.9;
    // of the factor from 1 to 0, about 0.1 px of a 60 px reach
    private static final double PRECISION = 0.002;
    private static final PseudoClass HORIZONTAL = PseudoClass.getPseudoClass("horizontal");
    private static final PseudoClass VERTICAL = PseudoClass.getPseudoClass("vertical");

}
