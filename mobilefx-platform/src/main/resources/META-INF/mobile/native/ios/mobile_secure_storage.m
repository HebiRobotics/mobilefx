// iOS natives of MobileSecureStorage, linked into the image: generic passwords of the service "mobile-secure-storage"
// in the Keychain of the app, on the calling thread. They are readable after the first unlock since the phone started,
// so a background refresh can use them. They are never synced or restored onto another device.

#import <Foundation/Foundation.h>
#import <Security/Security.h>
#include <string.h>

static NSString *const service = @"mobile-secure-storage";

// The query of one item, or of all with a nil key. The image frees the key when it returns
static NSMutableDictionary *query(char *key) {
    NSMutableDictionary *query = [@{
            (__bridge id) kSecClass: (__bridge id) kSecClassGenericPassword,
            (__bridge id) kSecAttrService: service,
    } mutableCopy];
    if (key != NULL) {
        query[(__bridge id) kSecAttrAccount] = [NSString stringWithUTF8String:key];
    }
    return query;
}

// Copies up to capacity bytes. Returns their length
static int copyBytes(NSData *data, char *bytes, int capacity) {
    int length = (int) data.length;
    if (length > 0) {
        memcpy(bytes, data.bytes, (size_t) (length < capacity ? length : capacity));
    }
    return length;
}

// Called by MobileSecureStorage
int mobile_secure_storage_get(char *key, char *bytes, int capacity) {
    @autoreleasepool { // a thread of the image has none
        NSMutableDictionary *search = query(key);
        search[(__bridge id) kSecReturnData] = @YES;
        search[(__bridge id) kSecMatchLimit] = (__bridge id) kSecMatchLimitOne;
        CFTypeRef result = NULL;
        OSStatus status = SecItemCopyMatching((__bridge CFDictionaryRef) search, &result);
        if (status != errSecSuccess) {
            if (status != errSecItemNotFound) {
                NSLog(@"mobile-secure-storage: could not read %s: %d", key, (int) status);
            }
            return -1;
        }
        NSData *data = (__bridge_transfer NSData *) result;
        return copyBytes(data, bytes, capacity);
    }
}

int mobile_secure_storage_put(char *key, char *bytes, int length) {
    @autoreleasepool {
        NSData *data = [NSData dataWithBytes:bytes length:(NSUInteger) length];
        NSDictionary *update = @{
                (__bridge id) kSecValueData: data,
                (__bridge id) kSecAttrAccessible: (__bridge id) kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        };
        OSStatus status = SecItemUpdate((__bridge CFDictionaryRef) query(key), (__bridge CFDictionaryRef) update);
        if (status == errSecItemNotFound) {
            NSMutableDictionary *add = query(key);
            [add addEntriesFromDictionary:update];
            status = SecItemAdd((__bridge CFDictionaryRef) add, NULL);
        }
        if (status != errSecSuccess) {
            NSLog(@"mobile-secure-storage: could not keep %s: %d", key, (int) status);
            return 0;
        }
        return 1;
    }
}

void mobile_secure_storage_remove(char *key) {
    @autoreleasepool {
        SecItemDelete((__bridge CFDictionaryRef) query(key));
    }
}

// On iOS a delete removes every item that matches
void mobile_secure_storage_clear(void) {
    @autoreleasepool {
        SecItemDelete((__bridge CFDictionaryRef) query(NULL));
    }
}

// The keys in UTF-8, each ended by a 0
int mobile_secure_storage_keys(char *chars, int capacity) {
    @autoreleasepool {
        NSMutableDictionary *search = query(NULL);
        search[(__bridge id) kSecReturnAttributes] = @YES;
        search[(__bridge id) kSecMatchLimit] = (__bridge id) kSecMatchLimitAll;
        CFTypeRef result = NULL;
        NSMutableData *keys = [NSMutableData data];
        if (SecItemCopyMatching((__bridge CFDictionaryRef) search, &result) == errSecSuccess) {
            NSArray<NSDictionary *> *items = (__bridge_transfer NSArray *) result;
            for (NSDictionary *item in items) {
                NSString *account = item[(__bridge id) kSecAttrAccount];
                [keys appendData:[account dataUsingEncoding:NSUTF8StringEncoding]];
                [keys appendBytes:"" length:1];
            }
        }
        return copyBytes(keys, chars, capacity);
    }
}
