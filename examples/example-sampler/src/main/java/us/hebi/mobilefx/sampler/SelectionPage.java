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

import static us.hebi.mobilefx.sampler.SamplerPages.chip;
import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.flow;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Check boxes, switches, segments, chips and tabs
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
        var tabs = new TabPane(new Tab("First", tabText("The first tab")), new Tab("Second", tabText("The second tab")),
                new Tab("Third", tabText("The third tab")));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        var tokens = new FlowPane(8, 8);
        for (String text : List.of("Input chip", "Removable")) {
            tokens.getChildren().add(new InputChip(text, () -> tokens.getChildren().removeIf(chip -> chip instanceof InputChip input
                    && input.getText().equals(text))));
        }
        tokens.getChildren().add(new AssistChip(Icons.ADD, "Assist", () -> {}));
        // null for all, on from the start as in a filter
        var group = new ChipGroup<>(Arrays.asList(null, "One", "Two", "Three"),
                choice -> choice == null ? "All" : choice);
        // Compose's elevated chips on Android, the same capsules on iOS
        var elevated = new FlowPane(8, 8, chip("Selected", true), chip("Elevated", false), new AssistChip(Icons.REFRESH, "Assist", () -> {}));
        elevated.getChildren().forEach(chip -> chip.getStyleClass().add(Styles.ELEVATED));
        // Compose's filter chip with a drop-down menu, its text the chosen size
        var size = new MenuChip("Any size");
        for (String text : List.of("Small", "Medium", "Large")) {
            var item = new CheckMenuItem(text);
            item.setOnAction(event -> {
                size.getItems().stream().filter(other -> other != item).forEach(other -> ((CheckMenuItem) other).setSelected(false));
                size.setText(item.isSelected() ? text : "Any size");
            });
            size.getItems().add(item);
        }
        return column(
                section("Check boxes", "CheckBox"), indeterminate, checked, new CheckBox("Unchecked"),
                section("Radio buttons", "RadioButton"), selected, unselected,
                section("Toggle group", "ToggleButton"), flow(selectedToggle, unselectedToggle),
                section("Switches", "Switch"), ListItem.control("On", on), ListItem.control("Off", new Switch()),
                section("Segmented control", "SegmentedControl"), captioned("Single select", segments), captioned("Two segments", ends),
                captioned("Multi select, one disabled", views),
                section("Segments with icons", "SegmentedControl"), modes, icons,
                section("Tabs", "TabPane"), tabs,
                section("Filter chips", "FilterChip"), flow(chip("Photos", true), chip("Videos", false), chip("Favorites", true)),
                section("Chip group", "ChipGroup"), flow(group.getChips().toArray(Node[]::new)),
                section("Input and assist chips", "InputChip · AssistChip"), tokens,
                section("Elevated chips", "FilterChip · AssistChip"), elevated,
                section("Menu chip", "MenuChip"), flow(size));
    }

    // a muted caption over the control, as on the Icons page, kept together so the caption is not a section
    private static Node captioned(String caption, Node control) {
        var label = TextRole.CAPTION_1.label(caption);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        return new VBox(4, label, control);
    }

    // a tab's content, padded as a page's text
    private static Label tabText(String text) {
        var label = new Label(text);
        label.setPadding(new Insets(12, 0, 0, 0));
        return label;
    }

    private SelectionPage() {
    }

}
