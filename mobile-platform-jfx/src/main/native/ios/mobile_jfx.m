// iOS window side of mobile-platform-jfx, linked into the image: reports the safe area and the
// keyboard of the window glass created, locks it to landscape and keeps the screen on. Everything
// runs on the main thread, which is the FX thread.

#import <UIKit/UIKit.h>
#import <objc/runtime.h>

// Entry points of MobileFxPlatform.java, whose header does not exist yet when this compiles
void mobile_jfx_safe_area(void *thread, double top, double right, double bottom, double left);
void mobile_jfx_keyboard(void *thread, double height, double seconds, double x1, double y1, double x2, double y2);

static void *fxThread;
static UIEdgeInsets lastInsets;

static UIWindow *glassWindow(void) {
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if ([scene isKindOfClass:UIWindowScene.class]) {
            NSArray<UIWindow *> *windows = ((UIWindowScene *) scene).windows;
            for (UIWindow *window in windows) {
                if (window.isKeyWindow) {
                    return window;
                }
            }
            if (windows.count > 0) {
                return windows.firstObject;
            }
        }
    }
    return nil;
}

// Top, right, bottom, left in points, which are JavaFX px on iOS
static void sendSafeArea(BOOL always) {
    UIWindow *window = glassWindow();
    if (window == nil) {
        return;
    }
    UIEdgeInsets insets = window.safeAreaInsets;
    if (!always && UIEdgeInsetsEqualToEdgeInsets(insets, lastInsets)) {
        return;
    }
    lastInsets = insets;
    mobile_jfx_safe_area(fxThread, insets.top, insets.right, insets.bottom, insets.left);
}

// The keyboard's overlap of the window from its bottom edge in points, the animation's seconds and its
// curve as the control points of a cubic bezier. The keyboard's own curve 7 is undocumented, its points
// are a commonly used fit.
static void sendKeyboard(NSNotification *notification) {
    UIWindow *window = glassWindow();
    if (window == nil) {
        return;
    }
    NSDictionary *info = notification.userInfo;
    // another app's keyboard in Split View or Slide Over
    if (![info[UIKeyboardIsLocalUserInfoKey] boolValue]) {
        return;
    }
    CGRect frame = [window convertRect:[info[UIKeyboardFrameEndUserInfoKey] CGRectValue] fromCoordinateSpace:window.screen.coordinateSpace];
    // the iPad's floating keyboard covers only part of the width and moves around, nothing to lift above
    double overlap = CGRectGetWidth(frame) < CGRectGetWidth(window.bounds) ? 0
            : MAX(0, CGRectGetMaxY(window.bounds) - CGRectGetMinY(frame));
    double seconds = [info[UIKeyboardAnimationDurationUserInfoKey] doubleValue];
    double x1 = 0.38, y1 = 0.7, x2 = 0.125, y2 = 1.0;
    switch ([info[UIKeyboardAnimationCurveUserInfoKey] integerValue]) {
        case UIViewAnimationCurveEaseInOut: x1 = 0.42; y1 = 0; x2 = 0.58; y2 = 1; break;
        case UIViewAnimationCurveEaseIn: x1 = 0.42; y1 = 0; x2 = 1; y2 = 1; break;
        case UIViewAnimationCurveEaseOut: x1 = 0; y1 = 0; x2 = 0.58; y2 = 1; break;
        case UIViewAnimationCurveLinear: x1 = 0; y1 = 0; x2 = 1; y2 = 1; break;
    }
    mobile_jfx_keyboard(fxThread, overlap, seconds, x1, y1, x2, y2);
}

// UIKit changes the safe area in the rotation's own layout pass, so glass's controller is the one to tell
static IMP glassSafeAreaChange;

static void safeAreaInsetsDidChange(UIViewController *controller, SEL _cmd) {
    ((void (*)(id, SEL)) glassSafeAreaChange)(controller, _cmd);
    sendSafeArea(NO);
}

static void watchSafeArea(void) {
    Class controller = objc_getClass("GlassViewController");
    SEL selector = @selector(viewSafeAreaInsetsDidChange);
    Method inherited = class_getInstanceMethod(controller, selector);
    if (inherited == NULL || glassSafeAreaChange != NULL) {
        return;
    }
    glassSafeAreaChange = method_getImplementation(inherited);
    class_replaceMethod(controller, selector, (IMP) safeAreaInsetsDidChange, method_getTypeEncoding(inherited));
}

/* Orientation */

// GlassViewController leaves the orientations to UIViewController, which stays the answer while unlocked
static Class lockableClass;
static IMP glassOrientations;
static BOOL landscapeLocked;
static UIInterfaceOrientation orientationBeforeLock;

static UIInterfaceOrientationMask lockableOrientations(UIViewController *controller, SEL _cmd) {
    if (landscapeLocked) {
        return UIInterfaceOrientationMaskLandscape;
    }
    return ((UIInterfaceOrientationMask (*)(id, SEL)) glassOrientations)(controller, _cmd);
}

static void makeLockable(UIViewController *root) {
    Class rootClass = object_getClass(root);
    if (lockableClass == rootClass) {
        return;
    }
    SEL selector = @selector(supportedInterfaceOrientations);
    Method inherited = class_getInstanceMethod(rootClass, selector);
    glassOrientations = method_getImplementation(inherited);
    class_replaceMethod(rootClass, selector, (IMP) lockableOrientations, method_getTypeEncoding(inherited));
    lockableClass = rootClass;
}

// The device's landscape sides are named by the home button and the interface's by the top edge, so they swap
static UIInterfaceOrientation interfaceOrientationOf(UIDeviceOrientation device) {
    switch (device) {
        case UIDeviceOrientationPortrait: return UIInterfaceOrientationPortrait;
        case UIDeviceOrientationPortraitUpsideDown: return UIInterfaceOrientationPortraitUpsideDown;
        case UIDeviceOrientationLandscapeLeft: return UIInterfaceOrientationLandscapeRight;
        case UIDeviceOrientationLandscapeRight: return UIInterfaceOrientationLandscapeLeft;
        default: return UIInterfaceOrientationUnknown;
    }
}

// The way the phone is held, or the orientation before the lock while it lies flat
static UIInterfaceOrientationMask unlockedOrientation(UIViewController *root) {
    UIInterfaceOrientationMask supported = [root supportedInterfaceOrientations];
    UIInterfaceOrientation held = interfaceOrientationOf(UIDevice.currentDevice.orientation);
    if (held != UIInterfaceOrientationUnknown && (supported & 1 << held)) {
        return 1 << held;
    }
    if (orientationBeforeLock != UIInterfaceOrientationUnknown && (supported & 1 << orientationBeforeLock)) {
        return 1 << orientationBeforeLock;
    }
    return UIInterfaceOrientationMaskPortrait;
}

// MobileFxPlatform in the image calls this directly, on the FX thread
void mobile_jfx_lock_landscape(int locked) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindow *window = glassWindow();
        UIViewController *root = window.rootViewController;
        if (root == nil) {
            return;
        }
        // unlockedOrientation reads UIDevice's orientation, which stays unknown without it
        [UIDevice.currentDevice beginGeneratingDeviceOrientationNotifications];
        makeLockable(root);
        if (locked && !landscapeLocked) {
            orientationBeforeLock = window.windowScene.interfaceOrientation;
        }
        landscapeLocked = locked;
        if (@available(iOS 16.0, *)) {
            [root setNeedsUpdateOfSupportedInterfaceOrientations];
            // permitting the device's orientation does not turn the app there by itself
            UIInterfaceOrientationMask orientations = locked ? UIInterfaceOrientationMaskLandscape : unlockedOrientation(root);
            UIWindowSceneGeometryPreferencesIOS *preferences =
                    [[UIWindowSceneGeometryPreferencesIOS alloc] initWithInterfaceOrientations:orientations];
            [window.windowScene requestGeometryUpdateWithPreferences:preferences errorHandler:^(NSError *error) {
                NSLog(@"mobile-platform-jfx: no orientation %lu: %@", (unsigned long) orientations, error);
            }];
        } else {
            [UIViewController attemptRotationToDeviceOrientation];
        }
    });
}

// MobileFxPlatform in the image calls this directly, on the FX thread
void mobile_jfx_keep_screen_on(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIApplication.sharedApplication.idleTimerDisabled = on != 0;
    });
}

// MobileFxPlatform in the image calls this directly, on the FX thread
void mobile_jfx_observe(void *thread) {
    fxThread = thread;
    // also when it hides, its end frame is then below the window
    [NSNotificationCenter.defaultCenter addObserverForName:UIKeyboardWillChangeFrameNotification object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
        sendKeyboard(notification);
    }];
    watchSafeArea();
    sendSafeArea(YES);
}
