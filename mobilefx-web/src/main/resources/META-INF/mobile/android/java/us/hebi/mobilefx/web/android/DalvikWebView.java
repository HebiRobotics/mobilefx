package us.hebi.mobilefx.web.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebHistoryItem;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.ScriptHandler;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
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
                if (state.view != null) {
                    state.view.loadDataWithBaseURL(baseUri, content, mimeType, "UTF-8", null);
                } else {
                    state.setPending(null, content, mimeType, baseUri);
                }
            }
        });
    }

    // Before the view exists the pending load is the reload
    static void reload(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(id);
                if (state != null && state.view != null) {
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

    // The close hook on the UI thread: answers the open scripts, drops the open calls, removes the view and destroys it
    private static void close(State state) {
        states.remove(state.id);
        for (long call : state.calls) {
            nativeScriptResult(state.id, call, null, "closed");
        }
        state.calls.clear();
        state.functionCalls.clear();
        WebView view = state.view;
        if (view != null) {
            view.setWebViewClient(new WebViewClient());
            view.setWebChromeClient(null);
            if (view.getParent() != null) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            view.destroy();
            state.view = null;
        }
    }

    // One web view's settings and its latest load until the view exists, then the view and its open scripts and calls
    private static final class State {

        // On the UI thread, once
        WebView create(Activity activity) {
            final WebView view = new WebView(activity);
            WebSettings settings = view.getSettings();
            settings.setJavaScriptEnabled(javaScript);
            settings.setDomStorageEnabled(true);
            settings.setUserAgentString(userAgent);
            if (background != null) {
                view.setBackgroundColor(background);
            }
            view.setWebViewClient(new WebViewClient() {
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
                public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                    nativeLocation(id, url);
                    sendHistory(State.this, view);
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
            });
            if (functions != null) {
                applyFunctions(this, view);
            }
            if (url != null) {
                view.loadUrl(url);
            } else if (content != null) {
                view.loadDataWithBaseURL(baseUri, content, mimeType, "UTF-8", null);
            }
            setPending(null, null, null, null);
            this.view = view;
            return view;
        }

        void setPending(String url, String content, String mimeType, String baseUri) {
            this.url = url;
            this.content = content;
            this.mimeType = mimeType;
            this.baseUri = baseUri;
        }

        int id;
        WebView view;
        boolean javaScript = true;
        String userAgent;
        Integer background;
        String url;
        String content;
        String mimeType;
        String baseUri;
        final Set<Long> calls = new HashSet<>();
        String functions;
        ScriptHandler functionsHandler;
        boolean listening;
        long lastFunctionCall;
        final Map<Long, JavaScriptReplyProxy> functionCalls = new HashMap<>();
        String history; // the last JSON sent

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

    private DalvikWebView() {
    }

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String CHANNEL = "__mobilefx"; // window.__mobilefx, the page's end of the message channel
    private static final Set<String> ALL_ORIGINS = Collections.singleton("*");
    private static boolean functionsWarned; // UI thread only

}
