package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.MobileRoot;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop window's title defaults to the app class's name, and the default back closes a popup before the sheet
 * it opened from
 *
 * @author Florian Enner
 * @since 26 Oct 2026
 */
public class MobileApplicationTest {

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
    public void desktopTitleIsTheClassName() {
        assertEquals("Notes", new Notes().desktopTitle());
    }

    @Test
    public void backClosesThePopupOverASheetFirst() {
        onFx(() -> {
            var page = new StackPane();
            stage = new Stage();
            var root = new MobileRoot(page);
            stage.setScene(new Scene(root, 360, 640));
            stage.show();

            var opener = new Button("More");
            var sheet = new BottomSheet().content(opener);
            sheet.show(page);
            var menu = new ContextMenu(new MenuItem("One"));
            menu.show(opener, 10, 10);

            var app = new Notes();
            assertTrue(app.back(root));
            assertFalse(menu.isShowing(), "the popup");
            assertTrue(sheet.isShowing(), "not the sheet under it");
            assertTrue(app.back(root));
            assertFalse(sheet.isShowing(), "then the sheet");
            return null;
        });
    }

    private static class Notes implements MobileApplication {
        @Override
        public void start(MobileRoot root) {
        }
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
