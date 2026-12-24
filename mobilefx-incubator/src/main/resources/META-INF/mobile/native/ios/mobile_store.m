// iOS natives of MobileStore, linked into the image. They show the review prompt (SKStoreReviewController) over the
// window scene in front. The store page is opened with openUrl of MobilePlatform.

#import <UIKit/UIKit.h>
#import <StoreKit/StoreKit.h>
#include "mobile_platform.h"

// Entry point of the image, passed by mobile_store_request_review
typedef void (*OnReviewed)(void *thread, long long request, char *error);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnReviewed onReviewed;

// Main thread. A NULL error means the request was handled
static void answer(long long request, const char *error) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onReviewed(thread, request, (char *) error);
    }
}

static UIWindowScene *activeScene(void) {
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if ([scene isKindOfClass:UIWindowScene.class] && scene.activationState == UISceneActivationStateForegroundActive) {
            return (UIWindowScene *) scene;
        }
    }
    return nil;
}

// The prompt needs iOS 14, which is older than the deployment target of the apps
int mobile_store_is_available(void) {
    return 1;
}

// Called by MobileStore.requestReview. The upcall always follows on the main thread
int mobile_store_request_review(long long request, OnReviewed reviewedUpcall) {
    onReviewed = reviewedUpcall;
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindowScene *scene = activeScene();
        if (scene == nil) {
            answer(request, "the review prompt is unavailable, the app has no scene in front");
            return;
        }
        // Deprecated since iOS 18. The replacement in StoreKit 2, AppStore.requestReview(in:), is only available in
        // Swift
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
        [SKStoreReviewController requestReviewInScene:scene];
#pragma clang diagnostic pop
        answer(request, NULL);
    });
    return 1;
}
