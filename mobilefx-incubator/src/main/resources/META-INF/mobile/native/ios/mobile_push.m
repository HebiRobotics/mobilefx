// iOS natives of MobilePush, linked into the image: APNs through UIApplication. The token, messages, and taps come
// from the app delegate and the notification center's delegate in mobile_notification_center.m.

#import <UIKit/UIKit.h>
#include "mobile_platform.h"
#include "mobile_notification_center.h"

// Entry points of the image, passed by mobile_push_listen
typedef void (*OnToken)(void *thread, char *token, char *error);
typedef void (*OnMessage)(void *thread, char *record, int tapped, int foreground);

// The field format of FieldCodec in the image: the length in UTF-16 units, a colon, and the chars. nil is -1:
static void appendField(NSMutableString *record, NSString *value) {
    if (value == nil) {
        [record appendString:@"-1:"];
    } else {
        [record appendFormat:@"%lu:%@", (unsigned long) value.length, value];
    }
}

// A value of the payload as a string: strings as they are, numbers in decimal, and the rest as JSON
static NSString *stringOf(id value) {
    if ([value isKindOfClass:NSString.class]) {
        return value;
    }
    if ([value isKindOfClass:NSNumber.class]) {
        return [value stringValue];
    }
    if ([NSJSONSerialization isValidJSONObject:value]) {
        NSData *json = [NSJSONSerialization dataWithJSONObject:value options:0 error:nil];
        if (json != nil) {
            return [[NSString alloc] initWithData:json encoding:NSUTF8StringEncoding];
        }
    }
    return [value description];
}

// MobilePush.decode's record: the alert's title and body, then the keys and values outside aps
static NSString *recordOf(NSDictionary *userInfo) {
    NSMutableString *record = [NSMutableString string];
    id aps = userInfo[@"aps"];
    id alert = [aps isKindOfClass:NSDictionary.class] ? aps[@"alert"] : nil;
    if ([alert isKindOfClass:NSDictionary.class]) {
        id title = alert[@"title"];
        id body = alert[@"body"];
        appendField(record, [title isKindOfClass:NSString.class] ? title : nil);
        appendField(record, [body isKindOfClass:NSString.class] ? body : nil);
    } else {
        appendField(record, nil);
        appendField(record, [alert isKindOfClass:NSString.class] ? alert : nil);
    }
    for (id key in userInfo) {
        if (![key isEqual:@"aps"]) {
            appendField(record, stringOf(key));
            appendField(record, stringOf(userInfo[key]));
        }
    }
    return record;
}

// The device token as the lowercase hex that APNs takes
static NSString *hexOf(NSData *token) {
    const unsigned char *bytes = token.bytes;
    NSMutableString *hex = [NSMutableString stringWithCapacity:token.length * 2];
    for (NSUInteger i = 0; i < token.length; i++) {
        [hex appendFormat:@"%02x", bytes[i]];
    }
    return hex;
}

// mobile_platform.m's weak definition returns false. MobileFxHost then picks the app delegate with the remote
// notification methods, and mobilefx_host.m adds them to glass's
bool mobile_platform_handles_remote_notifications(void) {
    return true;
}

// Called by MobilePush on any of its threads. The token follows through the upcall of mobile_push_listen, which
// MobilePush called earlier
void mobile_push_register_apns(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [UIApplication.sharedApplication registerForRemoteNotifications];
    });
}

void mobile_push_unregister(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [UIApplication.sharedApplication unregisterForRemoteNotifications];
    });
}

// The kept messages and taps go to the upcall on the calling thread before this returns, and the later ones and the
// tokens on the main thread. The upcalls are function pointers into the image, valid for the whole process, so the
// handlers can keep them. Called once by MobilePush
void mobile_push_listen(OnToken tokenUpcall, OnMessage messageUpcall) {
    id modes = [NSBundle.mainBundle objectForInfoDictionaryKey:@"UIBackgroundModes"];
    if (![modes isKindOfClass:NSArray.class] || ![modes containsObject:@"remote-notification"]) {
        NSLog(@"mobile-push: the Info.plist's UIBackgroundModes lacks remote-notification, so data messages reach the app only in front");
    }
    mobile_notification_center_listen_registration(^(NSData *token, NSError *error) {
        void *thread = mobile_platform_thread();
        if (thread == NULL) {
            return;
        }
        if (token != nil) {
            tokenUpcall(thread, (char *) hexOf(token).UTF8String, NULL);
        } else {
            tokenUpcall(thread, NULL, (char *) mobile_platform_utf8(error.localizedDescription));
        }
    });
    mobile_notification_center_listen(MOBILE_CENTER_REMOTE_TAP, ^(NSString *identifier, NSDictionary *userInfo, BOOL visible) {
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            messageUpcall(thread, (char *) recordOf(userInfo).UTF8String, 1, 0);
        }
    });
    mobile_notification_center_listen(MOBILE_CENTER_REMOTE, ^(NSString *identifier, NSDictionary *userInfo, BOOL visible) {
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            messageUpcall(thread, (char *) recordOf(userInfo).UTF8String, 0, visible ? 1 : 0);
        }
    });
}
