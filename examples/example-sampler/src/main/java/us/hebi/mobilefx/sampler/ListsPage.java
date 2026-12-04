package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ActionStyle;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListItemCell;
import us.hebi.mobilefx.controls.ListReorder;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.SectionIndex;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.SwipeRow;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.Tag;

import java.util.ArrayList;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.section;
import static us.hebi.mobilefx.sampler.SamplerPages.sticky;

/**
 * Rows with tags, disclosure and switch, checkmarks, swipe and reorder, and a section index
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ListsPage {

    static Region create() {
        return refreshing(joined(sticky("Rows with tags", "ListItem · Tag"), statusRows(),
                sticky("Disclosure and switch", "ListItem"), connectionRows(),
                sticky("Checkmarks", "ListItem"), unitRows(),
                sticky("Messages", "ListItem"), messageRows(),
                sticky("Swipe and reorder", "SwipeRow · ListReorder"), swipeAndReorder(),
                sticky("Index", "SectionIndex"), sectionIndex()));
    }

    // an inbox: the sender with the time, the subject and a two-line preview, the first one unread
    private static Region messageRows() {
        var content = new VBox();
        for (String[] message : MESSAGES) {
            var row = new ListItem(message[0], message[2]);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            row.setLeading(new Avatar(message[0]));
            row.setValue(message[1]);
            row.setPreview(message[3]);
            row.setUnread(content.getChildren().isEmpty());
            row.setOnAction(event -> Sampler.log("sampler: open " + message[2]));
            content.getChildren().add(row);
        }
        return content;
    }

    // the phone sampler's own scroll refreshes it when pulled at its top, the way an app's list page does on both
    // platforms
    private static Region refreshing(Region page) {
        page.getProperties().put(PullToRefresh.class, Boolean.TRUE);
        return page;
    }

    // A row that swipes either way, and UITableView's reorder in its editing state. Android gets the same drag handle,
    // taken over from iOS. The list shows five of the eight rows, so a lifted row scrolls the rest in at the edge.
    private static Region swipeAndReorder() {
        var swipeContent = new ListItem("SwipeRow", "Drag it either way");
        // a stock button that a swipe from it must not fire
        var open = new Button("Open");
        open.getStyleClass().add(Styles.FLAT);
        open.setOnAction(event -> Sampler.log("sampler: swipe row button"));
        swipeContent.setTrailing(open);
        var swipe = new SwipeRow(swipeContent)
                .action(Icons.CLOSE, "Delete", () -> {
                }, ActionStyle.DESTRUCTIVE)
                .action(Icons.REFRESH, "Again", () -> {
                })
                .leadingAction(Icons.CHECK, "Done", () -> {
                });
        var list = new ListView<>(FXCollections.observableArrayList("Item 1", "Item 2", "Item 3", "Item 4",
                "Item 5", "Item 6", "Item 7", "Item 8"));
        Scrolling.setVisibleRowCount(list, 5);
        // rows of ListItems, which start where the page's other rows do
        list.setCellFactory(view -> new ListItemCell<>(ListItem::setTitle));
        ListReorder.setReorderable(list, true);
        var reorder = new ToggleButton("Reorder");
        reorder.setSelected(true);
        reorder.selectedProperty().addListener((obs, old, on) -> ListReorder.setReorderable(list, on));
        var content = new VBox(swipe, column(section("Reorder rows", "ListReorder"), reorder), list);
        return content;
    }

    // UITableView's section index over rows by letter. Android gets the same strip, taken over from iOS.
    private static Region sectionIndex() {
        var sections = new ArrayList<ListSection>();
        var rows = new VBox();
        for (char letter = 'A'; letter <= 'H'; letter++) {
            var header = new ListSection(String.valueOf(letter));
            sections.add(header);
            rows.getChildren().add(header);
            for (int i = 1; i <= 4; i++) {
                rows.getChildren().add(new ListItem(letter + " " + i));
            }
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        var index = new SectionIndex(scroll, sections.toArray(ListSection[]::new));
        var indexed = new StackPane(scroll, index);
        StackPane.setAlignment(index, Pos.CENTER_RIGHT);
        indexed.setPrefHeight(240);
        var content = new VBox(column(section("Section index", "SectionIndex")), indexed);
        return content;
    }

    // Rows with a subtitle below the title and a status tag at the end. A tap opens the row.
    private static Region statusRows() {
        var list = new ListView<>(FXCollections.observableArrayList(STATUS_ROWS));
        Scrolling.setVisibleRowCount(list, STATUS_ROWS.length);
        list.setCellFactory(view -> {
            var status = new Tag();
            var cell = new ListItemCell<String[]>((row, item) -> {
                row.setTitle(item[0]);
                row.setSubtitle(item[1]);
                status.setKind(switch (item[2]) {
                    case "OK" -> Tag.Kind.OK;
                    case "Warning" -> Tag.Kind.WARNING;
                    default -> Tag.Kind.ERROR;
                });
                status.setText(item[2]);
            });
            var row = cell.getListItem();
            row.setTrailing(status);
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            row.setOnAction(event -> Sampler.log("sampler: open " + cell.getItem()[0]));
            return cell;
        });
        var content = new VBox(list);
        return content;
    }

    // a settings screen's rows that open a page, with what is set at the end, and one with a switch
    private static Region connectionRows() {
        var network = new Label("Value");
        network.getStyleClass().add(Styles.TEXT_MUTED);
        var wifi = new ListItem("Wi-Fi");
        wifi.setAccessory(ListItem.Accessory.DISCLOSURE);
        wifi.setLeading(Icons.WIFI.create());
        wifi.setTrailing(network);
        var off = new Label("Off");
        off.getStyleClass().add(Styles.TEXT_MUTED);
        var bluetooth = new ListItem("Bluetooth");
        bluetooth.setAccessory(ListItem.Accessory.DISCLOSURE);
        bluetooth.setLeading(Icons.BLUETOOTH.create());
        bluetooth.setTrailing(off);
        var on = new Switch();
        on.setSelected(true);
        var toggle = ListItem.control("Auto-connect", "Join known networks automatically", on);
        var content = new VBox(wifi, bluetooth, toggle);
        return content;
    }

    // one of a few choices, checked
    private static Region unitRows() {
        var checkmark = new ListItem("Checkmark");
        checkmark.setAccessory(ListItem.Accessory.CHECKMARK);
        return new VBox(checkmark, new ListItem("No checkmark"));
    }

    // the Lists page's rows: title, subtitle, status
    private static final String[][] STATUS_ROWS = {
            {"Primary server", "Healthy, 12 ms", "OK"},
            {"Backup job", "Storage 85 % full", "Warning"},
            {"Sync worker", "Connection timed out", "Error"}};

    private ListsPage() {
    }

    // the Lists page's messages: sender, time, subject, preview
    private static final String[][] MESSAGES = {
            {"Alex Rivera", "9:41", "Weekly notes", "Here is the summary from this morning's review, with the open"
                    + " items and next week's schedule attached."},
            {"System update", "Yesterday", "Version 2.4 available", "Includes performance improvements and bug fixes."}};
}
