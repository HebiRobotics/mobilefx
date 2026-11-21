package us.hebi.mobile.browser;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MobileBrowserTest {

    @Test
    public void desktopOpensNothing() {
        assertFalse(MobileBrowser.isAvailable());
        MobileBrowser.open(URI.create("https://example.com/item/42"));
        MobileBrowser.open(URI.create("HTTP://example.com"), MobileBrowser.Options.DEFAULT.withReaderMode(true));
        MobileBrowser.close();
    }

    @Test
    public void onlyWebUris() {
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open(URI.create("mailto:someone@example.com")));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open(URI.create("file:///tmp/page.html")));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open(URI.create("/relative/page.html")));
    }

    @Test
    public void optionsCopy() {
        MobileBrowser.Options options = MobileBrowser.Options.DEFAULT;
        assertNull(options.getToolbarColor());
        assertFalse(options.isShowTitle());
        assertFalse(options.isReaderMode());

        MobileBrowser.Options colored = options.withToolbarColor(0xFFE96E38).withShowTitle(true);
        assertEquals(0xFFE96E38, colored.getToolbarColor());
        assertTrue(colored.isShowTitle());
        assertFalse(colored.isReaderMode());
        assertNull(options.getToolbarColor());
        assertNull(colored.withToolbarColor(null).getToolbarColor());
    }

    @Test
    public void closedRunsOnTheExecutor() {
        List<String> calls = new ArrayList<>();
        MobileBrowser.setOnClosed(() -> calls.add("listener"), task -> {
            calls.add("executor");
            task.run();
        });
        try {
            MobileBrowser.closed(null);
        } finally {
            MobileBrowser.setOnClosed(null, Runnable::run);
        }
        assertEquals(List.of("executor", "listener"), calls);
        assertThrows(NullPointerException.class, () -> MobileBrowser.setOnClosed(() -> {}, null));
    }
}
