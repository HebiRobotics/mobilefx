// JNI side of FxActivity (this module's Gradle library), linked into the image's library: hands the
// Activity's surface and touches to glass_monocle's Android bridge (nativeBridge.c) and runs the
// JavaFX application on the launch thread.

#include <jni.h>
#include <android/log.h>
#include <android/native_window_jni.h>
#include "mobile_platform.h"

#define LOG_TAG "mobile-platform-jfx"

// com_sun_glass_events_TouchEvent
#define TOUCH_RELEASED 813
#define TOUCH_STILL 814

// glass_monocle
void androidJfx_setNativeWindow(ANativeWindow *nativeWindow);
void androidJfx_setDensity(float nativeDensity);
void androidJfx_gotTouchEvent(int count, int *actions, int *ids, int *xs, int *ys, int primary);
void androidJfx_requestGlassToRedraw(void);
int to_jfx_touch_action(int state);
extern JNIEnv *javaEnv; // the image's env of the thread that delivers the events

// Entry point of MobileFx.java, whose header does not exist yet when this compiles
void mobile_jfx_launch(void *thread, char *applicationClass);

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_jfx_android_FxActivity_nativeLaunch(
        JNIEnv *env, jclass type, jstring applicationClass) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    const char *chars = (*env)->GetStringUTFChars(env, applicationClass, NULL);
    mobile_jfx_launch(thread, (char *) chars);
    (*env)->ReleaseStringUTFChars(env, applicationClass, chars);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_jfx_android_FxActivity_nativeSetSurface(
        JNIEnv *env, jclass type, jobject surface, jfloat density) {
    androidJfx_setNativeWindow(surface != NULL ? ANativeWindow_fromSurface(env, surface) : NULL);
    androidJfx_setDensity(density);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_jfx_android_FxActivity_nativeRedraw(JNIEnv *env, jclass type) {
    androidJfx_requestGlassToRedraw();
}

// Monocle takes the points as the ones down and of primary only reads -1, for none, which the lift of the last
// one sends (AndroidInputDeviceRegistry.gotTouchEventFromNative). Android still lists a finger in its own lift,
// which is left out here, or Monocle would release it only with the next move of a finger that stays. Otherwise
// primary is the point that changed
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_jfx_android_FxActivity_nativeTouch(
        JNIEnv *env, jclass type, jint count, jintArray jactions, jintArray jids, jintArray jxs, jintArray jys) {
    jint *actions = (*env)->GetIntArrayElements(env, jactions, NULL);
    jint *ids = (*env)->GetIntArrayElements(env, jids, NULL);
    jint *xs = (*env)->GetIntArrayElements(env, jxs, NULL);
    jint *ys = (*env)->GetIntArrayElements(env, jys, NULL);
    int down = 0;
    int primary = 0;
    for (int i = 0; i < count; i++) {
        int action = to_jfx_touch_action(actions[i]);
        if (action == TOUCH_RELEASED) {
            continue;
        }
        if (action != TOUCH_STILL) {
            primary = down;
        }
        actions[down] = action;
        ids[down] = ids[i];
        xs[down] = xs[i];
        ys[down] = ys[i];
        down++;
    }
    androidJfx_gotTouchEvent(down == 0 ? count : down, actions, ids, xs, ys, down == 0 ? -1 : primary);
    if (javaEnv != NULL && (*javaEnv)->ExceptionCheck(javaEnv)) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "exception in the touch call");
        (*javaEnv)->ExceptionDescribe(javaEnv);
        (*javaEnv)->ExceptionClear(javaEnv);
    }
    (*env)->ReleaseIntArrayElements(env, jactions, actions, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, jids, ids, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, jxs, xs, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, jys, ys, JNI_ABORT);
}
