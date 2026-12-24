package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.TransitionEvent;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.lang.ref.WeakReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The look of the text controls in both themes. The caret has the tint color, a selection shows handles instead of the
 * caret, and passwords are masked with the dot of the phones.
 * <p>
 * Android: The prompt text is a floating label. Text fields and pickers are the outlined field from Material (56 dp).
 * <p>
 * iOS: The fields are the rounded rect from UITextField (34 pt) inside a touch target of 44 pt.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class TextSkinsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void caretInTheTint() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = new TextField("text");
                var password = new PasswordField();
                var area = new TextArea("text");
                layOut(platform, field, password, area);
                Color accent = accent(field);
                for (TextInputControl control : new TextInputControl[]{field, password, area}) {
                    var caret = (Path) control.lookup(".caret");
                    assertNotNull(caret, platform + " " + control);
                    assertEquals(accent, caret.getFill(), platform + " " + control);
                    assertEquals(accent, caret.getStroke(), platform + " " + control);
                }
            }
        });
    }

    @FxTest
    public void selectionInTheTint() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = new TextField("text");
                var area = new TextArea("text");
                layOut(platform, field, area);
                Color accent = accent(field);
                double opacity = platform.isIos() ? 0.2 : 0.4;
                var highlight = (Path) field.lookup(".selection-highlight");
                assertEquals(accent, highlight.getFill(), platform.name());
                assertEquals(opacity, highlight.getOpacity(), 1e-6, platform.name());
                // TextAreaSkin has a group with one path for each paragraph
                assertEquals(opacity, area.lookup(".selection-highlight").getOpacity(), 1e-6, platform + " area");
            }
        });
    }

    @FxTest
    public void caretHiddenWithARange() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
            showInRoot(platform, field, area);
            for (TextInputControl control : new TextInputControl[]{field, area}) {
                String name = platform + " " + control.getClass().getSimpleName();
                FxTestToolkit.runAndWait(() -> {
                    control.requestFocus();
                    control.positionCaret(4);
                });
                FxTestToolkit.waitForEvents();
                assertEquals(1, FxTestToolkit.runAndWait(() -> caret(control).getOpacity()), name + " collapsed");
                FxTestToolkit.runAndWait(() -> control.selectRange(4, 8));
                FxTestToolkit.waitForEvents();
                assertEquals(0, FxTestToolkit.runAndWait(() -> caret(control).getOpacity()), name + " with a range");
                FxTestToolkit.runAndWait(control::deselect);
                FxTestToolkit.waitForEvents();
                assertEquals(1, FxTestToolkit.runAndWait(() -> caret(control).getOpacity()), name + " collapsed again");
                assertFalse(FxTestToolkit.runAndWait(() -> handle(control, "start").isVisible() || handle(control, "end").isVisible()),
                        name + " without handles");
            }
        }
    }

    // The stock TextInputControlSkin starts to blink whenever the caret moves, even without the focus. The blink has to
    // stay off, because it pulses in every frame with nothing to draw.
    @FxTest
    public void unfocusedTextRequestsNoPulsesAfterACaretMove() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
            var other = FxTestToolkit.runAndWait(() -> new Button("Other"));
            show(platform, FxTestToolkit.runAndWait(() -> new VBox(other, field, area)));
            FxTestToolkit.runAndWait(() -> {
                other.requestFocus();
                field.positionCaret(4);
                area.positionCaret(4);
            });
            // wait until the pulses from showing the scene are over
            FxTestToolkit.waitFor(Duration.seconds(1));
            var pulses = new AtomicInteger();
            Runnable pulsed = pulses::incrementAndGet;
            FxTestToolkit.runAndWait(() -> field.getScene().addPostLayoutPulseListener(pulsed));
            FxTestToolkit.advance(Duration.millis(300));
            FxTestToolkit.runAndWait(() -> field.getScene().removePostLayoutPulseListener(pulsed));
            // There may be one pulse after the wait. The blink would cause about 18.
            assertTrue(pulses.get() <= 1, platform + " " + pulses.get() + " pulses at rest");
        }
    }

    // A focused field without an open keyboard is not being edited, like a native field that is not the first
    // responder. It shows no caret and does not blink, because on the S20 the blink of an idle field took about 12% of
    // a core. The caret blinks while the keyboard is open for the field.
    @FxTest
    public void caretOnlyWithTheKeyboard() throws Exception {
        var keyboard = new SimpleObjectProperty<Node>();
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardOwner(keyboard));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
                show(platform, field);
                FxTestToolkit.runAndWait(() -> {
                    field.requestFocus();
                    field.positionCaret(4);
                });
                FxTestToolkit.waitFor(Duration.seconds(1));
                var pulses = new AtomicInteger();
                Runnable pulsed = pulses::incrementAndGet;
                FxTestToolkit.runAndWait(() -> field.getScene().addPostLayoutPulseListener(pulsed));
                FxTestToolkit.advance(Duration.millis(1500));
                FxTestToolkit.runAndWait(() -> field.getScene().removePostLayoutPulseListener(pulsed));
                assertEquals(0, FxTestToolkit.runAndWait(() -> caret(field).getOpacity()), platform + " focused without the keyboard");
                assertTrue(pulses.get() <= 1, platform + " " + pulses.get() + " pulses at rest");

                var opacities = new CopyOnWriteArrayList<Double>();
                FxTestToolkit.runAndWait(() -> {
                    keyboard.set(field);
                    assertEquals(1, caret(field).getOpacity(), platform + " with the keyboard");
                    caret(field).opacityProperty().addListener((obs, old, opacity) -> opacities.add(opacity.doubleValue()));
                });
                FxTestToolkit.waitFor(() -> opacities.contains(0.0) && opacities.get(opacities.size() - 1) == 1);
                FxTestToolkit.runAndWait(() -> {
                    keyboard.set(null);
                    assertEquals(0, caret(field).getOpacity(), platform + " once the keyboard went");
                });
            }
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardOwner(null));
        }
    }

    // The property with the keyboard owner is static on the phones. If the caret never stopped listening to it, every
    // page with a text field would stay in memory.
    @FxTest
    public void anUnfocusedPageIsCollectable() throws Exception {
        var keyboard = new SimpleObjectProperty<Node>();
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardOwner(keyboard));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.runAndWait(() -> {
                    var field = new TextField("Ada Lovelace");
                    layOut(platform, field);
                    var collectable = new WeakReference<>(field);
                    field = null;
                    for (int i = 0; i < 20 && collectable.get() != null; i++) {
                        System.gc();
                    }
                    assertNull(collectable.get(), platform + ": nothing keeps an unfocused field");
                });
            }
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardOwner(null));
        }
    }

    // A removed field keeps the focus until the next pulse of the scene
    @FxTest
    public void aFocusedPageIsCollectableOnceRemoved() throws Exception {
        var keyboard = new SimpleObjectProperty<Node>();
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardOwner(keyboard));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var collectable = new WeakReference<>(FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace")));
                show(platform, FxTestToolkit.runAndWait(() -> new VBox(collectable.get())));
                FxTestToolkit.runAndWait(() -> {
                    collectable.get().requestFocus();
                    collectable.get().positionCaret(4);
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    keyboard.set(collectable.get());
                    assertEquals(1, caret(collectable.get()).getOpacity(), platform + " with the keyboard");
                    collectable.get().getScene().setRoot(new VBox());
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> keyboard.set(null));
                for (int i = 0; i < 20 && collectable.get() != null; i++) {
                    System.gc();
                }
                assertNull(collectable.get(), platform + ": nothing keeps a removed field");
            }
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardOwner(null));
        }
    }

    // The blink can't be a Timeline, because a Timeline pulses in every frame. On the iPhone this caused 120 pulses a
    // second for only 2 presented frames.
    @FxTest
    public void caretBlinksWithoutPulsingInBetween() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            show(platform, field);
            FxTestToolkit.runAndWait(() -> {
                field.requestFocus();
                field.positionCaret(4);
            });
            FxTestToolkit.waitFor(Duration.seconds(1));
            var pulses = new AtomicInteger();
            var opacities = new CopyOnWriteArrayList<Double>();
            Runnable pulsed = pulses::incrementAndGet;
            FxTestToolkit.runAndWait(() -> {
                field.getScene().addPostLayoutPulseListener(pulsed);
                caret(field).opacityProperty().addListener((obs, old, opacity) -> opacities.add(opacity.doubleValue()));
            });
            // one cycle, off and on again
            FxTestToolkit.waitFor(() -> opacities.contains(0.0) && opacities.get(opacities.size() - 1) == 1);
            FxTestToolkit.runAndWait(() -> field.getScene().removePostLayoutPulseListener(pulsed));
            // There is one pulse for each step, and iOS fades in four steps each way. A running animation would pulse
            // about 60 times.
            assertTrue(pulses.get() <= 20, platform + " " + pulses.get() + " pulses for " + opacities);
        }
    }

    @FxTest
    public void handlesAtBothEndsOfASelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
            showInRoot(platform, field, area);
            FxTestToolkit.runAndWait(() -> {
                field.requestFocus();
                field.selectRange(8, 4);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                String name = platform + " field";
                var start = handle(field, "start");
                var end = handle(field, "end");
                assertTrue(start.isVisible() && end.isVisible(), name);
                Node highlight = field.lookup(".selection-highlight");
                Bounds selection = field.sceneToLocal(Nodes.getSceneBounds(highlight));
                assertEquals(selection.getMinX(), start.getLayoutX(), 1, name + " start");
                assertEquals(selection.getMaxX(), end.getLayoutX(), 1, name + " end");
                assertEquals(start.getLayoutY(), end.getLayoutY(), 0.5, name + " on one line");
                double lineHeight = part(start, "stem").getHeight();
                assertEquals(selection.getHeight(), lineHeight, 2, name + " the stem over the line");
                if (platform.isIos()) {
                    // the start handle has the dot above the bar, and the end handle has it below the bar
                    assertEquals(0, part(start, "knob").getBoundsInParent().getMaxY(), 0.5, name);
                    assertEquals(lineHeight, part(end, "knob").getBoundsInParent().getMinY(), 0.5, name);
                    assertEquals(0, part(start, "knob").getBoundsInParent().getCenterX(), 0.5, name);
                    assertEquals(2, part(start, "stem").getWidth(), name);
                    // same size as in UITextField on iOS 27
                    assertEquals(16, part(start, "knob").getWidth(), name);
                    assertEquals(16, part(end, "knob").getHeight(), name);
                } else {
                    // both drops are below the line and outside the selection
                    assertEquals(lineHeight, part(start, "knob").getBoundsInParent().getMinY(), 0.5, name);
                    assertEquals(lineHeight, part(end, "knob").getBoundsInParent().getMinY(), 0.5, name);
                    assertEquals(0, part(start, "knob").getBoundsInParent().getMaxX(), 0.5, name);
                    assertEquals(0, part(end, "knob").getBoundsInParent().getMinX(), 0.5, name);
                    assertEquals(0, part(start, "stem").getWidth(), name);
                }
            });
            FxTestToolkit.runAndWait(() -> {
                area.requestFocus();
                // from "eral" to "of t"
                area.selectRange(3, 18);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                String name = platform + " area";
                var start = handle(area, "start");
                var end = handle(area, "end");
                assertTrue(start.isVisible() && end.isVisible(), name);
                assertEquals(3, area.getScene().getRoot().lookupAll(".text-handle").size(), name + " the field lost the focus: one set of handles");
                double lineHeight = part(start, "stem").getHeight();
                assertEquals(lineHeight, end.getLayoutY() - start.getLayoutY(), 0.5, name + " the end on the second line");
                // the layer rounds the positions to whole pixels, so both can be equal
                assertTrue(end.getLayoutX() <= start.getLayoutX(), name + " \"of t\" ends left of where \"eral\" starts");
            });
        }
    }

    @FxTest
    public void handlesFollowTheScrolledText() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("A rather long text that scrolls inside the field"));
        showInRoot(MobileOs.IOS, field);
        int length = field.getLength();
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(0, length);
        });
        FxTestToolkit.waitForEvents();
        double end = FxTestToolkit.runAndWait(() -> {
            assertFalse(handle(field, "start").isVisible(), "the start scrolled out");
            assertTrue(handle(field, "end").isVisible(), "the end at the caret");
            return handle(field, "end").getLayoutX();
        });
        FxTestToolkit.runAndWait(() -> field.selectRange(length, 0));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(handle(field, "start").isVisible(), "the start at the caret");
            assertFalse(handle(field, "end").isVisible(), "the end scrolled out");
            assertTrue(handle(field, "start").getLayoutX() < end);
        });
    }

    @FxTest
    public void handlesStayOnTheTextInAMovedParent() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var parent = FxTestToolkit.runAndWait(() -> new VBox(field));
        showInRoot(MobileOs.IOS, parent);
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(4, 8);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            parent.setTranslateX(40);
            parent.setTranslateY(60);
            field.setPrefWidth(200);
            // the handles are on a layer of the root and follow after the layout
            FxTestToolkit.runLayoutPulse(field.getScene());
            var start = handle(field, "start");
            var end = handle(field, "end");
            assertTrue(start.isVisible() && end.isVisible());
            Node highlight = field.lookup(".selection-highlight");
            Bounds selection = field.sceneToLocal(Nodes.getSceneBounds(highlight));
            assertEquals(selection.getMinX(), field.sceneToLocal(start.localToScene(0, 0)).getX(), 1, "start");
            assertEquals(selection.getMaxX(), field.sceneToLocal(end.localToScene(0, 0)).getX(), 1, "end");
            assertEquals(selection.getMinY(), field.sceneToLocal(start.localToScene(0, 0)).getY(), 1, "on the line");
        });
    }

    @FxTest
    public void areaHandlesFollowTheScrolledText() throws Exception {
        var area = FxTestToolkit.runAndWait(() -> {
            var lines = new StringBuilder("first");
            for (int i = 0; i < 40; i++) {
                lines.append("\nline ").append(i);
            }
            var control = new TextArea(lines.toString());
            control.setPrefRowCount(4);
            return control;
        });
        showInRoot(MobileOs.IOS, area);
        FxTestToolkit.runAndWait(() -> {
            area.requestFocus();
            area.selectRange(0, 5);
            area.setScrollTop(0);
        });
        FxTestToolkit.waitForEvents();
        double top = FxTestToolkit.runAndWait(() -> {
            assertTrue(handle(area, "start").isVisible(), "the first line in view");
            return handle(area, "end").getLayoutY();
        });
        FxTestToolkit.runAndWait(() -> area.setScrollTop(10));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(top - 10, handle(area, "end").getLayoutY(), 0.5, "moved with the text"));
        FxTestToolkit.runAndWait(() -> area.setScrollTop(200));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(handle(area, "start").isVisible(), "the first line scrolled out");
            assertFalse(handle(area, "end").isVisible(), "the first line scrolled out");
        });
    }

    @FxTest
    public void noHandlesWithoutFocus() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var other = FxTestToolkit.runAndWait(() -> new TextField("other"));
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
            showInRoot(platform, other, field, area);
            FxTestToolkit.runAndWait(() -> {
                other.requestFocus();
                field.selectRange(4, 8);
                area.selectRange(3, 18);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                // the root only has one set of handles, so visible handles have to be on the focused field
                var onOther = Nodes.getSceneBounds(other);
                for (TextInputControl control : new TextInputControl[]{field, area}) {
                    String name = platform + " " + control.getClass().getSimpleName();
                    for (String end : new String[]{"start", "end"}) {
                        var handle = handle(control, end);
                        assertFalse(handle.isVisible() && !onOther.contains(handle.localToScene(0, 0)), name + " " + end);
                    }
                }
            });
        }
    }

    @FxTest
    public void labelFloatsOnFocusAndText() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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
            assertEquals(outlineTop(field), label.getBoundsInParent().getCenterY(), 0.5, "on the outline");
            assertEquals(field.snappedLeftInset() - label.snappedLeftInset(), label.getBoundsInParent().getMinX(), 0.5,
                    "from the left edge");
            field.setText("");
            assertEquals(1, label.getScaleX());
        });
    }

    // With the Compose schemes the label moves with FastSpatial and has arrived after 0.2 s. The Views scheme uses the
    // emphasized curve of Views over 400 ms, so the label is still moving after 0.2 s.
    @FxTest
    public void labelFloatsOnTheSchemesMotion() throws Exception {
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField();
                field.setPromptText("Name");
                layOut(MobileOs.ANDROID, field);
                field.getScene().getPreferences().setReducedMotion(false);
                MotionScenes.setAndroidMotion(field.getScene(), scheme);
                field.getScene().getRoot().applyCss();
                var label = (Label) field.lookup(".floating-label");
                var move = ((MaterialTextFieldSkin) field.getSkin()).move;
                field.setText("Ada");
                assertEquals(1, label.getScaleX(), scheme.name() + " starts in the field");
                if (scheme == MobileTheme.AndroidMotion.VIEWS) {
                    assertEquals(400, move.getCycleDuration().toMillis(), scheme.name());
                } else {
                    assertTrue(move.getCycleDuration().toMillis() < 450, scheme.name());
                }
                SpringTransitions.interpolate(move, 0.2 / move.getCycleDuration().toSeconds());
                double way = (1 - label.getScaleX()) / 0.25;
                if (scheme == MobileTheme.AndroidMotion.VIEWS) {
                    assertTrue(way < 0.96, scheme + " " + way);
                } else {
                    assertEquals(1, way, 0.04, scheme.name());
                }
                move.stop();
            });
        }
    }

    // OutlinedTextField in Compose fades the colors of the label and the outline with FastEffects and widens the
    // outline with FastSpatial. The Views scheme fades both in 150 ms. JavaFX transitions only run on nodes that are
    // showing.
    @FxTest
    public void labelAndOutlineFadeOnFocus() throws Exception {
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            var field = showFloating(scheme, MobileTheme.Animations.FULL);
            var events = new ArrayList<TransitionEvent>();
            var fills = new ArrayList<Paint>();
            Paint unfocused = FxTestToolkit.runAndWait(() -> {
                var label = (Label) field.lookup(".floating-label");
                field.getScene().getRoot().addEventHandler(TransitionEvent.ANY, events::add);
                label.textFillProperty().addListener((obs, old, fill) -> fills.add(fill));
                field.requestFocus();
                return label.getTextFill();
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> ends(events, "-fx-text-fill")
                    && ends(events, "-fx-background-color") && ends(events, "-fx-background-insets")));
            FxTestToolkit.runAndWait(() -> {
                var label = (Label) field.lookup(".floating-label");
                assertEquals(accent(field), label.getTextFill(), scheme + " in the primary");
                assertTrue(fills.stream().anyMatch(fill -> !fill.equals(unfocused) && !fill.equals(label.getTextFill())),
                        scheme + " through a color between " + fills);
                assertEquals(outlineTop(field) + 2, field.getBackground().getFills().get(1).getInsets().getTop(), scheme + " the 2 dp outline");
            });
        }
    }

    @FxTest
    public void labelAndOutlineAtOnceWithoutAnimations() throws Exception {
        var field = showFloating(MobileTheme.AndroidMotion.STANDARD, MobileTheme.Animations.OFF);
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            field.applyCss();
            var label = (Label) field.lookup(".floating-label");
            assertEquals(accent(field), label.getTextFill());
            assertEquals(outlineTop(field) + 2, field.getBackground().getFills().get(1).getInsets().getTop());
        });
    }

    // OutlinedTextField in Compose is taller than 56 dp if it has a label. The upper half of the label is above the
    // outline (topPaddingForLabelCutout) and counts as part of the field, so the label never sticks out.
    @FxTest
    public void androidLabelOverhangInsideTheField() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var labeled = new TextField("Ada");
            labeled.setPromptText("Name");
            var password = new PasswordField();
            password.setPromptText("Password");
            var bare = new TextField("Ada");
            layOut(MobileOs.ANDROID, labeled, password, bare);
            var label = (Label) labeled.lookup(".floating-label");
            assertEquals(64, labeled.getHeight());
            assertEquals(64, password.getHeight());
            assertEquals(8, outlineTop(labeled), "the outline under the overhang");
            assertEquals(8, label.getBoundsInParent().getCenterY(), 0.5, "the floated label on the outline");
            assertTrue(label.getBoundsInParent().getMinY() >= -0.5, "inside the field: " + label.getBoundsInParent());
            assertEquals(56, bare.getHeight(), "no label, no overhang");
            assertEquals(0, outlineTop(bare));
            labeled.setPromptText(null);
            labeled.getParent().applyCss();
            labeled.getParent().layout();
            assertEquals(56, labeled.getHeight(), "its prompt gone");
        });
    }

    // The filled TextField in Compose is as tall as an outlined field without a label. The label rests in the middle of
    // the container and floats to 16 dp below the top, without a background and above the text. The indicator line is
    // wider while the field is focused. iOS ignores the style class.
    @FxTest
    public void androidFilledFieldHasItsLabelInside() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var filled = new TextField("Ada");
            filled.setPromptText("Name");
            var empty = new TextField();
            empty.setPromptText("Name");
            var password = new PasswordField();
            password.setPromptText("Password");
            for (TextField field : new TextField[]{filled, empty, password}) {
                field.getStyleClass().add("filled");
            }
            layOut(MobileOs.ANDROID, filled, empty, password);
            var label = (Label) filled.lookup(".floating-label");
            assertEquals(56, filled.getHeight());
            assertEquals(56, password.getHeight());
            assertEquals(16, label.getBoundsInParent().getCenterY(), 0.5, "the floated label inside the container");
            assertNull(label.getBackground(), "no cutout to cover");
            var resting = (Label) empty.lookup(".floating-label");
            assertEquals(28, resting.getBoundsInParent().getCenterY(), 0.5, "at rest in the middle");
            assertTrue(filled.getPadding().getTop() > filled.getPadding().getBottom(), "the text under the label");

            var ios = new TextField("Ada");
            ios.setPromptText("Name");
            ios.getStyleClass().add("filled");
            var plain = new TextField("Ada");
            layOut(MobileOs.IOS, ios, plain);
            assertEquals(plain.getHeight(), ios.getHeight(), "UITextField has one form");
            assertEquals(plain.getBackground(), ios.getBackground());
        });
        var field = showFloating(MobileTheme.AndroidMotion.STANDARD, MobileTheme.Animations.OFF);
        FxTestToolkit.runAndWait(() -> {
            field.getStyleClass().add("filled");
            field.applyCss();
            assertEquals(1, field.getBackground().getFills().get(1).getInsets().getBottom(), "the indicator line");
            field.requestFocus();
            field.applyCss();
            assertEquals(2, field.getBackground().getFills().get(1).getInsets().getBottom(), "wider while focused");
        });
    }

    // in Material, the pickers also have an outlined field around the text and the buttons
    @FxTest
    public void androidFieldsAreAsTallAsTheTextField() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var controls = new Control[]{new TextField(), new PasswordField(), new ComboBox<String>(), new ChoiceBox<String>(),
                    new DatePicker(), new Spinner<Integer>(0, 10, 3)};
            layOut(MobileOs.ANDROID, controls);
            for (Control control : controls) {
                assertEquals(56, control.getHeight(), control.getClass().getSimpleName());
            }
        });
    }

    // the field in a FormField is the plain outlined field with the same padding
    @FxTest
    public void androidFormFieldIsThePlainField() throws Exception {
        var plain = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
        var form = FxTestToolkit.runAndWait(() -> new FormField("Name", "Ada"));
        show(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> {
            plain.setPromptText("Name");
            return new VBox(plain, form);
        }));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(plain.getPadding(), form.getEditor().getPadding());
            assertEquals(plain.getHeight(), form.getEditor().getHeight());
        });
    }

    @FxTest
    public void iosKeepsThePrompt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField();
            field.setPromptText("Name");
            layOut(MobileOs.IOS, field);
            assertInstanceOf(CaretTextFieldSkin.class, field.getSkin());
            assertFalse(field.getSkin() instanceof MaterialTextFieldSkin);
            assertNull(field.lookup(".floating-label"));
        });
    }

    // The rounded rect of UITextField on iOS 27 is 34 pt high inside the 44 pt touch target. It has a radius of 5 pt,
    // an outline of one pixel at 3x, and a text inset of 7 pt.
    @FxTest
    public void iosRectInsideTheTarget() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var password = FxTestToolkit.runAndWait(PasswordField::new);
        var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
        var combo = FxTestToolkit.runAndWait(() -> new ComboBox<String>());
        var spinner = FxTestToolkit.runAndWait(() -> new Spinner<Integer>(0, 10, 3));
        var plainForm = FxTestToolkit.runAndWait(() -> new FormField("Name", "Ada"));
        var form = FxTestToolkit.runAndWait(() -> new FormField("Address", "10.0.0."));
        showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
            combo.setEditable(true);
            spinner.setEditable(true);
            form.setProblem("Not an IP address");
            return new VBox(field, password, area, combo, spinner, plainForm, form);
        }));
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            field.positionCaret(4);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            Bounds caret = field.sceneToLocal(caret(field).localToScene(caret(field).getLayoutBounds()));
            assertTrue(caret.getMinY() >= 5 && caret.getMaxY() <= 39, "the caret inside the rect at " + caret);
            assertEquals(22, caret.getCenterY(), 0.5, "the caret in the middle");
            field.selectRange(4, 8);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            // for each control the node with the rect, the node with the touch target, and the node with the text
            var rects = new Region[]{field, password, combo, spinner.getEditor(), plainForm.getEditor(), form.getEditor()};
            var targets = new Region[]{field, password, combo, spinner, plainForm.getEditor(), form.getEditor()};
            var texts = new TextInputControl[]{field, password, combo.getEditor(), spinner.getEditor(), plainForm.getEditor(), form.getEditor()};
            for (int i = 0; i < rects.length; i++) {
                String name = targets[i].getClass().getSimpleName() + " " + i;
                assertEquals(44, targets[i].getHeight(), name + " target");
                var outline = rects[i].getBackground().getFills().get(0);
                var fill = rects[i].getBackground().getFills().get(1);
                Bounds node = targets[i].sceneToLocal(rects[i].localToScene(rects[i].getLayoutBounds()));
                assertEquals(5, node.getMinY() + outline.getInsets().getTop(), name + " top");
                assertEquals(34, node.getHeight() - outline.getInsets().getTop() - outline.getInsets().getBottom(), name + " height");
                assertEquals(5, outline.getRadii().getTopLeftHorizontalRadius(), name + " radius");
                // The outline is a third of a pixel wide. A field with a problem has a wider outline.
                double width = targets[i] == form.getEditor() ? 0.5 : 1 / 3.0;
                assertEquals(width, fill.getInsets().getTop() - outline.getInsets().getTop(), 1e-6, name + " outline");
                assertEquals(width, fill.getInsets().getLeft() - outline.getInsets().getLeft(), 1e-6, name + " outline");
                var text = texts[i].lookup(".text");
                Bounds line = Nodes.getSceneBounds(text);
                assertEquals(22, targets[i].sceneToLocal(line).getCenterY(), 0.5, name + " text in the middle");
                assertEquals(7, rects[i].sceneToLocal(line).getMinX() - outline.getInsets().getLeft(), 0.5, name + " text inset");
            }
            assertEquals(0, area.getBackground().getFills().get(0).getInsets().getTop(), "a TextArea is its own box");
            // the selection and its handles are on the text
            Node highlight = field.lookup(".selection-highlight");
            Bounds selection = field.sceneToLocal(Nodes.getSceneBounds(highlight));
            assertTrue(selection.getMinY() >= 5 && selection.getMaxY() <= 39, "the selection inside the rect at " + selection);
            assertEquals(22, selection.getCenterY(), 0.5, "the selection in the middle");
            assertEquals(selection.getMinY(), handle(field, "start").getLayoutY(), 1, "the handles on the line");
            assertEquals(selection.getMinY(), handle(field, "end").getLayoutY(), 1, "the handles on the line");
        });
    }

    // The compact date of UIDatePicker is a capsule of 34.33 pt inside the touch target. It has 12 pt of space on both
    // sides of the text and no arrow.
    @FxTest
    public void iosDatePickerIsACompactDate() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var date = new DatePicker(LocalDate.of(2026, 10, 11));
            var fixed = new DatePicker(LocalDate.of(2026, 10, 11));
            fixed.setEditable(false);
            layOut(MobileOs.IOS, date, fixed);
            for (DatePicker picker : new DatePicker[]{date, fixed}) {
                assertFalse(picker.isEditable());
                assertEquals(44, picker.getHeight(), "the target");
                var fill = picker.getBackground().getFills().get(0);
                assertEquals(4.835, fill.getInsets().getTop(), 0.01, "a capsule of 34.33");
                assertEquals(4.835, fill.getInsets().getBottom(), 0.01, "a capsule of 34.33");
                var editor = picker.getEditor().getBackground();
                assertTrue(editor == null || editor.getFills().stream().allMatch(f -> Color.TRANSPARENT.equals(f.getFill())),
                        "without a second field around its text");
                var text = picker.getEditor().lookup(".text");
                Bounds line = picker.sceneToLocal(Nodes.getSceneBounds(text));
                assertEquals(12, line.getMinX(), 0.5, "text inset");
                assertEquals(12, picker.getWidth() - line.getMaxX(), 1, "as wide as its text");
                assertEquals(picker.getHeight() / 2, line.getCenterY(), 0.5, "text in the middle");
                assertEquals(0, ((Region) picker.lookup(".arrow-button")).getWidth(), "no arrow");
            }
        });
    }

    @FxTest
    public void passwordMaskedWithThePhonesDot() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    // the handle on the root, which is placed by the focused control
    private static Region handle(TextInputControl control, String end) {
        return (Region) control.getScene().getRoot().lookup(".text-handle." + end);
    }

    private static Region part(Node handle, String styleClass) {
        return (Region) handle.lookup("." + styleClass);
    }

    // shows a window, because a control can only have the focus in a showing window
    private static void show(MobileOs platform, TextInputControl... controls) throws Exception {
        show(platform, FxTestToolkit.runAndWait(() -> new VBox(controls)));
    }

    // under a root, which has the text handles
    private static void showInRoot(MobileOs platform, Node... nodes) throws Exception {
        show(platform, FxTestToolkit.runAndWait(() -> new MobileRoot(new VBox(nodes))));
    }

    private static void show(MobileOs platform, Parent root) throws Exception {
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 300, 400);
        FxTestToolkit.waitForEvents();
    }

    private static void layOut(MobileOs platform, Control... controls) {
        var root = new VBox(controls);
        var scene = new Scene(root, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        // the label jumps with reduced motion
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static TextField showFloating(MobileTheme.AndroidMotion scheme, MobileTheme.Animations level) throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField());
        var scene = FxTestToolkit.showScene(() -> {
            field.setPromptText("Name");
            var created = new Scene(new VBox(field), 300, 400);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setColorScheme(ColorScheme.LIGHT);
            // The scene focuses the first field when it shows, but this field must not have the focus until the test
            // requests it.
            created.getRoot().requestFocus();
            return created;
        }, 300, 400);
        // set after the scene is shown, because a MobileTheme installed by another test sets both when it shows
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, level);
            MotionScenes.setAndroidMotion(scene, scheme);
        });
        FxTestToolkit.waitForEvents();
        return field;
    }

    private static boolean ends(List<TransitionEvent> events, String property) {
        return events.stream().anyMatch(event -> event.getEventType() == TransitionEvent.END && event.getPropertyName().equals(property));
    }

    // the top of the outline, which is below the overhang of the label
    private static double outlineTop(Region field) {
        return field.getBackground().getFills().get(0).getInsets().getTop();
    }

    // the value of -color-primary in the parent of the control
    private static Color accent(Control control) {
        var probe = new Region();
        probe.setStyle("-fx-background-color: -color-primary;");
        var parent = (VBox) control.getParent();
        parent.getChildren().add(probe);
        probe.applyCss();
        parent.getChildren().remove(probe);
        return (Color) probe.getBackground().getFills().get(0).getFill();
    }

}
