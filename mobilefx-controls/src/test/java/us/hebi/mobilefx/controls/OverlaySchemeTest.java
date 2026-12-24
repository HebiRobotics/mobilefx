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
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A menu and a bottom sheet take the color scheme of the node that they are shown from. They are dark if the node is
 * inside a dark-scheme container on a light scene, and light again for a node outside of it.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
@Tag("theme-install")
public class OverlaySchemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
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
            // the same menu button after it was moved out of the container
            FxTestToolkit.runAndWait(() -> page.getChildren().add(inDark));
            assertEquals(light, menuFill(root, inDark), platform + " light again");

            FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            FxTestToolkit.waitForIdle(root.getScene());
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

            FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            FxTestToolkit.waitForIdle(plain.getScene());
            assertEquals(darkInLight, sheetFill(sheet, plain), platform + " the dark scheme's");
        }
    }

    // also the surface, the handle, and the footer, which are outside of the sheet node
    @FxTest
    public void bottomSheetOfItsOwnScheme() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var plain = new Region();
            var inDark = new Region();
            var dark = new VBox(inDark);
            dark.getStyleClass().add("dark-scheme");
            show(platform, new VBox(plain, dark));
            var sheet = new BottomSheet("Sheet").setFooter(new Button("Done"));
            var light = partsOf(sheet, plain);
            var darkInLight = partsOf(sheet, inDark);
            assertNotEquals(light, darkInLight, platform.name());

            FxTestToolkit.runAndWait(() -> sheet.getStyleClass().add("dark-scheme"));
            assertEquals(darkInLight, partsOf(sheet, plain), platform + " dark before it shows");
            FxTestToolkit.runAndWait(() -> sheet.show(plain));
            FxTestToolkit.runAndWait(() -> sheet.getStyleClass().remove("dark-scheme"));
            FxTestToolkit.waitForIdle(plain.getScene());
            assertEquals(light, FxTestToolkit.runAndWait(() -> parts(sheet)), platform + " light while it shows");
            FxTestToolkit.runAndWait(() -> sheet.getStyleClass().add("dark-scheme"));
            FxTestToolkit.waitForIdle(plain.getScene());
            assertEquals(darkInLight, FxTestToolkit.runAndWait(() -> parts(sheet)), platform + " dark while it shows");
            FxTestToolkit.runAndWait(() -> sheet.hide());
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
            var sheet = new BottomSheet("Sheet").addButtons(inContent).setFooter(inFooter);
            var fills = new HashSet<Paint>();
            // set before the sheet shows, and changed while it shows
            for (var accent : new Color[]{Color.CRIMSON, Color.SEAGREEN, null}) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setAccent(sheet, accent, null);
                    if (!sheet.isShowing()) {
                        sheet.show(from);
                    }
                });
                FxTestToolkit.waitForIdle(from.getScene());
                FxTestToolkit.runAndWait(() -> {
                    assertEquals(fill(inContent), fill(inFooter), platform + " " + accent);
                    fills.add(fill(inFooter));
                });
            }
            assertEquals(3, fills.size(), platform + " " + fills);
            FxTestToolkit.runAndWait(() -> sheet.hide());
        }
    }

    // an overlay shown from a button in the footer
    @FxTest
    public void overlayFromTheFooterTakesTheStyleOfTheSheet() throws Exception {
        String stylesheet = OverlaySchemeTest.class.getResource("overlay-stylesheets.css").toExternalForm();
        var from = new Region();
        show(MobileOs.IOS, from);
        var button = new Button("More");
        var sheet = new BottomSheet("Sheet").setFooter(button);
        var over = new BottomSheet("Over");
        FxTestToolkit.runAndWait(() -> {
            sheet.getStyleClass().add("dark-scheme");
            sheet.getStylesheets().add(stylesheet);
            MobileTheme.setAccent(sheet, Color.CRIMSON, null);
            sheet.show(from);
        });
        FxTestToolkit.waitForIdle(from.getScene());
        FxTestToolkit.runAndWait(() -> {
            over.show(button);
            var shown = ModalSheet.of(over);
            assertTrue(shown.getStyleClass().contains("dark-scheme"));
            assertEquals(1, shown.getStylesheets().stream().filter(stylesheet::equals).count());
            assertNotNull(MobileTheme.getAccentStylesheet(shown));
            assertEquals(MobileTheme.getAccentStylesheet(sheet), MobileTheme.getAccentStylesheet(shown));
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
        FxTestToolkit.runAndWait(() -> sheet.show(from));
        FxTestToolkit.waitForIdle(from.getScene());
        return FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
        });
        var shell = FxTestToolkit.runAndWait(() -> {
            var created = new Shell();
            var holder = new StackPane(content);
            created.addTab("First", Icons.CHECK, new Page("First", holder));
            return created;
        });
        var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        FxTestToolkit.waitForIdle(scene);
        return (MobileRoot) scene.getRoot();
    }

    // the fill of the menu surface while the menu of the button is open
    private static Paint menuFill(MobileRoot root, MenuButton button) {
        FxTestToolkit.runAndWait(button::show);
        FxTestToolkit.waitForIdle(root.getScene());
        return FxTestToolkit.runAndWait(() -> {
            var menu = root.getLayer(Layer.MENU).getNodes().stream()
                    .filter(SceneMenu.class::isInstance)
                    .findFirst().orElseThrow();
            var fill = ((Region) menu.lookup(".menu-surface")).getBackground().getFills().get(0).getFill();
            button.hide();
            return fill;
        });
    }

    // the fill of the sheet while it is open from the node
    private static Paint sheetFill(BottomSheet sheet, Node from) {
        FxTestToolkit.runAndWait(() -> sheet.show(from));
        FxTestToolkit.waitForIdle(from.getScene());
        return FxTestToolkit.runAndWait(() -> {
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
