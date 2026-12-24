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

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.SampleLayouts.createStickyHeader;

/**
 * Rows with tags, disclosure and switch, checkmarks, messages, swipe and reorder, and a section index
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ListsPage {

    static Region create() {
        return enablePullToRefresh(createPage(createStickyHeader("Rows with tags", "ListItem · Tag"), createStatusRows(),
                createStickyHeader("Disclosure and switch", "ListItem"), createConnectionRows(),
                createStickyHeader("Checkmarks", "ListItem"), createCheckmarkRows(),
                createStickyHeader("Messages", "ListItem"), createMessageRows(),
                createStickyHeader("Swipe and reorder", "SwipeRow · ListReorder"), createSwipeAndReorder(),
                createStickyHeader("Index", "SectionIndex"), createSectionIndex()));
    }

    // an inbox with the sender, the time, the subject, and a two-line preview. The first message is unread.
    private static Region createMessageRows() {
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

    // Marks the page, so Sampler adds a pull to refresh around the scroll pane
    private static Region enablePullToRefresh(Region page) {
        page.getProperties().put(PullToRefresh.class, Boolean.TRUE);
        return page;
    }

    // A row that swipes both ways, and a list that can be reordered like a UITableView in the editing state. Android
    // gets the same drag handle as iOS. The list shows five of the eight rows, so dragging a row to the edge scrolls to
    // the rest.
    private static Region createSwipeAndReorder() {
        var swipeContent = new ListItem("SwipeRow", "Drag it either way");
        // a stock button that must not fire when a swipe starts on it
        var open = new Button("Open");
        open.getStyleClass().add(Styles.FLAT);
        open.setOnAction(event -> Sampler.log("sampler: swipe row button"));
        swipeContent.setTrailing(open);
        var swipe = new SwipeRow(swipeContent)
                .addAction(Icons.CLOSE, "Delete", () -> {
                }, ActionStyle.DESTRUCTIVE)
                .addAction(Icons.REFRESH, "Again", () -> {
                })
                .addLeadingAction(Icons.CHECK, "Done", () -> {
                });
        var list = new ListView<>(FXCollections.observableArrayList("Item 1", "Item 2", "Item 3", "Item 4",
                "Item 5", "Item 6", "Item 7", "Item 8"));
        Scrolling.setVisibleRowCount(list, 5);
        // cells with ListItems, which start at the same position as the other rows of the page
        list.setCellFactory(view -> new ListItemCell<>(ListItem::setTitle));
        ListReorder.setReorderable(list, true);
        var reorder = new ToggleButton("Reorder");
        reorder.setSelected(true);
        reorder.selectedProperty().addListener((obs, old, on) -> ListReorder.setReorderable(list, on));
        var content = new VBox(swipe, createColumn(createSectionTitle("Reorder rows", "ListReorder"), reorder), list);
        return content;
    }

    // The section index of UITableView with rows grouped by letter. Android gets the same strip as iOS.
    private static Region createSectionIndex() {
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
        var content = new VBox(createColumn(createSectionTitle("Section index", "SectionIndex")), indexed);
        return content;
    }

    // Rows with a subtitle below the title and a status tag at the end. A tap opens the row.
    private static Region createStatusRows() {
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

    // the rows of a settings screen: two that lead to a page and show the current value, and one with a switch
    private static Region createConnectionRows() {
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

    // a row with a checkmark and a row without
    private static Region createCheckmarkRows() {
        var checkmark = new ListItem("Checkmark");
        checkmark.setAccessory(ListItem.Accessory.CHECKMARK);
        return new VBox(checkmark, new ListItem("No checkmark"));
    }

    // the rows of the Lists page: title, subtitle, status
    private static final String[][] STATUS_ROWS = {
            {"Primary server", "Healthy, 12 ms", "OK"},
            {"Backup job", "Storage 85 % full", "Warning"},
            {"Sync worker", "Connection timed out", "Error"}};

    private ListsPage() {
    }

    // the messages of the Lists page: sender, time, subject, preview
    private static final String[][] MESSAGES = {
            {"Alex Rivera", "9:41", "Weekly notes", "Here is the summary from this morning's review, with the open"
                    + " items and next week's schedule attached."},
            {"System update", "Yesterday", "Version 2.4 available", "Includes performance improvements and bug fixes."}};
}
