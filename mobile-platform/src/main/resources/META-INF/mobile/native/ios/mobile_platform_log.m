// System.Logger of the image in os_log, see MobileLogger. The app's bundle id is the subsystem and the
// logger's name the category

#import <Foundation/Foundation.h>
#include <os/log.h>

// System.Logger.Level's ordinals: ALL, TRACE, DEBUG, INFO, WARNING, ERROR. The default type is for what
// may lead to a failure, fault for the system's own
static os_log_type_t typeOf(int level) {
    switch (level) {
        case 0:
        case 1:
        case 2: return OS_LOG_TYPE_DEBUG;
        case 3: return OS_LOG_TYPE_INFO;
        case 4: return OS_LOG_TYPE_DEFAULT;
        default: return OS_LOG_TYPE_ERROR;
    }
}

void *mobile_platform_log_open(char *name) {
    return (__bridge_retained void *) os_log_create(NSBundle.mainBundle.bundleIdentifier.UTF8String, name);
}

// Debug only while a log stream or a profile asks for it, info and up by default
int mobile_platform_log_enabled(void *log, int level) {
    return os_log_type_enabled((__bridge os_log_t) log, typeOf(level));
}

void mobile_platform_log_write(void *log, int level, char *chars, int length) {
    @autoreleasepool {
        NSString *message = [[NSString alloc] initWithBytes:chars length:(NSUInteger) length encoding:NSUTF8StringEncoding];
        os_log_with_type((__bridge os_log_t) log, typeOf(level), "%{public}@", message);
    }
}
