package us.hebi.mobile.ui.controls;

import javafx.application.Application;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobile.ui.controls.MobileRoot.Layer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A menu and a bottom sheet shown from inside a dark-scheme container on a light scene draw in the dark scheme, and in
 * the scene's again when they show from outside it
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class OverlaySchemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @TestFx
    public void menuTakesTheSchemeOfItsButton() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var plain = menuButton();
            var inDark = menuButton();
            var dark = new VBox(inDark);
            dark.getStyleClass().add("dark-scheme");
            var page = new VBox(plain, dark);
            var root = show(platform, page);
            var light = menuFill(root, plain);
            var darkInLight = menuFill(root, inDark);
            assertNotEquals(light, darkInLight, platform + " dark in light");
            // the same menu, out of the container
            FxPlatform.runAndWait(() -> page.getChildren().add(inDark));
            assertEquals(light, menuFill(root, inDark), platform + " light again");

            FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            settle();
            assertEquals(darkInLight, menuFill(root, plain), platform + " the dark scheme's");
        }
    }

    // through the shell, which shows the sheet itself
    @TestFx
    public void bottomSheetTakesTheSchemeOfItsNode() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var plain = new Region();
            var inDark = new Region();
            var dark = new VBox(inDark);
            dark.getStyleClass().add("dark-scheme");
            show(platform, new VBox(plain, dark));
            var sheet = new BottomSheet("Sheet");
            var light = sheetFill(sheet, plain);
            var darkInLight = sheetFill(sheet, inDark);
            assertNotEquals(light, darkInLight, platform + " dark in light");
            assertEquals(light, sheetFill(sheet, plain), platform + " light again");

            FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            settle();
            assertEquals(darkInLight, sheetFill(sheet, plain), platform + " the dark scheme's");
        }
    }

    // a light scene with a shell whose page shows the content
    private static MobileRoot show(MobileOs platform, Node content) throws Exception {
        FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
        });
        var shell = FxPlatform.runAndWait(() -> {
            var created = new Shell();
            var holder = new StackPane(content);
            created.addTab("First", Icons.CHECK, new Page("First") {
                @Override
                public Node getContent() {
                    return holder;
                }
            });
            return created;
        });
        var scene = FxPlatform.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        settle();
        return (MobileRoot) scene.getRoot();
    }

    // the fill of the menu's surface while it shows from the button
    private static Paint menuFill(MobileRoot root, MenuButton button) {
        FxPlatform.runAndWait(button::show);
        settle();
        return FxPlatform.runAndWait(() -> {
            var menu = root.getLayer(Layer.MENU).children().stream()
                    .filter(SceneMenu.class::isInstance)
                    .findFirst().orElseThrow();
            var fill = ((Region) menu.lookup(".menu-surface")).getBackground().getFills().get(0).getFill();
            button.hide();
            return fill;
        });
    }

    // the sheet's fill while it shows from the node
    private static Paint sheetFill(BottomSheet sheet, Node from) {
        FxPlatform.runAndWait(() -> sheet.show(from));
        settle();
        return FxPlatform.runAndWait(() -> {
            assertTrue(sheet.isShowing());
            var fill = sheet.getBackground().getFills().get(0).getFill();
            sheet.hide();
            return fill;
        });
    }

    private static MenuButton menuButton() {
        var button = new MenuButton("Menu");
        button.getItems().addAll(new MenuItem("One"), new MenuItem("Two"));
        return button;
    }

    private static void settle() {
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(FxPlatform::finishTransitions);
    }

}
