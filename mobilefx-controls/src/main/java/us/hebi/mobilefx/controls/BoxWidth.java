package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.Control;

import java.util.function.Function;

/**
 * The value of -mobile-width on a ComboBox and a ChoiceBox: how wide the closed box is, by default the platform's
 * (WIDEST on Android, SELECTED on iOS). An editable ComboBox is a text field and keeps its width on both platforms.
 * On a DatePicker that is not editable, SELECTED sizes it to its text and WIDEST to its field's width.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
enum BoxWidth {
    // the selected value and the arrow, as UIKit's pop-up button, which resizes with the selection
    SELECTED,
    // the widest item and the arrow, as Android's Spinner, which keeps its width
    WIDEST;

    /**
     * -mobile-width for a skin's CSS metadata, by default the value of the phone's system
     *
     * @param property the skin's own property, from {@link #property}, null once the control has another skin
     */
    static <C extends Control> CssMetaData<C, BoxWidth> metaData(Function<C, StyleableObjectProperty<BoxWidth>> property) {
        return Css.enumeration("-mobile-width", BoxWidth.class, DEFAULT, false, property);
    }

    /**
     * @param control measured again after a change
     */
    static StyleableObjectProperty<BoxWidth> property(Object skin, Control control, CssMetaData<? extends Styleable, BoxWidth> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData, skin, "width", DEFAULT) {
            @Override
            protected void invalidated() {
                control.requestLayout();
            }
        };
    }

    private static final BoxWidth DEFAULT = Motion.ANDROID ? WIDEST : SELECTED;

}
