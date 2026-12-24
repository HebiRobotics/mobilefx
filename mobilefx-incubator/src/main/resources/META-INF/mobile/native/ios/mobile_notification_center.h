// The delegate of the notification center and the remote notifications of the app delegate, shared by
// MobileNotifications (mobile_notifications.m) and MobilePush (mobile_push.m). Events that arrive before a class
// listens are kept for it.
#ifndef MOBILE_NOTIFICATION_CENTER_H
#define MOBILE_NOTIFICATION_CENTER_H

#import <Foundation/Foundation.h>

// The kinds of events
#define MOBILE_CENTER_LOCAL_TAP 0 // a tap on a local notification
#define MOBILE_CENTER_REMOTE_TAP 1 // a tap on the notification of a push message
#define MOBILE_CENTER_REMOTE 2 // a push message that reached the running app
#define MOBILE_CENTER_KINDS 3

// identifier is from the notification request, or nil for a push message from the app delegate. visible is whether the
// app was visible when the event arrived
typedef void (^MobileCenterHandler)(NSString *identifier, NSDictionary *userInfo, BOOL visible);

// Passes all future events of a kind to the handler on the main thread. Kept events are passed on the calling thread
// before this returns. The handler is kept for the process, and a second call replaces the first one
void mobile_notification_center_listen(int kind, MobileCenterHandler handler);

// Passes the device token or the error from the app delegate to the handler on the main thread. The handler is kept for
// the process, and a second call replaces the first one
void mobile_notification_center_listen_registration(void (^handler)(NSData *token, NSError *error));

#endif
