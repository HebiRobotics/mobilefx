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
 * Shows a web page in the scene, using WKWebView on iOS and android.webkit.WebView on Android. The page fills the whole
 * node and ignores the padding. The style classes are native-view and web-view. Of the properties in this class, only
 * pageFill can be set in CSS.
 * <p>
 * A WebView has to be created and used on the FX thread. Other threads get an IllegalStateException. There is no
 * separate engine object as in JavaFX, so the view also has the methods and properties for loading, the history, and
 * the page handlers.
 * <p>
 * close() frees the native view. A WebView that is not closed stays alive together with the web content process,
 * timers, and audio.
 * <p>
 * The light or dark mode of the page (prefers-color-scheme) follows the appearance of the app. On Android a page comes
 * back after the activity was recreated, but without the form and script state.
 * <p>
 * On the desktop the view only shows the placeholder of NativeView. Every load reports LOAD_FAILED to onError, and
 * scripts complete exceptionally with an UnsupportedOperationException.
 * <p>
 * A Page can override onBack() to let the back action go through the history of the web page:
 * <pre>{@code
 * if (webView.canGoBack()) {
 *     webView.goBack();
 *     return true;
 * }
 * return false;
 * }</pre>
 * Unencrypted http needs a setting in the app:
 * <ul>
 * <li>Android: android:usesCleartextTraffic="true" or a network security config on the application</li>
 * <li>iOS: NSAppTransportSecurity with NSAllowsArbitraryLoadsInWebContent or NSAllowsLocalNetworking. Devices on the
 * local network also need the local network usage description.</li>
 * </ul>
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

    /** Loads the page at the url. Null or empty loads an empty page. */
    public final void load(String url) {
        load(url, null);
    }

    /** Loads the page at the url. The headers are only sent with the request for this url, null or empty for none. */
    public final void load(String url, Map<String, String> headers) {
        engine.load(url, headers);
    }

    /** Posts the body to the url as a form (application/x-www-form-urlencoded). A null body is sent as an empty one. */
    public final void post(String url, byte[] body) {
        engine.post(url, body);
    }

    /** Loads the html as a page. Without a viewport meta tag the page renders at desktop width. */
    public final void loadContent(String content) {
        loadContent(content, "text/html", null);
    }

    /**
     * Loads the content as a page of the given type. On iOS such a page has no history (pushState adds no entry), and
     * reload() does not bring the page back. This is how loadHTMLString works in WKWebView.
     *
     * @param contentType the MIME type of the content, null for text/html
     * @param baseUrl the url that relative links in the content are resolved against, null for none
     */
    public final void loadContent(String content, String contentType, String baseUrl) {
        engine.loadContent(content, contentType, baseUrl);
    }

    /**
     * Loads the current page again. If the last load failed before it showed a page, that load is repeated. Does
     * nothing if there is neither a page nor a load.
     * <p>
     * On iOS a page from loadContent goes blank or turns into the page at the base URL from the network, so load the
     * content again instead.
     */
    public final void reload() {
        engine.reload();
    }

    /** Stops loading the current page. The stopped load does not fire any more events. */
    public final void stopLoading() {
        engine.stopLoading();
    }

    /**
     * Runs the script in the global scope of the page. The script runs asynchronously, and the returned future
     * completes on the FX thread.
     * <p>
     * The result is converted in the same way as by JSON.stringify:
     * <ul>
     * <li>null, undefined, and functions are null</li>
     * <li>numbers are an Integer if they are whole and in the int range, otherwise a Double</li>
     * <li>booleans are a Boolean, and strings and dates are a String</li>
     * <li>arrays are a List, and objects are a Map in the order of the keys. DOM nodes are empty maps.</li>
     * </ul>
     * If the script throws, the future completes exceptionally with the message. A new load or closing the view cancels
     * the pending calls. On the desktop the future completes exceptionally right away with an
     * UnsupportedOperationException.
     * <p>
     * Calling get or join on the FX thread before the future has completed throws an IllegalStateException, because the
     * call would wait forever.
     * <p>
     * window.scrollTo(0, y) scrolls the page, and onScrollChanged reports the scroll position.
     */
    public final CompletableFuture<Object> executeScript(String script) {
        return engine.executeScript(script);
    }

    /**
     * Makes a function available to the JavaScript of the pages, which call it with await app.name(arg).
     * <p>
     * The object window.app is defined at the start of a document if at least one function is registered, and only in
     * the main frame. Changes therefore only affect pages that are loaded afterwards. Every page in the main frame can
     * call the functions, so apps that show foreign pages should check getUrl() in the function.
     * <p>
     * The function takes exactly one argument. A call without an argument passes null, and a call with more than one
     * rejects with a TypeError. The argument and the return value are converted as in executeScript.
     * <p>
     * The function runs on the FX thread. If it returns a CompletionStage, the page gets the answer once the stage
     * completes. If the function throws or the stage fails, the call rejects with an Error that has the message of the
     * exception. The call also rejects if the return value is not null, Boolean, Number, String, List, or Map. This
     * case is logged as well.
     *
     * @param name a JavaScript identifier, otherwise an IllegalArgumentException is thrown. A function that already has
     * this name is replaced.
     */
    public final void addFunction(String name, Callback<Object, Object> function) {
        engine.addFunction(name, function);
    }

    /** Removes the function for pages that are loaded afterwards. Does nothing for an unknown name. */
    public final void removeFunction(String name) {
        engine.removeFunction(name);
    }

    /**
     * Whether a page is loading. This starts with the call that requests the page or with a link in the page, and ends
     * once the load finishes, fails, or is stopped.
     */
    public final ReadOnlyBooleanProperty loadingProperty() {
        return loading.getReadOnlyProperty();
    }

    public final boolean isLoading() {
        return loading.get();
    }

    /** The progress of the current load from 0 to 1 */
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

    /** Called with the url once a page has loaded. It is not called for a load that failed or was stopped. */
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

    /** Goes to the previous page. Does nothing when there is none. */
    public final void goBack() {
        engine.goBack();
    }

    /** Goes to the next page. Does nothing when there is none. */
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

    /** The title of the current page, null for none */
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
     * Whether media can play without a tap. The default is false.
     * <p>
     * On iOS a change recreates the native web view, so set this before the first load. The new view starts with an
     * empty history and loads the current page again. If the app loaded this page itself, the same call is repeated,
     * e.g. with the headers. If the user followed links to the page, only the url is loaded.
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
     * The classpath folder that is served at getAssetOrigin(), such as /us/hebi/app/web. The default is null for no
     * folder. The classpath root throws an IllegalArgumentException.
     * <p>
     * The files have to be part of the native image, for example with @Reachable(resources = ...). The MIME type
     * depends on the file extension, and text is sent as UTF-8. Missing files and paths outside of the folder return a
     * 404. The path of a folder also returns a 404, because it does not fall back to index.html.
     * <p>
     * Files are always sent completely, without support for Range requests. Audio and video should therefore be played
     * with a MediaPlayer or loaded from a file or network url.
     * <p>
     * On iOS a change recreates the native web view, so set the folder before the first load. The new view starts with
     * an empty history and loads the current page again.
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
     * The origin of the files in the assets folder, so a page loads as getAssetOrigin() + "/index.html". Null on the
     * desktop, which loads nothing.
     * <ul>
     * <li>Android: https://appassets.androidplatform.net</li>
     * <li>iOS: app://localhost, because WKWebView does not let apps serve https</li>
     * </ul>
     */
    public final String getAssetOrigin() {
        return MobilePlatform.isAndroid() ? "https://appassets.androidplatform.net"
                : MobilePlatform.isIos() ? "app://localhost" : null;
    }

    /** The user agent that pages are loaded with. The default is null for the user agent of the platform. */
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
     * Called when the page opens an alert, confirm, or prompt. The page waits until the app answers the event, which
     * can also happen later. If the handler throws, the dialog is canceled. Without a handler, the view shows a native
     * alert with the host of the page in the title.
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
     * Allows or denies navigations of the page in the main frame. FALSE denies, and TRUE or null allows. A handler that
     * throws denies. A typical handler returns false for mailto:, tel:, and foreign hosts, and opens them elsewhere.
     * <p>
     * The handler is called for links, script navigations, forms that are submitted with GET, and every redirect. It is
     * not called for the loads of the app, reloads, and moves in the history, or for any request other than GET.
     * <p>
     * On Android an allowed navigation is started again as a plain load of the url.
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
     * <li>LOAD_FAILED: a load in the main frame failed. This includes invalid certificates (Reason CERTIFICATE), which
     * can't be accepted. A load that was stopped or replaced by another one is not reported.</li>
     * <li>HTTP_ERROR: the document in the main frame has a status of 400 or more. The load still succeeds with the page
     * that the server sent.</li>
     * <li>PROCESS_TERMINATED: the web content process is gone together with the page, which also ends a running load.
     * The page stays gone until reload() or load(). A page from loadContent has to be loaded again, and on Android the
     * history starts over.</li>
     * </ul>
     * On the desktop every load fails right away with LOAD_FAILED.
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
     * Called when a navigation leads to a file instead of a page. The current page stays, and nothing is downloaded.
     * The app can pass the url to MobilePlatform.openUrl or download the file with an HTTP client. The url can also
     * start with blob: or data:, which is of no use outside of the page.
     * <p>
     * PDF files are shown in the page on iOS, but they are downloads on Android.
     * <p>
     * Similar to android.webkit.DownloadListener and to a WKNavigationResponse that WebKit cannot show.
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
     * Called when the page asks for the camera, the microphone, or the location (Android only). Answer with grant() or
     * deny() on the event, now or later. If the handler throws, the request is denied. Without a handler, Android
     * denies the request, and iOS asks the user.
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
     * Called when a server asks for a user and password (HTTP basic or digest). Answer with proceed() or cancel() on
     * the event, now or later. If the handler throws, the login is canceled.
     * <p>
     * Without a handler the login is canceled as well, which shows the page that the server sends without a login. iOS
     * first tries a login that it remembers.
     * <p>
     * The platform asks again after a rejected login, so apps that answer with stored credentials should cancel the
     * second request.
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
     * Called when the page logs with console.log, debug, info, warn, or error, which are the types of WebConsoleEvent.
     * Uncaught errors are reported as ERROR. The event only has the message, because iOS has no source or line.
     * <p>
     * Android reports console.info as LOG. iOS has no API for the console, so a script wraps the console of the main
     * frame.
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
     * Called about once per frame while the page scrolls. The offset is in CSS pixels, the same as window.scrollX and
     * window.scrollY in the page.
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
     * Lets Safari's Web Inspector and chrome://inspect attach to the pages of every WebView. This is off by default and
     * meant for debug builds. On Android the setting applies to the whole process, and iOS needs version 16.4 or later.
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
     * The scale of the text. The default is 1, and NaN and values of zero or less are ignored. Android applies the
     * exact scale with setTextZoom, and iOS sets the text-size-adjust style of the page.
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
     * The color behind the page, which is covered if the page has a background. Transparent shows what is behind the
     * native view, and null is white.
     * <p>
     * The name in a stylesheet is -mobile-page-fill. The theme sets it to the page background in light and dark mode,
     * which is systemBackground in UIKit and surface in Material.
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

    /** Closes and removes the native view, and cancels the load. Later calls and events do nothing. */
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

    // the size of a page for layouts that use the pref size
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
