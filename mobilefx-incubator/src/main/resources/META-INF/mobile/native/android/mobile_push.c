// Android natives of MobilePush, linked into the image. Firebase Cloud Messaging is handled in Dalvik
// (DalvikPush.java), which is only included in apps that register. MobileHost passes on the taps.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobile_push_listen
typedef void (*OnToken)(void *thread, char *token, char *error);
typedef void (*OnMessage)(void *thread, char *record, int tapped, int foreground);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnToken onToken;
static OnMessage onMessage;

#define PUSH_CLASS "us.hebi.mobile.notifications.android.DalvikPush"

static jclass dalvikPushClass; // a global ref in Dalvik

// Called by MobilePush on any of its threads. False without DalvikPush
int mobile_push_is_available(void) {
    return mobile_platform_call_dalvik_boolean(PUSH_CLASS, &dalvikPushClass, "isAvailable",
            "(Landroid/content/Context;)Z", mobile_platform_context());
}

// The token arrives in the upcall of mobile_push_listen, which MobilePush calls before this
void mobile_push_register_firebase(const char *applicationId, const char *apiKey, const char *projectId,
        const char *senderId) {
    mobile_platform_call_dalvik(PUSH_CLASS, &dalvikPushClass, "register",
            "(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V",
            mobile_platform_context(), applicationId, apiKey, projectId, senderId);
}

void mobile_push_unregister(void) {
    mobile_platform_call_dalvik(PUSH_CLASS, &dalvikPushClass, "unregister", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// The messages kept by DalvikPush and the taps kept by MobileHost are passed to the upcall before this returns
void mobile_push_listen(OnToken tokenUpcall, OnMessage messageUpcall) {
    onToken = tokenUpcall;
    onMessage = messageUpcall;
    mobile_platform_call_dalvik(PUSH_CLASS, &dalvikPushClass, "listen", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// Called by Dalvik on a thread of Firebase, or on the thread of the image inside register, so env belongs to Dalvik
JNIEXPORT void JNICALL Java_us_hebi_mobile_notifications_android_DalvikPush_nativeToken(JNIEnv *env, jclass type,
        jstring token, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL || onToken == NULL) {
        return;
    }
    char *tokenChars = mobile_platform_utf8_chars(env, token);
    char *errorChars = mobile_platform_utf8_chars(env, error);
    onToken(thread, tokenChars, errorChars);
    free(tokenChars);
    free(errorChars);
}

// Called by Dalvik on a thread of Firebase, on the main thread for a tap, or on the thread of the image inside listen
JNIEXPORT void JNICALL Java_us_hebi_mobile_notifications_android_DalvikPush_nativeMessage(JNIEnv *env, jclass type,
        jstring record, jboolean tapped, jboolean foreground) {
    void *thread = mobile_platform_thread();
    if (thread == NULL || onMessage == NULL) {
        return;
    }
    char *recordChars = mobile_platform_utf8_chars(env, record);
    onMessage(thread, recordChars, tapped ? 1 : 0, foreground ? 1 : 0);
    free(recordChars);
}
