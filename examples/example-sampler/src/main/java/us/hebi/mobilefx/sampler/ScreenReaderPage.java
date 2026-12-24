package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Switch;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Buttons, a switch, a text field and a list for a screen reader's walk
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ScreenReaderPage {

    // A screen reader's walk over buttons, a switch in a row, a text field, and a list. Each tap and change goes to the
    // log.
    static Region create() {
        var count = new Label("Tapped 0 times");
        var taps = new int[1];
        var tap = new Button("Tap");
        tap.setOnAction(event -> {
            taps[0]++;
            count.setText("Tapped " + taps[0] + (taps[0] == 1 ? " time" : " times"));
            Sampler.log("sampler: reader tap " + taps[0]);
        });
        var refresh = new IconButton(Icons.REFRESH, () -> Sampler.log("sampler: reader refresh"));
        var on = new Switch();
        on.setSelected(true);
        on.selectedProperty().addListener((obs, old, selected) -> Sampler.log("sampler: reader switch " + selected));
        var wifi = ListItem.control("Wi-Fi", on);
        var name = new TextField();
        name.setPromptText("Name");
        name.textProperty().addListener((obs, old, text) -> Sampler.log("sampler: reader name " + text));
        var list = new ListView<>(FXCollections.observableArrayList("Arm", "Gripper", "Module", "Base"));
        list.setPrefHeight(176);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> Sampler.log("sampler: reader row " + item));
        return createColumn(createSectionTitle("Buttons", "Button · IconButton"), createFlow(tap, refresh), count, createSectionTitle("Switch in a row", "ListItem · Switch"), wifi,
                createSectionTitle("Text field", "TextField"), name, createSectionTitle("List", "ListView"), list);
    }

    private ScreenReaderPage() {
    }

}
