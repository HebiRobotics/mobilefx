// iOS natives of MobileSensors, linked into the image: the CoreMotion handlers write records into
// sensor_buffer, and the pulling thread of the image reads them from that buffer.

#import <CoreMotion/CoreMotion.h>
#import <Foundation/Foundation.h>
#include "mobile_platform.h"
#include "mobile_sensors.h"
#include "sensor_buffer.h"

// Entry point of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

static const double STANDARD_GRAVITY = 9.80665; // [m/s^2] per g

// Starts and stops under @synchronized(lock). The handlers read the wanted periods without it, so
// a stop never waits for a handler
static NSObject *lock;
static CMMotionManager *motion;
static CMAltimeter *altimeter;
static NSOperationQueue *sensorQueue;
static int wantedMicros[MOBILE_SENSORS_KINDS]; // 0 while stopped

// Once, by the first call that needs the manager
static void setUp(void) {
    static dispatch_once_t once;
    dispatch_once(&once, ^{
        lock = [[NSObject alloc] init];
        motion = [[CMMotionManager alloc] init];
        sensorQueue = [[NSOperationQueue alloc] init];
        sensorQueue.maxConcurrentOperationCount = 1;
        sensorQueue.name = @"mobile-sensors";
        sensorQueue.qualityOfService = NSQualityOfServiceUserInitiated; // background by default
    });
}

// CMLogItem timestamps are seconds of uptime on the mach_absolute_time clock
static void pushRecord(int kind, NSTimeInterval timestamp, double a, double b, double c, double d) {
    if (wantedMicros[kind] == 0) {
        return;
    }
    mobile_sensors_record record = {(int64_t) (timestamp * 1e9), kind, 0, {a, b, c, d}};
    sensor_buffer_push(&record);
}

int mobile_sensors_is_available(int kind) {
    setUp();
    switch (kind) {
        case MOBILE_SENSORS_MAGNETOMETER:
            return motion.magnetometerAvailable;
        case MOBILE_SENSORS_PRESSURE:
            return CMAltimeter.isRelativeAltitudeAvailable;
        default:
            return motion.deviceMotionAvailable;
    }
}

// One device motion update has the accelerometer, the linear acceleration, the gyroscope, and the
// orientation, so the four share the shortest wanted period
static void applyDeviceMotion(void) {
    static const int KINDS[] = {MOBILE_SENSORS_ACCELEROMETER, MOBILE_SENSORS_LINEAR_ACCELERATION, MOBILE_SENSORS_GYROSCOPE,
                                MOBILE_SENSORS_ORIENTATION};
    int periodMicros = 0;
    for (int i = 0; i < 4; i++) {
        int wanted = wantedMicros[KINDS[i]];
        if (wanted != 0 && (periodMicros == 0 || wanted < periodMicros)) {
            periodMicros = wanted;
        }
    }
    if (periodMicros == 0) {
        [motion stopDeviceMotionUpdates];
        return;
    }
    motion.deviceMotionUpdateInterval = periodMicros * 1e-6;
    if (motion.deviceMotionActive) {
        return;
    }
    [motion startDeviceMotionUpdatesUsingReferenceFrame:CMAttitudeReferenceFrameXArbitraryZVertical
                                                toQueue:sensorQueue
                                            withHandler:^(CMDeviceMotion *data, NSError *error) {
        if (data == nil) {
            return;
        }
        // CoreMotion reports g with the opposite sign of Android, so the values are negated
        CMAcceleration user = data.userAcceleration;
        CMAcceleration gravity = data.gravity;
        pushRecord(MOBILE_SENSORS_ACCELEROMETER, data.timestamp, (user.x + gravity.x) * -STANDARD_GRAVITY,
             (user.y + gravity.y) * -STANDARD_GRAVITY, (user.z + gravity.z) * -STANDARD_GRAVITY, 0);
        pushRecord(MOBILE_SENSORS_LINEAR_ACCELERATION, data.timestamp, user.x * -STANDARD_GRAVITY, user.y * -STANDARD_GRAVITY,
             user.z * -STANDARD_GRAVITY, 0);
        pushRecord(MOBILE_SENSORS_GYROSCOPE, data.timestamp, data.rotationRate.x, data.rotationRate.y, data.rotationRate.z, 0);
        CMQuaternion q = data.attitude.quaternion;
        pushRecord(MOBILE_SENSORS_ORIENTATION, data.timestamp, q.w, q.x, q.y, q.z);
    }];
}

// The raw values, since the calibrated field of device motion needs an attitude that is referenced to north
static void applyMagnetometer(int periodMicros) {
    if (periodMicros == 0) {
        [motion stopMagnetometerUpdates];
        return;
    }
    motion.magnetometerUpdateInterval = periodMicros * 1e-6;
    if (motion.magnetometerActive) {
        return;
    }
    [motion startMagnetometerUpdatesToQueue:sensorQueue withHandler:^(CMMagnetometerData *data, NSError *error) {
        if (data != nil) {
            pushRecord(MOBILE_SENSORS_MAGNETOMETER, data.timestamp, data.magneticField.x, data.magneticField.y, data.magneticField.z, 0);
        }
    }];
}

// The altimeter ignores the period and reports about once a second
static void applyPressure(int periodMicros) {
    if (periodMicros == 0) {
        [altimeter stopRelativeAltitudeUpdates];
        altimeter = nil;
        return;
    }
    if (altimeter != nil) {
        return;
    }
    altimeter = [[CMAltimeter alloc] init];
    [altimeter startRelativeAltitudeUpdatesToQueue:sensorQueue withHandler:^(CMAltitudeData *data, NSError *error) {
        if (data != nil) {
            pushRecord(MOBILE_SENSORS_PRESSURE, data.timestamp, data.pressure.doubleValue, 0, 0, 0); // kPa
        }
    }];
}

// Any thread. Wakes the pulling thread, which ends once the last sensor stopped
void mobile_sensors_set_period(int kind, int periodMicros) {
    setUp();
    @synchronized (lock) {
        wantedMicros[kind] = periodMicros;
        switch (kind) {
            case MOBILE_SENSORS_MAGNETOMETER:
                applyMagnetometer(periodMicros);
                break;
            case MOBILE_SENSORS_PRESSURE:
                applyPressure(periodMicros);
                break;
            default:
                applyDeviceMotion();
                break;
        }
    }
    sensor_buffer_wake();
}

void mobile_sensors_await(int timeoutMillis) {
    sensor_buffer_wait(timeoutMillis);
}

int mobile_sensors_read(mobile_sensors_record *records, int capacity) {
    int dropped = sensor_buffer_take_dropped();
    if (dropped > 0) {
        NSLog(@"mobile-sensors: dropped %d samples that nobody read in time", dropped);
    }
    return sensor_buffer_read(records, capacity);
}

// Pulling thread, before it ends
void mobile_sensors_close(void) {
    sensor_buffer_clear();
}

// Main thread only: the altimeter that shows the question, nil otherwise, and the requests that wait for the answer
static CMAltimeter *pressureRequest;
static NSMutableArray<NSNumber *> *pendingRequests;

static void answerRequests(int granted) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        for (NSNumber *request in pendingRequests) {
            mobile_platform_permission_result(thread, request.longLongValue, granted);
        }
    }
    [pendingRequests removeAllObjects];
}

// The pressure needs Motion & Fitness. Returns 1 if it is allowed and 0 if not. Otherwise returns -1, and
// mobile_platform_permission_result follows on the main thread. The system has no call that only asks for the
// permission, so the first update shows the question, and the first data or error is the answer
int mobile_sensors_request_pressure(long long request) {
    if (!CMAltimeter.isRelativeAltitudeAvailable) {
        return 0;
    }
    CMAuthorizationStatus status = CMAltimeter.authorizationStatus;
    if (status != CMAuthorizationStatusNotDetermined) {
        return status == CMAuthorizationStatusAuthorized;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        if (pendingRequests == nil) {
            pendingRequests = [NSMutableArray array];
        }
        [pendingRequests addObject:@(request)];
        if (pressureRequest != nil) {
            return;
        }
        pressureRequest = [[CMAltimeter alloc] init];
        [pressureRequest startRelativeAltitudeUpdatesToQueue:NSOperationQueue.mainQueue withHandler:^(CMAltitudeData *data, NSError *error) {
            [pressureRequest stopRelativeAltitudeUpdates];
            pressureRequest = nil;
            // if the user says no, the error is CMErrorMotionActivityNotAuthorized. For other errors the status decides
            answerRequests(data != nil || CMAltimeter.authorizationStatus == CMAuthorizationStatusAuthorized);
        }];
    });
    return -1;
}

// The ordinal of PermissionStatus without asking, 1 (denied) without an altimeter
int mobile_sensors_motion_permission(void) {
    if (!CMAltimeter.isRelativeAltitudeAvailable) {
        return 1;
    }
    CMAuthorizationStatus status = CMAltimeter.authorizationStatus;
    return status == CMAuthorizationStatusAuthorized ? 0 : status == CMAuthorizationStatusNotDetermined ? 1 : 2;
}
