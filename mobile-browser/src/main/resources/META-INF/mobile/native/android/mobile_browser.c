// Android natives of MobileBrowser, linked into the image. The Custom Tab and the sign-in are Dalvik's
// (DalvikBrowser in the dalvik directory), which reports the app's return and the redirect on Android's main thread.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry point of the image, whose header does not exist yet when this compiles
void mobile_browser_on_closed(void *thread);
void mobile_browser_on_authenticated(void *thread, long long request, char *redirect, char *error);

static jclass dalvikBrowserClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikBrowser.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.browser.android.DalvikBrowser", &dalvikBrowserClass, method, signature, id, attached);
}

// MobileBrowser.isAvailable in the image calls this directly
int mobile_browser_is_available(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("isAvailable", "()Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikBrowserClass, id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// MobileBrowser.open in the image calls this directly. Custom Tabs have no reader mode, controls color or dismiss label
void mobile_browser_open(const char *url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
        int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("open", "(Ljava/lang/String;ZIZZZ)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikBrowserClass, id, dalvikUrl,
            (jboolean) (hasToolbarColor != 0), (jint) toolbarArgb, (jboolean) (showTitle != 0),
            (jboolean) (barCollapsing != 0), (jboolean) (showShareButton != 0));
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MobileBrowser.close in the image calls this directly
void mobile_browser_close(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("close", "()V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikBrowserClass, id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Called by Dalvik on Android's main thread, so env is Dalvik's
JNIEXPORT void JNICALL Java_us_hebi_mobile_browser_android_DalvikBrowser_nativeClosed(JNIEnv *env, jclass type) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobile_browser_on_closed(thread);
}

// MobileBrowser.authenticate in the image calls this directly. 0 without Dalvik, the upcall follows otherwise
int mobile_browser_authenticate(const char *url, const char *callbackScheme, long long request) {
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

// MobileBrowser.authenticate's cancelled future calls this directly. The sheet's end reports it closed
void mobile_browser_cancel_authentication(long long request) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("cancelAuthentication", "(J)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikBrowserClass, id, (jlong) request);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Called by Dalvik on Android's main thread, so env is Dalvik's. Both NULL when the user closed the sheet
JNIEXPORT void JNICALL Java_us_hebi_mobile_browser_android_DalvikBrowser_nativeAuthenticated(
        JNIEnv *env, jclass type, jlong request, jstring redirect, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *redirectChars = mobile_platform_utf8_chars(env, redirect);
    char *errorChars = mobile_platform_utf8_chars(env, error);
    mobile_browser_on_authenticated(thread, request, redirectChars, errorChars);
    free(errorChars);
    free(redirectChars);
}
