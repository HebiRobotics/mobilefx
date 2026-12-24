package us.hebi.mobilefx.controls;

import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The hooks of the root run around the CSS and layout passes of every pulse, in the order they were added. The
 * pre-layout hooks also run when the root gets a scene, and hooks can change while they run. LayoutHooks uses the root
 * above a node, or the scene if there is none, and follows the node to another scene or root.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class MobileRootHooksTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void hooksRunAroundCssAndLayoutInAPulse() throws Exception {
        var events = new ArrayList<String>();
        var content = FxTestToolkit.runAndWait(() -> new Recording(events));
        var root = FxTestToolkit.runAndWait(() -> {
            var created = new MobileRoot(content);
            created.addPreLayoutHook(() -> events.add("pre"));
            created.addPreLayoutHook(() -> events.add("pre 2"));
            created.addPostLayoutHook(() -> events.add("post"));
            return created;
        });
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 300, 300);
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> {
            events.clear();
            content.setStyle("-fx-padding: 4");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(List.of("pre", "pre 2", "css", "layout", "post"), events.subList(0, 5)));
    }

    @FxTest
    public void preLayoutHooksRunWhenTheRootGetsAScene() throws Exception {
        var events = new ArrayList<String>();
        var root = FxTestToolkit.runAndWait(() -> {
            var content = new Recording(events);
            content.setStyle("-fx-padding: 2");
            var created = new MobileRoot(content);
            created.addPreLayoutHook(() -> events.add("pre"));
            return created;
        });
        var holder = FxTestToolkit.runAndWait(() -> new StackPane());
        var scene = FxTestToolkit.showScene(() -> new Scene(holder), 300, 300);
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> {
            holder.getChildren().add(root);
            assertEquals(List.of("pre"), events, "right away");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(List.of("pre", "pre", "css", "layout"), events.subList(0, 4), "and in the pulse before its CSS pass"));
    }

    @FxTest
    public void hooksChangeWhileTheyRun() {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void afterNextLayoutRunsWhatItAdds() {
        FxTestToolkit.runAndWait(() -> {
            var events = new ArrayList<String>();
            var root = new MobileRoot();
            var scene = new Scene(root);
            root.runAfterNextLayout(() -> {
                events.add("first");
                root.runAfterNextLayout(() -> events.add("added"));
            });
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(List.of("first", "added"), events, "the added one in the same pass");
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(List.of("first", "added"), events, "each once");
        });
    }

    @FxTest
    public void layoutHooksOnTheRootOrTheScene() throws Exception {
        var events = new ArrayList<String>();
        Runnable pre = () -> events.add("pre");
        var node = FxTestToolkit.runAndWait(() -> new Recording(events));
        FxTestToolkit.runAndWait(() -> LayoutHooks.install(node, pre, () -> events.add("post")));
        var plain = FxTestToolkit.runAndWait(() -> new StackPane());
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> new Scene(new HBox(plain, root)), 300, 300);
        Pulses.waitUntilNoPulses(scene);

        // without a root, on the scene
        FxTestToolkit.runAndWait(() -> {
            node.setStyle("-fx-padding: 1");
            plain.getChildren().add(node);
            assertEquals(List.of("pre"), events, "once right away");
            assertTrue(isListening(scene, pre));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(List.of("pre", "pre", "css", "layout", "post"), events.subList(0, 5)));

        // moved into the root in the same scene, so the scene no longer has the listener
        FxTestToolkit.runAndWait(() -> {
            events.clear();
            node.setStyle("-fx-padding: 2");
            ((StackPane) root.getContent()).getChildren().add(node);
            assertEquals(List.of("pre"), events, "once for the move");
            assertFalse(isListening(scene, pre), "the root's hooks instead of the scene's");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(List.of("pre", "pre", "css", "layout", "post"), events.subList(0, 5)));

        // moved into another scene, so the root of the first scene no longer has the hooks
        var other = FxTestToolkit.runAndWait(() -> new Scene(new StackPane()));
        FxTestToolkit.runAndWait(() -> {
            events.clear();
            ((StackPane) other.getRoot()).getChildren().add(node);
            assertEquals(List.of("pre"), events);
            assertTrue(isListening(other, pre));
        });
        FxTestToolkit.runAndWait(() -> {
            events.clear();
            root.setStyle("-fx-padding: 1");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of(), events, "nothing from the first scene's root");
            ((StackPane) other.getRoot()).getChildren().clear();
            assertFalse(isListening(other, pre), "none left behind");
        });
    }

    // A node gets its scene before the root above it. The hooks still run only once, together with those of the root.
    @FxTest
    public void layoutHooksOnceWithTheRoot() throws Exception {
        var events = new ArrayList<String>();
        var holder = FxTestToolkit.runAndWait(() -> new StackPane());
        var scene = FxTestToolkit.showScene(() -> new Scene(holder), 300, 300);
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> {
            var node = new StackPane();
            LayoutHooks.install(node, () -> events.add("pre"), null);
            holder.getChildren().add(new MobileRoot(node));
            assertEquals(List.of("pre"), events);
        });
    }

    private static boolean isListening(Scene scene, Runnable listener) {
        try {
            var field = Scene.class.getDeclaredField("preLayoutPulseListeners");
            field.setAccessible(true);
            return field.get(scene) instanceof List<?> listeners && listeners.contains(listener);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // records its CSS pass (a style changes the padding) and its layout pass between the hooks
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
