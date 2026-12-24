package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.internal.NativeHandles;

import java.util.ArrayList;
import java.util.List;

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

    @Test
    public void countsOpenUntilTheFirstClose() {
        int before = openViews();
        NativeViewHandle view = NativeViewHandle.of(9);
        NativeViewHandle.of(0).close();
        assertEquals(before + 1, openViews());
        view.close();
        view.close();
        assertEquals(before, openViews());
    }

    @Test
    public void appearanceGoesToTheHandler() {
        List<MobilePlatform.Appearance> seen = new ArrayList<>();
        NativeViewHandle view = NativeViewHandle.of(5);
        view.setAppearanceHandler(seen::add);
        view.setAppearance(MobilePlatform.Appearance.DARK);
        view.setAppearance(MobilePlatform.Appearance.SYSTEM);
        view.close();
        view.setAppearance(MobilePlatform.Appearance.LIGHT);
        NativeViewHandle none = NativeViewHandle.of(0);
        none.setAppearanceHandler(seen::add);
        none.setAppearance(MobilePlatform.Appearance.LIGHT);
        assertEquals(List.of(MobilePlatform.Appearance.DARK, MobilePlatform.Appearance.SYSTEM), seen);
    }

    private static int openViews() {
        return NativeHandles.getOpenCounts().getOrDefault("native view", 0);
    }

    private static void useAndClose(NativeViewHandle view) {
        view.setFrame(10, 20, 300, 200);
        view.setShown(false);
        view.setShown(true);
        view.setInteractive(false);
        view.setAppearance(MobilePlatform.Appearance.DARK);
        view.close();
        view.close();
    }

}
