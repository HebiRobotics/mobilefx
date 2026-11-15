package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.control.Button;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * InputChip as Material 3's input chip, on iOS a capsule token like a mail recipient: an entered value as a compact
 * token with a close button ("close") after the text, e.g. a recipient or a tag. A Button with the style classes
 * "chip" and "input", whose graphic holds the close button. The close is its own touch target at the chip's end and
 * a button "Remove" and the text for a screen reader, a tap on the rest of the chip is the button's
 * action. Compose has no elevated input chip, so the style class "elevated" of the other chips has no effect here.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class InputChip extends Button {

    public InputChip() {
        getStyleClass().addAll("chip", "input", TextRole.CHIP.getStyleClass());
        close.setIcon(Icons.CLOSE);
        close.getStyleClass().add("close");
        close.accessibleTextProperty().bind(Bindings.createStringBinding(() -> Strings.format("chip.remove", getText()), textProperty()));
        // the chip would arm under the close or get its action and fire its own action as well
        close.addEventHandler(MouseEvent.ANY, MouseEvent::consume);
        close.addEventHandler(ActionEvent.ACTION, ActionEvent::consume);
        close.setManaged(false);
        slot.getStyleClass().add("close-slot");
        setGraphic(slot);
    }

    public InputChip(String text, Runnable onClose) {
        this();
        setText(text);
        setOnClose(event -> onClose.run());
    }

    /**
     * Called by a tap on the close, which is not the chip's action
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onCloseProperty() {
        return close.onActionProperty();
    }

    public final EventHandler<ActionEvent> getOnClose() {
        return close.getOnAction();
    }

    public final void setOnClose(EventHandler<ActionEvent> handler) {
        close.setOnAction(handler);
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        close.resizeRelocate(0, -slot.getLayoutY(), slot.getWidth(), getHeight());
    }

    private final IconButton close = new IconButton();

    // the graphic, as wide as the close (stylesheet) and of no height, so that the chip is as tall as its text
    private final Pane slot = new Pane(close);

}
