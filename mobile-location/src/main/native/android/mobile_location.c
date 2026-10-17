// Android natives of MobileLocation, linked into the image. The fixes are Dalvik's (DalvikLocation
// in the dalvik directory) and arrive on Android's main thread, which calls back into the image.

#include <jni.h>
#include "mobile_platform.h"

// Entry point of the image, whose header does not exist yet when this compiles
void mobile_location_on_location(void *thread, long long nanos, long long utcMillis, double latitude, double longitude,
        double altitude, double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy, double speed,
        double heading);

static jclass dalvikLocationClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikLocation.<method>(Context), NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikLocationClass == NULL) {
        dalvikLocationClass = mobile_platform_load_dalvik_class("us.hebi.mobile.location.android.DalvikLocation");
    }
    JNIEnv *dalvikEnv = dalvikLocationClass == NULL ? NULL : mobile_platform_attach_dalvik(attached);
    if (dalvikEnv == NULL) {
        return NULL;
    }
    *id = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikLocationClass, method, signature);
    if (*id == NULL) {
        mobile_platform_detach_dalvik(dalvikEnv, *attached);
        return NULL;
    }
    return dalvikEnv;
}

static jboolean callBoolean(const char *method) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik(method, "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return JNI_FALSE;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikLocationClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

static void callVoid(const char *method) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik(method, "(Landroid/content/Context;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikLocationClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

int mobile_location_is_available(void) {
    return callBoolean("isAvailable");
}

int mobile_location_is_enabled(void) {
    return callBoolean("isEnabled");
}

int mobile_location_is_granted(void) {
    return callBoolean("isGranted");
}

void mobile_location_start(void) {
    callVoid("start");
}

void mobile_location_stop(void) {
    callVoid("stop");
}

// Called by Dalvik on Android's main thread, so env is Dalvik's. Android's own altitude is the
// ellipsoidal one
JNIEXPORT void JNICALL Java_us_hebi_mobile_location_android_DalvikLocation_nativeLocation(
        JNIEnv *env, jclass type, jlong nanos, jlong utcMillis, jdouble latitude, jdouble longitude, jdouble altitude,
        jdouble horizontalAccuracy, jdouble verticalAccuracy, jdouble speed, jdouble heading) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobile_location_on_location(thread, nanos, utcMillis, latitude, longitude, altitude, altitude, horizontalAccuracy,
            verticalAccuracy, speed, heading);
}
