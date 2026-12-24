package us.hebi.mobilefx.web;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.scene.paint.Color;
import javafx.util.Callback;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import org.graalvm.nativeimage.c.type.VoidPointer;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobile.platform.internal.NativeHandles;
import us.hebi.mobilefx.host.internal.FxThread;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static us.hebi.mobilefx.host.internal.FxThread.checkThread;

/**
 * WebEngine: the native web view of a WebView, with its upcalls and the state of its loads, scripts and page functions.
 * FX thread only, as the view's members that it backs.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class WebEngine {

    void load(String url, Map<String, String> headers) {
        checkThread();
        if (closed) {
            return;
        }
        reloadUrl = url;
        reloadHeaders = headers == null || headers.isEmpty() ? null : WebJson.write(headers);
        loadReloadUrl();
    }

    void post(String url, byte[] body) {
        checkThread();
        Objects.requireNonNull(url, "url");
        if (closed) {
            return;
        }
        if (beginLoad(url)) {
            // a pinned array of no elements has no address
            byte[] bytes = body == null || body.length == 0 ? new byte[1] : body;
            try (var url0 = MobileNatives.toCString(url);
                 PinnedObject pinned = PinnedObject.create(bytes)) {
                post0(id, url0.get(), pinned.addressOfArrayElement(0), body == null ? 0 : body.length);
            }
        }
    }

    void loadContent(String content, String contentType, String baseUrl) {
        checkThread();
        if (closed) {
            return;
        }
        if (beginLoad(baseUrl)) {
            try (var content0 = MobileNatives.toCString(Objects.requireNonNullElse(content, ""));
                 var type0 = MobileNatives.toCString(Objects.requireNonNullElse(contentType, "text/html"));
                 var base0 = MobileNatives.toCString(baseUrl)) {
                loadContent0(id, content0.get(), type0.get(), base0.get());
            }
        }
    }

    void reload() {
        checkThread();
        if (closed) {
            return;
        }
        if (view.getUrl() != null) {
            if (beginLoad(view.getUrl())) {
                reload0(id);
            }
        } else if (reloadUrl != null) {
            loadReloadUrl();
        }
    }

    void stopLoading() {
        checkThread();
        if (!view.isLoading()) {
            return;
        }
        if (id != 0) {
            stop0(id);
        }
        view.loading.set(false);
    }

    CompletableFuture<Object> executeScript(String script) {
        checkThread();
        var result = new FxFuture<Object>();
        if (closed) {
            result.cancel(false);
        } else if (id == 0) {
            result.completeExceptionally(new UnsupportedOperationException("no web view on the desktop"));
        } else {
            long call = ++lastCall;
            scripts.put(call, result);
            try (var script0 = MobileNatives.toCString(wrapScript(script))) {
                executeScript0(id, call, script0.get());
            }
        }
        return result;
    }

    void addFunction(String name, Callback<Object, Object> function) {
        checkThread();
        functions.put(name, function);
        updateFunctions();
    }

    void removeFunction(String name) {
        checkThread();
        functions.remove(name);
        updateFunctions();
    }

    void goBack() {
        checkThread();
        if (view.canGoBack() && id != 0) {
            go0(id, -1);
        }
    }

    void goForward() {
        checkThread();
        if (view.canGoForward() && id != 0) {
            go0(id, 1);
        }
    }

    static void setInspectable(boolean value) {
        setInspectable0(value ? 1 : 0);
    }

    // with a new native view, FX thread only
    WebEngine() {
        checkThread();
        ObjectHandle engine = ENGINES.create(this);
        id = create0(engine);
        if (id == 0) {
            ENGINES.destroy(engine);
        }
        handle = NativeViewHandle.of(id);
        if (MobilePlatform.isAndroid()) {
            handle.setAppearanceHandler(appearance -> setAppearance0(id, switch (appearance) {
                case SYSTEM -> -1;
                case LIGHT -> 0;
                case DARK -> 1;
            }));
        }
    }

    // with a made up id in tests
    WebEngine(int id) {
        this.id = id;
        handle = NativeViewHandle.of(id);
    }

    // the view this engine belongs to, set once before any call
    void attach(WebView view) {
        this.view = view;
    }

    NativeViewHandle getHandle() {
        return handle;
    }

    /** Cancels the load before WebView closes the native view. Later calls and events do nothing */
    void close() {
        checkThread();
        if (closed) {
            return;
        }
        closed = true;
        view.loading.set(false);
        cancelScripts();
        view.canGoBack.set(false);
        view.canGoForward.set(false);
    }

    boolean isClosed() {
        return closed;
    }

    void loadStarted(String url) {
        if (closed) {
            return;
        }
        view.title.set(null);
        view.url.set(url);
        setReloadUrl(url);
        view.progress.set(0);
        if (closed) {
            return;
        }
        view.loading.set(true);
        cancelScripts();
        if (closed) {
            return;
        }
        firePage(view.getOnPageStarted(), WebPageEvent.PAGE_STARTED, url);
    }

    // the rest of a stopped load is ignored
    void handleProgressChanged(double progress) {
        if (view.isLoading()) {
            view.progress.set(Math.max(0, Math.min(1, progress)));
        }
    }

    void loadFinished(String url) {
        if (view.isLoading()) {
            view.progress.set(1);
            view.loading.set(false);
            firePage(view.getOnPageFinished(), WebPageEvent.PAGE_FINISHED, url);
        }
    }

    // a cancelled load only ends
    void loadFailed(boolean cancelled, String url, String message, int domain, int code) {
        if (view.isLoading()) {
            view.loading.set(false);
            if (!cancelled) {
                fireError(new WebErrorEvent(view, WebErrorEvent.LOAD_FAILED, message, url, 0,
                        code, WebErrorEvent.toReason(domain, code)));
            }
        }
    }

    void handleTitleChanged(String title) {
        if (!closed) {
            view.title.set(title);
        }
    }

    void handleUrlChanged(String url) {
        if (!closed) {
            view.url.set(url);
            setReloadUrl(url);
        }
    }

    void handleHttpError(String url, int status) {
        if (!closed) {
            fireError(new WebErrorEvent(view, WebErrorEvent.HTTP_ERROR, "HTTP status " + status, url, status));
        }
    }

    void processGone() {
        if (closed) {
            return;
        }
        view.loading.set(false);
        cancelScripts();
        if (closed) {
            return;
        }
        fireError(new WebErrorEvent(view, WebErrorEvent.PROCESS_TERMINATED, "web content process terminated", view.getUrl(), 0));
    }

    // dropped without a handler, one that throws is reported
    void downloadStarted(String url, String mimeType, String suggestedName, long contentLength) {
        var handler = view.getOnDownload();
        if (closed || handler == null) {
            return;
        }
        handler.handle(new WebDownloadEvent(view, WebDownloadEvent.DOWNLOAD, url, mimeType, suggestedName, contentLength));
    }

    // json is the string returned by wrapScript, again as JSON. error is an error of the platform. Both are null if
    // there is no result
    void handleScriptFinished(long call, String json, String error) {
        FxFuture<Object> result = scripts.remove(call);
        if (result == null) {
            return;
        }
        if (error != null) {
            result.completeExceptionally(new Exception(error));
            return;
        }
        try {
            Object answer = json == null ? null : WebJson.parse(json);
            if (answer == null) {
                result.complete(null);
                return;
            }
            if (!(WebJson.parse((String) answer) instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("object expected");
            }
            if (map.containsKey("e")) {
                result.completeExceptionally(new Exception(String.valueOf(map.get("e"))));
            } else {
                result.complete(map.get("v"));
            }
        } catch (IllegalArgumentException | ClassCastException e) {
            result.completeExceptionally(new Exception("bad script result: " + json, e));
        }
    }

    // the page called a function. It gets the reply on the FX thread unless the engine was closed first
    void handleFunctionCalled(long call, String message) {
        if (closed) {
            return;
        }
        functions.call(message, reply -> FxThread.runOnFx(() -> {
            if (!closed) {
                try (var reply0 = MobileNatives.toCString(reply)) {
                    functionResult0(id, call, reply0.get());
                }
            }
        }));
    }

    void handleBackForwardChanged(boolean back, boolean forward) {
        if (!closed) {
            view.canGoBack.set(back);
            view.canGoForward.set(forward);
        }
    }

    // the page opened an alert (kind 0), confirm (1), or prompt (2). It is answered once unless the engine was closed
    // first
    void handleDialogRequested(long call, int kind, String message, String defaultValue) {
        if (closed) {
            return;
        }
        var type = kind == 0 ? WebDialogEvent.ALERT : kind == 1 ? WebDialogEvent.CONFIRM : WebDialogEvent.PROMPT;
        requestDialog(type, message, defaultValue, (ok, text) -> {
            if (!closed && id != 0) {
                try (var text0 = MobileNatives.toCString(text)) {
                    dialogResult0(id, call, ok ? 1 : 0, text0.get());
                }
            }
        });
    }

    // cancelled at once for no handler, which was removed while the call travelled, and for one that throws, which is
    // reported
    void requestDialog(EventType<WebDialogEvent> type, String message, String defaultValue, BiConsumer<Boolean, String> answer) {
        var event = new WebDialogEvent(view, type, message, type == WebDialogEvent.PROMPT ? defaultValue : null, answer);
        var handler = view.getOnDialog();
        if (handler == null) {
            event.cancel();
            return;
        }
        try {
            handler.handle(event);
        } catch (Throwable e) {
            FxThread.reportUncaught(e);
            event.cancel();
        }
    }

    // level 0 log, 1 debug, 2 info, 3 warning, 4 error. Dropped if the handler was removed while the call was on the
    // way
    void handleConsoleMessage(int level, String message) {
        var handler = view.getOnConsoleMessage();
        if (closed || handler == null) {
            return;
        }
        var type = switch (level) {
            case 1 -> WebConsoleEvent.DEBUG;
            case 2 -> WebConsoleEvent.INFO;
            case 3 -> WebConsoleEvent.WARNING;
            case 4 -> WebConsoleEvent.ERROR;
            default -> WebConsoleEvent.LOG;
        };
        handler.handle(new WebConsoleEvent(view, type, message));
    }

    // the offset in CSS pixels, dropped without a handler and when it repeats the last one fired
    void scrollChanged(double x, double y) {
        var handler = view.getOnScrollChanged();
        if (closed || handler == null || (x == lastScrollX && y == lastScrollY)) {
            return;
        }
        lastScrollX = x;
        lastScrollY = y;
        handler.handle(new WebScrollEvent(view, WebScrollEvent.SCROLL_CHANGED, x, y));
    }

    // Android scrolls on a different thread once per frame. A busy FX thread only gets the latest offset in one
    // runLater
    void postScroll(double x, double y) {
        if (Platform.isFxApplicationThread()) {
            FxThread.runOnFx(() -> scrollChanged(x, y));
            return;
        }
        synchronized (this) {
            pendingScrollX = x;
            pendingScrollY = y;
            if (scrollPending) {
                return;
            }
            scrollPending = true;
        }
        Platform.runLater(this::deliverScroll);
    }

    private void deliverScroll() {
        double x, y;
        synchronized (this) {
            x = pendingScrollX;
            y = pendingScrollY;
            scrollPending = false;
        }
        scrollChanged(x, y);
    }

    // the page wants to navigate, which is answered exactly once unless the engine was closed. The native code reports
    // what a denial does to a running load
    void handleNavigationRequested(long call, String url, boolean userGesture) {
        if (closed) {
            return;
        }
        boolean allow = false;
        try {
            allow = allows(view.getNavigationHandler(), new WebNavigationRequest(url, userGesture));
        } finally {
            if (!closed && id != 0) {
                navigationResult0(id, call, allow ? 1 : 0);
            }
        }
    }

    // allowed for no handler, which was removed while the call travelled, denied for one that throws, which is reported
    static boolean allows(Callback<WebNavigationRequest, Boolean> handler, WebNavigationRequest request) {
        try {
            return handler == null || !Boolean.FALSE.equals(handler.call(request));
        } catch (Throwable e) {
            FxThread.reportUncaught(e);
            return false;
        }
    }

    // the page asks for permissions, which are denied right away without a handler. If the handler throws before it
    // answers, the request is denied. The exception is reported
    void handlePermissionRequested(long call, String origin, int kinds) {
        if (closed) {
            return;
        }
        var handler = view.getOnPermissionRequest();
        if (handler == null) {
            sendPermissionResult(call, false);
            return;
        }
        var permissions = WebPermissions.toPermissions(kinds);
        var event = new WebPermissionEvent(view, WebPermissionEvent.PERMISSION_REQUEST, origin, permissions,
                grant -> answerPermission(call, permissions, grant));
        try {
            handler.handle(event);
        } catch (Throwable e) {
            FxThread.reportUncaught(e);
            event.deny();
        }
    }

    // a server asks for a login, which is answered once unless the engine was closed first
    void handleHttpAuthRequested(long call, String host, String realm) {
        if (closed) {
            return;
        }
        requestHttpAuth(host, realm, (user, password) -> {
            if (!closed && id != 0) {
                try (var user0 = MobileNatives.toCString(user);
                     var password0 = MobileNatives.toCString(password)) {
                    httpAuthResult0(id, call, user != null ? 1 : 0, user0.get(), password0.get());
                }
            }
        });
    }

    // cancelled at once for no handler, which was removed while the call travelled, and for one that throws, which is
    // reported
    void requestHttpAuth(String host, String realm, BiConsumer<String, String> answer) {
        var event = new WebAuthEvent(view, WebAuthEvent.HTTP_AUTH_REQUEST, host, realm, answer);
        var handler = view.getOnHttpAuthRequest();
        if (handler == null) {
            event.cancel();
            return;
        }
        try {
            handler.handle(event);
        } catch (Throwable e) {
            FxThread.reportUncaught(e);
            event.cancel();
        }
    }

    // a grant asks the user for what the app does not hold yet and answers on the FX thread
    private void answerPermission(long call, Set<WebPermission> permissions, boolean grant) {
        if (!grant) {
            sendPermissionResult(call, false);
            return;
        }
        CompletableFuture<PermissionStatus> asked;
        try {
            asked = MobilePermission.ofAndroid(WebPermissions.toAndroidNames(permissions)).request();
        } catch (Throwable e) {
            sendPermissionResult(call, false);
            throw e;
        }
        asked.whenComplete((all, error) -> {
            PermissionStatus coarse = MobilePermission.ofAndroid(WebPermissions.COARSE_LOCATION).check();
            boolean granted = error == null && WebPermissions.isGranted(all, coarse, permissions);
            FxThread.runOnFx(() -> sendPermissionResult(call, granted));
        });
    }

    private void sendPermissionResult(long call, boolean granted) {
        if (!closed && id != 0) {
            permissionResult0(id, call, granted ? 1 : 0);
        }
    }

    // the view's properties, sent to the native unless closed
    void setFontScale(double scale) {
        checkThread();
        if (!closed && id != 0 && isValidScale(scale)) {
            setFontScale0(id, scale);
        }
    }

    void setPageFill(Color fill) {
        checkThread();
        if (!closed && id != 0) {
            setBackground0(id, toArgb(fill));
        }
    }

    void setJavaScriptEnabled(boolean enabled) {
        checkThread();
        if (!closed && id != 0) {
            setJavaScriptEnabled0(id, enabled ? 1 : 0);
        }
    }

    void setAutoplay(boolean autoplay) {
        checkThread();
        if (!closed && id != 0) {
            setAutoplay0(id, autoplay ? 1 : 0);
        }
    }

    // the classpath folder of the asset origin's files, with a leading and no trailing slash
    void setAssets(String folder) {
        checkThread();
        if (folder != null) {
            folder = "/" + folder.replaceAll("^/+|/+$", "");
        }
        assets = folder;
        if (!closed && id != 0) {
            setAssets0(id, folder != null ? 1 : 0);
        }
    }

    // any thread: the file at the asset origin's path, null without one, outside the folder or unreadable
    byte[] readAsset(String path) {
        String folder = assets;
        if (folder == null || path == null || !path.startsWith("/")) {
            return null;
        }
        for (String segment : path.substring(1).split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..") || segment.indexOf('\\') >= 0) {
                return null;
            }
        }
        try (InputStream in = WebEngine.class.getResourceAsStream(folder + path)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    // the MIME type of an asset by its extension
    static String getMimeType(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "html" -> "text/html";
            case "js", "mjs" -> "text/javascript";
            case "css" -> "text/css";
            case "json" -> "application/json";
            case "svg" -> "image/svg+xml";
            case "png" -> "image/png";
            case "jpg" -> "image/jpeg";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            case "woff2" -> "font/woff2";
            case "wasm" -> "application/wasm";
            case "mp4" -> "video/mp4";
            case "txt" -> "text/plain";
            default -> "application/octet-stream";
        };
    }

    void setUserAgent(String userAgent) {
        checkThread();
        if (!closed && id != 0) {
            try (var ua0 = MobileNatives.toCString(userAgent)) {
                setUserAgent0(id, ua0.get());
            }
        }
    }

    // whether the view has the handler. Without it the native code keeps the default behavior of the platform
    void setDialogHandlerEnabled(boolean on) {
        checkThread();
        if (!closed && id != 0) {
            setDialogHandler0(id, on ? 1 : 0);
        }
    }

    void setNavigationHandlerEnabled(boolean on) {
        checkThread();
        if (!closed && id != 0) {
            setNavigationHandler0(id, on ? 1 : 0);
        }
    }

    void setPermissionHandlerEnabled(boolean on) {
        checkThread();
        if (!closed && id != 0) {
            setPermissionHandler0(id, on ? 1 : 0);
        }
    }

    void setHttpAuthHandlerEnabled(boolean on) {
        checkThread();
        if (!closed && id != 0) {
            setHttpAuthHandler0(id, on ? 1 : 0);
        }
    }

    void setConsoleHandlerEnabled(boolean on) {
        checkThread();
        if (!closed && id != 0) {
            setConsoleHandler0(id, on ? 1 : 0);
        }
    }

    void setScrollHandlerEnabled(boolean on) {
        checkThread();
        lastScrollX = lastScrollY = Double.NaN;
        if (!closed && id != 0) {
            setScrollHandler0(id, on ? 1 : 0);
        }
    }

    // NaN and values not above zero are ignored
    static boolean isValidScale(double scale) {
        return scale > 0;
    }

    // null is the default, opaque white
    static int toArgb(Color color) {
        if (color == null) {
            return 0xFFFFFFFF;
        }
        return toChannel(color.getOpacity()) << 24 | toChannel(color.getRed()) << 16
                | toChannel(color.getGreen()) << 8 | toChannel(color.getBlue());
    }

    private static int toChannel(double value) {
        return (int) Math.round(value * 255);
    }

    // reports exceptions on both platforms, as Android's evaluateJavascript gives null for one
    static String wrapScript(String script) {
        return "(function(){var r;try{r=(0,eval)(" + WebJson.quote(script) + ")}catch(e){return JSON.stringify({e:String("
                + "e&&e.message!==undefined?e.message:e)})}try{return JSON.stringify({v:r===undefined?null:r})}catch(e){"
                + "return JSON.stringify({v:null})}})()";
    }

    // true where the natives load it and the load counts from here, on the desktop the load fails at once
    private boolean beginLoad(String url) {
        if (id == 0) {
            fireError(new WebErrorEvent(view, WebErrorEvent.LOAD_FAILED, "no web view on the desktop", url, 0));
            return false;
        }
        view.progress.set(0);
        view.loading.set(true);
        return true;
    }

    private void loadReloadUrl() {
        if (beginLoad(reloadUrl)) {
            try (var url0 = MobileNatives.toCString(reloadUrl == null || reloadUrl.isEmpty() ? "about:blank" : reloadUrl);
                 var headers0 = MobileNatives.toCString(reloadHeaders)) {
                load0(id, url0.get(), headers0.get());
            }
        }
    }

    // a url the natives report replaces the last load's, without its headers
    private void setReloadUrl(String url) {
        if (url != null) {
            reloadUrl = url;
            reloadHeaders = null;
        }
    }

    private void updateFunctions() {
        if (!closed && id != 0) {
            try (var script0 = MobileNatives.toCString(functions.createScript())) {
                setFunctions0(id, script0.get());
            }
        }
    }

    private void fireError(WebErrorEvent event) {
        var handler = view.getOnError();
        if (handler != null) {
            handler.handle(event);
        }
    }

    private void firePage(EventHandler<WebPageEvent> handler, EventType<WebPageEvent> type, String url) {
        if (handler != null) {
            handler.handle(new WebPageEvent(view, type, url));
        }
    }

    private void cancelScripts() {
        var open = new ArrayList<>(scripts.values());
        scripts.clear();
        open.forEach(result -> result.cancel(false));
    }

    private WebView view;
    private final int id;
    private final NativeViewHandle handle;
    private boolean closed;
    // the last offset fired, NaN for none since the handler was set
    private double lastScrollX = Double.NaN;
    private double lastScrollY = Double.NaN;
    // the latest offset from another thread, under the engine's lock
    private double pendingScrollX;
    private double pendingScrollY;
    private boolean scrollPending;
    // what a reload loads where the view has no url, the last load's url and headers as JSON
    private String reloadUrl;
    private String reloadHeaders;
    // set on the FX thread, read on the threads the natives ask for files on
    private volatile String assets;
    // the open executeScript calls, FX thread only
    private final Map<Long, FxFuture<Object>> scripts = new HashMap<>();
    private long lastCall;
    private final WebFunctions functions = new WebFunctions();

    private static final NativeHandles<WebEngine> ENGINES = new NativeHandles<>("web view");

    // ================== UPCALLS ==================

    // Called on the main thread of the OS, which is the FX thread on iOS
    private static void runOnFx(ObjectHandle handle, Consumer<WebEngine> event) {
        WebEngine engine = ENGINES.get(handle);
        FxThread.runOnFx(() -> {
            if (!engine.isClosed()) {
                event.accept(engine);
            }
        });
    }

    // The string of an upcall, null if it is NULL or empty, because iOS sends an empty string for a missing value
    private static String toNonEmpty(CCharPointer string) {
        String value = CTypeConversion.toJavaString(string);
        return value == null || value.isEmpty() ? null : value;
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onLoadStarted(IsolateThread thread, ObjectHandle handle, CCharPointer url) {
        String url0 = toNonEmpty(url);
        runOnFx(handle, engine -> engine.loadStarted(url0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onProgress(IsolateThread thread, ObjectHandle handle, double progress) {
        runOnFx(handle, engine -> engine.handleProgressChanged(progress));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onLoadFinished(IsolateThread thread, ObjectHandle handle, CCharPointer url) {
        String url0 = toNonEmpty(url);
        runOnFx(handle, engine -> engine.loadFinished(url0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onLoadFailed(IsolateThread thread, ObjectHandle handle, int cancelled, CCharPointer url, CCharPointer message,
            int domain, int code) {
        String url0 = toNonEmpty(url);
        String message0 = CTypeConversion.toJavaString(message);
        runOnFx(handle, engine -> engine.loadFailed(cancelled != 0, url0, message0, domain, code));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onTitle(IsolateThread thread, ObjectHandle handle, CCharPointer title) {
        String title0 = toNonEmpty(title);
        runOnFx(handle, engine -> engine.handleTitleChanged(title0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onLocation(IsolateThread thread, ObjectHandle handle, CCharPointer url) {
        String url0 = toNonEmpty(url);
        runOnFx(handle, engine -> engine.handleUrlChanged(url0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onScriptResult(IsolateThread thread, ObjectHandle handle, long call, CCharPointer json, CCharPointer error) {
        String json0 = CTypeConversion.toJavaString(json);
        String error0 = CTypeConversion.toJavaString(error);
        runOnFx(handle, engine -> engine.handleScriptFinished(call, json0, error0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onFunctionCall(IsolateThread thread, ObjectHandle handle, long call, CCharPointer message) {
        String message0 = CTypeConversion.toJavaString(message);
        runOnFx(handle, engine -> engine.handleFunctionCalled(call, message0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onBackForward(IsolateThread thread, ObjectHandle handle, int canGoBack, int canGoForward) {
        runOnFx(handle, engine -> engine.handleBackForwardChanged(canGoBack != 0, canGoForward != 0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onDialog(IsolateThread thread, ObjectHandle handle, long call, int kind, CCharPointer message, CCharPointer defaultValue) {
        String message0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(message), "");
        String defaultValue0 = CTypeConversion.toJavaString(defaultValue);
        runOnFx(handle, engine -> engine.handleDialogRequested(call, kind, message0, defaultValue0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onNavigation(IsolateThread thread, ObjectHandle handle, long call, CCharPointer url, int userGesture) {
        String url0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(url), "");
        runOnFx(handle, engine -> engine.handleNavigationRequested(call, url0, userGesture != 0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPermission(IsolateThread thread, ObjectHandle handle, long call, CCharPointer origin, int kinds) {
        String origin0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(origin), "");
        runOnFx(handle, engine -> engine.handlePermissionRequested(call, origin0, kinds));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onHttpAuth(IsolateThread thread, ObjectHandle handle, long call, CCharPointer host, CCharPointer realm) {
        String host0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(host), "");
        String realm0 = toNonEmpty(realm);
        runOnFx(handle, engine -> engine.handleHttpAuthRequested(call, host0, realm0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onHttpError(IsolateThread thread, ObjectHandle handle, CCharPointer url, int status) {
        String url0 = toNonEmpty(url);
        runOnFx(handle, engine -> engine.handleHttpError(url0, status));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onProcessGone(IsolateThread thread, ObjectHandle handle) {
        runOnFx(handle, WebEngine::processGone);
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onDownload(IsolateThread thread, ObjectHandle handle, CCharPointer url, CCharPointer mimeType, CCharPointer suggestedName, long contentLength) {
        String url0 = toNonEmpty(url);
        String mimeType0 = toNonEmpty(mimeType);
        String suggestedName0 = toNonEmpty(suggestedName);
        runOnFx(handle, engine -> engine.downloadStarted(url0, mimeType0, suggestedName0, contentLength));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onConsole(IsolateThread thread, ObjectHandle handle, int level, CCharPointer message) {
        String message0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(message), "");
        runOnFx(handle, engine -> engine.handleConsoleMessage(level, message0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onScroll(IsolateThread thread, ObjectHandle handle, double x, double y) {
        ENGINES.get(handle).postScroll(x, y);
    }

    // On the thread the native asks on: the reply, which the native copies before it returns, only for a file
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onAsset(IsolateThread thread, ObjectHandle handle, CCharPointer path, VoidPointer request) {
        String path0 = CTypeConversion.toJavaString(path);
        byte[] bytes = ENGINES.get(handle).readAsset(path0);
        if (bytes != null) {
            // a pinned array of no elements has no address
            byte[] pinnable = bytes.length == 0 ? new byte[1] : bytes;
            try (var type0 = MobileNatives.toCString(getMimeType(path0));
                 PinnedObject pinned = PinnedObject.create(pinnable)) {
                assetReply0(request, type0.get(), pinned.addressOfArrayElement(0), bytes.length);
            }
        }
    }

    // the native close's last step
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        ENGINES.destroy(handle);
    }

    // ================== NATIVE SECTION ==================

    // the id of a new web view that passes the handle to its upcalls, 0 on the desktop
    private static int create0(ObjectHandle handle) {
        MobileNatives.requireLinked();
        return 0;
    }

    // the headers as a JSON object, NULL for none
    private static void load0(int id, CCharPointer url, CCharPointer headers) {
        MobileNatives.requireLinked();
    }

    private static void post0(int id, CCharPointer url, CCharPointer body, int length) {
        MobileNatives.requireLinked();
    }

    private static void loadContent0(int id, CCharPointer content, CCharPointer mimeType, CCharPointer baseUrl) {
        MobileNatives.requireLinked();
    }

    private static void reload0(int id) {
        MobileNatives.requireLinked();
    }

    private static void stop0(int id) {
        MobileNatives.requireLinked();
    }

    private static void setJavaScriptEnabled0(int id, int enabled) {
        MobileNatives.requireLinked();
    }

    private static void setAutoplay0(int id, int on) {
        MobileNatives.requireLinked();
    }

    private static void setAssets0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // the request of the asset upcall (onAsset), whose file the native copies inside the call
    private static void assetReply0(VoidPointer request, CCharPointer mimeType, CCharPointer bytes, int length) {
        MobileNatives.requireLinked();
    }

    private static void setUserAgent0(int id, CCharPointer userAgent) {
        MobileNatives.requireLinked();
    }

    private static void setFontScale0(int id, double scale) {
        MobileNatives.requireLinked();
    }

    private static void setBackground0(int id, int argb) {
        MobileNatives.requireLinked();
    }

    // answers with onScriptResult on the main thread
    private static void executeScript0(int id, long call, CCharPointer script) {
        MobileNatives.requireLinked();
    }

    // the shim pages loaded afterwards run at document start, NULL for none
    private static void setFunctions0(int id, CCharPointer script) {
        MobileNatives.requireLinked();
    }

    // answers the page's call of onFunctionCall
    private static void functionResult0(int id, long call, CCharPointer reply) {
        MobileNatives.requireLinked();
    }

    // goes back for -1 and forward for 1, nothing without a page in that direction
    private static void go0(int id, int direction) {
        MobileNatives.requireLinked();
    }

    // onDialog asks for the page's alerts, confirms and prompts while on = 1, else the platform's dialog shows
    private static void setDialogHandler0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // answers the page's call of onDialog, the text only for a prompt with ok = 1
    private static void dialogResult0(int id, long call, int ok, CCharPointer text) {
        MobileNatives.requireLinked();
    }

    // onNavigation asks for the main frame's navigations while on = 1
    private static void setNavigationHandler0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // answers the page's call of onNavigation
    private static void navigationResult0(int id, long call, int allow) {
        MobileNatives.requireLinked();
    }

    // onPermission asks for the page's camera, microphone and location requests while on = 1
    private static void setPermissionHandler0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // answers the page's call of onPermission
    private static void permissionResult0(int id, long call, int granted) {
        MobileNatives.requireLinked();
    }

    // onHttpAuth asks for the servers' login requests while on = 1
    private static void setHttpAuthHandler0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // answers the page's call of onHttpAuth, the user and password only with ok = 1
    private static void httpAuthResult0(int id, long call, int ok, CCharPointer user, CCharPointer password) {
        MobileNatives.requireLinked();
    }

    // the inspectors may attach to every view, the existing and the new ones, while on = 1
    private static void setInspectable0(int on) {
        MobileNatives.requireLinked();
    }

    // onConsole receives the page's console while on = 1
    private static void setConsoleHandler0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // onScroll receives the page's scrolls while on = 1
    private static void setScrollHandler0(int id, int on) {
        MobileNatives.requireLinked();
    }

    // the page's prefers-color-scheme on Android: 1 dark, 0 light, -1 as the system
    private static void setAppearance0(int id, int appearance) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_web.c and ios/mobilefx_web.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(WebEngine.class)
final class WebEngineSubstitutions {

    @Substitute
    private static int create0(ObjectHandle handle) {
        return WebEngineUpcalls.create(handle);
    }

    @Substitute
    @CFunction("mobilefx_web_load")
    private static native void load0(int id, CCharPointer url, CCharPointer headers);

    @Substitute
    @CFunction("mobilefx_web_post")
    private static native void post0(int id, CCharPointer url, CCharPointer body, int length);

    @Substitute
    @CFunction("mobilefx_web_load_content")
    private static native void loadContent0(int id, CCharPointer content, CCharPointer mimeType, CCharPointer baseUrl);

    @Substitute
    @CFunction("mobilefx_web_reload")
    private static native void reload0(int id);

    @Substitute
    @CFunction("mobilefx_web_stop")
    private static native void stop0(int id);

    @Substitute
    @CFunction("mobilefx_web_set_javascript_enabled")
    private static native void setJavaScriptEnabled0(int id, int enabled);

    @Substitute
    @CFunction("mobilefx_web_set_autoplay")
    private static native void setAutoplay0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_set_assets")
    private static native void setAssets0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_asset_reply")
    private static native void assetReply0(VoidPointer request, CCharPointer mimeType, CCharPointer bytes, int length);

    @Substitute
    @CFunction("mobilefx_web_set_user_agent")
    private static native void setUserAgent0(int id, CCharPointer userAgent);

    @Substitute
    @CFunction("mobilefx_web_set_font_scale")
    private static native void setFontScale0(int id, double scale);

    @Substitute
    @CFunction("mobilefx_web_set_background")
    private static native void setBackground0(int id, int argb);

    @Substitute
    @CFunction("mobilefx_web_execute_script")
    private static native void executeScript0(int id, long call, CCharPointer script);

    @Substitute
    @CFunction("mobilefx_web_set_functions")
    private static native void setFunctions0(int id, CCharPointer script);

    @Substitute
    @CFunction("mobilefx_web_function_result")
    private static native void functionResult0(int id, long call, CCharPointer reply);

    @Substitute
    @CFunction("mobilefx_web_go")
    private static native void go0(int id, int direction);

    @Substitute
    @CFunction("mobilefx_web_set_dialog_handler")
    private static native void setDialogHandler0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_dialog_result")
    private static native void dialogResult0(int id, long call, int ok, CCharPointer text);

    @Substitute
    @CFunction("mobilefx_web_set_navigation_handler")
    private static native void setNavigationHandler0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_navigation_result")
    private static native void navigationResult0(int id, long call, int allow);

    @Substitute
    @CFunction("mobilefx_web_set_permission_handler")
    private static native void setPermissionHandler0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_permission_result")
    private static native void permissionResult0(int id, long call, int granted);

    @Substitute
    @CFunction("mobilefx_web_set_http_auth_handler")
    private static native void setHttpAuthHandler0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_http_auth_result")
    private static native void httpAuthResult0(int id, long call, int ok, CCharPointer user, CCharPointer password);

    @Substitute
    @CFunction("mobilefx_web_set_inspectable")
    private static native void setInspectable0(int on);

    @Substitute
    @CFunction("mobilefx_web_set_console_handler")
    private static native void setConsoleHandler0(int id, int on);

    @Substitute
    @CFunction("mobilefx_web_set_scroll_handler")
    private static native void setScrollHandler0(int id, int on);

}

// see META-INF/mobile/native/android/mobilefx_web.c, iOS styles the view through NativeViewHandle's default
@Platforms(ANDROID.class)
@TargetClass(WebEngine.class)
final class WebEngineAndroid {

    @Substitute
    @CFunction("mobilefx_web_set_appearance")
    private static native void setAppearance0(int id, int appearance);

}
