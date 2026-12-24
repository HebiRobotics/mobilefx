// Android natives of SoundClip, linked into the image. The SoundPool calls are in Dalvik (DalvikSoundPool.java), which
// runs plays and stops on the sound thread.

#include <jni.h>
#include "mobile_platform.h"

#define SOUND_POOL_CLASS "us.hebi.mobile.audio.android.DalvikSoundPool"

static jclass dalvikSoundPoolClass; // a global ref in Dalvik

// Called by SoundClip.load. Returns the sound, or 0 if it could not be decoded or there is no Dalvik
int mobile_sound_clip_load(char *path) {
    return mobile_platform_call_dalvik_int(SOUND_POOL_CLASS, &dalvikSoundPoolClass, "load", "(Ljava/lang/String;)I", path);
}

// Called by SoundClip.play. The volumes and the rate are doubles, since C turns floats into doubles in varargs
void mobile_sound_clip_play(int sound, double left, double right, int priority, int loop, double rate) {
    mobile_platform_call_dalvik(SOUND_POOL_CLASS, &dalvikSoundPoolClass, "play", "(IDDIID)V",
            (jint) sound, (jdouble) left, (jdouble) right, (jint) priority, (jint) loop, (jdouble) rate);
}

void mobile_sound_clip_stop(int sound) {
    mobile_platform_call_dalvik(SOUND_POOL_CLASS, &dalvikSoundPoolClass, "stop", "(I)V", (jint) sound);
}

int mobile_sound_clip_is_playing(int sound) {
    return mobile_platform_call_dalvik_boolean(SOUND_POOL_CLASS, &dalvikSoundPoolClass, "isPlaying", "(I)Z", (jint) sound);
}

void mobile_sound_clip_unload(int sound) {
    mobile_platform_call_dalvik(SOUND_POOL_CLASS, &dalvikSoundPoolClass, "unload", "(I)V", (jint) sound);
}
