// Shared by the native files of mobilefx-platform
#ifndef MOBILE_PLATFORM_ISOLATE_H
#define MOBILE_PLATFORM_ISOLATE_H

#include "mobile_platform.h"

// Creates the isolate on the calling thread with the start parameters, and passes the directories of the app to
// mobile_platform_init. Returns the handle of the calling thread, or NULL if there is no isolate. A second call only
// returns the handle.
graal_isolatethread_t *mobile_platform_start_isolate(const char *tmp, const char *files, const char *cache, const char *documents,
        const char *nativeLibDir);

// Whether an added start parameter begins with this, "-Duser.timezone=" for example
int mobile_platform_has_start_param(const char *prefix);

#endif
