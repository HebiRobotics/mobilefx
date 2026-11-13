package us.hebi.mobilefx.controls;

import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The root's hooks around the CSS and layout passes of every pulse in the order they were added, the pre-layout ones
 * also when the root gets a scene, changes to the hooks while they run, and LayoutHooks on the root above a node, on
 * the scene without one and on the next scene or root after a move
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class MobileRootHooksTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void preCssLayoutPostInAPulse() throws Exception {
        var events = new ArrayList<String>();
        var content = FxPlatform.runAndWait(() -> new Recording(events));
        var root = FxPlatform.runAndWait(() -> {
            var created = new MobileRoot(content);
            created.addPreLayoutHook(() -> events.add("pre"));
            created.addPreLayoutHook(() -> events.add("pre 2"));
            created.addPostLayoutHook(() -> events.add("post"));
            return created;
        });
        var scene = FxPlatform.showScene(() -> new Scene(root), 300, 300);
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> {
            events.clear();
            content.setStyle("-fx-padding: 4");
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertEquals(List.of("pre", "pre 2", "css", "layout", "post"), events.subList(0, 5)));
    }

    @Test
    public void preRunsWhenTheRootGetsAScene() throws Exception {
        var events = new ArrayList<String>();
        var root = FxPlatform.runAndWait(() -> {
            var content = new Recording(events);
            content.setStyle("-fx-padding: 2");
            var created = new MobileRoot(content);
            created.addPreLayoutHook(() -> events.add("pre"));
            return created;
        });
        var holder = FxPlatform.runAndWait(() -> new StackPane());
        var scene = FxPlatform.showScene(() -> new Scene(holder), 300, 300);
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> {
            holder.getChildren().add(root);
            assertEquals(List.of("pre"), events, "right away");
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertEquals(List.of("pre", "pre", "css", "layout"), events.subList(0, 4), "and in the pulse before its CSS pass"));
    }

    @TestFx
    public void hooksChangeWhileTheyRun() {
        FxPlatform.runAndWait(() -> {
            var events = new ArrayList<String>();
            var root = new MobileRoot();
            Runnable added = () -> events.add("added");
            Runnable second = () -> events.add("second");
            Runnable first = () -> {
                events.add("first");
                root.removePreLayoutHook(second);
                root.addPreLayoutHook(added);
            };
            Runnable[] once = new Runnable[1];
            once[0] = () -> {
                events.add("once");
                root.removePreLayoutHook(once[0]);
            };
            root.addPreLayoutHook(once[0]);
            root.addPreLayoutHook(first);
            root.addPreLayoutHook(second);
            root.addPreLayoutHook(() -> events.add("last"));

            new Scene(new Group(root));
            assertEquals(List.of("once", "first", "last"), events, "removed ones skipped, none twice, an added one waits");
            events.clear();
            root.removePreLayoutHook(first);
            new Scene(new Group(root));
            assertEquals(List.of("last", "added"), events);
        });
    }

    @TestFx
    public void afterNextLayoutRunsWhatItAdds() {
        FxPlatform.runAndWait(() -> {
            var events = new ArrayList<String>();
            var root = new MobileRoot();
            var scene = new Scene(root);
            root.afterNextLayout(() -> {
                events.add("first");
                root.afterNextLayout(() -> events.add("added"));
            });
            FxPlatform.layoutPulse(scene);
            assertEquals(List.of("first", "added"), events, "the added one in the same pass");
            FxPlatform.layoutPulse(scene);
            assertEquals(List.of("first", "added"), events, "each once");
        });
    }

    @Test
    public void layoutHooksOnTheRootOrTheScene() throws Exception {
        var events = new ArrayList<String>();
        Runnable pre = () -> events.add("pre");
        var node = FxPlatform.runAndWait(() -> new Recording(events));
        FxPlatform.runAndWait(() -> LayoutHooks.install(node, pre, () -> events.add("post")));
        var plain = FxPlatform.runAndWait(() -> new StackPane());
        var root = FxPlatform.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxPlatform.showScene(() -> new Scene(new HBox(plain, root)), 300, 300);
        FxPlatform.waitForRest(scene);

        // without a root, on the scene
        FxPlatform.runAndWait(() -> {
            node.setStyle("-fx-padding: 1");
            plain.getChildren().add(node);
            assertEquals(List.of("pre"), events, "once right away");
            assertTrue(listens(scene, pre));
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertEquals(List.of("pre", "pre", "css", "layout", "post"), events.subList(0, 5)));

        // into the root in the same scene, off the scene's listeners
        FxPlatform.runAndWait(() -> {
            events.clear();
            node.setStyle("-fx-padding: 2");
            ((StackPane) root.getContent()).getChildren().add(node);
            assertEquals(List.of("pre"), events, "once for the move");
            assertFalse(listens(scene, pre), "the root's hooks instead of the scene's");
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertEquals(List.of("pre", "pre", "css", "layout", "post"), events.subList(0, 5)));

        // into another scene, off the first scene's root
        var other = FxPlatform.runAndWait(() -> new Scene(new StackPane()));
        FxPlatform.runAndWait(() -> {
            events.clear();
            ((StackPane) other.getRoot()).getChildren().add(node);
            assertEquals(List.of("pre"), events);
            assertTrue(listens(other, pre));
        });
        FxPlatform.runAndWait(() -> {
            events.clear();
            root.setStyle("-fx-padding: 1");
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(List.of(), events, "nothing from the first scene's root");
            ((StackPane) other.getRoot()).getChildren().clear();
            assertFalse(listens(other, pre), "none left behind");
        });
    }

    // a node gets its scene before the root above it, which then runs its hooks
    @Test
    public void layoutHooksOnceWithTheRoot() throws Exception {
        var events = new ArrayList<String>();
        var holder = FxPlatform.runAndWait(() -> new StackPane());
        var scene = FxPlatform.showScene(() -> new Scene(holder), 300, 300);
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> {
            var node = new StackPane();
            LayoutHooks.install(node, () -> events.add("pre"), null);
            holder.getChildren().add(new MobileRoot(node));
            assertEquals(List.of("pre"), events);
        });
    }

    private static boolean listens(Scene scene, Runnable listener) {
        try {
            var field = Scene.class.getDeclaredField("preLayoutPulseListeners");
            field.setAccessible(true);
            return field.get(scene) instanceof List<?> listeners && listeners.contains(listener);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // its CSS pass, by the padding that a style sets, and its layout pass among the hooks
    private static final class Recording extends Region {

        Recording(List<String> events) {
            this.events = events;
            paddingProperty().addListener(obs -> events.add("css"));
        }

        @Override
        protected void layoutChildren() {
            events.add("layout");
        }

        private final List<String> events;

    }

}
