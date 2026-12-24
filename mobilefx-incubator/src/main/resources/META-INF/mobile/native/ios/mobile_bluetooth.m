// iOS natives of MobileBluetooth and BleConnection, linked into the image. They use a CBCentralManager on a separate
// queue. The delegate of the central is also the delegate of the connected peripherals and calls back into the image.
// Creating the central shows the permission request. The central only exists while there is a listener, a scan, a
// connection (also one that is still connecting), or a waiting permission request.

#import <CoreBluetooth/CoreBluetooth.h>
#import <Foundation/Foundation.h>
#include <TargetConditionals.h>
#include "mobile_platform.h"
#include "mobile_bluetooth_ring.h"

// Entry points of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);
long long mobile_platform_clock_nanos(void);

// Entry points of the image, passed by mobile_bluetooth_watch and mobile_bluetooth_scan_start
typedef void (*OnAdapterState)(void *thread, int state);
typedef void (*OnScanResult)(void *thread, const char *deviceId, const char *name, int rssi, const char *services,
        const char *data, int length, long long nanos);
typedef void (*OnScanFailed)(void *thread, int failure, const char *reason);

// Entry points of the image, passed by mobile_bluetooth_connect
typedef void (*OnConnection)(void *thread, int connection, int code, const char *reason);
typedef void (*OnResult)(void *thread, int connection, long long request, int code, const char *bytes, int length,
        const char *reason);

// MobileBluetooth.AdapterState
enum { UNSUPPORTED, UNAUTHORIZED, OFF, ON, UNKNOWN };

// BleConnection.DONE and the failure codes of MobileBluetooth for a scan or a connection
enum { DONE = -1, CODE_UNSUPPORTED = 0, CODE_UNAUTHORIZED = 1, CODE_BLUETOOTH_OFF = 2, CODE_FAILED = 4 };

// The kinds of requests of a connection
enum { DISCOVER, READ, WRITE, WRITE_WITHOUT_RESPONSE, SUBSCRIBE };

// The minimum time between two results of a device. Results that add missing data are reported earlier
static const long long MIN_GAP_NS = 100000000LL;

// If a scan has seen more devices than this, it forgets those that were not seen within the gap
static const NSUInteger MAX_SEEN = 512;

// Everything below runs on the queue, except for the queue itself. The function pointers into the image stay valid for
// the whole process
static OnAdapterState onAdapterState;
static OnScanResult onScanResult;
static OnScanFailed onScanFailed;
static OnConnection onConnection;
static OnResult onResult;

@interface MobileBluetoothDelegate : NSObject <CBCentralManagerDelegate, CBPeripheralDelegate>
@end

// A request of a connection that waits for the answer of iOS
@interface MobileBluetoothRequest : NSObject
@property(nonatomic) long long number;
@property(nonatomic) int kind;
@property(nonatomic, strong) CBCharacteristic *characteristic; // nil for a discovery
@property(nonatomic, copy) NSData *value; // for a write
@end

@implementation MobileBluetoothRequest
@end

// A connection of the image. It exists from the connect until the connection ends or the image disconnects it
@interface MobileBluetoothConnection : NSObject
@property(nonatomic) int number;
@property(nonatomic, strong) NSUUID *identifier;
@property(nonatomic, strong) CBPeripheral *peripheral; // nil until the central is on
@property(nonatomic) BOOL connected; // reported to the image
@property(nonatomic) BOOL discovering;
@property(nonatomic) int servicesLeft; // services that the discovery still needs the characteristics of
@property(nonatomic, strong) NSMutableArray<MobileBluetoothRequest *> *requests; // iOS answers in order per kind
@property(nonatomic, strong) NSMutableArray<MobileBluetoothRequest *> *unsent; // writes without response, wait for room
@property(nonatomic, strong) NSMapTable<CBCharacteristic *, NSNumber *> *packetIds; // of the subscribed ones
@end

@implementation MobileBluetoothConnection
@end

// Everything that a scan has received from a device so far. iOS reports the advertisement and the scan response one
// after the other with different keys, and a result combines both. This keeps the latest name and data, and all
// services
@interface MobileBluetoothDevice : NSObject
@property(nonatomic) long long nanos; // time of the last result, 0 if there is none yet
@property(nonatomic, copy) NSString *name;
@property(nonatomic, strong) NSMutableOrderedSet<NSString *> *services;
@property(nonatomic, copy) NSData *data;
@end

@implementation MobileBluetoothDevice
@end

static CBCentralManager *central;
static MobileBluetoothDelegate *delegate;
static BOOL watching; // whether there is a listener for the adapter state
static BOOL scanning; // the image wants a scan, which runs while the central is on
static NSArray<CBUUID *> *scanServices; // nil for all
static NSMutableDictionary<NSUUID *, MobileBluetoothDevice *> *seen;
static NSMutableArray<NSNumber *> *pendingRequests;
static NSMutableDictionary<NSNumber *, MobileBluetoothConnection *> *connections; // by the number of the image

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

static BOOL isOnQueue(void) {
    return dispatch_get_specific(queueKey) == queueKey;
}

// From any thread, because it only reads a class property
static BOOL isAuthorized(void) {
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

// Turns off the system alert for switching Bluetooth on, because apps can show a message based on the adapter state
static void createCentral(void) {
    if (central == nil) {
        delegate = [[MobileBluetoothDelegate alloc] init];
        central = [[CBCentralManager alloc] initWithDelegate:delegate queue:queue()
                                                     options:@{CBCentralManagerOptionShowPowerAlertKey: @NO}];
    }
}

static void releaseUnused(void) {
    if (central != nil && !watching && !scanning && pendingRequests.count == 0 && connections.count == 0) {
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
            mobile_platform_permission_result(thread, request.longLongValue, isAuthorized());
        }
    }
    [pendingRequests removeAllObjects];
}

// Adds advertised UUIDs in the format of UUIDString, which is short for 16 and 32 bit UUIDs. Returns whether any was
// new
static BOOL addServices(NSMutableOrderedSet<NSString *> *services, NSArray<CBUUID *> *uuids) {
    NSUInteger before = services.count;
    for (CBUUID *uuid in uuids) {
        [services addObject:uuid.UUIDString];
    }
    return services.count > before;
}

// The functions for connections below run on the queue

static void reportConnection(int connection, int code, NSString *reason) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onConnection(thread, connection, code, reason == nil ? NULL : reason.UTF8String);
    }
}

static void answer(int connection, long long request, int code, NSData *value, NSString *reason) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onResult(thread, connection, request, code, value.length > 0 ? (const char *) value.bytes : "", (int) value.length,
                reason == nil ? NULL : reason.UTF8String);
    }
}

// The failure code for a state of the central other than on
static int codeOf(CBManagerState state) {
    switch (state) {
        case CBManagerStateUnsupported:
            return CODE_UNSUPPORTED;
        case CBManagerStateUnauthorized:
            return CODE_UNAUTHORIZED;
        case CBManagerStatePoweredOff:
            return CODE_BLUETOOTH_OFF;
        default:
            return CODE_FAILED;
    }
}

// Frees the peripheral without a report. The central is released afterwards if nothing else uses it
static void removeConnection(MobileBluetoothConnection *connection) {
    [connections removeObjectForKey:@(connection.number)];
    CBPeripheral *peripheral = connection.peripheral;
    if (peripheral != nil) {
        if (central.state == CBManagerStatePoweredOn && peripheral.state != CBPeripheralStateDisconnected) {
            [central cancelPeripheralConnection:peripheral];
        }
        peripheral.delegate = nil;
        connection.peripheral = nil;
    }
    // later, since this may have been called from a callback of the central
    dispatch_async(queue(), ^{
        releaseUnused();
    });
}

// Ends the connection and reports it. The image then fails the requests of the connection
static void endConnection(MobileBluetoothConnection *connection, int code, NSString *reason) {
    removeConnection(connection);
    reportConnection(connection.number, code, reason);
}

static MobileBluetoothConnection *connectionOf(CBPeripheral *peripheral) {
    for (MobileBluetoothConnection *connection in connections.objectEnumerator) {
        if (connection.peripheral == peripheral) {
            return connection;
        }
    }
    return nil;
}

// Connects to a peripheral that iOS knows by the id. The central has to be on
static void startConnect(MobileBluetoothConnection *connection) {
    NSArray<CBPeripheral *> *known = [central retrievePeripheralsWithIdentifiers:@[connection.identifier]];
    if (known.count == 0) {
        endConnection(connection, CODE_FAILED, @"iOS does not know this device yet. Scan for it first");
        return;
    }
    connection.peripheral = known.firstObject;
    connection.peripheral.delegate = delegate;
    [central connectPeripheral:connection.peripheral options:nil];
}

// The peripherals get no callback when Bluetooth turns off or restarts, but their connections are gone
static void updateConnections(CBManagerState state) {
    for (MobileBluetoothConnection *connection in connections.allValues) {
        if (state == CBManagerStatePoweredOn) {
            if (connection.peripheral == nil) {
                startConnect(connection);
            }
        } else if (state != CBManagerStateUnknown && (state != CBManagerStateResetting || connection.peripheral != nil)) {
            endConnection(connection, codeOf(state), state == CBManagerStateResetting ? @"Bluetooth restarted" : nil);
        }
    }
}

// Expands 16 and 32 bit UUIDs to the full UUID, which is the format of the image
static NSString *fullUuid(CBUUID *uuid) {
    NSString *text = uuid.UUIDString;
    if (text.length == 4) {
        return [NSString stringWithFormat:@"0000%@-0000-1000-8000-00805F9B34FB", text];
    }
    if (text.length == 8) {
        return [NSString stringWithFormat:@"%@-0000-1000-8000-00805F9B34FB", text];
    }
    return text;
}

static BOOL sameUuid(CBUUID *uuid, NSString *text) {
    return [fullUuid(uuid) caseInsensitiveCompare:text] == NSOrderedSame;
}

// Returns the connection if it is connected. Otherwise the request fails and this returns nil
static MobileBluetoothConnection *connectedFor(int connection, long long request) {
    MobileBluetoothConnection *open = connections[@(connection)];
    if (open == nil || !open.connected) {
        answer(connection, request, CODE_FAILED, nil, @"not connected");
        return nil;
    }
    return open;
}

// Returns the first characteristic with this UUID in the first service with this UUID. Without one the request fails
// and this returns nil
static CBCharacteristic *characteristicFor(MobileBluetoothConnection *connection, long long request, NSString *service,
        NSString *characteristic) {
    for (CBService *found in connection.peripheral.services) {
        if (sameUuid(found.UUID, service)) {
            for (CBCharacteristic *candidate in found.characteristics) {
                if (sameUuid(candidate.UUID, characteristic)) {
                    return candidate;
                }
            }
            break;
        }
    }
    answer(connection.number, request, CODE_FAILED, nil,
            [NSString stringWithFormat:@"no characteristic %@ in service %@. It does not exist, or the services were not discovered yet",
                    characteristic, service]);
    return nil;
}

static MobileBluetoothRequest *newRequest(long long number, int kind, CBCharacteristic *characteristic, NSData *value) {
    MobileBluetoothRequest *request = [[MobileBluetoothRequest alloc] init];
    request.number = number;
    request.kind = kind;
    request.characteristic = characteristic;
    request.value = value;
    return request;
}

// Removes and returns the oldest waiting request of this kind for the characteristic, nil if there is none
static MobileBluetoothRequest *takeRequest(MobileBluetoothConnection *connection, int kind,
        CBCharacteristic *characteristic) {
    for (MobileBluetoothRequest *request in connection.requests) {
        if (request.kind == kind && request.characteristic == characteristic) {
            MobileBluetoothRequest *taken = request; // a strong reference, since the loop variable does not retain it
            [connection.requests removeObject:taken];
            return taken;
        }
    }
    return nil;
}

// "service:characteristic/bits,...;..." with the bits of BleCharacteristic
static NSData *encodeServices(CBPeripheral *peripheral) {
    NSMutableString *text = [NSMutableString string];
    for (CBService *service in peripheral.services) {
        [text appendFormat:@"%@%@:", text.length == 0 ? @"" : @";", service.UUID.UUIDString];
        NSString *separator = @"";
        for (CBCharacteristic *characteristic in service.characteristics) {
            CBCharacteristicProperties properties = characteristic.properties;
            int bits = ((properties & CBCharacteristicPropertyRead) != 0 ? 1 : 0)
                    | ((properties & CBCharacteristicPropertyWrite) != 0 ? 2 : 0)
                    | ((properties & CBCharacteristicPropertyWriteWithoutResponse) != 0 ? 4 : 0)
                    | ((properties & CBCharacteristicPropertyNotify) != 0 ? 8 : 0)
                    | ((properties & CBCharacteristicPropertyIndicate) != 0 ? 16 : 0);
            [text appendFormat:@"%@%@/%d", separator, characteristic.UUID.UUIDString, bits];
            separator = @",";
        }
    }
    return [text dataUsingEncoding:NSUTF8StringEncoding];
}

// Answers every waiting discovery
static void answerDiscoveries(MobileBluetoothConnection *connection, NSError *error) {
    connection.discovering = NO;
    NSData *services = error == nil ? encodeServices(connection.peripheral) : nil;
    MobileBluetoothRequest *request;
    while ((request = takeRequest(connection, DISCOVER, nil)) != nil) {
        answer(connection.number, request.number, error == nil ? DONE : CODE_FAILED, services,
                error == nil ? nil : error.localizedDescription);
    }
}

// Sends writes without response while the system has room. Each one is done once the system has accepted it
static void sendUnsent(MobileBluetoothConnection *connection) {
    while (connection.unsent.count > 0 && connection.peripheral.canSendWriteWithoutResponse) {
        MobileBluetoothRequest *write = connection.unsent.firstObject;
        [connection.unsent removeObjectAtIndex:0];
        [connection.peripheral writeValue:write.value forCharacteristic:write.characteristic
                                     type:CBCharacteristicWriteWithoutResponse];
        answer(connection.number, write.number, DONE, nil, nil);
    }
}

@implementation MobileBluetoothDelegate

// Also called when the user has answered the permission request that was shown by creating the central
- (void)centralManagerDidUpdateState:(CBCentralManager *)manager {
    if (manager != central) {
        return;
    }
    if (pendingRequests.count > 0 && CBManager.authorization != CBManagerAuthorizationNotDetermined) {
        answerRequests();
    }
    reportState(stateOf(manager.state));
    updateScan();
    updateConnections(manager.state);
    releaseUnused();
}

- (void)centralManager:(CBCentralManager *)manager didConnectPeripheral:(CBPeripheral *)peripheral {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection != nil) {
        connection.connected = YES;
        reportConnection(connection.number, DONE, nil);
    }
}

- (void)centralManager:(CBCentralManager *)manager didFailToConnectPeripheral:(CBPeripheral *)peripheral
                 error:(NSError *)error {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection != nil) {
        endConnection(connection, CODE_FAILED, [NSString stringWithFormat:@"not connected: %@",
                error.localizedDescription ?: @"no reason"]);
    }
}

// Finds no connection if the image disconnected it, because that one is already forgotten
- (void)centralManager:(CBCentralManager *)manager didDisconnectPeripheral:(CBPeripheral *)peripheral
                 error:(NSError *)error {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection != nil) {
        endConnection(connection, CODE_FAILED, [NSString stringWithFormat:@"disconnected: %@",
                error.localizedDescription ?: @"no reason"]);
    }
}

// Continues with the characteristics of every service, so the discovery can report everything together
- (void)peripheral:(CBPeripheral *)peripheral didDiscoverServices:(NSError *)error {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection == nil) {
        return;
    }
    connection.servicesLeft = error != nil ? 0 : (int) peripheral.services.count;
    if (connection.servicesLeft == 0) {
        answerDiscoveries(connection, error);
        return;
    }
    for (CBService *service in peripheral.services) {
        [peripheral discoverCharacteristics:nil forService:service];
    }
}

// If this fails for a service, the service is reported without characteristics
- (void)peripheral:(CBPeripheral *)peripheral didDiscoverCharacteristicsForService:(CBService *)service
             error:(NSError *)error {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection != nil && connection.servicesLeft > 0 && --connection.servicesLeft == 0) {
        answerDiscoveries(connection, nil);
    }
}

// Called for notifications and for the answers of reads, which iOS reports the same way. Every update of a subscribed
// characteristic goes into the ring, so a read also completes with the next notification and no packet gets lost. The
// time is taken first
- (void)peripheral:(CBPeripheral *)peripheral didUpdateValueForCharacteristic:(CBCharacteristic *)characteristic
             error:(NSError *)error {
    long long nanos = mobile_platform_clock_nanos();
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection == nil) {
        return;
    }
    NSNumber *packetId = [connection.packetIds objectForKey:characteristic];
    NSData *value = characteristic.value;
    if (packetId != nil && error == nil && value != nil) {
        mobile_bluetooth_ring_write(connection.number, packetId.intValue, nanos, value.bytes, (int) value.length);
    }
    MobileBluetoothRequest *read = takeRequest(connection, READ, characteristic);
    if (read != nil) {
        answer(connection.number, read.number, error == nil ? DONE : CODE_FAILED, value, error.localizedDescription);
    }
}

- (void)peripheral:(CBPeripheral *)peripheral didWriteValueForCharacteristic:(CBCharacteristic *)characteristic
             error:(NSError *)error {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    MobileBluetoothRequest *write = connection == nil ? nil : takeRequest(connection, WRITE, characteristic);
    if (write != nil) {
        answer(connection.number, write.number, error == nil ? DONE : CODE_FAILED, nil, error.localizedDescription);
    }
}

- (void)peripheral:(CBPeripheral *)peripheral didUpdateNotificationStateForCharacteristic:(CBCharacteristic *)characteristic
             error:(NSError *)error {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    MobileBluetoothRequest *subscribe = connection == nil ? nil : takeRequest(connection, SUBSCRIBE, characteristic);
    if (subscribe != nil) {
        answer(connection.number, subscribe.number, error == nil ? DONE : CODE_FAILED, nil, error.localizedDescription);
    }
}

- (void)peripheralIsReadyToSendWriteWithoutResponse:(CBPeripheral *)peripheral {
    MobileBluetoothConnection *connection = connectionOf(peripheral);
    if (connection != nil) {
        sendUnsent(connection);
    }
}

// The manufacturer data starts with the 16 bit id of the company in little endian order. It gets packed into the format
// that MobileBluetooth unpacks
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
    MobileBluetoothDevice *device = seen[peripheral.identifier];
    if (device == nil) {
        // nearby devices change their address every few minutes, so an open scan keeps finding new ones
        if (seen.count >= MAX_SEEN) {
            NSSet<NSUUID *> *old = [seen keysOfEntriesPassingTest:^BOOL(NSUUID *key, MobileBluetoothDevice *before,
                    BOOL *stop) {
                return nanos - before.nanos >= MIN_GAP_NS;
            }];
            [seen removeObjectsForKeys:old.allObjects];
        }
        device = [[MobileBluetoothDevice alloc] init];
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

// Every iPhone and iPad has Bluetooth LE, but the simulator does not
int mobile_bluetooth_is_available(void) {
#if TARGET_OS_SIMULATOR
    return 0;
#else
    return 1;
#endif
}

// The ordinal of MobileBluetooth.AdapterState. Without the permission it is UNAUTHORIZED, since only a central knows
// more and creating one would ask the user. With the permission it is the state of the central, or UNKNOWN if there is
// none
int mobile_bluetooth_state(void) {
    if (!isAuthorized()) {
        return UNAUTHORIZED;
    }
    if (isOnQueue()) {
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
    return authorization == CBManagerAuthorizationNotDetermined ? 1 : isAuthorized() ? 0 : 2;
}

// Returns the answer if the user has already decided. Otherwise this returns -1, and mobile_platform_permission_result
// follows on the queue. Without the usage description the user is not asked, because iOS would terminate the app
int mobile_bluetooth_request_permission(long long request) {
    if (CBManager.authorization != CBManagerAuthorizationNotDetermined) {
        return isAuthorized();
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

// Reports the current state as soon as the central knows it, or immediately if the permission is missing
void mobile_bluetooth_watch(OnAdapterState stateUpcall) {
    dispatch_async(queue(), ^{
        onAdapterState = stateUpcall;
        watching = YES;
        if (!isAuthorized()) {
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

// Takes the service UUIDs separated by commas, or "" for all. The string is copied during the call. Restarts a running
// scan. The scan starts once the central is on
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
        if (!isAuthorized()) {
            void *thread = mobile_platform_thread();
            if (thread != NULL) {
                onScanFailed(thread, CODE_UNAUTHORIZED, NULL);
            }
            return;
        }
        scanning = YES;
        scanServices = uuids.count > 0 ? uuids : nil;
        seen = [NSMutableDictionary dictionary];
        createCentral();
        // an existing central that is off or unsupported sends no update, so report the state, which ends the scan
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

// Connects to the peripheral once the central is on. The id is a UUID string, which is copied during the call.
// onConnection reports whether it connected, and later that it disconnected
void mobile_bluetooth_connect(OnConnection connectionUpcall, OnResult resultUpcall, int connection,
        const char *deviceId) {
    NSString *text = mobile_platform_copy_string(deviceId);
    NSUUID *identifier = text == nil ? nil : [[NSUUID alloc] initWithUUIDString:text];
    dispatch_async(queue(), ^{
        onConnection = connectionUpcall;
        onResult = resultUpcall;
        if (!isAuthorized()) {
            reportConnection(connection, CODE_UNAUTHORIZED, nil);
            return;
        }
        if (identifier == nil) {
            reportConnection(connection, CODE_FAILED, [NSString stringWithFormat:@"not a device id of iOS: %@", text]);
            return;
        }
        MobileBluetoothConnection *opened = [[MobileBluetoothConnection alloc] init];
        opened.number = connection;
        opened.identifier = identifier;
        opened.requests = [NSMutableArray array];
        opened.unsent = [NSMutableArray array];
        opened.packetIds = [NSMapTable strongToStrongObjectsMapTable];
        if (connections == nil) {
            connections = [NSMutableDictionary dictionary];
        }
        connections[@(connection)] = opened;
        createCentral();
        // if the central is new or restarting, the next state update starts the connect
        CBManagerState state = central.state;
        if (state == CBManagerStatePoweredOn) {
            startConnect(opened);
        } else if (state != CBManagerStateUnknown && state != CBManagerStateResetting) {
            endConnection(opened, codeOf(state), nil);
        }
    });
}

// Does not report anything, since the image already forgot the connection
void mobile_bluetooth_disconnect(int connection) {
    dispatch_async(queue(), ^{
        MobileBluetoothConnection *closed = connections[@(connection)];
        if (closed != nil) {
            removeConnection(closed);
        }
    });
}

// Runs one discovery at a time, which answers all requests that wait for it
void mobile_bluetooth_discover(int connection, long long request) {
    dispatch_async(queue(), ^{
        MobileBluetoothConnection *open = connectedFor(connection, request);
        if (open == nil) {
            return;
        }
        [open.requests addObject:newRequest(request, DISCOVER, nil, nil)];
        if (!open.discovering) {
            open.discovering = YES;
            [open.peripheral discoverServices:nil];
        }
    });
}

// The UUIDs are in the format of the image. They are copied during the call, same as the value of a write
void mobile_bluetooth_read(int connection, long long request, const char *service, const char *characteristic) {
    NSString *serviceUuid = mobile_platform_copy_string(service);
    NSString *characteristicUuid = mobile_platform_copy_string(characteristic);
    dispatch_async(queue(), ^{
        MobileBluetoothConnection *open = connectedFor(connection, request);
        CBCharacteristic *found = open == nil ? nil : characteristicFor(open, request, serviceUuid, characteristicUuid);
        if (found != nil) {
            [open.requests addObject:newRequest(request, READ, found, nil)];
            [open.peripheral readValueForCharacteristic:found];
        }
    });
}

// A write without response is done once the system has accepted it. It waits while the system has no room
void mobile_bluetooth_write(int connection, long long request, const char *service, const char *characteristic,
        const char *bytes, int length, int withResponse) {
    NSString *serviceUuid = mobile_platform_copy_string(service);
    NSString *characteristicUuid = mobile_platform_copy_string(characteristic);
    NSData *value = [NSData dataWithBytes:bytes length:(NSUInteger) length];
    dispatch_async(queue(), ^{
        MobileBluetoothConnection *open = connectedFor(connection, request);
        CBCharacteristic *found = open == nil ? nil : characteristicFor(open, request, serviceUuid, characteristicUuid);
        if (found == nil) {
            return;
        }
        if (withResponse) {
            [open.requests addObject:newRequest(request, WRITE, found, nil)];
            [open.peripheral writeValue:value forCharacteristic:found type:CBCharacteristicWriteWithResponse];
        } else {
            [open.unsent addObject:newRequest(request, WRITE_WITHOUT_RESPONSE, found, value)];
            sendUnsent(open);
        }
    });
}

// iOS turns on the notifications, or the indications if the characteristic has no notifications. The packets are marked
// with the packetId
void mobile_bluetooth_subscribe(int connection, long long request, const char *service, const char *characteristic,
        int packetId, int on) {
    NSString *serviceUuid = mobile_platform_copy_string(service);
    NSString *characteristicUuid = mobile_platform_copy_string(characteristic);
    dispatch_async(queue(), ^{
        MobileBluetoothConnection *open = connectedFor(connection, request);
        CBCharacteristic *found = open == nil ? nil : characteristicFor(open, request, serviceUuid, characteristicUuid);
        if (found == nil) {
            return;
        }
        if ((found.properties & (CBCharacteristicPropertyNotify | CBCharacteristicPropertyIndicate)) == 0) {
            answer(connection, request, CODE_FAILED, nil,
                    [NSString stringWithFormat:@"characteristic %@ neither notifies nor indicates", characteristicUuid]);
            return;
        }
        // set before the answer, so notifications that arrive earlier are kept
        if (on) {
            [open.packetIds setObject:@(packetId) forKey:found];
        } else {
            [open.packetIds removeObjectForKey:found];
        }
        [open.requests addObject:newRequest(request, SUBSCRIBE, found, nil)];
        [open.peripheral setNotifyValue:on != 0 forCharacteristic:found];
    });
}

// From any thread. 0 if the connection is not connected
int mobile_bluetooth_max_write_length(int connection, int withResponse) {
    __block int length = 0;
    void (^ask)(void) = ^{
        MobileBluetoothConnection *open = connections[@(connection)];
        if (open.connected) {
            length = (int) [open.peripheral maximumWriteValueLengthForType:withResponse
                    ? CBCharacteristicWriteWithResponse : CBCharacteristicWriteWithoutResponse];
        }
    };
    if (isOnQueue()) {
        ask();
    } else {
        dispatch_sync(queue(), ask);
    }
    return length;
}
