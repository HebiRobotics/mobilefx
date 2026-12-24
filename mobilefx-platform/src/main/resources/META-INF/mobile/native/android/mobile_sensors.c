// Android natives of MobileSensors, linked into the image. They use the sensor queue of the NDK on the looper of the
// pulling thread, so the samples do not pass through Dalvik.

#include <jni.h>
#include <pthread.h>
#include <stdbool.h>
#include <unistd.h>
#include <android/log.h>
#include <android/looper.h>
#include <android/sensor.h>
#include "mobile_platform.h"
#include "mobile_sensors.h"

#define LOG_TAG "mobile-sensors"
#define QUEUE_IDENT 1
#define MAX_EVENTS 64
#define KILOPASCALS_PER_HECTOPASCAL 0.1

// Linear acceleration first. On a Galaxy S20 it is a fusion sensor that otherwise sets the accelerometer of the same
// connection to 100 Hz
static const int REGISTRATION_ORDER[MOBILE_SENSORS_KINDS] = {
        MOBILE_SENSORS_LINEAR_ACCELERATION,
        MOBILE_SENSORS_ACCELEROMETER,
        MOBILE_SENSORS_GYROSCOPE,
        MOBILE_SENSORS_MAGNETOMETER,
        MOBILE_SENSORS_ORIENTATION,
        MOBILE_SENSORS_PRESSURE
};

// The game rotation vector ignores the magnetometer, like xArbitraryZVertical in CoreMotion
static const int SENSOR_TYPES[MOBILE_SENSORS_KINDS] = {
        [MOBILE_SENSORS_ACCELEROMETER] = ASENSOR_TYPE_ACCELEROMETER,
        [MOBILE_SENSORS_LINEAR_ACCELERATION] = ASENSOR_TYPE_LINEAR_ACCELERATION,
        [MOBILE_SENSORS_GYROSCOPE] = ASENSOR_TYPE_GYROSCOPE,
        [MOBILE_SENSORS_MAGNETOMETER] = ASENSOR_TYPE_MAGNETIC_FIELD,
        [MOBILE_SENSORS_ORIENTATION] = ASENSOR_TYPE_GAME_ROTATION_VECTOR,
        [MOBILE_SENSORS_PRESSURE] = ASENSOR_TYPE_PRESSURE
};

// Guards the wanted periods and the looper, which any thread may wake. The queue and the applied
// periods belong to the pulling thread
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static int wantedMicros[MOBILE_SENSORS_KINDS]; // 0 while stopped
static ALooper *looper;
static ASensorEventQueue *queue;
static int appliedMicros[MOBILE_SENSORS_KINDS];

// The manager needs the package name of the app, which only Dalvik knows. Queried once
static ASensorManager *sensorManager(void) {
    static ASensorManager *manager;
    if (manager != NULL) {
        return manager;
    }
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return NULL;
    }
    jobject context = mobile_platform_context();
    jclass contextClass = (*env)->GetObjectClass(env, context);
    jmethodID method = (*env)->GetMethodID(env, contextClass, "getPackageName", "()Ljava/lang/String;");
    (*env)->DeleteLocalRef(env, contextClass);
    jstring name = method == NULL ? NULL : (*env)->CallObjectMethod(env, context, method);
    if (name != NULL) {
        const char *chars = (*env)->GetStringUTFChars(env, name, NULL);
        manager = ASensorManager_getInstanceForPackage(chars);
        (*env)->ReleaseStringUTFChars(env, name, chars);
        (*env)->DeleteLocalRef(env, name);
    }
    mobile_platform_detach_dalvik(env, attached);
    return manager;
}

static const ASensor *sensorOf(int kind) {
    ASensorManager *manager = sensorManager();
    return manager == NULL ? NULL : ASensorManager_getDefaultSensor(manager, SENSOR_TYPES[kind]);
}

int mobile_sensors_is_available(int kind) {
    return sensorOf(kind) != NULL;
}

// Any thread. The pulling thread registers or disables the sensor when it wakes
void mobile_sensors_set_period(int kind, int periodMicros) {
    pthread_mutex_lock(&lock);
    wantedMicros[kind] = periodMicros;
    if (looper != NULL) {
        ALooper_wake(looper);
    }
    pthread_mutex_unlock(&lock);
}

static bool openQueue(void) {
    ASensorManager *manager = sensorManager();
    if (manager == NULL) {
        return false;
    }
    ALooper *mine = ALooper_prepare(ALOOPER_PREPARE_ALLOW_NON_CALLBACKS);
    queue = ASensorManager_createEventQueue(manager, mine, QUEUE_IDENT, NULL, NULL);
    if (queue == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not create the sensor event queue");
        return false;
    }
    ALooper_acquire(mine);
    pthread_mutex_lock(&lock);
    looper = mine;
    pthread_mutex_unlock(&lock);
    return true;
}

static void applyPeriods(void) {
    int wanted[MOBILE_SENSORS_KINDS];
    pthread_mutex_lock(&lock);
    for (int kind = 0; kind < MOBILE_SENSORS_KINDS; kind++) {
        wanted[kind] = wantedMicros[kind];
    }
    pthread_mutex_unlock(&lock);
    for (int i = 0; i < MOBILE_SENSORS_KINDS; i++) {
        int kind = REGISTRATION_ORDER[i];
        const ASensor *sensor = wanted[kind] == appliedMicros[kind] ? NULL : sensorOf(kind);
        if (sensor == NULL) {
            continue;
        }
        // Registering a running sensor again changes its rate without a restart of its stream
        if (wanted[kind] == 0) {
            ASensorEventQueue_disableSensor(queue, sensor);
        } else if (ASensorEventQueue_registerSensor(queue, sensor, wanted[kind], 0) != 0) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not start %s", ASensor_getName(sensor));
        }
        appliedMicros[kind] = wanted[kind];
    }
}

// Pulling thread: blocks until samples wait, a sensor was started or stopped, or the timeout passed
void mobile_sensors_await(int timeoutMillis) {
    if (queue == NULL && !openQueue()) {
        usleep(timeoutMillis * 1000);
        return;
    }
    applyPeriods();
    ALooper_pollOnce(timeoutMillis, NULL, NULL, NULL);
    applyPeriods();
}

static bool toRecord(const ASensorEvent *event, mobile_sensors_record *record) {
    record->nanos = event->timestamp;
    record->reserved = 0;
    record->values[3] = 0;
    switch (event->type) {
        case ASENSOR_TYPE_ACCELEROMETER:
            record->kind = MOBILE_SENSORS_ACCELEROMETER;
            break;
        case ASENSOR_TYPE_LINEAR_ACCELERATION:
            record->kind = MOBILE_SENSORS_LINEAR_ACCELERATION;
            break;
        case ASENSOR_TYPE_GYROSCOPE:
            record->kind = MOBILE_SENSORS_GYROSCOPE;
            break;
        case ASENSOR_TYPE_MAGNETIC_FIELD:
            record->kind = MOBILE_SENSORS_MAGNETOMETER;
            break;
        case ASENSOR_TYPE_GAME_ROTATION_VECTOR:
            // x, y, z, w in the event
            record->kind = MOBILE_SENSORS_ORIENTATION;
            record->values[0] = event->data[3];
            record->values[1] = event->data[0];
            record->values[2] = event->data[1];
            record->values[3] = event->data[2];
            return true;
        case ASENSOR_TYPE_PRESSURE:
            record->kind = MOBILE_SENSORS_PRESSURE;
            record->values[0] = event->pressure * KILOPASCALS_PER_HECTOPASCAL;
            record->values[1] = 0;
            record->values[2] = 0;
            return true;
        default:
            return false; // a flush or another meta event
    }
    record->values[0] = event->data[0];
    record->values[1] = event->data[1];
    record->values[2] = event->data[2];
    return true;
}

// Pulling thread: fills its records, fewer than the capacity once the queue is empty
int mobile_sensors_read(mobile_sensors_record *records, int capacity) {
    if (queue == NULL) {
        return 0;
    }
    ASensorEvent events[MAX_EVENTS];
    int count = 0;
    while (count < capacity) {
        int wanted = capacity - count < MAX_EVENTS ? capacity - count : MAX_EVENTS;
        int received = (int) ASensorEventQueue_getEvents(queue, events, wanted);
        if (received <= 0) {
            break;
        }
        for (int i = 0; i < received; i++) {
            if (toRecord(&events[i], &records[count])) {
                count++;
            }
        }
    }
    return count;
}

// Pulling thread, before it ends. The next pulling thread creates a new queue on its looper
void mobile_sensors_close(void) {
    if (queue == NULL) {
        return;
    }
    pthread_mutex_lock(&lock);
    ALooper *mine = looper;
    looper = NULL;
    pthread_mutex_unlock(&lock);
    ASensorManager_destroyEventQueue(sensorManager(), queue);
    ALooper_release(mine);
    queue = NULL;
    for (int kind = 0; kind < MOBILE_SENSORS_KINDS; kind++) {
        appliedMicros[kind] = 0;
    }
}
