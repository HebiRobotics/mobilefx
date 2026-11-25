package us.hebi.mobilefx.host.internal.gtk;

import com.sun.glass.ui.View;
import com.sun.glass.ui.Window;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static com.sun.glass.events.MouseEvent.*;
import static com.sun.glass.events.TouchEvent.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Every touch of a view goes to it with the others as still, and the first one also as a mouse
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
public class GtkTouchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        System.setProperty("glass.platform", "Headless");
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        assertTrue(started.await(10, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    @BeforeEach
    public void show() {
        onFx(() -> {
            first = showStage();
            second = showStage();
            return null;
        });
        // Headless glass sends a shown view a mouse exit later
        onFx(GtkTouchTest::take);
    }

    @AfterEach
    public void hide() {
        onFx(() -> {
            for (Stage stage : stages) {
                stage.hide();
            }
            stages.clear();
            return null;
        });
    }

    @Test
    public void firstTouchIsAlsoTheMouse() {
        onFx(() -> {
            press(first, 1, 10, 20);
            assertEquals(List.of("begin 1", next(TOUCH_PRESSED, 1, 10, 20), "end",
                    mouse(ENTER, 10, 20), mouse(DOWN, 10, 20)), take());

            press(first, 2, 30, 40);
            assertEquals(List.of("begin 2", next(TOUCH_STILL, 1, 10, 20), next(TOUCH_PRESSED, 2, 30, 40), "end"), take(),
                    "no mouse for the second");

            touch(TOUCH_MOVED, first, 1, 11, 21, false);
            assertEquals(List.of("begin 2", next(TOUCH_MOVED, 1, 11, 21), next(TOUCH_STILL, 2, 30, 40), "end",
                    mouse(DRAG, 11, 21)), take());

            touch(TOUCH_RELEASED, first, 1, 12, 22, false);
            assertEquals(List.of("begin 2", next(TOUCH_RELEASED, 1, 12, 22), next(TOUCH_STILL, 2, 30, 40), "end",
                    mouse(UP, 12, 22), mouse(EXIT, 12, 22)), take());

            touch(TOUCH_MOVED, first, 2, 31, 41, false);
            touch(TOUCH_RELEASED, first, 2, 31, 41, false);
            assertEquals(List.of("begin 1", next(TOUCH_MOVED, 2, 31, 41), "end",
                    "begin 1", next(TOUCH_RELEASED, 2, 31, 41), "end"), take(), "no mouse for the second after the first");
            return null;
        });
    }

    @Test
    public void canceledTouchLeavesTheView() {
        onFx(() -> {
            press(first, 1, 10, 20);
            take();
            touch(TOUCH_RELEASED, first, 1, 12, 22, true);
            assertEquals(List.of("begin 1", next(TOUCH_RELEASED, 1, 12, 22), "end",
                    mouse(DRAG, -1, -1), mouse(UP, -1, -1), mouse(EXIT, -1, -1)), take());
            return null;
        });
    }

    @Test
    public void ignoresUnknownWindows() {
        onFx(() -> {
            GtkTouch.touch(TOUCH_PRESSED, -1, 1, 10, 20, 110, 120, 0, false);
            GtkTouch.touch(TOUCH_MOVED, -1, 1, 11, 21, 111, 121, 0, false);
            GtkTouch.touch(TOUCH_RELEASED, -1, 1, 11, 21, 111, 121, 0, false);
            assertEquals(List.of(), take());
            return null;
        });
    }

    @Test
    public void countsPerView() {
        onFx(() -> {
            press(first, 1, 10, 20);
            take();
            press(second, 2, 30, 40);
            assertEquals(List.of("begin 1", next(TOUCH_PRESSED, 2, 30, 40), "end"), take());
            touch(TOUCH_RELEASED, second, 2, 30, 40, false);
            touch(TOUCH_RELEASED, first, 1, 10, 20, false);
            assertEquals(List.of("begin 1", next(TOUCH_RELEASED, 2, 30, 40), "end",
                    "begin 1", next(TOUCH_RELEASED, 1, 10, 20), "end", mouse(UP, 10, 20), mouse(EXIT, 10, 20)), take());
            return null;
        });
    }

    private static void press(Window window, long id, int x, int y) {
        touch(TOUCH_PRESSED, window, id, x, y, false);
    }

    // The view sits at (100, 100) on the screen
    private static void touch(int type, Window window, long id, int x, int y, boolean canceled) {
        GtkTouch.touch(type, window.getNativeWindow(), id, x, y, x + 100, y + 100, 0, canceled);
    }

    private static String next(int type, long id, int x, int y) {
        return "next " + type + " " + id + " " + x + "," + y + " " + (x + 100) + "," + (y + 100);
    }

    private static String mouse(int type, int x, int y) {
        return "mouse " + type + " " + x + "," + y + " " + (x + 100) + "," + (y + 100);
    }

    private static List<String> take() {
        var taken = List.copyOf(events);
        events.clear();
        return taken;
    }

    private static Window showStage() {
        var before = new ArrayList<>(Window.getWindows());
        var stage = new Stage();
        stage.setScene(new Scene(new Region(), 360, 640));
        stage.show();
        stages.add(stage);
        Window window = Window.getWindows().stream().filter(w -> !before.contains(w)).findFirst().orElseThrow();
        window.getView().setEventHandler(new View.EventHandler() {
            @Override
            public void handleBeginTouchEvent(View view, long time, int modifiers, boolean isDirect, int touchEventCount) {
                events.add("begin " + touchEventCount);
            }

            @Override
            public void handleNextTouchEvent(View view, long time, int type, long touchId, int x, int y, int xAbs, int yAbs) {
                events.add("next " + type + " " + touchId + " " + x + "," + y + " " + xAbs + "," + yAbs);
            }

            @Override
            public void handleEndTouchEvent(View view, long time) {
                events.add("end");
            }

            @Override
            public void handleMouseEvent(View view, long time, int type, int button, int x, int y, int xAbs, int yAbs,
                                         int modifiers, boolean isPopupTrigger, boolean isSynthesized) {
                events.add("mouse " + type + " " + x + "," + y + " " + xAbs + "," + yAbs);
            }
        });
        return window;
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
            return result.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static final List<Stage> stages = new ArrayList<>();
    private static final List<String> events = new ArrayList<>();
    private static Window first, second;

}
