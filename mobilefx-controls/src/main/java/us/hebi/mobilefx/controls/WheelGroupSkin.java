package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows {@link WheelPicker}s side by side in the middle of the control, with a shared band ("selection") across all of
 * them like the wheels of UIDatePicker. The stylesheet hides the band of each wheel. The shared band has the height of
 * a row, and the background insets extend it past the row, same as in a single wheel.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
abstract class WheelGroupSkin<C extends Control> extends SkinBase<C> {

    WheelGroupSkin(C control) {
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
        return leftInset + computeWheelsWidth() + rightInset;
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
        double bandHeight = snapSizeY(WheelPickerSkin.computeRowHeight(wheels));
        band.resizeRelocate(x, snapPositionY(y + (height - bandHeight) / 2), width, bandHeight);
        double[] widths = computeWheelWidths(width);
        double left = x + Math.max(0, width - computeWheelsWidth()) / 2;
        for (int i = 0; i < wheels.size(); i++) {
            wheels.get(i).resizeRelocate(snapPositionX(left), y, snapSizeX(widths[i]), height);
            left += widths[i];
        }
    }

    // If the picker is too narrow, all wheels lose side padding first. After that only the widest wheel gets narrower,
    // so a long month name gets shortened while the day and the year keep their digits.
    private double[] computeWheelWidths(double width) {
        int count = wheels.size();
        double[] widths = new double[count];
        double total = computeWheelsWidth();
        double least = 0;
        int widest = 0;
        for (int i = 0; i < count; i++) {
            widths[i] = wheels.get(i).minWidth(-1);
            least += widths[i];
            if (widths[i] > widths[widest]) {
                widest = i;
            }
        }
        if (total <= width) {
            for (int i = 0; i < count; i++) {
                widths[i] = wheels.get(i).prefWidth(-1);
            }
        } else if (least <= width) {
            double share = (width - least) / (total - least);
            for (int i = 0; i < count; i++) {
                widths[i] += (wheels.get(i).prefWidth(-1) - widths[i]) * share;
            }
        } else if (count > 0) {
            widths[widest] = Math.max(0, widths[widest] - (least - width));
        }
        return widths;
    }

    private double computeWheelsWidth() {
        double width = 0;
        for (var wheel : wheels) {
            width += wheel.prefWidth(-1);
        }
        return width;
    }

    private final Region band = new Region();
    private final List<WheelPicker<?>> wheels = new ArrayList<>();

}
