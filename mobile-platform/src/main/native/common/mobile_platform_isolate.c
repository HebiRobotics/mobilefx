// The image's isolate and the way a thread gets into it, the same on Android and iOS

#include <pthread.h>
#include <stdatomic.h>
#include <stddef.h>
#include "mobile_platform_isolate.h"

#ifdef __ANDROID__
#include <android/log.h>
#define LOG_ERROR(...) __android_log_print(ANDROID_LOG_ERROR, "mobile-platform", __VA_ARGS__)
#else
#include <os/log.h>
#define LOG_ERROR(...) os_log_error(OS_LOG_DEFAULT, "mobile-platform: " __VA_ARGS__)
#endif

// Entry points of MobilePlatform.java, whose header does not exist yet when this compiles
graal_isolatethread_t *mobile_platform_create_isolate(void);
void *mobile_platform_get_isolate(graal_isolatethread_t *thread);
graal_isolatethread_t *mobile_platform_attach_thread(void *isolate);
int mobile_platform_detach_thread(graal_isolatethread_t *thread);
void mobile_platform_init(graal_isolatethread_t *thread, char *tmp, char *files, char *cache, char *nativeLibDir);

// One isolate per process. Each thread that calls into it gets its handle on first use and gives it
// back when it exits
static _Atomic(void *) isolate;
static pthread_key_t attachedThread;
static __thread graal_isolatethread_t *isolateThread;

static void detachThread(void *thread) {
    mobile_platform_detach_thread(thread);
}

graal_isolatethread_t *mobile_platform_start_isolate(const char *tmp, const char *files, const char *cache, const char *nativeLibDir) {
    if (atomic_load(&isolate) != NULL) {
        return mobile_platform_thread();
    }
    graal_isolatethread_t *thread = mobile_platform_create_isolate();
    if (thread == NULL) {
        LOG_ERROR("could not create the isolate");
        return NULL;
    }
    pthread_key_create(&attachedThread, detachThread);
    pthread_setspecific(attachedThread, thread);
    isolateThread = thread;
    mobile_platform_init(thread, (char *) tmp, (char *) files, (char *) cache, (char *) nativeLibDir);
    // Other threads get in from here on, once the image knows its directories
    atomic_store(&isolate, mobile_platform_get_isolate(thread));
    return thread;
}

graal_isolatethread_t *mobile_platform_thread(void) {
    if (isolateThread == NULL) {
        void *started = atomic_load(&isolate);
        graal_isolatethread_t *thread = started == NULL ? NULL : mobile_platform_attach_thread(started);
        if (thread == NULL) {
            LOG_ERROR("could not attach to the image");
            return NULL;
        }
        isolateThread = thread;
        pthread_setspecific(attachedThread, thread);
    }
    return isolateThread;
}
