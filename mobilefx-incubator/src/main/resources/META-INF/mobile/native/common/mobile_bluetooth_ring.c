#include "mobile_bluetooth_ring.h"

#include <pthread.h>
#include <stdlib.h>
#include <string.h>

typedef struct Ring {
    int connection;
    unsigned char *bytes;
    size_t capacity;
    unsigned long long head; // position of the next packet, counting up from 0
    unsigned long long tail; // start of the oldest packet
    long long dropped;
    struct Ring *next;
} Ring;

// The open rings. A list is enough, since there are only a few. The lock guards everything below
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static Ring *rings;

static Ring *find(int connection) {
    for (Ring *ring = rings; ring != NULL; ring = ring->next) {
        if (ring->connection == connection) {
            return ring;
        }
    }
    return NULL;
}

// Copies bytes into the ring at a position and wraps around at the end
static void put(Ring *ring, unsigned long long position, const unsigned char *src, size_t length) {
    size_t start = (size_t) (position % ring->capacity);
    size_t first = length < ring->capacity - start ? length : ring->capacity - start;
    memcpy(ring->bytes + start, src, first);
    memcpy(ring->bytes, src + first, length - first);
}

static void get(const Ring *ring, unsigned long long position, unsigned char *dst, size_t length) {
    size_t start = (size_t) (position % ring->capacity);
    size_t first = length < ring->capacity - start ? length : ring->capacity - start;
    memcpy(dst, ring->bytes + start, first);
    memcpy(dst + first, ring->bytes, length - first);
}

void mobile_bluetooth_ring_open(int connection, int capacity) {
    Ring *ring = calloc(1, sizeof(Ring));
    unsigned char *bytes = capacity > 0 ? malloc((size_t) capacity) : NULL;
    if (ring == NULL || bytes == NULL) {
        free(bytes);
        free(ring);
        return;
    }
    ring->connection = connection;
    ring->bytes = bytes;
    ring->capacity = (size_t) capacity;
    pthread_mutex_lock(&lock);
    ring->next = rings;
    rings = ring;
    pthread_mutex_unlock(&lock);
}

void mobile_bluetooth_ring_write(int connection, int id, long long nanos, const char *bytes, int length) {
    size_t size = length < 0 ? 0 : length > MOBILE_BLUETOOTH_RING_MAX_VALUE ? MOBILE_BLUETOOTH_RING_MAX_VALUE
            : (size_t) length;
    unsigned char header[MOBILE_BLUETOOTH_RING_HEADER];
    unsigned long long time = (unsigned long long) nanos;
    for (int i = 0; i < 8; i++) {
        header[i] = (unsigned char) (time >> (8 * i));
    }
    header[8] = (unsigned char) id;
    header[9] = (unsigned char) (id >> 8);
    header[10] = (unsigned char) size;
    header[11] = (unsigned char) (size >> 8);
    pthread_mutex_lock(&lock);
    Ring *ring = find(connection);
    if (ring != NULL) {
        if (MOBILE_BLUETOOTH_RING_HEADER + size > ring->capacity - (size_t) (ring->head - ring->tail)) {
            ring->dropped++;
        } else {
            put(ring, ring->head, header, MOBILE_BLUETOOTH_RING_HEADER);
            if (size > 0) { // the bytes of an empty NSData may be NULL
                put(ring, ring->head + MOBILE_BLUETOOTH_RING_HEADER, (const unsigned char *) bytes, size);
            }
            ring->head += MOBILE_BLUETOOTH_RING_HEADER + size;
        }
    }
    pthread_mutex_unlock(&lock);
}

int mobile_bluetooth_ring_read(int connection, char *dst, int room) {
    int packets = 0;
    size_t used = 0;
    pthread_mutex_lock(&lock);
    Ring *ring = find(connection);
    while (ring != NULL && ring->tail != ring->head) {
        unsigned char header[MOBILE_BLUETOOTH_RING_HEADER];
        get(ring, ring->tail, header, MOBILE_BLUETOOTH_RING_HEADER);
        size_t size = MOBILE_BLUETOOTH_RING_HEADER + (size_t) (header[10] | header[11] << 8);
        if (room < 0 || used + size > (size_t) room) {
            break;
        }
        get(ring, ring->tail, (unsigned char *) dst + used, size);
        ring->tail += size;
        used += size;
        packets++;
    }
    pthread_mutex_unlock(&lock);
    return packets;
}

long long mobile_bluetooth_ring_dropped(int connection) {
    pthread_mutex_lock(&lock);
    Ring *ring = find(connection);
    long long dropped = ring != NULL ? ring->dropped : 0;
    pthread_mutex_unlock(&lock);
    return dropped;
}

void mobile_bluetooth_ring_close(int connection) {
    pthread_mutex_lock(&lock);
    Ring **link = &rings;
    while (*link != NULL && (*link)->connection != connection) {
        link = &(*link)->next;
    }
    Ring *ring = *link;
    if (ring != NULL) {
        *link = ring->next;
    }
    pthread_mutex_unlock(&lock);
    if (ring != NULL) {
        free(ring->bytes);
        free(ring);
    }
}
