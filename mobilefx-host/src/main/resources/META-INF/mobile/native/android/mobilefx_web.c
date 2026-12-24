// Android natives of the web view, linked into the image. The WebView is handled in Dalvik (DalvikWebView.java),
// which calls back into the image with the events of the page.

#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobilefx_web_create
typedef void (*OnLoadStarted)(void *thread, void *handle, const char *url);
typedef void (*OnProgress)(void *thread, void *handle, double progress);
typedef void (*OnLoadFinished)(void *thread, void *handle, const char *url);
typedef void (*OnLoadFailed)(void *thread, void *handle, int cancelled, const char *url, const char *message,
        int domain, int code);
typedef void (*OnTitle)(void *thread, void *handle, const char *title);
typedef void (*OnLocation)(void *thread, void *handle, const char *url);
typedef void (*OnScriptResult)(void *thread, void *handle, long long call, const char *json, const char *error);
typedef void (*OnFunctionCall)(void *thread, void *handle, long long call, const char *message);
typedef void (*OnBackForward)(void *thread, void *handle, int canGoBack, int canGoForward);
typedef void (*OnDialog)(void *thread, void *handle, long long call, int kind, const char *message,
        const char *defaultValue);
typedef void (*OnNavigation)(void *thread, void *handle, long long call, const char *url, int userGesture);
typedef void (*OnPermission)(void *thread, void *handle, long long call, const char *origin, int kinds);
typedef void (*OnHttpAuth)(void *thread, void *handle, long long call, const char *host, const char *realm);
typedef void (*OnHttpError)(void *thread, void *handle, const char *url, int status);
typedef void (*OnProcessGone)(void *thread, void *handle);
typedef void (*OnDownload)(void *thread, void *handle, const char *url, const char *mimeType,
        const char *suggestedName, long long contentLength);
typedef void (*OnConsole)(void *thread, void *handle, int level, const char *message);
typedef void (*OnScroll)(void *thread, void *handle, double x, double y);
typedef void (*OnAsset)(void *thread, void *handle, const char *path, void *request);
typedef void (*OnUnregister)(void *thread, void *handle);

// The table of mobilefx_web_create, in the order of the upcalls in WebEngine.java and of WebEngineUpcalls.create
typedef struct {
    OnLoadStarted loadStarted;
    OnProgress progress;
    OnLoadFinished loadFinished;
    OnLoadFailed loadFailed;
    OnTitle title;
    OnLocation location;
    OnScriptResult scriptResult;
    OnFunctionCall functionCall;
    OnBackForward backForward;
    OnDialog dialog;
    OnNavigation navigation;
    OnPermission permission;
    OnHttpAuth httpAuth;
    OnHttpError httpError;
    OnProcessGone processGone;
    OnDownload download;
    OnConsole console;
    OnScroll scroll;
    OnAsset asset;
    OnUnregister unregister;
} EngineUpcalls;

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them.
// Every upcall comes from a view that a create made, so none runs before the first create sets them
static EngineUpcalls engine;

// Entry points of the image, passed by the WebData natives. They are separate from the upcalls of the engine, since
// WebData needs no web view
typedef void (*OnCookies)(void *thread, long long call, const char *json);
typedef void (*OnDataDone)(void *thread, long long call, int ok);

// Function pointers into the image, the same as for the engine. They are set before each WebData native starts its work
static OnCookies onCookies;
static OnDataDone onDataDone;

#define WEB_CLASS "us.hebi.mobilefx.web.android.DalvikWebView"

static jclass webViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik(WEB_CLASS, &webViewClass, method, signature, id, attached);
}

// Called when WebEngine creates its web view. Returns the id of the new web view, or 0 without Dalvik. The upcalls of
// the web view pass the handle
int mobilefx_web_create(void *handle, const EngineUpcalls *upcalls) {
    engine = *upcalls;
    return mobile_platform_call_dalvik_int(WEB_CLASS, &webViewClass, "create", "(J)I", (jlong) (intptr_t) handle);
}

// Loads a URL with its headers as a JSON object, which may be NULL. Called directly by the image
void mobilefx_web_load(int id, const char *url, const char *headers) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "load", "(ILjava/lang/String;Ljava/lang/String;)V", (jint) id,
            url, headers);
}

// Posts the length bytes of the body to a URL as a form, called directly by the image
void mobilefx_web_post(int id, const char *url, const char *body, int length) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("post", "(ILjava/lang/String;[B)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    jbyteArray dalvikBody = (*dalvikEnv)->NewByteArray(dalvikEnv, length);
    (*dalvikEnv)->SetByteArrayRegion(dalvikEnv, dalvikBody, 0, length, (const jbyte *) body);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, dalvikUrl, dalvikBody);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikBody);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Loads content of a MIME type as UTF-8, relative URLs against baseUrl, which may be NULL. Called directly by the image
void mobilefx_web_load_content(int id, const char *content, const char *mimeType, const char *baseUrl) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "loadContent",
            "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V", (jint) id, content, mimeType, baseUrl);
}

// Reloads the page, called directly by the image
void mobilefx_web_reload(int id) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "reload", "(I)V", (jint) id);
}

// Stops loading, called directly by the image
void mobilefx_web_stop(int id) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "stop", "(I)V", (jint) id);
}

// Turns JavaScript on or off, called directly by the image
void mobilefx_web_set_javascript_enabled(int id, int enabled) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setJavaScriptEnabled", "(IZ)V", (jint) id,
            (jboolean) (enabled != 0));
}

// Lets media play without a tap or not, called directly by the image
void mobilefx_web_set_autoplay(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setAutoplay", "(IZ)V", (jint) id, (jboolean) (on != 0));
}

// Sets whether the requests to the asset origin go to the image, called directly by the image
void mobilefx_web_set_assets(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setAssetsEnabled", "(IZ)V", (jint) id, (jboolean) (on != 0));
}

// Sets the user agent, NULL for the default of the WebView. Called directly by the image
void mobilefx_web_set_user_agent(int id, const char *ua) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setUserAgent", "(ILjava/lang/String;)V", (jint) id, ua);
}

// Sets the color behind the page as ARGB, called directly by the image
void mobilefx_web_set_background(int id, int argb) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setBackground", "(II)V", (jint) id, (jint) argb);
}

// Sets the text scale, called directly by the image
void mobilefx_web_set_font_scale(int id, double scale) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setFontScale", "(ID)V", (jint) id, (jdouble) scale);
}

// Goes back for -1 and forward for 1 if there is a page in that direction, called directly by the image
void mobilefx_web_go(int id, int direction) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "goInHistory", "(II)V", (jint) id, (jint) direction);
}

// Runs a script, called directly by the image. nativeScriptResult answers with the call
void mobilefx_web_execute_script(int id, long long call, const char *script) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "executeScript", "(IJLjava/lang/String;)V", (jint) id,
            (jlong) call, script);
}

// Sets the document-start script for the functions of the page, NULL to remove them. Called directly by the image
void mobilefx_web_set_functions(int id, const char *script) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setFunctions", "(ILjava/lang/String;)V", (jint) id, script);
}

// Passes the reply of a function call to the page, called directly by the image
void mobilefx_web_function_result(int id, long long call, const char *reply) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "replyToFunctionCall", "(IJLjava/lang/String;)V", (jint) id,
            (jlong) call, reply);
}

// Sets whether the image answers the dialogs of the page, nonzero for all three. Called directly by the image
void mobilefx_web_set_dialog_handler(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setDialogHandlers", "(II)V", (jint) id, (jint) on);
}

// Answers a dialog, text only for a prompt with ok. Called directly by the image
void mobilefx_web_dialog_result(int id, long long call, int ok, const char *text) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "answerDialog", "(IJZLjava/lang/String;)V", (jint) id,
            (jlong) call, (jboolean) (ok != 0), text);
}

// Sets whether the image decides the main-frame navigations of the page, called directly by the image
void mobilefx_web_set_navigation_handler(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setNavigationHandler", "(IZ)V", (jint) id,
            (jboolean) (on != 0));
}

// Allows or denies a navigation, called directly by the image
void mobilefx_web_navigation_result(int id, long long call, int allow) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "answerNavigation", "(IJZ)V", (jint) id, (jlong) call,
            (jboolean) (allow != 0));
}

// Sets whether the image answers the camera, microphone, and location requests of the page. Called directly by the
// image
void mobilefx_web_set_permission_handler(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setPermissionHandler", "(IZ)V", (jint) id,
            (jboolean) (on != 0));
}

// Grants or denies a permission request, called directly by the image
void mobilefx_web_permission_result(int id, long long call, int granted) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "answerPermissionRequest", "(IJZ)V", (jint) id, (jlong) call,
            (jboolean) (granted != 0));
}

// Sets whether the image answers the servers' logins, called directly by the image
void mobilefx_web_set_http_auth_handler(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setHttpAuthHandler", "(IZ)V", (jint) id,
            (jboolean) (on != 0));
}

// Logs in or cancels a login, user and password only with ok. Called directly by the image
void mobilefx_web_http_auth_result(int id, long long call, int ok, const char *user, const char *password) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "answerHttpAuth",
            "(IJZLjava/lang/String;Ljava/lang/String;)V", (jint) id, (jlong) call, (jboolean) (ok != 0), user, password);
}

// Reads the cookies of a URL from the cookie store of the app, called directly by the image. nativeCookies answers with
// the call
void mobilefx_web_get_cookies(long long call, const char *url, OnCookies cookiesUpcall) {
    onCookies = cookiesUpcall;
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "getCookies", "(JLjava/lang/String;)V", (jlong) call, url);
}

// Sets a cookie from a Set-Cookie line, called directly by the image. nativeDataDone answers with the call
void mobilefx_web_set_cookie(long long call, const char *url, const char *setCookie, OnDataDone dataDoneUpcall) {
    onDataDone = dataDoneUpcall;
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setCookie", "(JLjava/lang/String;Ljava/lang/String;)V",
            (jlong) call, url, setCookie);
}

// Clears the web data of the app. The types are 1 cookies, 2 cache, and 4 storage. Called directly by the image, and
// nativeDataDone answers with the call
void mobilefx_web_clear_data(long long call, int types, OnDataDone dataDoneUpcall) {
    onDataDone = dataDoneUpcall;
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "clearData", "(JI)V", (jlong) call, (jint) types);
}

// Sets whether chrome://inspect may attach to every WebView of the process, called directly by the image
void mobilefx_web_set_inspectable(int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setInspectable", "(Z)V", (jboolean) (on != 0));
}

// Sets whether the image receives the console messages of the page, called directly by the image
void mobilefx_web_set_console_handler(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setConsoleHandler", "(IZ)V", (jint) id,
            (jboolean) (on != 0));
}

// Sets whether the image receives the scrolls of the page, called directly by the image
void mobilefx_web_set_scroll_handler(int id, int on) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setScrollHandler", "(IZ)V", (jint) id, (jboolean) (on != 0));
}

// Sets the prefers-color-scheme of the page, 1 dark, 0 light, -1 same as the system. Called directly by the image
void mobilefx_web_set_appearance(int id, int appearance) {
    mobile_platform_call_dalvik(WEB_CLASS, &webViewClass, "setAppearance", "(II)V", (jint) id, (jint) appearance);
}

// Called on Dalvik's main thread, the same as the calls below except for nativeAsset
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadStarted(
        JNIEnv *env, jclass type, jlong handle, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    engine.loadStarted(thread, (void *) (intptr_t) handle, urlChars);
    free(urlChars);
}

// The progress from 0 to 1
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeProgress(
        JNIEnv *env, jclass type, jlong handle, jdouble progress) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    engine.progress(thread, (void *) (intptr_t) handle, progress);
}

// A page finished loading
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadFinished(
        JNIEnv *env, jclass type, jlong handle, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    engine.loadFinished(thread, (void *) (intptr_t) handle, urlChars);
    free(urlChars);
}

// The main frame failed to load. The code is a WebResourceError in domain 0 and an SslError in domain 1
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadFailed(
        JNIEnv *env, jclass type, jlong handle, jboolean cancelled, jstring url, jstring message, jint domain,
        jint code) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    char *messageChars = mobile_platform_utf8_chars(env, message);
    engine.loadFailed(thread, (void *) (intptr_t) handle, cancelled, urlChars, messageChars, domain, code);
    free(urlChars);
    free(messageChars);
}

// The title of the page changed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeTitle(
        JNIEnv *env, jclass type, jlong handle, jstring title) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *titleChars = mobile_platform_utf8_chars(env, title);
    engine.title(thread, (void *) (intptr_t) handle, titleChars);
    free(titleChars);
}

// The URL in the history changed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLocation(
        JNIEnv *env, jclass type, jlong handle, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    engine.location(thread, (void *) (intptr_t) handle, urlChars);
    free(urlChars);
}

// The result of a script as JSON text, or an error. The other argument is NULL
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeScriptResult(
        JNIEnv *env, jclass type, jlong handle, jlong call, jstring json, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *jsonChars = mobile_platform_utf8_chars(env, json);
    char *errorChars = mobile_platform_utf8_chars(env, error);
    engine.scriptResult(thread, (void *) (intptr_t) handle, call, jsonChars, errorChars);
    free(jsonChars);
    free(errorChars);
}

// The page called a function, mobilefx_web_function_result answers with the call
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeFunctionCall(
        JNIEnv *env, jclass type, jlong handle, jlong call, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    engine.functionCall(thread, (void *) (intptr_t) handle, call, messageChars);
    free(messageChars);
}

// Whether the view can go back and forward
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeBackForward(
        JNIEnv *env, jclass type, jlong handle, jboolean canGoBack, jboolean canGoForward) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    engine.backForward(thread, (void *) (intptr_t) handle, canGoBack, canGoForward);
}

// The page raised a dialog, kind 0 alert, 1 confirm, 2 prompt. mobilefx_web_dialog_result answers with the call
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeDialog(
        JNIEnv *env, jclass type, jlong handle, jlong call, jint kind, jstring message, jstring defaultValue) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    char *defaultValueChars = mobile_platform_utf8_chars(env, defaultValue);
    engine.dialog(thread, (void *) (intptr_t) handle, call, kind, messageChars, defaultValueChars);
    free(messageChars);
    free(defaultValueChars);
}

// The page starts a main-frame navigation, mobilefx_web_navigation_result answers with the call
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeNavigation(
        JNIEnv *env, jclass type, jlong handle, jlong call, jstring url, jboolean userGesture) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    engine.navigation(thread, (void *) (intptr_t) handle, call, urlChars, userGesture);
    free(urlChars);
}

// The page asks for kinds 1 camera, 2 microphone, 4 location. mobilefx_web_permission_result answers with the call
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativePermission(
        JNIEnv *env, jclass type, jlong handle, jlong call, jstring origin, jint kinds) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *originChars = mobile_platform_utf8_chars(env, origin);
    engine.permission(thread, (void *) (intptr_t) handle, call, originChars, kinds);
    free(originChars);
}

// A server asks for a login, mobilefx_web_http_auth_result answers with the call
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeHttpAuth(
        JNIEnv *env, jclass type, jlong handle, jlong call, jstring host, jstring realm) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *hostChars = mobile_platform_utf8_chars(env, host);
    char *realmChars = mobile_platform_utf8_chars(env, realm);
    engine.httpAuth(thread, (void *) (intptr_t) handle, call, hostChars, realmChars);
    free(hostChars);
    free(realmChars);
}

// The document of the main frame came with an HTTP error status
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeHttpError(
        JNIEnv *env, jclass type, jlong handle, jstring url, jint status) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    engine.httpError(thread, (void *) (intptr_t) handle, urlChars, status);
    free(urlChars);
}

// The render process died, and a new WebView replaced the old one
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeProcessGone(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    engine.processGone(thread, (void *) (intptr_t) handle);
}

// A navigation turned out to be a file, contentLength -1 when unknown
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeDownload(
        JNIEnv *env, jclass type, jlong handle, jstring url, jstring mimeType, jstring suggestedName,
        jlong contentLength) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    char *mimeTypeChars = mobile_platform_utf8_chars(env, mimeType);
    char *suggestedNameChars = mobile_platform_utf8_chars(env, suggestedName);
    engine.download(thread, (void *) (intptr_t) handle, urlChars, mimeTypeChars, suggestedNameChars,
            contentLength);
    free(urlChars);
    free(mimeTypeChars);
    free(suggestedNameChars);
}

// The cookies of a URL as JSON text, NULL if they could not be read
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeCookies(
        JNIEnv *env, jclass type, jlong call, jstring json) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *jsonChars = mobile_platform_utf8_chars(env, json);
    onCookies(thread, call, jsonChars);
    free(jsonChars);
}

// A cookie set or the web data cleared
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeDataDone(
        JNIEnv *env, jclass type, jlong call, jboolean ok) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onDataDone(thread, call, ok);
}

// The page wrote to its console, level 0 log, 1 debug, 2 info, 3 warning, 4 error
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeConsole(
        JNIEnv *env, jclass type, jlong handle, jint level, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    engine.console(thread, (void *) (intptr_t) handle, level, messageChars);
    free(messageChars);
}

// The page scrolled, the offset in CSS pixels
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeScroll(
        JNIEnv *env, jclass type, jlong handle, jdouble x, jdouble y) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    engine.scroll(thread, (void *) (intptr_t) handle, x, y);
}

// The last step of a close, where the image releases the handle. No upcall passes the handle after this
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeUnregister(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    engine.unregister(thread, (void *) (intptr_t) handle);
}

// The state of one nativeAsset call, which is on the stack during the call. env is the one of the requesting thread.
// The body and the MIME type of the file are NULL until the image replies
struct asset_request {
    JNIEnv *env;
    jbyteArray body;
    jstring mimeType;
};

// Called on a thread of the WebView for a file in the assets folder. Returns the bytes and puts the MIME type into
// mimeType[0], NULL if there is no file
JNIEXPORT jbyteArray JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeAsset(
        JNIEnv *env, jclass type, jlong handle, jstring path, jobjectArray mimeType) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return NULL;
    }
    struct asset_request request = {env, NULL, NULL};
    char *pathChars = mobile_platform_utf8_chars(env, path);
    engine.asset(thread, (void *) (intptr_t) handle, pathChars, &request);
    free(pathChars);
    if (request.mimeType != NULL) {
        (*env)->SetObjectArrayElement(env, mimeType, 0, request.mimeType);
        (*env)->DeleteLocalRef(env, request.mimeType);
    }
    return request.body;
}

// The reply of the image, called inside the asset upcall. The content is copied into Dalvik before this returns
void mobilefx_web_asset_reply(void *request, const char *mimeType, const char *bytes, int length) {
    struct asset_request *asset = request;
    JNIEnv *env = asset->env;
    asset->body = (*env)->NewByteArray(env, length);
    if (asset->body == NULL) {
        return;
    }
    (*env)->SetByteArrayRegion(env, asset->body, 0, length, (const jbyte *) bytes);
    asset->mimeType = mobile_platform_new_string(env, mimeType);
}
