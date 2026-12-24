package us.hebi.mobilefx.web;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.event.EventHandler;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.util.Callback;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.internal.FxThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * A web page in the scene, WKWebView on iOS and android.webkit.WebView on Android, with the style classes native-view
 * and web-view. The page fills the whole node, and padding does not inset it. Create and use it on the FX thread only.
 * Other threads get an IllegalStateException. The view is its own engine, as on both platforms. Loading, progress, and
 * the page handlers follow the load, and canGoBack, canGoForward, goBack, and goForward the history. close() frees the
 * native view. An unclosed WebView stays alive with its web content process, timers, and audio running. Only pageFill
 * is CSS styleable. The page's prefers-color-scheme follows the app's light or dark appearance on both platforms. On
 * the desktop it shows NativeView's placeholder and loads nothing. Its loads fire LOAD_FAILED on onError, and its
 * scripts complete exceptionally with UnsupportedOperationException. On Android a page comes back after its activity
 * is recreated, without its form and script state.
 * <p>
 * Back goes into the page's history when the owning Page overrides onBack():
 * <pre>{@code
 * if (webView.canGoBack()) {
 *     webView.goBack();
 *     return true;
 * }
 * return false;
 * }</pre>
 * Cleartext http is up to the app. On Android it needs android:usesCleartextTraffic="true" or a network security
 * config on the application. On iOS it needs NSAppTransportSecurity with NSAllowsArbitraryLoadsInWebContent or
 * NSAllowsLocalNetworking, plus the local network usage description for devices on the LAN.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebView extends NativeView {

    public WebView() {
        this(new WebEngine());
    }

    // with a made up id in tests
    WebView(int id) {
        this(new WebEngine(id));
    }

    private WebView(WebEngine engine) {
        super(MobileFx.createPeer(engine.getHandle()));
        this.engine = engine;
        engine.attach(this);
        getStyleClass().add("web-view");
        setNativeAccessibility(true);
    }

    /** Loads the page at the url, null or empty for an empty page */
    public final void load(String url) {
        load(url, null);
    }

    /** Loads the page at the url with the headers on its own request only, null or empty for none */
    public final void load(String url, Map<String, String> headers) {
        engine.load(url, headers);
    }

    /** Posts the body to the url as a form, application/x-www-form-urlencoded, null for an empty one */
    public final void post(String url, byte[] body) {
        engine.post(url, body);
    }

    /** Loads the html as the page, which needs a viewport meta tag or renders at desktop width */
    public final void loadContent(String content) {
        loadContent(content, "text/html", null);
    }

    /**
     * Loads the content as a page of the type. On iOS, as WKWebView's loadHTMLString, the page keeps no history of its
     * own (pushState adds no entry) and reload() does not bring it back
     *
     * @param contentType the content's MIME type, null for text/html
     * @param baseUrl what relative links of the content resolve against, null for none
     */
    public final void loadContent(String content, String contentType, String baseUrl) {
        engine.loadContent(content, contentType, baseUrl);
    }

    /**
     * Loads the current page again, or repeats the last load if it failed before showing a page. Does nothing
     * without either. On iOS a page from loadContent goes blank or becomes its base URL from the network, so load the
     * content again instead
     */
    public final void reload() {
        engine.reload();
    }

    /** Stops the current page's load, which then fires nothing more */
    public final void stopLoading() {
        engine.stopLoading();
    }

    /**
     * Runs the script in the page's global scope, asynchronously as the platforms' web views do. Completes on the FX
     * thread with its result: null, Boolean, Integer when whole and in int range else Double, String, List, or Map in
     * key order. A script exception completes exceptionally with its message, and a new load or close cancels the
     * pending calls. The values are what JSON.stringify gives, so undefined and functions are null, DOM nodes are empty
     * maps, and dates are strings.
     * On the desktop it completes exceptionally at once with UnsupportedOperationException. The future's get and join
     * throw IllegalStateException on the FX thread before completion, since they would wait forever. The scroll
     * position comes from onScrollChanged, and window.scrollTo(0, y) sets it.
     */
    public final CompletableFuture<Object> executeScript(String script) {
        return engine.executeScript(script);
    }

    /**
     * Offers the function to pages, which call it with await app.name(arg). The page's window.app is defined at
     * document start, in the main frame only, and only while at least one function is registered. So changes take
     * effect for pages loaded afterwards. Every page loaded in the main frame can call the functions, so an app that
     * shows foreign pages checks getUrl() in the function. The function takes exactly one argument. A call without one
     * passes null, and a call with more rejects with a TypeError. Values map as in executeScript, in both directions.
     * The function runs on the FX thread, and a returned CompletionStage answers once it completes. A thrown exception
     * or an exceptional stage rejects with an Error of its message. So does a return value other than null, Boolean,
     * Number, String, List, or Map, which is also logged.
     *
     * @param name a JavaScript identifier, IllegalArgumentException otherwise. An existing name is replaced
     */
    public final void addFunction(String name, Callback<Object, Object> function) {
        engine.addFunction(name, function);
    }

    /** Removes the function from pages loaded afterwards. Does nothing for an unknown name */
    public final void removeFunction(String name) {
        engine.removeFunction(name);
    }

    /** Whether a page is loading, from the call that requests it until it finishes, fails, or stops, also for links */
    public final ReadOnlyBooleanProperty loadingProperty() {
        return loading.getReadOnlyProperty();
    }

    public final boolean isLoading() {
        return loading.get();
    }

    /** How far the current page's load is, 0 to 1 */
    public final ReadOnlyDoubleProperty progressProperty() {
        return progress.getReadOnlyProperty();
    }

    public final double getProgress() {
        return progress.get();
    }

    /** Called with the url when a page starts to load */
    public final ObjectProperty<EventHandler<WebPageEvent>> onPageStartedProperty() {
        return onPageStarted;
    }

    public final EventHandler<WebPageEvent> getOnPageStarted() {
        return onPageStarted.get();
    }

    public final void setOnPageStarted(EventHandler<WebPageEvent> value) {
        onPageStarted.set(value);
    }

    /** Called with the url when a page has loaded, not for a failed or stopped load */
    public final ObjectProperty<EventHandler<WebPageEvent>> onPageFinishedProperty() {
        return onPageFinished;
    }

    public final EventHandler<WebPageEvent> getOnPageFinished() {
        return onPageFinished.get();
    }

    public final void setOnPageFinished(EventHandler<WebPageEvent> value) {
        onPageFinished.set(value);
    }

    /** Whether there is a page to go back to */
    public final ReadOnlyBooleanProperty canGoBackProperty() {
        return canGoBack.getReadOnlyProperty();
    }

    public final boolean canGoBack() {
        return canGoBack.get();
    }

    /** Whether there is a page to go forward to */
    public final ReadOnlyBooleanProperty canGoForwardProperty() {
        return canGoForward.getReadOnlyProperty();
    }

    public final boolean canGoForward() {
        return canGoForward.get();
    }

    /** Goes to the previous page. Does nothing when there is none */
    public final void goBack() {
        engine.goBack();
    }

    /** Goes to the next page. Does nothing when there is none */
    public final void goForward() {
        engine.goForward();
    }

    /** The url of the current page */
    public final ReadOnlyStringProperty urlProperty() {
        return url.getReadOnlyProperty();
    }

    public final String getUrl() {
        return url.get();
    }

    /** The current page's title, null for none */
    public final ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    public final String getTitle() {
        return title.get();
    }

    /** Whether pages run their JavaScript, true by default */
    public final BooleanProperty javaScriptEnabledProperty() {
        return javaScriptEnabled;
    }

    public final boolean isJavaScriptEnabled() {
        return javaScriptEnabled.get();
    }

    public final void setJavaScriptEnabled(boolean value) {
        javaScriptEnabled.set(value);
    }

    /**
     * Whether media plays without a tap, false by default. On iOS a change recreates the native web view. The new
     * view loads the current page again (the app's own last load as it was made, or a page reached from it by its url)
     * and starts its history over, so set autoplay before the first load
     */
    public final BooleanProperty autoplayProperty() {
        return autoplay;
    }

    public final boolean isAutoplay() {
        return autoplay.get();
    }

    public final void setAutoplay(boolean value) {
        autoplay.set(value);
    }

    /**
     * The classpath folder served at getAssetOrigin(), such as /us/hebi/app/web, null by default for none. Its files
     * must be in the image, as with @Reachable(resources = ...). They are sent with the MIME type of their extension,
     * and text as UTF-8. Paths that are missing or leave the folder get a 404. So does a folder's path, which gets no
     * index.html of its own. Files are sent whole without Range requests, so audio and video belong in a MediaPlayer
     * or at a file or network url. The classpath root throws IllegalArgumentException. On iOS a change recreates the
     * native web view, which loads the current page again and starts its history over, so set the folder before the
     * first load
     */
    public final StringProperty assetFolderProperty() {
        return assetFolder;
    }

    public final String getAssetFolder() {
        return assetFolder.get();
    }

    public final void setAssetFolder(String value) {
        assetFolder.set(value);
    }

    /**
     * The origin of the assets' files, so a page loads as getAssetOrigin() + "/index.html":
     * https://appassets.androidplatform.net on Android and app://localhost on iOS, where WKWebView cannot serve https
     * itself. Null on the desktop, which loads nothing
     */
    public final String getAssetOrigin() {
        return MobilePlatform.isAndroid() ? "https://appassets.androidplatform.net"
                : MobilePlatform.isIos() ? "app://localhost" : null;
    }

    /** The user agent the pages are loaded with, null by default for the platform's own */
    public final StringProperty userAgentProperty() {
        return userAgent;
    }

    public final String getUserAgent() {
        return userAgent.get();
    }

    public final void setUserAgent(String value) {
        userAgent.set(value);
    }

    /**
     * Answers the page's alert, confirm, and prompt, which wait for the event's answer, now or later. A handler that
     * throws cancels. Without a handler an alert titled with the page's host shows
     */
    public final ObjectProperty<EventHandler<WebDialogEvent>> onDialogProperty() {
        return onDialog;
    }

    public final EventHandler<WebDialogEvent> getOnDialog() {
        return onDialog.get();
    }

    public final void setOnDialog(EventHandler<WebDialogEvent> value) {
        onDialog.set(value);
    }

    /**
     * Allows or denies the page's main-frame navigations. FALSE denies, TRUE or null allows, and a handler that throws
     * denies. It is asked for links, script navigations, GET form submits, and every redirect hop. It is not asked for
     * the view's own loads, reloads, and history moves, nor for anything but GET. On Android an allowed navigation is
     * loaded again as a plain load of its url. A typical handler returns false for mailto:, tel:, and foreign hosts
     * and opens them elsewhere
     */
    public final ObjectProperty<Callback<WebNavigationRequest, Boolean>> navigationHandlerProperty() {
        return navigationHandler;
    }

    public final Callback<WebNavigationRequest, Boolean> getNavigationHandler() {
        return navigationHandler.get();
    }

    public final void setNavigationHandler(Callback<WebNavigationRequest, Boolean> handler) {
        navigationHandler.set(handler);
    }

    /**
     * Called for three types of errors:
     * <ul>
     * <li>LOAD_FAILED, a main-frame load that failed, but not one that was stopped or replaced by another. This
     * includes a certificate failure with Reason CERTIFICATE, whose load is cancelled without a way to proceed.</li>
     * <li>HTTP_ERROR, a main-frame document with a status of 400 or more. Its load still succeeds with the server's
     * page.</li>
     * <li>PROCESS_TERMINATED, the web content process gone with the page, which ends a running load. The page stays
     * gone until reload() or load(). A page from loadContent has to be loaded again, and on Android the history starts
     * over.</li>
     * </ul>
     * On the desktop every load fails at once with LOAD_FAILED
     */
    public final ObjectProperty<EventHandler<WebErrorEvent>> onErrorProperty() {
        return onError;
    }

    public final EventHandler<WebErrorEvent> getOnError() {
        return onError.get();
    }

    public final void setOnError(EventHandler<WebErrorEvent> value) {
        onError.set(value);
    }

    /**
     * Called when a navigation turns out to be a file, from android.webkit.DownloadListener and a WKNavigationResponse
     * that WebKit cannot show. Nothing is downloaded and the page stays. The app handles it with MobilePlatform.openUrl
     * or its own HTTP client. blob: and data: urls arrive too, and they are of no use outside the page. PDFs show
     * inline on iOS and are downloads on Android
     */
    public final ObjectProperty<EventHandler<WebDownloadEvent>> onDownloadProperty() {
        return onDownload;
    }

    public final EventHandler<WebDownloadEvent> getOnDownload() {
        return onDownload.get();
    }

    public final void setOnDownload(EventHandler<WebDownloadEvent> value) {
        onDownload.set(value);
    }

    /**
     * Called when the page wants the camera, microphone, or location. Answer with grant() or deny() on the event,
     * now or later. A handler that throws denies. Without a handler each platform does what its web view does by
     * default: Android denies, and iOS asks the user itself
     */
    public final ObjectProperty<EventHandler<WebPermissionEvent>> onPermissionRequestProperty() {
        return onPermissionRequest;
    }

    public final EventHandler<WebPermissionEvent> getOnPermissionRequest() {
        return onPermissionRequest.get();
    }

    public final void setOnPermissionRequest(EventHandler<WebPermissionEvent> value) {
        onPermissionRequest.set(value);
    }

    /**
     * Called when a server wants a user and password (HTTP basic or digest). Answer with proceed() or cancel() on the
     * event, now or later. A handler that throws cancels. Without a handler the login is cancelled, which shows the
     * server's page for it. After a rejected login the platform asks again, so an app that answers from stored
     * credentials should cancel on a repeat
     */
    public final ObjectProperty<EventHandler<WebAuthEvent>> onHttpAuthRequestProperty() {
        return onHttpAuthRequest;
    }

    public final EventHandler<WebAuthEvent> getOnHttpAuthRequest() {
        return onHttpAuthRequest.get();
    }

    public final void setOnHttpAuthRequest(EventHandler<WebAuthEvent> value) {
        onHttpAuthRequest.set(value);
    }

    /**
     * Called for the page's console.log, debug, info, warn, and error, with the types of WebConsoleEvent, and for
     * uncaught errors as ERROR. Only the message is passed, since iOS has no source or line. Android reports
     * console.info as LOG. iOS has no API for it, so a script wraps the main frame's console
     */
    public final ObjectProperty<EventHandler<WebConsoleEvent>> onConsoleMessageProperty() {
        return onConsoleMessage;
    }

    public final EventHandler<WebConsoleEvent> getOnConsoleMessage() {
        return onConsoleMessage.get();
    }

    public final void setOnConsoleMessage(EventHandler<WebConsoleEvent> value) {
        onConsoleMessage.set(value);
    }

    /**
     * Called when the page scrolls, with its offset in CSS pixels as window.scrollX and scrollY, about once per frame
     * while it moves
     */
    public final ObjectProperty<EventHandler<WebScrollEvent>> onScrollChangedProperty() {
        return onScrollChanged;
    }

    public final EventHandler<WebScrollEvent> getOnScrollChanged() {
        return onScrollChanged.get();
    }

    public final void setOnScrollChanged(EventHandler<WebScrollEvent> value) {
        onScrollChanged.set(value);
    }

    /**
     * Lets Safari's Web Inspector and chrome://inspect attach to the pages of every WebView, off by default and meant
     * for debug builds. Android's switch is for the whole process, iOS's needs 16.4
     */
    public static void setInspectable(boolean value) {
        FxThread.checkThread();
        inspectable = value;
        WebEngine.setInspectable(value);
    }

    public static boolean isInspectable() {
        return inspectable;
    }

    public final double getFontScale() {
        return fontScale.get();
    }

    public final void setFontScale(double value) {
        fontScale.set(value);
    }

    /**
     * The text scale, exact as setTextZoom on Android, and as a text-size-adjust style on iOS. NaN and values of zero
     * or less are ignored
     */
    public final DoubleProperty fontScaleProperty() {
        return fontScale;
    }

    public final Color getPageFill() {
        return pageFill.get();
    }

    public final void setPageFill(Color value) {
        pageFill.set(value);
    }

    /**
     * The color behind the page, which a page's own background covers. Transparent shows what is behind the native
     * view, and null is white. -mobile-page-fill in a stylesheet. The theme sets it to the page background (UIKit's
     * systemBackground, Material's surface) in light and dark
     */
    public final ObjectProperty<Color> pageFillProperty() {
        return pageFill;
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    /** Closes and removes the native view, and cancels the load. Later calls and events do nothing */
    @Override
    public void close() {
        FxThread.checkThread();
        if (isClosed()) {
            return;
        }
        engine.close();
        super.close();
    }

    // for the tests, which drive the upcalls
    WebEngine getEngine() {
        return engine;
    }

    // a page's size for layouts that go by the pref size
    @Override
    protected double computePrefWidth(double height) {
        return 800;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 600;
    }

    private final WebEngine engine;
    final ReadOnlyBooleanWrapper loading = new ReadOnlyBooleanWrapper(this, "loading");
    final ReadOnlyBooleanWrapper canGoBack = new ReadOnlyBooleanWrapper(this, "canGoBack");
    final ReadOnlyBooleanWrapper canGoForward = new ReadOnlyBooleanWrapper(this, "canGoForward");
    final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper(this, "progress");
    final ReadOnlyStringWrapper url = new ReadOnlyStringWrapper(this, "url");
    final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper(this, "title");
    private final ObjectProperty<EventHandler<WebPageEvent>> onPageStarted = new SimpleObjectProperty<>(this, "onPageStarted");
    private final ObjectProperty<EventHandler<WebPageEvent>> onPageFinished = new SimpleObjectProperty<>(this, "onPageFinished");
    private final BooleanProperty javaScriptEnabled = new SimpleBooleanProperty(this, "javaScriptEnabled", true) {
        @Override
        protected void invalidated() {
            engine.setJavaScriptEnabled(get());
        }
    };
    private final BooleanProperty autoplay = new SimpleBooleanProperty(this, "autoplay") {
        @Override
        protected void invalidated() {
            engine.setAutoplay(get());
        }
    };
    private final StringProperty assetFolder = new SimpleStringProperty(this, "assetFolder") {
        @Override
        public void set(String folder) {
            if (folder != null && folder.replace("/", "").isEmpty()) {
                throw new IllegalArgumentException("not a folder below the classpath root: '" + folder + "'");
            }
            super.set(folder);
        }

        @Override
        protected void invalidated() {
            engine.setAssets(get());
        }
    };
    private final StringProperty userAgent = new SimpleStringProperty(this, "userAgent") {
        @Override
        protected void invalidated() {
            engine.setUserAgent(get());
        }
    };
    private final ObjectProperty<EventHandler<WebDialogEvent>> onDialog = new SimpleObjectProperty<>(this, "onDialog") {
        @Override
        protected void invalidated() {
            engine.setDialogHandlerEnabled(get() != null);
        }
    };
    private final ObjectProperty<Callback<WebNavigationRequest, Boolean>> navigationHandler = new SimpleObjectProperty<>(this, "navigationHandler") {
        @Override
        protected void invalidated() {
            engine.setNavigationHandlerEnabled(get() != null);
        }
    };
    private final ObjectProperty<EventHandler<WebErrorEvent>> onError = new SimpleObjectProperty<>(this, "onError");
    private final ObjectProperty<EventHandler<WebDownloadEvent>> onDownload = new SimpleObjectProperty<>(this, "onDownload");
    private final ObjectProperty<EventHandler<WebPermissionEvent>> onPermissionRequest = new SimpleObjectProperty<>(this, "onPermissionRequest") {
        @Override
        protected void invalidated() {
            engine.setPermissionHandlerEnabled(get() != null);
        }
    };
    private final ObjectProperty<EventHandler<WebAuthEvent>> onHttpAuthRequest = new SimpleObjectProperty<>(this, "onHttpAuthRequest") {
        @Override
        protected void invalidated() {
            engine.setHttpAuthHandlerEnabled(get() != null);
        }
    };
    private final ObjectProperty<EventHandler<WebConsoleEvent>> onConsoleMessage = new SimpleObjectProperty<>(this, "onConsoleMessage") {
        @Override
        protected void invalidated() {
            engine.setConsoleHandlerEnabled(get() != null);
        }
    };
    private final ObjectProperty<EventHandler<WebScrollEvent>> onScrollChanged = new SimpleObjectProperty<>(this, "onScrollChanged") {
        @Override
        protected void invalidated() {
            engine.setScrollHandlerEnabled(get() != null);
        }
    };
    private final DoubleProperty fontScale = new SimpleDoubleProperty(this, "fontScale", 1) {
        @Override
        protected void invalidated() {
            engine.setFontScale(get());
        }
    };
    private final StyleableObjectProperty<Color> pageFill = new SimpleStyleableObjectProperty<>(PAGE_FILL, this, "pageFill", Color.WHITE) {
        @Override
        protected void invalidated() {
            engine.setPageFill(get());
        }
    };

    private static boolean inspectable; // FX thread only
    private static final CssMetaData<WebView, Color> PAGE_FILL = new CssMetaData<>("-mobile-page-fill",
            StyleConverter.getColorConverter(), Color.WHITE) {
        @Override
        public boolean isSettable(WebView view) {
            return !view.pageFill.isBound();
        }

        @Override
        public StyleableProperty<Color> getStyleableProperty(WebView view) {
            return view.pageFill;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(PAGE_FILL);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
