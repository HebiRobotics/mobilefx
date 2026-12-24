package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The content of a page extends under a transparent top app bar, as with configureWithTransparentBackground in UIKit.
 * The bar, the FAB, and a docked sheet keep their places.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class ShellTopAppBarTransparentTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void contentRunsUpUnderTheBar() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var map = new StackPane();
                var page = page(map);
                var shell = phone(platform, page);
                var bar = page.getTopAppBar();
                var opaque = Nodes.getSceneBounds(bar);
                assertEquals(opaque.getMaxY(), Nodes.getSceneBounds(map).getMinY(), platform + " below the bar");
                assertEquals(0, page.getTopContentInset(), platform.toString());

                page.setTopAppBarTransparent(true);
                layOut(shell);
                assertTrue(bar.isVisible(), platform.toString());
                assertEquals(opaque, Nodes.getSceneBounds(bar), platform + " the bar keeps its place");
                assertEquals(0, Nodes.getSceneBounds(map).getMinY(), platform + " up to the top edge");
                assertEquals(HEIGHT - 34, Nodes.getSceneBounds(map).getMaxY(), 1, platform + " down to where it ended");
                assertEquals(opaque.getMaxY(), page.getTopContentInset(), platform + " what the bar covers");
                assertTrue(bar.getBackground() == null || bar.getBackground().getFills().isEmpty(), platform + " no fill");
                double middle = (TOP + opaque.getMaxY()) / 2;
                assertTrue(isIn(FakeTouch.tap(shell.getScene(), WIDTH / 2, middle), bar), platform + " the bar over the content takes taps");
                assertSame(map, FakeTouch.tap(shell.getScene(), WIDTH / 2, opaque.getMaxY() + 40), platform + " the content below it");
                assertEquals(0, bar.getEdgeFade().getHeight(), platform + " no edge fade");

                page.setTopAppBarTransparent(false);
                layOut(shell);
                assertEquals(opaque.getMaxY(), Nodes.getSceneBounds(map).getMinY(), platform + " back below the bar");
                assertEquals(0, page.getTopContentInset(), platform.toString());
                assertNotNull(bar.getBackground(), platform.toString());
            }
        });
    }

    @FxTest
    public void hiddenBarWins() {
        FxTestToolkit.runAndWait(() -> {
            var map = new StackPane();
            var page = page(map);
            page.setTopAppBarTransparent(true);
            page.setTopAppBarVisible(false);
            phone(MobileOs.IOS, page);
            assertFalse(page.getTopAppBar().isVisible());
            assertEquals(TOP, Nodes.getSceneBounds(map).getMinY(), "below the status bar");
            assertEquals(0, page.getTopContentInset());
        });
    }

    @FxTest
    public void fabAndSheetKeepTheirPlaces() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = page(new StackPane());
                page.setFab(new FloatingActionButton(Icons.ADD, () -> {
                }));
                var sheet = tallSheet().setDetents(BottomSheet.Detent.height(120), BottomSheet.Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                var fab = Nodes.getSceneBounds(page.getFab());
                var docked = Nodes.getSceneBounds(sheet);

                page.setTopAppBarTransparent(true);
                layOut(shell);
                assertEquals(fab, Nodes.getSceneBounds(page.getFab()), platform + " the FAB");
                assertEquals(docked, Nodes.getSceneBounds(sheet), platform + " the sheet");
            }
        });
    }

    @FxTest
    public void largeTitleShowsSmallWhileTransparent() {
        FxTestToolkit.runAndWait(() -> {
            var scroll = new ScrollPane(rows(40));
            var page = page(scroll);
            page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            page.setTopAppBarTransparent(true);
            var shell = phone(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            assertFalse(bar.getLargeTitle().isVisible());
            assertFalse(bar.getLargeTitle().isManaged());
            assertEquals(0, Nodes.getSceneBounds(scroll).getMinY());

            page.setTopAppBarTransparent(false);
            layOut(shell);
            assertTrue(bar.getLargeTitle().isVisible(), "the large title once the bar has its background");
            assertEquals(Nodes.getSceneBounds(bar).getMaxY(), Nodes.getSceneBounds(scroll).getMinY());
        });
    }

    @FxTest
    public void pushedPageIsTransparentUntilPopped() {
        FxTestToolkit.runAndWait(() -> {
            var rootContent = new StackPane();
            var root = page(rootContent);
            var shell = phone(MobileOs.IOS, root);
            var map = new StackPane();
            var pushed = page(map);
            pushed.setTopAppBarTransparent(true);
            shell.push(pushed);
            layOut(shell);
            assertEquals(0, Nodes.getSceneBounds(map).getMinY());
            assertTrue(pushed.getTopAppBar().isVisible());

            assertTrue(shell.back());
            layOut(shell);
            assertSame(root, shell.getCurrentPage());
            assertEquals(Nodes.getSceneBounds(root.getTopAppBar()).getMaxY(), Nodes.getSceneBounds(rootContent).getMinY());
            assertEquals(0, root.getTopContentInset());
        });
    }

    // The content must be placed only once in each pass. Placing it below the bar and then up under it requested the
    // next layout, so the page pulsed at the display rate with nothing changing.
    @FxTest
    public void pushedPageRequestsNoPulses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var shell = FxTestToolkit.runAndWait(() -> {
                var created = new Shell();
                created.addTab("One", Icons.CHECK, page(new StackPane()));
                return created;
            });
            var scene = FxTestToolkit.showScene(() -> {
                var created = new Scene(new MobileRoot(shell));
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                created.getPreferences().setReducedMotion(true);
                return created;
            }, WIDTH, HEIGHT);
            FxTestToolkit.runAndWait(() -> {
                shell.safeAreaProperty().set(new Insets(TOP, 0, 34, 0));
                var rows = new VBox(12, new Label("Transparent bar"), new Label("Its rows start below the bar"));
                rows.setMaxHeight(Double.MAX_VALUE);
                var page = new Page("", rows);
                page.setTopAppBarTransparent(true);
                rows.paddingProperty().bind(Bindings.createObjectBinding(
                        () -> new Insets(page.getTopContentInset() + 16, 16, 16, 16), page.topContentInsetProperty()));
                shell.push(page);
            });
            FxTestToolkit.waitFor(Duration.seconds(1));
            int pulses = Pulses.countPulses(scene, Duration.millis(300));
            assertTrue(pulses <= 1, platform + " " + pulses + " pulses at rest");
        }
    }

    // A tab with the page on the screen of a phone with its safe area. Reduced motion is on, so nothing bounces or
    // slides.
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(TOP, 0, 34, 0));
        // the chrome that changed with the height of the first layout
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(WIDTH, HEIGHT);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static Page page(Node content) {
        var page = new Page("Page", content);
        page.setTabBarVisible(false);
        return page;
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

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    private static VBox rows(int count) {
        var rows = new VBox();
        for (int i = 0; i < count; i++) {
            var row = new Region();
            row.setPrefHeight(50);
            rows.getChildren().add(row);
        }
        return rows;
    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 852;
    private static final double TOP = 59;

}
