package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import us.hebi.mobilefx.controls.Carousel;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.WheelPicker;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Pan, taps, and pinch on a plot in a scrolling page, and pagers inside a pager, with each event logged
 *
 * @author Florian Enner
 * @since 04 Dec 2026
 */
final class GestureChecksPage {

    static Shell create() {
        var shell = new Shell();
        shell.addTab("Pan", Icons.CHECK, new Page("Pan", Page.createScrollPane(createPanRows())));
        shell.addTab("Pager", Icons.REFRESH, new Page("Pager", createPagers()));
        return shell;
    }

    // a plot, a wheel, and a joystick between enough rows to fling
    private static VBox createPanRows() {
        var rows = new VBox();
        rows.getChildren().addAll(createListItems("Above", 15));
        rows.getChildren().add(createPlot(200));
        var wheel = new WheelPicker<>(IntStream.range(0, 20).boxed().toList());
        wheel.selectedIndexProperty().addListener(obs -> Sampler.log("sampler: gesture wheel " + wheel.getSelectedItem()));
        rows.getChildren().addAll(wheel, createJoystick());
        rows.getChildren().addAll(createListItems("Below", 15));
        return rows;
    }

    private static List<Node> createListItems(String title, int count) {
        var items = new ArrayList<Node>();
        for (int i = 1; i <= count; i++) {
            items.add(new ListItem(title + " " + i));
        }
        return items;
    }

    // a bordered area with a dot that follows the pan, and a label below that shows the last event
    private static VBox createPlot(double height) {
        var dot = new Circle(6);
        dot.setStyle("-fx-fill: #E96E38;");
        dot.setLayoutX(40);
        dot.setLayoutY(height / 2);
        var plot = new Pane(dot);
        plot.setStyle("-fx-border-color: gray; -fx-border-width: 1;");
        plot.setMinHeight(height);
        plot.setPrefHeight(height);
        var last = new Label("No gesture yet");
        Gestures.installUnstyled(plot)
                .onTap(() -> show(last, "tap"))
                .onDoubleTap(at -> show(last, "doubleTap x=" + round(at.getX()) + " y=" + round(at.getY())))
                .onLongPress(at -> show(last, "longPress x=" + round(at.getX()) + " y=" + round(at.getY())))
                .onPan(pan -> {
                    dot.setLayoutX(Math.clamp(dot.getLayoutX() + pan.getDeltaX(), 0, plot.getWidth()));
                    dot.setLayoutY(Math.clamp(dot.getLayoutY() + pan.getDeltaY(), 0, plot.getHeight()));
                    show(last, "pan x=" + round(pan.getX()) + " y=" + round(pan.getY()) + " dx=" + round(pan.getDeltaX())
                            + " dy=" + round(pan.getDeltaY()) + (pan.isStart() ? " start" : "") + (pan.isEnd() ? " end" : ""));
                })
                .onPinch(pinch -> show(last, "pinch x=" + round(pinch.getX()) + " y=" + round(pinch.getY())
                        + " dx=" + round(pinch.getDeltaX()) + " dy=" + round(pinch.getDeltaY())
                        + " zoom=" + String.format("%.3f", pinch.getZoomFactor())
                        + (pinch.isStart() ? " start" : "") + (pinch.isEnd() ? " end" : "")));
        return new VBox(4, plot, last);
    }

    private static void show(Label last, String event) {
        last.setText(event);
        Sampler.log("sampler: gesture " + event);
    }

    private static String round(double value) {
        return String.format("%.1f", value);
    }

    // a joystick that logs the value at most four times a second while it is held
    private static StackPane createJoystick() {
        var joystick = new Joystick();
        long[] logged = {0};
        InvalidationListener moved = obs -> {
            if (System.nanoTime() - logged[0] > 250_000_000L) {
                logged[0] = System.nanoTime();
                Sampler.log("sampler: gesture joystick x=" + round(joystick.getX()) + " y=" + round(joystick.getY()));
            }
        };
        joystick.xProperty().addListener(moved);
        joystick.yProperty().addListener(moved);
        joystick.activeProperty().addListener(obs -> Sampler.log("sampler: gesture joystick active=" + joystick.isActive()));
        return new StackPane(joystick);
    }

    // a plot, an inner pager of colored pages, and a carousel, with the index of both pagers on top
    private static VBox createPagers() {
        var inner = new Pager(List.of(createColoredPage("Inner 1", "#E96E38"), createColoredPage("Inner 2", "#3878E9"), createColoredPage("Inner 3", "#38A85C")));
        var carousel = new Carousel(List.of(createColoredPage("Item 1", "#E96E38"), createColoredPage("Item 2", "#3878E9"),
                createColoredPage("Item 3", "#38A85C"), createColoredPage("Item 4", "#A838E9")));
        var outer = new Pager(List.of(new VBox(4, new Label("Page 1: plot"), createPlot(120)),
                new VBox(4, new Label("Page 2: inner pager"), inner, new StackPane(new PageIndicator(inner))),
                new VBox(4, new Label("Page 3: carousel"), carousel)));
        var index = new Label();
        InvalidationListener update = obs -> {
            index.setText("Outer " + (outer.getSelectedIndex() + 1) + ", inner " + (inner.getSelectedIndex() + 1));
            Sampler.log("sampler: gesture " + index.getText());
        };
        outer.selectedIndexProperty().addListener(update);
        inner.selectedIndexProperty().addListener(update);
        update.invalidated(null);
        return new VBox(8, index, outer, new StackPane(new PageIndicator(outer)));
    }

    private static StackPane createColoredPage(String text, String color) {
        var page = new StackPane(new Label(text));
        page.setPrefHeight(160);
        page.setStyle("-fx-background-color: " + color + ";");
        return page;
    }

    private GestureChecksPage() {
    }

}
