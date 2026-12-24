// Android natives of MobileBluetooth and BleConnection, linked into the image. The adapter, the scan, and the
// connections are handled in Dalvik (DalvikBluetooth.java and DalvikBleConnection.java). Both classes
// report on the Bluetooth thread, which calls back into the image.

#include <jni.h>
#include <stdlib.h>
#include "mobile_platform.h"
#include "mobile_bluetooth_ring.h"

// Entry points of the image, passed by mobile_bluetooth_watch and mobile_bluetooth_scan_start
typedef void (*OnAdapterState)(void *thread, int state);
typedef void (*OnScanResult)(void *thread, const char *deviceId, const char *name, int rssi, const char *services,
        const char *data, int length, long long nanos);
typedef void (*OnScanFailed)(void *thread, int failure, const char *reason);

// Entry points of the image, passed by mobile_bluetooth_connect
typedef void (*OnConnection)(void *thread, int connection, int code, const char *reason);
typedef void (*OnResult)(void *thread, int connection, long long request, int code, const char *bytes, int length,
        const char *reason);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnAdapterState onAdapterState;
static OnScanResult onScanResult;
static OnScanFailed onScanFailed;
static OnConnection onConnection;
static OnResult onResult;

#define BLUETOOTH_CLASS "us.hebi.mobile.bluetooth.android.DalvikBluetooth"
#define CONNECTION_CLASS "us.hebi.mobile.bluetooth.android.DalvikBleConnection"

static jclass dalvikBluetoothClass; // a global ref in Dalvik
static jclass dalvikConnectionClass; // a global ref in Dalvik

int mobile_bluetooth_is_available(void) {
    return mobile_platform_call_dalvik_boolean(BLUETOOTH_CLASS, &dalvikBluetoothClass, "isAvailable",
            "(Landroid/content/Context;)Z", mobile_platform_context());
}

// The ordinal of MobileBluetooth.AdapterState, UNSUPPORTED if Dalvik is not available
int mobile_bluetooth_state(void) {
    return mobile_platform_call_dalvik_int(BLUETOOTH_CLASS, &dalvikBluetoothClass, "getAdapterState",
            "(Landroid/content/Context;)I", mobile_platform_context());
}

int mobile_bluetooth_sdk(void) {
    return mobile_platform_call_dalvik_int(BLUETOOTH_CLASS, &dalvikBluetoothClass, "getSdkVersion", "()I");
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

// Takes the service UUIDs separated by commas, or "" for all. The string is copied during the call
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

// The requests below are posted to the Bluetooth thread, and DalvikBleConnection answers each one with nativeResult.
// Strings and bytes are copied into Dalvik during the call

void mobile_bluetooth_connect(OnConnection connectionUpcall, OnResult resultUpcall, int connection,
        const char *deviceId) {
    onConnection = connectionUpcall;
    onResult = resultUpcall;
    mobile_platform_call_dalvik(CONNECTION_CLASS, &dalvikConnectionClass, "connect",
            "(Landroid/content/Context;ILjava/lang/String;)V", mobile_platform_context(), (jint) connection, deviceId);
}

void mobile_bluetooth_disconnect(int connection) {
    mobile_platform_call_dalvik(CONNECTION_CLASS, &dalvikConnectionClass, "disconnect", "(I)V", (jint) connection);
}

void mobile_bluetooth_discover(int connection, long long request) {
    mobile_platform_call_dalvik(CONNECTION_CLASS, &dalvikConnectionClass, "discover", "(IJ)V", (jint) connection,
            (jlong) request);
}

void mobile_bluetooth_read(int connection, long long request, const char *service, const char *characteristic) {
    mobile_platform_call_dalvik(CONNECTION_CLASS, &dalvikConnectionClass, "read",
            "(IJLjava/lang/String;Ljava/lang/String;)V", (jint) connection, (jlong) request, service, characteristic);
}

void mobile_bluetooth_write(int connection, long long request, const char *service, const char *characteristic,
        const char *bytes, int length, int withResponse) {
    int attached;
    jmethodID id;
    JNIEnv *dalvikEnv = mobile_platform_find_dalvik(CONNECTION_CLASS, &dalvikConnectionClass, "write",
            "(IJLjava/lang/String;Ljava/lang/String;[BZ)V", &id, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikService = mobile_platform_new_string(dalvikEnv, service);
    jstring dalvikCharacteristic = mobile_platform_new_string(dalvikEnv, characteristic);
    jbyteArray dalvikValue = (*dalvikEnv)->NewByteArray(dalvikEnv, length);
    if (dalvikValue != NULL) {
        (*dalvikEnv)->SetByteArrayRegion(dalvikEnv, dalvikValue, 0, length, (const jbyte *) bytes);
        (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, dalvikConnectionClass, id, (jint) connection, (jlong) request,
                dalvikService, dalvikCharacteristic, dalvikValue, (jboolean) (withResponse != 0));
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikValue);
    }
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikCharacteristic);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikService);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

void mobile_bluetooth_subscribe(int connection, long long request, const char *service, const char *characteristic,
        int notificationId, int on) {
    mobile_platform_call_dalvik(CONNECTION_CLASS, &dalvikConnectionClass, "subscribe",
            "(IJLjava/lang/String;Ljava/lang/String;IZ)V", (jint) connection, (jlong) request, service, characteristic,
            (jint) notificationId, (jboolean) (on != 0));
}

// From any thread. 0 if Dalvik does not have the connection
int mobile_bluetooth_max_write_length(int connection, int withResponse) {
    return mobile_platform_call_dalvik_int(CONNECTION_CLASS, &dalvikConnectionClass, "getMaxWriteLength", "(IZ)I",
            (jint) connection, (jboolean) (withResponse != 0));
}

// The functions below are called by Dalvik on the Bluetooth thread, so env belongs to Dalvik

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

// The reason is NULL if the system gave none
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

// The reason is NULL if the system gave none
JNIEXPORT void JNICALL Java_us_hebi_mobile_bluetooth_android_DalvikBleConnection_nativeConnection(JNIEnv *env,
        jclass type, jint connection, jint code, jstring reason) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    char *reasonChars = mobile_platform_utf8_chars(env, reason);
    onConnection(thread, connection, code, reasonChars);
    free(reasonChars);
}

// The value is NULL for a failure. The reason is NULL if there is none
JNIEXPORT void JNICALL Java_us_hebi_mobile_bluetooth_android_DalvikBleConnection_nativeResult(JNIEnv *env, jclass type,
        jint connection, jlong request, jint code, jbyteArray value, jstring reason) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    jsize length = value == NULL ? 0 : (*env)->GetArrayLength(env, value);
    char *bytes = malloc(length > 0 ? length : 1);
    char *reasonChars = mobile_platform_utf8_chars(env, reason);
    if (bytes != NULL) {
        if (length > 0) {
            (*env)->GetByteArrayRegion(env, value, 0, length, (jbyte *) bytes);
        }
        onResult(thread, connection, request, code, bytes, length, reasonChars);
    }
    free(reasonChars);
    free(bytes);
}

// Writes a notification of a subscribed characteristic into the ring of the connection without entering the image. The
// time was taken in Dalvik when the notification arrived
JNIEXPORT void JNICALL Java_us_hebi_mobile_bluetooth_android_DalvikBleConnection_nativeNotification(JNIEnv *env,
        jclass type, jint connection, jint packetId, jlong nanos, jbyteArray value) {
    char bytes[MOBILE_BLUETOOTH_RING_MAX_VALUE];
    jsize length = (*env)->GetArrayLength(env, value);
    if (length > MOBILE_BLUETOOTH_RING_MAX_VALUE) {
        length = MOBILE_BLUETOOTH_RING_MAX_VALUE;
    }
    (*env)->GetByteArrayRegion(env, value, 0, length, (jbyte *) bytes);
    mobile_bluetooth_ring_write(connection, packetId, nanos, bytes, length);
}
