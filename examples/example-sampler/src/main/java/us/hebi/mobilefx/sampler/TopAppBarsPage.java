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
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;

/**
 * Top app bars as a robot app has them, each over a row that names what its buttons did: title and actions, a subtitle
 * and status, the select mode of a list, a pushed page under a transparent bar, and overlays from a dark area
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
final class TopAppBarsPage {

    static Region create() {
        var page = new VBox(titleAndActions(), subtitleAndStatus(), selection(), transparentBar(), scopedScheme());
        page.getStyleClass().add("page");
        return page;
    }

    // back to the list it came from, an action and the overflow menu, as a robot's page
    private static Region titleAndActions() {
        var last = lastAction();
        var bar = new TopAppBar("Arm");
        bar.setNavigation(back(last));
        bar.getActions().setAll(new IconButton(Icons.ADD, () -> did(last, "Add module")));
        for (String text : new String[]{"Rename", "Calibrate", "Restart"}) {
            var item = new MenuItem(text);
            item.setOnAction(event -> did(last, text));
            bar.getOverflowItems().add(item);
        }
        return section("Title and actions", new VBox(bar, last));
    }

    // a line below the title and a status before it, as a device's page
    private static Region subtitleAndStatus() {
        var last = lastAction();
        var bar = new TopAppBar("Arm");
        bar.setSubtitle("3 modules, connected");
        // iOS's systemGreen
        bar.setTitleGraphic(new Circle(4, Color.web("#34C759")));
        bar.setNavigation(back(last));
        return section("Subtitle and status", new VBox(bar, last));
    }

    // the bar of a list in its editing state, as the Files app's select mode, over the rows it counts: a check box
    // leads each row, UITableView's circle on iOS, and a checked row takes Compose's selected fill, none on iOS
    private static Region selection() {
        var last = lastAction();
        var bar = new TopAppBar();
        var cancel = new Button("Cancel");
        cancel.getStyleClass().add("flat");
        var delete = new Button("Delete");
        delete.getStyleClass().add("flat");
        bar.setNavigation(cancel);
        bar.getActions().setAll(delete);
        var rows = new VBox();
        Runnable count = () -> {
            long selected = rows.getChildren().stream().filter(row -> mark(row).isSelected()).count();
            bar.setTitle(selected + " Selected");
            delete.setDisable(selected == 0);
        };
        for (String name : new String[]{"Base", "Shoulder", "Elbow"}) {
            var mark = new CheckBox();
            mark.setMouseTransparent(true);
            mark.setFocusTraversable(false);
            var row = new ListItem();
            row.setTitle(name);
            row.setSubtitle("Connected");
            row.setLeading(mark);
            row.selectedProperty().bind(mark.selectedProperty()
                    .and(MobileTheme.platformProperty().isEqualTo(MobileOs.ANDROID)));
            row.setOnAction(event -> {
                mark.setSelected(!mark.isSelected());
                count.run();
            });
            rows.getChildren().add(row);
        }
        for (Node row : rows.getChildren().subList(0, 2)) {
            mark(row).setSelected(true);
        }
        count.run();
        cancel.setOnAction(event -> {
            for (Node row : rows.getChildren()) {
                mark(row).setSelected(false);
            }
            count.run();
            did(last, "Cancel");
        });
        delete.setOnAction(event -> did(last, "Delete " + bar.getTitle().replace(" Selected", "")));
        return section("Selection", new VBox(bar, rows, last));
    }

    private static CheckBox mark(Node row) {
        return (CheckBox) ((ListItem) row).getLeading();
    }

    private static IconButton back(ListItem last) {
        var back = new Shell().backButton();
        back.setAccessibleText("Robots");
        back.setOnAction(event -> did(last, "Back to Robots"));
        return back;
    }

    // a row that names what the bar above it did
    private static ListItem lastAction() {
        var value = new Label("None");
        value.getStyleClass().add(TextRole.SECONDARY.getStyleClass());
        var row = new ListItem(false);
        row.setTitle("Last action");
        row.setTrailing(value);
        return row;
    }

    private static void did(ListItem lastAction, String text) {
        ((Label) lastAction.getTrailing()).setText(text);
    }

    // a pushed page whose content runs up under the bar, its first row below the bar's inset
    private static Region transparentBar() {
        var open = new Button("Open the arm");
        open.setOnAction(event -> {
            var first = new Label("Arm");
            first.getStyleClass().add(TextRole.LARGE_TITLE.getStyleClass());
            var rows = new VBox(12, first, new Label("6 modules, firmware 2.4.1"), new Label("Last calibrated today at 9:41"));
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
        return section("Transparent top app bar", SamplerPages.column(open));
    }

    // a camera's controls in a dark-scheme container, as a video app's, whose overlays take the scheme of where they
    // come from
    private static Region scopedScheme() {
        var menu = new MenuButton("Camera", null, new MenuItem("Front"), new MenuItem("Wrist"), new MenuItem("Gripper"));
        var details = new Button("Details");
        details.setOnAction(event -> new BottomSheet("Wrist camera").message("1280 x 720 at 30 frames per second.").show(details));
        var snapshot = new Button("Snapshot");
        snapshot.setOnAction(event -> new Snackbar("Snapshot saved").show(snapshot));
        var label = new Label("Wrist camera, live");
        label.getStyleClass().add("text-muted");
        var dark = SamplerPages.column(label, SamplerPages.flow(menu, details, snapshot));
        dark.getStyleClass().add("dark-scheme");
        return section("Dark area on a light page", dark);
    }

    private static Region section(String header, Node body) {
        return new VBox(new ListSection(header), body);
    }

    private TopAppBarsPage() {
    }

}
