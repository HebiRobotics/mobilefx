// iOS natives of NativeMap, linked into the image: MapKit's map, light or dark as its window, which follows the
// phone unless the app picks one.

#import <UIKit/UIKit.h>
#import <MapKit/MapKit.h>
#include "mobile_platform.h"

// [m] the span of a city block
static const CLLocationDistance SPAN = 600;

static __weak MKMapView *map; // main thread only

// NativeMap.create0 in the image calls this from any thread: the id of a new map
int sampler_maps_create(double latitudeDeg, double longitudeDeg) {
    return mobile_platform_native_view_add(^UIView *{
        MKMapView *view = [[MKMapView alloc] init];
        view.region = MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg), SPAN, SPAN);
        map = view;
        return view;
    });
}

// NativeMap.center0 in the image calls this from any thread
void sampler_maps_center(double latitudeDeg, double longitudeDeg) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [map setRegion:MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg), SPAN, SPAN)
              animated:YES];
    });
}
