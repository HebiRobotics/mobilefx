// Writes the System.Logger messages of the image to logcat, see MobileLogger. The name of the logger is the tag

// __android_log_is_loggable needs Android 11, and the API level of the image is lower
#define __ANDROID_UNAVAILABLE_SYMBOLS_ARE_WEAK__
#include <stdlib.h>
#include <string.h>
#include <android/log.h>

// The ordinals of System.Logger.Level: ALL, TRACE, DEBUG, INFO, WARNING, ERROR
static int priorityOf(int level) {
    switch (level) {
        case 0:
        case 1: return ANDROID_LOG_VERBOSE;
        case 2: return ANDROID_LOG_DEBUG;
        case 3: return ANDROID_LOG_INFO;
        case 4: return ANDROID_LOG_WARN;
        default: return ANDROID_LOG_ERROR;
    }
}

void *mobile_platform_log_open(char *name) {
    return strdup(name);
}

// INFO and up unless setprop log.tag.<name> says otherwise, which the NDK reads from Android 11
int mobile_platform_log_enabled(void *log, int level) {
    if (__builtin_available(android 30, *)) {
        return __android_log_is_loggable(priorityOf(level), log, ANDROID_LOG_INFO);
    }
    return priorityOf(level) >= ANDROID_LOG_INFO;
}

void mobile_platform_log_write(void *log, int level, char *chars, int length) {
    char *message = malloc((size_t) length + 1);
    if (message == NULL) {
        return;
    }
    memcpy(message, chars, (size_t) length);
    message[length] = '\0';
    __android_log_write(priorityOf(level), log, message);
    free(message);
}
