// The delegate of the notification center for MobileNotifications and MobilePush, linked into an image that uses either
// one. mobile_platform_observe sets it before the launch ends, so the image also gets the tap that started the app. It
// also makes the remote notifications of the app delegate arrive here.

#import <UIKit/UIKit.h>
#import <UserNotifications/UserNotifications.h>
#include <os/lock.h>
#include "mobile_platform.h"
#include "mobile_notification_center.h"

static MobileCenterHandler handlers[MOBILE_CENTER_KINDS];
static NSMutableArray<NSArray *> *kept[MOBILE_CENTER_KINDS]; // identifier (NSNull for none), userInfo, visible per kind
static void (^registration)(NSData *token, NSError *error);
static os_unfair_lock lock = OS_UNFAIR_LOCK_INIT; // guards the three variables above

// Main thread
static void passEvent(int kind, NSString *identifier, NSDictionary *userInfo) {
    BOOL visible = UIApplication.sharedApplication.applicationState != UIApplicationStateBackground;
    os_unfair_lock_lock(&lock);
    MobileCenterHandler handler = handlers[kind];
    if (handler == nil) {
        if (kept[kind] == nil) {
            kept[kind] = [NSMutableArray array];
        }
        [kept[kind] addObject:@[identifier ?: NSNull.null, userInfo ?: @{}, @(visible)]];
    }
    os_unfair_lock_unlock(&lock);
    if (handler != nil) {
        handler(identifier, userInfo ?: @{}, visible);
    }
}

static BOOL isListening(int kind) {
    os_unfair_lock_lock(&lock);
    BOOL listening = handlers[kind] != nil;
    os_unfair_lock_unlock(&lock);
    return listening;
}

static BOOL isRemote(UNNotification *notification) {
    return [notification.request.trigger isKindOfClass:UNPushNotificationTrigger.class];
}

// Main thread, the notification center holds it weakly
@interface MobileNotificationCenterDelegate : NSObject <UNUserNotificationCenterDelegate>
@end

static MobileNotificationCenterDelegate *centerDelegate; // kept for the process, as the center calls it until the app ends

@implementation MobileNotificationCenterDelegate

// By default iOS shows nothing while the app is in front, so this asks for a banner. If MobilePush listens, a push
// message goes there and nothing is shown. Background pushes are skipped here, because the app delegate gets them
- (void)userNotificationCenter:(UNUserNotificationCenter *)center willPresentNotification:(UNNotification *)notification
         withCompletionHandler:(void (^)(UNNotificationPresentationOptions))completionHandler {
    if (isRemote(notification) && isListening(MOBILE_CENTER_REMOTE)) {
        NSDictionary *userInfo = notification.request.content.userInfo;
        id aps = userInfo[@"aps"];
        id background = [aps isKindOfClass:NSDictionary.class] ? aps[@"content-available"] : nil;
        if (![background respondsToSelector:@selector(intValue)] || [background intValue] != 1) {
            passEvent(MOBILE_CENTER_REMOTE, notification.request.identifier, userInfo);
        }
        completionHandler(UNNotificationPresentationOptionNone);
        return;
    }
    completionHandler(UNNotificationPresentationOptionBanner | UNNotificationPresentationOptionList | UNNotificationPresentationOptionSound);
}

- (void)userNotificationCenter:(UNUserNotificationCenter *)center didReceiveNotificationResponse:(UNNotificationResponse *)response
         withCompletionHandler:(void (^)(void))completionHandler {
    if ([response.actionIdentifier isEqualToString:UNNotificationDefaultActionIdentifier]) {
        UNNotificationRequest *request = response.notification.request;
        passEvent(isRemote(response.notification) ? MOBILE_CENTER_REMOTE_TAP : MOBILE_CENTER_LOCAL_TAP, request.identifier,
                request.content.userInfo);
    }
    completionHandler();
}

@end

// The next three functions handle the calls of the app delegate, on the main thread
static void onRegistered(NSData *token) {
    os_unfair_lock_lock(&lock);
    void (^handler)(NSData *, NSError *) = registration;
    os_unfair_lock_unlock(&lock);
    if (handler != nil) {
        handler(token, nil);
    }
}

static void onRegistrationFailed(NSError *error) {
    os_unfair_lock_lock(&lock);
    void (^handler)(NSData *, NSError *) = registration;
    os_unfair_lock_unlock(&lock);
    if (handler != nil) {
        handler(nil, error);
    }
}

static void onRemoteNotification(NSDictionary *userInfo) {
    passEvent(MOBILE_CENTER_REMOTE, nil, userInfo);
}

// Called by mobile_platform_observe on the main thread. This is before the launch ends if the host starts the image in
// didFinishLaunching. If an app sets a custom delegate later, that one gets the taps and decides about the banners
void mobile_platform_observe_notifications(void) {
    centerDelegate = [MobileNotificationCenterDelegate new];
    UNUserNotificationCenter.currentNotificationCenter.delegate = centerDelegate;
    mobile_platform_set_remote_notification_handlers(onRegistered, onRegistrationFailed, onRemoteNotification);
}

void mobile_notification_center_listen(int kind, MobileCenterHandler handler) {
    os_unfair_lock_lock(&lock);
    handlers[kind] = handler;
    NSArray<NSArray *> *waiting = kept[kind];
    kept[kind] = nil;
    os_unfair_lock_unlock(&lock);
    @autoreleasepool {
        for (NSArray *arrival in waiting) {
            handler(arrival[0] == NSNull.null ? nil : arrival[0], arrival[1], [arrival[2] boolValue]);
        }
    }
}

void mobile_notification_center_listen_registration(void (^handler)(NSData *token, NSError *error)) {
    os_unfair_lock_lock(&lock);
    registration = handler;
    os_unfair_lock_unlock(&lock);
}
