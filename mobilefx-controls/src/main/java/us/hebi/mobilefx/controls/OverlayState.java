package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;

import java.util.function.BooleanSupplier;

/**
 * The showing property and the onHidden handler of an overlay, whose public accessors delegate here
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class OverlayState {

    OverlayState(Object bean, BooleanSupplier isShowing) {
        this.bean = bean;
        this.isShowing = isShowing;
        showing = new ReadOnlyBooleanWrapper(bean, "showing");
        onHidden = new SimpleObjectProperty<>(bean, "onHidden");
    }

    void update() {
        showing.set(isShowing.getAsBoolean());
    }

    void fireHidden() {
        if (onHidden.get() != null) {
            onHidden.get().handle(new ActionEvent(bean, null));
        }
    }

    private final Object bean;
    private final BooleanSupplier isShowing;
    final ReadOnlyBooleanWrapper showing;
    final ObjectProperty<EventHandler<ActionEvent>> onHidden;

}
