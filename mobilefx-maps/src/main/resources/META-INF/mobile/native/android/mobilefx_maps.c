// Android natives of MapView, linked into the image. The map is Dalvik's (DalvikMapView in the dalvik directory).

#include <jni.h>
#include <stdint.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_maps_on_camera(void *thread, void *handle, int type, double latitude, double longitude, double zoom,
        double bearing, double tilt, int gesture, int64_t sequence, const double *corners, int count);
void mobilefx_maps_on_press(void *thread, void *handle, int type, double latitude, double longitude);
void mobilefx_maps_on_unregister(void *thread, void *handle);
void mobilefx_maps_on_query(void *thread, void *handle, int64_t request, const double *values, int count);
void mobilefx_maps_on_snapshot(void *thread, void *handle, int64_t request, const void *pixels, int width, int height);
void mobilefx_maps_on_marker(void *thread, void *handle, int type, int marker, double latitude, double longitude);

static jclass mapViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobilefx.maps.android.DalvikMapView", &mapViewClass, method,
            signature, id, attached);
}

// MapView.available0 in the image calls this directly: 1 with an API key and Play services, 0 without Dalvik
int mobilefx_maps_available(void) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("available", "(Landroid/content/Context;)Z", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jboolean result = (*dalvikEnv)->CallStaticBooleanMethod(dalvikEnv, mapViewClass, method,
            mobile_platform_context());
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return result;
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
        double tiltDeg, int durationMs, int64_t sequence) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("moveCamera", "(IDDDDDIJ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, latitudeDeg, longitudeDeg, zoom,
            bearingDeg, tiltDeg, (jint) durationMs, (jlong) sequence);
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

// markers: MapView.addMarker0 in the image calls this directly
void mobilefx_maps_add_marker(int viewId, int marker, double latitude, double longitude) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("addMarker", "(IIDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) marker, latitude,
            longitude);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.removeMarker0 in the image calls this directly
void mobilefx_maps_remove_marker(int viewId, int marker) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("removeMarker", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) marker);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.selectMarker0 in the image calls this directly: opens the marker's info window, 0 closes the open one
void mobilefx_maps_select_marker(int viewId, int marker) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("selectMarker", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) marker);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setMarker0 in the image calls this directly
void mobilefx_maps_set_marker(int viewId, int marker, int property, double a, double b) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setMarker", "(IIIDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) marker,
            (jint) property, a, b);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setMarkerText0 in the image calls this directly, NULL for none
void mobilefx_maps_set_marker_text(int viewId, int marker, int property, const char *text) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setMarkerText", "(IIILjava/lang/String;)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jstring dalvikText = mobile_platform_new_string(dalvikEnv, text);
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) marker,
            (jint) property, dalvikText);
    if (dalvikText != NULL) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikText);
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// shapes: MapView.addShape0 in the image calls this directly, kind 0 polyline, 1 polygon, 2 circle at the index of
// the map's shapes, the first lowest
void mobilefx_maps_add_shape(int viewId, int shape, int kind, int index) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("addShape", "(IIII)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) shape, (jint) kind,
            (jint) index);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.removeShape0 in the image calls this directly
void mobilefx_maps_remove_shape(int viewId, int shape) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("removeShape", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) shape);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setShapePoints0 in the image calls this directly: latitude, longitude pairs [deg] of all rings in a row,
// ringSizes[r] points in ring r, copied before it returns
void mobilefx_maps_set_shape_points(int viewId, int shape, const double *latLon, const int *ringSizes, int rings) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setShapePoints", "(II[D[I)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    int points = 0;
    for (int r = 0; r < rings; r++) {
        points += ringSizes[r];
    }
    jdoubleArray dalvikLatLon = (*dalvikEnv)->NewDoubleArray(dalvikEnv, 2 * points);
    jintArray dalvikRingSizes = (*dalvikEnv)->NewIntArray(dalvikEnv, rings);
    if (dalvikLatLon != NULL && dalvikRingSizes != NULL) {
        if (points > 0) {
            (*dalvikEnv)->SetDoubleArrayRegion(dalvikEnv, dalvikLatLon, 0, 2 * points, (const jdouble *) latLon);
        }
        if (rings > 0) {
            (*dalvikEnv)->SetIntArrayRegion(dalvikEnv, dalvikRingSizes, 0, rings, (const jint *) ringSizes);
        }
        (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) shape,
                dalvikLatLon, dalvikRingSizes);
    }
    if (dalvikLatLon != NULL) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikLatLon);
    }
    if (dalvikRingSizes != NULL) {
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikRingSizes);
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setCircle0 in the image calls this directly, the center [deg] and radius [m]
void mobilefx_maps_set_circle(int viewId, int shape, double latitude, double longitude, double radius) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setCircle", "(IIDDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) shape, latitude,
            longitude, radius);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.setShapeStyle0 in the image calls this directly, colors as 0xAARRGGBB and the stroke width [scene px]
void mobilefx_maps_set_shape_style(int viewId, int shape, int stroke, double strokeWidth, int fill) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setShapeStyle", "(IIIDI)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) shape, (jint) stroke,
            strokeWidth, (jint) fill);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.addIcon0 in the image calls this directly: the pixels are copied before it returns, scale of them per scene px
void mobilefx_maps_add_icon(int viewId, int icon, const int32_t *argb, int width, int height, double scale) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("addIcon", "(II[IIID)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    jintArray dalvikArgb = (*dalvikEnv)->NewIntArray(dalvikEnv, width * height);
    if (dalvikArgb != NULL) {
        (*dalvikEnv)->SetIntArrayRegion(dalvikEnv, dalvikArgb, 0, width * height, (const jint *) argb);
        (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) icon, dalvikArgb,
                (jint) width, (jint) height, (jdouble) scale);
        (*dalvikEnv)->DeleteLocalRef(dalvikEnv, dalvikArgb);
    }
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.removeIcon0 in the image calls this directly
void mobilefx_maps_remove_icon(int viewId, int icon) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("removeIcon", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jint) icon);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// The camera of the map read back on the UI thread: 0 move started, 1 move, 2 idle, 3 a move applied, with the last
// move's sequence and the 16 numbers of the corners, none without them
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeCamera(
        JNIEnv *env, jclass type, jlong handle, jint kind, jdouble latitude, jdouble longitude, jdouble zoom,
        jdouble bearing, jdouble tilt, jboolean gesture, jlong sequence, jdoubleArray corners) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    double values[16];
    int count = 0;
    if (corners != NULL && (*env)->GetArrayLength(env, corners) == 16) {
        (*env)->GetDoubleArrayRegion(env, corners, 0, 16, values);
        count = 16;
    }
    mobilefx_maps_on_camera(thread, (void *) (intptr_t) handle, kind, latitude, longitude, zoom, bearing, tilt,
            gesture ? 1 : 0, (int64_t) sequence, count == 16 ? values : NULL, count);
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

// ================== QUERIES ==================

// MapView.visibleRegion0 in the image calls this directly, answered through nativeQuery
void mobilefx_maps_visible_region(int viewId, int64_t request) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("visibleRegion", "(IJ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jlong) request);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.toLocal0 in the image calls this directly, answered through nativeQuery
void mobilefx_maps_to_local(int viewId, int64_t request, double latitude, double longitude) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("toLocal", "(IJDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jlong) request, latitude,
            longitude);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.fromLocal0 in the image calls this directly, answered through nativeQuery
void mobilefx_maps_from_local(int viewId, int64_t request, double x, double y) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("fromLocal", "(IJDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jlong) request, x, y);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// MapView.snapshot0 in the image calls this directly, answered through nativeSnapshot
void mobilefx_maps_snapshot(int viewId, int64_t request) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("snapshot", "(IJ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapViewClass, method, (jint) viewId, (jlong) request);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// The numbers that answer a query on the UI thread, none for null, released after the image copied them
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeQuery(
        JNIEnv *env, jclass type, jlong handle, jlong request, jdoubleArray values) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    if (values == NULL) {
        mobilefx_maps_on_query(thread, (void *) (intptr_t) handle, request, NULL, 0);
        return;
    }
    jsize count = (*env)->GetArrayLength(env, values);
    jdouble *numbers = (*env)->GetDoubleArrayElements(env, values, NULL);
    mobilefx_maps_on_query(thread, (void *) (intptr_t) handle, request, numbers, count);
    (*env)->ReleaseDoubleArrayElements(env, values, numbers, JNI_ABORT);
}

// The ARGB pixels of a snapshot on the UI thread, none for null, released after the image copied them
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeSnapshot(
        JNIEnv *env, jclass type, jlong handle, jlong request, jintArray pixels, jint width, jint height) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    if (pixels == NULL) {
        mobilefx_maps_on_snapshot(thread, (void *) (intptr_t) handle, request, NULL, 0, 0);
        return;
    }
    jint *argb = (*env)->GetIntArrayElements(env, pixels, NULL);
    mobilefx_maps_on_snapshot(thread, (void *) (intptr_t) handle, request, argb, width, height);
    (*env)->ReleaseIntArrayElements(env, pixels, argb, JNI_ABORT);
}

// A tap or drag of a marker on the UI thread: 0 clicked, 1 drag started, 2 drag, 3 drag ended
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeMarker(
        JNIEnv *env, jclass type, jlong handle, jint kind, jint marker, jdouble latitude, jdouble longitude) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    mobilefx_maps_on_marker(thread, (void *) (intptr_t) handle, kind, marker, latitude, longitude);
}
