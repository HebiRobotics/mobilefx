package us.hebi.mobile.browser;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobileServiceException;

import java.net.URI;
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
            MobileBrowser.closed(null);
        } finally {
            MobileBrowser.setOnClosed(null, Runnable::run);
        }
        assertEquals(List.of("executor", "listener"), calls);
        assertThrows(NullPointerException.class, () -> MobileBrowser.setOnClosed(() -> {}, null));
    }

    @Test
    public void desktopSignsNobodyIn() {
        URI page = URI.create("https://example.com/authorize?client_id=42");
        assertNull(MobileBrowser.authenticate(page, "com.example.app").getNow(URI.create("https://pending")));
        // completed at once, so the next one is not refused
        assertNull(MobileBrowser.authenticate(page, "x-app+v1.beta").getNow(URI.create("https://pending")));
    }

    @Test
    public void onlyBareCallbackSchemes() {
        URI page = URI.create("https://example.com/authorize");
        assertThrows(IllegalArgumentException.class, () -> MobileBrowser.authenticate(URI.create("myapp://authorize"), "myapp"));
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
        CompletableFuture<URI> systemError = new CompletableFuture<>();
        MobileBrowser.authenticated(MobileBrowser.requests.add(systemError), null, "The operation couldn't be completed");
        assertFailed(systemError);

        CompletableFuture<URI> noUri = new CompletableFuture<>();
        MobileBrowser.authenticated(MobileBrowser.requests.add(noUri), "com.example.app://callback?code=a b", null);
        assertFailed(noUri);

        CompletableFuture<URI> redirect = new CompletableFuture<>();
        MobileBrowser.authenticated(MobileBrowser.requests.add(redirect), "com.example.app://callback?code=42", null);
        assertEquals(URI.create("com.example.app://callback?code=42"), redirect.getNow(null));
    }

    private static void assertFailed(CompletableFuture<URI> result) {
        CompletionException failure = assertThrows(CompletionException.class, () -> result.getNow(null));
        assertEquals(MobileServiceException.Reason.FAILED, assertInstanceOf(MobileServiceException.class, failure.getCause()).getReason());
    }
}
