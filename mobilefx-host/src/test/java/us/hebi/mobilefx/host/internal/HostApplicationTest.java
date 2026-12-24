package us.hebi.mobilefx.host.internal;

import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Dimension2D;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Escape is the system back on the desktop. It runs the back of the app instead of the Escape handling of the root and
 * the shell, but not for a press that a focused control handled. On the desktop mobilefx.safeArea takes a preset or
 * four edges. The Android stage covers the screen from its first layout and is never laid out at the preferred size of
 * the scene. On a phone the scene keeps the screen size after a snapshot. Kiosk mode stays full screen without a
 * cursor. The app gets state changes only after it was active, or from the start when it starts active.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class HostApplicationTest {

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

    @AfterEach
    public void hideStage() {
        HostApplication.app = null;
        HostApplication.wasActive = false;
        onFx(() -> {
            if (stage != null) {
                stage.hide();
            }
            return null;
        });
    }

    @Test
    public void escapeIsTheAppsBack() {
        var backs = new ArrayList<String>();
        List<String> seen = onFx(() -> {
            var field = new TextField();
            var canceling = new TextField();
            // e.g. a field whose formatter cancels the edit
            canceling.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.ESCAPE) {
                    event.consume();
                }
            });
            var root = show(new VBox(field, canceling));
            HostApplication.app = new MobileApplication() {
                @Override
                public void start(MobileRoot root) {
                }

                @Override
                public boolean back(MobileRoot root) {
                    backs.add("back");
                    return true;
                }
            };
            var reached = new ArrayList<String>();
            root.getScene().addEventFilter(KeyEvent.KEY_RELEASED, event -> reached.add(event.getCode().getName()));
            new HostApplication().goBackOnEscape(stage, root);

            press(field, KeyCode.ESCAPE);
            assertEquals(List.of("back"), backs, "from a field that leaves Escape alone");
            assertEquals(List.of(), reached, "not again by the root or the shell");

            press(canceling, KeyCode.ESCAPE);
            assertEquals(List.of("back"), backs, "the field took the press");

            press(field, KeyCode.A);
            press(root, KeyCode.ESCAPE);
            assertEquals(List.of("back", "back"), backs, "on the root");
            return reached;
        });
        assertEquals(List.of("A"), seen, "other keys go on");
    }

    @Test
    public void parsesTheSafeArea() {
        assertEquals(new Insets(59, 0, 34, 0), HostApplication.parseSafeArea("iphone"));
        assertEquals(new Insets(124 / 3.25, 0, 137 / 3.25, 0), HostApplication.parseSafeArea("android-tall"));
        assertEquals(new Insets(24, 0, 48.5, 0), HostApplication.parseSafeArea("24, 0,48.5,0"));
        assertNull(HostApplication.parseSafeArea(null));
        assertNull(HostApplication.parseSafeArea(""));
        var unknown = assertThrows(IllegalArgumentException.class, () -> HostApplication.parseSafeArea("pixel"));
        assertTrue(unknown.getMessage().contains("iphone, android-tall or top,right,bottom,left"), unknown.getMessage());
        assertThrows(IllegalArgumentException.class, () -> HostApplication.parseSafeArea("59,0,34"));
        assertThrows(IllegalArgumentException.class, () -> HostApplication.parseSafeArea("59,0,34,a"));
    }

    @Test
    public void androidStageCoversTheScreenBeforeItShows() {
        List<Double> widths = onFx(() -> {
            // the preferred size of the sampler on the S20
            var content = new Region();
            content.setPrefSize(660, 2762);
            var root = new MobileRoot(content);
            var laidOut = new ArrayList<Double>();
            root.widthProperty().addListener((obs, old, width) -> laidOut.add(width.doubleValue()));
            stage = new Stage();
            HostApplication.coverScreen(stage, root, new Rectangle2D(0, 0, 360, 800));
            stage.show();
            assertEquals(new Rectangle2D(0, 0, 360, 800), new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()));
            return laidOut;
        });
        assertEquals(List.of(360.0), widths, "never at the preferred width");
    }

    // a first page without a preferred size, then one that prefers more than the screen
    @Test
    public void phoneSceneKeepsItsSizeThroughASnapshot() {
        onFx(() -> {
            var screen = new Rectangle2D(0, 0, 393, 852);
            assertEquals(new Dimension2D(1280, 901), sizeAfterSnapshot(new Scene(new MobileRoot()), screen), "a scene without a size does not");
            assertEquals(new Dimension2D(393, 852), sizeAfterSnapshot(HostApplication.createScreenScene(new MobileRoot(), screen), screen));
            return null;
        });
    }

    private static Dimension2D sizeAfterSnapshot(Scene scene, Rectangle2D window) {
        var root = (MobileRoot) scene.getRoot();
        root.setContent(new Region());
        stage = new Stage();
        stage.setScene(scene);
        stage.setWidth(window.getWidth());
        stage.setHeight(window.getHeight());
        stage.show();
        assertEquals(new Dimension2D(window.getWidth(), window.getHeight()), new Dimension2D(scene.getWidth(), scene.getHeight()), "the window's");

        var page = new Region();
        page.setPrefSize(1280, 901);
        root.setContent(page);
        page.snapshot(null, null);
        var size = new Dimension2D(scene.getWidth(), scene.getHeight());
        stage.hide();
        return size;
    }

    @Test
    public void kioskStaysFullScreenWithoutACursor() {
        assertFalse(HostApplication.isKiosk(), "off without the property");
        onFx(() -> {
            show(new VBox());
            HostApplication.enterKiosk(stage);
            assertTrue(stage.isFullScreen());
            assertEquals(KeyCombination.NO_MATCH, stage.getFullScreenExitKeyCombination(), "no exit key");
            assertEquals("", stage.getFullScreenExitHint());
            assertEquals(Cursor.NONE, stage.getScene().getCursor());
            return null;
        });
    }

    @Test
    public void statesReachTheAppOnceItWasActive() {
        var calls = new ArrayList<String>();
        HostApplication.app = new MobileApplication() {
            @Override
            public void start(MobileRoot root) {
            }

            @Override
            public void onForeground() {
                calls.add("onForeground");
            }

            @Override
            public void onActive() {
                calls.add("onActive");
            }

            @Override
            public void onInactive() {
                calls.add("onInactive");
            }

            @Override
            public void onBackground() {
                calls.add("onBackground");
            }
        };
        // iOS starts in the background and launches JavaFX once the scene comes to the foreground
        HostApplication.notifyApp(AppState.BACKGROUND, AppState.INACTIVE);
        HostApplication.notifyApp(AppState.INACTIVE, AppState.ACTIVE);
        assertEquals(List.of(), calls, "the start");

        HostApplication.notifyApp(AppState.ACTIVE, AppState.INACTIVE);
        HostApplication.notifyApp(AppState.INACTIVE, AppState.BACKGROUND);
        HostApplication.notifyApp(AppState.BACKGROUND, AppState.ACTIVE);
        assertEquals(List.of("onInactive", "onBackground", "onForeground", "onActive"), calls);
    }

    @Test
    public void appThatStartsActiveGetsTheFirstChange() {
        var calls = new ArrayList<String>();
        HostApplication.app = new MobileApplication() {
            @Override
            public void start(MobileRoot root) {
            }

            @Override
            public void onInactive() {
                calls.add("onInactive");
            }
        };
        // the desktop starts active, without a change to it
        try {
            onFx(() -> {
                HostApplication.addHostListeners(new MobileRoot());
                return null;
            });
            HostApplication.notifyApp(AppState.ACTIVE, AppState.INACTIVE);
            assertEquals(List.of("onInactive"), calls);
        } finally {
            onFx(() -> {
                MobileFx.setBackHandler(null);
                return null;
            });
        }
    }

    // Sets up Escape as the back of the app, for tests outside of this package. They set HostApplication.app back to
    // null afterwards
    public static void escapeGoesBack(MobileApplication app, Stage stage, MobileRoot root) {
        HostApplication.app = app;
        new HostApplication().goBackOnEscape(stage, root);
    }

    public static void press(Node target, KeyCode key) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", key, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", key, false, false, false, false));
    }

    private static MobileRoot show(Node content) {
        stage = new Stage();
        var root = new MobileRoot(content);
        stage.setScene(new Scene(root, 360, 640));
        stage.show();
        return root;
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

    private static Stage stage;

}
