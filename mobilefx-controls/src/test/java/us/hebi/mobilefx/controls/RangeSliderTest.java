package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The low value stays under the high value in the model and under a finger. A press takes the nearer thumb, values snap
 * on the release, and keys and screen readers move one thumb. Android has the Material tracks around the handles, and
 * iOS the thumbs of UISlider. A drag in a side sheet or a scrolling page stays with the thumb.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class RangeSliderTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void lowStaysUnderHigh() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            slider.setLow(90);
            assertEquals(70, slider.getLow(), "stops at high");
            slider.setHigh(10);
            assertEquals(70, slider.getHigh(), "stops at low");
            slider.setLow(-5);
            assertEquals(0, slider.getLow());
            slider.setHigh(120);
            assertEquals(100, slider.getHigh());

            slider.setMin(50);
            assertEquals(50, slider.getLow());
            assertEquals(100, slider.getHigh());
            slider.setMax(40);
            assertEquals(40, slider.getMin());
            assertEquals(40, slider.getLow());
            assertEquals(40, slider.getHigh());

            var negative = new RangeSlider(-100, -50, -80, -60);
            assertEquals(-80, negative.getLow());
            assertEquals(-60, negative.getHigh());
        });
    }

    @FxTest
    public void materialTracks() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.ANDROID, true);
            assertEquals(48, slider.getHeight());
            var low = part(slider, "thumb", "low");
            var high = part(slider, "thumb", "high");
            assertEquals(4, low.getWidth());
            assertEquals(44, low.getHeight());
            var lowTrack = part(slider, "inactive-track", "low");
            var active = part(slider, "active-track", null);
            var highTrack = part(slider, "inactive-track", "high");
            assertEquals(16, active.getHeight());
            assertEquals(low.getLayoutX() - 6, lowTrack.getLayoutX() + lowTrack.getWidth(), 1);
            assertEquals(low.getLayoutX() + 4 + 6, active.getLayoutX(), 1);
            assertEquals(high.getLayoutX() - 6, active.getLayoutX() + active.getWidth(), 1);
            assertEquals(high.getLayoutX() + 4 + 6, highTrack.getLayoutX(), 1);
            assertEquals(slider.getWidth(), highTrack.getLayoutX() + highTrack.getWidth(), 1);
            assertTrue(part(slider, "stop", "low").isVisible());
            assertTrue(part(slider, "stop", "high").isVisible());
            // the middle of the handle stays half a handle width inside both ends
            assertEquals(2 + 0.2 * (slider.getWidth() - 4), center(low), 1);

            slider.setLow(0);
            assertFalse(lowTrack.isVisible());
            assertFalse(part(slider, "stop", "low").isVisible(), "covered by the handle at the end");
        });
    }

    @FxTest
    public void cupertinoThumbs() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.IOS, true);
            assertEquals(44, slider.getHeight());
            var low = part(slider, "thumb", "low");
            var high = part(slider, "thumb", "high");
            assertEquals(26, low.getWidth());
            assertEquals(26, low.getHeight());
            // a single track that is tinted between the middles of the thumbs
            var active = part(slider, "active-track", null);
            assertEquals(center(low), active.getLayoutX(), 1);
            assertEquals(center(high), active.getLayoutX() + active.getWidth(), 1);
            assertEquals(center(low), part(slider, "inactive-track", "low").getLayoutX() + part(slider, "inactive-track", "low").getWidth(), 1);
            assertFalse(part(slider, "stop", "low").isVisible() && part(slider, "stop", "low").getWidth() > 0, "no stop dots");
        });
    }

    @FxTest
    public void pressTakesTheNearerThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.ANDROID, true);
            tap(slider, xOf(slider, 50));
            assertEquals(20, slider.getLow());
            assertEquals(50, slider.getHigh(), 1, "70 is nearer than 20");
            tap(slider, xOf(slider, 30));
            assertEquals(30, slider.getLow(), 1);
            assertEquals(50, slider.getHigh(), 1);
            tap(slider, xOf(slider, 95));
            assertEquals(95, slider.getHigh(), 1);
        });
    }

    // The handle of Material is a bar of 4 x 44 dp across the 16 dp track. A finger can also grab it at the top, beside
    // the bar.
    @FxTest
    public void pressAtAHandlesTopTakesIt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.ANDROID, true);
            var high = part(slider, "thumb", "high");
            assertEquals(48, slider.getHeight());
            double dy = high.getLayoutY() + 2 - slider.getHeight() / 2;
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 70) + 6, dy));
            assertEquals(70, slider.getHigh(), 3, "the handle where it was");
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 85), dy));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 85), dy));
            assertEquals(85, slider.getHigh(), 1, "follows the finger");
            assertEquals(20, slider.getLow());
        });
    }

    @FxTest
    public void thumbsDoNotCross() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.ANDROID, true);
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 20)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 90)));
            assertEquals(70, slider.getLow(), "stops at the other");
            assertEquals(70, slider.getHigh());
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 40)));
            assertEquals(40, slider.getLow(), 1, "still the low thumb");
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 40)));

            // with both thumbs on top of each other, the first drag decides which one moves
            slider.setLow(70);
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 70)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 85)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 85)));
            assertEquals(70, slider.getLow(), 1);
            assertEquals(85, slider.getHigh(), 1);
        });
    }

    @FxTest
    public void cupertinoGrabsOnlyNearAThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.IOS, true);
            tap(slider, xOf(slider, 45));
            assertEquals(20, slider.getLow(), "no tap to value");
            assertEquals(70, slider.getHigh());
            // grabbed 10 px right of the middle, the thumb follows from there
            double grab = center(part(slider, "thumb", "high")) + 10;
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, grab));
            assertEquals(70, slider.getHigh(), "no jump");
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, grab + xOf(slider, 80) - xOf(slider, 70)));
            assertEquals(80, slider.getHigh(), 0.5);
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, grab));
        });
    }

    @FxTest
    public void snapsOnTheRelease() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            slider.setSnapToTicks(true);
            layOut(slider, MobileOs.ANDROID, true);
            var bubble = part(slider, "value-indicator", "low");
            assertFalse(bubble.isVisible());
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 20)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 36)));
            slider.applyCss();
            assertEquals(36, slider.getLow(), 1, "a drag snaps only on the release");
            assertTrue(bubble.isVisible());
            assertFalse(part(slider, "value-indicator", "high").isVisible(), "only over the pressed thumb");
            assertEquals("25", ((Label) bubble.getChildrenUnmodifiable().getFirst()).getText(), "where the release will snap to");
            var thumb = part(slider, "thumb", "low");
            assertEquals(center(thumb), bubble.getLayoutX() + bubble.getWidth() / 2, 1);
            assertEquals(thumb.getLayoutY() - 4, bubble.getLayoutY() + bubble.getHeight(), 1);
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 36)));
            slider.applyCss();
            assertEquals(25, slider.getLow());
            assertFalse(bubble.isVisible());
        });
    }

    @FxTest
    public void noBubbleOnIos() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            slider.setSnapToTicks(true);
            layOut(slider, MobileOs.IOS, true);
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, center(part(slider, "thumb", "low"))));
            slider.applyCss();
            assertFalse(part(slider, "value-indicator", "low").isVisible());
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, center(part(slider, "thumb", "low"))));
        });
    }

    @FxTest
    public void keysMoveTheFocusedThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.ANDROID, true);
            key(slider, KeyCode.RIGHT);
            assertEquals(30, slider.getLow(), "the low thumb until another is pressed");
            tap(slider, xOf(slider, 70));
            key(slider, KeyCode.LEFT);
            assertEquals(60, slider.getHigh(), 1);
            assertEquals(30, slider.getLow());
            slider.setSnapToTicks(true);
            key(slider, KeyCode.UP);
            assertEquals(75, slider.getHigh(), "by a tick, onto a tick");
        });
    }

    @FxTest
    public void homeAndEndStopAtTheOtherThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.ANDROID, true);
            key(slider, KeyCode.END);
            assertEquals(70, slider.getLow(), "low stops at high");
            key(slider, KeyCode.HOME);
            assertEquals(0, slider.getLow());
            tap(slider, xOf(slider, 70));
            key(slider, KeyCode.HOME);
            assertEquals(0, slider.getHigh(), "high stops at low");
            assertEquals(0, slider.getLow());
            key(slider, KeyCode.END);
            assertEquals(100, slider.getHigh());
        });
    }

    @FxTest
    public void thumbsAreSliders() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.IOS, true);
            assertEquals(AccessibleRole.PARENT, slider.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            var low = part(slider, "thumb", "low");
            var high = part(slider, "thumb", "high");
            assertEquals(AccessibleRole.SLIDER, low.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Range start", low.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals("Range end", high.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals(20.0, low.queryAccessibleAttribute(AccessibleAttribute.VALUE));
            assertEquals(0.0, high.queryAccessibleAttribute(AccessibleAttribute.MIN_VALUE));
            assertEquals(100.0, high.queryAccessibleAttribute(AccessibleAttribute.MAX_VALUE));
            assertSame(low, slider.queryAccessibleAttribute(AccessibleAttribute.FOCUS_ITEM));

            high.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(80, slider.getHigh());
            assertSame(high, slider.queryAccessibleAttribute(AccessibleAttribute.FOCUS_ITEM));
            low.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(10, slider.getLow());
            low.executeAccessibleAction(AccessibleAction.SET_VALUE, 95.0);
            assertEquals(80, slider.getLow(), "stops at high");
            slider.setDisable(true);
            low.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(80, slider.getLow(), "disabled");
        });
    }

    @FxTest
    public void dragInASideSheetStaysWithTheThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var side = new SideSheet("Filters", slider);
            side.show(host);
            host.applyCss();
            host.layout();
            // towards the end edge, which would close the sheet
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 70)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 80)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 90)));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 90)));
            assertEquals(90, slider.getHigh(), 1);
            assertTrue(side.isShowing());
            assertEquals(0, side.getPanel().getTranslateX(), 1e-9);
        });
    }

    @FxTest
    public void grabbedThumbFollowsAFingerOffTheSlider() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (boolean high : new boolean[]{false, true}) {
                    String thumb = platform + (high ? " high" : " low");
                    var slider = new RangeSlider(0, 100, 20, 70);
                    var scroll = inAPage(slider, platform);
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, high ? 70 : 20)));
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, high ? 80 : 30)));
                    // 200 px above and below the slider, then past its end
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, high ? 90 : 40), -200));
                    assertEquals(high ? 90 : 40, value(slider, high), 1, thumb + " with the finger above");
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, high ? 75 : 25), 200));
                    assertEquals(high ? 75 : 25, value(slider, high), 1, thumb + " with the finger below");
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, high ? slider.getWidth() + 100 : -100, 200));
                    assertEquals(high ? 100 : 0, value(slider, high), thumb + " with the finger past the end");
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, high ? 85 : 35), -200));
                    assertEquals(0, Scrolling.getVerticalOffset(scroll), thumb + ": the page stays");

                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, high ? 85 : 35), -200));
                    assertEquals(high ? 85 : 35, value(slider, high), 1, thumb + " stays at the release");
                    assertEquals(high ? 20 : 70, value(slider, !high), thumb + ": the other thumb");
                    assertFalse(part(slider, "thumb", high ? "high" : "low").getPseudoClassStates().contains(PRESSED));
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 50), -200));
                    assertEquals(high ? 85 : 35, value(slider, high), 1, thumb + " after the release");

                    // a drag up from a thumb scrolls the page
                    double grab = center(part(slider, "thumb", high ? "high" : "low"));
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, grab));
                    for (double dy = -10; dy >= -60; dy -= 10) {
                        slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, grab, dy));
                    }
                    slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, grab, -60));
                    assertTrue(Scrolling.getVerticalOffset(scroll) > 0, thumb + ": the page scrolls");
                    assertEquals(high ? 85 : 35, value(slider, high), 1, thumb + " under a scroll");
                }
            }
        });
    }

    @FxTest
    public void valueByCodeSpringsOnIos() throws Exception {
        var slider = FxTestToolkit.runAndWait(() -> {
            var created = new RangeSlider(0, 100, 20, 70);
            layOut(created, MobileOs.IOS, false);
            return created;
        });
        var high = FxTestToolkit.runAndWait(() -> part(slider, "thumb", "high"));
        double start = FxTestToolkit.runAndWait(() -> center(high));
        double target = FxTestToolkit.runAndWait(() -> {
            slider.setHigh(90);
            assertEquals(start, center(high), 0.5, "still where it was");
            return xOf(slider, 90);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> Math.abs(center(high) - target) < 0.5));
    }

    @FxTest
    public void reducedMotionJumps() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new RangeSlider(0, 100, 20, 70);
            layOut(slider, MobileOs.IOS, true);
            slider.setHigh(90);
            assertEquals(xOf(slider, 90), center(part(slider, "thumb", "high")), 0.5);
        });
    }

    private static void layOut(RangeSlider slider, MobileOs platform, boolean reducedMotion) {
        var root = new StackPane(slider);
        var scene = new Scene(root, 300, 300);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        slider.setPrefWidth(300);
        root.applyCss();
        root.layout();
    }

    // in a page that is longer than the screen and scrolls with the scroller of the theme, below a gap
    private static ScrollPane inAPage(RangeSlider slider, MobileOs platform) {
        var above = new Region();
        above.setMinHeight(250);
        var below = new Region();
        below.setMinHeight(2000);
        var scroll = new ScrollPane(new VBox(above, slider, below));
        scroll.setFitToWidth(true);
        var scene = new Scene(scroll, 300, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        FingerScroller.install(scroll);
        // the first pass creates the skins
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        return scroll;
    }

    private static double value(RangeSlider slider, boolean high) {
        return high ? slider.getHigh() : slider.getLow();
    }

    private static Region part(RangeSlider slider, String styleClass, String side) {
        return (Region) slider.getChildrenUnmodifiable().stream()
                .filter(child -> child.getStyleClass().contains(styleClass) && (side == null || child.getStyleClass().contains(side)))
                .findFirst().orElseThrow();
    }

    private static double center(Region thumb) {
        return thumb.getLayoutX() + thumb.getWidth() / 2;
    }

    // the x of the thumb center at the value, which is half of an unpressed thumb inside at either end
    private static double xOf(RangeSlider slider, double value) {
        double reach = Math.max(part(slider, "thumb", "low").getWidth(), part(slider, "thumb", "high").getWidth()) / 2;
        return reach + value / 100 * (slider.getWidth() - 2 * reach);
    }

    private static void tap(RangeSlider slider, double x) {
        slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, x));
        slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, x));
    }

    private static void key(RangeSlider slider, KeyCode code) {
        slider.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    // at x in the node, vertically in its middle, as the event carries scene coordinates, picked on the node
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x) {
        return mouse(node, type, x, 0);
    }

    // dy below the middle of the node
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x, double dy) {
        var scene = node.localToScene(x, node.getLayoutBounds().getHeight() / 2 + dy);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, new PickResult(node, scene.getX(), scene.getY()));
    }

    private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

}
