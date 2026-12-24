package us.hebi.mobilefx.host;

import javafx.scene.Node;
import us.hebi.mobilefx.controls.InputTraits.Capitalization;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;

/**
 * The keys shown by DesktopKeyboard. A tap on a key calls type, delete, or enter there.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
interface KeyboardView {

    // shows the layout for the keyboard type, with the accessory bar of iOS above it. Also called to switch to another
    // layout
    void show(KeyboardType keys, ReturnKey returnKey, Capitalization capitalization, boolean accessory);

    void hide();

    // the text or caret of the node has changed, e.g. because the app cleared the text, so the automatic shift has to
    // update
    void onTextChanged();

    // [scene px] height of the keys without the safe area below. 0 before the first layout, which then calls resized
    double getHeight();

    // whether the keys float next to the node and overlap nothing, like the popover pads on the iPad
    boolean isPopover();

    // whether the node is part of the keys, e.g. a key or the scrim around a popover
    boolean isPartOfKeys(Node node);

}
