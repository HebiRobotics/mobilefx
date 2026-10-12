// The app's own JNI glue for its Android host (NativeHello in android/), compiled and linked into
// the image the same way as a module's natives

#include <jni.h>
#include "mobile_platform.h"

// Entry points of Hello.java, whose header does not exist yet when this compiles
char *hello_string(void *thread);
void hello_free(void *thread, char *string);
int hello_callers(void *thread);

JNIEXPORT jstring JNICALL Java_us_hebi_graalvm_mobile_tryout_NativeHello_hello(JNIEnv *env, jclass type) {
    void *thread = mobile_platform_thread();
    char *text = hello_string(thread);
    jstring result = (*env)->NewStringUTF(env, text);
    hello_free(thread, text);
    return result;
}

JNIEXPORT jint JNICALL Java_us_hebi_graalvm_mobile_tryout_NativeHello_callers(JNIEnv *env, jclass type) {
    return hello_callers(mobile_platform_thread());
}
