// Android natives of InImageStub, linked into the image. The battery comes from Dalvik
// (DalvikInImageStub in the dalvik directory) through mobile-platform's helpers.

#include <jni.h>
#include <pthread.h>
#include <stdlib.h>
#include <unistd.h>
#include <android/log.h>
#include "mobile_platform.h"

#define LOG_TAG "mobile-example-natives-inimage"
#define TICK_THREAD "inimage-ticks"

static JavaVM *imageVM;
static jclass stubClass;
static jmethodID onTickMethod;
static jclass dalvikStubClass; // a global ref in Dalvik

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178), which
// wants at least 1.8 back, and the NDK's jni.h does not define that
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_stub_inimage(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return 0x00010008;
}

JNIEXPORT jdouble JNICALL Java_us_hebi_mobile_example_natives_inimage_InImageStub_batteryLevelNative(JNIEnv *env, jclass type) {
    if (dalvikStubClass == NULL) {
        dalvikStubClass = mobile_platform_load_dalvik_class("us.hebi.mobile.example.natives.inimage.android.DalvikInImageStub");
    }
    int attached;
    JNIEnv *dalvikEnv = dalvikStubClass == NULL ? NULL : mobile_platform_attach_dalvik(&attached);
    if (dalvikEnv == NULL) {
        return -1;
    }
    jdouble level = -1;
    jmethodID method = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikStubClass, "batteryLevel", "(Landroid/content/Context;)D");
    if (method != NULL) {
        level = (*dalvikEnv)->CallStaticDoubleMethod(dalvikEnv, dalvikStubClass, method, mobile_platform_context());
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return level;
}

typedef struct {
    int count;
    int periodMs;
} Ticks;

// A thread of our own, which attaches to the image for each call
static void *runTicks(void *arg) {
    Ticks ticks = *(Ticks *) arg;
    free(arg);
    pthread_setname_np(pthread_self(), TICK_THREAD);
    for (int n = 1; n <= ticks.count; n++) {
        usleep(ticks.periodMs * 1000);
        JNIEnv *env;
        if ((*imageVM)->AttachCurrentThread(imageVM, &env, NULL) != JNI_OK) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to the image for tick %d", n);
            return NULL;
        }
        jstring name = (*env)->NewStringUTF(env, TICK_THREAD);
        (*env)->CallStaticVoidMethod(env, stubClass, onTickMethod, n, name);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionDescribe(env);
            (*env)->ExceptionClear(env);
        }
        (*env)->DeleteLocalRef(env, name);
        (*imageVM)->DetachCurrentThread(imageVM);
    }
    return NULL;
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_example_natives_inimage_InImageStub_startTicksNative(JNIEnv *env, jclass type, jint count, jint periodMs) {
    if (stubClass == NULL) {
        stubClass = (*env)->NewGlobalRef(env, type);
        onTickMethod = (*env)->GetStaticMethodID(env, stubClass, "onTick", "(ILjava/lang/String;)V");
    }
    if (onTickMethod == NULL) {
        return;
    }
    Ticks *ticks = malloc(sizeof(Ticks));
    ticks->count = count;
    ticks->periodMs = periodMs;
    pthread_t thread;
    pthread_create(&thread, NULL, runTicks, ticks);
    pthread_detach(thread);
}
