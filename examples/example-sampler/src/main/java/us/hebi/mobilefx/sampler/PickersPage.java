package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.ColorGridPicker;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.WheelPicker;

import java.util.stream.IntStream;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;
import static us.hebi.mobilefx.sampler.Samples.OPEN;

/**
 * Combo boxes, choice boxes, spinners, wheels, and colors, and the checks for their popups
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class PickersPage {

    static Region create() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        combo.getSelectionModel().select(1);
        // a list with more items than the ten visible rows, for dragging
        var tall = new ComboBox<>(FXCollections.observableArrayList(IntStream.rangeClosed(1, 30).mapToObj(i -> "Item " + i).toList()));
        tall.getSelectionModel().select(3);
        var editable = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        editable.setEditable(true);
        editable.setValue("Banana");
        editable.getEditor().setPrefColumnCount(6);
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three"));
        choice.getSelectionModel().select(0);
        return createColumn(
                createSectionTitle("Combo boxes", "ComboBox"), ListItem.control("ComboBox", combo),
                ListItem.control("Tall list", tall), ListItem.control("Editable", editable),
                createSectionTitle("Choice boxes", "ChoiceBox"), ListItem.control("ChoiceBox", choice),
                createSectionTitle("Spinners", "Spinner"), ListItem.control("Spinner", new Spinner<>(0, 10, 3)),
                createSectionTitle("Wheel pickers", "WheelPicker"), createWheels(),
                createSectionTitle("Color grid", "ColorGridPicker"), createColorGrid());
    }

    // a combo box that shows the prompt, and spinners at the maximum, editable, and without a row
    static Region createPickerVariants() {
        var editable = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        editable.setEditable(true);
        editable.setPromptText("Editable");
        var editableSpinner = new Spinner<Integer>(0, 10, 7);
        editableSpinner.setEditable(true);
        return createColumn(
                createSectionTitle("Editable with a prompt", "ComboBox"), editable,
                createSectionTitle("Spinner limits", "Spinner"), ListItem.control("At the maximum", new Spinner<>(0, 10, 10)), ListItem.control("Typed", editableSpinner),
                new Spinner<Integer>(0, 10, 3));
    }

    // The snapshots open the popup of the node with the OPEN id. In the sampler it opens with a tap.
    static Region openChoiceBox() {
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three", "Four"));
        choice.getSelectionModel().select(1);
        choice.setId(OPEN);
        return createColumn(createSectionTitle("Second item selected", "ChoiceBox"), choice);
    }

    static Region openComboBox() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry", "Date"));
        combo.getSelectionModel().select(2);
        combo.setId(OPEN);
        return createColumn(createSectionTitle("Third item selected", "ComboBox"), combo);
    }

    // hours and minutes side by side, like in a time picker
    private static Node createWheels() {
        var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
        hours.setSelectedIndex(9);
        var minutes = new WheelPicker<>(IntStream.range(0, 60).mapToObj(minute -> String.format("%02d", minute)).toList());
        minutes.setSelectedIndex(41);
        var row = new HBox(hours, minutes);
        row.setAlignment(Pos.CENTER);
        return row;
    }

    private static Node createColorGrid() {
        var grid = new ColorGridPicker();
        grid.setValue(ColorGridPicker.SWATCHES.get(4 * ColorGridPicker.COLUMNS + 2));
        return grid;
    }

    private PickersPage() {
    }

}
