// Android natives of MobileNotifications, linked into the image. The alarms, the store, and the notifications are
// handled in Dalvik (DalvikNotifications.java), and MobileHost passes on the taps.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, passed by the calls below
typedef void (*OnScheduled)(void *thread, long long request, char *error);
typedef void (*OnPending)(void *thread, long long request, char *records);
typedef void (*OnTap)(void *thread, char *id, char *payload);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnTap onTap;

#define NOTIFICATIONS_CLASS "us.hebi.mobile.notifications.android.DalvikNotifications"

static jclass dalvikNotificationsClass; // a global ref in Dalvik

// Called by MobileNotifications on any of its threads
int mobile_notifications_needs_permission(void) {
    return mobile_platform_call_dalvik_boolean(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "needsPermission", "()Z");
}

int mobile_notifications_is_enabled(void) {
    return mobile_platform_call_dalvik_boolean(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "isEnabled",
            "(Landroid/content/Context;)Z", mobile_platform_context());
}

int mobile_notifications_can_schedule_exact(void) {
    return mobile_platform_call_dalvik_boolean(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "canScheduleExact",
            "(Landroid/content/Context;)Z", mobile_platform_context());
}

void mobile_notifications_open_exact_alarm_settings(void) {
    mobile_platform_call_dalvik(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "openExactAlarmSettings",
            "(Landroid/content/Context;)V", mobile_platform_context());
}

void mobile_notifications_create_channel(const char *id, const char *name, int importance) {
    mobile_platform_call_dalvik(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "createChannel",
            "(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;I)V", mobile_platform_context(), id, name,
            (jint) importance);
}

void mobile_notifications_cancel(const char *id) {
    mobile_platform_call_dalvik(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "cancel",
            "(Landroid/content/Context;Ljava/lang/String;)V", mobile_platform_context(), id);
}

void mobile_notifications_cancel_all(void) {
    mobile_platform_call_dalvik(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "cancelAll",
            "(Landroid/content/Context;)V", mobile_platform_context());
}

// Calls a static method of DalvikNotifications that takes the Context and an optional string. Returns the string as
// standard UTF-8 that the caller has to free, or NULL for null. *failed is 1 without Dalvik or after an exception
static char *callForString(const char *method, const char *signature, const char *argument, int *failed) {
    int attached;
    jmethodID id;
    *failed = 1;
    JNIEnv *dalvikEnv = mobile_platform_find_dalvik(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, method, signature,
            &id, &attached);
    if (dalvikEnv == NULL) {
        return NULL;
    }
    jstring argumentString = argument == NULL ? NULL : mobile_platform_new_string(dalvikEnv, argument);
    jstring result = argument == NULL
            ? (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, dalvikNotificationsClass, id, mobile_platform_context())
            : (*dalvikEnv)->CallStaticObjectMethod(dalvikEnv, dalvikNotificationsClass, id, mobile_platform_context(),
                    argumentString);
    char *chars = NULL;
    if (!(*dalvikEnv)->ExceptionCheck(dalvikEnv)) { // otherwise the detach logs and clears it
        *failed = 0;
        chars = mobile_platform_utf8_chars(dalvikEnv, result);
    }
    if (result != NULL) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, result);
    }
    if (argumentString != NULL) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, argumentString);
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return chars;
}

// Calls the upcall on the calling thread before this returns
void mobile_notifications_schedule(long long request, const char *record, OnScheduled onScheduled) {
    int failed;
    char *error = callForString("schedule", "(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;", record,
            &failed);
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onScheduled(thread, request, failed ? (char *) "Android could not schedule the notification" : error);
    }
    free(error);
}

// Calls the upcall on the calling thread before this returns. The records are NULL if Android failed
void mobile_notifications_pending(long long request, OnPending onPending) {
    int failed;
    char *records = callForString("getPendingRecords", "(Landroid/content/Context;)Ljava/lang/String;", NULL, &failed);
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onPending(thread, request, failed ? NULL : records);
    }
    free(records);
}

// The taps kept by MobileHost are passed to the upcall before this returns
void mobile_notifications_listen_for_taps(OnTap tapUpcall) {
    onTap = tapUpcall;
    mobile_platform_call_dalvik(NOTIFICATIONS_CLASS, &dalvikNotificationsClass, "listenForTaps",
            "(Landroid/content/Context;)V", mobile_platform_context());
}

// Called by Dalvik on the main thread, or on the thread of the image inside listenForTaps, so env belongs to Dalvik
JNIEXPORT void JNICALL Java_us_hebi_mobile_notifications_android_DalvikNotifications_nativeTapped(JNIEnv *env,
        jclass type, jstring id, jstring payload) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *idChars = mobile_platform_utf8_chars(env, id);
    char *payloadChars = mobile_platform_utf8_chars(env, payload);
    onTap(thread, idChars, payloadChars);
    free(idChars);
    free(payloadChars);
}
