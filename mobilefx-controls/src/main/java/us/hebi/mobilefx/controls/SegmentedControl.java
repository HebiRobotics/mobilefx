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
 * A row of mutually exclusive choices of equal width. On iOS it is UISegmentedControl. On Android it is Material 3's
 * segmented buttons. The segments are ToggleButtons with the style class "segment" in the control's ToggleGroup, which
 * keeps one selected once one is. A screen reader gets each as a radio button. On iOS it is a selected button, as
 * UISegmentedControl's. On Android it is a RadioButton, as MaterialButtonToggleGroup's. Each segment is as wide as the
 * widest text needs. Controls with different texts therefore differ in width. For equal widths across rows, give the
 * segments a min width with -fx-min-width on "segment".
 * <p>
 * With {@link SelectionMode#MULTIPLE} the segments leave the group and each toggles on its own. On Android this is
 * Compose's MultiChoiceSegmentedButtonRow. iOS has no such UISegmentedControl, so there each segment highlights on its
 * own, as macOS NSSegmentedControl's selectAny tracking does. A screen reader then gets each as a toggle button, as
 * UIButton's toggles. MaterialButtonToggleGroup's non-single mode does the same. A segment's graphic is its icon, as
 * UISegmentedControl's image. Compose's SegmentedButton has an icon slot for it.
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
     * Segments of icons alone, as UISegmentedControl's image segments, each read by a screen reader as its icon's text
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
     * Whether one segment is selected at a time, the default, or any number of them, each read from its
     * selectedProperty. A limit on how many is up to the app, such as a listener that turns another one off. Back in
     * {@link SelectionMode#SINGLE} the first selected segment stays selected.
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
     * The index of the selected segment, -1 without a selection. An index past the segments selects nothing until that
     * segment is added, such as from FXML, whose attributes come before the segments. With
     * {@link SelectionMode#MULTIPLE} it is the lowest selected index. Setting one also selects that segment, and -1
     * clears them all. While bound with {@link SelectionMode#SINGLE}, a tap fires the segment's action and leaves the
     * selection to the model.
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
        // the segment of an index set before it was there
        int index = getSelectedIndex();
        if (findSelectedIndex() < 0 && index >= 0 && index < segments.size()) {
            segments.get(index).setSelected(true);
        } else if (findSelectedIndex() >= 0 || index < segments.size()) {
            syncIndex();
        }
    }

    private void onModeChanged() {
        // A style class, not a pseudo-class. A pseudo-class used only in the segments' selectors, set on the control
        // before its skin, took the skin's -mobile-motion along once cleared (JavaFX 27).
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
    // the lowest selected index, which no group reports with several selected
    private final ChangeListener<Boolean> onSegmentSelected = (obs, old, selected) -> {
        if (isMultiple()) {
            syncIndex();
        }
    };
    private boolean syncing;
    // a selection cleared through the index, which the tap guard lets pass
    private boolean clearing;

}
