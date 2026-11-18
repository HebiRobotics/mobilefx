// Android natives of MobileCamera, linked into the image. The camera, its recorder and the preview
// view are Dalvik's (DalvikCamera in the dalvik directory), whose camera thread calls back into the
// image per frame sent to the recorder.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_camera_on_started(void *thread, int width, int height, int fps, int rotationDegrees, int audio);
void mobile_camera_on_frame(void *thread, long long nanos);
void mobile_camera_on_failed(void *thread, char *reason);
void mobile_camera_on_still(void *thread, long long request, char *errorOrNull);

static jclass dalvikCameraClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikCamera.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.camera.android.DalvikCamera", &dalvikCameraClass, method, signature, id, attached);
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

// MobileCamera.startPreview in the image calls this directly. The camera runs in the activity in
// front, 0 without one has startPreview return false, which a missing Dalvik does not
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

// MobileCamera.stopPreview in the image calls this directly
void mobile_camera_stop(void) {
    callVoid("stop");
}

// MobileCamera.getPreview in the image calls this directly: the id of a new preview view, 0 without
// Dalvik
int mobile_camera_preview(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("preview", "()I", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint viewId = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, dalvikCameraClass, id);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return viewId;
}

// MobileCamera.setPreviewFill in the image calls this directly
void mobile_camera_set_preview_fill(int fill) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("setPreviewFill", "(Z)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikCameraClass, id, (jboolean) fill);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MobileCamera.startRecording in the image calls this directly. 0 without a running camera has
// the image report INTERNAL, which a missing Dalvik does not
int mobile_camera_start_recording(char *path, int fps, int audio) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("startRecording", "(Ljava/lang/String;IZ)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 1;
    }
    // the path string has to live in Dalvik
    jstring dalvikPath = mobile_platform_new_string(dalvikEnv, path);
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

// MobileCamera.takeStill in the image calls this directly. 0 without Dalvik or without a running
// camera has the image report it, otherwise nativeStill answers
int mobile_camera_take_still(char *path, long long request) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("takeStill", "(Ljava/lang/String;J)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikPath = mobile_platform_new_string(dalvikEnv, path);
    jboolean running = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikCameraClass, id, dalvikPath,
            (jlong) request);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPath);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return running;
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
    char *reasonChars = mobile_platform_utf8_chars(env, reason);
    mobile_camera_on_failed(thread, reasonChars);
    free(reasonChars);
}

// On Dalvik's camera thread once the file is complete, error NULL then
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeStill(
        JNIEnv *env, jclass type, jlong request, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *errorChars = mobile_platform_utf8_chars(env, error);
    mobile_camera_on_still(thread, request, errorChars);
    free(errorChars);
}
