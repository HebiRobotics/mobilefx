// Android natives of MobilePictures, linked into the image. The camera for a picture and the
// provider it writes through are Dalvik's (DalvikPictures in the dalvik directory), which reports
// the picture on Android's main thread.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry point of the image, which mobile_pictures_take_picture hands over
typedef void (*OnPicture)(void *thread, long long request, char *path);

// A code address in the image, valid for the process, so keeping it past the return is no pointer the caller owns
static OnPicture onPicture;

static jclass dalvikPicturesClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikPictures.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.pictures.android.DalvikPictures", &dalvikPicturesClass, method, signature, id, attached);
}

// MobilePictures.isAvailable in the image calls this directly
int mobile_pictures_is_available(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("isAvailable", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikPicturesClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// MobilePictures.checkPermission and requestPermission in the image call this directly
int mobile_pictures_requests_camera(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("requestsCamera", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikPicturesClass, id, mobile_platform_context());
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        result = JNI_FALSE; // logged and cleared by the detach
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// MobilePictures.takePicture in the image calls this directly
int mobile_pictures_take_picture(char *path, long long request, OnPicture pictureUpcall) {
    onPicture = pictureUpcall;
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("takePicture", "(Landroid/content/Context;Ljava/lang/String;J)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikPath = mobile_platform_new_string(dalvikEnv, path);
    jboolean shown = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikPicturesClass, id, mobile_platform_context(),
            dalvikPath, (jlong) request);
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        shown = JNI_FALSE; // logged and cleared by the detach
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPath);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return shown;
}

// Called by Dalvik on Android's main thread, so env is Dalvik's. The path is NULL without a picture
JNIEXPORT void JNICALL Java_us_hebi_mobile_pictures_android_DalvikPictures_nativePicture(
        JNIEnv *env, jclass type, jlong request, jstring path) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *pathChars = mobile_platform_utf8_chars(env, path);
    onPicture(thread, request, pathChars);
    free(pathChars);
}
