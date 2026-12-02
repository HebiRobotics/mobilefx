// iOS natives of MobileBluetooth, linked into the image: a CBCentralManager on a queue of its own, whose delegate calls
// back into the image. The central exists while a listener watches, a scan runs or a permission request waits, and
// creating it is what asks for the permission.

#import <CoreBluetooth/CoreBluetooth.h>
#import <Foundation/Foundation.h>
#include <TargetConditionals.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);
long long mobile_platform_clock_nanos(void);

// Entry points of the image, which mobile_bluetooth_watch and mobile_bluetooth_scan_start hand over
typedef void (*OnAdapterState)(void *thread, int state);
typedef void (*OnScanResult)(void *thread, const char *deviceId, const char *name, int rssi, const char *services,
        const char *data, int length, long long nanos);
typedef void (*OnScanFailed)(void *thread, int failure, const char *reason);

// MobileBluetooth.AdapterState
enum { UNSUPPORTED, UNAUTHORIZED, OFF, ON, UNKNOWN };

// MobileBluetooth's codes of a failed scan
enum { SCAN_UNAUTHORIZED = 1 };

// At most one result per device in this time, except one that brings what the device's results lacked
static const long long MIN_GAP_NS = 100000000LL;

// Past this many devices a scan forgets those not heard within the gap
static const NSUInteger MAX_SEEN = 512;

// Queue only from here on, except the queue itself. Code addresses in the image, valid for the process
static OnAdapterState onAdapterState;
static OnScanResult onScanResult;
static OnScanFailed onScanFailed;

@interface MobileBluetoothDelegate : NSObject <CBCentralManagerDelegate>
@end

// What a scan heard of one device so far: iOS reports the advertisement and the scan response one after the other, each
// with its own keys, and a result carries both. The latest name and data, all services
@interface MobileBluetoothSeen : NSObject
@property(nonatomic) long long nanos; // of the last result, 0 for none yet
@property(nonatomic, copy) NSString *name;
@property(nonatomic, strong) NSMutableOrderedSet<NSString *> *services;
@property(nonatomic, copy) NSData *data;
@end

@implementation MobileBluetoothSeen
@end

static CBCentralManager *central;
static MobileBluetoothDelegate *delegate;
static BOOL watching; // a listener of the adapter's state
static BOOL scanning; // the image wants a scan, which runs while the central is on
static NSArray<CBUUID *> *scanServices; // nil for all
static NSMutableDictionary<NSUUID *, MobileBluetoothSeen *> *seen;
static NSMutableArray<NSNumber *> *pendingRequests;

static const void *queueKey = &queueKey;

static dispatch_queue_t queue(void) {
    static dispatch_queue_t created;
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        created = dispatch_queue_create("mobile-bluetooth", DISPATCH_QUEUE_SERIAL);
        dispatch_queue_set_specific(created, queueKey, (void *) queueKey, NULL);
    });
    return created;
}

static BOOL onQueue(void) {
    return dispatch_get_specific(queueKey) == queueKey;
}

// The class property, from any thread
static BOOL authorized(void) {
    return CBManager.authorization == CBManagerAuthorizationAllowedAlways;
}

static int stateOf(CBManagerState state) {
    switch (state) {
        case CBManagerStateUnsupported:
            return UNSUPPORTED;
        case CBManagerStateUnauthorized:
            return UNAUTHORIZED;
        case CBManagerStatePoweredOff:
            return OFF;
        case CBManagerStatePoweredOn:
            return ON;
        default:
            return UNKNOWN;
    }
}

// Without the system's alert to switch Bluetooth on, the app shows its own from the state
static void createCentral(void) {
    if (central == nil) {
        delegate = [[MobileBluetoothDelegate alloc] init];
        central = [[CBCentralManager alloc] initWithDelegate:delegate queue:queue()
                                                     options:@{CBCentralManagerOptionShowPowerAlertKey: @NO}];
    }
}

static void releaseUnused(void) {
    if (central != nil && !watching && !scanning && pendingRequests.count == 0) {
        central.delegate = nil;
        central = nil;
        delegate = nil;
    }
}

static void updateScan(void) {
    if (scanning && central.state == CBManagerStatePoweredOn) {
        [central scanForPeripheralsWithServices:scanServices options:@{CBCentralManagerScanOptionAllowDuplicatesKey: @YES}];
    }
}

static void reportState(int state) {
    void *thread = (watching || scanning) ? mobile_platform_thread() : NULL;
    if (thread != NULL) {
        onAdapterState(thread, state);
    }
}

static void answerRequests(void) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        for (NSNumber *request in pendingRequests) {
            mobile_platform_permission_result(thread, request.longLongValue, authorized());
        }
    }
    [pendingRequests removeAllObjects];
}

// Advertised UUIDs as UUIDString has them, 16 and 32 bit ones short. Whether one was new
static BOOL addServices(NSMutableOrderedSet<NSString *> *services, NSArray<CBUUID *> *uuids) {
    NSUInteger before = services.count;
    for (CBUUID *uuid in uuids) {
        [services addObject:uuid.UUIDString];
    }
    return services.count > before;
}

@implementation MobileBluetoothDelegate

// Also when the user answered the question that creating the central asked
- (void)centralManagerDidUpdateState:(CBCentralManager *)manager {
    if (manager != central) {
        return;
    }
    if (pendingRequests.count > 0 && CBManager.authorization != CBManagerAuthorizationNotDetermined) {
        answerRequests();
    }
    reportState(stateOf(manager.state));
    updateScan();
    releaseUnused();
}

// The manufacturer data is the company's 16 bit id, little endian, then its data, packed as MobileBluetooth unpacks it
- (void)centralManager:(CBCentralManager *)manager didDiscoverPeripheral:(CBPeripheral *)peripheral
     advertisementData:(NSDictionary<NSString *, id> *)advertisement RSSI:(NSNumber *)rssi {
    int dbm = rssi.intValue;
    if (!scanning || dbm == 127) { // 127: not available
        return;
    }
    long long nanos = mobile_platform_clock_nanos();
    NSString *name = advertisement[CBAdvertisementDataLocalNameKey] ?: peripheral.name;
    NSData *manufacturer = advertisement[CBAdvertisementDataManufacturerDataKey];
    NSMutableData *data = [NSMutableData data];
    if (manufacturer.length >= 2 && manufacturer.length - 2 <= 0xFFFF) {
        unsigned short length = (unsigned short) (manufacturer.length - 2);
        unsigned char header[4] = {
                ((const unsigned char *) manufacturer.bytes)[0], ((const unsigned char *) manufacturer.bytes)[1],
                (unsigned char) (length & 0xFF), (unsigned char) (length >> 8)};
        [data appendBytes:header length:sizeof(header)];
        [data appendBytes:(const unsigned char *) manufacturer.bytes + 2 length:length];
    }
    MobileBluetoothSeen *device = seen[peripheral.identifier];
    if (device == nil) {
        // addresses nearby change every few minutes, so an open scan meets ever new devices
        if (seen.count >= MAX_SEEN) {
            NSSet<NSUUID *> *old = [seen keysOfEntriesPassingTest:^BOOL(NSUUID *key, MobileBluetoothSeen *before,
                    BOOL *stop) {
                return nanos - before.nanos >= MIN_GAP_NS;
            }];
            [seen removeObjectsForKeys:old.allObjects];
        }
        device = [[MobileBluetoothSeen alloc] init];
        device.services = [NSMutableOrderedSet orderedSet];
        seen[peripheral.identifier] = device;
    }
    BOOL more = addServices(device.services, advertisement[CBAdvertisementDataServiceUUIDsKey]);
    more = addServices(device.services, advertisement[CBAdvertisementDataOverflowServiceUUIDsKey]) || more;
    more = more || (name != nil && device.name == nil) || (data.length > 0 && device.data.length == 0);
    if (name != nil) {
        device.name = name;
    }
    if (data.length > 0) {
        device.data = data;
    }
    if (device.nanos != 0 && nanos - device.nanos < MIN_GAP_NS && !more) {
        return;
    }
    device.nanos = nanos;
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    const char *deviceName = device.name == nil ? NULL : device.name.UTF8String;
    const char *deviceServices = [device.services.array componentsJoinedByString:@","].UTF8String;
    onScanResult(thread, peripheral.identifier.UUIDString.UTF8String, deviceName, dbm, deviceServices, device.data.bytes,
            (int) device.data.length, nanos);
}

@end

// Every iPhone and iPad has Bluetooth LE, the simulator none
int mobile_bluetooth_is_available(void) {
#if TARGET_OS_SIMULATOR
    return 0;
#else
    return 1;
#endif
}

// The ordinal of MobileBluetooth.AdapterState. Without the permission UNAUTHORIZED, as only a central tells more, and
// creating one would ask. Otherwise the central's state, UNKNOWN without one, which exists only while a listener
// watches or a scan runs
int mobile_bluetooth_state(void) {
    if (!authorized()) {
        return UNAUTHORIZED;
    }
    if (onQueue()) {
        return central == nil ? UNKNOWN : stateOf(central.state);
    }
    __block int state;
    dispatch_sync(queue(), ^{
        state = central == nil ? UNKNOWN : stateOf(central.state);
    });
    return state;
}

// The ordinal of PermissionStatus: not determined is DENIED, restricted and denied are BLOCKED
int mobile_bluetooth_permission(void) {
    CBManagerAuthorization authorization = CBManager.authorization;
    return authorization == CBManagerAuthorizationNotDetermined ? 1 : authorized() ? 0 : 2;
}

// The answer when the user decided before, otherwise -1 and mobile_platform_permission_result follows on the queue.
// iOS ends an app that creates a central without the usage description, so then nobody is asked
int mobile_bluetooth_request(long long request) {
    if (CBManager.authorization != CBManagerAuthorizationNotDetermined) {
        return authorized();
    }
    if ([NSBundle.mainBundle objectForInfoDictionaryKey:@"NSBluetoothAlwaysUsageDescription"] == nil) {
        NSLog(@"mobile-bluetooth: no NSBluetoothAlwaysUsageDescription in the Info.plist");
        return 0;
    }
    dispatch_async(queue(), ^{
        if (pendingRequests == nil) {
            pendingRequests = [NSMutableArray array];
        }
        [pendingRequests addObject:@(request)];
        if (CBManager.authorization != CBManagerAuthorizationNotDetermined) {
            answerRequests();
            releaseUnused();
            return;
        }
        createCentral();
    });
    return -1;
}

// Reports the current state once a central knows it, at once without the permission
void mobile_bluetooth_watch(OnAdapterState stateUpcall) {
    dispatch_async(queue(), ^{
        onAdapterState = stateUpcall;
        watching = YES;
        if (!authorized()) {
            reportState(UNAUTHORIZED);
        } else if (central == nil) {
            createCentral();
        } else if (central.state != CBManagerStateUnknown) {
            reportState(stateOf(central.state));
        }
    });
}

void mobile_bluetooth_unwatch(void) {
    dispatch_async(queue(), ^{
        watching = NO;
        releaseUnused();
    });
}

// The comma separated service UUIDs, "" for all, copied inside the call. Restarts a running scan, which starts once
// the central is on
void mobile_bluetooth_scan_start(OnAdapterState stateUpcall, OnScanResult resultUpcall, OnScanFailed failedUpcall,
        const char *services) {
    NSMutableArray<CBUUID *> *uuids = [NSMutableArray array];
    for (NSString *service in [mobile_platform_copy_string(services) componentsSeparatedByString:@","]) {
        if (service.length > 0) {
            [uuids addObject:[CBUUID UUIDWithString:service]];
        }
    }
    dispatch_async(queue(), ^{
        onAdapterState = stateUpcall;
        onScanResult = resultUpcall;
        onScanFailed = failedUpcall;
        if (!authorized()) {
            void *thread = mobile_platform_thread();
            if (thread != NULL) {
                onScanFailed(thread, SCAN_UNAUTHORIZED, NULL);
            }
            return;
        }
        scanning = YES;
        scanServices = uuids.count > 0 ? uuids : nil;
        seen = [NSMutableDictionary dictionary];
        createCentral();
        // an existing central that is off or unsupported tells nothing new, the image's update ends the scan
        if (central.state != CBManagerStatePoweredOn && central.state != CBManagerStateUnknown
                && central.state != CBManagerStateResetting) {
            reportState(stateOf(central.state));
        }
        updateScan();
    });
}

void mobile_bluetooth_scan_stop(void) {
    dispatch_async(queue(), ^{
        if (scanning && central.state == CBManagerStatePoweredOn) {
            [central stopScan];
        }
        scanning = NO;
        scanServices = nil;
        seen = nil;
        releaseUnused();
    });
}
