// Android natives of the media player and view, linked into the image. The players are Dalvik's (DalvikMediaPlayer
// and DalvikMediaView in the dalvik directory), whose main thread calls back into the image with the player's events.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_media_on_ready(void *thread, int player, long long durationMs);
void mobilefx_media_on_video_size(void *thread, int player, int width, int height);
void mobilefx_media_on_state(void *thread, int player, int state);
void mobilefx_media_on_time(void *thread, int player, long long positionMs);
void mobilefx_media_on_buffer(void *thread, int player, long long bufferedMs);
void mobilefx_media_on_end(void *thread, int player);
void mobilefx_media_on_error(void *thread, int player, int type, const char *message);

static jclass playerClass; // a global ref in Dalvik
static jclass viewClass; // a global ref in Dalvik

static JNIEnv *findPlayer(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobilefx.media.android.DalvikMediaPlayer", &playerClass, method,
            signature, id, attached);
}

static JNIEnv *findView(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobilefx.media.android.DalvikMediaView", &viewClass, method,
            signature, id, attached);
}

// DalvikMediaPlayer.<method>(int), for the calls that take only the id
static void callId(const char *name, int player) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer(name, "(I)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, playerClass, method, (jint) player);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// DalvikMediaPlayer.<method>(int, double)
static void callDouble(const char *name, int player, double value) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer(name, "(ID)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, playerClass, method, (jint) player, (jdouble) value);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// The player's create in the image calls this directly: the id of a new paused player, 0 without Dalvik
int mobilefx_media_player_create(const char *url) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer("create", "(Ljava/lang/String;)I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    jint player = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, playerClass, method, dalvikUrl);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikUrl);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return player;
}

// Plays, called directly by the image
void mobilefx_media_player_play(int player) {
    callId("play", player);
}

// Pauses, called directly by the image
void mobilefx_media_player_pause(int player) {
    callId("pause", player);
}

// Seeks to a position in milliseconds, called directly by the image
void mobilefx_media_player_seek(int player, long long positionMs) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer("seek", "(IJ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, playerClass, method, (jint) player, (jlong) positionMs);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Sets the rate, now when playing, else at the next play. Called directly by the image
void mobilefx_media_player_set_rate(int player, double rate) {
    callDouble("setRate", player, rate);
}

// Sets the volume from 0 to 1, called directly by the image
void mobilefx_media_player_set_volume(int player, double volume) {
    callDouble("setVolume", player, volume);
}

// Turns looping on or off, called directly by the image
void mobilefx_media_player_set_looping(int player, int looping) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer("setLooping", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, playerClass, method, (jint) player, (jboolean) (looping != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Leaves the audio focus alone while mixing, called directly by the image
void mobilefx_media_player_set_mix_with_others(int player, int mix) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer("setMixWithOthers", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, playerClass, method, (jint) player, (jboolean) (mix != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Removes the listeners, unbinds and releases the player, called directly by the image
void mobilefx_media_player_close(int player) {
    callId("close", player);
}

// The media view's create in the image calls this directly: the id of a new view, 0 without Dalvik
int mobilefx_media_view_create(void) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("create", "()I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint view = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, viewClass, method);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return view;
}

// Shows a player in the view, 0 for none. Called directly by the image
void mobilefx_media_view_set_player(int view, int player) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("setPlayer", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, viewClass, method, (jint) view, (jint) player);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Crops a video of that size to the view's frame, 0 by 0 to stretch it there. Called directly by the image
void mobilefx_media_view_set_crop(int view, int width, int height) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("setCrop", "(III)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, viewClass, method, (jint) view, (jint) width, (jint) height);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// On Dalvik's main thread, as are the calls below. The duration in milliseconds, -1 unknown, -2 live
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeReady(
        JNIEnv *env, jclass type, jint player, jlong durationMs) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_ready(thread, player, durationMs);
}

// The video size in display pixels
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeVideoSize(
        JNIEnv *env, jclass type, jint player, jint width, jint height) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_video_size(thread, player, width, height);
}

// The state changed, 0 resting, 1 playing, 2 waiting to play
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeState(
        JNIEnv *env, jclass type, jint player, jint state) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_state(thread, player, state);
}

// The position in milliseconds
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeTime(
        JNIEnv *env, jclass type, jint player, jlong positionMs) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_time(thread, player, positionMs);
}

// The buffered position in milliseconds
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeBuffer(
        JNIEnv *env, jclass type, jint player, jlong bufferedMs) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_buffer(thread, player, bufferedMs);
}

// The media reached its end, looped or not
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeEnd(
        JNIEnv *env, jclass type, jint player) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_end(thread, player);
}

// Playback failed for good, the type as MediaException.Type's
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeError(
        JNIEnv *env, jclass type, jint player, jint errorType, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    mobilefx_media_on_error(thread, player, errorType, messageChars);
    free(messageChars);
}
