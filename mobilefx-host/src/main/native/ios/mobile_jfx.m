// iOS window side of mobilefx-host, linked into the image: reports the safe area, the keyboard
// and the touches of the window glass created, locks it to landscape, keeps the screen on, is the editor
// that the keyboard works on and gives VoiceOver the elements of the scene. Everything runs on the main thread, which is the FX thread.

#import <UIKit/UIKit.h>
#import <UIKit/UIGestureRecognizerSubclass.h>
#import <QuartzCore/QuartzCore.h>
#import <objc/runtime.h>
#import <OpenGLES/EAGL.h>
#include <stdatomic.h>
#include "mobile_platform.h"

// Entry points of MobileFxPlatform.java, whose header does not exist yet when this compiles
void mobile_jfx_safe_area(void *thread, double top, double right, double bottom, double left);
void mobile_jfx_keyboard(void *thread, double height, double seconds, double x1, double y1, double x2, double y2);
void mobile_jfx_touch(void *thread, int phase, long long nanos, double x, double y);

// Glass's, which makes JavaFX read the screens again
extern void *jEnv;
void GlassScreenDidChangeScreenParameters(void *env);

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
    mobile_jfx_safe_area(mobile_platform_thread(), insets.top, insets.right, insets.bottom, insets.left);
    // the visual bounds of the screens are the safe area
    GlassScreenDidChangeScreenParameters(jEnv);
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
    mobile_jfx_keyboard(mobile_platform_thread(), overlap, seconds, x1, y1, x2, y2);
}

// UIKit changes the safe area in the rotation's own layout pass, so glass's controller is the one to tell
static IMP glassSafeAreaChange;

static void placeFrameCounter(void);

static void safeAreaInsetsDidChange(UIViewController *controller, SEL _cmd) {
    ((void (*)(id, SEL)) glassSafeAreaChange)(controller, _cmd);
    sendSafeArea(NO);
    placeFrameCounter();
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

/* Rendering */

// Since JDK-8377706 the renderer waits for the main thread in GlassViewGL's begin while it holds the render
// lock, and the main thread is the FX thread, which takes that lock when a shown window resizes (a ChoiceBox
// popup). Begin runs on the renderer's thread again, as before that change. It reads the layer's bounds and scale
// there, which an iPad window resize (stagesToWindow) sets on the main thread, so one frame of a resize may be stretched
static IMP glassBegin;

static void beginOnRenderer(id view, SEL _cmd) {
    ((void (*)(id, SEL)) glassBegin)(view, @selector(_begin));
}

__attribute__((constructor)) static void beginWithoutMainThread(void) {
    Class view = objc_getClass("GlassViewGL");
    Method begin = class_getInstanceMethod(view, @selector(begin));
    Method onMain = class_getInstanceMethod(view, @selector(_begin));
    if (begin == NULL || onMain == NULL) {
        return;
    }
    glassBegin = method_getImplementation(onMain);
    class_replaceMethod(view, @selector(begin), (IMP) beginOnRenderer, method_getTypeEncoding(begin));
}

// Glass's, which pulses JavaFX once per frame of the display from GlassViewGL's first init on
extern CADisplayLink *displayLink;

// IosFrames in the image calls this from quantum's timer, on any thread. Glass pulses on every frame, also with
// nothing to do, at 60 Hz since it asks for no frame rate. Paused while quantum is idle it costs nothing, so it asks
// for ProMotion's 120 Hz while it runs, which iPhones grant with CADisableMinimumFrameDurationOnPhone in Info.plist
void mobile_jfx_frames(int on) {
    if (!NSThread.isMainThread) {
        dispatch_async(dispatch_get_main_queue(), ^{
            mobile_jfx_frames(on);
        });
        return;
    }
    if (displayLink == nil) {
        return;
    }
    if (on && displayLink.preferredFrameRateRange.preferred != 120) {
        displayLink.preferredFrameRateRange = CAFrameRateRangeMake(80, 120, 120);
    }
    displayLink.paused = !on;
}

// iOS drops the drawable of a GL layer in the background, and glass asks JavaFX for no repaint when the app comes
// back, so the window stayed white until the first touch changed the scene. Glass's delegate sends the repaint
static void repaintGlassViews(UIView *view) {
    static Ivar glassDelegate;
    if (glassDelegate == NULL) {
        glassDelegate = class_getInstanceVariable(objc_getClass("GlassViewGL"), "delegate");
    }
    if (glassDelegate != NULL && [view isKindOfClass:objc_getClass("GlassViewGL")]) {
        [object_getIvar(view, glassDelegate) drawRect:view.bounds];
    }
    for (UIView *subview in view.subviews) {
        repaintGlassViews(subview);
    }
}

/* Screen */

// Glass takes the screen's visual bounds from UIScreen's applicationFrame, whose height is NaN in an app with a
// scene, and JavaFX then moves every popup to the top edge. The window's safe area in its place, which keeps popups
// out of the status bar and the home indicator, and inside a window that is smaller than the iPad's screen
static IMP uiApplicationFrame;

static CGRect applicationFrameOrBounds(UIScreen *screen, SEL _cmd) {
    CGRect frame = ((CGRect (*)(id, SEL)) uiApplicationFrame)(screen, _cmd);
    if (frame.size.width > 0 && frame.size.height > 0) {
        return frame;
    }
    UIWindow *window = glassWindow();
    return UIEdgeInsetsInsetRect(window != nil ? window.bounds : screen.bounds, lastInsets);
}

__attribute__((constructor)) static void visualBoundsWithScene(void) {
    Method frame = class_getInstanceMethod(UIScreen.class, @selector(applicationFrame));
    if (frame == NULL) {
        return;
    }
    uiApplicationFrame = method_getImplementation(frame);
    class_replaceMethod(UIScreen.class, @selector(applicationFrame), (IMP) applicationFrameOrBounds, method_getTypeEncoding(frame));
}

// Glass gives a stage without an owner its controller's view's bounds only when the phone turns
// (willAnimateRotationToInterfaceOrientation), so a window that the iPad's windowed mode or Stage Manager resized
// kept the stage at its old size, clipped. Any bounds make such a stage take the view's (GlassWindow setBounds)
static IMP glassLayout;
static Ivar glassOwner;

static void stagesToWindow(UIViewController *controller, SEL _cmd) {
    ((void (*)(id, SEL)) glassLayout)(controller, _cmd);
    CGRect host = controller.view.bounds;
    BOOL resized = NO;
    for (UIView *stage in controller.view.subviews) {
        if ([stage isKindOfClass:objc_getClass("GlassWindow")] && object_getIvar(stage, glassOwner) == nil
                && !CGSizeEqualToSize(stage.bounds.size, host.size)) {
            stage.bounds = host;
            stage.center = CGPointMake(CGRectGetMidX(host), CGRectGetMidY(host));
            resized = YES;
        }
    }
    if (resized) {
        // the visual bounds are the window's
        GlassScreenDidChangeScreenParameters(jEnv);
    }
}

__attribute__((constructor)) static void stagesFollowWindow(void) {
    Method layout = class_getInstanceMethod(objc_getClass("GlassViewController"), @selector(viewDidLayoutSubviews));
    glassOwner = class_getInstanceVariable(objc_getClass("GlassWindow"), "owner");
    if (layout == NULL || glassOwner == NULL) {
        return;
    }
    glassLayout = method_getImplementation(layout);
    class_replaceMethod(objc_getClass("GlassViewController"), @selector(viewDidLayoutSubviews), (IMP) stagesToWindow,
            method_getTypeEncoding(layout));
}

/* Focus */

// Glass's main window takes the focus from its JavaFX window whenever a keyboard has gone, which also ends a
// popup's grab: the menu that a tap opened closed again once the keyboard of the text field it took the focus
// from was down. The focus stays where JavaFX has it, the editor follows the scene's focus owner
static void keyboardGone(id window, SEL _cmd, NSNotification *notification) {
}

__attribute__((constructor)) static void focusWithoutKeyboard(void) {
    Class window = objc_getClass("GlassMainWindow");
    SEL selector = @selector(keyboardDidHide:);
    Method hidden = class_getInstanceMethod(window, selector);
    if (hidden == NULL) {
        return;
    }
    class_replaceMethod(window, selector, (IMP) keyboardGone, method_getTypeEncoding(hidden));
}

/* Opened files */

// Glass makes itself the app delegate, and a second open of a running app (iOS 27 simulator) ended it with "Application
// has LSSupportsOpeningDocumentsInPlace key, but doesn't implement application:openURL:options: on delegate"
static BOOL openedByScene(id delegate, SEL _cmd, UIApplication *application, NSURL *url, NSDictionary *options) {
    return YES;
}

__attribute__((constructor)) static void openUrlWithScene(void) {
    class_addMethod(objc_getClass("GlassApplication"), @selector(application:openURL:options:), (IMP) openedByScene, "B@:@@@");
}

/* Touches */

// MobileFxPlatform.java
#define TOUCH_PRESS 0
#define TOUCH_MOVE 1
#define TOUCH_LIFT 2

// Sees the touches of glass's window before its views do and leaves them as they are: it never recognizes, so
// it cancels and delays nothing, and no other recognizer ends it. It follows the first finger down on one of
// glass's views, the one glass makes the mouse, with every sample that UIKit put into one move while the main
// thread was busy.
@interface MobileFxTouches : UIGestureRecognizer
@end

@implementation MobileFxTouches {
    __weak UITouch *finger;
}

// The time is on the clock of NSProcessInfo's systemUptime, the place in the points of the view glass takes
// it in, which are the px of the JavaFX scene
- (void)send:(int)phase sample:(UITouch *)sample of:(UITouch *)touch {
    CGPoint place = [sample preciseLocationInView:touch.view.superview];
    mobile_jfx_touch(mobile_platform_thread(), phase, llround(sample.timestamp * 1e9), place.x, place.y);
}

- (void)touchesBegan:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    // further fingers are not followed. One whose end never came here must not keep every later finger out
    UITouch *down = finger;
    if (down != nil && ![touches containsObject:down] && down.phase != UITouchPhaseEnded && down.phase != UITouchPhaseCancelled) {
        return;
    }
    Class glassView = objc_getClass("GlassViewGL");
    for (UITouch *touch in touches) {
        if ([touch.view isKindOfClass:glassView]) {
            finger = touch;
            [self send:TOUCH_PRESS sample:touch of:touch];
            return;
        }
    }
}

- (void)touchesMoved:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    UITouch *touch = finger;
    if (touch == nil || ![touches containsObject:touch]) {
        return;
    }
    NSArray<UITouch *> *samples = [event coalescedTouchesForTouch:touch];
    if (samples.count == 0) {
        [self send:TOUCH_MOVE sample:touch of:touch];
        return;
    }
    for (UITouch *sample in samples) {
        [self send:TOUCH_MOVE sample:sample of:touch];
    }
}

// Glass lets go of the mouse for a cancelled touch as well
- (void)touchesEnded:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    UITouch *touch = finger;
    if (touch == nil || ![touches containsObject:touch]) {
        return;
    }
    finger = nil;
    [self send:TOUCH_LIFT sample:touch of:touch];
}

- (void)touchesCancelled:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    [self touchesEnded:touches withEvent:event];
}

- (BOOL)canPreventGestureRecognizer:(UIGestureRecognizer *)prevented {
    return NO;
}

- (BOOL)canBePreventedByGestureRecognizer:(UIGestureRecognizer *)preventing {
    return NO;
}

@end

static MobileFxTouches *touchWatcher;

// Glass makes its window when the first stage shows, which may be after the image asked for the reports
static void watchTouches(UIWindow *window) {
    if (![window isKindOfClass:objc_getClass("GlassMainWindow")] || touchWatcher.view == window) {
        return;
    }
    if (touchWatcher == nil) {
        touchWatcher = [[MobileFxTouches alloc] initWithTarget:nil action:NULL];
        touchWatcher.cancelsTouchesInView = NO;
        touchWatcher.delaysTouchesBegan = NO;
        touchWatcher.delaysTouchesEnded = NO;
    }
    [window addGestureRecognizer:touchWatcher];
}

/* Orientation */

// GlassViewController leaves the orientations to UIViewController, which stays the answer while unlocked
static Class lockableClass;
static IMP glassOrientations;
static UIInterfaceOrientationMask lockedOrientations; // 0 while unlocked
static UIInterfaceOrientation orientationBeforeLock;

static UIInterfaceOrientationMask lockableOrientations(UIViewController *controller, SEL _cmd) {
    if (lockedOrientations != 0) {
        return lockedOrientations;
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

// An OrientationLock's order, 0 for none. The phone turned to the left is the interface's landscape right
static UIInterfaceOrientationMask maskOf(int lock) {
    switch (lock) {
        case 1: return UIInterfaceOrientationMaskPortrait;
        case 2: return UIInterfaceOrientationMaskPortraitUpsideDown;
        case 3: return UIInterfaceOrientationMaskLandscapeRight;
        case 4: return UIInterfaceOrientationMaskLandscapeLeft;
        case 5: return UIInterfaceOrientationMaskLandscape;
        case 6: return UIInterfaceOrientationMaskAll;
        default: return 0;
    }
}

// MobileFxPlatform in the image calls this directly, on the FX thread
void mobile_jfx_set_orientation_lock(int lock) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindow *window = glassWindow();
        UIViewController *root = window.rootViewController;
        UIInterfaceOrientationMask locked = maskOf(lock);
        // an unlock of an unlocked app leaves it as the system turned it
        if (root == nil || (!locked && !lockedOrientations)) {
            return;
        }
        makeLockable(root);
        if (locked && !lockedOrientations) {
            orientationBeforeLock = window.windowScene.interfaceOrientation;
            // unlockedOrientation reads UIDevice's orientation, which stays unknown without it. A count, the unlock ends it
            [UIDevice.currentDevice beginGeneratingDeviceOrientationNotifications];
        }
        lockedOrientations = locked;
        if (@available(iOS 16.0, *)) {
            [root setNeedsUpdateOfSupportedInterfaceOrientations];
            // permitting the device's orientation does not turn the app there by itself
            UIInterfaceOrientationMask orientations = locked ? locked : unlockedOrientation(root);
            UIWindowSceneGeometryPreferencesIOS *preferences =
                    [[UIWindowSceneGeometryPreferencesIOS alloc] initWithInterfaceOrientations:orientations];
            [window.windowScene requestGeometryUpdateWithPreferences:preferences errorHandler:^(NSError *error) {
                NSLog(@"mobilefx-host: no orientation %lu: %@", (unsigned long) orientations, error);
            }];
        } else {
            [UIViewController attemptRotationToDeviceOrientation];
        }
        if (!locked) {
            [UIDevice.currentDevice endGeneratingDeviceOrientationNotifications];
        }
    });
}

// MobileFxPlatform in the image calls this directly, on the FX thread
void mobile_jfx_keep_screen_on(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIApplication.sharedApplication.idleTimerDisabled = on != 0;
    });
}

// The app's own light or dark from mobile_jfx_app_dark, unspecified follows the phone. Main thread only
static UIUserInterfaceStyle appStyle = UIUserInterfaceStyleUnspecified;

// The status bar, the keyboard and the system's sheets follow the window's style
static void applyAppStyle(UIWindow *window) {
    window.overrideUserInterfaceStyle = appStyle;
    [window.rootViewController setNeedsStatusBarAppearanceUpdate];
}

// MobileFxPlatform in the image calls this directly, on the FX thread: 1 dark, 0 light, -1 as the system
void mobile_jfx_app_dark(int dark) {
    dispatch_async(dispatch_get_main_queue(), ^{
        appStyle = dark < 0 ? UIUserInterfaceStyleUnspecified : dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
        for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
            if ([scene isKindOfClass:UIWindowScene.class]) {
                for (UIWindow *window in ((UIWindowScene *) scene).windows) {
                    applyAppStyle(window);
                }
            }
        }
    });
}

// MobileFxPlatform in the image calls this directly, on the thread that first used it
void mobile_jfx_observe(void) {
    if (!NSThread.isMainThread) {
        // UIKit is asked on the main thread. Not waited for, it may be waiting for this thread
        dispatch_async(dispatch_get_main_queue(), ^{
            mobile_jfx_observe();
        });
        return;
    }
    // also when it hides, its end frame is then below the window
    [NSNotificationCenter.defaultCenter addObserverForName:UIKeyboardWillChangeFrameNotification object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
        sendKeyboard(notification);
    }];
    for (NSNotificationName shown in @[UIWindowDidBecomeVisibleNotification, UIWindowDidBecomeKeyNotification]) {
        [NSNotificationCenter.defaultCenter addObserverForName:shown object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            watchTouches(notification.object);
            if ([notification.object isKindOfClass:UIWindow.class]) {
                applyAppStyle(notification.object);
            }
        }];
    }
    [NSNotificationCenter.defaultCenter addObserverForName:UIApplicationDidBecomeActiveNotification object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
        repaintGlassViews(glassWindow());
    }];
    watchTouches(glassWindow());
    watchSafeArea();
    sendSafeArea(YES);
}

/* Text input */

// Entry points of TextInput.java
void mobile_jfx_text_edited(void *thread, int basedOn, const unichar *chars, int length,
                            int selectionStart, int selectionEnd, int composingStart, int composingEnd);
void mobile_jfx_text_key(void *thread, int key);
void mobile_jfx_text_bounds(void *thread, int start, int end, double *bounds);

// TextInput.java
#define TEXT_NONE 0
#define TEXT_TEXT 1
#define TEXT_PASSWORD 2
#define TEXT_NUMBER 3
#define TEXT_DECIMAL 4
#define TEXT_SIGNED_DECIMAL 5
#define TEXT_PHONE 6
#define TEXT_EMAIL 7
#define TEXT_URL 8
#define TEXT_DATE 9
#define TEXT_ONE_TIME_CODE 10
#define TEXT_CHARACTERS 11
#define KEY_ENTER 1
#define KEY_BACKSPACE 2

@interface MobileFxTextPosition : UITextPosition
@property (nonatomic) NSUInteger index;
@end

@implementation MobileFxTextPosition
+ (instancetype)at:(NSUInteger)index {
    MobileFxTextPosition *position = [[MobileFxTextPosition alloc] init];
    position.index = index;
    return position;
}
@end

@interface MobileFxTextRange : UITextRange
@property (nonatomic) NSRange range;
@end

@implementation MobileFxTextRange
+ (instancetype)of:(NSRange)range {
    MobileFxTextRange *textRange = [[MobileFxTextRange alloc] init];
    textRange.range = range;
    return textRange;
}
- (UITextPosition *)start {
    return [MobileFxTextPosition at:self.range.location];
}
- (UITextPosition *)end {
    return [MobileFxTextPosition at:NSMaxRange(self.range)];
}
- (BOOL)isEmpty {
    return self.range.length == 0;
}
@end

// The editor the software keyboard works on: the text, selection and marked text of the node that has the
// focus in JavaFX, as TextInput in the image sent them. UIKit edits it with its corrections, predictions and
// compositions, and every state it leaves behind goes back to the image. It has no size, JavaFX draws the text.
@interface MobileFxTextInput : UIView <UITextInput>
@property (nonatomic) int kind;
@property (nonatomic) int version; // of the node's state from the image that the edits are made on
- (void)take:(NSString *)state selection:(NSRange)selection;
@end

@implementation MobileFxTextInput {
    NSMutableString *text;
    NSRange selected;
    NSRange marked; // NSNotFound without marked text
    UITextInputStringTokenizer *wordsAndLines;
}

@synthesize inputDelegate;
@synthesize markedTextStyle;

- (instancetype)init {
    self = [super initWithFrame:CGRectZero];
    text = [NSMutableString string];
    marked = NSMakeRange(NSNotFound, 0);
    self.userInteractionEnabled = NO;
    return self;
}

- (BOOL)canBecomeFirstResponder {
    return self.kind != TEXT_NONE;
}

// What the node has now, where nothing is marked
- (void)take:(NSString *)state selection:(NSRange)selection {
    BOOL kept = [state isEqualToString:text] && marked.location == NSNotFound;
    if (kept) {
        [self.inputDelegate selectionWillChange:self];
        selected = selection;
        [self.inputDelegate selectionDidChange:self];
        return;
    }
    [self.inputDelegate textWillChange:self];
    [text setString:state];
    selected = selection;
    marked = NSMakeRange(NSNotFound, 0);
    [self.inputDelegate textDidChange:self];
}

- (void)send {
    NSUInteger length = text.length;
    unichar *chars = malloc(sizeof(unichar) * MAX(length, 1));
    [text getCharacters:chars range:NSMakeRange(0, length)];
    BOOL marks = marked.location != NSNotFound;
    mobile_jfx_text_edited(mobile_platform_thread(), self.version, chars, (int) length, (int) selected.location, (int) NSMaxRange(selected),
            marks ? (int) marked.location : -1, marks ? (int) NSMaxRange(marked) : -1);
    free(chars);
}

// Over the marked text if there is some, as typing does, or else over the selection
- (void)replace:(NSRange)range with:(NSString *)replacement {
    [text replaceCharactersInRange:range withString:replacement];
    selected = NSMakeRange(range.location + replacement.length, 0);
    marked = NSMakeRange(NSNotFound, 0);
}

- (NSRange)clamped:(NSRange)range {
    NSUInteger from = MIN(range.location, text.length);
    return NSMakeRange(from, MIN(range.length, text.length - from));
}

/* UIKeyInput */

- (BOOL)hasText {
    return text.length > 0;
}

// JavaFX takes a new line as the key, which is the action of a text field
- (void)insertText:(NSString *)inserted {
    if ([inserted isEqualToString:@"\n"]) {
        mobile_jfx_text_key(mobile_platform_thread(), KEY_ENTER);
        return;
    }
    [self replace:marked.location != NSNotFound ? marked : selected with:inserted];
    [self send];
}

// A node that does not tell its text may have more before the caret than the editor knows of
- (void)deleteBackward {
    NSRange range = marked.location != NSNotFound ? marked : selected;
    if (range.length == 0) {
        if (range.location == 0) {
            mobile_jfx_text_key(mobile_platform_thread(), KEY_BACKSPACE);
            return;
        }
        range = [text rangeOfComposedCharacterSequenceAtIndex:range.location - 1];
    }
    [self replace:range with:@""];
    [self send];
}

/* UITextInput: the text */

- (NSString *)textInRange:(UITextRange *)range {
    return [text substringWithRange:[self clamped:((MobileFxTextRange *) range).range]];
}

- (void)replaceRange:(UITextRange *)range withText:(NSString *)replacement {
    [self replace:[self clamped:((MobileFxTextRange *) range).range] with:replacement];
    [self send];
}

- (UITextRange *)selectedTextRange {
    return [MobileFxTextRange of:selected];
}

- (void)setSelectedTextRange:(UITextRange *)range {
    selected = [self clamped:((MobileFxTextRange *) range).range];
    [self send];
}

- (UITextRange *)markedTextRange {
    return marked.location == NSNotFound ? nil : [MobileFxTextRange of:marked];
}

- (void)setMarkedText:(NSString *)markedText selectedRange:(NSRange)selectedRange {
    NSString *replacement = markedText == nil ? @"" : markedText;
    NSRange range = marked.location != NSNotFound ? marked : selected;
    [text replaceCharactersInRange:range withString:replacement];
    marked = replacement.length == 0 ? NSMakeRange(NSNotFound, 0) : NSMakeRange(range.location, replacement.length);
    selected = NSMakeRange(range.location + MIN(selectedRange.location, replacement.length), 0);
    selected.length = MIN(selectedRange.length, range.location + replacement.length - selected.location);
    [self send];
}

// Inline predictions come as marked text with the predicted rest after the selection
- (void)setAttributedMarkedText:(NSAttributedString *)markedText selectedRange:(NSRange)selectedRange {
    [self setMarkedText:markedText.string selectedRange:selectedRange];
}

- (void)unmarkText {
    if (marked.location != NSNotFound) {
        marked = NSMakeRange(NSNotFound, 0);
        [self send];
    }
}

/* UITextInput: positions */

- (UITextPosition *)beginningOfDocument {
    return [MobileFxTextPosition at:0];
}

- (UITextPosition *)endOfDocument {
    return [MobileFxTextPosition at:text.length];
}

- (UITextRange *)textRangeFromPosition:(UITextPosition *)fromPosition toPosition:(UITextPosition *)toPosition {
    NSUInteger from = ((MobileFxTextPosition *) fromPosition).index;
    NSUInteger to = ((MobileFxTextPosition *) toPosition).index;
    return [MobileFxTextRange of:NSMakeRange(MIN(from, to), MAX(from, to) - MIN(from, to))];
}

- (UITextPosition *)positionFromPosition:(UITextPosition *)position offset:(NSInteger)offset {
    NSInteger index = (NSInteger) ((MobileFxTextPosition *) position).index + offset;
    return index < 0 || index > (NSInteger) text.length ? nil : [MobileFxTextPosition at:index];
}

// One line as far as the keyboard is concerned, up is back and down is forward
- (UITextPosition *)positionFromPosition:(UITextPosition *)position inDirection:(UITextLayoutDirection)direction offset:(NSInteger)offset {
    BOOL back = direction == UITextLayoutDirectionLeft || direction == UITextLayoutDirectionUp;
    return [self positionFromPosition:position offset:back ? -offset : offset];
}

- (NSComparisonResult)comparePosition:(UITextPosition *)position toPosition:(UITextPosition *)other {
    NSUInteger a = ((MobileFxTextPosition *) position).index;
    NSUInteger b = ((MobileFxTextPosition *) other).index;
    return a < b ? NSOrderedAscending : a > b ? NSOrderedDescending : NSOrderedSame;
}

- (NSInteger)offsetFromPosition:(UITextPosition *)from toPosition:(UITextPosition *)toPosition {
    return (NSInteger) ((MobileFxTextPosition *) toPosition).index - (NSInteger) ((MobileFxTextPosition *) from).index;
}

- (id<UITextInputTokenizer>)tokenizer {
    if (wordsAndLines == nil) {
        wordsAndLines = [[UITextInputStringTokenizer alloc] initWithTextInput:self];
    }
    return wordsAndLines;
}

- (UITextPosition *)positionWithinRange:(UITextRange *)range farthestInDirection:(UITextLayoutDirection)direction {
    BOOL back = direction == UITextLayoutDirectionLeft || direction == UITextLayoutDirectionUp;
    return back ? range.start : range.end;
}

- (UITextRange *)characterRangeByExtendingPosition:(UITextPosition *)position inDirection:(UITextLayoutDirection)direction {
    NSUInteger index = ((MobileFxTextPosition *) position).index;
    BOOL back = direction == UITextLayoutDirectionLeft || direction == UITextLayoutDirectionUp;
    return [MobileFxTextRange of:back ? NSMakeRange(0, index) : NSMakeRange(index, text.length - index)];
}

- (NSWritingDirection)baseWritingDirectionForPosition:(UITextPosition *)position inDirection:(UITextStorageDirection)direction {
    return NSWritingDirectionNatural;
}

- (void)setBaseWritingDirection:(NSWritingDirection)writingDirection forRange:(UITextRange *)range {
}

/* UITextInput: where JavaFX draws the text, for what the system shows next to it */

- (CGRect)boundsOf:(NSRange)range {
    double bounds[4] = {0, 0, 0, 0};
    mobile_jfx_text_bounds(mobile_platform_thread(), (int) range.location, (int) NSMaxRange(range), bounds);
    return [self convertRect:CGRectMake(bounds[0], bounds[1], bounds[2], bounds[3]) fromView:nil];
}

- (CGRect)firstRectForRange:(UITextRange *)range {
    return [self boundsOf:((MobileFxTextRange *) range).range];
}

- (CGRect)caretRectForPosition:(UITextPosition *)position {
    return [self boundsOf:NSMakeRange(((MobileFxTextPosition *) position).index, 0)];
}

- (NSArray<UITextSelectionRect *> *)selectionRectsForRange:(UITextRange *)range {
    return @[];
}

// Touches go to JavaFX, which puts the caret itself
- (UITextPosition *)closestPositionToPoint:(CGPoint)point {
    return [MobileFxTextPosition at:NSMaxRange(selected)];
}

- (UITextPosition *)closestPositionToPoint:(CGPoint)point withinRange:(UITextRange *)range {
    return range.end;
}

- (UITextRange *)characterRangeAtPoint:(CGPoint)point {
    return nil;
}

/* UITextInputTraits */

- (BOOL)isSecureTextEntry {
    return self.kind == TEXT_PASSWORD;
}

- (UIKeyboardType)keyboardType {
    switch (self.kind) {
        case TEXT_NUMBER: return UIKeyboardTypeNumberPad;
        case TEXT_ONE_TIME_CODE: return UIKeyboardTypeNumberPad;
        case TEXT_DECIMAL: return UIKeyboardTypeDecimalPad;
        case TEXT_SIGNED_DECIMAL: return UIKeyboardTypeNumbersAndPunctuation;
        case TEXT_PHONE: return UIKeyboardTypePhonePad;
        case TEXT_EMAIL: return UIKeyboardTypeEmailAddress;
        case TEXT_URL: return UIKeyboardTypeURL;
        case TEXT_DATE: return UIKeyboardTypeNumbersAndPunctuation;
        case TEXT_CHARACTERS: return UIKeyboardTypeASCIICapable;
        default: return UIKeyboardTypeDefault;
    }
}

- (UITextAutocorrectionType)autocorrectionType {
    return self.kind == TEXT_TEXT ? UITextAutocorrectionTypeDefault : UITextAutocorrectionTypeNo;
}

- (UITextAutocapitalizationType)autocapitalizationType {
    switch (self.kind) {
        case TEXT_TEXT: return UITextAutocapitalizationTypeSentences;
        case TEXT_CHARACTERS: return UITextAutocapitalizationTypeAllCharacters;
        default: return UITextAutocapitalizationTypeNone;
    }
}

// What the system fills in from the user's passwords, contact card and messages
- (UITextContentType)textContentType {
    switch (self.kind) {
        case TEXT_PASSWORD: return UITextContentTypePassword;
        case TEXT_PHONE: return UITextContentTypeTelephoneNumber;
        case TEXT_EMAIL: return UITextContentTypeEmailAddress;
        case TEXT_URL: return UITextContentTypeURL;
        case TEXT_ONE_TIME_CODE: return UITextContentTypeOneTimeCode;
        default: return nil;
    }
}

- (UITextInlinePredictionType)inlinePredictionType API_AVAILABLE(ios(17.0)) {
    return self.kind == TEXT_TEXT ? UITextInlinePredictionTypeYes : UITextInlinePredictionTypeNo;
}

// The Writing Tools panel only, its result replaces the selection as plain text
- (UIWritingToolsBehavior)writingToolsBehavior API_AVAILABLE(ios(18.0)) {
    return self.kind == TEXT_TEXT ? UIWritingToolsBehaviorLimited : UIWritingToolsBehaviorNone;
}

- (UIWritingToolsResultOptions)allowedWritingToolsResultOptions API_AVAILABLE(ios(18.0)) {
    return UIWritingToolsResultPlainText;
}

@end

static MobileFxTextInput *textInput;

static BOOL neverFirstResponder(id window, SEL _cmd) {
    return NO;
}

// Glass makes its window the first responder for a text control, with a keyboard that only types ASCII into
// it key by key. The editor is in its place
static MobileFxTextInput *editor(void) {
    if (textInput == nil) {
        textInput = [[MobileFxTextInput alloc] init];
        Class glass = objc_getClass("GlassWindow");
        SEL selector = @selector(canBecomeFirstResponder);
        Method inherited = class_getInstanceMethod(glass, selector);
        if (inherited != NULL) {
            class_replaceMethod(glass, selector, (IMP) neverFirstResponder, method_getTypeEncoding(inherited));
        }
    }
    UIWindow *window = glassWindow();
    if (textInput.window != window) {
        [window addSubview:textInput];
    }
    return textInput;
}

// TextInput in the image calls these directly, on the FX thread, which is the main thread the keyboard's
// calls arrive on
void mobile_jfx_text_state(int version, const unichar *chars, int length, int selectionStart, int selectionEnd) {
    MobileFxTextInput *input = editor();
    input.version = version;
    NSString *state = [NSString stringWithCharacters:chars length:length];
    NSUInteger from = MIN(selectionStart, length);
    [input take:state selection:NSMakeRange(from, MIN(selectionEnd, length) - from)];
}

void mobile_jfx_text_input(int kind) {
    MobileFxTextInput *input = editor();
    if (kind == TEXT_NONE) {
        [input resignFirstResponder];
        input.kind = kind;
        return;
    }
    BOOL sameKeyboard = input.kind == kind;
    input.kind = kind;
    if (!input.isFirstResponder) {
        [input becomeFirstResponder];
    } else if (!sameKeyboard) {
        [input reloadInputViews];
    }
}

void mobile_jfx_text_show(void) {
    if (textInput != nil && textInput.kind != TEXT_NONE && !textInput.isFirstResponder) {
        [textInput becomeFirstResponder];
    }
}

/* Screen reader */

// Entry points of ScreenReader.java
void mobile_jfx_reader(void *thread, int on);
void mobile_jfx_reader_action(void *thread, int id, int action);

// AccessibleTree.java, Kind by its order and the flags
enum { KIND_BUTTON, KIND_SWITCH, KIND_TOGGLE_BUTTON, KIND_CHECK_BOX, KIND_RADIO_BUTTON, KIND_TEXT_FIELD, KIND_TEXT,
       KIND_LIST_ITEM, KIND_LINK, KIND_SLIDER, KIND_TAB, KIND_POPUP_BUTTON, KIND_SPINNER,
       KIND_PROGRESS };
#define FLAG_DISABLED 1
#define FLAG_SELECTED 2
#define FLAG_FOCUSED 4
#define FLAG_INDETERMINATE 8
#define FLAG_HEADING 64
#define FLAG_LIVE 128
#define ACTION_ACTIVATE 0
#define ACTION_INCREMENT 1
#define ACTION_DECREMENT 2
#define ACTION_ESCAPE 5

// UIKit's own traits that are not public: UISwitch's, which VoiceOver speaks as a switch with the value 1 or 0
// as on or off, and UITextField's text entry and editing
static const UIAccessibilityTraits switchTrait = (UIAccessibilityTraits) 1 << 53;
static const UIAccessibilityTraits textEntryTrait = (UIAccessibilityTraits) 1 << 18;
static const UIAccessibilityTraits editingTrait = (UIAccessibilityTraits) 1 << 21;

// A node of the JavaFX scene that the image sent, which runs what VoiceOver asks of it in the image
@interface MobileFxReaderElement : UIAccessibilityElement
@property (nonatomic) int ident;
@end

@implementation MobileFxReaderElement

- (BOOL)accessibilityActivate {
    mobile_jfx_reader_action(mobile_platform_thread(), self.ident, ACTION_ACTIVATE);
    return YES;
}

- (void)accessibilityIncrement {
    mobile_jfx_reader_action(mobile_platform_thread(), self.ident, ACTION_INCREMENT);
}

- (void)accessibilityDecrement {
    mobile_jfx_reader_action(mobile_platform_thread(), self.ident, ACTION_DECREMENT);
}

// the two-finger scrub, which closes the top menu, popover or sheet or goes back a page, as UIKit dismisses a presented
// view controller or pops a pushed one
- (BOOL)accessibilityPerformEscape {
    mobile_jfx_reader_action(mobile_platform_thread(), self.ident, ACTION_ESCAPE);
    return YES;
}

@end

static NSMutableDictionary<NSNumber *, MobileFxReaderElement *> *readerElements;

static void sendReader(void) {
    mobile_jfx_reader(mobile_platform_thread(), UIAccessibilityIsVoiceOverRunning() ? 1 : 0);
}

// ScreenReader in the image calls this directly, on the FX thread
void mobile_jfx_reader_observe(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter addObserverForName:UIAccessibilityVoiceOverStatusDidChangeNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            sendReader();
        }];
        sendReader();
    });
}

// ScreenReader in the image calls this directly, on the FX thread. Glass's window is the container of the
// elements, whose frames are in its points, which are the screen px of JavaFX. An element keeps its object while
// its node lives, so VoiceOver's focus stays on it across updates
void mobile_jfx_reader_tree(const unichar *chars, int length) {
    UIWindow *window = glassWindow();
    if (window == nil) {
        return;
    }
    NSString *encoded = [NSString stringWithCharacters:chars length:length];
    NSMutableArray<MobileFxReaderElement *> *elements = [NSMutableArray array];
    NSMutableDictionary<NSNumber *, MobileFxReaderElement *> *kept = [NSMutableDictionary dictionary];
    NSUInteger reused = 0;
    NSString *announcement = nil;
    BOOL newPane = NO;
    for (NSString *line in [encoded componentsSeparatedByString:@"\n"]) {
        NSArray<NSString *> *fields = [line componentsSeparatedByString:@"\t"];
        // UIKit says no title, but goes to the first element of a presented view controller
        if (fields.count == 2 && [fields[0] isEqualToString:@"pane"]) {
            newPane = YES;
            continue;
        }
        if (fields.count < 9) {
            continue;
        }
        NSNumber *ident = @(fields[0].intValue);
        int kind = fields[1].intValue;
        int flags = fields[2].intValue;
        CGRect frame = CGRectMake(fields[3].doubleValue, fields[4].doubleValue, fields[5].doubleValue, fields[6].doubleValue);
        NSString *label = fields[7];
        NSString *value = fields[8];

        MobileFxReaderElement *element = readerElements[ident];
        if (element == nil) {
            element = [[MobileFxReaderElement alloc] initWithAccessibilityContainer:window];
            element.ident = ident.intValue;
            // a snackbar's message, said once as it appears
            if ((flags & FLAG_LIVE) != 0) {
                announcement = label;
            }
        } else {
            reused++;
        }
        BOOL selected = (flags & FLAG_SELECTED) != 0;
        UIAccessibilityTraits traits = UIAccessibilityTraitNone;
        switch (kind) {
            case KIND_BUTTON:
            case KIND_POPUP_BUTTON:
            case KIND_RADIO_BUTTON:
            case KIND_TAB:
                traits = UIAccessibilityTraitButton;
                break;
            case KIND_SWITCH:
                traits = UIAccessibilityTraitButton | switchTrait;
                value = selected ? @"1" : @"0";
                break;
            case KIND_TOGGLE_BUTTON:
            case KIND_CHECK_BOX:
                if (@available(iOS 17.0, *)) {
                    traits = UIAccessibilityTraitToggleButton;
                } else {
                    traits = UIAccessibilityTraitButton;
                }
                value = (flags & FLAG_INDETERMINATE) != 0 ? @"mixed" : selected ? @"1" : @"0";
                break;
            case KIND_TEXT_FIELD:
                traits = textEntryTrait | ((flags & FLAG_FOCUSED) != 0 ? editingTrait : 0);
                break;
            case KIND_TEXT:
                traits = UIAccessibilityTraitStaticText;
                break;
            case KIND_LINK:
                traits = UIAccessibilityTraitLink;
                break;
            case KIND_SLIDER:
            case KIND_SPINNER:
                traits = UIAccessibilityTraitAdjustable;
                break;
            case KIND_PROGRESS:
                traits = UIAccessibilityTraitUpdatesFrequently;
                break;
            default:
                break;
        }
        if (selected && kind != KIND_SWITCH && kind != KIND_TOGGLE_BUTTON && kind != KIND_CHECK_BOX) {
            traits |= UIAccessibilityTraitSelected;
        }
        if ((flags & FLAG_DISABLED) != 0) {
            traits |= UIAccessibilityTraitNotEnabled;
        }
        if ((flags & FLAG_HEADING) != 0) {
            traits |= UIAccessibilityTraitHeader;
        }
        element.accessibilityTraits = traits;
        element.accessibilityLabel = label;
        element.accessibilityValue = value.length > 0 ? value : nil;
        element.accessibilityFrameInContainerSpace = frame;
        [elements addObject:element];
        kept[ident] = element;
    }
    NSUInteger before = readerElements.count;
    readerElements = kept;
    window.accessibilityElements = elements;
    if (newPane && elements.count > 0) {
        UIAccessibilityPostNotification(UIAccessibilityScreenChangedNotification, elements.firstObject);
    } else {
        // most of what was there is gone: another page
        BOOL newScreen = before > 0 && reused * 2 < before;
        UIAccessibilityPostNotification(newScreen ? UIAccessibilityScreenChangedNotification : UIAccessibilityLayoutChangedNotification, nil);
    }
    if (announcement != nil) {
        UIAccessibilityPostNotification(UIAccessibilityAnnouncementNotification, announcement);
    }
}

// Apple Intelligence's Writing Tools, iOS 18.2 and later
int mobile_jfx_writing_tools_available(void) {
    if (@available(iOS 18.2, *)) {
        return UIWritingToolsCoordinator.isWritingToolsAvailable;
    }
    return 0;
}

// The panel for the selection, whose result replaces it as plain text (writingToolsBehavior)
void mobile_jfx_writing_tools_show(void) {
    if (@available(iOS 18.2, *)) {
        if (textInput != nil && textInput.kind == TEXT_TEXT && textInput.isFirstResponder
                && [textInput canPerformAction:@selector(showWritingTools:) withSender:nil]) {
            [textInput showWritingTools:nil];
        }
    }
}

/* Frame counter */

// Presents and pulses since the label last read them
static atomic_int presents;
static atomic_int pulses;
static IMP eaglPresent; // the original, back in place while the label is hidden
static UIWindow *counterWindow; // main thread only, while shown
static UILabel *counterLabel;
static NSTimer *counterTimer;
static CFTimeInterval counterSince;

// Every present of JavaFX's renderer, on its thread
static BOOL countPresent(id context, SEL _cmd, NSUInteger target) {
    atomic_fetch_add(&presents, 1);
    return ((BOOL (*)(id, SEL, NSUInteger)) eaglPresent)(context, _cmd, target);
}

// FrameCounter in the image calls these directly, on the FX thread
void mobile_jfx_pulsed(void) {
    atomic_fetch_add(&pulses, 1);
}

// Below the sampler's bar (62 pt with the iOS skin, 72 with Android's) and in line with its settings button, the
// same as FxActivity, also after a rotation
static void placeFrameCounter(void) {
    UIWindow *glass = glassWindow();
    if (counterWindow == nil || glass == nil) {
        return;
    }
    counterWindow.frame = CGRectMake(CGRectGetMaxX(glass.bounds) - glass.safeAreaInsets.right - 12 - 160,
                                     glass.safeAreaInsets.top + 72, 160, 22);
}

// In a window of its own over glass's, so a new count redraws the label and never JavaFX's layer
void mobile_jfx_frame_counter(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindow *glass = glassWindow();
        Method present = class_getInstanceMethod(EAGLContext.class, @selector(presentRenderbuffer:));
        if (!on || glass == nil) {
            if (counterWindow == nil) {
                return;
            }
            // eaglPresent stays, the renderer may still be in countPresent
            method_setImplementation(present, eaglPresent);
            [counterTimer invalidate];
            counterTimer = nil;
            counterWindow.hidden = YES;
            counterWindow = nil;
            counterLabel = nil;
            return;
        }
        if (counterWindow != nil) {
            return;
        }
        eaglPresent = method_setImplementation(present, (IMP) countPresent);
        counterWindow = [[UIWindow alloc] initWithWindowScene:glass.windowScene];
        counterWindow.windowLevel = UIWindowLevelNormal + 1;
        counterWindow.userInteractionEnabled = NO;
        placeFrameCounter();
        counterWindow.rootViewController = [[UIViewController alloc] init];
        counterLabel = [[UILabel alloc] initWithFrame:counterWindow.bounds];
        counterLabel.font = [UIFont monospacedDigitSystemFontOfSize:12 weight:UIFontWeightRegular];
        counterLabel.textColor = UIColor.whiteColor;
        counterLabel.backgroundColor = [UIColor colorWithWhite:0 alpha:0.6];
        counterLabel.textAlignment = NSTextAlignmentCenter;
        counterLabel.text = @"- fps (- pulses/s)";
        [counterWindow.rootViewController.view addSubview:counterLabel];
        counterWindow.hidden = NO;
        atomic_exchange(&presents, 0);
        atomic_exchange(&pulses, 0);
        counterSince = CACurrentMediaTime();
        // four times a second, so a drop shows at once; a label redraws only for a new text
        counterTimer = [NSTimer timerWithTimeInterval:0.25 repeats:YES block:^(NSTimer *timer) {
            CFTimeInterval now = CACurrentMediaTime();
            double seconds = MAX(0.001, now - counterSince);
            counterSince = now;
            NSString *text = [NSString stringWithFormat:@"%.0f fps (%.0f pulses/s)",
                              atomic_exchange(&presents, 0) / seconds, atomic_exchange(&pulses, 0) / seconds];
            if (![text isEqualToString:counterLabel.text]) {
                counterLabel.text = text;
            }
        }];
        [NSRunLoop.mainRunLoop addTimer:counterTimer forMode:NSRunLoopCommonModes];
    });
}
