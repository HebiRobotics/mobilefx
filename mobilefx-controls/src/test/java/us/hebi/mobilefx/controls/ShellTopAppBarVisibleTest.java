package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page hides its top app bar as with UINavigationController's isNavigationBarHidden, while it shows and from the
 * moment it says so, and its content starts below the status bar
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class ShellTopAppBarVisibleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void contentStartsBelowTheStatusBar() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var scroll = new ScrollPane(rows(40));
                var page = page(scroll);
                page.setTopAppBarVisible(false);
                var shell = phone(platform, page);
                var bar = page.getTopAppBar();
                assertFalse(bar.isVisible(), platform.toString());
                assertEquals(TOP, Nodes.sceneBounds(scroll).getMinY(), platform + " below the status bar");

                page.setTopAppBarVisible(true);
                layOut(shell);
                assertTrue(bar.isVisible(), platform + " back as it says so");
                assertEquals(Nodes.sceneBounds(bar).getMaxY(), Nodes.sceneBounds(scroll).getMinY(), platform + " below the bar");
                assertTrue(Nodes.sceneBounds(bar).getMaxY() > TOP, platform.toString());

                page.setTopAppBarVisible(false);
                layOut(shell);
                assertFalse(bar.isVisible(), platform.toString());
                assertEquals(TOP, Nodes.sceneBounds(scroll).getMinY(), platform.toString());

                // hidden chrome pads the frame instead
                page.setChromeVisible(false);
                layOut(shell);
                assertEquals(TOP, Nodes.sceneBounds(scroll).getMinY(), platform + " once");
            }
        });
    }

    @FxTest
    public void pushedPageHidesItsBarUntilPopped() {
        FxTester.runAndWait(() -> {
            var rootScroll = new ScrollPane(rows(40));
            var root = page(rootScroll);
            var shell = phone(MobileOs.IOS, root);
            var scroll = new ScrollPane(rows(40));
            var pushed = page(scroll);
            pushed.setTopAppBarVisible(false);
            shell.push(pushed);
            layOut(shell);
            assertFalse(pushed.getTopAppBar().isVisible());
            assertEquals(TOP, Nodes.sceneBounds(scroll).getMinY());

            assertTrue(shell.back());
            layOut(shell);
            assertSame(root, shell.getCurrentPage());
            assertTrue(root.getTopAppBar().isVisible());
            assertEquals(Nodes.sceneBounds(root.getTopAppBar()).getMaxY(), Nodes.sceneBounds(rootScroll).getMinY());
        });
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
        FxTester.layoutPulse(shell.getScene());
    }

    private static Page page(Node content) {
        return new Page("Page", content);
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
