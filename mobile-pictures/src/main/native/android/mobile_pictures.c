// Android natives of MobilePictures, linked into the image. The camera for a picture and the
// provider it writes through are Dalvik's (DalvikPictures in the dalvik directory), which reports
// the picture on Android's main thread.

#include <jni.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_pictures_on_picture(void *thread, long long request, char *path);

static jclass dalvikPicturesClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikPictures.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    if (dalvikPicturesClass == NULL) {
        dalvikPicturesClass = mobile_platform_load_dalvik_class("us.hebi.mobile.pictures.android.DalvikPictures");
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

// MobilePictures.takePicture in the image calls this directly
int mobile_pictures_take_picture(char *path, long long request) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("takePicture", "(Landroid/content/Context;Ljava/lang/String;J)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikPath = (*dalvikEnv)->NewStringUTF(dalvikEnv, path);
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
    const char *pathChars = path == NULL ? NULL : (*env)->GetStringUTFChars(env, path, NULL);
    mobile_pictures_on_picture(thread, request, (char *) pathChars);
    if (pathChars != NULL) {
        (*env)->ReleaseStringUTFChars(env, path, pathChars);
    }
}
