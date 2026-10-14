package us.hebi.graalvm.mobile.platform.jfx;

import javafx.scene.Group;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which clicks bring back the keyboard of the focused node: a still tap on it or inside it, not the end of
 * a scroll over it or a tap beside it. Android's back ahead of the keyboard ends a selection.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class TextInputTest {

    @Test
    public void stillTapOnTheNodeShows() {
        assertTrue(TextInput.isTapOn(field, field, 0, 0));
        assertTrue(TextInput.isTapOn(field, inside, 0, 0), "a part of its skin");
        assertTrue(TextInput.isTapOn(field, inside, 6, -8), "a finger's jitter");
    }

    @Test
    public void scrollOverTheNodeDoesNot() {
        assertFalse(TextInput.isTapOn(field, field, 0, 40));
        assertFalse(TextInput.isTapOn(field, inside, 0, -11));
        assertFalse(TextInput.isTapOn(field, inside, 8, 8), "the distance, not each axis");
    }

    @Test
    public void tapBesideTheNodeDoesNot() {
        assertFalse(TextInput.isTapOn(field, label, 0, 0));
        assertFalse(TextInput.isTapOn(field, root, 0, 0), "empty space around it");
        assertFalse(TextInput.isTapOn(field, tail -> tail, 0, 0), "not a node, as the scene itself");
    }

    // TextView's selection mode ends at the selection's end, an empty selection stays as it is
    @Test
    public void backEndsTheSelectionAtItsEnd() {
        var text = new Text(4, 9);
        TextInput.endSelection(text);
        assertEquals(9, text.start);
        assertEquals(9, text.end);
        assertEquals(1, text.selects);
        TextInput.endSelection(text);
        assertEquals(1, text.selects, "a caret");
    }

    private static class Text implements EditableText {

        Text(int start, int end) {
            this.start = start;
            this.end = end;
        }

        @Override
        public String getText() {
            return "Ada Lovelace";
        }

        @Override
        public int getSelectionStart() {
            return start;
        }

        @Override
        public int getSelectionEnd() {
            return end;
        }

        @Override
        public void select(int start, int end) {
            this.start = start;
            this.end = end;
            selects++;
        }

        @Override
        public void replace(int start, int end, String committed, String composed) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setOnChanged(Runnable listener) {
        }

        int start;
        int end;
        int selects;

    }

    private final Group inside = new Group();
    private final Group field = new Group(inside);
    private final Group label = new Group();
    private final Group root = new Group(field, label);

}
