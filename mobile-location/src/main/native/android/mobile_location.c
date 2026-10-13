// Android natives of MobileLocation, linked into the image. The fixes are Dalvik's (DalvikLocation
// in the dalvik directory) and arrive on Android's main thread, which calls back into the image.

#include <jni.h>
#include <android/log.h>
#include "mobile_platform.h"

#define LOG_TAG "mobile-location"

static JavaVM *imageVM;
static jclass locationClass; // MobileLocation, a global ref in the image
static jmethodID onLocationMethod;
static jclass dalvikLocationClass; // a global ref in Dalvik

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178), which
// wants at least 1.8 back, and the NDK's jni.h does not define that
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_location(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return 0x00010008;
}

// Dalvik's JNIEnv for a call of DalvikLocation.<method>(Context), NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikLocationClass == NULL) {
        dalvikLocationClass = mobile_platform_load_dalvik_class("us.hebi.graalvm.mobile.location.android.DalvikLocation");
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

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_isAvailableNative(JNIEnv *env, jclass type) {
    return callBoolean("isAvailable");
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_isGrantedNative(JNIEnv *env, jclass type) {
    return callBoolean("isGranted");
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_startNative(JNIEnv *env, jclass type) {
    if (onLocationMethod == NULL) {
        locationClass = (*env)->NewGlobalRef(env, type);
        onLocationMethod = (*env)->GetStaticMethodID(env, locationClass, "onLocation", "(JJDDDDDDDD)V");
    }
    if (onLocationMethod != NULL) {
        callVoid("start");
    }
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_stopNative(JNIEnv *env, jclass type) {
    callVoid("stop");
}

// Called by Dalvik on Android's main thread, so env is Dalvik's. The thread stays attached to the
// image, a detach would take it from every other caller of mobile_platform_thread(). Android's
// own altitude is the ellipsoidal one
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_location_android_DalvikLocation_nativeLocation(
        JNIEnv *env, jclass type, jlong nanos, jlong utcMillis, jdouble latitude, jdouble longitude, jdouble altitude,
        jdouble horizontalAccuracy, jdouble verticalAccuracy, jdouble speed, jdouble heading) {
    JNIEnv *imageEnv;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &imageEnv, JNI_VERSION_1_6) != JNI_OK) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to the image for a fix");
        return;
    }
    (*imageEnv)->CallStaticVoidMethod(imageEnv, locationClass, onLocationMethod, nanos, utcMillis, latitude, longitude,
            altitude, altitude, horizontalAccuracy, verticalAccuracy, speed, heading);
    if ((*imageEnv)->ExceptionCheck(imageEnv)) {
        (*imageEnv)->ExceptionDescribe(imageEnv);
        (*imageEnv)->ExceptionClear(imageEnv);
    }
}
