package us.hebi.mobilefx.host;

import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.ControlClock;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.host.internal.NativeViewHole;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A touch goes to a native view if JavaFX picks the hole of the view where the touch goes down. The view has to be
 * interactive, and no node may cover it there.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeViewPickTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void installHole() {
        FxTestToolkit.runAndWait(() -> SystemServices.setNativeViewHoleFactories(NativeViewHole::new, null));
    }

    @AfterEach
    public void removeHole() {
        FxTestToolkit.runAndWait(() -> {
            // the stage of FxTestToolkit is shared, so the screen reader tests of later classes would see the view and
            // the field
            if (scene != null) {
                TextInputTest.hide(scene.getRoot());
            }
            SystemServices.setNativeViewHoleFactories(null, null);
        });
    }

    @Test
    public void interactiveViewClaims() throws Exception {
        show();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(7, pick(100, 120));
            assertEquals(0, pick(20, 120), "outside");
            assertEquals(0, pick(100, 300), "outside");
        });
    }

    @Test
    public void viewThatIsNotInteractiveLeavesItToJavaFx() throws Exception {
        show();
        FxTestToolkit.runAndWait(() -> {
            view.setInteractive(false);
            assertEquals(0, pick(100, 120));
            view.setInteractive(true);
            assertEquals(7, pick(100, 120));
        });
    }

    @Test
    public void nodeOverTheViewKeepsIt() throws Exception {
        var root = show();
        FxTestToolkit.runAndWait(() -> {
            var cover = new Rectangle(80, 110, 40, 20);
            root.getChildren().add(cover);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(0, pick(100, 120));
            assertEquals(7, pick(150, 120), "beside the node");
            cover.setMouseTransparent(true);
            assertEquals(7, pick(100, 120));
        });
    }

    @Test
    public void touchOnTheViewTakesTheFocusFromAText() throws Exception {
        var root = show();
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField();
            field.relocate(50, 20);
            root.getChildren().add(field);
            FxTestToolkit.runLayoutPulse(scene);
            field.requestFocus();
            assertEquals(0, touch(20, 120), "outside");
            assertTrue(field.isFocused(), "outside");
            assertEquals(7, touch(100, 120));
            assertFalse(field.isFocused());
            assertEquals(7, touch(100, 120), "hit tested again");
            assertSame(root, scene.getFocusOwner());
        });
    }

    @Test
    public void edgeSwipeStartsOnlyOnAViewThatIsPicked() throws Exception {
        var shell = showShell();
        FxTestToolkit.runAndWait(() -> {
            shell.push(new Page("Page", view));
            FxTestToolkit.runLayoutPulse(scene);
            assertTrue(swipe(5, 250));
            assertFalse(swipe(100, 250), "away from the edge");
            assertFalse(swipe(5, 5), "over the bar");
            var dialog = new Pane();
            ((MobileRoot) scene.getRoot()).showOverlay(dialog);
            FxTestToolkit.runLayoutPulse(scene);
            assertFalse(swipe(5, 250), "under an overlay");
            ((MobileRoot) scene.getRoot()).hideOverlay(dialog);
        });
    }

    // The swipe comes from a UIKit recognizer over the view, which reports a cancel as a lift
    @Test
    public void edgeSwipeOverTheViewSwipesBack() throws Exception {
        var shell = showShell();
        FxTestToolkit.runAndWait(() -> {
            ControlClock.setMode(ControlClock.Mode.MANUAL);
            try {
                var page = new Page("Page", view);
                shell.push(page);
                FxTestToolkit.runLayoutPulse(scene);
                edgeSwipe(100);
                assertSame(page, shell.getCurrentPage(), "short of half");
                edgeSwipe(250);
                assertNotSame(page, shell.getCurrentPage(), "past half");

                shell.push(page);
                FxTestToolkit.runLayoutPulse(scene);
                edgeSwipe(TOUCH_PRESS, 5);
                edgeSwipe(TOUCH_MOVE, 20);
                shell.back();
                assertNull(view.getScene());
                edgeSwipe(TOUCH_LIFT, 100);
            } finally {
                ControlClock.setMode(ControlClock.Mode.SYSTEM);
            }
        });
    }

    @Test
    public void edgeSwipeReportsAThrowingFilter() throws Exception {
        var shell = showShell();
        FxTestToolkit.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            var failure = new IllegalStateException("filter");
            EventHandler<MouseEvent> filter = event -> {
                throw failure;
            };
            ControlClock.setMode(ControlClock.Mode.MANUAL);
            try {
                var page = new Page("Page", view);
                shell.push(page);
                FxTestToolkit.runLayoutPulse(scene);
                scene.addEventFilter(MouseEvent.MOUSE_PRESSED, filter);
                edgeSwipe(250);
                assertEquals(List.of(failure), reported);
                assertSame(page, shell.getCurrentPage());

                scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, filter);
                edgeSwipe(250);
                assertNotSame(page, shell.getCurrentPage(), "the next swipe");
            } finally {
                scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, filter);
                ControlClock.setMode(ControlClock.Mode.SYSTEM);
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    // a finger that rests before it lifts
    private void edgeSwipe(double lift) {
        edgeSwipe(TOUCH_PRESS, 5);
        edgeSwipe(TOUCH_MOVE, 20);
        edgeSwipe(TOUCH_MOVE, lift);
        ControlClock.advance(1_000_000_000L);
        edgeSwipe(TOUCH_LIFT, lift);
        FxTestToolkit.waitForIdle();
    }

    private void edgeSwipe(int phase, double x) {
        HostBridge.edgeSwipe(null, phase, scene.getWindow().getX() + scene.getX() + x, scene.getWindow().getY() + scene.getY() + 250);
    }

    private Shell showShell() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        scene = FxTestToolkit.showScene(() -> {
            view = MobileFx.createNativeView(NativeViewHandle.of(7));
            shell.addTab("Root", Icons.CHECK, new Page("Root", new Pane()));
            var scene = new Scene(new MobileRoot(shell), 300, 400);
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 300, 400);
        return shell;
    }

    private boolean swipe(double x, double y) {
        return HostBridge.edgeSwipeMayStart(null, scene.getWindow().getX() + scene.getX() + x, scene.getWindow().getY() + scene.getY() + y) == 1;
    }

    private Pane show() throws Exception {
        view = FxTestToolkit.runAndWait(() -> MobileFx.createNativeView(NativeViewHandle.of(7)));
        view.setLayoutX(50);
        view.setLayoutY(100);
        view.setPrefSize(200, 100);
        var root = new Pane(view);
        scene = FxTestToolkit.showScene(() -> new Scene(root, 300, 400), 300, 400);
        FxTestToolkit.runAndWait(() -> FxTestToolkit.runLayoutPulse(scene));
        return root;
    }

    // a point of the scene on the screen
    private int pick(double x, double y) {
        return HostBridge.pickNativeView(scene.getWindow().getX() + scene.getX() + x, scene.getWindow().getY() + scene.getY() + y);
    }

    private int touch(double x, double y) {
        return HostBridge.touchNativeView(scene.getWindow().getX() + scene.getX() + x, scene.getWindow().getY() + scene.getY() + y);
    }

    private NativeView view;
    private Scene scene;

    // the phases in mobilefx_host.m
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_MOVE = 1;
    private static final int TOUCH_LIFT = 2;

}
