package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows the swatches ("swatch") of a {@link ColorGridPicker} in square cells that are as wide as the control allows. A
 * tap picks a swatch, and the picked swatch is :selected.
 * <p>
 * The background of a swatch is the color. Everything else, such as the ring of the selection, is a border from the
 * theme. A separate part ("outline") behind the swatches is as large as the grid, so the theme can draw a line around
 * it. Screen readers see the swatches as radio buttons with the names from {@link ColorGridPicker#SWATCH_NAMES}.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ColorGridPicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class ColorGridPickerSkin extends SkinBase<ColorGridPicker> {

    public ColorGridPickerSkin(ColorGridPicker control) {
        super(control);
        for (int i = 0; i < ColorGridPicker.SWATCHES.size(); i++) {
            var color = ColorGridPicker.SWATCHES.get(i);
            var swatch = new Region() {
                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    if (attribute == AccessibleAttribute.SELECTED) {
                        return getPseudoClassStates().contains(SELECTED);
                    }
                    return super.queryAccessibleAttribute(attribute, parameters);
                }

                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    if (!Gestures.fire(this, action)) {
                        super.executeAccessibleAction(action, parameters);
                    }
                }
            };
            swatch.getStyleClass().add("swatch");
            swatch.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
            swatch.setAccessibleText(ColorGridPicker.SWATCH_NAMES.get(i));
            swatch.setBackground(Background.fill(color));
            Gestures.install(swatch).onTap(() -> control.setValue(color));
            swatches.add(swatch);
        }
        outline.getStyleClass().add("outline");
        outline.setMouseTransparent(true);
        getChildren().add(outline);
        getChildren().addAll(swatches);
        registerChangeListener(control.valueProperty(), obs -> updateSelection());
        updateSelection();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + ColorGridPicker.COLUMNS * swatches.get(0).prefWidth(-1) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double cell = width < 0 ? swatches.get(0).prefHeight(-1) : (width - leftInset - rightInset) / ColorGridPicker.COLUMNS;
        return topInset + getRowCount() * cell + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double cell = Math.min(width / ColorGridPicker.COLUMNS, height / getRowCount());
        outline.resizeRelocate(snapPositionX(x), snapPositionY(y),
                snapPositionX(x + ColorGridPicker.COLUMNS * cell) - snapPositionX(x), snapPositionY(y + getRowCount() * cell) - snapPositionY(y));
        for (int i = 0; i < swatches.size(); i++) {
            double left = snapPositionX(x + (i % ColorGridPicker.COLUMNS) * cell);
            double top = snapPositionY(y + (i / ColorGridPicker.COLUMNS) * cell);
            double right = snapPositionX(x + (i % ColorGridPicker.COLUMNS + 1) * cell);
            double bottom = snapPositionY(y + (i / ColorGridPicker.COLUMNS + 1) * cell);
            swatches.get(i).resizeRelocate(left, top, right - left, bottom - top);
        }
    }

    private int getRowCount() {
        return (swatches.size() + ColorGridPicker.COLUMNS - 1) / ColorGridPicker.COLUMNS;
    }

    private void updateSelection() {
        var value = getSkinnable().getValue();
        for (int i = 0; i < swatches.size(); i++) {
            var swatch = swatches.get(i);
            boolean selected = value != null && toRgb(ColorGridPicker.SWATCHES.get(i)) == toRgb(value);
            if (swatch.getPseudoClassStates().contains(SELECTED) != selected) {
                swatch.pseudoClassStateChanged(SELECTED, selected);
                swatch.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            }
        }
    }

    // at 8 bit per channel, so a color stored as #rrggbb finds its swatch again
    private static int toRgb(Color color) {
        return (int) Math.round(color.getRed() * 255) << 16 | (int) Math.round(color.getGreen() * 255) << 8
                | (int) Math.round(color.getBlue() * 255);
    }

    private final List<Region> swatches = new ArrayList<>();
    private final Region outline = new Region();

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
