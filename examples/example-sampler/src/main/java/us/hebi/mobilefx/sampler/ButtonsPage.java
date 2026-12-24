package us.hebi.mobilefx.sampler;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.FloatingToolbar;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.ArrayList;
import java.util.List;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createDisabledButton;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Buttons in each style, toggles, icon buttons, floating action buttons, and floating toolbars
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ButtonsPage {

    // each style by name, and the styles of the icon toggles off and on
    static Region create() {
        var defaultButton = new Button("Default");
        defaultButton.setDefaultButton(true);
        var accent = new Button("Accent");
        accent.getStyleClass().add(Styles.ACCENT);
        var success = new Button("Success");
        success.getStyleClass().add(Styles.SUCCESS);
        var destructive = new Button("Destructive");
        destructive.getStyleClass().add(Styles.DESTRUCTIVE);
        var flat = new Button("Flat");
        flat.getStyleClass().add(Styles.FLAT);
        var tonal = new Button("Tonal");
        tonal.getStyleClass().add(Styles.TONAL);
        var elevated = new Button("Elevated");
        elevated.getStyleClass().add(Styles.ELEVATED);
        var outlined = new Button("Outlined");
        outlined.getStyleClass().add(Styles.OUTLINED);
        var toggle = new ToggleButton("Toggle");
        toggle.setSelected(true);
        var menu = new MenuButton("Menu", null, new MenuItem("One"), new MenuItem("Two"), new MenuItem("Three"));
        var split = new SplitMenuButton(new MenuItem("One"), new MenuItem("Two"));
        split.setText("Split");
        var small = new Button("Small");
        small.getStyleClass().addAll(Styles.ACCENT, Styles.SMALL);
        var regular = new Button("Regular");
        regular.getStyleClass().add(Styles.ACCENT);
        var large = new Button("Large");
        large.getStyleClass().addAll(Styles.ACCENT, Styles.LARGE);
        var page = new ArrayList<Node>(List.of(
                createSectionTitle("Button styles", "Button"), createFlow(new Button("Standard"), defaultButton, accent, success, destructive,
                        flat, tonal, elevated, outlined),
                createSectionTitle("Disabled", "Button"), createFlow(createDisabledButton(null, "Standard"), createDisabledButton(Styles.ACCENT, "Accent"),
                        createDisabledButton(Styles.SUCCESS, "Success"), createDisabledButton(Styles.DESTRUCTIVE, "Destructive"),
                        createDisabledButton(Styles.FLAT, "Flat"), createDisabledButton(Styles.TONAL, "Tonal"),
                        createDisabledButton(Styles.ELEVATED, "Elevated"), createDisabledButton(Styles.OUTLINED, "Outlined")),
                createSectionTitle("Toggles", "ToggleButton"), createFlow(toggle, new ToggleButton("Off")),
                createSectionTitle("Menus", "MenuButton · SplitMenuButton"), createFlow(menu, split),
                createSectionTitle("Busy", "Button"), createFlow(createBusyButton("Submit")),
                createSectionTitle("Sizes", "Button"), createFlow(small, regular, large),
                createSectionTitle("Links", "Hyperlink"), createFlow(new Hyperlink("Link"), markVisited(new Hyperlink("Visited link"))),
                createSectionTitle("Icon buttons", "IconButton"), createFlow(createActionButton(Icons.REFRESH), createActionButton(Icons.SHARE), createActionButton(Icons.BOOKMARK),
                        createActionButton(Icons.DELETE)),
                createSectionTitle("Icon button toggles", "IconButton")));
        // off and on, in the standard, filled, tonal, and outlined looks of Compose
        for (String[] variant : new String[][]{{null, "Standard"}, {Styles.FILLED, "Filled"}, {Styles.TONAL, "Tonal"}, {Styles.OUTLINED, "Outlined"}}) {
            var pair = new HBox(8);
            for (boolean selected : new boolean[]{false, true}) {
                var button = new IconButton(Icons.VISIBILITY, () -> {
                });
                button.setToggleable(true);
                button.setSelected(selected);
                if (variant[0] != null) {
                    button.getStyleClass().add(variant[0]);
                }
                pair.getChildren().add(button);
            }
            page.add(ListItem.control(variant[1], pair));
        }
        page.addAll(List.of(createSectionTitle("Floating action buttons", "FloatingActionButton"),
                createFlow(createFab(FloatingActionButton.Size.SMALL, "Small"), createFab(FloatingActionButton.Size.REGULAR, "Regular"),
                        createFab(FloatingActionButton.Size.MEDIUM, "Medium"), createFab(FloatingActionButton.Size.LARGE, "Large"),
                        new FloatingActionButton(Icons.ADD, "Action", () -> {
                        }))));
        page.addAll(List.of(createSectionTitle("Floating toolbar", "FloatingToolbar"), createFloatingToolbars()));
        return createColumn(page.toArray(Node[]::new));
    }

    // A row with a FAB, a vibrant column of two buttons like Map Modes and Tracking in Apple Maps, and a page with a
    // toolbar that moves off the screen as the list scrolls down. The Collapse button folds the row into the FAB and
    // back.
    private static Node createFloatingToolbars() {
        var row = new FloatingToolbar(createActionButton(Icons.EDIT), createActionButton(Icons.SHARE), createActionButton(Icons.BOOKMARK), createActionButton(Icons.DELETE));
        row.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        var column = new FloatingToolbar(createActionButton(Icons.IMAGE), createActionButton(Icons.SEND));
        column.setOrientation(Orientation.VERTICAL);
        column.getStyleClass().add(Styles.VIBRANT);
        var expand = new Button();
        expand.textProperty().bind(row.expandedProperty().map(expanded -> expanded ? "Collapse" : "Expand"));
        expand.setOnAction(event -> row.setExpanded(!row.isExpanded()));
        var open = new Button("Open a page with a floating toolbar");
        open.setOnAction(event -> Shell.of(open).push(createFloatingToolbarPage()));
        return new VBox(8, createFlow(row), createFlow(column), createFlow(expand, open));
    }

    // a long list with a toolbar that moves off the screen when scrolling down, and comes back when scrolling up
    private static Page createFloatingToolbarPage() {
        var rows = new VBox();
        for (int i = 1; i <= 40; i++) {
            var row = new ListItem();
            row.setTitle("Note " + i);
            row.setSubtitle("Edited today");
            rows.getChildren().add(row);
        }
        var toolbar = new FloatingToolbar(createActionButton(Icons.EDIT), createActionButton(Icons.SHARE), createActionButton(Icons.BOOKMARK), createActionButton(Icons.DELETE));
        toolbar.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        toolbar.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
        var page = new Page("Notes", Page.createScrollPane(rows));
        page.setFloatingToolbar(toolbar);
        return page;
    }

    private static IconButton createActionButton(Icons icon) {
        return new IconButton(icon, () -> {
        });
    }

    // Shows an indicator as the graphic for a few seconds after a tap while the title stays, like
    // showsActivityIndicator of UIButton
    private static Button createBusyButton(String text) {
        var button = new Button(text);
        button.getStyleClass().add(Styles.ACCENT);
        var done = new PauseTransition(Duration.seconds(3));
        done.setOnFinished(event -> button.setGraphic(null));
        button.disableProperty().bind(done.statusProperty().isEqualTo(Animation.Status.RUNNING));
        button.setOnAction(event -> {
            button.setGraphic(new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            done.playFromStart();
        });
        return button;
    }

    // with the name of the size below, like on the Icons page. The names are aligned to the bottom of the row, so they
    // are on one line.
    private static Node createFab(FloatingActionButton.Size size, String name) {
        var fab = new FloatingActionButton(Icons.ADD, () -> {
        });
        fab.setSize(size);
        var label = TextRole.CAPTION_1.createLabel(name);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        var sized = new VBox(4, fab, label);
        sized.setAlignment(Pos.BOTTOM_CENTER);
        return sized;
    }

    private static Hyperlink markVisited(Hyperlink link) {
        link.setVisited(true);
        return link;
    }

    private ButtonsPage() {
    }

}
