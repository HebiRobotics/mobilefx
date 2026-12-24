package us.hebi.mobilefx.host.diagnostics;

import com.sun.javafx.scene.NodeHelper;
import com.sun.javafx.sg.prism.NGNode;
import javafx.application.Platform;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.host.internal.diagnostics.RenderCountCollector;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Events are counted per frame for the innermost rendering node, and reported with the path and the flags of the node
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class RenderCountersTest {

    @BeforeAll
    public static void startFx() throws Exception {
        System.setProperty("glass.platform", "Headless");
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        started.await();
        Platform.setImplicitExit(false);
    }

    @Test
    public void reportsPerNodeAndFrame() {
        List<String> lines = onFx(() -> {
            var track = new StackPane(new Region());
            track.getStyleClass().add("track");
            track.setOpacity(0.5);
            track.setEffect(new DropShadow());
            var root = new VBox(track);
            root.getStyleClass().add("page");
            var inner = track.getChildren().get(0);

            RenderCountCollector.enter(NodeHelper.getPeer(root));
            RenderCountCollector.enter(NodeHelper.getPeer(track));
            RenderCountCollector.enter(NodeHelper.getPeer(inner));
            RenderCountCollector.recordMask(false, false, 100, 20);
            RenderCountCollector.recordMask(false, false, 100, 20);
            RenderCountCollector.recordMask(true, true, 10, 10);
            RenderCountCollector.exit();
            RenderCountCollector.exit();
            RenderCountCollector.recordOffscreen(200, 100);
            RenderCountCollector.exit();
            RenderCountCollector.enter(NodeHelper.getPeer(new Rectangle()));
            RenderCountCollector.recordNodeOffscreen(50, 50);
            RenderCountCollector.exit();
            RenderCountCollector.cacheRebuild(NodeHelper.getPeer(track), true, 100, 10);

            var report = RenderCounters.getAndClearCounts(root, "test", 2).lines().toList();
            assertEquals(List.of("render-counters test summary frames=0 root-passes=0 zero-area=0"),
                    RenderCounters.getAndClearCounts(root, "test", 0).lines().toList(), "report clears the counts");
            return report;
        });
        assertEquals(List.of(
                "render-counters test offscreen 0.50 10.00 VBox.page -",
                "render-counters test mask-fill 1.00 2.00 VBox.page > StackPane.track > Region -",
                "render-counters test node-offscreen 0.50 1.25 <unmatched> -",
                "render-counters test cache-full 0.50 0.50 VBox.page > StackPane.track opacity=0.50 effect=DropShadow",
                "render-counters test mask-dashed 0.50 0.05 VBox.page > StackPane.track > Region -",
                "render-counters test summary frames=2 root-passes=2 zero-area=0"), lines);
    }

    @Test
    public void reportsRawCountsWithoutFrames() {
        List<String> lines = onFx(() -> {
            var root = new VBox();
            RenderCountCollector.enter(NodeHelper.getPeer(root));
            RenderCountCollector.recordMask(true, false, 10, 100);
            RenderCountCollector.recordMask(true, false, 10, 100);
            RenderCountCollector.exit();
            return RenderCounters.getAndClearCounts(root, "raw", 0).lines().toList();
        });
        assertEquals(List.of(
                "render-counters raw mask-stroke 2.00 2.00 VBox -",
                "render-counters raw summary frames=0 root-passes=1 zero-area=0"), lines);
    }

    @Test
    public void countsEmptyIntersectionsAsNoArea() {
        List<String> lines = onFx(() -> {
            var root = new VBox();
            RenderCountCollector.enter(NodeHelper.getPeer(root));
            RenderCountCollector.recordOffscreen(-100, 50);
            RenderCountCollector.recordOffscreen(-100, -50);
            RenderCountCollector.exit();
            return RenderCounters.getAndClearCounts(root, "empty", 0).lines().toList();
        });
        assertEquals(List.of(
                "render-counters empty offscreen 2.00 0.00 VBox -",
                "render-counters empty summary frames=0 root-passes=1 zero-area=2"), lines);
    }

    @Test
    public void countsZeroAreaEventsPerPage() {
        List<String> summaries = onFx(() -> {
            var root = new VBox();
            RenderCountCollector.enter(NodeHelper.getPeer(root));
            RenderCountCollector.recordMask(true, false, 0, 8);
            RenderCountCollector.recordMask(true, false, 1, 8);
            RenderCountCollector.recordOffscreen(-10, 10);
            RenderCountCollector.exit();
            RenderCountCollector.cacheRebuild(NodeHelper.getPeer(root), false, 100, 0);
            var first = RenderCounters.getAndClearCounts(root, "page", 2).lines().toList();
            var second = RenderCounters.getAndClearCounts(root, "page", 2).lines().toList();
            return List.of(first.get(first.size() - 1), second.get(second.size() - 1));
        });
        assertEquals(List.of(
                "render-counters page summary frames=2 root-passes=1 zero-area=3",
                "render-counters page summary frames=2 root-passes=0 zero-area=0"), summaries);
    }

    @Test
    public void declaresTheCallbackMethods() throws Exception {
        // has to match RenderHooks.Target_RenderCallback in jfx-static-feature
        Method[] methods = {
                RenderCounters.class.getDeclaredMethod("isEnabled"),
                RenderCounters.class.getDeclaredMethod("enter", NGNode.class),
                RenderCounters.class.getDeclaredMethod("exit"),
                RenderCounters.class.getDeclaredMethod("mask", boolean.class, boolean.class, int.class, int.class),
                RenderCounters.class.getDeclaredMethod("offscreen", int.class, int.class),
                RenderCounters.class.getDeclaredMethod("nodeOffscreen", int.class, int.class),
                RenderCounters.class.getDeclaredMethod("cacheRebuild", NGNode.class, boolean.class, int.class, int.class)
        };
        for (Method method : methods) {
            assertTrue(Modifier.isStatic(method.getModifiers()), method.getName());
        }
        assertEquals(boolean.class, methods[0].getReturnType());
    }

    private static <T> T onFx(Supplier<T> work) {
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(work.get());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            return result.get();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

}
