// iOS natives of MobileSettings, linked into the image: NSUserDefaults' standard defaults, which are
// thread-safe, on the calling thread. getKeys and clear see only the app's persistent domain.

#import <Foundation/Foundation.h>
#include <string.h>

// The image frees its strings when it returns
static NSString *toNSString(char *chars) {
    return [NSString stringWithUTF8String:chars];
}

// Copies up to capacity bytes. Their length
static int copyBytes(NSData *data, char *bytes, int capacity) {
    int length = (int) data.length;
    if (length > 0) {
        memcpy(bytes, data.bytes, (size_t) (length < capacity ? length : capacity));
    }
    return length;
}

// MobileSettings in the image calls these directly, with the codes of MobileSettings.kind0
int mobile_settings_kind(char *key) {
    @autoreleasepool { // a thread of the image has none
        id value = [NSUserDefaults.standardUserDefaults objectForKey:toNSString(key)];
        if (value == nil) {
            return 0;
        } else if ([value isKindOfClass:NSString.class]) {
            return 1;
        } else if (![value isKindOfClass:NSNumber.class]) {
            return 5;
        } else if (CFGetTypeID((__bridge CFTypeRef) value) == CFBooleanGetTypeID()) {
            return 2;
        }
        return CFNumberIsFloatType((__bridge CFNumberRef) value) ? 4 : 3;
    }
}

int mobile_settings_get_string(char *key, char *chars, int capacity) {
    @autoreleasepool {
        id value = [NSUserDefaults.standardUserDefaults objectForKey:toNSString(key)];
        if (![value isKindOfClass:NSString.class]) {
            return -1;
        }
        return copyBytes([(NSString *) value dataUsingEncoding:NSUTF8StringEncoding], chars, capacity);
    }
}

int mobile_settings_get_boolean(char *key) {
    @autoreleasepool {
        return [NSUserDefaults.standardUserDefaults boolForKey:toNSString(key)];
    }
}

long long mobile_settings_get_long(char *key) {
    @autoreleasepool {
        id value = [NSUserDefaults.standardUserDefaults objectForKey:toNSString(key)];
        return [value isKindOfClass:NSNumber.class] ? [(NSNumber *) value longLongValue] : 0;
    }
}

double mobile_settings_get_double(char *key) {
    @autoreleasepool {
        return [NSUserDefaults.standardUserDefaults doubleForKey:toNSString(key)];
    }
}

void mobile_settings_put_string(char *key, char *value) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults setObject:toNSString(value) forKey:toNSString(key)];
    }
}

void mobile_settings_put_boolean(char *key, int value) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults setBool:value != 0 forKey:toNSString(key)];
    }
}

void mobile_settings_put_long(char *key, long long value) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults setObject:[NSNumber numberWithLongLong:value] forKey:toNSString(key)];
    }
}

void mobile_settings_put_double(char *key, double value) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults setDouble:value forKey:toNSString(key)];
    }
}

void mobile_settings_remove(char *key) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults removeObjectForKey:toNSString(key)];
    }
}

void mobile_settings_clear(void) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults removePersistentDomainForName:NSBundle.mainBundle.bundleIdentifier];
    }
}

void mobile_settings_flush(void) {
    @autoreleasepool {
        [NSUserDefaults.standardUserDefaults synchronize];
    }
}

// The keys in UTF-8, each ended by a 0
int mobile_settings_keys(char *chars, int capacity) {
    @autoreleasepool {
        NSDictionary *domain = [NSUserDefaults.standardUserDefaults persistentDomainForName:NSBundle.mainBundle.bundleIdentifier];
        NSMutableData *keys = [NSMutableData data];
        for (NSString *key in domain) {
            NSData *bytes = [key dataUsingEncoding:NSUTF8StringEncoding];
            [keys appendData:bytes];
            [keys appendBytes:"" length:1];
        }
        return copyBytes(keys, chars, capacity);
    }
}
