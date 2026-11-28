/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.geometry.Bounds;
import javafx.scene.control.TextInputControl;

/**
 * A node's text as the software keyboard edits it. The keyboard works on a copy with its
 * predictions, corrections and compositions, so it has to know the text and the selection and
 * hear of what changes them. JavaFX's text controls have one by themselves, a node with its own
 * text model puts one in its properties under EditableText.class. Offsets count chars, FX thread only.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public interface EditableText {

    /**
     * With the text that is being composed
     */
    String getText();

    int getSelectionStart();

    int getSelectionEnd();

    void select(int start, int end);

    /**
     * Puts the committed text followed by the composed text in place of that range, with the
     * caret behind it. Composed text is what the keyboard still works on, usually shown
     * underlined, and a later call replaces it.
     */
    void replace(int start, int end, String committed, String composed);

    /**
     * iOS's inline prediction, the part of the composed text of the next replace that the keyboard offers
     * to complete the word with, usually shown like a placeholder. An empty range for none
     */
    default void predicted(int start, int end) {
    }

    /**
     * [screen px] where that range is drawn, null if unknown
     */
    default Bounds getBounds(int start, int end) {
        return null;
    }

    /**
     * @param listener to call after the text or the selection changed by any means, null once the
     *                 keyboard left
     */
    void setOnChanged(Runnable listener);

    /**
     * A text control's, for a node that shows one without giving it the focus
     */
    static EditableText of(TextInputControl control) {
        return new ControlText(control);
    }

}
