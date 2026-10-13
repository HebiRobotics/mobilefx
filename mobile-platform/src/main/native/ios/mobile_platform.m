// iOS host side of mobile-platform, linked into the image. It asks UIKit for the directories, the
// device, the display and the app state itself, so the host only calls mobile_platform_start.

#import <UIKit/UIKit.h>
#include <sys/sysctl.h>
#include "mobile_platform_isolate.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_platform_app_state(void *thread, int state);
void mobile_platform_device(void *thread, char *kind, char *model, char *os, char *version);
void mobile_platform_display(void *thread, int widthPixels, int heightPixels, double density, int landscape, int dark,
        int reducedMotion);

// A system property for the image, unless a start parameter of the app sets it
static void addProperty(NSString *name, NSString *value) {
    NSString *prefix = [NSString stringWithFormat:@"-D%@=", name];
    if (!mobile_platform_has_start_param(prefix.UTF8String)) {
        mobile_platform_add_start_param([prefix stringByAppendingString:value].UTF8String);
    }
}

// One part of the locale, with its .format property where the formats differ. A part the app set
// stands for both, as a -D does on the JDK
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

// The image's JDK finds neither on iOS and starts in GMT and English. The first preferred language is
// the default locale, the current locale with the region's formats is Locale.Category.FORMAT
static void addLocaleParams(void) {
    addProperty(@"user.timezone", NSTimeZone.localTimeZone.name);
    NSLocale *format = NSLocale.currentLocale;
    NSString *language = NSLocale.preferredLanguages.firstObject;
    NSLocale *display = language == nil ? format : [NSLocale localeWithLocaleIdentifier:language];
    addLocalePart(@"language", display.languageCode ?: @"", format.languageCode ?: @"");
    // "en" alone gets the region of the current locale, as in the JDK's java_props_macosx.c
    addLocalePart(@"country", display.countryCode ?: format.countryCode ?: @"", format.countryCode ?: @"");
    addLocalePart(@"script", display.scriptCode ?: @"", format.scriptCode ?: @"");
    // 24-Hour Time is no part of the locale's names. Its "j" pattern follows the setting, "HH 'Uhr'" or "h a",
    // and becomes the format locale's hour cycle. An app's user.extensions stands for the format one too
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
        // A later call finds the isolate there, which takes no more parameters
        static dispatch_once_t localeParams;
        dispatch_once(&localeParams, ^{
            addLocaleParams();
        });
        NSString *files = NSSearchPathForDirectoriesInDomains(NSLibraryDirectory, NSUserDomainMask, YES).firstObject;
        NSString *cache = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, YES).firstObject;
        NSString *frameworks = NSBundle.mainBundle.privateFrameworksPath ?: NSBundle.mainBundle.bundlePath;
        return mobile_platform_start_isolate(NSTemporaryDirectory().UTF8String, files.UTF8String, cache.UTF8String,
                frameworks.UTF8String);
    }
}

// The first window scene, a phone has one. Kept for good, since it is observed
static UIWindowScene *windowScene;

static void sendDisplay(void) {
    UIScreen *screen = UIScreen.mainScreen;
    BOOL landscape = windowScene != nil
            ? UIInterfaceOrientationIsLandscape(windowScene.interfaceOrientation)
            : screen.bounds.size.width > screen.bounds.size.height;
    UITraitCollection *traits = windowScene != nil ? windowScene.traitCollection : screen.traitCollection;
    // nativeBounds stays upright
    CGSize upright = screen.nativeBounds.size;
    mobile_platform_display(mobile_platform_thread(),
            (int) (landscape ? upright.height : upright.width), (int) (landscape ? upright.width : upright.height),
            screen.nativeScale, landscape, traits.userInterfaceStyle == UIUserInterfaceStyleDark,
            UIAccessibilityIsReduceMotionEnabled());
}

@interface MobilePlatformGeometryObserver : NSObject
@end

@implementation MobilePlatformGeometryObserver

- (void)observeValueForKeyPath:(NSString *)keyPath ofObject:(id)object change:(NSDictionary *)change context:(void *)context {
    sendDisplay();
}

@end

static MobilePlatformGeometryObserver *geometryObserver;

// A rotation and the appearance as they happen need the scene, which a host may connect after the start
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

// MobilePlatform.init in the image calls this directly, on the thread that started the isolate
void mobile_platform_observe(void *thread) {
    if (!NSThread.isMainThread) {
        // UIKit is asked on the main thread. Not waited for, it may be waiting for this thread
        dispatch_async(dispatch_get_main_queue(), ^{
            mobile_platform_observe(mobile_platform_thread());
        });
        return;
    }
    @autoreleasepool {
        // The ints of MobilePlatform in the image
        observeAppState(UIApplicationDidBecomeActiveNotification, 0);
        observeAppState(UIApplicationWillResignActiveNotification, 1);
        observeAppState(UIApplicationDidEnterBackgroundNotification, 2);

        // "iPhone", "iPhone15,2", "iOS", "26.0". The simulator's machine is the Mac's, "arm64"
        char machine[64] = {0};
        size_t size = sizeof(machine) - 1;
        if (sysctlbyname("hw.machine", machine, &size, NULL, 0) != 0) {
            machine[0] = 0;
        }
        UIDevice *device = UIDevice.currentDevice;
        mobile_platform_device(thread, (char *) device.model.UTF8String, machine,
                (char *) device.systemName.UTF8String, (char *) device.systemVersion.UTF8String);

        observeWindowScene();
        sendDisplay();

        // Before iOS 16 and 17 the only moment that tells: a changed setting is seen when the app comes back
        [NSNotificationCenter.defaultCenter addObserverForName:UIApplicationDidBecomeActiveNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            observeWindowScene();
            sendDisplay();
        }];
        [NSNotificationCenter.defaultCenter addObserverForName:UIAccessibilityReduceMotionStatusDidChangeNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *note) {
            sendDisplay();
        }];
    }
}
