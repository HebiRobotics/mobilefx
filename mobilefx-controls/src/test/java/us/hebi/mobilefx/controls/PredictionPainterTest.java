package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.IndexRange;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodHighlight;
import javafx.scene.input.InputMethodTextRun;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.shape.MoveTo;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The host passes the inline prediction of iOS to a text control as composed text. The part after the caret is the
 * prediction. It has no underline and another color than the text. Selection, handles, and caret look the same as
 * without a prediction.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class PredictionPainterTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void predictionLikeThePlaceholder() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField());
        var area = FxTestToolkit.runAndWait(() -> new TextArea());
        show(field, area);
        for (TextInputControl control : new TextInputControl[]{field, area}) {
            String name = control.getClass().getSimpleName();
            FxTestToolkit.runAndWait(() -> {
                control.requestFocus();
                predict(control, "hel", "p");
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var text = text(control);
                assertEquals("help", control.getText(), name);
                assertEquals(new IndexRange(3, 3), control.getSelection(), name + " a caret after the typed part");
                assertEquals(3, text.getSelectionStart(), name);
                assertEquals(4, text.getSelectionEnd(), name);
                assertNotEquals(text.getFill(), text.getSelectionFill(), name + " not in the text's color");
                assertFalse(handle(control, "start").isVisible() || handle(control, "end").isVisible(), name + " without handles");
                assertEquals(1, caret(control).getOpacity(), name + " the caret shows");
                // the dashed line under the typed part ends before the prediction
                List<Line> lines = lines(control);
                assertEquals(1, lines.size(), name + " one underline");
                double predictionX = text.localToScene(text.rangeShape(3, 4)[0] instanceof MoveTo move ? move.getX() : 0, 0).getX();
                assertTrue(lines.get(0).localToScene(lines.get(0).getEndX(), 0).getX() <= predictionX, name + " no underline under the prediction");
            });

            // TextAreaSkin sets the selection range of the text again with every layout
            FxTestToolkit.runAndWait(() -> {
                control.requestLayout();
                control.getScene().getRoot().layout();
                assertEquals(3, text(control).getSelectionStart(), name + " after a layout");
                assertEquals(4, text(control).getSelectionEnd(), name + " after a layout");
            });

            FxTestToolkit.runAndWait(() -> control.selectRange(0, 4));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var text = text(control);
                assertEquals(0, text.getSelectionStart(), name + " the user's selection");
                assertEquals(4, text.getSelectionEnd(), name + " the user's selection");
                assertEquals(text.getFill(), text.getSelectionFill(), name + " the selected text keeps its color");
                control.positionCaret(3);
            });
            FxTestToolkit.waitForEvents();

            FxTestToolkit.runAndWait(() -> control.getProperties().remove(PredictionPainter.PREDICTION_PROPERTY));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var text = text(control);
                assertEquals(-1, text.getSelectionStart(), name + " without a prediction");
                assertEquals(-1, text.getSelectionEnd(), name + " without a prediction");
                assertEquals(text.getFill(), text.getSelectionFill(), name + " without a prediction");
            });

            FxTestToolkit.runAndWait(() -> {
                predict(control, "tomo", "rrow");
                control.setText("tom");
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var text = text(control);
                assertEquals(-1, text.getSelectionEnd(), name + " a range past the text");
                assertEquals(text.getFill(), text.getSelectionFill(), name + " a range past the text");
            });
        }
    }

    @FxTest
    public void disposeGivesTheSkinsFillBack() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField());
        show(field);
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            predict(field, "hel", "p");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var text = text(field);
            field.setSkin(null);
            assertEquals(-1, text.getSelectionEnd());
            assertEquals(text.getFill(), text.getSelectionFill());
        });
    }

    // like ControlText does for marked text on iOS: the composed word with the caret after the typed part
    private static void predict(TextInputControl control, String typed, String predicted) {
        int start = control.getSelection().getStart();
        var runs = List.of(new InputMethodTextRun(typed, InputMethodHighlight.UNSELECTED_RAW), new InputMethodTextRun(predicted, null));
        control.getProperties().put(PredictionPainter.PREDICTION_PROPERTY, new IndexRange(start + typed.length(), start + typed.length() + predicted.length()));
        Event.fireEvent(control, new InputMethodEvent(control, control, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, runs, "", -1));
        control.selectRange(start + typed.length(), start + typed.length());
    }

    // the one Text whose selection fill the skins bind
    private static Text text(TextInputControl control) {
        return all(control, Text.class).stream().filter(text -> text.selectionFillProperty().isBound()).findFirst().orElseThrow();
    }

    private static List<Line> lines(TextInputControl control) {
        return all(control, Line.class).stream().filter(Node::isVisible).toList();
    }

    private static <T> List<T> all(Parent parent, Class<T> type) {
        var found = new ArrayList<T>();
        for (Node node : parent.getChildrenUnmodifiable()) {
            if (type.isInstance(node)) {
                found.add(type.cast(node));
            }
            if (node instanceof Parent child) {
                found.addAll(all(child, type));
            }
        }
        return found;
    }

    private static Node caret(TextInputControl control) {
        return control.lookup(".caret");
    }

    private static Region handle(TextInputControl control, String end) {
        return (Region) control.getScene().getRoot().lookup(".text-handle." + end);
    }

    // under a root, which has the text handles
    private static void show(TextInputControl... controls) throws Exception {
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new VBox(controls)));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 300, 400);
        FxTestToolkit.waitForEvents();
    }

}
