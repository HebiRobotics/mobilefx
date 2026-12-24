package us.hebi.mobilefx.testing;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Find returns only nodes that are showing and fails if several match.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FindTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // the Delete label of a hidden swipe action is visible itself, but the actions of the row are not
    @FxTest
    public void skipsALabelUnderAHiddenParent() {
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            var collapsed = new Label("Delete");
            collapsed.setManaged(false);
            var scene = scene(new VBox(collapsed));
            var error = assertThrows(IllegalStateException.class, () -> Find.byText(scene, "Delete"));
            assertTrue(error.getMessage().startsWith("no showing node with text \"Delete\" in "), error.getMessage());
            assertTrue(error.getMessage().contains("hidden: [" + collapsed + " (0 x 0)]"), error.getMessage());
            assertFalse(Find.isShowing(new Label("Delete")), "in no scene");
        });
    }

    @FxTest
    public void severalShowingAreAnError() {
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void anIconButtonByItsIconsText() {
        FxTestToolkit.runAndWait(() -> {
            var back = new IconButton(Icons.BACK, () -> {
            });
            back.setPrefSize(48, 48);
            var scene = scene(new VBox(back));
            assertSame(back, Find.byAccessibleText(scene, "Back"));
        });
    }

    @FxTest
    public void aFieldNotByItsContent() {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField("Name");
            var name = new IconButton(Icons.PERSON, () -> {
            });
            name.setAccessibleText("Name");
            name.setPrefSize(48, 48);
            var scene = scene(new VBox(field, name));
            assertSame(name, Find.byAccessibleText(scene, "Name"));
            field.setAccessibleText("Name");
            assertEquals(List.of(field, name), Find.allByAccessibleText(scene, "Name"));
        });
    }

    @FxTest
    public void byTypeSkipsOthersWithTheSameText() {
        FxTestToolkit.runAndWait(() -> {
            var label = new Label("Reset");
            var button = new Button("Reset");
            label.getStyleClass().add("reset");
            button.getStyleClass().add("reset");
            var scene = scene(new VBox(label, button));
            Button found = Find.byText(scene, "Reset", Button.class);
            assertSame(button, found);
            assertSame(button, Find.byStyle(scene, ".reset", Button.class));
            var error = assertThrows(IllegalStateException.class, () -> Find.byText(scene, "Reset", Region.class));
            assertEquals("2 showing Region nodes with text \"Reset\": " + List.of(label, button), error.getMessage());
            error = assertThrows(IllegalStateException.class, () -> Find.byAccessibleText(scene, "Reset", Button.class));
            assertTrue(error.getMessage().startsWith("no showing Button with accessible text \"Reset\" in "), error.getMessage());
        });
    }

    // as a pulse would lay it out before a touch
    @FxTest
    public void findsANodeAddedSinceTheLastLayout() {
        FxTestToolkit.runAndWait(() -> {
            var content = new VBox();
            var scene = scene(content);
            var added = new Button("Added");
            content.getChildren().add(added);
            assertSame(added, Find.byText(scene, "Added"));
            assertTrue(added.getWidth() > 0);
        });
    }

    @FxTest
    public void saysWhyAMatchIsHidden() {
        FxTestToolkit.runAndWait(() -> {
            var actions = new StackPane(new Label("Delete"));
            actions.setVisible(false);
            var unlaid = new Label("Delete");
            unlaid.setManaged(false);
            // asks for another layout whenever it had one
            unlaid.needsLayoutProperty().addListener((needsLayout, needed, needs) -> {
                if (!needs) {
                    unlaid.requestLayout();
                }
            });
            var scene = scene(new VBox(actions, unlaid));
            var error = assertThrows(IllegalStateException.class, () -> Find.byText(scene, "Delete"));
            assertTrue(error.getMessage().endsWith(", hidden: [" + actions.getChildren().getFirst() + " (invisible: " + actions + "), "
                    + unlaid + " (0 x 0, not laid out)]"), error.getMessage());
        });
    }

    @Test
    public void onlyOnTheFxThread() {
        var label = new Label("Delete");
        assertThrows(IllegalStateException.class, () -> Find.byText(label, "Delete"));
    }

    private static Scene scene(VBox content) {
        var scene = new Scene(new StackPane(content), 300, 400);
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        return scene;
    }

}
