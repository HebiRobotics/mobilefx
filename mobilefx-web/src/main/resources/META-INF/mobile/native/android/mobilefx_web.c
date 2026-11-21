// Android natives of the web view, linked into the image. The WebView is Dalvik's (DalvikWebView in the dalvik
// directory), whose main thread calls back into the image with the page's events.

#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_web_on_load_started(void *thread, void *handle, const char *url);
void mobilefx_web_on_progress(void *thread, void *handle, double progress);
void mobilefx_web_on_load_finished(void *thread, void *handle, const char *url);
void mobilefx_web_on_load_failed(void *thread, void *handle, int cancelled, const char *url, const char *message,
        int domain, int code);
void mobilefx_web_on_title(void *thread, void *handle, const char *title);
void mobilefx_web_on_location(void *thread, void *handle, const char *url);
void mobilefx_web_on_script_result(void *thread, void *handle, long long call, const char *json, const char *error);
void mobilefx_web_on_function_call(void *thread, void *handle, long long call, const char *message);
void mobilefx_web_on_back_forward(void *thread, void *handle, int canGoBack, int canGoForward);
void mobilefx_web_on_dialog(void *thread, void *handle, long long call, int kind, const char *message,
        const char *defaultValue);
void mobilefx_web_on_navigation(void *thread, void *handle, long long call, const char *url, int userGesture);
void mobilefx_web_on_permission(void *thread, void *handle, long long call, const char *origin, int kinds);
void mobilefx_web_on_http_auth(void *thread, void *handle, long long call, const char *host, const char *realm);
void mobilefx_web_on_http_error(void *thread, void *handle, const char *url, int status);
void mobilefx_web_on_process_gone(void *thread, void *handle);
void mobilefx_web_on_download(void *thread, void *handle, const char *url, const char *mimeType,
        const char *suggestedName, long long contentLength);
void mobilefx_web_on_cookies(void *thread, long long call, const char *json);
void mobilefx_web_on_data_done(void *thread, long long call, int ok);
void mobilefx_web_on_console(void *thread, void *handle, int level, const char *message);
void mobilefx_web_on_scroll(void *thread, void *handle, double x, double y);
void mobilefx_web_on_asset(void *thread, void *handle, const char *path, void *request);
void mobilefx_web_on_unregister(void *thread, void *handle);

static jclass webViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobilefx.web.android.DalvikWebView", &webViewClass, method, signature,
            id, attached);
}

// DalvikWebView.<method>(int), for the calls that take only the id
static void callId(const char *name, int id) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik(name, "(I)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// DalvikWebView.<method>(int, String), the string NULL for NULL
static void callString(const char *name, int id, const char *string) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik(name, "(ILjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikString = mobile_platform_new_string(dalvikEnv, string);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, dalvikString);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikString);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// The web view's create in the image calls this directly: the id of a new web view, whose upcalls pass the handle,
// 0 without Dalvik
int mobilefx_web_create(void *handle) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("create", "(J)I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint viewId = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, webViewClass, method, (jlong) (intptr_t) handle);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return viewId;
}

// Loads a URL with its headers as a JSON object, which may be NULL. Called directly by the image
void mobilefx_web_load(int id, const char *url, const char *headers) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("load", "(ILjava/lang/String;Ljava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    jstring dalvikHeaders = mobile_platform_new_string(dalvikEnv, headers);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, dalvikUrl, dalvikHeaders);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikHeaders);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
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
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("loadContent", "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
            &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikContent = mobile_platform_new_string(dalvikEnv, content);
    jstring dalvikMimeType = mobile_platform_new_string(dalvikEnv, mimeType);
    jstring dalvikBaseUrl = mobile_platform_new_string(dalvikEnv, baseUrl);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, dalvikContent, dalvikMimeType,
            dalvikBaseUrl);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikContent);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikMimeType);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikBaseUrl);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Reloads the page, called directly by the image
void mobilefx_web_reload(int id) {
    callId("reload", id);
}

// Stops loading, called directly by the image
void mobilefx_web_stop(int id) {
    callId("stop", id);
}

// Turns JavaScript on or off, called directly by the image
void mobilefx_web_set_javascript_enabled(int id, int enabled) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setJavaScriptEnabled", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (enabled != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Lets media play without a tap or not, called directly by the image
void mobilefx_web_set_autoplay(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setAutoplay", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sends the asset origin's requests to the image or not, called directly by the image
void mobilefx_web_set_assets(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setAssets", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets the user agent, NULL for the WebView's own. Called directly by the image
void mobilefx_web_set_user_agent(int id, const char *ua) {
    callString("setUserAgent", id, ua);
}

// Sets the color behind the page as ARGB, called directly by the image
void mobilefx_web_set_background(int id, int argb) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setBackground", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jint) argb);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets the text scale, called directly by the image
void mobilefx_web_set_font_scale(int id, double scale) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setFontScale", "(ID)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jdouble) scale);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Goes back for -1 and forward for 1 if there is a page there, called directly by the image
void mobilefx_web_go(int id, int direction) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("go", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jint) direction);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Runs a script, called directly by the image. nativeScriptResult answers with the call
void mobilefx_web_execute_script(int id, long long call, const char *script) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("executeScript", "(IJLjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikScript = mobile_platform_new_string(dalvikEnv, script);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jlong) call, dalvikScript);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikScript);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets the document-start script of the page's functions, NULL to remove them. Called directly by the image
void mobilefx_web_set_functions(int id, const char *script) {
    callString("setFunctions", id, script);
}

// Hands a function call's reply to the page, called directly by the image
void mobilefx_web_function_result(int id, long long call, const char *reply) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("functionResult", "(IJLjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikReply = mobile_platform_new_string(dalvikEnv, reply);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jlong) call, dalvikReply);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikReply);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether the image answers the page's dialogs, nonzero for all three. Called directly by the image
void mobilefx_web_set_dialog_handlers(int id, int mask) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setDialogHandlers", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jint) mask);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Answers a dialog, text only for a prompt with ok. Called directly by the image
void mobilefx_web_dialog_result(int id, long long call, int ok, const char *text) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("dialogResult", "(IJZLjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikText = mobile_platform_new_string(dalvikEnv, text);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jlong) call, (jboolean) (ok != 0),
            dalvikText);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikText);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether the image decides the page's main-frame navigations, called directly by the image
void mobilefx_web_set_navigation_handler(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setNavigationHandler", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Allows or denies a navigation, called directly by the image
void mobilefx_web_navigation_result(int id, long long call, int allow) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("navigationResult", "(IJZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jlong) call,
            (jboolean) (allow != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether the image answers the page's camera, microphone and location requests, called directly by the image
void mobilefx_web_set_permission_handler(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setPermissionHandler", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Grants or denies a permission request, called directly by the image
void mobilefx_web_permission_result(int id, long long call, int granted) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("permissionResult", "(IJZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jlong) call,
            (jboolean) (granted != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether the image answers the servers' logins, called directly by the image
void mobilefx_web_set_http_auth_handler(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setHttpAuthHandler", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Logs in or cancels a login, user and password only with ok. Called directly by the image
void mobilefx_web_http_auth_result(int id, long long call, int ok, const char *user, const char *password) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("httpAuthResult", "(IJZLjava/lang/String;Ljava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUser = mobile_platform_new_string(dalvikEnv, user);
    jstring dalvikPassword = mobile_platform_new_string(dalvikEnv, password);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jlong) call, (jboolean) (ok != 0),
            dalvikUser, dalvikPassword);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUser);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPassword);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Reads the cookies of a URL from the app's store, called directly by the image. nativeCookies answers with the call
void mobilefx_web_get_cookies(long long call, const char *url) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("getCookies", "(JLjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jlong) call, dalvikUrl);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets a cookie from a Set-Cookie line, called directly by the image. nativeDataDone answers with the call
void mobilefx_web_set_cookie(long long call, const char *url, const char *setCookie) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setCookie", "(JLjava/lang/String;Ljava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    jstring dalvikSetCookie = mobile_platform_new_string(dalvikEnv, setCookie);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jlong) call, dalvikUrl, dalvikSetCookie);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikSetCookie);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Clears the app's web data, types 1 cookies, 2 cache, 4 storage. Called directly by the image, nativeDataDone answers
void mobilefx_web_clear_data(long long call, int types) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("clearData", "(JI)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jlong) call, (jint) types);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether chrome://inspect may attach to every WebView of the process, called directly by the image
void mobilefx_web_set_inspectable(int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setInspectable", "(Z)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether the image hears the page's console, called directly by the image
void mobilefx_web_set_console_handler(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setConsoleHandler", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets whether the image hears the page's scrolls, called directly by the image
void mobilefx_web_set_scroll_handler(int id, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setScrollHandler", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets the page's prefers-color-scheme, 1 dark, 0 light, -1 as the system, called directly by the image
void mobilefx_web_set_appearance(int id, int appearance) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setAppearance", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jint) appearance);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// On Dalvik's main thread, as are the calls below
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadStarted(
        JNIEnv *env, jclass type, jlong handle, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobilefx_web_on_load_started(thread, (void *) (intptr_t) handle, urlChars);
    free(urlChars);
}

// The progress from 0 to 1
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeProgress(
        JNIEnv *env, jclass type, jlong handle, jdouble progress) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_progress(thread, (void *) (intptr_t) handle, progress);
}

// A page finished loading
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadFinished(
        JNIEnv *env, jclass type, jlong handle, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobilefx_web_on_load_finished(thread, (void *) (intptr_t) handle, urlChars);
    free(urlChars);
}

// The main frame failed to load, the code from the domain 0 for a WebResourceError, 1 for an SslError
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadFailed(
        JNIEnv *env, jclass type, jlong handle, jboolean cancelled, jstring url, jstring message, jint domain,
        jint code) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    char *messageChars = mobile_platform_utf8_chars(env, message);
    mobilefx_web_on_load_failed(thread, (void *) (intptr_t) handle, cancelled, urlChars, messageChars, domain, code);
    free(urlChars);
    free(messageChars);
}

// The page's title changed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeTitle(
        JNIEnv *env, jclass type, jlong handle, jstring title) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *titleChars = mobile_platform_utf8_chars(env, title);
    mobilefx_web_on_title(thread, (void *) (intptr_t) handle, titleChars);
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
    mobilefx_web_on_location(thread, (void *) (intptr_t) handle, urlChars);
    free(urlChars);
}

// A script's result as JSON text, or its error, the other one NULL
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeScriptResult(
        JNIEnv *env, jclass type, jlong handle, jlong call, jstring json, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *jsonChars = mobile_platform_utf8_chars(env, json);
    char *errorChars = mobile_platform_utf8_chars(env, error);
    mobilefx_web_on_script_result(thread, (void *) (intptr_t) handle, call, jsonChars, errorChars);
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
    mobilefx_web_on_function_call(thread, (void *) (intptr_t) handle, call, messageChars);
    free(messageChars);
}

// Whether the view can go back and forward
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeBackForward(
        JNIEnv *env, jclass type, jlong handle, jboolean canGoBack, jboolean canGoForward) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_back_forward(thread, (void *) (intptr_t) handle, canGoBack, canGoForward);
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
    mobilefx_web_on_dialog(thread, (void *) (intptr_t) handle, call, kind, messageChars, defaultValueChars);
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
    mobilefx_web_on_navigation(thread, (void *) (intptr_t) handle, call, urlChars, userGesture);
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
    mobilefx_web_on_permission(thread, (void *) (intptr_t) handle, call, originChars, kinds);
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
    mobilefx_web_on_http_auth(thread, (void *) (intptr_t) handle, call, hostChars, realmChars);
    free(hostChars);
    free(realmChars);
}

// The main frame's document came with an HTTP error status
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeHttpError(
        JNIEnv *env, jclass type, jlong handle, jstring url, jint status) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobilefx_web_on_http_error(thread, (void *) (intptr_t) handle, urlChars, status);
    free(urlChars);
}

// The render process died and a new WebView took the old one's place
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeProcessGone(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_process_gone(thread, (void *) (intptr_t) handle);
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
    mobilefx_web_on_download(thread, (void *) (intptr_t) handle, urlChars, mimeTypeChars, suggestedNameChars,
            contentLength);
    free(urlChars);
    free(mimeTypeChars);
    free(suggestedNameChars);
}

// A URL's cookies as JSON text, NULL when reading them failed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeCookies(
        JNIEnv *env, jclass type, jlong call, jstring json) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *jsonChars = mobile_platform_utf8_chars(env, json);
    mobilefx_web_on_cookies(thread, call, jsonChars);
    free(jsonChars);
}

// A cookie set or the web data cleared
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeDataDone(
        JNIEnv *env, jclass type, jlong call, jboolean ok) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_data_done(thread, call, ok);
}

// The page wrote to its console, level 0 log, 1 debug, 2 info, 3 warning, 4 error
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeConsole(
        JNIEnv *env, jclass type, jlong handle, jint level, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    mobilefx_web_on_console(thread, (void *) (intptr_t) handle, level, messageChars);
    free(messageChars);
}

// The page scrolled, the offset in CSS pixels
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeScroll(
        JNIEnv *env, jclass type, jlong handle, jdouble x, jdouble y) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_scroll(thread, (void *) (intptr_t) handle, x, y);
}

// The close's last step: the image releases the handle, no upcall passes it after this
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeUnregister(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_unregister(thread, (void *) (intptr_t) handle);
}

// The request of one nativeAsset on the stack: the requesting thread's env and the file, NULL until the image replies
struct asset_request {
    JNIEnv *env;
    jbyteArray body;
    jstring mimeType;
};

// A file of the image's assets folder: its bytes, with its MIME type in mimeType[0], NULL without one
JNIEXPORT jbyteArray JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeAsset(
        JNIEnv *env, jclass type, jlong handle, jstring path, jobjectArray mimeType) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return NULL;
    }
    struct asset_request request = {env, NULL, NULL};
    char *pathChars = mobile_platform_utf8_chars(env, path);
    mobilefx_web_on_asset(thread, (void *) (intptr_t) handle, pathChars, &request);
    free(pathChars);
    if (request.mimeType != NULL) {
        (*env)->SetObjectArrayElement(env, mimeType, 0, request.mimeType);
        (*env)->DeleteLocalRef(env, request.mimeType);
    }
    return request.body;
}

// The image's reply inside mobilefx_web_on_asset, copied into Dalvik before it returns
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
