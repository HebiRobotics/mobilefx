// iOS natives of NativeMap, linked into the image: MapKit's map, light or dark as the app's theme, whatever its
// window or the phone show.

#import <UIKit/UIKit.h>
#import <MapKit/MapKit.h>
#include "mobile_platform.h"

// [m] the span of a city block
static const CLLocationDistance SPAN = 600;

// NativeMap.create0 in the image calls this from any thread: the id of a new map, dark for 1
int sampler_maps_create(double latitudeDeg, double longitudeDeg, int dark) {
    return mobile_platform_native_view_add(^UIView *{
        MKMapView *view = [[MKMapView alloc] init];
        view.region = MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg), SPAN, SPAN);
        view.overrideUserInterfaceStyle = dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
        return view;
    }, nil);
}

// NativeMap.center0 in the image calls this from any thread, after the add's block, nothing once the map is closed
void sampler_maps_center(int viewId, double latitudeDeg, double longitudeDeg) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        [map setRegion:MKCoordinateRegionMakeWithDistance(CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg), SPAN, SPAN)
              animated:YES];
    });
}

// NativeMap.setType0 in the image calls this from any thread: 1 satellite, 2 hybrid, else standard, as
// preferredConfiguration from iOS 16 and mapType before it
void sampler_maps_set_type(int viewId, int type) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        if (@available(iOS 16.0, *)) {
            switch (type) {
                case 1: map.preferredConfiguration = [[MKImageryMapConfiguration alloc] init]; break;
                case 2: map.preferredConfiguration = [[MKHybridMapConfiguration alloc] init]; break;
                default: map.preferredConfiguration = [[MKStandardMapConfiguration alloc] init]; break;
            }
        } else {
            switch (type) {
                case 1: map.mapType = MKMapTypeSatellite; break;
                case 2: map.mapType = MKMapTypeHybrid; break;
                default: map.mapType = MKMapTypeStandard; break;
            }
        }
    });
}

// NativeMap.setDark0 in the image calls this from any thread: 1 dark, else light
void sampler_maps_set_dark(int viewId, int dark) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.overrideUserInterfaceStyle = dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
    });
}

// NativeMap.showUserLocation0 in the image calls this from any thread once the location is permitted: MapKit's dot
void sampler_maps_show_user_location(int viewId) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.showsUserLocation = YES;
    });
}
