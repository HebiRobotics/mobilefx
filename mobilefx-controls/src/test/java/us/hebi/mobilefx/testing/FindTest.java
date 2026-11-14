package us.hebi.mobilefx.testing;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Only what shows counts, exactly once
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FindTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    // the Delete of a hidden swipe action is visible itself, its row's actions are not
    @FxTest
    public void skipsALabelUnderAHiddenParent() {
        FxTester.runAndWait(() -> {
            var actions = new StackPane(new Label("Delete"));
            actions.setVisible(false);
            var delete = new Button("Delete");
            var scene = scene(new VBox(actions, delete));
            assertSame(delete, Find.byText(scene, "Delete"));
            assertEquals(List.of(delete), Find.allByText(scene, "Delete"));
        });
    }

    @FxTest
    public void skipsWhatHasNoSize() {
        FxTester.runAndWait(() -> {
            var collapsed = new Label("Delete");
            collapsed.setManaged(false);
            var scene = scene(new VBox(collapsed));
            var error = assertThrows(IllegalStateException.class, () -> Find.byText(scene, "Delete"));
            assertTrue(error.getMessage().startsWith("no showing node with text \"Delete\" in "), error.getMessage());
            assertTrue(error.getMessage().contains("hidden: [" + collapsed + "]"), error.getMessage());
            assertFalse(Find.isShowing(new Label("Delete")), "in no scene");
        });
    }

    @FxTest
    public void severalShowingAreAnError() {
        FxTester.runAndWait(() -> {
            var first = new Label("Delete");
            var second = new Label("Delete");
            var scene = scene(new VBox(first, second));
            var error = assertThrows(IllegalStateException.class, () -> Find.byText(scene, "Delete"));
            assertEquals("2 showing nodes with text \"Delete\": " + List.of(first, second), error.getMessage());
            assertSame(first, Find.allByText(scene, "Delete").getFirst());
        });
    }

    @FxTest
    public void textNodesButNotALabelsOwn() {
        FxTester.runAndWait(() -> {
            var text = new Text("Note");
            var label = new Label("Title");
            var scene = scene(new VBox(text, label));
            assertSame(text, Find.byText(scene, "Note"));
            assertSame(label, Find.byText(scene, "Title"), "not the text its skin shows it in");
            assertSame(label, Find.byText(label, "Title"), "the root too");
        });
    }

    @FxTest
    public void byStyleAndAccessibleText() {
        FxTester.runAndWait(() -> {
            var hidden = new Button("Delete");
            hidden.getStyleClass().add("destructive");
            hidden.setVisible(false);
            var shown = new Button("Remove");
            shown.getStyleClass().add("destructive");
            var icon = new Region();
            icon.setPrefSize(24, 24);
            icon.setAccessibleText("More");
            var scene = scene(new VBox(hidden, shown, icon));
            assertSame(shown, Find.byStyle(scene, ".destructive"));
            assertEquals(List.of(shown), Find.allByStyle(scene, ".button"));
            assertSame(icon, Find.byAccessibleText(scene, "More"));
            assertEquals(List.<Node>of(), Find.allByAccessibleText(scene, "Less"));
        });
    }

    private static Scene scene(VBox content) {
        var scene = new Scene(new StackPane(content), 300, 400);
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        return scene;
    }

}
