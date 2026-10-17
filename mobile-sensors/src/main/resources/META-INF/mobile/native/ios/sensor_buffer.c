#include "sensor_buffer.h"

#include <errno.h>
#include <pthread.h>
#include <stdbool.h>
#include <time.h>

// Eight seconds of device motion and the magnetometer at 100 Hz, five records each time
#define CAPACITY 4096

static mobile_sensors_record records[CAPACITY];
static int head; // oldest pending
static int count;
static int dropped;
static bool woken;
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_cond_t pending = PTHREAD_COND_INITIALIZER;

void sensor_buffer_push(const mobile_sensors_record *record) {
    pthread_mutex_lock(&lock);
    if (count == CAPACITY) {
        dropped++;
    } else {
        records[(head + count) % CAPACITY] = *record;
        count++;
    }
    pthread_cond_signal(&pending);
    pthread_mutex_unlock(&lock);
}

void sensor_buffer_wake(void) {
    pthread_mutex_lock(&lock);
    woken = true;
    pthread_cond_signal(&pending);
    pthread_mutex_unlock(&lock);
}

void sensor_buffer_wait(int timeoutMillis) {
    // Darwin has no pthread_condattr_setclock, so a step of the wall clock stretches one wait
    struct timespec deadline;
    clock_gettime(CLOCK_REALTIME, &deadline);
    deadline.tv_sec += timeoutMillis / 1000;
    deadline.tv_nsec += (long) (timeoutMillis % 1000) * 1000000L;
    if (deadline.tv_nsec >= 1000000000L) {
        deadline.tv_sec++;
        deadline.tv_nsec -= 1000000000L;
    }
    pthread_mutex_lock(&lock);
    while (count == 0 && !woken) {
        if (pthread_cond_timedwait(&pending, &lock, &deadline) == ETIMEDOUT) {
            break;
        }
    }
    woken = false;
    pthread_mutex_unlock(&lock);
}

int sensor_buffer_read(mobile_sensors_record *out, int capacity) {
    pthread_mutex_lock(&lock);
    int read = count < capacity ? count : capacity;
    for (int i = 0; i < read; i++) {
        out[i] = records[(head + i) % CAPACITY];
    }
    head = (head + read) % CAPACITY;
    count -= read;
    pthread_mutex_unlock(&lock);
    return read;
}

int sensor_buffer_take_dropped(void) {
    pthread_mutex_lock(&lock);
    int taken = dropped;
    dropped = 0;
    pthread_mutex_unlock(&lock);
    return taken;
}

void sensor_buffer_clear(void) {
    pthread_mutex_lock(&lock);
    head = 0;
    count = 0;
    dropped = 0;
    woken = false;
    pthread_mutex_unlock(&lock);
}
