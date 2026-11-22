// iOS natives of MapView, linked into the image: MapKit's map, light or dark as the app's theme, whatever its
// window or the phone show.

#import <UIKit/UIKit.h>
#import <MapKit/MapKit.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobilefx_maps_on_camera(void *thread, void *handle, int type, double latitude, double longitude, double zoom,
        double bearing, double tilt, int gesture);
void mobilefx_maps_on_press(void *thread, void *handle, int type, double latitude, double longitude);
void mobilefx_maps_on_unregister(void *thread, void *handle);

// Main thread only: MapKit's map with a camera in Google's zoom levels, kept until its first layout gives it a size.
// Its own delegate, which reads the camera back into the image with handle: one move started, moves per frame and
// one idle per change of the region. Its taps and long presses go to the image until the close
@interface MobilefxMapView : MKMapView <MKMapViewDelegate>
- (instancetype)initWithHandle:(void *)handle;
- (void)close;
- (void)moveToCenter:(CLLocationCoordinate2D)center zoom:(double)zoom heading:(double)heading pitch:(double)pitch
            animated:(BOOL)animated;
- (void)showType:(int)type;
- (void)showTraffic:(BOOL)shown;
- (void)showPointsOfInterest:(BOOL)shown;
- (void)limitZoomFrom:(double)min to:(double)max;
@end

// Whether one of the recognizers is in a touch, which only the user's gesture starts
static BOOL touching(NSArray<UIGestureRecognizer *> *recognizers) {
    for (UIGestureRecognizer *recognizer in recognizers) {
        if (recognizer.state == UIGestureRecognizerStateBegan || recognizer.state == UIGestureRecognizerStateChanged) {
            return YES;
        }
    }
    return NO;
}

// The delegate of a map's tap and long press: both go along with MapKit's own gestures, neither takes a touch on an
// annotation's view
@interface MobilefxPressDelegate : NSObject <UIGestureRecognizerDelegate>
@end

@implementation MobilefxPressDelegate

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)recognizer
        shouldRecognizeSimultaneouslyWithGestureRecognizer:(UIGestureRecognizer *)other {
    return YES;
}

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)recognizer shouldReceiveTouch:(UITouch *)touch {
    for (UIView *view = touch.view; view != nil && view != recognizer.view; view = view.superview) {
        if ([view isKindOfClass:[MKAnnotationView class]]) {
            return NO;
        }
    }
    return YES;
}

@end

// The tap waits for MapKit's double-tap recognizers on the view and its subviews, so a double-tap zoom is no tap
static void requireDoubleTapsToFail(UITapGestureRecognizer *tap, UIView *view) {
    for (UIGestureRecognizer *recognizer in view.gestureRecognizers) {
        if ([recognizer isKindOfClass:[UITapGestureRecognizer class]]
                && ((UITapGestureRecognizer *) recognizer).numberOfTapsRequired == 2) {
            [tap requireGestureRecognizerToFail:recognizer];
        }
    }
    for (UIView *subview in view.subviews) {
        requireDoubleTapsToFail(tap, subview);
    }
}

@implementation MobilefxMapView {
    void *_handle;
    BOOL _closed;
    MobilefxPressDelegate *_presses; // the recognizers' delegate is weak
    BOOL _pending;
    CLLocationCoordinate2D _center;
    double _zoom;
    double _heading;
    double _pitch;
    int _quiet; // inside the steps of a move, whose region changes are not the camera's
    BOOL _moving; // between a move started and its idle
    int _type; // 0 standard, 1 imagery, 2 hybrid, else standard
    BOOL _traffic;
    BOOL _hidesPointsOfInterest;
    double _minZoom; // NaN for MapKit's own
    double _maxZoom;
}

- (instancetype)initWithHandle:(void *)handle {
    self = [super initWithFrame:CGRectZero];
    if (self) {
        _handle = handle;
        _minZoom = NAN;
        _maxZoom = NAN;
        self.delegate = self;
        _presses = [[MobilefxPressDelegate alloc] init];
        UITapGestureRecognizer *tap = [[UITapGestureRecognizer alloc] initWithTarget:self action:@selector(tapped:)];
        tap.cancelsTouchesInView = NO;
        tap.delegate = _presses;
        requireDoubleTapsToFail(tap, self);
        [self addGestureRecognizer:tap];
        UILongPressGestureRecognizer *press = [[UILongPressGestureRecognizer alloc] initWithTarget:self
                                                                                            action:@selector(pressed:)];
        press.cancelsTouchesInView = NO;
        press.delegate = _presses;
        [self addGestureRecognizer:press];
    }
    return self;
}

- (void)close {
    _closed = YES;
}

- (void)tapped:(UITapGestureRecognizer *)recognizer {
    if (recognizer.state == UIGestureRecognizerStateEnded) {
        [self sendPress:0 at:[recognizer locationInView:self]];
    }
}

- (void)pressed:(UILongPressGestureRecognizer *)recognizer {
    if (recognizer.state == UIGestureRecognizerStateBegan) {
        [self sendPress:1 at:[recognizer locationInView:self]];
    }
}

// 0 clicked, 1 long pressed. Nothing once closed
- (void)sendPress:(int)type at:(CGPoint)point {
    if (_closed) {
        return;
    }
    CLLocationCoordinate2D coordinate = [self convertPoint:point toCoordinateFromView:self];
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobilefx_maps_on_press(thread, _handle, type, coordinate.latitude, coordinate.longitude);
    }
}

// The camera's zoom as Google's: from the meters per point across the center, which the heading does not change,
// as 156543.03392 * cos(latitude) [m] per point at zoom 0
- (double)currentZoom {
    CGSize size = self.bounds.size;
    CGPoint center = CGPointMake(size.width / 2, size.height / 2);
    CLLocationCoordinate2D left = [self convertPoint:center toCoordinateFromView:self];
    CLLocationCoordinate2D right = [self convertPoint:CGPointMake(center.x + 100, center.y) toCoordinateFromView:self];
    double metersPerPoint = MKMetersBetweenMapPoints(MKMapPointForCoordinate(left), MKMapPointForCoordinate(right)) / 100;
    return log2(156543.03392 * cos(self.camera.centerCoordinate.latitude * M_PI / 180) / metersPerPoint);
}

// The camera as Google's. Nothing while a move waits for a size
- (void)sendCamera:(int)type gesture:(BOOL)gesture {
    CGSize size = self.bounds.size;
    if (_pending || _quiet > 0 || size.width <= 0 || size.height <= 0) {
        return;
    }
    MKMapCamera *camera = self.camera;
    CLLocationCoordinate2D target = camera.centerCoordinate;
    double zoom = [self currentZoom];
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobilefx_maps_on_camera(thread, _handle, type, target.latitude, target.longitude, zoom, camera.heading,
                camera.pitch, gesture ? 1 : 0);
    }
}

// A gesture as react-native-maps tells it, by a recognizer in a touch on the map's first subview, or on the map
// itself where iOS versions moved them
- (void)mapView:(MKMapView *)mapView regionWillChangeAnimated:(BOOL)animated {
    if (_moving || _pending || _quiet > 0) {
        return;
    }
    _moving = YES;
    [self sendCamera:0 gesture:touching(self.gestureRecognizers)
            || touching(self.subviews.firstObject.gestureRecognizers)];
}

- (void)mapViewDidChangeVisibleRegion:(MKMapView *)mapView {
    if (_moving) {
        [self sendCamera:1 gesture:NO];
    }
}

- (void)mapView:(MKMapView *)mapView regionDidChangeAnimated:(BOOL)animated {
    if (_moving && _quiet == 0) {
        _moving = NO;
        [self sendCamera:2 gesture:NO];
    }
    if (_quiet == 0 && (!isnan(_minZoom) || !isnan(_maxZoom))) {
        [self limitZoom];
    }
}

// From iOS 16 a configuration per type, which carries the traffic and the points of interest where the type has
// them, and the map's own type and properties before it
- (void)configure {
    MKPointOfInterestFilter *filter = _hidesPointsOfInterest
            ? MKPointOfInterestFilter.filterExcludingAllCategories : nil;
    if (@available(iOS 16.0, *)) {
        if (_type == 1) {
            self.preferredConfiguration = [[MKImageryMapConfiguration alloc] init];
        } else if (_type == 2) {
            MKHybridMapConfiguration *hybrid = [[MKHybridMapConfiguration alloc] init];
            hybrid.showsTraffic = _traffic;
            hybrid.pointOfInterestFilter = filter;
            self.preferredConfiguration = hybrid;
        } else {
            MKStandardMapConfiguration *standard = [[MKStandardMapConfiguration alloc] init];
            standard.showsTraffic = _traffic;
            standard.pointOfInterestFilter = filter;
            self.preferredConfiguration = standard;
        }
    } else {
        self.mapType = _type == 1 ? MKMapTypeSatellite : _type == 2 ? MKMapTypeHybrid : MKMapTypeStandard;
        self.showsTraffic = _traffic;
        self.pointOfInterestFilter = filter;
    }
}

- (void)showType:(int)type {
    _type = type;
    [self configure];
}

- (void)showTraffic:(BOOL)shown {
    _traffic = shown;
    [self configure];
}

- (void)showPointsOfInterest:(BOOL)shown {
    _hidesPointsOfInterest = !shown;
    [self configure];
}

- (void)limitZoomFrom:(double)min to:(double)max {
    _minZoom = min;
    _maxZoom = max;
    [self limitZoom];
}

// MapKit limits the camera's distance [m], which goes with 2^-zoom at one latitude and view size, so the zoom
// levels convert at the current camera, again at each idle. Nothing while a move waits for a size
- (void)limitZoom {
    CGSize size = self.bounds.size;
    if (_pending || size.width <= 0 || size.height <= 0) {
        return;
    }
    double zoom = [self currentZoom];
    CLLocationDistance distance = self.camera.centerCoordinateDistance;
    CLLocationDistance nearest = isnan(_maxZoom) ? MKMapCameraZoomDefault : distance * pow(2, zoom - _maxZoom);
    CLLocationDistance farthest = isnan(_minZoom) ? MKMapCameraZoomDefault : distance * pow(2, zoom - _minZoom);
    MKMapCameraZoomRange *range = self.cameraZoomRange;
    if (fabs(range.minCenterCoordinateDistance - nearest) <= 1e-3 * fabs(nearest)
            && fabs(range.maxCenterCoordinateDistance - farthest) <= 1e-3 * fabs(farthest)) {
        return;
    }
    [self setCameraZoomRange:[[MKMapCameraZoomRange alloc] initWithMinCenterCoordinateDistance:nearest
                                                          maxCenterCoordinateDistance:farthest] animated:NO];
}

// The zoom as a map rect: a point spans 2^(20 - zoom) map points, since the world's 2^28 map points are 256 points
// at zoom 0. MapKit only rotates and tilts a camera, so a flat camera takes the rect first and the heading [deg] and
// pitch [deg] go on a copy of it
- (void)moveToCenter:(CLLocationCoordinate2D)center zoom:(double)zoom heading:(double)heading pitch:(double)pitch
            animated:(BOOL)animated {
    CGSize size = self.bounds.size;
    if (size.width <= 0 || size.height <= 0) {
        _pending = YES;
        _center = center;
        _zoom = zoom;
        _heading = heading;
        _pitch = pitch;
        return;
    }
    _pending = NO;
    double mapPointsPerPoint = pow(2, 20 - zoom);
    MKMapPoint centerPoint = MKMapPointForCoordinate(center);
    MKMapRect rect = MKMapRectMake(centerPoint.x - size.width * mapPointsPerPoint / 2,
            centerPoint.y - size.height * mapPointsPerPoint / 2, size.width * mapPointsPerPoint,
            size.height * mapPointsPerPoint);
    MKMapCamera *from = [self.camera copy];
    MKMapCamera *flat = [from copy];
    flat.heading = 0;
    flat.pitch = 0;
    _quiet++;
    [self setCamera:flat animated:NO];
    [self setVisibleMapRect:rect animated:NO];
    MKMapCamera *camera = [self.camera copy];
    camera.heading = heading;
    camera.pitch = pitch;
    if (animated) {
        [self setCamera:from animated:NO];
    }
    _quiet--;
    [self setCamera:camera animated:animated];
}

- (void)layoutSubviews {
    [super layoutSubviews];
    if (_pending) {
        [self moveToCenter:_center zoom:_zoom heading:_heading pitch:_pitch animated:NO];
    }
}

@end

// MapView.create0 in the image calls this from any thread: the id of a new map, dark for 1, that calls back with
// handle. Closing it drops the delegate and the presses before the view goes and ends with the unregister of handle
int mobilefx_maps_create(void *handle, int dark) {
    return mobile_platform_native_view_add(^UIView *{
        MKMapView *view = [[MobilefxMapView alloc] initWithHandle:handle];
        view.overrideUserInterfaceStyle = dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
        return view;
    }, ^(UIView *view) {
        ((MKMapView *) view).delegate = nil;
        [(MobilefxMapView *) view close];
        // A close from inside one of the delegate's callbacks returns into it, so the view lives until the next turn
        dispatch_async(dispatch_get_main_queue(), ^{
            (void) view;
        });
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            mobilefx_maps_on_unregister(thread, handle);
        }
    });
}

// MapView.moveCamera0 in the image calls this from any thread, after the add's block, animated for a duration [ms]
// above 0 in MapKit's own time, nothing once the map is closed
void mobilefx_maps_move_camera(int viewId, double latitudeDeg, double longitudeDeg, double zoom, double bearingDeg,
        double tiltDeg, int durationMs) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map moveToCenter:CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg) zoom:zoom heading:bearingDeg
                    pitch:tiltDeg animated:durationMs > 0];
    });
}

// MapView.setType0 in the image calls this from any thread: 1 satellite, 2 hybrid, else standard, terrain too
void mobilefx_maps_set_type(int viewId, int type) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map showType:type];
    });
}

// MapView.setDark0 in the image calls this from any thread: 1 dark, else light
void mobilefx_maps_set_dark(int viewId, int dark) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.overrideUserInterfaceStyle = dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
    });
}

// MapView.setPadding0 in the image calls this from any thread: the map's legal label and compass inside the insets
// [pt] from its edges, which replace its safe area
void mobilefx_maps_set_padding(int viewId, double top, double right, double bottom, double left) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.insetsLayoutMarginsFromSafeArea = NO;
        map.layoutMargins = UIEdgeInsetsMake(top, left, bottom, right);
    });
}

// MapView.showUserLocation0 in the image calls this from any thread: MapKit's dot for 1 once the location is
// permitted, none for 0
void mobilefx_maps_show_user_location(int viewId, int shown) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.showsUserLocation = shown != 0;
    });
}

// MapView.setOption0 in the image calls this from any thread: 0 compass, 1 buildings, 2 traffic, 3 points of
// interest, 4 scroll, 5 zoom, 6 rotate and 7 pitch gestures, on for 1
void mobilefx_maps_set_option(int viewId, int option, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        BOOL shown = on != 0;
        switch (option) {
            case 0: map.showsCompass = shown; break;
            case 1: map.showsBuildings = shown; break;
            case 2: [map showTraffic:shown]; break;
            case 3: [map showPointsOfInterest:shown]; break;
            case 4: map.scrollEnabled = shown; break;
            case 5: map.zoomEnabled = shown; break;
            case 6: map.rotateEnabled = shown; break;
            case 7: map.pitchEnabled = shown; break;
            default: break;
        }
    });
}

// MapView.setZoomRange0 in the image calls this from any thread: the zoom levels the camera stays in, NaN for
// MapKit's own
void mobilefx_maps_set_zoom_range(int viewId, double min, double max) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map limitZoomFrom:min to:max];
    });
}

// MapView.setCameraBounds0 in the image calls this from any thread: the region [deg] the camera's center stays in,
// east of west across the 180th meridian, anywhere for NaN
void mobilefx_maps_set_camera_bounds(int viewId, double south, double west, double north, double east) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        if (isnan(south)) {
            [map setCameraBoundary:nil animated:NO];
            return;
        }
        double width = east >= west ? east - west : east + 360 - west;
        double longitude = west + width / 2 > 180 ? west + width / 2 - 360 : west + width / 2;
        MKCoordinateRegion region = MKCoordinateRegionMake(CLLocationCoordinate2DMake((south + north) / 2, longitude),
                MKCoordinateSpanMake(north - south, width));
        [map setCameraBoundary:[[MKMapCameraBoundary alloc] initWithCoordinateRegion:region] animated:NO];
    });
}

// MapView.setDescription0 in the image calls this from any thread: the map's label for VoiceOver, none for empty
void mobilefx_maps_set_description(int viewId, const char *text) {
    NSString *label = text == NULL ? nil : [NSString stringWithUTF8String:text];
    dispatch_async(dispatch_get_main_queue(), ^{
        UIView *map = mobile_platform_native_view_get(viewId);
        map.accessibilityLabel = label.length > 0 ? label : nil;
    });
}
