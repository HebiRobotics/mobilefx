package us.hebi.mobilefx.sampler;

import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Styles;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * The palette button in the top bars of the catalog, the pages, and the demos. It opens a sheet that sets the platform,
 * the appearance, the accent color, and the text size. The sheet also shows changes that are made elsewhere while it is
 * open.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class AppearanceButton {

    public static IconButton create() {
        var button = new IconButton(Icons.PALETTE, from -> createSheet().show(from));
        button.getStyleClass().add(STYLE_CLASS);
        button.setAccessibleText("Appearance");
        return button;
    }

    // Creates a new sheet for each tap. The sheet listens to the theme until it is hidden.
    static BottomSheet createSheet() {
        var removals = new ArrayList<Runnable>();
        var platform = new SegmentedControl();
        platform.getSegments().addAll(new ToggleButton("iOS", IPHONE.create()), new ToggleButton("Material", MATERIAL.create()));
        bindSelection(platform, MobileTheme.platformProperty(), List.of(MobileOs.IOS, MobileOs.ANDROID), removals);
        var appearance = new SegmentedControl("System", "Light", "Dark");
        bindSelection(appearance, MobileTheme.appearanceProperty(), List.of(Appearance.SYSTEM, Appearance.LIGHT, Appearance.DARK), removals);
        var accent = new SegmentedControl("Default", "Orange");
        bindSelection(accent, MobileTheme.accentProperty(), Arrays.asList(null, SettingsPage.FIELD_ORANGE), removals);

        var sizes = TextSize.values();
        var slider = new Slider(0, sizes.length - 1, TextSize.selectedProperty().get().ordinal());
        slider.setMajorTickUnit(1);
        slider.setMinorTickCount(0);
        slider.setSnapToTicks(true);
        slider.setShowTickMarks(true);
        slider.valueProperty().addListener((obs, old, value) -> {
            var size = sizes[(int) Math.round(value.doubleValue())];
            if (TextSize.selectedProperty().get() != size) {
                TextSize.selectedProperty().set(size);
            }
        });
        var value = new Label();
        value.getStyleClass().add(Styles.TEXT_MUTED);
        InvalidationListener size = obs -> {
            var selected = TextSize.selectedProperty().get();
            if (Math.round(slider.getValue()) != selected.ordinal()) {
                slider.setValue(selected.ordinal());
            }
            value.setText(selected.getLabel(MobileTheme.getPlatform()));
        };
        size.invalidated(null);
        TextSize.selectedProperty().addListener(size);
        MobileTheme.platformProperty().addListener(size);
        removals.add(() -> TextSize.selectedProperty().removeListener(size));
        removals.add(() -> MobileTheme.platformProperty().removeListener(size));
        var title = new Label("Text size");
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        var row = new HBox(title, value);
        row.setAlignment(Pos.CENTER_LEFT);

        var textSize = new VBox(row, slider);
        textSize.setPadding(new Insets(8, 16, 28, 16));

        var sheet = new BottomSheet("Appearance")
                .addSection("Platform").add(addInset(platform))
                .addSection("Theme").add(addInset(appearance))
                .addSection("Accent").add(addInset(accent))
                .add(textSize);
        sheet.setOnHidden(() -> removals.forEach(Runnable::run));
        return sheet;
    }

    // Keeps the selected segment and the property in sync in both directions. The segments have the same order as the
    // values.
    private static <T> void bindSelection(SegmentedControl segments, ObjectProperty<T> property, List<T> values, List<Runnable> removals) {
        segments.setMaxWidth(Double.MAX_VALUE);
        InvalidationListener sync = obs -> segments.setSelectedIndex(values.indexOf(property.get()));
        sync.invalidated(property);
        segments.selectedIndexProperty().addListener((obs, old, index) -> {
            int i = index.intValue();
            if (i >= 0 && !Objects.equals(property.get(), values.get(i))) {
                property.set(values.get(i));
            }
        });
        property.addListener(sync);
        removals.add(() -> property.removeListener(sync));
    }

    // adds the side inset of the rows, because getContent() does not have one
    private static Node addInset(Node node) {
        var box = new VBox(node);
        box.setPadding(new Insets(4, 16, 8, 16));
        return box;
    }

    static final String STYLE_CLASS = "look-menu";

    // the outline of an iPhone, with an island that is thick enough for 18 px and without a home bar
    static final Icon IPHONE = Icon.ofPath("iphone", "iOS",
            "M10 2.5h4a3.5 3.5 0 0 1 3.5 3.5v12a3.5 3.5 0 0 1 -3.5 3.5h-4a3.5 3.5 0 0 1 -3.5 -3.5v-12a3.5 3.5 0 0 1 3.5 -3.5z"
                    + "M10.5 6.25h3a0.5 0.5 0 0 1 0 1h-3a0.5 0.5 0 0 1 0 -1z");

    // the geometric mark of Material Design without the square, light enough for 18 px: a circle and an inverted
    // triangle
    static final Icon MATERIAL = Icon.ofPath("material", "Material",
            "M12 20.5a8.5 8.5 0 1 1 0-17 8.5 8.5 0 0 1 0 17zM12 20.5L4.64 7.75h14.72z");

    private AppearanceButton() {
    }

}
