package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.AssistChip;
import us.hebi.mobilefx.controls.ChipGroup;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.InputChip;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MenuChip;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.TextRole;

import java.util.Arrays;
import java.util.List;

import static us.hebi.mobilefx.sampler.SampleLayouts.createFilterChip;
import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createFlow;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * Check boxes, radio buttons, switches, segments, tabs, and chips
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class SelectionPage {

    static Region create() {
        var indeterminate = new CheckBox("Indeterminate");
        indeterminate.setAllowIndeterminate(true);
        indeterminate.setIndeterminate(true);
        var checked = new CheckBox("Checked");
        checked.setSelected(true);
        var radios = new ToggleGroup();
        var selected = new RadioButton("Selected");
        selected.setToggleGroup(radios);
        selected.setSelected(true);
        var unselected = new RadioButton("Unselected");
        unselected.setToggleGroup(radios);
        var toggles = new ToggleGroup();
        var selectedToggle = new ToggleButton("Selected");
        selectedToggle.setToggleGroup(toggles);
        selectedToggle.setSelected(true);
        var unselectedToggle = new ToggleButton("Unselected");
        unselectedToggle.setToggleGroup(toggles);
        var on = new Switch();
        on.setSelected(true);
        var segments = new SegmentedControl("Day", "Week", "Month");
        segments.setSelectedIndex(1);
        var ends = new SegmentedControl("First", "Last");
        ends.setSelectedIndex(0);
        var views = new SegmentedControl("Charts", "3D", "Video");
        views.setSelectionMode(SelectionMode.MULTIPLE);
        views.getSegments().get(0).setSelected(true);
        views.getSegments().get(2).setDisable(true);
        var modes = new SegmentedControl();
        modes.getSegments().addAll(new ToggleButton("Calendar", Icons.CALENDAR.create()), new ToggleButton("Clock", Icons.SCHEDULE.create()));
        modes.setSelectedIndex(0);
        var icons = new SegmentedControl(Icons.MENU, Icons.CALENDAR, Icons.SEARCH);
        icons.setSelectedIndex(0);
        var tabs = new TabPane(new Tab("First", createTabText("The first tab")), new Tab("Second", createTabText("The second tab")),
                new Tab("Third", createTabText("The third tab")));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var tokens = new FlowPane(8, 8);
        for (String text : List.of("Input chip", "Removable")) {
            tokens.getChildren().add(new InputChip(text, () -> tokens.getChildren().removeIf(chip -> chip instanceof InputChip input
                    && input.getText().equals(text))));
        }
        tokens.getChildren().add(new AssistChip(Icons.ADD, "Assist", () -> {}));
        // null stands for all, which is selected from the start like in a filter
        var group = new ChipGroup<>(Arrays.asList(null, "One", "Two", "Three"),
                choice -> choice == null ? "All" : choice);
        // the elevated chips of Compose on Android, the same capsules as above on iOS
        var elevated = new FlowPane(8, 8, createFilterChip("Selected", true), createFilterChip("Elevated", false), new AssistChip(Icons.REFRESH, "Assist", () -> {}));
        elevated.getChildren().forEach(chip -> chip.getStyleClass().add(Styles.ELEVATED));
        // the filter chip of Compose with a drop-down menu. The text shows the chosen size.
        var size = new MenuChip("Any size");
        for (String text : List.of("Small", "Medium", "Large")) {
            var item = new CheckMenuItem(text);
            item.setOnAction(event -> {
                size.getItems().stream().filter(other -> other != item).forEach(other -> ((CheckMenuItem) other).setSelected(false));
                size.setText(item.isSelected() ? text : "Any size");
            });
            size.getItems().add(item);
        }
        return createColumn(
                createSectionTitle("Check boxes", "CheckBox"), indeterminate, checked, new CheckBox("Unchecked"),
                createSectionTitle("Radio buttons", "RadioButton"), selected, unselected,
                createSectionTitle("Toggle group", "ToggleButton"), createFlow(selectedToggle, unselectedToggle),
                createSectionTitle("Switches", "Switch"), ListItem.control("On", on), ListItem.control("Off", new Switch()),
                createSectionTitle("Segmented control", "SegmentedControl"), createCaptioned("Single select", segments), createCaptioned("Two segments", ends),
                createCaptioned("Multi select, one disabled", views),
                createSectionTitle("Segments with icons", "SegmentedControl"), modes, icons,
                createSectionTitle("Tabs", "TabPane"), tabs,
                createSectionTitle("Filter chips", "FilterChip"), createFlow(createFilterChip("Photos", true), createFilterChip("Videos", false), createFilterChip("Favorites", true)),
                createSectionTitle("Chip group", "ChipGroup"), createFlow(group.getChips().toArray(Node[]::new)),
                createSectionTitle("Input and assist chips", "InputChip · AssistChip"), tokens,
                createSectionTitle("Elevated chips", "FilterChip · AssistChip"), elevated,
                createSectionTitle("Menu chip", "MenuChip"), createFlow(size));
    }

    // A muted caption above the control, with the same style as on the Icons page. The two stay together, so the
    // caption is not mistaken for a section.
    private static Node createCaptioned(String caption, Node control) {
        var label = TextRole.CAPTION_1.createLabel(caption);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        return new VBox(4, label, control);
    }

    // the content of a tab, with the padding of the text on a page
    private static Label createTabText(String text) {
        var label = new Label(text);
        label.setPadding(new Insets(12, 0, 0, 0));
        return label;
    }

    private SelectionPage() {
    }

}
