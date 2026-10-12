package us.hebi.graalvm.mobile.controls;

import javafx.application.ColorScheme;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The caret in the tint on both platforms, the selection with its handles in place of the caret,
 * Android's floating label from the prompt text, and the phones' dot for a password
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class TextSkinsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void caretInTheTint() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = new TextField("text");
                var password = new PasswordField();
                var area = new TextArea("text");
                layOut(platform, field, password, area);
                Color accent = Color.web(platform == MobileOs.IOS ? "#007aff" : "#6750a4");
                for (TextInputControl control : new TextInputControl[]{field, password, area}) {
                    var caret = (Path) control.lookup(".caret");
                    assertNotNull(caret, platform + " " + control);
                    assertEquals(accent, caret.getFill(), platform + " " + control);
                    assertEquals(accent, caret.getStroke(), platform + " " + control);
                }
            }
        });
    }

    @Test
    public void selectionInTheTint() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = new TextField("text");
                var area = new TextArea("text");
                layOut(platform, field, area);
                Color accent = Color.web(platform == MobileOs.IOS ? "#007aff" : "#6750a4");
                double opacity = platform == MobileOs.IOS ? 0.2 : 0.4;
                var highlight = (Path) field.lookup(".selection-highlight");
                assertEquals(accent, highlight.getFill(), platform.name());
                assertEquals(opacity, highlight.getOpacity(), 1e-6, platform.name());
                // TextAreaSkin's paths, one per paragraph, are in a group
                assertEquals(opacity, area.lookup(".selection-highlight").getOpacity(), 1e-6, platform + " area");
            }
        });
    }

    @Test
    public void caretHiddenWithARange() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxPlatform.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxPlatform.runAndWait(() -> new TextArea("Several lines\nof text"));
            show(platform, field, area);
            for (TextInputControl control : new TextInputControl[]{field, area}) {
                String name = platform + " " + control.getClass().getSimpleName();
                FxPlatform.runAndWait(() -> {
                    control.requestFocus();
                    control.positionCaret(4);
                });
                FxPlatform.waitForEvents();
                assertEquals(1, FxPlatform.runAndWait(() -> caret(control).getOpacity()), name + " collapsed");
                FxPlatform.runAndWait(() -> control.selectRange(4, 8));
                FxPlatform.waitForEvents();
                assertEquals(0, FxPlatform.runAndWait(() -> caret(control).getOpacity()), name + " with a range");
                FxPlatform.runAndWait(control::deselect);
                FxPlatform.waitForEvents();
                assertEquals(1, FxPlatform.runAndWait(() -> caret(control).getOpacity()), name + " collapsed again");
                assertFalse(FxPlatform.runAndWait(() -> handle(control, "start").isVisible() || handle(control, "end").isVisible()),
                        name + " without handles");
            }
        }
    }

    @Test
    public void handlesAtBothEndsOfASelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxPlatform.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxPlatform.runAndWait(() -> new TextArea("Several lines\nof text"));
            show(platform, field, area);
            FxPlatform.runAndWait(() -> {
                field.requestFocus();
                field.selectRange(8, 4);
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                String name = platform + " field";
                var start = handle(field, "start");
                var end = handle(field, "end");
                assertTrue(start.isVisible() && end.isVisible(), name);
                Node highlight = field.lookup(".selection-highlight");
                Bounds selection = field.sceneToLocal(highlight.localToScene(highlight.getLayoutBounds()));
                assertEquals(selection.getMinX(), start.getLayoutX(), 1, name + " start");
                assertEquals(selection.getMaxX(), end.getLayoutX(), 1, name + " end");
                assertEquals(start.getLayoutY(), end.getLayoutY(), 0.5, name + " on one line");
                double lineHeight = part(start, "stem").getHeight();
                assertEquals(selection.getHeight(), lineHeight, 2, name + " the stem over the line");
                if (platform == MobileOs.IOS) {
                    // the dot above the start and below the end, on the bar
                    assertEquals(0, part(start, "knob").getBoundsInParent().getMaxY(), 0.5, name);
                    assertEquals(lineHeight, part(end, "knob").getBoundsInParent().getMinY(), 0.5, name);
                    assertEquals(0, part(start, "knob").getBoundsInParent().getCenterX(), 0.5, name);
                    assertEquals(2, part(start, "stem").getWidth(), name);
                } else {
                    // both drops under the line, pointing at their end from outside the selection
                    assertEquals(lineHeight, part(start, "knob").getBoundsInParent().getMinY(), 0.5, name);
                    assertEquals(lineHeight, part(end, "knob").getBoundsInParent().getMinY(), 0.5, name);
                    assertEquals(0, part(start, "knob").getBoundsInParent().getMaxX(), 0.5, name);
                    assertEquals(0, part(end, "knob").getBoundsInParent().getMinX(), 0.5, name);
                    assertEquals(0, part(start, "stem").getWidth(), name);
                }
            });
            FxPlatform.runAndWait(() -> {
                area.requestFocus();
                // from "eral" to "of t"
                area.selectRange(3, 18);
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                String name = platform + " area";
                var start = handle(area, "start");
                var end = handle(area, "end");
                assertTrue(start.isVisible() && end.isVisible(), name);
                assertFalse(handle(field, "start").isVisible() || handle(field, "end").isVisible(), name + " the field lost the focus");
                double lineHeight = part(start, "stem").getHeight();
                assertEquals(lineHeight, end.getLayoutY() - start.getLayoutY(), 0.5, name + " the end on the second line");
                assertTrue(end.getLayoutX() < start.getLayoutX(), name + " \"of t\" ends left of where \"eral\" starts");
            });
        }
    }

    @Test
    public void handlesFollowTheScrolledText() throws Exception {
        var field = FxPlatform.runAndWait(() -> new TextField("A rather long text that scrolls inside the field"));
        show(MobileOs.IOS, field);
        int length = field.getLength();
        FxPlatform.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(0, length);
        });
        FxPlatform.waitForEvents();
        double end = FxPlatform.runAndWait(() -> {
            assertFalse(handle(field, "start").isVisible(), "the start scrolled out");
            assertTrue(handle(field, "end").isVisible(), "the end at the caret");
            return handle(field, "end").getLayoutX();
        });
        FxPlatform.runAndWait(() -> field.selectRange(length, 0));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(handle(field, "start").isVisible(), "the start at the caret");
            assertFalse(handle(field, "end").isVisible(), "the end scrolled out");
            assertTrue(handle(field, "start").getLayoutX() < end);
        });
    }

    @Test
    public void handlesStayOnTheTextInAMovedParent() throws Exception {
        var field = FxPlatform.runAndWait(() -> new TextField("Ada Lovelace"));
        var parent = FxPlatform.runAndWait(() -> new VBox(field));
        show(MobileOs.IOS, parent);
        FxPlatform.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(4, 8);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            parent.setTranslateX(40);
            parent.setTranslateY(60);
            field.setPrefWidth(200);
            parent.applyCss();
            parent.layout();
            var start = handle(field, "start");
            var end = handle(field, "end");
            assertTrue(start.isVisible() && end.isVisible());
            Node highlight = field.lookup(".selection-highlight");
            Bounds selection = field.sceneToLocal(highlight.localToScene(highlight.getLayoutBounds()));
            assertEquals(selection.getMinX(), start.getLayoutX(), 1, "start");
            assertEquals(selection.getMaxX(), end.getLayoutX(), 1, "end");
            assertEquals(selection.getMinY(), start.getLayoutY(), 1, "on the line");
        });
    }

    @Test
    public void areaHandlesFollowTheScrolledText() throws Exception {
        var area = FxPlatform.runAndWait(() -> {
            var lines = new StringBuilder("first");
            for (int i = 0; i < 40; i++) {
                lines.append("\nline ").append(i);
            }
            var control = new TextArea(lines.toString());
            control.setPrefRowCount(4);
            return control;
        });
        show(MobileOs.IOS, area);
        FxPlatform.runAndWait(() -> {
            area.requestFocus();
            area.selectRange(0, 5);
            area.setScrollTop(0);
        });
        FxPlatform.waitForEvents();
        double top = FxPlatform.runAndWait(() -> {
            assertTrue(handle(area, "start").isVisible(), "the first line in view");
            return handle(area, "end").getLayoutY();
        });
        FxPlatform.runAndWait(() -> area.setScrollTop(10));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertEquals(top - 10, handle(area, "end").getLayoutY(), 0.5, "moved with the text"));
        FxPlatform.runAndWait(() -> area.setScrollTop(200));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertFalse(handle(area, "start").isVisible(), "the first line scrolled out");
            assertFalse(handle(area, "end").isVisible(), "the first line scrolled out");
        });
    }

    @Test
    public void noHandlesWithoutFocus() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var other = FxPlatform.runAndWait(() -> new TextField("other"));
            var field = FxPlatform.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxPlatform.runAndWait(() -> new TextArea("Several lines\nof text"));
            show(platform, other, field, area);
            FxPlatform.runAndWait(() -> {
                other.requestFocus();
                field.selectRange(4, 8);
                area.selectRange(3, 18);
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                for (TextInputControl control : new TextInputControl[]{field, area}) {
                    String name = platform + " " + control.getClass().getSimpleName();
                    assertFalse(handle(control, "start").isVisible(), name);
                    assertFalse(handle(control, "end").isVisible(), name);
                }
            });
        }
    }

    @Test
    public void labelFloatsOnFocusAndText() throws Exception {
        FxPlatform.runAndWait(() -> {
            var field = new TextField();
            field.setPromptText("Name");
            layOut(MobileOs.ANDROID, field);
            assertInstanceOf(MaterialTextFieldSkin.class, field.getSkin());
            var label = (Label) field.lookup(".floating-label");
            assertEquals("Name", label.getText());
            assertEquals(1, label.getScaleX());
            assertEquals(0, label.getTranslateY());
            field.setText("Ada");
            assertEquals(0.75, label.getScaleX());
            assertEquals(0, label.getBoundsInParent().getCenterY(), 0.5, "on the outline");
            assertEquals(field.snappedLeftInset() - label.snappedLeftInset(), label.getBoundsInParent().getMinX(), 0.5,
                    "from the left edge");
            field.setText("");
            assertEquals(1, label.getScaleX());
        });
    }

    @Test
    public void iosKeepsThePrompt() throws Exception {
        FxPlatform.runAndWait(() -> {
            var field = new TextField();
            field.setPromptText("Name");
            layOut(MobileOs.IOS, field);
            assertInstanceOf(CaretTextFieldSkin.class, field.getSkin());
            assertFalse(field.getSkin() instanceof MaterialTextFieldSkin);
            assertNull(field.lookup(".floating-label"));
        });
    }

    @Test
    public void passwordMaskedWithThePhonesDot() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var password = new PasswordField();
                password.setText("abc");
                var field = new TextField("a\u25cfb");
                layOut(platform, password, field);
                assertEquals("\u2022\u2022\u2022", ((Text) password.lookup(".text")).getText(), platform.name());
                assertEquals("a\u25cfb", ((Text) field.lookup(".text")).getText(), platform + " a text field shows its text");
            }
        });
    }

    private static Path caret(TextInputControl control) {
        return (Path) control.lookup(".caret");
    }

    private static Region handle(TextInputControl control, String end) {
        return (Region) control.lookup(".text-handle." + end);
    }

    private static Region part(Node handle, String styleClass) {
        return (Region) handle.lookup("." + styleClass);
    }

    // shown, a control has the focus only in a showing window
    private static void show(MobileOs platform, TextInputControl... controls) throws Exception {
        show(platform, FxPlatform.runAndWait(() -> new VBox(controls)));
    }

    private static void show(MobileOs platform, Parent root) throws Exception {
        FxPlatform.showScene(() -> {
            var scene = new Scene(root, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 300, 400);
        FxPlatform.waitForEvents();
    }

    private static void layOut(MobileOs platform, TextInputControl... controls) {
        var root = new VBox(controls);
        var scene = new Scene(root, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        // the label jumps
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
    }

}
