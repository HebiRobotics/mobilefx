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

#define MAP_CLASS "us.hebi.mobilefx.maps.android.DalvikMapView"

static jclass mapViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik(MAP_CLASS, &mapViewClass, method, signature, id, attached);
}

// MapView.available0 in the image calls this directly: 1 with an API key and Play services, 0 without Dalvik
int mobilefx_maps_available(void) {
    return mobile_platform_call_dalvik_boolean(MAP_CLASS, &mapViewClass, "available", "(Landroid/content/Context;)Z",
            mobile_platform_context());
}

// MapView.create0 in the image calls this directly: the id of a new map that calls back with handle, 0 without Dalvik
int mobilefx_maps_create(void *handle, int dark) {
    return mobile_platform_call_dalvik_int(MAP_CLASS, &mapViewClass, "create", "(JZ)I", (jlong) (intptr_t) handle,
            (jboolean) (dark != 0));
}

// MapView.moveCamera0 in the image calls this directly
void mobilefx_maps_move_camera(int viewId, double latitudeDeg, double longitudeDeg, double zoom, double bearingDeg,
        double tiltDeg, int durationMs, int64_t sequence) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "moveCamera", "(IDDDDDIJ)V", (jint) viewId,
            (jdouble) latitudeDeg, (jdouble) longitudeDeg, (jdouble) zoom, (jdouble) bearingDeg, (jdouble) tiltDeg,
            (jint) durationMs, (jlong) sequence);
}

// MapView.setType0 in the image calls this directly
void mobilefx_maps_set_type(int viewId, int type) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setType", "(II)V", (jint) viewId, (jint) type);
}

// MapView.setDark0 in the image calls this directly
void mobilefx_maps_set_dark(int viewId, int dark) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setDark", "(IZ)V", (jint) viewId, (jboolean) (dark != 0));
}

// MapView.setPadding0 in the image calls this directly
void mobilefx_maps_set_padding(int viewId, double top, double right, double bottom, double left) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setPadding", "(IDDDD)V", (jint) viewId, (jdouble) top,
            (jdouble) right, (jdouble) bottom, (jdouble) left);
}

// MapView.showUserLocation0 in the image calls this directly
void mobilefx_maps_show_user_location(int viewId, int shown) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "showUserLocation", "(IZ)V", (jint) viewId,
            (jboolean) (shown != 0));
}

// MapView.setOption0 in the image calls this directly
void mobilefx_maps_set_option(int viewId, int option, int on) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setOption", "(IIZ)V", (jint) viewId, (jint) option,
            (jboolean) (on != 0));
}

// MapView.setZoomRange0 in the image calls this directly
void mobilefx_maps_set_zoom_range(int viewId, double min, double max) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setZoomRange", "(IDD)V", (jint) viewId, (jdouble) min,
            (jdouble) max);
}

// MapView.setCameraBounds0 in the image calls this directly
void mobilefx_maps_set_camera_bounds(int viewId, double south, double west, double north, double east) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setCameraBounds", "(IDDDD)V", (jint) viewId,
            (jdouble) south, (jdouble) west, (jdouble) north, (jdouble) east);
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
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "addMarker", "(IIDD)V", (jint) viewId, (jint) marker,
            (jdouble) latitude, (jdouble) longitude);
}

// MapView.removeMarker0 in the image calls this directly
void mobilefx_maps_remove_marker(int viewId, int marker) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "removeMarker", "(II)V", (jint) viewId, (jint) marker);
}

// MapView.selectMarker0 in the image calls this directly: opens the marker's info window, 0 closes the open one
void mobilefx_maps_select_marker(int viewId, int marker) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "selectMarker", "(II)V", (jint) viewId, (jint) marker);
}

// MapView.setMarker0 in the image calls this directly
void mobilefx_maps_set_marker(int viewId, int marker, int property, double a, double b) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setMarker", "(IIIDD)V", (jint) viewId, (jint) marker,
            (jint) property, (jdouble) a, (jdouble) b);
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
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "addShape", "(IIII)V", (jint) viewId, (jint) shape,
            (jint) kind, (jint) index);
}

// MapView.removeShape0 in the image calls this directly
void mobilefx_maps_remove_shape(int viewId, int shape) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "removeShape", "(II)V", (jint) viewId, (jint) shape);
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
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setCircle", "(IIDDD)V", (jint) viewId, (jint) shape,
            (jdouble) latitude, (jdouble) longitude, (jdouble) radius);
}

// MapView.setShapeStyle0 in the image calls this directly, colors as 0xAARRGGBB and the stroke width [scene px]
void mobilefx_maps_set_shape_style(int viewId, int shape, int stroke, double strokeWidth, int fill) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setShapeStyle", "(IIIDI)V", (jint) viewId, (jint) shape,
            (jint) stroke, (jdouble) strokeWidth, (jint) fill);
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
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "removeIcon", "(II)V", (jint) viewId, (jint) icon);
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
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "visibleRegion", "(IJ)V", (jint) viewId, (jlong) request);
}

// MapView.toLocal0 in the image calls this directly, answered through nativeQuery
void mobilefx_maps_to_local(int viewId, int64_t request, double latitude, double longitude) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "toLocal", "(IJDD)V", (jint) viewId, (jlong) request,
            (jdouble) latitude, (jdouble) longitude);
}

// MapView.fromLocal0 in the image calls this directly, answered through nativeQuery
void mobilefx_maps_from_local(int viewId, int64_t request, double x, double y) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "fromLocal", "(IJDD)V", (jint) viewId, (jlong) request,
            (jdouble) x, (jdouble) y);
}

// MapView.snapshot0 in the image calls this directly, answered through nativeSnapshot
void mobilefx_maps_snapshot(int viewId, int64_t request) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "snapshot", "(IJ)V", (jint) viewId, (jlong) request);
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
