// iOS natives of MobileNotifications, linked into the image: UNUserNotificationCenter, whose delegate
// mobile_platform_observe sets before the launch ends, so the tap that started the app reaches the image as well.

#import <Foundation/Foundation.h>
#import <UserNotifications/UserNotifications.h>
#include <os/lock.h>
#include "mobile_platform.h"

// An entry point of the image, whose header does not exist yet when this compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

// Entry points of the image, which the calls below hand over
typedef void (*OnScheduled)(void *thread, long long request, char *error);
typedef void (*OnPending)(void *thread, long long request, char *records);
typedef void (*OnTap)(void *thread, char *id, char *payload);

// The key of the record of MobileNotifications.encode in a request's userInfo, which marks the requests of the class
static NSString *const RECORD = @"us.hebi.mobile.notification";

// What iOS keeps of an app's pending requests, the soonest ones
#define LIMIT 64

// The fields of a record in their order
#define FIELDS 7
#define TITLE 1
#define BODY 2
#define TIME 3
#define PAYLOAD 4

// A code address in the image, valid for the process, so keeping it past the return is no pointer the caller owns
static OnTap onTap;
static NSMutableArray<NSArray *> *tapsBefore; // id and payload, NSNull for none, until the image listens
static os_unfair_lock tapsLock = OS_UNFAIR_LOCK_INIT; // guards both

// The fields of the one notification of a record, NSNull for null, nil for a record that is not one. Lengths count
// UTF-16 units, as Java's do
static NSArray *fieldsOf(NSString *record) {
    NSMutableArray *fields = [NSMutableArray arrayWithCapacity:FIELDS];
    NSUInteger at = 0;
    for (int i = 0; i < FIELDS; i++) {
        NSRange colon = [record rangeOfString:@":" options:0 range:NSMakeRange(at, record.length - at)];
        if (colon.location == NSNotFound) {
            return nil;
        }
        NSInteger length = [record substringWithRange:NSMakeRange(at, colon.location - at)].integerValue;
        at = colon.location + 1;
        if (length < 0) {
            [fields addObject:NSNull.null];
        } else if (at + length > record.length) {
            return nil;
        } else {
            [fields addObject:[record substringWithRange:NSMakeRange(at, length)]];
            at += length;
        }
    }
    return fields;
}

static NSString *recordOf(UNNotificationRequest *request) {
    id record = request.content.userInfo[RECORD];
    return [record isKindOfClass:NSString.class] ? record : nil;
}

// Any thread
static void tapped(NSString *identifier, NSString *payload) {
    os_unfair_lock_lock(&tapsLock);
    OnTap upcall = onTap;
    if (upcall == NULL) {
        if (tapsBefore == nil) {
            tapsBefore = [NSMutableArray array];
        }
        [tapsBefore addObject:@[identifier, payload ?: NSNull.null]];
    }
    os_unfair_lock_unlock(&tapsLock);
    void *thread = mobile_platform_thread();
    if (upcall != NULL && thread != NULL) {
        upcall(thread, (char *) identifier.UTF8String, payload == nil ? NULL : (char *) payload.UTF8String);
    }
}

// Main thread, the notification center holds it weakly
@interface MobileNotificationsDelegate : NSObject <UNUserNotificationCenterDelegate>
@end

static MobileNotificationsDelegate *centerDelegate; // kept for the process, as the center calls it until the app ends

@implementation MobileNotificationsDelegate

// iOS shows nothing over the app in front unless asked to
- (void)userNotificationCenter:(UNUserNotificationCenter *)center willPresentNotification:(UNNotification *)notification
         withCompletionHandler:(void (^)(UNNotificationPresentationOptions))completionHandler {
    completionHandler(UNNotificationPresentationOptionBanner | UNNotificationPresentationOptionList | UNNotificationPresentationOptionSound);
}

- (void)userNotificationCenter:(UNUserNotificationCenter *)center didReceiveNotificationResponse:(UNNotificationResponse *)response
         withCompletionHandler:(void (^)(void))completionHandler {
    UNNotificationRequest *request = response.notification.request;
    NSString *record = recordOf(request);
    NSArray *fields = record == nil ? nil : fieldsOf(record);
    if (fields != nil && [response.actionIdentifier isEqualToString:UNNotificationDefaultActionIdentifier]) {
        id payload = fields[PAYLOAD];
        tapped(request.identifier, payload == NSNull.null ? nil : payload);
    }
    completionHandler();
}

@end

// mobile_platform_observe on the main thread, before the launch ends when the host starts the image in
// didFinishLaunching. An app that sets a delegate of its own after it takes the taps and the banners in front
void mobile_notifications_observe(void) {
    centerDelegate = [MobileNotificationsDelegate new];
    UNUserNotificationCenter.currentNotificationCenter.delegate = centerDelegate;
}

// The completion handler runs on a queue of the center, never the calling thread. The wait is bounded since the
// caller may be the main or the FX thread and the notification daemon may not answer, which reads as not determined
static UNAuthorizationStatus authorizationStatus(void) {
    __block UNAuthorizationStatus status = UNAuthorizationStatusNotDetermined;
    dispatch_semaphore_t read = dispatch_semaphore_create(0);
    [UNUserNotificationCenter.currentNotificationCenter getNotificationSettingsWithCompletionHandler:^(UNNotificationSettings *settings) {
        status = settings.authorizationStatus;
        dispatch_semaphore_signal(read);
    }];
    if (dispatch_semaphore_wait(read, dispatch_time(DISPATCH_TIME_NOW, 2 * NSEC_PER_SEC)) != 0) {
        NSLog(@"mobile-notifications: the notification settings did not come within 2 s");
        return UNAuthorizationStatusNotDetermined;
    }
    return status;
}

static int isGranted(UNAuthorizationStatus status) {
    return status == UNAuthorizationStatusAuthorized || status == UNAuthorizationStatusProvisional
            || status == UNAuthorizationStatusEphemeral;
}

// MobileNotifications calls these directly, on any of its threads
int mobile_notifications_is_enabled(void) {
    return isGranted(authorizationStatus());
}

// Every notification shows at its time
int mobile_notifications_can_schedule_exact(void) {
    return 1;
}

// The ordinal of PermissionStatus: not determined is DENIED, denied is BLOCKED
int mobile_notifications_permission(void) {
    UNAuthorizationStatus status = authorizationStatus();
    return status == UNAuthorizationStatusNotDetermined ? 1 : isGranted(status) ? 0 : 2;
}

// The answer when the user decided before, otherwise -1 and mobile_platform_permission_result follows on the main
// thread
int mobile_notifications_request(long long request) {
    UNAuthorizationStatus status = authorizationStatus();
    if (status != UNAuthorizationStatusNotDetermined) {
        return isGranted(status);
    }
    [UNUserNotificationCenter.currentNotificationCenter requestAuthorizationWithOptions:UNAuthorizationOptionAlert | UNAuthorizationOptionSound
                                                                      completionHandler:^(BOOL granted, NSError *error) {
        dispatch_async(dispatch_get_main_queue(), ^{
            void *thread = mobile_platform_thread();
            if (thread != NULL) {
                mobile_platform_permission_result(thread, request, granted ? 1 : 0);
            }
        });
    }];
    return -1;
}

static void answerScheduled(OnScheduled onScheduled, long long request, const char *error) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onScheduled(thread, request, (char *) error);
    }
}

// The upcall follows on a queue of the center. A time less than a second ahead shows at once, a later one through a
// calendar trigger in UTC, which iOS matches to the second, so its floored second is always still ahead
void mobile_notifications_schedule(long long request, const char *recordChars, OnScheduled onScheduled) {
    @autoreleasepool {
        NSString *record = mobile_platform_copy_string(recordChars);
        NSArray *fields = record == nil ? nil : fieldsOf(record);
        if (fields == nil) {
            answerScheduled(onScheduled, request, "not a notification record");
            return;
        }
        NSString *identifier = fields[0];
        UNMutableNotificationContent *content = [UNMutableNotificationContent new];
        content.title = fields[TITLE];
        content.body = fields[BODY];
        content.sound = UNNotificationSound.defaultSound;
        content.userInfo = @{RECORD: record};
        NSDate *date = [NSDate dateWithTimeIntervalSince1970:[fields[TIME] longLongValue] / 1000.0];
        UNNotificationTrigger *trigger = nil;
        if (date.timeIntervalSinceNow >= 1) {
            NSCalendar *calendar = [NSCalendar calendarWithIdentifier:NSCalendarIdentifierGregorian];
            calendar.timeZone = [NSTimeZone timeZoneForSecondsFromGMT:0];
            NSDateComponents *components = [calendar components:NSCalendarUnitYear | NSCalendarUnitMonth | NSCalendarUnitDay
                    | NSCalendarUnitHour | NSCalendarUnitMinute | NSCalendarUnitSecond fromDate:date];
            components.timeZone = calendar.timeZone;
            trigger = [UNCalendarNotificationTrigger triggerWithDateMatchingComponents:components repeats:NO];
        }
        UNNotificationRequest *notification = [UNNotificationRequest requestWithIdentifier:identifier content:content trigger:trigger];
        UNUserNotificationCenter *center = UNUserNotificationCenter.currentNotificationCenter;
        // iOS drops the latest ones above its limit without an error
        [center getPendingNotificationRequestsWithCompletionHandler:^(NSArray<UNNotificationRequest *> *pending) {
            BOOL replaces = NO;
            for (UNNotificationRequest *other in pending) {
                replaces |= [other.identifier isEqualToString:identifier];
            }
            if (!replaces && pending.count >= LIMIT) {
                answerScheduled(onScheduled, request, "iOS keeps 64 pending notifications of an app");
                return;
            }
            [center addNotificationRequest:notification withCompletionHandler:^(NSError *error) {
                answerScheduled(onScheduled, request, error == nil ? NULL : error.localizedDescription.UTF8String);
            }];
        }];
    }
}

// The upcall follows on a queue of the center
void mobile_notifications_pending(long long request, OnPending onPending) {
    [UNUserNotificationCenter.currentNotificationCenter getPendingNotificationRequestsWithCompletionHandler:^(NSArray<UNNotificationRequest *> *pending) {
        NSMutableString *records = [NSMutableString string];
        for (UNNotificationRequest *notification in pending) {
            NSString *record = recordOf(notification);
            if (record != nil) {
                [records appendString:record];
            }
        }
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            onPending(thread, request, (char *) records.UTF8String);
        }
    }];
}

void mobile_notifications_cancel(const char *idChars) {
    @autoreleasepool {
        NSString *identifier = mobile_platform_copy_string(idChars);
        if (identifier == nil) {
            return;
        }
        UNUserNotificationCenter *center = UNUserNotificationCenter.currentNotificationCenter;
        [center removePendingNotificationRequestsWithIdentifiers:@[identifier]];
        [center removeDeliveredNotificationsWithIdentifiers:@[identifier]];
    }
}

// Only the class's, a push the app showed stays
void mobile_notifications_cancel_all(void) {
    UNUserNotificationCenter *center = UNUserNotificationCenter.currentNotificationCenter;
    [center getPendingNotificationRequestsWithCompletionHandler:^(NSArray<UNNotificationRequest *> *pending) {
        NSMutableArray<NSString *> *identifiers = [NSMutableArray array];
        for (UNNotificationRequest *notification in pending) {
            if (recordOf(notification) != nil) {
                [identifiers addObject:notification.identifier];
            }
        }
        [center removePendingNotificationRequestsWithIdentifiers:identifiers];
    }];
    [center getDeliveredNotificationsWithCompletionHandler:^(NSArray<UNNotification *> *delivered) {
        NSMutableArray<NSString *> *identifiers = [NSMutableArray array];
        for (UNNotification *notification in delivered) {
            if (recordOf(notification.request) != nil) {
                [identifiers addObject:notification.request.identifier];
            }
        }
        [center removeDeliveredNotificationsWithIdentifiers:identifiers];
    }];
}

// The taps that came before go to the upcall on the calling thread before this returns
void mobile_notifications_listen_for_taps(OnTap tapUpcall) {
    os_unfair_lock_lock(&tapsLock);
    onTap = tapUpcall;
    NSArray<NSArray *> *waiting = tapsBefore;
    tapsBefore = nil;
    os_unfair_lock_unlock(&tapsLock);
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    @autoreleasepool {
        for (NSArray *tap in waiting) {
            NSString *payload = tap[1] == NSNull.null ? nil : tap[1];
            tapUpcall(thread, (char *) [tap[0] UTF8String], payload == nil ? NULL : (char *) payload.UTF8String);
        }
    }
}
