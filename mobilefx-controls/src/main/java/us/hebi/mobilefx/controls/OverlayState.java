package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;

import java.util.function.BooleanSupplier;

/**
 * The showing property and the onShown and onHidden handlers of an overlay, whose public accessors delegate here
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
        onHidden = new SimpleObjectProperty<>(bean, "onHidden");
    }

    void update() {
        boolean was = showing.get();
        showing.set(isShowing.getAsBoolean());
        if (!was && showing.get() && onShown.get() != null) {
            onShown.get().handle(new ActionEvent(bean, null));
        }
    }

    void fireHidden() {
        if (onHidden.get() != null) {
            onHidden.get().handle(new ActionEvent(bean, null));
        }
        runAfterHidden();
    }

    // the action of hideThen, also when a new sheet took the content over, which is no hide to the app
    void runAfterHidden() {
        var then = afterHidden;
        afterHidden = null;
        if (then != null) {
            then.run();
        }
    }

    /**
     * Closes the overlay and runs the action once it has gone, as a tapped row of a native sheet, at once without
     * motion and when the overlay stays, e.g. a docked sheet
     */
    void hideThen(LayerEntry overlay, Runnable action) {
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
    final ObjectProperty<EventHandler<ActionEvent>> onShown;
    final ObjectProperty<EventHandler<ActionEvent>> onHidden;
    private Runnable afterHidden;

}
