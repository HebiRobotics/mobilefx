package us.hebi.mobilefx.host;

import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;

import java.util.List;

/**
 * Editable text for a node that handles input method events but does not report its text. The keyboard edits what was
 * typed since the node received the focus or was last tapped. The node receives the differences as backspace keys and
 * committed text. The keyboard does not know the text around it.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class TypedText implements EditableText {

    TypedText(Node node) {
        this.node = node;
    }

    @Override
    public String getText() {
        return typed;
    }

    @Override
    public int getSelectionStart() {
        return typed.length();
    }

    @Override
    public int getSelectionEnd() {
        return typed.length();
    }

    // The caret of the node always stays behind the typed text
    @Override
    public void select(int start, int end) {
    }

    @Override
    public void replace(int start, int end, String committed, String composed) {
        String now = typed.substring(0, start) + committed + composed + typed.substring(end);
        int same = TextInput.computeCommonPrefixLength(typed, now);
        for (int i = typed.codePointCount(same, typed.length()); i > 0; i--) {
            TextInput.press(node, KeyCode.BACK_SPACE);
        }
        if (same < now.length()) {
            Event.fireEvent(node, new InputMethodEvent(node, node, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED,
                    List.of(), now.substring(same), -1));
        }
        typed = now;
    }

    @Override
    public void setOnChanged(Runnable listener) {
        if (this.listener == null && listener != null) {
            node.addEventFilter(MouseEvent.MOUSE_CLICKED, tapped);
        } else if (this.listener != null && listener == null) {
            node.removeEventFilter(MouseEvent.MOUSE_CLICKED, tapped);
        }
        this.listener = listener;
    }

    private final Node node;
    private String typed = "";
    private Runnable listener;

    // a tap may have moved the caret, so the typed text is no longer in front of it
    private final EventHandler<MouseEvent> tapped = event -> {
        if (!typed.isEmpty()) {
            typed = "";
            listener.run();
        }
    };

}
