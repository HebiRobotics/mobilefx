package us.hebi.mobilefx.sampler.apps.shop;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.ChipGroup;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.apps.shop.Products.Collection;
import us.hebi.mobilefx.sampler.apps.shop.Products.Product;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The Shop demo: HEBI's parts by collection as cards in two columns, and a product's sheet that requests a quote for
 * a quantity of it, without prices
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "shop.css")
public final class ShopPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().add(STYLESHEET);
        shell.addTab("Cards & Sheets", BAG, new ShopPage());
        return shell;
    }

    ShopPage() {
        super("Cards & Sheets");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        for (int i = 0; i < 2; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(50);
            grid.getColumnConstraints().add(column);
        }
        grid.getStyleClass().add("shop-grid");
        for (Product product : Products.all()) {
            cards.put(product, card(product));
        }
        collections.valueProperty().addListener(obs -> fill());
        fill();
        var chips = new HBox(8, collections.getChips().toArray(Node[]::new));
        chips.getStyleClass().add("shop-chips");
        chips.setMinWidth(Region.USE_PREF_SIZE);
        var strip = new ScrollPane(chips);
        strip.getStyleClass().add("shop-strip");
        strip.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        strip.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        strip.setFitToHeight(true);
        Scrolling.installHorizontal(strip);
        var content = new VBox(strip, grid);
        content.getStyleClass().add("shop-content");
        setContent(Page.scrollPane(content));
    }

    ChipGroup<Collection> getCollections() {
        return collections;
    }

    GridPane getGrid() {
        return grid;
    }

    BottomSheet getSheet() {
        return sheet;
    }

    List<String> getQuotes() {
        return quotes;
    }

    // the cards of the chosen collection, two to a row
    private void fill() {
        grid.getChildren().clear();
        int i = 0;
        for (var entry : cards.entrySet()) {
            if (collections.getValue() == null || entry.getKey().collection() == collections.getValue()) {
                grid.add(entry.getValue(), i % 2, i / 2);
                i++;
            }
        }
    }

    private Card card(Product product) {
        var name = TextRole.HEADLINE.label(product.name());
        name.setWrapText(true);
        var collection = TextRole.FOOTNOTE.label(product.collection().text());
        collection.getStyleClass().add(Styles.TEXT_MUTED);
        var card = new Card(picture(product), name, collection);
        card.setOnAction(event -> open(product, card));
        return card;
    }

    private void open(Product product, Node from) {
        var save = new IconButton(BOOKMARK, button -> {
            if (button.isSelected()) {
                saved.add(product);
            } else {
                saved.remove(product);
            }
        });
        save.setToggleable(true);
        save.setSelected(saved.contains(product));
        var collection = TextRole.CAPTION_1.label(product.collection().text());
        collection.getStyleClass().add(Styles.TEXT_MUTED);
        collection.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(collection, Priority.ALWAYS);
        var text = TextRole.BODY.label(product.text());
        text.setWrapText(true);
        var heading = new HBox(collection, save);
        heading.setAlignment(Pos.CENTER_LEFT);
        var details = new VBox(picture(product), heading, text);
        details.getStyleClass().add("shop-details");

        var variants = new ChipGroup<>(product.variants(), variant -> variant);
        if (!product.variants().isEmpty()) {
            variants.setValue(product.variants().getFirst());
            details.getChildren().add(new FlowPane(8, 8, variants.getChips().toArray(Node[]::new)));
        }
        var quantity = new Spinner<Integer>(1, 99, 1);
        var label = TextRole.BODY.label("Quantity");
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        var row = new HBox(label, quantity);
        row.setAlignment(Pos.CENTER_LEFT);
        details.getChildren().add(row);

        var request = new Button();
        request.getStyleClass().add(Styles.ACCENT);
        request.textProperty().bind(quantity.valueProperty().map(count -> "Request a quote for " + count));
        sheet = new BottomSheet(product.name())
                .detents(BottomSheet.Detent.LARGE)
                .content(details)
                .buttons(request);
        // over the shell on the root's layer, where the shell's stylesheet does not reach
        sheet.getStylesheets().add(STYLESHEET);
        request.setOnAction(event -> {
            String quote = quantity.getValue() + " x " + (variants.getValue() != null ? variants.getValue() : product.name());
            quotes.add(quote);
            sheet.hide();
            new Snackbar("Quote requested for " + quote).action("Undo", () -> quotes.remove(quote)).show(getShell());
        });
        sheet.show(from);
    }

    private static ImageRegion picture(Product product) {
        var picture = new ImageRegion(product.picture());
        picture.setContentScale(ImageRegion.ContentScale.FIT);
        picture.getStyleClass().add("shop-picture");
        picture.setAccessibleText(product.name());
        return picture;
    }

    private static final String STYLESHEET = ShopPage.class.getResource("shop.css").toExternalForm();
    private static final Icon BAG = Icon.ofPath("bag", "Shop", "M5 8h14l-1 12H6zM9 8V6a3 3 0 0 1 6 0v2");
    private static final Icon BOOKMARK = Icon.ofPath("bookmark", "Save", "M6 4h12v16l-6-4-6 4z");

    // null for all, as the shop's own "All products"
    private final ChipGroup<Collection> collections = new ChipGroup<>(
            Stream.concat(Stream.of((Collection) null), Arrays.stream(Collection.values())).toList(),
            value -> value == null ? "All" : value.text());
    private final GridPane grid = new GridPane();
    private final Map<Product, Card> cards = new LinkedHashMap<>();
    private final Set<Product> saved = new HashSet<>();
    private final List<String> quotes = new ArrayList<>();
    private BottomSheet sheet;

}
