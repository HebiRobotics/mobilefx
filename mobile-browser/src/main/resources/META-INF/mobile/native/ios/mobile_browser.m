// iOS natives of MobileBrowser, linked into the image: SFSafariViewController, presented on the main
// thread from the view controller in front. Its delegate calls back into the image.

#import <UIKit/UIKit.h>
#import <SafariServices/SafariServices.h>
#include "mobile_platform.h"

// Entry point of the image, whose header does not exist yet when this compiles
void mobile_browser_on_closed(void *thread);

static __weak SFSafariViewController *shownBrowser; // main thread

// Main thread, once per shown browser: Done dismisses it with didFinish, close without
static void browserClosed(SFSafariViewController *browser) {
    if (browser == nil || browser != shownBrowser) {
        return;
    }
    shownBrowser = nil;
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobile_browser_on_closed(thread);
    }
}

static UIViewController *frontViewController(void) {
    UIWindow *window = nil;
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if ([scene isKindOfClass:UIWindowScene.class]) {
            UIWindowScene *windowScene = (UIWindowScene *) scene;
            window = windowScene.keyWindow != nil ? windowScene.keyWindow : windowScene.windows.firstObject;
            if (window != nil && scene.activationState == UISceneActivationStateForegroundActive) {
                break;
            }
        }
    }
    UIViewController *controller = window.rootViewController;
    while (controller.presentedViewController != nil) {
        controller = controller.presentedViewController;
    }
    return controller;
}

// Reports the user's Done
@interface MobileBrowserDelegate : NSObject <SFSafariViewControllerDelegate>
@end

@implementation MobileBrowserDelegate

- (void)safariViewControllerDidFinish:(SFSafariViewController *)controller {
    browserClosed(controller);
}

@end

static MobileBrowserDelegate *browserDelegate; // the controller only keeps a weak reference

// SFSafariViewController exists on every iOS the platform supports
int mobile_browser_is_available(void) {
    return 1;
}

// Main thread
static void present(NSURL *url, BOOL hasToolbarColor, int toolbarArgb, BOOL readerMode) {
    UIViewController *front = frontViewController();
    if (front == nil) {
        NSLog(@"mobile-browser: no view controller to show %@ from", url);
        return;
    }
    SFSafariViewControllerConfiguration *configuration = [[SFSafariViewControllerConfiguration alloc] init];
    configuration.entersReaderIfAvailable = readerMode;
    SFSafariViewController *browser = [[SFSafariViewController alloc] initWithURL:url configuration:configuration];
    if (hasToolbarColor) {
        // the bars are opaque, the alpha does not matter
        browser.preferredBarTintColor = [UIColor colorWithRed:((toolbarArgb >> 16) & 0xFF) / 255.0
                                                        green:((toolbarArgb >> 8) & 0xFF) / 255.0
                                                         blue:(toolbarArgb & 0xFF) / 255.0
                                                        alpha:1.0];
    }
    if (browserDelegate == nil) {
        browserDelegate = [[MobileBrowserDelegate alloc] init];
    }
    browser.delegate = browserDelegate;
    shownBrowser = browser;
    [front presentViewController:browser animated:YES completion:nil];
}

// MobileBrowser.open in the image calls this directly, from any thread. showTitle is Android's only
void mobile_browser_open(const char *url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode) {
    @autoreleasepool { // a thread of the image has none
        NSString *urlString = [NSString stringWithUTF8String:url];
        dispatch_async(dispatch_get_main_queue(), ^{
            NSURL *nsUrl = [NSURL URLWithString:urlString];
            NSString *scheme = nsUrl.scheme.lowercaseString;
            if (nsUrl == nil || !([scheme isEqualToString:@"http"] || [scheme isEqualToString:@"https"])) {
                NSLog(@"mobile-browser: not an http or https URL: %@", urlString);
                return;
            }
            // A new page replaces the shown one, which reports no close since the app does not come back
            SFSafariViewController *previous = shownBrowser;
            if (previous.presentingViewController != nil) {
                shownBrowser = nil;
                [previous.presentingViewController dismissViewControllerAnimated:NO completion:^{
                    present(nsUrl, hasToolbarColor, toolbarArgb, readerMode);
                }];
                return;
            }
            present(nsUrl, hasToolbarColor, toolbarArgb, readerMode);
        });
    }
}

// MobileBrowser.close in the image calls this directly, from any thread
void mobile_browser_close(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        SFSafariViewController *browser = shownBrowser;
        if (browser.presentingViewController == nil) {
            return;
        }
        [browser.presentingViewController dismissViewControllerAnimated:YES completion:^{
            browserClosed(browser);
        }];
    });
}
