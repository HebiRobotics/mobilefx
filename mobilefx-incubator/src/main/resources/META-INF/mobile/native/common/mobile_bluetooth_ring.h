// The ring buffers for the notifications of BleConnection. Each connection has one, which is written by a thread of the
// system and read by the image. The functions find the ring by the connection number of the image under a shared mutex,
// so no pointer has to be passed to the image.
//
// A packet has the time [ns] on MobilePlatform.clockNanos() (8 bytes), the packet id (2 bytes), the length of the value
// (2 bytes), and the value. All numbers are little endian. Packets that don't fit are dropped and counted.
#ifndef MOBILE_BLUETOOTH_RING_H
#define MOBILE_BLUETOOTH_RING_H

#define MOBILE_BLUETOOTH_RING_HEADER 12

// The maximum length of an attribute value. Longer values are cut
#define MOBILE_BLUETOOTH_RING_MAX_VALUE 512

// Creates a ring with a capacity in bytes. Does nothing if there is not enough memory. The image calls this before it
// connects
void mobile_bluetooth_ring_open(int connection, int capacity);

// From any thread. The packet is lost if the connection has no ring
void mobile_bluetooth_ring_write(int connection, int id, long long nanos, const char *bytes, int length);

// Moves as many whole packets as fit into dst and returns the number of packets, 0 without a ring
int mobile_bluetooth_ring_read(int connection, char *dst, int room);

// The number of dropped packets, 0 without a ring
long long mobile_bluetooth_ring_dropped(int connection);

// Frees the ring. The image does not read from the ring after this
void mobile_bluetooth_ring_close(int connection);

#endif
