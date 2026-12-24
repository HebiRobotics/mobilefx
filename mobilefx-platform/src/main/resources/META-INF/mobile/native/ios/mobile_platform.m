// iOS host side of mobilefx-platform, linked into the image. It asks UIKit for the directories, the
// device, the display, and the app state itself, so the host only calls mobile_platform_start.

#import <UIKit/UIKit.h>
#import <AudioToolbox/AudioToolbox.h>
#import <objc/runtime.h>
#include <mach/mach_time.h>
#include <sys/sysctl.h>
#include "mobile_platform_isolate.h"

// Entry points of the image, declared here since the image header is generated after this file compiles
void mobile_platform_app_state(void *thread, int state);
void mobile_platform_opened(void *thread, char **paths, int count);
void mobile_platform_opened_url(void *thread, char *url);
void mobile_platform_power(void *thread, double batteryPercent, double batteryCelsius, int batteryState, int thermalState);
void mobile_platform_device(void *thread, char *kind, char *model, char *os, char *version, char *appVersion, char *appBuild);
void mobile_platform_display(void *thread, int widthPixels, int heightPixels, double density, double fontScale,
        int landscape, int rotation, int dark, int reducedMotion, int crossFade, int showPasswords);

// A system property for the image, unless a start parameter of the app sets it
static void addProperty(NSString *name, NSString *value) {
    NSString *prefix = [NSString stringWithFormat:@"-D%@=", name];
    if (!mobile_platform_has_start_param(prefix.UTF8String)) {
        mobile_platform_add_start_param([prefix stringByAppendingString:value].UTF8String);
    }
}

// Adds one part of the locale, and a .format property if the formats use another value. If the app sets the part, the
// value applies to both, like a -D option of the JDK
static void addLocalePart(NSString *part, NSString *display, NSString *format) {
    NSString *name = [@"user." stringByAppendingString:part];
    if (mobile_platform_has_start_param([NSString stringWithFormat:@"-D%@=", name].UTF8String)) {
        return;
    }
    addProperty(name, display);
    if (![format isEqualToString:display]) {
        addProperty([name stringByAppendingString:@".format"], format);
    }
}

// The JDK in the image does not find the time zone and the languages on iOS, and would start in GMT and English. The
// first preferred language is the default locale, and the current locale with the formats of the region is
// Locale.Category.FORMAT.
static void addLocaleParams(void) {
    addProperty(@"user.timezone", NSTimeZone.localTimeZone.name);
    NSLocale *format = NSLocale.currentLocale;
    NSString *language = NSLocale.preferredLanguages.firstObject;
    NSLocale *display = language == nil ? format : [NSLocale localeWithLocaleIdentifier:language];
    addLocalePart(@"language", display.languageCode ?: @"", format.languageCode ?: @"");
    // "en" alone gets the region of the current locale, as in java_props_macosx.c of the JDK
    addLocalePart(@"country", display.countryCode ?: format.countryCode ?: @"", format.countryCode ?: @"");
    addLocalePart(@"script", display.scriptCode ?: @"", format.scriptCode ?: @"");
    // All preferred languages in order, for AppLanguages
    addProperty(@"mobile.user.languages", [NSLocale.preferredLanguages componentsJoinedByString:@","]);
    // The names of the locale do not contain the 24-Hour Time setting. The "j" pattern of the locale follows the
    // setting, "HH 'Uhr'" or "h a", and becomes the hour cycle of the format locale. If the app passes
    // user.extensions, it also applies to the format locale, so nothing is added
    if (!mobile_platform_has_start_param("-Duser.extensions=")) {
        NSString *hours = [NSDateFormatter dateFormatFromTemplate:@"j" options:0 locale:format] ?: @"";
        hours = [hours stringByReplacingOccurrencesOfString:@"'[^']*'" withString:@"" options:NSRegularExpressionSearch
                                                      range:NSMakeRange(0, hours.length)];
        BOOL twelve = [hours rangeOfString:@"[hK]" options:NSRegularExpressionSearch].location != NSNotFound;
        addProperty(@"user.extensions.format", twelve ? @"u-hc-h12" : @"u-hc-h23");
    }
}

graal_isolatethread_t *mobile_platform_start(void) {
    @autoreleasepool {
        // If an earlier call has already created the isolate, it accepts no more parameters
        static dispatch_once_t localeParams;
        dispatch_once(&localeParams, ^{
            addLocaleParams();
        });
        NSString *files = NSSearchPathForDirectoriesInDomains(NSLibraryDirectory, NSUserDomainMask, YES).firstObject;
        NSString *cache = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, YES).firstObject;
        NSString *documents = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, YES).firstObject;
        NSString *frameworks = NSBundle.mainBundle.privateFrameworksPath ?: NSBundle.mainBundle.bundlePath;
        return mobile_platform_start_isolate(NSTemporaryDirectory().UTF8String, files.UTF8String, cache.UTF8String,
                documents.UTF8String, frameworks.UTF8String);
    }
}

// The first window scene, since a phone only has one. Never released, since it is observed.
static UIWindowScene *windowScene;

// The degrees of MobilePlatform.getDisplayRotation, counted the way the phone turned. If the phone is turned to the
// left, the interface is in landscape right
static int displayRotationOf(UIInterfaceOrientation orientation) {
    switch (orientation) {
        case UIInterfaceOrientationLandscapeRight: return 90;
        case UIInterfaceOrientationPortraitUpsideDown: return 180;
        case UIInterfaceOrientationLandscapeLeft: return 270;
        default: return 0;
    }
}

// The orientation of the window scene. On iOS 16 and later it comes from the geometry that the observer listens to
static UIInterfaceOrientation sceneOrientation(void) {
    if (@available(iOS 16.0, *)) {
        return windowScene.effectiveGeometry.interfaceOrientation;
    }
    return windowScene.interfaceOrientation;
}

static void sendDisplay(void) {
    UIScreen *screen = UIScreen.mainScreen;
    BOOL landscape = windowScene != nil
            ? UIInterfaceOrientationIsLandscape(sceneOrientation())
            : screen.bounds.size.width > screen.bounds.size.height;
    UITraitCollection *traits = windowScene != nil ? windowScene.traitCollection : screen.traitCollection;
    // nativeBounds stays upright
    CGSize upright = screen.nativeBounds.size;
    // Body is 17 at the default text size
    double fontScale = [UIFont preferredFontForTextStyle:UIFontTextStyleBody].pointSize / 17;
    mobile_platform_display(mobile_platform_thread(),
            (int) (landscape ? upright.height : upright.width), (int) (landscape ? upright.width : upright.height),
            screen.nativeScale, fontScale, landscape, windowScene != nil ? displayRotationOf(sceneOrientation()) : 0,
            traits.userInterfaceStyle == UIUserInterfaceStyleDark,
            UIAccessibilityIsReduceMotionEnabled(), UIAccessibilityPrefersCrossFadeTransitions(), 1);
}

@interface MobilePlatformGeometryObserver : NSObject
@end

@implementation MobilePlatformGeometryObserver

- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change context:(void *)context {
    sendDisplay();
}

@end

static MobilePlatformGeometryObserver *geometryObserver;

// Observes the rotation and the appearance of the window scene. A host may connect the scene after the start, so this
// is called again until there is one
static void observeWindowScene(void) {
    if (windowScene != nil) {
        return;
    }
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if ([scene isKindOfClass:UIWindowScene.class]) {
            windowScene = (UIWindowScene *) scene;
            break;
        }
    }
    if (windowScene == nil) {
        return;
    }
    if (@available(iOS 16.0, *)) {
        geometryObserver = [MobilePlatformGeometryObserver new];
        [windowScene addObserver:geometryObserver forKeyPath:@"effectiveGeometry" options:0 context:NULL];
    }
    if (@available(iOS 17.0, *)) {
        [windowScene registerForTraitChanges:@[UITraitUserInterfaceStyle.class]
                                 withHandler:^(id<UITraitEnvironment> environment, UITraitCollection *previous) {
            sendDisplay();
        }];
    }
}

static void observeAppState(NSNotificationName name, int state) {
    [NSNotificationCenter.defaultCenter addObserverForName:name object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
        mobile_platform_app_state(mobile_platform_thread(), state);
    }];
}

// The ordinals of MobilePlatform.BatteryState
enum { BATTERY_UNKNOWN, BATTERY_CHARGING, BATTERY_DISCHARGING, BATTERY_FULL };

static int batteryState(UIDeviceBatteryState state) {
    switch (state) {
        case UIDeviceBatteryStateUnplugged: return BATTERY_DISCHARGING;
        case UIDeviceBatteryStateCharging: return BATTERY_CHARGING;
        case UIDeviceBatteryStateFull: return BATTERY_FULL;
        default: return BATTERY_UNKNOWN;
    }
}

// iOS does not report the temperature of the battery. The thermal state has the same scale as in MobilePlatform
static void sendPower(void) {
    UIDevice *device = UIDevice.currentDevice;
    float level = device.batteryLevel; // -1 while unknown
    mobile_platform_power(mobile_platform_thread(), level < 0 ? NAN : level * 100.0, NAN, batteryState(device.batteryState),
            (int) NSProcessInfo.processInfo.thermalState);
}

static void observePower(NSNotificationName name) {
    [NSNotificationCenter.defaultCenter addObserverForName:name object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
        sendPower();
    }];
}

// The ordinals of MobilePlatform.Haptic
enum { HAPTIC_TAP, HAPTIC_SELECTION, HAPTIC_LONG_PRESS, HAPTIC_THRESHOLD, HAPTIC_TOGGLE_ON, HAPTIC_TOGGLE_OFF, HAPTIC_SUCCESS,
    HAPTIC_ERROR, HAPTIC_VIBRATE };

// Main thread only. They are kept prepared, so the next feedback does not have to wait for the engine to wake up
static UIImpactFeedbackGenerator *lightGenerator;
static UIImpactFeedbackGenerator *mediumGenerator;
static UISelectionFeedbackGenerator *selectionGenerator;
static UINotificationFeedbackGenerator *notificationGenerator;

// Called by MobilePlatform.playHaptic
void mobile_platform_play_haptic(int kind) {
    if (kind == HAPTIC_VIBRATE) {
        AudioServicesPlaySystemSound(kSystemSoundID_Vibrate);
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        switch (kind) {
            case HAPTIC_SELECTION:
                if (selectionGenerator == nil) {
                    selectionGenerator = [[UISelectionFeedbackGenerator alloc] init];
                }
                [selectionGenerator selectionChanged];
                [selectionGenerator prepare];
                break;
            case HAPTIC_LONG_PRESS:
            case HAPTIC_THRESHOLD:
                if (mediumGenerator == nil) {
                    mediumGenerator = [[UIImpactFeedbackGenerator alloc] initWithStyle:UIImpactFeedbackStyleMedium];
                }
                [mediumGenerator impactOccurred];
                [mediumGenerator prepare];
                break;
            case HAPTIC_SUCCESS:
            case HAPTIC_ERROR:
                if (notificationGenerator == nil) {
                    notificationGenerator = [[UINotificationFeedbackGenerator alloc] init];
                }
                [notificationGenerator notificationOccurred:kind == HAPTIC_SUCCESS
                        ? UINotificationFeedbackTypeSuccess : UINotificationFeedbackTypeError];
                break;
            default:
                if (lightGenerator == nil) {
                    lightGenerator = [[UIImpactFeedbackGenerator alloc] initWithStyle:UIImpactFeedbackStyleLight];
                }
                [lightGenerator impactOccurred];
                [lightGenerator prepare];
                break;
        }
    });
}

// Called by MobilePlatform.clockNanos: mach_absolute_time in ns, the host
// time clock used for the timestamps of capture buffers, CMLogItem, and UITouch
long long mobile_platform_clock_nanos(void) {
    static mach_timebase_info_data_t timebase;
    if (timebase.denom == 0) {
        mach_timebase_info(&timebase);
    }
    return (long long) ((__int128) mach_absolute_time() * timebase.numer / timebase.denom);
}

// Called by MobilePlatform.openAppSettings
void mobile_platform_open_app_settings(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        NSURL *settings = [NSURL URLWithString:UIApplicationOpenSettingsURLString];
        [UIApplication.sharedApplication openURL:settings options:@{} completionHandler:nil];
    });
}

// Called by MobilePlatform.getDateTimePattern from any thread. The styles are the values of NSDateFormatterStyle, and
// UIDatePicker writes with the same pattern. Returns 0 if there is no pattern or if it does not fit
int mobile_platform_date_time_pattern(int dateStyle, int timeStyle, char *chars, int capacity) {
    @autoreleasepool {
        NSDateFormatter *formatter = [[NSDateFormatter alloc] init];
        formatter.locale = NSLocale.currentLocale;
        formatter.dateStyle = (NSDateFormatterStyle) dateStyle;
        formatter.timeStyle = (NSDateFormatterStyle) timeStyle;
        NSString *pattern = formatter.dateFormat ?: @"";
        NSUInteger length = 0;
        NSRange remaining = NSMakeRange(0, 0);
        BOOL converted = [pattern getBytes:chars maxLength:(NSUInteger) capacity usedLength:&length encoding:NSUTF8StringEncoding
                                   options:0 range:NSMakeRange(0, pattern.length) remainingRange:&remaining];
        return converted && remaining.length == 0 ? (int) length : 0;
    }
}

// Called by MobilePlatform.openUrl
void mobile_platform_launch_url(char *url) {
    // the image frees the chars when this returns
    NSString *string = [NSString stringWithUTF8String:url];
    dispatch_async(dispatch_get_main_queue(), ^{
        NSURL *parsed = [NSURL URLWithString:string];
        if (parsed == nil) {
            NSLog(@"mobile-platform: not a URL: %@", string);
            return;
        }
        [UIApplication.sharedApplication openURL:parsed options:@{} completionHandler:^(BOOL success) {
            if (!success) {
                NSLog(@"mobile-platform: no app opens %@", string);
            }
        }];
    });
}

/* The app window */

// The key window of the first window scene, or its first window
UIWindow *mobile_platform_app_window(void) {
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

// The orientations of the root view controller apply while unlocked
static Class lockableClass;
static IMP rootOrientations;
static UIInterfaceOrientationMask lockedOrientations; // 0 while unlocked
static UIInterfaceOrientation orientationBeforeLock;

static UIInterfaceOrientationMask lockableOrientations(UIViewController *controller, SEL _cmd) {
    if (lockedOrientations != 0) {
        return lockedOrientations;
    }
    return ((UIInterfaceOrientationMask (*)(id, SEL)) rootOrientations)(controller, _cmd);
}

static void makeLockable(UIViewController *root) {
    Class rootClass = object_getClass(root);
    if (lockableClass == rootClass) {
        return;
    }
    SEL selector = @selector(supportedInterfaceOrientations);
    Method inherited = class_getInstanceMethod(rootClass, selector);
    rootOrientations = method_getImplementation(inherited);
    class_replaceMethod(rootClass, selector, (IMP) lockableOrientations, method_getTypeEncoding(inherited));
    lockableClass = rootClass;
}

// Landscape left and right swap, because the interface has to turn right when the device is turned to the left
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

// The ordinal of an OrientationLock, 0 for none. If the phone is turned to the left, the interface is in
// landscape right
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

// Called by MobilePlatform.setOrientationLock
void mobile_platform_set_orientation_lock(int lock) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindow *window = mobile_platform_app_window();
        UIViewController *root = window.rootViewController;
        UIInterfaceOrientationMask locked = maskOf(lock);
        // an unlock of an unlocked app leaves it as the system turned it
        if (root == nil || (!locked && !lockedOrientations)) {
            return;
        }
        makeLockable(root);
        if (locked && !lockedOrientations) {
            orientationBeforeLock = window.windowScene.interfaceOrientation;
            // unlockedOrientation reads the orientation of UIDevice, which stays unknown without this call. UIKit
            // counts the calls, and the unlock ends this one.
            [UIDevice.currentDevice beginGeneratingDeviceOrientationNotifications];
        }
        lockedOrientations = locked;
        if (@available(iOS 16.0, *)) {
            [root setNeedsUpdateOfSupportedInterfaceOrientations];
            // the app does not turn by itself when the orientation of the device is allowed again
            UIInterfaceOrientationMask orientations = locked ? locked : unlockedOrientation(root);
            UIWindowSceneGeometryPreferencesIOS *preferences =
                    [[UIWindowSceneGeometryPreferencesIOS alloc] initWithInterfaceOrientations:orientations];
            [window.windowScene requestGeometryUpdateWithPreferences:preferences errorHandler:^(NSError *error) {
                NSLog(@"mobile-platform: no orientation %lu: %@", (unsigned long) orientations, error);
            }];
        } else {
            [UIViewController attemptRotationToDeviceOrientation];
        }
        if (!locked) {
            [UIDevice.currentDevice endGeneratingDeviceOrientationNotifications];
        }
    });
}

// Called by MobilePlatform.setKeepScreenOn
void mobile_platform_set_keep_screen_on(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIApplication.sharedApplication.idleTimerDisabled = on != 0;
    });
}

// The light or dark appearance from mobile_platform_set_appearance. Unspecified follows the phone. Main thread only.
static UIUserInterfaceStyle appStyle = UIUserInterfaceStyleUnspecified;

// The status bar, the keyboard, and the system sheets follow the style of the window
static void applyAppStyle(UIWindow *window) {
    window.overrideUserInterfaceStyle = appStyle;
    [window.rootViewController setNeedsStatusBarAppearanceUpdate];
}

// Called by MobilePlatform.setAppearance: 1 dark, 0 light, -1 follows the system
void mobile_platform_set_appearance(int dark) {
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

// Written into tmp first, so "opened" only ever has whole files. Then moved over a file with the same name.
static NSString *copyOpened(NSURL *url, NSString *name, bool inPlace) {
    NSFileManager *files = NSFileManager.defaultManager;
    NSString *opened = [NSTemporaryDirectory() stringByAppendingPathComponent:@"opened"];
    NSURL *staged = [NSURL fileURLWithPath:[NSTemporaryDirectory() stringByAppendingPathComponent:NSUUID.UUID.UUIDString]];
    __block BOOL copied = NO;
    __block NSError *error = nil;
    if (inPlace) {
        // The original of Files or iCloud, which the coordinator downloads first if it has to
        BOOL scoped = [url startAccessingSecurityScopedResource];
        NSError *coordinatorError = nil;
        [[[NSFileCoordinator alloc] initWithFilePresenter:nil] coordinateReadingItemAtURL:url options:0 error:&coordinatorError
                                                                               byAccessor:^(NSURL *readable) {
            NSError *copyError = nil;
            copied = [files copyItemAtURL:readable toURL:staged error:&copyError];
            error = copyError;
        }];
        if (scoped) {
            [url stopAccessingSecurityScopedResource];
        }
        if (coordinatorError != nil) {
            error = coordinatorError;
        }
    } else {
        NSError *moveError = nil;
        copied = [files moveItemAtURL:url toURL:staged error:&moveError];
        error = moveError;
    }
    if (!copied) {
        NSLog(@"mobile-platform: could not copy %@: %@", url, error);
        return nil;
    }
    NSString *copy = [opened stringByAppendingPathComponent:name];
    [files createDirectoryAtPath:opened withIntermediateDirectories:YES attributes:nil error:nil];
    [files removeItemAtPath:copy error:nil];
    if (![files moveItemAtURL:staged toURL:[NSURL fileURLWithPath:copy] error:&error]) {
        NSLog(@"mobile-platform: could not move %@ into %@: %@", url, opened, error);
        [files removeItemAtURL:staged error:nil];
        return nil;
    }
    return copy;
}

// Names of the files still on their way to the image, main thread only. The copies of separate calls run side by
// side, and two files with the same name that arrive together are both kept, the second as name-1.pdf
static NSMutableSet<NSString *> *arriving;

static NSString *reserveName(NSURL *url) {
    if (arriving == nil) {
        arriving = [NSMutableSet set];
    }
    NSString *original = url.lastPathComponent;
    NSString *name = original;
    for (int n = 1; [arriving containsObject:name]; n++) {
        NSString *numbered = [NSString stringWithFormat:@"%@-%d", original.stringByDeletingPathExtension, n];
        name = original.pathExtension.length > 0 ? [numbered stringByAppendingPathExtension:original.pathExtension] : numbered;
    }
    [arriving addObject:name];
    return name;
}

static void openUrl(NSURL *url) {
    NSString *string = url.absoluteString;
    dispatch_async(dispatch_get_main_queue(), ^{
        mobile_platform_opened_url(mobile_platform_thread(), (char *) string.UTF8String);
    });
}

// Copies the files of one open call one after the other and passes them to the image together
static void openFiles(NSArray<NSURL *> *urls, NSArray<NSNumber *> *inPlace) {
    if (urls.count == 0) {
        return;
    }
    NSMutableArray<NSString *> *names = [NSMutableArray array];
    for (NSURL *url in urls) {
        [names addObject:reserveName(url)];
    }
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
        NSMutableArray<NSString *> *copies = [NSMutableArray array];
        for (NSUInteger i = 0; i < urls.count; i++) {
            NSString *copy = copyOpened(urls[i], names[i], inPlace[i].boolValue);
            if (copy != nil) {
                [copies addObject:copy];
            }
        }
        dispatch_async(dispatch_get_main_queue(), ^{
            [arriving minusSet:[NSSet setWithArray:names]];
            if (copies.count == 0) {
                return;
            }
            char **paths = malloc(copies.count * sizeof(char *));
            for (NSUInteger i = 0; i < copies.count; i++) {
                paths[i] = (char *) copies[i].UTF8String;
            }
            mobile_platform_opened(mobile_platform_thread(), paths, (int) copies.count);
            free(paths);
        });
    });
}

void mobile_platform_handle_open_url(NSURL *url, bool inPlace) {
    if (url.isFileURL) {
        openFiles(@[url], @[@(inPlace)]);
    } else {
        openUrl(url);
    }
}

void mobile_platform_handle_open_url_contexts(NSSet<UIOpenURLContext *> *contexts) {
    NSMutableArray<NSURL *> *files = [NSMutableArray array];
    NSMutableArray<NSNumber *> *inPlace = [NSMutableArray array];
    for (UIOpenURLContext *context in contexts) {
        if (context.URL.isFileURL) {
            [files addObject:context.URL];
            [inPlace addObject:@(context.options.openInPlace)];
        } else {
            openUrl(context.URL);
        }
    }
    openFiles(files, inPlace);
}

// Replaced by mobile_notification_center.m in an image that uses MobileNotifications or MobilePush. It sets the
// delegate of the notification center. The delegate has to be set before the launch ends to get the tap that started
// the app
__attribute__((weak)) void mobile_platform_observe_notifications(void) {
}

// Set by mobile_platform_observe_notifications in mobile_notification_center.m, and NULL in an image without it. Main
// thread only.
static void (*remoteRegistered)(NSData *deviceToken);
static void (*remoteFailed)(NSError *error);
static void (*remoteReceived)(NSDictionary *userInfo);

// Main thread, before the launch ends
void mobile_platform_set_remote_notification_handlers(void (*registered)(NSData *), void (*failed)(NSError *),
        void (*received)(NSDictionary *)) {
    remoteRegistered = registered;
    remoteFailed = failed;
    remoteReceived = received;
}

// Replaced by mobile_push.m in an image that uses MobilePush, which handles the remote notifications of the app
// delegate
__attribute__((weak)) bool mobile_platform_handles_remote_notifications(void) {
    return false;
}

void mobile_platform_did_register_for_remote_notifications(NSData *deviceToken) {
    if (remoteRegistered != NULL) {
        remoteRegistered(deviceToken);
    }
}

void mobile_platform_did_fail_to_register_for_remote_notifications(NSError *error) {
    if (remoteFailed != NULL) {
        remoteFailed(error);
    }
}

void mobile_platform_did_receive_remote_notification(NSDictionary *userInfo) {
    if (remoteReceived != NULL) {
        remoteReceived(userInfo);
    }
}

// Called by MobilePlatform.init on the thread that started the isolate
void mobile_platform_observe(void) {
    if (!NSThread.isMainThread) {
        // UIKit is asked on the main thread. This does not wait, since the main thread may be waiting for this thread
        dispatch_async(dispatch_get_main_queue(), ^{
            mobile_platform_observe();
        });
        return;
    }
    @autoreleasepool {
        mobile_platform_observe_notifications();

        // The ordinals of MobilePlatform.AppState
        observeAppState(UIApplicationDidBecomeActiveNotification, 0);
        observeAppState(UIApplicationWillResignActiveNotification, 1);
        observeAppState(UIApplicationDidEnterBackgroundNotification, 2);
        // MobilePlatform starts with ACTIVE, which is wrong if iOS launched the app into the background
        UIApplicationState state = UIApplication.sharedApplication.applicationState;
        mobile_platform_app_state(mobile_platform_thread(),
                state == UIApplicationStateActive ? 0 : state == UIApplicationStateInactive ? 1 : 2);

        // "iPhone", "iPhone15,2", "iOS", "26.0", "1.2.0", "42". On the simulator, the machine is "arm64" from the Mac
        char machine[64] = {0};
        size_t size = sizeof(machine) - 1;
        if (sysctlbyname("hw.machine", machine, &size, NULL, 0) != 0) {
            machine[0] = 0;
        }
        UIDevice *device = UIDevice.currentDevice;
        NSDictionary *info = NSBundle.mainBundle.infoDictionary;
        NSString *appVersion = [info[@"CFBundleShortVersionString"] description] ?: @"";
        NSString *appBuild = [info[@"CFBundleVersion"] description] ?: @"";
        mobile_platform_device(mobile_platform_thread(), (char *) device.model.UTF8String, machine,
                (char *) device.systemName.UTF8String, (char *) device.systemVersion.UTF8String,
                (char *) appVersion.UTF8String, (char *) appBuild.UTF8String);

        observeWindowScene();
        sendDisplay();

        UIDevice.currentDevice.batteryMonitoringEnabled = YES;
        observePower(UIDeviceBatteryLevelDidChangeNotification);
        observePower(UIDeviceBatteryStateDidChangeNotification);
        observePower(NSProcessInfoThermalStateDidChangeNotification);
        sendPower();

        // There is no observer for a rotation before iOS 16 and for the appearance before iOS 17. On those versions
        // a change is only noticed when the app comes back.
        [NSNotificationCenter.defaultCenter addObserverForName:UIApplicationDidBecomeActiveNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            observeWindowScene();
            sendDisplay();
        }];
        // A start in didFinishLaunching runs before the scene exists, so the display is sent again with the orientation
        // of the scene once it connects
        [NSNotificationCenter.defaultCenter addObserverForName:UISceneWillConnectNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            observeWindowScene();
            sendDisplay();
        }];
        [NSNotificationCenter.defaultCenter addObserverForName:UIAccessibilityReduceMotionStatusDidChangeNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            sendDisplay();
        }];
        [NSNotificationCenter.defaultCenter addObserverForName:UIAccessibilityPrefersCrossFadeTransitionsStatusDidChangeNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            sendDisplay();
        }];
        [NSNotificationCenter.defaultCenter addObserverForName:UIContentSizeCategoryDidChangeNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            sendDisplay();
        }];

        // A window that is shown later gets the style of the app as well
        for (NSNotificationName shown in @[UIWindowDidBecomeVisibleNotification, UIWindowDidBecomeKeyNotification]) {
            [NSNotificationCenter.defaultCenter addObserverForName:shown object:nil
                                                             queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
                if ([note.object isKindOfClass:UIWindow.class]) {
                    applyAppStyle(note.object);
                }
            }];
        }
    }
}
