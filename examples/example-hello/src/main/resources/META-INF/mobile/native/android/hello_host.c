// JNI glue between Hello.java and the Android host (NativeHello in android/). It gets compiled and linked into the
// image the same way as the native code of a module.

#include <jni.h>
#include "mobile_platform.h"

// Entry points of Hello.java, whose header does not exist yet when this compiles
char *hello_string(void *thread);
void hello_free(void *thread, char *string);
int hello_count_callers(void *thread);

JNIEXPORT jstring JNICALL Java_us_hebi_mobile_example_hello_NativeHello_hello(JNIEnv *env, jclass type) {
    void *thread = mobile_platform_thread();
    char *text = hello_string(thread);
    jstring result = (*env)->NewStringUTF(env, text);
    hello_free(thread, text);
    return result;
}

JNIEXPORT jint JNICALL Java_us_hebi_mobile_example_hello_NativeHello_countCallers(JNIEnv *env, jclass type) {
    return hello_count_callers(mobile_platform_thread());
}
