package us.hebi.mobilefx.host;

import javafx.geometry.Bounds;
import javafx.scene.control.TextInputControl;

/**
 * The text of a node that the software keyboard can edit. The keyboard works on a copy of the text for predictions,
 * corrections, and compositions, so it needs to know the text, the selection, and any changes to them.
 * <p>
 * JavaFX text controls work out of the box. A node with a custom text model needs an implementation in the properties
 * of the node, with {@code EditableText.class} as the key. All offsets count chars. FX thread only.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public interface EditableText {

    /**
     * The complete text, including the text that is still being composed
     */
    String getText();

    int getSelectionStart();

    int getSelectionEnd();

    void select(int start, int end);

    /**
     * Replaces the range with the committed text followed by the composed text, and puts the caret after it. The
     * keyboard is still working on the composed text, which is usually shown with an underline and gets replaced by a
     * later call.
     */
    void replace(int start, int end, String committed, String composed);

    /**
     * Sets the range of the inline prediction on iOS, which is usually shown like a placeholder. The range is the part
     * of the composed text in the next {@code replace} call that the keyboard suggests to complete the word. An empty
     * range means that there is no prediction.
     */
    default void setPrediction(int start, int end) {
    }

    /**
     * The bounds [screen px] of the drawn range, or null if they are unknown
     */
    default Bounds getBounds(int start, int end) {
        return null;
    }

    /**
     * Sets the listener that has to be called after any change of the text or the selection. It is null once the
     * keyboard is no longer connected.
     */
    void setOnChanged(Runnable listener);

    /**
     * Creates the editable text for a text control. This is useful for a node that contains a text control but keeps
     * the focus itself.
     */
    static EditableText of(TextInputControl control) {
        return new ControlText(control);
    }

}
