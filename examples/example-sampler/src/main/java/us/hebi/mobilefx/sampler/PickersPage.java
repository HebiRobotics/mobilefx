package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.ColorGrid;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.WheelPicker;

import java.util.stream.IntStream;

import static us.hebi.mobilefx.sampler.SamplerPages.OPEN;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Combo boxes, spinners, wheels and colors, and the checks of their popups
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class PickersPage {

    static Region create() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        combo.getSelectionModel().select(1);
        // a list longer than its ten visible rows, to drag
        var tall = new ComboBox<>(FXCollections.observableArrayList(IntStream.rangeClosed(1, 30).mapToObj(i -> "Item " + i).toList()));
        tall.getSelectionModel().select(3);
        var editable = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        editable.setEditable(true);
        editable.setValue("Banana");
        editable.getEditor().setPrefColumnCount(6);
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three"));
        choice.getSelectionModel().select(0);
        return column(
                section("Combo boxes", "ComboBox"), ListItem.control("ComboBox", combo),
                ListItem.control("Tall list", tall), ListItem.control("Editable", editable),
                section("Choice boxes", "ChoiceBox"), ListItem.control("ChoiceBox", choice),
                section("Spinners", "Spinner"), ListItem.control("Spinner", new Spinner<>(0, 10, 3)),
                section("Wheel pickers", "WheelPicker"), wheels(),
                section("Color grid", "ColorGrid"), colors());
    }

    // the spinners at their limits and without a row, and a combo box that shows its prompt
    static Region pickerVariants() {
        var editable = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry"));
        editable.setEditable(true);
        editable.setPromptText("Editable");
        var editableSpinner = new Spinner<Integer>(0, 10, 7);
        editableSpinner.setEditable(true);
        return column(
                section("Editable with a prompt", "ComboBox"), editable,
                section("Spinner limits", "Spinner"), ListItem.control("At the maximum", new Spinner<>(0, 10, 10)), ListItem.control("Typed", editableSpinner),
                new Spinner<Integer>(0, 10, 3));
    }

    // The snapshots show the popup of the node with the id open, which the sampler leaves to a tap
    static Region openChoiceBox() {
        var choice = new ChoiceBox<>(FXCollections.observableArrayList("One", "Two", "Three", "Four"));
        choice.getSelectionModel().select(1);
        choice.setId(OPEN);
        return column(section("Second item selected", "ChoiceBox"), choice);
    }

    static Region openComboBox() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry", "Date"));
        combo.getSelectionModel().select(2);
        combo.setId(OPEN);
        return column(section("Third item selected", "ComboBox"), combo);
    }

    // hours and minutes side by side, as a time picker would put them
    private static Node wheels() {
        var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
        hours.setSelectedIndex(9);
        var minutes = new WheelPicker<>(IntStream.range(0, 60).mapToObj(minute -> String.format("%02d", minute)).toList());
        minutes.setSelectedIndex(41);
        var row = new HBox(hours, minutes);
        row.setAlignment(Pos.CENTER);
        return row;
    }

    private static Node colors() {
        var grid = new ColorGrid();
        grid.setValue(ColorGrid.SWATCHES.get(4 * ColorGrid.COLUMNS + 2));
        return grid;
    }

    private PickersPage() {
    }

}
