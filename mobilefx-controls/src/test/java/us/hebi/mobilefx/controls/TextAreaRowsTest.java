package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void growsToTheMaxRows() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var area = area();
            InputTraits.setMaxRows(area, 3);
            var fixed = area();
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new VBox(area, fixed), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 300, 400);
            FxTestToolkit.waitForEvents();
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
                FxTestToolkit.waitForEvents();
            }
            assertEquals(one, area.getHeight(), 0.5, platform + " back to the pref row count");

            area.setText("A line long enough that it wraps onto the next one in a field of this width");
            FxTestToolkit.waitForEvents();
            assertTrue(area.getHeight() > one + 5, platform + " a wrapped line is a row too");

            fixed.setText("1\n2\n3\n4");
            FxTestToolkit.waitForEvents();
            assertEquals(fixedHeight, fixed.getHeight(), 0.5, platform + " without max rows it keeps its pref row count");
        }
    }

    // the stock min height is the inner scroll pane's, which can be taller than one row and depends on earlier layouts
    @FxTest
    public void oneRowIsLaidOutAtItsPrefHeight() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (int maxRows : new int[]{1, 0}) {
                var area = area();
                InputTraits.setMaxRows(area, maxRows);
                area.setText("1\n2\n3\n4");
                FxTestToolkit.showScene(() -> {
                    var scene = new Scene(new VBox(area), 300, 400);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return scene;
                }, 300, 400);
                FxTestToolkit.waitForEvents();
                area.setText("");
                FxTestToolkit.waitForEvents();
                double pref = area.prefHeight(area.getWidth());
                String setup = platform + " max rows " + maxRows;
                assertTrue(area.minHeight(area.getWidth()) <= pref, setup + " min within the pref");
                assertEquals(area.snapSizeY(pref), area.getHeight(), 0.01, setup + " laid out at the pref");
            }
        }
    }

    // a wrapped text never shows the horizontal scroll bar, whose room the stock pref height keeps under the last row
    @FxTest
    public void oneRowIsOneLineTall() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var area = area();
            InputTraits.setMaxRows(area, 6);
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new VBox(area), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 300, 400);
            FxTestToolkit.waitForEvents();
            var content = (Region) area.lookup(".content");
            var text = content.lookup(".text");
            double line = content.snappedTopInset() + text.getLayoutBounds().getHeight() + content.snappedBottomInset();
            assertEquals(line, content.getHeight(), 1, platform + " no room under the line");
        }
    }

    // Arial has a line gap, which goes between the lines, so four rows are taller than four times one
    @FxTest
    public void maxRowsFitTheLinesOfAFontWithALineGap() throws Exception {
        Path file = Path.of("C:/Windows/Fonts/arial.ttf");
        assumeTrue(Files.isRegularFile(file), "no " + file);
        Font font;
        try (var in = Files.newInputStream(file)) {
            font = Font.loadFont(in, 16);
        }
        var area = area();
        area.setFont(font);
        InputTraits.setMaxRows(area, 4);
        var tall = area();
        tall.setFont(font);
        InputTraits.setMaxRows(tall, 10);
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new VBox(area, tall), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 300, 400);

        area.setText("1\n2\n3\n4");
        tall.setText(area.getText());
        FxTestToolkit.waitForEvents();
        double four = area.getHeight();
        assertEquals(tall.getHeight(), four, 0.5, "four rows hold four lines");
        area.setText("1\n2\n3\n4\n5\n6");
        FxTestToolkit.waitForEvents();
        assertEquals(four, area.getHeight(), 0.5, "capped at four lines");
    }

    // TextAreaSkin's own row height varied with earlier measures, so the sampler's area was shorter in some exports
    @FxTest
    public void rowsAreAsTallWithoutMaxRows() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean wrap : new boolean[]{false, true}) {
                var fixed = new TextArea("1\n2");
                fixed.setPrefRowCount(3);
                fixed.setWrapText(wrap);
                var capped = new TextArea("1\n2");
                capped.setPrefRowCount(3);
                capped.setWrapText(wrap);
                InputTraits.setMaxRows(capped, 3);
                FxTestToolkit.showScene(() -> {
                    var scene = new Scene(new VBox(fixed, capped), 300, 400);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return scene;
                }, 300, 400);
                FxTestToolkit.waitForEvents();
                assertEquals(capped.getHeight(), fixed.getHeight(), 0.5, platform + " three rows, wrap " + wrap);
            }
        }
    }

    // EditText clips its scrolled text flat at the padding (S20), so on Android the viewport ends where the text starts
    // at rest and the lines above stay out of the padding. iOS keeps the padding in the content that scrolls.
    @FxTest
    public void scrolledTextClipsAtThePaddingOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var area = area();
            area.setPrefRowCount(3);
            area.setText("1\n2\n3\n4\n5\n6\n7\n8");
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new VBox(area), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 300, 400);
            FxTestToolkit.waitForEvents();
            var text = area.lookup(".content").lookup(".text");
            double atRest = inArea(area, text).getMinY();
            area.setScrollTop(Double.MAX_VALUE);
            FxTestToolkit.waitForEvents();
            assertTrue(inArea(area, text).getMinY() < atRest - 20, platform + " scrolled");

            var viewport = inArea(area, area.lookup(".viewport"));
            if (platform.isAndroid()) {
                assertEquals(atRest, viewport.getMinY(), 0.5, platform + " clipped at the top padding");
                assertEquals(area.getHeight() - atRest, viewport.getMaxY(), 0.5, platform + " and at the bottom one");
            } else {
                assertEquals(area.snappedTopInset(), viewport.getMinY(), 0.5, platform + " the padding scrolls with the text");
                assertTrue(atRest > viewport.getMinY() + 5, platform + " inside the viewport");
            }
        }
    }

    private static Bounds inArea(TextArea area, Node node) {
        return area.sceneToLocal(Nodes.getSceneBounds(node));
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
            FxTestToolkit.waitForEvents();
        }
    }

}
