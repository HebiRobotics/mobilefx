// Android natives of MobileCamera, linked into the image. The camera, its recorder and the preview
// view are Dalvik's (DalvikCamera in the dalvik directory), whose camera thread calls back into the
// image per frame sent to the recorder.

#include <jni.h>
#include <time.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_camera_on_started(void *thread, int width, int height, int fps, int rotationDegrees, int audio);
void mobile_camera_on_frame(void *thread, long long nanos);
void mobile_camera_on_failed(void *thread, char *reason);

static jclass dalvikCameraClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikCamera.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikCameraClass == NULL) {
        dalvikCameraClass = mobile_platform_load_dalvik_class("us.hebi.mobile.camera.android.DalvikCamera");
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

// MobileCamera.isAvailable in the image calls this directly
int mobile_camera_is_available(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("isAvailable", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikCameraClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// MobileCamera.start in the image calls this directly. The preview is a view of the activity in
// front, 0 without one has the image report camera-error -1, which a missing Dalvik does not
int mobile_camera_start(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("start", "()Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 1;
    }
    jboolean started = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikCameraClass, id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return started;
}

// MobileCamera.stop in the image calls this directly
void mobile_camera_stop(void) {
    callVoid("stop");
}

// MobileCamera.setPreviewBounds in the image calls this directly
void mobile_camera_set_preview_bounds(double x, double y, double width, double height) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("setPreviewBounds", "(DDDD)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikCameraClass, id, x, y, width, height);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MobileCamera.startRecording in the image calls this directly. 0 without a running camera has
// the image report camera-error -1, which a missing Dalvik does not
int mobile_camera_start_recording(char *path, int fps, int audio) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("startRecording", "(Ljava/lang/String;IZ)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 1;
    }
    // the path string has to live in Dalvik
    jstring dalvikPath = (*dalvikEnv)->NewStringUTF(dalvikEnv, path);
    jboolean running = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikCameraClass, id, dalvikPath,
            (jint) fps, (jboolean) audio);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPath);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return running;
}

// MobileCamera.stopRecording in the image calls this directly, blocks until the file is complete
void mobile_camera_stop_recording(void) {
    callVoid("stopRecording");
}

// elapsedRealtimeNanos, the base of SENSOR_TIMESTAMP with a REALTIME source
long long mobile_camera_get_clock_nanos(void) {
    struct timespec now;
    clock_gettime(CLOCK_BOOTTIME, &now);
    return (long long) now.tv_sec * 1000000000LL + now.tv_nsec;
}

// Called by Dalvik on its camera thread, so env is Dalvik's
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeStarted(
        JNIEnv *env, jclass type, jint width, jint height, jint fps, jint rotation, jboolean audio) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobile_camera_on_started(thread, width, height, fps, rotation, audio);
}

// One call per frame sent to the recorder
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeFrame(
        JNIEnv *env, jclass type, jlong nanos) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobile_camera_on_frame(thread, nanos);
}

// On Dalvik's camera thread
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeFailed(
        JNIEnv *env, jclass type, jstring reason) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    const char *reasonChars = reason == NULL ? NULL : (*env)->GetStringUTFChars(env, reason, NULL);
    mobile_camera_on_failed(thread, (char *) reasonChars);
    if (reasonChars != NULL) {
        (*env)->ReleaseStringUTFChars(env, reason, reasonChars);
    }
}
