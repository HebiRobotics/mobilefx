// Android natives of NativeMap, linked into the image. The map is Dalvik's (MapsView in the dalvik directory).

#include <jni.h>
#include "mobile_platform.h"

static jclass mapsViewClass; // a global ref in Dalvik

static JNIEnv *findDalvik(const char *method, const char *signature, jmethodID *id, int *attached) {
    return mobile_platform_find_dalvik("us.hebi.mobilefx.sampler.apps.maps.android.MapsView", &mapsViewClass, method,
            signature, id, attached);
}

// NativeMap.create0 in the image calls this directly: the id of a new map, 0 without Dalvik
int sampler_maps_create(double latitudeDeg, double longitudeDeg, int dark) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("create", "(DDZ)I", &method, &attached);
    if (dalvikEnv == NULL) {
        return 0;
    }
    jint viewId = (*dalvikEnv)->CallStaticIntMethod(dalvikEnv, mapsViewClass, method, latitudeDeg, longitudeDeg,
            (jboolean) (dark != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
    return viewId;
}

// NativeMap.center0 in the image calls this directly
void sampler_maps_center(int viewId, double latitudeDeg, double longitudeDeg) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("center", "(IDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapsViewClass, method, (jint) viewId, latitudeDeg, longitudeDeg);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// NativeMap.setType0 in the image calls this directly
void sampler_maps_set_type(int viewId, int type) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setType", "(II)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapsViewClass, method, (jint) viewId, (jint) type);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// NativeMap.setDark0 in the image calls this directly
void sampler_maps_set_dark(int viewId, int dark) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setDark", "(IZ)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapsViewClass, method, (jint) viewId, (jboolean) (dark != 0));
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// NativeMap.setPadding0 in the image calls this directly
void sampler_maps_set_padding(int viewId, double top, double right, double bottom, double left) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("setPadding", "(IDDDD)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapsViewClass, method, (jint) viewId, top, right, bottom, left);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}

// NativeMap.showUserLocation0 in the image calls this directly
void sampler_maps_show_user_location(int viewId) {
    int attached;
    jmethodID method;
    JNIEnv *dalvikEnv = findDalvik("showUserLocation", "(I)V", &method, &attached);
    if (dalvikEnv == NULL) {
        return;
    }
    (*dalvikEnv)->CallStaticVoidMethod(dalvikEnv, mapsViewClass, method, (jint) viewId);
    mobile_platform_detach_dalvik(dalvikEnv, attached);
}
