package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The large title scrolls with the page under the bar, and the title in the bar fades in over the second half of that
 * way. The large title also follows when the page is pulled past its top, and it works for content that is set later.
 * Android's medium and large bars are 112 and 120 dp tall when expanded and 64 dp when collapsed.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class LargeTitleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void collapsesIntoTheBarOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, true);
            var bar = page.getTopAppBar();
            var large = bar.getLargeTitle();
            var title = (Label) bar.lookup(".title");
            assertEquals(52, large.getHeight());
            assertEquals(34, ((Label) large.lookup(".label")).getFont().getSize());
            assertEquals("Modules", ((Label) large.lookup(".label")).getText());

            // [px] scrolled, the opacity of the bar title
            double[][] steps = {{0, 0}, {20, 0}, {39, 0.5}, {53, 1}, {200, 1}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                assertEquals(step[0], Scrolling.getVerticalOffset(page.scroll), 0.5);
                assertEquals(viewportTop(page.scroll) - step[0], large.localToScene(0, 0).getY(), 0.5, "the title at " + step[0]);
                assertEquals(step[1], title.getOpacity(), 0.02, "opacity at " + step[0]);
                assertEquals(step[1] > 0, title.isVisible(), "bar title shows at " + step[0]);
                assertEquals(step[0] < 52, large.isVisible(), "large title shows at " + step[0]);
            }

            bar.setTitle("Arms");
            assertEquals("Arms", ((Label) large.lookup(".label")).getText());
        });
    }

    @FxTest
    public void followsThePullPastTheTop() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, false);
            var large = page.getTopAppBar().getLargeTitle();
            double top = large.localToScene(0, 0).getY();
            var row = page.rows.getChildren().get(3);
            double y = row.localToScene(0, 10).getY();
            fire(row, MouseEvent.MOUSE_PRESSED, y);
            for (int i = 1; i <= 10; i++) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y + 10 * i);
            }
            double down = large.localToScene(0, 0).getY() - top;
            // the rubber band moves the content slower than the finger
            assertTrue(down > 10 && down < 100, "moved down by " + down);
            assertEquals(0, page.getTopAppBar().lookup(".title").getOpacity());
            assertTrue(large.isVisible());
            fire(row, MouseEvent.MOUSE_RELEASED, y + 100);
            assertTrue(large.localToScene(0, 0).getY() > top, "on its way back");
            FxTestToolkit.waitForIdle();
            assertEquals(top, large.localToScene(0, 0).getY(), "back after the bounce");
        });
    }

    // After a release on the page without a fling, the large title of a UINavigationBar shows either whole or not at
    // all. The Material title does the same with exitUntilCollapsedScrollBehavior in Compose.
    @FxTest
    public void snapsOpenOrShutAtRest() {
        // [px] the finger drags up, of which the first step past the slop does not scroll, and where the page rests
        double[][] ios = {{30, 0}, {40, 52}, {70, 60}};
        double[][] android = {{30, 0}, {40, 56}, {70, 60}};
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var page = FxTestToolkit.runAndWait(() -> new ScrollPage(TopAppBar.TitleSize.LARGE));
            var shell = FxTestToolkit.runAndWait(() -> shell(platform, page, false));
            // the skin made in the first pass gets its -mobile-motion in the second
            FxTestToolkit.runAndWait(shell::applyCss);
            for (double[] drag : platform.isIos() ? ios : android) {
                var row = page.rows.getChildren().get(3);
                double y = FxTestToolkit.runAndWait(() -> {
                    scrollTo(shell, page.scroll, 0);
                    double start = row.localToScene(0, 10).getY();
                    fire(row, MouseEvent.MOUSE_PRESSED, start);
                    for (int i = 1; i <= drag[0] / 10; i++) {
                        fire(row, MouseEvent.MOUSE_DRAGGED, start - 10 * i);
                    }
                    assertEquals(drag[0] - 10, Scrolling.getVerticalOffset(page.scroll), 0.5, platform + " under the finger");
                    return start;
                });
                // held still, so it does not fling
                FxTestToolkit.advance(Duration.millis(150));
                FxTestToolkit.runAndWait(() -> {
                    fire(row, MouseEvent.MOUSE_RELEASED, y - drag[0]);
                    FxTestToolkit.waitForIdle();
                    shell.layout();
                    var bar = page.getTopAppBar();
                    assertEquals(drag[1], Scrolling.getVerticalOffset(page.scroll), 0.5, platform + " at rest after " + drag[0]);
                    assertEquals(drag[1] < 52, bar.getLargeTitle().isVisible(), platform + " large title after " + drag[0]);
                    assertEquals(drag[1] < 52 ? 0 : 1, bar.lookup(".title").getOpacity(), 0.02, platform + " bar title after " + drag[0]);
                });
            }
        }
    }

    // a tap that stops the snap starts it again
    @FxTest
    public void snapsAfterATapOnItsWay() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var page = FxTestToolkit.runAndWait(() -> new ScrollPage(TopAppBar.TitleSize.LARGE));
            var shell = FxTestToolkit.runAndWait(() -> shell(platform, page, false));
            FxTestToolkit.runAndWait(shell::applyCss);
            var row = page.rows.getChildren().get(3);
            double y = FxTestToolkit.runAndWait(() -> {
                double start = row.localToScene(0, 10).getY();
                fire(row, MouseEvent.MOUSE_PRESSED, start);
                for (int i = 1; i <= 3; i++) {
                    fire(row, MouseEvent.MOUSE_DRAGGED, start - 10 * i);
                }
                return start;
            });
            FxTestToolkit.advance(Duration.millis(150));
            FxTestToolkit.runAndWait(() -> {
                fire(row, MouseEvent.MOUSE_RELEASED, y - 30);
                fire(row, MouseEvent.MOUSE_PRESSED, y);
                FxTestToolkit.waitForIdle();
                assertTrue(Scrolling.getVerticalOffset(page.scroll) > 0, platform + " held by the press");
                fire(row, MouseEvent.MOUSE_RELEASED, y);
                FxTestToolkit.waitForIdle();
                shell.layout();
                assertEquals(0, Scrolling.getVerticalOffset(page.scroll), 0.5, platform.name());
            });
        }
    }

    @FxTest
    public void materialBarHeights() {
        FxTestToolkit.runAndWait(() -> {
            for (var size : new TopAppBar.TitleSize[]{TopAppBar.TitleSize.MEDIUM, TopAppBar.TitleSize.LARGE}) {
                var page = new ScrollPage(size);
                var shell = shell(MobileOs.ANDROID, page, true);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                boolean medium = size == TopAppBar.TitleSize.MEDIUM;
                assertEquals(64, bar.getHeight(), size + " collapsed");
                assertEquals(medium ? 112 : 120, bar.getHeight() + large.getHeight(), size + " expanded");
                var label = (Label) large.lookup(".label");
                assertEquals(medium ? 28 : 36, label.getFont().getSize(), 0, size.name());
                // the line of the title is 36 or 44 dp high at the top of the band, where Compose clamps the padding
                // below the baseline
                var text = label.lookup(".text");
                double top = large.localToScene(0, 0).getY();
                assertEquals(top + (medium ? 36 : 44) / 2.0, Nodes.getSceneBounds(text).getCenterY(), 0.5, size + " title's line");

                scrollTo(shell, page.scroll, large.getHeight() + 1);
                assertEquals(1, bar.lookup(".title").getOpacity(), 0.02, size + " collapsed");
                assertFalse(large.isVisible());
            }
        });
    }

    // In Compose the medium and large bars blend to the scrolled container color 1:1 with the collapse of their title,
    // on FastOutLinearInEasing. Here a layer over the whole bar does this. The small bar uses :scrolled instead, and on
    // iOS no color changes.
    @FxTest
    public void blendsTheScrolledColorWithTheCollapse() {
        FxTestToolkit.runAndWait(() -> {
            var scrolled = PseudoClass.getPseudoClass("scrolled");
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                for (var size : TopAppBar.TitleSize.values()) {
                    var page = new ScrollPage(size);
                    var shell = shell(platform, page, true);
                    var bar = page.getTopAppBar();
                    var layer = (Region) bar.lookup(".scrolled-container");
                    boolean blends = platform.isAndroid() && size != TopAppBar.TitleSize.SMALL;
                    String of = platform + " " + size;
                    assertEquals(platform.isAndroid(), layer.getBackground() != null, of + " colored by the stylesheet");
                    assertEquals(bar.getLayoutBounds(), layer.getBoundsInParent(), of + " over the whole bar");
                    // the collapsed fraction, which stands for 0, 30, and 200 px on the small bar
                    for (double fraction : new double[]{0, 0.5, 1}) {
                        double height = bar.getLargeTitle().getHeight();
                        double pixels = size == TopAppBar.TitleSize.SMALL ? (fraction == 0 ? 0 : fraction == 0.5 ? 30 : 200) : fraction * height;
                        scrollTo(shell, page.scroll, pixels);
                        String at = of + " at " + fraction;
                        double opacity = blends ? Motion.FAST_OUT_LINEAR_IN.interpolate(0.0, 1.0, fraction) : 0;
                        assertEquals(opacity, layer.getOpacity(), 0.01, at);
                        // iOS sets the state as well, but only the stylesheet of Android has a color for it
                        assertEquals(size == TopAppBar.TitleSize.SMALL && pixels > 0, bar.getPseudoClassStates().contains(scrolled), at + " :scrolled");
                    }
                    if (blends) {
                        // half way, eased: slow at first
                        scrollTo(shell, page.scroll, bar.getLargeTitle().getHeight() / 2);
                        assertTrue(layer.getOpacity() > 0.2 && layer.getOpacity() < 0.4, of + " half way at " + layer.getOpacity());
                        bar.setContextual(true);
                        shell.applyCss();
                        assertFalse(layer.isVisible(), of + " contextual keeps the accent");
                    }
                }
            }
        });
    }

    // The titles of a UINavigationBar are semibold and bold, and the Material titles are regular. JavaFX has only one
    // heavier weight to ask for.
    @FxTest
    public void titleWeights() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                boolean ios = platform.isIos();
                for (var size : TopAppBar.TitleSize.values()) {
                    var page = new ScrollPage(size);
                    shell(platform, page, true);
                    var title = (Label) page.getTopAppBar().lookup(".title");
                    var large = (Label) page.getTopAppBar().getLargeTitle().lookup(".label");
                    assertEquals(ios ? 17 : 22, title.getFont().getSize(), platform + " " + size);
                    assertEquals(ios, isBold(title), platform + " " + size + " bar title " + title.getFont());
                    if (size != TopAppBar.TitleSize.SMALL) {
                        assertEquals(ios, isBold(large), platform + " " + size + " large title " + large.getFont());
                    }
                }
            }
        });
    }

    @FxTest
    public void smallAndOtherContentStayAsTheyWere() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            shell(MobileOs.IOS, page, true);
            assertSame(page.rows, page.scroll.getContent(), "no title on top");
            assertEquals(1, page.getTopAppBar().lookup(".title").getOpacity());

            // only a page whose content is a ScrollPane gets the title on top of it
            var content = new StackPane();
            var plain = new Page("Plain", content);
            plain.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            shell(MobileOs.IOS, plain, true);
            assertNull(plain.getTopAppBar().getLargeTitle().getParent());
            assertEquals(1, plain.getTopAppBar().lookup(".title").getOpacity());
            assertTrue(plain.getTopAppBar().lookup(".title").isVisible());
        });
    }

    // a page whose content wraps the ScrollPane, e.g. under an empty state, has to set the scroller, similar to
    // contentScrollView in UIKit
    @FxTest
    public void wrappedScrollerNamedByThePage() {
        FxTestToolkit.runAndWait(() -> {
            var scrolling = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var empty = new Label("No modules");
            var content = new StackPane(scrolling.scroll, empty);
            var page = new Page("Modules", content);
            page.setScroller(scrolling.scroll);
            page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, true);
            var large = page.getTopAppBar().getLargeTitle();
            assertSame(large.getParent(), scrolling.scroll.getContent());
            assertTrue(large.isVisible());
            scrollTo(shell, scrolling.scroll, 100);
            assertTrue(page.getTopAppBar().lookup(".title").isVisible());
        });
    }

    // on iOS the title is centered in the bar as in UINavigationBar, which must not request a new layout after every
    // layout
    @FxTest
    public void barRequestsNoLayoutAfterItsLayout() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var size : TopAppBar.TitleSize.values()) {
                    var page = new ScrollPage(size);
                    var shell = shell(platform, page, true);
                    var bar = page.getTopAppBar();
                    var title = (Label) bar.lookup(".title");
                    var root = MobileRoot.of(shell);
                    int[] requests = new int[1];
                    bar.needsLayoutProperty().addListener((obs, old, needed) -> requests[0] += needed ? 1 : 0);
                    for (int pass = 0; pass < 3; pass++) {
                        root.layout();
                        assertFalse(bar.isNeedsLayout(), platform + " " + size + " after pass " + pass);
                    }
                    assertEquals(0, requests[0], platform + " " + size + " layouts asked for at rest");
                    if (platform.isIos()) {
                        var inBar = title.getBoundsInParent();
                        assertEquals(bar.getWidth() / 2, (inBar.getMinX() + inBar.getMaxX()) / 2, 0.5, size + " title in the bar's middle");
                    }

                    // a change is laid out once and rests again
                    bar.setTitle("Arms and legs");
                    assertTrue(bar.isNeedsLayout());
                    root.layout();
                    assertFalse(bar.isNeedsLayout(), platform + " " + size + " after a new title");
                }
            }
        });
    }

    @FxTest
    public void screenReaderSeesOneTitle() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, true);
            var title = page.getTopAppBar().lookup(".title");
            var large = page.getTopAppBar().getLargeTitle();
            // invisible nodes are left out of the accessibility tree
            assertFalse(title.isVisible());
            assertTrue(large.isVisible());
            scrollTo(shell, page.scroll, 100);
            assertTrue(title.isVisible());
            assertFalse(large.isVisible());
        });
    }

    @FxTest
    public void contentSetLaterKeepsTheTitle() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, true);
            var large = page.getTopAppBar().getLargeTitle();
            var column = (VBox) large.getParent();
            var other = new VBox(new Label("Other"));
            page.scroll.setContent(other);
            shell.layout();
            assertSame(column, page.scroll.getContent());
            assertEquals(List.of(large, other), column.getChildren());
            assertTrue(large.isVisible());
            assertEquals(viewportTop(page.scroll), large.localToScene(0, 0).getY(), 0.5);
            assertFalse(page.getTopAppBar().lookup(".title").isVisible());
        });
    }

    private static Shell shell(MobileOs platform, Page page, boolean reducedMotion) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        root.applyCss();
        root.layout();
        return shell;
    }

    private static void scrollTo(Shell shell, ScrollPane scroll, double pixels) {
        double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        scroll.setVvalue(pixels / range);
        shell.layout();
    }

    private static boolean isBold(Label label) {
        return label.getFont().getStyle().toLowerCase().contains("bold");
    }

    private static double viewportTop(ScrollPane scroll) {
        return scroll.localToScene(0, scroll.snappedTopInset()).getY();
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static class ScrollPage extends Page {

        ScrollPage(TopAppBar.TitleSize size) {
            super("Modules");
            getTopAppBar().setTitleSize(size);
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            setContent(scroll);
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

}
