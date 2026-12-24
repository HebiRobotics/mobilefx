// Android host side of mobilefx-platform, linked into the library of the image. Dalvik loads that library
// (MobileHost.start), so the plain JNI_OnLoad and the Java_* functions here get the VM of Dalvik.

#include <jni.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <android/log.h>
#include "mobile_platform_isolate.h"

// The ELF counterpart to auto-linked frameworks: lld adds -llog to the link of the image
#pragma comment(lib, "log")

#define LOG_TAG "mobile-platform"

// Entry points of the image, declared here since the image header is generated after this file compiles
void mobile_platform_app_state(void *thread, int state);
void mobile_platform_permission_result(void *thread, long long request, int granted);
void mobile_platform_back(void *thread);
void mobile_platform_opened(void *thread, char **paths, int count);
void mobile_platform_opened_url(void *thread, char *url);
void mobile_platform_power(void *thread, double batteryPercent, double batteryCelsius, int batteryState, int thermalState);
void mobile_platform_device(void *thread, char *kind, char *model, char *os, char *version, char *appVersion, char *appBuild);
void mobile_platform_display(void *thread, int widthPixels, int heightPixels, double density, double fontScale,
        int landscape, int rotation, int dark, int reducedMotion, int crossFade, int showPasswords);

static JavaVM *dalvikVM;
static jobject context;
static jclass hostClass; // MobileHost
static jobject activity; // MobileHost.currentActivity

// The image writes System.out/err to fds 1 and 2, which Android discards unless the host asks for them in logcat.
// They show under the tags stdout and stderr, like Android's own log.redirect-stdio
typedef struct {
    int pipe[2];
    FILE *in;
    const char *tag;
} LogPipe;

static LogPipe stdoutPipe = {.tag = "stdout"};
static LogPipe stderrPipe = {.tag = "stderr"};

static void *pumpLog(void *arg) {
    LogPipe *log = arg;
    char line[1024];
    while (fgets(line, sizeof(line), log->in) != NULL) {
        __android_log_write(ANDROID_LOG_INFO, log->tag, line);
    }
    return NULL;
}

static void redirectFd(int fd, LogPipe *log) {
    if (pipe(log->pipe) != 0) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not send %s to logcat", log->tag);
        return;
    }
    log->in = fdopen(log->pipe[0], "r");
    if (log->in == NULL) {
        close(log->pipe[0]);
        close(log->pipe[1]);
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not send %s to logcat", log->tag);
        return;
    }
    pthread_t thread;
    if (pthread_create(&thread, NULL, pumpLog, log) != 0) {
        fclose(log->in);
        close(log->pipe[1]);
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not send %s to logcat", log->tag);
        return;
    }
    dup2(log->pipe[1], fd);
    pthread_detach(thread);
}

static void redirectOutput(void) {
    setvbuf(stdout, NULL, _IOLBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);
    redirectFd(1, &stdoutPipe);
    redirectFd(2, &stderrPipe);
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    dalvikVM = vm;
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeAddStartParam(
        JNIEnv *env, jclass type, jstring param) {
    const char *paramChars = (*env)->GetStringUTFChars(env, param, NULL);
    mobile_platform_add_start_param(paramChars);
    (*env)->ReleaseStringUTFChars(env, param, paramChars);
}

JNIEXPORT jboolean JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeStart(
        JNIEnv *env, jclass type, jobject appContext, jstring tmp, jstring files, jstring cache, jstring documents, jstring nativeLibDir,
        jboolean logOutput) {
    context = (*env)->NewGlobalRef(env, appContext);
    hostClass = (*env)->NewGlobalRef(env, type);
    if (logOutput) {
        redirectOutput();
    }
    const char *tmpChars = (*env)->GetStringUTFChars(env, tmp, NULL);
    const char *filesChars = (*env)->GetStringUTFChars(env, files, NULL);
    const char *cacheChars = (*env)->GetStringUTFChars(env, cache, NULL);
    const char *documentsChars = (*env)->GetStringUTFChars(env, documents, NULL);
    const char *nativeLibDirChars = (*env)->GetStringUTFChars(env, nativeLibDir, NULL);
    void *thread = mobile_platform_start_isolate(tmpChars, filesChars, cacheChars, documentsChars, nativeLibDirChars);
    (*env)->ReleaseStringUTFChars(env, tmp, tmpChars);
    (*env)->ReleaseStringUTFChars(env, files, filesChars);
    (*env)->ReleaseStringUTFChars(env, cache, cacheChars);
    (*env)->ReleaseStringUTFChars(env, documents, documentsChars);
    (*env)->ReleaseStringUTFChars(env, nativeLibDir, nativeLibDirChars);
    return thread != NULL;
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeAppState(
        JNIEnv *env, jclass type, jint state) {
    mobile_platform_app_state(mobile_platform_thread(), state);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeActivity(
        JNIEnv *env, jclass type, jobject current) {
    jobject previous = activity;
    activity = current == NULL ? NULL : (*env)->NewGlobalRef(env, current);
    if (previous != NULL) {
        (*env)->DeleteGlobalRef(env, previous);
    }
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativePermissionResult(
        JNIEnv *env, jclass type, jlong request, jboolean granted) {
    mobile_platform_permission_result(mobile_platform_thread(), request, granted);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeBack(JNIEnv *env, jclass type) {
    mobile_platform_back(mobile_platform_thread());
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeOpened(
        JNIEnv *env, jclass type, jobjectArray paths) {
    jsize count = (*env)->GetArrayLength(env, paths);
    char **pathChars = malloc(count * sizeof(char *));
    if (pathChars == NULL) {
        return;
    }
    int copied = 0;
    for (jsize i = 0; i < count; i++) {
        jstring path = (*env)->GetObjectArrayElement(env, paths, i);
        char *chars = mobile_platform_utf8_chars(env, path);
        if (chars != NULL) {
            pathChars[copied++] = chars;
        }
        (*env)->DeleteLocalRef(env, path);
    }
    if (copied > 0) {
        mobile_platform_opened(mobile_platform_thread(), pathChars, copied);
    }
    for (int i = 0; i < copied; i++) {
        free(pathChars[i]);
    }
    free(pathChars);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeOpenedUrl(
        JNIEnv *env, jclass type, jstring url) {
    char *urlChars = mobile_platform_utf8_chars(env, url);
    mobile_platform_opened_url(mobile_platform_thread(), urlChars);
    free(urlChars);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeDevice(
        JNIEnv *env, jclass type, jstring kind, jstring model, jstring os, jstring version, jstring appVersion,
        jstring appBuild) {
    const char *kindChars = (*env)->GetStringUTFChars(env, kind, NULL);
    const char *modelChars = (*env)->GetStringUTFChars(env, model, NULL);
    const char *osChars = (*env)->GetStringUTFChars(env, os, NULL);
    const char *versionChars = (*env)->GetStringUTFChars(env, version, NULL);
    const char *appVersionChars = (*env)->GetStringUTFChars(env, appVersion, NULL);
    const char *appBuildChars = (*env)->GetStringUTFChars(env, appBuild, NULL);
    mobile_platform_device(mobile_platform_thread(), (char *) kindChars, (char *) modelChars, (char *) osChars, (char *) versionChars,
            (char *) appVersionChars, (char *) appBuildChars);
    (*env)->ReleaseStringUTFChars(env, kind, kindChars);
    (*env)->ReleaseStringUTFChars(env, model, modelChars);
    (*env)->ReleaseStringUTFChars(env, os, osChars);
    (*env)->ReleaseStringUTFChars(env, version, versionChars);
    (*env)->ReleaseStringUTFChars(env, appVersion, appVersionChars);
    (*env)->ReleaseStringUTFChars(env, appBuild, appBuildChars);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativeDisplay(
        JNIEnv *env, jclass type, jint widthPixels, jint heightPixels, jdouble density, jdouble fontScale,
        jboolean landscape, jint rotation, jboolean dark, jboolean reducedMotion, jboolean showPasswords) {
    // Android has no cross-fade setting
    mobile_platform_display(mobile_platform_thread(), widthPixels, heightPixels, density, fontScale, landscape, rotation,
            dark, reducedMotion, 0, showPasswords);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_platform_android_MobileHost_nativePower(
        JNIEnv *env, jclass type, jdouble batteryPercent, jdouble batteryCelsius, jint batteryState, jint thermalState) {
    mobile_platform_power(mobile_platform_thread(), batteryPercent, batteryCelsius, batteryState, thermalState);
}

// Called by MobilePermission.ofAndroid. Returns the value of MobileHost.requestPermissions, or -1 if Dalvik is not
// available
int mobile_platform_request_permissions(char **names, int count, long long request) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return -1;
    }
    int state = -1;
    jobjectArray permissions = (*env)->NewObjectArray(env, count, (*env)->FindClass(env, "java/lang/String"), NULL);
    for (int i = 0; i < count; i++) {
        jstring name = (*env)->NewStringUTF(env, names[i]);
        (*env)->SetObjectArrayElement(env, permissions, i, name);
        (*env)->DeleteLocalRef(env, name);
    }
    jmethodID method = (*env)->GetStaticMethodID(env, hostClass, "requestPermissions", "([Ljava/lang/String;J)I");
    if (method != NULL) {
        state = (*env)->CallStaticIntMethod(env, hostClass, method, permissions, (jlong) request);
    }
    mobile_platform_detach_dalvik(env, attached);
    return state;
}

// Called by MobilePermission.ofAndroid. Returns the value of MobileHost.checkPermission, or 1 (denied) if Dalvik is not
// available
int mobile_platform_check_permission(char *name) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return 1;
    }
    int status = 1;
    jmethodID method = (*env)->GetStaticMethodID(env, hostClass, "checkPermission", "(Ljava/lang/String;)I");
    if (method != NULL) {
        jstring permission = (*env)->NewStringUTF(env, name);
        status = (*env)->CallStaticIntMethod(env, hostClass, method, permission);
        (*env)->DeleteLocalRef(env, permission);
    }
    if ((*env)->ExceptionCheck(env)) {
        status = 1;
    }
    mobile_platform_detach_dalvik(env, attached);
    return status;
}

// Called by MobilePlatform.playHaptic
void mobile_platform_play_haptic(int kind) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID method = (*env)->GetStaticMethodID(env, hostClass, "playHaptic", "(I)V");
    if (method != NULL) {
        (*env)->CallStaticVoidMethod(env, hostClass, method, (jint) kind);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// Called by MobilePlatform.clockNanos: elapsedRealtimeNanos
long long mobile_platform_clock_nanos(void) {
    struct timespec now;
    clock_gettime(CLOCK_BOOTTIME, &now);
    return (long long) now.tv_sec * 1000000000LL + now.tv_nsec;
}

// Called by MobilePlatform.openAppSettings
void mobile_platform_open_app_settings(void) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID method = (*env)->GetStaticMethodID(env, hostClass, "openAppSettings", "()V");
    if (method != NULL) {
        (*env)->CallStaticVoidMethod(env, hostClass, method);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// Called by MobilePlatform.getDateTimePattern. Returns none, since the controls on Android format with
// the CLDR skeletons, and the JDK in the image has them as well
int mobile_platform_date_time_pattern(int dateStyle, int timeStyle, char *chars, int capacity) {
    return 0;
}

// Called by MobilePlatform.openUrl
void mobile_platform_launch_url(char *url) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID method = (*env)->GetStaticMethodID(env, hostClass, "openUrl", "(Ljava/lang/String;)V");
    if (method != NULL) {
        jstring string = (*env)->NewStringUTF(env, url);
        (*env)->CallStaticVoidMethod(env, hostClass, method, string);
        (*env)->DeleteLocalRef(env, string);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// Calls a static void method of MobileHost from a thread of the image. The method has no parameter, or one boolean or
// int.
static void callHost(const char *method, const char *signature, jint argument) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return;
    }
    jmethodID id = (*env)->GetStaticMethodID(env, hostClass, method, signature);
    if (id != NULL) {
        (*env)->CallStaticVoidMethod(env, hostClass, id, argument);
    }
    mobile_platform_detach_dalvik(env, attached);
}

// Called by MobilePlatform
void mobile_platform_set_orientation_lock(int lock) {
    callHost("setOrientationLock", "(I)V", lock);
}

void mobile_platform_set_keep_screen_on(int on) {
    callHost("setKeepScreenOn", "(Z)V", on != 0);
}

void mobile_platform_set_appearance(int dark) {
    callHost("setAppearance", "(I)V", dark);
}

void mobile_platform_move_to_background(void) {
    callHost("moveToBackground", "()V", JNI_FALSE);
}

/* For the other archives in the image */

JavaVM *mobile_platform_dalvik_vm(void) {
    return dalvikVM;
}

jobject mobile_platform_context(void) {
    return context;
}

jobject mobile_platform_activity(void) {
    return activity;
}

// A thread of the image stays attached until it ends, since each attach costs ART a java.lang.Thread, and the FX thread
// would need one for every keystroke. ART aborts if a thread ends while it is attached, so the destructor of the key
// detaches it.
static pthread_key_t attachedThread;
static pthread_once_t attachedThreadOnce = PTHREAD_ONCE_INIT;

static void detachAtExit(void *vm) {
    (*(JavaVM *) vm)->DetachCurrentThread((JavaVM *) vm);
}

static void createAttachedThread(void) {
    pthread_key_create(&attachedThread, detachAtExit);
}

JNIEnv *mobile_platform_attach_dalvik(int *attached) {
    JNIEnv *env;
    *attached = 0;
    if ((*dalvikVM)->GetEnv(dalvikVM, (void **) &env, JNI_VERSION_1_6) == JNI_EDETACHED) {
        if ((*dalvikVM)->AttachCurrentThread(dalvikVM, &env, NULL) != JNI_OK) {
            __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "could not attach to Dalvik");
            return NULL;
        }
        pthread_once(&attachedThreadOnce, createAttachedThread);
        pthread_setspecific(attachedThread, dalvikVM);
    }
    return env;
}

void mobile_platform_detach_dalvik(JNIEnv *env, int attached) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
    if (attached) {
        (*dalvikVM)->DetachCurrentThread(dalvikVM);
    }
}

jclass mobile_platform_load_dalvik_class(const char *className) {
    int attached;
    JNIEnv *env = mobile_platform_attach_dalvik(&attached);
    if (env == NULL) {
        return NULL;
    }
    jclass contextClass = (*env)->GetObjectClass(env, context);
    jmethodID getClassLoader = (*env)->GetMethodID(env, contextClass, "getClassLoader", "()Ljava/lang/ClassLoader;");
    jobject loader = (*env)->CallObjectMethod(env, context, getClassLoader);
    jclass loaderClass = (*env)->FindClass(env, "java/lang/ClassLoader");
    jmethodID loadClass = (*env)->GetMethodID(env, loaderClass, "loadClass", "(Ljava/lang/String;)Ljava/lang/Class;");
    jstring name = (*env)->NewStringUTF(env, className);
    jobject loaded = (*env)->CallObjectMethod(env, loader, loadClass, name);
    jclass result = (*env)->ExceptionCheck(env) ? NULL : (*env)->NewGlobalRef(env, loaded);
    mobile_platform_detach_dalvik(env, attached);
    return result;
}

JNIEnv *mobile_platform_find_dalvik(const char *className, jclass *cache, const char *method, const char *signature,
        jmethodID *id, int *attached) {
    if (*cache == NULL) {
        *cache = mobile_platform_load_dalvik_class(className);
    }
    JNIEnv *dalvikEnv = *cache == NULL ? NULL : mobile_platform_attach_dalvik(attached);
    if (dalvikEnv == NULL) {
        return NULL;
    }
    *id = (*dalvikEnv)->GetStaticMethodID(dalvikEnv, *cache, method, signature);
    if (*id == NULL) {
        mobile_platform_detach_dalvik(dalvikEnv, *attached);
        return NULL;
    }
    return dalvikEnv;
}

#define MAX_DALVIK_ARGS 16

// Shared by the three mobile_platform_call_dalvik functions below. returns is the return type of the method: 'V', 'I',
// or 'Z'. The signature tells how to read the varargs, and a String is standard UTF-8. A method with more than
// MAX_DALVIK_ARGS parameters is not called.
static jvalue callDalvik(char returns, const char *className, jclass *cache, const char *method, const char *signature,
        va_list args) {
    jvalue result = {0};
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = mobile_platform_find_dalvik(className, cache, method, signature, &id, &attached);
    if (dalvikEnv == NULL) {
        return result;
    }
    jvalue values[MAX_DALVIK_ARGS];
    jstring strings[MAX_DALVIK_ARGS];
    int count = 0;
    int stringCount = 0;
    const char *p = signature + 1;
    for (; *p != ')' && count < MAX_DALVIK_ARGS; count++) {
        const char *type = p;
        while (*p == '[') {
            p++;
        }
        p = *p == 'L' ? strchr(p, ';') + 1 : p + 1;
        switch (*type) {
            case 'Z': values[count].z = (jboolean) va_arg(args, int); break;
            case 'B': values[count].b = (jbyte) va_arg(args, int); break;
            case 'C': values[count].c = (jchar) va_arg(args, int); break;
            case 'S': values[count].s = (jshort) va_arg(args, int); break;
            case 'I': values[count].i = va_arg(args, jint); break;
            case 'J': values[count].j = va_arg(args, jlong); break;
            case 'F': values[count].f = (jfloat) va_arg(args, double); break;
            case 'D': values[count].d = va_arg(args, double); break;
            default:
                if (strncmp(type, "Ljava/lang/String;", p - type) == 0) {
                    strings[stringCount] = mobile_platform_new_string(dalvikEnv, va_arg(args, const char *));
                    values[count].l = strings[stringCount++];
                } else {
                    values[count].l = va_arg(args, jobject);
                }
        }
    }
    if (*p == ')') {
        if (returns == 'I') {
            result.i = (*dalvikEnv)->CallStaticIntMethodA(dalvikEnv, *cache, id, values);
        } else if (returns == 'Z') {
            result.z = (*dalvikEnv)->CallStaticBooleanMethodA(dalvikEnv, *cache, id, values);
        } else {
            (*dalvikEnv)->CallStaticVoidMethodA(dalvikEnv, *cache, id, values);
        }
    } else {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "%s takes more than %d parameters, not called", method,
                MAX_DALVIK_ARGS);
    }
    for (int i = 0; i < stringCount; i++) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, strings[i]);
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
}

void mobile_platform_call_dalvik(const char *className, jclass *cache, const char *method, const char *signature, ...) {
    va_list args;
    va_start(args, signature);
    callDalvik('V', className, cache, method, signature, args);
    va_end(args);
}

jint mobile_platform_call_dalvik_int(const char *className, jclass *cache, const char *method, const char *signature,
        ...) {
    va_list args;
    va_start(args, signature);
    jint result = callDalvik('I', className, cache, method, signature, args).i;
    va_end(args);
    return result;
}

jboolean mobile_platform_call_dalvik_boolean(const char *className, jclass *cache, const char *method,
        const char *signature, ...) {
    va_list args;
    va_start(args, signature);
    jboolean result = callDalvik('Z', className, cache, method, signature, args).z;
    va_end(args);
    return result;
}

// An unpaired surrogate becomes U+FFFD. At most 3 bytes per UTF-16 unit
char *mobile_platform_utf8_chars(JNIEnv *env, jstring string) {
    if (string == NULL) {
        return NULL;
    }
    jsize length = (*env)->GetStringLength(env, string);
    const jchar *chars = (*env)->GetStringChars(env, string, NULL);
    if (chars == NULL) {
        return NULL;
    }
    char *result = malloc((size_t) length * 3 + 1);
    if (result == NULL) {
        (*env)->ReleaseStringChars(env, string, chars);
        return NULL;
    }
    unsigned char *out = (unsigned char *) result;
    for (jsize i = 0; i < length; i++) {
        unsigned int c = chars[i];
        if (c >= 0xD800 && c <= 0xDBFF && i + 1 < length && chars[i + 1] >= 0xDC00 && chars[i + 1] <= 0xDFFF) {
            c = 0x10000 + ((c - 0xD800) << 10) + (chars[++i] - 0xDC00);
        } else if (c >= 0xD800 && c <= 0xDFFF) {
            c = 0xFFFD;
        }
        if (c < 0x80) {
            *out++ = c;
        } else if (c < 0x800) {
            *out++ = 0xC0 | (c >> 6);
            *out++ = 0x80 | (c & 0x3F);
        } else if (c < 0x10000) {
            *out++ = 0xE0 | (c >> 12);
            *out++ = 0x80 | ((c >> 6) & 0x3F);
            *out++ = 0x80 | (c & 0x3F);
        } else {
            *out++ = 0xF0 | (c >> 18);
            *out++ = 0x80 | ((c >> 12) & 0x3F);
            *out++ = 0x80 | ((c >> 6) & 0x3F);
            *out++ = 0x80 | (c & 0x3F);
        }
    }
    *out = '\0';
    (*env)->ReleaseStringChars(env, string, chars);
    return result;
}

// A malformed sequence becomes one U+FFFD. At most one UTF-16 unit per byte
jstring mobile_platform_new_string(JNIEnv *env, const char *utf8) {
    if (utf8 == NULL) {
        return NULL;
    }
    jchar *chars = malloc((strlen(utf8) + 1) * sizeof(jchar));
    if (chars == NULL) {
        return NULL;
    }
    jsize length = 0;
    const unsigned char *in = (const unsigned char *) utf8;
    while (*in != '\0') {
        unsigned int c = *in++;
        unsigned int min = 0;
        int extra = 0;
        if (c >= 0xC2 && c <= 0xDF) {
            c &= 0x1F;
            min = 0x80;
            extra = 1;
        } else if (c >= 0xE0 && c <= 0xEF) {
            c &= 0x0F;
            min = 0x800;
            extra = 2;
        } else if (c >= 0xF0 && c <= 0xF4) {
            c &= 0x07;
            min = 0x10000;
            extra = 3;
        } else if (c >= 0x80) {
            c = 0xFFFD;
        }
        int count = 0;
        while (count < extra && (in[count] & 0xC0) == 0x80) {
            c = (c << 6) | (in[count] & 0x3F);
            count++;
        }
        in += count;
        if (count < extra || c < min || c > 0x10FFFF || (c >= 0xD800 && c <= 0xDFFF)) {
            c = 0xFFFD;
        }
        if (c >= 0x10000) {
            chars[length++] = 0xD800 + ((c - 0x10000) >> 10);
            chars[length++] = 0xDC00 + ((c - 0x10000) & 0x3FF);
        } else {
            chars[length++] = c;
        }
    }
    jstring result = (*env)->NewString(env, chars, length);
    free(chars);
    return result;
}
