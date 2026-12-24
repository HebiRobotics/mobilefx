// Android natives of MobileBrowser, linked into the image. The Custom Tab and the sign-in are handled in Dalvik
// (DalvikBrowser.java), which reports the return to the app and the redirect on Android's main thread.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobile_browser_open and mobile_browser_authenticate
typedef void (*OnClosed)(void *thread);
typedef void (*OnAuthenticated)(void *thread, long long request, char *redirect, char *error);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnClosed onClosed;
static OnAuthenticated onAuthenticated;

#define BROWSER_CLASS "us.hebi.mobile.browser.android.DalvikBrowser"

static jclass dalvikBrowserClass; // a global ref in Dalvik

// The JNIEnv of Dalvik for a call of DalvikBrowser.<method>, or NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik(BROWSER_CLASS, &dalvikBrowserClass, method, signature, id, attached);
}

// Called by MobileBrowser.isAvailable
int mobile_browser_is_available(void) {
    return mobile_platform_call_dalvik_boolean(BROWSER_CLASS, &dalvikBrowserClass, "isAvailable", "()Z");
}

// Called by MobileBrowser.open. Custom Tabs have no reader mode, controls color, or dismiss label
void mobile_browser_open(const char *url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
        int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton,
        OnClosed closedUpcall) {
    onClosed = closedUpcall;
    mobile_platform_call_dalvik(BROWSER_CLASS, &dalvikBrowserClass, "open", "(Ljava/lang/String;ZIZZZ)V", url,
            (jboolean) (hasToolbarColor != 0), (jint) toolbarArgb, (jboolean) (showTitle != 0),
            (jboolean) (barCollapsing != 0), (jboolean) (showShareButton != 0));
}

// Called by MobileBrowser.close
void mobile_browser_close(void) {
    mobile_platform_call_dalvik(BROWSER_CLASS, &dalvikBrowserClass, "close", "()V");
}

// Called by Dalvik on Android's main thread, so env belongs to Dalvik
JNIEXPORT void JNICALL Java_us_hebi_mobile_browser_android_DalvikBrowser_nativeClosed(JNIEnv *env, jclass type) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onClosed(thread);
}

// Called by MobileBrowser.authenticate. 0 without Dalvik, otherwise the upcall follows
int mobile_browser_authenticate(const char *url, const char *callbackScheme, long long request,
        OnAuthenticated authenticatedUpcall) {
    onAuthenticated = authenticatedUpcall;
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("authenticate", "(Ljava/lang/String;Ljava/lang/String;J)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    jstring dalvikScheme = mobile_platform_new_string(dalvikEnv, callbackScheme);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikBrowserClass, id, dalvikUrl, dalvikScheme, (jlong) request);
    int shown = !(*dalvikEnv)->ExceptionCheck(dalvikEnv); // logged and cleared by the detach
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikScheme);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return shown;
}

// Called when the future of MobileBrowser.authenticate is canceled. The end of the sheet reports it as closed
void mobile_browser_cancel_authentication(long long request) {
    mobile_platform_call_dalvik(BROWSER_CLASS, &dalvikBrowserClass, "cancelAuthentication", "(J)V", (jlong) request);
}

// Called by Dalvik on Android's main thread, so env belongs to Dalvik. Both NULL when the user closed the sheet
JNIEXPORT void JNICALL Java_us_hebi_mobile_browser_android_DalvikBrowser_nativeAuthenticated(
        JNIEnv *env, jclass type, jlong request, jstring redirect, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *redirectChars = mobile_platform_utf8_chars(env, redirect);
    char *errorChars = mobile_platform_utf8_chars(env, error);
    onAuthenticated(thread, request, redirectChars, errorChars);
    free(errorChars);
    free(redirectChars);
}
