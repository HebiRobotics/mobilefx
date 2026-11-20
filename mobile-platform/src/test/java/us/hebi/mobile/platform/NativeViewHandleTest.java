package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A handle without a view, a closed one and one on the JVM, whose missing natives do nothing
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeViewHandleTest {

    @Test
    public void noViewAndClosedDoNothing() {
        assertDoesNotThrow(() -> useAndClose(NativeViewHandle.of(0)));
        NativeViewHandle closed = NativeViewHandle.of(1);
        closed.close();
        assertTrue(closed.isClosed());
        assertDoesNotThrow(() -> useAndClose(closed));
    }

    @Test
    public void viewOnTheJvmDoesNothing() {
        assertDoesNotThrow(() -> useAndClose(NativeViewHandle.of(7)));
    }

    @Test
    public void closesInTryWithResources() {
        NativeViewHandle outer;
        try (NativeViewHandle view = NativeViewHandle.of(3)) {
            outer = view;
            assertEquals(3, view.getId());
        }
        assertTrue(outer.isClosed());
        assertEquals(0, outer.getId());
    }

    private static void useAndClose(NativeViewHandle view) {
        view.setFrame(10, 20, 300, 200);
        view.setShown(false);
        view.setShown(true);
        view.setInteractive(false);
        view.close();
        view.close();
    }

}
