package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.RangeSlider;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.joined;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Sliders and joysticks
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class SlidersPage {

    static Region create() {
        return joined(new ListSection("Sliders"), sliders(), new ListSection("Joystick"), joysticks());
    }

    // each slider under its value
    private static Region sliders() {
        var force = new Slider(0, 100, 75);
        force.setShowTickMarks(true);
        force.setMajorTickUnit(25);
        force.setSnapToTicks(true);
        var limits = new RangeSlider(-180, 180, -90, 120);
        var range = new ListItem("Range slider");
        range.setContent(limits);
        range.valueProperty().bind(Bindings.format("%.0f° to %.0f°", limits.lowProperty(), limits.highProperty()));
        return column(
                section("Continuous and discrete", "Slider"), ListItem.slider("Slider", new Slider(0, 100, 40), SlidersPage::percent),
                ListItem.slider("Slider with ticks", force, SlidersPage::percent),
                section("Range slider", "RangeSlider"), range,
                section("Vertical sliders", "Slider"), verticalSliders());
    }

    // three levels side by side, each above its value
    private static Region verticalSliders() {
        var levels = new HBox(32);
        levels.setPadding(new Insets(8, 16, 8, 16));
        for (var value : new double[]{30, 60, 85}) {
            var slider = new Slider(0, 100, value);
            slider.setOrientation(Orientation.VERTICAL);
            slider.setPrefHeight(180);
            var label = new Label();
            label.textProperty().bind(slider.valueProperty().map(v -> percent(v.doubleValue())));
            var level = new VBox(8, slider, label);
            level.setAlignment(Pos.CENTER);
            levels.getChildren().add(level);
        }
        return levels;
    }

    private static String percent(double value) {
        return String.format("%.0f %%", value);
    }

    // two thumbs at once, as a robot is driven, and a stick that comes up under the thumb anywhere in a card
    private static Region joysticks() {
        var drive = new Joystick();
        var steer = new Joystick();
        steer.setAxis(Joystick.Axis.HORIZONTAL);
        var large = new Joystick();
        large.getStyleClass().add(Styles.LARGE);
        // the large one wraps below on a phone
        var sticks = new FlowPane(24, 16, withValues(drive), withValues(steer), withValues(large));
        sticks.setAlignment(Pos.CENTER);
        var anywhere = new Joystick();
        anywhere.setDynamic(true);
        anywhere.setPrefHeight(200);
        var hint = new Label("Drag anywhere");
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        var area = new StackPane(hint, anywhere);
        area.getStyleClass().add("card");
        return column(
                section("Both axes, horizontal and large", "Joystick"), sticks,
                section("Dynamic in the card", "Joystick"), area, values(anywhere),
                section("Two joysticks over a view", "Joystick"), teleop());
    }

    // two thumbs over a view, held as a robot's deadman
    private static Region teleop() {
        var throttle = new Joystick();
        throttle.setAxis(Joystick.Axis.VERTICAL);
        var steer = new Joystick();
        steer.setAxis(Joystick.Axis.HORIZONTAL);
        var held = new Label();
        held.textProperty().bind(Bindings.when(throttle.activeProperty().or(steer.activeProperty()))
                .then("Active").otherwise("Joystick overlay"));
        StackPane.setAlignment(held, Pos.TOP_CENTER);
        StackPane.setAlignment(throttle, Pos.BOTTOM_LEFT);
        StackPane.setAlignment(steer, Pos.BOTTOM_RIGHT);
        var view = new StackPane(held, throttle, steer);
        view.setPadding(new Insets(16));
        view.setPrefHeight(220);
        view.setMinHeight(220);
        view.getStyleClass().add("joystick-area");
        view.getStylesheets().add(SamplerPages.STYLESHEET);
        var speed = new Label();
        speed.textProperty().bind(Bindings.format("Throttle %.2f", throttle.yProperty()));
        var turn = new Label();
        turn.textProperty().bind(Bindings.format("Steer %.2f", steer.xProperty()));
        for (Label value : new Label[]{speed, turn}) {
            value.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
        }
        var readout = new HBox(24, speed, turn);
        readout.setAlignment(Pos.CENTER);
        return new VBox(8, view, readout);
    }

    private static Node withValues(Joystick stick) {
        var column = new VBox(8, stick, values(stick));
        column.setAlignment(Pos.CENTER);
        return column;
    }

    private static Label values(Joystick stick) {
        var values = new Label();
        values.textProperty().bind(Bindings.format("x %.2f, y %.2f", stick.xProperty(), stick.yProperty()));
        values.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
        return values;
    }

    private SlidersPage() {
    }

}
