package us.hebi.mobile.ui.controls;

import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;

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
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void contentStartsBelowTheStatusBar() {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var scroll = new ScrollPane(rows(40));
                var page = page(scroll);
                page.setTopAppBarVisible(false);
                var shell = phone(platform, page);
                var bar = page.getTopAppBar();
                assertFalse(bar.isVisible(), platform.toString());
                assertEquals(TOP, inScene(scroll).getMinY(), platform + " below the status bar");

                page.setTopAppBarVisible(true);
                layOut(shell);
                assertTrue(bar.isVisible(), platform + " back as it says so");
                assertEquals(inScene(bar).getMaxY(), inScene(scroll).getMinY(), platform + " below the bar");
                assertTrue(inScene(bar).getMaxY() > TOP, platform.toString());

                page.setTopAppBarVisible(false);
                layOut(shell);
                assertFalse(bar.isVisible(), platform.toString());
                assertEquals(TOP, inScene(scroll).getMinY(), platform.toString());

                // hidden chrome pads the frame instead
                shell.setChromeVisible(false);
                layOut(shell);
                assertEquals(TOP, inScene(scroll).getMinY(), platform + " once");
            }
        });
    }

    @TestFx
    public void pushedPageHidesItsBarUntilPopped() {
        FxPlatform.runAndWait(() -> {
            var rootScroll = new ScrollPane(rows(40));
            var root = page(rootScroll);
            var shell = phone(MobileOs.IOS, root);
            var scroll = new ScrollPane(rows(40));
            var pushed = page(scroll);
            pushed.setTopAppBarVisible(false);
            shell.push(pushed);
            layOut(shell);
            assertFalse(pushed.getTopAppBar().isVisible());
            assertEquals(TOP, inScene(scroll).getMinY());

            assertTrue(shell.back());
            layOut(shell);
            assertSame(root, shell.getCurrentPage());
            assertTrue(root.getTopAppBar().isVisible());
            assertEquals(inScene(root.getTopAppBar()).getMaxY(), inScene(rootScroll).getMinY());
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
        FxPlatform.layoutPulse(shell.getScene());
    }

    private static Page page(Node content) {
        return new Page("Page") {
            @Override
            public Node getContent() {
                return content;
            }
        };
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
