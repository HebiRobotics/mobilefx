package us.hebi.mobilefx.sampler;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.geometry.Orientation;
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
                section("Button"), ListItem.control("Standard", new Button("Standard")), ListItem.control("Default", defaultButton),
                ListItem.control("Accent", accent), ListItem.control("Success", success), ListItem.control("Destructive", destructive),
                ListItem.control("Flat", flat),
                ListItem.control("Tonal", tonal), ListItem.control("Elevated", elevated), ListItem.control("Outlined", outlined),
                ListItem.control("Busy", busy("Submit")),
                section("Disabled"), flow(disabled(null, "Standard"), disabled(Styles.ACCENT, "Accent"),
                        disabled(Styles.SUCCESS, "Success"), disabled(Styles.DESTRUCTIVE, "Destructive"),
                        disabled(Styles.FLAT, "Flat"), disabled(Styles.TONAL, "Tonal"),
                        disabled(Styles.ELEVATED, "Elevated"), disabled(Styles.OUTLINED, "Outlined")),
                section("ToggleButton, MenuButton, SplitMenuButton"), flow(toggle, new ToggleButton("Off"), menu, split),
                section("Sizes: small, regular, large"), flow(small, regular, large),
                section("Hyperlink"), flow(new Hyperlink("Link"), visited(new Hyperlink("Visited link"))),
                section("IconButton"), flow(new IconButton(Icons.REFRESH, () -> {
                })),
                section("IconButton toggles")));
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
        page.addAll(List.of(section("FloatingActionButton"),
                flow(fab(FloatingActionButton.Size.SMALL), fab(FloatingActionButton.Size.REGULAR), fab(FloatingActionButton.Size.MEDIUM),
                        fab(FloatingActionButton.Size.LARGE), new FloatingActionButton(Icons.ADD, "Action", () -> {
                        }))));
        page.addAll(List.of(section("FloatingToolbar"), floatingToolbars()));
        return column(page.toArray(Node[]::new));
    }

    // a row with a FAB, which the button collapses into the FAB and back, a vibrant column of two as Apple Maps' Map
    // Modes and Tracking, and a page whose toolbar leaves as its list scrolls down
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
        return flow(row, column, expand, open);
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

    private static FloatingActionButton fab(FloatingActionButton.Size size) {
        var fab = new FloatingActionButton(Icons.ADD, () -> {
        });
        fab.setSize(size);
        return fab;
    }

    private static Hyperlink visited(Hyperlink link) {
        link.setVisited(true);
        return link;
    }

    private ButtonsPage() {
    }

}
