// Android natives of MobileCamera, linked into the image. The camera, the recorder, and the preview view are handled in
// Dalvik (DalvikCamera.java). The camera thread of DalvikCamera calls back into the image for every frame that was sent
// to the recorder.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobile_camera_start
typedef void (*OnStarted)(void *thread, int width, int height, int fps, int rotationDegrees, int audio);
typedef void (*OnFrame)(void *thread, long long timestampNanos, int source);
typedef void (*OnFailed)(void *thread, char *reason);
typedef void (*OnStill)(void *thread, long long request, char *errorOrNull);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnStarted onStarted;
static OnFrame onFrame;
static OnFailed onFailed;
static OnStill onStill;

#define CAMERA_CLASS "us.hebi.mobile.camera.android.DalvikCamera"

static jclass dalvikCameraClass; // a global ref in Dalvik

// The JNIEnv of Dalvik for a call of DalvikCamera.<method>, or NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik(CAMERA_CLASS, &dalvikCameraClass, method, signature, id, attached);
}

// Called by MobileCamera.isAvailable
int mobile_camera_is_available(void) {
    return mobile_platform_call_dalvik_boolean(CAMERA_CLASS, &dalvikCameraClass, "isAvailable",
            "(Landroid/content/Context;)Z", mobile_platform_context());
}

// Called by MobileCamera.startPreview. The camera runs in the activity in front. Returns 0 without an activity, which
// makes startPreview return false. A missing Dalvik returns 1
int mobile_camera_start(OnStarted startedUpcall, OnFrame frameUpcall, OnFailed failedUpcall, OnStill stillUpcall) {
    onStarted = startedUpcall;
    onFrame = frameUpcall;
    onFailed = failedUpcall;
    onStill = stillUpcall;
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

// Called by MobileCamera.stopPreview
void mobile_camera_stop(void) {
    mobile_platform_call_dalvik(CAMERA_CLASS, &dalvikCameraClass, "stop", "()V");
}

// Called by MobileCamera.getPreview: the id of a new preview view, 0 without
// Dalvik
int mobile_camera_create_preview(void) {
    return mobile_platform_call_dalvik_int(CAMERA_CLASS, &dalvikCameraClass, "createPreview", "()I");
}

// Called by MobileCamera.setPreviewFill
void mobile_camera_set_preview_fill(int fill) {
    mobile_platform_call_dalvik(CAMERA_CLASS, &dalvikCameraClass, "setPreviewFill", "(Z)V", (jboolean) fill);
}

// Called by MobileCamera.startRecording. Returns 0 without a running camera. The image reports this as INTERNAL.
// A missing Dalvik returns 1, so it is not reported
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

// Called by MobileCamera.stopRecording. Blocks until the file is complete
void mobile_camera_stop_recording(void) {
    mobile_platform_call_dalvik(CAMERA_CLASS, &dalvikCameraClass, "stopRecording", "()V");
}

// Called by MobileCamera.takePicture. Returns 0 without Dalvik or without a running camera, which makes the future fail.
// Otherwise nativeStill answers
int mobile_camera_take_still(char *path, long long request) {
    return mobile_platform_call_dalvik_boolean(CAMERA_CLASS, &dalvikCameraClass, "takeStill", "(Ljava/lang/String;J)Z",
            path, (jlong) request);
}

// Called by Dalvik on its camera thread, so env belongs to Dalvik
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeStarted(
        JNIEnv *env, jclass type, jint width, jint height, jint fps, jint rotation, jboolean audio) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onStarted(thread, width, height, fps, rotation, audio);
}

// One call per frame sent to the recorder
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeFrame(
        JNIEnv *env, jclass type, jlong timestampNanos, jint source) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onFrame(thread, timestampNanos, source);
}

// On Dalvik's camera thread
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeFailed(
        JNIEnv *env, jclass type, jstring reason) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *reasonChars = mobile_platform_utf8_chars(env, reason);
    onFailed(thread, reasonChars);
    free(reasonChars);
}

// On Dalvik's camera thread, with error NULL once the file is complete
JNIEXPORT void JNICALL Java_us_hebi_mobile_camera_android_DalvikCamera_nativeStill(
        JNIEnv *env, jclass type, jlong request, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *errorChars = mobile_platform_utf8_chars(env, error);
    onStill(thread, request, errorChars);
    free(errorChars);
}
