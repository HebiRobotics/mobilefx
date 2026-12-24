// iOS natives of MapView, linked into the image. The map of MapKit is light or dark like the theme of the app,
// independent of the window and the phone.

#import <UIKit/UIKit.h>
#import <MapKit/MapKit.h>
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

// A marker of the map. The order is the index in the markers, and 0 is the lowest. The icon is the id of an icon, or 0
// for the default pin, and the anchor is in fractions of the icon. A hidden marker stays on the map, but the view is
// hidden.
@interface MobileFxMarker : MKPointAnnotation
@property (nonatomic) int marker;
@property (nonatomic) int order;
@property (nonatomic) int icon;
@property (nonatomic) CGPoint anchor;
@property (nonatomic) BOOL draggable;
@property (nonatomic) BOOL hidden;
@end

@implementation MobileFxMarker
@end

// A shape of the map. The kind is 0 polyline, 1 polygon, or 2 circle, and the overlay is nil until the points or the
// circle are set. The style applies once styled is set. Colors are 0xAARRGGBB with an alpha of 0 for none, and the
// stroke width is in points.
@interface MobileFxShape : NSObject
@property (nonatomic) int kind;
@property (nonatomic, strong) id<MKOverlay> overlay;
@property (nonatomic) BOOL styled;
@property (nonatomic) int stroke;
@property (nonatomic) double strokeWidth;
@property (nonatomic) int fill;
@end

@implementation MobileFxShape
@end

// Main thread only: the map of MapKit with a camera in the zoom levels of Google Maps. A camera waits for the first
// layout, which gives the map a size. The map is also the delegate and sends the camera to the image with the handle:
// one move started, one move per frame, and one idle per change of the region. Taps and long presses also go to the
// image until the close.
@interface MobileFxMapView : MKMapView <MKMapViewDelegate>
- (instancetype)initWithHandle:(void *)handle;
- (void)close;
- (void)moveToCenter:(CLLocationCoordinate2D)center zoom:(double)zoom heading:(double)heading pitch:(double)pitch
            animated:(BOOL)animated sequence:(int64_t)sequence;
- (void)setType:(int)type;
- (void)showTraffic:(BOOL)shown;
- (void)showPointsOfInterest:(BOOL)shown;
- (void)setMinZoom:(double)min maxZoom:(double)max;
// the queries, answered through onQuery and onSnapshot until the close
- (void)sendVisibleRegion:(int64_t)request;
- (void)sendPointOf:(CLLocationCoordinate2D)position request:(int64_t)request;
- (void)sendPositionAt:(CGPoint)point request:(int64_t)request;
- (void)sendSnapshot:(int64_t)request;
// The markers in drawing order and their icons, starting with the lowest marker. Clicks and drags go through onMarker
// until the close.
- (void)addMarker:(int)marker at:(CLLocationCoordinate2D)position index:(int)index;
- (void)removeMarker:(int)marker;
- (void)selectMarker:(int)marker;
- (void)setMarker:(int)marker property:(int)property a:(double)a b:(double)b;
- (void)setMarker:(int)marker property:(int)property text:(NSString *)text;
- (void)addIcon:(int)icon image:(UIImage *)image;
- (void)removeIcon:(int)icon;
// The shapes in drawing order, starting with the lowest shape. They are drawn above the roads
- (void)addShape:(int)shape kind:(int)kind at:(int)index;
- (void)removeShape:(int)shape;
- (void)setShape:(int)shape points:(NSData *)latLon ringSizes:(NSData *)ringSizes;
- (void)setShape:(int)shape center:(CLLocationCoordinate2D)center radius:(double)radius;
- (void)setShape:(int)shape stroke:(int)stroke width:(double)width fill:(int)fill;
@end

// Whether one of the recognizers is in a touch, which means that the user started the gesture
static BOOL isInTouch(NSArray<UIGestureRecognizer *> *recognizers) {
    for (UIGestureRecognizer *recognizer in recognizers) {
        if (recognizer.state == UIGestureRecognizerStateBegan || recognizer.state == UIGestureRecognizerStateChanged) {
            return YES;
        }
    }
    return NO;
}

// The delegate for the tap and long press of a map. Both recognize together with the gestures of MapKit, and neither
// takes a touch on the view of an annotation.
@interface MobileFxPressDelegate : NSObject <UIGestureRecognizerDelegate>
@end

@implementation MobileFxPressDelegate

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)recognizer
        shouldRecognizeSimultaneouslyWithGestureRecognizer:(UIGestureRecognizer *)other {
    return YES;
}

// Refuses touches on visible annotations and on accessible views over the map, such as the compass. The annotations are
// checked by their frames, because touch.view missed some presses on iOS 27.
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

// The tap waits for the double-tap recognizers of MapKit on the view and its subviews, so a double-tap zoom does not
// count as a tap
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

// The target of the display link for a marker drag. The link holds the target strongly, but the tick only holds the map
// weakly.
@interface MobileFxDisplayLinkTarget : NSObject
@property (nonatomic, copy) void (^tick)(CADisplayLink *link);
@end

@implementation MobileFxDisplayLinkTarget

- (void)ticked:(CADisplayLink *)link {
    self.tick(link);
}

@end

@implementation MobileFxMapView {
    void *_handle;
    BOOL _closed;
    MobileFxPressDelegate *_presses; // the recognizers' delegate is weak
    BOOL _pending;
    CLLocationCoordinate2D _center;
    double _zoom;
    double _heading;
    double _pitch;
    int64_t _pendingSequence; // the sequence of the move that waits for a size
    int64_t _sequence; // the sequence of the last move applied, 0 before any
    int _quiet; // above 0 inside the steps of a move, whose region changes are not sent
    BOOL _moving; // between a move started and its idle
    BOOL _dragging; // between the start and end of a marker drag, whose touch is not a press on the map
    CADisplayLink *_dragFrames; // sends the position of the dragged marker on every frame, nil without a drag
    MobileFxMarker *_dragged; // the dragged marker, nil without a drag
    CLLocationCoordinate2D _dragAt; // the last position that was sent for the dragged marker
    BOOL _selecting; // the app is selecting a marker, so didSelect is not a click
    BOOL _reshowing; // a selected marker is being replaced on the map, so its deselection does not count
    int _type; // 0 standard, 1 imagery, 2 hybrid, else standard
    BOOL _traffic;
    BOOL _hidesPointsOfInterest;
    double _minZoom; // NaN for the limit of MapKit
    double _maxZoom;
    NSMutableDictionary<NSNumber *, MobileFxMarker *> *_markers;
    NSMutableArray<NSNumber *> *_markerOrder; // the marker ids, starting with the lowest marker
    NSMutableDictionary<NSNumber *, UIImage *> *_icons;
    NSMutableArray<NSNumber *> *_shapeOrder; // the shape ids, starting with the lowest shape
    NSMutableDictionary<NSNumber *, MobileFxShape *> *_shapes;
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
        _presses = [[MobileFxPressDelegate alloc] init];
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

// 0 clicked, 1 long pressed. Does nothing if the point shows no map or once the map is closed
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

// The center of the area inside the padding, which is the camera target in Google Maps
- (CGPoint)paddedCenter {
    CGRect padded = UIEdgeInsetsInsetRect(self.bounds, self.layoutMargins);
    return CGPointMake(CGRectGetMidX(padded), CGRectGetMidY(padded));
}

// The zoom level of the camera as in Google Maps, computed from the meters per point across the target. The heading
// does not change this distance. Zoom 0 is 156543.03392 * cos(latitude) [m] per point.
- (double)currentZoom {
    CGPoint center = [self paddedCenter];
    CLLocationCoordinate2D left = [self convertPoint:center toCoordinateFromView:self];
    CLLocationCoordinate2D right = [self convertPoint:CGPointMake(center.x + 100, center.y) toCoordinateFromView:self];
    double metersPerPoint = MKMetersBetweenMapPoints(MKMapPointForCoordinate(left), MKMapPointForCoordinate(right)) / 100;
    return log2(156543.03392 * cos(left.latitude * M_PI / 180) / metersPerPoint);
}

// The corners of the area inside the padding as in Google Maps, including the heading and pitch: near left, near right,
// far left, and far right, each with x [pt], y [pt], latitude [deg], and longitude [deg]. Returns whether every corner
// shows the map.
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

// Sends the camera as in Google Maps, with the sequence of the last applied move and the corners inside the padding, or
// no corners if one of them shows no map. Types: 0 move started, 1 move, 2 idle, 3 a move applied. Does nothing while a
// move waits for a size, while the target shows no map, or once closed.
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

// Detects a gesture like react-native-maps: a recognizer is in a touch on the first subview of the map, or on the map
// itself, because some iOS versions have moved the recognizers
- (void)mapView:(MKMapView *)mapView regionWillChangeAnimated:(BOOL)animated {
    if (_moving || _pending || _quiet > 0) {
        return;
    }
    _moving = YES;
    [self sendCamera:0 gesture:isInTouch(self.gestureRecognizers)
            || isInTouch(self.subviews.firstObject.gestureRecognizers)];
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
        [self updateZoomRange];
    }
}

// iOS 16 and later have a configuration per type, which includes the traffic and the points of interest if the type has
// them. Older versions set the type and the properties on the map.
- (void)updateConfiguration {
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

- (void)setType:(int)type {
    _type = type;
    [self updateConfiguration];
}

- (void)showTraffic:(BOOL)shown {
    _traffic = shown;
    [self updateConfiguration];
}

- (void)showPointsOfInterest:(BOOL)shown {
    _hidesPointsOfInterest = !shown;
    [self updateConfiguration];
}

- (void)setMinZoom:(double)min maxZoom:(double)max {
    _minZoom = min;
    _maxZoom = max;
    [self updateZoomRange];
}

// MapKit limits the distance of the camera [m], which scales with 2^-zoom at a given latitude and view size. The zoom
// levels are therefore converted at the current camera, and again at each idle. Does nothing while a move waits for a
// size.
- (void)updateZoomRange {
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

// Turns the zoom into a map rect that MapKit fits into the area inside the padding. A point spans 2^(20 - zoom) map
// points, because the 2^28 map points of the world are 256 points at zoom 0. MapKit can only rotate and tilt a camera,
// so a flat camera takes the rect first. The heading [deg] and pitch [deg] are then set on a copy of this camera. The
// copy did not turn around the target, so it gets shifted by the offset between the target and the padded center. The
// camera is read back right after and sent with the sequence of the move.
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

// Sends the numbers that answer the request, or an empty answer if count is 0. Does nothing once the map is closed
- (void)sendAnswer:(int64_t)request values:(const double *)values count:(int)count {
    if (_closed) {
        return;
    }
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onQuery(thread, _handle, request, values, count);
    }
}

// Whether the map has a size and no move is waiting for it
- (BOOL)hasSize {
    CGSize size = self.bounds.size;
    return !_pending && size.width > 0 && size.height > 0;
}

// Answers with the points of the map in the corners of the area inside the padding as in Google Maps, including the
// heading and pitch: near left, near right, far left, and far right as latitude and longitude [deg]. The answer is
// empty without a size or if a corner shows no map.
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

// Answers with an image from MKMapSnapshotter, which uses the camera, size, look, and configuration of the map at the
// scale of the screen. It does not include annotations and overlays. The answer is empty without a size or if the
// snapshot fails.
- (void)sendSnapshot:(int64_t)request {
    if (![self hasSize]) {
        [self sendImage:nil request:request];
        return;
    }
    MKMapSnapshotOptions *options = [[MKMapSnapshotOptions alloc] init];
    options.camera = [self.camera copy];
    options.size = self.bounds.size;
    options.traitCollection = self.traitCollection; // the look and the scale of the screen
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

// Sends the pixels as premultiplied BGRA and frees them after the upcall has copied them. Sends no pixels for nil. Does
// nothing once closed.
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

// Adds a marker at the position [deg] and the index in the markers. The defaults are the same as in Google Maps: a
// visible pin with the anchor at the bottom center.
- (void)addMarker:(int)marker at:(CLLocationCoordinate2D)position index:(int)index {
    [self removeMarker:marker];
    MobileFxMarker *annotation = [[MobileFxMarker alloc] init];
    annotation.marker = marker;
    annotation.coordinate = position;
    annotation.anchor = CGPointMake(0.5, 1.0);
    _markers[@(marker)] = annotation;
    [_markerOrder insertObject:@(marker) atIndex:MIN((NSUInteger) MAX(index, 0), _markerOrder.count)];
    [self orderMarkers];
    [self addAnnotation:annotation];
}

- (void)removeMarker:(int)marker {
    MobileFxMarker *annotation = _markers[@(marker)];
    if (annotation != nil) {
        [self endDragOf:annotation removed:YES];
        [_markers removeObjectForKey:@(marker)];
        [_markerOrder removeObject:@(marker)];
        [self removeAnnotation:annotation];
        [self orderMarkers];
    }
}

// Updates the z-priority of each marker view to the index of the marker, after an add or remove
- (void)orderMarkers {
    for (NSUInteger i = 0; i < _markerOrder.count; i++) {
        MobileFxMarker *annotation = _markers[_markerOrder[i]];
        annotation.order = (int) i;
        [self viewForAnnotation:annotation].zPriority = i;
    }
}

// Selects the annotation of the marker and opens the callout. MapKit does not open it if the annotation has no view.
// The id 0 closes the open callout.
- (void)selectMarker:(int)marker {
    if (marker == 0) {
        for (id<MKAnnotation> annotation in self.selectedAnnotations) {
            if ([annotation isKindOfClass:[MobileFxMarker class]]) {
                [self deselectAnnotation:annotation animated:YES];
            }
        }
        return;
    }
    MobileFxMarker *annotation = _markers[@(marker)];
    if (annotation != nil && !annotation.hidden) {
        _selecting = YES;
        [self selectAnnotation:annotation animated:YES];
        _selecting = NO;
    }
}

// 0 position [deg] and 1 anchor in a and b, 2 draggable and 3 visible if a is not 0, 4 the id of the icon in a, or 0
// for the default pin. Changes apply to the existing view of the marker. Only a change between pin and icon needs
// another view.
- (void)setMarker:(int)marker property:(int)property a:(double)a b:(double)b {
    MobileFxMarker *annotation = _markers[@(marker)];
    if (annotation == nil) {
        return;
    }
    switch (property) {
        case 0: annotation.coordinate = CLLocationCoordinate2DMake(a, b); return;
        case 1: annotation.anchor = CGPointMake(a, b); break;
        case 2: annotation.draggable = a != 0; break;
        case 3: annotation.hidden = a == 0; [self updateVisibilityOf:annotation]; return;
        case 4: annotation.icon = (int) a; break;
        default: return;
    }
    MKAnnotationView *view = [self viewForAnnotation:annotation];
    if (property == 4 && view != nil) {
        UIImage *image = annotation.icon == 0 ? nil : _icons[@(annotation.icon)];
        if ((image == nil) != [view isKindOfClass:[MKMarkerAnnotationView class]]) {
            [self replaceViewOf:annotation];
            return;
        }
        if (image != nil) {
            view.image = image;
        }
    }
    if (view != nil) {
        [self applyMarker:annotation toView:view];
    }
}

// 5 title, which is also the label for VoiceOver, and 6 snippet. Both show in the callout, nil for none.
- (void)setMarker:(int)marker property:(int)property text:(NSString *)text {
    MobileFxMarker *annotation = _markers[@(marker)];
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

// Hides or shows the view of the marker. Hiding also ends the drag and deselects the marker.
- (void)updateVisibilityOf:(MobileFxMarker *)annotation {
    [self viewForAnnotation:annotation].hidden = annotation.hidden;
    if (annotation.hidden) {
        [self endDragOf:annotation removed:YES];
        [self deselectAnnotation:annotation animated:NO];
    }
}

// Takes the marker off the map and adds it again, so it gets a view of the other kind. This ends the drag, but a
// selected marker stays selected.
- (void)replaceViewOf:(MobileFxMarker *)annotation {
    BOOL selected = [self.selectedAnnotations containsObject:annotation];
    _reshowing = selected;
    [self endDragOf:annotation removed:YES];
    [self removeAnnotation:annotation];
    [self addAnnotation:annotation];
    if (selected) {
        _selecting = YES;
        [self selectAnnotation:annotation animated:NO];
        _selecting = NO;
    }
    _reshowing = NO;
}

// Sets the callout, drag, order, and label of the marker on the view. For an icon, the anchor becomes the offset of the
// center [pt].
- (void)applyMarker:(MobileFxMarker *)annotation toView:(MKAnnotationView *)view {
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

// The view of a marker, which is the default pin or the image of the icon. The location of the user gets the default
// view of MapKit.
- (MKAnnotationView *)mapView:(MKMapView *)mapView viewForAnnotation:(id<MKAnnotation>)annotation {
    if (![annotation isKindOfClass:[MobileFxMarker class]]) {
        return nil;
    }
    MobileFxMarker *marker = (MobileFxMarker *) annotation;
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
    [self applyMarker:marker toView:view];
    return view;
}

// Sends a click unless the app selected the marker. MapKit also opens the callout.
- (void)mapView:(MKMapView *)mapView didSelectAnnotationView:(MKAnnotationView *)view {
    if (!_selecting) {
        [self sendMarker:0 of:view.annotation];
    }
}

// Sends a deselection by the user, by another selection, or by the app, which also closes the callout. Replacing the
// view of a marker does not count.
- (void)mapView:(MKMapView *)mapView didDeselectAnnotationView:(MKAnnotationView *)view {
    if (!_reshowing) {
        [self sendMarker:4 of:view.annotation];
    }
}

// Tracks the drag states of MapKit. After an ended or canceled drag, MapKit needs the state to be set back to none. The
// pin of MapKit switches to dragging by itself, but a plain view has to do it here. MapKit only has a single dragging
// state and moves the marker on the drop, so the drags per frame come from the position of the view.
- (void)mapView:(MKMapView *)mapView annotationView:(MKAnnotationView *)view
        didChangeDragState:(MKAnnotationViewDragState)newState fromOldState:(MKAnnotationViewDragState)oldState {
    switch (newState) {
        case MKAnnotationViewDragStateStarting:
            if (![view isKindOfClass:[MKMarkerAnnotationView class]]) {
                view.dragState = MKAnnotationViewDragStateDragging;
            }
            _dragging = YES;
            _dragged = (MobileFxMarker *) view.annotation;
            [self sendMarker:1 of:view.annotation];
            [self startDragFramesOf:view];
            break;
        case MKAnnotationViewDragStateEnding:
        case MKAnnotationViewDragStateCanceling:
            view.dragState = MKAnnotationViewDragStateNone;
            [self endDragOf:view.annotation removed:NO];
            break;
        default:
            break;
    }
}

// Ends the drag of the marker once, either by the drop or because the marker leaves the map. MapKit may not end the
// drag of a marker that leaves, so the marker keeps the position that was sent last.
- (void)endDragOf:(id<MKAnnotation>)annotation removed:(BOOL)removed {
    if (!_dragging || annotation != _dragged) {
        return;
    }
    _dragging = NO;
    [_dragFrames invalidate];
    _dragFrames = nil;
    _dragged = nil;
    if (removed) {
        ((MobileFxMarker *) annotation).coordinate = _dragAt;
    }
    [self sendMarker:3 of:annotation];
}

// Sends a drag on every frame in which the anchor of the view has moved. The display link is on the main run loop until
// the drag ends or the map closes. It holds neither the map nor the view, and it stops once the map is gone.
- (void)startDragFramesOf:(MKAnnotationView *)view {
    [_dragFrames invalidate];
    _dragAt = [self anchorOf:view];
    MobileFxDisplayLinkTarget *frames = [[MobileFxDisplayLinkTarget alloc] init];
    __weak MobileFxMapView *weakSelf = self;
    __weak MKAnnotationView *weakView = view;
    frames.tick = ^(CADisplayLink *link) {
        MobileFxMapView *map = weakSelf;
        if (map == nil) {
            [link invalidate];
        } else {
            [map sendDragOf:weakView];
        }
    };
    _dragFrames = [CADisplayLink displayLinkWithTarget:frames selector:@selector(ticked:)];
    [_dragFrames addToRunLoop:[NSRunLoop mainRunLoop] forMode:NSRunLoopCommonModes];
}

// Does nothing if the view is no longer dragging the dragged marker, such as a reused view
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

// The position under the anchor of the view. The center of the view is centerOffset away from the anchor
- (CLLocationCoordinate2D)anchorOf:(MKAnnotationView *)view {
    CGPoint point = CGPointMake(view.center.x - view.centerOffset.x, view.center.y - view.centerOffset.y);
    return [self convertPoint:point toCoordinateFromView:view.superview];
}

// Sends the marker event at the position of the marker [deg]: 0 clicked, 1 drag started, 3 drag ended, 4 deselected
- (void)sendMarker:(int)type of:(id<MKAnnotation>)annotation {
    [self sendMarker:type of:annotation at:annotation.coordinate];
}

// Sends the marker event of the type at the position, 2 for a drag. Does nothing for the location of the user, a
// removed marker, or once closed.
- (void)sendMarker:(int)type of:(id<MKAnnotation>)annotation at:(CLLocationCoordinate2D)position {
    if (_closed || ![annotation isKindOfClass:[MobileFxMarker class]]) {
        return;
    }
    MobileFxMarker *marker = (MobileFxMarker *) annotation;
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
    MobileFxShape *holder = [[MobileFxShape alloc] init];
    holder.kind = kind;
    _shapes[@(shape)] = holder;
    [_shapeOrder insertObject:@(shape) atIndex:MIN((NSUInteger) MAX(index, 0), _shapeOrder.count)];
}

- (void)removeShape:(int)shape {
    MobileFxShape *holder = _shapes[@(shape)];
    if (holder == nil) {
        return;
    }
    if (holder.overlay != nil) {
        [self removeOverlay:holder.overlay];
    }
    [_shapes removeObjectForKey:@(shape)];
    [_shapeOrder removeObject:@(shape)];
}

// Sets the points as latitude and longitude pairs [deg]. A polyline has one ring. A polygon has the outline first and
// then the holes.
- (void)setShape:(int)shape points:(NSData *)latLon ringSizes:(NSData *)ringSizes {
    MobileFxShape *holder = _shapes[@(shape)];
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
        [self replaceOverlayOf:holder with:[MKPolyline polylineWithCoordinates:coordinates count:(NSUInteger) sizes[0]]];
    } else {
        NSMutableArray<MKPolygon *> *holes = [NSMutableArray array];
        NSUInteger start = (NSUInteger) sizes[0];
        for (NSUInteger r = 1; r < rings; r++) {
            [holes addObject:[MKPolygon polygonWithCoordinates:coordinates + start count:(NSUInteger) sizes[r]]];
            start += (NSUInteger) sizes[r];
        }
        [self replaceOverlayOf:holder with:[MKPolygon polygonWithCoordinates:coordinates count:(NSUInteger) sizes[0]
                                                    interiorPolygons:holes]];
    }
    free(coordinates);
}

// Sets the center [deg] and the radius [m] of a circle
- (void)setShape:(int)shape center:(CLLocationCoordinate2D)center radius:(double)radius {
    MobileFxShape *holder = _shapes[@(shape)];
    if (holder != nil && holder.kind == 2) {
        [self replaceOverlayOf:holder with:[MKCircle circleWithCenterCoordinate:center radius:radius]];
    }
}

// Sets the style of the shape and redraws the existing renderer
- (void)setShape:(int)shape stroke:(int)stroke width:(double)width fill:(int)fill {
    MobileFxShape *holder = _shapes[@(shape)];
    if (holder == nil) {
        return;
    }
    holder.styled = YES;
    holder.stroke = stroke;
    holder.strokeWidth = width;
    holder.fill = fill;
    MKOverlayRenderer *renderer = holder.overlay == nil ? nil : [self rendererForOverlay:holder.overlay];
    if ([renderer isKindOfClass:[MKOverlayPathRenderer class]]) {
        [self applyStyleOf:holder toRenderer:(MKOverlayPathRenderer *) renderer];
        [renderer setNeedsDisplay];
    }
}

// Replaces the overlay of the shape at the same position in the drawing order, because MapKit can't change an overlay
- (void)replaceOverlayOf:(MobileFxShape *)holder with:(id<MKOverlay>)overlay {
    if (holder.overlay != nil) {
        [self removeOverlay:holder.overlay];
    }
    holder.overlay = overlay;
    NSUInteger index = 0;
    for (NSNumber *shape in _shapeOrder) {
        MobileFxShape *other = _shapes[shape];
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

// Applies the style of the shape to the renderer, which keeps the defaults of MapKit until a style is set
- (void)applyStyleOf:(MobileFxShape *)holder toRenderer:(MKOverlayPathRenderer *)renderer {
    if (!holder.styled) {
        return;
    }
    // MapKit draws a lineWidth of 0 at its default width, so no stroke means no color
    renderer.strokeColor = holder.strokeWidth > 0 ? color(holder.stroke) : nil;
    renderer.lineWidth = holder.strokeWidth;
    renderer.fillColor = color(holder.fill);
}

// The renderer for the overlay of a shape, in the style of the shape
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
    for (MobileFxShape *holder in _shapes.objectEnumerator) {
        if (holder.overlay == overlay) {
            [self applyStyleOf:holder toRenderer:renderer];
            break;
        }
    }
    return renderer;
}

@end

// Called by MapView.available0: MapKit always draws its map
int mobilefx_maps_available(void) {
    return 1;
}

// Called by MapView.create0 from any thread: the id of a new map that calls back with handle, dark for 1. Closing the
// map removes the delegate and stops the presses before the view goes away, and ends with the unregister of handle.
int mobilefx_maps_create(void *handle, int dark, OnCamera cameraUpcall, OnPress pressUpcall,
        OnUnregister unregisterUpcall, OnQuery queryUpcall, OnSnapshot snapshotUpcall, OnMarker markerUpcall) {
    onCamera = cameraUpcall;
    onPress = pressUpcall;
    onUnregister = unregisterUpcall;
    onQuery = queryUpcall;
    onSnapshot = snapshotUpcall;
    onMarker = markerUpcall;
    return mobile_platform_native_view_add(^UIView *{
        MKMapView *view = [[MobileFxMapView alloc] initWithHandle:handle];
        view.overrideUserInterfaceStyle = dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
        return view;
    }, ^(UIView *view) {
        ((MKMapView *) view).delegate = nil;
        [(MobileFxMapView *) view close];
        // A close from inside a delegate callback returns into that callback, so the view has to live until the next
        // turn
        dispatch_async(dispatch_get_main_queue(), ^{
            (void) view;
        });
        void *thread = mobile_platform_thread();
        if (thread != NULL) {
            onUnregister(thread, handle);
        }
    });
}

// Called by MapView.moveCamera0 from any thread. The move runs on the main thread, after the block that adds the map. A
// duration [ms] above 0 animates
// the move, but MapKit chooses the duration. The sequence is sent back with the camera once the move is applied. Does
// nothing once the map is closed.
void mobilefx_maps_move_camera(int viewId, double latitudeDeg, double longitudeDeg, double zoom, double bearingDeg,
        double tiltDeg, int durationMs, int64_t sequence) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map moveToCenter:CLLocationCoordinate2DMake(latitudeDeg, longitudeDeg) zoom:zoom heading:bearingDeg
                    pitch:tiltDeg animated:durationMs > 0 sequence:sequence];
    });
}

// Called by MapView.setType0 from any thread: 1 satellite, 2 hybrid, else standard, also for terrain
void mobilefx_maps_set_type(int viewId, int type) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setType:type];
    });
}

// Called by MapView.setDark0 from any thread: 1 dark, else light
void mobilefx_maps_set_dark(int viewId, int dark) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.overrideUserInterfaceStyle = dark ? UIUserInterfaceStyleDark : UIUserInterfaceStyleLight;
    });
}

// Called by MapView.setPadding0 from any thread: keeps the legal label and the compass inside the insets [pt], which
// replace the safe area of the map
void mobilefx_maps_set_padding(int viewId, double top, double right, double bottom, double left) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.insetsLayoutMarginsFromSafeArea = NO;
        map.layoutMargins = UIEdgeInsetsMake(top, left, bottom, right);
    });
}

// Called by MapView.showUserLocation0 from any thread. 1 shows the location dot of MapKit once the location is
// permitted, and 0 hides it
void mobilefx_maps_show_user_location(int viewId, int shown) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MKMapView *map = (MKMapView *) mobile_platform_native_view_get(viewId);
        map.showsUserLocation = shown != 0;
    });
}

// Called by MapView.setOption0 from any thread: 0 compass, 1 buildings, 2 traffic, 3 points of
// interest, 4 scroll, 5 zoom, 6 rotate, and 7 pitch gestures, on for 1
void mobilefx_maps_set_option(int viewId, int option, int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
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

// Called by MapView.setZoomRange0 from any thread: the zoom range of the camera, NaN for the limit of MapKit
void mobilefx_maps_set_zoom_range(int viewId, double min, double max) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setMinZoom:min maxZoom:max];
    });
}

// Called by MapView.setCameraBounds0 from any thread: the region [deg] that the center of the camera can't leave, NaN
// for no limit. A west above east means that the region crosses the 180th meridian.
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

// Called by MapView.setDescription0 from any thread. Sets the VoiceOver label of the map, and an empty text removes it
void mobilefx_maps_set_description(int viewId, const char *text) {
    NSString *label = mobile_platform_copy_string(text);
    dispatch_async(dispatch_get_main_queue(), ^{
        UIView *map = mobile_platform_native_view_get(viewId);
        map.accessibilityLabel = label.length > 0 ? label : nil;
    });
}

// ================== QUERIES ==================

// Called by MapView.visibleRegion0 from any thread. The answer arrives on the main thread. Does nothing once the map is
// closed
void mobilefx_maps_visible_region(int viewId, int64_t request) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map sendVisibleRegion:request];
    });
}

// Called by MapView.toLocal0 from any thread. The answer arrives on the main thread. Does nothing once the map is
// closed
void mobilefx_maps_to_local(int viewId, int64_t request, double latitude, double longitude) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map sendPointOf:CLLocationCoordinate2DMake(latitude, longitude) request:request];
    });
}

// Called by MapView.fromLocal0 from any thread, with x and y in points, which are the same as scene px. The answer
// arrives on the main thread. Does nothing once the map is closed
void mobilefx_maps_from_local(int viewId, int64_t request, double x, double y) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map sendPositionAt:CGPointMake(x, y) request:request];
    });
}

// Called by MapView.snapshot0 from any thread. The answer arrives on the main thread once MapKit has drawn the image.
// Does nothing once the map is closed
void mobilefx_maps_snapshot(int viewId, int64_t request) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map sendSnapshot:request];
    });
}

// ================== MARKERS ==================

// Called by MapView.addMarker0 from any thread. Adds a marker at the position [deg] and at the index in the drawing
// order, where 0 is the lowest. Does nothing once the map is closed
void mobilefx_maps_add_marker(int viewId, int marker, double latitude, double longitude, int index) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map addMarker:marker at:CLLocationCoordinate2DMake(latitude, longitude) index:index];
    });
}

// Called by MapView.removeMarker0 from any thread. Does nothing once the map is closed
void mobilefx_maps_remove_marker(int viewId, int marker) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map removeMarker:marker];
    });
}

// Called by MapView.selectMarker0 from any thread. Selects the marker with the id, and 0 closes the open callout. Does
// nothing once the map is closed
void mobilefx_maps_select_marker(int viewId, int marker) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map selectMarker:marker];
    });
}

// Called by MapView.setMarker0 from any thread: 0 position, 1 anchor, 2 draggable, 3 visible, 4 icon
void mobilefx_maps_set_marker(int viewId, int marker, int property, double a, double b) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setMarker:marker property:property a:a b:b];
    });
}

// Called by MapView.setMarkerText0 from any thread: 5 title, 6 snippet, none for NULL
void mobilefx_maps_set_marker_text(int viewId, int marker, int property, const char *text) {
    NSString *string = mobile_platform_copy_string(text);
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setMarker:marker property:property text:string];
    });
}

// Called by MapView.addIcon0 from any thread with non-premultiplied ARGB pixels, which are copied before it returns.
// The scale is the number of pixels per point, and a point is the same as a scene px.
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
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map addIcon:icon image:image];
    });
}

// Called by MapView.removeIcon0 from any thread once no marker shows the icon
void mobilefx_maps_remove_icon(int viewId, int icon) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map removeIcon:icon];
    });
}

// ================== SHAPES ==================

// Called by MapView.addShape0 from any thread. Adds a shape of the kind (0 polyline, 1 polygon, 2 circle) at the index
// in the drawing order, where 0 is the lowest. Does nothing once the map is closed
void mobilefx_maps_add_shape(int viewId, int shape, int kind, int index) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map addShape:shape kind:kind at:index];
    });
}

// Called by MapView.removeShape0 from any thread. Does nothing once the map is closed
void mobilefx_maps_remove_shape(int viewId, int shape) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map removeShape:shape];
    });
}

// Called by MapView.setShapePoints0 from any thread with latitude and longitude pairs [deg] of all rings in a row, and
// ringSizes[r] points in ring r. The arrays are copied before it returns. Does nothing once closed.
void mobilefx_maps_set_shape_points(int viewId, int shape, const double *latLon, const int *ringSizes, int rings) {
    size_t points = 0;
    for (int r = 0; r < rings; r++) {
        points += (size_t) ringSizes[r];
    }
    NSData *values = [NSData dataWithBytes:latLon length:points * 2 * sizeof(double)];
    NSData *sizes = [NSData dataWithBytes:ringSizes length:(size_t) MAX(rings, 0) * sizeof(int)];
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setShape:shape points:values ringSizes:sizes];
    });
}

// Called by MapView.setCircle0 from any thread. Sets the center [deg] and the radius [m]. Does nothing once the map is
// closed
void mobilefx_maps_set_circle(int viewId, int shape, double latitude, double longitude, double radius) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setShape:shape center:CLLocationCoordinate2DMake(latitude, longitude) radius:radius];
    });
}

// Called by MapView.setShapeStyle0 from any thread. Colors are 0xAARRGGBB with an alpha of 0 for none, and the stroke
// width is in points, which are the same as scene px. Does nothing once closed.
void mobilefx_maps_set_shape_style(int viewId, int shape, int stroke, double strokeWidth, int fill) {
    dispatch_async(dispatch_get_main_queue(), ^{
        MobileFxMapView *map = (MobileFxMapView *) mobile_platform_native_view_get(viewId);
        [map setShape:shape stroke:stroke width:strokeWidth fill:fill];
    });
}
