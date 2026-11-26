// Android 48 kHz mono float microphone capture via AAudio (loaded dynamically with dlopen so no
// extra linker flags are required; available on Android API 26+, minSdk is 28).
#include "sampler_audio_buffer.h"

#include <dlfcn.h>
#include <stdint.h>
#include <stddef.h>

typedef struct AAudioStreamStruct AAudioStream;
typedef struct AAudioStreamBuilderStruct AAudioStreamBuilder;
typedef int32_t aaudio_result_t;
typedef int32_t aaudio_direction_t;
typedef int32_t aaudio_format_t;
typedef int32_t aaudio_performance_mode_t;
typedef int32_t aaudio_data_callback_result_t;

typedef aaudio_data_callback_result_t (*AAudioStream_dataCallback)(
        AAudioStream *stream, void *userData, void *audioData, int32_t numFrames);

enum {
    AAUDIO_OK = 0,
    AAUDIO_DIRECTION_INPUT = 1,
    AAUDIO_FORMAT_PCM_FLOAT = 2,
    AAUDIO_PERFORMANCE_MODE_LOW_LATENCY = 12,
    AAUDIO_CALLBACK_RESULT_CONTINUE = 0
};

typedef aaudio_result_t (*fn_create_builder)(AAudioStreamBuilder **);
typedef void (*fn_set_int)(AAudioStreamBuilder *, int32_t);
typedef void (*fn_set_cb)(AAudioStreamBuilder *, AAudioStream_dataCallback, void *);
typedef aaudio_result_t (*fn_open)(AAudioStreamBuilder *, AAudioStream **);
typedef aaudio_result_t (*fn_delete_builder)(AAudioStreamBuilder *);
typedef aaudio_result_t (*fn_stream_op)(AAudioStream *);
typedef int32_t (*fn_get_rate)(AAudioStream *);

static void *aaudio_lib = NULL;
static AAudioStream *active_stream = NULL;
static fn_create_builder p_create_builder;
static fn_set_int p_set_direction;
static fn_set_int p_set_sample_rate;
static fn_set_int p_set_channel_count;
static fn_set_int p_set_format;
static fn_set_int p_set_perf_mode;
static fn_set_cb p_set_data_cb;
static fn_open p_open_stream;
static fn_delete_builder p_delete_builder;
static fn_stream_op p_request_start;
static fn_stream_op p_request_stop;
static fn_stream_op p_close;
static fn_get_rate p_get_sample_rate;

static int load_aaudio(void) {
    if (aaudio_lib != NULL) {
        return 1;
    }
    aaudio_lib = dlopen("libaaudio.so", RTLD_NOW);
    if (aaudio_lib == NULL) {
        return 0;
    }
    p_create_builder = (fn_create_builder) dlsym(aaudio_lib, "AAudio_createStreamBuilder");
    p_set_direction = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setDirection");
    p_set_sample_rate = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setSampleRate");
    p_set_channel_count = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setChannelCount");
    p_set_format = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setFormat");
    p_set_perf_mode = (fn_set_int) dlsym(aaudio_lib, "AAudioStreamBuilder_setPerformanceMode");
    p_set_data_cb = (fn_set_cb) dlsym(aaudio_lib, "AAudioStreamBuilder_setDataCallback");
    p_open_stream = (fn_open) dlsym(aaudio_lib, "AAudioStreamBuilder_openStream");
    p_delete_builder = (fn_delete_builder) dlsym(aaudio_lib, "AAudioStreamBuilder_delete");
    p_request_start = (fn_stream_op) dlsym(aaudio_lib, "AAudioStream_requestStart");
    p_request_stop = (fn_stream_op) dlsym(aaudio_lib, "AAudioStream_requestStop");
    p_close = (fn_stream_op) dlsym(aaudio_lib, "AAudioStream_close");
    p_get_sample_rate = (fn_get_rate) dlsym(aaudio_lib, "AAudioStream_getSampleRate");
    return p_create_builder && p_set_direction && p_set_sample_rate && p_set_channel_count
            && p_set_format && p_set_perf_mode && p_set_data_cb && p_open_stream
            && p_delete_builder && p_request_start && p_request_stop && p_close && p_get_sample_rate;
}

// Runs on Android's real-time audio thread: wait-free memcpy into C front buffer, zero JVM/GC contact.
static aaudio_data_callback_result_t on_audio_data(
        AAudioStream *stream, void *userData, void *audioData, int32_t numFrames) {
    (void) stream;
    (void) userData;
    if (audioData != NULL && numFrames > 0) {
        sampler_audio_buffer_write((const float *) audioData, (size_t) numFrames);
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void sampler_audio_stop(void) {
    if (active_stream != NULL) {
        p_request_stop(active_stream);
        p_close(active_stream);
        active_stream = NULL;
    }
    sampler_audio_buffer_reset();
}

int sampler_audio_start(int sample_rate) {
    sampler_audio_stop();
    if (!load_aaudio()) {
        return 0;
    }
    AAudioStreamBuilder *builder = NULL;
    if (p_create_builder(&builder) != AAUDIO_OK || builder == NULL) {
        return 0;
    }
    p_set_direction(builder, AAUDIO_DIRECTION_INPUT);
    p_set_sample_rate(builder, sample_rate > 0 ? sample_rate : 48000);
    p_set_channel_count(builder, 1);
    p_set_format(builder, AAUDIO_FORMAT_PCM_FLOAT);
    p_set_perf_mode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    p_set_data_cb(builder, on_audio_data, NULL);

    AAudioStream *stream = NULL;
    aaudio_result_t res = p_open_stream(builder, &stream);
    p_delete_builder(builder);
    if (res != AAUDIO_OK || stream == NULL) {
        return 0;
    }
    if (p_request_start(stream) != AAUDIO_OK) {
        p_close(stream);
        return 0;
    }
    active_stream = stream;
    return p_get_sample_rate(stream);
}

int sampler_audio_drain(float *dst, int max_samples) {
    return sampler_audio_buffer_swap_copy(dst, max_samples);
}
