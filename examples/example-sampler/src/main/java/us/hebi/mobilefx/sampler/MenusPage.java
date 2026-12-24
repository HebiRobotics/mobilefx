package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Menus;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.stream.IntStream;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.Samples.OPEN;

/**
 * Menus and context menus, and the checks for menus that open upward or scroll
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class MenusPage {

    // the height of a page that ends near the bottom of both phones without scrolling, below the top app bar
    private static final double LOW_PAGE_HEIGHT = 640;

    // a row with a menu at the end that has a submenu, with the destructive item last
    static Region createMenus() {
        var disabled = new MenuItem("Disabled");
        disabled.setDisable(true);
        var sort = new Menu("Sort by", null, new MenuItem("Name"), new MenuItem("Date"), new MenuItem("Size"));
        var delete = new MenuItem("Delete");
        delete.getStyleClass().add(Styles.DESTRUCTIVE);
        var menu = new MenuButton(null, null, new MenuItem("Copy"), new MenuItem("Duplicate"), sort,
                disabled, new SeparatorMenuItem(), delete);
        menu.getStyleClass().add(Styles.BUTTON_ICON);
        Icons.bindOverflowButton(menu);
        var row = new ListItem("Row with a menu", "Trailing menu button");
        row.setTrailing(menu);
        var content = new VBox(row);
        return content;
    }

    // The snapshots open the popup of the node with the OPEN id. In the sampler it opens with a tap.
    static Region openMenuButton() {
        var disabled = new MenuItem("Disabled");
        disabled.setDisable(true);
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Duplicate"),
                new SeparatorMenuItem(), new MenuItem("Rename"), disabled);
        menu.setId(OPEN);
        return createColumn(createSectionTitle("Menu with a separator", "MenuButton"), menu);
    }

    // Three menus in the lower half of a phone screen, where they open upward because there is no room below. On an
    // iPhone 14 Pro the page starts 223 pt below the top, and the middle of the row is at 664 pt. On a Galaxy S20 the
    // page starts at about 258 dp, and the row wraps.
    static Region createMenusAtTheBottom() {
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Duplicate"),
                new SeparatorMenuItem(), new MenuItem("Rename"));
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three", "Four"));
        choice.getSelectionModel().select(1);
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry", "Date"));
        combo.getSelectionModel().select(2);
        var space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        var column = createColumn(createSectionTitle("Menus that open upward"), space, createFlow(menu, choice, combo));
        column.setPrefHeight(LOW_PAGE_HEIGHT);
        return column;
    }

    // menus that are taller than the available space, so they scroll
    static Region createLongMenus() {
        var menu = new MenuButton("Menu");
        menu.getItems().setAll(IntStream.rangeClosed(1, 40).mapToObj(i -> new MenuItem("Item " + i)).toList());
        var choice = new ChoiceBox<>(FXCollections.observableArrayList(IntStream.rangeClosed(1, 40).mapToObj(i -> "Item " + i).toList()));
        choice.getSelectionModel().select(0);
        return createColumn(createSectionTitle("Menus with 40 items", "MenuButton · ChoiceBox"), createFlow(menu, choice));
    }

    // A ContextMenu of the app that shows in the scene. A long press or a right click opens it on the first two
    // buttons. iOS lifts the first button, and shows a custom preview for the second one. The action of the third
    // button shows the menu at the bottom left corner of the button.
    static Region createContextMenu() {
        var delete = new MenuItem("Delete");
        delete.getStyleClass().add(Styles.DESTRUCTIVE);
        var menu = new ContextMenu(new MenuItem("Rename"), new MenuItem("Duplicate"), new SeparatorMenuItem(), delete);
        var held = new Button("Press and hold");
        held.setContextMenu(menu);
        var previewed = new Button("Press and hold for a preview");
        previewed.setContextMenu(menu);
        var name = TextRole.TITLE_3.createLabel("Preview");
        var preview = new VBox(4, name, new Label("The preview that the app gives its menu"), new Label("A title and two lines"));
        preview.setPadding(new Insets(24));
        Menus.setPreview(previewed, preview);
        var shows = new Button("Show the menu");
        shows.setOnAction(event -> {
            var corner = shows.localToScene(0, shows.getHeight());
            Menus.show(menu, shows, corner.getX(), corner.getY());
        });
        return createColumn(createSectionTitle("On a control", "ContextMenu"), held, previewed, createSectionTitle("Shown by the app", "ContextMenu"), shows);
    }

    private MenusPage() {
    }

}
