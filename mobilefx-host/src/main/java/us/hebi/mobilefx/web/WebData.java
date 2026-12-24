package us.hebi.mobilefx.web;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.host.internal.FxThread;

import java.net.HttpCookie;
import java.net.URI;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The cookies, cache, and storage that all web views of the app share. The platform stores the cookies, so they are
 * separate from java.net.CookieHandler. Web views block third-party cookies on both platforms.
 * <p>
 * WebData has to be used on the FX thread. The returned futures also complete on the FX thread, and they fail with a
 * plain Exception if the platform fails. On the desktop they complete exceptionally right away with an
 * UnsupportedOperationException.
 * <p>
 * This uses android.webkit.CookieManager and WebStorage on Android, and WKWebsiteDataStore on iOS.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebData {

    /** Returns the cookies that the platform would send to the url. On Android they only have a name and a value. */
    public static CompletableFuture<List<HttpCookie>> getCookies(String url) {
        FxThread.checkThread();
        var uri = URI.create(url);
        var result = new FxFuture<List<HttpCookie>>();
        if (failOnDesktop(result)) {
            return result;
        }
        var cookies = new CompletableFuture<List<HttpCookie>>();
        cookies.whenComplete((list, error) -> {
            if (error != null) {
                result.completeExceptionally(error);
            } else {
                list.removeIf(cookie -> !matches(cookie, uri));
                result.complete(list);
            }
        });
        long call = ++lastCall;
        cookieCalls.put(call, cookies);
        try (var url0 = MobileNatives.toCString(url)) {
            getCookies0(call, url0.get());
        }
        return result;
    }

    /**
     * Stores the cookie for the url. A maxAge of 0 removes the cookie. SameSite is not set, because HttpCookie does not
     * have it.
     *
     * @throws IllegalArgumentException for a value, domain, or path with ';', ',', or a control character
     */
    public static CompletableFuture<Void> setCookie(String url, HttpCookie cookie) {
        FxThread.checkThread();
        String line = formatCookie(cookie, Instant.now());
        var result = new FxFuture<Void>();
        if (failOnDesktop(result)) {
            return result;
        }
        long call = ++lastCall;
        dataCalls.put(call, result);
        try (var url0 = MobileNatives.toCString(url); var line0 = MobileNatives.toCString(line)) {
            setCookie0(call, url0.get(), line0.get());
        }
        return result;
    }

    /** Removes all cookies */
    public static CompletableFuture<Void> clearCookies() {
        return clearData(CLEAR_COOKIES);
    }

    /** Removes the HTTP cache */
    public static CompletableFuture<Void> clearCache() {
        return clearData(CLEAR_CACHE);
    }

    /** Removes localStorage, sessionStorage, IndexedDB, and service workers */
    public static CompletableFuture<Void> clearStorage() {
        return clearData(CLEAR_STORAGE);
    }

    private static CompletableFuture<Void> clearData(int types) {
        FxThread.checkThread();
        var result = new FxFuture<Void>();
        if (failOnDesktop(result)) {
            return result;
        }
        long call = ++lastCall;
        dataCalls.put(call, result);
        clearData0(call, types);
        return result;
    }

    // completes the result at once on the desktop, which has no web data
    private static boolean failOnDesktop(CompletableFuture<?> result) {
        if (MobilePlatform.isMobile()) {
            return false;
        }
        result.completeExceptionally(new UnsupportedOperationException("no web data on the desktop"));
        return true;
    }

    static String formatCookie(HttpCookie cookie, Instant now) {
        var line = new StringBuilder(cookie.getName()).append('=').append(checkAttribute(cookie.getValue()));
        if (cookie.getDomain() != null) {
            line.append("; Domain=").append(checkAttribute(cookie.getDomain()));
        }
        if (cookie.getPath() != null) {
            line.append("; Path=").append(checkAttribute(cookie.getPath()));
        }
        if (cookie.getMaxAge() >= 0) {
            line.append("; Max-Age=").append(cookie.getMaxAge());
            line.append("; Expires=").append(EXPIRES.format(now.plusSeconds(cookie.getMaxAge()).atOffset(ZoneOffset.UTC)));
        }
        if (cookie.getSecure()) {
            line.append("; Secure");
        }
        if (cookie.isHttpOnly()) {
            line.append("; HttpOnly");
        }
        return line.toString();
    }

    private static String checkAttribute(String value) {
        if (value == null) {
            return "";
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ';' || c == ',' || c < 0x20 || c == 0x7f) {
                throw new IllegalArgumentException("not allowed in a cookie: " + value);
            }
        }
        return value;
    }

    static List<HttpCookie> parseCookies(String json, Instant now) {
        var cookies = new ArrayList<HttpCookie>();
        for (Object entry : (List<?>) WebJson.parse(json)) {
            var map = (Map<?, ?>) entry;
            HttpCookie cookie;
            try {
                cookie = new HttpCookie((String) map.get("name"), (String) map.get("value"));
            } catch (IllegalArgumentException e) {
                logger.log(System.Logger.Level.WARNING, "skipped cookie " + map.get("name"), e);
                continue;
            }
            cookie.setDomain((String) map.get("domain"));
            cookie.setPath((String) map.get("path"));
            cookie.setSecure(Boolean.TRUE.equals(map.get("secure")));
            cookie.setHttpOnly(Boolean.TRUE.equals(map.get("httpOnly")));
            if (map.get("expires") instanceof Number expires) {
                cookie.setMaxAge(Math.max(0, expires.longValue() - now.getEpochSecond()));
            }
            cookies.add(cookie);
        }
        return cookies;
    }

    // Android already filters by url and returns cookies without a domain
    static boolean matches(HttpCookie cookie, URI url) {
        if (cookie.getDomain() == null) {
            return true;
        }
        String path = url.getPath() == null || url.getPath().isEmpty() ? "/" : url.getPath();
        return HttpCookie.domainMatches(cookie.getDomain(), url.getHost())
                && (cookie.getPath() == null || matchesPath(cookie.getPath(), path))
                && (!cookie.getSecure() || "https".equalsIgnoreCase(url.getScheme()));
    }

    // RFC 6265 5.1.4: /app matches /app and /app/page, not /apple
    private static boolean matchesPath(String cookiePath, String path) {
        return path.startsWith(cookiePath) && (path.length() == cookiePath.length() || cookiePath.endsWith("/")
                || path.charAt(cookiePath.length()) == '/');
    }

    // json is null when the platform failed
    static void handleCookiesArrived(long call, String json) {
        var result = cookieCalls.remove(call);
        if (result == null) {
            return;
        }
        if (json == null) {
            result.completeExceptionally(new Exception("cookies not read"));
            return;
        }
        try {
            result.complete(parseCookies(json, Instant.now()));
        } catch (RuntimeException e) {
            result.completeExceptionally(new Exception("bad cookies " + json, e));
        }
    }

    static void handleDataDone(long call, boolean ok) {
        var result = dataCalls.remove(call);
        if (result == null) {
            return;
        }
        if (ok) {
            result.complete(null);
        } else {
            result.completeExceptionally(new Exception("web data not changed"));
        }
    }

    private WebData() {
    }

    // the open calls, FX thread only
    static final Map<Long, CompletableFuture<List<HttpCookie>>> cookieCalls = new HashMap<>();
    static final Map<Long, CompletableFuture<Void>> dataCalls = new HashMap<>();
    private static long lastCall;
    private static final int CLEAR_COOKIES = 1;
    private static final int CLEAR_CACHE = 2;
    private static final int CLEAR_STORAGE = 4;
    private static final DateTimeFormatter EXPIRES = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
    private static final System.Logger logger = System.getLogger("mobilefx-web");

    // ================== UPCALLS ==================

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onCookies(IsolateThread thread, long call, CCharPointer json) {
        String json0 = CTypeConversion.toJavaString(json);
        FxThread.runOnFx(() -> handleCookiesArrived(call, json0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onDataDone(IsolateThread thread, long call, int ok) {
        FxThread.runOnFx(() -> handleDataDone(call, ok != 0));
    }

    // ================== NATIVE SECTION ==================

    private static void getCookies0(long call, CCharPointer url) {
        MobileNatives.requireLinked();
    }

    private static void setCookie0(long call, CCharPointer url, CCharPointer setCookie) {
        MobileNatives.requireLinked();
    }

    // types: 1 cookies, 2 cache, 4 storage
    private static void clearData0(long call, int types) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_web.c and ios/mobilefx_web.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(WebData.class)
final class WebDataSubstitutions {

    @Substitute
    private static void getCookies0(long call, CCharPointer url) {
        WebDataUpcalls.getCookies(call, url);
    }

    @Substitute
    private static void setCookie0(long call, CCharPointer url, CCharPointer setCookie) {
        WebDataUpcalls.setCookie(call, url, setCookie);
    }

    @Substitute
    private static void clearData0(long call, int types) {
        WebDataUpcalls.clearData(call, types);
    }

}
