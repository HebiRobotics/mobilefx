// The record both systems' natives write and SensorRecords.java reads
#ifndef MOBILE_SENSORS_H
#define MOBILE_SENSORS_H

#include <stdint.h>

// The ordinals of MobileSensors.Sensor
enum {
    MOBILE_SENSORS_ACCELEROMETER,
    MOBILE_SENSORS_LINEAR_ACCELERATION,
    MOBILE_SENSORS_GYROSCOPE,
    MOBILE_SENSORS_MAGNETOMETER,
    MOBILE_SENSORS_ORIENTATION,
    MOBILE_SENSORS_PRESSURE,
    MOBILE_SENSORS_KINDS
};

// 48 bytes in the byte order of the phone
typedef struct {
    int64_t nanos;    // the OS's timestamp of the sample
    int32_t kind;
    int32_t reserved; // keeps the values aligned
    double values[4]; // x, y, z of a vector, w, x, y, z of the orientation, the pressure alone
} mobile_sensors_record;

#endif
