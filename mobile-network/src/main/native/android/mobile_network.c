// Android natives of MobileNetwork, linked into the image. The multicast lock is Dalvik's
// (DalvikNetwork in the dalvik directory).

#include <jni.h>
#include "mobile_platform.h"

static jclass dalvikNetworkClass; // a global ref in Dalvik

// MobileNetwork.acquireMulticastLock and releaseMulticastLock in the image call this directly
void mobile_network_set_multicast_lock(int held) {
    if (dalvikNetworkClass == NULL) {
        dalvikNetworkClass = mobile_platform_load_dalvik_class("us.hebi.mobile.network.android.DalvikNetwork");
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
