// The native API of mobilefx-platform for the host app and for the other archives linked into the
// same image.
#ifndef MOBILE_PLATFORM_H
#define MOBILE_PLATFORM_H

// The first argument of every entry point, declared like in the graal_isolate.h of the image
typedef struct __graal_isolatethread_t graal_isolatethread_t;

// Returns the handle of the calling thread for calls to the entry points of the image, on any thread. Never keep it for
// another thread. The first call on a thread attaches the thread to the isolate, and it detaches when the thread exits.
// On iOS the very first call starts the isolate. Returns NULL if there is no isolate or if the thread could not attach.
graal_isolatethread_t *mobile_platform_thread(void);

// Adds a start parameter in the form of the Java command line, such as "-Dname=value", "-Xmx256m", or "-XX:Name=value".
// One per call, and only before the isolate exists. An -X or -XX option that the image does not know fails the start,
// and a parameter that does not start with -D or -X is dropped with an error in the log. The host sets user.timezone,
// user.language, user.country, user.script, and user.extensions.format to the values of the phone, unless a parameter
// sets them.
void mobile_platform_add_start_param(const char *param);

// A native view that a module added below the view of the app, see NativeViewHandle. Ids start at 1 and are never
// reused. An unknown or closed id does nothing. Can be called on any thread, and the view changes on the main thread.
void mobile_platform_native_view_set_frame(int id, double x, double y, double width, double height);
void mobile_platform_native_view_set_shown(int id, int shown);
void mobile_platform_native_view_set_interactive(int id, int interactive);
void mobile_platform_native_view_set_appearance(int id, int appearance);
void mobile_platform_native_view_close(int id);

#ifdef __APPLE__
// Creates the isolate of the image and passes the directories of the app. The first mobile_platform_thread() does the
// same. After a call on the main thread, the image knows the device and the display when this returns. After a call on
// any other thread, it knows them once the main thread gets to it. Returns the handle of the calling thread, or NULL if
// there is no isolate. Android hosts call MobileHost.start instead.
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

// The calls of the app delegate about remote notifications, for MobilePush in mobilefx-incubator. The app delegate of
// MobileFxHost makes them, and after the JavaFX launch the one of glass does so through mobilefx_host.m. A host with a
// custom app delegate calls each of them from the delegate method in the comment above it, on the main thread. They do
// nothing in an image without MobilePush or MobileNotifications, and the app needs the aps-environment entitlement.
// application:didRegisterForRemoteNotificationsWithDeviceToken:
void mobile_platform_did_register_for_remote_notifications(NSData *deviceToken);
// application:didFailToRegisterForRemoteNotificationsWithError:
void mobile_platform_did_fail_to_register_for_remote_notifications(NSError *error);
// application:didReceiveRemoteNotification:fetchCompletionHandler:, a background push that reached the running app. The
// host calls the completion handler with UIBackgroundFetchResultNoData right after, since the image runs nothing for it
void mobile_platform_did_receive_remote_notification(NSDictionary *userInfo);
// Whether the image has MobilePush. This is known at link time and can be called before the image starts. If so,
// MobileFxHost picks an app delegate with the methods above, and mobilefx_host.m adds them to the delegate of glass.
// Without MobilePush they are left out, because UIKit would warn about a missing remote-notification background mode.
// mobile_platform.m has a weak definition that returns false, and mobile_push.m in mobilefx-incubator replaces it
bool mobile_platform_handles_remote_notifications(void);

// Sets the delegate of the notification center. mobile_platform.m calls this on the main thread before the launch ends,
// and has a weak definition that does nothing. In an image with MobileNotifications or MobilePush,
// mobile_notification_center.m in mobilefx-incubator replaces it
void mobile_platform_observe_notifications(void);

// Defined in mobile_platform.m and called by mobile_notification_center.m from mobile_platform_observe_notifications on
// the main thread. From then on the calls above go to these handlers
void mobile_platform_set_remote_notification_handlers(void (*registered)(NSData *), void (*failed)(NSError *),
        void (*received)(NSDictionary *));

@class UIView;
@class UIWindow;

// Adds a native view below the app for a NativeViewHandle. Can be called on any thread, and returns the id immediately.
// Ids start at 1 and are never reused. create runs once on the main thread, right away if this is called on the main
// thread, and is then released. The view goes where the parent of the host puts it. Without a parent it goes into the
// window of the app, above the existing views. A frame or shown state that was set before create ran is kept. close can
// be nil. It runs once on the main thread with the view when the id is closed, before the view leaves its superview.
int mobile_platform_native_view_add(UIView *(^create)(void), void (^close)(UIView *view));

// Main thread: sets the block that puts each view in place from now on. Views that were added before are inserted again
// immediately, in the order of their ids.
void mobile_platform_native_view_set_parent(void (^insert)(UIView *view));

// Any thread, once: from now on set_frame, set_shown, and set_interactive are kept, the latest of each
// per id, until a host takes them. close stays immediate and drops what was kept for its id.
void mobile_platform_native_view_defer(void);

// Any thread: what the setters kept since the last take, nil for nothing
id mobile_platform_native_view_take(void) NS_RETURNS_RETAINED;

// Main thread: applies the result of a take. nil does nothing, and ids that were closed since are skipped. The change
// of each view is a nested transaction, so inside a transaction of the caller the change shows when the caller
// commits.
void mobile_platform_native_view_apply(id taken);

// Any thread: whether a view is shown with a frame that is not empty
int mobile_platform_native_view_any_shown(void);

// Main thread: the view of an id, nil for none and before its create ran
UIView *mobile_platform_native_view_get(int id);

// Main thread: the id of the topmost shown interactive view at a point in the coordinates of another
// view, 0 for none
int mobile_platform_native_view_at(UIView *view, double x, double y);

// The key window of the first window scene, or its first window, nil without one. Main thread only.
UIWindow *mobile_platform_app_window(void);
#endif
#endif

// Android only from here: the image and Dalvik are two VMs in one process, and these functions lead
// from an image thread to Dalvik. Never use the JNIEnv of one VM for the other.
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

// Logs and clears a pending Dalvik exception. Call this after the last use of the JNIEnv, with the value of attached
// from the attach call. The thread stays attached until it ends.
void mobile_platform_detach_dalvik(JNIEnv *env, int attached);

// Loads a class of the app by its dotted name through the class loader of the Context, since FindClass only sees the
// system classes on a thread that Dalvik did not start. Returns a global ref or NULL.
jclass mobile_platform_load_dalvik_class(const char *className);

// Dalvik's JNIEnv for calling a static method in a class of the app, NULL if there is none. The class is loaded once
// and kept in the cache of the caller, which starts out NULL. Pair it with mobile_platform_detach_dalvik.
JNIEnv *mobile_platform_find_dalvik(const char *className, jclass *cache, const char *method, const char *signature,
        jmethodID *id, int *attached);

// Calls a static void method. The method is found like in mobile_platform_find_dalvik, and nothing happens
// without Dalvik. The arguments are C varargs like for CallStaticVoidMethod, cast to jint, jlong, jdouble, jboolean, or
// jobject. A String takes a const char * of standard UTF-8 instead, with NULL for null. At most 16 parameters.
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

// A Dalvik string from the standard UTF-8 of the image, since NewStringUTF takes modified UTF-8. Returns
// a local ref, NULL for NULL.
jstring mobile_platform_new_string(JNIEnv *env, const char *utf8);
#endif

#endif
