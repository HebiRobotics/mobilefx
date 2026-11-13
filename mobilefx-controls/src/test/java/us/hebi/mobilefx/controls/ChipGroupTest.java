package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleObjectProperty;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exactly one chip on from the start, a tap on another moving it and one on the selected chip keeping it, the value
 * bound both ways
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class ChipGroupTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void exactlyOneChip() throws Exception {
        FxPlatform.runAndWait(() -> {
            var group = new ChipGroup<>(List.of(Part.BASE, Part.ELBOW, Part.WRIST), Part::text);
            assertEquals(List.of("Base", "Elbow", "Wrist"), group.getChips().stream().map(FilterChip::getText).toList());
            assertEquals(Part.BASE, group.getValue());
            assertSelected(group, 0);

            group.getChips().get(2).fire();
            assertEquals(Part.WRIST, group.getValue());
            assertSelected(group, 2);

            // a tap on the selected chip keeps it
            group.getChips().get(2).fire();
            assertEquals(Part.WRIST, group.getValue());
            assertSelected(group, 2);

            group.setValue(Part.ELBOW);
            assertSelected(group, 1);
            assertThrows(IllegalArgumentException.class, () -> group.setValue(null));
            assertThrows(IllegalArgumentException.class, () -> group.setValue(Part.GRIPPER));
            assertEquals(Part.ELBOW, group.getValue());
            assertSelected(group, 1);
        });
    }

    @TestFx
    public void bindsBothWays() throws Exception {
        FxPlatform.runAndWait(() -> {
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
