package us.hebi.mobilefx.controls;

import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The skin utilities and the reused Text measure the same as a new Text
 *
 * @author Florian Enner
 * @since 21 Dec 2026
 */
public class TextUtilsTest {

    @FxTest
    public void widthsMatchANewText() {
        FxTestToolkit.runAndWait(() -> {
            for (Font font : fonts()) {
                for (String text : TEXTS) {
                    String what = font + " " + text;
                    double expected = newText(font, text, 0, TextBoundsType.LOGICAL).getLayoutBounds().getWidth();
                    assertEquals(expected, TextUtils.JfxUtils.computeTextWidth(font, text), what);
                    assertEquals(expected, TextUtils.computeTextWidth(font, text), what);
                    assertEquals(expected, TextUtils.getWidth(font, text), what);
                }
            }
        });
    }

    @FxTest
    public void heightsMatchANewText() {
        var problems = new ArrayList<String>();
        FxTestToolkit.runAndWait(() -> {
            for (Font font : fonts()) {
                for (String text : TEXTS.subList(2, TEXTS.size())) {
                    for (double lineSpacing : new double[]{0, 7.5}) {
                        for (var boundsType : List.of(TextBoundsType.LOGICAL, TextBoundsType.LOGICAL_VERTICAL_CENTER)) {
                            String what = font + " " + text + " " + lineSpacing + " " + boundsType;
                            double expected = newText(font, text, lineSpacing, boundsType).getLayoutBounds().getHeight();
                            double measured = TextUtils.getHeight(font, text, lineSpacing, boundsType);
                            double fast = TextUtils.JfxUtils.computeTextHeight(font, text, lineSpacing, boundsType);
                            double fallback = TextUtils.computeTextHeight(font, text, lineSpacing, boundsType);
                            if (measured != expected || fast != expected || fallback != expected) {
                                problems.add(what + ": Text " + expected + ", measured " + measured + ", fast " + fast + ", fallback " + fallback);
                            }
                        }
                    }
                }
            }
        });
        assertEquals(List.of(), problems);
    }

    @FxTest
    public void visualHeightsMeasureByText() {
        FxTestToolkit.runAndWait(() -> {
            var font = Font.getDefault();
            double expected = newText(font, "Ag", 0, TextBoundsType.VISUAL).getLayoutBounds().getHeight();
            assertEquals(expected, TextUtils.getHeight(font, "Ag", 0, TextBoundsType.VISUAL));
            // the reused Text is back to logical bounds afterwards
            assertEquals(newText(font, "Ag", 0, TextBoundsType.LOGICAL).getLayoutBounds().getWidth(), TextUtils.computeTextWidth(font, "Ag"));
        });
    }

    private static List<Font> fonts() {
        double size = Font.getDefault().getSize();
        return List.of(Font.getDefault(), Font.font(size * 0.75), Font.font("System", FontWeight.BOLD, size * 2),
                Font.font("Serif", size * 1.5));
    }

    private static Text newText(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        var measured = new Text();
        measured.setFont(font);
        measured.setText(text);
        measured.setLineSpacing(lineSpacing);
        measured.setBoundsType(boundsType);
        return measured;
    }

    // null and empty are only used for widths
    private static final List<String> TEXTS = Arrays.asList(null, "", "\n", "1\n2", "Navigation", "A page with a longer name",
            "😀 smile", "日本語のテキスト", "مرحبا");

}
