package us.hebi.mobilefx.controls;

import javafx.scene.Node;

/**
 * Stored under its own class in the properties of a {@link ModalSheet}'s or {@link Popover}'s content. It lets the
 * content itself learn whether it shows and when it has gone, as BottomSheet and ActionSheet do, which show through
 * one of those.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
interface SheetContent {

    static SheetContent of(Node content) {
        return content != null && content.getProperties().get(SheetContent.class) instanceof SheetContent shown ? shown : null;
    }

    /**
     * The sheet or popover that holds it changed whether it shows
     */
    void shownChanged();

    /**
     * The sheet or popover that held it has gone, after its exit motion
     */
    void removed();

    /**
     * The user closed the sheet or popover that holds it, by a drag, a tap beside it or back
     */
    default void dismissed() {
    }

    /**
     * The sheet that held it has gone while a new one shows it again, which is not a hide for the app
     */
    default void handedOver() {
    }

}
