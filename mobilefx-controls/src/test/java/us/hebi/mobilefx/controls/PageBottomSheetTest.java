package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page's standard bottom sheet, as Compose's BottomSheetScaffold: it shows with the page at its peek without a scrim
 * while the content behind it takes taps, a drag moves it between its detents and never away, it rests where it did
 * when the page shows again, and a null takes it off. A tapped choice moves its check and runs, a shown sheet's also
 * closes and runs once it has gone, and so does an action. The close button runs and closes.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class PageBottomSheetTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void showsWithThePageAtItsPeek() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var content = new StackPane();
                var page = new Page("Map", content);
                var sheet = tallSheet().detents(Detent.height(PEEK), Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                assertTrue(sheet.isShowing(), platform + " without a show");
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform + " at its smallest");
                var scroll = scroll(sheet);
                assertEquals(PEEK, inScene(scroll.getParent().getParent()).getMaxY() - inScene(scroll).getMinY(), 0.5, platform + " peeks");
                assertNull(shell.lookup(".scrim"), platform + " no scrim");
                assertSame(content, pressed(shell, 200, 300), platform + " the content takes taps");
                assertTrue(isIn(pressed(shell, 200, inScene(scroll).getMinY() + 40), sheet), platform + " the sheet its own");

                // neither hide() nor the handle at its largest takes it away
                sheet.hide();
                assertTrue(sheet.isShowing(), platform.name());
                sheet.setSelectedDetent(Detent.LARGE);
                sheet.lookup(".grab").executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform + " collapses");
                assertTrue(sheet.isShowing(), platform.name());
            });
        }
    }

    @TestFx
    public void dragsBetweenItsDetentsButNotAway() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var page = new Page("Map", new StackPane());
                var sheet = tallSheet().detents(Detent.height(PEEK), Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                var scroll = scroll(sheet);
                double peek = scroll.getTranslateY();
                var nanos = clock(scroll);

                // up most of the way, let go at rest
                double y = drag(scroll, nanos, HEIGHT - 150, -(peek - 20), 10);
                release(scroll, nanos, y, 400);
                layOut(shell);
                assertEquals(Detent.LARGE, sheet.getSelectedDetent(), platform.name());
                assertEquals(0, scroll.getTranslateY(), 0.5, platform.name());

                // a fling down goes back to the peek
                y = drag(scroll, nanos, 300, 60, 30);
                release(scroll, nanos, y, 0);
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform.name());
                assertEquals(peek, scroll.getTranslateY(), 0.5, platform.name());

                // and one from there leaves it at the peek, which the finger cannot pull below
                y = drag(scroll, nanos, HEIGHT - 150, 100, 30);
                assertEquals(peek, scroll.getTranslateY(), 0.5, platform + " stops at its smallest");
                release(scroll, nanos, y, 0);
                assertTrue(sheet.isShowing(), platform + " stays");
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform.name());
                assertEquals(peek, scroll.getTranslateY(), 0.5, platform.name());
            });
        }
    }

    // a scroller runs on under UITabBar's capsule, the sheet rests and ends above it
    @TestFx
    public void restsAboveTheFloatingBar() {
        FxPlatform.runAndWait(() -> {
            var rows = new Region();
            rows.setPrefHeight(2000);
            var page = new Page("Map", new ScrollPane(rows));
            var sheet = tallSheet().detents(Detent.height(PEEK), Detent.LARGE);
            page.setBottomSheet(sheet);
            var shell = phone(MobileOs.IOS, page);
            double capsuleTop = inScene(shell.lookup(".tab-bar")).getMinY();
            assertTrue(page.getContentInset() > 0, "under a floating bar");
            var scroll = scroll(sheet);
            assertEquals(PEEK, capsuleTop - inScene(scroll).getMinY(), 0.5, "peeks above the capsule");
            var dock = ModalSheet.of(sheet);
            assertEquals(capsuleTop, dock.localToScene(dock.getClip().getLayoutBounds()).getMaxY(), 0.5, "ends there");
        });
    }

    // each show builds the page's view anew, which docks the sheet again
    @TestFx
    public void restsWhereItDidWhenThePageShowsAgain() {
        FxPlatform.runAndWait(() -> {
            var page = new Page("Map", new StackPane());
            var sheet = tallSheet().detents(Detent.height(PEEK), Detent.LARGE);
            page.setBottomSheet(sheet);
            var two = new Page("Two", new StackPane());
            var shell = new Shell();
            var first = shell.addTab("One", Icons.CHECK, page);
            var second = shell.addTab("Two", Icons.CHECK, two);
            phone(MobileOs.ANDROID, shell);
            sheet.setSelectedDetent(Detent.LARGE);
            shell.select(second);
            layOut(shell);
            shell.select(first);
            layOut(shell);
            assertEquals(Detent.LARGE, sheet.getSelectedDetent());
            assertEquals(0, scroll(sheet).getTranslateY(), 0.5);
            assertTrue(sheet.isShowing());
            sheet.setSelectedDetent(Detent.height(PEEK));
            assertTrue(scroll(sheet).getTranslateY() > 0, "the new view's sheet follows the app");
        });
    }

    @TestFx
    public void nullTakesItOff() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var page = new Page("Map", new StackPane());
                var sheet = tallSheet().detents(Detent.height(PEEK), Detent.LARGE);
                var hidden = new int[1];
                sheet.setOnHidden(event -> hidden[0]++);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                page.setBottomSheet(null);
                layOut(shell);
                assertNull(shell.lookup(".bottom-sheet"), platform.name());
                assertFalse(sheet.isShowing(), platform.name());
                assertFalse(sheet.showingProperty().get(), platform.name());
                assertEquals(1, hidden[0], platform.name());
                assertNull(sheet.getSelectedDetent(), platform.name());
                sheet.setSelectedDetent(Detent.LARGE);
                assertEquals(Detent.LARGE, sheet.getSelectedDetent(), platform + " nothing moves it back");
            });
        }
    }

    // e.g. a ball selected as the finger starts to drag it shows its settings while it drags on
    @TestFx
    public void dockingKeepsTheGestureOnThePage() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var dot = new Region();
                dot.setMaxSize(100, 100);
                var page = new Page("Map", new StackPane(dot));
                var sheet = tallSheet().detents(Detent.height(PEEK), Detent.LARGE);
                var shell = phone(platform, page);
                var heard = new ArrayList<EventType<?>>();
                dot.addEventHandler(MouseEvent.ANY, event -> {
                    if (GESTURE.contains(event.getEventType())) {
                        heard.add(event.getEventType());
                    }
                    // a press alone already keeps its targets, the scene holds on to them once the press is through
                    if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && heard.size() == 2) {
                        page.setBottomSheet(page.getBottomSheet() == null ? sheet : null);
                    }
                });
                var center = dot.localToScene(50, 50);

                // docked on the first drag, and taken off on the next gesture's
                for (int i = 0; i < 2; i++) {
                    heard.clear();
                    double x = center.getX();
                    for (var type : GESTURE) {
                        SceneHelper.processMouseEvent(shell.getScene(), new MouseEvent(type, x, center.getY(), x, center.getY(),
                                MouseButton.PRIMARY, 1, false, false, false, false, type != MouseEvent.MOUSE_RELEASED,
                                false, false, true, false, false, null));
                        layOut(shell);
                        x += 10;
                    }
                    assertEquals(GESTURE, heard, platform + " gesture " + i);
                    assertEquals(i == 0, sheet.isShowing(), platform + " docked " + i);
                }
            });
        }
    }

    @TestFx
    public void choiceMovesTheCheckRunsAndStaysDocked() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var chosen = new ArrayList<String>();
                var page = new Page("Map", new StackPane());
                var sheet = choices(chosen).detents(Detent.LARGE);
                page.setBottomSheet(sheet);
                phone(platform, page);
                var rows = sheet.lookupAll(".choice").toArray(Node[]::new);
                tap(rows[1]);
                assertEquals(List.of("Two"), chosen, platform.name());
                assertEquals(List.of(false, true, false), checked(rows), platform.name());
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    @TestFx
    public void choiceMovesTheCheckRunsAndCloses() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var chosen = new ArrayList<String>();
                var shell = phone(platform, new Page("Map", new StackPane()));
                var sheet = choices(chosen);
                shell.showSheet(sheet);
                layOut(shell);
                var rows = sheet.lookupAll(".choice").toArray(Node[]::new);
                tap(rows[2]);
                assertEquals(List.of("Three"), chosen, platform.name());
                assertEquals(List.of(false, false, true), checked(rows), platform.name());
                assertFalse(sheet.isShowing(), platform + " closes");
            });
        }
    }

    // as Compose's ModalBottomSheet and UIAlertController: the check moves at once, the callback runs once the sheet
    // has gone
    @TestFx
    public void choiceRunsOnceTheSheetHasGone() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var chosen = new ArrayList<String>();
                var shell = phone(platform, new Page("Map", new StackPane()));
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                var sheet = choices(chosen);
                shell.showSheet(sheet);
                var modal = ModalSheet.of(sheet);
                modal.finishMotion();
                layOut(shell);
                var rows = sheet.lookupAll(".choice").toArray(Node[]::new);
                tap(rows[2]);
                assertEquals(List.of(false, false, true), checked(rows), platform.name());
                assertFalse(sheet.isShowing(), platform + " closes");
                assertEquals(List.of(), chosen, platform + " while it leaves");
                modal.finishMotion();
                assertEquals(List.of("Three"), chosen, platform + " once it has gone");
                modal.finishMotion();
                assertEquals(List.of("Three"), chosen, platform + " once");
            });
        }
    }

    @TestFx
    public void actionClosesAndRunsAtOnceWithoutMotion() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.OFF);
                var sheet = new BottomSheet("Robot").action(Icons.REFRESH, "Reboot", () -> runs[0]++);
                shell.showSheet(sheet);
                layOut(shell);
                tap(sheet.lookup(".action"));
                assertFalse(sheet.isShowing(), platform + " closes");
                assertEquals(1, runs[0], platform + " at once without motion");
            });
        }
    }

    @TestFx
    public void aLongHintLeavesTheTitleWhole() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var shell = phone(platform, new Page("Map", new StackPane()));
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.OFF);
                var sheet = new BottomSheet("Robot").action(Icons.PLAY, "Recording guide",
                        "Spin clips, the calibration walk-around in its second tab", () -> {
                        });
                shell.showSheet(sheet);
                layOut(shell);
                var labels = sheet.lookup(".action").lookupAll(".label").stream().map(Label.class::cast).toList();
                var title = labels.stream().filter(label -> !label.getStyleClass().contains("hint")).findFirst().orElseThrow();
                var hint = labels.stream().filter(label -> label.getStyleClass().contains("hint")).findFirst().orElseThrow();
                assertTrue(title.getWidth() >= title.prefWidth(-1) - 0.5, platform + " title whole");
                assertTrue(hint.getWidth() < hint.prefWidth(-1), platform + " hint shortened");
            });
        }
    }

    @TestFx
    public void actionRunsAndStaysDocked() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var runs = new int[1];
                var page = new Page("Map", new StackPane());
                var sheet = new BottomSheet("Robot").action(Icons.REFRESH, "Reboot", () -> runs[0]++);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                tap(sheet.lookup(".action"));
                assertEquals(1, runs[0], platform + " at once");
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    @TestFx
    public void hideRunsOnceTheSheetHasGone() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                var sheet = new BottomSheet("Robot");
                shell.showSheet(sheet);
                var modal = ModalSheet.of(sheet);
                modal.finishMotion();
                sheet.hide(() -> runs[0]++);
                assertFalse(sheet.isShowing(), platform + " closes");
                assertEquals(0, runs[0], platform + " while it leaves");
                modal.finishMotion();
                assertEquals(1, runs[0], platform + " once it has gone");
                modal.finishMotion();
                assertEquals(1, runs[0], platform + " once");
            });
        }
    }

    @TestFx
    public void hideRunsAtOnceWithoutMotion() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.OFF);
                var sheet = new BottomSheet("Robot");
                shell.showSheet(sheet);
                sheet.hide(() -> runs[0]++);
                assertFalse(sheet.isShowing(), platform + " closes");
                assertEquals(1, runs[0], platform + " at once without motion");
            });
        }
    }

    @TestFx
    public void hideRunsAtOnceWhenDocked() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var runs = new int[1];
                var page = new Page("Map", new StackPane());
                var sheet = new BottomSheet("Robot");
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                sheet.hide(() -> runs[0]++);
                assertEquals(1, runs[0], platform + " at once");
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    // the push closes the overlays once more, which finds the sheet gone
    @TestFx
    public void actionThatPushesAPage() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                FxPlatform.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                var detail = new Page("Detail", new StackPane());
                var sheet = new BottomSheet("Robot").action(Icons.REFRESH, "Details", () -> {
                    runs[0]++;
                    shell.push(detail);
                });
                shell.showSheet(sheet);
                var modal = ModalSheet.of(sheet);
                modal.finishMotion();
                layOut(shell);
                tap(sheet.lookup(".action"));
                modal.finishMotion();
                assertEquals(1, runs[0], platform + " once");
                assertSame(detail, shell.currentPageProperty().get(), platform + " pushed");
                assertFalse(shell.isSheetShowing(), platform.name());
            });
        }
    }

    @TestFx
    public void closeButtonRunsAndStaysDocked() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var closed = new int[1];
                var page = new Page("Map", new StackPane());
                var sheet = new BottomSheet("Ball 1").closeAction(() -> closed[0]++);
                page.setBottomSheet(sheet);
                phone(platform, page);
                tap(sheet.lookup(".header > .icon-button"));
                assertEquals(1, closed[0], platform.name());
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    @TestFx
    public void closeButtonRunsAndCloses() {
        for (var platform : PLATFORMS) {
            FxPlatform.runAndWait(() -> {
                var closed = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                var sheet = new BottomSheet("Ball 1").closeAction(() -> closed[0]++);
                shell.showSheet(sheet);
                layOut(shell);
                tap(sheet.lookup(".header > .icon-button"));
                assertEquals(1, closed[0], platform.name());
                assertFalse(sheet.isShowing(), platform + " closes");
            });
        }
    }

    // the first one checked, and the plain action between them neither checks nor unchecks
    private static BottomSheet choices(List<String> chosen) {
        var sheet = new BottomSheet("Modules");
        for (var text : List.of("One", "Two", "Three")) {
            sheet.choice(text, text.equals("One"), () -> chosen.add(text));
            if (text.equals("One")) {
                sheet.action(Icons.REFRESH, "Refresh", () -> {
                });
            }
        }
        return sheet;
    }

    private static List<Boolean> checked(Node[] rows) {
        var checked = new ArrayList<Boolean>();
        for (var row : rows) {
            checked.add(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));
        }
        return checked;
    }

    // in the middle of the node, as the event carries scene coordinates
    private static void tap(Node node) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            Event.fireEvent(node, new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        }
    }

    private static BottomSheet tallSheet() {
        var sheet = new BottomSheet("Places");
        for (int i = 0; i < 40; i++) {
            var row = new Region();
            row.setPrefHeight(60);
            row.setMinHeight(60);
            sheet.getChildren().add(row);
        }
        return sheet;
    }

    // a tab per page on a phone's screen with its safe area, under reduced motion, so nothing bounces or slides
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        // a second tab, whose bar shows
        shell.addTab("Two", Icons.REFRESH, new Page("Two", new StackPane()));
        return phone(platform, shell);
    }

    private static Shell phone(MobileOs platform, Shell shell) {
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        for (int i = 0; i < 2; i++) {
            layOut(shell);
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        FxPlatform.layoutPulse(shell.getScene());
    }

    private static ScrollPane scroll(BottomSheet sheet) {
        return (ScrollPane) ModalSheet.of(sheet).lookup(".sheet-scroll");
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static long[] clock(ScrollPane scroll) {
        var nanos = new long[]{1};
        ((Scrolling) scroll.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Presses at the scene's y and drags by the pixels, past the touch slop first
     *
     * @param step [px] every 16 ms
     * @return where the finger is
     */
    private static double drag(ScrollPane scroll, long[] nanos, double y, double pixels, double step) {
        fire(scroll, MouseEvent.MOUSE_PRESSED, y);
        y += Math.signum(pixels) * step;
        fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
        return move(scroll, nanos, y, pixels, step);
    }

    private static double move(ScrollPane scroll, long[] nanos, double y, double pixels, double step) {
        for (double left = Math.abs(pixels); left > 0; left -= step) {
            nanos[0] += 16_000_000;
            y += Math.signum(pixels) * Math.min(step, left);
            fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
        }
        return y;
    }

    /**
     * Lets go after the pause, 0 for a fling with the drag's speed
     */
    private static void release(ScrollPane scroll, long[] nanos, double y, long pauseMillis) {
        nanos[0] += pauseMillis * 1_000_000;
        fire(scroll, MouseEvent.MOUSE_RELEASED, y);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // the node that a tap at the scene's point goes to, picked by the scene as from a touch
    private static Node pressed(Shell shell, double x, double y) {
        var scene = shell.getScene();
        var targets = new ArrayList<Node>();
        EventHandler<MouseEvent> onPressed = event -> targets.add((Node) event.getTarget());
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            SceneHelper.processMouseEvent(scene, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
                    false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null));
        }
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        return targets.get(0);
    }

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    // [px] of the peek, a fixed height
    private static final double PEEK = 120;
    private static final List<EventType<MouseEvent>> GESTURE = List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED,
            MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED);
    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final double WIDTH = 400;
    private static final double HEIGHT = 800;

}
