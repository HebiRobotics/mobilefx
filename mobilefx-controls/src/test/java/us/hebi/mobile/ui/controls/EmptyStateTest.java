package us.hebi.mobile.ui.controls;

import javafx.scene.control.ProgressIndicator;
import org.junit.jupiter.api.BeforeAll;

import static org.junit.jupiter.api.Assertions.*;

/**
 * EmptyState's factories after UIContentUnavailableConfiguration: loading() with a spinner in the icon's place,
 * search() with the search glyph and the query in the title
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class EmptyStateTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void loadingShowsASpinnerOverItsWords() throws Exception {
        FxPlatform.runAndWait(() -> {
            var state = EmptyState.loading();
            var spinner = assertInstanceOf(ProgressIndicator.class, state.getChildren().getFirst());
            assertTrue(spinner.isIndeterminate());
            assertNull(state.getIcon());
            assertEquals(Strings.get("empty-state.loading"), state.getTitle());

            // an app that edits it puts an icon in the spinner's place
            state.setIcon(Icons.REFRESH);
            assertEquals(3, state.getChildren().size());
            assertFalse(state.getChildren().stream().anyMatch(ProgressIndicator.class::isInstance));
        });
    }

    @TestFx
    public void searchNamesTheQuery() throws Exception {
        FxPlatform.runAndWait(() -> {
            var state = EmptyState.search("Gripper");
            assertEquals(Icons.SEARCH, state.getIcon());
            assertEquals(3, state.getChildren().size());
            assertTrue(state.getTitle().contains("Gripper"), state.getTitle());
            assertEquals(Strings.get("empty-state.search.text"), state.getText());

            for (String none : new String[]{null, ""}) {
                assertEquals(Strings.get("empty-state.search.title"), EmptyState.search(none).getTitle());
            }
        });
    }

}
