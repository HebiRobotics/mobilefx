// The native API of mobilefx-platform for the host app and for the other archives linked into the
// same image.
#ifndef MOBILE_PLATFORM_H
#define MOBILE_PLATFORM_H

// As in the image's graal_isolate.h, the first argument of every entry point
typedef struct __graal_isolatethread_t graal_isolatethread_t;

// The calling thread's handle for calls to the image's entry points, on any thread. Never keep it
// for another thread. The first call on a thread attaches it to the isolate, and it detaches when the
// thread exits. On iOS the very first call starts the isolate. NULL if there is no isolate or the
// thread could not attach.
graal_isolatethread_t *mobile_platform_thread(void);

// A start parameter in Java command line form, "-Dname=value", "-Xmx256m", or "-XX:Name=value", one
// per call and only before the isolate exists. A parameter the image does not know fails the start. The
// host sets user.timezone, user.language, user.country, user.script, and user.extensions.format to the
// phone's, unless a parameter sets them.
void mobile_platform_add_start_param(const char *param);

// A platform view added by a module below the app's, see NativeViewHandle. Ids start at 1 and are
// never reused. An unknown or closed id does nothing. On any thread, and the view changes on the main thread.
void mobile_platform_native_view_set_frame(int id, double x, double y, double width, double height);
void mobile_platform_native_view_set_shown(int id, int shown);
void mobile_platform_native_view_set_interactive(int id, int interactive);
void mobile_platform_native_view_set_appearance(int id, int appearance);
void mobile_platform_native_view_close(int id);

#ifdef __APPLE__
// Creates the image's isolate and passes it the app's directories, as the first
// mobile_platform_thread() does as well. Android hosts call MobileHost.start. Called on the main thread,
// the image knows the device and the display when this returns. From any other thread it knows them
// once the main thread gets to it. Returns the calling thread's handle, NULL if there is no isolate.
graal_isolatethread_t *mobile_platform_start(void);

#ifdef __OBJC__
#import <Foundation/Foundation.h>

// A copy of a C string, nil for NULL or bytes that are not UTF-8
static inline NSString *mobile_platform_copy_string(const char *string) {
    return string == NULL ? nil : [NSString stringWithUTF8String:string];
}

// The bytes of a string for an upcall, "" for nil. The image copies them before they are released
static inline const char *mobile_platform_utf8(NSString *string) {
    return string == nil ? "" : string.UTF8String;
}

@class UIOpenURLContext;

// Passes on the files and URLs that another app opened this one with. The contexts are the openURLContexts of a scene,
// or the urlContexts of its connection options if the open started the app. Returns immediately. Main thread only.
// Files go to the file open listeners of the image (MobilePlatform.addFileOpenListener), all files of a call together.
// Each original is copied under its security scope into "opened" in the temp directory. A copy that the system left in
// Documents/Inbox is moved there instead. The entry point mobile_platform_opened then gets the files that could be
// copied. Their order is undefined, because a set has no order.
// A URL that is not a file, such as one with a custom scheme, goes unchanged to the URL open listeners
// (MobilePlatform.addUrlOpenListener).
void mobile_platform_handle_open_url_contexts(NSSet<UIOpenURLContext *> *contexts);

// The same for a single URL, which is a file or a universal link (the webpageURL of an NSUserActivity). inPlace is the
// openInPlace option of the URL. The file is copied if it is true and moved if it is false. Other URLs ignore it.
// Returns immediately. Call it on the main thread for a file, and on any thread for other URLs.
void mobile_platform_handle_open_url(NSURL *url, bool inPlace);

// The app delegate's calls about remote notifications, for MobilePush of mobilefx-incubator. MobileFxHost's app
// delegate makes them, and so does glass's after the JavaFX launch, through mobilefx_host.m. A host with an app
// delegate of its own calls each from the delegate method of the same name, on the main thread. They do nothing in
// an image without MobilePush or MobileNotifications, and the app needs the aps-environment entitlement.
// application:didRegisterForRemoteNotificationsWithDeviceToken:
void mobile_platform_did_register_for_remote_notifications(NSData *deviceToken);
// application:didFailToRegisterForRemoteNotificationsWithError:
void mobile_platform_did_fail_to_register_for_remote_notifications(NSError *error);
// application:didReceiveRemoteNotification:fetchCompletionHandler:, a background push that reached the running app. The
// host calls the completion handler with UIBackgroundFetchResultNoData right after, since the image runs nothing for it
void mobile_platform_did_receive_remote_notification(NSDictionary *userInfo);
// Whether the image has MobilePush, known at link time and callable before the image starts. Only then does
// MobileFxHost pick an app delegate with the methods above, and mobilefx_host.m add them to glass's, since UIKit
// otherwise warns about a missing remote-notification background mode. mobile_platform.m defines it weak and false,
// and mobilefx-incubator's mobile_push.m replaces it
bool mobile_platform_handles_remote_notifications(void);

// Sets the notification center's delegate, called by mobile_platform.m on the main thread before the launch ends.
// mobile_platform.m defines it weak and empty, and mobilefx-incubator's mobile_notification_center.m replaces it in
// an image with MobileNotifications or MobilePush
void mobile_platform_observe_notifications(void);

// Defined in mobile_platform.m and called by mobile_notification_center.m from mobile_platform_observe_notifications on
// the main thread. From then on the calls above go to these handlers
void mobile_platform_set_remote_notification_handlers(void (*registered)(NSData *), void (*failed)(NSError *),
        void (*received)(NSDictionary *));

@class UIView;
@class UIWindow;

// A platform view below the app, for a NativeViewHandle. Any thread. Returns the id at once, from 1
// and never reused. create runs once on the main thread, right away when called on the main thread, and
// is then released. The view goes where the host's parent puts it, or without a parent into the app's window
// above its views. A frame or shown state set before that is kept. close, nil for none, runs once on the
// main thread with the view when the id is closed, before the view leaves its superview.
int mobile_platform_native_view_add(UIView *(^create)(void), void (^close)(UIView *view));

// Main thread: from now on insert puts each view in place. Views added before are inserted again at
// once, in the order of their ids.
void mobile_platform_native_view_set_parent(void (^insert)(UIView *view));

// Any thread, once: from now on set_frame, set_shown, and set_interactive are kept, the latest of each
// per id, until a host takes them. close stays immediate and drops what was kept for its id.
void mobile_platform_native_view_defer(void);

// Any thread: what the setters kept since the last take, nil for nothing
id mobile_platform_native_view_take(void) NS_RETURNS_RETAINED;

// Main thread: applies a take. nil does nothing, and ids closed since are skipped. Each view's change nests
// a transaction, so inside the caller's transaction the change shows when the caller's transaction commits.
void mobile_platform_native_view_apply(id taken);

// Any thread: whether a view is shown with a frame that is not empty
int mobile_platform_native_view_any_shown(void);

// Main thread: the view of an id, nil for none and before its create ran
UIView *mobile_platform_native_view_get(int id);

// Main thread: the id of the topmost shown interactive view at a point in another view's coordinates, 0 for
// none
int mobile_platform_native_view_at(UIView *view, double x, double y);

// The key window of the first window scene, or its first window, nil without one. Main thread only.
UIWindow *mobile_platform_app_window(void);
#endif
#endif

// Android only from here: the image and Dalvik are two VMs in one process, and these functions lead
// from an image thread to Dalvik. Never use one VM's JNIEnv for the other.
#ifdef __ANDROID__
#include <jni.h>

JavaVM *mobile_platform_dalvik_vm(void);

// The application Context, a global ref in Dalvik
jobject mobile_platform_context(void);

// The Activity that was created or resumed last, a global ref in Dalvik that is replaced when the
// Activity changes. NULL while the app has none.
jobject mobile_platform_activity(void);

// Dalvik's JNIEnv for the calling thread, NULL if it could not attach. A thread attached by this stays attached
// until the thread ends, so attached is always 0
JNIEnv *mobile_platform_attach_dalvik(int *attached);

// Logs and clears a pending Dalvik exception, and detaches if the attach call attached
void mobile_platform_detach_dalvik(JNIEnv *env, int attached);

// Loads one of the app's classes by its dotted name through the Context's class loader, since
// FindClass on a thread that Dalvik did not start only sees the system classes. Returns a global
// ref or NULL.
jclass mobile_platform_load_dalvik_class(const char *className);

// Dalvik's JNIEnv for a call of a static method of one of the app's classes, NULL if there is none. The
// class is loaded once into the caller's cache, which starts out NULL. Pair it with
// mobile_platform_detach_dalvik.
JNIEnv *mobile_platform_find_dalvik(const char *className, jclass *cache, const char *method, const char *signature,
        jmethodID *id, int *attached);

// Calls a void static method, found as mobile_platform_find_dalvik finds it, and detaches. Does nothing without
// Dalvik. The arguments go through C's varargs as for CallStaticVoidMethod, cast to their jint, jlong, jdouble,
// jboolean, or jobject, except a String, which takes a const char * of standard UTF-8, NULL for null. At most 16
// parameters.
void mobile_platform_call_dalvik(const char *className, jclass *cache, const char *method, const char *signature, ...);

// The same for a static method that returns an int, 0 without Dalvik
jint mobile_platform_call_dalvik_int(const char *className, jclass *cache, const char *method, const char *signature,
        ...);

// The same for a static method that returns a boolean, false without Dalvik
jboolean mobile_platform_call_dalvik_boolean(const char *className, jclass *cache, const char *method,
        const char *signature, ...);

// A Dalvik string as the standard UTF-8 that the image reads, since GetStringUTFChars returns
// modified UTF-8. NULL for NULL, and the caller frees the result.
char *mobile_platform_utf8_chars(JNIEnv *env, jstring string);

// A Dalvik string from the image's standard UTF-8, since NewStringUTF takes modified UTF-8. Returns
// a local ref, NULL for NULL.
jstring mobile_platform_new_string(JNIEnv *env, const char *utf8);
#endif

#endif
