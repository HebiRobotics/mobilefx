package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * The rows ("item") of a {@link WheelPicker} on a wheel, which shrink and fade away from the middle,
 * over a band ("selection") that marks the row at rest. A drag moves the wheel with the finger, a
 * release keeps going for the distance UIScrollView's deceleration would cover and springs onto the
 * nearest row, a tap on a row turns to it. The rows are as tall as the theme makes an item.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = WheelPicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class WheelPickerSkin<T> extends MotionSkin<WheelPicker<T>> {

    public WheelPickerSkin(WheelPicker<T> control) {
        super(control);
        selection.getStyleClass().add("selection");
        selection.setMouseTransparent(true);
        var clip = new Rectangle();
        clip.widthProperty().bind(control.widthProperty());
        clip.heightProperty().bind(control.heightProperty());
        control.setClip(clip);
        Scrolling.leaveAlone(control, Orientation.VERTICAL);
        rebuild();
        registerListChangeListener(control.getItems(), change -> rebuild());
        registerChangeListener(control.converterProperty(), obs -> rebuild());
        registerChangeListener(control.selectedIndexProperty(), obs -> {
            if (!settling && control.getSelectedIndex() >= 0) {
                turnTo(control.getSelectedIndex(), 0, false);
            }
        });
        control.addEventHandler(MouseEvent.ANY, onMouse);
        control.addEventHandler(ScrollEvent.SCROLL, onScroll);
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
    }

    @Override
    public void dispose() {
        offset.stop();
        getSkinnable().removeEventHandler(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventHandler(ScrollEvent.SCROLL, onScroll);
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().setClip(null);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Label row : rows) {
            width = Math.max(width, row.prefWidth(-1));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + VISIBLE_ROWS * rowHeight() + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        this.x = x;
        this.width = width;
        centerY = y + height / 2;
        double rowHeight = rowHeight();
        selection.resizeRelocate(x, snapPositionY(centerY - rowHeight / 2), width, snapSizeY(rowHeight));
        placeRows(offset.getValue());
    }

    // each row at its angle on the wheel, flattened and faded towards the edges
    private void placeRows(double at) {
        double rowHeight = rowHeight();
        double radius = rowHeight / ROW_ANGLE;
        for (int i = 0; i < rows.size(); i++) {
            Label row = rows.get(i);
            double angle = (i - at) * ROW_ANGLE;
            boolean visible = Math.abs(angle) < Math.PI / 2;
            row.setVisible(visible);
            if (!visible) {
                continue;
            }
            row.resizeRelocate(x, snapPositionY(centerY + radius * Math.sin(angle) - rowHeight / 2), width, rowHeight);
            row.setScaleY(Math.cos(angle));
            row.setOpacity(Math.max(0, 1 - Math.abs(angle) / (Math.PI / 2)));
        }
    }

    private double rowHeight() {
        return rows.isEmpty() ? 32 : Math.max(1, rows.get(0).prefHeight(-1));
    }

    private void rebuild() {
        var control = getSkinnable();
        rows.clear();
        for (T item : control.getItems()) {
            var row = new Label(control.getConverter().toString(item));
            row.getStyleClass().add("item");
            row.setMaxWidth(Double.MAX_VALUE);
            rows.add(row);
        }
        var children = new ArrayList<Node>();
        children.add(selection);
        children.addAll(rows);
        getChildren().setAll(children);
        // fewer items than before keep the selection on the last one
        int index = control.getSelectedIndex();
        if (index >= rows.size() || index < 0 && !rows.isEmpty()) {
            select(rows.isEmpty() ? -1 : (int) clamp(index));
        }
        target = Math.max(0, control.getSelectedIndex());
        offset.set(target);
        control.requestLayout();
    }

    private void handle(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || rows.isEmpty()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            offset.set(offset.getValue());
            pressY = lastY = event.getY();
            pressOffset = offset.getValue();
            lastNanos = System.nanoTime();
            velocity = 0;
            dragged = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            if (Math.abs(event.getY() - pressY) > Gestures.TOUCH_SLOP) {
                dragged = true;
            }
            long now = System.nanoTime();
            double seconds = (now - lastNanos) / 1e9;
            if (seconds > 0) {
                // rows per second, smoothed over the last few events
                double sample = -(event.getY() - lastY) / rowHeight() / seconds;
                velocity = 0.6 * sample + 0.4 * velocity;
            }
            lastY = event.getY();
            lastNanos = now;
            offset.set(clamp(pressOffset - (event.getY() - pressY) / rowHeight()));
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED) {
            if (!dragged) {
                // a tap turns the tapped row into the middle
                double row = offset.getValue() + (event.getY() - centerY) / rowHeight();
                settle(Math.round(row), 0);
            } else {
                double still = (System.nanoTime() - lastNanos) / 1e9;
                double release = still > STILL_SECONDS ? 0 : velocity;
                settle(Math.round(offset.getValue() + release * DECELERATION_SECONDS), release);
            }
        }
    }

    private void handle(ScrollEvent event) {
        if (event.getDeltaY() != 0 && !rows.isEmpty()) {
            settle(target + (event.getDeltaY() < 0 ? 1 : -1), 0);
            event.consume();
        }
    }

    private void handle(KeyEvent event) {
        switch (event.getCode()) {
            case UP -> settle(target - 1, 0);
            case DOWN -> settle(target + 1, 0);
            default -> {
                return;
            }
        }
        event.consume();
    }

    // springs onto the row and selects it once there
    private void settle(double row, double velocity) {
        turnTo((int) clamp(row), velocity, true);
    }

    private void turnTo(int row, double velocity, boolean selectAtRest) {
        target = row;
        offset.setOnFinished(selectAtRest ? event -> select(row) : null);
        if (isAnimated()) {
            offset.animateTo(Motion.WHEEL, row, velocity);
        }
        if (offset.getStatus() != Animation.Status.RUNNING) {
            offset.set(row);
            if (selectAtRest) {
                select(row);
            }
        }
    }

    private void select(int row) {
        settling = true;
        getSkinnable().setSelectedIndex(row);
        settling = false;
    }

    private double clamp(double row) {
        return Math.max(0, Math.min(rows.size() - 1, row));
    }

    private final Region selection = new Region();
    private final List<Label> rows = new ArrayList<>();
    private final SpringTransition offset = new SpringTransition(PRECISION, this::placeRows);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<ScrollEvent> onScroll = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    private boolean settling;
    // the row the wheel is on or on its way to
    private int target;
    private boolean dragged;
    private double pressY;
    private double pressOffset;
    private double lastY;
    private long lastNanos;
    private double velocity;
    private double x;
    private double width;
    private double centerY;

    // rows above and below the middle that show, and the angle between two rows on the wheel
    private static final int VISIBLE_ROWS = 7;
    private static final double ROW_ANGLE = Math.PI / 9;
    // UIScrollView's deceleration time constant, measured on iOS (motion-reference.md), a fling travels v * tau
    private static final double DECELERATION_SECONDS = 0.4995;
    // a finger that held still this long before lifting lets go without velocity
    private static final double STILL_SECONDS = 0.1;
    // of the offset in rows
    private static final double PRECISION = 0.002;

}
