package us.hebi.mobilefx.sampler;

import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListItemCell;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PullToRefresh;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.SectionIndex;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.ArrayList;
import java.util.List;

import static us.hebi.mobilefx.sampler.SampleLayouts.createAvatar;
import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createPage;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.SampleLayouts.createStickyHeader;
import static us.hebi.mobilefx.sampler.SampleLayouts.createShell;

/**
 * The list checks: ListView with selection and sections, list items, a chat list, a long list and scroll panes
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ListVariantsPage {

    static Region create() {
        return createPage(createStickyHeader("List", "ListView"), createListView(),
                createStickyHeader("List in sections", "ListView · ListSection"), createSectionedList(),
                createStickyHeader("List items"), createListItemVariants(), createStickyHeader("ListView of ListItems"), createListItemList(),
                createStickyHeader("Chat list"), createChatList(), createStickyHeader("Index"), createIndex());
    }

    // The timeline of a chat with rows that stack from the end. New messages keep the end in view until the user
    // scrolls away from it. Older messages get added above without moving the visible ones.
    private static Region createChatList() {
        // the numbers of the newest and the oldest message
        int[] newest = {103};
        int[] oldest = {100};
        var list = new ListView<String>();
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> new ListItemCell<String>(ListItem::setTitle));
        Scrolling.setStackFromEnd(list, true);
        list.getItems().addAll(createMessages(oldest[0], newest[0]));
        var add = new Button("Add 3 new");
        add.setOnAction(event -> {
            list.getItems().addAll(createMessages(newest[0] + 1, newest[0] + 3));
            newest[0] += 3;
        });
        var load = new Button("Load 10 older");
        load.setOnAction(event -> {
            list.getItems().addAll(0, createMessages(oldest[0] - 10, oldest[0] - 1));
            oldest[0] -= 10;
        });
        list.setPrefHeight(280);
        return createColumn(list, createFlow(add, load));
    }

    // the messages with the given numbers, which alternate between short and long ones
    private static List<String> createMessages(int from, int to) {
        var messages = new ArrayList<String>();
        for (int n = from; n <= to; n++) {
            messages.add(CHAT[Math.floorMod(n * 7, CHAT.length)]);
        }
        return messages;
    }

    private static Region createListView() {
        var list = new ListView<>(FXCollections.observableArrayList("First", "Second", "Third", "Fourth", "Fifth"));
        // short enough that the strip below fits a phone below the sampler's bar, so a finger on the list or the lines
        // does not scroll the page
        list.setPrefHeight(152);
        list.getSelectionModel().select(1);
        return createColumn(list);
    }

    static Region createScrollPanes() {
        var lines = new VBox();
        for (int i = 1; i <= 20; i++) {
            if (i % 10 == 1) {
                // pinned at the top while its lines scroll under it
                var header = new ListSection("Lines " + i + " to " + (i + 9));
                header.setSticky(true);
                lines.getChildren().add(header);
            }
            lines.getChildren().add(new Label("Line " + i));
        }
        var scroll = new ScrollPane(lines);
        scroll.setPrefHeight(112);
        var fullPage = TextRole.CAPTION_1.createLabel("The Adaptive Navigation demo shows sticky headers on a full page, under Pushed pages.");
        fullPage.getStyleClass().add(Styles.TEXT_MUTED);
        fullPage.setWrapText(true);
        // wider than a phone, for the bar of a sideways scroll
        var strip = new HBox(8);
        for (int i = 1; i <= 12; i++) {
            strip.getChildren().add(new Button("Column " + i));
        }
        var sideways = new ScrollPane(strip);
        // with room for the desktop's bar below the buttons, which would scroll them up and down
        sideways.setPrefHeight(64);
        return createColumn(createSectionTitle("ScrollPane"), scroll, fullPage, createSectionTitle("ScrollPane, sideways"), sideways);
    }

    // A ListView with headers that stay at the top while the rows scroll below them, like the plain style of
    // UITableView and stickyHeader in Compose. A header also stays once the row that contains it no longer has a cell.
    private static Region createSectionedList() {
        var sectioned = new ListView<Node>();
        for (String section : new String[]{"Actuators", "I/O boards", "Grippers", "Cameras"}) {
            var header = new ListSection(section);
            header.setSticky(true);
            sectioned.getItems().add(header);
            for (int i = 1; i <= 6; i++) {
                sectioned.getItems().add(new Label(section + " " + i));
            }
        }
        sectioned.setPrefHeight(152);
        return createColumn(sectioned);
    }

    // A list that flings for more than a second on a phone. The list is as tall as the page of a shell, or as the
    // viewport of the scroll pane that shows it in the sampler. The viewport would cut off a taller list at the end of
    // the screen.
    static Region createLongList() {
        var list = new ListView<String>();
        for (int i = 1; i <= 200; i++) {
            list.getItems().add("Row " + i);
        }
        list.setPrefHeight(560);
        list.sceneProperty().addListener((obs, old, scene) -> {
            for (Node above = list.getParent(); above != null; above = above.getParent()) {
                if (above instanceof ScrollPane scroll) {
                    scroll.setFitToHeight(true);
                    return;
                }
            }
        });
        return list;
    }

    // a refresh that prepends rows to a list that opens at its end, on a fixed page with no outer scroller
    static Shell pullStackFromEnd() {
        var list = new ListView<String>();
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> new ListItemCell<String>(ListItem::setTitle));
        Scrolling.setStackFromEnd(list, true);
        var full = new ArrayList<String>();
        for (int i = 1; i <= 40; i++) {
            full.add("Message " + i);
        }
        list.getItems().addAll(full);
        int[] older = {0};
        var done = new PauseTransition(Duration.seconds(1));
        var refresh = new PullToRefresh(list, () -> {
            var rows = new ArrayList<String>();
            for (int i = 1; i <= 5; i++) {
                rows.add("Older " + (older[0] + i));
            }
            older[0] += 5;
            list.getItems().addAll(0, rows);
            Sampler.log("sampler: refresh " + rows.size() + " rows");
            done.playFromStart();
        });
        done.setOnFinished(event -> refresh.setRefreshing(false));
        VBox.setVgrow(refresh, Priority.ALWAYS);
        var shortList = new Button("Short list");
        shortList.setOnAction(event -> {
            older[0] = 0;
            list.getItems().setAll("Message 1", "Message 2", "Message 3");
        });
        var fullList = new Button("Full list");
        fullList.setOnAction(event -> {
            older[0] = 0;
            list.getItems().setAll(full);
        });
        var buttons = createFlow(shortList, fullList);
        VBox.setMargin(buttons, new Insets(16));
        return createShell(new Page("Pull stack from end", new VBox(refresh, buttons)));
    }

    // a section with a few rows for each letter, as the content for the index
    private static Region createIndex() {
        var sections = new ArrayList<ListSection>();
        var lines = new VBox();
        for (char letter = 'A'; letter <= 'H'; letter++) {
            var header = new ListSection(String.valueOf(letter));
            sections.add(header);
            lines.getChildren().add(header);
            for (int i = 1; i <= 4; i++) {
                lines.getChildren().add(new Label(letter + " " + i));
            }
        }
        var scroll = new ScrollPane(lines);
        scroll.setFitToWidth(true);
        var index = new SectionIndex(scroll, sections.toArray(ListSection[]::new));
        var indexed = new StackPane(scroll, index);
        StackPane.setAlignment(index, Pos.CENTER_RIGHT);
        indexed.setPrefHeight(240);
        return createColumn(createSectionTitle("SectionIndex, a tap or a drag jumps to a section"), indexed);
    }

    private static Region createListItemVariants() {
        var module = new ListItem("Module", "Two lines with a detail button");
        module.setAccessory(ListItem.Accessory.DETAIL);
        var update = new ListItem("Update", "Three lines, a progress bar below");
        update.setAccessory(ListItem.Accessory.DISCLOSURE);
        update.setContent(new ProgressBar(0.4));
        var firmware = new ListItem("Firmware", "Three lines, an overline above");
        firmware.setAccessory(ListItem.Accessory.DISCLOSURE);
        firmware.setOverline("Overline");
        var dividers = new VBox(new ListItem("First", "With dividers"),
                new ListItem("Second", "The style class dividers"));
        dividers.getStyleClass().add("dividers");
        var ticked = new ListItem("Ticked", "A tap toggles the mark");
        ticked.setCheckable(true);
        ticked.setChecked(true);
        var unticked = new ListItem("Not ticked", "Checkable");
        unticked.setCheckable(true);
        var content = new VBox(new ListSection("Detail button and three lines"), module, update, firmware,
                new ListSection("Dividers"), dividers, new ListSection("Selection mode"), ticked, unticked);
        return content;
    }

    // Two-line rows with avatars in a ListView. The cells use the height and the divider of the ListItem. A long
    // subtitle ends before the time.
    private static Region createListItemList() {
        var list = new ListView<>(FXCollections.observableArrayList(SamplePhotos.getCaptions()));
        list.setCellFactory(view -> new ListCell<>() {
            private final Avatar avatar = new Avatar();
            private final Label time = new Label();
            private final ListItem row = new ListItem();

            {
                time.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
                row.setLeading(avatar);
                row.setTrailing(time);
                row.setAccessory(ListItem.Accessory.DISCLOSURE);
                row.setOnAction(event -> Sampler.log("sampler: open " + getItem()));
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                avatar.setName(item);
                avatar.setImage(SamplePhotos.getAvatar(item));
                row.setTitle(item);
                row.setSubtitle(getIndex() == 0
                        ? "A subtitle longer than the row, which ends in an ellipsis before the time"
                        : "Last seen at the lab");
                time.setText((9 + getIndex()) + ":41");
                setGraphic(row);
            }
        });
        // four rows and a half
        list.setPrefHeight(280);
        var content = new VBox(list);
        return content;
    }

    private static final String[] CHAT = {"Arm is back online.",
            "Can you run the calibration again before lunch? The wrist drifted a little during the last run.",
            "On it.",
            "Done. The offsets are within a tenth of a degree now, and the gripper closes cleanly at full speed.",
            "Great, thanks!",
            "The logs are in the shared folder if you want to compare them with yesterday's run."};

    private ListVariantsPage() {
    }

}
