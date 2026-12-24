package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page shown with MobileRoot.showSheet. The tests cover the placement for each platform and window size, a window
 * that changes while the sheet shows, the close button, back (which goes to the shell of the page first), the ways to
 * close the sheet, and the keyboard.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class PageSheetTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void placementPerWindowSize() {
        FxTestToolkit.runAndWait(() -> {
            try (var host = FakeHost.install()) {
                host.setSafeArea(SAFE_AREA);
                assertPlacement(MobileOs.IOS, 393, 852, new double[]{0, 24, 393, 828}, 0, 20);
                assertPlacement(MobileOs.IOS, 852, 393, new double[]{0, 0, 852, 393}, 24, 20);
                assertPlacement(MobileOs.IOS, 1210, 834, new double[]{315, 87, 580, 660}, 0, 0);
                assertPlacement(MobileOs.IOS, 834, 1210, new double[]{127, 275, 580, 660}, 0, 0);
                assertPlacement(MobileOs.IOS, 700, 600, new double[]{60, 32, 580, 536}, 0, 0);
                assertPlacement(MobileOs.ANDROID, 393, 852, new double[]{0, 0, 393, 852}, 24, 20);
                assertPlacement(MobileOs.ANDROID, 852, 393, new double[]{0, 0, 852, 393}, 24, 20);
                assertPlacement(MobileOs.ANDROID, 1210, 834, new double[]{325, 87, 560, 660}, 0, 0);
                assertPlacement(MobileOs.ANDROID, 834, 1210, new double[]{137, 275, 560, 660}, 0, 0);
            }
        });
    }

    // the app is not drawn below a sheet that covers it, but it is drawn below a card
    @FxTest
    public void followsTheWindow() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var root = root(platform, 1210, 834);
                var field = new TextField("typed");
                var scroll = scroll(field);
                var page = new Page("Settings", scroll);
                root.showSheet(page);
                FxTestToolkit.runLayoutPulse(root.getScene());
                var shell = page.getShell();
                scroll.setVvalue(0.5);
                FxTestToolkit.runLayoutPulse(root.getScene());
                double offset = Scrolling.getVerticalOffset(scroll);
                field.requestFocus();

                for (double[] size : new double[][]{{393, 852}, {852, 393}, {834, 1210}, {1210, 834}}) {
                    String at = platform + " " + size[0] + " x " + size[1];
                    root.resize(size[0], size[1]);
                    FxTestToolkit.runLayoutPulse(root.getScene());
                    assertSame(shell, page.getShell(), at);
                    assertSame(page, shell.getCurrentPage(), at);
                    assertSame(root, MobileRoot.of(field), at);
                    assertSame(field, root.getScene().getFocusOwner(), at);
                    assertTrue(scroll.getVvalue() > 0, at + " still scrolled");
                    boolean covers = size[1] < 480 || platform.isAndroid() && size[0] < 600;
                    assertEquals(!covers, root.getContent().isVisible(), at);
                }
                assertEquals(offset, Scrolling.getVerticalOffset(scroll), 1, platform + " where it was scrolled");
            });
        }
    }

    @FxTest
    public void closeButton() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var root = root(platform, 393, 852);
                var page = new Page("Settings", new StackPane());
                root.showSheet(page);
                var sheet = sheet(root);
                var close = (IconButton) page.getTopAppBar().getNavigationIcon();
                assertEquals("Close", close.queryAccessibleAttribute(AccessibleAttribute.TEXT), platform.name());

                var pushed = new Page("Detail", new StackPane());
                page.getShell().push(pushed);
                assertTrue(pushed.getTopAppBar().getNavigationIcon().getStyleClass().contains("back-button"), "a pushed page goes back");
                page.getShell().back();

                close.fire();
                assertFalse(sheet.isShowing(), platform.name());
                assertNull(page.getTopAppBar().getNavigationIcon(), "gone with the sheet");
                assertNull(page.getShell());

                // in another shell, which the shell of the closed sheet no longer changes
                var other = new Shell(page);
                root.setContent(other);
                page.setFab(new FloatingActionButton(Icons.CHECK, () -> {
                }));
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertSame(other, Shell.of(page.getContent()));

                var own = new IconButton(Icons.CHECK, () -> {
                });
                var withOwn = new Page("Own", new StackPane());
                withOwn.getTopAppBar().setNavigationIcon(own);
                root.showSheet(withOwn);
                assertSame(own, withOwn.getTopAppBar().getNavigationIcon());
                root.hideSheet(withOwn);
                assertSame(own, withOwn.getTopAppBar().getNavigationIcon());
            });
        }
    }

    @FxTest
    public void keepsTheOrientationAndScreenOnOfThePageBelow() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var root = root(platform, 393, 852);
                var content = (Shell) root.getContent();
                content.setOrientationLock(OrientationLock.PORTRAIT);
                content.setKeepScreenOn(true);
                try {
                    var page = new Page("Settings", new StackPane());
                    root.showSheet(page);
                    assertEquals(OrientationLock.PORTRAIT, MobileTheme.getAppliedOrientationLock(), platform.name());
                    assertTrue(MobileTheme.isKeepingScreenOn(), platform.name());

                    page.setOrientationLock(OrientationLock.LANDSCAPE);
                    assertEquals(OrientationLock.LANDSCAPE, MobileTheme.getAppliedOrientationLock(), platform + " the page's own");
                    root.hideSheet(page);
                    assertEquals(OrientationLock.PORTRAIT, MobileTheme.getAppliedOrientationLock(), platform + " closed");
                } finally {
                    content.setOrientationLock(OrientationLock.ANY);
                    content.setKeepScreenOn(false);
                }
            });
        }
    }

    @FxTest
    public void backInItsShellFirst() {
        for (String by : new String[]{"back", "escape"}) {
            for (MobileOs platform : PLATFORMS) {
                FxTestToolkit.runAndWait(() -> {
                    var root = root(platform, 1210, 834);
                    var content = (Shell) root.getContent();
                    content.push(new Page("Content detail", new StackPane()));
                    var page = new Page("Settings", new StackPane());
                    root.showSheet(page);
                    var sheet = sheet(root);
                    assertFalse(root.isFullScreenShowing());
                    var detail = new Page("Detail", new StackPane());
                    page.getShell().push(detail);
                    assertTrue(sheet.isShowing(), "a push in it leaves it open");
                    page.getShell().showSheet(new BottomSheet("Sheet"));

                    back(root, by);
                    assertFalse(page.getShell().isSheetShowing(), by);
                    assertSame(detail, page.getShell().getCurrentPage(), by);
                    back(root, by);
                    assertSame(page, page.getShell().getCurrentPage(), by);
                    assertTrue(sheet.isShowing(), by);
                    back(root, by);
                    assertFalse(sheet.isShowing(), by);
                    assertEquals("Content detail", content.getCurrentPage().getTopAppBar().getTitle(), by);
                });
            }
        }
    }

    // once for each way to close the sheet, and after the exit animation
    @FxTest
    public void onHiddenOncePerWay() {
        for (MobileOs platform : PLATFORMS) {
            for (String way : new String[]{"button", "back", "scrim", "hideSheet", "content", "drag"}) {
                if (platform.isAndroid() && way.equals("drag")) {
                    continue;
                }
                FxTestToolkit.runAndWait(() -> {
                    String what = platform + " " + way;
                    var root = root(platform, 1210, 834);
                    MotionScenes.setAnimations(root.getScene(), MobileTheme.Animations.FULL);
                    var page = new Page("Settings", new StackPane());
                    var replaced = new int[1];
                    var hidden = new int[1];
                    root.showSheet(page, () -> replaced[0]++);
                    var sheet = sheet(root);
                    root.showSheet(page, () -> hidden[0]++);
                    assertSame(sheet, sheet(root), "already shows");
                    FxTestToolkit.runLayoutPulse(root.getScene());
                    FxTestToolkit.advance(Duration.seconds(2));
                    switch (way) {
                        case "button" -> ((IconButton) page.getTopAppBar().getNavigationIcon()).fire();
                        case "back" -> root.back();
                        case "scrim" -> FakeTouch.tap(root.getScene(), 20, 400);
                        case "hideSheet" -> root.hideSheet(page);
                        case "content" -> root.setContent(new StackPane());
                        default -> drag(root, 605, 110, 600);
                    }
                    assertFalse(sheet.isShowing(), what);
                    assertEquals(0, hidden[0], what + " on its way out");
                    root.hideSheet(page);
                    FxTestToolkit.advance(Duration.seconds(2));
                    assertEquals(1, hidden[0], what);
                    assertEquals(0, replaced[0], what);
                    assertTrue(root.getLayer(Layer.FULL_SCREEN).getNodes().isEmpty(), what);
                });
            }
        }
    }

    // The clip costs an offscreen pass per frame, so a sheet at the bottom only has it while pages slide through the
    // corners. This needs a window, because the transitions of the stylesheet don't run without one.
    @FxTest
    public void clipOnlyWhilePagesSlide() throws Exception {
        var scene = FxTestToolkit.showScene(() -> root(MobileOs.IOS, 393, 852).getScene(), 393, 852);
        var root = (MobileRoot) scene.getRoot();
        MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
        var page = new Page("Settings", new StackPane());
        var detail = new Page("Detail", new StackPane());
        FxTestToolkit.runAndWait(() -> {
            root.showSheet(page);
        });
        FxTestToolkit.waitForIdle(scene);
        assertRoundsItself(root, page);
        FxTestToolkit.runAndWait(() -> page.getShell().push(detail));
        FxTestToolkit.advance(Duration.millis(100));
        assertNotNull(root.lookup(".sheet-card").getClip());
        assertEquals(0, radius(detail.getTopAppBar()));
        FxTestToolkit.waitForIdle(scene);
        assertRoundsItself(root, detail);
        FxTestToolkit.runAndWait(() -> detail.getShell().back());
        FxTestToolkit.waitForIdle(scene);
        assertRoundsItself(root, page);
    }

    @FxTest
    public void clipsAPageThatFillsTheCorners() {
        FxTestToolkit.runAndWait(() -> {
            var root = root(MobileOs.IOS, 393, 852);
            var page = new Page("Settings", new StackPane());
            page.setTopAppBarVisible(false);
            root.showSheet(page);
            FxTestToolkit.runLayoutPulse(root.getScene());
            var card = root.lookup(".sheet-card");
            assertNotNull(card.getClip());
            page.setTopAppBarVisible(true);
            assertNull(card.getClip());
            page.setTopAppBarTransparent(true);
            assertNotNull(card.getClip());
            page.setTopAppBarTransparent(false);
            assertNull(card.getClip());
            page.setChromeVisible(false);
            assertNotNull(card.getClip());
            page.setChromeVisible(true);
            assertNull(card.getClip());
        });
    }

    // the fade in the shell of the first sheet no longer follows the page after the page shows in a second sheet
    @FxTest
    public void shownAgainInAnotherShell() {
        FxTestToolkit.runAndWait(() -> {
            var root = root(MobileOs.IOS, 393, 852);
            var scroll = scroll(new TextField());
            var page = new Page("Settings", scroll);
            root.showSheet(page);
            FxTestToolkit.runLayoutPulse(root.getScene());
            var first = page.getShell();
            var fade = fade(first);
            scroll.setVvalue(0.5);
            FxTestToolkit.runLayoutPulse(root.getScene());
            assertTrue(fade.getPseudoClassStates().contains(CONTENT_UNDER));
            root.hideSheet(page);
            assertFalse(fade.getPseudoClassStates().contains(CONTENT_UNDER), "released");
            assertNull(first.getCurrentPage());
            root.showSheet(page);
            FxTestToolkit.runLayoutPulse(root.getScene());
            assertNotSame(first, page.getShell());
            scroll.setVvalue(0.25);
            FxTestToolkit.runLayoutPulse(root.getScene());
            assertTrue(fade(page.getShell()).getPseudoClassStates().contains(CONTENT_UNDER));
            assertFalse(fade.getPseudoClassStates().contains(CONTENT_UNDER));
        });
    }

    // the app shows the page again right away, in onHidden, or both
    @FxTest
    public void shownAgainAsItLeaves() {
        for (MobileOs platform : PLATFORMS) {
            for (double[] size : new double[][]{{393, 852}, {834, 1210}}) {
                for (var animations : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
                    for (String way : new String[]{"at once", "onHidden", "both"}) {
                        FxTestToolkit.runAndWait(() -> {
                            String what = platform + " " + size[0] + " " + animations + " " + way;
                            var root = root(platform, size[0], size[1]);
                            MotionScenes.setAnimations(root.getScene(), animations);
                            var page = new Page("Settings", new StackPane());
                            var hidden = new int[1];
                            var hiddenAgain = new int[1];
                            root.showSheet(page, () -> {
                                hidden[0]++;
                                if (!way.equals("at once")) {
                                    root.showSheet(page, () -> hiddenAgain[0]++);
                                }
                            });
                            FxTestToolkit.runLayoutPulse(root.getScene());
                            FxTestToolkit.waitForIdle();
                            root.hideSheet(page);
                            if (!way.equals("onHidden")) {
                                root.showSheet(page, () -> hiddenAgain[0]++);
                            }
                            FxTestToolkit.waitForIdle();
                            FxTestToolkit.runLayoutPulse(root.getScene());

                            var sheets = root.getLayer(Layer.FULL_SCREEN).getNodes();
                            assertEquals(1, sheets.size(), what);
                            var sheet = (PageSheet) sheets.getFirst();
                            assertTrue(sheet.isShowing(), what);
                            assertSame(sheet.lookup(".shell"), page.getShell(), what);
                            assertSame(page.getShell(), Shell.of(page.getContent()), what);
                            assertEquals(1, hidden[0], what);
                            assertEquals(0, hiddenAgain[0], what);

                            ((IconButton) page.getTopAppBar().getNavigationIcon()).fire();
                            FxTestToolkit.waitForIdle();
                            assertTrue(sheets.isEmpty(), what);
                            assertNull(page.getTopAppBar().getNavigationIcon(), what);
                            assertEquals(1, hidden[0], what);
                            assertEquals(1, hiddenAgain[0], what);
                        });
                    }
                }
            }
        }
    }

    private static Node fade(Shell shell) {
        return shell.lookup(".pages").getParent().getChildrenUnmodifiable().get(1);
    }

    private static void assertRoundsItself(MobileRoot root, Page page) {
        assertNull(root.lookup(".sheet-card").getClip());
        assertTrue(radius(page.getTopAppBar()) > 0);
        assertTrue(radius((Region) page.getTopAppBar().getParent()) > 0);
    }

    private static double radius(Region region) {
        return region.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius();
    }

    // A drag that starts on the content at the top and rests before the release. Less than half of the way returns the
    // sheet, and more closes it.
    @FxTest
    public void dragOnTheContent() {
        FxTestToolkit.runAndWait(() -> {
            var root = root(MobileOs.IOS, 393, 852);
            var scroll = scroll(new TextField());
            var page = new Page("Settings", scroll);
            root.showSheet(page);
            var sheet = sheet(root);
            FxTestToolkit.runLayoutPulse(root.getScene());
            var nanos = new long[]{1};
            ((FingerScroller) scroll.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];

            scroll.setVvalue(1);
            slowDrag(root, nanos, 200);
            assertEquals(0, card(root).getMinY(), 0.5, "scrolled, not at its top");
            assertTrue(sheet.isShowing());
            scroll.setVvalue(0);
            slowDrag(root, nanos, 300);
            assertTrue(sheet.isShowing());
            assertEquals(0, card(root).getMinY(), 0.5, "back in place");
            slowDrag(root, nanos, 500);
            assertFalse(sheet.isShowing());
            assertNull(((FingerScroller) scroll.getProperties().get(Scrolling.class)).getPull(), "the page keeps none");
        });
    }

    // a tap or a drag at the edge of the full-screen dialog on Android does not close it
    @FxTest
    public void fullScreenIsNotDragged() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var root = root(platform, 852, 393);
                root.showSheet(new Page("Settings", scroll(new TextField())));
                var sheet = sheet(root);
                FxTestToolkit.runLayoutPulse(root.getScene());
                drag(root, 400, 20, 300);
                drag(root, 400, 100, 380);
                assertTrue(sheet.isShowing(), platform.name());
                assertEquals(0, card(root).getMinY(), platform.name());
            });
        }
    }

    // the elevated level of UIKit only has different backgrounds in dark mode
    @FxTest
    public void elevatedOnlyInDark() {
        for (double[] size : new double[][]{{393, 852}, {1210, 834}}) {
            for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                FxTestToolkit.runAndWait(() -> {
                    var root = root(MobileOs.IOS, size[0], size[1]);
                    root.getScene().getPreferences().setColorScheme(scheme);
                    var page = new Page("Settings", new StackPane());
                    root.showSheet(page);
                    FxTestToolkit.runLayoutPulse(root.getScene());
                    assertEquals(scheme == ColorScheme.LIGHT, pageFill(root.getContent()).equals(pageFill(page.getShell())), scheme + " " + size[0]);
                });
            }
        }
    }

    @FxTest
    public void cardAboveTheKeyboard() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var root = root(platform, 1210, 834);
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                root.showSheet(new Page("Settings", scroll));
                FxTestToolkit.runLayoutPulse(root.getScene());
                var field = fields.getChildren().stream().filter(node -> Nodes.getSceneBounds(node).getMaxY() > 600).findFirst().orElseThrow();
                field.requestFocus();
                root.setKeyboardOverlap(428, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertEquals(42, card(root).getMinY(), 0.5, platform + " its top");
                assertTrue(Nodes.getSceneBounds(field).getMaxY() <= 834 - 428, platform + " " + Nodes.getSceneBounds(field));
                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertEquals(87, card(root).getMinY(), 0.5, platform + " back");
            });
        }
    }

    /**
     * @param top    [px] the safe area at the top that the top app bar stays clear of
     * @param bottom [px] the safe area at the bottom that the shell stays clear of
     */
    private static void assertPlacement(MobileOs platform, double width, double height, double[] frame, double top, double bottom) {
        String name = platform + " " + width + " x " + height;
        var root = root(platform, width, height);
        var page = new Page("Settings", new StackPane());
        root.showSheet(page);
        FxTestToolkit.runLayoutPulse(root.getScene());
        var card = card(root);
        assertArrayEquals(frame, new double[]{card.getMinX(), card.getMinY(), card.getWidth(), card.getHeight()}, 0.5, name + " " + card);
        assertEquals(card, Nodes.getSceneBounds(page.getShell()), name + " filled by the shell");
        var plain = new Page("Plain", new StackPane());
        var other = new Shell(plain);
        other.setSafeArea(Insets.EMPTY);
        var scene = new Scene(new MobileRoot(other), card.getWidth(), card.getHeight());
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(top, page.getTopAppBar().getPadding().getTop() - plain.getTopAppBar().getPadding().getTop(), 0.5, name + " bar");
        double below = card.getMaxY() - Nodes.getSceneBounds(page.getContent()).getMaxY();
        assertEquals(bottom, below, 0.5, name + " bottom");
        assertEquals(SAFE_AREA, Shell.findSafeArea(page.getContent()), name + " its overlays keep out of the window's");
    }

    private static PageSheet sheet(MobileRoot root) {
        return (PageSheet) root.lookup(".page-sheet");
    }

    private static ScrollPane scroll(TextField field) {
        var tall = new VBox(field, new Region());
        tall.setMinHeight(3000);
        var scroll = new ScrollPane(tall);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private static void drag(MobileRoot root, double x, double from, double to) {
        FakeTouch.press(root.getScene(), x, from);
        for (double y = from + 10; y <= to; y += 10) {
            FakeTouch.moveTo(root.getScene(), x, y);
        }
        FakeTouch.release(root.getScene(), x, to);
    }

    private static void slowDrag(MobileRoot root, long[] nanos, double pixels) {
        double y = 300;
        FakeTouch.press(root.getScene(), 200, y);
        for (double moved = 0; moved < pixels; moved += 10) {
            nanos[0] += 16_000_000;
            y += 10;
            FakeTouch.moveTo(root.getScene(), 200, y);
        }
        nanos[0] += 500_000_000;
        FakeTouch.release(root.getScene(), 200, y);
        FxTestToolkit.waitForIdle();
        FxTestToolkit.runLayoutPulse(root.getScene());
    }

    private static void back(MobileRoot root, String by) {
        if (by.equals("back")) {
            assertTrue(root.back());
            return;
        }
        var target = root.getScene().getFocusOwner();
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    private static Paint pageFill(Node shell) {
        return ((Region) shell.lookup(".page")).getBackground().getFills().getFirst().getFill();
    }

    private static Bounds card(MobileRoot root) {
        return Nodes.getSceneBounds(root.lookup(".sheet-card"));
    }

    // with reduced motion, so a sheet opens and closes immediately
    private static MobileRoot root(MobileOs platform, double width, double height) {
        var root = new MobileRoot(new Shell(new Page("Content", new StackPane())));
        var scene = new Scene(root, width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // Same as an installed theme. The bars then use the safe area of an iPhone if there is none.
        root.pseudoClassStateChanged(PseudoClass.getPseudoClass("ios"), platform.isIos());
        scene.getPreferences().setReducedMotion(true);
        FxTestToolkit.runLayoutPulse(scene);
        return root;
    }

    private static final PseudoClass CONTENT_UNDER = PseudoClass.getPseudoClass("content-under");
    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final Insets SAFE_AREA = new Insets(24, 0, 20, 0);

}
