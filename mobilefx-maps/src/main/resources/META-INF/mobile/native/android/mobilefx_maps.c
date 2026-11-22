// Android natives of MapView, linked into the image. The map is Dalvik's (DalvikMapView in the dalvik directory).

#include <jni.h>
#include <stdint.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_maps_on_camera(void *thread, void *handle, int type, double latitude, double longitude, double zoom,
        double bearing, double tilt, int gesture);
void mobilefx_maps_on_press(void *thread, void *handle, int type, double latitude, double longitude);
void mobilefx_maps_on_unregister(void *thread, void *handle);

static jclass mapViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobilefx.maps.android.DalvikMapView", &mapViewClass, method,
            signature, id, attached);
}

// MapView.create0 in the image calls this directly: the id of a new map that calls back with handle, 0 without Dalvik
int mobilefx_maps_create(void *handle, int dark) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("create", "(JZ)I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint viewId = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, mapViewClass, method, (jlong) (intptr_t) handle,
            (jboolean) (dark != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return viewId;
}

// MapView.moveCamera0 in the image calls this directly
void mobilefx_maps_move_camera(int viewId, double latitudeDeg, double longitudeDeg, double zoom, double bearingDeg,
        double tiltDeg, int durationMs) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("moveCamera", "(IDDDDDI)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, latitudeDeg, longitudeDeg, zoom,
            bearingDeg, tiltDeg, (jint) durationMs);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setType0 in the image calls this directly
void mobilefx_maps_set_type(int viewId, int type) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setType", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) type);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setDark0 in the image calls this directly
void mobilefx_maps_set_dark(int viewId, int dark) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setDark", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jboolean) (dark != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setPadding0 in the image calls this directly
void mobilefx_maps_set_padding(int viewId, double top, double right, double bottom, double left) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setPadding", "(IDDDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, top, right, bottom, left);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.showUserLocation0 in the image calls this directly
void mobilefx_maps_show_user_location(int viewId, int shown) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("showUserLocation", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jboolean) (shown != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setOption0 in the image calls this directly
void mobilefx_maps_set_option(int viewId, int option, int on) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setOption", "(IIZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) option,
            (jboolean) (on != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setZoomRange0 in the image calls this directly
void mobilefx_maps_set_zoom_range(int viewId, double min, double max) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setZoomRange", "(IDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, min, max);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setCameraBounds0 in the image calls this directly
void mobilefx_maps_set_camera_bounds(int viewId, double south, double west, double north, double east) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setCameraBounds", "(IDDDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, south, west, north, east);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setDescription0 in the image calls this directly
void mobilefx_maps_set_description(int viewId, const char *text) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setDescription", "(ILjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikText = mobile_platform_new_string(dalvikEnv, text);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, dalvikText);
    (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikText);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// The camera of the map read back on the UI thread: 0 move started, 1 move, 2 idle
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeCamera(
        JNIEnv *env, jclass type, jlong handle, jint kind, jdouble latitude, jdouble longitude, jdouble zoom,
        jdouble bearing, jdouble tilt, jboolean gesture) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_maps_on_camera(thread, (void *) (intptr_t) handle, kind, latitude, longitude, zoom, bearing, tilt,
            gesture ? 1 : 0);
}

// A tap or long press on the map on the UI thread: 0 clicked, 1 long pressed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativePress(
        JNIEnv *env, jclass type, jlong handle, jint kind, jdouble latitude, jdouble longitude) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_maps_on_press(thread, (void *) (intptr_t) handle, kind, latitude, longitude);
}

// The close's last step: the image releases the handle, no upcall passes it after this
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeUnregister(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_maps_on_unregister(thread, (void *) (intptr_t) handle);
}
