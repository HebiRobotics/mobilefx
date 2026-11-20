// Android natives of the web view, linked into the image. The WebView is Dalvik's (DalvikWebView in the dalvik
// directory), whose main thread calls back into the image with the page's events.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_web_on_load_started(void *thread, int id, const char *url);
void mobilefx_web_on_progress(void *thread, int id, double progress);
void mobilefx_web_on_load_finished(void *thread, int id, const char *url);
void mobilefx_web_on_load_failed(void *thread, int id, int cancelled, const char *url, const char *message);
void mobilefx_web_on_title(void *thread, int id, const char *title);
void mobilefx_web_on_location(void *thread, int id, const char *url);
void mobilefx_web_on_script_result(void *thread, int id, long long call, const char *json, const char *error);
void mobilefx_web_on_function_call(void *thread, int id, long long call, const char *message);
void mobilefx_web_on_history(void *thread, int id, const char *json);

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

// The web view's create in the image calls this directly: the id of a new web view, 0 without Dalvik
int mobilefx_web_create(void) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("create", "()I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint viewId = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, webViewClass, method);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return viewId;
}

// Loads a URL, called directly by the image
void mobilefx_web_load(int id, const char *url) {
    callString("load", id, url);
}

// Loads content of a MIME type as UTF-8, relative URLs against baseUri, which may be NULL. Called directly by the image
void mobilefx_web_load_content(int id, const char *content, const char *mimeType, const char *baseUri) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("loadContent", "(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
            &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikContent = mobile_platform_new_string(dalvikEnv, content);
    jstring dalvikMimeType = mobile_platform_new_string(dalvikEnv, mimeType);
    jstring dalvikBaseUri = mobile_platform_new_string(dalvikEnv, baseUri);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, dalvikContent, dalvikMimeType,
            dalvikBaseUri);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikContent);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikMimeType);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikBaseUri);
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

// Moves by offset in the history if there is an entry there, called directly by the image
void mobilefx_web_go(int id, int offset) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("go", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, webViewClass, method, (jint) id, (jint) offset);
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

// On Dalvik's main thread, as are the calls below
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadStarted(
        JNIEnv *env, jclass type, jint id, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobilefx_web_on_load_started(thread, id, urlChars);
    free(urlChars);
}

// The progress from 0 to 1
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeProgress(
        JNIEnv *env, jclass type, jint id, jdouble progress) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_web_on_progress(thread, id, progress);
}

// A page finished loading
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadFinished(
        JNIEnv *env, jclass type, jint id, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobilefx_web_on_load_finished(thread, id, urlChars);
    free(urlChars);
}

// The main frame failed to load
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLoadFailed(
        JNIEnv *env, jclass type, jint id, jboolean cancelled, jstring url, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    char *messageChars = mobile_platform_utf8_chars(env, message);
    mobilefx_web_on_load_failed(thread, id, cancelled, urlChars, messageChars);
    free(urlChars);
    free(messageChars);
}

// The page's title changed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeTitle(
        JNIEnv *env, jclass type, jint id, jstring title) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *titleChars = mobile_platform_utf8_chars(env, title);
    mobilefx_web_on_title(thread, id, titleChars);
    free(titleChars);
}

// The URL in the history changed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeLocation(
        JNIEnv *env, jclass type, jint id, jstring url) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobilefx_web_on_location(thread, id, urlChars);
    free(urlChars);
}

// A script's result as JSON text, or its error, the other one NULL
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeScriptResult(
        JNIEnv *env, jclass type, jint id, jlong call, jstring json, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *jsonChars = mobile_platform_utf8_chars(env, json);
    char *errorChars = mobile_platform_utf8_chars(env, error);
    mobilefx_web_on_script_result(thread, id, call, jsonChars, errorChars);
    free(jsonChars);
    free(errorChars);
}

// The page called a function, mobilefx_web_function_result answers with the call
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeFunctionCall(
        JNIEnv *env, jclass type, jint id, jlong call, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    mobilefx_web_on_function_call(thread, id, call, messageChars);
    free(messageChars);
}

// The back-forward list as JSON text
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_web_android_DalvikWebView_nativeHistory(
        JNIEnv *env, jclass type, jint id, jstring json) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *jsonChars = mobile_platform_utf8_chars(env, json);
    mobilefx_web_on_history(thread, id, jsonChars);
    free(jsonChars);
}
