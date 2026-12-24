package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.ToggleGroup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * Lets users pick one of several values with FilterChips. At most one chip is selected. A tap on another chip selects
 * that chip instead, and a tap on the selected chip does not clear the selection.
 * <p>
 * The app adds the chips to a layout, such as a FlowPane or a scrolling HBox. The value is null at first. If null is
 * one of the values, it also gets a chip, such as "All".
 * <p>
 * Similar to the choice chips of Material, which are filter chips in Material 3. iOS has no chips and uses a
 * {@link SegmentedControl} or a menu for the same purpose.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ChipGroup<T> {

    public ChipGroup(List<T> values, Function<T, String> text) {
        this.values = Collections.unmodifiableList(new ArrayList<>(values));
        var chips = new ArrayList<FilterChip>(values.size());
        for (T value : this.values) {
            var chip = new FilterChip(text.apply(value));
            chip.setToggleGroup(toggleGroup);
            chips.add(chip);
        }
        this.chips = Collections.unmodifiableList(chips);
        // a tap on the selected chip does not clear the choice
        toggleGroup.selectedToggleProperty().addListener((obs, old, chip) -> {
            if (chip == null) {
                if (this.values.contains(value.get())) {
                    old.setSelected(true);
                }
            } else if (value.isBound()) {
                // a bound value belongs to the model. The tapped chip goes back and still fires its action.
                selectChip();
            } else {
                value.set(this.values.get(this.chips.indexOf(chip)));
            }
        });
        selectChip();
    }

    /**
     * The chips in the order of the values
     */
    public final List<FilterChip> getChips() {
        return chips;
    }

    /**
     * The selected value, null at first. No chip is selected if the value is not in the list. If the property is bound
     * unidirectionally, a tap only fires the action of the chip, like in a FilterChip.
     */
    public final ObjectProperty<T> valueProperty() {
        return value;
    }

    public final T getValue() {
        return value.get();
    }

    public final void setValue(T value) {
        this.value.set(value);
    }

    private void selectChip() {
        int index = values.indexOf(value.get());
        if (index >= 0) {
            chips.get(index).setSelected(true);
        } else {
            toggleGroup.selectToggle(null);
        }
    }

    private final List<T> values;
    private final List<FilterChip> chips;
    private final ToggleGroup toggleGroup = new ToggleGroup();
    private final ObjectProperty<T> value = new SimpleObjectProperty<>(this, "value") {
        @Override
        protected void invalidated() {
            selectChip();
        }
    };

}
