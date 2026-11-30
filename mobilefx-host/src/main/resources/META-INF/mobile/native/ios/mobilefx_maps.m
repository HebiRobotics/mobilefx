// iOS natives of MapView, linked into the image: MapKit's map, light or dark as the app's theme, whatever its
// window or the phone show.

#import <UIKit/UIKit.h>
#import <MapKit/MapKit.h>
#include "mobile_platform.h"

// Entry points of the image, which mobilefx_maps_create hands over
typedef void (*OnCamera)(void *thread, void *handle, int type, double latitude, double longitude, double zoom,
        double bearing, double tilt, int gesture, int64_t sequence, const double *corners, int count);
typedef void (*OnPress)(void *thread, void *handle, int type, double latitude, double longitude);
typedef void (*OnUnregister)(void *thread, void *handle);
typedef void (*OnQuery)(void *thread, void *handle, int64_t request, const double *values, int count);
typedef void (*OnSnapshot)(void *thread, void *handle, int64_t request, const void *pixels, int width, int height);
typedef void (*OnMarker)(void *thread, void *handle, int type, int marker, double latitude, double longitude);

// Code addresses in the image, valid for the process, so keeping them past the return is no pointer the caller owns
static OnCamera onCamera;
static OnPress onPress;
static OnUnregister onUnregister;
static OnQuery onQuery;
static OnSnapshot onSnapshot;
static OnMarker onMarker;

// A marker of the map: its id, its index in the markers, the first lowest, the icon of the id or 0 for MapKit's pin,
// the anchor in fractions of the icon, and whether it drags and is hidden, which takes it off the map
@interface MobilefxMarker : MKPointAnnotation
@property (nonatomic) int marker;
@property (nonatomic) int order;
@property (nonatomic) int icon;
@property (nonatomic) CGPoint anchor;
@property (nonatomic) BOOL draggable;
@property (nonatomic) BOOL hidden;
@end

@implementation MobilefxMarker
@end

// A shape of the map: its kind, 0 polyline, 1 polygon, 2 circle, its overlay, nil before its points, and its style
// once set, colors as 0xAARRGGBB, alpha 0 for none, and the stroke's width [pt]
@interface MobilefxShape : NSObject
@property (nonatomic) int kind;
@property (nonatomic, strong) id<MKOverlay> overlay;
@property (nonatomic) BOOL styled;
@property (nonatomic) int stroke;
@property (nonatomic) double strokeWidth;
@property (nonatomic) int fill;
@end

@implementation MobilefxShape
@end

// Main thread only: MapKit's map with a camera in Google's zoom levels, kept until its first layout gives it a size.
// Its own delegate, which reads the camera back into the image with handle: one move started, moves per frame and
// one idle per change of the region. Its taps and long presses go to the image until the close
@interface MobilefxMapView : MKMapView <MKMapViewDelegate>
- (instancetype)initWithHandle:(void *)handle;
- (void)close;
- (void)moveToCenter:(CLLocationCoordinate2D)center zoom:(double)zoom heading:(double)heading pitch:(double)pitch
            animated:(BOOL)animated sequence:(int64_t)sequence;
- (void)showType:(int)type;
- (void)showTraffic:(BOOL)shown;
- (void)showPointsOfInterest:(BOOL)shown;
- (void)limitZoomFrom:(double)min to:(double)max;
// the queries, answered through onQuery and onSnapshot until the close
- (void)sendVisibleRegion:(int64_t)request;
- (void)sendPointOf:(CLLocationCoordinate2D)position request:(int64_t)request;
- (void)sendPositionAt:(CGPoint)point request:(int64_t)request;
- (void)sendSnapshot:(int64_t)request;
// the markers in their order, the first lowest, and their icons, whose clicks and drags go through
// onMarker until the close
- (void)addMarker:(int)marker at:(CLLocationCoordinate2D)position index:(int)index;
- (void)removeMarker:(int)marker;
- (void)selectMarker:(int)marker;
- (void)setMarker:(int)marker property:(int)property a:(double)a b:(double)b;
- (void)setMarker:(int)marker property:(int)property text:(NSString *)text;
- (void)addIcon:(int)icon image:(UIImage *)image;
- (void)removeIcon:(int)icon;
// the shapes, drawn above the roads in their order, the first lowest
- (void)addShape:(int)shape kind:(int)kind at:(int)index;
- (void)removeShape:(int)shape;
- (void)setShape:(int)shape points:(NSData *)latLon ringSizes:(NSData *)ringSizes;
- (void)setShape:(int)shape center:(CLLocationCoordinate2D)center radius:(double)radius;
- (void)setShape:(int)shape stroke:(int)stroke width:(double)width fill:(int)fill;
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

// By the touch's point in the visible annotations' frames, which catches the presses touch.view missed on iOS 27, and
// by the accessible views over the map it lands in, such as the compass
- (BOOL)gestureRecognizer:(UIGestureRecognizer *)recognizer shouldReceiveTouch:(UITouch *)touch {
    MKMapView *map = (MKMapView *) recognizer.view;
    for (UIView *view = touch.view; view != nil && view != map; view = view.superview) {
        if (view.isAccessibilityElement) {
            return NO;
        }
    }
    CGPoint point = [touch locationInView:map];
    for (id<MKAnnotation> annotation in [map annotationsInMapRect:map.visibleMapRect]) {
        MKAnnotationView *view = [map viewForAnnotation:annotation];
        if (view != nil && !view.hidden && CGRectContainsPoint([view convertRect:view.bounds toView:map], point)) {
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

// The target of a marker drag's display link, which the link holds strongly, while its tick holds the map weakly
@interface MobilefxFrames : NSObject
@property (nonatomic, copy) void (^tick)(CADisplayLink *link);
@end

@implementation MobilefxFrames

- (void)ticked:(CADisplayLink *)link {
    self.tick(link);
}

@end

@implementation MobilefxMapView {
    void *_handle;
    BOOL _closed;
    MobilefxPressDelegate *_presses; // the recognizers' delegate is weak
    BOOL _pending;
    CLLocationCoordinate2D _center;
    double _zoom;
    double _heading;
    double _pitch;
    int64_t _pendingSequence; // the sequence of the move that waits for a size
    int64_t _sequence; // the sequence of the last move applied, 0 before any
    int _quiet; // inside the steps of a move, whose region changes are not the camera's
    BOOL _moving; // between a move started and its idle
    BOOL _dragging; // a marker between its drag's start and end, whose touch is no press of the map's
    CADisplayLink *_dragFrames; // the dragged marker's position per frame, nil without a drag
    MobilefxMarker *_dragged; // the dragged marker, nil without a drag
    CLLocationCoordinate2D _dragAt; // the dragged marker's position last sent
    BOOL _selecting; // a selection from the app, whose didSelect is no click
    BOOL _reshowing; // a selected marker taken off the map and back, whose deselection is none
    int _type; // 0 standard, 1 imagery, 2 hybrid, else standard
    BOOL _traffic;
    BOOL _hidesPointsOfInterest;
    double _minZoom; // NaN for MapKit's own
    double _maxZoom;
    NSMutableDictionary<NSNumber *, MobilefxMarker *> *_markers;
    NSMutableArray<NSNumber *> *_markerOrder; // the markers' ids, the first lowest
    NSMutableDictionary<NSNumber *, UIImage *> *_icons;
    NSMutableArray<NSNumber *> *_shapeOrder; // the shapes' ids, the first lowest
    NSMutableDictionary<NSNumber *, MobilefxShape *> *_shapes;
}

- (instancetype)initWithHandle:(void *)handle {
    self = [super initWithFrame:CGRectZero];
    if (self) {
        _handle = handle;
        _minZoom = NAN;
        _maxZoom = NAN;
        _markers = [NSMutableDictionary dictionary];
        _markerOrder = [NSMutableArray array];
        _icons = [NSMutableDictionary dictionary];
        _shapeOrder = [NSMutableArray array];
        _shapes = [NSMutableDictionary dictionary];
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
        [tap requireGestureRecognizerToFail:press];
    }
    return self;
}

- (void)close {
    _closed = YES;
    [_dragFrames invalidate];
    _dragFrames = nil;
    _dragged = nil;
    [_shapeOrder removeAllObjects];
    [_shapes removeAllObjects];
}

- (void)tapped:(UITapGestureRecognizer *)recognizer {
    if (recognizer.state == UIGestureRecognizerStateEnded && !_dragging) {
        [self sendPress:0 at:[recognizer locationInView:self]];
    }
}

- (void)pressed:(UILongPressGestureRecognizer *)recognizer {
    if (recognizer.state == UIGestureRecognizerStateBegan && !_dragging) {
        [self sendPress:1 at:[recognizer locationInView:self]];
    }
}

// 0 clicked, 1 long pressed. Nothing beside the map or once closed
- (void)sendPress:(int)type at:(CGPoint)point {
    if (_closed) {
        return;
    }
    CLLocationCoordinate2D coordinate = [self convertPoint:point toCoordinateFromView:self];
    if (!CLLocationCoordinate2DIsValid(coordinate)) {
        return;
    }
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onPress(thread, _handle, type, coordinate.latitude, coordinate.longitude);
    }
}

// The center of the area inside the padding, where Google's camera target sits
- (CGPoint)paddedCenter {
    CGRect padded = UIEdgeInsetsInsetRect(self.bounds, self.layoutMargins);
    return CGPointMake(CGRectGetMidX(padded), CGRectGetMidY(padded));
}

// The camera's zoom as Google's: from the meters per point across the target, which the heading does not change,
// as 156543.03392 * cos(latitude) [m] per point at zoom 0
- (double)currentZoom {
    CGPoint center = [self paddedCenter];
    CLLocationCoordinate2D left = [self convertPoint:center toCoordinateFromView:self];
    CLLocationCoordinate2D right = [self convertPoint:CGPointMake(center.x + 100, center.y) toCoordinateFromView:self];
    double metersPerPoint = MKMetersBetweenMapPoints(MKMapPointForCoordinate(left), MKMapPointForCoordinate(right)) / 100;
    return log2(156543.03392 * cos(left.latitude * M_PI / 180) / metersPerPoint);
}

// The corners of the area inside the padding, as Google's, through the camera's heading and pitch: near left, near
// right, far left and far right as x [pt], y [pt], latitude and longitude [deg]. Whether each corner shows the map
- (BOOL)paddedCorners:(double *)values {
    CGRect padded = UIEdgeInsetsInsetRect(self.bounds, self.layoutMargins);
    CGFloat left = CGRectGetMinX(padded), right = CGRectGetMaxX(padded);
    CGFloat top = CGRectGetMinY(padded), bottom = CGRectGetMaxY(padded);
    CGPoint points[4] = {CGPointMake(left, bottom), CGPointMake(right, bottom), CGPointMake(left, top),
            CGPointMake(right, top)};
    for (int i = 0; i < 4; i++) {
        CLLocationCoordinate2D corner = [self convertPoint:points[i] toCoordinateFromView:self];
        if (!CLLocationCoordinate2DIsValid(corner)) {
            return NO;
        }
        values[4 * i] = points[i].x;
        values[4 * i + 1] = points[i].y;
        values[4 * i + 2] = corner.latitude;
        values[4 * i + 3] = corner.longitude;
    }
    return YES;
}

// The camera as Google's with the sequence of the last move applied and the padded corners, none where one shows no
// map: 0 move started, 1 move, 2 idle, 3 a move applied. Nothing while a move waits for a size, while the target shows
// no map or once closed
- (void)sendCamera:(int)type gesture:(BOOL)gesture {
    CGSize size = self.bounds.size;
    if (_closed || _pending || _quiet > 0 || size.width <= 0 || size.height <= 0) {
        return;
    }
    MKMapCamera *camera = self.camera;
    CLLocationCoordinate2D target = [self convertPoint:[self paddedCenter] toCoordinateFromView:self];
    double zoom = [self currentZoom];
    if (!CLLocationCoordinate2DIsValid(target) || !isfinite(zoom) || !isfinite(camera.heading)
            || !isfinite(camera.pitch)) {
        return;
    }
    double corners[16];
    BOOL valid = [self paddedCorners:corners];
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onCamera(thread, _handle, type, target.latitude, target.longitude, zoom, camera.heading,
                camera.pitch, gesture ? 1 : 0, _sequence, valid ? corners : NULL, valid ? 16 : 0);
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
// at zoom 0, over the area inside the padding, which MapKit fits the rect into. MapKit only rotates and tilts a
// camera, so a flat camera takes the rect first, the heading [deg] and pitch [deg] go on a copy of it, and the copy
// shifts by the target's offset from the padded center, about which the camera did not turn. The applied move's
// sequence goes out with the camera read back right after
- (void)moveToCenter:(CLLocationCoordinate2D)center zoom:(double)zoom heading:(double)heading pitch:(double)pitch
            animated:(BOOL)animated sequence:(int64_t)sequence {
    CGSize size = self.bounds.size;
    if (size.width <= 0 || size.height <= 0) {
        _pending = YES;
        _center = center;
        _zoom = zoom;
        _heading = heading;
        _pitch = pitch;
        _pendingSequence = sequence;
        return;
    }
    _pending = NO;
    _sequence = sequence;
    CGSize padded = UIEdgeInsetsInsetRect(self.bounds, self.layoutMargins).size;
    if (padded.width <= 0 || padded.height <= 0) {
        padded = size;
    }
    double mapPointsPerPoint = pow(2, 20 - zoom);
    MKMapPoint centerPoint = MKMapPointForCoordinate(center);
    MKMapRect rect = MKMapRectMake(centerPoint.x - padded.width * mapPointsPerPoint / 2,
            centerPoint.y - padded.height * mapPointsPerPoint / 2, padded.width * mapPointsPerPoint,
            padded.height * mapPointsPerPoint);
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
    [self setCamera:camera animated:NO];
    CGPoint at = [self convertCoordinate:center toPointToView:self];
    CGPoint target = [self paddedCenter];
    CGPoint middle = [self convertCoordinate:camera.centerCoordinate toPointToView:self];
    camera.centerCoordinate = [self convertPoint:CGPointMake(middle.x + at.x - target.x, middle.y + at.y - target.y)
                                toCoordinateFromView:self];
    if (animated) {
        [self setCamera:from animated:NO];
    }
    _quiet--;
    [self setCamera:camera animated:animated];
    [self sendCamera:3 gesture:NO];
}

- (void)layoutSubviews {
    [super layoutSubviews];
    if (_pending) {
        [self moveToCenter:_center zoom:_zoom heading:_heading pitch:_pitch animated:NO sequence:_pendingSequence];
    }
}

// ================== QUERIES ==================

// The numbers that answer the request, none for count 0. Nothing once closed
- (void)sendAnswer:(int64_t)request values:(const double *)values count:(int)count {
    if (_closed) {
        return;
    }
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onQuery(thread, _handle, request, values, count);
    }
}

// Whether the map has its size and its camera, which a move waits for
- (BOOL)hasSize {
    CGSize size = self.bounds.size;
    return !_pending && size.width > 0 && size.height > 0;
}

// The points of the map in the corners of the area inside the padding, as Google's, through the camera's heading and
// pitch: near left, near right, far left and far right as latitude and longitude [deg]. None without a size or where a
// corner shows no map
- (void)sendVisibleRegion:(int64_t)request {
    if (![self hasSize]) {
        [self sendAnswer:request values:NULL count:0];
        return;
    }
    double corners[16];
    if (![self paddedCorners:corners]) {
        [self sendAnswer:request values:NULL count:0];
        return;
    }
    double values[8];
    for (int i = 0; i < 4; i++) {
        values[2 * i] = corners[4 * i + 2];
        values[2 * i + 1] = corners[4 * i + 3];
    }
    [self sendAnswer:request values:values count:8];
}

// The point [pt] that shows the position [deg]. None without a size
- (void)sendPointOf:(CLLocationCoordinate2D)position request:(int64_t)request {
    if (![self hasSize]) {
        [self sendAnswer:request values:NULL count:0];
        return;
    }
    CGPoint point = [self convertCoordinate:position toPointToView:self];
    double values[2] = {point.x, point.y};
    [self sendAnswer:request values:values count:2];
}

// The position [deg] at the point [pt]. None without a size or where the point shows no map
- (void)sendPositionAt:(CGPoint)point request:(int64_t)request {
    CLLocationCoordinate2D position = [self hasSize] ? [self convertPoint:point toCoordinateFromView:self]
            : kCLLocationCoordinate2DInvalid;
    if (!CLLocationCoordinate2DIsValid(position)) {
        [self sendAnswer:request values:NULL count:0];
        return;
    }
    double values[2] = {position.latitude, position.longitude};
    [self sendAnswer:request values:values count:2];
}

// MKMapSnapshotter's image of the map's camera, size, look and configuration at the screen's scale, which draws no
// annotations and overlays. None without a size or when the snapshot fails
- (void)sendSnapshot:(int64_t)request {
    if (![self hasSize]) {
        [self sendImage:nil request:request];
        return;
    }
    MKMapSnapshotOptions *options = [[MKMapSnapshotOptions alloc] init];
    options.camera = [self.camera copy];
    options.size = self.bounds.size;
    options.traitCollection = self.traitCollection; // the look and the screen's scale
    if (@available(iOS 17.0, *)) {
        options.preferredConfiguration = self.preferredConfiguration;
    } else {
        options.mapType = _type == 1 ? MKMapTypeSatellite : _type == 2 ? MKMapTypeHybrid : MKMapTypeStandard;
        options.showsBuildings = self.showsBuildings;
        options.pointOfInterestFilter = _hidesPointsOfInterest
                ? MKPointOfInterestFilter.filterExcludingAllCategories : nil;
    }
    MKMapSnapshotter *snapshotter = [[MKMapSnapshotter alloc] initWithOptions:options];
    [snapshotter startWithCompletionHandler:^(MKMapSnapshot *snapshot, NSError *error) {
        (void) snapshotter; // kept until it finished
        [self sendImage:snapshot.image request:request];
    }];
}

// The image's pixels as premultiplied BGRA, freed once the image copied them. None for nil. Nothing once closed
- (void)sendImage:(UIImage *)image request:(int64_t)request {
    if (_closed) {
        return;
    }
    void *thread = mobile_platform_thread();
    if (thread == NULL) {
        return;
    }
    CGImageRef pixelImage = image.CGImage;
    size_t width = pixelImage == NULL ? 0 : CGImageGetWidth(pixelImage);
    size_t height = pixelImage == NULL ? 0 : CGImageGetHeight(pixelImage);
    void *pixels = width == 0 || height == 0 ? NULL : malloc(width * height * 4);
    CGContextRef context = NULL;
    if (pixels != NULL) {
        CGColorSpaceRef space = CGColorSpaceCreateDeviceRGB();
        context = CGBitmapContextCreate(pixels, width, height, 8, width * 4, space,
                kCGImageAlphaPremultipliedFirst | kCGBitmapByteOrder32Little);
        CGColorSpaceRelease(space);
    }
    if (context == NULL) {
        free(pixels);
        onSnapshot(thread, _handle, request, NULL, 0, 0);
        return;
    }
    CGContextDrawImage(context, CGRectMake(0, 0, width, height), pixelImage);
    CGContextRelease(context);
    onSnapshot(thread, _handle, request, pixels, (int) width, (int) height);
    free(pixels);
}

// ================== MARKERS ==================

// A new marker at the position [deg] and the index of the markers as Google's default: MapKit's pin anchored at its
// bottom center, shown
- (void)addMarker:(int)marker at:(CLLocationCoordinate2D)position index:(int)index {
    [self removeMarker:marker];
    MobilefxMarker *annotation = [[MobilefxMarker alloc] init];
    annotation.marker = marker;
    annotation.coordinate = position;
    annotation.anchor = CGPointMake(0.5, 1.0);
    _markers[@(marker)] = annotation;
    [_markerOrder insertObject:@(marker) atIndex:MIN((NSUInteger) MAX(index, 0), _markerOrder.count)];
    [self orderMarkers];
    [self addAnnotation:annotation];
}

- (void)removeMarker:(int)marker {
    MobilefxMarker *annotation = _markers[@(marker)];
    if (annotation != nil) {
        [self endDragOf:annotation left:YES];
        [_markers removeObjectForKey:@(marker)];
        [_markerOrder removeObject:@(marker)];
        [self removeAnnotation:annotation];
        [self orderMarkers];
    }
}

// The z-priority of each marker's view as its position, after an add or remove
- (void)orderMarkers {
    for (NSUInteger i = 0; i < _markerOrder.count; i++) {
        MobilefxMarker *annotation = _markers[_markerOrder[i]];
        annotation.order = (int) i;
        [self viewForAnnotation:annotation].zPriority = i;
    }
}

// The marker's annotation selected with its callout open, which MapKit skips for one without a view, or for 0 none
- (void)selectMarker:(int)marker {
    if (marker == 0) {
        for (id<MKAnnotation> annotation in self.selectedAnnotations) {
            if ([annotation isKindOfClass:[MobilefxMarker class]]) {
                [self deselectAnnotation:annotation animated:YES];
            }
        }
        return;
    }
    MobilefxMarker *annotation = _markers[@(marker)];
    if (annotation != nil && !annotation.hidden) {
        _selecting = YES;
        [self selectAnnotation:annotation animated:YES];
        _selecting = NO;
    }
}

// 0 position [deg] and 1 anchor in a and b, 2 draggable and 3 visible for a not 0, 4 the icon of the id a, MapKit's
// pin for 0. Both change the marker's view in place, only a change between pin and icon needs another view
- (void)setMarker:(int)marker property:(int)property a:(double)a b:(double)b {
    MobilefxMarker *annotation = _markers[@(marker)];
    if (annotation == nil) {
        return;
    }
    switch (property) {
        case 0: annotation.coordinate = CLLocationCoordinate2DMake(a, b); return;
        case 1: annotation.anchor = CGPointMake(a, b); break;
        case 2: annotation.draggable = a != 0; break;
        case 3: annotation.hidden = a == 0; [self hide:annotation]; return;
        case 4: annotation.icon = (int) a; break;
        default: return;
    }
    MKAnnotationView *view = [self viewForAnnotation:annotation];
    if (property == 4 && view != nil) {
        UIImage *image = annotation.icon == 0 ? nil : _icons[@(annotation.icon)];
        if ((image == nil) != [view isKindOfClass:[MKMarkerAnnotationView class]]) {
            [self reshow:annotation];
            return;
        }
        if (image != nil) {
            view.image = image;
        }
    }
    if (view != nil) {
        [self dress:view as:annotation];
    }
}

// 5 title, whose label VoiceOver reads too, and 6 snippet, both in the callout, nil for none
- (void)setMarker:(int)marker property:(int)property text:(NSString *)text {
    MobilefxMarker *annotation = _markers[@(marker)];
    if (annotation == nil) {
        return;
    }
    if (property == 5) {
        annotation.title = text;
        [self viewForAnnotation:annotation].accessibilityLabel = text;
    } else if (property == 6) {
        annotation.subtitle = text;
    }
}

- (void)addIcon:(int)icon image:(UIImage *)image {
    _icons[@(icon)] = image;
}

- (void)removeIcon:(int)icon {
    [_icons removeObjectForKey:@(icon)];
}

// The marker's view hidden or shown, which ends its drag and deselects it once when hidden
- (void)hide:(MobilefxMarker *)annotation {
    [self viewForAnnotation:annotation].hidden = annotation.hidden;
    if (annotation.hidden) {
        [self endDragOf:annotation left:YES];
        [self deselectAnnotation:annotation animated:NO];
    }
}

// The marker off the map and back for a view of the other kind, which ends its drag. A selected one stays selected
- (void)reshow:(MobilefxMarker *)annotation {
    BOOL selected = [self.selectedAnnotations containsObject:annotation];
    _reshowing = selected;
    [self endDragOf:annotation left:YES];
    [self removeAnnotation:annotation];
    [self addAnnotation:annotation];
    if (selected) {
        _selecting = YES;
        [self selectAnnotation:annotation animated:NO];
        _selecting = NO;
    }
    _reshowing = NO;
}

// The callout, drag and label of the marker on its view, and an icon's anchor as the offset of its center [pt]
- (void)dress:(MKAnnotationView *)view as:(MobilefxMarker *)annotation {
    view.canShowCallout = YES;
    view.draggable = annotation.draggable;
    view.zPriority = annotation.order;
    view.accessibilityLabel = annotation.title;
    if (![view isKindOfClass:[MKMarkerAnnotationView class]]) {
        CGSize size = view.image.size;
        view.centerOffset = CGPointMake((0.5 - annotation.anchor.x) * size.width,
                (0.5 - annotation.anchor.y) * size.height);
    }
}

// MapKit's pin for a marker without an icon, its image for one with, MapKit's own for the user's location
- (MKAnnotationView *)mapView:(MKMapView *)mapView viewForAnnotation:(id<MKAnnotation>)annotation {
    if (![annotation isKindOfClass:[MobilefxMarker class]]) {
        return nil;
    }
    MobilefxMarker *marker = (MobilefxMarker *) annotation;
    UIImage *image = marker.icon == 0 ? nil : _icons[@(marker.icon)];
    NSString *identifier = image == nil ? @"pin" : @"icon";
    MKAnnotationView *view = [mapView dequeueReusableAnnotationViewWithIdentifier:identifier];
    if (view == nil) {
        view = image == nil
                ? [[MKMarkerAnnotationView alloc] initWithAnnotation:annotation reuseIdentifier:identifier]
                : [[MKAnnotationView alloc] initWithAnnotation:annotation reuseIdentifier:identifier];
    } else {
        view.annotation = annotation;
    }
    if (image != nil) {
        view.image = image;
    }
    view.hidden = marker.hidden;
    [self dress:view as:marker];
    return view;
}

// A click, which opens the callout too, but not a selection from the app
- (void)mapView:(MKMapView *)mapView didSelectAnnotationView:(MKAnnotationView *)view {
    if (!_selecting) {
        [self sendMarker:0 of:view.annotation];
    }
}

// A deselection by the user, another selection or the app, whose callout closes, but not a marker's new view
- (void)mapView:(MKMapView *)mapView didDeselectAnnotationView:(MKAnnotationView *)view {
    if (!_reshowing) {
        [self sendMarker:4 of:view.annotation];
    }
}

// The drag as MapKit's states: started, ended or canceled, which MapKit needs set back to none. A plain view goes on
// to dragging itself, as MapKit's pin does. The drags per frame come from the view's position, as MapKit's single
// dragging state only moves the marker on the drop
- (void)mapView:(MKMapView *)mapView annotationView:(MKAnnotationView *)view
        didChangeDragState:(MKAnnotationViewDragState)newState fromOldState:(MKAnnotationViewDragState)oldState {
    switch (newState) {
        case MKAnnotationViewDragStateStarting:
            if (![view isKindOfClass:[MKMarkerAnnotationView class]]) {
                view.dragState = MKAnnotationViewDragStateDragging;
            }
            _dragging = YES;
            _dragged = (MobilefxMarker *) view.annotation;
            [self sendMarker:1 of:view.annotation];
            [self followDragOf:view];
            break;
        case MKAnnotationViewDragStateEnding:
        case MKAnnotationViewDragStateCanceling:
            view.dragState = MKAnnotationViewDragStateNone;
            [self endDragOf:view.annotation left:NO];
            break;
        default:
            break;
    }
}

// The drag of the marker ended, once, by MapKit's drop or by the marker leaving the map, for which MapKit may end none
// and which keeps the position last sent
- (void)endDragOf:(id<MKAnnotation>)annotation left:(BOOL)left {
    if (!_dragging || annotation != _dragged) {
        return;
    }
    _dragging = NO;
    [_dragFrames invalidate];
    _dragFrames = nil;
    _dragged = nil;
    if (left) {
        ((MobilefxMarker *) annotation).coordinate = _dragAt;
    }
    [self sendMarker:3 of:annotation];
}

// A drag each frame the view's anchor moved, from a display link on the main run loop until the drag's end or the
// close. The link holds neither the map nor the view, and stops itself once the map is gone
- (void)followDragOf:(MKAnnotationView *)view {
    [_dragFrames invalidate];
    _dragAt = [self anchorOf:view];
    MobilefxFrames *frames = [[MobilefxFrames alloc] init];
    __weak MobilefxMapView *weakSelf = self;
    __weak MKAnnotationView *weakView = view;
    frames.tick = ^(CADisplayLink *link) {
        MobilefxMapView *map = weakSelf;
        if (map == nil) {
            [link invalidate];
        } else {
            [map sendDragOf:weakView];
        }
    };
    _dragFrames = [CADisplayLink displayLinkWithTarget:frames selector:@selector(ticked:)];
    [_dragFrames addToRunLoop:[NSRunLoop mainRunLoop] forMode:NSRunLoopCommonModes];
}

// Nothing for a view no longer dragging the dragged marker, as a reused one
- (void)sendDragOf:(MKAnnotationView *)view {
    if (view == nil || view.superview == nil || view.dragState == MKAnnotationViewDragStateNone
            || view.annotation != _dragged) {
        return;
    }
    CLLocationCoordinate2D position = [self anchorOf:view];
    if (!CLLocationCoordinate2DIsValid(position)) {
        return;
    }
    if (position.latitude != _dragAt.latitude || position.longitude != _dragAt.longitude) {
        _dragAt = position;
        [self sendMarker:2 of:view.annotation at:position];
    }
}

// The position under the view's anchor, which sits centerOffset away from its center
- (CLLocationCoordinate2D)anchorOf:(MKAnnotationView *)view {
    CGPoint point = CGPointMake(view.center.x - view.centerOffset.x, view.center.y - view.centerOffset.y);
    return [self convertPoint:point toCoordinateFromView:view.superview];
}

// 0 clicked, 1 drag started, 3 drag ended, 4 deselected at the marker's position [deg]
- (void)sendMarker:(int)type of:(id<MKAnnotation>)annotation {
    [self sendMarker:type of:annotation at:annotation.coordinate];
}

// The marker event of the type at the position, 2 for a drag. Nothing for the user's location, a removed marker or
// once closed
- (void)sendMarker:(int)type of:(id<MKAnnotation>)annotation at:(CLLocationCoordinate2D)position {
    if (_closed || ![annotation isKindOfClass:[MobilefxMarker class]]) {
        return;
    }
    MobilefxMarker *marker = (MobilefxMarker *) annotation;
    if (_markers[@(marker.marker)] != marker) {
        return;
    }
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onMarker(thread, _handle, type, marker.marker, position.latitude, position.longitude);
    }
}

// ================== SHAPES ==================

// A new shape of the kind at the index of the shapes, without an overlay until its points or circle arrive
- (void)addShape:(int)shape kind:(int)kind at:(int)index {
    [self removeShape:shape];
    MobilefxShape *holder = [[MobilefxShape alloc] init];
    holder.kind = kind;
    _shapes[@(shape)] = holder;
    [_shapeOrder insertObject:@(shape) atIndex:MIN((NSUInteger) MAX(index, 0), _shapeOrder.count)];
}

- (void)removeShape:(int)shape {
    MobilefxShape *holder = _shapes[@(shape)];
    if (holder == nil) {
        return;
    }
    if (holder.overlay != nil) {
        [self removeOverlay:holder.overlay];
    }
    [_shapes removeObjectForKey:@(shape)];
    [_shapeOrder removeObject:@(shape)];
}

// A polyline's one ring or a polygon's outline and then its holes, as latitude, longitude pairs [deg]
- (void)setShape:(int)shape points:(NSData *)latLon ringSizes:(NSData *)ringSizes {
    MobilefxShape *holder = _shapes[@(shape)];
    NSUInteger rings = ringSizes.length / sizeof(int);
    if (holder == nil || holder.kind == 2 || rings == 0) {
        return;
    }
    const int *sizes = ringSizes.bytes;
    NSUInteger count = latLon.length / sizeof(CLLocationCoordinate2D);
    CLLocationCoordinate2D *coordinates = malloc(MAX(count, 1) * sizeof(CLLocationCoordinate2D));
    if (coordinates == NULL) {
        return;
    }
    const double *values = latLon.bytes;
    for (NSUInteger i = 0; i < count; i++) {
        coordinates[i] = CLLocationCoordinate2DMake(values[2 * i], values[2 * i + 1]);
    }
    if (holder.kind == 0) {
        [self place:holder overlay:[MKPolyline polylineWithCoordinates:coordinates count:(NSUInteger) sizes[0]]];
    } else {
        NSMutableArray<MKPolygon *> *holes = [NSMutableArray array];
        NSUInteger start = (NSUInteger) sizes[0];
        for (NSUInteger r = 1; r < rings; r++) {
            [holes addObject:[MKPolygon polygonWithCoordinates:coordinates + start count:(NSUInteger) sizes[r]]];
            start += (NSUInteger) sizes[r];
        }
        [self place:holder overlay:[MKPolygon polygonWithCoordinates:coordinates count:(NSUInteger) sizes[0]
                                                    interiorPolygons:holes]];
    }
    free(coordinates);
}

// A circle's center [deg] and radius [m]
- (void)setShape:(int)shape center:(CLLocationCoordinate2D)center radius:(double)radius {
    MobilefxShape *holder = _shapes[@(shape)];
    if (holder != nil && holder.kind == 2) {
        [self place:holder overlay:[MKCircle circleWithCenterCoordinate:center radius:radius]];
    }
}

// The style on the shape's live renderer, which draws again
- (void)setShape:(int)shape stroke:(int)stroke width:(double)width fill:(int)fill {
    MobilefxShape *holder = _shapes[@(shape)];
    if (holder == nil) {
        return;
    }
    holder.styled = YES;
    holder.stroke = stroke;
    holder.strokeWidth = width;
    holder.fill = fill;
    MKOverlayRenderer *renderer = holder.overlay == nil ? nil : [self rendererForOverlay:holder.overlay];
    if ([renderer isKindOfClass:[MKOverlayPathRenderer class]]) {
        [self style:(MKOverlayPathRenderer *) renderer as:holder];
        [renderer setNeedsDisplay];
    }
}

// The overlay in place of the shape's old one, which MapKit cannot change, at the shape's position among ours
- (void)place:(MobilefxShape *)holder overlay:(id<MKOverlay>)overlay {
    if (holder.overlay != nil) {
        [self removeOverlay:holder.overlay];
    }
    holder.overlay = overlay;
    NSUInteger index = 0;
    for (NSNumber *shape in _shapeOrder) {
        MobilefxShape *other = _shapes[shape];
        if (other == holder) {
            break;
        }
        if (other.overlay != nil) {
            index++;
        }
    }
    [self insertOverlay:overlay atIndex:index level:MKOverlayLevelAboveRoads];
}

// 0xAARRGGBB as a color, nil for alpha 0
static UIColor *color(int argb) {
    int alpha = (argb >> 24) & 0xFF;
    if (alpha == 0) {
        return nil;
    }
    return [UIColor colorWithRed:((argb >> 16) & 0xFF) / 255.0 green:((argb >> 8) & 0xFF) / 255.0
                            blue:(argb & 0xFF) / 255.0 alpha:alpha / 255.0];
}

// The shape's style on its renderer, MapKit's own until one is set
- (void)style:(MKOverlayPathRenderer *)renderer as:(MobilefxShape *)holder {
    if (!holder.styled) {
        return;
    }
    // MapKit draws a lineWidth of 0 at its default width, so no stroke is no color
    renderer.strokeColor = holder.strokeWidth > 0 ? color(holder.stroke) : nil;
    renderer.lineWidth = holder.strokeWidth;
    renderer.fillColor = color(holder.fill);
}

// The renderer of a shape's overlay in the shape's style
- (MKOverlayRenderer *)mapView:(MKMapView *)mapView rendererForOverlay:(id<MKOverlay>)overlay {
    MKOverlayPathRenderer *renderer;
    if ([overlay isKindOfClass:[MKPolyline class]]) {
        renderer = [[MKPolylineRenderer alloc] initWithPolyline:(MKPolyline *) overlay];
    } else if ([overlay isKindOfClass:[MKPolygon class]]) {
        renderer = [[MKPolygonRenderer alloc] initWithPolygon:(MKPolygon *) overlay];
    } else if ([overlay isKindOfClass:[MKCircle class]]) {
        renderer = [[MKCircleRenderer alloc] initWithCircle:(MKCircle *) overlay];
    } else {
        return [[MKOverlayRenderer alloc] initWithOverlay:overlay];
    }
    for (MobilefxShape *holder in _shapes.objectEnumerator) {
        if (holder.overlay == overlay) {
            [self style:renderer as:holder];
            break;
        }
    }
    return renderer;
}

@end

// MapView.available0 in the image calls this: MapKit always draws its map
int mobilefx_maps_available(void) {
    return 1;
}

// MapView.create0 in the image calls this from any thread: the id of a new map, dark for 1, that calls back with
// handle. Closing it drops the delegate and the presses before the view goes and ends with the unregister of handle
int mobilefx_maps_create(void *handle, int dark, OnCamera cameraUpcall, OnPress pressUpcall,
        OnUnregister unregisterUpcall, OnQuery queryUpcall, OnSnapshot snapshotUpcall, OnMarker markerUpcall) {
    onCamera = cameraUpcall;
    onPress = pressUpcall;
    onUnregister = unregisterUpcall;
    onQuery = queryUpcall;
    onSnapshot = snapshotUpcall;
    onMarker = markerUpcall;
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
            onUnregister(thread, handle);
        }
    });
}

// MapView.moveCamera0 in the image calls this from any thread, after the add's block, animated for a duration [ms]
// above 0 in MapKit's own time, its sequence echoed with the camera once applied, nothing once the map is closed
void mobilefx_maps_move_camera(int viewId, double latitudeDeg, double longitudeDeg, double zoom, double bearingDeg,
        double tiltDeg, int durationMs, int64_t sequence) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map moveToCenter:CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg) zoom:zoom heading:bearingDeg
                    pitch:tiltDeg animated:durationMs > 0 sequence:sequence];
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
    NSString *label = mobile_platform_copy_string(text);
    dispatch_async(dispatch_get_main_queue(), ^{
        UIView *map = mobile_platform_native_view_get(viewId);
        map.accessibilityLabel = label.length > 0 ? label : nil;
    });
}

// ================== QUERIES ==================

// MapView.visibleRegion0 in the image calls this from any thread, answered on the main thread, nothing once closed
void mobilefx_maps_visible_region(int viewId, int64_t request) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map sendVisibleRegion:request];
    });
}

// MapView.toLocal0 in the image calls this from any thread, answered on the main thread, nothing once closed
void mobilefx_maps_to_local(int viewId, int64_t request, double latitude, double longitude) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map sendPointOf:CLLocationCoordinate2DMake(latitude, longitude) request:request];
    });
}

// MapView.fromLocal0 in the image calls this from any thread with the point in points, which are scene px, answered
// on the main thread, nothing once closed
void mobilefx_maps_from_local(int viewId, int64_t request, double x, double y) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map sendPositionAt:CGPointMake(x, y) request:request];
    });
}

// MapView.snapshot0 in the image calls this from any thread, answered on the main thread once MapKit drew it,
// nothing once closed
void mobilefx_maps_snapshot(int viewId, int64_t request) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map sendSnapshot:request];
    });
}

// ================== MARKERS ==================

// MapView.addMarker0 in the image calls this from any thread: the marker of the id at the position [deg] and the index
// of the markers, the first lowest, nothing once closed
void mobilefx_maps_add_marker(int viewId, int marker, double latitude, double longitude, int index) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map addMarker:marker at:CLLocationCoordinate2DMake(latitude, longitude) index:index];
    });
}

// MapView.removeMarker0 in the image calls this from any thread, nothing once closed
void mobilefx_maps_remove_marker(int viewId, int marker) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map removeMarker:marker];
    });
}

// MapView.selectMarker0 in the image calls this from any thread: the marker of the id selected, 0 for none, nothing
// once closed
void mobilefx_maps_select_marker(int viewId, int marker) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map selectMarker:marker];
    });
}

// MapView.setMarker0 in the image calls this from any thread: 0 position, 1 anchor, 2 draggable, 3 visible, 4 icon
void mobilefx_maps_set_marker(int viewId, int marker, int property, double a, double b) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map setMarker:marker property:property a:a b:b];
    });
}

// MapView.setMarkerText0 in the image calls this from any thread: 5 title, 6 snippet, none for NULL
void mobilefx_maps_set_marker_text(int viewId, int marker, int property, const char *text) {
    NSString *string = mobile_platform_copy_string(text);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map setMarker:marker property:property text:string];
    });
}

// MapView.addIcon0 in the image calls this from any thread with non-premultiplied ARGB pixels, copied before it
// returns into an image of scale pixels per point, which are scene px
void mobilefx_maps_add_icon(int viewId, int icon, const int32_t *argb, int width, int height, double scale) {
    if (argb == NULL || width <= 0 || height <= 0) {
        return;
    }
    NSData *data = [NSData dataWithBytes:argb length:(size_t) width * height * 4];
    CGDataProviderRef provider = CGDataProviderCreateWithCFData((__bridge CFDataRef) data);
    CGColorSpaceRef space = CGColorSpaceCreateDeviceRGB();
    CGImageRef pixels = CGImageCreate(width, height, 8, 32, (size_t) width * 4, space,
            kCGImageAlphaFirst | kCGBitmapByteOrder32Little, provider, NULL, false, kCGRenderingIntentDefault);
    CGColorSpaceRelease(space);
    CGDataProviderRelease(provider);
    if (pixels == NULL) {
        return;
    }
    UIImage *image = [UIImage imageWithCGImage:pixels scale:scale orientation:UIImageOrientationUp];
    CGImageRelease(pixels);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map addIcon:icon image:image];
    });
}

// MapView.removeIcon0 in the image calls this from any thread once no marker shows the icon
void mobilefx_maps_remove_icon(int viewId, int icon) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map removeIcon:icon];
    });
}

// ================== SHAPES ==================

// MapView.addShape0 in the image calls this from any thread: a new shape of the id and kind, 0 polyline, 1 polygon,
// 2 circle, at the index of the shapes, the first lowest, nothing once closed
void mobilefx_maps_add_shape(int viewId, int shape, int kind, int index) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map addShape:shape kind:kind at:index];
    });
}

// MapView.removeShape0 in the image calls this from any thread, nothing once closed
void mobilefx_maps_remove_shape(int viewId, int shape) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map removeShape:shape];
    });
}

// MapView.setShapePoints0 in the image calls this from any thread: latitude, longitude pairs [deg] of all rings in a
// row, ringSizes[r] points in ring r, copied before it returns, nothing once closed
void mobilefx_maps_set_shape_points(int viewId, int shape, const double *latLon, const int *ringSizes, int rings) {
    size_t points = 0;
    for (int r = 0; r < rings; r++) {
        points += (size_t) ringSizes[r];
    }
    NSData *values = [NSData dataWithBytes:latLon length:points * 2 * sizeof(double)];
    NSData *sizes = [NSData dataWithBytes:ringSizes length:(size_t) MAX(rings, 0) * sizeof(int)];
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map setShape:shape points:values ringSizes:sizes];
    });
}

// MapView.setCircle0 in the image calls this from any thread: the center [deg] and radius [m], nothing once closed
void mobilefx_maps_set_circle(int viewId, int shape, double latitude, double longitude, double radius) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map setShape:shape center:CLLocationCoordinate2DMake(latitude, longitude) radius:radius];
    });
}

// MapView.setShapeStyle0 in the image calls this from any thread: colors as 0xAARRGGBB, alpha 0 for none, and the
// stroke's width [pt], which are scene px, nothing once closed
void mobilefx_maps_set_shape_style(int viewId, int shape, int stroke, double strokeWidth, int fill) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilefxMapView *map = (MobilefxMapView *) mobile_platform_native_view_get(viewId);
        [map setShape:shape stroke:stroke width:strokeWidth fill:fill];
    });
}
