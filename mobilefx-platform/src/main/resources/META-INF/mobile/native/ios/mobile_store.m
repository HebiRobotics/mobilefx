// iOS natives of MobileStore, linked into the image: the review prompt (SKStoreReviewController) over the
// window scene in front, asked on the main thread. The store page goes through mobile_platform's openUrl.

#import <UIKit/UIKit.h>
#import <StoreKit/StoreKit.h>
#include "mobile_platform.h"

// Entry point of the image, which mobile_store_request_review hands over
typedef void (*OnReviewed)(void *thread, long long request, char *error);

// A code address in the image, valid for the process, so keeping it past the return is no pointer the caller owns
static OnReviewed onReviewed;

// Main thread, a NULL error is a handled request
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

// The prompt needs iOS 14, below the deployment target of the apps
int mobile_store_is_available(void) {
    return 1;
}

// MobileStore.requestReview in the image calls this directly, the upcall always follows on the main thread
int mobile_store_request_review(long long request, OnReviewed reviewedUpcall) {
    onReviewed = reviewedUpcall;
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindowScene *scene = activeScene();
        if (scene == nil) {
            answer(request, "the review prompt is unavailable, the app has no scene in front");
            return;
        }
        // Deprecated since iOS 18 for StoreKit 2's AppStore.requestReview(in:), which is Swift only
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
        [SKStoreReviewController requestReviewInScene:scene];
#pragma clang diagnostic pop
        answer(request, NULL);
    });
    return 1;
}
