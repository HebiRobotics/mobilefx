package us.hebi.graalvm.mobile.platform.jfx;

import javafx.scene.Group;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Which clicks bring back the keyboard of the focused node: a still tap on it or inside it, not the end of
 * a scroll over it or a tap beside it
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

    private final Group inside = new Group();
    private final Group field = new Group(inside);
    private final Group label = new Group();
    private final Group root = new Group(field, label);

}
