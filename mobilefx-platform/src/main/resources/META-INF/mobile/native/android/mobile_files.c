// Android natives of MobileFiles, linked into the image. The share sheet, the document and photo
// pickers and the provider behind a share are Dalvik's (DalvikFiles in the dalvik directory), which reports the
// picked copies on Android's main thread.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, which mobile_files_pick and mobile_files_pick_photos hand over
typedef void (*OnPicked)(void *thread, long long request, char *path);
typedef void (*OnPickDone)(void *thread, long long request);

// Code addresses in the image, valid for the process, so keeping them past the return is no pointer the caller owns
static OnPicked onPicked;
static OnPickDone onPickDone;

static jclass dalvikFilesClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikFiles.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.files.android.DalvikFiles", &dalvikFilesClass, method, signature, id, attached);
}

// Strings have to live in the VM that reads them. The caller deletes the array
static jobjectArray toDalvikArray(JNIEnv *dalvikEnv, char **strings, int count) {
    jclass stringClass = (*dalvikEnv)->FindClass(dalvikEnv, "java/lang/String");
    jobjectArray result = (*dalvikEnv)->NewObjectArray(dalvikEnv, count, stringClass, NULL);
    for (int i = 0; i < count; i++) {
        jstring dalvikString = mobile_platform_new_string(dalvikEnv, strings[i]);
        (*dalvikEnv)->SetObjectArrayElement(dalvikEnv, result, i, dalvikString);
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikString);
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, stringClass);
    return result;
}

// MobileFiles.isAvailable in the image calls this directly
int mobile_files_is_available(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("isAvailable", "(Landroid/content/Context;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikFilesClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

// MobileFiles.shareFiles in the image calls this directly
void mobile_files_share(char **paths, int count, char *subject) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("share", "([Ljava/lang/String;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jobjectArray dalvikPaths = toDalvikArray(dalvikEnv, paths, count);
    jstring dalvikSubject = mobile_platform_new_string(dalvikEnv, subject);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikFilesClass, id, dalvikPaths, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikPaths);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MobileFiles.shareText in the image calls this directly
void mobile_files_share_text(char *text, char *subject) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("shareText", "(Ljava/lang/String;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikText = mobile_platform_new_string(dalvikEnv, text);
    jstring dalvikSubject = mobile_platform_new_string(dalvikEnv, subject);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikFilesClass, id, dalvikText, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikSubject);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikText);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MobileFiles.pickFiles in the image calls this directly
int mobile_files_pick(char *directory, char **extensions, int count, long long request,
        OnPicked pickedUpcall, OnPickDone pickDoneUpcall) {
    onPicked = pickedUpcall;
    onPickDone = pickDoneUpcall;
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("pick", "(Landroid/content/Context;Ljava/lang/String;[Ljava/lang/String;J)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikDirectory = mobile_platform_new_string(dalvikEnv, directory);
    jobjectArray dalvikExtensions = toDalvikArray(dalvikEnv, extensions, count);
    jboolean shown = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikFilesClass, id, mobile_platform_context(),
            dalvikDirectory, dalvikExtensions, (jlong) request);
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        shown = JNI_FALSE; // logged and cleared by the detach
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikExtensions);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikDirectory);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return shown;
}

// MobileFiles.pickPhotos in the image calls this directly
int mobile_files_pick_photos(char *directory, int maxCount, long long request,
        OnPicked pickedUpcall, OnPickDone pickDoneUpcall) {
    onPicked = pickedUpcall;
    onPickDone = pickDoneUpcall;
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("pickPhotos", "(Landroid/content/Context;Ljava/lang/String;IJ)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikDirectory = mobile_platform_new_string(dalvikEnv, directory);
    jboolean shown = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikFilesClass, id, mobile_platform_context(),
            dalvikDirectory, (jint) maxCount, (jlong) request);
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        shown = JNI_FALSE; // logged and cleared by the detach
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikDirectory);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return shown;
}

// Called by Dalvik on Android's main thread, so env is Dalvik's
JNIEXPORT void JNICALL Java_us_hebi_mobile_files_android_DalvikFiles_nativePicked(
        JNIEnv *env, jclass type, jlong request, jstring path) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *pathChars = mobile_platform_utf8_chars(env, path);
    onPicked(thread, request, pathChars);
    free(pathChars);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_files_android_DalvikFiles_nativePickDone(
        JNIEnv *env, jclass type, jlong request) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onPickDone(thread, request);
}
