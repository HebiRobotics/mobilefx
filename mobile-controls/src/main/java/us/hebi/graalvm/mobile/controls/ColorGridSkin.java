package us.hebi.graalvm.mobile.controls;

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
 * The swatches ("swatch") of a {@link ColorGrid} in square cells as wide as the control allows, the
 * picked one :selected, over a part as large as all of them ("outline") for the theme's line around
 * the grid. A tap picks a swatch. The swatch's fill is its colour, everything else of
 * it, e.g. the ring of the selection, comes from the theme as a border. A screen reader sees the
 * swatches as radio buttons with their {@link ColorGrid#SWATCH_NAMES}.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ColorGrid.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ColorGridSkin extends SkinBase<ColorGrid> {

    public ColorGridSkin(ColorGrid control) {
        super(control);
        for (int i = 0; i < ColorGrid.SWATCHES.size(); i++) {
            var color = ColorGrid.SWATCHES.get(i);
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
            swatch.setAccessibleText(ColorGrid.SWATCH_NAMES.get(i));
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
        return leftInset + ColorGrid.COLUMNS * swatches.get(0).prefWidth(-1) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double cell = width < 0 ? swatches.get(0).prefHeight(-1) : (width - leftInset - rightInset) / ColorGrid.COLUMNS;
        return topInset + rows() * cell + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double cell = Math.min(width / ColorGrid.COLUMNS, height / rows());
        outline.resizeRelocate(snapPositionX(x), snapPositionY(y),
                snapPositionX(x + ColorGrid.COLUMNS * cell) - snapPositionX(x), snapPositionY(y + rows() * cell) - snapPositionY(y));
        for (int i = 0; i < swatches.size(); i++) {
            double left = snapPositionX(x + (i % ColorGrid.COLUMNS) * cell);
            double top = snapPositionY(y + (i / ColorGrid.COLUMNS) * cell);
            double right = snapPositionX(x + (i % ColorGrid.COLUMNS + 1) * cell);
            double bottom = snapPositionY(y + (i / ColorGrid.COLUMNS + 1) * cell);
            swatches.get(i).resizeRelocate(left, top, right - left, bottom - top);
        }
    }

    private int rows() {
        return (swatches.size() + ColorGrid.COLUMNS - 1) / ColorGrid.COLUMNS;
    }

    private void updateSelection() {
        var value = getSkinnable().getValue();
        for (int i = 0; i < swatches.size(); i++) {
            var swatch = swatches.get(i);
            boolean selected = value != null && rgb(ColorGrid.SWATCHES.get(i)) == rgb(value);
            if (swatch.getPseudoClassStates().contains(SELECTED) != selected) {
                swatch.pseudoClassStateChanged(SELECTED, selected);
                swatch.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            }
        }
    }

    // at 8 bit per channel, so a colour stored as #rrggbb finds its swatch again
    private static int rgb(Color color) {
        return (int) Math.round(color.getRed() * 255) << 16 | (int) Math.round(color.getGreen() * 255) << 8
                | (int) Math.round(color.getBlue() * 255);
    }

    private final List<Region> swatches = new ArrayList<>();
    private final Region outline = new Region();

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
