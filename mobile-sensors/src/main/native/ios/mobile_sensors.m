// iOS natives of MobileSensors, linked into the image: CoreMotion's handlers write records into
// sensor_buffer, from where the image's pulling thread reads them.

#import <CoreMotion/CoreMotion.h>
#import <Foundation/Foundation.h>
#include <jni.h>
#include "mobile_sensors.h"
#include "sensor_buffer.h"

static const double STANDARD_GRAVITY = 9.80665; // [m/s^2] per g

// Starts and stops under @synchronized(lock). The handlers read the wanted periods without it, so
// a stop never waits for one
static NSObject *lock;
static CMMotionManager *motion;
static CMAltimeter *altimeter;
static NSOperationQueue *sensorQueue;
static int wantedMicros[MOBILE_SENSORS_KINDS]; // 0 while stopped

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178)
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_sensors(JavaVM *vm, void *reserved) {
    lock = [[NSObject alloc] init];
    motion = [[CMMotionManager alloc] init];
    sensorQueue = [[NSOperationQueue alloc] init];
    sensorQueue.maxConcurrentOperationCount = 1;
    sensorQueue.name = @"mobile-sensors";
    sensorQueue.qualityOfService = NSQualityOfServiceUserInitiated; // background by default
    return JNI_VERSION_1_8;
}

// CMLogItem timestamps are seconds of uptime on the mach_absolute_time clock
static void push(int kind, NSTimeInterval timestamp, double a, double b, double c, double d) {
    if (wantedMicros[kind] == 0) {
        return;
    }
    mobile_sensors_record record = {(int64_t) (timestamp * 1e9), kind, 0, {a, b, c, d}};
    sensor_buffer_push(&record);
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_sensors_MobileSensors_isAvailableNative(JNIEnv *env, jclass type, jint kind) {
    switch (kind) {
        case MOBILE_SENSORS_MAGNETOMETER:
            return motion.magnetometerAvailable;
        case MOBILE_SENSORS_PRESSURE:
            return CMAltimeter.isRelativeAltitudeAvailable;
        default:
            return motion.deviceMotionAvailable;
    }
}

// One device motion update has the accelerometer, the linear acceleration, the gyroscope and the
// orientation, so the four share the shortest period that is wanted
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
        // g with the opposite sign of Android, flipped to Android's
        CMAcceleration user = data.userAcceleration;
        CMAcceleration gravity = data.gravity;
        push(MOBILE_SENSORS_ACCELEROMETER, data.timestamp, (user.x + gravity.x) * -STANDARD_GRAVITY,
             (user.y + gravity.y) * -STANDARD_GRAVITY, (user.z + gravity.z) * -STANDARD_GRAVITY, 0);
        push(MOBILE_SENSORS_LINEAR_ACCELERATION, data.timestamp, user.x * -STANDARD_GRAVITY, user.y * -STANDARD_GRAVITY,
             user.z * -STANDARD_GRAVITY, 0);
        push(MOBILE_SENSORS_GYROSCOPE, data.timestamp, data.rotationRate.x, data.rotationRate.y, data.rotationRate.z, 0);
        CMQuaternion q = data.attitude.quaternion;
        push(MOBILE_SENSORS_ORIENTATION, data.timestamp, q.w, q.x, q.y, q.z);
    }];
}

// Raw, device motion's calibrated field needs a north referenced attitude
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
            push(MOBILE_SENSORS_MAGNETOMETER, data.timestamp, data.magneticField.x, data.magneticField.y, data.magneticField.z, 0);
        }
    }];
}

// The altimeter has its own rate, about one a second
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
            push(MOBILE_SENSORS_PRESSURE, data.timestamp, data.pressure.doubleValue, 0, 0, 0); // kPa
        }
    }];
}

// Any thread. Wakes the pulling thread, which ends once the last sensor stopped
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_sensors_MobileSensors_setPeriodNative(JNIEnv *env, jclass type, jint kind, jint periodMicros) {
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

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_sensors_MobileSensors_awaitNative(JNIEnv *env, jclass type, jint timeoutMillis) {
    sensor_buffer_wait(timeoutMillis);
}

JNIEXPORT jint JNICALL Java_us_hebi_graalvm_mobile_sensors_MobileSensors_readNative(JNIEnv *env, jclass type, jobject buffer) {
    mobile_sensors_record *records = (*env)->GetDirectBufferAddress(env, buffer);
    if (records == NULL) {
        return 0;
    }
    int dropped = sensor_buffer_take_dropped();
    if (dropped > 0) {
        NSLog(@"mobile-sensors: dropped %d samples that nobody read in time", dropped);
    }
    return sensor_buffer_read(records, (int) ((*env)->GetDirectBufferCapacity(env, buffer) / sizeof(mobile_sensors_record)));
}

// Pulling thread, before it ends
JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_sensors_MobileSensors_closeNative(JNIEnv *env, jclass type) {
    sensor_buffer_clear();
}

// Main thread only, set while the question shows
static CMAltimeter *pressureRequest;

// The pressure needs Motion & Fitness. 1 allowed, 0 not, -1 while the user has not answered: the
// system has no call that asks, the first update shows the question
JNIEXPORT jint JNICALL Java_us_hebi_graalvm_mobile_sensors_MobileSensors_requestPressureNative(JNIEnv *env, jclass type) {
    if (!CMAltimeter.isRelativeAltitudeAvailable) {
        return 0;
    }
    CMAuthorizationStatus status = CMAltimeter.authorizationStatus;
    if (status != CMAuthorizationStatusNotDetermined) {
        return status == CMAuthorizationStatusAuthorized;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        if (pressureRequest != nil) {
            return;
        }
        pressureRequest = [[CMAltimeter alloc] init];
        [pressureRequest startRelativeAltitudeUpdatesToQueue:NSOperationQueue.mainQueue withHandler:^(CMAltitudeData *data, NSError *error) {
            [pressureRequest stopRelativeAltitudeUpdates];
            pressureRequest = nil;
        }];
    });
    return -1;
}
