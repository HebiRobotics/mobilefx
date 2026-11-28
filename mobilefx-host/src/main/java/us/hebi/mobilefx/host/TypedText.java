/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseEvent;

import java.util.List;

/**
 * For a node that takes an input method's text and tells nobody what it has: the keyboard edits
 * what was typed since the node got the focus or was last tapped, and the node gets the difference
 * as backspace keys and committed text. The keyboard knows nothing of the text around it.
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

    // The node's caret stays behind what was typed
    @Override
    public void select(int start, int end) {
    }

    @Override
    public void replace(int start, int end, String committed, String composed) {
        String now = typed.substring(0, start) + committed + composed + typed.substring(end);
        int same = TextInput.samePrefix(typed, now);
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

    // the caret may be anywhere now
    private final EventHandler<MouseEvent> tapped = event -> {
        if (!typed.isEmpty()) {
            typed = "";
            listener.run();
        }
    };

}
