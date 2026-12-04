package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;

/**
 * Something that shows above the app's content and goes away again, as JavaFX's PopupWindow, such as a sheet or a
 * dialog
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
    ObjectProperty<Runnable> onShownProperty();

    Runnable getOnShown();

    void setOnShown(Runnable handler);

    /**
     * Called once it has gone, after its exit motion, whether it was closed by hide(), the user, an action, or a
     * navigation
     */
    ObjectProperty<Runnable> onHiddenProperty();

    Runnable getOnHidden();

    void setOnHidden(Runnable handler);

}
