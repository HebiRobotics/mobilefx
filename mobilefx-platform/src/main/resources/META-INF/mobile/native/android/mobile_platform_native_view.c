// Android natives of NativeViewHandle, linked into the image. The views are handled in Dalvik (MobileNativeViews
// in the dalvik directory), which moves each call to the UI thread.

#include <jni.h>
#include "mobile_platform.h"

static jclass dalvikNativeViewsClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of MobileNativeViews.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.platform.android.MobileNativeViews", &dalvikNativeViewsClass, method, signature, id, attached);
}

void mobile_platform_native_view_set_frame(int id, double x, double y, double width, double height) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setFrame", "(IDDDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikNativeViewsClass, method, id, x, y, width, height);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_platform_native_view_set_shown(int id, int shown) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setShown", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikNativeViewsClass, method, id, shown ? JNI_TRUE : JNI_FALSE);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_platform_native_view_set_interactive(int id, int interactive) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setInteractive", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikNativeViewsClass, method, id, interactive ? JNI_TRUE : JNI_FALSE);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Android has no per-view style, so a component styles its view through NativeViewHandle.setAppearanceHandler
void mobile_platform_native_view_set_appearance(int id, int appearance) {
}

void mobile_platform_native_view_close(int id) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("close", "(I)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikNativeViewsClass, method, id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}
