package us.hebi.mobile.ui.controls;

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
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.MobileTheme.Animations;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pressed and selected states of Hyperlink and ToggleButton as the themes compute them: on iOS a
 * link without an underline and both dimmed while pressed like a button, fading back after the release,
 * on Android an underlined link and the ripple on the plain toggle button but not on chips and segments,
 * a state layer around a pressed check box or radio button and on a split button, and Material's fades
 * of a check box and a radio button. No visited colour. On iOS a radio button's mark at the trailing edge
 * of its row.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class PressStatesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void hyperlink() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var link = new Hyperlink("link");
                var visited = new Hyperlink("visited");
                visited.setVisited(true);
                layOut(platform, link, visited);
                boolean ios = platform == MobileOs.IOS;
                assertEquals(!ios, link.isUnderline(), platform.name());
                assertEquals(link.getTextFill(), visited.getTextFill(), platform.name() + " no visited colour");
                assertEquals(ios ? 44 : 48, link.getHeight(), 0.5, platform.name() + " touch target");
                var fill = link.getTextFill();
                link.arm();
                link.applyCss();
                assertEquals(fill, link.getTextFill(), platform.name());
                assertEquals(!ios, link.isUnderline(), platform.name() + " armed");
                assertEquals(ios ? 0.6 : 1, link.getOpacity(), 1e-6, platform.name() + " armed");
            });
        }
    }

    @Test
    public void iosToggleDimsAndFills() throws Exception {
        FxPlatform.runAndWait(() -> {
            var off = new ToggleButton("off");
            var on = new ToggleButton("on");
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            assertNotEquals(fill(off.getBackground()), fill(on.getBackground()), "selected is filled");
            for (var toggle : new ToggleButton[]{off, on}) {
                toggle.arm();
                toggle.applyCss();
                assertEquals(0.6, toggle.getOpacity(), 1e-6, toggle.getText());
            }
        });
    }

    @Test
    public void androidToggleRipples() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    @Test
    public void androidStateLayerAroundCheckBoxAndRadioButton() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    // A transition fades fill by fill, so the box has its state layer, outline and fill in every state. The radio's
    // dot waits unseen and as large as the ring's inside, from where it shrinks to its size when selected.
    @Test
    public void androidFillsOfCheckBoxAndRadioButtonForTheirTransitions() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    // Material's CheckBox as measured on the S20, Android's easing scheme: the fill fades in about 50 ms, the mark
    // comes in about 65 ms and goes with the fill, a press shows at once
    @Test
    public void androidCheckBoxFades() throws Exception {
        var check = new CheckBox("check");
        var scene = showAndroid(check);
        for (boolean reducedMotion : new boolean[]{false, true}) {
            FxPlatform.runAndWait(() -> {
                FxPlatform.setAnimations(scene, reducedMotion ? Animations.OFF : Animations.FULL);
                FxPlatform.setAndroidMotion(scene, MobileTheme.AndroidMotion.EASING);
            });
            FxPlatform.waitForEvents();
            for (boolean on : new boolean[]{true, false}) {
                String what = (on ? "checked" : "unchecked") + (reducedMotion ? " without motion" : "");
                var events = new ArrayList<TransitionEvent>();
                EventHandler<TransitionEvent> onTransition = events::add;
                FxPlatform.runAndWait(() -> {
                    check.addEventHandler(TransitionEvent.ANY, onTransition);
                    check.setSelected(on);
                });
                if (reducedMotion) {
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> assertEquals(List.of(), events, what));
                } else {
                    FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() ->
                            ended(events, check.lookup(".box")) != null && ended(events, check.lookup(".mark")) != null));
                    FxPlatform.runAndWait(() -> {
                        assertEquals(Motion.CHECK_BOX_FILL, ended(events, check.lookup(".box")), what + " fill");
                        assertEquals(on ? Motion.CHECK_MARK : Motion.CHECK_BOX_FILL, ended(events, check.lookup(".mark")), what + " mark");
                        events.clear();
                        check.arm();
                    });
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        assertEquals(40, layerWidth((Region) check.lookup(".box")), 0.5, what + " pressed");
                        assertEquals(List.of(), events, what + " pressed at once");
                        check.disarm();
                    });
                    FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> ended(events, check.lookup(".box")) != null));
                }
                FxPlatform.runAndWait(() -> check.removeEventHandler(TransitionEvent.ANY, onTransition));
            }
        }
    }

    // Compose's Checkbox and RadioButton with its springs, in the themes' transitions: the box in on DefaultEffects and
    // out on FastEffects, the mark with it, the radio's colour on DefaultEffects and its dot on FastSpatial
    @Test
    public void androidCheckBoxAndRadioButtonOnSprings() throws Exception {
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            var check = new CheckBox("check");
            var radio = new RadioButton("radio");
            var scene = showAndroid(check, radio);
            FxPlatform.runAndWait(() -> {
                FxPlatform.setAnimations(scene, Animations.FULL);
                FxPlatform.setAndroidMotion(scene, scheme);
            });
            FxPlatform.waitForEvents();
            var events = new ArrayList<TransitionEvent>();
            FxPlatform.runAndWait(() -> {
                scene.getRoot().addEventHandler(TransitionEvent.ANY, events::add);
                check.setSelected(true);
                radio.setSelected(true);
            });
            var dot = FxPlatform.runAndWait(() -> radio.lookup(".dot"));
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> ended(events, check.lookup(".box")) != null
                    && ended(events, check.lookup(".mark")) != null && ended(events, dot, "-fx-scale-x") != null));
            FxPlatform.runAndWait(() -> {
                assertEquals(Duration.millis(200), ended(events, check.lookup(".box")), scheme + " fill in");
                assertEquals(Duration.millis(200), ended(events, check.lookup(".mark")), scheme + " mark in");
                assertEquals(Duration.millis(200), ended(events, dot, "-fx-opacity"), scheme + " radio's fill");
                assertEquals(Duration.millis(scheme == MobileTheme.AndroidMotion.STANDARD ? 165 : 350), ended(events, dot, "-fx-scale-x"),
                        scheme + " radio's dot");
                events.clear();
                check.setSelected(false);
            });
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> ended(events, check.lookup(".box")) != null
                    && ended(events, check.lookup(".mark")) != null));
            FxPlatform.runAndWait(() -> {
                assertEquals(Duration.millis(130), ended(events, check.lookup(".box")), scheme + " fill out");
                assertEquals(Duration.millis(130), ended(events, check.lookup(".mark")), scheme + " mark out");
            });
        }
    }

    // Material's RadioButton as measured on the S20, Android's easing scheme: the ring thickens until it is solid in about 110 ms, here by
    // a fade of its inside, holds, and the gap between ring and dot opens in about 125 ms, about 330 ms in all.
    // The one that loses the selection changes at once.
    @Test
    public void androidRadioButtonFillsUpBeforeItsGapOpens() throws Exception {
        var first = new RadioButton("first");
        first.setSelected(true);
        var second = new RadioButton("second");
        var scene = showAndroid(first, second);
        FxPlatform.runAndWait(() -> {
            scene.getPreferences().setReducedMotion(false);
            FxPlatform.setAndroidMotion(scene, MobileTheme.AndroidMotion.EASING);
        });
        FxPlatform.waitForEvents();
        var events = new ArrayList<TransitionEvent>();
        var gapOpens = new long[1];
        long selected = FxPlatform.runAndWait(() -> {
            scene.getRoot().addEventHandler(TransitionEvent.ANY, event -> {
                events.add(event);
                if (event.getEventType() == TransitionEvent.START && event.getPropertyName().equals("-fx-scale-x")) {
                    gapOpens[0] = System.nanoTime();
                }
            });
            long now = System.nanoTime();
            first.setSelected(false);
            second.setSelected(true);
            // starts the transitions
            scene.getRoot().applyCss();
            return now;
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> ended(events, second.lookup(".dot"), "-fx-scale-x") != null));
        FxPlatform.runAndWait(() -> {
            var dot = second.lookup(".dot");
            assertEquals(Motion.RADIO_FILL, ended(events, dot, "-fx-opacity"), "the ring's inside fills up");
            assertEquals(Motion.RADIO_GAP, ended(events, dot, "-fx-scale-x"), "the gap opens");
            assertEquals(Motion.RADIO_GAP, ended(events, dot, "-fx-scale-y"), "the gap opens");
            // no earlier, however late the pulses come
            assertTrue(gapOpens[0] - selected >= Motion.RADIO_GAP_DELAY.toMillis() * 1_000_000, "holds while solid");
            assertEquals(1, dot.getScaleX());
            assertTrue(events.stream().allMatch(event -> event.getTarget() == dot), "the other one changes at once");
            assertTrue(first.lookup(".dot").getScaleX() > 1);
        });

        // without motion
        FxPlatform.runAndWait(() -> {
            FxPlatform.setAnimations(scene, Animations.OFF);
            events.clear();
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            events.clear();
            second.setSelected(false);
            first.setSelected(true);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(List.of(), events, "without motion");
            assertEquals(1, first.lookup(".dot").getScaleX());
        });
    }

    // a touch held past iOS's long press leaves :hover on the box
    @Test
    public void iosCheckBoxHasNoHoverLook() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    @Test
    public void iosRadioMarkAtTheTrailingEdge() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var chosen = new RadioButton("chosen");
                chosen.setSelected(true);
                var other = new RadioButton("another option");
                layOut(platform, chosen, other);
                boolean ios = platform == MobileOs.IOS;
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

    @Test
    public void androidStateLayerOnSplitMenuButtonLabel() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    @Test
    public void menuButtonGlyphFollowsThePlatform() throws Exception {
        var glyphs = new ArrayList<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            FxPlatform.runAndWait(() -> {
                var menu = new MenuButton("menu");
                var split = new SplitMenuButton();
                var bare = new MenuButton("bare");
                bare.getStyleClass().add("no-arrow");
                var marked = new MenuButton("marked");
                marked.getStyleClass().add("arrow");
                var combo = new ComboBox<String>();
                layOut(platform, menu, split, bare, marked, combo);
                // UIKit's pull-down button is a plain capsule unless the style class arrow marks its menu
                assertEquals(platform == MobileOs.ANDROID, hasArrow(menu), platform.name());
                assertTrue(hasArrow(marked) && hasArrow(split), platform.name());
                assertFalse(hasArrow(bare), platform.name() + " no-arrow");
                assertNull(glyph(bare), platform.name() + " no-arrow");
                assertEquals(glyph(marked), glyph(split), platform.name());
                // Material's caret as the exposed dropdown's, UIKit's chevron.down unlike the pop-up button's
                assertEquals(platform == MobileOs.ANDROID, glyph(marked).equals(glyph(combo)), platform.name());
                glyphs.add(glyph(marked));
            });
        }
        assertNotEquals(glyphs.get(0), glyphs.get(1), "no caret on iOS");
    }

    // AtlantaFX's button-icon on a MenuButton without a text
    @Test
    public void iconMenuButtonIsAnIconButtonsTarget() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var icon = Icons.SETTINGS.create();
                var menu = new MenuButton(null, icon);
                menu.getStyleClass().add("button-icon");
                var button = new IconButton(Icons.SETTINGS, () -> {
                });
                layOut(platform, menu, button);
                double target = platform == MobileOs.IOS ? 44 : 48;
                assertEquals(target, menu.getWidth(), platform.name());
                assertEquals(target, menu.getHeight(), platform.name());
                assertEquals(button.getWidth(), menu.getWidth(), platform.name());
                assertEquals(button.getHeight(), menu.getHeight(), platform.name());
                assertFalse(hasArrow(menu), platform.name());
                var glyph = menu.sceneToLocal(icon.localToScene(icon.getLayoutBounds()));
                assertEquals(target / 2, glyph.getCenterX(), 0.5, platform.name() + " the icon in the middle");
                assertEquals(target / 2, glyph.getCenterY(), 0.5, platform.name() + " the icon in the middle");
            });
        }
    }

    @Test
    public void iosDimFadesBackAfterTheRelease() throws Exception {
        var controls = new ButtonBase[]{new Button("button"), new ToggleButton("toggle"), new Hyperlink("link")};
        for (boolean reducedMotion : new boolean[]{false, true}) {
            var scene = FxPlatform.showScene(() -> {
                var content = new Scene(new VBox(controls), 393, 600);
                content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                return content;
            }, 393, 600);
            // once shown, where a MobileTheme that another test installed gives the scene its own
            FxPlatform.runAndWait(() -> FxPlatform.setAnimations(scene, reducedMotion ? Animations.OFF : Animations.FULL));
            FxPlatform.waitForEvents();
            for (ButtonBase control : controls) {
                var events = new ArrayList<TransitionEvent>();
                EventHandler<TransitionEvent> onTransition = events::add;
                FxPlatform.runAndWait(control::arm);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertEquals(0.6, control.getOpacity(), 1e-6, control.getText() + " dims at once");
                    control.addEventHandler(TransitionEvent.ANY, onTransition);
                    control.disarm();
                });
                if (reducedMotion) {
                    FxPlatform.waitForEvents();
                } else {
                    // a tap as short as this one still plays the whole fade
                    FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> events.stream()
                            .anyMatch(event -> event.getEventType() == TransitionEvent.END)));
                }
                FxPlatform.runAndWait(() -> {
                    control.removeEventHandler(TransitionEvent.ANY, onTransition);
                    assertEquals(1, control.getOpacity(), control.getText());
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

    private static Node ripple(Node node) {
        return node.lookup(".ripple");
    }

    // the path of the arrow's shape, null without one
    private static String glyph(Node control) {
        return ((Region) control.lookup(".arrow-button").lookup(".arrow")).getShape() instanceof SVGPath path ? path.getContent() : null;
    }

    // the arrow's part of the button is shown and has a width
    private static boolean hasArrow(Node control) {
        var button = (Region) control.lookup(".arrow-button");
        return button.isVisible() && button.getWidth() > 0;
    }

    // of the box with the fills that reach beyond it
    private static double layerWidth(Region box) {
        var outsets = box.getBackground().getOutsets();
        return box.getWidth() + outsets.getLeft() + outsets.getRight();
    }

    // in a showing scene with the Android theme, where CSS transitions run
    private static Scene showAndroid(Node... nodes) throws Exception {
        return FxPlatform.showScene(() -> {
            var content = new Scene(new VBox(nodes), 393, 600);
            content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return content;
        }, 393, 600);
    }

    private static Duration ended(List<TransitionEvent> events, Node node) {
        return ended(events, node, "-fx-background-color");
    }

    // how long the node's transition of the CSS property took, null while it has not ended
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
