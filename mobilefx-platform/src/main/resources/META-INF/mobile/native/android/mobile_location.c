// Android natives of MobileLocation, linked into the image. The fixes come from Dalvik (DalvikLocation.java) and arrive
// on Android's main thread, which calls back into the image.

#include <jni.h>
#include "mobile_platform.h"

// Entry point of the image, passed by mobile_location_start
typedef void (*OnLocation)(void *thread, long long nanos, long long utcMillis, double latitude, double longitude,
        double altitude, double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy, double speed,
        double heading);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnLocation onLocation;

static jclass dalvikLocationClass; // a global ref in Dalvik

// The JNIEnv of Dalvik for a call of DalvikLocation.<method>(Context), or NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.location.android.DalvikLocation", &dalvikLocationClass, method, signature, id, attached);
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

void mobile_location_start(OnLocation locationUpcall) {
    onLocation = locationUpcall;
    callVoid("start");
}

void mobile_location_stop(void) {
    callVoid("stop");
}

// Called by Dalvik on Android's main thread, so env belongs to Dalvik. The altitude is the mean sea level altitude of
// Android 14, and the ellipsoidal altitude is Location.getAltitude
JNIEXPORT void JNICALL Java_us_hebi_mobile_location_android_DalvikLocation_nativeLocation(
        JNIEnv *env, jclass type, jlong nanos, jlong utcMillis, jdouble latitude, jdouble longitude, jdouble altitude,
        jdouble ellipsoidalAltitude, jdouble horizontalAccuracy, jdouble verticalAccuracy, jdouble speed, jdouble heading) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onLocation(thread, nanos, utcMillis, latitude, longitude, altitude, ellipsoidalAltitude, horizontalAccuracy,
            verticalAccuracy, speed, heading);
}
