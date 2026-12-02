// The notification center's delegate and the app delegate's remote notifications, shared by MobileNotifications
// (mobile_notifications.m) and MobilePush (mobile_push.m): what arrives before one of them listens is kept for it.
#ifndef MOBILE_NOTIFICATION_CENTER_H
#define MOBILE_NOTIFICATION_CENTER_H

#import <Foundation/Foundation.h>

// What the center hands over, by kind
#define MOBILE_CENTER_LOCAL_TAP 0 // a tap on a local notification
#define MOBILE_CENTER_REMOTE_TAP 1 // a tap on the notification of a push message
#define MOBILE_CENTER_REMOTE 2 // a push message that reached the running app
#define MOBILE_CENTER_KINDS 3

// identifier is the notification request's, nil for a push message of the app delegate. visible is whether the app
// was visible when it arrived
typedef void (^MobileCenterHandler)(NSString *identifier, NSDictionary *userInfo, BOOL visible);

// Hands what arrives of a kind to the handler from now on, on the main thread, and the kept ones on the calling thread
// before this returns. The handler is kept for the process, a second call takes the place of the first
void mobile_notification_center_listen(int kind, MobileCenterHandler handler);

// Hands the app delegate's device token, or its error, to the handler from now on, on the main thread. Kept for the
// process, a second call takes the place of the first
void mobile_notification_center_listen_registration(void (^handler)(NSData *token, NSError *error));

#endif
