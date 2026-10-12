// What mobile-platform's native part offers to the host app and to the other archives linked into
// the same image.
#ifndef MOBILE_PLATFORM_H
#define MOBILE_PLATFORM_H

// As in the image's graal_isolate.h, the first argument of every entry point
typedef struct __graal_isolatethread_t graal_isolatethread_t;

// The calling thread's handle for calls to the image's entry points, on any thread and never kept
// for another one. The first call on a thread attaches it to the isolate of the start, and it
// detaches when the thread exits. NULL before the start or if it could not attach.
graal_isolatethread_t *mobile_platform_thread(void);

#ifdef __APPLE__
// Creates the image's isolate and tells it the app's directories. An iOS host calls it once on its
// main thread before anything else of the image, Android hosts call MobileHost.start. Returns the
// main thread's handle, NULL if there is no isolate.
graal_isolatethread_t *mobile_platform_start(void);
#endif

// Android only from here: the image and Dalvik are two VMs in one process, and these are the way
// from an image thread to Dalvik. Never use one VM's JNIEnv for the other.
#ifdef __ANDROID__
#include <jni.h>

JavaVM *mobile_platform_dalvik_vm(void);

// The application Context, a global ref in Dalvik
jobject mobile_platform_context(void);

// The Activity that was created or resumed last, a global ref in Dalvik that is replaced when the
// Activity changes. NULL while the app has none.
jobject mobile_platform_activity(void);

// Dalvik's JNIEnv for the calling thread, NULL if it could not attach
JNIEnv *mobile_platform_attach_dalvik(int *attached);

// Logs and clears a pending Dalvik exception, detaches if the attach call attached
void mobile_platform_detach_dalvik(JNIEnv *env, int attached);

// Loads one of the app's classes by its dotted name through the Context's class loader, since
// FindClass on a thread that Dalvik did not start only sees the system classes. Returns a global
// ref or NULL.
jclass mobile_platform_load_dalvik_class(const char *className);
#endif

#endif
