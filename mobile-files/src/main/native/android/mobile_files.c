// Android natives of MobileFiles, linked into the image. The share sheet, the document picker and
// the provider behind a share are Dalvik's (DalvikFiles in the dalvik directory), which reports the
// picked copies on Android's main thread.

#include <jni.h>
#include <android/log.h>
#include "mobile_platform.h"

#define LOG_TAG "mobile-files"

static JavaVM *imageVM;
static jclass filesClass; // MobileFiles, a global ref in the image
static jmethodID onPickedMethod;
static jmethodID onPickDoneMethod;
static jclass dalvikFilesClass; // a global ref in Dalvik

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178), which
// wants at least 1.8 back, and the NDK's jni.h does not define that
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_files(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return 0x00010008;
}

// Dalvik's JNIEnv for a call of DalvikFiles.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikFilesClass == NULL) {
        dalvikFilesClass = mobile_platform_load_dalvik_class("us.hebi.graalvm.mobile.files.android.DalvikFiles");
    }
    JNIEnv *dalvikEnv = dalvikFilesClass == NULL ? NULL : mobile_platform_attach_dalvik(attached);
    if (dalvikEnv == NULL) {
        return NULL;
    }
    *id = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikFilesClass, method, signature);
    if (*id == NULL) {
        mobile_platform_detach_dalvik(dalvikEnv, *attached);
        return NULL;
    }
    return dalvikEnv;
}

// Strings have to live in the VM that reads them
static jstring toDalvik(JNIEnv *env, JNIEnv *dalvikEnv, jstring string) {
    const char *chars = (*env)->GetStringUTFChars(env, string, NULL);
    jstring result = (*dalvikEnv)->NewStringUTF(dalvikEnv, chars);
    (*env)->ReleaseStringUTFChars(env, string, chars);
    return result;
}

static jobjectArray toDalvikArray(JNIEnv *env, JNIEnv *dalvikEnv, jobjectArray strings) {
    jsize count = (*env)->GetArrayLength(env, strings);
    jclass stringClass = (*dalvikEnv)->FindClass(dalvikEnv, "java/lang/String");
    jobjectArray result = (*dalvikEnv)->NewObjectArray(dalvikEnv, count, stringClass, NULL);
    for (jsize i = 0; i < count; i++) {
        jstring string = (*env)->GetObjectArrayElement(env, strings, i);
        jstring dalvikString = toDalvik(env, dalvikEnv, string);
        (*dalvikEnv)->SetObjectArrayElement(dalvikEnv, result, i, dalvikString);
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikString);
        (*env)->DeleteLocalRef(env, string);
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, stringClass);
    return result;
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_isAvailableNative(JNIEnv *env, jclass type) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("isAvailable", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return JNI_FALSE;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikFilesClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// Without an activity the app is in the background, where Android 10 lets it start none
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_shareNative(
        JNIEnv *env, jclass type, jobjectArray paths, jstring subject) {
    jobject activity = mobile_platform_activity();
    if (activity == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "no activity to share from");
        return;
    }
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("share", "(Landroid/app/Activity;[Ljava/lang/String;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jobjectArray dalvikPaths = toDalvikArray(env, dalvikEnv, paths);
    jstring dalvikSubject = toDalvik(env, dalvikEnv, subject);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikFilesClass, id, activity, dalvikPaths, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPaths);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_shareTextNative(
        JNIEnv *env, jclass type, jstring text, jstring subject) {
    jobject activity = mobile_platform_activity();
    if (activity == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "no activity to share from");
        return;
    }
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("shareText", "(Landroid/app/Activity;Ljava/lang/String;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikText = toDalvik(env, dalvikEnv, text);
    jstring dalvikSubject = toDalvik(env, dalvikEnv, subject);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikFilesClass, id, activity, dalvikText, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikText);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_pickNative(
        JNIEnv *env, jclass type, jstring directory, jobjectArray extensions, jlong request) {
    if (filesClass == NULL) {
        onPickedMethod = (*env)->GetStaticMethodID(env, type, "onPicked", "(JLjava/lang/String;)V");
        onPickDoneMethod = onPickedMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onPickDone", "(J)V");
        if (onPickDoneMethod == NULL) {
            return JNI_FALSE; // with the image's exception pending
        }
        filesClass = (*env)->NewGlobalRef(env, type);
    }
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("pick", "(Landroid/content/Context;Ljava/lang/String;[Ljava/lang/String;J)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return JNI_FALSE;
    }
    jstring dalvikDirectory = toDalvik(env, dalvikEnv, directory);
    jobjectArray dalvikExtensions = toDalvikArray(env, dalvikEnv, extensions);
    jboolean shown = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikFilesClass, id, mobile_platform_context(),
            dalvikDirectory, dalvikExtensions, request);
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        shown = JNI_FALSE; // logged and cleared by the detach
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikExtensions);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikDirectory);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return shown;
}

// The image's JNIEnv on Android's main thread, which stays attached: a detach would take it from
// every other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_6) != JNI_OK) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to the image for a pick");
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

// Called by Dalvik on Android's main thread, so env is Dalvik's
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_files_android_DalvikFiles_nativePicked(
        JNIEnv *env, jclass type, jlong request, jstring path) {
    JNIEnv *image = imageEnv();
    if (image == NULL) {
        return;
    }
    const char *chars = (*env)->GetStringUTFChars(env, path, NULL);
    jstring imagePath = (*image)->NewStringUTF(image, chars);
    (*env)->ReleaseStringUTFChars(env, path, chars);
    (*image)->CallStaticVoidMethod(image, filesClass, onPickedMethod, request, imagePath);
    clearException(image);
    (*image)->DeleteLocalRef(image, imagePath);
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_files_android_DalvikFiles_nativePickDone(
        JNIEnv *env, jclass type, jlong request) {
    JNIEnv *image = imageEnv();
    if (image == NULL) {
        return;
    }
    (*image)->CallStaticVoidMethod(image, filesClass, onPickDoneMethod, request);
    clearException(image);
}
