package us.hebi.graalvm.mobile.controls;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.util.StringConverter;

import java.util.Collection;

/**
 * One column of values on a wheel that a finger spins and that settles on a row, like UIPickerView's,
 * on both platforms ({@link WheelPickerSkin}). The selection changes when the wheel comes to rest.
 * Several side by side make a time or date picker. A screen reader sees a spinner that says the
 * selected row and turns it a row at a time.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class WheelPicker<T> extends Control {

    public WheelPicker() {
        getStyleClass().add("wheel-picker");
        // the arrow keys turn it
        setFocusTraversable(true);
        setAccessibleRole(AccessibleRole.SPINNER);
        selectedIndex.addListener(obs -> notifyAccessibleAttributeChanged(AccessibleAttribute.VALUE_STRING));
    }

    public WheelPicker(Collection<T> items) {
        this();
        this.items.setAll(items);
        if (!items.isEmpty()) {
            setSelectedIndex(0);
        }
    }

    public final ObservableList<T> getItems() {
        return items;
    }

    /**
     * The index of the row at rest in the middle, -1 without items
     */
    public final IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    public final void setSelectedIndex(int value) {
        selectedIndex.set(value);
    }

    public final T getSelectedItem() {
        int index = getSelectedIndex();
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    /**
     * The text of a row, toString by default
     */
    public final ObjectProperty<StringConverter<T>> converterProperty() {
        return converter;
    }

    public final StringConverter<T> getConverter() {
        return converter.get();
    }

    public final void setConverter(StringConverter<T> value) {
        converter.set(value);
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.VALUE_STRING) {
            int index = getSelectedIndex();
            return index >= 0 && index < items.size() ? getConverter().toString(items.get(index)) : "";
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        switch (action) {
            case INCREMENT, DECREMENT -> {
                if (!items.isEmpty()) {
                    int step = action == AccessibleAction.INCREMENT ? 1 : -1;
                    setSelectedIndex(Math.max(0, Math.min(items.size() - 1, getSelectedIndex() + step)));
                }
            }
            default -> super.executeAccessibleAction(action, parameters);
        }
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new WheelPickerSkin<>(this);
    }

    private final ObservableList<T> items = FXCollections.observableArrayList();
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", -1);
    private final ObjectProperty<StringConverter<T>> converter = new SimpleObjectProperty<>(this, "converter", new StringConverter<>() {
        @Override
        public String toString(T item) {
            return item == null ? "" : item.toString();
        }

        @Override
        public T fromString(String text) {
            throw new UnsupportedOperationException();
        }
    });

}
