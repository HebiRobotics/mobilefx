package us.hebi.mobile.ui.controls;

import javafx.scene.control.TextField;
import org.junit.jupiter.api.BeforeAll;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The keys and the Done bar a node keeps for the host, null for the defaults
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public class InputTraitsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void keptOnTheNode() {
        FxPlatform.runAndWait(() -> {
            var field = new TextField();
            assertNull(InputTraits.getKeyboard(field));
            assertNull(InputTraits.getKeyboardAccessory(field));
            InputTraits.setKeyboard(field, InputTraits.Keys.EMAIL);
            InputTraits.setKeyboardAccessory(field, true);
            assertEquals(InputTraits.Keys.EMAIL, InputTraits.getKeyboard(field));
            assertEquals(true, InputTraits.getKeyboardAccessory(field));
            assertNull(InputTraits.getKeyboard(new TextField()), "per node");
            InputTraits.setKeyboard(field, null);
            InputTraits.setKeyboardAccessory(field, null);
            assertNull(InputTraits.getKeyboard(field));
            assertNull(InputTraits.getKeyboardAccessory(field));
            assertTrue(field.getProperties().isEmpty(), "nothing left behind");
        });
    }

}
