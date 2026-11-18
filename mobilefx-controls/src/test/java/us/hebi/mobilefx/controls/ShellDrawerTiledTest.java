package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The drawer beside the pages on a wide screen, Material's permanent drawer from the expanded width on and the iPad's
 * tab sidebar from 1061 pt: in place of the rail and the tab bar, without menu buttons, and modal again when narrower
 * or opted out
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class ShellDrawerTiledTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void tilesFromThePlatformsWidth() {
        for (MobileOs platform : PLATFORMS) {
            for (double width : WIDTHS) {
                String what = platform + " at " + width;
                FxTester.runAndWait(() -> {
                    var shell = shell(platform, width);
                    var drawer = drawer(shell);
                    layOut(shell, width);
                    boolean tiled = tiles(platform, width);
                    assertEquals(tiled, shell.isDrawerTiled(), what);
                    assertEquals(tiled, drawer.getPseudoClassStates().contains(TILED), what);
                    assertEquals(tiled, drawer.getParent() == frame(shell), what + " in the frame");
                    assertFalse(drawer.isShowing(), what);
                    assertFalse(shell.isDrawerShowing(), what);
                    var rail = shell.lookup(".rail");
                    var tabBar = shell.lookup(".tab-bar");
                    boolean railShown = !tiled && platform == MobileOs.ANDROID;
                    assertEquals(railShown, rail != null && rail.isVisible(), what + " rail");
                    assertEquals(!tiled && !railShown, tabBar.isVisible(), what + " tab bar");
                    assertEquals(!tiled, shell.getCurrentPage().getTopAppBar().getNavigation() != null, what + " menu button");
                    if (tiled) {
                        double panel = platform == MobileOs.ANDROID ? 360 : 280;
                        assertEquals(panel, drawer.getPanel().getWidth(), what);
                        assertEquals(0, drawer.getPanel().getTranslateX(), what);
                        assertEquals(panel, inScene(shell.getCurrentPage().getTopAppBar()).getMinX(), what + " pages beside it");
                    }
                });
            }
        }
    }

    @FxTest
    public void tiledDrawerStaysAsItsItemsNavigate() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 1210);
                var drawer = drawer(shell);
                layOut(shell, 1210);
                var seen = new ArrayList<Boolean>();
                shell.drawerShowingProperty().addListener((obs, old, value) -> seen.add(value));
                shell.showDrawer();
                drawer.show(shell);
                assertSame(frame(shell), drawer.getParent(), platform + " stays in the frame");
                assertFalse(drawer.isShowing(), platform.toString());

                fire(drawer.lookup("#drawer-second"));
                assertEquals("Second", shell.getSelectedTab().getName(), platform + " the item's action");
                assertEquals("Second", drawer.getSelectedItem().getName(), platform.toString());
                assertSame(frame(shell), drawer.getParent(), platform + " after the tap");
                shell.hideDrawer();
                drawer.hide();
                assertSame(frame(shell), drawer.getParent(), platform + " after a hide");
                assertTrue(shell.isDrawerTiled(), platform.toString());
                assertEquals(List.of(), seen, platform + " never modal");
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigation(), platform + " the new tab's page");
            });
        }
    }

    @FxTest
    public void modalDrawerTilesAtOnceAndComesBackModal() {
        for (MobileOs platform : PLATFORMS) {
            double narrow = platform == MobileOs.ANDROID ? 600 : 1060;
            FxTester.runAndWait(() -> {
                var shell = shell(platform, narrow);
                var drawer = drawer(shell);
                layOut(shell, narrow);
                shell.getScene().getPreferences().setReducedMotion(false);
                shell.showDrawer();
                assertTrue(shell.isDrawerShowing(), platform.toString());
                assertNotSame(frame(shell), drawer.getParent(), platform + " on its layer");

                layOut(shell, 1210);
                assertTrue(shell.isDrawerTiled(), platform.toString());
                assertSame(frame(shell), drawer.getParent(), platform + " tiled");
                assertFalse(shell.isDrawerShowing(), platform + " no longer modal");
                assertNull(drawer.current, platform + " without motion");
                assertEquals(0, drawer.getPanel().getTranslateX(), platform.toString());
                assertNull(shell.getCurrentPage().getTopAppBar().getNavigation(), platform + " no menu button");

                layOut(shell, narrow);
                assertFalse(shell.isDrawerTiled(), platform.toString());
                assertNull(drawer.getParent(), platform + " modal and hidden");
                assertFalse(drawer.getPseudoClassStates().contains(TILED), platform.toString());
                assertFalse(shell.isDrawerShowing(), platform.toString());
                assertNotNull(shell.getCurrentPage().getTopAppBar().getNavigation(), platform + " the menu button again");
                shell.getScene().getPreferences().setReducedMotion(true);
                shell.showDrawer();
                assertTrue(drawer.isShowing(), platform + " opens again");
                assertTrue(drawer.lookup(".scrim").isVisible(), platform + " over its scrim");
            });
        }
    }

    @FxTest
    public void optOutStaysModal() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 1210);
                var drawer = drawer(shell);
                shell.setTileDrawer(false);
                layOut(shell, 1210);
                assertFalse(shell.isDrawerTiled(), platform.toString());
                assertNotNull(shell.getCurrentPage().getTopAppBar().getNavigation(), platform + " menu button");
                shell.showDrawer();
                assertTrue(shell.isDrawerShowing(), platform.toString());

                shell.setTileDrawer(true);
                layOut(shell, 1210);
                assertTrue(shell.isDrawerTiled(), platform.toString());
                assertFalse(shell.isDrawerShowing(), platform.toString());
                assertSame(frame(shell), drawer.getParent(), platform.toString());
            });
        }
    }

    @FxTest
    public void tiledDrawerKeepsOutOfTheSafeArea() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 1210);
                var drawer = drawer(shell);
                var page = shell.getCurrentPage();
                page.setExtendsUnderSystemBars(true);
                shell.safeAreaProperty().set(new Insets(24, 40, 20, 40));
                layOut(shell, 1210);
                assertTrue(shell.isDrawerTiled(), platform.toString());
                var padding = drawer.getPanel().getPadding();
                assertEquals(24, padding.getTop(), platform.toString());
                assertEquals(20, padding.getBottom(), platform.toString());
                assertEquals(40, padding.getLeft(), platform.toString());
                assertEquals(0, page.getSafeArea().getLeft(), platform + " the pages' start");
                assertEquals(40, page.getSafeArea().getRight(), platform + " the pages' end");
            });
        }
    }

    private static boolean tiles(MobileOs platform, double width) {
        return platform == MobileOs.ANDROID ? width >= 840 : width >= 1061;
    }

    private static Node frame(Shell shell) {
        return shell.lookup(".frame");
    }

    private static NavigationDrawer drawer(Shell shell) {
        var drawer = new NavigationDrawer("Title");
        drawer.select(drawer.addItem("First", Icons.CHECK, () -> select(shell, "First")));
        drawer.addItem("Second", Icons.REFRESH, () -> select(shell, "Second"));
        shell.setDrawer(drawer);
        return drawer;
    }

    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, new Page("First", new StackPane()));
        shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        return shell;
    }

    private static void layOut(Shell shell, double width) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, 700);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the width
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static javafx.geometry.Bounds inScene(Region region) {
        return region.localToScene(region.getLayoutBounds());
    }

    // as a tap on the tab
    private static void select(Shell shell, String tab) {
        fire(shell.lookup("#tab-" + tab.toLowerCase()));
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final double[] WIDTHS = {600, 840, 1060, 1061, 1210};
    private static final PseudoClass TILED = PseudoClass.getPseudoClass("tiled");

}
