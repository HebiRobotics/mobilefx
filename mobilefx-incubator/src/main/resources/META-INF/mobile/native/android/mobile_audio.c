// Android natives of MobileAudio, linked into the image: an AAudio input stream of 16-bit PCM. Its callback writes
// into the ring, and its error callback marks the ring interrupted, so the next read opens the stream again.
// AAudio is loaded through dlopen, so the image links no extra library (API 28 for the input preset, minSdk is 28).
#include "mobile_audio_ring.h"

#include <dlfcn.h>
#include <pthread.h>
#include <stddef.h>
#include <stdint.h>
#include <time.h>

typedef struct AAudioStreamStruct AAudioStream;
typedef struct AAudioStreamBuilderStruct AAudioStreamBuilder;
typedef int32_t aaudio_result_t;
typedef int32_t aaudio_data_callback_result_t;

typedef aaudio_data_callback_result_t (*AAudioStream_dataCallback)(
        AAudioStream *stream, void *userData, void *audioData, int32_t numFrames);
typedef void (*AAudioStream_errorCallback)(AAudioStream *stream, void *userData, aaudio_result_t error);

enum {
    AAUDIO_OK = 0,
    AAUDIO_DIRECTION_INPUT = 1,
    AAUDIO_FORMAT_PCM_I16 = 1,
    AAUDIO_PERFORMANCE_MODE_LOW_LATENCY = 12,
    AAUDIO_INPUT_PRESET_VOICE_RECOGNITION = 6,
    AAUDIO_INPUT_PRESET_VOICE_COMMUNICATION = 7,
    AAUDIO_INPUT_PRESET_UNPROCESSED = 9,
    AAUDIO_CALLBACK_RESULT_CONTINUE = 0
};

typedef aaudio_result_t (*fn_create_builder)(AAudioStreamBuilder **);
typedef void (*fn_set_int)(AAudioStreamBuilder *, int32_t);
typedef void (*fn_set_cb)(AAudioStreamBuilder *, AAudioStream_dataCallback, void *);
typedef void (*fn_set_error_cb)(AAudioStreamBuilder *, AAudioStream_errorCallback, void *);
typedef aaudio_result_t (*fn_open)(AAudioStreamBuilder *, AAudioStream **);
typedef aaudio_result_t (*fn_delete_builder)(AAudioStreamBuilder *);
typedef aaudio_result_t (*fn_stream_op)(AAudioStream *);
typedef int32_t (*fn_get_int)(AAudioStream *);

static void *aaudio_lib = NULL;
static pthread_once_t aaudio_once = PTHREAD_ONCE_INIT;
static int aaudio_loaded = 0;
static AAudioStream *active_stream = NULL;
static int active_rate = 0; // read by the audio thread, set before the stream starts
static fn_create_builder p_create_builder;
static fn_set_int p_set_direction;
static fn_set_int p_set_sample_rate;
static fn_set_int p_set_channel_count;
static fn_set_int p_set_format;
static fn_set_int p_set_perf_mode;
static fn_set_int p_set_input_preset;
static fn_set_cb p_set_data_cb;
static fn_set_error_cb p_set_error_cb;
static fn_open p_open_stream;
static fn_delete_builder p_delete_builder;
static fn_stream_op p_request_start;
static fn_stream_op p_request_stop;
static fn_stream_op p_close;
static fn_get_int p_get_sample_rate;
static fn_get_int p_get_channel_count;

// Once, since isAvailable and start may first come from two threads
static void load_aaudio_once(void) {
    aaudio_lib = dlopen("libaaudio.so", RTLD_NOW);
    if (aaudio_lib == NULL) {
        return;
    }
    p_create_builder = (fn_create_builder) dlsym(aaudio_lib, "AAudio_createStreamBuilder");
    p_set_direction = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setDirection");
    p_set_sample_rate = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setSampleRate");
    p_set_channel_count = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setChannelCount");
    p_set_format = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setFormat");
    p_set_perf_mode = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setPerformanceMode");
    p_set_input_preset = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setInputPreset");
    p_set_data_cb = (fn_set_cb) dlsym(aaudio_lib, "AAudioStreamBuilder_setDataCallback");
    p_set_error_cb = (fn_set_error_cb) dlsym(aaudio_lib, "AAudioStreamBuilder_setErrorCallback");
    p_open_stream = (fn_open) dlsym(aaudio_lib, "AAudioStreamBuilder_openStream");
    p_delete_builder = (fn_delete_builder) dlsym(aaudio_lib, "AAudioStreamBuilder_delete");
    p_request_start = (fn_stream_op) dlsym(aaudio_lib, "AAudioStream_requestStart");
    p_request_stop = (fn_stream_op) dlsym(aaudio_lib, "AAudioStream_requestStop");
    p_close = (fn_stream_op) dlsym(aaudio_lib, "AAudioStream_close");
    p_get_sample_rate = (fn_get_int) dlsym(aaudio_lib, "AAudioStream_getSampleRate");
    p_get_channel_count = (fn_get_int) dlsym(aaudio_lib, "AAudioStream_getChannelCount");
    aaudio_loaded = p_create_builder && p_set_direction && p_set_sample_rate && p_set_channel_count
            && p_set_format && p_set_perf_mode && p_set_input_preset && p_set_data_cb && p_set_error_cb && p_open_stream
            && p_delete_builder && p_request_start && p_request_stop && p_close && p_get_sample_rate
            && p_get_channel_count;
}

static int load_aaudio(void) {
    pthread_once(&aaudio_once, load_aaudio_once);
    return aaudio_loaded;
}

// The real-time audio thread of Android. Only writes the frames into the ring
static aaudio_data_callback_result_t on_audio_data(
        AAudioStream *stream, void *userData, void *audioData, int32_t numFrames) {
    (void) stream;
    (void) userData;
    if (audioData != NULL && numFrames > 0) {
        // the last frame was captured about now, on the clock of MobilePlatform.clockNanos()
        struct timespec now;
        clock_gettime(CLOCK_BOOTTIME, &now);
        long long end = (long long) now.tv_sec * 1000000000LL + now.tv_nsec;
        mobile_audio_ring_write((const int16_t *) audioData, (size_t) numFrames,
                end - (long long) numFrames * 1000000000LL / active_rate);
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

// Called on a thread of AAudio after a disconnect, e.g., a headset plugged in or out. The stream may not be closed here
static void on_audio_error(AAudioStream *stream, void *userData, aaudio_result_t error) {
    (void) stream;
    (void) userData;
    (void) error;
    mobile_audio_ring_interrupt();
}

int mobile_audio_is_available(void) {
    return load_aaudio();
}

void mobile_audio_stop(void) {
    if (active_stream != NULL) {
        p_request_stop(active_stream);
        p_close(active_stream);
        active_stream = NULL;
    }
}

static AAudioStream *open_stream(int sample_rate, int channels, int preset) {
    AAudioStreamBuilder *builder = NULL;
    if (p_create_builder(&builder) != AAUDIO_OK || builder == NULL) {
        return NULL;
    }
    p_set_direction(builder, AAUDIO_DIRECTION_INPUT);
    p_set_sample_rate(builder, sample_rate);
    p_set_channel_count(builder, channels);
    p_set_format(builder, AAUDIO_FORMAT_PCM_I16);
    p_set_perf_mode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    p_set_input_preset(builder, preset);
    p_set_data_cb(builder, on_audio_data, NULL);
    p_set_error_cb(builder, on_audio_error, NULL);

    AAudioStream *stream = NULL;
    aaudio_result_t res = p_open_stream(builder, &stream);
    p_delete_builder(builder);
    if (res != AAUDIO_OK || stream == NULL) {
        return NULL;
    }
    if (p_get_channel_count(stream) != channels) {
        p_close(stream);
        return NULL;
    }
    return stream;
}

// The actual sample rate, 0 if no stream with this number of channels opened. processing is the ordinal of
// AudioFormat.Processing: RAW for unprocessed, or voice recognition on a phone without it, and VOICE for voice calls
int mobile_audio_start(int sample_rate, int channels, int processing) {
    mobile_audio_stop();
    if (!load_aaudio()) {
        return 0;
    }
    AAudioStream *stream = open_stream(sample_rate, channels,
            processing == 0 ? AAUDIO_INPUT_PRESET_UNPROCESSED : AAUDIO_INPUT_PRESET_VOICE_COMMUNICATION);
    if (stream == NULL && processing == 0) {
        stream = open_stream(sample_rate, channels, AAUDIO_INPUT_PRESET_VOICE_RECOGNITION);
    }
    if (stream == NULL) {
        return 0;
    }
    active_rate = p_get_sample_rate(stream);
    mobile_audio_ring_reset(channels, active_rate);
    if (active_rate <= 0 || p_request_start(stream) != AAUDIO_OK) {
        p_close(stream);
        return 0;
    }
    active_stream = stream;
    return active_rate;
}
