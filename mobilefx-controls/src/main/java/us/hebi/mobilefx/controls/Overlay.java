package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;

/**
 * Something that shows above the app's content and goes again, as JavaFX's PopupWindow, e.g. a sheet or a dialog
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public interface Overlay {

    /**
     * False once it closes, also while it leaves
     */
    boolean isShowing();

    /**
     * Follows {@link #isShowing()}
     */
    ReadOnlyBooleanProperty showingProperty();

    void hide();

    /**
     * Called once it is on its layer, before its entrance motion ends
     */
    ObjectProperty<EventHandler<ActionEvent>> onShownProperty();

    EventHandler<ActionEvent> getOnShown();

    void setOnShown(EventHandler<ActionEvent> handler);

    /**
     * Called once it has gone, after its exit motion
     */
    ObjectProperty<EventHandler<ActionEvent>> onHiddenProperty();

    EventHandler<ActionEvent> getOnHidden();

    void setOnHidden(EventHandler<ActionEvent> handler);

}
