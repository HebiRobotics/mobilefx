package us.hebi.mobilefx.web.android;

import android.app.Activity;
import android.app.Application;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebHistoryItem;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The WebViews of the image's web views, called by the image through JNI (mobilefx_web.c) on any thread and calling
 * back on the main thread. What arrives before the app has an activity is kept and applied when the view is created.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikWebView {

    // A new web view, the id of its NativeViewHandle in the image
    static int create() {
        final State state = new State();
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
        });
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                states.put(state.id, state);
            }
        });
        return state.id;
    }

    static void load(final int id, final String url) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.lastUrl = url;
                if (state.view != null) {
                    state.view.loadUrl(url);
                } else {
                    state.setPending(url, null, null, null);
                }
            }
        });
    }

    // The content as UTF-8, relative URLs against baseUri, which may be null
    static void loadContent(final int id, final String content, final String mimeType, final String baseUri) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.lastUrl = null;
                if (state.view != null) {
                    state.view.loadDataWithBaseURL(baseUri, content, mimeType, "UTF-8", null);
                } else {
                    state.setPending(null, content, mimeType, baseUri);
                }
            }
        });
    }

    // Before the view exists the pending load is the reload. A view with no history, as after its render process
    // died, loads the last url or a blank page
    static void reload(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null || state.view == null) {
                    return;
                }
                if (state.view.copyBackForwardList().getSize() == 0) {
                    state.view.loadUrl(state.lastUrl != null ? state.lastUrl : "about:blank");
                } else {
                    state.view.reload();
                }
            }
        });
    }

    // Before the view exists it drops the pending load
    static void stop(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                if (state.view != null) {
                    state.view.stopLoading();
                } else {
                    state.setPending(null, null, null, null);
                }
            }
        });
    }

    static void setJavaScriptEnabled(final int id, final boolean enabled) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.javaScript = enabled;
                if (state.view != null) {
                    state.view.getSettings().setJavaScriptEnabled(enabled);
                }
            }
        });
    }

    // Null for the WebView's own
    static void setUserAgent(final int id, final String userAgent) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.userAgent = userAgent;
                if (state.view != null) {
                    state.view.getSettings().setUserAgentString(userAgent);
                }
            }
        });
    }

    static void setBackground(final int id, final int argb) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.background = argb;
                if (state.view != null) {
                    state.view.setBackgroundColor(argb);
                }
            }
        });
    }

    static void setZoom(final int id, final double zoom) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.zoom = zoom;
                if (state.view != null) {
                    applyZoom(state, state.view);
                }
            }
        });
    }

    static void setFontScale(final int id, final double scale) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.fontScale = scale;
                if (state.view != null) {
                    state.view.getSettings().setTextZoom((int) Math.round(scale * 100));
                }
            }
        });
    }

    // Moves by offset in the history, nothing without a view or an entry there
    static void go(final int id, final int offset) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state != null && state.view != null && state.view.canGoBackOrForward(offset)) {
                    state.view.goBackOrForward(offset);
                }
            }
        });
    }

    // Answers with nativeScriptResult: the JSON text of the result, an error without a view or once closed
    static void executeScript(final int id, final long call, final String script) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                final State state = states.get(id);
                if (state == null || state.view == null) {
                    nativeScriptResult(id, call, null, "no web view");
                    return;
                }
                state.calls.add(call);
                state.view.evaluateJavascript(script, new ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String json) {
                        if (state.calls.remove(call)) {
                            nativeScriptResult(id, call, json, null);
                        }
                    }
                });
            }
        });
    }

    // The document-start script defining the page's functions for pages loaded afterwards, null to remove them
    static void setFunctions(final int id, final String script) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state == null) {
                    return;
                }
                state.functions = script;
                if (state.view != null) {
                    applyFunctions(state, state.view);
                }
            }
        });
    }

    // Hands the reply to the page's open call, nothing for an unknown or answered one
    static void functionResult(final int id, final long call, final String reply) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                JavaScriptReplyProxy replyProxy = state == null ? null : state.functionCalls.remove(call);
                if (replyProxy != null && reply != null) {
                    replyProxy.postMessage(reply);
                }
            }
        });
    }

    // Which dialogs the image answers, 1 alert, 2 confirm, 4 prompt; read when the page raises one
    static void setDialogHandlers(final int id, final int mask) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state != null) {
                    state.dialogMask = mask;
                }
            }
        });
    }

    // Answers the page's open dialog, text only for a prompt with ok; nothing for an unknown or answered one
    static void dialogResult(final int id, final long call, final boolean ok, final String text) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                Dialog dialog = state == null ? null : state.dialogs.remove(call);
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
            }
        });
    }

    // Whether the image decides the page's main-frame navigations; read when the page starts one
    static void setNavigationHandler(final int id, final boolean on) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state != null) {
                    state.navigationHandler = on;
                }
            }
        });
    }

    // Answers an open navigation, allow loads its url and a deny drops it; nothing for an unknown or answered one
    static void navigationResult(final int id, final long call, final boolean allow) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                String url = state == null ? null : state.navigations.remove(call);
                if (url != null && allow && state.view != null) {
                    state.view.loadUrl(url);
                }
            }
        });
    }

    // Whether the image answers the page's camera, microphone and location requests; read when the page asks
    static void setPermissionHandler(final int id, final boolean on) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state != null) {
                    state.permissionHandler = on;
                }
            }
        });
    }

    // Grants or denies an open permission request; nothing for an unknown or answered one
    static void permissionResult(final int id, final long call, final boolean granted) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                Permission permission = state == null ? null : state.permissions.remove(call);
                if (permission != null) {
                    permission.answer(granted);
                }
            }
        });
    }

    // Answers with nativeCookies: the url's cookies as JSON, name and value only since CookieManager hands out no more
    static void getCookies(final long call, final String url) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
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
            }
        });
    }

    // Answers with nativeDataDone once the store took the Set-Cookie line and wrote it to disk
    static void setCookie(final long call, final String url, final String line) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                final CookieManager cookies = CookieManager.getInstance();
                cookies.setCookie(url, line, new ValueCallback<Boolean>() {
                    @Override
                    public void onReceiveValue(Boolean ok) {
                        cookies.flush();
                        nativeDataDone(call, ok != null && ok);
                    }
                });
            }
        });
    }

    // Answers with nativeDataDone once every part of types finished, not ok when the cache had no WebView to clear it
    static void clearData(final long call, final int types) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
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
            }
        });
    }

    // On the UI thread: the cache is the app's, so any live view clears it, else a temporary one; false without activity
    private static boolean clearCache() {
        for (State state : states.values()) {
            if (state.view != null) {
                state.view.clearCache(true);
                return true;
            }
        }
        Activity activity = MobileHost.current();
        if (activity == null) {
            return false;
        }
        WebView view = new WebView(activity);
        view.clearCache(true);
        view.destroy();
        return true;
    }

    // On the UI thread: replaces the document-start script and listens for its calls, or stops both without one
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
                    nativeFunctionCall(state.id, call, message.getData());
                }
            });
            state.listening = true;
        }
    }

    // On the UI thread: CSS zoom on the root from a document-start script and on the page that shows now, none at 1
    private static void applyZoom(State state, WebView view) {
        if (state.zoomHandler != null) {
            state.zoomHandler.remove();
            state.zoomHandler = null;
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            if (!zoomWarned) {
                Log.w("mobilefx-web", "This WebView has no document-start script, so no zoom");
                zoomWarned = true;
            }
            return;
        }
        String script;
        if (state.zoom != 1) {
            script = "document.documentElement.style.setProperty('zoom', '" + Double.toString(state.zoom)
                    + "', 'important');";
            state.zoomHandler = WebViewCompat.addDocumentStartJavaScript(view, script, ALL_ORIGINS);
        } else {
            script = "document.documentElement.style.removeProperty('zoom');";
        }
        view.evaluateJavascript(script, null);
    }

    // On the UI thread: the back-forward list as JSON to the image, unless it equals the last one sent
    private static void sendHistory(State state, WebView view) {
        WebBackForwardList list = view.copyBackForwardList();
        String json;
        try {
            JSONArray entries = new JSONArray();
            for (int i = 0; i < list.getSize(); i++) {
                WebHistoryItem item = list.getItemAtIndex(i);
                String title = item.getTitle();
                entries.put(new JSONObject()
                        .put("url", item.getUrl())
                        .put("title", title == null || title.isEmpty() ? JSONObject.NULL : title));
            }
            json = new JSONObject().put("index", list.getCurrentIndex()).put("entries", entries).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        if (!json.equals(state.history)) {
            state.history = json;
            nativeHistory(state.id, json);
        }
    }

    // The close hook on the UI thread: answers the open calls, removes the view and destroys it
    private static void close(State state) {
        states.remove(state.id);
        cancelCalls(state);
        WebView view = state.view;
        if (view != null) {
            view.setWebViewClient(new WebViewClient());
            view.setWebChromeClient(null);
            if (view.getParent() != null) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            view.destroy();
            state.view = null;
            unwatchActivities();
        }
    }

    // On the UI thread after the render process died: answers the open calls and puts a new WebView with the same
    // settings in the dead one's place, whose history starts over
    private static void recreate(State state) {
        cancelCalls(state);
        WebView dead = state.view;
        dead.setWebViewClient(new WebViewClient());
        dead.setWebChromeClient(null);
        state.container.removeView(dead);
        dead.destroy();
        state.functionsHandler = null;
        state.zoomHandler = null;
        state.listening = false;
        state.history = null;
        state.view = state.newWebView(state.container.getContext());
        state.container.addView(state.view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        nativeProcessGone(state.id);
        sendHistory(state, state.view);
    }

    // The uris of a file chooser's result, null when canceled
    private static Uri[] pickedUris(int resultCode, Intent data) {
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

    // On the UI thread: the views pause while the app's activity is stopped, watched while one exists
    private static void watchActivities(Application app) {
        if (watched == null) {
            watched = app;
            app.registerActivityLifecycleCallbacks(ACTIVITIES);
        }
    }

    private static void unwatchActivities() {
        for (State state : states.values()) {
            if (state.view != null) {
                return;
            }
        }
        if (watched != null) {
            watched.unregisterActivityLifecycleCallbacks(ACTIVITIES);
            watched = null;
            stopped = false;
        }
    }

    // On the UI thread: answers the open scripts, cancels the open dialogs, denies the open permission requests, drops
    // the open calls and navigations
    private static void cancelCalls(State state) {
        for (long call : state.calls) {
            nativeScriptResult(state.id, call, null, "closed");
        }
        state.calls.clear();
        for (Dialog dialog : state.dialogs.values()) {
            dialog.result.cancel();
        }
        state.dialogs.clear();
        for (Permission permission : state.permissions.values()) {
            permission.answer(false);
        }
        state.permissions.clear();
        state.functionCalls.clear();
        state.navigations.clear();
    }

    // One web view's settings and its latest load until the view exists, then the view and its open scripts and calls
    private static final class State {

        // On the UI thread, once: the container that holds the WebView
        View create(Activity activity) {
            FrameLayout container = new FrameLayout(activity);
            WebView view = newWebView(activity);
            container.addView(view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (url != null) {
                view.loadUrl(url);
            } else if (content != null) {
                view.loadDataWithBaseURL(baseUri, content, mimeType, "UTF-8", null);
            }
            setPending(null, null, null, null);
            this.container = container;
            this.view = view;
            watchActivities(activity.getApplication());
            return container;
        }

        // On the UI thread: a WebView with this state's settings, clients and functions
        WebView newWebView(Context context) {
            final WebView view = new WebView(context);
            WebSettings settings = view.getSettings();
            settings.setJavaScriptEnabled(javaScript);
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
                    if (!navigationHandler || !request.isForMainFrame()) {
                        return false;
                    }
                    long call = ++lastNavigation;
                    String url = request.getUrl().toString();
                    navigations.put(call, url);
                    nativeNavigation(id, call, url, request.hasGesture());
                    return true;
                }

                @Override
                public void onPageStarted(WebView view, String url, Bitmap favicon) {
                    nativeLoadStarted(id, url);
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    nativeLoadFinished(id, url);
                    sendHistory(State.this, view);
                }

                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (request.isForMainFrame()) {
                        nativeLoadFailed(id, false, request.getUrl().toString(), error.getDescription().toString());
                    }
                }

                @Override
                public void onReceivedHttpError(WebView view, WebResourceRequest request,
                        WebResourceResponse response) {
                    if (request.isForMainFrame() && response.getStatusCode() >= 400) {
                        nativeHttpError(id, request.getUrl().toString(), response.getStatusCode());
                    }
                }

                @Override
                public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                    nativeLocation(id, url);
                    sendHistory(State.this, view);
                }

                @Override
                public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                    if (view == State.this.view) {
                        recreate(State.this);
                    }
                    return true;
                }
            });
            view.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int newProgress) {
                    nativeProgress(id, newProgress / 100.0);
                }

                @Override
                public void onReceivedTitle(WebView view, String title) {
                    nativeTitle(id, title);
                    sendHistory(State.this, view);
                }

                @Override
                public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                    return dialog(ALERT, message, null, result);
                }

                @Override
                public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                    return dialog(CONFIRM, message, null, result);
                }

                @Override
                public boolean onJsPrompt(WebView view, String url, String message, String defaultValue,
                        JsPromptResult result) {
                    return dialog(PROMPT, message, defaultValue, result);
                }

                @Override
                public void onPermissionRequest(PermissionRequest request) {
                    permission(request);
                }

                @Override
                public void onPermissionRequestCanceled(PermissionRequest request) {
                    for (Iterator<Permission> it = permissions.values().iterator(); it.hasNext(); ) {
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
                    permissions.put(call, new Permission(null, null, origin, callback));
                    nativePermission(id, call, trimOrigin(origin), LOCATION);
                }

                @Override
                public void onGeolocationPermissionsHidePrompt() {
                    for (Iterator<Permission> it = permissions.values().iterator(); it.hasNext(); ) {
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
                    boolean started = MobileHost.startForResult(intent, new MobileHost.ActivityResult() {
                        @Override
                        public void onResult(int resultCode, Intent data) {
                            callback.onReceiveValue(view == State.this.view ? pickedUris(resultCode, data) : null);
                        }
                    });
                    if (!started) {
                        callback.onReceiveValue(null);
                    }
                    return true;
                }
            });
            if (functions != null) {
                applyFunctions(this, view);
            }
            if (zoom != 1) {
                applyZoom(this, view);
            }
            if (stopped) {
                view.onPause();
            }
            return view;
        }

        // On the UI thread: false for the WebView's own dialog, else keeps the result and hands the dialog to the image
        boolean dialog(int kind, String message, String defaultValue, JsResult result) {
            if ((dialogMask & (1 << kind)) == 0) {
                return false;
            }
            long call = ++lastDialog;
            dialogs.put(call, new Dialog(kind, result));
            nativeDialog(id, call, kind, message, defaultValue);
            return true;
        }

        // On the UI thread: denies a request without camera or microphone or without a handler, else keeps it and
        // hands its camera and microphone part to the image
        void permission(PermissionRequest request) {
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
            permissions.put(call, new Permission(request, resources.toArray(new String[0]), null, null));
            nativePermission(id, call, trimOrigin(request.getOrigin().toString()), kinds);
        }

        void setPending(String url, String content, String mimeType, String baseUri) {
            this.url = url;
            this.content = content;
            this.mimeType = mimeType;
            this.baseUri = baseUri;
        }

        int id;
        FrameLayout container; // what the handle places, holding the view
        WebView view;
        boolean javaScript = true;
        String userAgent;
        Integer background;
        double zoom = 1;
        double fontScale = 1;
        String url;
        String content;
        String mimeType;
        String baseUri;
        String lastUrl; // of the last load, null after a loadContent
        final Set<Long> calls = new HashSet<>();
        String functions;
        ScriptHandler functionsHandler;
        ScriptHandler zoomHandler;
        boolean listening;
        long lastFunctionCall;
        final Map<Long, JavaScriptReplyProxy> functionCalls = new HashMap<>();
        String history; // the last JSON sent
        int dialogMask; // 1 alert, 2 confirm, 4 prompt
        long lastDialog;
        final Map<Long, Dialog> dialogs = new HashMap<>();
        boolean navigationHandler;
        long lastNavigation;
        final Map<Long, String> navigations = new HashMap<>(); // the blocked urls
        boolean permissionHandler;
        long lastPermission;
        final Map<Long, Permission> permissions = new HashMap<>();

    }

    // Stopped, not paused: RequestActivity pauses the app's activity while a page's own question or chooser shows
    private static final class Activities implements Application.ActivityLifecycleCallbacks {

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

    // An open dialog's result and its kind
    private static final class Dialog {

        Dialog(int kind, JsResult result) {
            this.kind = kind;
            this.result = result;
        }

        final int kind;
        final JsResult result;

    }

    // An open permission request: the page's camera and microphone request, or a location prompt's callback
    private static final class Permission {

        Permission(PermissionRequest request, String[] resources, String origin,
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

    // scheme://host[:port] from the WebView's origin, which ends in a slash
    private static String trimOrigin(String origin) {
        return origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
    }

    private static native void nativeLoadStarted(int id, String url);

    private static native void nativeProgress(int id, double progress);

    private static native void nativeLoadFinished(int id, String url);

    private static native void nativeLoadFailed(int id, boolean cancelled, String url, String message);

    private static native void nativeTitle(int id, String title);

    private static native void nativeLocation(int id, String url);

    private static native void nativeScriptResult(int id, long call, String json, String error);

    private static native void nativeFunctionCall(int id, long call, String message);

    private static native void nativeHistory(int id, String json);

    private static native void nativeDialog(int id, long call, int kind, String message, String defaultValue);

    private static native void nativeNavigation(int id, long call, String url, boolean userGesture);

    private static native void nativePermission(int id, long call, String origin, int kinds);

    private static native void nativeHttpError(int id, String url, int status);

    private static native void nativeProcessGone(int id);

    private static native void nativeCookies(long call, String json);

    private static native void nativeDataDone(long call, boolean ok);

    private DalvikWebView() {
    }

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String CHANNEL = "__mobilefx"; // window.__mobilefx, the page's end of the message channel
    private static final Set<String> ALL_ORIGINS = Collections.singleton("*");
    private static boolean functionsWarned; // UI thread only
    private static boolean zoomWarned; // UI thread only
    private static final Activities ACTIVITIES = new Activities();
    private static Application watched; // UI thread only, while a view exists
    private static boolean stopped; // UI thread only, the app's activity while watched
    private static final int ALERT = 0, CONFIRM = 1, PROMPT = 2; // the dialog kinds of nativeDialog
    private static final int CAMERA = 1, MICROPHONE = 2, LOCATION = 4; // the kinds of nativePermission
    private static final int COOKIES = 1, CACHE = 2, STORAGE = 4; // the types of clearData

}
