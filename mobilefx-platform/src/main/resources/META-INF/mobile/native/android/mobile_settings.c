// Android natives of MobileSettings, linked into the image. The SharedPreferences calls are Dalvik's
// (DalvikSettings in the dalvik directory), on the calling thread.

#include <jni.h>
#include "mobile_platform.h"

static jclass dalvikSettingsClass; // a global ref in Dalvik

// Dalvik's JNIEnv for a call of DalvikSettings.<method>, NULL if there is none
static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobile.settings.android.DalvikSettings", &dalvikSettingsClass, method, signature, id, attached);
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

// MobileSettings in the image calls these directly
int mobile_settings_kind(char *key) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("kind", "(Landroid/content/Context;Ljava/lang/String;)I", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jint kind = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return kind;
}

int mobile_settings_get_string(char *key, char *chars, int capacity) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("getString", "(Landroid/content/Context;Ljava/lang/String;)[B", &id, &attached);
    if (dalvikEnv == NULL) {
        return -1;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jbyteArray value = (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey);
    int length = copyBytes(dalvikEnv, value, chars, capacity);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return length;
}

int mobile_settings_get_boolean(char *key) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("getBoolean", "(Landroid/content/Context;Ljava/lang/String;)Z", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jboolean value = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return value;
}

long long mobile_settings_get_long(char *key) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("getLong", "(Landroid/content/Context;Ljava/lang/String;)J", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jlong value = (*dalvikEnv)->CallStaticLongMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return value;
}

double mobile_settings_get_double(char *key) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("getDouble", "(Landroid/content/Context;Ljava/lang/String;)D", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jdouble value = (*dalvikEnv)->CallStaticDoubleMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return value;
}

void mobile_settings_put_string(char *key, char *value) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("putString", "(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    jstring dalvikValue = mobile_platform_new_string(dalvikEnv, value);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey, dalvikValue);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikValue);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_settings_put_boolean(char *key, int value) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("putBoolean", "(Landroid/content/Context;Ljava/lang/String;Z)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey,
            (jboolean) (value != 0));
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_settings_put_long(char *key, long long value) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("putLong", "(Landroid/content/Context;Ljava/lang/String;J)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey, (jlong) value);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_settings_put_double(char *key, double value) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("putDouble", "(Landroid/content/Context;Ljava/lang/String;D)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey, (jdouble) value);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_settings_remove(char *key) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("remove", "(Landroid/content/Context;Ljava/lang/String;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikKey = mobile_platform_new_string(dalvikEnv, key);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context(), dalvikKey);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikKey);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_settings_clear(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("clear", "(Landroid/content/Context;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_settings_flush(void) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("flush", "(Landroid/content/Context;)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

int mobile_settings_keys(char *chars, int capacity) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = findDalvik("keys", "(Landroid/content/Context;)[B", &id, &attached);
    if (dalvikEnv == NULL) {
        return -1;
    }
    jbyteArray keys = (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, dalvikSettingsClass, id, mobile_platform_context());
    int length = copyBytes(dalvikEnv, keys, chars, capacity);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return length;
}
