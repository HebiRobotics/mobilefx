package us.hebi.mobilefx.web;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.concurrent.Worker;
import javafx.event.EventHandler;
import javafx.scene.paint.Color;
import javafx.util.Callback;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.NativeViewHandle;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * WebEngine: loads the pages of its WebView, after JavaFX's WebEngine. Use it from the FX thread only, other
 * threads get an IllegalStateException as in JavaFX. Departures from JavaFX: no public constructor, as the engine
 * needs its view (WebView.getEngine), and a null userAgent stands for the platform's own. On the desktop it loads
 * nothing: its loads fail and its scripts complete exceptionally, both with UnsupportedOperationException.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebEngine {

    /** Loads the page at the url, null or empty for an empty page */
    public void load(String url) {
        checkThread();
        if (closed) {
            return;
        }
        if (scheduleLoad()) {
            try (var url0 = MobileNatives.toCString(url == null || url.isEmpty() ? "about:blank" : url)) {
                load0(id, url0.get());
            }
        }
    }

    /** Loads the html as the page, which needs a viewport meta tag or renders at desktop width */
    public void loadContent(String content) {
        loadContent(content, "text/html");
    }

    public void loadContent(String content, String contentType) {
        loadContent(content, contentType, null);
    }

    /**
     * Loads the content as a page of the type. Not in JavaFX's WebEngine
     *
     * @param contentType the content's MIME type, null for text/html
     * @param baseUrl what relative links of the content resolve against, null for none
     */
    public void loadContent(String content, String contentType, String baseUrl) {
        checkThread();
        if (closed) {
            return;
        }
        if (scheduleLoad()) {
            try (var content0 = MobileNatives.toCString(Objects.requireNonNullElse(content, ""));
                 var type0 = MobileNatives.toCString(Objects.requireNonNullElse(contentType, "text/html"));
                 var base0 = MobileNatives.toCString(baseUrl)) {
                loadContent0(id, content0.get(), type0.get(), base0.get());
            }
        }
    }

    /** Loads the current page again, nothing without one */
    public void reload() {
        checkThread();
        if (closed || location.get() == null) {
            return;
        }
        if (scheduleLoad()) {
            reload0(id);
        }
    }

    /**
     * Runs the script in the page's global scope as JavaFX's executeScript, completing on the FX thread with its
     * result: null, Boolean, Integer when whole and in int range else Double, String, List or Map in key order. A
     * script exception completes exceptionally with its message, and a new load or close cancels the calls still
     * open. Departures from JavaFX: asynchronous, as the platforms' web views are, and plain values instead of
     * JSObject: what JSON.stringify gives, so undefined and functions are null, DOM nodes empty maps and dates strings.
     * On the desktop it completes exceptionally at once with UnsupportedOperationException. The future's get and join
     * throw IllegalStateException on the FX thread before completion, which would wait forever. The scroll position
     * is executeScript("window.scrollY") and window.scrollTo(0, y).
     */
    public CompletableFuture<Object> executeScript(String script) {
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

    /**
     * Offers the function to pages, which call it with await app.name(arg). Not in JavaFX, which sets JSObject members.
     * The page's window.app is defined at document start only while at least one function is registered, so changes
     * take effect for pages loaded afterwards, and in the main frame only. Every page loaded in the main frame can call
     * them, so an app that shows foreign pages checks getLocation() in the function. The function takes exactly one
     * argument: none passes null, more reject with a TypeError. Values map as executeScript's in both directions. The
     * function runs on the FX thread, and a returned CompletionStage answers once it completes. A thrown exception or
     * an exceptional stage rejects with an Error of its message, as does a return value other than null, Boolean,
     * Number, String, List or Map, which is logged too.
     *
     * @param name a JavaScript identifier, IllegalArgumentException otherwise. An existing name is replaced
     */
    public void addFunction(String name, Callback<Object, Object> function) {
        checkThread();
        functions.put(name, function);
        updateFunctions();
    }

    /** Removes the function from pages loaded afterwards, nothing for an unknown name */
    public void removeFunction(String name) {
        checkThread();
        functions.remove(name);
        updateFunctions();
    }

    /** The state and progress of the current page's load. The engine's methods start a new one, as do links */
    public Worker<Void> getLoadWorker() {
        return loadWorker;
    }

    /** The pages of this engine's session */
    public WebHistory getHistory() {
        return history;
    }

    /** The url of the current page */
    public ReadOnlyStringProperty locationProperty() {
        return location.getReadOnlyProperty();
    }

    public String getLocation() {
        return location.get();
    }

    /** The current page's title, null for none */
    public ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    public String getTitle() {
        return title.get();
    }

    /** Whether pages run their JavaScript, true by default */
    public BooleanProperty javaScriptEnabledProperty() {
        return javaScriptEnabled;
    }

    public boolean isJavaScriptEnabled() {
        return javaScriptEnabled.get();
    }

    public void setJavaScriptEnabled(boolean value) {
        javaScriptEnabled.set(value);
    }

    /** The user agent the pages are loaded with, null by default for the platform's own */
    public StringProperty userAgentProperty() {
        return userAgent;
    }

    public String getUserAgent() {
        return userAgent.get();
    }

    public void setUserAgent(String value) {
        userAgent.set(value);
    }

    /**
     * Told of the page's alert, which waits until it returns. Without a handler the platform's dialog shows; JavaFX
     * ignores the call
     */
    public ObjectProperty<EventHandler<WebEvent<String>>> onAlertProperty() {
        return onAlert;
    }

    public EventHandler<WebEvent<String>> getOnAlert() {
        return onAlert.get();
    }

    public void setOnAlert(EventHandler<WebEvent<String>> value) {
        onAlert.set(value);
    }

    /**
     * Answers the page's confirm, which waits for it, null for false. Without a handler the platform's dialog shows;
     * JavaFX ignores the call
     */
    public ObjectProperty<Callback<String, Boolean>> confirmHandlerProperty() {
        return confirmHandler;
    }

    public Callback<String, Boolean> getConfirmHandler() {
        return confirmHandler.get();
    }

    public void setConfirmHandler(Callback<String, Boolean> value) {
        confirmHandler.set(value);
    }

    /**
     * Answers the page's prompt, which waits for it, null for cancelled. Without a handler the platform's dialog
     * shows; JavaFX ignores the call
     */
    public ObjectProperty<Callback<PromptData, String>> promptHandlerProperty() {
        return promptHandler;
    }

    public Callback<PromptData, String> getPromptHandler() {
        return promptHandler.get();
    }

    public void setPromptHandler(Callback<PromptData, String> value) {
        promptHandler.set(value);
    }

    /**
     * Allows or denies the page's main-frame navigations: FALSE denies, TRUE or null allows and a handler that throws
     * denies. It is asked for links, script navigations, GET form submits and every redirect hop, not for the engine's
     * own loads, reloads and history moves nor for anything but GET. On Android an allowed navigation is loaded again
     * as a plain load of its url. Typical use returns false for mailto:, tel: and foreign hosts and opens them
     * elsewhere; not in JavaFX
     */
    public ObjectProperty<Callback<NavigationRequest, Boolean>> navigationHandlerProperty() {
        return navigationHandler;
    }

    public Callback<NavigationRequest, Boolean> getNavigationHandler() {
        return navigationHandler.get();
    }

    public void setNavigationHandler(Callback<NavigationRequest, Boolean> handler) {
        navigationHandler.set(handler);
    }

    /**
     * Told of an HTTP_ERROR, a main-frame document with a status of 400 or more whose load still succeeds with the
     * server's page, and of PROCESS_TERMINATED, the web content process gone with the page, which fails a running
     * load. Failed loads are on getLoadWorker() and fire no event. After PROCESS_TERMINATED the page stays gone until
     * reload() or load(), a page from loadContent has to be loaded again and on Android the history starts over
     */
    public ObjectProperty<EventHandler<WebErrorEvent>> onErrorProperty() {
        return onError;
    }

    public EventHandler<WebErrorEvent> getOnError() {
        return onError.get();
    }

    public void setOnError(EventHandler<WebErrorEvent> value) {
        onError.set(value);
    }

    /**
     * Told when a navigation turns out to be a file, from android.webkit.DownloadListener and a WKNavigationResponse
     * that WebKit cannot show. Nothing is downloaded and the page stays: the app answers with MobilePlatform.openUrl
     * or its own HTTP client. blob: and data: urls arrive too and are of no use outside the page. PDFs show inline on
     * iOS and are downloads on Android. Not in JavaFX
     */
    public ObjectProperty<EventHandler<WebDownloadEvent>> onDownloadProperty() {
        return onDownload;
    }

    public EventHandler<WebDownloadEvent> getOnDownload() {
        return onDownload.get();
    }

    public void setOnDownload(EventHandler<WebDownloadEvent> value) {
        onDownload.set(value);
    }

    /**
     * Asked when the page wants the camera, microphone or location, answered with grant() or deny() on the event,
     * now or later. A handler that throws denies. Without a handler each platform does what its web view does alone:
     * Android denies, iOS asks the user itself. Not in JavaFX
     */
    public ObjectProperty<EventHandler<WebPermissionEvent>> onPermissionRequestProperty() {
        return onPermissionRequest;
    }

    public EventHandler<WebPermissionEvent> getOnPermissionRequest() {
        return onPermissionRequest.get();
    }

    public void setOnPermissionRequest(EventHandler<WebPermissionEvent> value) {
        onPermissionRequest.set(value);
    }

    WebEngine() {
        checkThread();
        this(create0());
    }

    // with the id of a view, a made up one in tests
    WebEngine(int id) {
        this.id = id;
        handle = NativeViewHandle.of(id);
        if (id != 0) {
            purgeEngines();
            engines.put(id, new WeakReference<>(this));
        }
    }

    NativeViewHandle getHandle() {
        return handle;
    }

    /** Closes the native view, which removes it, and cancels the load; later calls and events do nothing */
    void close() {
        checkThread();
        if (closed) {
            return;
        }
        closed = true;
        loadWorker.cancel();
        cancelScripts();
        history.update(0, List.of(), List.of());
        if (id != 0) {
            engines.remove(id);
        }
        handle.close();
    }

    // the engine with that id, null for none
    static WebEngine lookup(int id) {
        WeakReference<WebEngine> engine = engines.get(id);
        if (engine != null && engine.get() == null) {
            purgeEngines();
        }
        return engine == null ? null : engine.get();
    }

    void loadStarted(String url) {
        if (closed) {
            return;
        }
        title.set(null);
        location.set(url);
        loadWorker.start(url);
        cancelScripts();
    }

    void progressed(double progress) {
        if (!closed && loadWorker.getState() == Worker.State.RUNNING) {
            loadWorker.updateProgress(Math.max(0, Math.min(1, progress)));
        }
    }

    void loadFinished() {
        if (!closed && loadWorker.getState() == Worker.State.RUNNING) {
            loadWorker.succeed();
        }
    }

    void loadFailed(boolean cancelled, String message) {
        if (!closed && loadWorker.getState() == Worker.State.RUNNING) {
            loadWorker.fail(cancelled, message);
        }
    }

    void titleChanged(String title) {
        if (!closed) {
            this.title.set(title);
        }
    }

    void locationChanged(String url) {
        if (!closed) {
            location.set(url);
        }
    }

    void httpError(String url, int status) {
        if (!closed) {
            fireError(new WebErrorEvent(this, WebErrorEvent.HTTP_ERROR, "HTTP status " + status, url, status));
        }
    }

    void processGone() {
        if (closed) {
            return;
        }
        if (loadWorker.isRunning()) {
            loadWorker.fail(new Exception("web content process terminated"));
        }
        cancelScripts();
        fireError(new WebErrorEvent(this, WebErrorEvent.PROCESS_TERMINATED, "web content process terminated", getLocation(), 0));
    }

    // dropped without a handler, one that throws is reported
    void downloadStarted(String url, String mimeType, String suggestedName, long contentLength) {
        var handler = onDownload.get();
        if (closed || handler == null) {
            return;
        }
        handler.handle(new WebDownloadEvent(this, WebDownloadEvent.DOWNLOAD, url, mimeType, suggestedName, contentLength));
    }

    // json is the JSON of the wrapper's string, error a native one, both null for no result
    void scriptFinished(long call, String json, String error) {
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

    // the page's request, answered with the reply on the FX thread unless closed by then
    void functionCalled(long call, String message) {
        if (closed) {
            return;
        }
        functions.call(message, reply -> onFx(() -> {
            if (!closed) {
                try (var reply0 = MobileNatives.toCString(reply)) {
                    functionResult0(id, call, reply0.get());
                }
            }
        }));
    }

    // {"index":..,"entries":[{"url":..,"title":..},..]}, bad JSON is logged and ignored
    void historyChanged(String json) {
        if (closed) {
            return;
        }
        try {
            var map = (Map<?, ?>) WebJson.parse(json);
            int index = (Integer) map.get("index");
            var urls = new ArrayList<String>();
            var titles = new ArrayList<String>();
            for (Object item : (List<?>) map.get("entries")) {
                var entry = (Map<?, ?>) item;
                urls.add((String) Objects.requireNonNull(entry.get("url"), "url"));
                titles.add((String) entry.get("title"));
            }
            history.update(index, urls, titles);
        } catch (IllegalArgumentException | ClassCastException | NullPointerException e) {
            logger.log(System.Logger.Level.WARNING, "bad history " + json, e);
        }
    }

    // the native ignores an offset it cannot go to, as this list can lag its own
    void go(int offset) {
        if (!closed && id != 0) {
            go0(id, offset);
        }
    }

    // the page's alert, confirm or prompt, answered exactly once unless closed
    void dialogRequested(long call, int kind, String message, String defaultValue) {
        if (closed) {
            return;
        }
        DialogAnswer answer = DialogAnswer.CANCELLED;
        try {
            answer = answerDialog(kind, message, defaultValue);
        } finally {
            if (!closed && id != 0) {
                try (var text0 = MobileNatives.toCString(answer.text)) {
                    dialogResult0(id, call, answer.ok, text0.get());
                }
            }
        }
    }

    // cancelled for a handler removed while the call travelled and for one that throws, which is reported
    DialogAnswer answerDialog(int kind, String message, String defaultValue) {
        try {
            if (kind == DIALOG_ALERT && onAlert.get() != null) {
                onAlert.get().handle(new WebEvent<>(this, WebEvent.ALERT, message));
                return DialogAnswer.OK;
            } else if (kind == DIALOG_CONFIRM && confirmHandler.get() != null) {
                return Boolean.TRUE.equals(confirmHandler.get().call(message)) ? DialogAnswer.OK : DialogAnswer.CANCELLED;
            } else if (kind == DIALOG_PROMPT && promptHandler.get() != null) {
                String text = promptHandler.get().call(new PromptData(message, defaultValue));
                return text == null ? DialogAnswer.CANCELLED : new DialogAnswer(1, text);
            }
        } catch (Throwable e) {
            Thread thread = Thread.currentThread();
            thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
        }
        return DialogAnswer.CANCELLED;
    }

    // the page's navigation, answered exactly once unless closed; the natives report what a denial does to a running load
    void navigationRequested(long call, String url, boolean userGesture) {
        if (closed) {
            return;
        }
        boolean allow = false;
        try {
            allow = allows(navigationHandler.get(), new NavigationRequest(url, userGesture));
        } finally {
            if (!closed && id != 0) {
                navigationResult0(id, call, allow ? 1 : 0);
            }
        }
    }

    // allowed for no handler, which was removed while the call travelled, denied for one that throws, which is reported
    static boolean allows(Callback<NavigationRequest, Boolean> handler, NavigationRequest request) {
        try {
            return handler == null || !Boolean.FALSE.equals(handler.call(request));
        } catch (Throwable e) {
            Thread thread = Thread.currentThread();
            thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
            return false;
        }
    }

    // the page's permission request, denied at once without a handler, unless answered for one that throws, which is reported
    void permissionRequested(long call, String origin, int kinds) {
        if (closed) {
            return;
        }
        var handler = onPermissionRequest.get();
        if (handler == null) {
            permissionResult(call, false);
            return;
        }
        var permissions = WebPermissions.kindsOf(kinds);
        var event = new WebPermissionEvent(this, WebPermissionEvent.PERMISSION_REQUEST, origin, permissions,
                grant -> answerPermission(call, permissions, grant));
        try {
            handler.handle(event);
        } catch (Throwable e) {
            Thread thread = Thread.currentThread();
            thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
            event.deny();
        }
    }

    // a grant asks the user for what the app does not hold yet and answers on the FX thread
    private void answerPermission(long call, Set<WebPermission> permissions, boolean grant) {
        if (!grant) {
            permissionResult(call, false);
            return;
        }
        CompletableFuture<PermissionStatus> asked;
        try {
            asked = MobilePermission.android(WebPermissions.androidNames(permissions)).request();
        } catch (Throwable e) {
            permissionResult(call, false);
            throw e;
        }
        asked.whenComplete((all, error) -> {
            PermissionStatus coarse = MobilePermission.android(WebPermissions.COARSE_LOCATION).check();
            boolean granted = error == null && WebPermissions.granted(all, coarse, permissions);
            onFx(() -> permissionResult(call, granted));
        });
    }

    private void permissionResult(long call, boolean granted) {
        if (!closed && id != 0) {
            permissionResult0(id, call, granted ? 1 : 0);
        }
    }

    // the handlers that are set: 1 alert, 2 confirm, 4 prompt
    int dialogMask() {
        return (onAlert.get() != null ? 1 : 0) | (confirmHandler.get() != null ? 2 : 0) | (promptHandler.get() != null ? 4 : 0);
    }

    // WebView's properties, sent to the native unless closed
    void setFontScale(double scale) {
        checkThread();
        if (!closed && id != 0 && sendsScale(scale)) {
            setFontScale0(id, scale);
        }
    }

    void setPageFill(Color fill) {
        checkThread();
        if (!closed && id != 0) {
            setBackground0(id, argb(fill));
        }
    }

    void setContextMenuEnabled(boolean enabled) {
        checkThread();
        if (!closed && id != 0) {
            setContextMenuEnabled0(id, enabled ? 1 : 0);
        }
    }

    // NaN and values not above zero are ignored
    static boolean sendsScale(double scale) {
        return scale > 0;
    }

    // null is the default, opaque white
    static int argb(Color color) {
        if (color == null) {
            return 0xFFFFFFFF;
        }
        return channel(color.getOpacity()) << 24 | channel(color.getRed()) << 16
                | channel(color.getGreen()) << 8 | channel(color.getBlue());
    }

    private static int channel(double value) {
        return (int) Math.round(value * 255);
    }

    // reports exceptions on both platforms, as Android's evaluateJavascript gives null for one
    static String wrapScript(String script) {
        return "(function(){var r;try{r=(0,eval)(" + WebJson.quote(script) + ")}catch(e){return JSON.stringify({e:String("
                + "e&&e.message!==undefined?e.message:e)})}try{return JSON.stringify({v:r===undefined?null:r})}catch(e){"
                + "return JSON.stringify({v:null})}})()";
    }

    // true where the natives load it, on the desktop the load fails at once
    private boolean scheduleLoad() {
        loadWorker.schedule();
        if (id == 0) {
            loadWorker.fail(new UnsupportedOperationException("no web view on the desktop"));
        }
        return id != 0;
    }

    private void updateFunctions() {
        if (!closed && id != 0) {
            try (var script0 = MobileNatives.toCString(functions.script())) {
                setFunctions0(id, script0.get());
            }
        }
    }

    private void fireError(WebErrorEvent event) {
        var handler = onError.get();
        if (handler != null) {
            handler.handle(event);
        }
    }

    private void cancelScripts() {
        var open = new ArrayList<>(scripts.values());
        scripts.clear();
        open.forEach(result -> result.cancel(false));
    }

    static void checkThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Not on FX application thread; currentThread = " + Thread.currentThread().getName());
        }
    }

    // JavaFX's LoadWorker: each load goes through SCHEDULED, events of a cancelled one are ignored as it no longer runs
    private final class LoadWorker implements Worker<Void> {

        void schedule() {
            exception.set(null);
            message.set("");
            totalWork.set(-1);
            workDone.set(-1);
            progress.set(-1);
            updateState(State.SCHEDULED);
        }

        void start(String url) {
            if (getState() != State.SCHEDULED) {
                schedule();
            }
            message.set("Loading " + url);
            updateProgress(0);
            updateState(State.RUNNING);
        }

        void updateProgress(double value) {
            totalWork.set(100);
            workDone.set(value * 100);
            progress.set(value);
        }

        void succeed() {
            message.set("Loading complete");
            updateProgress(1);
            updateState(State.SUCCEEDED);
        }

        void fail(boolean cancelled, String reason) {
            if (cancelled) {
                message.set("Loading cancelled");
                updateState(State.CANCELLED);
            } else {
                fail(new Exception(reason));
            }
        }

        void fail(Throwable cause) {
            message.set("Loading failed");
            exception.set(cause);
            updateState(State.FAILED);
        }

        private void updateState(State value) {
            state.set(value);
            running.set(value == State.SCHEDULED || value == State.RUNNING);
        }

        @Override
        public State getState() {
            return state.get();
        }

        @Override
        public ReadOnlyObjectProperty<State> stateProperty() {
            return state.getReadOnlyProperty();
        }

        @Override
        public Void getValue() {
            return null;
        }

        @Override
        public ReadOnlyObjectProperty<Void> valueProperty() {
            return value.getReadOnlyProperty();
        }

        @Override
        public Throwable getException() {
            return exception.get();
        }

        @Override
        public ReadOnlyObjectProperty<Throwable> exceptionProperty() {
            return exception.getReadOnlyProperty();
        }

        @Override
        public double getWorkDone() {
            return workDone.get();
        }

        @Override
        public ReadOnlyDoubleProperty workDoneProperty() {
            return workDone.getReadOnlyProperty();
        }

        @Override
        public double getTotalWork() {
            return totalWork.get();
        }

        @Override
        public ReadOnlyDoubleProperty totalWorkProperty() {
            return totalWork.getReadOnlyProperty();
        }

        @Override
        public double getProgress() {
            return progress.get();
        }

        @Override
        public ReadOnlyDoubleProperty progressProperty() {
            return progress.getReadOnlyProperty();
        }

        @Override
        public boolean isRunning() {
            return running.get();
        }

        @Override
        public ReadOnlyBooleanProperty runningProperty() {
            return running.getReadOnlyProperty();
        }

        @Override
        public String getMessage() {
            return message.get();
        }

        @Override
        public ReadOnlyStringProperty messageProperty() {
            return message.getReadOnlyProperty();
        }

        @Override
        public String getTitle() {
            return title.get();
        }

        @Override
        public ReadOnlyStringProperty titleProperty() {
            return title.getReadOnlyProperty();
        }

        @Override
        public boolean cancel() {
            checkThread();
            if (!isRunning()) {
                return false;
            }
            if (!closed && id != 0) {
                stop0(id);
            }
            message.set("Loading cancelled");
            updateState(State.CANCELLED);
            return true;
        }

        private final ReadOnlyObjectWrapper<State> state = new ReadOnlyObjectWrapper<>(this, "state", State.READY);
        private final ReadOnlyObjectWrapper<Void> value = new ReadOnlyObjectWrapper<>(this, "value");
        private final ReadOnlyObjectWrapper<Throwable> exception = new ReadOnlyObjectWrapper<>(this, "exception");
        private final ReadOnlyDoubleWrapper workDone = new ReadOnlyDoubleWrapper(this, "workDone", -1);
        private final ReadOnlyDoubleWrapper totalWork = new ReadOnlyDoubleWrapper(this, "totalWork", -1);
        private final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper(this, "progress", -1);
        private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(this, "running", false);
        private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper(this, "message", "");
        private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(this, "title", "WebEngine Loader");

    }

    // waiting on the FX thread would never see the result, which arrives on that thread
    // ok and the text of a dialog's answer, the text only for a prompt
    static final class DialogAnswer {

        static final DialogAnswer OK = new DialogAnswer(1, null);
        static final DialogAnswer CANCELLED = new DialogAnswer(0, null);

        DialogAnswer(int ok, String text) {
            this.ok = ok;
            this.text = text;
        }

        final int ok;
        final String text;

    }

    // sends the mask of the set handlers on a change
    private final class DialogHandlerProperty<T> extends SimpleObjectProperty<T> {

        DialogHandlerProperty(String name) {
            super(WebEngine.this, name);
        }

        @Override
        protected void invalidated() {
            checkThread();
            if (!closed && id != 0) {
                setDialogHandlers0(id, dialogMask());
            }
        }

    }

    private final int id;
    private final NativeViewHandle handle;
    private final LoadWorker loadWorker = new LoadWorker();
    private final ReadOnlyStringWrapper location = new ReadOnlyStringWrapper(this, "location");
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(this, "title");
    private final BooleanProperty javaScriptEnabled = new SimpleBooleanProperty(this, "javaScriptEnabled", true) {
        @Override
        protected void invalidated() {
            checkThread();
            if (!closed && id != 0) {
                setJavaScriptEnabled0(id, get() ? 1 : 0);
            }
        }
    };
    private final StringProperty userAgent = new SimpleStringProperty(this, "userAgent") {
        @Override
        protected void invalidated() {
            checkThread();
            if (!closed && id != 0) {
                try (var ua0 = MobileNatives.toCString(get())) {
                    setUserAgent0(id, ua0.get());
                }
            }
        }
    };
    private final ObjectProperty<EventHandler<WebEvent<String>>> onAlert = new DialogHandlerProperty<>("onAlert");
    private final ObjectProperty<Callback<String, Boolean>> confirmHandler = new DialogHandlerProperty<>("confirmHandler");
    private final ObjectProperty<Callback<PromptData, String>> promptHandler = new DialogHandlerProperty<>("promptHandler");
    private final ObjectProperty<Callback<NavigationRequest, Boolean>> navigationHandler = new SimpleObjectProperty<>(this, "navigationHandler") {
        @Override
        protected void invalidated() {
            checkThread();
            if (!closed && id != 0) {
                setNavigationHandler0(id, get() != null ? 1 : 0);
            }
        }
    };
    private final ObjectProperty<EventHandler<WebErrorEvent>> onError = new SimpleObjectProperty<>(this, "onError");
    private final ObjectProperty<EventHandler<WebDownloadEvent>> onDownload = new SimpleObjectProperty<>(this, "onDownload");
    private final ObjectProperty<EventHandler<WebPermissionEvent>> onPermissionRequest = new SimpleObjectProperty<>(this, "onPermissionRequest") {
        @Override
        protected void invalidated() {
            checkThread();
            if (!closed && id != 0) {
                setPermissionHandler0(id, get() != null ? 1 : 0);
            }
        }
    };
    private boolean closed;
    // the open executeScript calls, FX thread only
    private final Map<Long, FxFuture<Object>> scripts = new HashMap<>();
    private long lastCall;
    private final WebFunctions functions = new WebFunctions();
    private final WebHistory history = new WebHistory(this);

    // the engines by id, weak so an unclosed engine's view goes with its handle's cleaner, FX thread only
    private static final Map<Integer, WeakReference<WebEngine>> engines = new HashMap<>();
    static final int DIALOG_ALERT = 0;
    static final int DIALOG_CONFIRM = 1;
    static final int DIALOG_PROMPT = 2;
    private static final System.Logger logger = System.getLogger("mobilefx-web");

    private static void purgeEngines() {
        engines.values().removeIf(engine -> engine.get() == null);
    }

    // ================== UPCALLS ==================

    // On the OS's main thread, which is the FX thread on iOS
    private static void onFx(int id, Consumer<WebEngine> event) {
        onFx(() -> {
            WebEngine engine = lookup(id);
            if (engine != null) {
                event.accept(engine);
            }
        });
    }

    static void onFx(Runnable deliver) {
        if (Platform.isFxApplicationThread()) {
            try {
                deliver.run();
            } catch (Throwable e) {
                Thread thread = Thread.currentThread();
                thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
            }
        } else {
            Platform.runLater(deliver);
        }
    }

    // The string of an upcall, null for NULL and empty, which iOS sends for none
    private static String nonEmpty(CCharPointer string) {
        String value = CTypeConversion.toJavaString(string);
        return value == null || value.isEmpty() ? null : value;
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_load_started")
    static void onLoadStarted(IsolateThread thread, int id, CCharPointer url) {
        String url0 = nonEmpty(url);
        onFx(id, engine -> engine.loadStarted(url0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_progress")
    static void onProgress(IsolateThread thread, int id, double progress) {
        onFx(id, engine -> engine.progressed(progress));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_load_finished")
    static void onLoadFinished(IsolateThread thread, int id, CCharPointer url) {
        onFx(id, WebEngine::loadFinished);
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_load_failed")
    static void onLoadFailed(IsolateThread thread, int id, int cancelled, CCharPointer url, CCharPointer message) {
        String message0 = CTypeConversion.toJavaString(message);
        onFx(id, engine -> engine.loadFailed(cancelled != 0, message0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_title")
    static void onTitle(IsolateThread thread, int id, CCharPointer title) {
        String title0 = nonEmpty(title);
        onFx(id, engine -> engine.titleChanged(title0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_location")
    static void onLocation(IsolateThread thread, int id, CCharPointer url) {
        String url0 = nonEmpty(url);
        onFx(id, engine -> engine.locationChanged(url0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_script_result")
    static void onScriptResult(IsolateThread thread, int id, long call, CCharPointer json, CCharPointer error) {
        String json0 = CTypeConversion.toJavaString(json);
        String error0 = CTypeConversion.toJavaString(error);
        onFx(id, engine -> engine.scriptFinished(call, json0, error0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_function_call")
    static void onFunctionCall(IsolateThread thread, int id, long call, CCharPointer message) {
        String message0 = CTypeConversion.toJavaString(message);
        onFx(id, engine -> engine.functionCalled(call, message0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_history")
    static void onHistory(IsolateThread thread, int id, CCharPointer json) {
        String json0 = CTypeConversion.toJavaString(json);
        onFx(id, engine -> engine.historyChanged(json0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_dialog")
    static void onDialog(IsolateThread thread, int id, long call, int kind, CCharPointer message, CCharPointer defaultValue) {
        String message0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(message), "");
        String defaultValue0 = CTypeConversion.toJavaString(defaultValue);
        onFx(id, engine -> engine.dialogRequested(call, kind, message0, defaultValue0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_navigation")
    static void onNavigation(IsolateThread thread, int id, long call, CCharPointer url, int userGesture) {
        String url0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(url), "");
        onFx(id, engine -> engine.navigationRequested(call, url0, userGesture != 0));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_permission")
    static void onPermission(IsolateThread thread, int id, long call, CCharPointer origin, int kinds) {
        String origin0 = Objects.requireNonNullElse(CTypeConversion.toJavaString(origin), "");
        onFx(id, engine -> engine.permissionRequested(call, origin0, kinds));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_http_error")
    static void onHttpError(IsolateThread thread, int id, CCharPointer url, int status) {
        String url0 = nonEmpty(url);
        onFx(id, engine -> engine.httpError(url0, status));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_process_gone")
    static void onProcessGone(IsolateThread thread, int id) {
        onFx(id, WebEngine::processGone);
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_web_on_download")
    static void onDownload(IsolateThread thread, int id, CCharPointer url, CCharPointer mimeType, CCharPointer suggestedName, long contentLength) {
        String url0 = nonEmpty(url);
        String mimeType0 = nonEmpty(mimeType);
        String suggestedName0 = nonEmpty(suggestedName);
        onFx(id, engine -> engine.downloadStarted(url0, mimeType0, suggestedName0, contentLength));
    }

    // ================== NATIVE SECTION ==================

    // the id of a new web view, 0 on the desktop
    private static int create0() {
        MobileNatives.missing();
        return 0;
    }

    private static void load0(int id, CCharPointer url) {
        MobileNatives.missing();
    }

    private static void loadContent0(int id, CCharPointer content, CCharPointer mimeType, CCharPointer baseUrl) {
        MobileNatives.missing();
    }

    private static void reload0(int id) {
        MobileNatives.missing();
    }

    private static void stop0(int id) {
        MobileNatives.missing();
    }

    private static void setJavaScriptEnabled0(int id, int enabled) {
        MobileNatives.missing();
    }

    private static void setUserAgent0(int id, CCharPointer userAgent) {
        MobileNatives.missing();
    }

    private static void setFontScale0(int id, double scale) {
        MobileNatives.missing();
    }

    private static void setContextMenuEnabled0(int id, int enabled) {
        MobileNatives.missing();
    }

    private static void setBackground0(int id, int argb) {
        MobileNatives.missing();
    }

    // answers with onScriptResult on the main thread
    private static void executeScript0(int id, long call, CCharPointer script) {
        MobileNatives.missing();
    }

    // the shim pages loaded afterwards run at document start, NULL for none
    private static void setFunctions0(int id, CCharPointer script) {
        MobileNatives.missing();
    }

    // answers the page's call of onFunctionCall
    private static void functionResult0(int id, long call, CCharPointer reply) {
        MobileNatives.missing();
    }

    // goes back or forward in the platform's list, nothing for an offset outside it
    private static void go0(int id, int offset) {
        MobileNatives.missing();
    }

    // the platform's dialog shows for a kind whose bit is clear, onDialog asks for one whose bit is set
    private static void setDialogHandlers0(int id, int mask) {
        MobileNatives.missing();
    }

    // answers the page's call of onDialog, the text only for a prompt with ok = 1
    private static void dialogResult0(int id, long call, int ok, CCharPointer text) {
        MobileNatives.missing();
    }

    // onNavigation asks for the main frame's navigations while on = 1
    private static void setNavigationHandler0(int id, int on) {
        MobileNatives.missing();
    }

    // answers the page's call of onNavigation
    private static void navigationResult0(int id, long call, int allow) {
        MobileNatives.missing();
    }

    // onPermission asks for the page's camera, microphone and location requests while on = 1
    private static void setPermissionHandler0(int id, int on) {
        MobileNatives.missing();
    }

    // answers the page's call of onPermission
    private static void permissionResult0(int id, long call, int granted) {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobilefx_web.c and ios/mobilefx_web.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(WebEngine.class)
final class WebEngineSubstitutions {

    @Substitute
    @CFunction("mobilefx_web_create")
    private static native int create0();

    @Substitute
    @CFunction("mobilefx_web_load")
    private static native void load0(int id, CCharPointer url);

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
    @CFunction("mobilefx_web_set_user_agent")
    private static native void setUserAgent0(int id, CCharPointer userAgent);

    @Substitute
    @CFunction("mobilefx_web_set_font_scale")
    private static native void setFontScale0(int id, double scale);

    @Substitute
    @CFunction("mobilefx_web_set_context_menu_enabled")
    private static native void setContextMenuEnabled0(int id, int enabled);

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
    private static native void go0(int id, int offset);

    @Substitute
    @CFunction("mobilefx_web_set_dialog_handlers")
    private static native void setDialogHandlers0(int id, int mask);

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

}
