package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A focused field in a plain ScrollPane moves above the keyboard. This includes the last field, a field that gets the
 * focus while the keyboard is up, and a TextArea taller than the room, which shows its caret. A field that the keyboard
 * does not cover stays where it is. Hiding the keyboard restores the padding, and the page does not stay scrolled past
 * its end.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class KeyboardLiftTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void fieldLowOnTheScreenRises() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var scroll = page(platform, fields);
                // a field that the keyboard would cover, like the Name field on the Text input page of the sampler
                var field = fields.getChildren().stream()
                        .filter(node -> Nodes.getSceneBounds(node).getMaxY() > HEIGHT - KEYBOARD && Nodes.getSceneBounds(node).getMaxY() < Nodes.getSceneBounds(scroll).getMaxY())
                        .findFirst().orElseThrow();
                field.requestFocus();
                var root = MobileRoot.of(scroll);

                root.setKeyboardOverlap(KEYBOARD, Duration.millis(250), Motion.STANDARD);
                layOut(scroll);
                assertTrue(Nodes.getSceneBounds(field).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard at " + Nodes.getSceneBounds(field));
                assertTrue(Nodes.getSceneBounds(field).getMinY() >= Nodes.getSceneBounds(scroll).getMinY(), platform + " still in the viewport");

                root.setKeyboardOverlap(0, Duration.millis(250), Motion.STANDARD);
                layOut(scroll);
                assertEquals(PADDING, scroll.getPadding(), platform + " restored");
            });
        }
    }

    // a field in a nested root without a keyboard, like the Sign in dialog in the sampler
    @FxTest
    public void fieldOfANestedRootRises() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var scroll = page(platform, fields);
                var low = fields.getChildren().stream()
                        .filter(node -> Nodes.getSceneBounds(node).getMaxY() > HEIGHT - KEYBOARD && Nodes.getSceneBounds(node).getMaxY() < Nodes.getSceneBounds(scroll).getMaxY())
                        .findFirst().orElseThrow();
                var field = new TextField("Nested");
                fields.getChildren().set(fields.getChildren().indexOf(low), new MobileRoot(field));
                layOut(scroll);
                field.requestFocus();
                var root = MobileRoot.of(scroll);

                root.setKeyboardOverlap(KEYBOARD, Duration.millis(250), Motion.STANDARD);
                layOut(scroll);
                assertTrue(Nodes.getSceneBounds(field).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard at " + Nodes.getSceneBounds(field));
            });
        }
    }

    @FxTest
    public void fieldClearOfTheKeyboardStays() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var scroll = page(platform, fields);
                scroll.setVvalue(0.5);
                layOut(scroll);
                // a field the keyboard leaves clear on a page scrolled partway, as the Name field on the phones
                var field = fields.getChildren().stream()
                        .filter(node -> Nodes.getSceneBounds(node).getMinY() >= Nodes.getSceneBounds(scroll).getMinY() && Nodes.getSceneBounds(node).getMaxY() + Shell.KEYBOARD_GAP < HEIGHT - KEYBOARD)
                        .findFirst().orElseThrow();
                field.requestFocus();
                double y = Nodes.getSceneBounds(field).getMinY();
                double offset = offset(scroll);
                var root = MobileRoot.of(scroll);

                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                assertEquals(y, Nodes.getSceneBounds(field).getMinY(), 0.5, platform + " unmoved with the keyboard");

                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                assertEquals(offset, offset(scroll), 0.5, platform + " scrolled as before");
                assertEquals(y, Nodes.getSceneBounds(field).getMinY(), 0.5, platform + " unmoved after the keyboard");
            });
        }
    }

    @FxTest
    public void nextFieldUnderTheKeyboardRises() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var scroll = page(platform, fields);
                var first = fields.getChildren().get(0);
                first.requestFocus();
                var root = MobileRoot.of(scroll);
                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                // tapped while the keyboard is up, as the next field of a form
                var next = fields.getChildren().stream()
                        .filter(node -> Nodes.getSceneBounds(node).getMaxY() > HEIGHT - KEYBOARD && Nodes.getSceneBounds(node).getMaxY() < Nodes.getSceneBounds(scroll).getMaxY())
                        .findFirst().orElseThrow();

                next.requestFocus();
                layOut(scroll);
                assertTrue(Nodes.getSceneBounds(next).getMaxY() + Shell.KEYBOARD_GAP <= HEIGHT - KEYBOARD + 0.5, platform + " above the keyboard at " + Nodes.getSceneBounds(next));
                double y = Nodes.getSceneBounds(next).getMinY();

                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                assertEquals(y, Nodes.getSceneBounds(next).getMinY(), 0.5, platform + " stays after the keyboard");
            });
        }
    }

    @FxTest
    public void lastFieldGetsRoom() {
        FxTestToolkit.runAndWait(() -> {
            var fields = fields();
            var scroll = page(MobileOs.ANDROID, fields);
            var last = fields.getChildren().get(fields.getChildren().size() - 1);
            last.requestFocus();
            var root = MobileRoot.of(scroll);

            root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            layOut(scroll);
            assertTrue(Nodes.getSceneBounds(last).getMaxY() <= HEIGHT - KEYBOARD, "above the keyboard at " + Nodes.getSceneBounds(last));
            // the safe area below the page is under the keyboard first
            assertEquals(PADDING.getBottom() + KEYBOARD - SAFE_BOTTOM, scroll.getPadding().getBottom(), 0.5);
        });
    }

    // like UIScrollView once the inset for the keyboard is gone: the page can't stay scrolled past its end
    @FxTest
    public void pageStaysWithinItsEndAfterTheKeyboard() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var scroll = page(platform, fields);
                double end = fields.getHeight() - scroll.getViewportBounds().getHeight();
                var last = fields.getChildren().get(fields.getChildren().size() - 1);
                last.requestFocus();
                var root = MobileRoot.of(scroll);

                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                assertTrue(offset(scroll) > end + Shell.KEYBOARD_GAP, platform + " scrolled into the keyboard's room, " + offset(scroll) + " of " + end);

                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                assertEquals(PADDING, scroll.getPadding(), platform + " restored");
                assertEquals(end, offset(scroll), 0.5, platform + " at its end");
                assertEquals(Nodes.getSceneBounds(scroll).getMaxY() - scroll.snappedBottomInset(), Nodes.getSceneBounds(last).getMaxY(), 0.5, platform + " no room under the last field");
            });
        }
    }

    @FxTest
    public void tallTextAreaShowsItsCaret() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var area = new TextArea("First line\nSecond line");
                area.setPrefRowCount(30);
                fields.getChildren().add(14, area);
                var scroll = page(platform, fields);
                area.requestFocus();
                area.positionCaret(0);
                assertTrue(Nodes.getSceneBounds(area).getMinY() > HEIGHT - KEYBOARD, "the keyboard would cover it");
                var root = MobileRoot.of(scroll);

                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                var shown = Nodes.getSceneBounds(area);
                assertTrue(shown.getHeight() > HEIGHT - KEYBOARD, "taller than the room");
                assertTrue(shown.getMinY() >= Nodes.getSceneBounds(scroll).getMinY() - 0.5, platform + " top in the viewport at " + shown);
                var caret = Nodes.getSceneBounds(area.lookup(".caret"));
                assertTrue(caret.getHeight() > 0 && caret.getMaxY() <= HEIGHT - KEYBOARD, platform + " caret above the keyboard at " + caret);
            });
        }
    }

    @FxTest
    public void tallTextAreaShowsTheCaretLineFarDown() {
        FxTestToolkit.runAndWait(() -> {
            var fields = fields();
            var area = new TextArea(String.join("\n", Collections.nCopies(20, "Line")));
            area.setPrefRowCount(30);
            fields.getChildren().add(14, area);
            var scroll = page(MobileOs.ANDROID, fields);
            area.requestFocus();
            area.end();

            MobileRoot.of(scroll).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            layOut(scroll);
            var caret = Nodes.getSceneBounds(area.lookup(".caret"));
            assertTrue(caret.getMinY() >= Nodes.getSceneBounds(scroll).getMinY(), "caret in the viewport at " + caret);
            assertTrue(caret.getHeight() > 0 && caret.getMaxY() <= HEIGHT - KEYBOARD, "caret above the keyboard at " + caret);
        });
    }

    // When the keyboard resizes the window, Compose brings the whole node of the focused field into view, including the
    // supporting text (bringSelectionEndIntoView in CoreTextField, case 5)
    @FxTest
    public void formFieldRisesWithItsSupportingLine() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                var form = new FormField("Description", "Arm");
                form.setSupportingText("Shown in the robot list");
                form.setMaxLength(20);
                fields.getChildren().add(14, form);
                var scroll = page(platform, fields);
                assertTrue(Nodes.getSceneBounds(form).getMaxY() > HEIGHT - KEYBOARD, "the keyboard would cover it");
                form.getEditor().requestFocus();

                MobileRoot.of(scroll).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                var line = Nodes.getSceneBounds(form.lookup(".footer"));
                assertTrue(line.getMaxY() + Shell.KEYBOARD_GAP <= HEIGHT - KEYBOARD + 0.5, platform + " supporting line above the keyboard at " + line);
            });
        }
    }

    @FxTest
    public void shortTextAreaRises() {
        FxTestToolkit.runAndWait(() -> {
            var fields = fields();
            var area = new TextArea("Several lines\nof text");
            area.setPrefRowCount(3);
            fields.getChildren().add(fields.getChildren().size() - 2, area);
            var scroll = page(MobileOs.IOS, fields);
            area.requestFocus();
            var root = MobileRoot.of(scroll);

            root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
            layOut(scroll);
            assertTrue(Nodes.getSceneBounds(area).getMaxY() <= HEIGHT - KEYBOARD, "above the keyboard at " + Nodes.getSceneBounds(area));
        });
    }

    @FxTest
    public void editableComboBoxAndSpinnerRise() {
        for (boolean spinner : new boolean[]{false, true}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = fields();
                Control owner = spinner ? new Spinner<Integer>(0, 10, 7) : new ComboBox<String>();
                if (owner instanceof Spinner<?> stepper) {
                    stepper.setEditable(true);
                } else {
                    ((ComboBox<?>) owner).setEditable(true);
                }
                fields.getChildren().add(14, owner);
                var scroll = page(MobileOs.IOS, fields);
                assertTrue(Nodes.getSceneBounds(owner).getMaxY() > HEIGHT - KEYBOARD, "the keyboard would cover it");
                // the control takes the focus for its editor
                owner.requestFocus();
                var root = MobileRoot.of(scroll);

                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(scroll);
                assertTrue(Nodes.getSceneBounds(owner).getMaxY() <= HEIGHT - KEYBOARD, owner.getClass().getSimpleName() + " above the keyboard at " + Nodes.getSceneBounds(owner));
            });
        }
    }

    // UIKit moves the keyboard with a spring, not with the 0.383 s and curve 7 of its notification (see keyboard in
    // docs/measurements). The tests run as iOS.
    @FxTest
    public void iosKeyboardMovesOnUIKitsSpring() {
        FxTestToolkit.runAndWait(() -> {
            var keyboard = new SimpleDoubleProperty();
            var motion = KeyboardPadding.animate(keyboard, KEYBOARD, Duration.millis(383), Interpolator.SPLINE(0.38, 0.7, 0.125, 1));
            assertInstanceOf(SpringTransition.class, motion);
            assertEquals(Motion.KEYBOARD.computeSettleTime(-KEYBOARD, 0, 0.5), motion.getCycleDuration().toSeconds(), 1E-9);
            // at its end
            motion.jumpTo(motion.getTotalDuration());
            motion.stop();
            assertEquals(KEYBOARD, keyboard.get());
        });
    }

    private static VBox fields() {
        var fields = new VBox(8);
        for (int i = 0; i < 20; i++) {
            fields.getChildren().add(new TextField("Field " + i));
        }
        return fields;
    }

    // The app is in a root and padded by the safe area, like in the phone host of the sampler. Reduced motion makes the
    // keyboard jump, and the focused text area shows its caret.
    private static ScrollPane page(MobileOs platform, VBox fields) {
        var scroll = new ScrollPane(fields);
        scroll.setFitToWidth(true);
        scroll.setPadding(PADDING);
        var top = new Region();
        top.setPrefHeight(80);
        var frame = new BorderPane(scroll, top, null, null, null);
        frame.setPadding(new Insets(0, 0, SAFE_BOTTOM, 0));
        var root = new MobileRoot(frame);
        try {
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(root, WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                return scene;
            }, WIDTH, HEIGHT);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        layOut(scroll);
        assertEquals(HEIGHT, scroll.getScene().getHeight());
        assertTrue(fields.getHeight() > scroll.getViewportBounds().getHeight(), "scrolls");
        return scroll;
    }

    private static void layOut(Node node) {
        FxTestToolkit.runLayoutPulse(node.getScene());
    }

    // [px] how far the content is scrolled
    private static double offset(ScrollPane scroll) {
        return scroll.getVvalue() * (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 700;
    private static final double KEYBOARD = 300;
    private static final double SAFE_BOTTOM = 34;
    private static final Insets PADDING = new Insets(4);

}
