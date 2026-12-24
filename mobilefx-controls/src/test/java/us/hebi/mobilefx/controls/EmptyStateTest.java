package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The factories of EmptyState, which follow UIContentUnavailableConfiguration: loading() with a spinner in place of the
 * icon, search() with the search glyph and the query in the title, and an action under the text
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class EmptyStateTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void loadingShowsASpinnerOverItsWords() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var state = EmptyState.loading();
            var spinner = assertInstanceOf(ProgressIndicator.class, state.getChildren().getFirst());
            assertTrue(spinner.isIndeterminate());
            assertNull(state.getIcon());
            assertEquals(Messages.get("empty-state.loading"), state.getTitle());

            // an icon that the app sets later replaces the spinner
            state.setIcon(Icons.REFRESH);
            assertEquals(3, state.getChildren().size());
            assertFalse(state.getChildren().stream().anyMatch(ProgressIndicator.class::isInstance));
        });
    }

    @FxTest
    public void searchNamesTheQuery() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var state = EmptyState.search("Gripper");
            assertEquals(Icons.SEARCH, state.getIcon());
            assertEquals(3, state.getChildren().size());
            assertTrue(state.getTitle().contains("Gripper"), state.getTitle());
            assertEquals(Messages.get("empty-state.search.text"), state.getText());

            for (String none : new String[]{null, ""}) {
                assertEquals(Messages.get("empty-state.search.title"), EmptyState.search(none).getTitle());
            }
        });
    }

    // a column that is too short must not cut the title and the text to one line each
    @FxTest
    public void aShortParentKeepsTheWrappedText() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var state = new EmptyState(Icons.REFRESH, "No connection to the robot on the network",
                    "The robot did not answer, check that it is on and in the same network as the phone.");
            var filler = new Region();
            filler.setPrefHeight(1000);
            var column = new VBox(state, filler);
            var scene = new Scene(column, 240, 300);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            column.applyCss();
            column.layout();
            assertEquals(state.prefHeight(240), state.getHeight(), 0.5, "its wrapped lines");
        });
    }

    // the actions are under the description, same as in ContentUnavailableView
    @FxTest
    public void actionUnderTheText() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    // At a larger text size a wide title wraps and stays centered. The title is long enough to be wider than both
    // screens with any system font. SF on macOS is narrower than the font on Linux.
    @FxTest
    public void titleWrapsAtALargerTextSize() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var state = new EmptyState(Icons.REFRESH, "Nothing to show yet in this list of saved places", "Nothing to show yet.");
                // as wide as the screens of the iPhone and the S20
                var scene = new Scene(state, platform.isIos() ? 393 : 360, 600);
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1.3));
                state.applyCss();
                state.layout();
                var title = (Label) state.lookup(".title");
                var text = (Text) title.lookup(".text");
                assertEquals(title.getText(), text.getText(), platform + " whole");
                assertTrue(title.getHeight() > title.prefHeight(-1), platform + " on more lines: " + title.getHeight());
                assertEquals(TextAlignment.CENTER, text.getTextAlignment(), platform + " centered");
                assertEquals(state.getWidth() / 2, title.getBoundsInParent().getCenterX(), 0.5, platform + " centered");
            });
        }
    }

}
