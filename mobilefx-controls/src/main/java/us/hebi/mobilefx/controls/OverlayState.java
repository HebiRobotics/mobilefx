package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;

import java.util.function.BooleanSupplier;

/**
 * The showing property and the onShown, onDismissed, and onHidden handlers of an overlay. The overlay's public
 * accessors delegate here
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

    // the user closed it, reported by onDismissed once it has gone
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

    // the action of hideThen, also when a new sheet took over the content, which is not a hide for the app
    void runAfterHidden() {
        var then = afterHidden;
        afterHidden = null;
        if (then != null) {
            then.run();
        }
    }

    /**
     * Closes the overlay and runs the action once it has gone, as a tapped row of a native sheet does. Runs it at once
     * without motion, and when the overlay stays, such as a docked sheet.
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
