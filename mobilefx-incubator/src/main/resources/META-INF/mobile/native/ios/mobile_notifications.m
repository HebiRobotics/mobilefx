// iOS natives of MobileNotifications, linked into the image. They use UNUserNotificationCenter. The delegate in
// mobile_notification_center.m passes on the taps, including the one that started the app.

#import <Foundation/Foundation.h>
#import <UserNotifications/UserNotifications.h>
#include "mobile_platform.h"
#include "mobile_notification_center.h"

// An entry point of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

// Entry points of the image, passed by the calls below
typedef void (*OnScheduled)(void *thread, long long request, char *error);
typedef void (*OnPending)(void *thread, long long request, char *records);
typedef void (*OnTap)(void *thread, char *id, char *payload);

// The userInfo key for the record of MobileNotifications.encode. It also marks the requests that belong to the class
static NSString *const RECORD = @"us.hebi.mobile.notification";

// The maximum number of pending requests that iOS keeps for an app. It keeps the soonest ones
#define LIMIT 64

// The fields of a record in their order
#define FIELDS 7
#define TITLE 1
#define BODY 2
#define TIME 3
#define PAYLOAD 4

// Splits the record of a single notification. A null field is NSNull, and an invalid record returns nil. The lengths
// count UTF-16 units, same as in Java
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

// The completion handler runs on a queue of the center and never on the calling thread. The wait has a limit, since the
// notification daemon may not answer and the caller may be the main or the FX thread. No answer means not determined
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

// Called by MobileNotifications on any of its threads
int mobile_notifications_is_enabled(void) {
    return isGranted(authorizationStatus());
}

// iOS shows every notification on time
int mobile_notifications_can_schedule_exact(void) {
    return 1;
}

// The ordinal of PermissionStatus: not determined is DENIED, denied is BLOCKED
int mobile_notifications_permission(void) {
    UNAuthorizationStatus status = authorizationStatus();
    return status == UNAuthorizationStatusNotDetermined ? 1 : isGranted(status) ? 0 : 2;
}

// Returns the answer if the user has already decided. Otherwise this returns -1, and mobile_platform_permission_result
// follows on the main thread
int mobile_notifications_request_permission(long long request) {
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

// The upcall follows on a queue of the center. Notifications that are less than a second away show immediately. Later
// ones use a calendar trigger in UTC. iOS matches it to the second, so the time gets rounded down but is still ahead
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
        // iOS silently drops the latest ones above the limit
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

// Only removes the notifications of the class. Push notifications of the app stay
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

// Earlier taps are passed to the upcall on the calling thread before this returns, and later ones on the main thread.
// The upcall is a function pointer into the image. It stays valid for the whole process, so the handler can keep it
void mobile_notifications_listen_for_taps(OnTap tapUpcall) {
    mobile_notification_center_listen(MOBILE_CENTER_LOCAL_TAP, ^(NSString *identifier, NSDictionary *userInfo, BOOL visible) {
        id record = userInfo[RECORD];
        NSArray *fields = [record isKindOfClass:NSString.class] ? fieldsOf(record) : nil;
        void *thread = mobile_platform_thread();
        if (fields == nil || thread == NULL) {
            return;
        }
        id payload = fields[PAYLOAD];
        tapUpcall(thread, (char *) identifier.UTF8String, payload == NSNull.null ? NULL : (char *) [payload UTF8String]);
    });
}
