package us.hebi.mobilefx.web.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.ClipData;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.HttpAuthHandler;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import us.hebi.mobile.platform.android.MobileHost;
import us.hebi.mobile.platform.android.MobileNativeViews;
import us.hebi.mobile.platform.android.RequestActivity;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The Android WebViews behind the web views of the image. The image calls this class through JNI (mobilefx_web.c) on
 * any thread. The events go back on the main thread, and requests for asset files come from threads of the WebView. The
 * settings and the last load are kept until the app has an activity, and are applied once the view is created.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikWebView {

    // Returns the id of a new web view for the NativeViewHandle in the image. All upcalls pass the handle of the image
    static int create(long handle) {
        final State state = new State();
        state.handle = handle;
        state.id = MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                return state.create(activity);
            }
        }, new MobileNativeViews.Closer() {
            @Override
            public void close(View view) {
                DalvikWebView.close(state);
            }

            @Override
            public void onLost(View view) {
                DalvikWebView.saveAndDestroy(state);
            }
        });
        MAIN.post(() -> {
            if (!state.closed) {
                states.put(state.id, state);
            }
        });
        return state.id;
    }

    // The headers as a JSON object of strings, which may be null
    static void load(int id, String url, String headers) {
        final Map<String, String> headerMap = parseHeaders(headers);
        runWithState(id, state -> {
            state.lastUrl = url;
            state.lastHeaders = headerMap;
            state.mainFrameUrl = url;
            if (state.view != null) {
                state.beginOwnLoad();
                state.view.loadUrl(url, headerMap);
            } else {
                state.setPending(url, null, null, null);
            }
        });
    }

    // A form post. A reload without history, such as after the render process died, does not repeat it
    static void post(int id, String url, byte[] body) {
        runWithState(id, state -> {
            state.lastUrl = null;
            state.lastHeaders = Collections.emptyMap();
            state.mainFrameUrl = url;
            if (state.view != null) {
                state.beginOwnLoad();
                state.view.postUrl(url, body);
            } else {
                state.setPending(url, null, null, null);
                state.body = body;
            }
        });
    }

    // Loads the content as UTF-8. Relative URLs are resolved against baseUrl, which may be null
    static void loadContent(int id, String content, String mimeType, String baseUrl) {
        runWithState(id, state -> {
            state.lastUrl = null;
            state.lastHeaders = Collections.emptyMap();
            if (state.view != null) {
                state.beginOwnLoad();
                state.view.loadDataWithBaseURL(baseUrl, content, mimeType, "UTF-8", null);
            } else {
                state.setPending(null, content, mimeType, baseUrl);
            }
        });
    }

    // Does nothing before the view exists, since the pending load still follows. A view without history, such as after
    // its render process died, loads the last url with its headers or a blank page
    static void reload(int id) {
        runWithState(id, state -> {
            if (state.view == null) {
                return;
            }
            state.beginOwnLoad();
            if (state.view.copyBackForwardList().getSize() == 0) {
                state.mainFrameUrl = state.lastUrl != null ? state.lastUrl : "about:blank";
                state.view.loadUrl(state.mainFrameUrl, state.lastHeaders);
            } else {
                state.mainFrameUrl = state.view.getUrl();
                state.view.reload();
            }
        });
    }

    // Before the view exists it drops the pending load
    static void stop(int id) {
        runWithState(id, state -> {
            if (state.view != null) {
                state.view.stopLoading();
            } else {
                state.setPending(null, null, null, null);
            }
        });
    }

    static void setJavaScriptEnabled(int id, boolean enabled) {
        runWithState(id, state -> {
            state.javaScript = enabled;
            if (state.view != null) {
                state.view.getSettings().setJavaScriptEnabled(enabled);
            }
        });
    }

    static void setAutoplay(int id, boolean autoplay) {
        runWithState(id, state -> {
            state.autoplay = autoplay;
            if (state.view != null) {
                state.view.getSettings().setMediaPlaybackRequiresUserGesture(!autoplay);
            }
        });
    }

    // Whether the image answers the requests to the asset origin
    static void setAssetsEnabled(int id, boolean on) {
        runWithState(id, state -> state.assets = on);
    }

    // Null for the default of the WebView
    static void setUserAgent(int id, String userAgent) {
        runWithState(id, state -> {
            state.userAgent = userAgent;
            if (state.view != null) {
                state.view.getSettings().setUserAgentString(userAgent);
            }
        });
    }

    static void setBackground(int id, int argb) {
        runWithState(id, state -> {
            state.background = argb;
            if (state.view != null) {
                state.view.setBackgroundColor(argb);
            }
        });
    }

    static void setFontScale(int id, double scale) {
        runWithState(id, state -> {
            state.fontScale = scale;
            if (state.view != null) {
                state.view.getSettings().setTextZoom((int) Math.round(scale * 100));
            }
        });
    }

    // Goes back for -1 and forward for 1. Does nothing without a view or a page in that direction
    static void goInHistory(int id, int direction) {
        runWithState(id, state -> {
            if (state.view == null) {
                return;
            }
            if (direction < 0 && state.view.canGoBack()) {
                state.view.goBack();
            } else if (direction > 0 && state.view.canGoForward()) {
                state.view.goForward();
            }
        });
    }

    // Answers with nativeScriptResult: the JSON text of the result, or an error without a view. A closed view does not
    // answer
    static void executeScript(int id, long call, String script) {
        runWithState(id, state -> {
            if (state.view == null) {
                nativeScriptResult(state.handle, call, null, "no web view");
                return;
            }
            state.calls.add(call);
            state.view.evaluateJavascript(script, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String json) {
                    if (state.calls.remove(call)) {
                        nativeScriptResult(state.handle, call, json, null);
                    }
                }
            });
        });
    }

    // The script that defines the functions at the start of pages loaded afterwards, null to remove them
    static void setFunctions(int id, String script) {
        runWithState(id, state -> {
            state.functions = script;
            if (state.view != null) {
                applyFunctions(state, state.view);
            }
        });
    }

    // Passes the reply to the page. Does nothing for an unknown or answered call
    static void replyToFunctionCall(int id, long call, String reply) {
        runWithState(id, state -> {
            JavaScriptReplyProxy replyProxy = state.functionCalls.remove(call);
            if (replyProxy != null && reply != null) {
                replyProxy.postMessage(reply);
            }
        });
    }

    // Whether the image answers the dialogs of the page, nonzero for all three. Read when the page opens one
    static void setDialogHandlers(int id, int on) {
        runWithState(id, state -> state.dialogOn = on);
    }

    // Answers an open dialog of the page. The text is only used for a prompt with ok. Does nothing for an unknown or
    // answered call
    static void answerDialog(int id, long call, boolean ok, String text) {
        runWithState(id, state -> {
            PendingDialog dialog = state.dialogs.remove(call);
            if (dialog == null) {
                return;
            }
            if (dialog.kind == ALERT) {
                dialog.result.confirm();
            } else if (!ok) {
                dialog.result.cancel();
            } else if (dialog.kind == PROMPT) {
                ((JsPromptResult) dialog.result).confirm(text);
            } else {
                dialog.result.confirm();
            }
        });
    }

    // Whether the image decides the main-frame navigations of the page, read when the page starts one
    static void setNavigationHandler(int id, boolean on) {
        runWithState(id, state -> state.navigationHandler = on);
    }

    // Answers an open navigation. Allow loads the url, and deny drops it. Does nothing for an unknown or answered call.
    // Denying a redirect of a load that the image started ends that load as canceled
    static void answerNavigation(int id, long call, boolean allow) {
        runWithState(id, state -> {
            String url = state.navigations.remove(call);
            if (url == null) {
                return;
            }
            if (allow && state.view != null) {
                state.view.loadUrl(url);
            } else if (!allow && state.requested) {
                state.requested = false;
                nativeLoadFailed(state.handle, true, url, "", 0, 0);
            }
        });
    }

    // Whether the image answers the camera, microphone, and location requests of the page, read when the page asks
    static void setPermissionHandler(int id, boolean on) {
        runWithState(id, state -> state.permissionHandler = on);
    }

    // Grants or denies an open permission request. Does nothing for an unknown or answered call
    static void answerPermissionRequest(int id, long call, boolean granted) {
        runWithState(id, state -> {
            PendingPermission permission = state.permissions.remove(call);
            if (permission != null) {
                permission.answer(granted);
            }
        });
    }

    // Whether the image answers the login requests of servers, read when a server asks
    static void setHttpAuthHandler(int id, boolean on) {
        runWithState(id, state -> state.httpAuthHandler = on);
    }

    // Answers an open login. The user and password are only used with ok. Does nothing for an unknown or answered call
    static void answerHttpAuth(int id, long call, boolean ok, String user, String password) {
        runWithState(id, state -> {
            HttpAuthHandler handler = state.httpAuths.remove(call);
            if (handler == null) {
                return;
            }
            if (ok) {
                handler.proceed(user, password);
            } else {
                handler.cancel();
            }
        });
    }

    // Answers with nativeCookies: the cookies of the url as JSON, only name and value since CookieManager returns no
    // more
    static void getCookies(long call, String url) {
        MAIN.post(() -> {
            String header = CookieManager.getInstance().getCookie(url);
            JSONArray cookies = new JSONArray();
            try {
                for (String pair : header == null ? new String[0] : header.split(";")) {
                    if (pair.trim().isEmpty()) {
                        continue;
                    }
                    int equals = pair.indexOf('='); // a cookie without a name comes as its value alone
                    cookies.put(new JSONObject()
                            .put("name", equals < 0 ? "" : pair.substring(0, equals).trim())
                            .put("value", pair.substring(equals + 1).trim()));
                }
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
            nativeCookies(call, cookies.toString());
        });
    }

    // Answers with nativeDataDone once the store took the Set-Cookie line and wrote it to disk
    static void setCookie(long call, String url, String line) {
        MAIN.post(() -> {
            final CookieManager cookies = CookieManager.getInstance();
            cookies.setCookie(url, line, new ValueCallback<Boolean>() {
                @Override
                public void onReceiveValue(Boolean ok) {
                    cookies.flush();
                    nativeDataDone(call, ok != null && ok);
                }
            });
        });
    }

    // Answers with nativeDataDone once everything in types is cleared. Not ok if there was no WebView to clear the
    // cache
    static void clearData(long call, int types) {
        MAIN.post(() -> {
            final boolean ok = (types & CACHE) == 0 || clearCache();
            if ((types & STORAGE) != 0) {
                WebStorage.getInstance().deleteAllData();
            }
            if ((types & COOKIES) == 0) {
                nativeDataDone(call, ok);
                return;
            }
            final CookieManager cookies = CookieManager.getInstance();
            cookies.removeAllCookies(new ValueCallback<Boolean>() {
                @Override
                public void onReceiveValue(Boolean removedAny) {
                    cookies.flush();
                    nativeDataDone(call, ok);
                }
            });
        });
    }

    // Whether chrome://inspect may attach. This applies to the whole process, and WebView wants the call on the UI
    // thread
    static void setInspectable(boolean on) {
        MAIN.post(() -> WebView.setWebContentsDebuggingEnabled(on));
    }

    // Whether the image receives the console of the page, read when the page logs
    static void setConsoleHandler(int id, boolean on) {
        runWithState(id, state -> state.consoleHandler = on);
    }

    // Whether the image receives the scrolls of the page. The view only has a listener while this is on
    static void setScrollHandler(int id, boolean on) {
        runWithState(id, state -> {
            state.scrollHandler = on;
            if (state.view != null) {
                if (on) {
                    state.addScrollListener(state.view);
                } else {
                    state.removeScrollListener(state.view);
                }
            }
        });
    }

    // The prefers-color-scheme of the page: 1 dark, 0 light, -1 same as the system. WebView reads it from the theme of
    // its context when the view is created and when the configuration changes
    static void setAppearance(int id, int appearance) {
        runWithState(id, state -> {
            if (state.appearance == appearance) {
                return;
            }
            state.appearance = appearance;
            if (state.view != null) {
                state.view.getContext().getTheme().applyStyle(getPageTheme(state.view.getContext(), appearance), true);
                state.view.dispatchConfigurationChanged(state.view.getResources().getConfiguration());
            }
        });
    }

    // Runs the action later on the UI thread with the state of the view. Skipped if the view is closed by then
    private static void runWithState(int id, Consumer<State> action) {
        MAIN.post(() -> {
            State state = states.get(id);
            if (state != null) {
                action.accept(state);
            }
        });
    }

    // The platform theme for the page, because WebView uses isLightTheme of the theme. -1 uses the night mode of the
    // configuration
    private static int getPageTheme(Context context, int appearance) {
        boolean dark = appearance < 0
                ? (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                : appearance == 1;
        return dark ? android.R.style.Theme_DeviceDefault : android.R.style.Theme_DeviceDefault_Light;
    }

    // The console levels of the image: 0 log, 1 debug, 3 warning, 4 error. Chromium reports console.debug as a tip and
    // console.info as a log, so info never arrives
    private static int getConsoleLevel(ConsoleMessage.MessageLevel level) {
        switch (level) {
            case DEBUG:
            case TIP:
                return 1;
            case WARNING:
                return 3;
            case ERROR:
                return 4;
            default:
                return 0;
        }
    }

    // On the UI thread: clears the cache, which all views of the app share. Uses any live view or creates a temporary
    // one. False if there is no activity for a temporary view
    private static boolean clearCache() {
        for (State state : states.values()) {
            if (state.view != null) {
                state.view.clearCache(true);
                return true;
            }
        }
        Activity activity = MobileHost.getCurrentActivity();
        if (activity == null) {
            return false;
        }
        WebView view = new WebView(activity);
        view.clearCache(true);
        view.destroy();
        return true;
    }

    // On the UI thread: replaces the document-start script and listens for its calls, or removes both without a script
    private static void applyFunctions(final State state, WebView view) {
        if (state.functionsHandler != null) {
            state.functionsHandler.remove();
            state.functionsHandler = null;
        }
        if (state.functions == null) {
            if (state.listening) {
                WebViewCompat.removeWebMessageListener(view, CHANNEL);
                state.listening = false;
            }
            state.functionCalls.clear();
            return;
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
                || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            if (!functionsWarned) {
                Log.w("mobilefx-web", "This WebView has no message listener or document-start script, so no functions");
                functionsWarned = true;
            }
            return;
        }
        state.functionsHandler = WebViewCompat.addDocumentStartJavaScript(view, state.functions, ALL_ORIGINS);
        if (!state.listening) {
            WebViewCompat.addWebMessageListener(view, CHANNEL, ALL_ORIGINS, new WebViewCompat.WebMessageListener() {
                @Override
                public void onPostMessage(WebView view, WebMessageCompat message, Uri sourceOrigin,
                        boolean isMainFrame, JavaScriptReplyProxy replyProxy) {
                    if (!isMainFrame || message.getData() == null) {
                        return;
                    }
                    long call = ++state.lastFunctionCall;
                    state.functionCalls.put(call, replyProxy);
                    nativeFunctionCall(state.handle, call, message.getData());
                }
            });
            state.listening = true;
        }
    }

    // On the UI thread: tells the image whether the view can go back and forward, unless nothing changed since the last
    // time
    private static void sendBackForward(State state, WebView view) {
        int backForward = (view.canGoBack() ? 1 : 0) | (view.canGoForward() ? 2 : 0);
        if (backForward != state.backForward) {
            state.backForward = backForward;
            nativeBackForward(state.handle, (backForward & 1) != 0, (backForward & 2) != 0);
        }
    }

    // Called on the UI thread when the image closes the view: answers the open calls, removes and destroys the view,
    // and then releases the handle of the image
    private static void close(State state) {
        // waits for asset requests in progress, because the handle is released at the end
        synchronized (state) {
            state.closed = true;
        }
        states.remove(state.id);
        cancelCalls(state);
        WebView view = state.view;
        if (view != null) {
            destroy(state, view);
            state.view = null;
        }
        nativeUnregister(state.handle);
    }

    // Called on the UI thread when the activity of the view is lost: answers the open calls, saves the history for the
    // next view, and destroys this one
    private static void saveAndDestroy(State state) {
        cancelCalls(state);
        WebView view = state.view;
        state.saved = new Bundle();
        if (view.saveState(state.saved) == null) {
            state.saved = null;
        }
        state.lost = true;
        destroy(state, view);
        state.container = null;
        state.view = null;
        state.functionsHandler = null;
        state.listening = false;
        state.backForward = -1;
        // the next view starts without a running load
        state.requested = false;
        state.pageLoading = false;
        state.staleFinishes = 0;
    }

    // On the UI thread after the render process died: answers the open calls and replaces the dead WebView with a new
    // one. It has the same settings, but the history starts over
    private static void recreate(State state) {
        cancelCalls(state);
        destroy(state, state.view);
        state.functionsHandler = null;
        state.listening = false;
        state.backForward = -1;
        state.view = state.createWebView(state.container.getContext());
        state.container.addView(state.view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        nativeProcessGone(state.handle);
        sendBackForward(state, state.view);
        nativeTitle(state.handle, "");
        if (state.scrollHandler) {
            nativeScroll(state.handle, 0, 0);
        }
    }

    // On the UI thread: ends fullscreen, removes the view from its parent, and destroys it. The view does not call back
    // after this
    private static void destroy(State state, WebView view) {
        endFullscreen(state);
        view.setWebViewClient(new WebViewClient());
        view.setWebChromeClient(null);
        view.setOnScrollChangeListener(null);
        if (view.getParent() != null) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        view.destroy();
    }

    // On the UI thread: shows the fullscreen element of a page. This needs a separate window, because the surface of
    // the activity draws over everything in the activity window. The system bars are only hidden in the new window.
    // Back cancels fullscreen
    private static void showFullscreen(final State state, View view, WebChromeClient.CustomViewCallback callback) {
        hideFullscreen(state);
        final android.app.Dialog dialog = new android.app.Dialog(state.view.getContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(view, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface cancelled) {
                if (state.fullscreen == dialog) {
                    endFullscreen(state);
                }
            }
        });
        Window window = dialog.getWindow();
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        window.setAttributes(attributes);
        state.fullscreen = dialog;
        state.fullscreenView = view;
        state.fullscreenCallback = callback;
        dialog.show();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController insets = window.getInsetsController();
            insets.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            insets.hide(WindowInsets.Type.systemBars());
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    // On the UI thread: tells the page to leave fullscreen, and closes the window in case the page did not do it
    private static void endFullscreen(State state) {
        WebChromeClient.CustomViewCallback callback = state.fullscreenCallback;
        if (callback != null) {
            state.fullscreenCallback = null;
            callback.onCustomViewHidden();
        }
        hideFullscreen(state);
    }

    // On the UI thread: closes the fullscreen window and takes the element out of it. The system bars were only hidden
    // for that window
    private static void hideFullscreen(State state) {
        android.app.Dialog dialog = state.fullscreen;
        if (dialog == null) {
            return;
        }
        View view = state.fullscreenView;
        state.fullscreen = null;
        state.fullscreenView = null;
        state.fullscreenCallback = null;
        dialog.dismiss();
        if (view.getParent() != null) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
    }

    // The headers of a load, empty for null or JSON that does not parse
    private static Map<String, String> parseHeaders(String json) {
        Map<String, String> headers = new HashMap<>();
        if (json == null) {
            return headers;
        }
        try {
            JSONObject object = new JSONObject(json);
            for (Iterator<String> keys = object.keys(); keys.hasNext(); ) {
                String key = keys.next();
                if (!object.isNull(key)) {
                    headers.put(key, object.getString(key));
                }
            }
        } catch (JSONException e) {
            headers.clear();
        }
        return headers;
    }

    // The uris from the result of a file chooser, null when canceled
    private static Uri[] getPickedUris(int resultCode, Intent data) {
        ClipData clip = data == null ? null : data.getClipData();
        if (resultCode != Activity.RESULT_OK || clip == null) {
            return WebChromeClient.FileChooserParams.parseResult(resultCode, data);
        }
        Uri[] uris = new Uri[clip.getItemCount()];
        for (int i = 0; i < uris.length; i++) {
            uris[i] = clip.getItemAt(i).getUri();
        }
        return uris;
    }

    // On the UI thread: pauses the views while the activity of the app is stopped. The callbacks are registered with
    // the first view and stay, so a view that is created while the activity is stopped always starts paused
    private static void registerLifecycleCallbacks(Application app) {
        if (watched == null) {
            watched = app;
            app.registerActivityLifecycleCallbacks(ACTIVITIES);
        }
    }

    // On the UI thread: answers the open scripts, cancels the open dialogs and logins, denies the open permission
    // requests, and drops the open function calls and navigations
    private static void cancelCalls(State state) {
        for (long call : state.calls) {
            nativeScriptResult(state.handle, call, null, "closed");
        }
        state.calls.clear();
        for (PendingDialog dialog : state.dialogs.values()) {
            dialog.result.cancel();
        }
        state.dialogs.clear();
        if (state.pageDialog != null) {
            state.pageDialog.dismiss();
            state.answerDialog(false, null);
        }
        for (PendingPermission permission : state.permissions.values()) {
            permission.answer(false);
        }
        state.permissions.clear();
        for (HttpAuthHandler handler : state.httpAuths.values()) {
            handler.cancel();
        }
        state.httpAuths.clear();
        state.functionCalls.clear();
        state.navigations.clear();
    }

    // The settings of one web view and its latest load. Once the view exists, also the view with its open scripts and
    // calls
    private static final class State {

        // On the UI thread: creates the container with the WebView and starts the pending load. Without a pending load,
        // a view that replaces a lost one gets the old history, or loads the last url if there is no history. If there
        // is no url either, the image is told that the page is gone
        View create(Activity activity) {
            FrameLayout container = new FrameLayout(activity);
            WebView view = createWebView(activity);
            container.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (url != null && body != null) {
                view.postUrl(url, body);
            } else if (url != null) {
                view.loadUrl(url, lastHeaders);
            } else if (content != null) {
                view.loadDataWithBaseURL(baseUrl, content, mimeType, "UTF-8", null);
            } else if (saved != null) {
                view.restoreState(saved);
            } else if (lost && lastUrl != null) {
                mainFrameUrl = lastUrl;
                view.loadUrl(lastUrl, lastHeaders);
            }
            boolean gone = lost && url == null && content == null && saved == null && lastUrl == null;
            requested = url != null || content != null;
            setPending(null, null, null, null);
            this.container = container;
            this.view = view;
            registerLifecycleCallbacks(activity.getApplication());
            if (lost) {
                lost = false;
                saved = null;
                if (gone) {
                    nativeProcessGone(handle);
                }
                sendBackForward(this, view);
            }
            return container;
        }

        // On the UI thread: creates a WebView with the settings, clients, and functions of this state
        WebView createWebView(Context context) {
            final WebView view = new WebView(new ContextThemeWrapper(context, getPageTheme(context, appearance)));
            WebSettings settings = view.getSettings();
            settings.setJavaScriptEnabled(javaScript);
            settings.setMediaPlaybackRequiresUserGesture(!autoplay);
            settings.setDomStorageEnabled(true);
            settings.setUserAgentString(userAgent);
            settings.setTextZoom((int) Math.round(fontScale * 100));
            settings.setBuiltInZoomControls(true);
            settings.setDisplayZoomControls(false);
            settings.setUseWideViewPort(true);
            settings.setLoadWithOverviewMode(true);
            if (background != null) {
                view.setBackgroundColor(background);
            }
            view.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    if (request.isForMainFrame()) {
                        mainFrameUrl = request.getUrl().toString();
                    }
                    if (!navigationHandler || !request.isForMainFrame()) {
                        return false;
                    }
                    long call = ++lastNavigation;
                    String url = request.getUrl().toString();
                    navigations.put(call, url);
                    nativeNavigation(handle, call, url, request.hasGesture());
                    return true;
                }

                @Override
                public void onPageStarted(WebView view, String url, Bitmap favicon) {
                    mainFrameUrl = url;
                    requested = false;
                    pageLoading = true;
                    staleFinishes = 0;
                    nativeLoadStarted(handle, url);
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    pageLoading = false;
                    if (staleFinishes > 0) {
                        staleFinishes--;
                    } else {
                        nativeLoadFinished(handle, url);
                    }
                    sendBackForward(State.this, view);
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (request.isForMainFrame()) {
                        requested = false;
                        pageLoading = false;
                        nativeLoadFailed(handle, false, request.getUrl().toString(), error.getDescription().toString(),
                                0, error.getErrorCode());
                    }
                }

                // Always canceled, since there is no way to proceed. The error has no isForMainFrame, so the origin has
                // to match the main frame
                @Override
                public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                    handler.cancel();
                    String url = error.getUrl();
                    if (url != null && isSameOrigin(url, mainFrameUrl)) {
                        requested = false;
                        pageLoading = false;
                        int primary = error.getPrimaryError();
                        nativeLoadFailed(handle, false, url, "certificate error " + getSslErrorName(primary), 1, primary);
                    }
                }

                @Override
                public void onReceivedHttpError(WebView view, WebResourceRequest request,
                        WebResourceResponse response) {
                    if (request.isForMainFrame() && response.getStatusCode() >= 400) {
                        nativeHttpError(handle, request.getUrl().toString(), response.getStatusCode());
                    }
                }

                @Override
                public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                    requested = false;
                    nativeLocation(handle, url);
                    sendBackForward(State.this, view);
                }

                @Override
                public void onReceivedHttpAuthRequest(WebView view, HttpAuthHandler handler, String host,
                        String realm) {
                    if (!httpAuthHandler) {
                        super.onReceivedHttpAuthRequest(view, handler, host, realm);
                        return;
                    }
                    long call = ++lastHttpAuth;
                    httpAuths.put(call, handler);
                    nativeHttpAuth(handle, call, host, realm);
                }

                // A reload of a posted page posts again, as on iOS
                @Override
                public void onFormResubmission(WebView view, Message dontResend, Message resend) {
                    resend.sendToTarget();
                }

                // On a thread of the WebView: serves the asset origin with files from the image if the view has assets
                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    Uri url = request.getUrl();
                    if (!assets || !"https".equals(url.getScheme()) || !ASSET_HOST.equals(url.getHost())) {
                        return null;
                    }
                    return loadAsset(State.this, url.getPath());
                }

                @Override
                public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    if (view == State.this.view) {
                        recreate(State.this);
                    }
                    return true;
                }

                @Override
                public void onScaleChanged(WebView view, float oldScale, float newScale) {
                    scale = newScale;
                    // the scale changes the offset in CSS pixels, even if the offset of the view stays the same
                    if (scrollHandler) {
                        nativeScroll(handle, view.getScrollX() / newScale, view.getScrollY() / newScale);
                    }
                }
            });
            view.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int newProgress) {
                    nativeProgress(handle, newProgress / 100.0);
                }

                @Override
                public void onReceivedTitle(WebView view, String title) {
                    nativeTitle(handle, title);
                }

                @Override
                public void onShowCustomView(View view, CustomViewCallback callback) {
                    showFullscreen(State.this, view, callback);
                }

                @Override
                public void onHideCustomView() {
                    hideFullscreen(State.this);
                }

                @Override
                public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                    return raiseDialog(ALERT, url, message, null, result);
                }

                @Override
                public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                    return raiseDialog(CONFIRM, url, message, null, result);
                }

                @Override
                public boolean onJsPrompt(WebView view, String url, String message, String defaultValue,
                        JsPromptResult result) {
                    return raiseDialog(PROMPT, url, message, defaultValue, result);
                }

                @Override
                public boolean onConsoleMessage(ConsoleMessage message) {
                    if (!consoleHandler) {
                        return false;
                    }
                    nativeConsole(handle, getConsoleLevel(message.messageLevel()), message.message());
                    return true;
                }

                @Override
                public void onPermissionRequest(PermissionRequest request) {
                    passPermissionRequest(request);
                }

                @Override
                public void onPermissionRequestCanceled(PermissionRequest request) {
                    for (Iterator<PendingPermission> it = permissions.values().iterator(); it.hasNext(); ) {
                        if (it.next().request == request) {
                            it.remove();
                        }
                    }
                }

                @Override
                public void onGeolocationPermissionsShowPrompt(String origin,
                        GeolocationPermissions.Callback callback) {
                    if (!permissionHandler) {
                        callback.invoke(origin, false, false);
                        return;
                    }
                    long call = ++lastPermission;
                    permissions.put(call, new PendingPermission(null, null, origin, callback));
                    nativePermission(handle, call, trimOrigin(origin), LOCATION);
                }

                @Override
                public void onGeolocationPermissionsHidePrompt() {
                    for (Iterator<PendingPermission> it = permissions.values().iterator(); it.hasNext(); ) {
                        if (it.next().callback != null) {
                            it.remove();
                        }
                    }
                }

                @Override
                public boolean onShowFileChooser(final WebView view, final ValueCallback<Uri[]> callback,
                        FileChooserParams params) {
                    Intent intent = params.createIntent();
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }
                    boolean started = MobileHost.startForResult(intent, new MobileHost.ActivityResultListener() {
                        @Override
                        public void onResult(int resultCode, Intent data) {
                            callback.onReceiveValue(view == State.this.view ? getPickedUris(resultCode, data) : null);
                        }
                    });
                    if (!started) {
                        callback.onReceiveValue(null);
                    }
                    return true;
                }
            });
            view.setDownloadListener(new DownloadListener() {
                @Override
                public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype,
                        long contentLength) {
                    requested = false;
                    nativeDownload(handle, url, mimetype, URLUtil.guessFileName(url, contentDisposition, mimetype),
                            contentLength <= 0 ? -1 : contentLength);
                }
            });
            if (functions != null) {
                applyFunctions(this, view);
            }
            scale = 0;
            if (scrollHandler) {
                addScrollListener(view);
            }
            if (stopped) {
                view.onPause();
            }
            return view;
        }

        // On the UI thread: passes the scrolls of the view to the image in CSS pixels. The offset is divided by the
        // page scale from onScaleChanged, which includes the density. Until the view reports a scale, it is divided by
        // the density
        void addScrollListener(WebView view) {
            view.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                @Override
                public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    float pixels = scale > 0 ? scale : v.getResources().getDisplayMetrics().density;
                    nativeScroll(handle, scrollX / pixels, scrollY / pixels);
                }
            });
        }

        // On the UI thread
        void removeScrollListener(WebView view) {
            view.setOnScrollChangeListener(null);
        }

        // On the UI thread: passes the dialog to the image if the image answers dialogs, otherwise shows an AlertDialog
        boolean raiseDialog(int kind, String url, String message, String defaultValue, JsResult result) {
            if (dialogOn == 0) {
                showDialog(kind, url, message, defaultValue, result);
                return true;
            }
            long call = ++lastDialog;
            dialogs.put(call, new PendingDialog(kind, result));
            nativeDialog(handle, call, kind, message, defaultValue);
            return true;
        }

        // On the UI thread: shows an AlertDialog in the light or dark mode of the page, with a title like in Chrome.
        // The built-in dialog of WebView uses the theme of the activity, and the field of a prompt is missing the
        // dialog padding
        void showDialog(int kind, String url, String message, String defaultValue, JsResult result) {
            Context activity = container.getContext();
            // a script can open a dialog after onDestroy of the activity and before the container is detached, when
            // there is no window to show it in
            if (activity instanceof Activity && (((Activity) activity).isFinishing() || ((Activity) activity).isDestroyed())) {
                result.cancel();
                return;
            }
            Context context = new ContextThemeWrapper(activity, getPageTheme(activity, appearance));
            Uri page = url == null ? Uri.EMPTY : Uri.parse(url);
            boolean web = "http".equals(page.getScheme()) || "https".equals(page.getScheme());
            AlertDialog.Builder builder = new AlertDialog.Builder(context)
                    .setTitle(web && page.getHost() != null ? page.getHost() + " says" : "This page says")
                    .setMessage(message);
            final EditText field = kind == PROMPT ? new EditText(context) : null;
            if (field != null) {
                field.setSingleLine(true);
                field.setText(defaultValue);
                field.setImeOptions(EditorInfo.IME_ACTION_DONE);
                TypedValue padding = new TypedValue();
                int inset = context.getTheme().resolveAttribute(android.R.attr.dialogPreferredPadding, padding, true)
                        ? TypedValue.complexToDimensionPixelSize(padding.data, context.getResources().getDisplayMetrics())
                        : Math.round(24 * context.getResources().getDisplayMetrics().density);
                FrameLayout frame = new FrameLayout(context);
                frame.setPadding(inset, 0, inset, 0);
                frame.addView(field);
                builder.setView(frame);
            }
            builder.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    answerDialog(true, field == null ? null : field.getText().toString());
                }
            });
            if (kind != ALERT) {
                builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        answerDialog(false, null);
                    }
                });
            }
            builder.setOnCancelListener(new DialogInterface.OnCancelListener() {
                @Override
                public void onCancel(DialogInterface dialog) {
                    answerDialog(false, null);
                }
            });
            pageDialog = builder.create();
            if (field != null) {
                // Chrome opens a prompt with its text selected and the keyboard up
                field.selectAll();
                field.requestFocus();
                pageDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            pageDialog.show();
            pageDialogResult = result;
            if (field != null) {
                field.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                    @Override
                    public boolean onEditorAction(TextView view, int action, KeyEvent event) {
                        if (action != EditorInfo.IME_ACTION_DONE) {
                            return false;
                        }
                        pageDialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
                        return true;
                    }
                });
            }
        }

        // On the UI thread: answers the shown dialog once. ok confirms with the text of a prompt, which is null for
        // others
        void answerDialog(boolean ok, String text) {
            JsResult result = pageDialogResult;
            pageDialog = null;
            pageDialogResult = null;
            if (result == null) {
                return;
            }
            if (!ok) {
                result.cancel();
            } else if (text != null) {
                ((JsPromptResult) result).confirm(text);
            } else {
                result.confirm();
            }
        }

        // On the UI thread: keeps a request for the camera or microphone and passes only these two kinds to the image.
        // Other requests are denied, and so are all requests without a handler
        void passPermissionRequest(PermissionRequest request) {
            List<String> resources = new ArrayList<>();
            int kinds = 0;
            for (String resource : request.getResources()) {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                    kinds |= CAMERA;
                    resources.add(resource);
                } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                    kinds |= MICROPHONE;
                    resources.add(resource);
                }
            }
            if (kinds == 0 || !permissionHandler) {
                request.deny();
                return;
            }
            long call = ++lastPermission;
            permissions.put(call, new PendingPermission(request, resources.toArray(new String[0]), null, null));
            nativePermission(handle, call, trimOrigin(request.getOrigin().toString()), kinds);
        }

        void setPending(String url, String content, String mimeType, String baseUrl) {
            this.url = url;
            this.content = content;
            this.mimeType = mimeType;
            this.baseUrl = baseUrl;
            this.body = null;
        }

        // On the UI thread, before the image starts a load on the view. If this replaces a running page load, or an
        // earlier load of the image that has not started yet, Chromium still reports a finish for the replaced load
        void beginOwnLoad() {
            staleFinishes = pageLoading || requested ? 1 : 0;
            requested = true;
        }

        int id;
        long handle; // the handle of the image, passed by every upcall
        boolean closed;
        FrameLayout container; // what the handle places, holding the view
        WebView view;
        boolean javaScript = true;
        boolean autoplay;
        volatile boolean assets; // read on the request threads of the WebView
        String userAgent;
        Integer background;
        double fontScale = 1;
        String url;
        String content;
        String mimeType;
        String baseUrl;
        byte[] body; // of a pending post
        String lastUrl; // of the last load, null after a loadContent or post
        Map<String, String> lastHeaders = Collections.emptyMap(); // of the last load
        boolean lost; // the view went with its activity and is not created again yet
        Bundle saved; // the history of the lost view, null when it had none
        final Set<Long> calls = new HashSet<>();
        String functions;
        ScriptHandler functionsHandler;
        boolean listening;
        long lastFunctionCall;
        final Map<Long, JavaScriptReplyProxy> functionCalls = new HashMap<>();
        int backForward; // the last flags sent, 1 back, 2 forward, -1 to send them again
        int dialogOn; // nonzero while the image answers all three
        long lastDialog;
        final Map<Long, PendingDialog> dialogs = new HashMap<>();
        AlertDialog pageDialog; // the dialog that is shown for the page without a handler
        JsResult pageDialogResult;
        boolean navigationHandler;
        long lastNavigation;
        final Map<Long, String> navigations = new HashMap<>(); // the blocked urls
        boolean permissionHandler;
        long lastPermission;
        final Map<Long, PendingPermission> permissions = new HashMap<>();
        boolean httpAuthHandler;
        long lastHttpAuth;
        final Map<Long, HttpAuthHandler> httpAuths = new HashMap<>();
        boolean consoleHandler;
        boolean scrollHandler;
        float scale; // the page scale with the density from onScaleChanged, 0 until the view reports one
        int appearance = -1; // the prefers-color-scheme of the page, with the values of setAppearance
        android.app.Dialog fullscreen; // the window of the fullscreen element of the page while it shows
        View fullscreenView;
        WebChromeClient.CustomViewCallback fullscreenCallback; // null once the view was told to leave fullscreen
        // True from the start of a load by the image until a page commits. Denying a redirect of such a load ends the
        // load
        boolean requested;
        // From the start of a page until its finish or main-frame error
        boolean pageLoading;
        // How many finishes are still to come for a page load that was replaced by a load of the image
        int staleFinishes;
        // The url that the main frame loaded last, by a load of the image, a main-frame navigation, or a page start
        String mainFrameUrl;

    }

    // On a thread of the WebView: the file at the path, which the image returns inside the call. A 404 if there is none
    private static WebResourceResponse loadAsset(State state, String path) {
        String[] mimeType = new String[1];
        byte[] body;
        synchronized (state) {
            body = state.closed ? null : nativeAsset(state.handle, path, mimeType);
        }
        Map<String, String> headers = Collections.emptyMap();
        if (body == null) {
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", headers,
                    new ByteArrayInputStream(new byte[0]));
        }
        return new WebResourceResponse(mimeType[0], "utf-8", 200, "OK", headers, new ByteArrayInputStream(body));
    }

    // Uses stopped instead of paused, because RequestActivity pauses the activity of the app while it shows a
    // permission question or a file chooser for the page
    private static final class LifecycleCallbacks implements Application.ActivityLifecycleCallbacks {

        @Override
        public void onActivityStarted(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            stopped = false;
            for (State state : states.values()) {
                if (state.view != null) {
                    state.view.onResume();
                }
            }
        }

        @Override
        public void onActivityStopped(Activity activity) {
            if (activity instanceof RequestActivity) {
                return;
            }
            stopped = true;
            for (State state : states.values()) {
                if (state.view != null) {
                    state.view.onPause();
                }
            }
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
        }

        @Override
        public void onActivityResumed(Activity activity) {
        }

        @Override
        public void onActivityPaused(Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
        }

    }

    // The result of an open dialog and its kind
    private static final class PendingDialog {

        PendingDialog(int kind, JsResult result) {
            this.kind = kind;
            this.result = result;
        }

        final int kind;
        final JsResult result;

    }

    // An open permission request, either the camera and microphone request of the page or the callback of a location
    // prompt
    private static final class PendingPermission {

        PendingPermission(PermissionRequest request, String[] resources, String origin,
                GeolocationPermissions.Callback callback) {
            this.request = request;
            this.resources = resources;
            this.origin = origin;
            this.callback = callback;
        }

        void answer(boolean granted) {
            if (callback != null) {
                callback.invoke(origin, granted, false);
            } else if (granted) {
                request.grant(resources);
            } else {
                request.deny();
            }
        }

        final PermissionRequest request;
        final String[] resources; // only the camera and microphone ones
        final String origin;
        final GeolocationPermissions.Callback callback;

    }

    // scheme://host[:port] from an origin of the WebView, which ends in a slash
    private static String trimOrigin(String origin) {
        return origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
    }

    // Compares scheme, host, and port, because the url of the error is normalized (https://host/) and the url of the
    // app is not
    private static boolean isSameOrigin(String url, String other) {
        if (other == null) {
            return false;
        }
        Uri a = Uri.parse(url);
        Uri b = Uri.parse(other);
        return a.getScheme() != null && a.getScheme().equalsIgnoreCase(b.getScheme())
                && a.getHost() != null && a.getHost().equalsIgnoreCase(b.getHost())
                && a.getPort() == b.getPort();
    }

    // The name of the primary error of an SslError
    private static String getSslErrorName(int error) {
        switch (error) {
            case SslError.SSL_NOTYETVALID:
                return "SSL_NOTYETVALID";
            case SslError.SSL_EXPIRED:
                return "SSL_EXPIRED";
            case SslError.SSL_IDMISMATCH:
                return "SSL_IDMISMATCH";
            case SslError.SSL_UNTRUSTED:
                return "SSL_UNTRUSTED";
            case SslError.SSL_DATE_INVALID:
                return "SSL_DATE_INVALID";
            default:
                return "SSL_INVALID";
        }
    }

    private static native void nativeLoadStarted(long handle, String url);

    private static native void nativeProgress(long handle, double progress);

    private static native void nativeLoadFinished(long handle, String url);

    // The code is a WebResourceError in domain 0 and an SslError in domain 1
    private static native void nativeLoadFailed(long handle, boolean cancelled, String url, String message, int domain,
            int code);

    private static native void nativeTitle(long handle, String title);

    private static native void nativeLocation(long handle, String url);

    private static native void nativeScriptResult(long handle, long call, String json, String error);

    private static native void nativeFunctionCall(long handle, long call, String message);

    private static native void nativeBackForward(long handle, boolean canGoBack, boolean canGoForward);

    private static native void nativeDialog(long handle, long call, int kind, String message, String defaultValue);

    private static native void nativeNavigation(long handle, long call, String url, boolean userGesture);

    private static native void nativePermission(long handle, long call, String origin, int kinds);

    private static native void nativeHttpAuth(long handle, long call, String host, String realm);

    private static native void nativeHttpError(long handle, String url, int status);

    private static native void nativeProcessGone(long handle);

    private static native void nativeDownload(long handle, String url, String mimeType, String suggestedName,
            long contentLength);

    private static native void nativeCookies(long call, String json);

    private static native void nativeDataDone(long call, boolean ok);

    private static native void nativeConsole(long handle, int level, String message);

    private static native void nativeScroll(long handle, double x, double y);

    private static native void nativeUnregister(long handle);

    // Returns the file at the path and puts the MIME type into mimeType[0], null if there is no file. Called on a
    // thread of the WebView
    private static native byte[] nativeAsset(long handle, String path, String[] mimeType);

    private DalvikWebView() {
    }

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String ASSET_HOST = "appassets.androidplatform.net"; // of WebView.getAssetOrigin()
    private static final String CHANNEL = "__mobilefx"; // window.__mobilefx, the end of the message channel in the page
    private static final Set<String> ALL_ORIGINS = Collections.singleton("*");
    private static boolean functionsWarned; // UI thread only
    private static final LifecycleCallbacks ACTIVITIES = new LifecycleCallbacks();
    private static Application watched; // UI thread only, from the first view on
    private static boolean stopped; // UI thread only, whether the activity of the app is stopped, once watched is set
    private static final int ALERT = 0, CONFIRM = 1, PROMPT = 2; // the dialog kinds of nativeDialog
    private static final int CAMERA = 1, MICROPHONE = 2, LOCATION = 4; // the kinds of nativePermission
    private static final int COOKIES = 1, CACHE = 2, STORAGE = 4; // the types of clearData

}
