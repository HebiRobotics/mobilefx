// Android natives of MobileStore, linked into the image. The store page is Dalvik's (DalvikStore in the dalvik
// directory), the review prompt is Play In-App Review's (DalvikStoreReview), which reports on Android's main thread.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry point of the image, which mobile_store_request_review hands over
typedef void (*OnReviewed)(void *thread, long long request, char *error);

// A code address in the image, valid for the process, so keeping it past the return is no pointer the caller owns
static OnReviewed onReviewed;

#define STORE_CLASS "us.hebi.mobile.store.android.DalvikStore"
#define REVIEW_CLASS "us.hebi.mobile.store.android.DalvikStoreReview"

static jclass dalvikStoreClass; // a global ref in Dalvik
static jclass dalvikReviewClass; // a global ref in Dalvik

// MobileStore.isAvailable in the image calls this directly
int mobile_store_is_available(void) {
    return mobile_platform_call_dalvik_boolean(STORE_CLASS, &dalvikStoreClass, "isAvailable", "(Landroid/content/Context;)Z",
            mobile_platform_context());
}

// MobileStore.openStoreListing in the image calls this directly
void mobile_store_open_listing(void) {
    mobile_platform_call_dalvik(STORE_CLASS, &dalvikStoreClass, "openListing", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// MobileStore.requestReview in the image calls this directly. 0 without Dalvik, the upcall follows otherwise
int mobile_store_request_review(long long request, OnReviewed reviewedUpcall) {
    onReviewed = reviewedUpcall;
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = mobile_platform_find_dalvik(REVIEW_CLASS, &dalvikReviewClass, "requestReview", "(J)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikReviewClass, id, (jlong) request);
    int asked = !(*dalvikEnv)->ExceptionCheck(dalvikEnv); // logged and cleared by the detach
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return asked;
}

// Called by Dalvik on Android's main thread, so env is Dalvik's. A NULL error is a handled request
JNIEXPORT void JNICALL Java_us_hebi_mobile_store_android_DalvikStoreReview_nativeReviewed(
        JNIEnv *env, jclass type, jlong request, jstring error) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *errorChars = mobile_platform_utf8_chars(env, error);
    onReviewed(thread, request, errorChars);
    free(errorChars);
}
