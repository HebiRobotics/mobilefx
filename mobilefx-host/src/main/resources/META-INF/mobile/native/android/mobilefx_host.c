// JNI side of FxActivity, linked into the image's library. FxActivity is a Dalvik source of this module, which
// MobilePackageFeature puts into the app's generated library module. Passes the Activity's surface, touches,
// and keys to glass_monocle's Android bridge (nativeBridge.c) and runs the JavaFX application on the launch thread.

#include <jni.h>
#include <dlfcn.h>
#include <stdatomic.h>
#include <android/log.h>
#include <android/native_window_jni.h>
#include "mobile_platform.h"

#define LOG_TAG "mobilefx-host"

// EGL/egl.h
#define EGL_HEIGHT 0x3056
#define EGL_WIDTH 0x3057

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

// Entry points of MobileFxLauncher.java, HostBridge.java, TextInput.java, AutofillForm.java, AndroidVsync.java, and
// ScreenReader.java, declared here since the image's header is generated after this file compiles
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

// Calls a static void method of FxActivity from a thread of the image, with or without one boolean or int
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

// Called by HostBridge. Dalvik finds the image's thread itself
void mobilefx_host_observe(void) {
    callActivity("startWindowReports", "()V", JNI_FALSE);
}

// Called by TextInput on the FX thread
// Android has no bar over the keyboard
void mobilefx_host_text_input(int kind, int returnKey, int autocorrect, int capitalization, int contentType, int accessory, int multiLine) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "setKeyboardType", "(IIZIIZ)V");
    if (id != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, kind, returnKey, autocorrect ? JNI_TRUE : JNI_FALSE,
                                     capitalization, contentType, multiLine ? JNI_TRUE : JNI_FALSE);
    }
    mobile_platform_detach_dalvik(env, attached);
}

void mobilefx_host_text_show(void) {
    callActivity("reopenKeyboard", "()V", 0);
}

// iOS's Writing Tools, which have no counterpart on Android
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
    jmethodID id = activityMethod(env, "setKeyboardText", "(ILjava/lang/String;II)V");
    jstring text = id == NULL ? NULL : (*env)->NewString(env, chars, length);
    if (text != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, version, text, selectionStart, selectionEnd);
        (*env)->DeleteLocalRef(env, text);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// Called by AutofillForm on the FX thread
void mobilefx_host_autofill_form(const jchar *chars, int length) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "setAutofillForm", "(Ljava/lang/String;)V");
    jstring form = id == NULL ? NULL : (*env)->NewString(env, chars, length);
    if (form != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, form);
        (*env)->DeleteLocalRef(env, form);
    }
    mobile_platform_detach_dalvik(env, attached);
}

void mobilefx_host_autofill_commit(void) {
    callActivity("commitAutofill", "()V", 0);
}

// Called by AndroidVsync from JavaFX's threads
void mobilefx_host_set_pulses_enabled(int on) {
    callActivity(on ? "startPulses" : "stopPulses", "()V", 0);
}

// Presents and pulses since FxActivity's frame counter last read them, counted only while it shows
static atomic_int presents;
static atomic_int pulses;
static atomic_bool counting;
static atomic_bool presented;

// The window size Glass reads, set by nativeSetSurface on the main thread. A swap that reads one new and one old
// value at most asks for one redraw too many
static atomic_int windowWidth;
static atomic_int windowHeight;

// Android's EGL resizes a surface's buffers only after the next swap, so the first frame after a rotation goes into a
// buffer of the old size and stays on screen when the scene draws nothing more. True once per window size that a
// frame missed, on the render thread, for the swap to ask Glass for another frame. Keyed on the size, as a window
// resized in steps can present one new size into the next
static int presentsOldSize(void *display, void *surface) {
    static unsigned int (*query)(void *, void *, int, int *);
    static int askedWidth, askedHeight;
    if (query == NULL) {
        query = (unsigned int (*)(void *, void *, int, int *)) dlsym(dlopen("libEGL.so", RTLD_NOW), "eglQuerySurface");
    }
    int width = -1, height = -1;
    query(display, surface, EGL_WIDTH, &width);
    query(display, surface, EGL_HEIGHT, &height);
    int expectedWidth = atomic_load(&windowWidth);
    int expectedHeight = atomic_load(&windowHeight);
    if (expectedWidth <= 0 || expectedHeight <= 0) {
        return 0;
    }
    if (width == expectedWidth && height == expectedHeight) {
        askedWidth = askedHeight = 0;
        return 0;
    }
    if (askedWidth == expectedWidth && askedHeight == expectedHeight) {
        return 0;
    }
    askedWidth = expectedWidth;
    askedHeight = expectedHeight;
    return 1;
}

// Glass's EGL.c links against this definition before libEGL's, so every present of JavaFX's renderer counts,
// and the first one removes FxActivity's cover from the window
__attribute__((visibility("hidden"))) unsigned int eglSwapBuffers(void *display, void *surface) {
    static unsigned int (*swap)(void *, void *);
    if (swap == NULL) {
        swap = (unsigned int (*)(void *, void *)) dlsym(dlopen("libEGL.so", RTLD_NOW), "eglSwapBuffers");
    }
    if (atomic_load_explicit(&counting, memory_order_relaxed)) {
        atomic_fetch_add(&presents, 1);
    }
    int oldSize = presentsOldSize(display, surface);
    unsigned int swapped = swap(display, surface);
    if (swapped && !atomic_exchange(&presented, 1)) {
        callActivity("hideLaunchScreen", "()V", JNI_FALSE);
    }
    if (swapped && oldSize) {
        callActivity("redraw", "()V", JNI_FALSE);
    }
    return swapped;
}

// Called by FrameCounter on the FX thread
void mobilefx_host_count_pulse(void) {
    atomic_fetch_add(&pulses, 1);
}

void mobilefx_host_set_frame_counter_visible(int on) {
    atomic_store(&counting, on != 0);
    callActivity("setFrameCounterVisible", "(Z)V", on != 0);
}

JNIEXPORT jlong JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeFrames(JNIEnv *env, jclass type) {
    jlong presented = atomic_exchange(&presents, 0);
    return presented << 32 | (jlong) atomic_exchange(&pulses, 0);
}

// Called by ScreenReader on the FX thread
void mobilefx_host_reader_observe(void) {
    callActivity("startReaderReports", "()V", 0);
}

void mobilefx_host_reader_tree(const jchar *chars, int length) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = activityMethod(env, "setReaderTree", "(Ljava/lang/String;)V");
    jstring tree = id == NULL ? NULL : (*env)->NewString(env, chars, length);
    if (tree != NULL) {
        (*env)->CallStaticVoidMethod(env, activityClass, id, tree);
        (*env)->DeleteLocalRef(env, tree);
    }
    mobile_platform_detach_dalvik(env, attached);
}

static jclass glyphsClass; // DalvikGlyphs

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

// Called by AndroidGlyphs, measure from the FX thread and render from the render thread.
// out: advance x64, left, top, width, height
int mobilefx_host_glyph_measure(const jchar *chars, int length, float sizePx, const float *matrix, int flags, int *out) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikGlyphs", &glyphsClass,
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
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikGlyphs", &glyphsClass,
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

// A glyph id of one of DalvikShaper's fonts, from the render thread
void mobilefx_host_glyph_render_id(int font, int glyph, float sizePx, const float *matrix, int flags, int left, int top,
                                   int width, int height, jbyte *into, int size) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikGlyphs", &glyphsClass,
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

static jclass shaperClass; // DalvikShaper

// Called by AndroidShaper from the FX thread. Returns the glyph count, -1 below Android 12 or on a failure. ints
// and floats are filled only when the glyphs fit: fonts, glyph ids, and clusters, then x, y, and the advance
int mobilefx_host_shape(const jchar *chars, int length, int rtl, const jchar *file, int fileLength, float size, int style,
                        int *ints, int intCount, float *floats, int floatCount) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikShaper", &shaperClass,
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

static jclass clipboardClass; // DalvikClipboard

// Called by AndroidClipboard from the FX thread. Returns the timestamp of the new clip, or 0 if copying failed
long long mobilefx_host_clipboard_set_text(const jchar *chars, int length) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikClipboard", &clipboardClass,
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
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikClipboard", &clipboardClass,
            "getTimestamp", "(Landroid/content/Context;)J", &id, &attached);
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
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikClipboard", &clipboardClass,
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

// Returns the length of the clip in chars, -1 for no text. chars is only filled if the text fits
int mobilefx_host_clipboard_get_text(jchar *chars, int capacity) {
    int attached;
    jmethodID id;
    JNIEnv *env = mobile_platform_find_dalvik("us.hebi.mobilefx.host.android.DalvikClipboard", &clipboardClass,
            "getText", "(Landroid/content/Context;)Ljava/lang/String;", &id, &attached);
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

// Called by HostBridge on the FX thread, with the answer to nativePickNativeView
void mobilefx_host_native_view_picked(int id) {
    callActivity("onNativeViewPicked", "(I)V", id);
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

// Called by HostBridge on the FX thread, while a drag moves the keyboard
void mobilefx_host_move_keyboard_by(double dp) {
    callActivityDouble("moveKeyboardBy", dp);
}

void mobilefx_host_release_keyboard(double dpPerSecond) {
    callActivityDouble("releaseKeyboard", dpPerSecond);
}

// Called by HostBridge on the FX thread when a drag takes over the keyboard. Returns the overlap [dp] of the keyboard
// when it is fully shown
double mobilefx_host_get_shown_keyboard_overlap(void) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return 0;
    }
    jmethodID id = activityMethod(env, "getShownKeyboardOverlap", "()D");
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

static ANativeWindow *window; // the host owns the reference acquired by ANativeWindow_fromSurface, glass only borrows it

// Glass sizes its screen from the window's width and height, which after a resize report the old size until the
// next buffer is queued. Set, they report the surface's size
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeSetSurface(
        JNIEnv *env, jclass type, jobject surface, jint width, jint height, jfloat density) {
    ANativeWindow *previous = window;
    window = surface != NULL ? ANativeWindow_fromSurface(env, surface) : NULL;
    if (window != NULL && width > 0 && height > 0) {
        ANativeWindow_setBuffersGeometry(window, width, height, 0);
    }
    atomic_store(&windowWidth, window != NULL ? ANativeWindow_getWidth(window) : 0);
    atomic_store(&windowHeight, window != NULL ? ANativeWindow_getHeight(window) : 0);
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

// Before the first touch Glass has nothing to send keys to, and a key sent before that throws an exception in Glass
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeKey(
        JNIEnv *env, jclass type, jint action, jint key, jcharArray jchars, jint modifiers) {
    jchar *chars = (*env)->GetCharArrayElements(env, jchars, NULL);
    androidJfx_gotKeyEvent(action, key, chars, (*env)->GetArrayLength(env, jchars), modifiers);
    describeException("key");
    (*env)->ReleaseCharArrayElements(env, jchars, chars, JNI_ABORT);
}

// A sample of the finger that JavaFX's mouse follows, sent by FxActivity before the event it is part of
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_host_android_FxActivity_nativeTouchSample(
        JNIEnv *env, jclass type, jint phase, jlong nanos, jdouble x, jdouble y) {
    mobilefx_host_touch(mobile_platform_thread(), phase, nanos, x, y);
}

// Monocle takes the points as the ones down, and of primary it only reads -1, for none, which the lift of the last
// one sends (AndroidInputDeviceRegistry.gotTouchEventFromNative). Android still lists a finger in its own lift. That
// finger is left out here, or Monocle would release it only with the next move of a finger that stays down. Otherwise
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
