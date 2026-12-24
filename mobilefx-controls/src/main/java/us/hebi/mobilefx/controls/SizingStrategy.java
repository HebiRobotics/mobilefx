package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.Control;

import java.util.function.Function;

/**
 * The values of -mobile-sizing-strategy, which sets the width of the closed box of a ComboBox or a ChoiceBox. The default is
 * WIDEST on Android and SELECTED on iOS. An editable ComboBox is a text field and always keeps the same width.
 * <p>
 * For a DatePicker that is not editable, SELECTED uses the width of the text and WIDEST the width of the text field.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
enum SizingStrategy {
    // as wide as the selected value and the arrow, so the width changes with the selection, as for a pop-up button in
    // UIKit
    SELECTED,
    // as wide as the widest item and the arrow, so the width stays the same, as for a Spinner on Android
    WIDEST;

    /**
     * Creates the CSS metadata of -mobile-sizing-strategy for a skin. The default depends on the platform.
     *
     * @param property returns the property of the skin created by {@link #createProperty}, or null once the control has
     * another skin
     */
    static <C extends Control> CssMetaData<C, SizingStrategy> createMetaData(Function<C, StyleableObjectProperty<SizingStrategy>> property) {
        return Css.createEnum("-mobile-sizing-strategy", SizingStrategy.class, DEFAULT, false, property);
    }

    /**
     * @param control gets a new layout after a change
     */
    static StyleableObjectProperty<SizingStrategy> createProperty(Object skin, Control control, CssMetaData<? extends Styleable, SizingStrategy> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData, skin, "sizingStrategy", DEFAULT) {
            @Override
            protected void invalidated() {
                control.requestLayout();
            }
        };
    }

    private static final SizingStrategy DEFAULT = Motion.ANDROID ? WIDEST : SELECTED;

}
