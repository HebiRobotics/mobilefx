// Android natives of the media player and view, linked into the image. The players are Dalvik's (DalvikMediaPlayer
// and DalvikMediaView in the dalvik directory), whose main thread calls back into the image with the player's events.

#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_media_on_ready(void *thread, void *handle, long long durationMs);
void mobilefx_media_on_video_size(void *thread, void *handle, int width, int height);
void mobilefx_media_on_state(void *thread, void *handle, int state);
void mobilefx_media_on_time(void *thread, void *handle, long long positionMs);
void mobilefx_media_on_buffer(void *thread, void *handle, long long bufferedMs);
void mobilefx_media_on_end(void *thread, void *handle);
void mobilefx_media_on_error(void *thread, void *handle, int type, const char *message);
void mobilefx_media_on_unregister(void *thread, void *handle);
void mobilefx_media_view_on_fullscreen(void *thread, void *handle, int fullscreen);
void mobilefx_media_view_on_unregister(void *thread, void *handle);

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

// The player's create in the image calls this directly: the id of a new paused player, whose upcalls pass the
// handle, 0 without Dalvik. The headers are "Name: value" lines, empty for none
int mobilefx_media_player_create(void *handle, const char *url, const char *headers) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findPlayer("create", "(JLjava/lang/String;Ljava/lang/String;)I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jstring dalvikUrl = mobile_platform_new_string(dalvikEnv, url);
    jstring dalvikHeaders = mobile_platform_new_string(dalvikEnv, headers);
    jint player = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, playerClass, method, (jlong) (intptr_t) handle,
            dalvikUrl, dalvikHeaders);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikHeaders);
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

// The media view's create in the image calls this directly: the id of a new view, whose upcalls pass the handle, 0
// without Dalvik
int mobilefx_media_view_create(void *handle) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("create", "(J)I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint view = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, viewClass, method, (jlong) (intptr_t) handle);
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

// Fits (0), crops (1) or stretches (2) a video of that size to the view's frame, a size of 0 by 0 stretches. Called
// directly by the image
void mobilefx_media_view_set_fit(int view, int mode, int width, int height) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("setFit", "(IIII)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, viewClass, method, (jint) view, (jint) mode, (jint) width,
            (jint) height);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// The color of the bars around a fitted video and of the view where no video shows. Called directly by the image
void mobilefx_media_view_set_bar_color(int view, int argb) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("setBarColor", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, viewClass, method, (jint) view, (jint) argb);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Shows or hides media3's controls over the video, called directly by the image
void mobilefx_media_view_set_controls(int view, int shown) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("setControls", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, viewClass, method, (jint) view, (jboolean) (shown != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// Enters (1) or leaves (0) the fullscreen, called directly by the image
void mobilefx_media_view_set_fullscreen(int view, int fullscreen) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findView("setFullscreen", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, viewClass, method, (jint) view, (jboolean) (fullscreen != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// On Dalvik's main thread, as are the calls below. The duration in milliseconds, -1 unknown, -2 live
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeReady(
        JNIEnv *env, jclass type, jlong handle, jlong durationMs) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_ready(thread, (void *) (intptr_t) handle, durationMs);
}

// The video size in display pixels
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeVideoSize(
        JNIEnv *env, jclass type, jlong handle, jint width, jint height) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_video_size(thread, (void *) (intptr_t) handle, width, height);
}

// The state changed, 0 resting, 1 playing, 2 waiting to play
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeState(
        JNIEnv *env, jclass type, jlong handle, jint state) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_state(thread, (void *) (intptr_t) handle, state);
}

// The position in milliseconds
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeTime(
        JNIEnv *env, jclass type, jlong handle, jlong positionMs) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_time(thread, (void *) (intptr_t) handle, positionMs);
}

// The buffered position in milliseconds
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeBuffer(
        JNIEnv *env, jclass type, jlong handle, jlong bufferedMs) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_buffer(thread, (void *) (intptr_t) handle, bufferedMs);
}

// The media reached its end, looped or not
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeEnd(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_end(thread, (void *) (intptr_t) handle);
}

// Playback failed for good, the type as MediaException.Type's
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeError(
        JNIEnv *env, jclass type, jlong handle, jint errorType, jstring message) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *messageChars = mobile_platform_utf8_chars(env, message);
    mobilefx_media_on_error(thread, (void *) (intptr_t) handle, errorType, messageChars);
    free(messageChars);
}

// The close's last step: the image releases the handle, no upcall passes it after this
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaPlayer_nativeUnregister(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_on_unregister(thread, (void *) (intptr_t) handle);
}

// On Dalvik's main thread, as is the unregister. The view entered or left the fullscreen
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaView_nativeFullscreen(
        JNIEnv *env, jclass type, jlong handle, jboolean fullscreen) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_view_on_fullscreen(thread, (void *) (intptr_t) handle, fullscreen ? 1 : 0);
}

// The view's close's last step: the image releases the handle, no upcall passes it after this
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_media_android_DalvikMediaView_nativeUnregister(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_media_view_on_unregister(thread, (void *) (intptr_t) handle);
}
