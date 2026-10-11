package us.hebi.graalvm.mobile.controls;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Spinner;
import javafx.scene.control.skin.SpinnerSkin;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Spinner's own skin laid out as a UIStepper: the value at the start, the decrement and increment
 * buttons side by side at the end, sized by the theme. Pressing, holding and keys work as in
 * SpinnerSkin. The spinner gets :editable while its value can be typed.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Spinner.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class StepperSkin<T> extends SpinnerSkin<T> {

    public StepperSkin(Spinner<T> control) {
        super(control);
        increment = part("increment-arrow-button");
        decrement = part("decrement-arrow-button");
        control.pseudoClassStateChanged(EDITABLE, control.isEditable());
        registerChangeListener(control.editableProperty(), obs -> control.pseudoClassStateChanged(EDITABLE, control.isEditable()));
    }

    @Override
    public void dispose() {
        getSkinnable().pseudoClassStateChanged(EDITABLE, false);
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + getSkinnable().getEditor().prefWidth(-1) + GAP + width(decrement) + width(increment) + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double buttons = Math.max(height(decrement), height(increment));
        return topInset + Math.max(getSkinnable().getEditor().prefHeight(-1), buttons) + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double decrementWidth = snapSizeX(width(decrement));
        double incrementWidth = snapSizeX(width(increment));
        double buttonHeight = snapSizeY(Math.max(height(decrement), height(increment)));
        double buttonY = snapPositionY(y + (height - buttonHeight) / 2);
        double buttonsX = x + width - decrementWidth - incrementWidth;
        getSkinnable().getEditor().resizeRelocate(x, y, Math.max(0, buttonsX - GAP - x), height);
        decrement.resizeRelocate(snapPositionX(buttonsX), buttonY, decrementWidth, buttonHeight);
        increment.resizeRelocate(snapPositionX(buttonsX + decrementWidth), buttonY, incrementWidth, buttonHeight);
    }

    private Region part(String styleClass) {
        for (Node child : getChildren()) {
            if (child instanceof Region region && region.getStyleClass().contains(styleClass)) {
                return region;
            }
        }
        throw new IllegalStateException("SpinnerSkin has no ." + styleClass);
    }

    // the themes size the parts with min and max, which a pref size alone ignores
    private static double width(Region part) {
        return Math.max(part.minWidth(-1), Math.min(part.prefWidth(-1), part.maxWidth(-1)));
    }

    private static double height(Region part) {
        return Math.max(part.minHeight(-1), Math.min(part.prefHeight(-1), part.maxHeight(-1)));
    }

    private final Region increment;
    private final Region decrement;

    private static final double GAP = 12;
    private static final PseudoClass EDITABLE = PseudoClass.getPseudoClass("editable");

}
