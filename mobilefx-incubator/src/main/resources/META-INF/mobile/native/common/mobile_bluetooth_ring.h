// The notifications of BleConnection: one ring of whole packets per connection, written by the system's thread and
// drained by the image. A ring is found by the image's connection number under one mutex, so no pointer crosses the
// boundary. A packet is its time [ns] on MobilePlatform.clockNanos() (8 bytes), the caller's id (2), and the value's
// length (2), all little endian, then the value. A packet without room is dropped and counted.
#ifndef MOBILE_BLUETOOTH_RING_H
#define MOBILE_BLUETOOTH_RING_H

#define MOBILE_BLUETOOTH_RING_HEADER 12

// The longest value of an attribute. Longer ones are cut
#define MOBILE_BLUETOOTH_RING_MAX_VALUE 512

// A ring of capacity bytes for the connection, none without the memory. The image opens it before the connect
void mobile_bluetooth_ring_open(int connection, int capacity);

// Any thread. Dropped without a ring for the connection
void mobile_bluetooth_ring_write(int connection, int id, long long nanos, const char *bytes, int length);

// Moves the whole packets that fit into dst, returns how many, 0 without a ring
int mobile_bluetooth_ring_read(int connection, char *dst, int room);

// The packets that found no room, 0 without a ring
long long mobile_bluetooth_ring_dropped(int connection);

// Frees the ring. The image does this only after it reads no more
void mobile_bluetooth_ring_close(int connection);

#endif
