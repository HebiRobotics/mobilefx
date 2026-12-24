// Android natives of AacSink, linked into the image. The AAC-LC encoder of the system (NDK AMediaCodec) writes into an
// MPEG-4 file (NDK AMediaMuxer), synchronously on the thread of the recording. libmediandk is loaded through dlopen, so
// the image links no extra library. The muxer writes the index of the file when it stops, so a killed app leaves no
// playable file.
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>
#include <unistd.h>

typedef struct AMediaCodec AMediaCodec;
typedef struct AMediaFormat AMediaFormat;
typedef struct AMediaMuxer AMediaMuxer;
typedef int32_t media_status_t;

typedef struct {
    int32_t offset;
    int32_t size;
    int64_t presentationTimeUs;
    uint32_t flags;
} AMediaCodecBufferInfo;

enum {
    AMEDIA_OK = 0,
    AMEDIACODEC_CONFIGURE_FLAG_ENCODE = 1,
    AMEDIACODEC_BUFFER_FLAG_CODEC_CONFIG = 2,
    AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM = 4,
    AMEDIACODEC_INFO_TRY_AGAIN_LATER = -1,
    AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED = -2,
    AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED = -3,
    AMEDIAMUXER_OUTPUT_FORMAT_MPEG_4 = 0,
    AAC_OBJECT_LC = 2
};

// [us] how long one dequeue waits, and how often in a row before the encoder counts as stuck
#define DEQUEUE_US 10000
#define DEQUEUE_TRIES 200

static void *mediandk_lib = NULL;
static pthread_once_t mediandk_once = PTHREAD_ONCE_INIT;
static int mediandk_loaded = 0;
static AMediaCodec *(*p_create_encoder)(const char *);
static media_status_t (*p_configure)(AMediaCodec *, const AMediaFormat *, void *, void *, uint32_t);
static media_status_t (*p_codec_start)(AMediaCodec *);
static media_status_t (*p_codec_stop)(AMediaCodec *);
static media_status_t (*p_codec_delete)(AMediaCodec *);
static ssize_t (*p_dequeue_input)(AMediaCodec *, int64_t);
static uint8_t *(*p_input_buffer)(AMediaCodec *, size_t, size_t *);
static media_status_t (*p_queue_input)(AMediaCodec *, size_t, off_t, size_t, uint64_t, uint32_t);
static ssize_t (*p_dequeue_output)(AMediaCodec *, AMediaCodecBufferInfo *, int64_t);
static uint8_t *(*p_output_buffer)(AMediaCodec *, size_t, size_t *);
static media_status_t (*p_release_output)(AMediaCodec *, size_t, _Bool);
static AMediaFormat *(*p_output_format)(AMediaCodec *);
static AMediaFormat *(*p_format_new)(void);
static media_status_t (*p_format_delete)(AMediaFormat *);
static void (*p_format_set_int32)(AMediaFormat *, const char *, int32_t);
static void (*p_format_set_string)(AMediaFormat *, const char *, const char *);
static AMediaMuxer *(*p_muxer_new)(int, int);
static media_status_t (*p_muxer_delete)(AMediaMuxer *);
static ssize_t (*p_muxer_add_track)(AMediaMuxer *, const AMediaFormat *);
static media_status_t (*p_muxer_start)(AMediaMuxer *);
static media_status_t (*p_muxer_stop)(AMediaMuxer *);
static media_status_t (*p_muxer_write)(AMediaMuxer *, size_t, const uint8_t *, const AMediaCodecBufferInfo *);

typedef struct {
    AMediaCodec *codec;
    AMediaMuxer *muxer;
    int fd;
    int frame_bytes;
    int sample_rate;
    size_t track;
    int muxing;
    long long written; // samples written by the muxer
    long long frames; // queued frames, which determine the presentation time of the next input
} aac_encoder;

static void load_mediandk_once(void) {
    mediandk_lib = dlopen("libmediandk.so", RTLD_NOW);
    if (mediandk_lib == NULL) {
        return;
    }
    p_create_encoder = (AMediaCodec *(*)(const char *)) dlsym(mediandk_lib, "AMediaCodec_createEncoderByType");
    p_configure = (media_status_t (*)(AMediaCodec *, const AMediaFormat *, void *, void *, uint32_t))
            dlsym(mediandk_lib, "AMediaCodec_configure");
    p_codec_start = (media_status_t (*)(AMediaCodec *)) dlsym(mediandk_lib, "AMediaCodec_start");
    p_codec_stop = (media_status_t (*)(AMediaCodec *)) dlsym(mediandk_lib, "AMediaCodec_stop");
    p_codec_delete = (media_status_t (*)(AMediaCodec *)) dlsym(mediandk_lib, "AMediaCodec_delete");
    p_dequeue_input = (ssize_t (*)(AMediaCodec *, int64_t)) dlsym(mediandk_lib, "AMediaCodec_dequeueInputBuffer");
    p_input_buffer = (uint8_t *(*)(AMediaCodec *, size_t, size_t *)) dlsym(mediandk_lib, "AMediaCodec_getInputBuffer");
    p_queue_input = (media_status_t (*)(AMediaCodec *, size_t, off_t, size_t, uint64_t, uint32_t))
            dlsym(mediandk_lib, "AMediaCodec_queueInputBuffer");
    p_dequeue_output = (ssize_t (*)(AMediaCodec *, AMediaCodecBufferInfo *, int64_t))
            dlsym(mediandk_lib, "AMediaCodec_dequeueOutputBuffer");
    p_output_buffer = (uint8_t *(*)(AMediaCodec *, size_t, size_t *)) dlsym(mediandk_lib, "AMediaCodec_getOutputBuffer");
    p_release_output = (media_status_t (*)(AMediaCodec *, size_t, _Bool)) dlsym(mediandk_lib, "AMediaCodec_releaseOutputBuffer");
    p_output_format = (AMediaFormat *(*)(AMediaCodec *)) dlsym(mediandk_lib, "AMediaCodec_getOutputFormat");
    p_format_new = (AMediaFormat *(*)(void)) dlsym(mediandk_lib, "AMediaFormat_new");
    p_format_delete = (media_status_t (*)(AMediaFormat *)) dlsym(mediandk_lib, "AMediaFormat_delete");
    p_format_set_int32 = (void (*)(AMediaFormat *, const char *, int32_t)) dlsym(mediandk_lib, "AMediaFormat_setInt32");
    p_format_set_string = (void (*)(AMediaFormat *, const char *, const char *)) dlsym(mediandk_lib, "AMediaFormat_setString");
    p_muxer_new = (AMediaMuxer *(*)(int, int)) dlsym(mediandk_lib, "AMediaMuxer_new");
    p_muxer_delete = (media_status_t (*)(AMediaMuxer *)) dlsym(mediandk_lib, "AMediaMuxer_delete");
    p_muxer_add_track = (ssize_t (*)(AMediaMuxer *, const AMediaFormat *)) dlsym(mediandk_lib, "AMediaMuxer_addTrack");
    p_muxer_start = (media_status_t (*)(AMediaMuxer *)) dlsym(mediandk_lib, "AMediaMuxer_start");
    p_muxer_stop = (media_status_t (*)(AMediaMuxer *)) dlsym(mediandk_lib, "AMediaMuxer_stop");
    p_muxer_write = (media_status_t (*)(AMediaMuxer *, size_t, const uint8_t *, const AMediaCodecBufferInfo *))
            dlsym(mediandk_lib, "AMediaMuxer_writeSampleData");
    mediandk_loaded = p_create_encoder && p_configure && p_codec_start && p_codec_stop && p_codec_delete
            && p_dequeue_input && p_input_buffer && p_queue_input && p_dequeue_output && p_output_buffer
            && p_release_output && p_output_format && p_format_new && p_format_delete && p_format_set_int32
            && p_format_set_string && p_muxer_new && p_muxer_delete && p_muxer_add_track && p_muxer_start
            && p_muxer_stop && p_muxer_write;
}

static int load_mediandk(void) {
    pthread_once(&mediandk_once, load_mediandk_once);
    return mediandk_loaded;
}

// Frees what was opened, also a half-opened encoder: 0, or -1 when the file did not close
static int release(aac_encoder *encoder) {
    if (encoder->codec != NULL) {
        p_codec_stop(encoder->codec);
        p_codec_delete(encoder->codec);
    }
    if (encoder->muxer != NULL) {
        p_muxer_delete(encoder->muxer);
    }
    int result = encoder->fd >= 0 ? close(encoder->fd) : 0;
    free(encoder);
    return result;
}

// Moves the finished output of the encoder into the muxer, and continues to the end of the stream if the end was
// queued. Returns 0, or -1 with the error text in error
static int drain(aac_encoder *encoder, int to_end, char *error, int error_size) {
    int tries = 0;
    while (1) {
        AMediaCodecBufferInfo info;
        ssize_t index = p_dequeue_output(encoder->codec, &info, to_end ? DEQUEUE_US : 0);
        if (index == AMEDIACODEC_INFO_TRY_AGAIN_LATER) {
            if (!to_end) {
                return 0;
            }
            if (++tries == DEQUEUE_TRIES) {
                snprintf(error, (size_t) error_size, "the AAC encoder did not end its stream");
                return -1;
            }
        } else if (index == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
            AMediaFormat *format = p_output_format(encoder->codec);
            ssize_t track = format != NULL ? p_muxer_add_track(encoder->muxer, format) : -1;
            if (format != NULL) {
                p_format_delete(format);
            }
            media_status_t status = track >= 0 ? p_muxer_start(encoder->muxer) : -1;
            if (status != AMEDIA_OK) {
                snprintf(error, (size_t) error_size, "AMediaMuxer did not take the AAC track: %d", (int) status);
                return -1;
            }
            encoder->track = (size_t) track;
            encoder->muxing = 1;
        } else if (index >= 0) {
            size_t size = 0;
            uint8_t *data = p_output_buffer(encoder->codec, (size_t) index, &size);
            media_status_t status = AMEDIA_OK;
            if ((info.flags & AMEDIACODEC_BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && data != NULL) {
                status = encoder->muxing ? p_muxer_write(encoder->muxer, encoder->track, data, &info) : -1;
            }
            p_release_output(encoder->codec, (size_t) index, 0);
            if (status != AMEDIA_OK) {
                snprintf(error, (size_t) error_size, "AMediaMuxer_writeSampleData: %d", (int) status);
                return -1;
            }
            if ((info.flags & AMEDIACODEC_BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                encoder->written++;
            }
            if ((info.flags & AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM) != 0) {
                return 0;
            }
            tries = 0;
        } else if (index != AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED) {
            snprintf(error, (size_t) error_size, "AMediaCodec_dequeueOutputBuffer: %d", (int) index);
            return -1;
        }
    }
}

// Queues bytes of PCM, or the end of the stream with none: 0, or -1 with error
static int queue(aac_encoder *encoder, const uint8_t *bytes, size_t length, int end, char *error, int error_size) {
    size_t done = 0;
    int tries = 0;
    while (done < length || end) {
        ssize_t index = p_dequeue_input(encoder->codec, DEQUEUE_US);
        if (index < 0) {
            if (++tries == DEQUEUE_TRIES) {
                snprintf(error, (size_t) error_size, "the AAC encoder took no input: %d", (int) index);
                return -1;
            }
        } else {
            size_t room = 0;
            uint8_t *buffer = p_input_buffer(encoder->codec, (size_t) index, &room);
            size_t count = length - done;
            if (count > room) {
                count = room - room % (size_t) encoder->frame_bytes;
            }
            if (buffer == NULL) {
                count = 0;
            } else if (count > 0) {
                memcpy(buffer, bytes + done, count);
            }
            uint64_t time_us = (uint64_t) (encoder->frames * 1000000LL / encoder->sample_rate);
            media_status_t status = p_queue_input(encoder->codec, (size_t) index, 0, count, time_us,
                    end ? AMEDIACODEC_BUFFER_FLAG_END_OF_STREAM : 0);
            if (status != AMEDIA_OK) {
                snprintf(error, (size_t) error_size, "AMediaCodec_queueInputBuffer: %d", (int) status);
                return -1;
            }
            done += count;
            encoder->frames += (long long) (count / (size_t) encoder->frame_bytes);
            if (end) {
                return 0;
            }
            // an input buffer without room for a frame counts as a try
            if (count > 0) {
                tries = 0;
            } else if (++tries == DEQUEUE_TRIES) {
                snprintf(error, (size_t) error_size, "the AAC encoder's input buffers take no frame");
                return -1;
            }
        }
        if (drain(encoder, 0, error, error_size) != 0) {
            return -1;
        }
    }
    return 0;
}

// Opens an encoder into a new or replaced file at path. Returns NULL with the error text in error if it did not open
void *mobile_audio_aac_open(const char *path, int sample_rate, int channels, int bit_rate, char *error, int error_size) {
    if (!load_mediandk()) {
        snprintf(error, (size_t) error_size, "libmediandk.so did not load");
        return NULL;
    }
    aac_encoder *encoder = calloc(1, sizeof(aac_encoder));
    if (encoder == NULL) {
        snprintf(error, (size_t) error_size, "no memory for the AAC encoder");
        return NULL;
    }
    encoder->frame_bytes = channels * (int) sizeof(int16_t);
    encoder->sample_rate = sample_rate;
    encoder->fd = open(path, O_CREAT | O_TRUNC | O_RDWR | O_CLOEXEC, 0644);
    if (encoder->fd < 0) {
        snprintf(error, (size_t) error_size, "%s", strerror(errno));
        release(encoder);
        return NULL;
    }
    encoder->muxer = p_muxer_new(encoder->fd, AMEDIAMUXER_OUTPUT_FORMAT_MPEG_4);
    encoder->codec = p_create_encoder("audio/mp4a-latm");
    if (encoder->muxer == NULL || encoder->codec == NULL) {
        snprintf(error, (size_t) error_size, "%s", encoder->muxer == NULL ? "AMediaMuxer_new failed" : "no AAC encoder");
        release(encoder);
        return NULL;
    }
    AMediaFormat *format = p_format_new();
    p_format_set_string(format, "mime", "audio/mp4a-latm");
    p_format_set_int32(format, "aac-profile", AAC_OBJECT_LC);
    p_format_set_int32(format, "sample-rate", sample_rate);
    p_format_set_int32(format, "channel-count", channels);
    p_format_set_int32(format, "bitrate", bit_rate);
    media_status_t status = p_configure(encoder->codec, format, NULL, NULL, AMEDIACODEC_CONFIGURE_FLAG_ENCODE);
    p_format_delete(format);
    if (status == AMEDIA_OK) {
        status = p_codec_start(encoder->codec);
    }
    if (status != AMEDIA_OK) {
        snprintf(error, (size_t) error_size, "the AAC encoder did not start at %d Hz: %d", sample_rate, (int) status);
        release(encoder);
        return NULL;
    }
    return encoder;
}

// Encodes interleaved frames. Returns 0, or -1 with the error text in error
int mobile_audio_aac_write(void *encoder, const int16_t *samples, int frames, char *error, int error_size) {
    aac_encoder *aac = (aac_encoder *) encoder;
    return queue(aac, (const uint8_t *) samples, (size_t) frames * (size_t) aac->frame_bytes, 0, error, error_size);
}

// Completes the file and frees the encoder, also after a failed write. Returns 0, or -1 with the error text in error
int mobile_audio_aac_finish(void *encoder, char *error, int error_size) {
    aac_encoder *aac = (aac_encoder *) encoder;
    int result = queue(aac, NULL, 0, 1, error, error_size);
    if (result == 0) {
        result = drain(aac, 1, error, error_size);
    }
    // a recording without frames leaves an empty file of 0 bytes, so that it does not look like a recording. The muxer
    // may refuse to stop in this case
    if (aac->muxing) {
        media_status_t status = p_muxer_stop(aac->muxer);
        if (status != AMEDIA_OK && result == 0 && aac->written > 0) {
            snprintf(error, (size_t) error_size, "AMediaMuxer_stop: %d", (int) status);
            result = -1;
        }
    }
    if (aac->written == 0) {
        p_muxer_delete(aac->muxer);
        aac->muxer = NULL;
        if (ftruncate(aac->fd, 0) != 0 && result == 0) {
            snprintf(error, (size_t) error_size, "%s", strerror(errno));
            result = -1;
        }
    }
    if (release(aac) != 0 && result == 0) {
        snprintf(error, (size_t) error_size, "%s", strerror(errno));
        result = -1;
    }
    return result;
}
