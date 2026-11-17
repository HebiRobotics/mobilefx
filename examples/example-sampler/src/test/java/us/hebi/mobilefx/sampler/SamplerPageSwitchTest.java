package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.testing.FakeSystemBars;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's catalog: what a page opened goes away with it, the overlays with the page's
 * own root and a dialog on the sampler's root when the next page takes its place, and the page bar's look menu, which
 * checks the platform, the appearance and the text size that show and shows the ones chosen
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SamplerPageSwitchTest {

    @BeforeAll
    public static void start() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> {
            // as HostApplication starts it on the desktop
            var root = new MobileRoot();
            stage = new Stage();
            stage.setScene(new Scene(root, 420, 900));
            // without the app's saved appearance, which would write the desktop's settings
            new Sampler(MobileOs.current(), MobileFx::safeAreaProperty).start(root);
            stage.show();
            // the tab's root, the catalog beside or below the page
            split = (ListDetailPage) ((Shell) root.getContent()).getCurrentPage();
        });
        FxTester.waitForEvents();
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            stage.hide();
            MobileTheme.setAppearance(Appearance.SYSTEM);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void noPageShowsOnTheSamplersRoot() {
        var pages = SamplerPages.all().stream().filter(page -> !page.isDemo()).toList();
        var frame = FxTester.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (int i = 0; i <= pages.size(); i++) {
            var page = pages.get(i % pages.size()).getName();
            open(page);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertSame(frame, stage.getScene().lookup(".mobile-root"), page + " in the sampler's frame");
                // the frame's layers above its content
                assertEquals(List.of(), overlays(frame), page + " and the page before it");
            });
        }
    }

    @Test
    public void theNextPageClosesADialogOnTheSamplersRoot() throws Exception {
        var frame = FxTester.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (String button : new String[]{"Open a dialog", "Open an alert"}) {
            open("Dialogs and snackbars");
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                        .filter(onPage -> button.equals(onPage.getText())).findFirst().orElseThrow().fire();
                assertEquals(0, dialogs(), button + " without a window");
                assertEquals(1, overlays(frame).size(), button + " over the page");
                open("Buttons");
            });
            // which it leaves by its motion
            FxTester.waitFor(5, TimeUnit.SECONDS, () -> FxTester.runAndWait(() -> overlays(frame).isEmpty()));
        }
    }

    // the light and dark button and the platform's name were two switches, one menu has both, captioned
    @Test
    public void theLookMenuChecksAndSetsThePlatformAndTheAppearance() {
        FxTester.runAndWait(() -> {
            var actions = Sampler.detail(SamplerPages.all().get(0)).getTopAppBar().getActions();
            assertEquals(1, actions.size(), actions.toString());
            var look = (MenuButton) actions.getFirst();
            assertEquals(List.of("Platform", "iOS", "Android", "Appearance", "Light", "Dark", "System",
                            "Text size", "System", "xSmall", "Large", "xxxLarge", "AX1", "AX5"),
                    look.getItems().stream().filter(item -> !(item instanceof SeparatorMenuItem)).map(MenuItem::getText).toList());
            try {
                MobileTheme.setPlatform(MobileOs.IOS);
                MobileTheme.setAppearance(Appearance.SYSTEM);
                assertEquals(List.of("iOS", "System", "System"), checked(look));
                item(look, "Android").fire();
                item(look, "Dark").fire();
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
                assertEquals(Appearance.DARK, MobileTheme.getAppearance());
                assertEquals(List.of("Android", "Dark", "System"), checked(look));
            } finally {
                MobileTheme.setPlatform(MobileOs.IOS);
                MobileTheme.setAppearance(Appearance.SYSTEM);
            }
        });
    }

    // a step keeps its place on the other platform and takes that platform's size, System the system's
    @Test
    public void theLookMenuSetsTheTextSizeOnEitherPlatform() {
        FxTester.runAndWait(() -> {
            var look = (MenuButton) Sampler.detail(SamplerPages.all().get(0)).getTopAppBar().getActions().getFirst();
            try {
                MobileTheme.setPlatform(MobileOs.IOS);
                item(look, "AX5").fire();
                assertEquals(53, buttonFontSize());
                item(look, "Android").fire();
                assertEquals(List.of("Android", "System", "200 %"), checked(look));
                assertEquals(26, buttonFontSize());
                look.getItems().stream().filter(item -> "System".equals(item.getText()))
                        .reduce((first, last) -> last).orElseThrow().fire();
                assertEquals(MobileTheme.getStylesheet(MobileOs.ANDROID), Application.getUserAgentStylesheet());
            } finally {
                TextSize.selectedProperty().set(TextSize.SYSTEM);
                MobileTheme.Host.setSystemFontScale(null);
                MobileTheme.setPlatform(MobileOs.IOS);
            }
        });
    }

    // a stock button's text in the theme as it is
    private static double buttonFontSize() {
        var button = new Button("Button");
        new Scene(new StackPane(button));
        button.applyCss();
        return button.getFont().getSize();
    }

    private static List<String> checked(MenuButton menu) {
        return menu.getItems().stream().filter(item -> item instanceof RadioMenuItem radio && radio.isSelected())
                .map(MenuItem::getText).toList();
    }

    private static MenuItem item(MenuButton menu, String text) {
        return menu.getItems().stream().filter(item -> text.equals(item.getText())).findFirst().orElseThrow();
    }

    // a check under Settings, a component on its tab
    private static void open(String name) {
        var root = (MobileRoot) stage.getScene().getRoot();
        if (SamplerPages.all().stream().anyMatch(page -> page.getName().equals(name) && page.getGroup().equals(SamplerPages.CHECKS))) {
            CatalogTest.openCheck(root, name);
            return;
        }
        FxTester.runAndWait(() -> {
            if (!((Shell) root.getContent()).getSelectedTab().getName().equals("Sampler")) {
                root.lookup("#tab-sampler").executeAccessibleAction(AccessibleAction.FIRE);
            }
        });
        CatalogTest.open(split, name);
    }

    // what shows on the layers above the frame's content
    private static List<Node> overlays(MobileRoot frame) {
        return frame.getChildrenUnmodifiable().stream().skip(1)
                .flatMap(layer -> ((Parent) layer).getChildrenUnmodifiable().stream())
                .filter(node -> !(node instanceof SystemBarsPreview)).toList();
    }

    // the windows that the sampler's own owns
    private static long dialogs() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Stage owned && owned.getOwner() == stage && owned.isShowing()).count();
    }

    private static Stage stage;
    private static ListDetailPage split;

}
