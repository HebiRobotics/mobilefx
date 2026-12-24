// iOS natives of MobileBrowser, linked into the image. Pages are shown in an SFSafariViewController, which is presented
// on the main thread from the view controller in front, and the sign-in in an ASWebAuthenticationSession. The delegate
// and the completion handler call back into the image.

#import <UIKit/UIKit.h>
#import <SafariServices/SafariServices.h>
#import <AuthenticationServices/AuthenticationServices.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobile_browser_open and mobile_browser_authenticate
typedef void (*OnClosed)(void *thread);
typedef void (*OnAuthenticated)(void *thread, long long request, const char *redirect, const char *error);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnClosed onClosed;
static OnAuthenticated onAuthenticated;

static __weak SFSafariViewController *shownBrowser; // main thread

// Main thread, once per shown browser. The Done button reports didFinish, but a dismissal by close does not
static void reportClosed(SFSafariViewController *browser) {
    if (browser == nil || browser != shownBrowser) {
        return;
    }
    shownBrowser = nil;
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onClosed(thread);
    }
}

// The key window of the foreground scene, otherwise a window of the last scene
static UIWindow *frontWindow(void) {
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
    return window;
}

static UIViewController *frontViewController(void) {
    UIViewController *controller = frontWindow().rootViewController;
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
    reportClosed(controller);
}

@end

static MobileBrowserDelegate *browserDelegate; // the controller only keeps a weak reference

// SFSafariViewController exists on every iOS the platform supports
int mobile_browser_is_available(void) {
    return 1;
}

// Drops the alpha, since the bars are opaque, and so are the buttons on them
static UIColor *opaqueColor(int argb) {
    return [UIColor colorWithRed:((argb >> 16) & 0xFF) / 255.0
                           green:((argb >> 8) & 0xFF) / 255.0
                            blue:(argb & 0xFF) / 255.0
                           alpha:1.0];
}

// Main thread
static void presentBrowser(NSURL *url, BOOL hasToolbarColor, int toolbarArgb, BOOL readerMode, BOOL barCollapsing,
        BOOL hasControlsColor, int controlsArgb, int dismissButton) {
    UIViewController *front = frontViewController();
    if (front == nil) {
        NSLog(@"mobile-browser: no view controller to show %@ from", url);
        return;
    }
    SFSafariViewControllerConfiguration *configuration = [[SFSafariViewControllerConfiguration alloc] init];
    configuration.entersReaderIfAvailable = readerMode;
    configuration.barCollapsingEnabled = barCollapsing;
    SFSafariViewController *browser = [[SFSafariViewController alloc] initWithURL:url configuration:configuration];
    if (hasToolbarColor) {
        browser.preferredBarTintColor = opaqueColor(toolbarArgb);
    }
    if (hasControlsColor) {
        browser.preferredControlTintColor = opaqueColor(controlsArgb);
    }
    // MobileBrowser.Options.DismissButton has the order of SFSafariViewControllerDismissButtonStyle
    browser.dismissButtonStyle = (SFSafariViewControllerDismissButtonStyle) dismissButton;
    if (browserDelegate == nil) {
        browserDelegate = [[MobileBrowserDelegate alloc] init];
    }
    browser.delegate = browserDelegate;
    shownBrowser = browser;
    [front presentViewController:browser animated:YES completion:nil];
}

// Called by MobileBrowser.open from any thread. showTitle and showShareButton apply only on Android
void mobile_browser_open(const char *url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
        int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton,
        OnClosed closedUpcall) {
    onClosed = closedUpcall;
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
                    presentBrowser(nsUrl, hasToolbarColor, toolbarArgb, readerMode, barCollapsing, hasControlsColor, controlsArgb, dismissButton);
                }];
                return;
            }
            presentBrowser(nsUrl, hasToolbarColor, toolbarArgb, readerMode, barCollapsing, hasControlsColor, controlsArgb, dismissButton);
        });
    }
}

// Called by MobileBrowser.close from any thread
void mobile_browser_close(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        SFSafariViewController *browser = shownBrowser;
        if (browser.presentingViewController == nil) {
            return;
        }
        [browser.presentingViewController dismissViewControllerAnimated:YES completion:^{
            reportClosed(browser);
        }];
    });
}

// Shows the sign-in over the window of the view controller in front, or the front window when that has none
@interface MobileBrowserSignInPresenter : NSObject <ASWebAuthenticationPresentationContextProviding>
@end

@implementation MobileBrowserSignInPresenter

- (ASPresentationAnchor)presentationAnchorForWebAuthenticationSession:(ASWebAuthenticationSession *)session {
    UIWindow *window = frontViewController().view.window;
    return window != nil ? window : frontWindow();
}

@end

static ASWebAuthenticationSession *shownSignIn; // main thread, held until its handler ran, as Apple requires
static long long shownSignInRequest; // main thread, the request of shownSignIn
static MobileBrowserSignInPresenter *signInPresenter; // the session only keeps a weak reference

// Main thread, once per request
static void reportSignInResult(long long request, NSURL *redirect, NSError *error) {
    if (request == shownSignInRequest) {
        shownSignIn = nil; // but not for the late handler of a canceled session, which must keep the next one
    }
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    if (error != nil && !([error.domain isEqualToString:ASWebAuthenticationSessionErrorDomain]
                          && error.code == ASWebAuthenticationSessionErrorCodeCanceledLogin)) {
        onAuthenticated(thread, request, NULL, error.localizedDescription.UTF8String);
        return;
    }
    onAuthenticated(thread, request, error == nil ? redirect.absoluteString.UTF8String : NULL, NULL);
}

static NSError *createError(NSString *message) {
    return [NSError errorWithDomain:@"mobile-browser" code:0 userInfo:@{NSLocalizedDescriptionKey: message}];
}

// Called by MobileBrowser.authenticate from any thread. The upcall always follows
int mobile_browser_authenticate(const char *url, const char *callbackScheme, long long request,
        OnAuthenticated authenticatedUpcall) {
    onAuthenticated = authenticatedUpcall;
    @autoreleasepool { // a thread of the image has none
        NSString *urlString = [NSString stringWithUTF8String:url];
        NSString *scheme = [NSString stringWithUTF8String:callbackScheme];
        dispatch_async(dispatch_get_main_queue(), ^{
            NSURL *nsUrl = [NSURL URLWithString:urlString];
            if (nsUrl == nil) {
                reportSignInResult(request, nil, createError([NSString stringWithFormat:@"not a URL: %@", urlString]));
                return;
            }
            // the handler may run on another queue
            ASWebAuthenticationSession *session = [[ASWebAuthenticationSession alloc] initWithURL:nsUrl callbackURLScheme:scheme
                    completionHandler:^(NSURL *redirect, NSError *error) {
                        dispatch_async(dispatch_get_main_queue(), ^{
                            reportSignInResult(request, redirect, error);
                        });
                    }];
            if (signInPresenter == nil) {
                signInPresenter = [[MobileBrowserSignInPresenter alloc] init];
            }
            session.presentationContextProvider = signInPresenter;
            shownSignIn = session;
            shownSignInRequest = request;
            if (![session start]) {
                reportSignInResult(request, nil, createError(@"the sign-in could not start"));
            }
        });
    }
    return 1;
}

// Called from any thread when the future of MobileBrowser.authenticate is canceled. A canceled session calls no handler
// (seen on the iPhone), so the close is reported here. A late handler finds no request
void mobile_browser_cancel_authentication(long long request) {
    dispatch_async(dispatch_get_main_queue(), ^{
        if (shownSignIn == nil || shownSignInRequest != request) {
            return;
        }
        [shownSignIn cancel];
        reportSignInResult(request, nil, nil);
    });
}
