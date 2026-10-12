package us.hebi.graalvm.mobile.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A colour picked from a grid of swatches, like the grid of UIColorPickerViewController, on both
 * platforms ({@link ColorGridSkin}): a row of grays from white to black over the hues from dark to light.
 * Android has no colour picker of its own.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ColorGrid extends Control {

    public ColorGrid() {
        getStyleClass().add("color-grid");
    }

    /**
     * The picked colour, null for none. A colour that is not a swatch shows no selection.
     */
    public final ObjectProperty<Color> valueProperty() {
        return value;
    }

    public final Color getValue() {
        return value.get();
    }

    public final void setValue(Color color) {
        value.set(color);
    }

    // square cells, as tall as the width makes them
    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new ColorGridSkin(this);
    }

    /**
     * The swatches row by row, {@link #COLUMNS} per row
     */
    public static final List<Color> SWATCHES;
    public static final int COLUMNS = 12;

    static {
        var swatches = new ArrayList<Color>();
        for (int column = 0; column < COLUMNS; column++) {
            swatches.add(Color.gray(1 - column / (COLUMNS - 1.0)));
        }
        for (int row = 1; row <= 9; row++) {
            double tone = row / 10.0;
            for (int column = 0; column < COLUMNS; column++) {
                // dark and saturated at the top, light and pale at the bottom
                swatches.add(Color.hsb(column * 360.0 / COLUMNS, Math.min(1, 2 * (1 - tone)), Math.min(1, 0.25 + 1.5 * tone)));
            }
        }
        SWATCHES = Collections.unmodifiableList(swatches);
    }

    private final ObjectProperty<Color> value = new SimpleObjectProperty<>(this, "value");

}
