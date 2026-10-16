// Android natives of HostLibStub in the module's own library, which two VMs load: Dalvik
// (DalvikHostLibStub, System.loadLibrary) and the image (HostLibStub, System.load of the same
// file). The dalvik* state belongs to the first, the image* state to the second. Never use one
// VM's JNIEnv for the other.

#include <jni.h>
#include <pthread.h>
#include <stdlib.h>
#include <unistd.h>
#include <android/log.h>

#define LOG_TAG "mobile-example-natives-hostlib"
#define TICK_THREAD "hostlib-ticks"
#define LOG(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

static JavaVM *dalvikVM;
static jclass dalvikStubClass;
static jobject dalvikContext;

static JavaVM *imageVM;
static jclass imageStubClass;
static jmethodID onTickMethod;

// Either VM may call this when it loads the library, only Dalvik knows Android's classes
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    JNIEnv *env;
    if ((*vm)->GetEnv(vm, (void **) &env, JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }
    if ((*env)->FindClass(env, "android/content/Context") != NULL) {
        dalvikVM = vm;
        LOG("JNI_OnLoad from Dalvik, vm %p", vm);
    } else {
        (*env)->ExceptionClear(env);
        LOG("JNI_OnLoad from the image, vm %p", vm);
    }
    return JNI_VERSION_1_6;
}

/* Called from Dalvik */

JNIEXPORT void JNICALL Java_us_hebi_mobile_example_natives_hostlib_android_DalvikHostLibStub_nativeStart(
        JNIEnv *dalvikEnv, jclass type, jobject context) {
    dalvikStubClass = (*dalvikEnv)->NewGlobalRef(dalvikEnv, type);
    dalvikContext = (*dalvikEnv)->NewGlobalRef(dalvikEnv, context);
}

/* Called from the image */

JNIEXPORT jdouble JNICALL Java_us_hebi_mobile_example_natives_hostlib_HostLibStub_batteryLevelNative(JNIEnv *imageEnv, jclass type) {
    if (dalvikVM == NULL || dalvikContext == NULL) {
        LOG("no battery before DalvikHostLibStub.start");
        return -1;
    }
    JNIEnv *dalvikEnv;
    int attached = 0;
    if ((*dalvikVM)->GetEnv(dalvikVM, (void **) &dalvikEnv, JNI_VERSION_1_6) == JNI_EDETACHED) {
        if ((*dalvikVM)->AttachCurrentThread(dalvikVM, &dalvikEnv, NULL) != JNI_OK) {
            return -1;
        }
        attached = 1;
    }
    jdouble level = -1;
    jmethodID method = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikStubClass, "batteryLevel", "(Landroid/content/Context;)D");
    if (method != NULL) {
        level = (*dalvikEnv)->CallStaticDoubleMethod(dalvikEnv, dalvikStubClass, method, dalvikContext);
    }
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        (*dalvikEnv)->ExceptionDescribe(dalvikEnv);
        (*dalvikEnv)->ExceptionClear(dalvikEnv);
    }
    if (attached) {
        (*dalvikVM)->DetachCurrentThread(dalvikVM);
    }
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
        (*env)->CallStaticVoidMethod(env, imageStubClass, onTickMethod, n, name);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionDescribe(env);
            (*env)->ExceptionClear(env);
        }
        (*env)->DeleteLocalRef(env, name);
        (*imageVM)->DetachCurrentThread(imageVM);
    }
    return NULL;
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_example_natives_hostlib_HostLibStub_startTicksNative(JNIEnv *imageEnv, jclass type, jint count, jint periodMs) {
    if (imageStubClass == NULL) {
        // Not from JNI_OnLoad, which the image is not bound to call for a library it did not link
        (*imageEnv)->GetJavaVM(imageEnv, &imageVM);
        imageStubClass = (*imageEnv)->NewGlobalRef(imageEnv, type);
        onTickMethod = (*imageEnv)->GetStaticMethodID(imageEnv, imageStubClass, "onTick", "(ILjava/lang/String;)V");
        LOG("first call from the image, vm %p", imageVM);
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
