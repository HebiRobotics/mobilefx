package us.hebi.mobilefx.controls;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.text.Font;
import javafx.util.StringConverter;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * After the items change, the width is the same as in a full measure. onChange runs only when the width changed.
 *
 * @author Florian Enner
 * @since 21 Dec 2026
 */
public class WidestItemWidthTest {

    @FxTest
    public void itemChangesMeasureOnlyWhatTheyNeed() {
        FxTestToolkit.runAndWait(() -> {
            var font = Font.font(15);
            var items = FXCollections.observableArrayList("Buttons", "Navigation", "Lists");
            int[] changes = {0};
            var widest = new WidestItemWidth<String>(() -> changes[0]++);
            widest.setItems(items);
            changes[0] = 0;
            widest.getWidestTextWidth(font, null);

            items.add("A page with a longer name");
            assertWidth(widest, items, font, 1, changes, "wider item added");

            items.add("Icons");
            assertWidth(widest, items, font, 1, changes, "narrower item added");

            items.remove("Lists");
            assertWidth(widest, items, font, 1, changes, "narrower item removed");

            FXCollections.sort(items);
            assertWidth(widest, items, font, 1, changes, "sorted");

            items.set(items.indexOf("A page with a longer name"), "Pages");
            assertWidth(widest, items, font, 2, changes, "widest item replaced");

            items.removeAll(List.of("Navigation", "Buttons"));
            assertWidth(widest, items, font, 3, changes, "two widest items removed");

            items.clear();
            assertWidth(widest, items, font, 4, changes, "cleared");
        });
    }

    @FxTest
    public void converterAndFontMeasureAgain() {
        FxTestToolkit.runAndWait(() -> {
            ObservableList<String> items = FXCollections.observableArrayList("Buttons", "Navigation");
            var widest = new WidestItemWidth<String>(() -> {
            });
            widest.setItems(items);
            var font = Font.font(15);
            var upper = new StringConverter<String>() {
                @Override
                public String toString(String item) {
                    return item.toUpperCase();
                }

                @Override
                public String fromString(String text) {
                    return text;
                }
            };
            assertEquals(measure(items, font, null), widest.getWidestTextWidth(font, null));
            assertEquals(measure(items, font, upper), widest.getWidestTextWidth(font, upper));
            var larger = Font.font(30);
            assertEquals(measure(items, larger, upper), widest.getWidestTextWidth(larger, upper));
            items.add("Lists");
            assertEquals(measure(items, larger, upper), widest.getWidestTextWidth(larger, upper));
        });
    }

    private static void assertWidth(WidestItemWidth<String> widest, List<String> items, Font font, int expectedChanges, int[] changes, String what) {
        assertEquals(measure(items, font, null), widest.getWidestTextWidth(font, null), what);
        assertEquals(expectedChanges, changes[0], what + ", changes");
    }

    // a full measure with a new WidestItemWidth
    private static double measure(List<String> items, Font font, StringConverter<String> converter) {
        var fresh = new WidestItemWidth<String>(() -> {
        });
        fresh.setItems(FXCollections.observableArrayList(items));
        return fresh.getWidestTextWidth(font, converter);
    }

}
