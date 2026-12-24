package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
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
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The standard bottom sheet of a page, similar to BottomSheetScaffold in Compose. It shows with the page at its peek
 * height and without a scrim, so the content behind it still takes taps. A drag moves it between its detents, but never
 * closes it. It keeps its detent when the page shows again, and setting null removes it. A tapped choice moves the
 * check and runs, and an action runs as well. A modal sheet closes first and runs them once it is gone. The close
 * button runs its action, and it also closes a modal sheet.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class PageBottomSheetTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void showsWithThePageAtItsPeek() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var page = new Page("Map", content);
                var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                assertTrue(sheet.isShowing(), platform + " without a show");
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform + " at its smallest");
                var scroll = scroll(sheet);
                assertEquals(PEEK, shown(scroll), 0.5, platform + " peeks");
                assertTrue(shell.lookupAll(".scrim").stream().noneMatch(Node::isVisible), platform + " no scrim");
                assertSame(content, FakeTouch.tap(shell.getScene(), 200, 300), platform + " the content takes taps");
                assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, Nodes.getSceneBounds(scroll).getMinY() + 40), sheet), platform + " the sheet its own");

                // neither hide() nor the handle at the largest detent closes it
                sheet.hide();
                assertTrue(sheet.isShowing(), platform.name());
                sheet.setSelectedDetent(Detent.LARGE);
                scroll.lookup(".grab").executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform + " collapses");
                assertTrue(sheet.isShowing(), platform.name());
            });
        }
    }

    // Shown from a page that has already left. Compose shows nothing if the scope is gone, and UIKit shows nothing for a
    // view outside of the window.
    @FxTest
    public void nodeInNoSceneShowsNoSheet() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var closed = new ArrayList<String>();
            var content = new StackPane();
            shell.showSheet(content, () -> closed.add("closed"));
            assertEquals(List.of("closed"), closed, "at once");
            assertFalse(shell.isSheetShowing());
            assertNull(content.getParent());

            var sheet = tallSheet();
            sheet.show(new StackPane());
            assertFalse(sheet.isShowing());
            assertNull(sheet.getParent());
        });
    }

    @FxTest
    public void dragsBetweenItsDetentsButNotAway() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var page = new Page("Map", new StackPane());
                var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                var scroll = scroll(sheet);
                double peek = scroll.getTranslateY();
                var nanos = clock(scroll);

                // dragged up most of the way and released at rest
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

                // another fling down leaves it at the peek, and the finger can't pull it any lower
                y = drag(scroll, nanos, HEIGHT - 150, 100, 30);
                assertEquals(peek, scroll.getTranslateY(), 0.5, platform + " stops at its smallest");
                release(scroll, nanos, y, 0);
                assertTrue(sheet.isShowing(), platform + " stays");
                assertEquals(Detent.height(PEEK), sheet.getSelectedDetent(), platform.name());
                assertEquals(peek, scroll.getTranslateY(), 0.5, platform.name());
            });
        }
    }

    // a scroller continues below the capsule of UITabBar, but the sheet ends above it
    @FxTest
    public void endsAboveTheFloatingBar() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new Region();
            rows.setPrefHeight(2000);
            var page = new Page("Map", new ScrollPane(rows));
            var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.LARGE);
            page.setBottomSheet(sheet);
            var shell = phone(MobileOs.IOS, page);
            double capsuleTop = Nodes.getSceneBounds(shell.lookup(".tab-bar")).getMinY();
            assertTrue(page.getBottomContentInset() > 0, "under a floating bar");
            var scroll = scroll(sheet);
            assertEquals(PEEK, shown(scroll), 0.5, "peeks above the capsule");
            var dock = ModalSheet.of(sheet);
            assertEquals(capsuleTop, dock.localToScene(dock.getClip().getLayoutBounds()).getMaxY(), 0.5, "ends there");
        });
    }

    // At large() the undimmed sheet of UIKit (largestUndimmedDetentIdentifier) covers the navigation bar up to the
    // status bar, like a modal sheet. At smaller detents the bar still takes taps.
    @FxTest
    public void coversTheTopAppBarAtLargeOnIos() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var page = new Page("Map", new StackPane());
                var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.MEDIUM, Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                var scroll = scroll(sheet);
                var dock = ModalSheet.of(sheet);
                var bar = Nodes.getSceneBounds(page.getTopAppBar());
                double bottom = Nodes.getSceneBounds(dock).getMaxY();
                double inBar = (SAFE_TOP + bar.getMaxY()) / 2;
                assertEquals(PEEK, shown(scroll), 0.5, platform + " peeks");
                assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, inBar), page.getTopAppBar()), platform + " the bar takes taps at the peek");
                if (platform.isAndroid()) {
                    assertEquals(WIDTH, Nodes.getSceneBounds(scroll).getWidth(), 0.5, "full width at the peek");
                    assertFalse(isCard(scroll), "no card at the peek");
                }

                sheet.setSelectedDetent(Detent.MEDIUM);
                layOut(shell);
                // UIKit places the top of the card relative to the screen, and Compose uses at most half of the sheet
                double medium = platform.isIos() ? bottom - HEIGHT * MEDIUM_TOP : Math.min(dock.getHeight(), scroll.getHeight()) / 2;
                assertEquals(medium, bottom - Nodes.getSceneBounds(scroll).getMinY(), 0.5, platform + " at the platform's medium");
                assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, inBar), page.getTopAppBar()), platform + " the bar takes taps at medium");
                if (platform.isAndroid()) {
                    assertEquals(WIDTH, Nodes.getSceneBounds(scroll).getWidth(), 0.5, "full width at medium");
                    assertFalse(isCard(scroll), "no card at medium");
                }

                sheet.setSelectedDetent(Detent.LARGE);
                layOut(shell);
                assertEquals(bottom, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, platform + " its bottom stays");
                if (platform.isIos()) {
                    assertEquals(SAFE_TOP, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "from the status bar");
                    assertEquals(SAFE_TOP, dock.localToScene(dock.getClip().getLayoutBounds()).getMinY(), 0.5, "shows from there");
                    assertEquals(WIDTH, Nodes.getSceneBounds(scroll).getWidth(), 0.5, "full width");
                    assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, inBar), sheet), "over the bar");
                }
            });
        }
    }

    // At medium() on an iPhone the undimmed sheet of UIKit floats as the same card as the dimmed one. At large() it has
    // the full width.
    @FxTest
    public void floatsAsACardAtMediumOnAnIphone() {
        FxTestToolkit.runAndWait(() -> {
            var page = new Page("Map", new StackPane());
            // the page reaches down to the bottom of the screen, since UIKit shows the sheet over the window
            page.setExtendsUnderSystemBars(true);
            var sheet = tallSheet().setDetents(Detent.height(300), Detent.MEDIUM, Detent.LARGE);
            sheet.setSelectedDetent(Detent.MEDIUM);
            page.setBottomSheet(sheet);
            var shell = phone(MobileOs.IOS, new Shell(page), 393, 852);
            assertEquals(852, Nodes.getSceneBounds(ModalSheet.of(sheet)).getMaxY(), 0.5, "docked on the screen's bottom");
            var scroll = scroll(sheet);
            var card = Nodes.getSceneBounds(scroll);
            assertEquals(Detent.MEDIUM, sheet.getSelectedDetent());
            assertEquals(8, card.getMinX(), 0.5, "in from the sides");
            assertEquals(377, card.getWidth(), 0.5);
            assertEquals(403.7, card.getMinY(), 0.5, "the dimmed one's top");
            var viewport = scroll.lookup(".viewport");
            assertEquals(844, Nodes.getSceneBounds(viewport).getMaxY(), 0.5, "above the bottom");
            assertTrue(isCard(scroll));

            // A custom detent is also a card. The height and the home indicator are scaled to its width,
            // (300 + 34) x 377 / 393.
            sheet.setSelectedDetent(Detent.height(300));
            layOut(shell);
            assertEquals(523.6, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "the custom detent's top");
            assertEquals(844, Nodes.getSceneBounds(viewport).getMaxY(), 0.5, "above the bottom");

            sheet.setSelectedDetent(Detent.LARGE);
            layOut(shell);
            card = Nodes.getSceneBounds(scroll);
            assertEquals(0, card.getMinX(), 0.5, "full width");
            assertEquals(393, card.getWidth(), 0.5);
            assertFalse(isCard(scroll), "no card");
        });
    }

    // UIKit presents the undimmed sheet over the window, so it also docks at the bottom of the screen if the page is
    // inside the safe area. The sheet keeps its content out of the home indicator, and the content of the page still
    // ends above it.
    @FxTest
    public void docksOnTheScreensBottomOnAPageInTheSafeArea() {
        FxTestToolkit.runAndWait(() -> {
            var content = new Region();
            var page = new Page("Map", content);
            var sheet = tallSheet().setDetents(Detent.height(300), Detent.MEDIUM, Detent.LARGE);
            sheet.setSelectedDetent(Detent.MEDIUM);
            page.setBottomSheet(sheet);
            var shell = phone(MobileOs.IOS, new Shell(page), 393, 852);
            assertEquals(852, Nodes.getSceneBounds(ModalSheet.of(sheet)).getMaxY(), 0.5, "docked on the screen's bottom");
            assertEquals(818, Nodes.getSceneBounds(content).getMaxY(), 0.5, "the page's content above the home indicator");
            var scroll = scroll(sheet);
            assertEquals(403.7, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "the dimmed one's top");
            var viewport = scroll.lookup(".viewport");
            assertEquals(844, Nodes.getSceneBounds(viewport).getMaxY(), 0.5, "above the bottom");

            sheet.setSelectedDetent(Detent.height(300));
            layOut(shell);
            assertEquals(523.6, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "the custom detent's top");

            sheet.setSelectedDetent(Detent.LARGE);
            layOut(shell);
            assertEquals(852, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "on the screen's bottom");
            assertEquals(34, sheet.snappedBottomInset(), 0.5, "its content out of the home indicator");
        });
    }

    // A tab bar that appears moves the bottom of the dock in a separate layout pass, after the height of the area. The
    // top of the card stays where the undimmed sheet of UIKit is in the screen.
    @FxTest
    public void followsTheDocksNewBottomAtMedium() {
        FxTestToolkit.runAndWait(() -> {
            var page = new Page("Map", new StackPane());
            var sheet = rowSheet(400).setDetents(Detent.height(PEEK), Detent.MEDIUM);
            sheet.setSelectedDetent(Detent.MEDIUM);
            page.setBottomSheet(sheet);
            var shell = new Shell();
            shell.addTab("One", Icons.CHECK, page);
            phone(MobileOs.IOS, shell);
            var scroll = scroll(sheet);
            double height = scroll.getHeight();
            double bottom = clip(ModalSheet.of(sheet)).getMaxY();
            assertEquals(HEIGHT * MEDIUM_TOP, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "at medium");
            assertEquals(34, sheet.snappedBottomInset(), 0.5, "its content out of the home indicator");

            shell.addTab("Two", Icons.REFRESH, new Page("Two", new StackPane()));
            layOut(shell);
            assertTrue(clip(ModalSheet.of(sheet)).getMaxY() < bottom - 0.5, "above the tab bar");
            assertTrue(sheet.snappedBottomInset() < 34, "its content's own padding above the tab bar");
            assertEquals(height - 34 + sheet.snappedBottomInset(), scroll.getHeight(), 0.5, "as high as its content");
            assertEquals(HEIGHT * MEDIUM_TOP, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "again");
        });
    }

    // BottomSheetScaffold measures its sheet in the whole scaffold. A sheet that is taller than the area grows over the
    // top app bar as far as its content needs, up to the top of the view. A short one stays as high as its content.
    @FxTest
    public void growsOverTheTopAppBarAsItsContentNeedsOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new Page("Map", new StackPane());
            var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.LARGE);
            page.setBottomSheet(sheet);
            var shell = phone(MobileOs.ANDROID, page);
            var scroll = scroll(sheet);
            var dock = ModalSheet.of(sheet);
            var view = Nodes.getSceneBounds(dock.getParent());
            var area = Nodes.getSceneBounds(dock);
            var bar = Nodes.getSceneBounds(page.getTopAppBar());
            double inBar = (SAFE_TOP + bar.getMaxY()) / 2;
            assertEquals(PEEK, area.getMaxY() - Nodes.getSceneBounds(scroll).getMinY(), 0.5, "peeks from the area's bottom");
            assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, inBar), page.getTopAppBar()), "the bar takes taps at the peek");

            sheet.setSelectedDetent(Detent.LARGE);
            layOut(shell);
            assertEquals(area.getMaxY(), Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "its bottom stays");
            assertEquals(view.getMinY(), Nodes.getSceneBounds(scroll).getMinY(), 0.5, "up to the view's top");
            assertEquals(view.getMinY(), clip(dock).getMinY(), 0.5, "shows from there");
            assertTrue(isIn(FakeTouch.tap(shell.getScene(), 200, inBar), sheet), "over the bar");

            // a little taller than the area, as high as its content
            var taller = rowSheet(area.getHeight() - 20);
            phone(MobileOs.ANDROID, atLargest(taller));
            scroll = scroll(taller);
            assertEquals(scroll.prefHeight(-1), scroll.getHeight(), 0.5, "its content's height");
            assertEquals(area.getMaxY(), Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "on the area's bottom");
            assertTrue(Nodes.getSceneBounds(scroll).getMinY() < area.getMinY(), "over the bar");
            assertTrue(Nodes.getSceneBounds(scroll).getMinY() > view.getMinY(), "below the view's top");

            // a short sheet stays inside the area, so the bar takes taps
            var low = rowSheet(60);
            var lowPage = atLargest(low);
            var lowShell = phone(MobileOs.ANDROID, lowPage);
            scroll = scroll(low);
            assertEquals(scroll.prefHeight(-1), scroll.getHeight(), 0.5, "its content's height");
            assertEquals(area.getMaxY(), Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "on the area's bottom");
            assertEquals(area.getMinY(), clip(ModalSheet.of(low)).getMinY(), 0.5, "shows on the area");
            assertTrue(isIn(FakeTouch.tap(lowShell.getScene(), 200, inBar), lowPage.getTopAppBar()), "the bar takes taps");
        });
    }

    // the page creates a new view each time it shows, which docks the sheet again
    @FxTest
    public void keepsItsDetentWhenThePageShowsAgain() {
        FxTestToolkit.runAndWait(() -> {
            var page = new Page("Map", new StackPane());
            var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.LARGE);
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

    @FxTest
    public void settingNullRemovesTheSheet() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var page = new Page("Map", new StackPane());
                var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.MEDIUM, Detent.LARGE);
                sheet.setSelectedDetent(Detent.MEDIUM);
                var hidden = new int[1];
                sheet.setOnHidden(() -> hidden[0]++);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                assertEquals(platform.isIos(), isCard(sheet), platform + " a card at medium");
                page.setBottomSheet(null);
                layOut(shell);
                assertFalse(isCard(sheet), platform + " no card");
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

    // For example, a finger that starts to drag a ball also selects it, which docks its settings while the drag
    // continues.
    @FxTest
    public void dockingKeepsTheGestureOnThePage() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var dot = new Region();
                dot.setMaxSize(100, 100);
                var page = new Page("Map", new StackPane(dot));
                var sheet = tallSheet().setDetents(Detent.height(PEEK), Detent.LARGE);
                var shell = phone(platform, page);
                var heard = new ArrayList<EventType<?>>();
                dot.addEventHandler(MouseEvent.ANY, event -> {
                    if (GESTURE.contains(event.getEventType())) {
                        heard.add(event.getEventType());
                    }
                    // Docked on a drag and not on the press. A node that leaves the scene while the press is still
                    // handled keeps the gesture in any case, so the test could not fail.
                    if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && heard.size() == 2) {
                        page.setBottomSheet(page.getBottomSheet() == null ? sheet : null);
                    }
                });
                var center = dot.localToScene(50, 50);

                // docked on the first drag, and removed on the first drag of the next gesture
                for (int i = 0; i < 2; i++) {
                    heard.clear();
                    FakeTouch.press(shell.getScene(), center.getX(), center.getY());
                    layOut(shell);
                    FakeTouch.moveTo(shell.getScene(), center.getX() + 10, center.getY());
                    layOut(shell);
                    FakeTouch.moveTo(shell.getScene(), center.getX() + 20, center.getY());
                    layOut(shell);
                    FakeTouch.release(shell.getScene(), center.getX() + 30, center.getY());
                    layOut(shell);
                    assertEquals(GESTURE, heard, platform + " gesture " + i);
                    assertEquals(i == 0, sheet.isShowing(), platform + " docked " + i);
                }
            });
        }
    }

    @FxTest
    public void choiceMovesTheCheckRunsAndStaysDocked() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var chosen = new ArrayList<String>();
                var page = new Page("Map", new StackPane());
                var sheet = choices(chosen).setDetents(Detent.LARGE);
                page.setBottomSheet(sheet);
                phone(platform, page);
                var rows = sheet.lookupAll(".choice").toArray(Node[]::new);
                FakeTouch.tap(rows[1]);
                assertEquals(List.of("Two"), chosen, platform.name());
                assertEquals(List.of(false, true, false), checked(rows), platform.name());
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    @FxTest
    public void choiceMovesTheCheckRunsAndCloses() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var chosen = new ArrayList<String>();
                var shell = phone(platform, new Page("Map", new StackPane()));
                var sheet = choices(chosen);
                shell.showSheet(sheet);
                layOut(shell);
                var rows = sheet.lookupAll(".choice").toArray(Node[]::new);
                FakeTouch.tap(rows[2]);
                assertEquals(List.of("Three"), chosen, platform.name());
                assertEquals(List.of(false, false, true), checked(rows), platform.name());
                assertFalse(sheet.isShowing(), platform + " closes");
            });
        }
    }

    // as Compose's ModalBottomSheet and UIAlertController: the check moves at once, the callback runs once the sheet
    // has gone
    @FxTest
    public void choiceRunsOnceTheSheetHasGone() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var chosen = new ArrayList<String>();
                var shell = phone(platform, new Page("Map", new StackPane()));
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                var sheet = choices(chosen);
                shell.showSheet(sheet);
                var modal = ModalSheet.of(sheet);
                modal.finishMotion();
                layOut(shell);
                var rows = sheet.lookupAll(".choice").toArray(Node[]::new);
                FakeTouch.tap(rows[2]);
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

    @FxTest
    public void actionClosesAndRunsAtOnceWithoutMotion() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.OFF);
                var sheet = new BottomSheet("Robot").addAction(Icons.REFRESH, "Reboot", () -> runs[0]++);
                shell.showSheet(sheet);
                layOut(shell);
                FakeTouch.tap(sheet.lookup(".action"));
                assertFalse(sheet.isShowing(), platform + " closes");
                assertEquals(1, runs[0], platform + " at once without motion");
            });
        }
    }

    @FxTest
    public void aLongHintLeavesTheTitleWhole() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = phone(platform, new Page("Map", new StackPane()));
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.OFF);
                var sheet = new BottomSheet("Robot").addAction(Icons.PLAY, "Recording guide",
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

    @FxTest
    public void actionRunsAndStaysDocked() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var runs = new int[1];
                var page = new Page("Map", new StackPane());
                var sheet = new BottomSheet("Robot").addAction(Icons.REFRESH, "Reboot", () -> runs[0]++);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                FakeTouch.tap(sheet.lookup(".action"));
                assertEquals(1, runs[0], platform + " at once");
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    @FxTest
    public void hideRunsOnceTheSheetHasGone() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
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

    @FxTest
    public void hideRunsAtOnceWithoutMotion() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.OFF);
                var sheet = new BottomSheet("Robot");
                shell.showSheet(sheet);
                sheet.hide(() -> runs[0]++);
                assertFalse(sheet.isShowing(), platform + " closes");
                assertEquals(1, runs[0], platform + " at once without motion");
            });
        }
    }

    @FxTest
    public void hideRunsAtOnceWhenDocked() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var runs = new int[1];
                var page = new Page("Map", new StackPane());
                var sheet = new BottomSheet("Robot");
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                sheet.hide(() -> runs[0]++);
                assertEquals(1, runs[0], platform + " at once");
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    // pushing a page closes all overlays once more, but the sheet is already gone
    @FxTest
    public void actionThatPushesAPage() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var runs = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                var detail = new Page("Detail", new StackPane());
                var sheet = new BottomSheet("Robot").addAction(Icons.REFRESH, "Details", () -> {
                    runs[0]++;
                    shell.push(detail);
                });
                shell.showSheet(sheet);
                var modal = ModalSheet.of(sheet);
                modal.finishMotion();
                layOut(shell);
                FakeTouch.tap(sheet.lookup(".action"));
                modal.finishMotion();
                assertEquals(1, runs[0], platform + " once");
                assertSame(detail, shell.currentPageProperty().get(), platform + " pushed");
                assertFalse(shell.isSheetShowing(), platform.name());
            });
        }
    }

    @FxTest
    public void closeButtonRunsAndStaysDocked() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var closed = new int[1];
                var page = new Page("Map", new StackPane());
                var sheet = new BottomSheet("Ball 1").setCloseAction(() -> closed[0]++);
                page.setBottomSheet(sheet);
                phone(platform, page);
                FakeTouch.tap(sheet.lookup(".header > .icon-button"));
                assertEquals(1, closed[0], platform.name());
                assertTrue(sheet.isShowing(), platform + " docked");
            });
        }
    }

    @FxTest
    public void closeButtonRunsAndCloses() {
        for (var platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var closed = new int[1];
                var shell = phone(platform, new Page("Map", new StackPane()));
                var sheet = new BottomSheet("Ball 1").setCloseAction(() -> closed[0]++);
                shell.showSheet(sheet);
                layOut(shell);
                FakeTouch.tap(sheet.lookup(".header > .icon-button"));
                assertEquals(1, closed[0], platform.name());
                assertFalse(sheet.isShowing(), platform + " closes");
            });
        }
    }

    // The first choice is checked. The plain action between the choices neither checks nor unchecks.
    private static BottomSheet choices(List<String> chosen) {
        var sheet = new BottomSheet("Modules");
        for (var text : List.of("One", "Two", "Three")) {
            sheet.addChoice(text, text.equals("One"), () -> chosen.add(text));
            if (text.equals("One")) {
                sheet.addAction(Icons.REFRESH, "Refresh", () -> {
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

    private static BottomSheet rowSheet(double height) {
        var sheet = new BottomSheet("Places");
        var row = new Region();
        row.setPrefHeight(height);
        row.setMinHeight(height);
        sheet.getChildren().add(row);
        return sheet;
    }

    // a page with the sheet docked at its largest detent
    private static Page atLargest(BottomSheet sheet) {
        var page = new Page("Map", new StackPane());
        sheet.setDetents(Detent.height(PEEK), Detent.LARGE).setSelectedDetent(Detent.LARGE);
        page.setBottomSheet(sheet);
        return page;
    }

    // A tab with the page on the screen of a phone with its safe area. Reduced motion is on, so nothing bounces or
    // slides.
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        // a second tab, so the tab bar is visible
        shell.addTab("Two", Icons.REFRESH, new Page("Two", new StackPane()));
        return phone(platform, shell);
    }

    private static Shell phone(MobileOs platform, Shell shell) {
        return phone(platform, shell, WIDTH, HEIGHT);
    }

    private static Shell phone(MobileOs platform, Shell shell, double width, double height) {
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(SAFE_TOP, 0, 34, 0));
        for (int i = 0; i < 2; i++) {
            layOut(shell);
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static ScrollPane scroll(BottomSheet sheet) {
        return (ScrollPane) ModalSheet.of(sheet).lookup(".sheet-scroll");
    }

    private static Bounds clip(ModalSheet dock) {
        return dock.localToScene(dock.getClip().getLayoutBounds());
    }

    private static long[] clock(ScrollPane scroll) {
        var nanos = new long[]{1};
        ((FingerScroller) scroll.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Presses at y in the scene and drags by the pixels, past the touch slop first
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
     * Releases the finger after the pause. Without a pause (0) it is a fling with the speed of the drag.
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

    // [px] of the sheet that the screen shows, from its top to the bottom of the card or to where the dock clips it
    private static double shown(ScrollPane scroll) {
        double bottom = Math.min(Nodes.getSceneBounds(scroll.lookup(".viewport")).getMaxY(), clip(ModalSheet.of(scroll)).getMaxY());
        return bottom - Nodes.getSceneBounds(scroll).getMinY();
    }

    private static boolean isCard(Node node) {
        return node.getPseudoClassStates().contains(CARD);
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
    private static final double SAFE_TOP = 59;
    private static final PseudoClass CARD = PseudoClass.getPseudoClass("card");
    // the top of the medium() card in UIKit on the iPhone 14 Pro, as a fraction of the screen height
    private static final double MEDIUM_TOP = 403.69 / 852;
    private static final List<EventType<MouseEvent>> GESTURE = List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED,
            MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED);
    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final double WIDTH = 400;
    private static final double HEIGHT = 800;

}
