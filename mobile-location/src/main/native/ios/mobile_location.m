// iOS natives of MobileLocation, linked into the image: a CLLocationManager on the main thread,
// whose delegate calls back into the image.

#import <CoreLocation/CoreLocation.h>
#import <Foundation/Foundation.h>
#include <jni.h>
#include "mobile_platform.h"

static JavaVM *imageVM;
static jclass locationClass; // MobileLocation, a global ref in the image
static jmethodID onLocationMethod;
static jmethodID onRequestAnsweredMethod;

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178)
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_location(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return JNI_VERSION_1_8;
}

// Before the first block for the main thread, which reads them. NO leaves the caller's exception pending
static BOOL findUpcalls(JNIEnv *env, jclass type) {
    if (locationClass == NULL) {
        onLocationMethod = (*env)->GetStaticMethodID(env, type, "onLocation", "(JJDDDDDDDD)V");
        onRequestAnsweredMethod = onLocationMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onRequestAnswered", "(Z)V");
        if (onRequestAnsweredMethod == NULL) {
            return NO;
        }
        locationClass = (*env)->NewGlobalRef(env, type);
    }
    return YES;
}

// The image's JNIEnv on the main thread, which stays attached: a detach would take it from every
// other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_8) != JNI_OK) {
        NSLog(@"mobile-location: could not attach to the image");
        return NULL;
    }
    return env;
}

static void clearException(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

// Main thread only
@interface MobileLocationDelegate : NSObject <CLLocationManagerDelegate>
@end

static CLLocationManager *locationManager;
static MobileLocationDelegate *locationDelegate;
static BOOL requested;

static void answerRequest(void) {
    CLAuthorizationStatus status = locationManager.authorizationStatus;
    jboolean granted = status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways;
    JNIEnv *env = imageEnv();
    if (env != NULL) {
        (*env)->CallStaticVoidMethod(env, locationClass, onRequestAnsweredMethod, granted);
        clearException(env);
    }
}

@implementation MobileLocationDelegate

// Also called once when the manager is created, so only a decision after a request answers it
- (void)locationManagerDidChangeAuthorization:(CLLocationManager *)manager {
    if (requested && manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) {
        requested = NO;
        answerRequest();
    }
}

// Negative accuracies, speeds and courses mean unknown
- (void)locationManager:(CLLocationManager *)manager didUpdateLocations:(NSArray<CLLocation *> *)locations {
    CLLocation *fix = locations.lastObject;
    JNIEnv *env = fix == nil || fix.horizontalAccuracy < 0 ? NULL : imageEnv();
    if (env == NULL) {
        return;
    }
    // the fix's wall clock time on the uptime clock of CoreMotion's samples
    jlong nanos = (jlong) ((NSProcessInfo.processInfo.systemUptime + fix.timestamp.timeIntervalSinceNow) * 1e9);
    jlong utcMillis = (jlong) (fix.timestamp.timeIntervalSince1970 * 1e3);
    BOOL vertical = fix.verticalAccuracy > 0;
    (*env)->CallStaticVoidMethod(env, locationClass, onLocationMethod, nanos, utcMillis,
            (jdouble) fix.coordinate.latitude, (jdouble) fix.coordinate.longitude,
            (jdouble) (vertical ? fix.altitude : NAN), (jdouble) (vertical ? fix.ellipsoidalAltitude : NAN),
            (jdouble) fix.horizontalAccuracy, (jdouble) (vertical ? fix.verticalAccuracy : NAN),
            (jdouble) (fix.speed >= 0 ? fix.speed : NAN), (jdouble) (fix.course >= 0 ? fix.course : NAN));
    clearException(env);
}

- (void)locationManager:(CLLocationManager *)manager didFailWithError:(NSError *)error {
    NSLog(@"mobile-location: no location: %@", error);
}

@end

static void createLocationManager(void) {
    if (locationManager == nil) {
        locationDelegate = [[MobileLocationDelegate alloc] init];
        locationManager = [[CLLocationManager alloc] init];
        locationManager.desiredAccuracy = kCLLocationAccuracyBest;
        locationManager.delegate = locationDelegate;
    }
}

// Every iPhone and iPad has a location, WiFi-only ones from the network
JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_isAvailableNative(JNIEnv *env, jclass type) {
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_requestNative(JNIEnv *env, jclass type) {
    if (!findUpcalls(env, type)) {
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        createLocationManager();
        if (locationManager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
            requested = YES;
            [locationManager requestWhenInUseAuthorization];
        } else {
            answerRequest();
        }
    });
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_startNative(JNIEnv *env, jclass type) {
    if (!findUpcalls(env, type)) {
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        createLocationManager();
        [locationManager startUpdatingLocation];
    });
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_location_MobileLocation_stopNative(JNIEnv *env, jclass type) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [locationManager stopUpdatingLocation];
    });
}
