package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Shows a translucent base ("base") with a thumb ("thumb") of half the size that follows a finger. The thumb springs
 * back to the middle when the finger lifts. Each joystick follows a separate finger, so a robot can be driven with two
 * joysticks and both thumbs.
 * <p>
 * The stick can be fixed, or it can appear where the finger goes down ({@link #dynamicProperty()}). It can also be
 * locked to an axis, and the area around the middle can be a dead zone. These options are based on nipplejs and
 * flutter_joystick. The style classes "small" and "large" change the size, and "on-media" ({@link Styles#ON_MEDIA})
 * makes the joystick white for use on top of a camera view.
 * <p>
 * Similar to the thumbstick of GCVirtualController on iOS. Android does not have a counterpart.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Joystick extends Control {

    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Axis {BOTH, HORIZONTAL, VERTICAL}

    public Joystick() {
        getStyleClass().add("joystick");
    }

    /**
     * The horizontal position from -1 at the left to 1 at the right. It is 0 in the dead zone and as soon as the finger
     * lifts.
     */
    public final ReadOnlyDoubleProperty xProperty() {
        return x.getReadOnlyProperty();
    }

    public final double getX() {
        return x.get();
    }

    /**
     * The vertical position from -1 at the bottom to 1 at the top, the same direction as the thumbsticks of a
     * GCController. It is 0 in the dead zone and as soon as the finger lifts.
     */
    public final ReadOnlyDoubleProperty yProperty() {
        return y.getReadOnlyProperty();
    }

    public final double getY() {
        return y.get();
    }

    /**
     * Whether a finger holds the stick
     */
    public final ReadOnlyBooleanProperty activeProperty() {
        return active.getReadOnlyProperty();
    }

    public final boolean isActive() {
        return active.get();
    }

    /**
     * The directions in which the thumb can move. The value of the other axis stays 0. The default is BOTH.
     */
    public final ObjectProperty<Axis> axisProperty() {
        return axis;
    }

    public final Axis getAxis() {
        return axis.get();
    }

    public final void setAxis(Axis value) {
        axis.set(value);
    }

    /**
     * Whether the stick appears where a finger goes down anywhere in the control, and disappears when the finger lifts.
     * Similar to the dynamic mode of nipplejs. The default is false, which keeps the stick in the middle of the
     * control.
     */
    public final BooleanProperty dynamicProperty() {
        return dynamic;
    }

    public final boolean isDynamic() {
        return dynamic.get();
    }

    public final void setDynamic(boolean value) {
        dynamic.set(value);
    }

    /**
     * The size of the area around the middle that results in 0, as a fraction of the distance to the rim. Outside of it
     * the values grow from 0 to 1 at the rim. The default is 0.1.
     */
    public final DoubleProperty deadZoneProperty() {
        return deadZone;
    }

    public final double getDeadZone() {
        return deadZone.get();
    }

    public final void setDeadZone(double value) {
        deadZone.set(value);
    }

    /**
     * Whether there is a haptic tick when the thumb leaves the dead zone and when it reaches the rim. The default is
     * true.
     */
    public final BooleanProperty hapticFeedbackProperty() {
        return hapticFeedback;
    }

    public final boolean isHapticFeedback() {
        return hapticFeedback.get();
    }

    public final void setHapticFeedback(boolean value) {
        hapticFeedback.set(value);
    }

    // called by the skin
    void setValues(double x, double y, boolean active) {
        this.x.set(x);
        this.y.set(y);
        this.active.set(active);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new JoystickSkin(this);
    }

    private final ReadOnlyDoubleWrapper x = new ReadOnlyDoubleWrapper(this, "x");
    private final ReadOnlyDoubleWrapper y = new ReadOnlyDoubleWrapper(this, "y");
    private final ReadOnlyBooleanWrapper active = new ReadOnlyBooleanWrapper(this, "active");
    private final ObjectProperty<Axis> axis = new SimpleObjectProperty<>(this, "axis", Axis.BOTH);
    private final BooleanProperty dynamic = new SimpleBooleanProperty(this, "dynamic");
    private final DoubleProperty deadZone = new SimpleDoubleProperty(this, "deadZone", 0.1) {
        @Override
        protected void invalidated() {
            double clamped = Math.clamp(get(), 0, 0.99);
            if (clamped != get()) {
                set(clamped);
            }
        }
    };
    private final BooleanProperty hapticFeedback = new SimpleBooleanProperty(this, "hapticFeedback", true);

}
