package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;

/**
 * Top app bars with a title and actions, a subtitle and a status, the select mode of a list, a transparent bar on a
 * pushed page, and overlays from a dark area. A row below each of the first three bars shows what the buttons
 * did.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
final class TopAppBarsPage {

    static Region create() {
        var page = new VBox(createTitleAndActions(), createSubtitleAndStatus(), createSelection(), createTransparentBar(), createUnderSystemBars(), createScopedScheme());
        return page;
    }

    // a back button, an action, and the overflow menu
    private static Region createTitleAndActions() {
        var last = createLastActionRow();
        var bar = new TopAppBar("Title");
        bar.setNavigationIcon(createBackButton(last));
        bar.getActions().setAll(new IconButton(Icons.ADD, () -> showLastAction(last, "Action")));
        for (String text : new String[]{"Rename", "Duplicate", "Delete"}) {
            var item = new MenuItem(text);
            item.setOnAction(event -> showLastAction(last, text));
            bar.getOverflowItems().add(item);
        }
        return createSection("Title and actions", new VBox(bar, last));
    }

    // a line below the title, and a status before the title
    private static Region createSubtitleAndStatus() {
        var last = createLastActionRow();
        var bar = new TopAppBar("Title");
        bar.setSubtitle("Subtitle");
        // systemGreen of iOS
        bar.setTitleGraphic(new Circle(4, Color.web("#34C759")));
        bar.setNavigationIcon(createBackButton(last));
        return createSection("Subtitle and status", new VBox(bar, last));
    }

    // The bar of a list in the editing state, like the select mode of the Files app. The title counts the selected
    // rows. Each row starts with a check box, which is the circle of UITableView on iOS. Checked rows get the selected
    // fill of Compose on Android, and no fill on iOS.
    private static Region createSelection() {
        var last = createLastActionRow();
        var bar = new TopAppBar();
        var cancel = new Button("Cancel");
        cancel.getStyleClass().add(Styles.FLAT);
        var delete = new Button("Delete");
        delete.getStyleClass().add(Styles.FLAT);
        bar.setNavigationIcon(cancel);
        bar.getActions().setAll(delete);
        var rows = new VBox();
        Runnable count = () -> {
            long selected = rows.getChildren().stream().filter(row -> getCheckBox(row).isSelected()).count();
            bar.setTitle(selected + " selected");
            delete.setDisable(selected == 0);
        };
        for (String name : new String[]{"Item 1", "Item 2", "Item 3"}) {
            var mark = new CheckBox();
            mark.setMouseTransparent(true);
            mark.setFocusTraversable(false);
            var row = new ListItem();
            row.setTitle(name);
            row.setSubtitle("Subtitle");
            row.setLeading(mark);
            row.checkedProperty().bind(mark.selectedProperty());
            row.setOnAction(event -> {
                mark.setSelected(!mark.isSelected());
                count.run();
            });
            rows.getChildren().add(row);
        }
        for (Node row : rows.getChildren().subList(0, 2)) {
            getCheckBox(row).setSelected(true);
        }
        count.run();
        cancel.setOnAction(event -> {
            for (Node row : rows.getChildren()) {
                getCheckBox(row).setSelected(false);
            }
            count.run();
            showLastAction(last, "Cancel");
        });
        delete.setOnAction(event -> showLastAction(last, "Delete " + bar.getTitle().replace(" selected", "")));
        return createSection("Selection", new VBox(bar, rows, last));
    }

    private static CheckBox getCheckBox(Node row) {
        return (CheckBox) ((ListItem) row).getLeading();
    }

    private static IconButton createBackButton(ListItem last) {
        var back = new Shell().createBackButton();
        back.setAccessibleText("Back");
        back.setOnAction(event -> showLastAction(last, "Back"));
        return back;
    }

    // a row that shows the last action of the bar above it
    private static ListItem createLastActionRow() {
        var row = new ListItem();
        row.setTitle("Last action");
        row.setValue("None");
        return row;
    }

    private static void showLastAction(ListItem lastAction, String text) {
        lastAction.setValue(text);
    }

    // A pushed page where the background of the content also covers the area behind the bar. The first row starts below
    // the inset of the bar.
    private static Region createTransparentBar() {
        var open = new Button("Transparent bar");
        open.setOnAction(event -> {
            var first = TextRole.LARGE_TITLE.createLabel("Transparent bar");
            var rows = new VBox(12, first, new Label("Its rows start below the bar"),
                    new Label("The gradient runs up under the bar and the status bar."));
            for (Node node : rows.getChildren()) {
                ((Label) node).setTextFill(Color.WHITE);
            }
            rows.setBackground(Background.fill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.hsb(200, 0.7, 0.75)), new Stop(1, Color.hsb(280, 0.6, 0.45)))));
            rows.setMaxHeight(Double.MAX_VALUE);
            var page = new Page("", rows);
            page.setTopAppBarTransparent(true);
            rows.paddingProperty().bind(Bindings.createObjectBinding(
                    () -> new Insets(page.getTopContentInset() + 16, 16, 16, 16), page.topContentInsetProperty()));
            Shell.of(open).push(page);
        });
        return createSection("Transparent top app bar", SampleLayouts.createColumn(open));
    }

    // A pushed page with photos that reach to the edges of the window, also behind the transparent bar. The last photo
    // can be scrolled above the home indicator or the navigation bar.
    private static Region createUnderSystemBars() {
        var open = new Button("Under the system bars");
        open.setOnAction(event -> {
            var photos = new VBox(4);
            for (var photo : SamplePhotos.getPhotos()) {
                var region = new ImageRegion(photo);
                region.setPrefHeight(280);
                photos.getChildren().add(region);
            }
            var page = new Page("Photos", Page.createScrollPane(photos));
            page.setTopAppBarTransparent(true);
            page.setTabBarVisible(false);
            page.setExtendsUnderSystemBars(true);
            Shell.of(open).push(page);
        });
        return createSection("Under the system bars", SampleLayouts.createColumn(open));
    }

    // controls in a dark-scheme container. The overlays use the scheme of the button that opens them.
    private static Region createScopedScheme() {
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Rename"), new MenuItem("Delete"));
        var details = new Button("Sheet");
        details.setOnAction(event -> new BottomSheet("Sheet").addMessage("In the scheme of its button.").show(details));
        var snapshot = new Button("Snackbar");
        snapshot.setOnAction(event -> Snackbar.show(snapshot, "In the scheme of its button"));
        var label = new Label("In a dark container");
        label.getStyleClass().add(Styles.TEXT_MUTED);
        var dark = new Card(Card.Kind.FILLED, label, SampleLayouts.createFlow(menu, details, snapshot));
        dark.getStyleClass().add(Styles.DARK_SCHEME);
        return createSection("Dark area on a light page", SampleLayouts.createColumn(dark));
    }

    private static Region createSection(String header, Node body) {
        return new VBox(SampleLayouts.createGroupHeader(header, "TopAppBar"), body);
    }

    private TopAppBarsPage() {
    }

}
