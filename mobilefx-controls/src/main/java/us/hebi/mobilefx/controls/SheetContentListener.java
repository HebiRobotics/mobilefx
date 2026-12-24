package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * Tells the content of a {@link ModalSheet} or {@link Popover} whether it shows and when it is gone. The listener is
 * stored in the properties of the content with this class as the key. BottomSheet and ActionSheet use it, because they
 * show through a ModalSheet or a Popover.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
interface SheetContentListener {

    static SheetContentListener of(Node content) {
        return content != null && content.getProperties().get(SheetContentListener.class) instanceof SheetContentListener shown ? shown : null;
    }

    /**
     * The sheet or popover has opened or has started to close
     */
    void onShownChanged();

    /**
     * The sheet or popover is gone, after the exit animation
     */
    void onRemoved();

    /**
     * The user closed the sheet or popover by a drag, a tap outside of it, or back
     */
    default void onDismissed() {
    }

    /**
     * A new sheet shows the content again and has replaced the previous sheet. For the app the content was never
     * hidden.
     */
    default void onHandedOver() {
    }

}
