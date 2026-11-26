package us.hebi.mobilefx.sampler.apps.shop;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.sampler.apps.shop.Products.Collection;
import us.hebi.mobilefx.sampler.apps.shop.Products.Product;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Shop demo: a collection's chip filters the grid, a card opens its product's sheet, the quantity goes into the
 * quote, and no text of it names a price
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class ShopAppTest {

    private static List<Product> products;

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        products = Products.all();
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void aCollectionChipFiltersTheGrid() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertEquals(products.size(), page.getGrid().getChildren().size(), "all to start with");
            chip(page, Collection.ARMS).fire();
            assertEquals(List.of("6-DoF T-Series Arm", "T25/T8 7-DoF Arm", "R25/R8 7-DoF Arm"), names(page));
            chip(page, null).fire();
            assertEquals(products.size(), page.getGrid().getChildren().size());
        });
    }

    @Test
    public void aCardShowsItsProductsSheet() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> tap(page, "H-Series Actuator"));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(page.getSheet().isShowing());
            assertEquals("H-Series Actuator", page.getSheet().getTitle());
            assertEquals(List.of("H25-45", "H25-90", "H25-140"), page.getSheet().lookupAll(".toggle-button").stream()
                    .map(chip -> ((ToggleButton) chip).getText()).toList(), "the variants");
        });
    }

    @Test
    public void theQuantityGoesIntoTheQuote() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> tap(page, "T-Series Actuator"));
        FxTester.waitForEvents();
        var request = FxTester.runAndWait(() -> {
            var sheet = page.getSheet();
            sheet.lookupAll(".toggle-button").stream().map(ToggleButton.class::cast)
                    .filter(chip -> chip.getText().equals("T8-9")).findFirst().orElseThrow().fire();
            var button = (Button) sheet.lookup(".buttons > .button");
            assertEquals("Request a quote for 1", button.getText());
            ((Spinner<?>) sheet.lookup(".spinner")).increment(1);
            assertEquals("Request a quote for 2", button.getText());
            return button;
        });
        FxTester.runAndWait(request::fire);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertFalse(page.getSheet().isShowing());
            assertEquals(List.of("2 x T8-9"), page.getQuotes());
            var snackbar = (Snackbar) page.getGrid().getScene().getRoot().lookup(".snackbar");
            assertEquals("Quote requested for 2 x T8-9", snackbar.getMessage());
            snackbar.getOnAction().handle(new ActionEvent());
            assertEquals(List.of(), page.getQuotes(), "undone");
        });
    }

    @Test
    public void everyPictureLoadsAndNoTextNamesAPrice() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> tap(page, "CR1 Inspection Camera"));
        FxTester.waitForEvents();
        var texts = new ArrayList<String>();
        for (Product product : products) {
            assertFalse(product.picture().isError(), product.name());
            assertTrue(product.picture().getWidth() > 0, product.name());
            texts.addAll(Stream.concat(Stream.of(product.name(), product.collection().text(), product.text()), product.variants().stream()).toList());
        }
        FxTester.runAndWait(() -> {
            texts.addAll(labels(page.getGrid().getScene().getRoot()));
            texts.addAll(labels(page.getSheet()));
        });
        for (String text : texts) {
            assertFalse(text.matches(".*[$€£¥¢].*") || text.toLowerCase(Locale.ROOT).contains("price"), text);
        }
    }

    // the grid with the T-Series sheet open, in the four themes, to look at
    @Test
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                    FxTester.useTheme(platform, scheme);
                    var page = show();
                    FxTester.runAndWait(() -> tap(page, "T-Series Actuator"));
                    FxTester.waitForEvents();
                    FxTester.runAndWait(() -> snapshots.write("shop-" + platform.name().toLowerCase(Locale.ROOT) + "-"
                            + scheme.name().toLowerCase(Locale.ROOT), page.getGrid().getScene().getRoot()));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static ShopPage show() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new ShopPage()));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (ShopPage) shell.getCurrentPage());
    }

    private static ToggleButton chip(ShopPage page, Collection collection) {
        var values = page.getCollections().getChips();
        return values.get(collection == null ? 0 : collection.ordinal() + 1);
    }

    private static List<String> names(ShopPage page) {
        return page.getGrid().getChildren().stream().map(card -> ((Labeled) ((Card) card).getChildren().get(1)).getText()).toList();
    }

    private static void tap(ShopPage page, String name) {
        page.getGrid().getChildren().stream().filter(card -> ((Labeled) ((Card) card).getChildren().get(1)).getText().equals(name))
                .findFirst().orElseThrow().fireEvent(new ActionEvent());
    }

    // the texts of the labels and buttons below the node
    private static List<String> labels(Node node) {
        var texts = new ArrayList<String>();
        if (node instanceof Labeled labeled && labeled.getText() != null) {
            texts.add(labeled.getText());
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> texts.addAll(labels(child)));
        }
        return texts;
    }

}
