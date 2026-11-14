package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.beans.binding.Bindings;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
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
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page runs its content up under a transparent top app bar, as with UIKit's configureWithTransparentBackground,
 * while the bar keeps its place and the FAB and a docked sheet keep theirs
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class ShellTopAppBarTransparentTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void contentRunsUpUnderTheBar() {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var map = new StackPane();
                var page = page(map);
                var shell = phone(platform, page);
                var bar = page.getTopAppBar();
                var opaque = inScene(bar);
                assertEquals(opaque.getMaxY(), inScene(map).getMinY(), platform + " below the bar");
                assertEquals(0, page.getTopContentInset(), platform.toString());

                page.setTopAppBarTransparent(true);
                layOut(shell);
                assertTrue(bar.isVisible(), platform.toString());
                assertEquals(opaque, inScene(bar), platform + " the bar keeps its place");
                assertEquals(0, inScene(map).getMinY(), platform + " up to the top edge");
                assertEquals(HEIGHT - 34, inScene(map).getMaxY(), 1, platform + " down to where it ended");
                assertEquals(opaque.getMaxY(), page.getTopContentInset(), platform + " what the bar covers");
                assertTrue(bar.getBackground() == null || bar.getBackground().getFills().isEmpty(), platform + " no fill");
                double middle = (TOP + opaque.getMaxY()) / 2;
                assertTrue(isIn(pressed(shell, WIDTH / 2, middle), bar), platform + " the bar over the content takes taps");
                assertSame(map, pressed(shell, WIDTH / 2, opaque.getMaxY() + 40), platform + " the content below it");
                assertEquals(0, bar.getEdgeFade().getHeight(), platform + " no edge fade");

                page.setTopAppBarTransparent(false);
                layOut(shell);
                assertEquals(opaque.getMaxY(), inScene(map).getMinY(), platform + " back below the bar");
                assertEquals(0, page.getTopContentInset(), platform.toString());
                assertNotNull(bar.getBackground(), platform.toString());
            }
        });
    }

    @TestFx
    public void hiddenBarWins() {
        FxPlatform.runAndWait(() -> {
            var map = new StackPane();
            var page = page(map);
            page.setTopAppBarTransparent(true);
            page.setTopAppBarVisible(false);
            phone(MobileOs.IOS, page);
            assertFalse(page.getTopAppBar().isVisible());
            assertEquals(TOP, inScene(map).getMinY(), "below the status bar");
            assertEquals(0, page.getTopContentInset());
        });
    }

    @TestFx
    public void fabAndSheetKeepTheirPlaces() {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var page = page(new StackPane());
                page.setFab(new FloatingActionButton(Icons.ADD, () -> {
                }));
                var sheet = tallSheet().detents(BottomSheet.Detent.height(120), BottomSheet.Detent.LARGE);
                page.setBottomSheet(sheet);
                var shell = phone(platform, page);
                var fab = inScene(page.getFab());
                var docked = inScene(sheet);

                page.setTopAppBarTransparent(true);
                layOut(shell);
                assertEquals(fab, inScene(page.getFab()), platform + " the FAB");
                assertEquals(docked, inScene(sheet), platform + " the sheet");
            }
        });
    }

    @TestFx
    public void largeTitleShowsSmallWhileTransparent() {
        FxPlatform.runAndWait(() -> {
            var scroll = new ScrollPane(rows(40));
            var page = page(scroll);
            page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            page.setTopAppBarTransparent(true);
            var shell = phone(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            assertFalse(bar.getLargeTitle().isVisible());
            assertFalse(bar.getLargeTitle().isManaged());
            assertEquals(0, inScene(scroll).getMinY());

            page.setTopAppBarTransparent(false);
            layOut(shell);
            assertTrue(bar.getLargeTitle().isVisible(), "the large title once the bar has its background");
            assertEquals(inScene(bar).getMaxY(), inScene(scroll).getMinY());
        });
    }

    @TestFx
    public void pushedPageIsTransparentUntilPopped() {
        FxPlatform.runAndWait(() -> {
            var rootContent = new StackPane();
            var root = page(rootContent);
            var shell = phone(MobileOs.IOS, root);
            var map = new StackPane();
            var pushed = page(map);
            pushed.setTopAppBarTransparent(true);
            shell.push(pushed);
            layOut(shell);
            assertEquals(0, inScene(map).getMinY());
            assertTrue(pushed.getTopAppBar().isVisible());

            assertTrue(shell.back());
            layOut(shell);
            assertSame(root, shell.getCurrentPage());
            assertEquals(inScene(root.getTopAppBar()).getMaxY(), inScene(rootContent).getMinY());
            assertEquals(0, root.getTopContentInset());
        });
    }

    // The area placed the content twice in each pass, below the bar and then up under it, which asked for the next
    // layout, so the page pulsed at the display's rate with nothing changing
    @Test
    public void pushedPageRests() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var shell = FxPlatform.runAndWait(() -> {
                var created = new Shell();
                created.addTab("One", Icons.CHECK, page(new StackPane()));
                return created;
            });
            var scene = FxPlatform.showScene(() -> {
                var created = new Scene(new MobileRoot(shell));
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                created.getPreferences().setReducedMotion(true);
                return created;
            }, WIDTH, HEIGHT);
            FxPlatform.runAndWait(() -> {
                shell.safeAreaProperty().set(new Insets(TOP, 0, 34, 0));
                var rows = new VBox(12, new Label("Transparent bar"), new Label("Its rows start below the bar"));
                rows.setMaxHeight(Double.MAX_VALUE);
                var page = new Page("", rows);
                page.setTopAppBarTransparent(true);
                rows.paddingProperty().bind(Bindings.createObjectBinding(
                        () -> new Insets(page.getTopContentInset() + 16, 16, 16, 16), page.topContentInsetProperty()));
                shell.push(page);
            });
            FxPlatform.waitOut(Duration.seconds(1));
            int pulses = FxPlatform.countPulses(scene, Duration.millis(300));
            assertTrue(pulses <= 1, platform + " " + pulses + " pulses at rest");
        }
    }

    // a tab with the page on a phone's screen with its safe area, under reduced motion, so nothing bounces or slides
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
        FxPlatform.layoutPulse(shell.getScene());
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

    private static VBox rows(int count) {
        var rows = new VBox();
        for (int i = 0; i < count; i++) {
            var row = new Region();
            row.setPrefHeight(50);
            rows.getChildren().add(row);
        }
        return rows;
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static final double WIDTH = 393;
    private static final double HEIGHT = 852;
    private static final double TOP = 59;

}
