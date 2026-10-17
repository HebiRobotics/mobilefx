// iOS natives of MobileLocation, linked into the image: a CLLocationManager on the main thread,
// whose delegate calls back into the image.

#import <CoreLocation/CoreLocation.h>
#import <Foundation/Foundation.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_location_on_location(void *thread, long long nanos, long long utcMillis, double latitude, double longitude,
        double altitude, double ellipsoidalAltitude, double horizontalAccuracy, double verticalAccuracy, double speed,
        double heading);
void mobile_location_on_request_answered(void *thread, int granted);

// Main thread only
@interface MobileLocationDelegate : NSObject <CLLocationManagerDelegate>
@end

static CLLocationManager *locationManager;
static MobileLocationDelegate *locationDelegate;
static BOOL requested;

static void answerRequest(void) {
    CLAuthorizationStatus status = locationManager.authorizationStatus;
    int granted = status == kCLAuthorizationStatusAuthorizedWhenInUse || status == kCLAuthorizationStatusAuthorizedAlways;
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobile_location_on_request_answered(thread, granted);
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
    void *thread = fix == nil || fix.horizontalAccuracy < 0 ? NULL : mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    // the fix's wall clock time on the uptime clock of CoreMotion's samples
    long long nanos = (long long) ((NSProcessInfo.processInfo.systemUptime + fix.timestamp.timeIntervalSinceNow) * 1e9);
    long long utcMillis = (long long) (fix.timestamp.timeIntervalSince1970 * 1e3);
    BOOL vertical = fix.verticalAccuracy > 0;
    mobile_location_on_location(thread, nanos, utcMillis, fix.coordinate.latitude, fix.coordinate.longitude,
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

// Every iPhone and iPad has a location, WiFi-only ones from the network
int mobile_location_is_available(void) {
    return 1;
}

// The class method, from any thread
int mobile_location_is_enabled(void) {
    return CLLocationManager.locationServicesEnabled;
}

void mobile_location_request(void) {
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

void mobile_location_start(void) {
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
