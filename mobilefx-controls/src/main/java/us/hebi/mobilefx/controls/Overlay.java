package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;

/**
 * Something that shows above the content of the app and can be closed again, such as a sheet or a dialog. Similar to
 * PopupWindow in JavaFX.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public interface Overlay {

    /**
     * Whether the overlay is open. The value turns false as soon as the overlay starts to close, even if the animation
     * is still running.
     */
    boolean isShowing();

    /**
     * Whether the overlay is open, see {@link #isShowing()}
     */
    ReadOnlyBooleanProperty showingProperty();

    void hide();

    /**
     * Called once the overlay is open, before the entrance animation ends
     */
    ObjectProperty<Runnable> onShownProperty();

    Runnable getOnShown();

    void setOnShown(Runnable handler);

    /**
     * Called once the overlay is gone, after the exit animation. It does not matter if the overlay was closed by
     * hide(), the user, an action, or a navigation.
     */
    ObjectProperty<Runnable> onHiddenProperty();

    Runnable getOnHidden();

    void setOnHidden(Runnable handler);

}
