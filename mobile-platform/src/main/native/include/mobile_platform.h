// What mobile-platform's native part offers to the other archives linked into the same image.
// Android only so far: the image and Dalvik are two VMs in one process, and these are the way
// from an image thread to Dalvik. Never use one VM's JNIEnv for the other.
#ifndef MOBILE_PLATFORM_H
#define MOBILE_PLATFORM_H

#ifdef __ANDROID__
#include <jni.h>

JavaVM *mobile_platform_dalvik_vm(void);

// The application Context, a global ref in Dalvik
jobject mobile_platform_context(void);

// The Activity that was created or resumed last, a global ref in Dalvik that is replaced when the
// Activity changes. NULL while the app has none.
jobject mobile_platform_activity(void);

// The calling thread's graal_isolatethread_t* for calls to the image's entry points. The first call
// on a thread attaches it to the one isolate MobileHost.start created, and it detaches when the
// thread exits. NULL before the start or if it could not attach.
void *mobile_platform_thread(void);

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
