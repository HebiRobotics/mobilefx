package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link WheelPicker}s side by side in the middle of the control under one band ("selection") across
 * them all, like UIDatePicker's wheels. The stylesheet hides the band of each wheel and makes this
 * one as tall as a row.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
abstract class WheelsSkin<C extends Control> extends SkinBase<C> {

    WheelsSkin(C control) {
        super(control);
        band.getStyleClass().add("selection");
        band.setMouseTransparent(true);
    }

    final void setWheels(List<WheelPicker<?>> wheels) {
        this.wheels.clear();
        this.wheels.addAll(wheels);
        var children = new ArrayList<Node>();
        children.add(band);
        children.addAll(wheels);
        getChildren().setAll(children);
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + wheelsWidth() + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (var wheel : wheels) {
            height = Math.max(height, wheel.prefHeight(-1));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double rowHeight = snapSizeY(band.prefHeight(-1));
        band.resizeRelocate(x, snapPositionY(y + (height - rowHeight) / 2), width, rowHeight);
        double total = wheelsWidth();
        double scale = total > width ? width / total : 1;
        double left = x + Math.max(0, width - total) / 2;
        for (var wheel : wheels) {
            double wheelWidth = wheel.prefWidth(-1) * scale;
            wheel.resizeRelocate(snapPositionX(left), y, snapSizeX(wheelWidth), height);
            left += wheelWidth;
        }
    }

    private double wheelsWidth() {
        double width = 0;
        for (var wheel : wheels) {
            width += wheel.prefWidth(-1);
        }
        return width;
    }

    private final Region band = new Region();
    private final List<WheelPicker<?>> wheels = new ArrayList<>();

}
