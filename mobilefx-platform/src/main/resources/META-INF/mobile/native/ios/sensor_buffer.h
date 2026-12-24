// Holds the records between the CoreMotion handlers and the pulling thread of the image
#ifndef SENSOR_BUFFER_H
#define SENSOR_BUFFER_H

#include "mobile_sensors.h"

// Copies the record and wakes the wait, or drops and counts it when the buffer is full. Any thread
void sensor_buffer_push(const mobile_sensors_record *record);

// Ends a wait without a record, so that the pulling thread checks which sensors are still running. Any thread
void sensor_buffer_wake(void);

// Blocks until a record is pending, a wake, or the timeout
void sensor_buffer_wait(int timeoutMillis);

// Moves up to capacity pending records out, oldest first, and returns their number
int sensor_buffer_read(mobile_sensors_record *records, int capacity);

// The records dropped since the last call
int sensor_buffer_take_dropped(void);

void sensor_buffer_clear(void);

#endif
