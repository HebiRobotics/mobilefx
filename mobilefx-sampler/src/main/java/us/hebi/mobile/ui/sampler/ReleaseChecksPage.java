package us.hebi.mobile.ui.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import us.hebi.mobile.ui.controls.Avatar;
import us.hebi.mobile.ui.controls.BottomSheet;
import us.hebi.mobile.ui.controls.EmptyState;
import us.hebi.mobile.ui.controls.FormField;
import us.hebi.mobile.ui.controls.Gestures;
import us.hebi.mobile.ui.controls.Icons;
import us.hebi.mobile.ui.controls.ListItem;
import us.hebi.mobile.ui.controls.ListSection;
import us.hebi.mobile.ui.controls.Page;
import us.hebi.mobile.ui.controls.PhotoViewer;
import us.hebi.mobile.ui.controls.SegmentedControl;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.controls.Snackbar;
import us.hebi.mobile.ui.controls.Switch;
import us.hebi.mobile.ui.controls.TextRole;
import us.hebi.mobile.ui.controls.TopAppBar;

/**
 * The 0.1 additions as an app uses them, a section each, which can move to a page of its own once it has proven
 * itself: the placeholder of a FormField, the action of an EmptyState, the content and wide trailing nodes of a
 * ListItem, a BottomSheet's content, the title graphic, the subtitle and the transparent top app bar of a pushed page,
 * overlays from a dark-scheme container, and a PhotoViewer from a thumbnail
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
final class ReleaseChecksPage {

    static Region create() {
        var page = new VBox(formFields(), emptyState(), listItems(), sheetContent(), titleGraphics(), transparentBar(),
                scopedScheme(), photo());
        page.getStyleClass().add("page");
        return page;
    }

    private static Region formFields() {
        var address = new FormField("Address", "");
        address.setPlaceholder("10.0.0.1");
        return section("FormField, with a placeholder and without", SamplerPages.column(address, new FormField("Name", "")));
    }

    private static Region emptyState() {
        var retry = new Button("Try again");
        retry.getStyleClass().add("flat");
        retry.setOnAction(event -> System.out.println("sampler: try again"));
        var empty = new EmptyState(Icons.REFRESH, "No modules", "None answered on this network.");
        empty.setAction(retry);
        return section("EmptyState with an action", empty);
    }

    private static Region listItems() {
        var update = new ListItem(false);
        update.setTitle("Update");
        update.setSubtitle("A progress bar as the content");
        update.setContent(new ProgressBar(0.4));
        var modules = new Label("7 of 10 modules");
        modules.getStyleClass().addAll(TextRole.CAPTION.getStyleClass(), "text-muted");
        var two = new ListItem(false);
        two.setTitle("Firmware");
        two.setContent(new VBox(4, new ProgressBar(0.7), modules));
        var range = new ListItem(false);
        range.setTitle("A long title beside a segmented control at the end");
        range.setTrailing(new SegmentedControl("Day", "Week", "Month"));
        var network = new Label("HEBI-Lab-5GHz-Guest-Network-Second-Floor");
        network.getStyleClass().add("text-muted");
        var wifi = new ListItem(false);
        wifi.setTitle("Network");
        wifi.setTrailing(network);
        var volume = new ListItem();
        volume.setTitle("Volume");
        volume.setSubtitle("A tappable row with a slider as the content");
        volume.setContent(new Slider(0, 100, 40));
        volume.setOnAction(event -> System.out.println("sampler: tapped Volume"));
        var speed = new ListItem();
        speed.setTitle("Speed");
        speed.setTrailing(new Slider(0, 100, 60));
        speed.setOnAction(event -> System.out.println("sampler: tapped Speed"));
        return section("ListItem content and trailing", new VBox(update, two, range, wifi, volume, speed));
    }

    private static Region sheetContent() {
        var open = new Button("Tags in a sheet");
        open.setOnAction(event -> {
            var chips = new FlowPane(8, 8, SamplerPages.chip("Actuators", true), SamplerPages.chip("I/O boards", false),
                    SamplerPages.chip("Grippers", true), SamplerPages.chip("Cameras", false), SamplerPages.chip("Mobile bases", false),
                    SamplerPages.chip("Arms", false), SamplerPages.chip("Sensors", false));
            chips.setPadding(new Insets(8, 16, 8, 16));
            new BottomSheet("Tags").content(chips).show(open);
        });
        return section("BottomSheet content", SamplerPages.column(open));
    }

    // pushed pages: a graphic before the title, a graphic in place of an empty title, a switch that turns the bar
    // contextual, which hides the graphic, and a subtitle below a large title that collapses into the bar's
    private static Region titleGraphics() {
        var withTitle = new Button("Graphic and title");
        withTitle.setOnAction(event -> {
            var avatar = new Avatar("Ada Lovelace");
            avatar.setSize(Avatar.Size.SMALL);
            var page = pushedPage("Ada Lovelace");
            page.getTopAppBar().setTitleGraphic(avatar);
            Shell.of(withTitle).push(page);
        });
        var withoutTitle = new Button("Graphic, no title");
        withoutTitle.setOnAction(event -> {
            var page = pushedPage("");
            page.getTopAppBar().setTitleGraphic(new SegmentedControl("Modules", "Groups"));
            Shell.of(withoutTitle).push(page);
        });
        var selection = new Button("Selection mode");
        selection.setOnAction(event -> {
            var selecting = new Switch();
            var row = new ListItem(false);
            row.setTitle("Select");
            row.setTrailing(selecting);
            var page = new Page("Modules", SamplerPages.column(row));
            var bar = page.getTopAppBar();
            bar.setTitleGraphic(Icons.CHECK.create());
            selecting.selectedProperty().addListener((obs, was, on) -> {
                bar.setContextual(on);
                bar.setTitle(on ? "2 selected" : "Modules");
            });
            bar.setOnContextualClose(closed -> selecting.setSelected(false));
            Shell.of(selection).push(page);
        });
        var subtitled = new Button("Subtitle");
        subtitled.setOnAction(event -> {
            var rows = new VBox();
            for (int i = 1; i <= 20; i++) {
                var row = new ListItem(false);
                row.setTitle("Module " + i);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            var page = new Page("Modules", scroll);
            page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            page.getTopAppBar().setSubtitle("20 online");
            Shell.of(subtitled).push(page);
        });
        return section("TopAppBar title graphic and subtitle",
                SamplerPages.column(SamplerPages.flow(withTitle, withoutTitle, selection, subtitled)));
    }

    private static Page pushedPage(String title) {
        var text = new Label("A pushed page with a graphic in its bar.");
        text.setWrapText(true);
        return new Page(title, SamplerPages.column(text));
    }

    // a pushed page whose content runs up under the bar, its first row below the bar's inset
    private static Region transparentBar() {
        var open = new Button("Transparent bar");
        open.setOnAction(event -> {
            var first = new Label("The first row, below the bar");
            first.getStyleClass().add(TextRole.TITLE_3.getStyleClass());
            var rows = new VBox(12, first, new Label("The gradient runs up under the bar and the status bar."));
            for (Node node : rows.getChildren()) {
                ((Label) node).setTextFill(Color.WHITE);
            }
            rows.setBackground(Background.fill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.hsb(200, 0.7, 0.75)), new Stop(1, Color.hsb(280, 0.6, 0.45)))));
            rows.setMaxHeight(Double.MAX_VALUE);
            var page = new Page("Transparent", rows);
            page.setTopAppBarTransparent(true);
            rows.paddingProperty().bind(Bindings.createObjectBinding(
                    () -> new Insets(page.getTopContentInset() + 16, 16, 16, 16), page.topContentInsetProperty()));
            Shell.of(open).push(page);
        });
        return section("Transparent top app bar", SamplerPages.column(open));
    }

    // the same row in a dark-scheme container and outside it, whose overlays take the scheme of where they come from
    private static Region scopedScheme() {
        var dark = schemeRow("Inside dark-scheme");
        dark.getStyleClass().add("dark-scheme");
        return section("Scoped scheme", new VBox(dark, schemeRow("Outside")));
    }

    private static Region schemeRow(String text) {
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Rename"), new MenuItem("Delete"));
        var sheet = new Button("Sheet");
        sheet.setOnAction(event -> new BottomSheet("Sheet").message("In the scheme of its button.").show(sheet));
        var snackbar = new Button("Snackbar");
        snackbar.setOnAction(event -> new Snackbar("In the scheme of its button").show(snackbar));
        var label = new Label(text);
        label.getStyleClass().add("text-muted");
        return SamplerPages.column(label, SamplerPages.flow(menu, sheet, snackbar));
    }

    private static Region photo() {
        var photos = SamplePhotos.all();
        var viewer = new PhotoViewer(photos);
        viewer.setTopBar(SamplerPages.photoBar(viewer));
        var image = photos.getFirst();
        double side = Math.min(image.getWidth(), image.getHeight());
        var thumbnail = new ImageView(image);
        thumbnail.setViewport(new Rectangle2D((image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side, side));
        thumbnail.setFitWidth(86);
        thumbnail.setFitHeight(86);
        Gestures.install(thumbnail).onTap(() -> viewer.show(thumbnail));
        // the viewer over the sampler would stay over the page that comes next
        thumbnail.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                viewer.hide();
            }
        });
        return section("PhotoViewer from a thumbnail", SamplerPages.column(thumbnail));
    }

    private static Region section(String header, Node body) {
        return new VBox(new ListSection(header), body);
    }

    private ReleaseChecksPage() {
    }

}
