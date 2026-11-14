package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * On the desktop landscape follows the app's window
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class MobileFxTest {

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

    @AfterEach
    public void hide() {
        onFx(() -> {
            if (stage != null) {
                stage.hide();
            }
            return null;
        });
    }

    @Test
    public void landscapeFollowsTheWindow() {
        onFx(() -> {
            stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 400, 800));
            stage.show();
            MobileFx.followStage(stage);
            assertFalse(MobileFx.landscapeProperty().get(), "400x800");

            stage.setWidth(800);
            stage.setHeight(400);
            assertTrue(MobileFx.landscapeProperty().get(), "800x400");

            stage.setWidth(400);
            stage.setHeight(800);
            assertFalse(MobileFx.landscapeProperty().get(), "back to 400x800");
            return null;
        });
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

    private static Stage stage;

}
