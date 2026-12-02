// The notification center's delegate of MobileNotifications and MobilePush, linked into an image that uses either:
// mobile_platform_observe sets it before the launch ends, so the tap that started the app reaches the image as well,
// and the remote notifications of the app delegate come here from then on.

#import <UIKit/UIKit.h>
#import <UserNotifications/UserNotifications.h>
#include <os/lock.h>
#include "mobile_platform.h"
#include "mobile_notification_center.h"

// mobile_platform.m's, which hands the app delegate's remote notification calls to these from now on
void mobile_platform_set_remote_notification_handlers(void (*registered)(NSData *), void (*failed)(NSError *),
        void (*received)(NSDictionary *));

static MobileCenterHandler handlers[MOBILE_CENTER_KINDS];
static NSMutableArray<NSArray *> *kept[MOBILE_CENTER_KINDS]; // identifier (NSNull for none), userInfo, visible per kind
static void (^registration)(NSData *token, NSError *error);
static os_unfair_lock lock = OS_UNFAIR_LOCK_INIT; // guards the three

// Main thread
static void arrived(int kind, NSString *identifier, NSDictionary *userInfo) {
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

// iOS shows nothing over the app in front unless asked to. A push message goes to MobilePush instead once it listens,
// a background one through the app delegate
- (void)userNotificationCenter:(UNUserNotificationCenter *)center willPresentNotification:(UNNotification *)notification
         withCompletionHandler:(void (^)(UNNotificationPresentationOptions))completionHandler {
    if (isRemote(notification) && isListening(MOBILE_CENTER_REMOTE)) {
        NSDictionary *userInfo = notification.request.content.userInfo;
        id aps = userInfo[@"aps"];
        id background = [aps isKindOfClass:NSDictionary.class] ? aps[@"content-available"] : nil;
        if (![background respondsToSelector:@selector(intValue)] || [background intValue] != 1) {
            arrived(MOBILE_CENTER_REMOTE, notification.request.identifier, userInfo);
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
        arrived(isRemote(response.notification) ? MOBILE_CENTER_REMOTE_TAP : MOBILE_CENTER_LOCAL_TAP, request.identifier,
                request.content.userInfo);
    }
    completionHandler();
}

@end

// The app delegate's, main thread
static void registered(NSData *token) {
    os_unfair_lock_lock(&lock);
    void (^handler)(NSData *, NSError *) = registration;
    os_unfair_lock_unlock(&lock);
    if (handler != nil) {
        handler(token, nil);
    }
}

static void failed(NSError *error) {
    os_unfair_lock_lock(&lock);
    void (^handler)(NSData *, NSError *) = registration;
    os_unfair_lock_unlock(&lock);
    if (handler != nil) {
        handler(nil, error);
    }
}

static void received(NSDictionary *userInfo) {
    arrived(MOBILE_CENTER_REMOTE, nil, userInfo);
}

// mobile_platform_observe on the main thread, before the launch ends when the host starts the image in
// didFinishLaunching. An app that sets a delegate of its own after it takes the taps and the banners in front
void mobile_notifications_observe(void) {
    centerDelegate = [MobileNotificationCenterDelegate new];
    UNUserNotificationCenter.currentNotificationCenter.delegate = centerDelegate;
    mobile_platform_set_remote_notification_handlers(registered, failed, received);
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
