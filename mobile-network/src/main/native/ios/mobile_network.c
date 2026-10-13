// iOS natives of MobileNetwork, linked into the image

#include <jni.h>
#include <sys/socket.h>

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178)
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_network(JavaVM *vm, void *reserved) {
    return JNI_VERSION_1_8;
}

// The descriptor comes from the JDK's channel through IosSockets
JNIEXPORT jint JNICALL Java_us_hebi_graalvm_mobile_network_MobileNetwork_setReceiveBufferNative(JNIEnv *env, jclass type, jint fd, jint bytes) {
    int size = bytes;
    if (setsockopt(fd, SOL_SOCKET, SO_RCVBUF, &size, sizeof(size)) != 0) {
        return -1;
    }
    int granted;
    socklen_t length = sizeof(granted);
    return getsockopt(fd, SOL_SOCKET, SO_RCVBUF, &granted, &length) == 0 ? granted : size;
}
