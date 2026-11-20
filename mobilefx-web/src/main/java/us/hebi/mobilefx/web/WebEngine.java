package us.hebi.mobilefx.web;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.concurrent.Worker;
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
import us.hebi.mobile.platform.NativeViewHandle;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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

    /** Loads the html as the page */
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
     * throw IllegalStateException on the FX thread before completion, which would wait forever.
     */
    public CompletableFuture<Object> executeScript(String script) {
        checkThread();
        var result = new ScriptResult();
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

    // json is the JSON of the wrapper's string, error a native one, both null for no result
    void scriptFinished(long call, String json, String error) {
        ScriptResult result = scripts.remove(call);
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
            var map = (Map<?, ?>) WebJson.parse((String) answer);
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
    private static final class ScriptResult extends CompletableFuture<Object> {

        @Override
        public Object get() throws InterruptedException, ExecutionException {
            checkWait();
            return super.get();
        }

        @Override
        public Object get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
            checkWait();
            return super.get(timeout, unit);
        }

        @Override
        public Object join() {
            checkWait();
            return super.join();
        }

        private void checkWait() {
            if (!isDone() && Platform.isFxApplicationThread()) {
                throw new IllegalStateException("Waiting for a script on the FX thread, which delivers its result");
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
    private boolean closed;
    // the open executeScript calls, FX thread only
    private final Map<Long, ScriptResult> scripts = new HashMap<>();
    private long lastCall;
    private final WebFunctions functions = new WebFunctions();
    private final WebHistory history = new WebHistory(this);

    // the engines by id, weak so an unclosed engine's view goes with its handle's cleaner, FX thread only
    private static final Map<Integer, WeakReference<WebEngine>> engines = new HashMap<>();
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

    private static void onFx(Runnable deliver) {
        if (Platform.isFxApplicationThread()) {
            deliver.run();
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

}
