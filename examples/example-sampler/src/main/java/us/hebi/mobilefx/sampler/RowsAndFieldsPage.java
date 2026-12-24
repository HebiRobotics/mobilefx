package us.hebi.mobilefx.sampler;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Slider;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.FormField;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;

/**
 * Edge cases of bars, rows, and fields:
 * <ul>
 * <li>pushed pages with a title graphic, a contextual bar, and a subtitle below a large title,
 * <li>a FormField with a placeholder and without,
 * <li>ListItem content and wide trailing nodes beside long titles and values,
 * <li>and overlays from a dark-scheme container and from outside it.
 * </ul>
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
final class RowsAndFieldsPage {

    static Region create() {
        var page = new VBox(createTitleGraphics(), createFormFields(), createListItems(), createScopedScheme());
        return page;
    }

    // Pushes pages with a graphic before the title, with a graphic instead of the title, with a switch that makes the
    // bar contextual and hides the graphic, and with a subtitle below a large title. The subtitle collapses into the
    // bar.
    private static Region createTitleGraphics() {
        var withTitle = new Button("Graphic and title");
        withTitle.setOnAction(event -> {
            var avatar = SampleLayouts.createAvatar("Tready");
            avatar.setSize(Avatar.Size.SMALL);
            var page = createPushedPage("Title", "Row 1", "Row 2", "Row 3");
            page.getTopAppBar().setTitleGraphic(avatar);
            Shell.of(withTitle).push(page);
        });
        var withoutTitle = new Button("Graphic, no title");
        withoutTitle.setOnAction(event -> {
            var page = createPushedPage("", "Row 1", "Row 2", "Row 3");
            var view = new SegmentedControl("Modules", "Groups");
            view.setSelectedIndex(0);
            page.getTopAppBar().setTitleGraphic(view);
            Shell.of(withoutTitle).push(page);
        });
        var selection = new Button("Selection mode");
        selection.setOnAction(event -> {
            var selecting = new Switch();
            var row = ListItem.control("Select", selecting);
            var page = new Page("Modules", SampleLayouts.createColumn(row));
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
                var row = new ListItem();
                row.setTitle("Module " + i);
                rows.getChildren().add(row);
            }
            var page = new Page("Modules", Page.createScrollPane(rows));
            page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            page.getTopAppBar().setSubtitle("20 online");
            Shell.of(subtitled).push(page);
        });
        return createSection("TopAppBar title graphic and subtitle",
                SampleLayouts.createColumn(SampleLayouts.createFlow(withTitle, withoutTitle, selection, subtitled)));
    }

    private static Page createPushedPage(String title, String... rows) {
        var list = new VBox();
        for (String text : rows) {
            var row = new ListItem();
            row.setTitle(text);
            row.setSubtitle("Subtitle");
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            list.getChildren().add(row);
        }
        return new Page(title, list);
    }

    private static Region createFormFields() {
        var address = new FormField("Address", "");
        address.setPromptText("10.0.0.1");
        return createSection("FormField, with a placeholder and without", SampleLayouts.createColumn(address, new FormField("Name", "")));
    }

    private static Region createListItems() {
        var update = new ListItem();
        update.setTitle("Update");
        update.setSubtitle("A progress bar as the content");
        update.setContent(new ProgressBar(0.4));
        var modules = TextRole.CAPTION_1.createLabel("7 of 10 modules");
        modules.getStyleClass().add(Styles.TEXT_MUTED);
        var two = new ListItem();
        two.setTitle("Firmware");
        two.setContent(new VBox(4, new ProgressBar(0.7), modules));
        var range = new ListItem();
        range.setTitle("Range");
        range.setContent(new SegmentedControl("Day", "Week", "Month"));
        var network = new Label("HEBI-Lab-5GHz-Guest-Network-Second-Floor");
        network.getStyleClass().add(Styles.TEXT_MUTED);
        var wifi = ListItem.control("Network", network);
        var volume = new ListItem();
        volume.setTitle("Volume");
        volume.setSubtitle("A tappable row with a slider as the content");
        volume.setContent(new Slider(0, 100, 40));
        volume.setOnAction(event -> Sampler.log("sampler: tapped Volume"));
        var speed = ListItem.control("Speed", new Slider(0, 100, 60));
        speed.setOnAction(event -> Sampler.log("sampler: tapped Speed"));
        return createSection("ListItem content and trailing", new VBox(update, two, range, wifi, volume, speed));
    }

    // the same row inside and outside of a dark-scheme container. The overlays use the scheme of the button that opens
    // them.
    private static Region createScopedScheme() {
        var dark = new Card(Card.Kind.FILLED, createSchemeRow("In a dark container"));
        dark.getStyleClass().add(Styles.DARK_SCHEME);
        return createSection("Scoped scheme", new VBox(SampleLayouts.createColumn(dark), SampleLayouts.createColumn(createSchemeRow("Outside"))));
    }

    private static Node[] createSchemeRow(String text) {
        var menu = new MenuButton("Menu", null, new MenuItem("Copy"), new MenuItem("Rename"), new MenuItem("Delete"));
        var sheet = new Button("Sheet");
        sheet.setOnAction(event -> new BottomSheet("Sheet").addMessage("In the scheme of its button.").show(sheet));
        var snackbar = new Button("Snackbar");
        snackbar.setOnAction(event -> Snackbar.show(snackbar, "In the scheme of its button"));
        var label = new Label(text);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        return new Node[]{label, SampleLayouts.createFlow(menu, sheet, snackbar)};
    }

    private static Region createSection(String header, Node body) {
        return new VBox(new ListSection(header), body);
    }

    private RowsAndFieldsPage() {
    }

}
