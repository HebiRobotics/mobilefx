package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ProgressIndicator;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * EmptyState's factories after UIContentUnavailableConfiguration: loading() with a spinner in the icon's place,
 * search() with the search glyph and the query in the title, and an action under the text
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class EmptyStateTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void loadingShowsASpinnerOverItsWords() throws Exception {
        FxTester.runAndWait(() -> {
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

    @FxTest
    public void searchNamesTheQuery() throws Exception {
        FxTester.runAndWait(() -> {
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

    // ContentUnavailableView's actions under the description
    @FxTest
    public void actionUnderTheText() throws Exception {
        FxTester.runAndWait(() -> {
            var state = new EmptyState(Icons.REFRESH, "No connection", "The robot did not answer.");
            var retry = new Button("Try again");
            state.setAction(retry);
            var scene = new Scene(state, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            state.applyCss();
            state.layout();
            assertSame(retry, state.getChildren().getLast());
            var text = state.lookup(".text");
            assertTrue(retry.getBoundsInParent().getMinY() >= text.getBoundsInParent().getMaxY(), "under the text");
            assertEquals(state.getWidth() / 2, retry.getBoundsInParent().getCenterX(), 0.5, "centered");

            state.setIcon(Icons.SEARCH);
            assertSame(retry, state.getChildren().getLast(), "after a new icon");
            var other = new Button("Reload");
            state.setAction(other);
            assertEquals(4, state.getChildren().size(), "in the old one's place");
            assertSame(other, state.getChildren().getLast());
            state.setAction(null);
            assertEquals(3, state.getChildren().size());
            assertFalse(state.getChildren().contains(other));

            var loading = EmptyState.loading();
            loading.setAction(new Button("Cancel"));
            assertEquals(4, loading.getChildren().size(), "under the spinner's words");
        });
    }

}
