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
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.ChatPage.Delivery;
import us.hebi.mobilefx.sampler.ChatPage.Kind;
import us.hebi.mobilefx.sampler.ChatPage.Row;

import java.util.List;

/**
 * A row of the chat: a message in its bubble, with the tail of a run's last one, the time and ticks inside and the
 * receipt under the last own one, Support's typing dots, or the day's line. Which of them a platform shows is up to
 * chat.css, after MatrixFX's TimelineCell.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
final class ChatCell extends ListCell<Row> {

    ChatCell() {
        getStyleClass().add("chat-cell");
        // as wide as the list, a long message would widen the cells and scroll the list sideways
        setPrefWidth(0);

        day.getStyleClass().addAll("day", TextRole.CAPTION.getStyleClass());
        dayTime.getStyleClass().addAll("time", TextRole.CAPTION.getStyleClass());
        dayLine.getStyleClass().add("chat-day");
        dayLine.setAlignment(Pos.CENTER);

        photo.setPreserveRatio(false);
        photoClip.setArcWidth(PHOTO_RADIUS * 2);
        photoClip.setArcHeight(PHOTO_RADIUS * 2);
        photo.setClip(photoClip);
        photoBox.getStyleClass().add("photo");
        Gestures.area(photoBox).onTap(() -> {
            if (getItem() != null && getItem().message() != null && getItem().message().photo() != null) {
                new PhotoViewer(List.of(getItem().message().photo())).show(photoBox);
            }
        });

        body.getStyleClass().addAll("body", TextRole.BODY.getStyleClass());
        body.setWrapText(true);
        for (int i = 0; i < 3; i++) {
            var dot = new Region();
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

        time.getStyleClass().addAll("time", TextRole.CAPTION.getStyleClass());
        meta.getStyleClass().add("chat-meta");
        meta.setAlignment(Pos.CENTER_RIGHT);
        meta.setMaxWidth(Double.MAX_VALUE);
        bubble.getStyleClass().add("chat-bubble");
        tail.getStyleClass().add("tail");
        status.getStyleClass().addAll("status", TextRole.CAPTION.getStyleClass());
        // the stylesheet shows the time and the receipt by platform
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

        show(dots, typing);
        if (typing) {
            dotsMotion.play();
        } else {
            dotsMotion.stop();
        }
        boolean hasPhoto = !typing && message.photo() != null;
        show(photoBox, hasPhoto);
        if (hasPhoto) {
            showPhoto(message);
        } else {
            photo.setImage(null);
        }
        show(body, !typing && message.text() != null);
        body.setText(typing ? null : message.text());
        time.setText(typing ? null : ChatPage.time(message.minute()));
        show(clock, delivery == Delivery.PENDING);
        show(ticks, delivery != null && delivery != Delivery.PENDING);
        status.setText(delivery == Delivery.READ ? "Read " + time.getText() : "Delivered");
        setGraphic(row);
    }

    // the photo within the largest side, at its own aspect
    private void showPhoto(ChatPage.Message message) {
        var image = message.photo();
        double scale = Math.min(MAX_PHOTO / image.getWidth(), MAX_PHOTO / image.getHeight());
        double width = Math.round(image.getWidth() * scale);
        double height = Math.round(image.getHeight() * scale);
        photoBox.setMinSize(width, height);
        photoBox.setPrefSize(width, height);
        photoBox.setMaxSize(width, height);
        photo.setFitWidth(width);
        photo.setFitHeight(height);
        photoClip.setWidth(width);
        photoClip.setHeight(height);
        photo.setImage(image);
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    // Lays out the bubble at most most of the width, own messages at the trailing side, its tail at the bottom corner
    // towards its sender and the receipt below it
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

        // the height at the width, which a layout also places the children for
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

    // of the width that the row's insets leave, as the messengers' bubbles
    private static final double MAX_WIDTH = 0.75;
    // [px] a photo's largest side
    private static final double MAX_PHOTO = 240;
    // [px] as the photo bubble's radius in the stylesheet
    private static final double PHOTO_RADIUS = 18;
    // [px] how far the tail reaches out past the bubble's side
    private static final double TAIL_OUT = 5;
    private static final Duration DOT_STEP = Duration.millis(150);
    private static final double DOT_DIM = 0.35;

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
    private final ImageView photo = new ImageView();
    private final Rectangle photoClip = new Rectangle();
    private final StackPane photoBox = new StackPane(photo);
    private final Label body = new Label();
    private final HBox dots = new HBox();
    private final Timeline dotsMotion = new Timeline();
    private final Label time = new Label();
    private final Node clock = Icons.SCHEDULE.create();
    private final Node ticks = Icons.DONE_ALL.create();
    private final HBox meta = new HBox(time, clock, ticks);
    private final VBox bubble = new VBox(photoBox, body, dots, meta);
    private final Region tail = new Region();
    private final Label status = new Label();
    private final MessageRow row = new MessageRow();

}
