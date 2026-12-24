package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.TransitionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Both themes select SwitchSkin for a ToggleButton with the style class switch. A tap toggles, and so does a drag past
 * the middle. The knob on iOS stretches while it is held. The Material thumb grows in the state layer and changes the
 * size and the color on the way.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SwitchSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void themesSelectTheSkin() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var plain = new ToggleButton("plain");
                plain.getStyleClass().add("switch");
                var library = new Switch();
                layOut(platform, plain, library);
                assertInstanceOf(SwitchSkin.class, plain.getSkin(), platform.name());
                assertInstanceOf(SwitchSkin.class, library.getSkin(), platform.name());
                assertEquals(platform.isIos() ? 51 : 52, track(library).getWidth(), platform.name());
                assertEquals(platform.isIos() ? 44 : 48, library.getHeight(), platform.name() + " touch target");
            });
        }
    }

    @FxTest
    public void thumbCrossesTheTrack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            assertEquals(0, thumb(off).getTranslateX());
            // 51 wide, 2 padding on each side, 27 thumb
            assertEquals(20, thumb(on).getTranslateX());
            on.setSelected(false);
            assertEquals(0, thumb(on).getTranslateX());
        });
    }

    @FxTest
    public void thumbDrawsItsShadowOnce() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            assertNotNull(thumb(control).getEffect());
            assertTrue(thumb(control).isCache());
        });
    }

    @FxTest
    public void tapToggles() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            assertTrue(control.isArmed());
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 10));
            assertTrue(control.isSelected());
            assertEquals(20, thumb(control).getTranslateX());
            // released somewhere else
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 200));
            assertTrue(control.isSelected());
            assertFalse(control.isArmed());
        });
    }

    // Compose's Switch(checked, onCheckedChange): bound to the model, a tap is a request
    @FxTest
    public void boundTapFiresOnly() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            var model = new SimpleBooleanProperty(false);
            control.selectedProperty().bind(model);
            var actions = new AtomicInteger();
            control.setOnAction(event -> actions.incrementAndGet());
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 10));
            assertEquals(1, actions.get());
            assertFalse(control.isSelected());
            control.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(2, actions.get(), "the reader's tap too");
            assertFalse(control.isSelected());
            model.set(true);
            assertTrue(control.isSelected());
        });
    }

    @FxTest
    public void tapTicksOnIos() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var haptics = new ArrayList<MobileTheme.Haptic>();
                SystemServices.setOnPlayHaptic(haptics::add);
                try {
                    var control = new Switch();
                    layOut(platform, control);
                    for (int i = 0; i < 2; i++) {
                        control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                        control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 10));
                    }
                    // a change by the app is not a toggle of the user
                    control.setSelected(true);
                    // UISwitch has a tick, MaterialSwitch has none (Android 13 on the S20 and Android 16)
                    assertEquals(platform.isIos() ? List.of(MobileTheme.Haptic.TOGGLE_ON, MobileTheme.Haptic.TOGGLE_OFF)
                            : List.of(), haptics, platform.name());
                } finally {
                    SystemServices.setOnPlayHaptic(null);
                }
            });
        }
    }

    @FxTest
    public void dragTogglesPastTheMiddle() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new Switch();
                layOut(platform, control);
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 15));
                assertEquals(0, thumb(control).getTranslateX(), platform + " within the slop");
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
                assertTrue(thumb(control).getTranslateX() > 0, platform + " follows the finger");
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
                assertTrue(control.isSelected(), platform.name());
                // not far enough back, so the switch stays on and the thumb returns to the end
                double end = thumb(control).getTranslateX();
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 40));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 30));
                assertTrue(thumb(control).getTranslateX() < end, platform.name());
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 30));
                assertTrue(control.isSelected(), platform.name());
                assertEquals(end, thumb(control).getTranslateX(), platform.name());
                // released off the switch after a drag still counts
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 40));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, -100));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, -100));
                assertFalse(control.isSelected(), platform.name());
                assertEquals(0, thumb(control).getTranslateX(), platform.name());
            });
        }
    }

    @FxTest
    public void verticalMoveDoesNotDrag() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10, 20));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 22, 60));
            assertEquals(0, thumb(control).getTranslateX(), "more down than across");
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40, 60));
            assertEquals(0, thumb(control).getTranslateX(), "still more down than across");
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40, 200));
            assertFalse(control.isSelected());
        });
    }

    @FxTest
    public void scrollEndingOnTheSwitchDoesNotToggle() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10, 20));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 10, 60));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 12, 22));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 12, 22));
            assertFalse(control.isSelected());
            assertFalse(control.isArmed());
        });
    }

    @FxTest
    public void canceledDragGoesBack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            assertTrue(thumb(control).getTranslateX() > 0);
            Event.fireEvent(thumb(control), new Event(Gestures.CANCELED));
            assertFalse(control.isArmed());
            assertEquals(0, thumb(control).getTranslateX());
            // the release goes to the gesture that took over, and a stray release does nothing
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertFalse(control.isSelected());
        });
    }

    // a scroller disarms the buttons under the finger before it cancels them, a carousel only disarms them
    @FxTest
    public void disarmedDragGoesBack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            assertTrue(thumb(control).getTranslateX() > 0);
            control.disarm();
            assertEquals(0, thumb(control).getTranslateX(), "the knob where the track is");
            Event.fireEvent(thumb(control), new Event(Gestures.CANCELED));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertFalse(control.isSelected(), "the rest of the touch is not the switch's");
            assertEquals(0, thumb(control).getTranslateX());

            // the next drag commits
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertTrue(control.isSelected());
            assertEquals(20, thumb(control).getTranslateX());
        });
    }

    // The switch takes the drag of the knob. A scroller around it is told once, and the switch does not cancel itself.
    @FxTest
    public void knobDragCancelsTheOthers() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            var canceled = new int[1];
            control.getParent().addEventHandler(Gestures.CANCELED, event -> canceled[0]++);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10, 20));
            // a vertical scroll that starts on the switch does not belong to the knob
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 12, 40));
            assertEquals(0, canceled[0]);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 25));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            assertEquals(1, canceled[0]);
            assertTrue(control.isArmed());
            assertTrue(thumb(control).getTranslateX() > 0);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertTrue(control.isSelected());
        });
    }

    @FxTest
    public void iosKnobStretchesWhileHeld() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            for (Switch control : new Switch[]{off, on}) {
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                control.getScene().getRoot().applyCss();
                control.getScene().getRoot().layout();
                assertEquals(34, ((Region) thumb(control)).getWidth());
            }
            // towards the other end, 47 px of content
            assertEquals(0, thumb(off).getTranslateX());
            assertEquals(13, thumb(on).getTranslateX());
            off.fireEvent(mouse(off, MouseEvent.MOUSE_RELEASED, 10));
            off.getScene().getRoot().applyCss();
            off.getScene().getRoot().layout();
            assertEquals(27, ((Region) thumb(off)).getWidth());
            assertEquals(20, thumb(off).getTranslateX());
        });
    }

    @FxTest
    public void androidThumbGrowsInItsStateLayerWhileHeld() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.ANDROID, off, on);
            for (Switch control : new Switch[]{off, on}) {
                var thumb = (Region) thumb(control);
                String name = control.isSelected() ? "on" : "off";
                assertTrue(thumb.getScaleX() < 1, name);
                assertEquals(0, thumb.getBackground().getOutsets().getLeft(), name);
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                control.getScene().getRoot().applyCss();
                assertEquals(1, thumb.getScaleX(), name);
                assertEquals(1, thumb.getScaleY(), name);
                var outsets = thumb.getBackground().getOutsets();
                assertEquals(40, thumb.getWidth() + outsets.getLeft() + outsets.getRight(), name + " state layer");
                assertEquals(40, thumb.getHeight() + outsets.getTop() + outsets.getBottom(), name + " state layer");
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 10));
                control.getScene().getRoot().applyCss();
                assertTrue(thumb.getScaleX() < 1, name + " released");
                assertEquals(0, thumb.getBackground().getOutsets().getLeft(), name + " released");
            }
        });
    }

    // A transition fades fill by fill, so every state needs the same fills. A track with only one fill when on would
    // start in the color of the outline, and a handle without the fill of the state layer would start in the color of
    // that layer after a press.
    @FxTest
    public void androidStatesHaveTheSameFills() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.ANDROID, off, on);
            for (Switch control : new Switch[]{off, on}) {
                var thumb = (Region) thumb(control);
                String name = control.isSelected() ? "on" : "off";
                assertEquals(2, track(control).getBackground().getFills().size(), name + " outline and fill");
                assertEquals(2, thumb.getBackground().getFills().size(), name + " state layer and handle");
                control.arm();
                control.getScene().getRoot().applyCss();
                assertEquals(2, thumb.getBackground().getFills().size(), name + " pressed");
            }
        });
    }

    // MaterialSwitch as measured on the S20, which is the Views scheme of Android. The handle changes its size in place
    // in about 70 ms. The color changes together with the track, during the 250 ms in which the thumb moves across.
    @FxTest
    public void androidHandleChangesOnItsWay() throws Exception {
        var control = new Switch();
        for (boolean reducedMotion : new boolean[]{false, true}) {
            var scene = FxTestToolkit.showScene(() -> {
                var content = new Scene(new VBox(control), 393, 600);
                content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                return content;
            }, 393, 600);
            // after the show, because a MobileTheme installed by another test sets the motion of the scene there
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(scene, reducedMotion ? Animations.OFF : Animations.FULL);
                MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.VIEWS);
            });
            FxTestToolkit.waitForEvents();
            for (boolean on : new boolean[]{true, false}) {
                String what = (on ? "on" : "off") + (reducedMotion ? " without motion" : "");
                var events = new ArrayList<TransitionEvent>();
                EventHandler<TransitionEvent> onTransition = events::add;
                var thumb = (Region) FxTestToolkit.runAndWait(() -> thumb(control));
                FxTestToolkit.runAndWait(() -> {
                    control.addEventHandler(TransitionEvent.ANY, onTransition);
                    control.setSelected(on);
                });
                if (reducedMotion) {
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> assertEquals(List.of(), events, what));
                } else {
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() ->
                            ended(events, thumb, "-fx-background-color") != null && ended(events, track(control), "-fx-background-color") != null));
                    FxTestToolkit.runAndWait(() -> {
                        assertEquals(Motion.SWITCH_HANDLE_GROW, ended(events, thumb, "-fx-scale-x"), what + " size");
                        assertEquals(Motion.SWITCH_HANDLE_GROW, ended(events, thumb, "-fx-scale-y"), what + " size");
                        assertEquals(Motion.SWITCH_SLIDE, ended(events, thumb, "-fx-background-color"), what + " handle's color");
                        assertEquals(Motion.SWITCH_SLIDE, ended(events, track(control), "-fx-background-color"), what + " track");
                    });
                }
                FxTestToolkit.runAndWait(() -> {
                    control.removeEventHandler(TransitionEvent.ANY, onTransition);
                    assertEquals(on ? 0.857 : 0.571, thumb.getScaleX(), what);
                });
            }
        }
    }

    // Switch in Compose changes the colors at once. The size of the handle and the position of the thumb are on
    // FastSpatial, which only overshoots with the expressive scheme. The size snaps while pressed
    // (androidThumbGrowsInItsStateLayerWhileHeld).
    @FxTest
    public void androidSchemesSpringTheThumb() throws Exception {
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            var control = FxTestToolkit.runAndWait(() -> new Switch());
            var scene = FxTestToolkit.showScene(() -> {
                var content = new Scene(new VBox(control), 393, 600);
                content.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                return content;
            }, 393, 600);
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(scene, Animations.FULL);
                MotionScenes.setAndroidMotion(scene, scheme);
            });
            FxTestToolkit.waitForEvents();
            var events = new ArrayList<TransitionEvent>();
            var thumb = (Region) FxTestToolkit.runAndWait(() -> thumb(control));
            double end = FxTestToolkit.runAndWait(() -> track(control).getWidth() - track(control).snappedLeftInset()
                    - track(control).snappedRightInset() - thumb.getWidth());
            double[] farthest = {0};
            FxTestToolkit.runAndWait(() -> {
                control.addEventHandler(TransitionEvent.ANY, events::add);
                thumb.translateXProperty().addListener((obs, old, x) -> farthest[0] = Math.max(farthest[0], x.doubleValue()));
                control.setSelected(true);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() ->
                    ended(events, thumb, "-fx-scale-x") != null && thumb.getTranslateX() == end));
            FxTestToolkit.runAndWait(() -> {
                var spring = Motion.Token.FAST_SPATIAL.getSpring(scheme, false);
                var size = ended(events, thumb, "-fx-scale-x");
                assertEquals(scheme == MobileTheme.AndroidMotion.STANDARD ? 165 : 350, size.toMillis(), scheme + " size");
                assertNull(ended(events, thumb, "-fx-background-color"), scheme + " handle's color at once");
                assertNull(ended(events, track(control), "-fx-background-color"), scheme + " track's color at once");
                assertEquals(scheme == MobileTheme.AndroidMotion.EXPRESSIVE, farthest[0] > end + 0.5, scheme + " past the end " + farthest[0]
                        + " of " + end + " with " + spring);
                assertEquals(0.857, thumb.getScaleX(), scheme.name());
            });
        }
    }

    // UISwitch under Reduce Motion, as measured on iOS 27. The knob still slides and is at rest about 0.39 s after the
    // tap, but it does not stretch. MaterialSwitch has no such setting and slides as with full motion.
    @FxTest
    public void knobSlidesUnderReducedMotion() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var control = FxTestToolkit.runAndWait(() -> new Switch());
            var scene = FxTestToolkit.showScene(() -> {
                var content = new Scene(new VBox(control), 393, 600);
                content.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return content;
            }, 393, 600);
            FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, Animations.REDUCED));
            FxTestToolkit.waitForEvents();
            double end = FxTestToolkit.runAndWait(() -> track(control).getWidth() - track(control).snappedLeftInset()
                    - track(control).snappedRightInset() - ((Region) thumb(control)).getWidth());
            assertTrue(end > 0, platform.name());
            FxTestToolkit.runAndWait(() -> {
                assertTrue(Motion.isReduced(control), platform.name());
                control.setSelected(true);
                assertEquals(0, thumb(control).getTranslateX(), platform + " right after the change");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> thumb(control).getTranslateX() == end));
        }
    }

    // how long the transition of the CSS property took on the node, null while it has not ended
    private static Duration ended(List<TransitionEvent> events, Node node, String property) {
        return events.stream()
                .filter(event -> event.getEventType() == TransitionEvent.END && event.getTarget() == node
                        && event.getPropertyName().equals(property))
                .map(TransitionEvent::getElapsedTime)
                .findFirst()
                .orElse(null);
    }

    private static void layOut(MobileOs platform, Node... nodes) {
        var root = new StackPane();
        for (Node node : nodes) {
            root.getChildren().add(new StackPane(node));
        }
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // the thumb jumps
        scene.getPreferences().setReducedMotion(true);
        // the first pass creates the skin
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static StackPane track(ToggleButton control) {
        return (StackPane) control.lookup(".track");
    }

    private static Node thumb(ToggleButton control) {
        return control.lookup(".thumb");
    }

    // at x in the control, vertically in its middle, as the event carries scene coordinates
    private static MouseEvent mouse(Node control, EventType<MouseEvent> type, double x) {
        return mouse(control, type, x, control.getLayoutBounds().getHeight() / 2);
    }

    private static MouseEvent mouse(Node control, EventType<MouseEvent> type, double x, double y) {
        var scene = control.localToScene(x, y);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}
