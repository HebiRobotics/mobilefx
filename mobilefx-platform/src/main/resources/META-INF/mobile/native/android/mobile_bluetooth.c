// Android natives of MobileBluetooth, linked into the image. The adapter's broadcast and the scan are Dalvik's
// (DalvikBluetooth in the dalvik directory) and report on the main thread, which calls back into the image.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"

// Entry points of the image, which mobile_bluetooth_watch and mobile_bluetooth_scan_start hand over
typedef void (*OnAdapterState)(void *thread, int state);
typedef void (*OnScanResult)(void *thread, const char *deviceId, const char *name, int rssi, const char *services,
        const char *data, int length, long long nanos);
typedef void (*OnScanFailed)(void *thread, int failure, const char *reason);

// Code addresses in the image, valid for the process, so keeping them past the return is no pointer the caller owns
static OnAdapterState onAdapterState;
static OnScanResult onScanResult;
static OnScanFailed onScanFailed;

#define BLUETOOTH_CLASS "us.hebi.mobile.bluetooth.android.DalvikBluetooth"

static jclass dalvikBluetoothClass; // a global ref in Dalvik

int mobile_bluetooth_is_available(void) {
    return mobile_platform_call_dalvik_boolean(BLUETOOTH_CLASS, &dalvikBluetoothClass, "available",
            "(Landroid/content/Context;)Z", mobile_platform_context());
}

// The ordinal of MobileBluetooth.AdapterState, UNSUPPORTED without Dalvik
int mobile_bluetooth_state(void) {
    return mobile_platform_call_dalvik_int(BLUETOOTH_CLASS, &dalvikBluetoothClass, "state",
            "(Landroid/content/Context;)I", mobile_platform_context());
}

int mobile_bluetooth_sdk(void) {
    return mobile_platform_call_dalvik_int(BLUETOOTH_CLASS, &dalvikBluetoothClass, "sdk", "()I");
}

void mobile_bluetooth_watch(OnAdapterState stateUpcall) {
    onAdapterState = stateUpcall;
    mobile_platform_call_dalvik(BLUETOOTH_CLASS, &dalvikBluetoothClass, "watch", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

void mobile_bluetooth_unwatch(void) {
    mobile_platform_call_dalvik(BLUETOOTH_CLASS, &dalvikBluetoothClass, "unwatch", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// The comma separated service UUIDs, "" for all, which Dalvik copies into a string inside the call
void mobile_bluetooth_scan_start(OnAdapterState stateUpcall, OnScanResult resultUpcall, OnScanFailed failedUpcall,
        const char *services) {
    onAdapterState = stateUpcall;
    onScanResult = resultUpcall;
    onScanFailed = failedUpcall;
    mobile_platform_call_dalvik(BLUETOOTH_CLASS, &dalvikBluetoothClass, "startScan",
            "(Landroid/content/Context;Ljava/lang/String;)V", mobile_platform_context(), services);
}

void mobile_bluetooth_scan_stop(void) {
    mobile_platform_call_dalvik(BLUETOOTH_CLASS, &dalvikBluetoothClass, "stopScan", "(Landroid/content/Context;)V",
            mobile_platform_context());
}

// Called by Dalvik on the main thread from here on, so env is Dalvik's

JNIEXPORT void JNICALL Java_us_hebi_mobile_bluetooth_android_DalvikBluetooth_nativeState(JNIEnv *env, jclass type,
        jint state) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onAdapterState(thread, state);
}

JNIEXPORT void JNICALL Java_us_hebi_mobile_bluetooth_android_DalvikBluetooth_nativeResult(JNIEnv *env, jclass type,
        jstring id, jstring name, jint rssi, jstring services, jbyteArray data, jlong nanos) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *idChars = mobile_platform_utf8_chars(env, id);
    char *nameChars = mobile_platform_utf8_chars(env, name);
    char *servicesChars = mobile_platform_utf8_chars(env, services);
    jsize length = (*env)->GetArrayLength(env, data);
    char *bytes = malloc(length > 0 ? length : 1);
    if (idChars != NULL && servicesChars != NULL && bytes != NULL) {
        (*env)->GetByteArrayRegion(env, data, 0, length, (jbyte *) bytes);
        onScanResult(thread, idChars, nameChars, rssi, servicesChars, bytes, length, nanos);
    }
    free(bytes);
    free(servicesChars);
    free(nameChars);
    free(idChars);
}

// The system's reason is NULL for none
JNIEXPORT void JNICALL Java_us_hebi_mobile_bluetooth_android_DalvikBluetooth_nativeFailed(JNIEnv *env, jclass type,
        jint failure, jstring reason) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *reasonChars = mobile_platform_utf8_chars(env, reason);
    onScanFailed(thread, failure, reasonChars);
    free(reasonChars);
}
