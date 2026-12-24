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
 * A compact token for an entered value, such as a recipient or a tag. It is a Button with the style classes "chip" and
 * "input", and the graphic contains a close button ("close") after the text.
 * <p>
 * The close button is a separate touch target at the end of the chip. Screen readers read it as "Remove" with the text
 * of the chip. A tap on the rest of the chip runs the action of the chip.
 * <p>
 * Similar to the input chip of Material 3. On iOS it looks like a capsule token, such as a mail recipient. Compose has
 * no elevated input chip, so the style class "elevated" of the other chips has no effect here.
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
        close.accessibleTextProperty().bind(Bindings.createStringBinding(() -> Messages.format("chip.remove", getText()), textProperty()));
        // otherwise a press on the close button would also arm the chip, and its action would also fire the action of
        // the chip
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
     * Called on a tap on the close button. This does not run the action of the chip.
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

    // the graphic. It is as wide as the close button (stylesheet) and has no height, so the chip is as tall as its
    // text.
    private final Pane slot = new Pane(close);

}
