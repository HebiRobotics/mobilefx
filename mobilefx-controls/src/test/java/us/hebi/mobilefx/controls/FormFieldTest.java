package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleStringProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The slots of a FormField are inside the outline, which is drawn by the box around them. As in Compose, a 24 dp icon
 * sits in a 48 dp target with the text 4 dp after it, and a prefix or suffix is 2 dp from the text. The views of a
 * UITextField sit inside its rect.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class FormFieldTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void withoutSlotsTheFieldDrawsTheOutline() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var form = new FormField("Name", "Ada");
                layOut(platform, form);
                assertFalse(box(form).getPseudoClassStates().contains(SLOTS), platform.name());
                assertNull(box(form).getBackground(), platform + " no box");
                assertFalse(transparent(form.getEditor()), platform + " the field's own outline");
            }
        });
    }

    @FxTest
    public void slotsInsideTheOutline() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = new FormField("Weight", "3.5");
                var clear = new IconButton(Icons.CLOSE, () -> {
                });
                form.setLeadingIcon(Icons.SEARCH);
                form.setPrefix("~");
                form.setSuffix("kg");
                form.setTrailing(clear);
                layOut(platform, form);
                var box = box(form);
                assertTrue(box.getPseudoClassStates().contains(SLOTS), name);
                assertTrue(transparent(form.getEditor()), name + " the field without its outline");
                assertEquals(2, box.getBackground().getFills().size(), name + " the outline on the box");
                assertEquals(box.getHeight() - box.snappedTopInset(), form.getEditor().getHeight(), name + " the field as tall as the box's outline");
                // leading, prefix, field, suffix, trailing from the start
                var order = new Node[]{box.lookup(".leading"), box.lookup(".prefix"), form.getEditor(), box.lookup(".suffix"), clear};
                for (int i = 1; i < order.length; i++) {
                    assertTrue(minX(box, order[i - 1]) < minX(box, order[i]), name + " " + i);
                }
                double target = platform.isIos() ? 44 : 48;
                assertEquals(0, minX(box, order[0]), name + " the icon's target at the start");
                assertEquals(target, ((Region) order[0]).getWidth(), name + " the icon's target");
                assertEquals(target / 2, centerX(box, order[0].lookup(".icon")), 0.5, name + " the icon in its middle");
                assertEquals(box.getWidth(), maxX(box, clear), name + " the trailing node at the end");
            }
        });
    }

    // in Compose the text starts 16 dp from the outline, 4 dp after the target of an icon, and 2 dp after a prefix
    @FxTest
    public void androidTextFromTheSlots() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new FormField("Name", "Ada");
            var leading = new FormField("Name", "Ada");
            leading.setLeadingIcon(Icons.SEARCH);
            var prefix = new FormField("Name", "Ada");
            prefix.setPrefix("$");
            var trailing = new FormField("Name", "Ada");
            trailing.setTrailing(new IconButton(Icons.CLOSE, () -> {
            }));
            var suffix = new FormField("Name", "Ada");
            suffix.setSuffix("kg");
            layOut(MobileOs.ANDROID, plain, leading, prefix, trailing, suffix);
            assertEquals(16, plain.getEditor().getPadding().getLeft());
            assertEquals(4, leading.getEditor().getPadding().getLeft());
            assertEquals(16, leading.getEditor().getPadding().getRight());
            assertEquals(2, prefix.getEditor().getPadding().getLeft());
            assertEquals(16, minX(box(prefix), box(prefix).lookup(".prefix").lookup(".text")), 0.5, "the prefix 16 dp in");
            assertEquals(4, trailing.getEditor().getPadding().getRight());
            assertEquals(2, suffix.getEditor().getPadding().getRight());
            assertEquals(plain.getEditor().getPadding().getTop() - plain.getEditor().getBackground().getFills().get(0).getInsets().getTop(),
                    leading.getEditor().getPadding().getTop(), "the text as far below the outline");
        });
    }

    // UIKit has no prefix or suffix, iOS takes Compose's 2 dp to the text
    @FxTest
    public void iosTextFromPrefixAndSuffix() {
        FxTestToolkit.runAndWait(() -> {
            var prefix = new FormField("Name", "Ada");
            prefix.setPrefix("$");
            var suffix = new FormField("Name", "Ada");
            suffix.setSuffix("kg");
            layOut(MobileOs.IOS, prefix, suffix);
            assertEquals(2, prefix.getEditor().getPadding().getLeft());
            assertEquals(2, suffix.getEditor().getPadding().getRight());
        });
    }

    @FxTest
    public void slotsRemoved() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setLeadingIcon(Icons.SEARCH);
            form.setPrefix("$");
            layOut(MobileOs.ANDROID, form);
            form.setLeadingIcon(null);
            form.setPrefix(null);
            form.applyCss();
            form.layout();
            assertFalse(box(form).getPseudoClassStates().contains(SLOTS));
            assertFalse(box(form).lookup(".leading").isVisible());
            assertFalse(box(form).lookup(".prefix").isManaged());
            assertFalse(transparent(form.getEditor()));
        });
    }

    @FxTest
    public void slotsFollowBoundProperties() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Weight", "3.5");
            var unit = new SimpleStringProperty("kg");
            var problem = new SimpleStringProperty();
            form.suffixProperty().bind(unit);
            form.problemProperty().bind(problem);
            form.maxLengthProperty().set(5);
            layOut(MobileOs.ANDROID, form);
            assertTrue(box(form).lookup(".suffix").isVisible());
            assertEquals("3/5", ((Label) form.lookup(".counter")).getText());
            unit.set("");
            problem.set("Too heavy");
            assertFalse(box(form).lookup(".suffix").isManaged());
            assertTrue(form.lookup(".problem").isVisible());
            assertTrue(form.getEditor().getPseudoClassStates().contains(PseudoClass.getPseudoClass("invalid")));
            problem.set(null);
            assertFalse(form.lookup(".problem").isVisible());
            assertNull(form.getProblem());
        });
    }

    // the box draws the outline in the primary while the field has the focus
    @FxTest
    public void androidOutlineFocusedWithTheField() throws Exception {
        var form = FxTestToolkit.runAndWait(() -> {
            var created = new FormField("Name", "Ada");
            created.setLeadingIcon(Icons.SEARCH);
            return created;
        });
        FxTestToolkit.showScene(() -> scene(MobileOs.ANDROID, new VBox(form)), 300, 400);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(8 + 1, box(form).getBackground().getFills().get(1).getInsets().getTop());
            form.getEditor().requestFocus();
            form.applyCss();
            assertEquals(8 + 2, box(form).getBackground().getFills().get(1).getInsets().getTop());
        });
    }

    @FxTest
    public void slotsMirroredRightToLeft() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setLeadingIcon(Icons.SEARCH);
            var root = new VBox(form);
            root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            var scene = scene(MobileOs.ANDROID, root);
            root.applyCss();
            root.layout();
            Bounds icon = box(form).lookup(".leading").localToScene(box(form).lookup(".leading").getLayoutBounds());
            Bounds field = Nodes.getSceneBounds(form.getEditor());
            assertTrue(icon.getMinX() >= field.getMaxX(), "the icon at the trailing end on the screen: " + icon + " " + field);
            assertEquals(scene.getWidth(), icon.getMaxX(), 0.5);
        });
    }

    @FxTest
    public void counterOfTheMaxLength() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setMaxLength(10);
            layOut(MobileOs.ANDROID, form);
            var counter = (Label) form.lookup(".counter");
            assertTrue(counter.isVisible());
            assertEquals("3/10", counter.getText());
            for (int i = 0; i < 10; i++) {
                form.getEditor().appendText("x");
            }
            assertEquals(10, form.getEditor().getLength(), "capped while typing");
            assertEquals("10/10", counter.getText());
            form.setMaxLength(0);
            assertFalse(counter.isVisible());
            form.getEditor().appendText("y");
            assertEquals(11, form.getEditor().getLength(), "no cap");
        });
    }

    // Compose shows the supporting text and the counter on one line, 16 dp from the ends of the outline. An error text
    // replaces the supporting text.
    @FxTest
    public void supportingTextGivesWayToTheProblem() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.");
            form.setSupportingText("The robot's address");
            form.setMaxLength(15);
            layOut(MobileOs.ANDROID, form);
            var supporting = form.lookup(".supporting");
            var problem = form.lookup(".problem");
            var counter = form.lookup(".counter");
            assertTrue(supporting.isVisible());
            assertFalse(problem.isVisible());
            Bounds field = form.sceneToLocal(Nodes.getSceneBounds(form.getEditor()));
            Bounds line = form.sceneToLocal(Nodes.getSceneBounds(supporting));
            assertEquals(16, line.getMinX() - field.getMinX(), 0.5, "16 dp from the start");
            assertEquals(field.getMaxX() - 16, form.sceneToLocal(Nodes.getSceneBounds(counter)).getMaxX(), 0.5,
                    "the counter 16 dp from the end");
            form.setProblem("Not an IP address");
            assertFalse(supporting.isVisible());
            assertTrue(problem.isVisible());
            assertTrue(counter.isVisible());
            form.setProblem(null);
            assertTrue(supporting.isVisible());
            assertFalse(problem.isVisible());
        });
    }

    @FxTest
    public void emptyProblemIsNone() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.1");
            form.setSupportingText("The robot's address");
            layOut(MobileOs.ANDROID, form);
            form.setProblem("");
            assertFalse(form.getEditor().getPseudoClassStates().contains(INVALID), "no red outline");
            assertFalse(box(form).getPseudoClassStates().contains(INVALID));
            assertTrue(form.lookup(".supporting").isVisible());
        });
    }

    @FxTest
    public void problemIsTheAccessibleHelp() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.");
            form.setProblem("Not an IP address");
            assertEquals("Not an IP address", form.getEditor().queryAccessibleAttribute(AccessibleAttribute.HELP));
            form.setProblem(null);
            assertEquals("", form.getEditor().queryAccessibleAttribute(AccessibleAttribute.HELP));
        });
    }

    @FxTest
    public void appHelpComesBackAfterTheProblem() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.");
            form.getEditor().setAccessibleHelp("The robot's address");
            form.setProblem("Not an IP address");
            assertEquals("Not an IP address", form.getEditor().getAccessibleHelp());
            form.setProblem(null);
            assertEquals("The robot's address", form.getEditor().getAccessibleHelp());
            form.setProblem("Not an IP address");
            form.getEditor().setAccessibleHelp("The robot's IPv4 address");
            form.setProblem("");
            assertEquals("The robot's IPv4 address", form.getEditor().getAccessibleHelp());
        });
    }

    // The label of an OutlinedTextField in Compose overhangs the outline by half, and this half is inside the bounds of
    // the field (topPaddingForLabelCutout). The label of the next field therefore has the same distance to a supporting
    // line as to a plain outline.
    @FxTest
    public void androidLabelOnTheOutlineInsideTheField() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new FormField("Name", "Ada");
            var afterPlain = new FormField("Price", "12.50");
            var described = new FormField("Description", "Arm");
            described.setSupportingText("Shown in the robot list");
            described.setMaxLength(20);
            var afterDescribed = new FormField("Password", "secret");
            layOut(MobileOs.ANDROID, plain, afterPlain, described, afterDescribed);
            for (FormField form : new FormField[]{plain, afterPlain, described, afterDescribed}) {
                assertEquals(0, form.getPadding().getTop(), form.getLabel() + " nothing above the field");
                assertEquals(8, form.getEditor().getBackground().getFills().get(0).getInsets().getTop(), form.getLabel() + " the outline");
                assertTrue(Nodes.getSceneBounds(label(form)).getMinY() >= Nodes.getSceneBounds(form.getEditor()).getMinY() - 0.5,
                        form.getLabel() + " label at " + Nodes.getSceneBounds(label(form)) + " in " + Nodes.getSceneBounds(form.getEditor()));
            }
            assertEquals(4, Nodes.getSceneBounds(described.lookup(".footer")).getMinY() - Nodes.getSceneBounds(described.getEditor()).getMaxY(), 0.5,
                    "Compose's SupportingTopPadding");
            double afterOutline = Nodes.getSceneBounds(label(afterPlain)).getMinY() - Nodes.getSceneBounds(plain.getEditor()).getMaxY();
            double afterLine = Nodes.getSceneBounds(label(afterDescribed)).getMinY() - Nodes.getSceneBounds(described.lookup(".footer")).getMaxY();
            assertTrue(afterLine > 0, "clear of the supporting line by " + afterLine);
            assertEquals(afterOutline, afterLine, 0.5, "as far as from a plain outline");
        });
    }

    // the overhang belongs to the box that draws the outline, not to the field inside
    @FxTest
    public void androidLabelOverhangInsideTheBox() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setLeadingIcon(Icons.SEARCH);
            var nameless = new FormField();
            nameless.setLeadingIcon(Icons.SEARCH);
            layOut(MobileOs.ANDROID, form, nameless);
            var box = box(form);
            assertEquals(64, box.getHeight());
            assertEquals(56, form.getEditor().getHeight());
            assertEquals(8, box.getBackground().getFills().get(0).getInsets().getTop(), "the outline under the overhang");
            assertEquals(Nodes.getSceneBounds(box).getMinY() + 8, Nodes.getSceneBounds(label(form)).getCenterY(), 0.5, "the floated label on the box's outline");
            assertEquals(56, box(nameless).getHeight(), "no name, no overhang");
        });
    }

    // as in Compose, one row is as tall as a single-line field and the text starts 16 dp below the outline
    @FxTest
    public void androidMultilineOneRowAsTallAsAField() {
        FxTestToolkit.runAndWait(() -> {
            var form = FormField.multiline();
            form.setLabel("Notes");
            form.setText("Ada");
            var slots = FormField.multiline();
            slots.setLabel("Steps");
            slots.setLeadingIcon(Icons.SEARCH);
            slots.setText("Ada");
            layOut(MobileOs.ANDROID, form, slots);
            assertEquals(64, form.getEditor().getHeight(), "56 under the overhang");
            assertEquals(64, box(slots).getHeight(), "with slots");
            var content = (Region) form.getEditor().lookup(".content");
            assertEquals(Nodes.getSceneBounds(form.getEditor()).getMinY() + 8 + 16, Nodes.getSceneBounds(content).getMinY() + content.snappedTopInset(), 0.5,
                    "the text below the outline");
        });
    }

    // without slots, the area has the rounded rect and the text inset of a UITextField
    @FxTest
    public void iosMultilineInTheFieldsBox() {
        FxTestToolkit.runAndWait(() -> {
            var form = FormField.multiline();
            form.setText("Ada");
            layOut(MobileOs.IOS, form);
            var fills = form.getEditor().getBackground().getFills();
            assertEquals(1 / 3.0, fills.get(1).getInsets().getTop(), 1e-6, "the field's hairline");
            assertEquals(5, fills.get(0).getRadii().getTopLeftHorizontalRadius(), "the field's radius");
            var content = (Region) form.getEditor().lookup(".content");
            assertEquals(Nodes.getSceneBounds(form.getEditor()).getMinX() + 7, Nodes.getSceneBounds(content).getMinX() + content.snappedLeftInset(), 0.5,
                    "the text as far in as a field's");
        });
    }

    // Compose's OutlinedTextFieldMeasurePolicy places the floated label at the start padding, past a leading icon
    @FxTest
    public void androidLabelFloatsToTheOutlinesStart() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new FormField("Name", "Ada");
            var leading = new FormField("Name", "Ada");
            leading.setLeadingIcon(Icons.SEARCH);
            var prefix = new FormField("Price", "12.50");
            prefix.setPrefix("$");
            var both = new FormField("Price", "12.50");
            both.setLeadingIcon(Icons.SEARCH);
            both.setPrefix("$");
            var empty = new FormField("Name", "");
            empty.setLeadingIcon(Icons.SEARCH);
            layOut(MobileOs.ANDROID, plain, leading, prefix, both, empty);
            double inset = ((Region) label(plain)).snappedLeftInset();
            double floated = minX(plain.getEditor(), label(plain));
            assertEquals(16 - inset, floated, 0.5, "the plain field's");
            for (FormField form : new FormField[]{leading, prefix, both}) {
                assertEquals(floated, minX(box(form), label(form)), 0.5, form.getLabel() + " as far in as the plain field's");
            }
            assertEquals(minX(box(empty), empty.getEditor()) + empty.getEditor().snappedLeftInset() - inset,
                    minX(box(empty), label(empty)), 0.5, "in the field at the text");
        });
    }

    @FxTest
    public void noLineUnderAPlainField() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            layOut(MobileOs.IOS, form);
            assertFalse(form.lookup(".footer").isManaged());
            assertEquals(form.getEditor().getHeight() + form.lookup(".name").getLayoutBounds().getHeight() + form.getSpacing(),
                    form.getHeight(), 0.5);
        });
    }

    // like the visibility toggle of a password field in Compose, with the content descriptions of Material
    @FxTest
    public void eyeButtonRevealsThePassword() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.secure();
                form.setLabel("Password");
                form.setText("abc");
                layOut(platform, form);
                assertInstanceOf(PasswordField.class, form.getEditor());
                var text = (Text) form.getEditor().lookup(".text");
                var eye = (IconButton) form.lookup(".trailing > .icon-button");
                assertEquals("\u2022\u2022\u2022", text.getText(), name + " masked");
                assertEquals("Show password", eye.queryAccessibleAttribute(AccessibleAttribute.TEXT), name);
                eye.fireEvent(new ActionEvent(eye, eye));
                assertEquals("abc", text.getText(), name + " shown");
                assertEquals("Hide password", eye.queryAccessibleAttribute(AccessibleAttribute.TEXT), name);
                form.getEditor().appendText("d");
                assertEquals("abcd", text.getText(), name + " shown while typing");
                eye.fireEvent(new ActionEvent(eye, eye));
                assertEquals("\u2022\u2022\u2022\u2022", text.getText(), name + " masked again");
            }
        });
    }

    // Compose shows the placeholder of a TextField under the floated label, UITextField shows it under the name
    @FxTest
    public void placeholderUnderTheName() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            String name = platform.name();
            var form = FxTestToolkit.runAndWait(() -> {
                var created = new FormField("Address", "");
                created.setPromptText("10.0.0.2");
                return created;
            });
            FxTestToolkit.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals("10.0.0.2", form.getEditor().getPromptText(), name);
                if (platform.isIos()) {
                    assertTrue(form.lookup(".name").isVisible(), name);
                    assertTrue(prompts(form, "10.0.0.2"), name + " in the field");
                } else {
                    assertEquals("Address", ((Label) label(form)).getText(), name + " the name floats");
                    assertFalse(prompts(form, "10.0.0.2"), name + " none under the resting label");
                    form.getEditor().requestFocus();
                    form.applyCss();
                    assertTrue(prompts(form, "10.0.0.2"), name + " under the floated label");
                    form.getEditor().setText("10.0.0.3");
                    form.applyCss();
                    assertFalse(prompts(form, "10.0.0.2"), name + " none over the text");
                    form.getEditor().setText("");
                }
                form.setPromptText(null);
                form.applyCss();
                assertEquals("Address", form.getEditor().getPromptText(), name + " the name without one");
                assertFalse(prompts(form, "10.0.0.2"), name);
                if (platform.isAndroid()) {
                    assertEquals("Address", ((Label) label(form)).getText(), name);
                }
            });
        }
    }

    @FxTest
    public void androidPlaceholderWithoutAName() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField();
            form.setPromptText("Search");
            layOut(MobileOs.ANDROID, form);
            assertFalse(label(form).isVisible(), "no label");
            assertTrue(prompts(form, "Search"), "the placeholder at rest");
        });
    }

    @FxTest
    public void textIsReturnedAsTyped() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new FormField("Name", "");
            plain.setText(" a ");
            assertEquals(" a ", plain.getText());
            var secure = FormField.secure();
            secure.setText(" a ");
            assertEquals(" a ", secure.getText());
            var multiline = FormField.multiline();
            multiline.setText("a\n");
            assertEquals("a\n", multiline.getText());
            assertEquals("", new FormField().getText());
        });
    }

    @FxTest
    public void returnRunsTheAction() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new FormField("Name", "Ada");
            var secure = FormField.secure();
            layOut(MobileOs.IOS, plain, secure);
            for (FormField form : new FormField[]{plain, secure}) {
                var sources = new ArrayList<Object>();
                form.setOnAction(event -> sources.add(event.getSource()));
                press(form, false);
                assertEquals(List.of(form), sources, form.getEditor().getClass().getSimpleName());
            }
        });
    }

    // the form fires the event instead of its field, like a ComboBox does for Enter in its editor
    @FxTest
    public void actionComesFromTheForm() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            layOut(MobileOs.IOS, form);
            var events = new ArrayList<ActionEvent>();
            form.setOnAction(events::add);
            var bubbled = new ArrayList<ActionEvent>();
            form.getParent().addEventHandler(ActionEvent.ACTION, bubbled::add);
            press(form, false);
            assertEquals(1, events.size());
            assertSame(form, events.get(0).getSource());
            assertSame(form, events.get(0).getTarget());
            assertEquals(1, bubbled.size(), "once to the parent");
            assertSame(form, bubbled.get(0).getTarget());
        });
    }

    @FxTest
    public void fieldsOwnActionStillRuns() {
        FxTestToolkit.runAndWait(() -> {
            var form = new FormField("Email", "");
            layOut(MobileOs.IOS, form);
            var runs = new ArrayList<String>();
            ((TextField) form.getEditor()).setOnAction(event -> runs.add("field"));
            press(form, false);
            assertEquals(List.of("field"), runs);
            runs.clear();
            form.setOnAction(event -> runs.add("form"));
            press(form, false);
            assertEquals(2, runs.size(), "both");
            assertTrue(runs.containsAll(List.of("field", "form")), "both");
        });
    }

    // Compose's TextField without singleLine and with ImeAction.Default: Return is a new line
    @FxTest
    public void multilineReturnIsANewLine() {
        FxTestToolkit.runAndWait(() -> {
            var form = multiline("Ada");
            layOut(MobileOs.IOS, form);
            var runs = new ArrayList<Object>();
            form.setOnAction(runs::add);
            form.getEditor().end();
            press(form, false);
            assertEquals("Ada\n", form.getText());
            press(form, true);
            assertEquals("Ada\n\n", form.getText(), "Shift+Return a new line");
            InputTraits.setReturnKey(form.getEditor(), InputTraits.ReturnKey.DEFAULT);
            press(form, false);
            assertEquals("Ada\n\n\n", form.getText(), "the default key");
            press(form, true);
            assertEquals("Ada\n\n\n\n", form.getText(), "Shift+Return with the default key");
            assertEquals(List.of(), runs);
        });
    }

    // Compose's TextField without singleLine and with ImeAction.Send, a chat composer
    @FxTest
    public void multilineReturnKeyRunsTheAction() {
        FxTestToolkit.runAndWait(() -> {
            var form = multiline("Ada");
            layOut(MobileOs.IOS, form);
            var sources = new ArrayList<Object>();
            form.setOnAction(event -> sources.add(event.getSource()));
            InputTraits.setReturnKey(form.getEditor(), InputTraits.ReturnKey.SEND);
            form.getEditor().end();
            press(form, false);
            assertEquals(List.of(form), sources, "once, from the form");
            assertEquals("Ada", form.getText(), "no new line");
            press(form, true);
            assertEquals("Ada\n", form.getText(), "Shift+Return a new line");
            assertEquals(1, sources.size(), "no action for Shift+Return");
        });
    }

    private static void press(FormField form, boolean shift) {
        Event.fireEvent(form.getEditor(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, shift, false, false, false));
        Event.fireEvent(form.getEditor(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, shift, false, false, false));
    }

    // like a TextField without singleLine in Compose. The label is the prompt text, which the Android skin floats.
    @FxTest
    public void multilineIsATextArea() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.multiline();
                form.setLabel("Notes");
                layOut(platform, form);
                var area = assertInstanceOf(TextArea.class, form.getEditor(), name);
                assertEquals(platform.isAndroid() ? MaterialTextAreaSkin.class : CaretTextAreaSkin.class, area.getSkin().getClass(), name);
                assertEquals("Notes", area.getPromptText(), name);
                form.setText("First line\nSecond line");
                assertEquals("First line\nSecond line", form.textProperty().get(), name);
                assertEquals("First line\nSecond line", form.getText(), name);
            }
        });
    }

    // An OutlinedTextField with several lines floats its label like a single-line one in Compose. A plain TextArea
    // keeps its look.
    @FxTest
    public void androidMultilineFloatingLabel() {
        FxTestToolkit.runAndWait(() -> {
            var form = FormField.multiline();
            form.setLabel("Notes");
            var ios = FormField.multiline();
            ios.setLabel("Notes");
            var plain = new TextArea();
            var root = new VBox(form, plain);
            scene(MobileOs.ANDROID, root);
            root.applyCss();
            layOut(MobileOs.IOS, ios);
            assertInstanceOf(MaterialTextAreaSkin.class, form.getEditor().getSkin());
            assertEquals("Notes", ((Label) label(form)).getText());
            assertTrue(form.getEditor().getPseudoClassStates().contains(LABELED));
            assertEquals(CaretTextAreaSkin.class, ios.getEditor().getSkin().getClass(), "iOS");
            assertEquals(CaretTextAreaSkin.class, plain.getSkin().getClass(), "a plain TextArea");
        });
    }

    // Compose places the label of a field without singleLine at the top padding of the text, not in the middle
    @FxTest
    public void androidMultilineLabelRestsOnTheFirstLine() {
        FxTestToolkit.runAndWait(() -> {
            var one = FormField.multiline();
            one.setLabel("Notes");
            var three = FormField.multiline();
            three.setLabel("Notes");
            ((TextArea) three.getEditor()).setPrefRowCount(3);
            layOut(MobileOs.ANDROID, one, three);
            for (FormField form : new FormField[]{one, three}) {
                var skin = (MaterialTextAreaSkin) form.getEditor().getSkin();
                var content = (Region) form.getEditor().lookup(".content");
                double lineTop = Nodes.getSceneBounds(content).getMinY() + content.snappedTopInset();
                double row = skin.computeRowHeight();
                String rows = ((TextArea) form.getEditor()).getPrefRowCount() + " rows";
                assertTrue(row > 10, rows + " row " + row);
                assertEquals(0, skin.move.getValue(), rows);
                assertEquals(lineTop + row / 2, Nodes.getSceneBounds(label(form)).getCenterY(), 0.5, rows + " in the first line from " + lineTop);
                form.setText("Ada");
                assertEquals(1, skin.move.getValue(), rows);
                assertEquals(Nodes.getSceneBounds(form.getEditor()).getMinY() + 8, Nodes.getSceneBounds(label(form)).getCenterY(), 0.5, rows + " on the outline");
                assertEquals(8, form.getEditor().getBackground().getFills().get(0).getInsets().getTop(), rows + " the outline under the overhang");
            }
            assertTrue(three.getEditor().getHeight() > one.getEditor().getHeight() + 20, "three rows shown");
        });
    }

    // Compose's placeholder under the floated label, the label at rest without it
    @FxTest
    public void androidMultilinePlaceholder() throws Exception {
        var form = FxTestToolkit.runAndWait(() -> {
            var created = FormField.multiline();
            created.setLabel("Notes");
            created.setPromptText("What changed");
            return created;
        });
        FxTestToolkit.showScene(() -> scene(MobileOs.ANDROID, new VBox(form)), 300, 400);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var area = form.getEditor();
            assertTrue(area.getPseudoClassStates().contains(PLACEHOLDER));
            assertEquals("Notes", ((Label) label(form)).getText());
            assertFalse(prompts(form, "What changed"), "none under the resting label");
            area.requestFocus();
            form.applyCss();
            assertEquals(1, ((MaterialTextAreaSkin) area.getSkin()).move.getValue(), "floated");
            assertEquals("Notes", ((Label) label(form)).getText(), "the floated label");
            assertTrue(prompts(form, "What changed"), "under the floated label");
        });
    }

    // an area without slots draws the outline itself, in the same error color as a single-line field
    @FxTest
    public void multilineCounterAndProblem() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.multiline();
                form.setLabel("Notes");
                form.setText("One\nTwo");
                form.setMaxLength(10);
                var single = new FormField("Name", "Ada");
                layOut(platform, form, single);
                var counter = (Label) form.lookup(".counter");
                assertEquals("7/10", counter.getText(), name);
                form.getEditor().appendText("\nThree");
                assertEquals(7, form.getEditor().getLength(), name + " capped");
                form.getEditor().appendText("\nab");
                assertEquals("10/10", counter.getText(), name);
                form.setProblem("Too long");
                single.setProblem("Too long");
                form.applyCss();
                single.applyCss();
                assertTrue(form.getEditor().getPseudoClassStates().contains(INVALID), name);
                assertTrue(form.lookup(".problem").isVisible(), name);
                assertEquals(single.getEditor().getBackground().getFills().get(0).getFill(),
                        form.getEditor().getBackground().getFills().get(0).getFill(), name + " the error outline");
            }
        });
    }

    // with a slot the box draws the one outline around the area too
    @FxTest
    public void multilineSlotsInsideTheOutline() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var form = FormField.multiline();
                form.setLeadingIcon(Icons.SEARCH);
                form.setProblem("Too long");
                layOut(platform, form);
                assertTrue(transparent(form.getEditor()), platform + " the area without its outline");
                assertEquals(2, box(form).getBackground().getFills().size(), platform + " the outline on the box");
            }
        });
    }

    // In Compose, calculateVerticalPosition puts the prefix and suffix of a field without singleLine at the top of the
    // text. The icons stay in the middle.
    @FxTest
    public void multilineAffixesOnTheFirstLine() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.multiline();
                form.setLeadingIcon(Icons.SEARCH);
                form.setPrefix("~");
                form.setSuffix("kg");
                form.setText("One\nTwo\nThree");
                ((TextArea) form.getEditor()).setPrefRowCount(3);
                layOut(platform, form);
                var box = box(form);
                Bounds text = Nodes.getSceneBounds(line(form.getEditor(), form.getEditor().getText()));
                double rowTop = text.getMinY();
                double rowBottom = rowTop + text.getHeight() / 3;
                for (Node affix : new Node[]{box.lookup(".prefix"), box.lookup(".suffix")}) {
                    double top = Nodes.getSceneBounds(affix).getMinY();
                    assertTrue(top >= rowTop - 0.5 && top < rowBottom,
                            name + " " + affix.getStyleClass() + " at " + top + " in the first row from " + rowTop + " to " + rowBottom);
                }
                Bounds outline = Nodes.getSceneBounds(box);
                double middle = (outline.getMinY() + box.snappedTopInset() + outline.getMaxY() - box.snappedBottomInset()) / 2;
                assertEquals(middle, Nodes.getSceneBounds(box.lookup(".leading .icon")).getCenterY(), 0.5, name + " the icon in the middle");
            }
        });
    }

    @FxTest
    public void multilineTextAsFarFromTheSlots() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var single = new FormField();
                single.setLeadingIcon(Icons.SEARCH);
                single.setText("Ada");
                var multi = FormField.multiline();
                multi.setLeadingIcon(Icons.SEARCH);
                multi.setText("Ada");
                layOut(platform, single, multi);
                assertEquals(textStart(single), textStart(multi), 0.5, name + " after the icon");
            }
        });
    }

    @FxTest
    public void multilineGrowsWithItsText() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var form = FxTestToolkit.runAndWait(() -> {
                var created = FormField.multiline();
                created.setLabel("Notes");
                InputTraits.setMaxRows((TextArea) created.getEditor(), 3);
                return created;
            });
            FxTestToolkit.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTestToolkit.waitForEvents();
            double one = form.getEditor().getHeight();
            FxTestToolkit.runAndWait(() -> form.setText("One\nTwo\nThree"));
            FxTestToolkit.waitForEvents();
            assertTrue(form.getEditor().getHeight() > one + 10, platform + " three rows at " + form.getEditor().getHeight());
        }
    }

    // Compose's maxLines is Int.MAX_VALUE by default
    @FxTest
    public void multilineGrowsWithoutALimit() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var form = FxTestToolkit.runAndWait(() -> {
                var created = FormField.multiline();
                created.setLabel("Notes");
                return created;
            });
            FxTestToolkit.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTestToolkit.runAndWait(() -> form.setText(lines(11)));
            FxTestToolkit.waitForEvents();
            double eleven = form.getEditor().getHeight();
            FxTestToolkit.runAndWait(() -> form.setText(lines(12)));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var area = (TextArea) form.getEditor();
                assertTrue(area.getHeight() > eleven + 5, platform + " a twelfth row at " + area.getHeight());
                var scrollPane = (ScrollPane) area.lookup(".scroll-pane");
                var content = (Region) area.lookup(".content");
                assertTrue(scrollPane.getViewportBounds().getHeight() >= content.getHeight() - 0.5,
                        platform + " all lines in the viewport " + scrollPane.getViewportBounds() + " for " + content.getHeight());
                assertEquals(0, area.getScrollTop(), platform + " not scrolled");
            });
        }
    }

    @FxTest
    public void multilineMaxRowsStopsGrowing() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var capped = FxTestToolkit.runAndWait(() -> {
                var created = FormField.multiline();
                created.setMaxRows(3);
                created.setText(lines(5));
                return created;
            });
            var three = FxTestToolkit.runAndWait(() -> multiline(lines(3)));
            var one = FxTestToolkit.runAndWait(() -> multiline(lines(1)));
            FxTestToolkit.showScene(() -> scene(platform, new VBox(capped, three, one)), 300, 400);
            FxTestToolkit.waitForEvents();
            double rows = three.getEditor().getHeight();
            assertTrue(rows > one.getEditor().getHeight() + 10, platform + " three rows taller than one");
            assertEquals(rows, capped.getEditor().getHeight(), 0.5, platform + " five lines in three rows");
        }
    }

    // like minLines in Compose, but here it also wins over a lower maximum, like the pref row count of a TextArea
    @FxTest
    public void multilineMinRowsWhenEmpty() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var forms = FxTestToolkit.runAndWait(() -> {
                var min = FormField.multiline();
                min.setMinRows(3);
                var over = FormField.multiline();
                over.setMinRows(3);
                over.setMaxRows(2);
                return new FormField[]{min, over, multiline(lines(3))};
            });
            FxTestToolkit.showScene(() -> scene(platform, new VBox(forms)), 300, 400);
            FxTestToolkit.waitForEvents();
            double rows = forms[2].getEditor().getHeight();
            assertEquals(rows, forms[0].getEditor().getHeight(), 0.5, platform + " three rows empty");
            assertEquals(rows, forms[1].getEditor().getHeight(), 0.5, platform + " the minimum over the maximum");
        }
    }

    @FxTest
    public void multilineRowsChangeAfterShow() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var forms = FxTestToolkit.runAndWait(() -> new FormField[]{FormField.multiline(), multiline(lines(5)), multiline(lines(3))});
            FxTestToolkit.showScene(() -> scene(platform, new VBox(forms)), 300, 400);
            FxTestToolkit.waitForEvents();
            double rows = forms[2].getEditor().getHeight();
            assertTrue(forms[0].getEditor().getHeight() < rows - 10, platform + " one row at first");
            assertTrue(forms[1].getEditor().getHeight() > rows + 10, platform + " five rows at first");
            FxTestToolkit.runAndWait(() -> {
                forms[0].setMinRows(3);
                forms[1].setMaxRows(3);
            });
            FxTestToolkit.waitForEvents();
            assertEquals(rows, forms[0].getEditor().getHeight(), 0.5, platform + " three rows by the minimum");
            assertEquals(rows, forms[1].getEditor().getHeight(), 0.5, platform + " three rows by the maximum");
        }
    }

    // like the require in validateMinMaxLines in Compose. A maximum of 0 rows would remove the limit of the area.
    @FxTest
    public void rowsBelowOneAreRejected() throws Exception {
        var form = FxTestToolkit.runAndWait(FormField::multiline);
        FxTestToolkit.runAndWait(() -> {
            assertThrows(IllegalArgumentException.class, () -> form.setMinRows(0));
            assertThrows(IllegalArgumentException.class, () -> form.setMinRows(-1));
            assertThrows(IllegalArgumentException.class, () -> form.setMaxRows(0));
            assertThrows(IllegalArgumentException.class, () -> form.minRowsProperty().set(0));
            assertThrows(IllegalArgumentException.class, () -> form.maxRowsProperty().setValue(0));
            assertEquals(1, form.getMinRows());
            assertEquals(Integer.MAX_VALUE, form.getMaxRows());
            assertEquals(Integer.MAX_VALUE, InputTraits.getMaxRows((TextArea) form.getEditor()));
        });
    }

    // the rows are measured without a string of that many lines
    @FxTest
    public void multilineHugeMinRows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var forms = FxTestToolkit.runAndWait(() -> new FormField[]{FormField.multiline(), multiline(lines(3))});
            FxTestToolkit.showScene(() -> scene(platform, new VBox(forms)), 300, 400);
            FxTestToolkit.waitForEvents();
            double rows = forms[1].getEditor().getHeight();
            double huge = FxTestToolkit.runAndWait(() -> {
                forms[0].setMinRows(Integer.MAX_VALUE);
                double pref = forms[0].getEditor().prefHeight(-1);
                forms[0].setMinRows(1);
                return pref;
            });
            assertTrue(huge > rows * 1e6 && Double.isFinite(huge), platform + " huge at " + huge);
        }
    }

    @FxTest
    public void singleLineIgnoresRows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var form = FxTestToolkit.runAndWait(() -> new FormField("Name", "Ada"));
            FxTestToolkit.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTestToolkit.waitForEvents();
            double height = form.getHeight();
            FxTestToolkit.runAndWait(() -> form.setMinRows(3));
            FxTestToolkit.waitForEvents();
            assertEquals(height, form.getHeight(), 0.01, platform + " min rows");
            FxTestToolkit.runAndWait(() -> form.setMaxRows(1));
            FxTestToolkit.waitForEvents();
            assertEquals(height, form.getHeight(), 0.01, platform + " max rows");
        }
    }

    private static FormField multiline(String text) {
        var form = FormField.multiline();
        form.setText(text);
        return form;
    }

    private static String lines(int count) {
        return String.join("\n", IntStream.rangeClosed(1, count).mapToObj(i -> "Line " + i).toList());
    }

    // TextAreaSkin keeps its prompt visible in a transparent fill
    private static boolean prompts(FormField form, String text) {
        return form.getEditor().lookupAll(".text").stream()
                .anyMatch(node -> node instanceof Text prompt && text.equals(prompt.getText()) && prompt.isVisible()
                        && !Color.TRANSPARENT.equals(prompt.getFill()));
    }

    private static Node line(Node field, String text) {
        return field.lookupAll(".text").stream()
                .filter(node -> node instanceof Text line && text.equals(line.getText()))
                .findFirst().orElseThrow();
    }

    // from the target of the leading icon to the text
    private static double textStart(FormField form) {
        return Nodes.getSceneBounds(line(form.getEditor(), form.getEditor().getText())).getMinX() - Nodes.getSceneBounds(box(form).lookup(".leading")).getMaxX();
    }

    private static Region box(FormField form) {
        return (Region) form.lookup(".box");
    }

    private static boolean transparent(Region region) {
        return region.getBackground() == null || region.getBackground().getFills().stream()
                .allMatch(fill -> Color.TRANSPARENT.equals(fill.getFill()));
    }

    // At the largest text size, the prefix and suffix keep their full text and the text of the field shrinks.
    // OutlinedTextField in Compose also measures them first. Otherwise "kg" shows as "..." on Android.
    @FxTest
    public void affixesKeepTheirTextAtTheLargestTextSize() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var price = new FormField("Prefix", "12.50");
                price.setPrefix("$");
                var weight = new FormField("Suffix", "3.5");
                weight.setSuffix("kg");
                var root = new VBox(price, weight);
                root.setPadding(new Insets(16));
                var scene = new Scene(root, 393, 600);
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 2));
                for (int i = 0; i < 2; i++) {
                    root.applyCss();
                    root.layout();
                }
                for (var affix : new Label[]{(Label) price.lookup(".prefix"), (Label) weight.lookup(".suffix")}) {
                    assertTrue(affix.getWidth() >= affix.prefWidth(-1) - 0.5, platform + " " + affix.getText() + ": " + affix.getWidth());
                    assertEquals(affix.getText(), ((Text) affix.lookup(".text")).getText(), platform.name());
                }
            });
        }
    }

    private static Node label(FormField form) {
        return form.getEditor().lookup(".floating-label");
    }

    private static double minX(Region box, Node node) {
        return box.sceneToLocal(Nodes.getSceneBounds(node)).getMinX();
    }

    private static double maxX(Region box, Node node) {
        return box.sceneToLocal(Nodes.getSceneBounds(node)).getMaxX();
    }

    private static double centerX(Region box, Node node) {
        return box.sceneToLocal(Nodes.getSceneBounds(node)).getCenterX();
    }

    private static void layOut(MobileOs platform, FormField... forms) {
        var root = new VBox(forms);
        scene(platform, root);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static Scene scene(MobileOs platform, Parent root) {
        var scene = new Scene(root, 300, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        scene.getPreferences().setReducedMotion(true);
        MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF);
        return scene;
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final PseudoClass SLOTS = PseudoClass.getPseudoClass("slots");
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    private static final PseudoClass LABELED = PseudoClass.getPseudoClass("labeled");
    private static final PseudoClass PLACEHOLDER = PseudoClass.getPseudoClass("placeholder");

}
