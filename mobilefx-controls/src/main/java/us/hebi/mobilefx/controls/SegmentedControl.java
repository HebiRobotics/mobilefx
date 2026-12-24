package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Control;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Skin;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A row of segments with equal widths where one segment is selected at a time. The segments are ToggleButtons with the
 * style class "segment" in the ToggleGroup of the control. Once a segment is selected, a tap can't clear the selection.
 * The graphic of a segment is its icon.
 * <p>
 * Each segment is as wide as the widest text needs, so controls with different texts have different widths. To align
 * several controls, set -fx-min-width on "segment".
 * <p>
 * With {@link SelectionMode#MULTIPLE} each segment toggles independently and is not in the ToggleGroup.
 * UISegmentedControl does not support this, so on iOS every selected segment is highlighted, like the selectAny
 * tracking of NSSegmentedControl on macOS.
 * <p>
 * Screen readers treat the segments as radio buttons, or as toggle buttons with MULTIPLE. This matches
 * MaterialButtonToggleGroup on Android. On iOS the selected segment is read as a selected button, like in
 * UISegmentedControl. With MULTIPLE each segment is read like a toggle of UIButton.
 * <p>
 * Similar to UISegmentedControl in UIKit and to the segmented buttons of Material 3. With MULTIPLE it is similar to
 * MultiChoiceSegmentedButtonRow in Compose.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("segments")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
@Reachable(condition = MobileFxml.class, classes = SelectionMode.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public class SegmentedControl extends Control {

    public SegmentedControl() {
        getStyleClass().add("segmented-control");
        segments.addListener(this::onSegmentsChanged);
        // a tap on the selected segment does not clear the selection, as on both platforms
        toggleGroup.selectedToggleProperty().addListener((obs, old, toggle) -> {
            if (toggle == null && old != null && old.getToggleGroup() == toggleGroup && !clearing) {
                old.setSelected(true);
            }
            syncIndex();
        });
    }

    public SegmentedControl(String... texts) {
        this();
        for (String text : texts) {
            segments.add(new ToggleButton(text));
        }
    }

    /**
     * Creates segments that only show an icon. Screen readers read the text of the icon. Similar to the image segments
     * of UISegmentedControl.
     */
    public SegmentedControl(Icon... icons) {
        this();
        for (Icon icon : icons) {
            var segment = new ToggleButton(null, icon.create());
            segment.setAccessibleText(icon.getText());
            segments.add(segment);
        }
    }

    public final ObservableList<ToggleButton> getSegments() {
        return segments;
    }

    public final ToggleGroup getToggleGroup() {
        return toggleGroup;
    }

    /**
     * Whether one or several segments can be selected. The default is {@link SelectionMode#SINGLE}.
     * <p>
     * With MULTIPLE the app reads the selectedProperty of each segment. A limit on the number of selected segments is
     * up to the app, such as a listener that turns off another segment. When the mode goes back to SINGLE, the first
     * selected segment stays selected.
     */
    public final ObjectProperty<SelectionMode> selectionModeProperty() {
        return selectionMode;
    }

    public final SelectionMode getSelectionMode() {
        return selectionMode.get();
    }

    public final void setSelectionMode(SelectionMode mode) {
        selectionMode.set(mode);
    }

    /**
     * The index of the selected segment, or -1 without a selection. With {@link SelectionMode#MULTIPLE} it is the
     * lowest selected index. Setting an index then also selects that segment, and -1 deselects all segments.
     * <p>
     * An index past the last segment selects nothing until a segment with this index gets added. This happens in FXML,
     * where the attributes are set before the segments.
     * <p>
     * If the property is bound with {@link SelectionMode#SINGLE}, a tap only fires the action of the segment, and the
     * model controls the selection.
     */
    public final IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    public final void setSelectedIndex(int index) {
        selectedIndex.set(index);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new SegmentedControlSkin(this);
    }

    private void onSegmentsChanged(ListChangeListener.Change<? extends ToggleButton> change) {
        while (change.next()) {
            for (ToggleButton segment : change.getRemoved()) {
                segment.getStyleClass().removeAll("segment", TextRole.SEGMENT.getStyleClass());
                segment.selectedProperty().removeListener(onSegmentSelected);
                segment.setToggleGroup(null);
                segment.setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
            }
            for (ToggleButton segment : change.getAddedSubList()) {
                segment.getStyleClass().addAll("segment", TextRole.SEGMENT.getStyleClass());
                segment.selectedProperty().addListener(onSegmentSelected);
                updateGroupAndRole(segment);
            }
        }
        // select the segment of an index that was set before the segment was added
        int index = getSelectedIndex();
        if (findSelectedIndex() < 0 && index >= 0 && index < segments.size()) {
            segments.get(index).setSelected(true);
        } else if (findSelectedIndex() >= 0 || index < segments.size()) {
            syncIndex();
        }
    }

    private void onModeChanged() {
        // This is a style class because a pseudo-class did not work (JavaFX 27). A pseudo-class that was only used in
        // the selectors of the segments, and set on the control before it had a skin, also removed -mobile-motion of
        // the skin once it was cleared.
        if (isMultiple()) {
            if (!getStyleClass().contains("multiple")) {
                getStyleClass().add("multiple");
            }
        } else {
            getStyleClass().remove("multiple");
            // otherwise the group would keep the last selected segment that joins it
            for (int i = findFirstSelectedIndex() + 1; i < segments.size(); i++) {
                segments.get(i).setSelected(false);
            }
        }
        segments.forEach(this::updateGroupAndRole);
        syncIndex();
    }

    private void updateGroupAndRole(ToggleButton segment) {
        segment.setToggleGroup(isMultiple() ? null : toggleGroup);
        segment.setAccessibleRole(isMultiple() ? AccessibleRole.TOGGLE_BUTTON : AccessibleRole.RADIO_BUTTON);
    }

    private boolean isMultiple() {
        return getSelectionMode() == SelectionMode.MULTIPLE;
    }

    private int findSelectedIndex() {
        return isMultiple() ? findFirstSelectedIndex() : segments.indexOf(toggleGroup.getSelectedToggle());
    }

    private int findFirstSelectedIndex() {
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).isSelected()) {
                return i;
            }
        }
        return -1;
    }

    private void selectIndex(int index) {
        if (isMultiple()) {
            if (index >= 0 && index < segments.size()) {
                segments.get(index).setSelected(true);
                syncIndex();
            } else if (index < 0) {
                segments.forEach(segment -> segment.setSelected(false));
            } else if (findFirstSelectedIndex() >= 0) {
                syncIndex();
            }
            return;
        }
        var selected = toggleGroup.getSelectedToggle();
        if (index >= 0 && index < segments.size()) {
            segments.get(index).setSelected(true);
        } else if (selected != null && index < 0) {
            clearing = true;
            try {
                selected.setSelected(false);
            } finally {
                clearing = false;
            }
        } else if (selected != null) {
            syncIndex();
        }
    }

    private void syncIndex() {
        if (selectedIndex.isBound() && !isMultiple()) {
            // A bound index belongs to the model. A tapped segment goes back and still fires its action.
            int index = getSelectedIndex() < segments.size() ? getSelectedIndex() : -1;
            if (findSelectedIndex() != index) {
                selectIndex(index);
            }
            return;
        }
        syncing = true;
        try {
            selectedIndex.set(findSelectedIndex());
        } finally {
            syncing = false;
        }
    }

    private final ObservableList<ToggleButton> segments = FXCollections.observableArrayList();
    private final ToggleGroup toggleGroup = new ToggleGroup();
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", -1) {
        @Override
        protected void invalidated() {
            if (!syncing) {
                selectIndex(get());
            }
        }
    };
    private final ObjectProperty<SelectionMode> selectionMode = new SimpleObjectProperty<>(this, "selectionMode", SelectionMode.SINGLE) {
        @Override
        protected void invalidated() {
            onModeChanged();
        }
    };
    // updates the lowest selected index, because no group reports it if several segments are selected
    private final ChangeListener<Boolean> onSegmentSelected = (obs, old, selected) -> {
        if (isMultiple()) {
            syncIndex();
        }
    };
    private boolean syncing;
    // True while setting the index to -1 clears the selection. The listener of the toggle group otherwise selects the
    // last segment again.
    private boolean clearing;

}
