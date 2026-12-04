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

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.disabled;
import static us.hebi.mobilefx.sampler.SamplerPages.flow;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Buttons in each style, toggles, icon buttons, the floating action buttons and floating toolbars
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ButtonsPage {

    // each style by name, and the icon toggles' styles off and on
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
                section("Button styles", "Button"), flow(new Button("Standard"), defaultButton, accent, success, destructive,
                        flat, tonal, elevated, outlined),
                section("Disabled", "Button"), flow(disabled(null, "Standard"), disabled(Styles.ACCENT, "Accent"),
                        disabled(Styles.SUCCESS, "Success"), disabled(Styles.DESTRUCTIVE, "Destructive"),
                        disabled(Styles.FLAT, "Flat"), disabled(Styles.TONAL, "Tonal"),
                        disabled(Styles.ELEVATED, "Elevated"), disabled(Styles.OUTLINED, "Outlined")),
                section("Toggles", "ToggleButton"), flow(toggle, new ToggleButton("Off")),
                section("Menus", "MenuButton · SplitMenuButton"), flow(menu, split),
                section("Busy", "Button"), flow(busy("Submit")),
                section("Sizes", "Button"), flow(small, regular, large),
                section("Links", "Hyperlink"), flow(new Hyperlink("Link"), visited(new Hyperlink("Visited link"))),
                section("Icon buttons", "IconButton"), flow(action(Icons.REFRESH), action(Icons.SHARE), action(Icons.BOOKMARK),
                        action(Icons.DELETE)),
                section("Icon button toggles", "IconButton")));
        // off and on, in Compose's standard, filled, tonal and outlined looks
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
        page.addAll(List.of(section("Floating action buttons", "FloatingActionButton"),
                flow(fab(FloatingActionButton.Size.SMALL, "Small"), fab(FloatingActionButton.Size.REGULAR, "Regular"),
                        fab(FloatingActionButton.Size.MEDIUM, "Medium"), fab(FloatingActionButton.Size.LARGE, "Large"),
                        new FloatingActionButton(Icons.ADD, "Action", () -> {
                        }))));
        page.addAll(List.of(section("Floating toolbar", "FloatingToolbar"), floatingToolbars()));
        return column(page.toArray(Node[]::new));
    }

    // A row with a FAB, which the Collapse button folds into the FAB and back. A vibrant column of two, as Apple Maps'
    // Map Modes and Tracking. A page whose toolbar goes off the screen as its list scrolls down.
    private static Node floatingToolbars() {
        var row = new FloatingToolbar(action(Icons.EDIT), action(Icons.SHARE), action(Icons.BOOKMARK), action(Icons.DELETE));
        row.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        var column = new FloatingToolbar(action(Icons.IMAGE), action(Icons.SEND));
        column.setOrientation(Orientation.VERTICAL);
        column.getStyleClass().add(Styles.VIBRANT);
        var expand = new Button();
        expand.textProperty().bind(row.expandedProperty().map(expanded -> expanded ? "Collapse" : "Expand"));
        expand.setOnAction(event -> row.setExpanded(!row.isExpanded()));
        var open = new Button("Open a page with a floating toolbar");
        open.setOnAction(event -> Shell.of(open).push(floatingToolbarPage()));
        return new VBox(8, flow(row), flow(column), flow(expand, open));
    }

    // a long list under a toolbar that goes down off the screen as the list scrolls down and comes back on a scroll up
    private static Page floatingToolbarPage() {
        var rows = new VBox();
        for (int i = 1; i <= 40; i++) {
            var row = new ListItem();
            row.setTitle("Note " + i);
            row.setSubtitle("Edited today");
            rows.getChildren().add(row);
        }
        var toolbar = new FloatingToolbar(action(Icons.EDIT), action(Icons.SHARE), action(Icons.BOOKMARK), action(Icons.DELETE));
        toolbar.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        toolbar.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
        var page = new Page("Notes", Page.scrollPane(rows));
        page.setFloatingToolbar(toolbar);
        return page;
    }

    private static IconButton action(Icons icon) {
        return new IconButton(icon, () -> {
        });
    }

    // UIButton's showsActivityIndicator: an indicator as the graphic for a few seconds after a tap, the title stays
    private static Button busy(String text) {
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

    // the size's name under it, as on the Icons page, aligned to the row's bottom so the names share a line
    private static Node fab(FloatingActionButton.Size size, String name) {
        var fab = new FloatingActionButton(Icons.ADD, () -> {
        });
        fab.setSize(size);
        var label = TextRole.CAPTION_1.label(name);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        var sized = new VBox(4, fab, label);
        sized.setAlignment(Pos.BOTTOM_CENTER);
        return sized;
    }

    private static Hyperlink visited(Hyperlink link) {
        link.setVisited(true);
        return link;
    }

    private ButtonsPage() {
    }

}
