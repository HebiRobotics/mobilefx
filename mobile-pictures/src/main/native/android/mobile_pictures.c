// Android natives of MobilePictures, linked into the image. The camera for a picture and the
// provider it writes through are Dalvik's (DalvikPictures in the dalvik directory), which reports
// the picture on Android's main thread.

#include <jni.h>
#include <android/log.h>
#include "mobile_platform.h"

#define LOG_TAG "mobile-pictures"

static JavaVM *imageVM;
static jclass picturesClass; // MobilePictures, a global ref in the image
static jmethodID onPictureMethod;
static jclass dalvikPicturesClass; // a global ref in Dalvik

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178), which
// wants at least 1.8 back, and the NDK's jni.h does not define that
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_pictures(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return 0x00010008;
}

// Dalvik's JNIEnv for a call of DalvikPictures.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikPicturesClass == NULL) {
        dalvikPicturesClass = mobile_platform_load_dalvik_class("us.hebi.graalvm.mobile.pictures.android.DalvikPictures");
    }
    JNIEnv *dalvikEnv = dalvikPicturesClass == NULL ? NULL : mobile_platform_attach_dalvik(attached);
    if (dalvikEnv == NULL) {
        return NULL;
    }
    *id = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, dalvikPicturesClass, method, signature);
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

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_pictures_MobilePictures_canTakePictureNative(JNIEnv *env, jclass type) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("canTakePicture", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return JNI_FALSE;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikPicturesClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_pictures_MobilePictures_takePictureNative(
        JNIEnv *env, jclass type, jstring path, jlong request) {
    if (picturesClass == NULL) {
        onPictureMethod = (*env)->GetStaticMethodID(env, type, "onPicture", "(JLjava/lang/String;)V");
        if (onPictureMethod == NULL) {
            return JNI_FALSE; // with the image's exception pending
        }
        picturesClass = (*env)->NewGlobalRef(env, type);
    }
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("takePicture", "(Landroid/content/Context;Ljava/lang/String;J)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return JNI_FALSE;
    }
    jstring dalvikPath = toDalvik(env, dalvikEnv, path);
    jboolean shown = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikPicturesClass, id, mobile_platform_context(),
            dalvikPath, request);
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        shown = JNI_FALSE; // logged and cleared by the detach
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPath);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return shown;
}

// The image's JNIEnv on Android's main thread, which stays attached: a detach would take it from
// every other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_6) != JNI_OK) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to the image for a picture");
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

// Called by Dalvik on Android's main thread, so env is Dalvik's. The path is NULL without a picture
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_pictures_android_DalvikPictures_nativePicture(
        JNIEnv *env, jclass type, jlong request, jstring path) {
    JNIEnv *image = imageEnv();
    if (image == NULL) {
        return;
    }
    jstring imagePath = NULL;
    if (path != NULL) {
        const char *chars = (*env)->GetStringUTFChars(env, path, NULL);
        imagePath = (*image)->NewStringUTF(image, chars);
        (*env)->ReleaseStringUTFChars(env, path, chars);
    }
    (*image)->CallStaticVoidMethod(image, picturesClass, onPictureMethod, request, imagePath);
    clearException(image);
    if (imagePath != NULL) {
        (*image)->DeleteLocalRef(image, imagePath);
    }
}
