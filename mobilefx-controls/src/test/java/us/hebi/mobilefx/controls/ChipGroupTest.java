package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleObjectProperty;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ChipGroup: no chip is selected at the start, a tap selects another chip, and a tap on the selected chip keeps it. The
 * value can be bound both ways. If it is bound one way, a tap only fires the action.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ChipGroupTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void exactlyOneChip() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var group = new ChipGroup<>(List.of(Part.BASE, Part.ELBOW, Part.WRIST), Part::text);
            assertEquals(List.of("Base", "Elbow", "Wrist"), group.getChips().stream().map(FilterChip::getText).toList());
            assertNull(group.getValue());
            assertSelected(group, -1);

            group.getChips().get(2).fire();
            assertEquals(Part.WRIST, group.getValue());
            assertSelected(group, 2);

            // a tap on the selected chip keeps it
            group.getChips().get(2).fire();
            assertEquals(Part.WRIST, group.getValue());
            assertSelected(group, 2);

            group.setValue(Part.ELBOW);
            assertSelected(group, 1);
        });
    }

    @FxTest
    public void unknownValueSelectsNone() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var group = new ChipGroup<>(List.of(Part.BASE, Part.ELBOW, Part.WRIST), Part::text);
            group.setValue(Part.ELBOW);
            assertSelected(group, 1);

            group.setValue(Part.GRIPPER);
            assertEquals(Part.GRIPPER, group.getValue());
            assertSelected(group, -1);

            group.setValue(null);
            assertSelected(group, -1);

            group.getChips().get(2).fire();
            assertEquals(Part.WRIST, group.getValue());
            assertSelected(group, 2);
        });
    }

    @FxTest
    public void emptyListMakesNoChips() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var group = new ChipGroup<Part>(List.of(), Part::text);
            assertTrue(group.getChips().isEmpty());
            assertNull(group.getValue());
        });
    }

    @FxTest
    public void bindsBothWays() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var group = new ChipGroup<>(List.of(Part.BASE, Part.ELBOW, Part.WRIST), Part::text);
            var model = new SimpleObjectProperty<>(Part.ELBOW);
            group.valueProperty().bindBidirectional(model);
            assertSelected(group, 1);

            model.set(Part.WRIST);
            assertSelected(group, 2);

            group.getChips().getFirst().fire();
            assertEquals(Part.BASE, model.get());
            assertSelected(group, 0);
        });
    }

    // as the bound FilterChip: the tap is a request that the app answers through the model
    @FxTest
    public void boundOneWayTapFiresOnly() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var group = new ChipGroup<>(List.of(Part.BASE, Part.ELBOW, Part.WRIST), Part::text);
            var model = new SimpleObjectProperty<>(Part.ELBOW);
            group.valueProperty().bind(model);
            var actions = new AtomicInteger();
            group.getChips().get(2).setOnAction(event -> actions.incrementAndGet());

            group.getChips().get(2).fire();
            assertEquals(1, actions.get());
            assertEquals(Part.ELBOW, group.getValue());
            assertSelected(group, 1);

            model.set(Part.WRIST);
            assertSelected(group, 2);
        });
    }

    // e.g. "All" beside the series names of a filter
    @FxTest
    public void nullIsAValue() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var group = new ChipGroup<>(Arrays.asList(null, Part.BASE, Part.ELBOW),
                    part -> part == null ? "All" : part.text());
            assertEquals(List.of("All", "Base", "Elbow"), group.getChips().stream().map(FilterChip::getText).toList());
            assertNull(group.getValue());
            assertSelected(group, 0);

            group.getChips().get(2).fire();
            assertEquals(Part.ELBOW, group.getValue());
            group.getChips().getFirst().fire();
            assertNull(group.getValue());
            assertSelected(group, 0);

            group.setValue(Part.BASE);
            group.setValue(null);
            assertSelected(group, 0);
            group.setValue(Part.WRIST);
            assertSelected(group, -1);
        });
    }

    private static void assertSelected(ChipGroup<?> group, int index) {
        var chips = group.getChips();
        for (int i = 0; i < chips.size(); i++) {
            assertEquals(i == index, chips.get(i).isSelected(), "chip " + i);
        }
    }

    private enum Part {
        BASE, ELBOW, WRIST, GRIPPER;

        String text() {
            return name().charAt(0) + name().substring(1).toLowerCase();
        }
    }

}
