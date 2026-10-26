package us.hebi.mobile.ui.controls;

import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A text area with {@link InputTraits#setMaxRows} grows with its text from its pref row count to the max rows, typed a
 * character at a time as on the phones, and shrinks back as the text goes
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class TextAreaRowsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void growsToTheMaxRows() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var area = area();
            InputTraits.setMaxRows(area, 3);
            var fixed = area();
            FxPlatform.showScene(() -> {
                var scene = new Scene(new VBox(area, fixed), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 300, 400);
            FxPlatform.waitForEvents();
            double one = area.getHeight();
            double fixedHeight = fixed.getHeight();

            type(area, "Two\n");
            double two = area.getHeight();
            assertTrue(two > one + 5, platform + " a second row at " + two);
            type(area, "Three");
            assertEquals(two, area.getHeight(), 0.5, platform + " no row more within a line");
            type(area, "\n");
            double three = area.getHeight();
            assertTrue(three > two + 5, platform + " a third row at " + three);
            type(area, "\nFour\nFive");
            assertEquals(three, area.getHeight(), 0.5, platform + " scrolls past the max rows");

            while (area.getLength() > 0) {
                area.end();
                area.deletePreviousChar();
                FxPlatform.waitForEvents();
            }
            assertEquals(one, area.getHeight(), 0.5, platform + " back to the pref row count");

            area.setText("A line long enough that it wraps onto the next one in a field of this width");
            FxPlatform.waitForEvents();
            assertTrue(area.getHeight() > one + 5, platform + " a wrapped line is a row too");

            fixed.setText("1\n2\n3\n4");
            FxPlatform.waitForEvents();
            assertEquals(fixedHeight, fixed.getHeight(), 0.5, platform + " without max rows it keeps its pref row count");
        }
    }

    private static TextArea area() {
        var area = new TextArea();
        area.setWrapText(true);
        area.setPrefRowCount(1);
        return area;
    }

    private static void type(TextArea area, String text) {
        for (char c : text.toCharArray()) {
            area.end();
            area.replaceSelection(String.valueOf(c));
            FxPlatform.waitForEvents();
        }
    }

}
