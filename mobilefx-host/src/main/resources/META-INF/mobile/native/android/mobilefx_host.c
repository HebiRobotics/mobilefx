// JNI side of FxActivity (this module's Gradle library), linked into the image's library: hands the
// Activity's surface, touches and keys to glass_monocle's Android bridge (nativeBridge.c) and runs
// the JavaFX application on the launch thread.

#include <jni.h>
#include <dlfcn.h>
#include <stdatomic.h>
#include <android/log.h>
#include <android/native_window_jni.h>
#include "mobile_platform.h"

#define LOG_TAG "mobilefx-host"

// com_sun_glass_events_TouchEvent
#define TOUCH_RELEASED 813
#define TOUCH_STILL 814

// glass_monocle
void androidJfx_setNativeWindow(ANativeWindow *nativeWindow);
void androidJfx_setDensity(float nativeDensity);
void androidJfx_gotTouchEvent(int count, int *actions, int *ids, int *xs, int *ys, int primary);
void androidJfx_gotKeyEvent(int action, int keyCode, jchar *chars, int count, int mods);
void androidJfx_requestGlassToRedraw(void);
int to_jfx_touch_action(int state);
extern JNIEnv *javaEnv; // the image's env of the thread that delivers the events

// Entry points of MobileFxLauncher.java, HostBridge.java, TextInput.java, AutofillForm.java, AndroidVsync.java and
// ScreenReader.java, whose header does not exist yet when this compiles
int mobilefx_host_launch(void *thread, char *applicationClass);
void mobilefx_host_safe_area(void *thread, double top, double right, double bottom, double left);
void mobilefx_host_keyboard(void *thread, double height, double seconds, double x1, double y1, double x2, double y2);
void mobilefx_host_text_back(void *thread);
void mobilefx_host_vsync(void *thread);
void mobilefx_host_touch(void *thread, int phase, long long nanos, double x, double y);
void mobilefx_host_text_edited(void *thread, int basedOn, const jchar *chars, int length,
                               int selectionStart, int selectionEnd, int composingStart, int composingEnd);
void mobilefx_host_autofilled(void *thread, int id, const jchar *chars, int length);
void mobilefx_host_reader(void *thread, int on);
void mobilefx_host_reader_action(void *thread, int id, int action);
void mobilefx_host_native_view_pick_later(void *thread, double x, double y);

static jclass activityClass; // FxActivity

static jmethodID activityMethod(JNIEnv *env, const char *method, const char *signature) {
    if (activityClass == NULL) {
        activityClass = mobile_platform_load_dalvik_class("us.hebi.mobilefx.host.android.FxActivity");
    }
    return activityClass == NULL ? NULL : (*env)->GetStaticMethodID(env, activityClass, method, signature);
}

// Calls a static void method of FxActivity from a thread of the image, with or without the one boolean or int
static void callActivity(const char *method, const char *signature, jint argument) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, method, signature);
    if (id != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, argument);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// HostBridge in the image calls this directly. Dalvik finds the image's thread itself
void mobilefx_host_observe(void) {
    callActivity("observeWindow", "()V", JNI_FALSE);
}

// TextInput in the image calls these directly, on the FX thread
// Android has no bar over the keyboard
void mobilefx_host_text_input(int kind, int returnKey, int autocorrect, int capitalization, int contentType, int accessory, int multiLine) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "textInput", "(IIZIIZ)V");
    if (id != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, kind, returnKey, autocorrect ? JNI_TRUE : JNI_FALSE,
                                     capitalization, contentType, multiLine ? JNI_TRUE : JNI_FALSE);
    }
    mobile_platform_detach_dalvik(env, attached);
}

void mobilefx_host_text_show(void) {
    callActivity("textShow", "()V", 0);
}

// iOS's Writing Tools, which Android has no counterpart of
int mobilefx_host_writing_tools_available(void) {
    return 0;
}

void mobilefx_host_writing_tools_show(void) {
}

void mobilefx_host_text_state(int version, const jchar *chars, int length, int selectionStart, int selectionEnd) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "textState", "(ILjava/lang/String;II)V");
    jstring text = id == NULL ? NULL : (*env)->NewString(env, chars, length);
    if (text != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, version, text, selectionStart, selectionEnd);
        (*env)->DeleteLocalRef(env, text);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// AutofillForm in the image calls these directly, on the FX thread
void mobilefx_host_autofill_form(const jchar *chars, int length) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "autofillForm", "(Ljava/lang/String;)V");
    jstring form = id == NULL ? NULL : (*env)->NewString(env, chars, length);
    if (form != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, form);
        (*env)->DeleteLocalRef(env, form);
    }
    mobile_platform_detach_dalvik(env, attached);
}

void mobilefx_host_autofill_commit(void) {
    callActivity("autofillCommit", "()V", 0);
}

// AndroidVsync in the image calls this directly, from JavaFX's threads
void mobilefx_host_frames(int on) {
    callActivity("frames", "(Z)V", on != 0);
}

// Presents and pulses since FxActivity's frame counter last read them, counted only while it shows
static atomic_int presents;
static atomic_int pulses;
static atomic_bool counting;
static atomic_bool presented;

// Glass's EGL.c links against this definition before libEGL's, so every present of JavaFX's renderer counts,
// and the first one takes FxActivity's cover off the window
__attribute__((visibility("hidden"))) unsigned int eglSwapBuffers(void *display, void *surface) {
    static unsigned int (*swap)(void *, void *);
    if (swap == NULL) {
        swap = (unsigned int (*)(void *, void *)) dlsym(dlopen("libEGL.so", RTLD_NOW), "eglSwapBuffers");
    }
    if (atomic_load_explicit(&counting, memory_order_relaxed)) {
        atomic_fetch_add(&presents, 1);
    }
    unsigned int swapped = swap(display, surface);
    if (swapped && !atomic_exchange(&presented, 1)) {
        callActivity("hideLaunchScreen", "()V", JNI_FALSE);
    }
    return swapped;
}

// FrameCounter in the image calls these directly, on the FX thread
void mobilefx_host_pulsed(void) {
    atomic_fetch_add(&pulses, 1);
}

void mobilefx_host_frame_counter(int on) {
    atomic_store(&counting, on != 0);
    callActivity("frameCounter", "(Z)V", on != 0);
}

JNIEXPORT jlong JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeFrames(JNIEnv *env, jclass type) {
    jlong presented = atomic_exchange(&presents, 0);
    return presented << 32 | (jlong) atomic_exchange(&pulses, 0);
}

// ScreenReader in the image calls these directly, on the FX thread
void mobilefx_host_reader_observe(void) {
    callActivity("readerObserve", "()V", 0);
}

void mobilefx_host_reader_tree(const jchar *chars, int length) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "readerTree", "(Ljava/lang/String;)V");
    jstring tree = id == NULL ? NULL : (*env)->NewString(env, chars, length);
    if (tree != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, tree);
        (*env)->DeleteLocalRef(env, tree);
    }
    mobile_platform_detach_dalvik(env, attached);
}

static jclass glyphsClass; // FxGlyphs

// The text and the matrix, NULL for none, as Dalvik arrays and strings. 0 if one could not be made
static int glyphArguments(JNIEnv *env, const jchar *chars, int length, const float *matrix, jstring *text, jfloatArray *values) {
    *text = (*env)->NewString(env, chars, length);
    *values = NULL;
    if (matrix != NULL) {
        *values = (*env)->NewFloatArray(env, 4);
        if (*values != NULL) {
            (*env)->SetFloatArrayRegion(env, *values, 0, 4, matrix);
        }
    }
    return *text != NULL && (matrix == NULL || *values != NULL);
}

// AndroidGlyphs in the image calls these directly, measure from the FX thread and render from the render thread.
// out: advance x64, left, top, width, height
int mobilefx_host_glyph_measure(const jchar *chars, int length, float sizePx, const float *matrix, int flags, int *out) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxGlyphs", &glyphsClass,
            "measure", "(Ljava/lang/String;F[FI[I)Z", &id, &attached);
    if (env == NULL) {
        return 0;
    }
    jboolean found = JNI_FALSE;
    jstring text;
    jfloatArray values;
    jintArray results = (*env)->NewIntArray(env, 5);
    if (glyphArguments(env, chars, length, matrix, &text, &values) && results != NULL) {
        found = (*env)->CallStaticBooleanMethod(env, glyphsClass, id, text, sizePx, values, flags, results);
        if (found && !(*env)->ExceptionCheck(env)) {
            (*env)->GetIntArrayRegion(env, results, 0, 5, out);
        } else {
            found = JNI_FALSE;
        }
    }
    (*env)->DeleteLocalRef(env, text);
    (*env)->DeleteLocalRef(env, values);
    (*env)->DeleteLocalRef(env, results);
    mobile_platform_detach_dalvik(env, attached);
    return found;
}

void mobilefx_host_glyph_render(const jchar *chars, int length, float sizePx, const float *matrix, int flags,
                                jbyte *into, int size) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxGlyphs", &glyphsClass,
            "render", "(Ljava/lang/String;F[FI[B)V", &id, &attached);
    if (env == NULL) {
        return;
    }
    jstring text;
    jfloatArray values;
    jbyteArray image = (*env)->NewByteArray(env, size);
    if (glyphArguments(env, chars, length, matrix, &text, &values) && image != NULL) {
        (*env)->CallStaticVoidMethod(env, glyphsClass, id, text, sizePx, values, flags, image);
        if (!(*env)->ExceptionCheck(env)) {
            (*env)->GetByteArrayRegion(env, image, 0, size, into);
        }
    }
    (*env)->DeleteLocalRef(env, text);
    (*env)->DeleteLocalRef(env, values);
    (*env)->DeleteLocalRef(env, image);
    mobile_platform_detach_dalvik(env, attached);
}

// A glyph id of a font of FxShaper's, from the render thread
void mobilefx_host_glyph_render_id(int font, int glyph, float sizePx, const float *matrix, int flags, int left, int top,
                                   int width, int height, jbyte *into, int size) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxGlyphs", &glyphsClass,
            "renderGlyph", "(IIF[FIIIII[B)V", &id, &attached);
    if (env == NULL) {
        return;
    }
    jfloatArray values = NULL;
    if (matrix != NULL) {
        values = (*env)->NewFloatArray(env, 4);
        if (values != NULL) {
            (*env)->SetFloatArrayRegion(env, values, 0, 4, matrix);
        }
    }
    jbyteArray image = (*env)->NewByteArray(env, size);
    if ((matrix == NULL || values != NULL) && image != NULL) {
        (*env)->CallStaticVoidMethod(env, glyphsClass, id, font, glyph, sizePx, values, flags, left, top, width, height,
                                     image);
        if (!(*env)->ExceptionCheck(env)) {
            (*env)->GetByteArrayRegion(env, image, 0, size, into);
        }
    }
    (*env)->DeleteLocalRef(env, values);
    (*env)->DeleteLocalRef(env, image);
    mobile_platform_detach_dalvik(env, attached);
}

static jclass shaperClass; // FxShaper

// AndroidShaper in the image calls this directly, from the FX thread. The glyph count, -1 below Android 12 or on a
// failure. ints and floats are filled only when the glyphs fit: fonts, glyph ids and clusters, then x, y and the advance
int mobilefx_host_shape(const jchar *chars, int length, int rtl, const jchar *file, int fileLength, float size, int style,
                        int *ints, int intCount, float *floats, int floatCount) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxShaper", &shaperClass,
            "shape", "(Ljava/lang/String;ZLjava/lang/String;FI[I[F)I", &id, &attached);
    if (env == NULL) {
        return -1;
    }
    int count = -1;
    jstring text = (*env)->NewString(env, chars, length);
    jstring fontFile = file == NULL ? NULL : (*env)->NewString(env, file, fileLength);
    jintArray intArray = (*env)->NewIntArray(env, intCount);
    jfloatArray floatArray = (*env)->NewFloatArray(env, floatCount);
    if (text != NULL && (file == NULL || fontFile != NULL) && intArray != NULL && floatArray != NULL) {
        count = (*env)->CallStaticIntMethod(env, shaperClass, id, text, rtl ? JNI_TRUE : JNI_FALSE, fontFile, size,
                                            style, intArray, floatArray);
        if ((*env)->ExceptionCheck(env)) {
            count = -1;
        } else if (count >= 0 && 3 * count <= intCount && 2 * count + 1 <= floatCount) {
            (*env)->GetIntArrayRegion(env, intArray, 0, 3 * count, ints);
            (*env)->GetFloatArrayRegion(env, floatArray, 0, 2 * count + 1, floats);
        }
    }
    (*env)->DeleteLocalRef(env, text);
    (*env)->DeleteLocalRef(env, fontFile);
    (*env)->DeleteLocalRef(env, intArray);
    (*env)->DeleteLocalRef(env, floatArray);
    mobile_platform_detach_dalvik(env, attached);
    return count;
}

static jclass clipboardClass; // FxClipboard

// AndroidClipboard in the image calls these directly, from the FX thread. The new clip's timestamp, 0 on a failure
long long mobilefx_host_clipboard_set(const jchar *chars, int length) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxClipboard", &clipboardClass,
            "setText", "(Landroid/content/Context;Ljava/lang/String;)J", &id, &attached);
    if (env == NULL) {
        return 0;
    }
    jlong stamp = 0;
    jstring text = (*env)->NewString(env, chars, length);
    if (text != NULL) {
        stamp = (*env)->CallStaticLongMethod(env, clipboardClass, id, mobile_platform_context(), text);
        if ((*env)->ExceptionCheck(env)) {
            stamp = 0;
        }
    }
    (*env)->DeleteLocalRef(env, text);
    mobile_platform_detach_dalvik(env, attached);
    return stamp;
}

long long mobilefx_host_clipboard_stamp(void) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxClipboard", &clipboardClass,
            "stamp", "(Landroid/content/Context;)J", &id, &attached);
    if (env == NULL) {
        return 0;
    }
    jlong stamp = (*env)->CallStaticLongMethod(env, clipboardClass, id, mobile_platform_context());
    if ((*env)->ExceptionCheck(env)) {
        stamp = 0;
    }
    mobile_platform_detach_dalvik(env, attached);
    return stamp;
}

int mobilefx_host_clipboard_has_text(void) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxClipboard", &clipboardClass,
            "hasText", "(Landroid/content/Context;)Z", &id, &attached);
    if (env == NULL) {
        return 0;
    }
    jboolean has = (*env)->CallStaticBooleanMethod(env, clipboardClass, id, mobile_platform_context());
    if ((*env)->ExceptionCheck(env)) {
        has = JNI_FALSE;
    }
    mobile_platform_detach_dalvik(env, attached);
    return has;
}

// The clip's length in chars, -1 for no text. chars gets them only when they fit
int mobilefx_host_clipboard_text(jchar *chars, int capacity) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.FxClipboard", &clipboardClass,
            "text", "(Landroid/content/Context;)Ljava/lang/String;", &id, &attached);
    if (env == NULL) {
        return -1;
    }
    int length = -1;
    jstring text = (*env)->CallStaticObjectMethod(env, clipboardClass, id, mobile_platform_context());
    if (text != NULL && !(*env)->ExceptionCheck(env)) {
        length = (*env)->GetStringLength(env, text);
        if (length <= capacity) {
            (*env)->GetStringRegion(env, text, 0, length, chars);
        }
    }
    (*env)->DeleteLocalRef(env, text);
    mobile_platform_detach_dalvik(env, attached);
    return length;
}

// HostBridge in the image calls this directly, on the FX thread, with the answer to nativePickNativeView
void mobilefx_host_native_view_picked(int id) {
    callActivity("nativeViewPicked", "(I)V", id);
}

// Calls a static void method of FxActivity that takes one double from a thread of the image
static void callActivityDouble(const char *method, jdouble argument) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, method, "(D)V");
    if (id != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, argument);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// HostBridge in the image calls these directly, on the FX thread, while a drag moves the keyboard
void mobilefx_host_keyboard_scrolled(double dp) {
    callActivityDouble("keyboardScrolled", dp);
}

void mobilefx_host_keyboard_released(double dpPerSecond) {
    callActivityDouble("keyboardReleased", dpPerSecond);
}

// HostBridge in the image calls this directly, on the FX thread, as a drag takes the keyboard: [dp] its overlap once shown
double mobilefx_host_keyboard_shown(void) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return 0;
    }
    jmethodID id = activityMethod(env, "keyboardShown", "()D");
    jdouble shown = id == NULL ? 0 : (*env)->CallStaticDoubleMethod(env, activityClass, id);
    mobile_platform_detach_dalvik(env, attached);
    return shown;
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativePickNativeView(JNIEnv *env, jclass type, jdouble x, jdouble y) {
    mobilefx_host_native_view_pick_later(mobile_platform_thread(), x, y);
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeReader(JNIEnv *env, jclass type, jboolean on) {
    mobilefx_host_reader(mobile_platform_thread(), on);
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeReaderAction(JNIEnv *env, jclass type, jint id, jint action) {
    mobilefx_host_reader_action(mobile_platform_thread(), id, action);
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeTextBack(JNIEnv *env, jclass type) {
    mobilefx_host_text_back(mobile_platform_thread());
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeVsync(JNIEnv *env, jclass type) {
    mobilefx_host_vsync(mobile_platform_thread());
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeSafeArea(
        JNIEnv *env, jclass type, jdouble top, jdouble right, jdouble bottom, jdouble left) {
    mobilefx_host_safe_area(mobile_platform_thread(), top, right, bottom, left);
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeKeyboard(
        JNIEnv *env, jclass type, jdouble height, jdouble seconds, jdouble x1, jdouble y1, jdouble x2, jdouble y2) {
    mobilefx_host_keyboard(mobile_platform_thread(), height, seconds, x1, y1, x2, y2);
}

JNIEXPORT jint JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeLaunch(
        JNIEnv *env, jclass type, jstring applicationClass) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return 1;
    }
    const char *chars = (*env)->GetStringUTFChars(env, applicationClass, NULL);
    int status = mobilefx_host_launch(thread, (char *) chars);
    (*env)->ReleaseStringUTFChars(env, applicationClass, chars);
    return status;
}

static ANativeWindow *window; // the host owns the reference ANativeWindow_fromSurface acquired, glass only borrows it

// Glass sizes its screen from the window's width and height, which after a resize report the old size until the
// next buffer is queued. Set, they report the surface's size
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeSetSurface(
        JNIEnv *env, jclass type, jobject surface, jint width, jint height, jfloat density) {
    ANativeWindow *previous = window;
    window = surface != NULL ? ANativeWindow_fromSurface(env, surface) : NULL;
    if (window != NULL && width > 0 && height > 0) {
        ANativeWindow_setBuffersGeometry(window, width, height, 0);
    }
    androidJfx_setNativeWindow(window);
    if (previous != NULL) {
        ANativeWindow_release(previous);
    }
    androidJfx_setDensity(density);
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeRedraw(JNIEnv *env, jclass type) {
    androidJfx_requestGlassToRedraw();
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeTextEdited(
        JNIEnv *env, jclass type, jint basedOn, jstring text, jint selectionStart, jint selectionEnd,
        jint composingStart, jint composingEnd) {
    const jchar *chars = (*env)->GetStringChars(env, text, NULL);
    mobilefx_host_text_edited(mobile_platform_thread(), basedOn, chars, (*env)->GetStringLength(env, text),
                              selectionStart, selectionEnd, composingStart, composingEnd);
    (*env)->ReleaseStringChars(env, text, chars);
}

JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeAutofilled(
        JNIEnv *env, jclass type, jint id, jstring value) {
    const jchar *chars = (*env)->GetStringChars(env, value, NULL);
    mobilefx_host_autofilled(mobile_platform_thread(), id, chars, (*env)->GetStringLength(env, value));
    (*env)->ReleaseStringChars(env, value, chars);
}

// Glass runs Java code of the image in these calls, on its own env of this thread
static void describeException(const char *call) {
    if (javaEnv != NULL && (*javaEnv)->ExceptionCheck(javaEnv)) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "exception in the %s call", call);
        (*javaEnv)->ExceptionDescribe(javaEnv);
        (*javaEnv)->ExceptionClear(javaEnv);
    }
}

// Glass has nothing to send keys to before the first touch, which is an exception there
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeKey(
        JNIEnv *env, jclass type, jint action, jint key, jcharArray jchars, jint modifiers) {
    jchar *chars = (*env)->GetCharArrayElements(env, jchars, NULL);
    androidJfx_gotKeyEvent(action, key, chars, (*env)->GetArrayLength(env, jchars), modifiers);
    describeException("key");
    (*env)->ReleaseCharArrayElements(env, jchars, chars, JNI_ABORT);
}

// A sample of the finger that JavaFX's mouse follows, which FxActivity sends before the event it is part of
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeTouchSample(
        JNIEnv *env, jclass type, jint phase, jlong nanos, jdouble x, jdouble y) {
    mobilefx_host_touch(mobile_platform_thread(), phase, nanos, x, y);
}

// Monocle takes the points as the ones down and of primary only reads -1, for none, which the lift of the last
// one sends (AndroidInputDeviceRegistry.gotTouchEventFromNative). Android still lists a finger in its own lift,
// which is left out here, or Monocle would release it only with the next move of a finger that stays. Otherwise
// primary is the point that changed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeTouch(
        JNIEnv *env, jclass type, jint count, jintArray jactions, jintArray jids, jintArray jxs, jintArray jys) {
    jint *actions = (*env)->GetIntArrayElements(env, jactions, NULL);
    jint *ids = (*env)->GetIntArrayElements(env, jids, NULL);
    jint *xs = (*env)->GetIntArrayElements(env, jxs, NULL);
    jint *ys = (*env)->GetIntArrayElements(env, jys, NULL);
    int down = 0;
    int primary = 0;
    for (int i = 0; i < count; i++) {
        int action = to_jfx_touch_action(actions[i]);
        if (action == TOUCH_RELEASED) {
            continue;
        }
        if (action != TOUCH_STILL) {
            primary = down;
        }
        actions[down] = action;
        ids[down] = ids[i];
        xs[down] = xs[i];
        ys[down] = ys[i];
        down++;
    }
    androidJfx_gotTouchEvent(down == 0 ? count : down, actions, ids, xs, ys, down == 0 ? -1 : primary);
    describeException("touch");
    (*env)->ReleaseIntArrayElements(env, jactions, actions, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, jids, ids, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, jxs, xs, JNI_ABORT);
    (*env)->ReleaseIntArrayElements(env, jys, ys, JNI_ABORT);
}
