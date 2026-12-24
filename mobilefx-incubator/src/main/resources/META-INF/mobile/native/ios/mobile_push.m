// iOS natives of MobilePush, linked into the image. They register for APNs with UIApplication. The token, messages,
// and taps come from the app delegate and from the delegate of the notification center (mobile_notification_center.m).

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

// Converts a value of the payload to a string. Strings stay as they are, numbers are decimal, and the rest is JSON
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

// The record for MobilePush.decode: the title and body of the alert, and then the keys and values outside of aps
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

// The device token in lowercase hex, which is the format for APNs
static NSString *hexOf(NSData *token) {
    const unsigned char *bytes = token.bytes;
    NSMutableString *hex = [NSMutableString stringWithCapacity:token.length * 2];
    for (NSUInteger i = 0; i < token.length; i++) {
        [hex appendFormat:@"%02x", bytes[i]];
    }
    return hex;
}

// Replaces the weak definition in mobile_platform.m that returns false. MobileFxHost then picks the app delegate with
// the remote notification methods, and mobilefx_host.m adds them to the app delegate of glass
bool mobile_platform_handles_remote_notifications(void) {
    return true;
}

// Called by MobilePush on any of its threads. The token arrives in the upcall of mobile_push_listen, which MobilePush
// calls before this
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

// Called once by MobilePush. Kept messages and taps are passed to the upcall on the calling thread before this returns.
// Later ones and the tokens arrive on the main thread. The upcalls are function pointers into the image. They stay
// valid for the whole process, so the handlers can keep them
void mobile_push_listen(OnToken tokenUpcall, OnMessage messageUpcall) {
    id modes = [NSBundle.mainBundle objectForInfoDictionaryKey:@"UIBackgroundModes"];
    if (![modes isKindOfClass:NSArray.class] || ![modes containsObject:@"remote-notification"]) {
        NSLog(@"mobile-push: UIBackgroundModes in the Info.plist does not contain remote-notification, so data messages only reach the app while it is in the foreground");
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
