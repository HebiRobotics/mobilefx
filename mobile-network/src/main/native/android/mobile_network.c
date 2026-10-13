// Android natives of MobileNetwork, linked into the image. The multicast lock is Dalvik's
// (DalvikNetwork in the dalvik directory).

#include <jni.h>
#include "mobile_platform.h"

static jclass dalvikNetworkClass; // a global ref in Dalvik

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178), which
// wants at least 1.8 back, and the NDK's jni.h does not define that
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_network(JavaVM *vm, void *reserved) {
    return 0x00010008;
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_network_MobileNetwork_setMulticastLockNative(JNIEnv *env, jclass type, jboolean held) {
    if (dalvikNetworkClass == NULL) {
        dalvikNetworkClass = mobile_platform_load_dalvik_class("us.hebi.graalvm.mobile.network.android.DalvikNetwork");
    }
    int attached;
    JNIEnv *dalvikEnv = dalvikNetworkClass == NULL ? NULL : mobile_platform_attach_dalvik(&attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jmethodID method = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikNetworkClass, "setMulticastLock", "(Landroid/content/Context;Z)V");
    if (method != NULL) {
        (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikNetworkClass, method, mobile_platform_context(), held);
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}
