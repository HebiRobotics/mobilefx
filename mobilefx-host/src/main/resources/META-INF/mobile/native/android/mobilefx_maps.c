// Android natives of MapView, linked into the image. The map is handled in Dalvik (DalvikMapView in the dalvik
// directory).

#include <jni.h>
#include <stdint.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobilefx_maps_create
typedef void (*OnCamera)(void *thread, void *handle, int type, double latitude, double longitude, double zoom,
        double bearing, double tilt, int gesture, int64_t sequence, const double *corners, int count);
typedef void (*OnPress)(void *thread, void *handle, int type, double latitude, double longitude);
typedef void (*OnUnregister)(void *thread, void *handle);
typedef void (*OnQuery)(void *thread, void *handle, int64_t request, const double *values, int count);
typedef void (*OnSnapshot)(void *thread, void *handle, int64_t request, const void *pixels, int width, int height);
typedef void (*OnMarker)(void *thread, void *handle, int type, int marker, double latitude, double longitude);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnCamera onCamera;
static OnPress onPress;
static OnUnregister onUnregister;
static OnQuery onQuery;
static OnSnapshot onSnapshot;
static OnMarker onMarker;

#define MAP_CLASS "us.hebi.mobilefx.maps.android.DalvikMapView"

static jclass mapViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik(MAP_CLASS, &mapViewClass, method, signature, id, attached);
}

// Called by MapView.available0: 1 with an API key and Play services, 0 without Dalvik
int mobilefx_maps_available(void) {
    return mobile_platform_call_dalvik_boolean(MAP_CLASS, &mapViewClass, "isAvailable", "(Landroid/content/Context;)Z",
            mobile_platform_context());
}

// Called by MapView.create0: the id of a new map that calls back with handle, 0 without Dalvik
int mobilefx_maps_create(void *handle, int dark, OnCamera cameraUpcall, OnPress pressUpcall,
        OnUnregister unregisterUpcall, OnQuery queryUpcall, OnSnapshot snapshotUpcall, OnMarker markerUpcall) {
    onCamera = cameraUpcall;
    onPress = pressUpcall;
    onUnregister = unregisterUpcall;
    onQuery = queryUpcall;
    onSnapshot = snapshotUpcall;
    onMarker = markerUpcall;
    return mobile_platform_call_dalvik_int(MAP_CLASS, &mapViewClass, "create", "(JZ)I", (jlong) (intptr_t) handle,
            (jboolean) (dark != 0));
}

// Called by MapView.moveCamera0
void mobilefx_maps_move_camera(int viewId, double latitudeDeg, double longitudeDeg, double zoom, double bearingDeg,
        double tiltDeg, int durationMs, int64_t sequence) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "moveCamera", "(IDDDDDIJ)V", (jint) viewId,
            (jdouble) latitudeDeg, (jdouble) longitudeDeg, (jdouble) zoom, (jdouble) bearingDeg, (jdouble) tiltDeg,
            (jint) durationMs, (jlong) sequence);
}

// Called by MapView.setType0
void mobilefx_maps_set_type(int viewId, int type) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setType", "(II)V", (jint) viewId, (jint) type);
}

// Called by MapView.setDark0
void mobilefx_maps_set_dark(int viewId, int dark) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setDark", "(IZ)V", (jint) viewId, (jboolean) (dark != 0));
}

// Called by MapView.setPadding0
void mobilefx_maps_set_padding(int viewId, double top, double right, double bottom, double left) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setPadding", "(IDDDD)V", (jint) viewId, (jdouble) top,
            (jdouble) right, (jdouble) bottom, (jdouble) left);
}

// Called by MapView.showUserLocation0
void mobilefx_maps_show_user_location(int viewId, int shown) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setUserLocationShown", "(IZ)V", (jint) viewId,
            (jboolean) (shown != 0));
}

// Called by MapView.setOption0
void mobilefx_maps_set_option(int viewId, int option, int on) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setOption", "(IIZ)V", (jint) viewId, (jint) option,
            (jboolean) (on != 0));
}

// Called by MapView.setZoomRange0
void mobilefx_maps_set_zoom_range(int viewId, double min, double max) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setZoomRange", "(IDD)V", (jint) viewId, (jdouble) min,
            (jdouble) max);
}

// Called by MapView.setCameraBounds0
void mobilefx_maps_set_camera_bounds(int viewId, double south, double west, double north, double east) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setCameraBounds", "(IDDDD)V", (jint) viewId,
            (jdouble) south, (jdouble) west, (jdouble) north, (jdouble) east);
}

// Called by MapView.setDescription0
void mobilefx_maps_set_description(int viewId, const char *text) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setDescription", "(ILjava/lang/String;)V", (jint) viewId,
            text);
}

// markers: called by MapView.addMarker0. The index is the position in the markers of the map, and 0 is the lowest.
void mobilefx_maps_add_marker(int viewId, int marker, double latitude, double longitude, int index) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "addMarker", "(IIDDI)V", (jint) viewId, (jint) marker,
            (jdouble) latitude, (jdouble) longitude, (jint) index);
}

// Called by MapView.removeMarker0
void mobilefx_maps_remove_marker(int viewId, int marker) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "removeMarker", "(II)V", (jint) viewId, (jint) marker);
}

// Called by MapView.selectMarker0. Opens the info window of the marker, and 0 closes the open one
void mobilefx_maps_select_marker(int viewId, int marker) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "selectMarker", "(II)V", (jint) viewId, (jint) marker);
}

// Called by MapView.setMarker0
void mobilefx_maps_set_marker(int viewId, int marker, int property, double a, double b) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setMarkerProperty", "(IIIDD)V", (jint) viewId, (jint) marker,
            (jint) property, (jdouble) a, (jdouble) b);
}

// Called by MapView.setMarkerText0, NULL for none
void mobilefx_maps_set_marker_text(int viewId, int marker, int property, const char *text) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setMarkerText", "(IIILjava/lang/String;)V", (jint) viewId,
            (jint) marker, (jint) property, text);
}

// shapes: called by MapView.addShape0. The kind is 0 polyline, 1 polygon, or 2 circle. The index is the position in the
// shapes of the map, and 0 is the lowest.
void mobilefx_maps_add_shape(int viewId, int shape, int kind, int index) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "addShape", "(IIII)V", (jint) viewId, (jint) shape,
            (jint) kind, (jint) index);
}

// Called by MapView.removeShape0
void mobilefx_maps_remove_shape(int viewId, int shape) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "removeShape", "(II)V", (jint) viewId, (jint) shape);
}

// Called by MapView.setShapePoints0 with latitude and longitude pairs [deg] of all rings in a row, and ringSizes[r]
// points in ring r. The arrays are copied before it returns.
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

// Called by MapView.setCircle0, the center [deg] and radius [m]
void mobilefx_maps_set_circle(int viewId, int shape, double latitude, double longitude, double radius) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setCircle", "(IIDDD)V", (jint) viewId, (jint) shape,
            (jdouble) latitude, (jdouble) longitude, (jdouble) radius);
}

// Called by MapView.setShapeStyle0, colors as 0xAARRGGBB and the stroke width [scene px]
void mobilefx_maps_set_shape_style(int viewId, int shape, int stroke, double strokeWidth, int fill) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "setShapeStyle", "(IIIDI)V", (jint) viewId, (jint) shape,
            (jint) stroke, (jdouble) strokeWidth, (jint) fill);
}

// Called by MapView.addIcon0. The pixels are copied before it returns, and the scale is the number of pixels per scene
// px.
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

// Called by MapView.removeIcon0
void mobilefx_maps_remove_icon(int viewId, int icon) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "removeIcon", "(II)V", (jint) viewId, (jint) icon);
}

// The camera of the map, read back on the UI thread: 0 move started, 1 move, 2 idle, 3 a move applied. It comes with
// the sequence of the last move and the 16 numbers of the corners, or null without corners.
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
    onCamera(thread, (void *) (intptr_t) handle, kind, latitude, longitude, zoom, bearing, tilt,
            gesture ? 1 : 0, (int64_t) sequence, count == 16 ? values : NULL, count);
}

// A tap or long press on the map on the UI thread: 0 clicked, 1 long pressed
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativePress(
        JNIEnv *env, jclass type, jlong handle, jint kind, jdouble latitude, jdouble longitude) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onPress(thread, (void *) (intptr_t) handle, kind, latitude, longitude);
}

// The last step of a close, where the image releases the handle. No upcall passes the handle after this
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeUnregister(
        JNIEnv *env, jclass type, jlong handle) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onUnregister(thread, (void *) (intptr_t) handle);
}

// ================== QUERIES ==================

// Called by MapView.visibleRegion0, answered through nativeQuery
void mobilefx_maps_visible_region(int viewId, int64_t request) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "requestVisibleRegion", "(IJ)V", (jint) viewId, (jlong) request);
}

// Called by MapView.toLocal0, answered through nativeQuery
void mobilefx_maps_to_local(int viewId, int64_t request, double latitude, double longitude) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "requestPoint", "(IJDD)V", (jint) viewId, (jlong) request,
            (jdouble) latitude, (jdouble) longitude);
}

// Called by MapView.fromLocal0, answered through nativeQuery
void mobilefx_maps_from_local(int viewId, int64_t request, double x, double y) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "requestCoordinate", "(IJDD)V", (jint) viewId, (jlong) request,
            (jdouble) x, (jdouble) y);
}

// Called by MapView.snapshot0, answered through nativeSnapshot
void mobilefx_maps_snapshot(int viewId, int64_t request) {
    mobile_platform_call_dalvik(MAP_CLASS, &mapViewClass, "requestSnapshot", "(IJ)V", (jint) viewId, (jlong) request);
}

// The numbers that answer a query on the UI thread, or null for no answer. They are released after the image has copied
// them.
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeQuery(
        JNIEnv *env, jclass type, jlong handle, jlong request, jdoubleArray values) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    if (values == NULL) {
        onQuery(thread, (void *) (intptr_t) handle, request, NULL, 0);
        return;
    }
    jsize count = (*env)->GetArrayLength(env, values);
    jdouble *numbers = (*env)->GetDoubleArrayElements(env, values, NULL);
    onQuery(thread, (void *) (intptr_t) handle, request, numbers, count);
    (*env)->ReleaseDoubleArrayElements(env, values, numbers, JNI_ABORT);
}

// The ARGB pixels of a snapshot on the UI thread, or null for no answer. They are released after the image has copied
// them.
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeSnapshot(
        JNIEnv *env, jclass type, jlong handle, jlong request, jintArray pixels, jint width, jint height) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    if (pixels == NULL) {
        onSnapshot(thread, (void *) (intptr_t) handle, request, NULL, 0, 0);
        return;
    }
    jint *argb = (*env)->GetIntArrayElements(env, pixels, NULL);
    onSnapshot(thread, (void *) (intptr_t) handle, request, argb, width, height);
    (*env)->ReleaseIntArrayElements(env, pixels, argb, JNI_ABORT);
}

// A tap, drag, or deselection of a marker on the UI thread: 0 clicked, 1 drag started, 2 drag, 3 drag ended, 4
// deselected
JNIEXPORT void JNICALL Java_us_hebi_mobilefx_maps_android_DalvikMapView_nativeMarker(
        JNIEnv *env, jclass type, jlong handle, jint kind, jint marker, jdouble latitude, jdouble longitude) {
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    onMarker(thread, (void *) (intptr_t) handle, kind, marker, latitude, longitude);
}
