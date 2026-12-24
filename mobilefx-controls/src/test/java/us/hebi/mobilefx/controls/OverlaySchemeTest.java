package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A menu and a bottom sheet shown from inside a dark-scheme container on a light scene draw in the dark scheme, and in
 * the scene's again when they show from outside it
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
@Tag("theme-install")
public class OverlaySchemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
    }

    @FxTest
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
            FxTester.runAndWait(() -> page.getChildren().add(inDark));
            assertEquals(light, menuFill(root, inDark), platform + " light again");

            FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            FxTester.settle(root.getScene());
            assertEquals(darkInLight, menuFill(root, plain), platform + " the dark scheme's");
        }
    }

    // through the shell, which shows the sheet itself
    @FxTest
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

            FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            FxTester.settle(plain.getScene());
            assertEquals(darkInLight, sheetFill(sheet, plain), platform + " the dark scheme's");
        }
    }

    // its surface, handle, and footer too, which are beside it
    @FxTest
    public void bottomSheetOfItsOwnScheme() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var plain = new Region();
            var inDark = new Region();
            var dark = new VBox(inDark);
            dark.getStyleClass().add("dark-scheme");
            show(platform, new VBox(plain, dark));
            var sheet = new BottomSheet("Sheet").footer(new Button("Done"));
            var light = partsOf(sheet, plain);
            var darkInLight = partsOf(sheet, inDark);
            assertNotEquals(light, darkInLight, platform.name());

            FxTester.runAndWait(() -> sheet.getStyleClass().add("dark-scheme"));
            assertEquals(darkInLight, partsOf(sheet, plain), platform + " dark before it shows");
            FxTester.runAndWait(() -> sheet.show(plain));
            FxTester.runAndWait(() -> sheet.getStyleClass().remove("dark-scheme"));
            FxTester.settle(plain.getScene());
            assertEquals(light, FxTester.runAndWait(() -> parts(sheet)), platform + " light while it shows");
            FxTester.runAndWait(() -> sheet.getStyleClass().add("dark-scheme"));
            FxTester.settle(plain.getScene());
            assertEquals(darkInLight, FxTester.runAndWait(() -> parts(sheet)), platform + " dark while it shows");
            FxTester.runAndWait(() -> sheet.hide());
        }
    }

    @FxTest
    public void bottomSheetOfItsOwnAccent() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var from = new Region();
            show(platform, from);
            var inContent = new Button("Content");
            var inFooter = new Button("Footer");
            inContent.getStyleClass().add(Styles.ACCENT);
            inFooter.getStyleClass().add(Styles.ACCENT);
            var sheet = new BottomSheet("Sheet").buttons(inContent).footer(inFooter);
            var fills = new HashSet<Paint>();
            // before it shows, and while it shows
            for (var accent : new Color[]{Color.CRIMSON, Color.SEAGREEN, null}) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setAccent(sheet, accent, null);
                    if (!sheet.isShowing()) {
                        sheet.show(from);
                    }
                });
                FxTester.settle(from.getScene());
                FxTester.runAndWait(() -> {
                    assertEquals(fill(inContent), fill(inFooter), platform + " " + accent);
                    fills.add(fill(inFooter));
                });
            }
            assertEquals(3, fills.size(), platform + " " + fills);
            FxTester.runAndWait(() -> sheet.hide());
        }
    }

    // also one shown from a button of its footer
    @FxTest
    public void overlayFromTheFooterTakesTheStyleOfTheSheet() throws Exception {
        String stylesheet = OverlaySchemeTest.class.getResource("overlay-stylesheets.css").toExternalForm();
        var from = new Region();
        show(MobileOs.IOS, from);
        var button = new Button("More");
        var sheet = new BottomSheet("Sheet").footer(button);
        var over = new BottomSheet("Over");
        FxTester.runAndWait(() -> {
            sheet.getStyleClass().add("dark-scheme");
            sheet.getStylesheets().add(stylesheet);
            MobileTheme.setAccent(sheet, Color.CRIMSON, null);
            sheet.show(from);
        });
        FxTester.settle(from.getScene());
        FxTester.runAndWait(() -> {
            over.show(button);
            var shown = ModalSheet.of(over);
            assertTrue(shown.getStyleClass().contains("dark-scheme"));
            assertEquals(1, shown.getStylesheets().stream().filter(stylesheet::equals).count());
            assertNotNull(MobileTheme.accentSheet(shown));
            assertEquals(MobileTheme.accentSheet(sheet), MobileTheme.accentSheet(shown));
            over.hide();
            sheet.hide();
        });
    }

    // the backgrounds of the parts that stay in place while the content scrolls
    private static List<Background> parts(BottomSheet sheet) {
        return Stream.of(".surface", ".handle", ".grab", ".footer")
                .map(part -> ((Region) ModalSheet.of(sheet).lookup(part)).getBackground()).toList();
    }

    private static List<Background> partsOf(BottomSheet sheet, Node from) {
        FxTester.runAndWait(() -> sheet.show(from));
        FxTester.settle(from.getScene());
        return FxTester.runAndWait(() -> {
            var parts = parts(sheet);
            sheet.hide();
            return parts;
        });
    }

    private static Paint fill(Region region) {
        return region.getBackground().getFills().getFirst().getFill();
    }

    // a light scene with a shell whose page shows the content
    private static MobileRoot show(MobileOs platform, Node content) throws Exception {
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
        });
        var shell = FxTester.runAndWait(() -> {
            var created = new Shell();
            var holder = new StackPane(content);
            created.addTab("First", Icons.CHECK, new Page("First", holder));
            return created;
        });
        var scene = FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        FxTester.settle(scene);
        return (MobileRoot) scene.getRoot();
    }

    // the fill of the menu's surface while it shows from the button
    private static Paint menuFill(MobileRoot root, MenuButton button) {
        FxTester.runAndWait(button::show);
        FxTester.settle(root.getScene());
        return FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> sheet.show(from));
        FxTester.settle(from.getScene());
        return FxTester.runAndWait(() -> {
            assertTrue(sheet.isShowing());
            var fill = ((Region) ModalSheet.of(sheet).lookup(".surface")).getBackground().getFills().get(0).getFill();
            sheet.hide();
            return fill;
        });
    }

    private static MenuButton menuButton() {
        var button = new MenuButton("Menu");
        button.getItems().addAll(new MenuItem("One"), new MenuItem("Two"));
        return button;
    }

}
