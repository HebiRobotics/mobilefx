package us.hebi.mobile.ui.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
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
 * A row of mutually exclusive choices of equal width, UISegmentedControl on iOS and Material 3's
 * segmented buttons on Android ({@link SegmentedControlSkin}). The segments are ToggleButtons with
 * the style class "segment" in the control's ToggleGroup, which keeps one selected once one is. A screen
 * reader gets each as a radio button, a selected button on iOS as UISegmentedControl's and a RadioButton on
 * Android as MaterialButtonToggleGroup's. With {@link SelectionMode#MULTIPLE} the segments leave the group and
 * each toggles on its own, Compose's MultiChoiceSegmentedButtonRow on Android and on iOS, which has no such
 * UISegmentedControl, one highlighted on its own as macOS NSSegmentedControl's selectAny tracking. A screen
 * reader then gets each as a toggle button, as UIButton's toggles and MaterialButtonToggleGroup's non-single mode.
 * A segment's graphic is its icon, UISegmentedControl's image and the icon slot of Compose's SegmentedButton.
 * A {@link #momentaryProperty() momentary} control keeps none selected, its segments are buttons.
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
     * selectedProperty. A limit on how many is the app's, e.g. a listener that turns another one off. Back to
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
     * Whether a tap only fires the segment's ActionEvent, which bubbles up through the control, and leaves nothing
     * selected, as UISegmentedControl's isMomentary. Compose's SegmentedButton has no such mode, Android does the same
     * as a borrowed idiom. A screen reader gets each segment as a button, the selected index stays -1. A momentary
     * control ignores selectionMode.
     */
    public final BooleanProperty momentaryProperty() {
        return momentary;
    }

    public final boolean isMomentary() {
        return momentary.get();
    }

    public final void setMomentary(boolean value) {
        momentary.set(value);
    }

    /**
     * The index of the selected segment, -1 without a selection. One past the segments selects nothing until that
     * segment is added, e.g. from FXML, whose attributes come before the segments. With
     * {@link SelectionMode#MULTIPLE} it is the lowest selected index, setting one selects that segment as well and
     * -1 clears them all.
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

    public void select(int index) {
        segments.get(index).setSelected(true);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new SegmentedControlSkin(this);
    }

    private void onSegmentsChanged(ListChangeListener.Change<? extends ToggleButton> change) {
        while (change.next()) {
            for (ToggleButton segment : change.getRemoved()) {
                segment.getStyleClass().removeAll("segment", TextRole.CHIP.getStyleClass());
                segment.selectedProperty().removeListener(onSegmentSelected);
                segment.setToggleGroup(null);
                segment.setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
            }
            for (ToggleButton segment : change.getAddedSubList()) {
                segment.getStyleClass().addAll("segment", TextRole.CHIP.getStyleClass());
                segment.selectedProperty().addListener(onSegmentSelected);
                enter(segment);
            }
        }
        // the segment of an index set before it was there
        int index = getSelectedIndex();
        if (selected() < 0 && index >= 0 && index < segments.size()) {
            segments.get(index).setSelected(true);
        } else if (selected() >= 0 || index < segments.size()) {
            syncIndex();
        }
    }

    private void onModeChanged() {
        // a style class, as a pseudo-class only in the segments' selectors that the control had before its skin took
        // the skin's -mobile-motion along once cleared (JavaFX 27)
        if (isMultiple()) {
            if (!getStyleClass().contains("multiple")) {
                getStyleClass().add("multiple");
            }
        } else {
            getStyleClass().remove("multiple");
            // the group would keep the last selected one that joins
            for (int i = firstSelected() + 1; i < segments.size(); i++) {
                segments.get(i).setSelected(false);
            }
        }
        segments.forEach(this::enter);
        syncIndex();
    }

    private void enter(ToggleButton segment) {
        segment.setToggleGroup(inGroup() ? toggleGroup : null);
        segment.setAccessibleRole(isMomentary() ? AccessibleRole.BUTTON : isMultiple() ? AccessibleRole.TOGGLE_BUTTON : AccessibleRole.RADIO_BUTTON);
        if (isMomentary()) {
            segment.setSelected(false);
        }
    }

    private void onMomentaryChanged() {
        segments.forEach(this::enter);
        syncIndex();
    }

    // one selected at a time, which the group keeps
    private boolean inGroup() {
        return !isMultiple() && !isMomentary();
    }

    private boolean isMultiple() {
        return getSelectionMode() == SelectionMode.MULTIPLE;
    }

    private int selected() {
        return inGroup() ? segments.indexOf(toggleGroup.getSelectedToggle()) : firstSelected();
    }

    private int firstSelected() {
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).isSelected()) {
                return i;
            }
        }
        return -1;
    }

    private void selectIndex(int index) {
        if (!inGroup()) {
            if (index >= 0 && index < segments.size()) {
                segments.get(index).setSelected(true);
                syncIndex();
            } else if (index < 0) {
                segments.forEach(segment -> segment.setSelected(false));
            } else if (firstSelected() >= 0) {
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
        syncing = true;
        try {
            selectedIndex.set(selected());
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
    private final BooleanProperty momentary = new SimpleBooleanProperty(this, "momentary") {
        @Override
        protected void invalidated() {
            onMomentaryChanged();
        }
    };
    private final ObjectProperty<SelectionMode> selectionMode = new SimpleObjectProperty<>(this, "selectionMode", SelectionMode.SINGLE) {
        @Override
        protected void invalidated() {
            onModeChanged();
        }
    };
    // the lowest selected index, which no group reports with several, and none of a momentary control's stays selected
    private final ChangeListener<Boolean> onSegmentSelected = (obs, old, selected) -> {
        if (isMomentary() && selected) {
            ((BooleanProperty) obs).set(false);
        } else if (!inGroup()) {
            syncIndex();
        }
    };
    private boolean syncing;
    // a selection cleared through the index, which the tap guard lets go
    private boolean clearing;

}
