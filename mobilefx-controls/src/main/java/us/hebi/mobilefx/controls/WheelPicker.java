package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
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
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Collection;

/**
 * A column of values on a wheel that users can spin with a finger. The selection changes when the wheel comes to rest
 * on a row. The wheel ends at the first and the last row unless it wraps around. Several wheels side by side can be
 * used as a picker for a time or a date.
 * <p>
 * Screen readers see a spinner that reads the selected row and turns the wheel by one row at a time.
 * <p>
 * Similar to UIPickerView in UIKit. On Android the wheel looks similar, but it moves like a NumberPicker.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("items")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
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
     * The index of the row in the middle when the wheel is at rest, or -1 without items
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
     * Converts an item to the text of the row. The default is toString.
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

    /**
     * Whether the wheel is endless, so that the first row follows the last one. The default is false. Similar to the
     * hours and minutes of UIDatePicker, and to NumberPicker.
     */
    public final BooleanProperty wrapAroundProperty() {
        return wrapAround;
    }

    public final boolean isWrapAround() {
        return wrapAround.get();
    }

    public final void setWrapAround(boolean value) {
        wrapAround.set(value);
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
                    int index = getSelectedIndex() + (action == AccessibleAction.INCREMENT ? 1 : -1);
                    if (isWrapAround()) {
                        turnCount.set(turnCount.get() + Math.floorDiv(index, items.size()));
                    }
                    setSelectedIndex(isWrapAround() ? Math.floorMod(index, items.size()) : Math.max(0, Math.min(items.size() - 1, index)));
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
    private final BooleanProperty wrapAround = new SimpleBooleanProperty(this, "wrapAround");
    // How often a finger, a fling, or a step turned an endless wheel from the last row to the first one, minus the
    // turns back. For pickers where one wheel changes another. A selection set from outside does not count.
    final IntegerProperty turnCount = new SimpleIntegerProperty(this, "turnCount");
    // How often the wheel came to rest on a row, even if that row was already selected. For pickers that wait for the
    // wheel.
    final IntegerProperty restCount = new SimpleIntegerProperty(this, "restCount");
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
