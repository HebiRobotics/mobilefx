// Android natives of MobileSecureStorage, linked into the image. The Keystore and SharedPreferences
// calls are Dalvik's (DalvikSecureStorage in the dalvik directory), on the calling thread.

#include <jni.h>
#include "mobile_platform.h"

static jclass dalvikSecureStorageClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikSecureStorage.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.securestorage.android.DalvikSecureStorage", &dalvikSecureStorageClass,
            method, signature, id, attached);
}

// Copies up to capacity bytes and deletes the array. Its length, -1 for NULL
static int copyBytes(JNIEnv *dalvikEnv, jbyteArray array, char *bytes, int capacity) {
    if (array == NULL) {
        return -1;
    }
    jsize length = (*dalvikEnv)->GetArrayLength(dalvikEnv, array);
    (*dalvikEnv)->GetByteArrayRegion(dalvikEnv, array, 0, length < capacity ? length : capacity, (jbyte *) bytes);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, array);
    return length;
}

// MobileSecureStorage in the image calls these directly
int mobile_secure_storage_get(char *key, char *bytes, int capacity) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("get", "(Landroid/content/Context;Ljava/lang/String;)[B", &id, &attached);
    if (dalvikEnv == NULL) {
        return -1;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jbyteArray value = (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, dalvikSecureStorageClass, id, mobile_platform_context(),
            dalvikKey);
    int length = copyBytes(dalvikEnv, value, bytes, capacity);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return length;
}

int mobile_secure_storage_put(char *key, char *bytes, int length) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("put", "(Landroid/content/Context;Ljava/lang/String;[B)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jbyteArray dalvikValue = (*dalvikEnv)->NewByteArray(dalvikEnv, length);
    (*dalvikEnv)->SetByteArrayRegion(dalvikEnv, dalvikValue, 0, length, (const jbyte *) bytes);
    jboolean kept = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikSecureStorageClass, id, mobile_platform_context(),
            dalvikKey, dalvikValue);
    if ((*dalvikEnv)->ExceptionCheck(dalvikEnv)) {
        kept = JNI_FALSE; // logged and cleared by the detach
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikValue);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return kept;
}

void mobile_secure_storage_remove(char *key) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("remove", "(Landroid/content/Context;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSecureStorageClass, id, mobile_platform_context(), dalvikKey);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_secure_storage_clear(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("clear", "(Landroid/content/Context;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSecureStorageClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

int mobile_secure_storage_keys(char *chars, int capacity) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("keys", "(Landroid/content/Context;)[B", &id, &attached);
    if (dalvikEnv == NULL) {
        return -1;
    }
    jbyteArray keys = (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, dalvikSecureStorageClass, id, mobile_platform_context());
    int length = copyBytes(dalvikEnv, keys, chars, capacity);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return length;
}
