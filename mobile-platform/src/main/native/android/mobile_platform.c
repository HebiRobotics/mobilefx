// Android host side of mobile-platform, linked into the image's library. Dalvik loads that library
// (MobileHost.start), so the plain JNI_OnLoad and the Java_* functions here get Dalvik's VM.

#include <jni.h>
#include <pthread.h>
#include <stdio.h>
#include <unistd.h>
#include <android/log.h>
#include "mobile_platform.h"

// ELF's counterpart to a framework auto-link, lld adds -llog to the image's link
#pragma comment(lib, "log")

#define LOG_TAG "mobile-platform"

// Entry points of the image, whose header does not exist yet when this compiles
int graal_create_isolate(void *params, void **isolate, void **thread);
int graal_attach_thread(void *isolate, void **thread);
int graal_detach_thread(void *thread);
void mobile_platform_init(void *thread, char *tmp, char *files, char *cache, char *nativeLibDir);
void mobile_platform_app_state(void *thread, int state);
void mobile_platform_permission_result(void *thread, long long request, int granted);
void mobile_platform_device(void *thread, char *kind, char *model, char *os, char *version);
void mobile_platform_display(void *thread, int widthPixels, int heightPixels, double density, int landscape, int dark,
        int reducedMotion);

static JavaVM *dalvikVM;
static jobject context;
static jclass hostClass; // MobileHost

// Attach compatibility: the natives of Gluon Attach modules link against these two globals by name
jobject activity;
jclass activityClass;

// One isolate per process. Each thread that calls into it gets its handle on first use
static void *isolate;
static pthread_key_t attachedThread;
static __thread void *isolateThread;

// The image writes System.out/err to fds 1 and 2, which Android discards unless the host asks for them in logcat
static int logPipe[2];

static void *pumpLog(void *unused) {
    char line[1024];
    FILE *in = fdopen(logPipe[0], "r");
    while (fgets(line, sizeof(line), in) != NULL) {
        __android_log_write(ANDROID_LOG_INFO, LOG_TAG, line);
    }
    return NULL;
}

static void redirectOutput(void) {
    setvbuf(stdout, NULL, _IOLBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);
    pipe(logPipe);
    dup2(logPipe[1], 1);
    dup2(logPipe[1], 2);
    pthread_t thread;
    pthread_create(&thread, NULL, pumpLog, NULL);
    pthread_detach(thread);
}

static void detachThread(void *thread) {
    graal_detach_thread(thread);
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    dalvikVM = vm;
    pthread_key_create(&attachedThread, detachThread);
    return JNI_VERSION_1_6;
}

JNIEXPORT jlong JNICALL Java_us_hebi_graalvm_mobile_platform_android_MobileHost_nativeStart(
        JNIEnv *env, jclass type, jobject appContext, jstring tmp, jstring files, jstring cache, jstring nativeLibDir, jboolean logOutput) {
    context = (*env)->NewGlobalRef(env, appContext);
    hostClass = (*env)->NewGlobalRef(env, type);
    if (logOutput) {
        redirectOutput();
    }
    void *thread = NULL;
    int code = graal_create_isolate(NULL, &isolate, &thread);
    if (code != 0) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "graal_create_isolate failed with %d", code);
        return 0;
    }
    isolateThread = thread;
    const char *tmpChars = (*env)->GetStringUTFChars(env, tmp, NULL);
    const char *filesChars = (*env)->GetStringUTFChars(env, files, NULL);
    const char *cacheChars = (*env)->GetStringUTFChars(env, cache, NULL);
    const char *nativeLibDirChars = (*env)->GetStringUTFChars(env, nativeLibDir, NULL);
    mobile_platform_init(thread, (char *) tmpChars, (char *) filesChars, (char *) cacheChars, (char *) nativeLibDirChars);
    (*env)->ReleaseStringUTFChars(env, tmp, tmpChars);
    (*env)->ReleaseStringUTFChars(env, files, filesChars);
    (*env)->ReleaseStringUTFChars(env, cache, cacheChars);
    (*env)->ReleaseStringUTFChars(env, nativeLibDir, nativeLibDirChars);
    return (jlong) thread;
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_android_MobileHost_nativeAppState(
        JNIEnv *env, jclass type, jint state) {
    mobile_platform_app_state(mobile_platform_thread(), state);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_android_MobileHost_nativeActivity(
        JNIEnv *env, jclass type, jobject current) {
    jobject previous = activity;
    jclass previousClass = activityClass;
    activity = current == NULL ? NULL : (*env)->NewGlobalRef(env, current);
    activityClass = current == NULL ? NULL : (*env)->NewGlobalRef(env, (*env)->GetObjectClass(env, current));
    if (previous != NULL) {
        (*env)->DeleteGlobalRef(env, previous);
        (*env)->DeleteGlobalRef(env, previousClass);
    }
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_android_MobileHost_nativePermissionResult(
        JNIEnv *env, jclass type, jlong request, jboolean granted) {
    mobile_platform_permission_result(mobile_platform_thread(), request, granted);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_android_MobileHost_nativeDevice(
        JNIEnv *env, jclass type, jstring kind, jstring model, jstring os, jstring version) {
    const char *kindChars = (*env)->GetStringUTFChars(env, kind, NULL);
    const char *modelChars = (*env)->GetStringUTFChars(env, model, NULL);
    const char *osChars = (*env)->GetStringUTFChars(env, os, NULL);
    const char *versionChars = (*env)->GetStringUTFChars(env, version, NULL);
    mobile_platform_device(mobile_platform_thread(), (char *) kindChars, (char *) modelChars, (char *) osChars, (char *) versionChars);
    (*env)->ReleaseStringUTFChars(env, kind, kindChars);
    (*env)->ReleaseStringUTFChars(env, model, modelChars);
    (*env)->ReleaseStringUTFChars(env, os, osChars);
    (*env)->ReleaseStringUTFChars(env, version, versionChars);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_platform_android_MobileHost_nativeDisplay(
        JNIEnv *env, jclass type, jint widthPixels, jint heightPixels, jdouble density, jboolean landscape, jboolean dark,
        jboolean reducedMotion) {
    mobile_platform_display(mobile_platform_thread(), widthPixels, heightPixels, density, landscape, dark, reducedMotion);
}

// MobilePlatform.requestPermissions in the image calls this directly. The return value is
// MobileHost.requestPermissions', -1 also when Dalvik could not be reached
int mobile_platform_request_permissions(char **names, int count, long long request) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return -1;
    }
    int state = -1;
    jobjectArray permissions = (*env)->NewObjectArray(env, count, (*env)->FindClass(env, "java/lang/String"), NULL);
    for (int i = 0; i < count; i++) {
        jstring name = (*env)->NewStringUTF(env, names[i]);
        (*env)->SetObjectArrayElement(env, permissions, i, name);
        (*env)->DeleteLocalRef(env, name);
    }
    jmethodID method = (*env)->GetStaticMethodID(env, hostClass, "requestPermissions", "([Ljava/lang/String;J)I");
    if (method != NULL) {
        state = (*env)->CallStaticIntMethod(env, hostClass, method, permissions, (jlong) request);
    }
    mobile_platform_detach_dalvik(env, attached);
    return state;
}

/* For the other archives in the image */

JavaVM *mobile_platform_dalvik_vm(void) {
    return dalvikVM;
}

jobject mobile_platform_context(void) {
    return context;
}

jobject mobile_platform_activity(void) {
    return activity;
}

void *mobile_platform_thread(void) {
    if (isolateThread == NULL) {
        void *thread = NULL;
        if (isolate == NULL || graal_attach_thread(isolate, &thread) != 0) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to the image");
            return NULL;
        }
        isolateThread = thread;
        pthread_setspecific(attachedThread, thread);
    }
    return isolateThread;
}

JNIEnv *mobile_platform_attach_dalvik(int *attached) {
    JNIEnv *env;
    *attached = 0;
    if ((*dalvikVM)->GetEnv(dalvikVM, (void **) &env, JNI_VERSION_1_6) == JNI_EDETACHED) {
        if ((*dalvikVM)->AttachCurrentThread(dalvikVM, &env, NULL) != JNI_OK) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to Dalvik");
            return NULL;
        }
        *attached = 1;
    }
    return env;
}

void mobile_platform_detach_dalvik(JNIEnv *env, int attached) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
    if (attached) {
        (*dalvikVM)->DetachCurrentThread(dalvikVM);
    }
}

jclass mobile_platform_load_dalvik_class(const char *className) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return NULL;
    }
    jclass contextClass = (*env)->GetObjectClass(env, context);
    jmethodID getClassLoader = (*env)->GetMethodID(env, contextClass, "getClassLoader", "()Ljava/lang/ClassLoader;");
    jobject loader = (*env)->CallObjectMethod(env, context, getClassLoader);
    jclass loaderClass = (*env)->FindClass(env, "java/lang/ClassLoader");
    jmethodID loadClass = (*env)->GetMethodID(env, loaderClass, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    jstring name = (*env)->NewStringUTF(env, className);
    jobject loaded = (*env)->CallObjectMethod(env, loader, loadClass, name);
    jclass result = (*env)->ExceptionCheck(env) ? NULL : (*env)->NewGlobalRef(env, loaded);
    mobile_platform_detach_dalvik(env, attached);
    return result;
}

/* Attach compatibility: the functions that the natives of Gluon Attach modules link against */

JavaVM *substrateGetAndroidVM(void) {
    return dalvikVM;
}

jobject substrateGetActivity(void) {
    return activity;
}

// Substrate's MainActivity, here the class of whichever Activity is current
jclass substrateGetActivityClass(void) {
    return activityClass;
}

// Substrate's PermissionRequestActivity, whose methods RequestActivity does not have
jclass substrateGetPermissionActivityClass(void) {
    return NULL;
}
