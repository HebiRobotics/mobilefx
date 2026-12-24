package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;

import java.util.function.BooleanSupplier;

/**
 * Holds the showing property and the onShown, onDismissed, and onHidden handlers of an overlay. The public accessors of
 * the overlay use this class.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class OverlayState {

    OverlayState(Object bean, BooleanSupplier isShowing) {
        this.bean = bean;
        this.isShowing = isShowing;
        showing = new ReadOnlyBooleanWrapper(bean, "showing");
        onShown = new SimpleObjectProperty<>(bean, "onShown");
        onDismissed = new SimpleObjectProperty<>(bean, "onDismissed");
        onHidden = new SimpleObjectProperty<>(bean, "onHidden");
    }

    void update() {
        boolean was = showing.get();
        showing.set(isShowing.getAsBoolean());
        if (!was && showing.get()) {
            dismissed = false;
            if (onShown.get() != null) {
                onShown.get().run();
            }
        }
    }

    // the user has closed the overlay, so onDismissed runs once it is gone
    void markDismissed() {
        dismissed = true;
    }

    void fireHidden() {
        if (dismissed) {
            dismissed = false;
            if (onDismissed.get() != null) {
                onDismissed.get().run();
            }
        }
        if (onHidden.get() != null) {
            onHidden.get().run();
        }
        runAfterHidden();
    }

    // Runs the action of hideThen. This is also called directly if a new sheet takes over the content. This does not
    // count as hidden for the app.
    void runAfterHidden() {
        var then = afterHidden;
        afterHidden = null;
        if (then != null) {
            then.run();
        }
    }

    /**
     * Closes the overlay and runs the action once it is gone, like a tapped row in a native sheet. The action runs
     * immediately if animations are off, or if the overlay stays open, such as a docked sheet.
     */
    void hideThen(BackClosable overlay, Runnable action) {
        if (overlay == null || !overlay.isShowing()) {
            action.run();
            return;
        }
        afterHidden = action;
        overlay.hide();
        if (overlay.isShowing()) {
            afterHidden = null;
            action.run();
        }
    }

    private final Object bean;
    private final BooleanSupplier isShowing;
    final ReadOnlyBooleanWrapper showing;
    final ObjectProperty<Runnable> onShown;
    final ObjectProperty<Runnable> onDismissed;
    final ObjectProperty<Runnable> onHidden;
    private boolean dismissed;
    private Runnable afterHidden;

}
