package us.hebi.mobile.ui.controls;

import javafx.beans.DefaultProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Control;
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
 * Android as MaterialButtonToggleGroup's.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("segments")
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SegmentedControl extends Control {

    public SegmentedControl() {
        getStyleClass().add("segmented-control");
        segments.addListener(this::onSegmentsChanged);
        // a tap on the selected segment does not clear the selection, as on both platforms
        toggleGroup.selectedToggleProperty().addListener((obs, old, toggle) -> {
            if (toggle == null && old != null && old.getToggleGroup() == toggleGroup) {
                old.setSelected(true);
            }
        });
    }

    public SegmentedControl(String... texts) {
        this();
        for (String text : texts) {
            segments.add(new ToggleButton(text));
        }
    }

    public final ObservableList<ToggleButton> getSegments() {
        return segments;
    }

    public final ToggleGroup getToggleGroup() {
        return toggleGroup;
    }

    /**
     * The index of the selected segment, -1 without a selection
     */
    public int getSelectedIndex() {
        return segments.indexOf(toggleGroup.getSelectedToggle());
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
                segment.getStyleClass().removeAll("segment", TextRole.CHIP.styleClass());
                segment.setToggleGroup(null);
                segment.setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
            }
            for (ToggleButton segment : change.getAddedSubList()) {
                segment.getStyleClass().addAll("segment", TextRole.CHIP.styleClass());
                segment.setToggleGroup(toggleGroup);
                segment.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
            }
        }
    }

    private final ObservableList<ToggleButton> segments = FXCollections.observableArrayList();
    private final ToggleGroup toggleGroup = new ToggleGroup();

}
