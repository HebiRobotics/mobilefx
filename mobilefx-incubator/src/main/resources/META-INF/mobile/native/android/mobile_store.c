// Android natives of MobileStore, linked into the image. The store page is handled in Dalvik (DalvikStore.java). The
// review prompt uses Play In-App Review (DalvikStoreReview.java), which reports on the main thread.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry point of the image, passed by mobile_store_request_review
typedef void (*OnReviewed)(void *thread, long long request, char *error);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnReviewed onReviewed;

#define STORE_CLASS "us.hebi.mobile.store.android.DalvikStore"
#define REVIEW_CLASS "us.hebi.mobile.store.android.DalvikStoreReview"

static jclass dalvikStoreClass; // a global ref in Dalvik
static jclass dalvikReviewClass; // a global ref in Dalvik

// Called by MobileStore.isAvailable
int mobile_store_is_available(void) {
    return mobile_platform_call_dalvik_boolean(STORE_CLASS, &dalvikStoreClass, "isAvailable", "(Landroid/content/Context;)Z",
            mobile_platform_context());
}

// Called by MobileStore.openStoreListing
void mobile_store_open_listing(void) {
    mobile_platform_call_dalvik(STORE_CLASS, &dalvikStoreClass, "openListing", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// Called by MobileStore.requestReview. Returns 0 if the system was not asked. Otherwise the upcall follows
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

// Called by Dalvik on the main thread, so env belongs to Dalvik. A NULL error means that the request was handled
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
