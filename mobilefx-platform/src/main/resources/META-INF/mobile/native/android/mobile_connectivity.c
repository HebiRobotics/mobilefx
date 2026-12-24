// Android natives of MobileConnectivity, linked into the image. The default network callback is handled in Dalvik
// (DalvikConnectivity in the dalvik directory). It reports on ConnectivityManager's thread, which calls back into
// the image.

#include <jni.h>
#include "mobile_platform.h"

// Entry point of the image, passed by mobile_connectivity_start
typedef void (*OnState)(void *thread, int flags);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnState onState;

#define CONNECTIVITY_CLASS "us.hebi.mobile.network.android.DalvikConnectivity"

static jclass dalvikConnectivityClass; // a global ref in Dalvik

// Called by MobileConnectivity.getState. 0 without Dalvik
int mobile_connectivity_state(void) {
    return mobile_platform_call_dalvik_int(CONNECTIVITY_CLASS, &dalvikConnectivityClass, "getState",
            "(Landroid/content/Context;)I", mobile_platform_context());
}

void mobile_connectivity_start(OnState stateUpcall) {
    onState = stateUpcall;
    mobile_platform_call_dalvik(CONNECTIVITY_CLASS, &dalvikConnectivityClass, "start", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

void mobile_connectivity_stop(void) {
    mobile_platform_call_dalvik(CONNECTIVITY_CLASS, &dalvikConnectivityClass, "stop", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// Called by Dalvik on ConnectivityManager's thread, so env is Dalvik's
JNIEXPORT void JNICALL Java_us_hebi_mobile_network_android_DalvikConnectivity_nativeState(JNIEnv *env, jclass type,
        jint flags) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onState(thread, flags);
}
