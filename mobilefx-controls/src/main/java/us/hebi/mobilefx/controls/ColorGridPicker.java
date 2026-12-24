package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.paint.Color;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Shows a grid of swatches to pick a color from. The first row has the grays from white to black, and the rows below
 * have the hues from dark to light.
 * <p>
 * Similar to the grid of UIColorPickerViewController in UIKit. Android has no built-in color picker, so the grid is the
 * same on both platforms.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ColorGridPicker extends Control {

    public ColorGridPicker() {
        getStyleClass().add("color-grid-picker");
    }

    /**
     * The picked color, null for none. A color that is not in the grid shows no selection.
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

    // the cells are square, so the height depends on the width
    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new ColorGridPickerSkin(this);
    }

    /* The swatch table, similar to UIColorPickerViewController, public for apps that show or label the same colors */

    /**
     * The swatches row by row, with {@link #COLUMNS} per row
     */
    public static final List<Color> SWATCHES;
    /**
     * What screen readers read for each swatch, a hue or gray with the lightness, such as "blue 30 %" in English
     */
    public static final List<String> SWATCH_NAMES;
    public static final int COLUMNS = 12;

    static {
        var swatches = new ArrayList<Color>();
        var names = new ArrayList<String>();
        // every 30 degrees from red
        String[] hues = {"red", "orange", "yellow", "lime", "green", "mint", "cyan", "azure", "blue", "violet", "magenta", "pink"};
        for (int column = 0; column < COLUMNS; column++) {
            double brightness = 1 - column / (COLUMNS - 1.0);
            swatches.add(Color.gray(brightness));
            names.add(column == 0 ? Messages.get("color.white") : column == COLUMNS - 1 ? Messages.get("color.black")
                    : Messages.format("color.swatch", Messages.get("color.gray"), Math.round(100 * brightness)));
        }
        for (int row = 1; row <= 9; row++) {
            double tone = row / 10.0;
            for (int column = 0; column < COLUMNS; column++) {
                // dark and saturated at the top, light and pale at the bottom
                swatches.add(Color.hsb(column * 360.0 / COLUMNS, Math.min(1, 2 * (1 - tone)), Math.min(1, 0.25 + 1.5 * tone)));
                names.add(Messages.format("color.swatch", Messages.get("color." + hues[column]), row * 10));
            }
        }
        SWATCHES = Collections.unmodifiableList(swatches);
        SWATCH_NAMES = Collections.unmodifiableList(names);
    }

    private final ObjectProperty<Color> value = new SimpleObjectProperty<>(this, "value");

}
