// The app's own JNI glue for its Android host (NativeHello in android/), compiled and linked into
// the image the same way as a module's natives

#include <jni.h>

// Entry points of Hello.java, whose header does not exist yet when this compiles
char *hello_string(void *thread);
void hello_free(void *thread, char *string);

JNIEXPORT jstring JNICALL Java_us_hebi_graalvm_mobile_tryout_NativeHello_hello(JNIEnv *env, jclass type, jlong thread) {
    char *text = hello_string((void *) thread);
    jstring result = (*env)->NewStringUTF(env, text);
    hello_free((void *) thread, text);
    return result;
}
