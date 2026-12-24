package us.hebi.mobile.browser;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobileServiceException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MobileBrowserTest {

    @Test
    public void desktopOpensNothing() {
        assertFalse(MobileBrowser.isAvailable());
        MobileBrowser.open("https://example.com/item/42");
        MobileBrowser.open("HTTP://example.com", MobileBrowser.Options.DEFAULT.withReaderMode(true));
        MobileBrowser.close();
    }

    @Test
    public void onlyWebUris() {
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open("mailto:someone@example.com"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open("file:///tmp/page.html"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open("/relative/page.html"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.open("https://example.com/a page"));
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
    public void optionsDefaultToEachSystem() {
        MobileBrowser.Options options = MobileBrowser.Options.DEFAULT;
        assertTrue(options.isBarCollapsing());
        assertNull(options.getControlsColor());
        assertEquals(MobileBrowser.Options.DismissButton.DONE, options.getDismissButton());
        assertTrue(options.isShowShareButton());

        MobileBrowser.Options changed = options.withBarCollapsing(false)
                .withControlsColor(0xFF2B2B2B)
                .withDismissButton(MobileBrowser.Options.DismissButton.CLOSE)
                .withShowShareButton(false);
        assertFalse(changed.isBarCollapsing());
        assertEquals(0xFF2B2B2B, changed.getControlsColor());
        assertEquals(MobileBrowser.Options.DismissButton.CLOSE, changed.getDismissButton());
        assertFalse(changed.isShowShareButton());
        assertNull(changed.getToolbarColor());
        assertTrue(options.isBarCollapsing());
        assertNull(changed.withControlsColor(null).getControlsColor());
        assertThrows(NullPointerException.class, () -> options.withDismissButton(null));
    }

    @Test
    public void closedRunsOnTheExecutor() {
        List<String> calls = new ArrayList<>();
        MobileBrowser.setOnClosed(() -> calls.add("listener"), task -> {
            calls.add("executor");
            task.run();
        });
        try {
            MobileBrowser.onClosed(null);
        } finally {
            MobileBrowser.setOnClosed(null, Runnable::run);
        }
        assertEquals(List.of("executor", "listener"), calls);
        assertThrows(NullPointerException.class, () -> MobileBrowser.setOnClosed(() -> {}, null));
    }

    @Test
    public void desktopSignsNobodyIn() {
        String page = "https://example.com/authorize?client_id=42";
        assertNull(MobileBrowser.authenticate(page, "com.example.app").getNow("https://pending"));
        // completed at once, so the next one is not refused
        assertNull(MobileBrowser.authenticate(page, "x-app+v1.beta").getNow("https://pending"));
    }

    @Test
    public void onlyBareCallbackSchemes() {
        String page = "https://example.com/authorize";
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate("myapp://authorize", "myapp"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, "myapp://"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, "1app"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, "my app"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, ""));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, "HTTPS"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, "com.Example.app"));
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(page, "http"));
        assertThrows(NullPointerException.class, () -> MobileBrowser.authenticate(page, null));
    }

    @Test
    public void failedSignInsAreServiceFailures() {
        CompletableFuture<String> systemError = new CompletableFuture<>();
        MobileBrowser.onAuthenticated(MobileBrowser.requests.add(systemError), null, "The operation couldn't be completed");
        assertFailed(systemError);
    }

    @Test
    public void redirectsArriveAsTheSystemGaveThem() {
        CompletableFuture<String> unparsable = new CompletableFuture<>();
        MobileBrowser.onAuthenticated(MobileBrowser.requests.add(unparsable), "com.example.app://callback?code=a b", null);
        assertEquals("com.example.app://callback?code=a b", unparsable.getNow(null));

        CompletableFuture<String> redirect = new CompletableFuture<>();
        MobileBrowser.onAuthenticated(MobileBrowser.requests.add(redirect), "com.example.app://callback?code=42", null);
        assertEquals("com.example.app://callback?code=42", redirect.getNow(null));
    }

    private static void assertFailed(CompletableFuture<String> result) {
        CompletionException failure = assertThrows(CompletionException.class, () -> result.getNow(null));
        assertEquals(MobileServiceException.Reason.FAILED, assertInstanceOf(MobileServiceException.class, failure.getCause()).getReason());
    }
}
