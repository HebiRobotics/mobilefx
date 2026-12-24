package us.hebi.mobilefx.sampler;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.ListView;
import javafx.scene.image.Image;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.KeyboardDismissMode;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Scrolling;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Chat pattern, where a lab asks HEBI Support questions over three days (ChatScript). The messages are bubbles in a
 * list that stacks from the end, with a composer below (chat.css). The pattern looks like Messages on iOS, and like
 * Google Messages and Signal on Android.
 * <p>
 * A sent message goes from pending to delivered to read. Afterwards, Support types and sends an answer. Older days load
 * when the list gets close to the top.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(resources = "chat.css")
final class ChatPage extends Page {

    enum Kind {DAY, MESSAGE, TYPING}

    enum Delivery {PENDING, DELIVERED, READ}

    /**
     * A message with a text or a photo that was sent by the user (own) or by Support. The day is relative to today, and
     * the time is the minute of the day.
     */
    record Message(int day, boolean own, int minute, String text, Image photo, Delivery delivery) {

        Message withDelivery(Delivery value) {
            return new Message(day, own, minute, text, photo, value);
        }

    }

    /**
     * A row of the list: a day with the time of the first message, a message, or Support typing. The flags of a message
     * tell whether it is the first or the last one of a run, and whether it shows the receipt.
     */
    record Row(Kind kind, String text, String time, Message message, boolean first, boolean last, boolean receipt) {
    }

    ChatPage() {
        super("Chat");
        var avatar = new Avatar("HEBI Support");
        avatar.setSize(Avatar.Size.SMALL);
        getTopAppBar().setTitleGraphic(avatar);
        getTopAppBar().setSubtitle("Online");
        list.getStyleClass().add("chat-list");
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> new ChatCell());
        InputTraits.setKeyboardDismissMode(list, KeyboardDismissMode.INTERACTIVE);
        Scrolling.setStackFromEnd(list, true);
        Scrolling.setOnStartReached(list, this::loadOlder);
        VBox.setVgrow(list, Priority.ALWAYS);
        content.getStyleClass().add("chat");
        content.getStylesheets().add(STYLESHEET);
        composer.setOnSend(text -> send(new Message(0, true, NOW, text, null, Delivery.PENDING)));
        composer.setOnPhoto(() -> send(new Message(0, true, NOW, null, SamplePhotos.getPhotos().getFirst(), Delivery.PENDING)));
        messages.addAll(ChatScript.createMessages());
        updateRows();
        setContent(content);
        setTabBarVisible(false);
    }

    ListView<Row> getList() {
        return list;
    }

    ChatComposer getComposer() {
        return composer;
    }

    private void send(Message message) {
        messages.add(message);
        updateRows();
        list.scrollTo(list.getItems().size() - 1);
        reply.playFromStart();
    }

    // adds the previous day, like messaging apps load the history at the top
    private void loadOlder() {
        if (older < ChatScript.OLDER_DAYS) {
            messages.addAll(0, ChatScript.createOlderMessages(++older));
            var rows = createRows(messages, typing);
            list.getItems().addAll(0, rows.subList(0, rows.size() - list.getItems().size()));
        }
    }

    // moves the sent messages in one state to another state
    private void deliver(Delivery from, Delivery to) {
        messages.replaceAll(message -> message.own() && message.delivery() == from ? message.withDelivery(to) : message);
        updateRows();
    }

    // updates only the rows that changed, so the list keeps the cells and stays at the end
    private void updateRows() {
        var rows = createRows(messages, typing);
        var items = list.getItems();
        for (int i = 0; i < rows.size(); i++) {
            if (i >= items.size()) {
                items.add(rows.get(i));
            } else if (!items.get(i).equals(rows.get(i))) {
                items.set(i, rows.get(i));
            }
        }
        items.remove(rows.size(), items.size());
    }

    static List<Row> createRows(List<Message> messages, boolean typing) {
        var rows = new ArrayList<Row>();
        int receipt = -1;
        for (int i = 0; i < messages.size(); i++) {
            if (messages.get(i).own()) {
                receipt = messages.get(i).delivery() == Delivery.PENDING ? -1 : i;
            }
        }
        for (int i = 0; i < messages.size(); i++) {
            var message = messages.get(i);
            if (i == 0 || messages.get(i - 1).day() != message.day()) {
                rows.add(new Row(Kind.DAY, formatDay(message.day()), formatTime(message.minute()), null, false, false, false));
            }
            boolean first = i == 0 || !isSameRun(messages.get(i - 1), message);
            boolean last = i == messages.size() - 1 || !isSameRun(message, messages.get(i + 1));
            rows.add(new Row(Kind.MESSAGE, null, null, message, first, last, i == receipt));
        }
        if (typing) {
            rows.add(new Row(Kind.TYPING, null, null, null, true, true, false));
        }
        return rows;
    }

    // messages are in the same run if they have the same sender and are only a few minutes apart
    private static boolean isSameRun(Message previous, Message next) {
        return previous.own() == next.own() && previous.day() == next.day() && next.minute() - previous.minute() < RUN_MINUTES;
    }

    // as the messaging apps label the days of the last week
    private static String formatDay(int day) {
        return switch (day) {
            case 0 -> "Today";
            case -1 -> "Yesterday";
            default -> LocalDate.now().plusDays(day).getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        };
    }

    static String formatTime(int minute) {
        return String.format(Locale.ROOT, "%d:%02d", minute / 60, minute % 60);
    }

    private static final String STYLESHEET = ChatPage.class.getResource("chat.css").toExternalForm();

    // the current time in the script, a minute after the last message
    private static final int NOW = 15 * 60 + 25;
    private static final int RUN_MINUTES = 5;
    private static final String[] REPLIES = {"Anything else I can help with?",
            "Noted, I added it to your ticket.",
            "Let me know how the hill goes 👍"};

    private final List<Message> messages = new ArrayList<>();
    private final ListView<Row> list = new ListView<>();
    private final ChatComposer composer = new ChatComposer();
    private final VBox content = new VBox(list, composer);
    private boolean typing;
    private int replies;
    // number of days from ChatScript.createOlderMessages that are in the list
    private int older;
    // delivered, read while Support is typing, and then the answer. Starts over for each sent message.
    private final Timeline reply = new Timeline(
            new KeyFrame(Duration.millis(400), event -> deliver(Delivery.PENDING, Delivery.DELIVERED)),
            new KeyFrame(Duration.millis(1200), event -> {
                typing = true;
                deliver(Delivery.DELIVERED, Delivery.READ);
            }),
            new KeyFrame(Duration.millis(2700), event -> {
                typing = false;
                messages.add(new Message(0, false, NOW, REPLIES[replies++ % REPLIES.length], null, Delivery.READ));
                updateRows();
            }));

}
