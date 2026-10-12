package us.hebi.graalvm.mobile.platform.jfx;

import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;

import java.util.List;

/**
 * A text control as what the keyboard edits. Text goes to it as the events of a desktop input
 * method, which its skin shows with the composed text underlined.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class ControlText implements EditableText {

    // An editable text control, or the editor of a control that keeps the focus for it
    static EditableText of(Node owner) {
        TextInputControl control = owner instanceof TextInputControl text ? text
                : owner instanceof ComboBox<?> box && box.isEditable() ? box.getEditor()
                : owner instanceof DatePicker picker && picker.isEditable() ? picker.getEditor()
                : owner instanceof Spinner<?> spinner && spinner.isEditable() ? spinner.getEditor()
                : null;
        return control != null && control.isEditable() ? new ControlText(control) : null;
    }

    ControlText(TextInputControl control) {
        this.control = control;
    }

    @Override
    public String getText() {
        return control.getText();
    }

    @Override
    public int getSelectionStart() {
        return control.getSelection().getStart();
    }

    @Override
    public int getSelectionEnd() {
        return control.getSelection().getEnd();
    }

    @Override
    public void select(int start, int end) {
        control.selectRange(start, end);
    }

    // The skin replaces the composed text it has, or else the selection. The event ends at the control: a
    // ComboBox or DatePicker hands what bubbles up from its editor to the editor a second time (JDK-8096136)
    @Override
    public void replace(int start, int end, String committed, String composed) {
        control.selectRange(start, end);
        List<InputMethodTextRun> runs = composed.isEmpty() ? List.of()
                : List.of(new InputMethodTextRun(composed, InputMethodHighlight.UNSELECTED_RAW));
        control.addEventHandler(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, consume);
        try {
            Event.fireEvent(control, new InputMethodEvent(control, control, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, runs, committed, -1));
        } finally {
            control.removeEventHandler(InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, consume);
        }
    }

    @Override
    public Bounds getBounds(int start, int end) {
        return control.queryAccessibleAttribute(AccessibleAttribute.BOUNDS_FOR_RANGE, start, Math.max(start, end - 1)) instanceof Bounds[] parts
                && parts.length > 0 ? parts[0] : null;
    }

    @Override
    public void setOnChanged(Runnable listener) {
        if (this.listener == null && listener != null) {
            control.textProperty().addListener(changed);
            control.anchorProperty().addListener(changed);
            control.caretPositionProperty().addListener(changed);
        } else if (this.listener != null && listener == null) {
            control.textProperty().removeListener(changed);
            control.anchorProperty().removeListener(changed);
            control.caretPositionProperty().removeListener(changed);
        }
        this.listener = listener;
    }

    private final TextInputControl control;
    private Runnable listener;
    private final ChangeListener<Object> changed = (property, old, now) -> listener.run();
    private final EventHandler<InputMethodEvent> consume = Event::consume;

}
