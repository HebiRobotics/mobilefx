package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.css.TransitionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioButton;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pressed and selected states of links, toggles, and menu buttons with the styles of both themes.
 * <p>
 * iOS: A link has no underline. Links and toggle buttons change to a pressed color like a button and fade back after
 * the release. The mark of a radio button is at the trailing edge of the row.
 * <p>
 * Android: A link is underlined. A plain toggle button has a ripple, but chips and segments don't. Check boxes, radio
 * buttons, and split buttons show a state layer while they are pressed. Check boxes and radio buttons fade like in
 * Material.
 * <p>
 * Visited links have no separate color on either platform.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class PressStatesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void hyperlink() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var link = new Hyperlink("link");
                var visited = new Hyperlink("visited");
                visited.setVisited(true);
                layOut(platform, link, visited);
                boolean ios = platform.isIos();
                assertEquals(!ios, link.isUnderline(), platform.name());
                assertEquals(link.getTextFill(), visited.getTextFill(), platform.name() + " no visited color");
                assertEquals(ios ? 44 : 48, link.getHeight(), 0.5, platform.name() + " touch target");
                var fill = link.getTextFill();
                link.arm();
                link.applyCss();
                assertEquals(!ios, fill.equals(link.getTextFill()), platform.name() + " a pressed color on iOS");
                assertEquals(!ios, link.isUnderline(), platform.name() + " armed");
                assertEquals(1, link.getOpacity(), platform.name() + " armed, by its color");
            });
        }
    }

    @FxTest
    public void iosToggleFillsWhenSelectedAndRecolorsWhenPressed() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var off = new ToggleButton("off");
            var on = new ToggleButton("on");
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            assertNotEquals(fill(off.getBackground()), fill(on.getBackground()), "selected is filled");
            for (var toggle : new ToggleButton[]{off, on}) {
                var fill = fill(toggle.getBackground());
                var text = toggle.getTextFill();
                toggle.arm();
                toggle.applyCss();
                assertNotEquals(fill, fill(toggle.getBackground()), toggle.getText() + " fill");
                assertNotEquals(text, toggle.getTextFill(), toggle.getText() + " label");
                assertEquals(1, toggle.getOpacity(), toggle.getText() + " by its colors");
            }
        });
    }

    @FxTest
    public void androidToggleRipples() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var toggle = new ToggleButton("toggle");
            var chip = new FilterChip("chip");
            var segments = new SegmentedControl("one", "two");
            var on = new Switch();
            layOut(MobileOs.ANDROID, toggle, chip, segments, on);
            assertInstanceOf(RippleToggleButtonSkin.class, toggle.getSkin());
            assertInstanceOf(SwitchSkin.class, on.getSkin());
            assertTrue(ripple(toggle).isVisible());
            assertFalse(ripple(chip).isVisible(), "a chip keeps its own press look");
            assertFalse(ripple(segments.getSegments().get(0)).isVisible(), "a segment too");
            toggle.arm();
            assertEquals(1, toggle.lookup(".wave").getOpacity(), "a press layer without motion");
            toggle.disarm();
            assertEquals(0, toggle.lookup(".wave").getOpacity());
        });
    }

    @FxTest
    public void androidStateLayerAroundCheckBoxAndRadioButton() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var checked = new CheckBox("checked");
            checked.setSelected(true);
            var chosen = new RadioButton("chosen");
            chosen.setSelected(true);
            var controls = new ButtonBase[]{new CheckBox("check"), checked, new RadioButton("radio"), chosen};
            layOut(MobileOs.ANDROID, controls);
            for (ButtonBase control : controls) {
                var box = (Region) control.lookup(control instanceof CheckBox ? ".box" : ".radio");
                assertEquals(box.getWidth(), layerWidth(box), control.getText() + " at rest");
                control.arm();
                control.applyCss();
                assertEquals(40, layerWidth(box), 0.5, control.getText());
                assertEquals(40, box.getHeight() + box.getBackground().getOutsets().getTop()
                        + box.getBackground().getOutsets().getBottom(), 0.5, control.getText());
                control.disarm();
                control.applyCss();
                assertEquals(box.getWidth(), layerWidth(box), control.getText() + " released");
            }
        });
    }

    // A transition fades each fill separately, so the box needs a state layer, an outline, and a fill in every state.
    // The dot of an unselected radio button is invisible and fills the inside of the ring. It shrinks when it gets
    // selected.
    @FxTest
    public void androidFillsOfCheckBoxAndRadioButtonForTheirTransitions() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var checked = new CheckBox("checked");
            checked.setSelected(true);
            var radio = new RadioButton("radio");
            var chosen = new RadioButton("chosen");
            chosen.setSelected(true);
            var boxes = new CheckBox[]{new CheckBox("check"), checked};
            layOut(MobileOs.ANDROID, boxes[0], checked, radio, chosen);
            for (CheckBox control : boxes) {
                var box = (Region) control.lookup(".box");
                assertEquals(3, box.getBackground().getFills().size(), control.getText());
                control.arm();
                control.applyCss();
                assertEquals(3, box.getBackground().getFills().size(), control.getText() + " pressed");
            }
            var ring = (Region) radio.lookup(".radio");
            var waiting = radio.lookup(".dot");
            var dot = (Region) chosen.lookup(".dot");
            double ringWidth = ring.getBackground().getFills().get(1).getInsets().getLeft();
            double dotWidth = dot.getWidth() - 2 * dot.getBackground().getFills().get(0).getInsets().getLeft();
            assertEquals(0, waiting.getOpacity());
            assertEquals(ring.getWidth() - 2 * ringWidth, dotWidth * waiting.getScaleX(), 1e-6, "as large as the ring's inside");
            assertEquals(waiting.getScaleX(), waiting.getScaleY());
            assertEquals(1, dot.getOpacity());
            assertEquals(1, dot.getScaleX());
            assertEquals(1, dot.getScaleY());
        });
    }

    // The Views scheme of Android, measured on the CheckBox of Material on the S20. The fill fades in about 50 ms. The
    // mark fades in within about 65 ms and fades out together with the fill. A press shows immediately.
    @FxTest
    public void androidCheckBoxFades() throws Exception {
        var check = new CheckBox("check");
        var scene = showAndroid(check);
        for (boolean reducedMotion : new boolean[]{false, true}) {
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(scene, reducedMotion ? Animations.OFF : Animations.FULL);
                MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.VIEWS);
            });
            FxTestToolkit.waitForEvents();
            for (boolean on : new boolean[]{true, false}) {
                String what = (on ? "checked" : "unchecked") + (reducedMotion ? " without motion" : "");
                var events = new ArrayList<TransitionEvent>();
                EventHandler<TransitionEvent> onTransition = events::add;
                FxTestToolkit.runAndWait(() -> {
                    check.addEventHandler(TransitionEvent.ANY, onTransition);
                    check.setSelected(on);
                });
                if (reducedMotion) {
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> assertEquals(List.of(), events, what));
                } else {
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() ->
                            ended(events, check.lookup(".box")) != null && ended(events, check.lookup(".mark")) != null));
                    FxTestToolkit.runAndWait(() -> {
                        assertEquals(Motion.CHECK_BOX_FILL, ended(events, check.lookup(".box")), what + " fill");
                        assertEquals(on ? Motion.CHECK_MARK : Motion.CHECK_BOX_FILL, ended(events, check.lookup(".mark")), what + " mark");
                        events.clear();
                        check.arm();
                    });
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        assertEquals(40, layerWidth((Region) check.lookup(".box")), 0.5, what + " pressed");
                        assertEquals(List.of(), events, what + " pressed at once");
                        check.disarm();
                    });
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> ended(events, check.lookup(".box")) != null));
                }
                FxTestToolkit.runAndWait(() -> check.removeEventHandler(TransitionEvent.ANY, onTransition));
            }
        }
    }

    // The springs that Compose uses for Checkbox and RadioButton. The box and the mark fade in with DefaultEffects and
    // out with FastEffects. The color of the radio button uses DefaultEffects, and the size of the dot uses
    // FastSpatial.
    @FxTest
    public void androidCheckBoxAndRadioButtonOnSprings() throws Exception {
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            var check = new CheckBox("check");
            var radio = new RadioButton("radio");
            var scene = showAndroid(check, radio);
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(scene, Animations.FULL);
                MotionScenes.setAndroidMotion(scene, scheme);
            });
            FxTestToolkit.waitForEvents();
            var events = new ArrayList<TransitionEvent>();
            FxTestToolkit.runAndWait(() -> {
                scene.getRoot().addEventHandler(TransitionEvent.ANY, events::add);
                check.setSelected(true);
                radio.setSelected(true);
            });
            var dot = FxTestToolkit.runAndWait(() -> radio.lookup(".dot"));
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> ended(events, check.lookup(".box")) != null
                    && ended(events, check.lookup(".mark")) != null && ended(events, dot, "-fx-scale-x") != null));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(Duration.millis(200), ended(events, check.lookup(".box")), scheme + " fill in");
                assertEquals(Duration.millis(200), ended(events, check.lookup(".mark")), scheme + " mark in");
                assertEquals(Duration.millis(200), ended(events, dot, "-fx-opacity"), scheme + " radio's fill");
                assertEquals(Duration.millis(scheme == MobileTheme.AndroidMotion.STANDARD ? 165 : 350), ended(events, dot, "-fx-scale-x"),
                        scheme + " radio's dot");
                events.clear();
                check.setSelected(false);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> ended(events, check.lookup(".box")) != null
                    && ended(events, check.lookup(".mark")) != null));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(Duration.millis(130), ended(events, check.lookup(".box")), scheme + " fill out");
                assertEquals(Duration.millis(130), ended(events, check.lookup(".mark")), scheme + " mark out");
            });
        }
    }

    // The Views scheme of Android, measured on the RadioButton of Material on the S20. The ring gets thicker until it
    // is solid after about 110 ms, which the theme does by fading in the inside. After a pause, the gap between the
    // ring and the dot opens in about 125 ms. The whole animation takes about 330 ms. The button that loses the
    // selection changes immediately.
    @FxTest
    public void androidRadioButtonFillsUpBeforeItsGapOpens() throws Exception {
        var first = new RadioButton("first");
        first.setSelected(true);
        var second = new RadioButton("second");
        var scene = showAndroid(first, second);
        FxTestToolkit.runAndWait(() -> {
            scene.getPreferences().setReducedMotion(false);
            MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.VIEWS);
        });
        FxTestToolkit.waitForEvents();
        var events = new ArrayList<TransitionEvent>();
        var gapOpens = new long[1];
        long selected = FxTestToolkit.runAndWait(() -> {
            scene.getRoot().addEventHandler(TransitionEvent.ANY, event -> {
                events.add(event);
                if (event.getEventType() == TransitionEvent.START && event.getPropertyName().equals("-fx-scale-x")) {
                    gapOpens[0] = ControlClock.nanos();
                }
            });
            long now = ControlClock.nanos();
            first.setSelected(false);
            second.setSelected(true);
            // starts the transitions
            scene.getRoot().applyCss();
            return now;
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> ended(events, second.lookup(".dot"), "-fx-scale-x") != null));
        FxTestToolkit.runAndWait(() -> {
            var dot = second.lookup(".dot");
            assertEquals(Motion.RADIO_FILL, ended(events, dot, "-fx-opacity"), "the ring's inside fills up");
            assertEquals(Motion.RADIO_GAP, ended(events, dot, "-fx-scale-x"), "the gap opens");
            assertEquals(Motion.RADIO_GAP, ended(events, dot, "-fx-scale-y"), "the gap opens");
            // a late pulse can delay the gap, but it may never open early
            assertTrue(gapOpens[0] - selected >= Motion.RADIO_GAP_DELAY.toMillis() * 1_000_000, "holds while solid");
            assertEquals(1, dot.getScaleX());
            assertTrue(events.stream().allMatch(event -> event.getTarget() == dot), "the other one changes at once");
            assertTrue(first.lookup(".dot").getScaleX() > 1);
        });

        // without motion
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, Animations.OFF);
            events.clear();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            events.clear();
            second.setSelected(false);
            first.setSelected(true);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of(), events, "without motion");
            assertEquals(1, first.lookup(".dot").getScaleX());
        });
    }

    // on iOS, :hover stays on the box after a touch that is held longer than a long press
    @FxTest
    public void iosCheckBoxHasNoHoverLook() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var checked = new CheckBox("checked");
            checked.setSelected(true);
            var controls = new CheckBox[]{new CheckBox("check"), checked};
            layOut(MobileOs.IOS, controls);
            for (CheckBox control : controls) {
                var box = (Region) control.lookup(".box");
                var rest = box.getBackground();
                box.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
                box.applyCss();
                assertEquals(rest, box.getBackground(), control.getText());
            }
        });
    }

    @FxTest
    public void iosRadioMarkAtTheTrailingEdge() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var chosen = new RadioButton("chosen");
                chosen.setSelected(true);
                var other = new RadioButton("another option");
                layOut(platform, chosen, other);
                boolean ios = platform.isIos();
                for (RadioButton radio : new RadioButton[]{chosen, other}) {
                    var mark = radio.lookup(".radio").getBoundsInParent();
                    var text = radio.lookup(".text").getBoundsInParent();
                    String what = platform.name() + " " + radio.getText();
                    if (ios) {
                        assertInstanceOf(CheckmarkRadioButtonSkin.class, radio.getSkin());
                        assertEquals(393, radio.getWidth(), what + ", a row of the list");
                        assertEquals(radio.getWidth() - radio.snappedRightInset(), mark.getMaxX(), 0.5, what);
                        assertEquals(radio.snappedLeftInset(), text.getMinX(), 0.5, what);
                        assertTrue(text.getMaxX() < mark.getMinX(), what);
                    } else {
                        assertTrue(mark.getMaxX() < text.getMinX(), what);
                        assertTrue(radio.getWidth() < 393, what + ", as wide as its text");
                    }
                }
            });
        }
    }

    @FxTest
    public void androidStateLayerOnSplitMenuButtonLabel() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var split = new SplitMenuButton();
            split.setText("split");
            layOut(MobileOs.ANDROID, split);
            var rest = fill(split.getBackground());
            split.arm();
            split.applyCss();
            assertNotEquals(rest, fill(split.getBackground()));
            split.disarm();
            split.applyCss();
            assertEquals(rest, fill(split.getBackground()));
        });
    }

    // UIKit draws the chevron and the line of a split button in the color of the label, also while pressed. The test
    // sets :hover because it stays on the button after a touch.
    @FxTest
    public void iosSplitButtonLineAndChevronTakeThePressedColor() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var split = new SplitMenuButton();
            split.setText("split");
            layOut(MobileOs.IOS, split);
            split.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            split.applyCss();
            var arrowButton = (Region) split.lookup(".arrow-button");
            var arrow = (Region) split.lookup(".arrow");
            var line = arrowButton.getBorder().getStrokes().get(0).getLeftStroke();
            var chevron = fill(arrow.getBackground());
            split.arm();
            split.applyCss();
            assertNotEquals(line, arrowButton.getBorder().getStrokes().get(0).getLeftStroke(), "the line");
            assertNotEquals(chevron, fill(arrow.getBackground()), "the chevron");
            assertEquals(((Label) split.lookup(".label")).getTextFill(), fill(arrow.getBackground()), "in the label's color");
        });
    }

    @FxTest
    public void menuButtonGlyphFollowsThePlatform() throws Exception {
        var glyphs = new ArrayList<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            FxTestToolkit.runAndWait(() -> {
                var menu = new MenuButton("menu");
                var split = new SplitMenuButton();
                var bare = new MenuButton("bare");
                bare.getStyleClass().add("no-arrow");
                var marked = new MenuButton("marked");
                marked.getStyleClass().add("arrow");
                var combo = new ComboBox<String>();
                layOut(platform, menu, split, bare, marked, combo);
                // on iOS a menu button is a plain capsule like in UIKit, and the style class arrow adds the arrow
                assertEquals(platform.isAndroid(), hasArrow(menu), platform.name());
                assertTrue(hasArrow(marked) && hasArrow(split), platform.name());
                assertFalse(hasArrow(bare), platform.name() + " no-arrow");
                assertNull(glyph(bare), platform.name() + " no-arrow");
                assertEquals(glyph(marked), glyph(split), platform.name());
                // Material uses the same caret for menus and dropdowns. UIKit uses chevron.down for menus and a
                // different arrow for pop-up buttons.
                assertEquals(platform.isAndroid(), glyph(marked).equals(glyph(combo)), platform.name());
                glyphs.add(glyph(marked));
            });
        }
        assertNotEquals(glyphs.get(0), glyphs.get(1), "no caret on iOS");
    }

    // AtlantaFX's button-icon on a MenuButton without a text
    @FxTest
    public void iconMenuButtonIsAnIconButtonsTarget() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var icon = Icons.SETTINGS.create();
                var menu = new MenuButton(null, icon);
                menu.getStyleClass().add("button-icon");
                var button = new IconButton(Icons.SETTINGS, () -> {
                });
                layOut(platform, menu, button);
                double target = platform.isIos() ? 44 : 48;
                assertEquals(target, menu.getWidth(), platform.name());
                assertEquals(target, menu.getHeight(), platform.name());
                assertEquals(button.getWidth(), menu.getWidth(), platform.name());
                assertEquals(button.getHeight(), menu.getHeight(), platform.name());
                assertFalse(hasArrow(menu), platform.name());
                var glyph = menu.sceneToLocal(Nodes.getSceneBounds(icon));
                assertEquals(target / 2, glyph.getCenterX(), 0.5, platform.name() + " the icon in the middle");
                assertEquals(target / 2, glyph.getCenterY(), 0.5, platform.name() + " the icon in the middle");
            });
        }
    }

    @FxTest
    public void iosPressedColorFadesBackAfterTheRelease() throws Exception {
        var controls = new ButtonBase[]{new Button("button"), new ToggleButton("toggle"), new Hyperlink("link")};
        for (boolean reducedMotion : new boolean[]{false, true}) {
            var scene = FxTestToolkit.showScene(() -> {
                var content = new Scene(new VBox(controls), 393, 600);
                content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                return content;
            }, 393, 600);
            // set after the scene is shown, because a MobileTheme installed by another test sets the level when it
            // shows
            FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, reducedMotion ? Animations.OFF : Animations.FULL));
            FxTestToolkit.waitForEvents();
            for (ButtonBase control : controls) {
                var events = new ArrayList<TransitionEvent>();
                EventHandler<TransitionEvent> onTransition = events::add;
                var rest = FxTestToolkit.runAndWait(control::getTextFill);
                FxTestToolkit.runAndWait(control::arm);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertNotEquals(rest, control.getTextFill(), control.getText() + " takes its pressed color at once");
                    control.addEventHandler(TransitionEvent.ANY, onTransition);
                    // like ButtonTouch when the finger lifts
                    control.pseudoClassStateChanged(ButtonTouch.RELEASED, true);
                    control.disarm();
                });
                if (reducedMotion) {
                    FxTestToolkit.waitForEvents();
                } else {
                    // even a short tap plays the whole fade, also after :released is gone
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !events.isEmpty()));
                    FxTestToolkit.runAndWait(() -> control.pseudoClassStateChanged(ButtonTouch.RELEASED, false));
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> events.stream()
                            .anyMatch(event -> event.getEventType() == TransitionEvent.END)));
                }
                FxTestToolkit.runAndWait(() -> {
                    control.removeEventHandler(TransitionEvent.ANY, onTransition);
                    control.pseudoClassStateChanged(ButtonTouch.RELEASED, false);
                    assertEquals(rest, control.getTextFill(), control.getText());
                    if (reducedMotion) {
                        assertEquals(List.of(), events, control.getText() + " without motion");
                    } else {
                        assertEquals(TransitionEvent.RUN, events.get(0).getEventType(), control.getText());
                        assertEquals(Motion.BUTTON_RELEASE, events.get(events.size() - 1).getElapsedTime(), control.getText());
                    }
                });
            }
        }
    }

    // If the app sets the selection or isEnabled of a UIButton, the color changes within one frame (measured on iOS
    // 27).
    @FxTest
    public void iosColorsSetByCodeChangeAtOnce() throws Exception {
        var button = new Button("button");
        var toggle = new ToggleButton("toggle");
        var link = new Hyperlink("link");
        var scene = FxTestToolkit.showScene(() -> {
            var content = new Scene(new VBox(button, toggle, link), 393, 600);
            content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return content;
        }, 393, 600);
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, Animations.FULL));
        FxTestToolkit.waitForEvents();
        var events = new ArrayList<TransitionEvent>();
        EventHandler<TransitionEvent> onTransition = events::add;
        FxTestToolkit.runAndWait(() -> {
            scene.getRoot().addEventFilter(TransitionEvent.ANY, onTransition);
            toggle.setSelected(true);
            button.setDisable(true);
            link.setDisable(true);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            toggle.setSelected(false);
            button.setDisable(false);
            link.setDisable(false);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            scene.getRoot().removeEventFilter(TransitionEvent.ANY, onTransition);
            assertEquals(List.of(), events);
        });
    }

    private static Node ripple(Node node) {
        return node.lookup(".ripple");
    }

    // the SVG path of the arrow, or null without an arrow
    private static String glyph(Node control) {
        return ((Region) control.lookup(".arrow-button").lookup(".arrow")).getShape() instanceof SVGPath path ? path.getContent() : null;
    }

    // whether the part of the button with the arrow is visible and has a width
    private static boolean hasArrow(Node control) {
        var button = (Region) control.lookup(".arrow-button");
        return button.isVisible() && button.getWidth() > 0;
    }

    // the width of the box including fills that reach beyond it
    private static double layerWidth(Region box) {
        var outsets = box.getBackground().getOutsets();
        return box.getWidth() + outsets.getLeft() + outsets.getRight();
    }

    // shows the nodes in a window with the Android theme, because CSS transitions only run on visible nodes
    private static Scene showAndroid(Node... nodes) throws Exception {
        return FxTestToolkit.showScene(() -> {
            var content = new Scene(new VBox(nodes), 393, 600);
            content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return content;
        }, 393, 600);
    }

    private static Duration ended(List<TransitionEvent> events, Node node) {
        return ended(events, node, "-fx-background-color");
    }

    // the duration of the finished transition of a CSS property, or null if it has not ended yet
    private static Duration ended(List<TransitionEvent> events, Node node, String property) {
        return events.stream()
                .filter(event -> event.getEventType() == TransitionEvent.END && event.getTarget() == node
                        && event.getPropertyName().equals(property))
                .map(TransitionEvent::getElapsedTime)
                .findFirst()
                .orElse(null);
    }

    private static Object fill(Background background) {
        return background == null || background.getFills().isEmpty() ? null
                : background.getFills().get(background.getFills().size() - 1).getFill();
    }

    private static void layOut(MobileOs platform, Node... nodes) {
        var root = new VBox(nodes);
        var scene = new Scene(root, 393, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        // the first pass creates the skins
        root.applyCss();
        root.applyCss();
        root.layout();
    }

}
