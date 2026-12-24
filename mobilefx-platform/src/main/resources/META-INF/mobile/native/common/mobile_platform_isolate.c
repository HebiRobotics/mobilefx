// The isolate of the image and the way a thread gets into it, the same on Android and iOS

#include <pthread.h>
#include <signal.h>
#include <stdatomic.h>
#include <stddef.h>
#include <stdlib.h>
#include <string.h>
#include "mobile_platform_isolate.h"

#ifdef __ANDROID__
#include <android/log.h>
#define LOG_ERROR(...) __android_log_print(ANDROID_LOG_ERROR, "mobile-platform", __VA_ARGS__)
#else
#include <os/log.h>
#define LOG_ERROR(...) os_log_error(OS_LOG_DEFAULT, "mobile-platform: " __VA_ARGS__)
#endif

// The graal_isolate.h of the image is generated after this file compiles, so its functions are declared here. They have
// the prefix of this library (-H:APIFunctionPrefix in native-image.properties), since the default graal_ functions have
// the same names in every image. The struct is graal_create_isolate_params_t up to version 4.
typedef struct {
    int version;
    unsigned long reserved_address_space_size;
    const char *auxiliary_image_path;
    unsigned long auxiliary_image_reserved_space_size;
    int argc;
    char **argv;
    int pkey;
    char ignore_unrecognized_args;
    char _reserved_4;
} create_isolate_params_t;

int mobile_platform_create_isolate(create_isolate_params_t *params, void **isolate, graal_isolatethread_t **thread);
int mobile_platform_attach_thread(void *isolate, graal_isolatethread_t **thread);
int mobile_platform_detach_thread(graal_isolatethread_t *thread);

// Entry point of MobilePlatform.java
void mobile_platform_init(graal_isolatethread_t *thread, char *tmp, char *files, char *cache, char *documents, char *nativeLibDir);

// One isolate per process. A thread gets a handle on the first call into the isolate, and the handle is released when
// the thread exits
static _Atomic(void *) isolate;
static pthread_key_t attachedThread;
static __thread graal_isolatethread_t *isolateThread;

// Held while the isolate is created, so a second thread waits until the first one has started it
static pthread_mutex_t startLock = PTHREAD_MUTEX_INITIALIZER;
static int startFailed;

// argv of the isolate, [0] is the place of the program name
static char **startParams;
static int startParamCount;

static void detachThread(void *thread) {
    mobile_platform_detach_thread(thread);
}

void mobile_platform_add_start_param(const char *param) {
    // The image fails on an unknown -X or -XX: option, but silently drops anything else
    if (strncmp(param, "-D", 2) != 0 && strncmp(param, "-X", 2) != 0) {
        LOG_ERROR("dropped a start parameter that is neither -D, -X nor -XX:");
        return;
    }
    pthread_mutex_lock(&startLock);
    if (atomic_load(&isolate) != NULL || startFailed) {
        LOG_ERROR("dropped a start parameter that came after the start");
    } else {
        startParams = realloc(startParams, (startParamCount + 2) * sizeof(char *));
        startParams[0] = NULL;
        startParams[++startParamCount] = strdup(param);
    }
    pthread_mutex_unlock(&startLock);
}

int mobile_platform_has_start_param(const char *prefix) {
    int found = 0;
    pthread_mutex_lock(&startLock);
    for (int i = 1; i <= startParamCount; i++) {
        found |= strncmp(startParams[i], prefix, strlen(prefix)) == 0;
    }
    pthread_mutex_unlock(&startLock);
    return found;
}

// Called with the lock held
static void createIsolate(const char *tmp, const char *files, const char *cache, const char *documents, const char *nativeLibDir) {
    create_isolate_params_t params = {0};
    params.version = 4;
    if (startParamCount > 0) {
        params.argc = startParamCount + 1;
        params.argv = startParams;
    }
    void *created = NULL;
    graal_isolatethread_t *thread = NULL;
    int code = mobile_platform_create_isolate(&params, &created, &thread);
    if (code == 801) {
        // An iPhone grants less address space than the default isolate reserves
        params.reserved_address_space_size = 2UL << 30;
        code = mobile_platform_create_isolate(&params, &created, &thread);
    }
    if (code != 0) {
        // 22 means that the image does not accept a start parameter. The image prints it on stderr
        LOG_ERROR("could not create the isolate, code %d", code);
        startFailed = 1;
        return;
    }
    pthread_key_create(&attachedThread, detachThread);
    pthread_setspecific(attachedThread, thread);
    isolateThread = thread;
    // A write to a closed socket returns EPIPE instead of ending the process
    signal(SIGPIPE, SIG_IGN);
    mobile_platform_init(thread, (char *) tmp, (char *) files, (char *) cache, (char *) documents, (char *) nativeLibDir);
    // Other threads get in from here on, once the image knows its directories
    atomic_store(&isolate, created);
}

graal_isolatethread_t *mobile_platform_start_isolate(const char *tmp, const char *files, const char *cache, const char *documents,
        const char *nativeLibDir) {
    pthread_mutex_lock(&startLock);
    if (atomic_load(&isolate) == NULL && !startFailed) {
        createIsolate(tmp, files, cache, documents, nativeLibDir);
    }
    pthread_mutex_unlock(&startLock);
    return atomic_load(&isolate) == NULL ? NULL : mobile_platform_thread();
}

graal_isolatethread_t *mobile_platform_thread(void) {
    if (isolateThread == NULL) {
#ifdef __APPLE__
        // Android cannot start by itself, since the directories come from the Context of MobileHost.start
        if (atomic_load(&isolate) == NULL) {
            return mobile_platform_start();
        }
#endif
        void *started = atomic_load(&isolate);
        graal_isolatethread_t *thread = NULL;
        if (started == NULL || mobile_platform_attach_thread(started, &thread) != 0) {
            LOG_ERROR("could not attach to the image");
            return NULL;
        }
        isolateThread = thread;
        pthread_setspecific(attachedThread, thread);
    }
    return isolateThread;
}
