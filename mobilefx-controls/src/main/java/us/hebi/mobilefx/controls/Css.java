package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * Creates the CSS metadata for the styleable properties of controls and skins. The property of a skin is null once the
 * control has a different skin.
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class Css {

    static <S extends Styleable> CssMetaData<S, Number> createSize(String name, double initial,
            Function<S, StyleableDoubleProperty> property) {
        return new CssMetaData<>(name, StyleConverter.getSizeConverter(), initial) {
            @Override
            public boolean isSettable(S styleable) {
                var value = property.apply(styleable);
                return value != null && !value.isBound();
            }

            @Override
            public StyleableProperty<Number> getStyleableProperty(S styleable) {
                var value = property.apply(styleable);
                return value != null ? value : Skins.createDetachedProperty(this);
            }
        };
    }

    static <S extends Styleable> CssMetaData<S, Boolean> createBoolean(String name, boolean initial,
            Function<S, StyleableBooleanProperty> property) {
        return new CssMetaData<>(name, StyleConverter.getBooleanConverter(), initial) {
            @Override
            public boolean isSettable(S styleable) {
                var value = property.apply(styleable);
                return value != null && !value.isBound();
            }

            @Override
            public StyleableProperty<Boolean> getStyleableProperty(S styleable) {
                var value = property.apply(styleable);
                return value != null ? value : Skins.createDetachedProperty(this);
            }
        };
    }

    static <S extends Styleable, E extends Enum<E>> CssMetaData<S, E> createEnum(String name, Class<E> type, E initial,
            boolean inherits, Function<S, StyleableObjectProperty<E>> property) {
        return new CssMetaData<>(name, StyleConverter.getEnumConverter(type), initial, inherits) {
            @Override
            public boolean isSettable(S styleable) {
                var value = property.apply(styleable);
                return value != null && !value.isBound();
            }

            @Override
            public StyleableProperty<E> getStyleableProperty(S styleable) {
                var value = property.apply(styleable);
                return value != null ? value : Skins.createDetachedProperty(this);
            }
        };
    }

    /**
     * @return an unmodifiable list with the metadata of the base class followed by the additional metadata
     */
    @SafeVarargs
    static List<CssMetaData<? extends Styleable, ?>> merge(List<CssMetaData<? extends Styleable, ?>> base,
            CssMetaData<? extends Styleable, ?>... own) {
        var list = new ArrayList<>(base);
        list.addAll(Arrays.asList(own));
        return Collections.unmodifiableList(list);
    }

    private Css() {
    }

}
