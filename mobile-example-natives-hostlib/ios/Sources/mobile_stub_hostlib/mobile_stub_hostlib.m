// iOS natives of HostLibStub in the module's own framework, which the image loads with System.load

#import <UIKit/UIKit.h>
#include <unistd.h>
#include "jni/jni.h"

#define TICK_QUEUE "hostlib-ticks"

static JavaVM *imageVM;
static jclass stubClass;
static jmethodID onTickMethod;

JNIEXPORT jdouble JNICALL Java_us_hebi_mobile_example_natives_hostlib_HostLibStub_batteryLevelNative(JNIEnv *env, jclass type) {
    UIDevice *device = UIDevice.currentDevice;
    device.batteryMonitoringEnabled = YES;
    float level = device.batteryLevel; // 0 to 1, -1 while unknown
    return level < 0 ? -1 : level * 100;
}

// A queue's worker thread, which attaches to the image for each call
static void runTicks(int count, int periodMs) {
    for (int n = 1; n <= count; n++) {
        usleep(periodMs * 1000);
        JNIEnv *env;
        if ((*imageVM)->AttachCurrentThread(imageVM, (void **) &env, NULL) != JNI_OK) {
            NSLog(@"mobile-example-natives-hostlib: could not attach to the image for tick %d", n);
            return;
        }
        jstring name = (*env)->NewStringUTF(env, TICK_QUEUE);
        (*env)->CallStaticVoidMethod(env, stubClass, onTickMethod, n, name);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionDescribe(env);
            (*env)->ExceptionClear(env);
        }
        (*env)->DeleteLocalRef(env, name);
        (*imageVM)->DetachCurrentThread(imageVM);
    }
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_example_natives_hostlib_HostLibStub_startTicksNative(JNIEnv *env, jclass type, jint count, jint periodMs) {
    if (stubClass == NULL) {
        // Not from JNI_OnLoad, which the image is not bound to call for a library it did not link
        (*env)->GetJavaVM(env, &imageVM);
        stubClass = (*env)->NewGlobalRef(env, type);
        onTickMethod = (*env)->GetStaticMethodID(env, stubClass, "onTick", "(ILjava/lang/String;)V");
    }
    if (onTickMethod == NULL) {
        return;
    }
    dispatch_async(dispatch_queue_create(TICK_QUEUE, DISPATCH_QUEUE_SERIAL), ^{
        runTicks(count, periodMs);
    });
}
