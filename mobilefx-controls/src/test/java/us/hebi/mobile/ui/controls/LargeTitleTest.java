package us.hebi.mobile.ui.controls;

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

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The large title scrolls with the page under the bar, whose own title fades in over the second half
 * of that way, and goes along when the page is pulled past its top, also above a content set later.
 * Android's medium and large bars are 112 and 152 dp tall when expanded and 64 dp when collapsed.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class LargeTitleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void collapsesIntoTheBarOnIos() {
        FxPlatform.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, true);
            var bar = page.getTopAppBar();
            var large = bar.getLargeTitle();
            var title = (Label) bar.lookup(".title");
            assertEquals(52, large.getHeight());
            assertEquals(34, ((Label) large.lookup(".label")).getFont().getSize());
            assertEquals("Modules", ((Label) large.lookup(".label")).getText());

            // [px] scrolled, the bar's title's opacity
            double[][] steps = {{0, 0}, {20, 0}, {39, 0.5}, {53, 1}, {200, 1}};
            for (double[] step : steps) {
                scrollTo(shell, page.scroll, step[0]);
                assertEquals(step[0], Scrolling.getOffset(page.scroll), 0.5);
                assertEquals(viewportTop(page.scroll) - step[0], large.localToScene(0, 0).getY(), 0.5, "the title at " + step[0]);
                assertEquals(step[1], title.getOpacity(), 0.02, "opacity at " + step[0]);
                assertEquals(step[1] > 0, title.isVisible(), "bar title shows at " + step[0]);
                assertEquals(step[0] < 52, large.isVisible(), "large title shows at " + step[0]);
            }

            bar.setTitle("Arms");
            assertEquals("Arms", ((Label) large.lookup(".label")).getText());
        });
    }

    @TestFx
    public void followsThePullPastTheTop() {
        FxPlatform.runAndWait(() -> {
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
            FxPlatform.finishTransitions();
            assertEquals(top, large.localToScene(0, 0).getY(), "back after the bounce");
        });
    }

    // UINavigationBar's large title shows whole or not at all once a finger lets go of the page without a fling,
    // Material's bars stay where they were let go
    @TestFx
    public void snapsOpenOrShutAtRestOnIos() {
        // [px] the finger drags up, of which the first step past the slop does not scroll, and where the page rests
        double[][] ios = {{30, 0}, {40, 52}, {70, 60}};
        double[][] android = {{30, 20}, {40, 30}};
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var page = FxPlatform.runAndWait(() -> new ScrollPage(TopAppBar.TitleSize.LARGE));
            var shell = FxPlatform.runAndWait(() -> shell(platform, page, false));
            // the skin made in the first pass gets its -mobile-motion in the second
            FxPlatform.runAndWait(shell::applyCss);
            for (double[] drag : platform == MobileOs.IOS ? ios : android) {
                var row = page.rows.getChildren().get(3);
                double y = FxPlatform.runAndWait(() -> {
                    scrollTo(shell, page.scroll, 0);
                    double start = row.localToScene(0, 10).getY();
                    fire(row, MouseEvent.MOUSE_PRESSED, start);
                    for (int i = 1; i <= drag[0] / 10; i++) {
                        fire(row, MouseEvent.MOUSE_DRAGGED, start - 10 * i);
                    }
                    assertEquals(drag[0] - 10, Scrolling.getOffset(page.scroll), 0.5, platform + " under the finger");
                    return start;
                });
                // held still, so it does not fling
                FxPlatform.advance(Duration.millis(150));
                FxPlatform.runAndWait(() -> {
                    fire(row, MouseEvent.MOUSE_RELEASED, y - drag[0]);
                    FxPlatform.finishTransitions();
                    shell.layout();
                    var bar = page.getTopAppBar();
                    assertEquals(drag[1], Scrolling.getOffset(page.scroll), 0.5, platform + " at rest after " + drag[0]);
                    if (platform == MobileOs.IOS) {
                        assertEquals(drag[1] < 52, bar.getLargeTitle().isVisible(), "large title after " + drag[0]);
                        assertEquals(drag[1] < 52 ? 0 : 1, bar.lookup(".title").getOpacity(), 0.02, "bar title after " + drag[0]);
                    }
                });
            }
        }
    }

    @TestFx
    public void materialBarHeights() {
        FxPlatform.runAndWait(() -> {
            for (var size : new TopAppBar.TitleSize[]{TopAppBar.TitleSize.MEDIUM, TopAppBar.TitleSize.LARGE}) {
                var page = new ScrollPage(size);
                var shell = shell(MobileOs.ANDROID, page, true);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                double expanded = size == TopAppBar.TitleSize.MEDIUM ? 112 : 152;
                assertEquals(64, bar.getHeight(), size + " collapsed");
                assertEquals(expanded, bar.getHeight() + large.getHeight(), size + " expanded");
                assertEquals(size == TopAppBar.TitleSize.MEDIUM ? 24 : 28, ((Label) large.lookup(".label")).getFont().getSize(), 0, size.name());

                scrollTo(shell, page.scroll, large.getHeight() + 1);
                assertEquals(1, bar.lookup(".title").getOpacity(), 0.02, size + " collapsed");
                assertFalse(large.isVisible());
            }
        });
    }

    // Compose's medium and large bars take the scrolled container colour 1:1 with their title's collapse, on
    // FastOutLinearInEasing, here as the layer over the whole bar. The small bar keeps :scrolled, iOS neither.
    @TestFx
    public void blendsTheScrolledColourWithTheCollapse() {
        FxPlatform.runAndWait(() -> {
            var scrolled = PseudoClass.getPseudoClass("scrolled");
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                for (var size : TopAppBar.TitleSize.values()) {
                    var page = new ScrollPage(size);
                    var shell = shell(platform, page, true);
                    var bar = page.getTopAppBar();
                    var layer = (Region) bar.lookup(".scrolled-container");
                    boolean blends = platform == MobileOs.ANDROID && size != TopAppBar.TitleSize.SMALL;
                    String of = platform + " " + size;
                    assertEquals(platform == MobileOs.ANDROID, layer.getBackground() != null, of + " coloured by the stylesheet");
                    assertEquals(bar.getLayoutBounds(), layer.getBoundsInParent(), of + " over the whole bar");
                    // the collapsed fraction, for the small bar 0, 30 and 200 px
                    for (double fraction : new double[]{0, 0.5, 1}) {
                        double height = bar.getLargeTitle().getHeight();
                        double pixels = size == TopAppBar.TitleSize.SMALL ? (fraction == 0 ? 0 : fraction == 0.5 ? 30 : 200) : fraction * height;
                        scrollTo(shell, page.scroll, pixels);
                        String at = of + " at " + fraction;
                        double opacity = blends ? Motion.FAST_OUT_LINEAR_IN.interpolate(0.0, 1.0, fraction) : 0;
                        assertEquals(opacity, layer.getOpacity(), 0.01, at);
                        // which only Android's stylesheet colours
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

    // UINavigationBar's titles are semibold and bold, Material's regular. JavaFX has one heavier weight to ask for.
    @TestFx
    public void titleWeights() {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                boolean ios = platform == MobileOs.IOS;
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

    @TestFx
    public void smallAndOtherContentStayAsTheyWere() {
        FxPlatform.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            shell(MobileOs.IOS, page, true);
            assertSame(page.rows, page.scroll.getContent(), "no title on top");
            assertEquals(1, page.getTopAppBar().lookup(".title").getOpacity());

            // only a page whose content is a ScrollPane gets the title on top of it
            var content = new StackPane();
            var plain = new Page("Plain") {
                @Override
                public Node getContent() {
                    return content;
                }
            };
            plain.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            shell(MobileOs.IOS, plain, true);
            assertNull(plain.getTopAppBar().getLargeTitle().getParent());
            assertEquals(1, plain.getTopAppBar().lookup(".title").getOpacity());
            assertTrue(plain.getTopAppBar().lookup(".title").isVisible());
        });
    }

    // a page whose content wraps its ScrollPane, e.g. under an empty state, names it as UIKit's contentScrollView
    @TestFx
    public void wrappedScrollerNamedByThePage() {
        FxPlatform.runAndWait(() -> {
            var scrolling = new ScrollPage(TopAppBar.TitleSize.LARGE);
            var empty = new Label("No modules");
            var content = new StackPane(scrolling.scroll, empty);
            var page = new Page("Modules") {
                @Override
                public Node getContent() {
                    return content;
                }

                @Override
                public Node getScroller() {
                    return scrolling.scroll;
                }
            };
            page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            var shell = shell(MobileOs.IOS, page, true);
            var large = page.getTopAppBar().getLargeTitle();
            assertSame(large.getParent(), scrolling.scroll.getContent());
            assertTrue(large.isVisible());
            scrollTo(shell, scrolling.scroll, 100);
            assertTrue(page.getTopAppBar().lookup(".title").isVisible());
        });
    }

    // UINavigationBar's title is centred in the bar, which must not make each layout of the bar ask for the next one
    @TestFx
    public void barRestsAfterItsLayout() {
        FxPlatform.runAndWait(() -> {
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
                    if (platform == MobileOs.IOS) {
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

    @TestFx
    public void screenReaderSeesOneTitle() {
        FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void contentSetLaterKeepsTheTitle() {
        FxPlatform.runAndWait(() -> {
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
        }

        @Override
        public Node getContent() {
            return scroll;
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

}
