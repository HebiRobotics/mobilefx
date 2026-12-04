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
 * Joystick after the thumbstick of Apple's GCVirtualController, which has no counterpart on Android. A translucent
 * base ("base") and a thumb disc ("thumb") of about half its size, which follows a finger and springs back to the
 * middle when the finger lifts. Each stick follows its own finger, so two of them drive a robot with both thumbs. The
 * behavior options are nipplejs's and flutter_joystick's: a fixed stick or a dynamic one that appears under the
 * finger anywhere in its area, an axis lock, and a dead zone. The style classes "small" and "large" size it, and
 * "on-media" ({@link Styles#ON_MEDIA}) makes it white over a camera view.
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
     * From -1 at the left to 1 at the right, 0 in the dead zone and as soon as the finger lifts
     */
    public final ReadOnlyDoubleProperty xProperty() {
        return x.getReadOnlyProperty();
    }

    public final double getX() {
        return x.get();
    }

    /**
     * From -1 at the bottom to 1 at the top, up as GCController's thumbstick, 0 in the dead zone and as soon
     * as the finger lifts
     */
    public final ReadOnlyDoubleProperty yProperty() {
        return y.getReadOnlyProperty();
    }

    public final double getY() {
        return y.get();
    }

    /**
     * True while a finger holds the stick
     */
    public final ReadOnlyBooleanProperty activeProperty() {
        return active.getReadOnlyProperty();
    }

    public final boolean isActive() {
        return active.get();
    }

    /**
     * The directions the thumb moves in. The other value stays 0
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
     * Whether the stick appears where a finger goes down anywhere in the control and is gone when it lifts,
     * nipplejs's dynamic mode. False keeps it in the middle of the control.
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
     * The fraction of the reach around the middle that gives 0. Beyond it the values grow from 0 to 1 at the rim.
     * 0.1 by default.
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
     * Whether a finger feels a tick where it leaves the dead zone and where it reaches the rim, true by default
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

    // the skin's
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
