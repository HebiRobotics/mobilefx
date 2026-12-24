package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The bars, the snackbar and the sheets keep the stylesheet's padding in a safe area and take the inset
 * only where it is larger, also after the stylesheet's padding changed with a state
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class SafeAreaPaddingTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void barsKeepTheAppsPadding() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = phone(platform, 393, 700, ".tab-bar, .top-app-bar { -fx-padding: 30px; }");
                assertEquals(new Insets(59, 30, 30, 30), shell.getCurrentPage().getTopAppBar().getPadding(), platform.name());
                // UIKit's floats over the home indicator with the stylesheet's padding
                assertEquals(platform.isIos() ? new Insets(30) : new Insets(30, 30, 34, 30),
                        ((Region) shell.lookup(".tab-bar")).getPadding(), platform.name());
            });
        }
    }

    // the iOS look on an Android phone, whose navigation bar holds buttons where an iPhone's home indicator lies
    @FxTest
    public void floatingTabBarClearsAndroidsNavigationBar() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = phone(MobileOs.IOS, 393, 700, null);
            shell.safeAreaProperty().set(new Insets(24, 0, 48, 0));
            layOut(shell);
            layOut(shell);
            var tabBar = (Region) shell.lookup(".tab-bar");
            double below = Motion.ANDROID ? 48 : 0;
            assertEquals(700 - below, Nodes.getSceneBounds(tabBar).getMaxY(), 0.5);
            assertEquals(tabBar.getHeight() + below, shell.getCurrentPage().getBottomContentInset(), 0.5);
        });
    }

    @FxTest
    public void bottomBarAndRailKeepTheAppsPadding() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            page.setBottomAppBar(new BottomAppBar(new Label("Edit")));
            var shell = phone(MobileOs.ANDROID, 393, 700, ".bottom-app-bar { -fx-padding: 30px; }", page);
            assertEquals(new Insets(30, 30, 34, 30), page.getBottomAppBar().getPadding());

            var wide = phone(MobileOs.ANDROID, 700, 900, ".rail { -fx-padding: 30px; }");
            var rail = (Region) wide.lookup(".rail");
            assertTrue(rail.isVisible());
            assertEquals(new Insets(59, 30, 30, 30), rail.getPadding());
        });
    }

    @FxTest
    public void snackbarKeepsTheAppsPadding() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = phone(platform, 393, 700, ".snackbar { -fx-padding: 30px; }");
                shell.safeAreaProperty().set(new Insets(10));
                layOut(shell);
                var snackbar = new Snackbar("Saved");
                snackbar.show(shell);
                layOut(shell);
                var padding = snackbar.getPadding();
                if (platform.isIos()) {
                    assertEquals(new Insets(30), padding);
                } else {
                    // above the tab bar by its own padding
                    var tabBar = (Region) shell.lookup(".tab-bar");
                    assertEquals(new Insets(30, 30, tabBar.getHeight() + 30, 30), padding);
                }
            });
        }
    }

    @FxTest
    public void sheetsKeepTheAppsPadding() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = phone(platform, 393, 700, ".bottom-sheet, .action-sheet, .side-sheet > .panel { -fx-padding: 30px; }");
                shell.safeAreaProperty().set(new Insets(10));
                layOut(shell);
                var bottomSheet = new BottomSheet("Sheet");
                shell.showSheet(bottomSheet);
                layOut(shell);
                assertEquals(new Insets(30), bottomSheet.getPadding(), platform.name());

                var actionSheet = new ActionSheet("Title", "Message").addAction("One", () -> {
                });
                actionSheet.setCentered(true);
                actionSheet.show(shell);
                layOut(shell);
                assertEquals(new Insets(30), actionSheet.getPadding(), platform.name());

                var side = new SideSheet("Side", new StackPane());
                side.show(shell);
                layOut(shell);
                assertEquals(new Insets(30), side.getPanel().getPadding(), platform.name());
            });
        }
    }

    @FxTest
    public void safeAreaReplacesTheThemesDefaultInset() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            // the theme's top bar in place of the iPhone 14 Pro's safe area, which the :ios rule holds
            var ios = phone(MobileOs.IOS, 393, 700, null);
            ios.safeAreaProperty().set(new Insets(47, 0, 34, 0));
            layOut(ios);
            assertEquals(new Insets(47, 4, 0, 4), ios.getCurrentPage().getTopAppBar().getPadding());
            var sheet = new BottomSheet("Sheet");
            ios.showSheet(sheet);
            layOut(ios);
            assertEquals(new Insets(8, 0, 34, 0), sheet.getPadding());
            var side = new SideSheet("Side", new StackPane());
            side.show(ios);
            layOut(ios);
            assertEquals(new Insets(47, 0, 34, 0), side.getPanel().getPadding());

            // the tab bar's padding of the portrait screen and then of the landscape one
            var android = phone(MobileOs.ANDROID, 393, 700, null);
            var tabBar = (Region) android.lookup(".tab-bar");
            assertEquals(new Insets(0, 0, 34, 0), tabBar.getPadding());
            android.safeAreaProperty().set(new Insets(24, 0, 1, 0));
            layOut(android);
            assertEquals(new Insets(0, 0, 1, 0), tabBar.getPadding());
            MobileRoot.of(android).resize(700, 393);
            // and the chrome that changed with it
            layOut(android);
            layOut(android);
            assertTrue(android.compactHeightProperty().get());
            // Compose's short navigation bar has no padding of its own there either
            assertEquals(new Insets(0, 0, 1, 0), tabBar.getPadding());
        });
    }

    @FxTest
    public void safeAreaBeforeTheScene() throws Exception {
        // as on a phone whose insets arrived before the app's first page
        var ios = FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.safeAreaProperty().set(new Insets(47, 0, 34, 0));
            shell.addTab("One", Icons.CHECK, page());
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getRoot().pseudoClassStateChanged(PseudoClass.getPseudoClass("ios"), true);
            scene.getPreferences().setReducedMotion(true);
            return shell;
        });
        FxTestToolkit.runAndWait(() -> {
            layOut(ios);
            assertEquals(new Insets(47, 4, 0, 4), ios.getCurrentPage().getTopAppBar().getPadding());
        });
    }

    @FxTest
    public void stylesheetPaddingAppliesAfterTheSafeAreaIsCleared() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var ios = phone(MobileOs.IOS, 393, 700, null);
            ios.safeAreaProperty().set(new Insets(59, 0, 34, 0));
            layOut(ios);
            ios.safeAreaProperty().set(Insets.EMPTY);
            layOut(ios);
            var topBar = ios.getCurrentPage().getTopAppBar();
            assertEquals("", topBar.getStyle());
            assertEquals(new Insets(59, 4, 0, 4), topBar.getPadding());
        });
    }

    // the safe area apart from the stylesheet's padding, which a later CSS pass still sets on its own
    @FxTest
    public void laterStylesheetsStillChangeThePaddingWithASafeArea() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = phone(MobileOs.ANDROID, 393, 700, null);
            var topBar = shell.getCurrentPage().getTopAppBar();
            assertEquals("", topBar.getStyle(), "no inline style");
            assertEquals(59, topBar.getPadding().getTop());
            topBar.getScene().getStylesheets().add("data:text/css;base64,"
                    + Base64.getEncoder().encodeToString(".top-app-bar { -fx-padding: 70px 30px; }".getBytes(StandardCharsets.UTF_8)));
            layOut(shell);
            assertEquals(new Insets(70, 30, 70, 30), topBar.getPadding(), "the stylesheet's where it is larger");
            topBar.getScene().getStylesheets().clear();
            layOut(shell);
            assertEquals(59, topBar.getPadding().getTop(), "and the safe area again");
        });
    }

    // a tab with a page on a phone's screen with the iPhone 14 Pro's safe area and the app's stylesheet if any,
    // under reduced motion, so nothing slides
    private static Shell phone(MobileOs platform, double width, double height, String css, Page... pages) {
        var shell = new Shell();
        shell.addTab("One", Icons.CHECK, pages.length > 0 ? pages[0] : page());
        // a second tab, whose bar shows
        shell.addTab("Two", Icons.REFRESH, page());
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // as MobileTheme marks the root
        scene.getRoot().pseudoClassStateChanged(PseudoClass.getPseudoClass(platform.isIos() ? "ios" : "android"), true);
        if (css != null) {
            scene.getStylesheets().add("data:text/css;base64,"
                    + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8)));
        }
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(width, height);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static Page page() {
        return new Page("Page", new StackPane());
    }

}
