package us.hebi.mobile.ui.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.scene.control.Control;

import java.util.function.Function;

/**
 * The value of -mobile-width on a ComboBox and a ChoiceBox: how wide the closed box is, by default the
 * platform's (WIDEST on Android, SELECTED on iOS). An editable ComboBox is a text field and keeps its width
 * on both platforms. On a DatePicker that is not editable SELECTED is its text, WIDEST its field's width.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public enum BoxWidth {
    // the selected value and the arrow, UIKit's pop-up button, which resizes with the selection
    SELECTED,
    // the widest item and the arrow, Android's Spinner, which keeps its width
    WIDEST;

    /**
     * -mobile-width for a skin's CSS metadata, by default the phone's system's
     *
     * @param property the skin's own property, from {@link #property}, null once the control has another skin
     */
    static <C extends Control> CssMetaData<C, BoxWidth> metaData(Function<C, StyleableObjectProperty<BoxWidth>> property) {
        return new CssMetaData<>("-mobile-width", StyleConverter.getEnumConverter(BoxWidth.class), DEFAULT) {
            @Override
            public boolean isSettable(C control) {
                var width = property.apply(control);
                return width != null && !width.isBound();
            }

            @Override
            public StyleableProperty<BoxWidth> getStyleableProperty(C control) {
                var width = property.apply(control);
                return width != null ? width : Skins.detached(this);
            }
        };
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
