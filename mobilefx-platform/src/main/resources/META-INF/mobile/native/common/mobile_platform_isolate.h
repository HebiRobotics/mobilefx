// Between mobilefx-platform's own native files
#ifndef MOBILE_PLATFORM_ISOLATE_H
#define MOBILE_PLATFORM_ISOLATE_H

#include "mobile_platform.h"

// Creates the isolate on the calling thread with the start parameters and hands the app's directories
// to mobile_platform_init. Returns that thread's handle, NULL if there is no isolate. A second call
// only returns the handle.
graal_isolatethread_t *mobile_platform_start_isolate(const char *tmp, const char *files, const char *cache, const char *documents,
        const char *nativeLibDir);

// Whether a start parameter that was added begins with this, "-Duser.timezone=" for example
int mobile_platform_has_start_param(const char *prefix);

#endif
