// Android natives of MobileBrowser, linked into the image. The Custom Tab is Dalvik's (DalvikBrowser
// in the dalvik directory), which reports the app's return on Android's main thread.

#include <jni.h>
#include "mobile_platform.h"

// Entry point of the image, whose header does not exist yet when this compiles
void mobile_browser_on_closed(void *thread);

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

// MobileBrowser.open in the image calls this directly. Custom Tabs have no reader mode
void mobile_browser_open(const char *url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("open", "(Ljava/lang/String;ZIZ)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikBrowserClass, id, dalvikUrl,
            (jboolean) (hasToolbarColor != 0), (jint) toolbarArgb, (jboolean) (showTitle != 0));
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
