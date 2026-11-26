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
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.KeyboardDismissMode;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.Shell;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Chat demo: a lab's questions to HEBI Support over three days (ChatScript), as bubbles in a list that stacks from the end
 * over a composer, in the look of iOS Messages on iOS and of Google Messages and Signal on Android (chat.css). A sent
 * message goes from pending to delivered to read, then Support types and answers. Older days load as the list nears its
 * top.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(resources = "chat.css")
final class ChatPage extends Page {

    enum Kind {DAY, MESSAGE, TYPING}

    enum Delivery {PENDING, DELIVERED, READ}

    /**
     * A message, own or Support's, on a day relative to today and at a minute of it, of a text or a photo
     */
    record Message(int day, boolean own, int minute, String text, Image photo, Delivery delivery) {

        Message withDelivery(Delivery value) {
            return new Message(day, own, minute, text, photo, value);
        }

    }

    /**
     * A line of the list: a day with the time of its first message, a message with whether it starts or ends its
     * sender's run and whether it shows the receipt of the last own message, or Support typing
     */
    record Row(Kind kind, String text, String time, Message message, boolean first, boolean last, boolean receipt) {
    }

    static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().add(STYLESHEET);
        shell.addTab("Chat", Icons.SEND, new ChatPage());
        return shell;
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
        composer.setOnSend(text -> send(new Message(0, true, NOW, text, null, Delivery.PENDING)));
        composer.setOnPhoto(() -> send(new Message(0, true, NOW, null, SamplePhotos.all().getFirst(), Delivery.PENDING)));
        messages.addAll(ChatScript.messages());
        sync();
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
        sync();
        list.scrollTo(list.getItems().size() - 1);
        reply.playFromStart();
    }

    // the day before the first that shows, as a messaging app loads its history at the top
    private void loadOlder() {
        if (older < ChatScript.OLDER_DAYS) {
            messages.addAll(0, ChatScript.older(++older));
            var rows = rows(messages, typing);
            list.getItems().addAll(0, rows.subList(0, rows.size() - list.getItems().size()));
        }
    }

    // the own messages in the one state moved on to the other
    private void deliver(Delivery from, Delivery to) {
        messages.replaceAll(message -> message.own() && message.delivery() == from ? message.withDelivery(to) : message);
        sync();
    }

    // the rows that changed in place, so the list keeps its cells and its end
    private void sync() {
        var rows = rows(messages, typing);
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

    static List<Row> rows(List<Message> messages, boolean typing) {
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
                rows.add(new Row(Kind.DAY, day(message.day()), time(message.minute()), null, false, false, false));
            }
            boolean first = i == 0 || !continues(messages.get(i - 1), message);
            boolean last = i == messages.size() - 1 || !continues(message, messages.get(i + 1));
            rows.add(new Row(Kind.MESSAGE, null, null, message, first, last, i == receipt));
        }
        if (typing) {
            rows.add(new Row(Kind.TYPING, null, null, null, true, true, false));
        }
        return rows;
    }

    // one run of a sender's messages, each within minutes of the one before
    private static boolean continues(Message previous, Message next) {
        return previous.own() == next.own() && previous.day() == next.day() && next.minute() - previous.minute() < RUN_MINUTES;
    }

    // as the messaging apps name the days of the last week
    private static String day(int day) {
        return switch (day) {
            case 0 -> "Today";
            case -1 -> "Yesterday";
            default -> LocalDate.now().plusDays(day).getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        };
    }

    static String time(int minute) {
        return String.format(Locale.ROOT, "%d:%02d", minute / 60, minute % 60);
    }

    private static final String STYLESHEET = ChatPage.class.getResource("chat.css").toExternalForm();

    // the script's clock, a minute after its last message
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
    // days of ChatScript.older that show
    private int older;
    // delivered, read with Support typing, then Support's answer, again from the start for each message sent
    private final Timeline reply = new Timeline(
            new KeyFrame(Duration.millis(400), event -> deliver(Delivery.PENDING, Delivery.DELIVERED)),
            new KeyFrame(Duration.millis(1200), event -> {
                typing = true;
                deliver(Delivery.DELIVERED, Delivery.READ);
            }),
            new KeyFrame(Duration.millis(2700), event -> {
                typing = false;
                messages.add(new Message(0, false, NOW, REPLIES[replies++ % REPLIES.length], null, Delivery.READ));
                sync();
            }));

}
