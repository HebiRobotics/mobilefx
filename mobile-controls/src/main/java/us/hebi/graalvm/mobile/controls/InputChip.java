package us.hebi.graalvm.mobile.controls;

import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.input.MouseEvent;

/**
 * An entered value as a compact token with a close button ("close") after the text, e.g. a recipient
 * or a tag. A Button with the style classes "chip" and "input": Material 3's input chip on Android, a
 * capsule token like a mail recipient on iOS. The close is its own touch target at the chip's end and
 * a button "Remove" and the text for a screen reader, a tap on the rest of the chip is the button's
 * action.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class InputChip extends Button {

    public InputChip(String text, Runnable onClose) {
        super(text);
        getStyleClass().addAll("chip", "input");
        var close = new IconButton(Icons.CLOSE, onClose);
        close.getStyleClass().add("close");
        close.accessibleTextProperty().bind(Bindings.concat("Remove ", textProperty()));
        // the chip would arm under the close and fire its own action as well
        close.addEventHandler(MouseEvent.ANY, MouseEvent::consume);
        setGraphic(close);
    }

}
