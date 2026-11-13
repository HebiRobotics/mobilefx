package us.hebi.mobilefx.sampler;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.image.Image;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Avatar;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.ScrollingListViewSkin;
import us.hebi.mobilefx.controls.Shell;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Chat demo: a robot's support request that HEBI Support resolves, as bubbles in a list that stacks from the end
 * over a composer, in the look of iOS Messages on iOS and of Google Messages and Signal on Android (chat.css). A sent
 * message goes from pending to delivered to read, then Support types and answers.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(resources = "chat.css")
final class ChatPage extends Page {

    enum Kind {DAY, MESSAGE, TYPING}

    enum Delivery {PENDING, DELIVERED, READ}

    /**
     * A message, own or Support's, at a minute of the day, of a text or a photo
     */
    record Message(boolean own, int minute, String text, Image photo, Delivery delivery) {

        Message withDelivery(Delivery value) {
            return new Message(own, minute, text, photo, value);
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
        super("HEBI Support");
        var avatar = new Avatar("HEBI Support");
        avatar.setSize(Avatar.Size.SMALL);
        getTopAppBar().setTitleGraphic(avatar);
        getTopAppBar().setSubtitle("Online");
        list.getStyleClass().add("chat-list");
        list.setSelectionModel(null);
        list.setFocusModel(null);
        list.setCellFactory(view -> new ChatCell());
        var skin = new ScrollingListViewSkin<>(list);
        skin.setStackFromEnd(true);
        list.setSkin(skin);
        VBox.setVgrow(list, Priority.ALWAYS);
        content.getStyleClass().add("chat");
        composer.setOnSend(text -> send(new Message(true, NOW, text, null, Delivery.PENDING)));
        composer.setOnPhoto(() -> send(new Message(true, NOW, null, SamplePhotos.all().getFirst(), Delivery.PENDING)));
        messages.addAll(script());
        sync();
    }

    @Override
    public Node getContent() {
        return content;
    }

    @Override
    public boolean isFullScreen() {
        return true;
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
        rows.add(new Row(Kind.DAY, "Today", time(messages.getFirst().minute()), null, false, false, false));
        int receipt = -1;
        for (int i = 0; i < messages.size(); i++) {
            if (messages.get(i).own()) {
                receipt = messages.get(i).delivery() == Delivery.PENDING ? -1 : i;
            }
        }
        for (int i = 0; i < messages.size(); i++) {
            var message = messages.get(i);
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
        return previous.own() == next.own() && next.minute() - previous.minute() < RUN_MINUTES;
    }

    static String time(int minute) {
        return String.format(Locale.ROOT, "%d:%02d", minute / 60, minute % 60);
    }

    private static List<Message> script() {
        var photo = SamplePhotos.all().get(1);
        return List.of(
                you(9, 41, "Hi, the gripper on our 6-DoF arm stopped responding after I updated the firmware this morning."),
                you(9, 41, "The Arm modules are fine, only the Gripper is missing in Scope."),
                support(9, 43, "Hi, thanks for reaching out. Which module is the gripper? An X5-1?"),
                you(9, 44, "X5-1, serial number on the label ends in 0842."),
                support(9, 45, "Can you send a photo of the wiring at the end of the arm? Next to the gripper's power connector."),
                new Message(true, 9 * 60 + 47, null, photo, Delivery.READ),
                you(9, 47, "Here it is"),
                support(9, 49, "The connector is seated, good. The module has probably stayed at the old bootloader version. "
                        + "Its firmware is 2.4.1, the rest of the Arm is on 2.5.0."),
                support(9, 49, "Please power-cycle it, then in Scope select the X5-1 and press Update firmware. It takes about a minute."),
                you(9, 50, "Doing it now."),
                you(9, 54, "It's back. Temperature reads 31\u00A0°C and the gripper opens and closes again."),
                support(9, 55, "Great to hear! The X5 modules on the old firmware sometimes drop off the bus after a mixed update. "
                        + "2.5.0 on all modules avoids it."),
                you(9, 56, "Thanks, that was quick! 🎉"));
    }

    private static Message you(int hour, int minute, String text) {
        return new Message(true, hour * 60 + minute, text, null, Delivery.READ);
    }

    private static Message support(int hour, int minute, String text) {
        return new Message(false, hour * 60 + minute, text, null, Delivery.READ);
    }

    private static final String STYLESHEET = ChatPage.class.getResource("chat.css").toExternalForm();

    // the script's clock, a minute after its last message
    private static final int NOW = 9 * 60 + 57;
    private static final int RUN_MINUTES = 5;
    private static final String[] REPLIES = {"Anything else I can help with?",
            "Noted, I added it to your ticket.",
            "Glad the arm is running again. Have a good day! 👍"};

    private final List<Message> messages = new ArrayList<>();
    private final ListView<Row> list = new ListView<>();
    private final ChatComposer composer = new ChatComposer();
    private final VBox content = new VBox(list, composer);
    private boolean typing;
    private int replies;
    // delivered, read with Support typing, then Support's answer, again from the start for each message sent
    private final Timeline reply = new Timeline(
            new KeyFrame(Duration.millis(400), event -> deliver(Delivery.PENDING, Delivery.DELIVERED)),
            new KeyFrame(Duration.millis(1200), event -> {
                typing = true;
                deliver(Delivery.DELIVERED, Delivery.READ);
            }),
            new KeyFrame(Duration.millis(2700), event -> {
                typing = false;
                messages.add(new Message(false, NOW, REPLIES[replies++ % REPLIES.length], null, Delivery.READ));
                sync();
            }));

}
