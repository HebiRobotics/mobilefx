package us.hebi.mobilefx.controls;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A page under the system bars, as SwiftUI's ignoresSafeArea(), takes the whole window and gets the safe area to keep
 * its own controls out of, which follows a rotation; other pages stay inside the safe area
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class ShellExtendsUnderSystemBarsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void contentTakesTheWholeWindow() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var content = new StackPane();
                var page = barless(content);
                var shell = phone(platform, page);
                assertEquals(INSIDE, inScene(content), platform + " inside the safe area");
                assertEquals(Insets.EMPTY, page.getSafeArea(), platform.toString());

                page.setExtendsUnderSystemBars(true);
                layOut(shell);
                assertEquals(WINDOW, inScene(content), platform + " under the system bars");
                assertEquals(SAFE_AREA, page.getSafeArea(), platform.toString());

                page.setExtendsUnderSystemBars(false);
                layOut(shell);
                assertEquals(INSIDE, inScene(content), platform + " back inside");
                assertEquals(Insets.EMPTY, page.getSafeArea(), platform.toString());
            }
        });
    }

    @FxTest
    public void safeAreaFollowsTheRotation() {
        FxTester.runAndWait(() -> {
            var content = new StackPane();
            var page = barless(content);
            page.setExtendsUnderSystemBars(true);
            var shell = phone(MobileOs.IOS, page);
            var portrait = new Insets(59, 0, 34, 0);
            shell.setSafeArea(portrait);
            MobileRoot.of(shell).resize(HEIGHT, WIDTH);
            layOut(shell);
            layOut(shell);
            assertEquals(portrait, page.getSafeArea());
            assertEquals(new BoundingBox(0, 0, HEIGHT, WIDTH), inScene(content));
        });
    }

    @FxTest
    public void pushedPageUnderTheSystemBarsUntilPopped() {
        FxTester.runAndWait(() -> {
            var rootContent = new StackPane();
            var root = barless(rootContent);
            var shell = phone(MobileOs.IOS, root);
            var content = new StackPane();
            var pushed = barless(content);
            pushed.setExtendsUnderSystemBars(true);
            shell.push(pushed);
            layOut(shell);
            assertEquals(WINDOW, inScene(content));
            assertEquals(SAFE_AREA, pushed.getSafeArea());

            assertTrue(shell.back());
            layOut(shell);
            assertSame(root, shell.getCurrentPage());
            assertEquals(INSIDE, inScene(rootContent));
        });
    }

    // a tab with the page on a phone in landscape with its safe area, under reduced motion, so nothing slides
    private static Shell phone(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, page);
        var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.setSafeArea(SAFE_AREA);
        // the chrome that changed with the size of the first layout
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

    // a page without its top app bar and the tab bar, as a camera's picture
    private static Page barless(Node content) {
        var page = new Page("Page", content);
        page.setTopAppBarVisible(false);
        page.setTabBarVisible(false);
        return page;
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static final double WIDTH = 852;
    private static final double HEIGHT = 393;
    private static final Insets SAFE_AREA = new Insets(0, 59, 21, 59);
    private static final Bounds WINDOW = new BoundingBox(0, 0, WIDTH, HEIGHT);
    private static final Bounds INSIDE = new BoundingBox(59, 0, WIDTH - 2 * 59, HEIGHT - 21);

}
