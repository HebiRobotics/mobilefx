// Android natives of MobileCamera, linked into the image. The camera, its recorder and the preview
// view are Dalvik's (DalvikCamera in the dalvik directory), whose camera thread calls back into the
// image per frame sent to the recorder.

#include <jni.h>
#include <time.h>
#include <android/log.h>
#include "mobile_platform.h"

#define LOG_TAG "mobile-camera"

static JavaVM *imageVM;
static jclass cameraClass; // MobileCamera, a global ref in the image
static jmethodID onStartedMethod;
static jmethodID onFrameMethod;
static jmethodID onFailedMethod;
static jclass dalvikCameraClass; // a global ref in Dalvik

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178), which
// wants at least 1.8 back, and the NDK's jni.h does not define that
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_camera(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return 0x00010008;
}

// Before the first call of Dalvik that can answer. JNI_FALSE leaves the caller's exception pending
static jboolean findUpcalls(JNIEnv *env, jclass type) {
    if (cameraClass == NULL) {
        onStartedMethod = (*env)->GetStaticMethodID(env, type, "onStarted", "(IIIIZ)V");
        onFrameMethod = onStartedMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onFrame", "(J)V");
        onFailedMethod = onFrameMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onFailed", "(Ljava/lang/String;)V");
        if (onFailedMethod == NULL) {
            return JNI_FALSE;
        }
        cameraClass = (*env)->NewGlobalRef(env, type);
    }
    return JNI_TRUE;
}

// Dalvik's JNIEnv for a call of DalvikCamera.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikCameraClass == NULL) {
        dalvikCameraClass = mobile_platform_load_dalvik_class("us.hebi.graalvm.mobile.camera.android.DalvikCamera");
    }
    JNIEnv *dalvikEnv = dalvikCameraClass == NULL ? NULL : mobile_platform_attach_dalvik(attached);
    if (dalvikEnv == NULL) {
        return NULL;
    }
    *id = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikCameraClass, method, signature);
    if (*id == NULL) {
        mobile_platform_detach_dalvik(dalvikEnv, *attached);
        return NULL;
    }
    return dalvikEnv;
}

static void callVoid(const char *method) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik(method, "()V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikCameraClass, id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_isAvailableNative(JNIEnv *env, jclass type) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("isAvailable", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return JNI_FALSE;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikCameraClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// "camera-error -1" to the failure listener on the caller's thread, which is the image's and has
// env: mobile_platform_thread() is for threads the image did not start
static void failNotRunning(JNIEnv *env) {
    jstring reason = (*env)->NewStringUTF(env, "camera-error -1");
    (*env)->CallStaticVoidMethod(env, cameraClass, onFailedMethod, reason);
    (*env)->DeleteLocalRef(env, reason);
}

// The preview is a view of the activity in front
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_startNative(JNIEnv *env, jclass type) {
    if (!findUpcalls(env, type)) {
        return;
    }
    jobject activity = mobile_platform_activity();
    if (activity == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "no activity to show the camera in");
        failNotRunning(env);
        return;
    }
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("start", "(Landroid/app/Activity;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikCameraClass, id, activity);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_stopNative(JNIEnv *env, jclass type) {
    callVoid("stop");
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_setPreviewBoundsNative(
        JNIEnv *env, jclass type, jdouble x, jdouble y, jdouble width, jdouble height) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("setPreviewBounds", "(DDDD)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikCameraClass, id, x, y, width, height);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_startRecordingNative(
        JNIEnv *env, jclass type, jstring path, jint fps, jboolean audio) {
    if (!findUpcalls(env, type)) {
        return;
    }
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("startRecording", "(Ljava/lang/String;IZ)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    // the path string has to live in Dalvik
    const char *chars = (*env)->GetStringUTFChars(env, path, NULL);
    jstring dalvikPath = (*dalvikEnv)->NewStringUTF(dalvikEnv, chars);
    (*env)->ReleaseStringUTFChars(env, path, chars);
    jboolean running = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikCameraClass, id, dalvikPath, fps, audio);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPath);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    if (!running) {
        failNotRunning(env);
    }
}

// Blocks until the file is complete
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_stopRecordingNative(JNIEnv *env, jclass type) {
    callVoid("stopRecording");
}

// elapsedRealtimeNanos, the base of SENSOR_TIMESTAMP with a REALTIME source
JNIEXPORT jlong JNICALL Java_us_hebi_graalvm_mobile_camera_MobileCamera_getClockNanosNative(JNIEnv *env, jclass type) {
    struct timespec now;
    clock_gettime(CLOCK_BOOTTIME, &now);
    return (jlong) now.tv_sec * 1000000000LL + now.tv_nsec;
}

// The image's JNIEnv on a thread of Dalvik, which stays attached: a detach would take it from
// every other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_6) != JNI_OK) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to the image");
        return NULL;
    }
    return env;
}

static void clearException(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

// Called by Dalvik on its camera thread, so env is Dalvik's
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_android_DalvikCamera_nativeStarted(
        JNIEnv *env, jclass type, jint width, jint height, jint fps, jint rotation, jboolean audio) {
    JNIEnv *image = imageEnv();
    if (image == NULL) {
        return;
    }
    (*image)->CallStaticVoidMethod(image, cameraClass, onStartedMethod, width, height, fps, rotation, audio);
    clearException(image);
}

// One call per frame sent to the recorder
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_android_DalvikCamera_nativeFrame(
        JNIEnv *env, jclass type, jlong nanos) {
    JNIEnv *image = imageEnv();
    if (image == NULL) {
        return;
    }
    (*image)->CallStaticVoidMethod(image, cameraClass, onFrameMethod, nanos);
    clearException(image);
}

// On Dalvik's camera thread
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_camera_android_DalvikCamera_nativeFailed(
        JNIEnv *env, jclass type, jstring reason) {
    JNIEnv *image = imageEnv();
    if (image == NULL) {
        return;
    }
    const char *chars = (*env)->GetStringUTFChars(env, reason, NULL);
    jstring imageReason = (*image)->NewStringUTF(image, chars);
    (*env)->ReleaseStringUTFChars(env, reason, chars);
    (*image)->CallStaticVoidMethod(image, cameraClass, onFailedMethod, imageReason);
    clearException(image);
    (*image)->DeleteLocalRef(image, imageReason);
}
