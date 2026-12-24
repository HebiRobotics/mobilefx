package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The platform idioms of ListItem: heights by lines, the accessories (no chevron on Android), the separator
 * inset to the text on iOS and no dividers by default on Android, a gray highlight on iOS and the
 * ripple on Android, taps that survive the jitter of a finger, and the section header on iOS
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ListItemTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void heightsByLines() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var one = row("One", null);
                var two = row("Two", "A subtitle");
                var three = row("Three", "A subtitle");
                three.setContent(new ProgressBar(0.5));
                layOut(platform, one, two, three);
                boolean ios = platform.isIos();
                // the 69.33 pt of UITableViewCell are rounded to a whole pixel here, and to a third of a point on the
                // phone
                assertEquals(ios ? 53 : 56, one.getHeight(), 0.5, platform.name());
                assertEquals(ios ? 69.33 : 72, two.getHeight(), 0.7, platform.name());
                assertEquals(ios ? 85.67 : 88, three.getHeight(), 0.7, platform.name());
                assertEquals(ios ? 69.33 : 72, two.getMinHeight(), platform.name());
                assertEquals(16, one.getPadding().getLeft(), platform.name());
                assertEquals(16, one.getPadding().getRight(), platform.name());

                two.setSubtitle("");
                two.getParent().applyCss();
                two.getParent().layout();
                assertEquals(one.getHeight(), two.getHeight(), 0.5, platform.name() + " an empty subtitle takes no line");
            });
        }
    }

    // The row grows with the lines of a wrapped subtitle, as in Compose's ListItem. The text keeps its distance from the
    // edges of the row
    @FxTest
    public void wrappedSubtitleTakesTheHeightOfItsLines() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var one = row("One line", "A subtitle");
                var two = row("Two lines", chars(75));
                var three = row("Three lines", chars(75) + " " + chars(45));
                var beside = row("Beside a button", chars(60));
                beside.setTrailing(new Button("Button"));
                var brokenLine = row("A line break", "First\nSecond");
                layOut(platform, one, two, three, beside, brokenLine);
                double height = platform.isIos() ? 85.67 : 88;
                double line = one.getSubtitleLabel().getHeight();
                assertEquals(2 * line, two.getSubtitleLabel().getHeight(), 1, platform + " wraps once");
                assertEquals(3 * line, three.getSubtitleLabel().getHeight(), 1, platform + " wraps twice");
                assertEquals(2 * line, beside.getSubtitleLabel().getHeight(), 1, platform + " wraps beside the button");
                assertEquals(platform.isIos() ? 69.33 : 72, one.getHeight(), 0.7, platform + " one line");
                assertEquals(height, two.getHeight(), 0.7, platform + " two lines");
                assertEquals(height + line, three.getHeight(), 1.5, platform + " three lines");
                assertEquals(height, beside.getHeight(), 0.7, platform + " beside a button");
                assertEquals(height, brokenLine.getHeight(), 0.7, platform + " a line break");
            });
        }
    }

    // Compose's overlineContent: overline and title two lines, with the subtitle three
    @FxTest
    public void overlineAddsALine() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var one = row("One", null);
                var two = row("Two", null);
                two.setOverline("Overline");
                var three = row("Three", "A subtitle");
                three.setOverline("Overline");
                layOut(platform, one, two, three);
                assertFalse(one.getOverlineLabel().isManaged(), platform + " no overline");
                assertTrue(two.getOverlineLabel().isManaged(), platform.name());
                assertTrue(two.getOverlineLabel().getBoundsInParent().getMaxY()
                        <= two.getTitleLabel().getBoundsInParent().getMinY(), platform + " above the title");
                assertEquals(Set.of(PseudoClass.getPseudoClass("two-line")), lines(two), platform.name());
                assertEquals(Set.of(PseudoClass.getPseudoClass("three-line")), lines(three), platform.name());

                two.setOverline("");
                assertFalse(two.getOverlineLabel().isManaged(), platform + " an empty overline takes no line");
                assertEquals(Set.of(), lines(two), platform.name());
            });
        }
    }

    @FxTest
    public void integerSliderMovesInSteps() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var count = new SimpleIntegerProperty(4);
            var row = ListItem.slider("Count", 0, 10, 2, count, value -> value + " x");
            new Scene(new VBox(row));
            var slider = (Slider) row.getContent();
            assertEquals(4, slider.getValue());
            assertEquals("4 x", row.getValue());
            slider.setValue(5.2);
            assertEquals(0, count.get() % 2, "a step");
            assertEquals(count.get(), slider.getValue(), "the slider on the step");
            assertEquals(count.get() + " x", row.getValue(), "the step, not the slider's 5.2");
            count.set(8);
            assertEquals(8, slider.getValue());
            assertEquals("8 x", row.getValue());
            slider.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(6, count.get(), "a step, not Slider's 10");
            assertEquals("Count", slider.getAccessibleText());
        });
    }

    @FxTest
    public void integerSliderLeavesABoundValue() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var errors = new ArrayList<Throwable>();
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            thread.setUncaughtExceptionHandler((t, e) -> errors.add(e));
            try {
                var model = new SimpleIntegerProperty(4);
                var count = new SimpleIntegerProperty();
                count.bind(model);
                var row = ListItem.slider("Count", 0, 10, 2, count, value -> value + " x");
                new Scene(new VBox(row));
                var slider = (Slider) row.getContent();
                slider.setValue(6);
                assertEquals(4, count.get(), "the model's");
                assertEquals(4, slider.getValue(), "the thumb goes back to it");
                model.set(8);
                assertEquals(8, slider.getValue());
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
            assertEquals(List.of(), errors, "no exception on the FX thread");
        });
    }

    @FxTest
    public void integerSliderListensOnlyInAScene() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var listeners = new HashSet<ChangeListener<? super Number>>();
            var count = new SimpleIntegerProperty(4) {
                @Override
                public void addListener(ChangeListener<? super Number> listener) {
                    listeners.add(listener);
                    super.addListener(listener);
                }

                @Override
                public void removeListener(ChangeListener<? super Number> listener) {
                    listeners.remove(listener);
                    super.removeListener(listener);
                }
            };
            var row = ListItem.slider("Count", 0, 10, 2, count, value -> value + " x");
            var slider = (Slider) row.getContent();
            assertEquals(Set.of(), listeners, "none out of a scene");
            count.set(8);
            var parent = new VBox(row);
            new Scene(parent);
            assertEquals(8, slider.getValue(), "the value set out of the scene");
            count.set(2);
            assertEquals(2, slider.getValue(), "and follows in it");
            parent.getChildren().clear();
            assertEquals(Set.of(), listeners, "none once it left");
        });
    }

    @FxTest
    public void integerSliderLeavesTheRowCollectable() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var count = new SimpleIntegerProperty(4);
            var row = new WeakReference<>(ListItem.slider("Count", 0, 10, 2, count, value -> value + " x"));
            for (int i = 0; i < 20 && row.get() != null; i++) {
                System.gc();
            }
            assertNull(row.get(), "the property keeps no row");
        });
    }

    // a SwiftUI row with a Slider under its label, and Compose's supportingContent with one
    @FxTest
    public void contentUnderTheText() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var plain = new ListItem();
                plain.setTitle("Plain");
                var row = new ListItem();
                row.setTitle("Volume");
                row.setSubtitle("Of the alerts");
                row.setTrailing(new Tag(Tag.Kind.MUTED, "50 %"));
                var slider = new Slider(0, 100, 50);
                row.setContent(slider);
                var lined = new ListItem();
                lined.setTitle("Lined");
                var progress = new ProgressBar(0.5);
                var balance = new Slider();
                lined.setContent(new VBox(balance, progress));
                layOut(platform, plain, row, lined);
                assertSame(slider, row.getContent());
                assertSame(text(row), slider.getParent(), platform.name());
                assertTrue(slider.getBoundsInParent().getMinY() >= row.getSubtitleLabel().getBoundsInParent().getMaxY(),
                        platform + " under the subtitle");
                assertTrue(progress.getBoundsInParent().getMinY() >= balance.getBoundsInParent().getMaxY(), platform + " several in a VBox");
                assertEquals(text(row).getLayoutBounds().getWidth(), slider.getWidth(), 0.5, platform + " as wide as the text");
                assertEquals(Set.of(PseudoClass.getPseudoClass("three-line")), lines(row), platform.name());

                var other = new ProgressBar(0.2);
                row.setContent(other);
                assertNull(slider.getParent(), platform.name());
                row.setSubtitle("");
                row.setTrailing(null);
                assertSame(text(row), other.getParent(), platform.name());
                assertEquals(Set.of(PseudoClass.getPseudoClass("two-line")), lines(row), platform.name());
                row.setContent(null);
                assertNull(other.getParent(), platform.name());
                assertEquals(Set.of(), lines(row), platform.name());
                row.getParent().applyCss();
                row.getParent().layout();
                assertEquals(plain.getHeight(), row.getHeight(), 0.5, platform + " a row without one keeps its height");
            });
        }
    }

    // a control under the title keeps clear of the descenders, and a supporting label keeps the spacing of the text
    @FxTest
    public void controlContentKeepsAGap() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var range = new ListItem();
                range.setTitle("Range");
                var segments = new SegmentedControl("Day", "Week", "Month");
                range.setContent(segments);
                var supported = new ListItem();
                supported.setTitle("Network");
                var label = new Label("HEBI-Lab");
                supported.setContent(label);
                layOut(platform, range, supported);
                double gap = segments.getBoundsInParent().getMinY() - range.getTitleLabel().getBoundsInParent().getMaxY();
                assertTrue(gap >= 8 - 0.5, platform + " gap " + gap);
                double spacing = ((VBox) text(supported)).getSpacing();
                assertEquals(spacing, label.getBoundsInParent().getMinY() - supported.getTitleLabel().getBoundsInParent().getMaxY(),
                        0.5, platform + " a label keeps the text's spacing");
            });
        }
    }

    // Like the brightness row in the iOS Settings and SeekBarPreference on Android: the slider is under the title and
    // as wide as the text. The current value is at the end of the title line, and the row has no tap.
    @FxTest
    public void sliderRow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var plain = ListItem.slider("Brightness", new Slider(0, 100, 40));
                var slider = new Slider(0, 100, 40);
                var valued = ListItem.slider("Speed", slider, value -> String.format("%.0f %%", value));
                layOut(platform, plain, valued);
                for (var row : List.of(plain, valued)) {
                    var content = row.getContent();
                    var title = row.getTitleLabel();
                    assertTrue(Nodes.getSceneBounds(content).getMinY() >= Nodes.getSceneBounds(title).getMaxY(), platform + " " + row.getTitle() + " under the title");
                    assertEquals(text(row).getLayoutBounds().getWidth(), content.getLayoutBounds().getWidth(), 0.5,
                            platform + " " + row.getTitle() + " as wide as the text");
                    assertNotEquals(AccessibleRole.BUTTON, row.getAccessibleRole(), platform + " " + row.getTitle());
                }
                assertNull(plain.lookup(".title-line"), platform + " no value");
                var value = (Label) valued.lookup(".title-line > .value");
                assertEquals("40 %", value.getText());
                assertEquals(Nodes.getSceneBounds(text(valued)).getMaxX(), Nodes.getSceneBounds(value).getMaxX(), 0.5, platform + " at the end of the title line");
                assertTrue(Nodes.getSceneBounds(value).getMaxY() <= Nodes.getSceneBounds(slider).getMinY(), platform + " above the slider");
                slider.setValue(75);
                assertEquals("75 %", value.getText(), platform.name());
            });
        }
    }

    // a range slider row shows both ends at the end of the title line, in the same text as the value of a slider row
    @FxTest
    public void rangeSliderRow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var slider = new Slider(0, 100, 40);
                var single = ListItem.slider("Speed", slider, value -> String.format("%.0f %%", value));
                var range = new RangeSlider(-180, 180, -90, 120);
                var limits = new ListItem("Limits");
                limits.setContent(range);
                limits.valueProperty().bind(Bindings.format("%.0f to %.0f", range.lowProperty(), range.highProperty()));
                layOut(platform, single, limits);
                var value = (Label) limits.lookup(".title-line > .value");
                assertEquals("-90 to 120", value.getText(), platform.name());
                assertEquals(((Label) single.lookup(".title-line > .value")).getFont(), value.getFont(), platform.name());
                assertTrue(Nodes.getSceneBounds(value).getMaxY() <= Nodes.getSceneBounds(range).getMinY(), platform + " above the slider");
                range.setHigh(150);
                assertEquals("-90 to 150", value.getText(), platform.name());
            });
        }
    }

    // The value of a row with content is at the end of the title line and has the font of the title. Without content it
    // is at the trailing end. A trailing node replaces the value in both cases.
    @FxTest
    public void valueOfAContentRow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var row = new ListItem("Volume");
                row.setValue("50 %");
                var slider = new Slider(0, 100, 50);
                row.setContent(slider);
                layOut(platform, row);
                var value = (Label) row.lookup(".title-line > .value");
                assertNotNull(value, platform + " in the title line");
                assertEquals("50 %", value.getText(), platform.name());
                assertTrue(value.getStyleClass().contains(TextRole.BODY.getStyleClass()), platform + " in the title's text");
                assertEquals(row.getTitleLabel().getFont(), value.getFont(), platform.name());
                assertEquals(Nodes.getSceneBounds(text(row)).getMaxX(), Nodes.getSceneBounds(value).getMaxX(), 0.5, platform + " at the end of the title line");

                row.setContent(null);
                assertNull(row.lookup(".title-line"), platform + " title back in the text");
                assertSame(text(row), row.getTitleLabel().getParent(), platform.name());
                assertSame(row.lookup(".trailing"), value.getParent(), platform + " at the trailing end");
                assertTrue(value.getStyleClass().contains(TextRole.VALUE.getStyleClass()), platform + " in the value's text");
                assertFalse(value.getStyleClass().contains(TextRole.BODY.getStyleClass()), platform.name());

                row.setContent(slider);
                var tag = new Tag(Tag.Kind.MUTED, "Muted");
                row.setTrailing(tag);
                assertNull(row.lookup(".title-line"), platform + " a trailing node wins");
                assertNull(value.getParent(), platform.name());
                assertSame(row.lookup(".trailing"), tag.getParent(), platform.name());
                row.setTrailing(null);
                assertSame(row.lookup(".title-line"), value.getParent(), platform + " back in the title line");
            });
        }
    }

    // A message row as in an inbox. The time is at the end of the line with the sender, the sender and the subject have
    // one line each, and the leading avatar is at the top.
    @FxTest
    public void messageTimeOnTheTitleLine() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var row = message(chars(60));
                row.setTitle(chars(50));
                row.setSubtitle(chars(70));
                var avatar = new Avatar("Calibration jig");
                row.setLeading(avatar);
                layOut(platform, row);
                var value = (Label) row.lookup(".title-line > .value");
                assertNotNull(value, platform + " in the title line");
                assertTrue(value.getStyleClass().contains(TextRole.SUBHEADLINE.getStyleClass()), platform + " in the subtitle's text");
                var title = Nodes.getSceneBounds(row.getTitleLabel());
                assertEquals(Nodes.getSceneBounds(row.lookup(".title-line")).getMaxX(), Nodes.getSceneBounds(value).getMaxX(), 0.5, platform + " at the end of the title line");
                assertTrue(Nodes.getSceneBounds(value).getMinX() >= title.getMaxX(), platform + " after the sender");
                assertTrue(Nodes.getSceneBounds(value).getMinY() >= title.getMinY() && Nodes.getSceneBounds(value).getMaxY() <= title.getMaxY(),
                        platform + " within the sender's line");
                assertTrue(Nodes.getSceneBounds(value).getMaxY() <= Nodes.getSceneBounds(row.getSubtitleLabel()).getMinY(), platform + " above the subject");
                assertTrue(shown(row.getTitleLabel()).endsWith("..."), platform + " the sender on one line");
                assertTrue(shown(row.getSubtitleLabel()).endsWith("..."), platform + " the subject on one line");
                assertEquals(Nodes.getSceneBounds(row.getTitleLabel()).getMinY(), Nodes.getSceneBounds(avatar).getMinY(), 1, platform + " the avatar at the top");
                assertEquals(Set.of(PseudoClass.getPseudoClass("three-line")), lines(row), platform.name());

                row.setPreview("");
                assertNull(row.lookup(".title-line"), platform + " no preview, the value at the trailing end");
                assertTrue(row.getTitleLabel().isWrapText(), platform + " the title wraps again");
            });
        }
    }

    // the preview ends in an ellipsis after two lines, a short one takes one
    @FxTest
    public void messagePreviewClampsAtTwoLines() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var full = message(chars(90) + " " + chars(90) + " " + chars(90));
                var brief = message("Fixes the current limit.");
                layOut(platform, full, brief);
                var preview = full.getPreviewLabel();
                double line = brief.getPreviewLabel().getHeight();
                assertFalse(shown(brief.getPreviewLabel()).endsWith("..."), platform + " one line");
                assertEquals(2 * line, preview.getHeight(), 1, platform + " two lines");
                assertTrue(shown(preview).endsWith("..."), platform + " " + shown(preview));
                assertEquals(2 * line, preview.lookup(".text").getLayoutBounds().getHeight(), 1,
                        platform + " shows both lines: " + shown(preview));
                assertTrue(full.getHeight() > brief.getHeight(), platform + " the row grows by the second line");
            });
        }
    }

    // a dot before the sender on iOS as in Mail, and a bold sender on Android as in Gmail
    @FxTest
    public void unreadMessage() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var read = message("Short");
                var unread = message("Short");
                unread.setUnread(true);
                layOut(platform, read, unread);
                assertNull(read.lookup(".unread-dot"), platform + " none until unread");
                var dot = unread.lookup(".unread-dot");
                var title = Nodes.getSceneBounds(unread.getTitleLabel());
                if (platform.isIos()) {
                    assertTrue(dot.isVisible(), platform.name());
                    var bounds = Nodes.getSceneBounds(dot);
                    assertTrue(bounds.getWidth() > 0, platform.name());
                    assertTrue(bounds.getMinX() >= Nodes.getSceneBounds(unread).getMinX() && bounds.getMaxX() <= Nodes.getSceneBounds(text(unread)).getMinX(),
                            platform + " in the start padding");
                    assertEquals(title.getCenterY(), bounds.getCenterY(), 1, platform + " on the sender's line");
                } else {
                    assertFalse(dot.isVisible(), platform.name());
                    assertNotEquals(read.getTitleLabel().getFont(), unread.getTitleLabel().getFont(), platform + " bold");
                }
                unread.setUnread(false);
                unread.getParent().applyCss();
                assertFalse(dot.isVisible(), platform + " read again");
                assertEquals(read.getTitleLabel().getFont(), unread.getTitleLabel().getFont(), platform.name());
            });
        }
    }

    // VoiceOver in Mail and TalkBack in Gmail say Unread before the sender
    @FxTest
    public void unreadMessageIsSpoken() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = message("Short");
            var said = row.queryAccessibleAttribute(AccessibleAttribute.TEXT);
            row.setUnread(true);
            var unread = (String) row.queryAccessibleAttribute(AccessibleAttribute.TEXT);
            assertTrue(unread.startsWith(Messages.get("unread") + ", "), unread);
            row.setUnread(false);
            assertEquals(said, row.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            var own = message("Short");
            own.setAccessibleText("Mail from Ann");
            own.setUnread(true);
            assertEquals("Mail from Ann", own.queryAccessibleAttribute(AccessibleAttribute.TEXT));
        });
    }

    // A press or drag on a slider in a tappable row only reaches the slider, same as for a button. The row shows no
    // highlight or ripple and does not fire.
    @FxTest
    public void sliderInATappableRow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var actions = new AtomicInteger();
                var content = row("Volume", "Of the alerts");
                var below = new Slider(0, 100, 50);
                content.setContent(below);
                var trailing = row("Balance", null);
                var beside = new Slider(0, 100, 50);
                beside.setPrefWidth(150);
                trailing.setTrailing(beside);
                for (var row : List.of(content, trailing)) {
                    row.setOnAction(event -> actions.incrementAndGet());
                }
                layOut(platform, content, trailing);
                for (var row : List.of(content, trailing)) {
                    var slider = row == content ? below : beside;
                    var thumb = slider.lookup(".thumb");
                    double x = thumb.getLayoutBounds().getWidth() / 2;
                    double y = thumb.getLayoutBounds().getHeight() / 2;
                    thumb.fireEvent(mouse(thumb, MouseEvent.MOUSE_PRESSED, x, y));
                    assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), platform + " " + row.getTitle());
                    assertEquals(0, ((Circle) row.lookup(".wave")).getOpacity(), platform + " " + row.getTitle());
                    thumb.fireEvent(mouse(thumb, MouseEvent.MOUSE_RELEASED, x, y));
                    assertEquals(0, actions.get(), platform + " " + row.getTitle() + " a tap on the thumb");

                    thumb.fireEvent(mouse(thumb, MouseEvent.MOUSE_PRESSED, x, y));
                    thumb.fireEvent(mouse(thumb, MouseEvent.MOUSE_DRAGGED, x + 30, y));
                    assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), platform + " " + row.getTitle());
                    thumb.fireEvent(mouse(thumb, MouseEvent.MOUSE_RELEASED, x + 30, y));
                    assertTrue(slider.getValue() > 50, platform + " " + row.getTitle() + " " + slider.getValue());
                    assertEquals(0, actions.get(), platform + " " + row.getTitle() + " a drag");
                }
                tap(content, 2);
                assertEquals(1, actions.get(), platform + " the row beside its slider");
            });
        }
    }

    @FxTest
    public void accessories() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                boolean ios = platform.isIos();
                var none = row("None", null);
                var disclosure = row("Disclosure", null);
                disclosure.setAccessory(ListItem.Accessory.DISCLOSURE);
                var checkmark = row("Checkmark", null);
                checkmark.setAccessory(ListItem.Accessory.CHECKMARK);
                layOut(platform, none, disclosure, checkmark);
                assertNull(accessory(none).lookup(".icon"), platform.name());
                assertFalse(accessory(none).isManaged(), platform.name());
                assertEquals(ios, accessory(disclosure).isVisible(), platform.name() + " chevron only on iOS");
                assertEquals(ios, accessory(disclosure).isManaged(), platform.name() + " no space for it on Android");
                assertNotNull(accessory(disclosure).lookup(".icon-chevron"), platform.name());
                assertTrue(accessory(checkmark).isVisible(), platform.name());
                assertNotNull(accessory(checkmark).lookup(".icon-check"), platform.name());
                assertEquals(ListItem.Accessory.CHECKMARK, checkmark.getAccessory());

                // the text runs to the padding without one
                double end = none.getWidth() - none.getPadding().getRight();
                assertEquals(end, text(none).getBoundsInParent().getMaxX(), 0.5, platform.name());
                assertEquals(end, accessory(checkmark).getBoundsInParent().getMaxX(), 0.5, platform.name());

                checkmark.setAccessory(ListItem.Accessory.NONE);
                assertEquals(ListItem.Accessory.NONE, checkmark.getAccessory());
                assertFalse(accessory(checkmark).isManaged(), platform.name());
            });
        }
    }

    @FxTest
    public void detailIsItsOwnTarget() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var taps = new AtomicInteger();
                var details = new AtomicInteger();
                var row = row("Module", null);
                row.setAccessory(ListItem.Accessory.DETAIL);
                row.useGestures().onTap(taps::incrementAndGet);
                row.setOnDetail(event -> details.incrementAndGet());
                layOut(platform, row);
                var info = accessory(row).lookup(".icon-button");
                assertEquals(platform.isIos() ? 53 : 56, row.getHeight(), 0.5, platform.name() + " keeps the row's height");
                tap(info, 0);
                assertEquals(1, details.get(), platform.name());
                assertEquals(0, taps.get(), platform.name());
                tap(row, 0);
                assertEquals(1, taps.get(), platform.name());
            });
        }
    }

    @FxTest
    public void actionRunsAfterTheTapHandler() {
        FxTestToolkit.runAndWait(() -> {
            var order = new StringBuilder();
            var row = row("Module", null);
            row.useGestures().onTap(() -> order.append("tap "));
            row.setOnAction(event -> order.append("action"));
            layOut(MobileOs.ANDROID, row);
            tap(row, 0);
            assertEquals("tap action", order.toString());
            row.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals("tap actiontap action", order.toString(), "for a screen reader");

            // and the leading node, selection and accessory as properties
            var dot = new Circle(4);
            row.setLeading(dot);
            assertSame(dot, row.leadingProperty().get());
            row.setLeading(null);
            assertNull(dot.getParent());
            row.selectedProperty().set(true);
            assertTrue(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));
            row.accessoryProperty().set(ListItem.Accessory.CHECKMARK);
            assertNotNull(accessory(row).lookup(".icon-check"));
        });
    }

    // a tap on a control in a row does not fire the action of the row, like a UISwitch or a button in a cell
    @FxTest
    public void controlsInTheRowKeepTheirActions() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var actions = new AtomicInteger();
                var on = new Switch();
                var button = new Button("More");
                var more = new IconButton(Icons.MORE, () -> {
                });
                var rows = List.of(row("Wi-Fi", null), row("Camera", null), row("Robot", null));
                rows.get(0).setTrailing(on);
                rows.get(1).setTrailing(button);
                rows.get(2).setTrailing(more);
                for (var row : rows) {
                    row.setOnAction(event -> actions.incrementAndGet());
                }
                layOut(platform, rows.toArray(Node[]::new));
                tap(on, on.getLayoutBounds().getWidth() / 2);
                assertTrue(on.isSelected(), platform.name());
                assertEquals(0, actions.get(), platform.name() + " a tap on the switch");
                on.fire();
                assertEquals(0, actions.get(), platform.name() + " the switch's action");
                tap(button, button.getLayoutBounds().getWidth() / 2);
                assertEquals(0, actions.get(), platform.name() + " a tap on the button");
                tap(more, more.getLayoutBounds().getWidth() / 2);
                assertEquals(0, actions.get(), platform.name() + " a tap on the icon button");
                for (var row : rows) {
                    tap(row.getTitleLabel(), 1);
                }
                assertEquals(3, actions.get(), platform.name() + " a tap on each row's title");
            });
        }
    }

    // A trailing control keeps its width and the title wraps next to it, as in Compose and UIKit. If a single word of
    // the title does not fit next to it, the control moves below the title.
    @FxTest
    public void wideTrailingKeepsItsWidth() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var theme = new ListItem();
                theme.setTitle("Theme");
                theme.setTrailing(new SegmentedControl("Automatic", "Light", "Dark"));
                var wider = new ListItem();
                wider.setTitle("Color scheme");
                wider.setTrailing(new SegmentedControl("System", "Light", "Dark", "High contrast"));
                var wrapped = new ListItem();
                wrapped.setTitle("Appearance of the whole app");
                wrapped.setTrailing(new SegmentedControl("System", "Light", "Dark", "High contrast"));
                var badge = row("A title much too long for one line of the row, which ellipsizes", null);
                badge.setTrailing(new Tag(Tag.Kind.OK, "Beta"));
                layOut(platform, theme, wider, wrapped, badge);
                for (var row : new ListItem[]{theme, wider, wrapped}) {
                    var segments = (SegmentedControl) row.getTrailing();
                    // Android's segments leave no room for "Theme" beside them
                    if (row != theme || platform.isAndroid()) {
                        var titleBounds = row.sceneToLocal(Nodes.getSceneBounds(row.getTitleLabel()));
                        var segmentsBounds = row.sceneToLocal(Nodes.getSceneBounds(segments));
                        String name = platform + " " + row.getTitle();
                        assertEquals(titleBounds.getMinX(), segmentsBounds.getMinX(), 0.5, name + " under a title a word of which does not fit beside");
                        assertTrue(segmentsBounds.getMinY() >= titleBounds.getMaxY() - 0.5, name + " under the title");
                        assertTrue(segmentsBounds.getMaxX() <= row.getWidth() - row.getPadding().getRight() + 0.5, name + " within the row");
                        assertEquals(row.getTitle(), shown(row.getTitleLabel()), name);
                        continue;
                    }
                    assertEquals(393, row.getWidth(), 0.5, platform + " " + row.getTitle() + " within the screen");
                    assertEquals(row.getWidth() - row.getPadding().getRight(),
                            row.sceneToLocal(Nodes.getSceneBounds(segments)).getMaxX(), 0.5, platform.name());
                    var title = row.getTitleLabel();
                    var titleBounds = row.sceneToLocal(Nodes.getSceneBounds(title));
                    double room = segments.getParent().getBoundsInParent().getMaxX() - titleBounds.getMinX() - row.getSpacing();
                    boolean fits = segments.prefWidth(-1) <= room;
                    String name = platform + " " + row.getTitle();
                    assertEquals(Math.min(segments.prefWidth(-1), room), segments.getLayoutBounds().getWidth(), 1, name);
                    assertTrue(titleBounds.getMaxX() <= segments.getParent().getBoundsInParent().getMinX(), name + " beside the trailing");
                    if (fits) {
                        for (var segment : segments.getSegments()) {
                            assertEquals(segment.getText(), ((Text) segment.lookup(".text")).getText(), name);
                        }
                        assertEquals(title.getText(), shown(title), name);
                        assertTrue(title.getHeight() >= title.prefHeight(title.getWidth()) - 0.5, name + " all its lines");
                    }
                }
                assertTrue(badge.getTrailing().getLayoutBounds().getWidth() >= badge.getTrailing().prefWidth(-1),
                        platform + " a tag keeps its width beside a long title");
            });
        }
    }

    // The title wraps so that a trailing control can show its full text. Without it, a text size of 1.3 on Android cut
    // the segments to "W...".
    @FxTest
    public void trailingControlKeepsItsTextAtALargerTextSize() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var segments = new SegmentedControl("Day", "Week", "Month");
            var row = ListItem.control("A long title beside a segmented control at the end", segments);
            var root = new VBox(row);
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 1.3));
            root.applyCss();
            root.layout();
            for (var segment : segments.getSegments()) {
                assertEquals(segment.getText(), ((Text) segment.lookup(".text")).getText());
            }
            var title = row.getTitleLabel();
            assertEquals(title.getText(), shown(title));
            assertTrue(title.getHeight() >= title.prefHeight(title.getWidth()) - 0.5, "all its lines");
        });
    }

    // A control moves below the text if a word of the title does not fit next to it. Otherwise a text size of 2.0
    // breaks the word ("Destructiv/e").
    @FxTest
    public void controlGoesUnderATitleWhoseWordsDoNotFitBeside() throws Exception {
        for (double scale : new double[]{1.0, 2.0}) {
            FxTestToolkit.runAndWait(() -> {
                var button = new Button("Destructive");
                var row = ListItem.control("Destructive", button);
                layOut(MobileOs.ANDROID, scale, 360, row);
                var title = row.getTitleLabel();
                var textBounds = text(row).getBoundsInParent();
                var buttonBounds = row.sceneToLocal(Nodes.getSceneBounds(button));
                String name = "at " + scale;
                assertEquals(title.getText(), shown(title), name);
                assertEquals(title.prefHeight(-1), title.getHeight(), 0.5, name + " one line");
                if (scale == 1.0) {
                    assertTrue(buttonBounds.getMinX() >= textBounds.getMaxX(), name + " beside");
                } else {
                    assertEquals(8, buttonBounds.getMinY() - textBounds.getMaxY(), 0.5, name + " under the text at the content gap");
                    assertEquals(textBounds.getMinX(), buttonBounds.getMinX(), 0.5, name + " at the text's start");
                    assertEquals(row.prefHeight(row.getWidth()), row.getHeight(), 0.5, name);
                }
            });
        }
    }

    // a switch stays beside a long title, which wraps between its words
    @FxTest
    public void switchStaysBesideALongTitle() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var on = new Switch();
            var row = ListItem.control("Keep the screen on while the phone is charging", on);
            layOut(MobileOs.ANDROID, 2.0, 393, row);
            var title = row.getTitleLabel();
            var titleBounds = row.sceneToLocal(Nodes.getSceneBounds(title));
            assertTrue(row.sceneToLocal(Nodes.getSceneBounds(on)).getMinX() >= titleBounds.getMaxX(), "beside");
            assertTrue(title.getHeight() >= 3 * title.prefHeight(-1) - 0.5, "three lines " + title.getHeight());
            var word = new Text();
            word.setFont(title.getFont());
            for (String text : title.getText().split(" ")) {
                word.setText(text);
                assertTrue(word.getLayoutBounds().getWidth() <= title.getWidth(), text + " in one line");
            }
        });
    }

    // the range row of the sampler keeps the segments beside the title
    @FxTest
    public void segmentsStayBesideAShortTitle() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var segments = new SegmentedControl("Day", "Week", "Month");
                var row = ListItem.control("Range", segments);
                layOut(platform, 1.0, 393, row);
                var titleBounds = row.sceneToLocal(Nodes.getSceneBounds(row.getTitleLabel()));
                var segmentsBounds = row.sceneToLocal(Nodes.getSceneBounds(segments));
                assertTrue(segmentsBounds.getMinX() >= titleBounds.getMaxX(), platform + " beside");
                assertEquals(titleBounds.getCenterY(), segmentsBounds.getCenterY(), 1, platform + " on the title's line");
            });
        }
    }

    // the trailing node must not be moved after HBox placed it, because that requests another layout in every pulse
    @FxTest
    public void trailingNodeIsNotMovedAfterTheLayout() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var time = row("Ada Lovelace", "A subtitle longer than the row, which ends in an ellipsis before the time");
                time.setTrailing(new Label("9:41"));
                var wider = new ListItem();
                wider.setTitle("Color scheme");
                wider.setTrailing(new SegmentedControl("System", "Light", "Dark", "High contrast"));
                var stacked = ListItem.control("Configuration", new SegmentedControl("System", "Light", "Dark", "High contrast"));
                layOut(platform, time, wider, stacked);
                // past the first pass, which moves every node from where it was created
                time.getParent().layout();
                assertTrue(stacked.getTrailing().getLocalToSceneTransform().getTy() >= Nodes.getSceneBounds(text(stacked)).getMaxY() - 0.5,
                        platform + " stacked");
                for (var row : List.of(time, wider, stacked)) {
                    assertFalse(row.isNeedsLayout(), platform + " " + row.getTitle());
                }
            });
        }
    }

    // a row from its title and subtitle, a disclosure row has the chevron and runs its action
    @FxTest
    public void disclosureRow() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new ListItem("Module", "Connected");
            assertEquals("Module", plain.getTitle());
            assertEquals("Connected", plain.getSubtitle());
            assertNull(new ListItem("Module").getSubtitle());

            var opened = new AtomicInteger();
            var row = ListItem.disclosure("Attributions", opened::incrementAndGet);
            assertEquals("Attributions", row.getTitle());
            assertEquals(ListItem.Accessory.DISCLOSURE, row.getAccessory());
            layOut(MobileOs.IOS, row);
            tap(row, 0);
            assertEquals(1, opened.get());
            row.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(2, opened.get(), "for a screen reader");
            assertEquals("Units", ListItem.disclosure("Network", "Units", opened::incrementAndGet).getSubtitle());
        });
    }

    // a control row has its node at the trailing end, a toggle row a switch bound both ways
    @FxTest
    public void controlAndToggleRows() {
        FxTestToolkit.runAndWait(() -> {
            var tag = new Tag(Tag.Kind.OK, "OK");
            var control = ListItem.control("Shoulder", "Connected", tag);
            assertEquals("Shoulder", control.getTitle());
            assertEquals("Connected", control.getSubtitle());
            assertSame(tag, control.getTrailing());
            assertNull(control.getOnAction());

            var on = new SimpleBooleanProperty(true);
            var toggle = ListItem.toggle("Wi-Fi", on);
            assertNull(toggle.getSubtitle());
            var button = (Switch) toggle.getTrailing();
            assertTrue(button.isSelected());
            on.set(false);
            assertFalse(button.isSelected());
            button.setSelected(true);
            assertTrue(on.get());
            assertEquals("Units", ListItem.toggle("Metric", "Units", on).getSubtitle());
        });
    }

    // a tap anywhere on an Android toggle row presses the row and flips the switch once, as in the Samsung settings
    @FxTest
    public void androidToggleRowFlipsOnTheTitle() {
        FxTestToolkit.runAndWait(() -> {
            var on = new SimpleBooleanProperty(false);
            var row = ListItem.toggle("Wi-Fi", on);
            layOut(MobileOs.ANDROID, row);
            press(row.getTitleLabel());
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE));
            release(row.getTitleLabel());
            assertTrue(on.get(), "a tap on the title");
            var button = row.getTrailing();
            tap(button, button.getLayoutBounds().getWidth() / 2);
            assertFalse(on.get(), "a tap on the switch flips it once");
            row.executeAccessibleAction(AccessibleAction.FIRE);
            assertTrue(on.get(), "a screen reader's FIRE once");
            assertEquals(AccessibleRole.TOGGLE_BUTTON, row.queryAccessibleAttribute(AccessibleAttribute.ROLE));
        });
    }

    // A handler of the app replaces the flip. The row flips again once the handler is removed.
    @FxTest
    public void androidToggleRowFlipsAgainWithoutTheAppsHandler() {
        FxTestToolkit.runAndWait(() -> {
            var on = new SimpleBooleanProperty(false);
            var row = ListItem.toggle("Wi-Fi", on);
            layOut(MobileOs.ANDROID, row);
            var taps = new AtomicInteger();
            row.setOnAction(event -> taps.incrementAndGet());
            tap(row.getTitleLabel(), 1);
            assertFalse(on.get(), "the app's handler alone");
            assertEquals(1, taps.get());
            row.setOnAction(null);
            tap(row.getTitleLabel(), 1);
            assertTrue(on.get(), "the row's own flip");
        });
    }

    // only the switch of an iOS toggle row reacts, as in Settings
    @FxTest
    public void iosToggleRowFlipsOnTheSwitch() {
        FxTestToolkit.runAndWait(() -> {
            var on = new SimpleBooleanProperty(false);
            var row = ListItem.toggle("Wi-Fi", on);
            layOut(MobileOs.IOS, row);
            press(row.getTitleLabel());
            assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE));
            release(row.getTitleLabel());
            assertFalse(on.get(), "a tap on the title");
            var button = row.getTrailing();
            tap(button, button.getLayoutBounds().getWidth() / 2);
            assertTrue(on.get(), "a tap on the switch");
            row.executeAccessibleAction(AccessibleAction.FIRE);
            assertFalse(on.get(), "a screen reader's FIRE once");
        });
    }

    // the title and the subtitle wrap as on both platforms, a row set to one line keeps the ellipsis
    @FxTest
    public void titleAndSubtitleWrap() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var plain = row("Title", "Subtitle");
                var wrapped = row(chars(90), chars(90));
                var oneLine = row(chars(90), chars(90));
                oneLine.getTitleLabel().setWrapText(false);
                oneLine.getSubtitleLabel().setWrapText(false);
                layOut(platform, plain, wrapped, oneLine);
                for (var label : List.of(wrapped.getTitleLabel(), wrapped.getSubtitleLabel())) {
                    assertFalse(shown(label).contains("..."), platform + " " + shown(label));
                    assertTrue(label.getHeight() >= label.prefHeight(label.getWidth()) - 0.5, platform + " all its lines");
                }
                assertTrue(wrapped.getHeight() > plain.getHeight(), platform + " a taller row");
                assertTrue(shown(oneLine.getTitleLabel()).endsWith("..."), platform + " " + shown(oneLine.getTitleLabel()));
                assertTrue(shown(oneLine.getSubtitleLabel()).endsWith("..."), platform.name());
                assertEquals(plain.getHeight(), oneLine.getHeight(), 0.5, platform + " one line each");
            });
        }
    }

    // a row is tappable while it has a handler: no highlight and no button role without one
    @FxTest
    public void tappableWithHandler() {
        FxTestToolkit.runAndWait(() -> {
            var row = row("Module", null);
            layOut(MobileOs.IOS, row);
            press(row);
            assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), "plain");
            release(row);
            assertNotEquals(AccessibleRole.BUTTON, row.queryAccessibleAttribute(AccessibleAttribute.ROLE));

            row.setOnAction(event -> {
            });
            press(row);
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), "with a handler");
            release(row);
            assertEquals(AccessibleRole.BUTTON, row.queryAccessibleAttribute(AccessibleAttribute.ROLE));

            row.setOnAction(null);
            press(row);
            assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), "without it again");
            release(row);
            assertEquals(AccessibleRole.PARENT, row.queryAccessibleAttribute(AccessibleAttribute.ROLE), "as a plain row");

            row.useGestures();
            press(row);
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), "with its gestures used");
            release(row);
        });
    }

    // A value shows as a label at the end of the row. A trailing node replaces it until the node is removed, and an
    // empty value shows nothing.
    @FxTest
    public void valueAtTheEnd() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = new ListItem();
            row.setTitle("Version");
            row.setValue("1.0 (12)");
            layOut(MobileOs.IOS, row);
            var value = (Label) trailing(row).lookup(".value");
            assertEquals("1.0 (12)", value.getText());
            assertTrue(value.getStyleClass().contains(TextRole.VALUE.getStyleClass()));
            assertTrue(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("value")));
            assertNull(row.getTrailing());

            var on = new Switch();
            row.setTrailing(on);
            assertSame(on, trailing(row).getChildrenUnmodifiable().getFirst());
            assertNull(value.getParent());
            assertFalse(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("value")));

            row.setTrailing(null);
            assertSame(value, trailing(row).getChildrenUnmodifiable().getFirst());
            row.valueProperty().set("");
            assertFalse(trailing(row).isManaged());
            assertFalse(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("value")));
        });
    }

    // Like a valueCell in UIKit on a 393 pt screen: there is no ellipsis, and the value goes under the title if they do
    // not fit next to each other. The measured heights are 53, 75.7, 97.7, and 119.7 pt for one to four lines of 22 pt.
    // The System font of JavaFX has a different line height, so the test converts the heights to 22 pt lines. On
    // Android the value stays next to the title, which wraps.
    @FxTest
    public void valueUnderALongTitle() throws Exception {
        int[][] chars = {{10, 10}, {30, 30}, {60, 60}, {5, 60}, {60, 5}};
        double[] measured = {53, 75.7, 119.7, 97.7, 97.7};
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var rows = new ListItem[chars.length];
                for (int i = 0; i < rows.length; i++) {
                    rows[i] = new ListItem();
                    rows[i].setTitle(chars(chars[i][0]));
                    rows[i].setTrailing(new Label(chars(chars[i][1])));
                }
                layOut(platform, rows);
                rows[0].getParent().layout();
                double line = rows[0].getTitleLabel().getHeight();
                for (int i = 0; i < rows.length; i++) {
                    var row = rows[i];
                    String name = platform + " " + chars[i][0] + "/" + chars[i][1];
                    var title = row.getTitleLabel();
                    var value = (Label) row.getTrailing();
                    var titleBounds = row.sceneToLocal(Nodes.getSceneBounds(title));
                    var valueBounds = row.sceneToLocal(Nodes.getSceneBounds(value));
                    assertFalse(row.isNeedsLayout(), name + " at rest");
                    if (platform.isAndroid()) {
                        assertTrue(row.getHeight() >= 56 - 0.5, name);
                        assertFalse(shown(title).contains("..."), name + " " + shown(title));
                        assertTrue(valueBounds.getMinX() > titleBounds.getMaxX(), name + " beside");
                        continue;
                    }
                    for (var label : List.of(title, value)) {
                        assertFalse(shown(label).contains("..."), name + " " + shown(label));
                        assertTrue(label.getHeight() >= label.prefHeight(label.getWidth()) - 0.5, name + " all its lines");
                    }
                    assertEquals(measured[i], 53 + (row.getHeight() - 53) / line * 22, 1, name + " " + row.getHeight());
                    if (i == 0) {
                        assertEquals(titleBounds.getMinY(), valueBounds.getMinY(), 0.5, name + " side by side");
                        assertEquals(row.getWidth() - row.getPadding().getRight(), valueBounds.getMaxX(), 0.5, name);
                    } else {
                        assertEquals(titleBounds.getMinX(), valueBounds.getMinX(), 0.5, name + " under the title");
                        assertTrue(valueBounds.getMinY() >= titleBounds.getMaxY() - 0.5, name + " under the title");
                    }
                }
            });
        }
    }

    // UIKit's valueCell "Bluetooth" / "On" in one line at Large and the value under the title at AX3 (Body 40 pt)
    @FxTest
    public void iosValueUnderTheTitleFromAx3() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = new ListItem();
            row.setTitle("Bluetooth");
            row.setValue("On");
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            layOut(MobileOs.IOS, 1, 1200, row);
            var title = row.getTitleLabel();
            var value = row.lookup(".value");
            assertEquals(Nodes.getSceneBounds(title).getMinY(), Nodes.getSceneBounds(value).getMinY(), 0.5, "side by side at Large");
            double large = row.getHeight();

            title.setStyle("-fx-font-size: 44px");
            row.getParent().applyCss();
            row.getParent().layout();
            assertTrue(Nodes.getSceneBounds(value).getMinX() > Nodes.getSceneBounds(title).getMaxX(), "side by side at Large with a 44 px title");
            title.setStyle(null);

            var host = FakeHost.install();
            try {
                host.setFontScale(40 / 17.);
                row.getScene().setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 40 / 17.));
                row.getParent().applyCss();
                row.getParent().layout();
                assertEquals(40, title.getFont().getSize(), 0.01);
                assertTrue(Nodes.getSceneBounds(value).getMinY() >= Nodes.getSceneBounds(title).getMaxY() - 0.5, "under the title at AX3");
                assertEquals(Nodes.getSceneBounds(title).getMinX(), Nodes.getSceneBounds(value).getMinX(), 0.5, "under the title at AX3");
                assertTrue(row.getHeight() > large, row.getHeight() + " " + large);
            } finally {
                host.close();
            }
        });
    }

    @FxTest
    public void separators() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                boolean ios = platform.isIos();
                var plain = row("Plain", "Without an icon");
                var icon = row("Icon", "With a leading icon");
                icon.setLeading(Icons.SEARCH.create());
                var listed = row("Listed", null);
                var dividers = new VBox(listed);
                dividers.getStyleClass().add("dividers");
                layOut(platform, plain, icon, dividers);
                for (var row : new ListItem[]{plain, icon}) {
                    var divider = divider(row);
                    assertEquals(ios, divider.isVisible(), platform.name() + " no dividers by default on Android");
                    assertEquals(text(row).getLayoutX(), divider.getLayoutX(), 0.5, platform.name() + " under the text");
                    assertEquals(row.getWidth(), divider.getBoundsInParent().getMaxX(), 0.5, platform.name());
                    assertEquals(row.getHeight(), divider.getBoundsInParent().getMaxY(), 0.5, platform.name());
                    assertEquals(1, divider.getHeight(), platform.name());
                    var line = divider.getBackground().getFills().get(0).getInsets();
                    assertEquals(ios ? 16 : 0, line.getRight(), platform.name() + " the line ends at the trailing margin on iOS");
                    assertEquals(0, line.getLeft(), platform.name());
                }
                assertEquals(16, divider(plain).getLayoutX(), 0.5, platform.name());
                assertTrue(divider(icon).getLayoutX() > 16 + 24, platform.name() + " not under the icon");
                assertTrue(divider(listed).isVisible(), platform.name() + " the style class dividers");
            });
        }
    }

    // the title of a UITableViewCell is Body in the regular weight
    @FxTest
    public void iosTitleIsRegular() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = row("Row", "A subtitle");
            layOut(MobileOs.IOS, row);
            assertEquals(17, row.getTitleLabel().getFont().getSize());
            assertFalse(row.getTitleLabel().getFont().getStyle().toLowerCase().contains("bold"), row.getTitleLabel().getFont().toString());
            assertEquals(15, row.getSubtitleLabel().getFont().getSize());
        });
    }

    // the headline of a Material 3 list item is Body Large in the regular weight
    @FxTest
    public void androidTitleIsRegular() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = row("Row", "A subtitle");
            layOut(MobileOs.ANDROID, row);
            assertEquals(16, row.getTitleLabel().getFont().getSize());
            assertFalse(row.getTitleLabel().getFont().getStyle().toLowerCase().contains("bold"), row.getTitleLabel().getFont().toString());
            assertEquals(14, row.getSubtitleLabel().getFont().getSize());
        });
    }

    // the trailing text has the size and color of the subtitle
    @FxTest
    public void androidValueIsSecondary() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = row("Version", "A subtitle");
            row.setValue("1.0 (12)");
            layOut(MobileOs.ANDROID, row);
            var value = (Label) trailing(row).lookup(".value");
            assertEquals(row.getSubtitleLabel().getTextFill(), value.getTextFill());
            assertNotEquals(row.getTitleLabel().getTextFill(), value.getTextFill());
            assertEquals(14, value.getFont().getSize());
        });
    }

    // iOS: like the section header in a plain UITableView, Headline in a 28 pt band. The first header on a page has
    // extra space above. Android: like the list subheader in Material, Title Small in Medium in a 48 dp band.
    @FxTest
    public void listHeader() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                boolean ios = platform.isIos();
                var header = new ListSection("Accessories");
                header.setSticky(true);
                header.setSticky(false);
                assertEquals(List.of("label", "list-header"), header.getStyleClass(), platform.name());
                layOut(platform, header);
                assertEquals(ios ? 28 : 48, header.getHeight() - header.snappedTopInset(), platform.name());
                assertEquals(16, header.lookup(".text").getBoundsInParent().getMinX(), 0.5, platform.name());
                assertEquals(ios ? 17 : 14, header.getFont().getSize(), platform.name());
                assertEquals(ios, header.getFont().getStyle().toLowerCase().contains("bold"), platform + " " + header.getFont());
            });
        }
    }

    // a row checked in a selection mode is tinted like a selected row
    @FxTest
    public void checkedRowIsTinted() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var row = row("Row", null);
                var selected = row("Selected", null);
                selected.setSelected(true);
                var checked = row("Checked", null);
                checked.setChecked(true);
                assertTrue(checked.getPseudoClassStates().contains(PseudoClass.getPseudoClass("checked")), platform.name());
                layOut(platform, row, selected, checked);
                assertNotEquals(fill(row.getBackground()), fill(selected.getBackground()), platform.name());
                assertEquals(fill(selected.getBackground()), fill(checked.getBackground()), platform.name());
                assertEquals(selected.getTitleLabel().getTextFill(), checked.getTitleLabel().getTextFill(), platform.name());

                checked.setChecked(false);
                assertFalse(checked.getPseudoClassStates().contains(PseudoClass.getPseudoClass("checked")), platform.name());
            });
        }
    }

    // A checkable row starts with the mark of the platform, followed by the leading node of the app. A tap toggles
    // checked.
    @FxTest
    public void checkableRowShowsTheMark() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var plain = row("Plain", null);
                var row = row("Checkable", null);
                var icon = new Circle(4);
                row.setLeading(icon);
                row.setCheckable(true);
                layOut(platform, plain, row);
                assertNull(plain.lookup(".selection-mark"), platform + " none unless checkable");
                var mark = row.lookup(".selection-mark");
                assertTrue(mark.isVisible(), platform.name());
                assertTrue(mark.isMouseTransparent(), platform.name());
                assertFalse(mark.isFocusTraversable(), platform.name());
                assertTrue(Nodes.getSceneBounds(mark).getMaxX() <= Nodes.getSceneBounds(icon).getMinX(), platform + " the app's icon after the mark");
                assertTrue(Nodes.getSceneBounds(icon).getMaxX() <= Nodes.getSceneBounds(row.getTitleLabel()).getMinX(), platform.name());

                var checked = PseudoClass.getPseudoClass("checked");
                tap(row, row.getWidth() / 2);
                assertTrue(row.isChecked(), platform.name());
                assertTrue(row.getPseudoClassStates().contains(checked), platform.name());
                assertTrue(mark.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")), platform + " the mark shows it");
                assertEquals(AccessibleRole.CHECK_BOX, row.queryAccessibleAttribute(AccessibleAttribute.ROLE), platform.name());
                assertEquals(Boolean.TRUE, row.queryAccessibleAttribute(AccessibleAttribute.SELECTED), platform.name());
                tap(row, row.getWidth() / 2);
                assertFalse(row.isChecked(), platform.name());
                assertFalse(row.getPseudoClassStates().contains(checked), platform.name());
                row.executeAccessibleAction(AccessibleAction.FIRE);
                assertTrue(row.isChecked(), platform + " for a screen reader");

                row.setCheckable(false);
                row.layout();
                assertFalse(mark.isVisible(), platform.name());
                assertFalse(mark.isManaged(), platform.name());
                tap(row, row.getWidth() / 2);
                assertTrue(row.isChecked(), platform + " a tap no longer toggles");
            });
        }
    }

    @FxTest
    public void iosHighlight() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = row("Row", null);
            row.setOnAction(event -> {
            });
            var selected = row("Selected", null);
            selected.setSelected(true);
            layOut(MobileOs.IOS, row, selected);
            var rest = fill(row.getBackground());
            press(row);
            row.applyCss();
            assertNotEquals(rest, fill(row.getBackground()));
            assertEquals(fill(selected.getBackground()), fill(row.getBackground()), "systemGray4 as the selection");
            assertFalse(row.lookup(".ripple").isVisible());
            release(row);
            row.applyCss();
            assertEquals(rest, fill(row.getBackground()));
        });
    }

    // The highlight fades after a release, same as a deselect in UITableView. A scroll that takes over the press
    // removes it immediately.
    @FxTest
    public void iosHighlightFadesUnlessCanceled() throws Exception {
        var row = row("Row", null);
        row.setOnAction(event -> {
        });
        FxTestToolkit.showScene(() -> {
            // under a root, which takes :canceled back after the pass that saw it
            var scene = new Scene(new MobileRoot(new VBox(row)), 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 600);
        FxTestToolkit.waitForEvents();
        var rest = FxTestToolkit.runAndWait(() -> fill(row.getBackground()));
        FxTestToolkit.runAndWait(() -> {
            press(row);
            row.applyCss();
            assertNotEquals(rest, fill(row.getBackground()), "highlighted");
            release(row);
            row.applyCss();
            assertNotEquals(rest, fill(row.getBackground()), "fades after a release");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> rest.equals(fill(row.getBackground()))));

        FxTestToolkit.runAndWait(() -> {
            press(row);
            row.applyCss();
            assertNotEquals(rest, fill(row.getBackground()), "highlighted");
            Event.fireEvent(row, new Event(Gestures.CANCELED));
            assertTrue(row.getPseudoClassStates().contains(CANCELED), "for the next CSS pass");
            row.applyCss();
            assertEquals(rest, fill(row.getBackground()), "gone with the cancel");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !row.getPseudoClassStates().contains(CANCELED)));
        assertEquals(rest, FxTestToolkit.runAndWait(() -> fill(row.getBackground())), "and stays gone");

        // the finger moves sideways past the slop, before a scroll takes over
        FxTestToolkit.runAndWait(() -> {
            press(row);
            row.applyCss();
            row.fireEvent(mouse(row, MouseEvent.MOUSE_DRAGGED, 10 + 2 * Gestures.TOUCH_SLOP, 10));
            assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE));
            row.applyCss();
            assertEquals(rest, fill(row.getBackground()), "gone as it leaves the slop");
            Event.fireEvent(row, new Event(Gestures.CANCELED));
            row.applyCss();
            assertEquals(rest, fill(row.getBackground()), "and with the cancel after it");
            release(row);
        });

        // the next release fades again
        FxTestToolkit.runAndWait(() -> {
            press(row);
            row.applyCss();
            release(row);
            row.applyCss();
            assertNotEquals(rest, fill(row.getBackground()), "fades after a release");
        });
    }

    // a row whose press a scroll took fades a later deselect like its neighbors, not at once
    @FxTest
    public void iosDeselectFadesAfterCancel() throws Exception {
        var row = row("Row", null);
        var neighbor = row("Neighbor", null);
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new MobileRoot(new VBox(row, neighbor)), 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 600);
        FxTestToolkit.waitForEvents();
        var rest = FxTestToolkit.runAndWait(() -> fill(row.getBackground()));
        FxTestToolkit.runAndWait(() -> {
            press(row);
            row.applyCss();
            Event.fireEvent(row, new Event(Gestures.CANCELED));
            row.applyCss();
            assertEquals(rest, fill(row.getBackground()), "gone with the cancel");
            row.setSelected(true);
            neighbor.setSelected(true);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() ->
                !rest.equals(fill(row.getBackground())) && fill(row.getBackground()).equals(fill(neighbor.getBackground()))));
        FxTestToolkit.runAndWait(() -> {
            row.setSelected(false);
            neighbor.setSelected(false);
            row.getParent().applyCss();
            assertEquals(fill(neighbor.getBackground()), fill(row.getBackground()), "as the neighbor");
            assertNotEquals(rest, fill(row.getBackground()), "fades the deselect");
        });
    }

    @FxTest
    public void androidRipple() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var row = row("Row", "Two lines");
            row.setOnAction(event -> {
            });
            layOut(MobileOs.ANDROID, row);
            var rest = fill(row.getBackground());
            var wave = (Circle) row.lookup(".wave");
            assertTrue(row.lookup(".ripple").isVisible());
            assertEquals(0, wave.getOpacity());
            press(row);
            row.applyCss();
            assertEquals(rest, fill(row.getBackground()), "the ripple instead of a fill");
            assertEquals(1, wave.getOpacity(), "a plain press layer without motion");
            assertTrue(wave.getRadius() >= Math.hypot(row.getWidth(), row.getHeight()) / 2);
            release(row);
            assertEquals(0, wave.getOpacity());
        });
    }

    @FxTest
    public void tapsSurviveJitter() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var taps = new AtomicInteger();
                var row = row("Row", "A subtitle");
                row.useGestures().onTap(taps::incrementAndGet);
                layOut(platform, row);
                double x = row.getWidth() / 2;
                double y = row.getHeight() / 2;
                row.fireEvent(mouse(row, MouseEvent.MOUSE_PRESSED, x, y));
                row.fireEvent(mouse(row, MouseEvent.MOUSE_DRAGGED, x + 5, y - 5));
                row.fireEvent(mouse(row, MouseEvent.MOUSE_RELEASED, x + 5, y - 5));
                assertEquals(1, taps.get(), platform.name() + " within the touch slop");
                row.fireEvent(mouse(row, MouseEvent.MOUSE_PRESSED, x, y));
                row.fireEvent(mouse(row, MouseEvent.MOUSE_DRAGGED, x, y + 20));
                row.fireEvent(mouse(row, MouseEvent.MOUSE_RELEASED, x, y + 20));
                assertEquals(1, taps.get(), platform.name() + " a scroll is no tap");
                // near the edge of the row, not only on its text
                tap(row, 2);
                assertEquals(2, taps.get(), platform.name());
            });
        }
    }

    // Like a Picker in a SwiftUI list: the menu opens at the top of the value and ends at its trailing edge. The
    // current choice has a checkmark, and a tap sets the value and closes the menu.
    @FxTest
    public void iosChoiceOpensAMenuAtTheValue() throws Exception {
        var mode = new SimpleObjectProperty<>("Velocity");
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            var row = ListItem.choice("Mode", List.of("Position", "Velocity", "Effort"), String::toUpperCase, mode);
            var root = new MobileRoot(new VBox(row));
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            root.applyCss();
            root.layout();
            assertEquals("VELOCITY", row.getValue());

            row.executeAccessibleAction(AccessibleAction.FIRE);
            var menu = (SceneMenu) root.getLayer(MobileRoot.Layer.MENU).getNodes().get(0);
            root.applyCss();
            root.layout();
            var items = List.copyOf(menu.getCard().lookupAll(".menu-item"));
            assertEquals(List.of(false, true, false), items.stream().map(item -> item.queryAccessibleAttribute(AccessibleAttribute.SELECTED)).toList());
            var value = row.lookup(".value");
            var at = Nodes.getSceneBounds(value);
            var card = Nodes.getSceneBounds(menu.getCard());
            assertEquals(at.getMaxX(), card.getMaxX(), 0.5, "trailing edges aligned");
            assertEquals(at.getMinY(), card.getMinY(), 0.5, "from the value's top");

            items.get(2).executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals("Effort", mode.get());
            assertEquals("EFFORT", row.getValue());
            assertFalse(menu.isShowing());
        });
    }

    // a settings choice on Android is Material's single-choice dialog with radio buttons
    @FxTest
    public void androidChoiceOpensADialog() throws Exception {
        var mode = new SimpleObjectProperty<>("Velocity");
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var row = ListItem.choice("Mode", List.of("Position", "Velocity", "Effort"), String::toUpperCase, mode);
            var root = new MobileRoot(new VBox(row));
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);

            row.executeAccessibleAction(AccessibleAction.FIRE);
            var dialog = (SceneDialog) root.getLayer(MobileRoot.Layer.DIALOG).getNodes().get(0);
            assertEquals("Mode", dialog.getDialogPane().getHeaderText());
            var radios = dialog.lookupAll(".radio-button").stream().map(RadioButton.class::cast).toList();
            assertEquals(List.of("POSITION", "VELOCITY", "EFFORT"), radios.stream().map(RadioButton::getText).toList());
            assertTrue(radios.get(1).isSelected());

            radios.get(2).fire();
            assertEquals("Effort", mode.get());
            assertEquals("EFFORT", row.getValue());
            assertFalse(dialog.isShowing());
            MobileTheme.setPlatform(MobileOs.IOS);
        });
    }

    // on Android a choice in a dialog opens Material's menu below the value. The dialog stays open.
    @FxTest
    public void androidChoiceInADialogOpensAMenu() throws Exception {
        var mode = new SimpleObjectProperty<>("Velocity");
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var row = ListItem.choice("Mode", List.of("Position", "Velocity", "Effort"), String::toUpperCase, mode);
            var page = new VBox();
            var root = new MobileRoot(page);
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var dialog = new SceneDialog("Settings", null, ButtonType.OK);
            dialog.getDialogPane().setContent(row);
            dialog.show(page);
            root.applyCss();
            root.layout();

            row.executeAccessibleAction(AccessibleAction.FIRE);
            var menu = (SceneMenu) root.getLayer(MobileRoot.Layer.MENU).getNodes().get(0);
            assertEquals(List.of(dialog), root.getLayer(MobileRoot.Layer.DIALOG).getNodes());
            root.applyCss();
            root.layout();
            assertTrue(Nodes.getSceneBounds(menu.getCard()).getMinY() >= Nodes.getSceneBounds(row.lookup(".value")).getMaxY() - 0.5,
                    "below the value");

            var items = List.copyOf(menu.getCard().lookupAll(".menu-item"));
            items.get(2).executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals("Effort", mode.get());
            assertFalse(menu.isShowing());
            assertTrue(dialog.isShowing());
            MobileTheme.setPlatform(MobileOs.IOS);
        });
    }

    // a value that is none of the values shows through the text, and null shows none
    @FxTest
    public void choiceShowsAValueOutsideTheValues() {
        var mode = new SimpleObjectProperty<>("Torque");
        FxTestToolkit.runAndWait(() -> {
            var row = ListItem.choice("Mode", List.of("Position", "Velocity", "Effort"), String::toUpperCase, mode);
            assertEquals("TORQUE", row.getValue());
            mode.set(null);
            assertEquals("", row.getValue());
        });
    }

    // a choice can be bound to a StringProperty directly
    @FxTest
    public void choiceTakesAStringProperty() throws Exception {
        var mode = new SimpleStringProperty("Velocity");
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            try {
                var row = ListItem.choice("Mode", List.of("Position", "Velocity", "Effort"), String::toUpperCase, mode);
                var root = new MobileRoot(new VBox(row));
                var scene = new Scene(root, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                scene.getPreferences().setReducedMotion(true);
                assertEquals("VELOCITY", row.getValue());

                row.executeAccessibleAction(AccessibleAction.FIRE);
                var dialog = (SceneDialog) root.getLayer(MobileRoot.Layer.DIALOG).getNodes().get(0);
                dialog.lookupAll(".radio-button").stream().map(RadioButton.class::cast).toList().get(2).fire();
                assertEquals("Effort", mode.get());
                assertEquals("EFFORT", row.getValue());
            } finally {
                MobileTheme.setPlatform(MobileOs.IOS);
            }
        });
    }

    private static ListItem row(String title, String subtitle) {
        var row = new ListItem();
        row.setTitle(title);
        row.setSubtitle(subtitle);
        return row;
    }

    // an inbox row of a sender, a subject, a time and this preview
    private static ListItem message(String preview) {
        var row = row("Calibration jig", "Run finished");
        row.setValue("9:41");
        row.setPreview(preview);
        return row;
    }

    private static void layOut(MobileOs platform, Node... nodes) {
        var root = new VBox(nodes);
        var scene = new Scene(root, 393, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    // at the text size of the system in a screen of this width
    private static void layOut(MobileOs platform, double scale, double width, Node... nodes) {
        var root = new VBox(nodes);
        var scene = new Scene(root, width, 600);
        scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, scale));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
    }

    // a title or a value of words this many characters long
    private static String chars(int count) {
        return "The quick brown fox jumps over the lazy dog and keeps running far beyond the end of the row".substring(0, count);
    }

    private static Set<PseudoClass> lines(ListItem row) {
        return row.getPseudoClassStates().stream()
                .filter(state -> state.getPseudoClassName().endsWith("-line"))
                .collect(Collectors.toSet());
    }

    private static Region accessory(ListItem row) {
        return (Region) row.lookup(".accessory");
    }

    private static Region trailing(ListItem row) {
        return (Region) row.lookup(".trailing");
    }

    private static Region divider(ListItem row) {
        return (Region) row.lookup(".divider");
    }

    private static Node text(ListItem row) {
        return row.lookup(".text");
    }


    // the text that the label shows, including the ellipsis
    private static String shown(Label label) {
        return ((Text) label.lookup(".text")).getText();
    }

    private static Paint fill(Background background) {
        return background == null || background.getFills().isEmpty() ? null : background.getFills().get(0).getFill();
    }

    private static void press(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED, 10, 10));
    }

    private static void release(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED, 10, 10));
    }

    private static void tap(Node node, double x) {
        double y = node.getLayoutBounds().getHeight() / 2;
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED, x, y));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED, x, y));
    }

    // at x, y in the node, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x, double y) {
        var scene = node.localToScene(x, y);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static final PseudoClass CANCELED = PseudoClass.getPseudoClass("canceled");

}
