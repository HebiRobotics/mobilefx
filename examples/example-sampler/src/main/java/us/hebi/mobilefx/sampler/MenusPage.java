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
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Menus;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.stream.IntStream;

import static us.hebi.mobilefx.sampler.SamplerPages.OPEN;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.flow;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Menus and context menus, and the checks of menus that open upward or scroll
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class MenusPage {

    // of a page that ends near the bottom of either phone below the phone sampler's bar, without scrolling
    private static final double LOW_PAGE_HEIGHT = 640;

    static Region create() {
        return joined(new ListSection("Menus"), menus(), new ListSection("Context menu"), contextMenu());
    }

    // a row with its menu at the end, a submenu and the destructive item last
    private static Region menus() {
        var disabled = new MenuItem("Disabled");
        disabled.setDisable(true);
        var sort = new Menu("Sort by", null, new MenuItem("Name"), new MenuItem("Date"), new MenuItem("Size"));
        var delete = new MenuItem("Delete");
        delete.getStyleClass().add(Styles.DESTRUCTIVE);
        var menu = new MenuButton(null, null, new MenuItem("Copy"), new MenuItem("Duplicate"), sort,
                disabled, new SeparatorMenuItem(), delete);
        menu.getStyleClass().add(Styles.BUTTON_ICON);
        Icons.bindOverflow(menu);
        var row = new ListItem("Row with a menu", "Trailing menu button");
        row.setTrailing(menu);
        var content = new VBox(row);
        return content;
    }

    // The snapshots show the popup of the node with the id open, which the sampler leaves to a tap
    static Region openMenuButton() {
        var disabled = new MenuItem("Disabled");
        disabled.setDisable(true);
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Duplicate"),
                new SeparatorMenuItem(), new MenuItem("Rename"), disabled);
        menu.setId(OPEN);
        return column(section("MenuButton with a separator"), menu);
    }

    // The three in the lower half of a phone's screen, where their menus have no room below and open upward.
    // The phone sampler shows the page from 223 pt below the top of an iPhone 14 Pro, the row's middle at 664 pt,
    // and from about 258 dp on a Galaxy S20, where the row wraps.
    static Region menusAtTheBottom() {
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Duplicate"),
                new SeparatorMenuItem(), new MenuItem("Rename"));
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three", "Four"));
        choice.getSelectionModel().select(1);
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry", "Date"));
        combo.getSelectionModel().select(2);
        var space = new Region();
        VBox.setVgrow(space, Priority.ALWAYS);
        var column = column(section("Menus that open upward"), space, flow(menu, choice, combo));
        column.setPrefHeight(LOW_PAGE_HEIGHT);
        return column;
    }

    // Menus taller than their room, which scroll
    static Region longMenus() {
        var menu = new MenuButton("Menu");
        menu.getItems().setAll(IntStream.rangeClosed(1, 40).mapToObj(i -> new MenuItem("Item " + i)).toList());
        var choice = new ChoiceBox<>(FXCollections.observableArrayList(IntStream.rangeClosed(1, 40).mapToObj(i -> "Item " + i).toList()));
        choice.getSelectionModel().select(0);
        return column(section("MenuButton and ChoiceBox with 40 items"), flow(menu, choice));
    }

    // An app's ContextMenu, which shows in the scene: asked for by a long press or a right click on the first
    // button, which iOS lifts, on the second one with a preview of the app's, shown by the third one's action at its
    // left bottom corner
    private static Region contextMenu() {
        var delete = new MenuItem("Delete");
        delete.getStyleClass().add(Styles.DESTRUCTIVE);
        var menu = new ContextMenu(new MenuItem("Rename"), new MenuItem("Duplicate"), new SeparatorMenuItem(), delete);
        var held = new Button("Press and hold");
        held.setContextMenu(menu);
        var previewed = new Button("Press and hold for a preview");
        previewed.setContextMenu(menu);
        var name = TextRole.TITLE_3.label("Preview");
        var preview = new VBox(4, name, new Label("The preview that the app gives its menu"), new Label("A title and two lines"));
        preview.setPadding(new Insets(24));
        Menus.setPreview(previewed, preview);
        var shows = new Button("Show the menu");
        shows.setOnAction(event -> {
            var corner = shows.localToScene(0, shows.getHeight());
            Menus.show(menu, shows, corner.getX(), corner.getY());
        });
        return column(section("ContextMenu of a control"), held, previewed, section("ContextMenu, shown by the app"), shows);
    }

    private MenusPage() {
    }

}
