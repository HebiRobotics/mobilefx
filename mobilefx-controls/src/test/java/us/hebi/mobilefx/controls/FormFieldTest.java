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
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FormField's slots inside the field's outline, which the box around the slots draws. Compose's 24 dp icon sits in its
 * 48 dp target with the text 4 dp after it, and a prefix and suffix 2 dp from the text. UITextField's views sit inside
 * its rect.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class FormFieldTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void withoutSlotsTheFieldDrawsTheOutline() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var form = new FormField("Name", "Ada");
                layOut(platform, form);
                assertFalse(box(form).getPseudoClassStates().contains(SLOTS), platform.name());
                assertNull(box(form).getBackground(), platform + " no box");
                assertFalse(transparent(form.getField()), platform + " the field's own outline");
            }
        });
    }

    @FxTest
    public void slotsInsideTheOutline() {
        FxTester.runAndWait(() -> {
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
                assertTrue(transparent(form.getField()), name + " the field without its outline");
                assertEquals(2, box.getBackground().getFills().size(), name + " the outline on the box");
                assertEquals(box.getHeight() - box.snappedTopInset(), form.getField().getHeight(), name + " the field as tall as the box's outline");
                // leading, prefix, field, suffix, trailing from the start
                var order = new Node[]{box.lookup(".leading"), box.lookup(".prefix"), form.getField(), box.lookup(".suffix"), clear};
                for (int i = 1; i < order.length; i++) {
                    assertTrue(minX(box, order[i - 1]) < minX(box, order[i]), name + " " + i);
                }
                double target = platform == MobileOs.IOS ? 44 : 48;
                assertEquals(0, minX(box, order[0]), name + " the icon's target at the start");
                assertEquals(target, ((Region) order[0]).getWidth(), name + " the icon's target");
                assertEquals(target / 2, centerX(box, order[0].lookup(".icon")), 0.5, name + " the icon in its middle");
                assertEquals(box.getWidth(), maxX(box, clear), name + " the trailing node at the end");
            }
        });
    }

    // Compose's text 16 dp from the outline, 4 dp after an icon's target, 2 dp after a prefix
    @FxTest
    public void androidTextFromTheSlots() {
        FxTester.runAndWait(() -> {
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
            assertEquals(16, plain.getField().getPadding().getLeft());
            assertEquals(4, leading.getField().getPadding().getLeft());
            assertEquals(16, leading.getField().getPadding().getRight());
            assertEquals(2, prefix.getField().getPadding().getLeft());
            assertEquals(16, minX(box(prefix), box(prefix).lookup(".prefix").lookup(".text")), 0.5, "the prefix 16 dp in");
            assertEquals(4, trailing.getField().getPadding().getRight());
            assertEquals(2, suffix.getField().getPadding().getRight());
            assertEquals(plain.getField().getPadding().getTop() - plain.getField().getBackground().getFills().get(0).getInsets().getTop(),
                    leading.getField().getPadding().getTop(), "the text as far below the outline");
        });
    }

    // UIKit has no prefix or suffix, iOS takes Compose's 2 dp to the text
    @FxTest
    public void iosTextFromPrefixAndSuffix() {
        FxTester.runAndWait(() -> {
            var prefix = new FormField("Name", "Ada");
            prefix.setPrefix("$");
            var suffix = new FormField("Name", "Ada");
            suffix.setSuffix("kg");
            layOut(MobileOs.IOS, prefix, suffix);
            assertEquals(2, prefix.getField().getPadding().getLeft());
            assertEquals(2, suffix.getField().getPadding().getRight());
        });
    }

    @FxTest
    public void slotsRemoved() {
        FxTester.runAndWait(() -> {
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
            assertFalse(transparent(form.getField()));
        });
    }

    @FxTest
    public void slotsFollowBoundProperties() {
        FxTester.runAndWait(() -> {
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
            assertTrue(form.getField().getPseudoClassStates().contains(PseudoClass.getPseudoClass("invalid")));
            problem.set(null);
            assertFalse(form.lookup(".problem").isVisible());
            assertNull(form.getProblem());
        });
    }

    // the box draws the outline in the primary while the field has the focus
    @FxTest
    public void androidOutlineFocusedWithTheField() throws Exception {
        var form = FxTester.runAndWait(() -> {
            var created = new FormField("Name", "Ada");
            created.setLeadingIcon(Icons.SEARCH);
            return created;
        });
        FxTester.showScene(() -> scene(MobileOs.ANDROID, new VBox(form)), 300, 400);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals(8 + 1, box(form).getBackground().getFills().get(1).getInsets().getTop());
            form.getField().requestFocus();
            form.applyCss();
            assertEquals(8 + 2, box(form).getBackground().getFills().get(1).getInsets().getTop());
        });
    }

    @FxTest
    public void slotsMirroredRightToLeft() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setLeadingIcon(Icons.SEARCH);
            var root = new VBox(form);
            root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            var scene = scene(MobileOs.ANDROID, root);
            root.applyCss();
            root.layout();
            Bounds icon = box(form).lookup(".leading").localToScene(box(form).lookup(".leading").getLayoutBounds());
            Bounds field = Nodes.sceneBounds(form.getField());
            assertTrue(icon.getMinX() >= field.getMaxX(), "the icon at the trailing end on the screen: " + icon + " " + field);
            assertEquals(scene.getWidth(), icon.getMaxX(), 0.5);
        });
    }

    @FxTest
    public void counterOfTheMaxLength() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setMaxLength(10);
            layOut(MobileOs.ANDROID, form);
            var counter = (Label) form.lookup(".counter");
            assertTrue(counter.isVisible());
            assertEquals("3/10", counter.getText());
            for (int i = 0; i < 10; i++) {
                form.getField().appendText("x");
            }
            assertEquals(10, form.getField().getLength(), "capped while typing");
            assertEquals("10/10", counter.getText());
            form.setMaxLength(0);
            assertFalse(counter.isVisible());
            form.getField().appendText("y");
            assertEquals(11, form.getField().getLength(), "no cap");
        });
    }

    // Compose's supporting text and counter on one line 16 dp from the outline's ends, the error text in its place
    @FxTest
    public void supportingTextGivesWayToTheProblem() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.");
            form.setSupportingText("The robot's address");
            form.setMaxLength(15);
            layOut(MobileOs.ANDROID, form);
            var supporting = form.lookup(".supporting");
            var problem = form.lookup(".problem");
            var counter = form.lookup(".counter");
            assertTrue(supporting.isVisible());
            assertFalse(problem.isVisible());
            Bounds field = form.sceneToLocal(Nodes.sceneBounds(form.getField()));
            Bounds line = form.sceneToLocal(Nodes.sceneBounds(supporting));
            assertEquals(16, line.getMinX() - field.getMinX(), 0.5, "16 dp from the start");
            assertEquals(field.getMaxX() - 16, form.sceneToLocal(Nodes.sceneBounds(counter)).getMaxX(), 0.5,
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
        FxTester.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.1");
            form.setSupportingText("The robot's address");
            layOut(MobileOs.ANDROID, form);
            form.setProblem("");
            assertFalse(form.getField().getPseudoClassStates().contains(INVALID), "no red outline");
            assertFalse(box(form).getPseudoClassStates().contains(INVALID));
            assertTrue(form.lookup(".supporting").isVisible());
        });
    }

    @FxTest
    public void problemIsTheFieldsHelp() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.");
            form.setProblem("Not an IP address");
            assertEquals("Not an IP address", form.getField().queryAccessibleAttribute(AccessibleAttribute.HELP));
            form.setProblem(null);
            assertEquals("", form.getField().queryAccessibleAttribute(AccessibleAttribute.HELP));
        });
    }

    @FxTest
    public void appHelpComesBackAfterTheProblem() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Address", "10.0.0.");
            form.getField().setAccessibleHelp("The robot's address");
            form.setProblem("Not an IP address");
            assertEquals("Not an IP address", form.getField().getAccessibleHelp());
            form.setProblem(null);
            assertEquals("The robot's address", form.getField().getAccessibleHelp());
            form.setProblem("Not an IP address");
            form.getField().setAccessibleHelp("The robot's IPv4 address");
            form.setProblem("");
            assertEquals("The robot's IPv4 address", form.getField().getAccessibleHelp());
        });
    }

    // Compose's OutlinedTextField keeps the half of its label above the outline inside its bounds
    // (topPaddingForLabelCutout), so the next field's label clears a supporting line as it clears a plain outline
    @FxTest
    public void androidLabelOnTheOutlineInsideTheField() {
        FxTester.runAndWait(() -> {
            var plain = new FormField("Name", "Ada");
            var afterPlain = new FormField("Price", "12.50");
            var described = new FormField("Description", "Arm");
            described.setSupportingText("Shown in the robot list");
            described.setMaxLength(20);
            var afterDescribed = new FormField("Password", "secret");
            layOut(MobileOs.ANDROID, plain, afterPlain, described, afterDescribed);
            for (FormField form : new FormField[]{plain, afterPlain, described, afterDescribed}) {
                assertEquals(0, form.getPadding().getTop(), form.getLabel() + " nothing above the field");
                assertEquals(8, form.getField().getBackground().getFills().get(0).getInsets().getTop(), form.getLabel() + " the outline");
                assertTrue(Nodes.sceneBounds(label(form)).getMinY() >= Nodes.sceneBounds(form.getField()).getMinY() - 0.5,
                        form.getLabel() + " label at " + Nodes.sceneBounds(label(form)) + " in " + Nodes.sceneBounds(form.getField()));
            }
            assertEquals(4, Nodes.sceneBounds(described.lookup(".footer")).getMinY() - Nodes.sceneBounds(described.getField()).getMaxY(), 0.5,
                    "Compose's SupportingTopPadding");
            double afterOutline = Nodes.sceneBounds(label(afterPlain)).getMinY() - Nodes.sceneBounds(plain.getField()).getMaxY();
            double afterLine = Nodes.sceneBounds(label(afterDescribed)).getMinY() - Nodes.sceneBounds(described.lookup(".footer")).getMaxY();
            assertTrue(afterLine > 0, "clear of the supporting line by " + afterLine);
            assertEquals(afterOutline, afterLine, 0.5, "as far as from a plain outline");
        });
    }

    // the box that draws the outline keeps the overhang, its field none
    @FxTest
    public void androidLabelOverhangInsideTheBox() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            form.setLeadingIcon(Icons.SEARCH);
            var nameless = new FormField();
            nameless.setLeadingIcon(Icons.SEARCH);
            layOut(MobileOs.ANDROID, form, nameless);
            var box = box(form);
            assertEquals(64, box.getHeight());
            assertEquals(56, form.getField().getHeight());
            assertEquals(8, box.getBackground().getFills().get(0).getInsets().getTop(), "the outline under the overhang");
            assertEquals(Nodes.sceneBounds(box).getMinY() + 8, Nodes.sceneBounds(label(form)).getCenterY(), 0.5, "the floated label on the box's outline");
            assertEquals(56, box(nameless).getHeight(), "no name, no overhang");
        });
    }

    // Compose's multi-line field: one row as tall as a field, the text its padding below the outline
    @FxTest
    public void androidMultilineOneRowAsTallAsAField() {
        FxTester.runAndWait(() -> {
            var form = FormField.multiline();
            form.setLabel("Notes");
            form.setText("Ada");
            var slots = FormField.multiline();
            slots.setLabel("Steps");
            slots.setLeadingIcon(Icons.SEARCH);
            slots.setText("Ada");
            layOut(MobileOs.ANDROID, form, slots);
            assertEquals(64, form.getField().getHeight(), "56 under the overhang");
            assertEquals(64, box(slots).getHeight(), "with slots");
            var content = (Region) form.getField().lookup(".content");
            assertEquals(Nodes.sceneBounds(form.getField()).getMinY() + 8 + 16, Nodes.sceneBounds(content).getMinY() + content.snappedTopInset(), 0.5,
                    "the text below the outline");
        });
    }

    // a multi-line field without slots in UITextField's rounded rect with its text inset, as one with slots
    @FxTest
    public void iosMultilineInTheFieldsBox() {
        FxTester.runAndWait(() -> {
            var form = FormField.multiline();
            form.setText("Ada");
            layOut(MobileOs.IOS, form);
            var fills = form.getField().getBackground().getFills();
            assertEquals(1 / 3.0, fills.get(1).getInsets().getTop(), 1e-6, "the field's hairline");
            assertEquals(5, fills.get(0).getRadii().getTopLeftHorizontalRadius(), "the field's radius");
            var content = (Region) form.getField().lookup(".content");
            assertEquals(Nodes.sceneBounds(form.getField()).getMinX() + 7, Nodes.sceneBounds(content).getMinX() + content.snappedLeftInset(), 0.5,
                    "the text as far in as a field's");
        });
    }

    // Compose's OutlinedTextFieldMeasurePolicy places the floated label at the start padding, past a leading icon
    @FxTest
    public void androidLabelFloatsToTheOutlinesStart() {
        FxTester.runAndWait(() -> {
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
            double floated = minX(plain.getField(), label(plain));
            assertEquals(16 - inset, floated, 0.5, "the plain field's");
            for (FormField form : new FormField[]{leading, prefix, both}) {
                assertEquals(floated, minX(box(form), label(form)), 0.5, form.getLabel() + " as far in as the plain field's");
            }
            assertEquals(minX(box(empty), empty.getField()) + empty.getField().snappedLeftInset() - inset,
                    minX(box(empty), label(empty)), 0.5, "in the field at the text");
        });
    }

    @FxTest
    public void noLineUnderAPlainField() {
        FxTester.runAndWait(() -> {
            var form = new FormField("Name", "Ada");
            layOut(MobileOs.IOS, form);
            assertFalse(form.lookup(".footer").isManaged());
            assertEquals(form.getField().getHeight() + form.lookup(".name").getLayoutBounds().getHeight() + form.getSpacing(),
                    form.getHeight(), 0.5);
        });
    }

    // Compose's visibility toggle of a password field, which Material's content descriptions name
    @FxTest
    public void eyeButtonRevealsThePassword() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.secure();
                form.setLabel("Password");
                form.setText("abc");
                layOut(platform, form);
                assertInstanceOf(PasswordField.class, form.getField());
                var text = (Text) form.getField().lookup(".text");
                var eye = (IconButton) form.lookup(".trailing > .icon-button");
                assertEquals("\u2022\u2022\u2022", text.getText(), name + " masked");
                assertEquals("Show password", eye.queryAccessibleAttribute(AccessibleAttribute.TEXT), name);
                eye.fireEvent(new ActionEvent(eye, eye));
                assertEquals("abc", text.getText(), name + " shown");
                assertEquals("Hide password", eye.queryAccessibleAttribute(AccessibleAttribute.TEXT), name);
                form.getField().appendText("d");
                assertEquals("abcd", text.getText(), name + " shown while typing");
                eye.fireEvent(new ActionEvent(eye, eye));
                assertEquals("\u2022\u2022\u2022\u2022", text.getText(), name + " masked again");
            }
        });
    }

    // Compose's TextField(label, placeholder) shows the placeholder under the floated label, UITextField's under the name
    @FxTest
    public void placeholderUnderTheName() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            String name = platform.name();
            var form = FxTester.runAndWait(() -> {
                var created = new FormField("Address", "");
                created.setPromptText("10.0.0.2");
                return created;
            });
            FxTester.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertEquals("10.0.0.2", form.getField().getPromptText(), name);
                if (platform == MobileOs.IOS) {
                    assertTrue(form.lookup(".name").isVisible(), name);
                    assertTrue(prompts(form, "10.0.0.2"), name + " in the field");
                } else {
                    assertEquals("Address", ((Label) label(form)).getText(), name + " the name floats");
                    assertFalse(prompts(form, "10.0.0.2"), name + " none under the resting label");
                    form.getField().requestFocus();
                    form.applyCss();
                    assertTrue(prompts(form, "10.0.0.2"), name + " under the floated label");
                    form.getField().setText("10.0.0.3");
                    form.applyCss();
                    assertFalse(prompts(form, "10.0.0.2"), name + " none over the text");
                    form.getField().setText("");
                }
                form.setPromptText(null);
                form.applyCss();
                assertEquals("Address", form.getField().getPromptText(), name + " the name without one");
                assertFalse(prompts(form, "10.0.0.2"), name);
                if (platform == MobileOs.ANDROID) {
                    assertEquals("Address", ((Label) label(form)).getText(), name);
                }
            });
        }
    }

    @FxTest
    public void androidPlaceholderWithoutAName() {
        FxTester.runAndWait(() -> {
            var form = new FormField();
            form.setPromptText("Search");
            layOut(MobileOs.ANDROID, form);
            assertFalse(label(form).isVisible(), "no label");
            assertTrue(prompts(form, "Search"), "the placeholder at rest");
        });
    }

    @FxTest
    public void textIsReturnedAsTyped() {
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
            var plain = new FormField("Name", "Ada");
            var secure = FormField.secure();
            layOut(MobileOs.IOS, plain, secure);
            for (FormField form : new FormField[]{plain, secure}) {
                var sources = new ArrayList<Object>();
                form.setOnAction(event -> sources.add(event.getSource()));
                press(form, false);
                assertEquals(List.of(form), sources, form.getField().getClass().getSimpleName());
            }
        });
    }

    // ComboBox fires its own ActionEvent for its editor's Enter
    @FxTest
    public void actionComesFromTheForm() {
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
            var form = new FormField("Email", "");
            layOut(MobileOs.IOS, form);
            var runs = new ArrayList<String>();
            ((TextField) form.getField()).setOnAction(event -> runs.add("field"));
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
        FxTester.runAndWait(() -> {
            var form = multiline("Ada");
            layOut(MobileOs.IOS, form);
            var runs = new ArrayList<Object>();
            form.setOnAction(runs::add);
            form.getField().end();
            press(form, false);
            assertEquals("Ada\n", form.getText());
            press(form, true);
            assertEquals("Ada\n\n", form.getText(), "Shift+Return a new line");
            InputTraits.setReturnKey(form.getField(), InputTraits.ReturnKey.DEFAULT);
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
        FxTester.runAndWait(() -> {
            var form = multiline("Ada");
            layOut(MobileOs.IOS, form);
            var sources = new ArrayList<Object>();
            form.setOnAction(event -> sources.add(event.getSource()));
            InputTraits.setReturnKey(form.getField(), InputTraits.ReturnKey.SEND);
            form.getField().end();
            press(form, false);
            assertEquals(List.of(form), sources, "once, from the form");
            assertEquals("Ada", form.getText(), "no new line");
            press(form, true);
            assertEquals("Ada\n", form.getText(), "Shift+Return a new line");
            assertEquals(1, sources.size(), "no action for Shift+Return");
        });
    }

    private static void press(FormField form, boolean shift) {
        Event.fireEvent(form.getField(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, shift, false, false, false));
        Event.fireEvent(form.getField(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, shift, false, false, false));
    }

    // Compose's TextField without singleLine, the label its prompt that the Android skin floats
    @FxTest
    public void multilineIsATextArea() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.multiline();
                form.setLabel("Notes");
                layOut(platform, form);
                var area = assertInstanceOf(TextArea.class, form.getField(), name);
                assertEquals(platform == MobileOs.ANDROID ? MaterialTextAreaSkin.class : CaretTextAreaSkin.class, area.getSkin().getClass(), name);
                assertEquals("Notes", area.getPromptText(), name);
                form.setText("First line\nSecond line");
                assertEquals("First line\nSecond line", form.textProperty().get(), name);
                assertEquals("First line\nSecond line", form.getText(), name);
            }
        });
    }

    // Compose's OutlinedTextField with several lines floats its label as the single-line one, a plain TextArea keeps its look
    @FxTest
    public void androidMultilineFloatingLabel() {
        FxTester.runAndWait(() -> {
            var form = FormField.multiline();
            form.setLabel("Notes");
            var ios = FormField.multiline();
            ios.setLabel("Notes");
            var plain = new TextArea();
            var root = new VBox(form, plain);
            scene(MobileOs.ANDROID, root);
            root.applyCss();
            layOut(MobileOs.IOS, ios);
            assertInstanceOf(MaterialTextAreaSkin.class, form.getField().getSkin());
            assertEquals("Notes", ((Label) label(form)).getText());
            assertTrue(form.getField().getPseudoClassStates().contains(LABELED));
            assertEquals(CaretTextAreaSkin.class, ios.getField().getSkin().getClass(), "iOS");
            assertEquals(CaretTextAreaSkin.class, plain.getSkin().getClass(), "a plain TextArea");
        });
    }

    // Compose places the label of a field without singleLine at the text's top padding, not in its middle
    @FxTest
    public void androidMultilineLabelRestsOnTheFirstLine() {
        FxTester.runAndWait(() -> {
            var one = FormField.multiline();
            one.setLabel("Notes");
            var three = FormField.multiline();
            three.setLabel("Notes");
            ((TextArea) three.getField()).setPrefRowCount(3);
            layOut(MobileOs.ANDROID, one, three);
            for (FormField form : new FormField[]{one, three}) {
                var skin = (MaterialTextAreaSkin) form.getField().getSkin();
                var content = (Region) form.getField().lookup(".content");
                double lineTop = Nodes.sceneBounds(content).getMinY() + content.snappedTopInset();
                double row = skin.rowHeight();
                String rows = ((TextArea) form.getField()).getPrefRowCount() + " rows";
                assertTrue(row > 10, rows + " row " + row);
                assertEquals(0, skin.move.getValue(), rows);
                assertEquals(lineTop + row / 2, Nodes.sceneBounds(label(form)).getCenterY(), 0.5, rows + " in the first line from " + lineTop);
                form.setText("Ada");
                assertEquals(1, skin.move.getValue(), rows);
                assertEquals(Nodes.sceneBounds(form.getField()).getMinY() + 8, Nodes.sceneBounds(label(form)).getCenterY(), 0.5, rows + " on the outline");
                assertEquals(8, form.getField().getBackground().getFills().get(0).getInsets().getTop(), rows + " the outline under the overhang");
            }
            assertTrue(three.getField().getHeight() > one.getField().getHeight() + 20, "three rows shown");
        });
    }

    // Compose's placeholder under the floated label, the label at rest without it
    @FxTest
    public void androidMultilinePlaceholder() throws Exception {
        var form = FxTester.runAndWait(() -> {
            var created = FormField.multiline();
            created.setLabel("Notes");
            created.setPromptText("What changed");
            return created;
        });
        FxTester.showScene(() -> scene(MobileOs.ANDROID, new VBox(form)), 300, 400);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var area = form.getField();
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

    // the area's own outline in the error color, as a single-line field's
    @FxTest
    public void multilineCounterAndProblem() {
        FxTester.runAndWait(() -> {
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
                form.getField().appendText("\nThree");
                assertEquals(7, form.getField().getLength(), name + " capped");
                form.getField().appendText("\nab");
                assertEquals("10/10", counter.getText(), name);
                form.setProblem("Too long");
                single.setProblem("Too long");
                form.applyCss();
                single.applyCss();
                assertTrue(form.getField().getPseudoClassStates().contains(INVALID), name);
                assertTrue(form.lookup(".problem").isVisible(), name);
                assertEquals(single.getField().getBackground().getFills().get(0).getFill(),
                        form.getField().getBackground().getFills().get(0).getFill(), name + " the error outline");
            }
        });
    }

    // with a slot the box draws the one outline around the area too
    @FxTest
    public void multilineSlotsInsideTheOutline() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var form = FormField.multiline();
                form.setLeadingIcon(Icons.SEARCH);
                form.setProblem("Too long");
                layOut(platform, form);
                assertTrue(transparent(form.getField()), platform + " the area without its outline");
                assertEquals(2, box(form).getBackground().getFills().size(), platform + " the outline on the box");
            }
        });
    }

    // Compose's calculateVerticalPosition puts the prefix and suffix of a field without singleLine on the text's top,
    // its icons stay in the middle
    @FxTest
    public void multilineAffixesOnTheFirstLine() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                String name = platform.name();
                var form = FormField.multiline();
                form.setLeadingIcon(Icons.SEARCH);
                form.setPrefix("~");
                form.setSuffix("kg");
                form.setText("One\nTwo\nThree");
                ((TextArea) form.getField()).setPrefRowCount(3);
                layOut(platform, form);
                var box = box(form);
                Bounds text = Nodes.sceneBounds(line(form.getField(), form.getField().getText()));
                double rowTop = text.getMinY();
                double rowBottom = rowTop + text.getHeight() / 3;
                for (Node affix : new Node[]{box.lookup(".prefix"), box.lookup(".suffix")}) {
                    double top = Nodes.sceneBounds(affix).getMinY();
                    assertTrue(top >= rowTop - 0.5 && top < rowBottom,
                            name + " " + affix.getStyleClass() + " at " + top + " in the first row from " + rowTop + " to " + rowBottom);
                }
                Bounds outline = Nodes.sceneBounds(box);
                double middle = (outline.getMinY() + box.snappedTopInset() + outline.getMaxY() - box.snappedBottomInset()) / 2;
                assertEquals(middle, Nodes.sceneBounds(box.lookup(".leading .icon")).getCenterY(), 0.5, name + " the icon in the middle");
            }
        });
    }

    @FxTest
    public void multilineTextAsFarFromTheSlots() {
        FxTester.runAndWait(() -> {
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
            var form = FxTester.runAndWait(() -> {
                var created = FormField.multiline();
                created.setLabel("Notes");
                InputTraits.setMaxRows((TextArea) created.getField(), 3);
                return created;
            });
            FxTester.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTester.waitForEvents();
            double one = form.getField().getHeight();
            FxTester.runAndWait(() -> form.setText("One\nTwo\nThree"));
            FxTester.waitForEvents();
            assertTrue(form.getField().getHeight() > one + 10, platform + " three rows at " + form.getField().getHeight());
        }
    }

    // Compose's maxLines is Int.MAX_VALUE by default
    @FxTest
    public void multilineGrowsWithoutALimit() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var form = FxTester.runAndWait(() -> {
                var created = FormField.multiline();
                created.setLabel("Notes");
                return created;
            });
            FxTester.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTester.runAndWait(() -> form.setText(lines(11)));
            FxTester.waitForEvents();
            double eleven = form.getField().getHeight();
            FxTester.runAndWait(() -> form.setText(lines(12)));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                var area = (TextArea) form.getField();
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
            var capped = FxTester.runAndWait(() -> {
                var created = FormField.multiline();
                created.setMaxRows(3);
                created.setText(lines(5));
                return created;
            });
            var three = FxTester.runAndWait(() -> multiline(lines(3)));
            var one = FxTester.runAndWait(() -> multiline(lines(1)));
            FxTester.showScene(() -> scene(platform, new VBox(capped, three, one)), 300, 400);
            FxTester.waitForEvents();
            double rows = three.getField().getHeight();
            assertTrue(rows > one.getField().getHeight() + 10, platform + " three rows taller than one");
            assertEquals(rows, capped.getField().getHeight(), 0.5, platform + " five lines in three rows");
        }
    }

    // Compose's minLines, which also wins over a lower maxLines here, as a TextArea's pref row count
    @FxTest
    public void multilineMinRowsWhenEmpty() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var forms = FxTester.runAndWait(() -> {
                var min = FormField.multiline();
                min.setMinRows(3);
                var over = FormField.multiline();
                over.setMinRows(3);
                over.setMaxRows(2);
                return new FormField[]{min, over, multiline(lines(3))};
            });
            FxTester.showScene(() -> scene(platform, new VBox(forms)), 300, 400);
            FxTester.waitForEvents();
            double rows = forms[2].getField().getHeight();
            assertEquals(rows, forms[0].getField().getHeight(), 0.5, platform + " three rows empty");
            assertEquals(rows, forms[1].getField().getHeight(), 0.5, platform + " the minimum over the maximum");
        }
    }

    @FxTest
    public void multilineRowsChangeAfterShow() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var forms = FxTester.runAndWait(() -> new FormField[]{FormField.multiline(), multiline(lines(5)), multiline(lines(3))});
            FxTester.showScene(() -> scene(platform, new VBox(forms)), 300, 400);
            FxTester.waitForEvents();
            double rows = forms[2].getField().getHeight();
            assertTrue(forms[0].getField().getHeight() < rows - 10, platform + " one row at first");
            assertTrue(forms[1].getField().getHeight() > rows + 10, platform + " five rows at first");
            FxTester.runAndWait(() -> {
                forms[0].setMinRows(3);
                forms[1].setMaxRows(3);
            });
            FxTester.waitForEvents();
            assertEquals(rows, forms[0].getField().getHeight(), 0.5, platform + " three rows by the minimum");
            assertEquals(rows, forms[1].getField().getHeight(), 0.5, platform + " three rows by the maximum");
        }
    }

    // Compose's require in validateMinMaxLines, where 0 rows used to remove the area's max rows
    @FxTest
    public void rowsBelowOneAreRejected() throws Exception {
        var form = FxTester.runAndWait(FormField::multiline);
        FxTester.runAndWait(() -> {
            assertThrows(IllegalArgumentException.class, () -> form.setMinRows(0));
            assertThrows(IllegalArgumentException.class, () -> form.setMinRows(-1));
            assertThrows(IllegalArgumentException.class, () -> form.setMaxRows(0));
            assertThrows(IllegalArgumentException.class, () -> form.minRowsProperty().set(0));
            assertThrows(IllegalArgumentException.class, () -> form.maxRowsProperty().setValue(0));
            assertEquals(1, form.getMinRows());
            assertEquals(Integer.MAX_VALUE, form.getMaxRows());
            assertEquals(Integer.MAX_VALUE, InputTraits.getMaxRows((TextArea) form.getField()));
        });
    }

    // the rows are measured without a string of that many lines
    @FxTest
    public void multilineHugeMinRows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var forms = FxTester.runAndWait(() -> new FormField[]{FormField.multiline(), multiline(lines(3))});
            FxTester.showScene(() -> scene(platform, new VBox(forms)), 300, 400);
            FxTester.waitForEvents();
            double rows = forms[1].getField().getHeight();
            double huge = FxTester.runAndWait(() -> {
                forms[0].setMinRows(Integer.MAX_VALUE);
                double pref = forms[0].getField().prefHeight(-1);
                forms[0].setMinRows(1);
                return pref;
            });
            assertTrue(huge > rows * 1e6 && Double.isFinite(huge), platform + " huge at " + huge);
        }
    }

    @FxTest
    public void singleLineIgnoresRows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var form = FxTester.runAndWait(() -> new FormField("Name", "Ada"));
            FxTester.showScene(() -> scene(platform, new VBox(form)), 300, 400);
            FxTester.waitForEvents();
            double height = form.getHeight();
            FxTester.runAndWait(() -> form.setMinRows(3));
            FxTester.waitForEvents();
            assertEquals(height, form.getHeight(), 0.01, platform + " min rows");
            FxTester.runAndWait(() -> form.setMaxRows(1));
            FxTester.waitForEvents();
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
        return form.getField().lookupAll(".text").stream()
                .anyMatch(node -> node instanceof Text prompt && text.equals(prompt.getText()) && prompt.isVisible()
                        && !Color.TRANSPARENT.equals(prompt.getFill()));
    }

    private static Node line(Node field, String text) {
        return field.lookupAll(".text").stream()
                .filter(node -> node instanceof Text line && text.equals(line.getText()))
                .findFirst().orElseThrow();
    }

    // from the leading icon's target to the text
    private static double textStart(FormField form) {
        return Nodes.sceneBounds(line(form.getField(), form.getField().getText())).getMinX() - Nodes.sceneBounds(box(form).lookup(".leading")).getMaxX();
    }

    private static Region box(FormField form) {
        return (Region) form.lookup(".box");
    }

    private static boolean transparent(Region region) {
        return region.getBackground() == null || region.getBackground().getFills().stream()
                .allMatch(fill -> Color.TRANSPARENT.equals(fill.getFill()));
    }

    // At the largest text size a prefix and a suffix keep their text and the text shrinks, as in Compose's
    // OutlinedTextField, which measures them first, where the sampler's "kg" showed as "..." on Android
    @FxTest
    public void affixesKeepTheirTextAtTheLargestTextSize() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var price = new FormField("Prefix", "12.50");
                price.setPrefix("$");
                var weight = new FormField("Suffix", "3.5");
                weight.setSuffix("kg");
                var root = new VBox(price, weight);
                root.setPadding(new Insets(16));
                var scene = new Scene(root, 393, 600);
                scene.setUserAgentStylesheet(FontScaleSheet.of(platform, 2));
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
        return form.getField().lookup(".floating-label");
    }

    private static double minX(Region box, Node node) {
        return box.sceneToLocal(Nodes.sceneBounds(node)).getMinX();
    }

    private static double maxX(Region box, Node node) {
        return box.sceneToLocal(Nodes.sceneBounds(node)).getMaxX();
    }

    private static double centerX(Region box, Node node) {
        return box.sceneToLocal(Nodes.sceneBounds(node)).getCenterX();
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
