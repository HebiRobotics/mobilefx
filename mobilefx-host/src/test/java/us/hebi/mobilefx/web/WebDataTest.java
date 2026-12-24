package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.net.HttpCookie;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cookies go to the platform as one Set-Cookie line and come back as HttpCookies filtered by URL. The calls complete
 * with the events from the native side.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebDataTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void setCookieLineHasEveryAttribute() {
        var cookie = new HttpCookie("a", "b");
        cookie.setDomain(".example.com");
        cookie.setPath("/");
        cookie.setMaxAge(3600);
        cookie.setSecure(true);
        cookie.setHttpOnly(true);
        assertEquals("a=b; Domain=.example.com; Path=/; Max-Age=3600; Expires=Fri, 20 Nov 2026 13:00:00 GMT; Secure; HttpOnly",
                WebData.formatCookie(cookie, NOW));
        assertEquals("a=b", WebData.formatCookie(new HttpCookie("a", "b"), NOW), "no expiry for -1");
        cookie = new HttpCookie("a", "");
        cookie.setMaxAge(0);
        assertEquals("a=; Max-Age=0; Expires=Fri, 20 Nov 2026 12:00:00 GMT", WebData.formatCookie(cookie, NOW));
    }

    @Test
    public void setCookieLineRejectsInjection() {
        for (String value : List.of("b; Domain=evil.com", "b,c=d", "b\r\nSet-Cookie: c=d")) {
            assertThrows(IllegalArgumentException.class, () -> WebData.formatCookie(new HttpCookie("a", value), NOW), value);
        }
        var cookie = new HttpCookie("a", "b");
        cookie.setPath("/; Secure");
        assertThrows(IllegalArgumentException.class, () -> WebData.formatCookie(cookie, NOW));
    }

    @Test
    public void parseCookiesTurnsExpiresIntoMaxAge() {
        var cookies = WebData.parseCookies("""
                [{"name":"a","value":"1","domain":".example.com","path":"/app","secure":true,"httpOnly":true,
                  "expires":%d},
                 {"name":"bad name","value":"2"},
                 {"name":"b","value":"3"},
                 {"name":"c","value":"4","expires":%d}]
                """.formatted(NOW.getEpochSecond() + 60, NOW.getEpochSecond() - 60), NOW);
        assertEquals(3, cookies.size(), "bad name skipped");
        var a = cookies.get(0);
        assertEquals("a", a.getName());
        assertEquals("1", a.getValue());
        assertEquals(".example.com", a.getDomain());
        assertEquals("/app", a.getPath());
        assertTrue(a.getSecure());
        assertTrue(a.isHttpOnly());
        assertEquals(60, a.getMaxAge());
        var b = cookies.get(1);
        assertEquals("3", b.getValue());
        assertNull(b.getDomain());
        assertFalse(b.getSecure());
        assertEquals(-1, b.getMaxAge(), "session cookie");
        assertEquals(0, cookies.get(2).getMaxAge(), "expired");
    }

    @Test
    public void matchesDomainPathAndSecure() {
        var cookie = new HttpCookie("a", "1");
        cookie.setDomain(".example.com");
        cookie.setPath("/app");
        assertTrue(WebData.matches(cookie, URI.create("http://www.example.com/app/page")));
        assertFalse(WebData.matches(cookie, URI.create("http://www.other.com/app")), "domain");
        assertFalse(WebData.matches(cookie, URI.create("http://www.example.com/")), "path");
        assertFalse(WebData.matches(cookie, URI.create("http://www.example.com/apple")), "path boundary");
        assertTrue(WebData.matches(cookie, URI.create("http://www.example.com/app")));
        cookie.setPath(null);
        assertTrue(WebData.matches(cookie, URI.create("http://www.example.com")));
        cookie.setSecure(true);
        assertFalse(WebData.matches(cookie, URI.create("http://www.example.com/")), "secure over http");
        assertTrue(WebData.matches(cookie, URI.create("https://www.example.com/")));
        assertTrue(WebData.matches(new HttpCookie("b", "2"), URI.create("http://anywhere.org/")), "no domain");
    }

    @Test
    public void eventsCompleteTheOpenCalls() {
        var cookies = new CompletableFuture<List<HttpCookie>>();
        var failed = new CompletableFuture<List<HttpCookie>>();
        var cleared = new CompletableFuture<Void>();
        var notCleared = new CompletableFuture<Void>();
        WebData.cookieCalls.put(1001L, cookies);
        WebData.cookieCalls.put(1002L, failed);
        WebData.dataCalls.put(1003L, cleared);
        WebData.dataCalls.put(1004L, notCleared);
        WebData.handleCookiesArrived(1001, "[{\"name\":\"a\",\"value\":\"1\"}]");
        WebData.handleCookiesArrived(1002, null);
        WebData.handleDataDone(1003, true);
        WebData.handleDataDone(1004, false);
        WebData.handleDataDone(1005, true);
        assertEquals("1", cookies.join().getFirst().getValue());
        assertEquals(Exception.class, failed.exceptionNow().getClass());
        assertNull(cleared.join());
        assertEquals(Exception.class, notCleared.exceptionNow().getClass());
        assertTrue(WebData.cookieCalls.isEmpty() && WebData.dataCalls.isEmpty());
    }

    @Test
    public void desktopHasNoWebData() {
        FxTestToolkit.runAndWait(() -> {
            for (var future : List.of(WebData.getCookies("https://example.com"), WebData.setCookie("https://example.com",
                    new HttpCookie("a", "1")), WebData.clearCookies(), WebData.clearCache(), WebData.clearStorage())) {
                assertInstanceOf(UnsupportedOperationException.class, future.exceptionNow());
            }
        });
        assertThrows(IllegalStateException.class, WebData::clearCache, "off the FX thread");
    }

    private static final Instant NOW = Instant.parse("2026-11-20T12:00:00Z");

}
