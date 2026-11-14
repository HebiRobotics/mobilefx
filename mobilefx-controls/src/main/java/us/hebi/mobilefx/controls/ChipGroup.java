package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.ToggleGroup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * One of several values picked with FilterChips, Material's choice chips, which Material 3 folds into its filter chips:
 * at most one chip is on, a tap on another moves the choice there and a tap on the selected one keeps it. iOS has no
 * chips, a {@link SegmentedControl} or a menu is its answer to the same question. The chips go into the app's own
 * row, e.g. a FlowPane or a scrolling HBox, and start with the value null. A null value is a chip too, e.g. "All".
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
                // a bound value is the model's, a tapped chip goes back and still fires its action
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
     * The picked value, null at first. One outside the values selects no chip. Bound one way, a tap only fires the
     * chip's action, as the FilterChip.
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
