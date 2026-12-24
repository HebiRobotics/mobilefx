package us.hebi.mobilefx.controls;

import com.sun.glass.events.KeyEvent;
import com.sun.glass.events.TouchEvent;
import com.sun.glass.ui.View;
import com.sun.javafx.stage.WindowHelper;
import com.sun.javafx.tk.quantum.WindowStage;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.sun.glass.events.MouseEvent.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Fingers as the hosts' glass reports them, every finger a touch point and the first one also the mouse: the thumb
 * stays within the base, the dead zone and an axis lock shape the values, a lifted thumb springs back and then
 * rests, a dynamic stick appears under the finger, two fingers drive two sticks at once and the haptic ticks
 * come once per crossing. An axis lock's base is a pill the thumb stays inside, a held stick is :active, and the
 * size classes size it
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class JoystickTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @AfterEach
    public void noHaptics() {
        FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(null));
    }

    @FxTest
    public void sizesFromTheStylesheet() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var stick = FxTestToolkit.runAndWait(Joystick::new);
            show(platform, false, stick);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(120, stick.getWidth(), platform.name());
                assertEquals(120, stick.getHeight(), platform.name());
                assertEquals(120, part(stick, "base").getWidth(), platform.name());
                assertEquals(60, part(stick, "thumb").getWidth(), platform.name());
                assertEquals(new Point2D(0, 0), thumbOffset(stick), platform.name());
            });
        }
    }

    @Test
    public void thumbStaysWithinTheBase() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        var fingers = show(MobileOs.IOS, false, stick);
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(stick.isActive());
            assertEquals(0, stick.getX());
            assertEquals(0, stick.getY());
        });
        fingers.move(1, middle.add(200, 0));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, stick.getX(), 1e-9);
            assertEquals(0, stick.getY(), 1e-9);
            assertEquals(60, thumbOffset(stick).getX(), 0.5, "the thumb's middle on the rim");
        });
        fingers.move(1, middle.add(-100, -100));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(-Math.sqrt(0.5), stick.getX(), 1e-2, "up and left, clamped to the circle");
            assertEquals(Math.sqrt(0.5), stick.getY(), 1e-2, "up is positive");
            assertEquals(60, thumbOffset(stick).magnitude(), 1, "at a whole pixel");
        });
        fingers.up(1);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(stick.isActive());
            assertEquals(0, stick.getX(), "at once at the lift");
            assertEquals(0, stick.getY());
        });
    }

    @Test
    public void deadZoneGivesZero() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        FxTestToolkit.runAndWait(() -> stick.setDeadZone(0.2));
        var fingers = show(MobileOs.IOS, false, stick);
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        // 10 of 60 px is inside 20 %
        fingers.move(1, middle.add(10, 0));
        FxTestToolkit.runAndWait(() -> assertEquals(0, stick.getX()));
        // 36 of 60 px is 60 %, half way from the dead zone to the rim
        fingers.move(1, middle.add(36, 0));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(0.5, stick.getX(), 1e-9);
            assertEquals(36, thumbOffset(stick).getX(), 0.5, "the thumb itself follows the finger");
        });
        fingers.up(1);
    }

    @Test
    public void axisLock() throws Exception {
        var horizontal = FxTestToolkit.runAndWait(Joystick::new);
        var vertical = FxTestToolkit.runAndWait(Joystick::new);
        FxTestToolkit.runAndWait(() -> {
            horizontal.setAxis(Joystick.Axis.HORIZONTAL);
            vertical.setAxis(Joystick.Axis.VERTICAL);
        });
        var fingers = show(MobileOs.ANDROID, false, horizontal, vertical);
        for (Joystick stick : List.of(horizontal, vertical)) {
            boolean sideways = stick == horizontal;
            String axis = stick.getAxis().name();
            var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
            fingers.down(1, middle);
            fingers.move(1, middle.add(12, -12));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(sideways ? 12 : 0, thumbOffset(stick).getX(), 0.5, axis);
                assertEquals(sideways ? 0 : -12, thumbOffset(stick).getY(), 0.5, axis);
                assertEquals(sideways ? (12 / 24.0 - 0.1) / 0.9 : 0, stick.getX(), 1e-9, axis);
                assertEquals(sideways ? 0 : (12 / 24.0 - 0.1) / 0.9, stick.getY(), 1e-9, axis);
            });
            fingers.move(1, middle.add(80, -80));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(1, Math.abs(stick.getX() + stick.getY()), 1e-9, axis);
                assertEquals(24, thumbOffset(stick).magnitude(), 0.5, axis + ": 6 px from the thumb to the pill's end as to its sides");
            });
            fingers.up(1);
        }
    }

    @FxTest
    public void axisLockIsAPill() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        FxTestToolkit.runAndWait(() -> stick.setAxis(Joystick.Axis.HORIZONTAL));
        show(MobileOs.IOS, false, stick);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(stick.getPseudoClassStates().contains(PseudoClass.getPseudoClass("horizontal")));
            assertEquals(120, part(stick, "base").getWidth());
            assertEquals(72, part(stick, "base").getHeight(), "the thumb and 6 px on either side");
            stick.setAxis(Joystick.Axis.VERTICAL);
            stick.applyCss();
            stick.layout();
            assertFalse(stick.getPseudoClassStates().contains(PseudoClass.getPseudoClass("horizontal")));
            assertTrue(stick.getPseudoClassStates().contains(PseudoClass.getPseudoClass("vertical")));
            assertEquals(72, part(stick, "base").getWidth());
            assertEquals(120, part(stick, "base").getHeight());
            stick.setAxis(Joystick.Axis.BOTH);
            stick.applyCss();
            stick.layout();
            assertEquals(120, part(stick, "base").getWidth());
            assertEquals(120, part(stick, "base").getHeight());
        });
    }

    @Test
    public void heldStickIsActive() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        var fingers = show(MobileOs.ANDROID, false, stick);
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(stick.getPseudoClassStates().contains(Gestures.ACTIVE));
            stick.applyCss();
            assertEquals(1.1, part(stick, "thumb").getScaleX(), 1e-9, "the held thumb grows");
        });
        fingers.up(1);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(stick.getPseudoClassStates().contains(Gestures.ACTIVE));
            stick.applyCss();
            assertEquals(1, part(stick, "thumb").getScaleX(), 1e-9);
        });
    }

    @FxTest
    public void sizeClasses() throws Exception {
        var small = FxTestToolkit.runAndWait(Joystick::new);
        var large = FxTestToolkit.runAndWait(Joystick::new);
        FxTestToolkit.runAndWait(() -> {
            small.getStyleClass().add("small");
            large.getStyleClass().addAll("large", "on-media");
            large.setAxis(Joystick.Axis.VERTICAL);
        });
        show(MobileOs.IOS, false, small, large);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(96, part(small, "base").getWidth());
            assertEquals(48, part(small, "thumb").getWidth());
            assertEquals(92, part(large, "base").getWidth(), "a large pill");
            assertEquals(160, part(large, "base").getHeight());
            assertEquals(80, part(large, "thumb").getWidth());
        });
    }

    @FxTest
    public void springsBackAndRests() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        var fingers = show(MobileOs.IOS, false, stick);
        var scene = FxTestToolkit.runAndWait(stick::getScene);
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        fingers.move(1, middle.add(50, 0));
        fingers.up(1);
        FxTestToolkit.runAndWait(() -> assertTrue(thumbOffset(stick).getX() > 40, "still out after the lift " + thumbOffset(stick)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> thumbOffset(stick).magnitude() < 0.5));
        Pulses.waitUntilNoPulses(scene);
        assertEquals(0, Pulses.countPulses(scene, Duration.millis(200)), "no pulses at rest");
        FxTestToolkit.runAndWait(() -> assertEquals(new Point2D(0, 0), thumbOffset(stick)));
    }

    @Test
    public void reducedMotionJumpsBack() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        var fingers = show(MobileOs.IOS, true, stick);
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        fingers.move(1, middle.add(0, 50));
        FxTestToolkit.runAndWait(() -> assertEquals(50, thumbOffset(stick).getY(), 0.5));
        fingers.up(1);
        FxTestToolkit.runAndWait(() -> assertEquals(new Point2D(0, 0), thumbOffset(stick), "at the lift"));
    }

    @FxTest
    public void dynamicStickAppearsUnderTheFinger() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        FxTestToolkit.runAndWait(() -> {
            stick.setDynamic(true);
            stick.setPrefSize(360, 300);
            stick.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        });
        var fingers = show(MobileOs.ANDROID, false, stick);
        var base = part(stick, "base");
        var thumb = part(stick, "thumb");
        FxTestToolkit.runAndWait(() -> {
            assertFalse(base.isVisible(), "nothing until a finger");
            assertFalse(thumb.isVisible());
        });
        var press = FxTestToolkit.runAndWait(() -> stick.localToScene(200, 150));
        fingers.down(1, press);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(base.isVisible());
            assertEquals(new Point2D(200, 150), center(base), "under the finger");
            assertEquals(new Point2D(200, 150), center(thumb));
            assertEquals(0, stick.getX());
        });
        fingers.move(1, press.add(30, 0));
        FxTestToolkit.runAndWait(() -> assertEquals((30 / 60.0 - 0.1) / 0.9, stick.getX(), 1e-9));
        fingers.up(1);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(base.isVisible(), "gone at the lift");
            assertFalse(thumb.isVisible());
            assertEquals(0, stick.getX());
        });
        // near a corner the base stays whole inside the area
        fingers.down(1, FxTestToolkit.runAndWait(() -> stick.localToScene(10, 290)));
        FxTestToolkit.runAndWait(() -> assertEquals(new Point2D(60, 240), center(base)));
        fingers.up(1);
    }

    // the second finger has no mouse, JavaFX synthesizes one only for the first
    @Test
    public void twoFingersDriveTwoSticks() throws Exception {
        var left = FxTestToolkit.runAndWait(Joystick::new);
        var right = FxTestToolkit.runAndWait(Joystick::new);
        var fingers = show(MobileOs.IOS, false, left, right);
        var leftMiddle = FxTestToolkit.runAndWait(() -> sceneCenter(left));
        var rightMiddle = FxTestToolkit.runAndWait(() -> sceneCenter(right));
        fingers.down(1, leftMiddle);
        fingers.down(2, rightMiddle);
        fingers.move(1, leftMiddle.add(0, -60));
        fingers.move(2, rightMiddle.add(60, 0));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(left.isActive());
            assertTrue(right.isActive());
            assertEquals(0, left.getX(), 1e-9);
            assertEquals(1, left.getY(), 1e-9);
            assertEquals(1, right.getX(), 1e-9);
            assertEquals(0, right.getY(), 1e-9);
        });
        // the first finger lifts, the second goes on
        fingers.up(1);
        fingers.move(2, rightMiddle.add(0, 60));
        FxTestToolkit.runAndWait(() -> {
            assertFalse(left.isActive());
            assertEquals(0, left.getY());
            assertEquals(0, right.getX(), 1e-9);
            assertEquals(-1, right.getY(), 1e-9);
        });
        // and the first one comes back to the left stick while the second still holds the right
        fingers.down(3, leftMiddle);
        fingers.move(3, leftMiddle.add(-60, 0));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(-1, left.getX(), 1e-9);
            assertEquals(-1, right.getY(), 1e-9);
        });
        fingers.up(2);
        fingers.up(3);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(left.isActive());
            assertFalse(right.isActive());
        });
    }

    @Test
    public void ticksOncePerCrossing() throws Exception {
        var haptics = new ArrayList<MobileTheme.Haptic>();
        FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(haptics::add));
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        var fingers = show(MobileOs.ANDROID, false, stick);
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        fingers.move(1, middle.add(3, 0));
        fingers.move(1, middle.add(20, 0));
        fingers.move(1, middle.add(30, 0));
        fingers.move(1, middle.add(80, 0));
        fingers.move(1, middle.add(58, 0));
        fingers.move(1, middle.add(90, 0));
        FxTestToolkit.runAndWait(() -> assertEquals(List.of(MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.THRESHOLD), haptics,
                "out of the dead zone once and to the rim once, a tremble at the rim does not tick again"));
        fingers.move(1, middle.add(20, 0));
        fingers.move(1, middle.add(90, 0));
        FxTestToolkit.runAndWait(() -> assertEquals(MobileTheme.Haptic.THRESHOLD, haptics.get(haptics.size() - 1), "back from inside"));
        fingers.up(1);
        haptics.clear();
        FxTestToolkit.runAndWait(() -> stick.setHapticFeedback(false));
        fingers.down(1, middle);
        fingers.move(1, middle.add(90, 0));
        fingers.up(1);
        FxTestToolkit.runAndWait(() -> assertEquals(List.of(), haptics));
    }

    // a drag on a stick in a scrolling page is the stick's either way
    @Test
    public void staysWithTheStickInAScrollingPage() throws Exception {
        var stick = FxTestToolkit.runAndWait(Joystick::new);
        var scroll = FxTestToolkit.runAndWait(() -> {
            var above = new Region();
            above.setMinHeight(100);
            var below = new Region();
            below.setMinHeight(2000);
            var page = new ScrollPane(new VBox(above, stick, below));
            page.setFitToWidth(true);
            FingerScroller.install(page);
            return page;
        });
        var scene = FxTestToolkit.showScene(() -> themed(new MobileRoot(scroll), MobileOs.IOS), 393, 600);
        FxTestToolkit.waitForEvents();
        var fingers = FxTestToolkit.runAndWait(() -> new Fingers(scene));
        var middle = FxTestToolkit.runAndWait(() -> sceneCenter(stick));
        fingers.down(1, middle);
        for (int step = 1; step <= 6; step++) {
            fingers.move(1, middle.add(0, 10 * step));
        }
        FxTestToolkit.runAndWait(() -> {
            assertEquals(0, Scrolling.getVerticalOffset(scroll), "the page stays");
            assertEquals(-1, stick.getY(), 1e-3, "the finger at whole pixels");
        });
        fingers.up(1);
    }

    // a finger that stops a flinging page drags the page and never presses the stick, as in UIKit and Compose
    @FxTest
    public void leavesAPressThatCatchesAFlingToThePage() throws Exception {
        var stick = new Joystick();
        var above = new Region();
        above.setMinHeight(400);
        var below = new Region();
        below.setMinHeight(4000);
        var scroll = new ScrollPane(new VBox(above, stick, below));
        scroll.setFitToWidth(true);
        var scrolling = FingerScroller.install(scroll);
        long[] nanos = {0};
        // [ns] of a 60 Hz frame
        long frame = 1_000_000_000L / 60;
        scrolling.nanoTime = () -> nanos[0];
        var scene = FxTestToolkit.showScene(() -> themed(new MobileRoot(scroll), MobileOs.ANDROID), 393, 600);
        FxTestToolkit.waitForEvents();
        var fingers = new Fingers(scene);
        var actives = new ArrayList<Boolean>();
        stick.activeProperty().addListener((obs, was, is) -> actives.add(is));
        var from = new Point2D(200, 560);
        fingers.down(1, from);
        for (int step = 1; step <= 5; step++) {
            nanos[0] += frame;
            fingers.move(1, from.add(0, -40 * step));
        }
        fingers.up(1);
        FxTestToolkit.advance(Duration.millis(1000 / 60.0));
        assertTrue(scrolling.fling.running, "the page flings");
        var catchAt = sceneCenter(stick);
        assertTrue(stick.contains(stick.sceneToLocal(catchAt)), "the catch on the stick");
        assertTrue(scroll.contains(scroll.sceneToLocal(catchAt)), "the catch in the viewport");
        fingers.down(2, catchAt);
        double caught = Scrolling.getVerticalOffset(scroll);
        for (int step = 1; step <= 6; step++) {
            nanos[0] += frame;
            fingers.move(2, catchAt.add(0, -10 * step));
        }
        assertTrue(Scrolling.getVerticalOffset(scroll) > caught + 20, "the page follows, at " + Scrolling.getVerticalOffset(scroll)
                + " from " + caught);
        assertEquals(List.of(), actives, "the stick's active changes");
        fingers.up(2);
    }

    private static Fingers show(MobileOs platform, boolean reducedMotion, Joystick... sticks) throws Exception {
        var row = FxTestToolkit.runAndWait(() -> {
            var box = new HBox(40, sticks);
            box.setPadding(new Insets(40));
            return box;
        });
        var scene = FxTestToolkit.showScene(() -> themed(new MobileRoot(row), platform), 800, 500);
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, reducedMotion ? MobileTheme.Animations.REDUCED
                : MobileTheme.Animations.FULL));
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> new Fingers(scene));
    }

    private static Scene themed(Parent root, MobileOs platform) {
        var scene = new Scene(root);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        return scene;
    }

    private static Region part(Joystick stick, String styleClass) {
        return FxTestToolkit.runAndWait(() -> (Region) stick.getChildrenUnmodifiable().stream()
                .filter(child -> child.getStyleClass().contains(styleClass)).findFirst().orElseThrow());
    }

    // of the thumb's middle from the base's
    private static Point2D thumbOffset(Joystick stick) {
        return center(part(stick, "thumb")).subtract(center(part(stick, "base")));
    }

    private static Point2D center(Node part) {
        Bounds bounds = part.getBoundsInParent();
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

    private static Point2D sceneCenter(Node node) {
        var bounds = Nodes.getSceneBounds(node);
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

    /**
     * Fingers as the hosts' glass reports them (GlassViewDelegate.m, monocle's TouchInput): each change a touch event
     * with every finger that is down, the changed one pressed, moved or released and the others still, and the
     * first finger that went down while none was also the mouse, until it lifts
     */
    static final class Fingers {

        Fingers(Scene scene) {
            this.scene = scene;
            view = ((WindowStage) WindowHelper.getPeer(scene.getWindow())).getPlatformWindow().getView();
        }

        void down(long id, Point2D at) {
            FxTestToolkit.runAndWait(() -> {
                down.put(id, at);
                touch(id, TouchEvent.TOUCH_PRESSED);
                if (mouse == null) {
                    mouse = id;
                    mouse(ENTER, BUTTON_NONE, at);
                    mouse(DOWN, BUTTON_LEFT, at);
                }
            });
        }

        void move(long id, Point2D to) {
            FxTestToolkit.runAndWait(() -> {
                down.put(id, to);
                touch(id, TouchEvent.TOUCH_MOVED);
                if (Long.valueOf(id).equals(mouse)) {
                    mouse(DRAG, BUTTON_LEFT, to);
                }
            });
        }

        void up(long id) {
            FxTestToolkit.runAndWait(() -> {
                var at = down.get(id);
                touch(id, TouchEvent.TOUCH_RELEASED);
                down.remove(id);
                if (Long.valueOf(id).equals(mouse)) {
                    mouse(UP, BUTTON_LEFT, at);
                    mouse(EXIT, BUTTON_NONE, at);
                    mouse = null;
                }
            });
        }

        private void touch(long changed, int state) {
            view.notifyBeginTouchEvent(0, true, down.size());
            for (var finger : down.entrySet()) {
                var at = finger.getValue();
                view.notifyNextTouchEvent(finger.getKey() == changed ? state : TouchEvent.TOUCH_STILL, finger.getKey(),
                        (int) at.getX(), (int) at.getY(), screenX(at), screenY(at));
            }
            view.notifyEndTouchEvent();
        }

        private void mouse(int type, int button, Point2D at) {
            int modifiers = type == UP || button != BUTTON_LEFT ? 0 : KeyEvent.MODIFIER_BUTTON_PRIMARY;
            view.getEventHandler().handleMouseEvent(view, System.nanoTime(), type, button, (int) at.getX(), (int) at.getY(),
                    screenX(at), screenY(at), modifiers, false, true);
        }

        private int screenX(Point2D at) {
            return (int) (scene.getWindow().getX() + scene.getX() + at.getX());
        }

        private int screenY(Point2D at) {
            return (int) (scene.getWindow().getY() + scene.getY() + at.getY());
        }

        private final Scene scene;
        private final View view;
        // [scene px] of each finger that is down, in the order they went down
        private final Map<Long, Point2D> down = new LinkedHashMap<>();
        private Long mouse;

    }

}
