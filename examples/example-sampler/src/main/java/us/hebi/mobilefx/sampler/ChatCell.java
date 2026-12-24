package us.hebi.mobilefx.sampler;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Kind;
import us.hebi.mobilefx.sampler.ChatPage.Row;

import java.util.List;

/**
 * A row of the chat that shows a message in a bubble, the typing dots of Support, or a day. The last message of a run
 * has the tail. The time and the ticks are inside the bubble, and the receipt is below the last sent message. The
 * stylesheet decides which of these a platform shows (chat.css). Modeled after
 * TimelineCell in MatrixFX.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class ChatCell extends ListCell<Row> {

    ChatCell() {
        getStyleClass().add("chat-cell");
        // as wide as the list, because a long message would widen the cells and make the list scroll sideways
        setPrefWidth(0);

        day.getStyleClass().addAll("day", TextRole.CAPTION_1.getStyleClass());
        dayTime.getStyleClass().addAll("time", TextRole.CAPTION_1.getStyleClass());
        dayLine.getStyleClass().add("chat-day");
        dayLine.setAlignment(Pos.CENTER);

        photo.getStyleClass().add("photo");
        Gestures.installUnstyled(photo).onTap(() -> {
            if (getItem() != null && getItem().message() != null && getItem().message().photo() != null) {
                new PhotoViewer(List.of(getItem().message().photo())).show(photo);
            }
        });

        body.getStyleClass().addAll("body", TextRole.BODY.getStyleClass());
        body.setWrapText(true);
        for (int i = 0; i < 3; i++) {
            // a circle, because a region with opacity gets drawn offscreen
            var dot = new Circle(DOT_RADIUS);
            dot.getStyleClass().add("dot");
            dots.getChildren().add(dot);
            dotsMotion.getKeyFrames().addAll(
                    new KeyFrame(DOT_STEP.multiply(i), new KeyValue(dot.opacityProperty(), DOT_DIM)),
                    new KeyFrame(DOT_STEP.multiply(i + 2), new KeyValue(dot.opacityProperty(), 1)),
                    new KeyFrame(DOT_STEP.multiply(i + 4), new KeyValue(dot.opacityProperty(), DOT_DIM)));
        }
        dotsMotion.getKeyFrames().add(new KeyFrame(DOT_STEP.multiply(8)));
        dotsMotion.setCycleCount(Animation.INDEFINITE);
        dots.getStyleClass().add("typing-dots");

        time.getStyleClass().addAll("time", TextRole.CAPTION_1.getStyleClass());
        meta.getStyleClass().add("chat-meta");
        meta.setAlignment(Pos.CENTER_RIGHT);
        meta.setMaxWidth(Double.MAX_VALUE);
        bubble.getStyleClass().add("chat-bubble");
        tail.getStyleClass().add("tail");
        status.getStyleClass().addAll("status", TextRole.CAPTION_1.getStyleClass());
        // the stylesheet decides on which platform the time and the receipt show
        meta.managedProperty().bind(meta.visibleProperty());
        row.getStyleClass().add("chat-message");
    }

    @Override
    protected void updateItem(Row item, boolean empty) {
        super.updateItem(item, empty);
        setText(null);
        if (empty || item == null) {
            dotsMotion.stop();
            setGraphic(null);
            return;
        }
        if (item.kind() == Kind.DAY) {
            dotsMotion.stop();
            day.setText(item.text());
            dayTime.setText(item.time());
            setGraphic(dayLine);
            return;
        }
        var message = item.message();
        boolean typing = item.kind() == Kind.TYPING;
        boolean own = !typing && message.own();
        var delivery = own ? message.delivery() : null;
        row.pseudoClassStateChanged(OWN, own);
        row.pseudoClassStateChanged(GROUPED_ABOVE, !item.first());
        row.pseudoClassStateChanged(GROUPED_BELOW, !item.last());
        row.pseudoClassStateChanged(RUN_END, item.last());
        row.pseudoClassStateChanged(RECEIPT, item.receipt());
        row.pseudoClassStateChanged(TYPING, typing);
        row.pseudoClassStateChanged(PHOTO, !typing && message.photo() != null);
        row.pseudoClassStateChanged(PENDING, delivery == Delivery.PENDING);
        row.pseudoClassStateChanged(READ, delivery == Delivery.READ);

        Nodes.setShown(dots, typing);
        if (typing) {
            dotsMotion.play();
        } else {
            dotsMotion.stop();
        }
        boolean hasPhoto = !typing && message.photo() != null;
        Nodes.setShown(photo, hasPhoto);
        if (hasPhoto) {
            showPhoto(message);
        } else {
            photo.setImage(null);
        }
        Nodes.setShown(body, !typing && message.text() != null);
        body.setText(typing ? null : message.text());
        time.setText(typing ? null : ChatPage.formatTime(message.minute()));
        Nodes.setShown(clock, delivery == Delivery.PENDING);
        Nodes.setShown(ticks, delivery != null && delivery != Delivery.PENDING);
        status.setText(delivery == Delivery.READ ? "Read " + time.getText() : "Delivered");
        setGraphic(row);
    }

    // fits the photo into the maximum size and keeps the aspect ratio
    private void showPhoto(ChatPage.Message message) {
        var image = message.photo();
        double scale = Math.min(MAX_PHOTO / image.getWidth(), MAX_PHOTO / image.getHeight());
        double width = Math.round(image.getWidth() * scale);
        double height = Math.round(image.getHeight() * scale);
        photo.setMinSize(width, height);
        photo.setPrefSize(width, height);
        photo.setMaxSize(width, height);
        photo.setImage(image);
    }

    // Lays out the bubble within MAX_WIDTH of the width, with sent messages at the trailing side. The tail is at the
    // bottom corner toward the sender, and the receipt is below the bubble.
    private final class MessageRow extends Region {

        MessageRow() {
            getChildren().addAll(tail, bubble, status);
        }

        @Override
        public Orientation getContentBias() {
            return Orientation.HORIZONTAL;
        }

        @Override
        protected double computePrefWidth(double height) {
            return 0;
        }

        @Override
        protected double computePrefHeight(double width) {
            return layout(width, false);
        }

        @Override
        protected void layoutChildren() {
            layout(getWidth(), true);
        }

        // returns the height for the width, and also positions the children if place is true
        private double layout(double width, boolean place) {
            boolean own = getPseudoClassStates().contains(OWN);
            double top = snappedTopInset();
            double start = snappedLeftInset();
            double end = width - snappedRightInset();
            double room = Math.max(0, (end - start) * MAX_WIDTH);
            double bubbleWidth = Math.min(bubble.prefWidth(-1), room);
            double bubbleHeight = bubble.prefHeight(bubbleWidth);
            double bubbleX = own ? end - bubbleWidth : start;
            if (place) {
                bubble.resizeRelocate(bubbleX, top, bubbleWidth, bubbleHeight);
                double tailWidth = tail.prefWidth(-1);
                double tailHeight = tail.prefHeight(-1);
                double tailX = own ? bubbleX + bubbleWidth - tailWidth + TAIL_OUT : bubbleX - TAIL_OUT;
                tail.resizeRelocate(tailX, top + bubbleHeight - tailHeight, tailWidth, tailHeight);
            }
            double y = top + bubbleHeight;
            if (status.isVisible()) {
                double statusWidth = Math.min(status.prefWidth(-1), room);
                double statusHeight = status.prefHeight(statusWidth);
                if (place) {
                    status.resizeRelocate(own ? end - statusWidth : start, y, statusWidth, statusHeight);
                }
                y += statusHeight;
            }
            return y + snappedBottomInset();
        }

    }

    // the maximum width of a bubble relative to the row without the insets, like in the messengers
    private static final double MAX_WIDTH = 0.75;
    // [px] the longest side of a photo
    private static final double MAX_PHOTO = 240;
    // [px] how far the tail sticks out at the side of the bubble
    private static final double TAIL_OUT = 5;
    private static final Duration DOT_STEP = Duration.millis(150);
    private static final double DOT_DIM = 0.35;
    // [px] the radius of a typing dot
    private static final double DOT_RADIUS = 4;

    private static final PseudoClass OWN = PseudoClass.getPseudoClass("own");
    private static final PseudoClass GROUPED_ABOVE = PseudoClass.getPseudoClass("grouped-above");
    private static final PseudoClass GROUPED_BELOW = PseudoClass.getPseudoClass("grouped-below");
    private static final PseudoClass RUN_END = PseudoClass.getPseudoClass("run-end");
    private static final PseudoClass RECEIPT = PseudoClass.getPseudoClass("receipt");
    private static final PseudoClass TYPING = PseudoClass.getPseudoClass("typing");
    private static final PseudoClass PHOTO = PseudoClass.getPseudoClass("photo");
    private static final PseudoClass PENDING = PseudoClass.getPseudoClass("pending");
    private static final PseudoClass READ = PseudoClass.getPseudoClass("read");

    private final Label day = new Label();
    private final Label dayTime = new Label();
    private final HBox dayLine = new HBox(day, dayTime);
    private final ImageRegion photo = new ImageRegion();
    private final Label body = new Label();
    private final HBox dots = new HBox();
    private final Timeline dotsMotion = new Timeline();
    private final Label time = new Label();
    private final Node clock = Icons.SCHEDULE.create();
    private final Node ticks = Icons.DONE_ALL.create();
    private final HBox meta = new HBox(time, clock, ticks);
    private final VBox bubble = new VBox(photo, body, dots, meta);
    private final Region tail = new Region();
    private final Label status = new Label();
    private final MessageRow row = new MessageRow();

}
