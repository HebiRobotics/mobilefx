// iOS natives of MobileLocation, linked into the image: a CLLocationManager on the main thread.
// Its delegate calls back into the image.

#import <CoreLocation/CoreLocation.h>
#import <Foundation/Foundation.h>
#include "mobile_platform.h"

// An entry point of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

// Entry point of the image, passed by mobile_location_start
typedef void (*OnLocation)(void *thread, long long nanos, long long utcMillis, double latitude, double longitude,
        double altitude, double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy, double speed,
        double heading);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnLocation onLocation;

// Main thread only
@interface MobileLocationDelegate : NSObject <CLLocationManagerDelegate>
@end

static CLLocationManager *locationManager;
static MobileLocationDelegate *locationDelegate;
static NSMutableArray<NSNumber *> *pendingRequests;

// The class method, deprecated since iOS 14, needs no manager on the main thread
static CLAuthorizationStatus authorizationStatus(void) {
    return CLLocationManager.authorizationStatus;
}

static int isGranted(CLAuthorizationStatus status) {
    return status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways;
}

static void answerRequests(CLAuthorizationStatus status) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        for (NSNumber *request in pendingRequests) {
            mobile_platform_permission_result(thread, request.longLongValue, isGranted(status));
        }
    }
    [pendingRequests removeAllObjects];
}

@implementation MobileLocationDelegate

// Also called once when the manager is created, so only a decision of the user answers the requests
- (void)locationManagerDidChangeAuthorization:(CLLocationManager *)manager {
    if (pendingRequests.count > 0 && manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) {
        answerRequests(manager.authorizationStatus);
    }
}

// Negative accuracies, speeds, and courses mean unknown
- (void)locationManager:(CLLocationManager *)manager didUpdateLocations:(NSArray<CLLocation *> *)locations {
    CLLocation *fix = locations.lastObject;
    void *thread = fix == nil || fix.horizontalAccuracy < 0 ? NULL : mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    // the wall clock time of the fix, converted to the uptime clock that the samples of CoreMotion use
    long long nanos = (long long) ((NSProcessInfo.processInfo.systemUptime + fix.timestamp.timeIntervalSinceNow) * 1e9);
    long long utcMillis = (long long) (fix.timestamp.timeIntervalSince1970 * 1e3);
    BOOL vertical = fix.verticalAccuracy > 0;
    onLocation(thread, nanos, utcMillis, fix.coordinate.latitude, fix.coordinate.longitude,
            vertical ? fix.altitude : NAN, vertical ? fix.ellipsoidalAltitude : NAN,
            fix.horizontalAccuracy, vertical ? fix.verticalAccuracy : NAN,
            fix.speed >= 0 ? fix.speed : NAN, fix.course >= 0 ? fix.course : NAN);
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

// Every iPhone and iPad has a location, the WiFi-only ones from the network
int mobile_location_is_available(void) {
    return 1;
}

// The class method, from any thread
int mobile_location_is_enabled(void) {
    return CLLocationManager.locationServicesEnabled;
}

// The ordinal of PermissionStatus: not determined is DENIED, restricted and denied are BLOCKED
int mobile_location_permission(void) {
    CLAuthorizationStatus status = authorizationStatus();
    return status == kCLAuthorizationStatusNotDetermined ? 1 : isGranted(status) ? 0 : 2;
}

// The answer when the user decided before, otherwise -1 and mobile_platform_permission_result follows on
// the main thread
int mobile_location_request_permission(long long request) {
    CLAuthorizationStatus status = authorizationStatus();
    if (status != kCLAuthorizationStatusNotDetermined) {
        return isGranted(status);
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        createLocationManager();
        if (pendingRequests == nil) {
            pendingRequests = [NSMutableArray array];
        }
        [pendingRequests addObject:@(request)];
        CLAuthorizationStatus current = locationManager.authorizationStatus;
        if (current == kCLAuthorizationStatusNotDetermined) {
            [locationManager requestWhenInUseAuthorization];
        } else {
            answerRequests(current);
        }
    });
    return -1;
}

void mobile_location_start(OnLocation locationUpcall) {
    onLocation = locationUpcall;
    dispatch_async(dispatch_get_main_queue(), ^{
        createLocationManager();
        [locationManager startUpdatingLocation];
    });
}

void mobile_location_stop(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [locationManager stopUpdatingLocation];
    });
}
