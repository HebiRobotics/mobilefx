package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The contextual bar ends once, by its close button or by Back, and tells the page each time
 *
 * @author Florian Enner
 * @since 31 Oct 2026
 */
public class TopAppBarContextualTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void closeEndsItOnce() {
        FxTestToolkit.runAndWait(() -> {
            var bar = new TopAppBar("3 selected");
            var closed = new AtomicInteger();
            bar.setOnContextualClose(event -> {
                assertFalse(bar.isContextual(), "ended before the handler");
                closed.incrementAndGet();
            });
            assertFalse(bar.closeContextual(), "not contextual");
            assertEquals(0, closed.get());

            bar.setContextual(true);
            assertTrue(bar.closeContextual());
            assertFalse(bar.isContextual());
            assertEquals(1, closed.get());
            assertFalse(bar.closeContextual(), "already ended");
            assertEquals(1, closed.get());

            bar.setContextual(true);
            bar.lookup(".navigation > .icon-button").executeAccessibleAction(AccessibleAction.FIRE);
            assertFalse(bar.isContextual());
            assertEquals(2, closed.get(), "the close button");
        });
    }

}
