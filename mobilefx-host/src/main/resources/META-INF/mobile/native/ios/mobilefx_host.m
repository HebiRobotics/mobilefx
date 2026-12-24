// The iOS window side of mobilefx-host, which is linked into the image. It reports the safe area, the keyboard, and the
// touches of the glass window. It is also the editor for the software keyboard, gives VoiceOver the elements of the
// scene, and presents the JavaFX frames through Metal. Everything runs on the main thread, which is also the FX thread,
// unless a section says otherwise.

#define GLES_SILENCE_DEPRECATION
#import <UIKit/UIKit.h>
#import <UIKit/UIGestureRecognizerSubclass.h>
#import <QuartzCore/QuartzCore.h>
#import <objc/runtime.h>
#import <IOSurface/IOSurfaceRef.h>
#import <Metal/Metal.h>
#import <OpenGLES/EAGL.h>
#import <OpenGLES/EAGLIOSurface.h>
#import <OpenGLES/ES2/gl.h>
#import <OpenGLES/ES2/glext.h>
#if TARGET_OS_SIMULATOR
// The simulator SDK does not declare texImageIOSurface, but its runtime has it. makeSurface checks before calling it
@interface EAGLContext (MobileFxSimulator)
- (BOOL)texImageIOSurface:(IOSurfaceRef)ioSurface target:(NSUInteger)target internalFormat:(NSUInteger)internalFormat
                    width:(uint32_t)width height:(uint32_t)height format:(NSUInteger)format type:(NSUInteger)type
                    plane:(uint32_t)plane;
@end
#endif
#include <stdatomic.h>
#include "mobile_platform.h"

// Entry points of HostBridge.java, declared here since the image header is generated after this file compiles
void mobilefx_host_safe_area(void *thread, double top, double right, double bottom, double left);
void mobilefx_host_keyboard(void *thread, double height, double seconds, double x1, double y1, double x2, double y2);
void mobilefx_host_keyboard_followed(void *thread, double height);
void mobilefx_host_touch(void *thread, int phase, long long nanos, double x, double y);
void mobilefx_host_scroll_to_top(void *thread);
int mobilefx_host_native_view_pick(void *thread, double x, double y);
int mobilefx_host_edge_swipe_may_start(void *thread, double x, double y);
void mobilefx_host_edge_swipe(void *thread, int phase, double x, double y);

// From glass, makes JavaFX read the screens again
extern void *jEnv;
void GlassScreenDidChangeScreenParameters(void *env);

static UIEdgeInsets lastInsets;

static void pauseKeyboardFrames(void);

static void takeKeyboardFromFinger(void);

static UIWindow *glassWindow(void) {
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if ([scene isKindOfClass:UIWindowScene.class]) {
            NSArray<UIWindow *> *windows = ((UIWindowScene *) scene).windows;
            for (UIWindow *window in windows) {
                if (window.isKeyWindow) {
                    return window;
                }
            }
            if (windows.count > 0) {
                return windows.firstObject;
            }
        }
    }
    return nil;
}

// Top, right, bottom, left in points, which are JavaFX px on iOS
static void sendSafeArea(BOOL always) {
    UIWindow *window = glassWindow();
    if (window == nil) {
        return;
    }
    UIEdgeInsets insets = window.safeAreaInsets;
    if (!always && UIEdgeInsetsEqualToEdgeInsets(insets, lastInsets)) {
        return;
    }
    lastInsets = insets;
    mobilefx_host_safe_area(mobile_platform_thread(), insets.top, insets.right, insets.bottom, insets.left);
    // the visual bounds of the screens are the safe area
    GlassScreenDidChangeScreenParameters(jEnv);
}

static BOOL keyboardDocked; // a keyboard is up at the bottom edge of the screen. Floating iPad keyboards never set it
static BOOL keyboardReshown; // while mobilefx_host_text_show closes and reopens the keyboard. Java does not get told

// [pt] more than the 44 pt strip without keys that iPadOS reports when a tap on the field closes the docked keyboard
static const CGFloat DOCKED_MIN_HEIGHT = 100;

// Sends how far the keyboard covers the window from the bottom edge in points, the duration of the animation in
// seconds, and the curve as the control points of a cubic bezier. The default curve of the keyboard (7) is
// undocumented, and its points are a commonly used fit.
static void sendKeyboard(NSNotification *notification) {
    UIWindow *window = glassWindow();
    if (window == nil) {
        return;
    }
    NSDictionary *info = notification.userInfo;
    // the keyboard belongs to another app in Split View or Slide Over
    if (![info[UIKeyboardIsLocalUserInfoKey] boolValue]) {
        return;
    }
    CGRect frame = [window convertRect:[info[UIKeyboardFrameEndUserInfoKey] CGRectValue] fromCoordinateSpace:window.screen.coordinateSpace];
    // A rotation first reports a frame without a height while the window still has the old orientation. This frame is
    // ignored because the real one follows. Any other empty frame means that there is no keyboard to lift above
    CGSize bounds = window.bounds.size;
    CGSize screen = window.screen.bounds.size;
    if (CGRectIsEmpty(frame) && (bounds.width > bounds.height) != (screen.width > screen.height)) {
        return;
    }
    // the floating keyboard of the iPad covers only part of the width and moves around, so nothing is lifted above it
    double overlap = CGRectGetWidth(frame) < CGRectGetWidth(window.bounds) ? 0
            : MAX(0, CGRectGetMaxY(window.bounds) - CGRectGetMinY(frame));
    double seconds = [info[UIKeyboardAnimationDurationUserInfoKey] doubleValue];
    // this notification also comes when the finger that dragged the keyboard lifts
    takeKeyboardFromFinger();
    double x1 = 0.38, y1 = 0.7, x2 = 0.125, y2 = 1.0;
    switch ([info[UIKeyboardAnimationCurveUserInfoKey] integerValue]) {
        case UIViewAnimationCurveEaseInOut: x1 = 0.42; y1 = 0; x2 = 0.58; y2 = 1; break;
        case UIViewAnimationCurveEaseIn: x1 = 0.42; y1 = 0; x2 = 1; y2 = 1; break;
        case UIViewAnimationCurveEaseOut: x1 = 0; y1 = 0; x2 = 0.58; y2 = 1; break;
        case UIViewAnimationCurveLinear: x1 = 0; y1 = 0; x2 = 1; y2 = 1; break;
    }
    mobilefx_host_keyboard(mobile_platform_thread(), overlap, seconds, x1, y1, x2, y2);
}

// UIKit changes the safe area in the layout pass of a rotation, so the controller of glass reports it
static IMP glassSafeAreaChange;

static void placeFrameCounter(void);

static void safeAreaInsetsDidChange(UIViewController *controller, SEL _cmd) {
    ((void (*)(id, SEL)) glassSafeAreaChange)(controller, _cmd);
    sendSafeArea(NO);
    placeFrameCounter();
}

static void installSafeAreaListener(void) {
    Class controller = objc_getClass("GlassViewController");
    SEL selector = @selector(viewSafeAreaInsetsDidChange);
    Method inherited = class_getInstanceMethod(controller, selector);
    if (inherited == NULL || glassSafeAreaChange != NULL) {
        return;
    }
    glassSafeAreaChange = method_getImplementation(inherited);
    class_replaceMethod(controller, selector, (IMP) safeAreaInsetsDidChange, method_getTypeEncoding(inherited));
}

/* Rendering */

// Since JDK-8377706, begin of GlassViewGL waits for the main thread while the renderer holds the render lock. The main
// thread is also the FX thread, which takes the render lock when a shown window resizes, e.g., a ChoiceBox popup. Both
// threads would then wait for each other. Begin therefore runs on the renderer thread again, as before that change, and
// reads the bounds and the scale of the layer there. An iPad window resize (resizeStagesToWindow) sets them on the main
// thread, so one frame of a resize may be stretched
static IMP glassBegin;

static void metalBegin(UIView *view);

static void beginOnRenderer(id view, SEL _cmd) {
    ((void (*)(id, SEL)) glassBegin)(view, @selector(_begin));
    metalBegin(view);
}

__attribute__((constructor)) static void installBeginOnRenderer(void) {
    Class view = objc_getClass("GlassViewGL");
    Method begin = class_getInstanceMethod(view, @selector(begin));
    Method onMain = class_getInstanceMethod(view, @selector(_begin));
    if (begin == NULL || onMain == NULL) {
        return;
    }
    glassBegin = method_getImplementation(onMain);
    class_replaceMethod(view, @selector(begin), (IMP) beginOnRenderer, method_getTypeEncoding(begin));
}

// The display link of glass, which pulses JavaFX once per frame of the display after the first init of GlassViewGL
extern CADisplayLink *displayLink;

// Called by IosVsync from the quantum timer, on any thread. The display link of glass pulses on every frame, even if
// there is nothing to do. It is paused while quantum is idle, so it costs nothing then. Glass does not request a frame
// rate, so the link would only run at 60 Hz. While it runs, it requests the fastest rate of the screen and lets iOS go
// down to 60 Hz, as VSyncClient in Flutter does. iPhones only grant the fastest rate with
// CADisableMinimumFrameDurationOnPhone in the Info.plist. The rate drops to 60 Hz in Low Power Mode and when the phone
// runs hot, so it is read again each time the link starts
void mobilefx_host_set_pulses_enabled(int on) {
    if (!NSThread.isMainThread) {
        dispatch_async(dispatch_get_main_queue(), ^{
            mobilefx_host_set_pulses_enabled(on);
        });
        return;
    }
    if (displayLink == nil) {
        return;
    }
    float fastest = (glassWindow().windowScene.screen ?: UIScreen.mainScreen).maximumFramesPerSecond;
    if (on && displayLink.preferredFrameRateRange.preferred != fastest) {
        displayLink.preferredFrameRateRange = CAFrameRateRangeMake(MAX(fastest / 2, 60), fastest, fastest);
    }
    displayLink.paused = !on;
}

// Called by HostBridge.getFrameNanos on the FX thread, which is the main thread, during a pulse of the display link of
// glass. Returns the vsync of the frame being made, on the clock of the touch timestamps (mobilefx_host_touch)
long long mobilefx_host_frame_nanos(void) {
    if (displayLink == nil || displayLink.paused) {
        return 0;
    }
    return llround(displayLink.timestamp * 1e9);
}

// iOS drops the drawable of a GL layer in the background, and glass asks JavaFX for no repaint when the app comes back.
// The window would stay white until the first touch changes the scene, so the glass delegate sends the repaint
static void repaintGlassViews(UIView *view) {
    static Ivar glassDelegate;
    if (glassDelegate == NULL) {
        glassDelegate = class_getInstanceVariable(objc_getClass("GlassViewGL"), "delegate");
    }
    if (glassDelegate != NULL && [view isKindOfClass:objc_getClass("GlassViewGL")]) {
        [object_getIvar(view, glassDelegate) drawRect:view.bounds];
    }
    for (UIView *subview in view.subviews) {
        repaintGlassViews(subview);
    }
}

/* Presenting through Metal */

// Frames are presented through a CAMetalLayer, because the CAEAGLLayer of glass held a 120 Hz screen at 80 fps under
// load. Prism still draws with ES2, but into an IOSurface texture that replaces the renderbuffer of the glass
// framebuffer. At each present the renderer puts a fence after the frame. A serial queue waits for the fence and blits
// the surface into the next drawable. Prism repaints only the dirty part, so the surface keeps the content and the next
// begin waits for the last blit. Each GlassViewGL (one per JavaFX window) has a separate surface and layer. The layer
// is a sibling above the view, because the glass view is a UIScrollView whose bounds move with every drag. Begin and
// present run on the renderer thread. MOBILEFX_EAGL=1 in the environment keeps the present of glass, for comparisons
static BOOL eaglOnly;
static IMP eaglPresentRenderbuffer;
static IMP glassLayoutSubviews;
static IMP glassDidMoveToSuperview;
static char surfaceKey;
// made by the renderer at the first present
static id<MTLDevice> metalDevice;
static id<MTLCommandQueue> metalQueue;
static dispatch_queue_t presenter;
static EAGLContext *presenterContext; // in the sharegroup of Prism, current only inside the blocks of the presenter

@interface MobileFxSurface : NSObject
@property (atomic, strong) CAMetalLayer *layer; // placed on the main thread
@end

@implementation MobileFxSurface {
@public
    __weak UIView *view;
    dispatch_semaphore_t blitted; // taken while the renderer may draw into the surface
    // the fields below belong to the renderer
    int width, height;
    GLuint texture;
    IOSurfaceRef surface;
    id<MTLTexture> shared;
    GLint renderBuffer; // from glass
    BOOL attached, failed, asked, outstanding;
}

- (void)dealloc {
    GLuint texture = self->texture;
    IOSurfaceRef surface = self->surface;
    if (texture != 0) {
        dispatch_async(presenter, ^{
            [EAGLContext setCurrentContext:presenterContext];
            glDeleteTextures(1, &texture);
            [EAGLContext setCurrentContext:nil];
            CFRelease(surface);
        });
    }
    CAMetalLayer *layer = self.layer;
    if (layer != nil) {
        dispatch_async(dispatch_get_main_queue(), ^{
            [layer removeFromSuperlayer];
        });
    }
}

@end

// The surface that the renderer draws into, set from a begin until the present of that frame
static MobileFxSurface *drawing;

// Runs on the main thread. Moves the layer to the view without the implicit animation of Core Animation. It sets the
// bounds and the position, because the frame of a flipped layer is undefined
static void placeLayerOverView(MobileFxSurface *target) {
    UIView *view = target->view;
    CAMetalLayer *layer = target.layer;
    if (view == nil || layer == nil) {
        return;
    }
    CALayer *parent = view.superview.layer;
    CGRect bounds = CGRectMake(0, 0, view.bounds.size.width, view.bounds.size.height);
    if (layer.superlayer == parent && CGRectEqualToRect(layer.bounds, bounds)
            && CGPointEqualToPoint(layer.position, view.center)) {
        return;
    }
    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    if (parent == nil) {
        [layer removeFromSuperlayer];
    } else if (layer.superlayer != parent) {
        [parent insertSublayer:layer above:view.layer];
    }
    layer.bounds = bounds;
    layer.position = view.center;
    // A rotation animates the view. A layer that is already at the end would leave the black window uncovered in the
    // meantime. With the same animations, the last frame gets stretched instead, as in the layer of glass
    for (NSString *key in view.layer.animationKeys) {
        CAAnimation *animation = [view.layer animationForKey:key];
        NSString *path = [animation isKindOfClass:CAPropertyAnimation.class] ? ((CAPropertyAnimation *) animation).keyPath : nil;
        if ([path isEqualToString:@"bounds.size"] || [path isEqualToString:@"bounds"] || [path isEqualToString:@"position"]) {
            [layer addAnimation:animation forKey:key];
        }
    }
    [CATransaction commit];
}

// Runs on the main thread. GlassViewGL.m:80 makes the layer of the first view opaque in any window, so the layer in a
// transparent stage is changed back here. This is also needed if EAGL keeps presenting
static void clearOpaqueInTransparentWindow(UIView *view) {
    for (UIView *window = view.superview; window != nil; window = window.superview) {
        if ([window isKindOfClass:objc_getClass("GlassWindow")]) {
            if (!window.opaque) {
                view.layer.opaque = NO;
            }
            break;
        }
    }
}

static void createLayer(MobileFxSurface *target) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIView *view = target->view;
        if (view == nil) {
            return;
        }
        CAMetalLayer *layer = [CAMetalLayer layer];
        layer.device = metalDevice;
        layer.pixelFormat = MTLPixelFormatBGRA8Unorm;
        layer.framebufferOnly = NO;
        layer.opaque = view.layer.opaque;
        layer.maximumDrawableCount = 3;
        layer.contentsScale = view.layer.contentsScale;
        // GL rows run bottom up
        layer.affineTransform = CGAffineTransformMakeScale(1, -1);
        target.layer = layer;
        placeLayerOverView(target);
    });
}

static void layoutWithLayer(UIView *view, SEL _cmd) {
    ((void (*)(id, SEL)) glassLayoutSubviews)(view, _cmd);
    MobileFxSurface *target = objc_getAssociatedObject(view, &surfaceKey);
    if (target != nil) {
        placeLayerOverView(target);
    }
}

static void movedWithLayer(UIView *view, SEL _cmd) {
    ((void (*)(id, SEL)) glassDidMoveToSuperview)(view, _cmd);
    MobileFxSurface *target = objc_getAssociatedObject(view, &surfaceKey);
    if (target != nil) {
        placeLayerOverView(target);
    }
}

// Makes a surface with the size of the renderbuffer. Prism draws into it through the bound framebuffer of glass
static BOOL makeSurface(MobileFxSurface *target, EAGLContext *context, int width, int height) {
#if TARGET_OS_SIMULATOR
    if (![context respondsToSelector:
            @selector(texImageIOSurface:target:internalFormat:width:height:format:type:plane:)]) {
        return NO;
    }
#endif
    if (target->texture != 0) {
        glDeleteTextures(1, &target->texture);
        CFRelease(target->surface);
        target->texture = 0;
        target->shared = nil;
    }
    NSDictionary *properties = @{
        (id) kIOSurfaceWidth: @(width), (id) kIOSurfaceHeight: @(height), (id) kIOSurfaceBytesPerElement: @4,
        (id) kIOSurfacePixelFormat: @((uint32_t) 'BGRA'),
    };
    target->surface = IOSurfaceCreate((__bridge CFDictionaryRef) properties);
    if (target->surface == NULL) {
        return NO;
    }
    GLint active, bound;
    glGetIntegerv(GL_ACTIVE_TEXTURE, &active);
    glActiveTexture(GL_TEXTURE0);
    glGetIntegerv(GL_TEXTURE_BINDING_2D, &bound);
    glGenTextures(1, &target->texture);
    glBindTexture(GL_TEXTURE_2D, target->texture);
    BOOL made = [context texImageIOSurface:target->surface target:GL_TEXTURE_2D internalFormat:GL_RGBA width:width
                                    height:height format:GL_BGRA_EXT type:GL_UNSIGNED_BYTE plane:0];
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glBindTexture(GL_TEXTURE_2D, bound);
    glActiveTexture(active);
    MTLTextureDescriptor *descriptor = [MTLTextureDescriptor texture2DDescriptorWithPixelFormat:MTLPixelFormatBGRA8Unorm
            width:width height:height mipmapped:NO];
    descriptor.usage = MTLTextureUsageShaderRead;
    target->shared = [metalDevice newTextureWithDescriptor:descriptor iosurface:target->surface plane:0];
    target->width = width;
    target->height = height;
    return made && target->shared != nil;
}

// Runs after the begin of glass, which bound the framebuffer of the view and sized the renderbuffer to the layer
static void metalBegin(UIView *view) {
    MobileFxSurface *target = objc_getAssociatedObject(view, &surfaceKey);
    if (target == nil) {
        target = [[MobileFxSurface alloc] init];
        target->view = view;
        target->blitted = dispatch_semaphore_create(1);
        glGetIntegerv(GL_RENDERBUFFER_BINDING, &target->renderBuffer);
        objc_setAssociatedObject(view, &surfaceKey, target, OBJC_ASSOCIATION_RETAIN);
        dispatch_async(dispatch_get_main_queue(), ^{
            clearOpaqueInTransparentWindow(view);
        });
    }
    drawing = target;
    // with a time limit, in case a present never came
    if (target->outstanding) {
        target->outstanding = NO;
        dispatch_semaphore_wait(target->blitted, dispatch_time(DISPATCH_TIME_NOW, 50 * NSEC_PER_MSEC));
    }
    if (!target->attached) {
        return;
    }
    GLint width = 0, height = 0;
    glGetRenderbufferParameteriv(GL_RENDERBUFFER, GL_RENDERBUFFER_WIDTH, &width);
    glGetRenderbufferParameteriv(GL_RENDERBUFFER, GL_RENDERBUFFER_HEIGHT, &height);
    if (width != target->width || height != target->height) {
        // a resize repaints the whole window
        if (makeSurface(target, EAGLContext.currentContext, width, height)) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target->texture, 0);
        } else {
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, target->renderBuffer);
            target->attached = NO;
            target->failed = YES;
            CAMetalLayer *layer = target.layer;
            target.layer = nil;
            dispatch_async(dispatch_get_main_queue(), ^{
                [layer removeFromSuperlayer];
            });
        }
    }
}

// The first frame after the layer is in place was drawn into the renderbuffer, so it is copied into the surface and
// then presented through Metal. The next frames are drawn into the surface directly. The EAGL layer below keeps the
// last frame of glass, so it is cleared for a transparent window
static void attach(MobileFxSurface *target) {
    dispatch_semaphore_wait(target->blitted, DISPATCH_TIME_FOREVER);
    GLint active, bound;
    glGetIntegerv(GL_ACTIVE_TEXTURE, &active);
    glActiveTexture(GL_TEXTURE0);
    glGetIntegerv(GL_TEXTURE_BINDING_2D, &bound);
    glBindTexture(GL_TEXTURE_2D, target->texture);
    glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, target->width, target->height);
    glBindTexture(GL_TEXTURE_2D, bound);
    glActiveTexture(active);
    if (!target.layer.opaque) {
        GLfloat color[4];
        glGetFloatv(GL_COLOR_CLEAR_VALUE, color);
        GLboolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        glDisable(GL_SCISSOR_TEST);
        glClearColor(0, 0, 0, 0);
        glClear(GL_COLOR_BUFFER_BIT);
        ((BOOL (*)(id, SEL, NSUInteger)) eaglPresentRenderbuffer)(EAGLContext.currentContext,
                @selector(presentRenderbuffer:), GL_RENDERBUFFER);
        glClearColor(color[0], color[1], color[2], color[3]);
        if (scissor) {
            glEnable(GL_SCISSOR_TEST);
        }
    }
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target->texture, 0);
    target->attached = YES;
}

// Runs on the main thread. Applies the changes of the native views since the last present in the same transaction that
// shows the frame with their holes. Otherwise a scroll would show the edge of a hole one frame before the view moves
// into place
static void presentPlaced(id<CAMetalDrawable> drawable, id taken) {
    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    mobile_platform_native_view_apply(taken);
    [drawable present];
    [CATransaction commit];
}

// Without a synced present, e.g. before the layer is in place
static void applyLater(id taken) {
    if (taken != nil) {
        dispatch_async(dispatch_get_main_queue(), ^{
            mobile_platform_native_view_apply(taken);
        });
    }
}

static void blit(MobileFxSurface *target, GLsync fence, id<MTLTexture> shared, int width, int height, id taken,
        BOOL synced) {
    [EAGLContext setCurrentContext:presenterContext];
    glClientWaitSyncAPPLE(fence, GL_SYNC_FLUSH_COMMANDS_BIT_APPLE, GL_TIMEOUT_IGNORED_APPLE);
    glDeleteSyncAPPLE(fence);
    [EAGLContext setCurrentContext:nil];
    id<MTLCommandBuffer> commands = [metalQueue commandBuffer];
    CAMetalLayer *layer = target.layer;
    id<CAMetalDrawable> placed = nil;
    if (layer != nil) {
        if (layer.drawableSize.width != width || layer.drawableSize.height != height) {
            layer.drawableSize = CGSizeMake(width, height);
        }
        // all frames while a view shows, so a frame without a change can't overtake one that waits for the main thread
        if (layer.presentsWithTransaction != synced) {
            layer.presentsWithTransaction = synced;
        }
        id<CAMetalDrawable> drawable = [layer nextDrawable];
        if (drawable != nil) {
            id<MTLBlitCommandEncoder> encoder = [commands blitCommandEncoder];
            [encoder copyFromTexture:shared toTexture:drawable.texture];
            [encoder endEncoding];
            if (synced) {
                placed = drawable;
            } else {
                [commands presentDrawable:drawable];
            }
        }
    }
    dispatch_semaphore_t blitted = target->blitted;
    [commands addCompletedHandler:^(id<MTLCommandBuffer> buffer) {
        dispatch_semaphore_signal(blitted);
    }];
    [commands commit];
    if (synced) {
        if (placed != nil) {
            [commands waitUntilScheduled];
        }
        dispatch_async(dispatch_get_main_queue(), ^{
            presentPlaced(placed, taken);
        });
    }
}

static BOOL presentThroughMetal(EAGLContext *context, SEL _cmd, NSUInteger renderBuffer) {
    MobileFxSurface *target = drawing;
    drawing = nil;
    BOOL attaching = NO;
    // under the render lock of Prism, which also guards the changes of the native views
    id taken = mobile_platform_native_view_take();
    if (target == nil || target->failed) {
        applyLater(taken);
        return ((BOOL (*)(id, SEL, NSUInteger)) eaglPresentRenderbuffer)(context, _cmd, renderBuffer);
    }
    if (!target->attached) {
        if (!target->asked) {
            target->asked = YES;
            if (metalDevice == nil) {
                metalDevice = MTLCreateSystemDefaultDevice();
                metalQueue = [metalDevice newCommandQueue];
                presenterContext = [[EAGLContext alloc] initWithAPI:context.API sharegroup:context.sharegroup];
                presenter = dispatch_queue_create("mobilefx_host.present",
                        dispatch_queue_attr_make_with_qos_class(DISPATCH_QUEUE_SERIAL, QOS_CLASS_USER_INTERACTIVE, 0));
            }
            GLint width = 0, height = 0;
            glGetRenderbufferParameteriv(GL_RENDERBUFFER, GL_RENDERBUFFER_WIDTH, &width);
            glGetRenderbufferParameteriv(GL_RENDERBUFFER, GL_RENDERBUFFER_HEIGHT, &height);
            if (metalDevice == nil || presenterContext == nil || width <= 0 || height <= 0
                    || !makeSurface(target, context, width, height)) {
                target->failed = YES;
            } else {
                createLayer(target);
            }
        }
        // glass presents until the layer is in place
        if (target->failed || target.layer == nil) {
            applyLater(taken);
            return ((BOOL (*)(id, SEL, NSUInteger)) eaglPresentRenderbuffer)(context, _cmd, renderBuffer);
        }
        attach(target);
        attaching = YES;
    }
    BOOL synced = taken != nil || mobile_platform_native_view_any_shown();
    GLsync fence = glFenceSyncAPPLE(GL_SYNC_GPU_COMMANDS_COMPLETE_APPLE, 0);
    glFlush();
    target->outstanding = YES;
    id<MTLTexture> shared = target->shared;
    int width = target->width, height = target->height;
    dispatch_async(presenter, ^{
        blit(target, fence, shared, width, height, taken, synced);
    });
    // In the simulator the copy leaves the surface empty. A still scene draws no next frame, so the window would stay
    // black until the first input. One more frame draws straight into the surface. It is requested after this frame is
    // out, because a repaint that was requested while the scene was still painting got lost
    if (attaching) {
        UIView *view = target->view;
        dispatch_async(presenter, ^{
            dispatch_async(dispatch_get_main_queue(), ^{
                repaintGlassViews(view);
            });
        });
    }
    return YES;
}

__attribute__((constructor)) static void installMetalPresent(void) {
    const char *eagl = getenv("MOBILEFX_EAGL");
    eaglOnly = eagl != NULL && strcmp(eagl, "1") == 0;
    Class view = objc_getClass("GlassViewGL");
    Method present = class_getInstanceMethod(EAGLContext.class, @selector(presentRenderbuffer:));
    Method layout = class_getInstanceMethod(view, @selector(layoutSubviews));
    Method moved = class_getInstanceMethod(view, @selector(didMoveToSuperview));
    if (eaglOnly || view == nil || present == NULL || layout == NULL || moved == NULL) {
        eaglOnly = YES;
        return;
    }
    glassLayoutSubviews = method_getImplementation(layout);
    class_replaceMethod(view, @selector(layoutSubviews), (IMP) layoutWithLayer, method_getTypeEncoding(layout));
    glassDidMoveToSuperview = method_getImplementation(moved);
    class_replaceMethod(view, @selector(didMoveToSuperview), (IMP) movedWithLayer, method_getTypeEncoding(moved));
    eaglPresentRenderbuffer = method_setImplementation(present, (IMP) presentThroughMetal);
    // EAGL presents have no transaction, so the changes are only deferred with Metal and stay immediate otherwise
    mobile_platform_native_view_defer();
}

/* Screen */

// Glass takes the visual bounds of the screen from the applicationFrame of UIScreen. In an app with a scene the height
// of that frame is NaN, and JavaFX then moves every popup to the top edge. The safe area of the window is used instead.
// It keeps popups out of the status bar and the home indicator, and inside a window that is smaller than the screen of
// the iPad
static IMP uiApplicationFrame;

static CGRect applicationFrameOrBounds(UIScreen *screen, SEL _cmd) {
    CGRect frame = ((CGRect (*)(id, SEL)) uiApplicationFrame)(screen, _cmd);
    if (frame.size.width > 0 && frame.size.height > 0) {
        return frame;
    }
    UIWindow *window = glassWindow();
    return UIEdgeInsetsInsetRect(window != nil ? window.bounds : screen.bounds, lastInsets);
}

__attribute__((constructor)) static void installApplicationFrame(void) {
    Method frame = class_getInstanceMethod(UIScreen.class, @selector(applicationFrame));
    if (frame == NULL) {
        return;
    }
    uiApplicationFrame = method_getImplementation(frame);
    class_replaceMethod(UIScreen.class, @selector(applicationFrame), (IMP) applicationFrameOrBounds, method_getTypeEncoding(frame));
}

// Glass resizes a stage without an owner to the bounds of the controller view only when the phone turns
// (willAnimateRotationToInterfaceOrientation). If the windowed mode of the iPad or Stage Manager resizes the window,
// the stage would keep the old size and be clipped. Setting any bounds on such a stage makes it take the bounds of the
// view (GlassWindow setBounds)
static IMP glassLayout;
static Ivar glassOwner;

static void resizeStagesToWindow(UIViewController *controller, SEL _cmd) {
    ((void (*)(id, SEL)) glassLayout)(controller, _cmd);
    CGRect host = controller.view.bounds;
    BOOL resized = NO;
    for (UIView *stage in controller.view.subviews) {
        if ([stage isKindOfClass:objc_getClass("GlassWindow")] && object_getIvar(stage, glassOwner) == nil
                && !CGSizeEqualToSize(stage.bounds.size, host.size)) {
            stage.bounds = host;
            stage.center = CGPointMake(CGRectGetMidX(host), CGRectGetMidY(host));
            resized = YES;
        }
    }
    if (resized) {
        // the visual bounds depend on the window
        GlassScreenDidChangeScreenParameters(jEnv);
    }
}

__attribute__((constructor)) static void installStageResize(void) {
    Method layout = class_getInstanceMethod(objc_getClass("GlassViewController"), @selector(viewDidLayoutSubviews));
    glassOwner = class_getInstanceVariable(objc_getClass("GlassWindow"), "owner");
    if (layout == NULL || glassOwner == NULL) {
        return;
    }
    glassLayout = method_getImplementation(layout);
    class_replaceMethod(objc_getClass("GlassViewController"), @selector(viewDidLayoutSubviews), (IMP) resizeStagesToWindow,
            method_getTypeEncoding(layout));
}

/* Status bar */

// Hidden over the black background of the PhotoViewer, as in Photos. The controller of glass does not implement
// prefersStatusBarHidden. Status bars are based on the view controller by default, so setting statusBarHidden of
// UIApplication, as glass does, has no effect. Main thread only
static BOOL statusBarHidden;

static BOOL prefersStatusBarHidden(UIViewController *controller, SEL _cmd) {
    return statusBarHidden;
}

__attribute__((constructor)) static void installStatusBarHidden(void) {
    class_replaceMethod(objc_getClass("GlassViewController"), @selector(prefersStatusBarHidden), (IMP) prefersStatusBarHidden, "B@:");
}

// Called by HostBridge.setStatusBarHidden
void mobilefx_host_set_status_bar_hidden(int hidden) {
    dispatch_async(dispatch_get_main_queue(), ^{
        statusBarHidden = hidden != 0;
        [glassWindow().rootViewController setNeedsStatusBarAppearanceUpdate];
    });
}

/* Focus */

// The main window of glass removes the focus from the JavaFX window whenever a keyboard has closed. This also ends the
// grab of a popup, so a menu that was opened by a tap would close again once the keyboard of the previously focused
// text field is gone. With this empty method the focus stays where JavaFX has it, and the editor follows the focus
// owner of the scene
static void ignoreKeyboardDidHide(id window, SEL _cmd, NSNotification *notification) {
}

__attribute__((constructor)) static void installKeyboardDidHide(void) {
    Class window = objc_getClass("GlassMainWindow");
    SEL selector = @selector(keyboardDidHide:);
    Method hidden = class_getInstanceMethod(window, selector);
    if (hidden == NULL) {
        return;
    }
    class_replaceMethod(window, selector, (IMP) ignoreKeyboardDidHide, method_getTypeEncoding(hidden));
}

/* Opened files */

// Glass makes itself the app delegate. Without this method, a second open in a running app (iOS 27 simulator) ends the
// app with "Application has LSSupportsOpeningDocumentsInPlace key, but doesn't implement application:openURL:options:
// on delegate"
static BOOL ignoreOpenUrl(id delegate, SEL _cmd, UIApplication *application, NSURL *url, NSDictionary *options) {
    return YES;
}

__attribute__((constructor)) static void installOpenUrl(void) {
    class_addMethod(objc_getClass("GlassApplication"), @selector(application:openURL:options:), (IMP) ignoreOpenUrl, "B@:@@@");
}

/* Remote notifications */

// Glass makes itself the app delegate, so UIKit sends the remote notifications to glass after the JavaFX launch. Glass
// drops them, and MobilePush.register would never complete. These methods are only added in an image with MobilePush,
// because UIKit warns at every launch if a delegate has them and the background mode for remote notifications is
// missing
static void registeredForRemoteNotifications(id delegate, SEL _cmd, UIApplication *application, NSData *deviceToken) {
    mobile_platform_did_register_for_remote_notifications(deviceToken);
}

static void failedToRegisterForRemoteNotifications(id delegate, SEL _cmd, UIApplication *application, NSError *error) {
    mobile_platform_did_fail_to_register_for_remote_notifications(error);
}

// The image runs nothing in the background for a push message yet
static void receivedRemoteNotification(id delegate, SEL _cmd, UIApplication *application, NSDictionary *userInfo,
        void (^completionHandler)(UIBackgroundFetchResult)) {
    mobile_platform_did_receive_remote_notification(userInfo);
    completionHandler(UIBackgroundFetchResultNoData);
}

__attribute__((constructor)) static void installRemoteNotifications(void) {
    if (!mobile_platform_handles_remote_notifications()) {
        return;
    }
    Class glass = objc_getClass("GlassApplication");
    class_addMethod(glass, @selector(application:didRegisterForRemoteNotificationsWithDeviceToken:),
            (IMP) registeredForRemoteNotifications, "v@:@@");
    class_addMethod(glass, @selector(application:didFailToRegisterForRemoteNotificationsWithError:),
            (IMP) failedToRegisterForRemoteNotifications, "v@:@@");
    class_addMethod(glass, @selector(application:didReceiveRemoteNotification:fetchCompletionHandler:),
            (IMP) receivedRemoteNotification, "v@:@@@?");
}

/* Touches */

// HostBridge.java
#define TOUCH_PRESS 0
#define TOUCH_MOVE 1
#define TOUCH_LIFT 2
#define TOUCH_CANCEL 3

// Observes the touches of the glass window before the views get them, and leaves them as they are. It never recognizes
// a gesture, so it does not cancel or delay anything, and no other recognizer ends it. It follows the first finger that
// goes down on a glass view, which glass turns into the mouse. It reports every sample, including the ones that UIKit
// coalesced into one move while the main thread was busy.
@interface MobileFxTouchRecognizer : UIGestureRecognizer
- (UIScrollView *)fingerView;
@end

@implementation MobileFxTouchRecognizer {
    __weak UITouch *finger;
}

// The time is on the clock of the systemUptime of NSProcessInfo. The position is in the points of the view in which
// glass reads the touch. These points are the px of the JavaFX scene
- (void)send:(int)phase sample:(UITouch *)sample of:(UITouch *)touch {
    CGPoint place = [sample preciseLocationInView:touch.view.superview];
    mobilefx_host_touch(mobile_platform_thread(), phase, llround(sample.timestamp * 1e9), place.x, place.y);
}

// the glass view under the finger, nil while the finger is not down
- (UIScrollView *)fingerView {
    UITouch *touch = finger;
    return touch == nil || touch.phase == UITouchPhaseEnded || touch.phase == UITouchPhaseCancelled ? nil : (UIScrollView *) touch.view;
}

- (void)touchesBegan:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    // further fingers are not followed. A finger whose end never arrived here must not block every later finger
    UITouch *down = finger;
    if (down != nil && ![touches containsObject:down] && down.phase != UITouchPhaseEnded && down.phase != UITouchPhaseCancelled) {
        return;
    }
    Class glassView = objc_getClass("GlassViewGL");
    for (UITouch *touch in touches) {
        if ([touch.view isKindOfClass:glassView]) {
            finger = touch;
            // off until a drag with this touch starts to move the keyboard (mobilefx_host_hand_keyboard_to_finger)
            pauseKeyboardFrames();
            ((UIScrollView *) touch.view).keyboardDismissMode = UIScrollViewKeyboardDismissModeNone;
            [self send:TOUCH_PRESS sample:touch of:touch];
            return;
        }
    }
}

- (void)touchesMoved:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    UITouch *touch = finger;
    if (touch == nil || ![touches containsObject:touch]) {
        return;
    }
    NSArray<UITouch *> *samples = [event coalescedTouchesForTouch:touch];
    if (samples.count == 0) {
        [self send:TOUCH_MOVE sample:touch of:touch];
        return;
    }
    for (UITouch *sample in samples) {
        [self send:TOUCH_MOVE sample:sample of:touch];
    }
}

// Whether another finger is still down on the window. The pan of UIKit then continues with that finger
static BOOL fingersLeft(UIEvent *event, UIWindow *window, NSSet<UITouch *> *ending) {
    for (UITouch *touch in [event touchesForWindow:window]) {
        if (![ending containsObject:touch] && touch.phase != UITouchPhaseEnded && touch.phase != UITouchPhaseCancelled) {
            return YES;
        }
    }
    return NO;
}

// Glass releases the mouse for a canceled touch as well, so the cancel is sent as a separate phase. The keyboard frames
// continue while the UIKit pan still has a finger that can move the keyboard
- (void)end:(int)phase touches:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    UITouch *touch = finger;
    if (touch == nil || ![touches containsObject:touch]) {
        if (touch == nil && !fingersLeft(event, (UIWindow *) self.view, touches)) {
            pauseKeyboardFrames();
        }
        return;
    }
    finger = nil;
    if (!fingersLeft(event, (UIWindow *) self.view, touches)) {
        pauseKeyboardFrames();
    }
    [self send:phase sample:touch of:touch];
}

- (void)touchesEnded:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    [self end:TOUCH_LIFT touches:touches withEvent:event];
}

- (void)touchesCancelled:(NSSet<UITouch *> *)touches withEvent:(UIEvent *)event {
    [self end:TOUCH_CANCEL touches:touches withEvent:event];
}

- (BOOL)canPreventGestureRecognizer:(UIGestureRecognizer *)prevented {
    return NO;
}

- (BOOL)canBePreventedByGestureRecognizer:(UIGestureRecognizer *)preventing {
    return NO;
}

@end

static MobileFxTouchRecognizer *touchWatcher;

// Glass creates its window when the first stage shows. That may be after the image asked for the reports
static void installTouchRecognizer(UIWindow *window) {
    if (![window isKindOfClass:objc_getClass("GlassMainWindow")] || touchWatcher.view == window) {
        return;
    }
    if (touchWatcher == nil) {
        touchWatcher = [[MobileFxTouchRecognizer alloc] initWithTarget:nil action:NULL];
        touchWatcher.cancelsTouchesInView = NO;
        touchWatcher.delaysTouchesBegan = NO;
        touchWatcher.delaysTouchesEnded = NO;
    }
    [window addGestureRecognizer:touchWatcher];
}

/* The keyboard that follows the finger */

// UIKit moves the keyboard when a finger drags a scroll view with keyboardDismissMode interactive into it. When the
// finger lifts, UIKit closes or reopens the keyboard and sends a notification. The glass views are scroll views whose
// pan does not cancel touches, so JavaFX keeps getting the touch. UIKit reads the mode on every move of the pan. Each
// touch starts with the mode none, and the image turns on the interactive mode when a drag starts. There is no
// notification while the finger moves the keyboard, so the keyboard layout guide is read on every frame until the
// finger lifts.
@interface MobileFxKeyboardFrameTarget : NSObject
@end

static CADisplayLink *keyboardFrames;
static double keyboardFollowed;

// How far the keyboard layout guide covers the window from the bottom edge in points, measured as in sendKeyboard
static double keyboardGuideOverlap(UIWindow *window) {
    UIView *root = window.rootViewController.view;
    CGRect guide = [root convertRect:root.keyboardLayoutGuide.layoutFrame toView:window];
    return CGRectGetWidth(guide) < CGRectGetWidth(window.bounds) ? 0 : MAX(0, CGRectGetMaxY(window.bounds) - CGRectGetMinY(guide));
}

@implementation MobileFxKeyboardFrameTarget

- (void)frame:(CADisplayLink *)link {
    UIWindow *window = glassWindow();
    if (window.rootViewController.view == nil) {
        pauseKeyboardFrames();
        return;
    }
    double overlap = keyboardGuideOverlap(window);
    if (overlap != keyboardFollowed) {
        keyboardFollowed = overlap;
        mobilefx_host_keyboard_followed(mobile_platform_thread(), overlap);
    }
}

@end

static void pauseKeyboardFrames(void) {
    keyboardFrames.paused = YES;
}

// the glass view of the last drag that moved the keyboard
static __weak UIScrollView *keyboardFollowView;

// Stops every pan from moving the keyboard after the notification, including the pan of another finger or one without a
// touch
static void takeKeyboardFromFinger(void) {
    pauseKeyboardFrames();
    keyboardFollowView.keyboardDismissMode = UIScrollViewKeyboardDismissModeNone;
    keyboardFollowView = nil;
}

// Called by HostBridge.handKeyboardToFinger on the FX thread, which is the main thread, when a drag starts with the
// keyboard up in a container with KeyboardDismissMode.INTERACTIVE. Returns 0 when there is no finger on a glass view to
// follow
int mobilefx_host_hand_keyboard_to_finger(void) {
    UIScrollView *view = [touchWatcher fingerView];
    UIWindow *window = glassWindow();
    UIView *root = window.rootViewController.view;
    if (view == nil || root == nil) {
        return 0;
    }
    if (@available(iOS 17.0, *)) {
        // measures down to the edge of the window, not to the top of the home indicator
        root.keyboardLayoutGuide.usesBottomSafeArea = NO;
    }
    view.keyboardDismissMode = UIScrollViewKeyboardDismissModeInteractive;
    keyboardFollowView = view;
    keyboardFollowed = keyboardGuideOverlap(window);
    if (keyboardFrames == nil) {
        // the link retains the target
        keyboardFrames = [CADisplayLink displayLinkWithTarget:[[MobileFxKeyboardFrameTarget alloc] init] selector:@selector(frame:)];
        float fastest = (window.windowScene.screen ?: UIScreen.mainScreen).maximumFramesPerSecond;
        keyboardFrames.preferredFrameRateRange = CAFrameRateRangeMake(MAX(fastest / 2, 60), fastest, fastest);
        [keyboardFrames addToRunLoop:NSRunLoop.mainRunLoop forMode:NSRunLoopCommonModes];
    }
    keyboardFrames.paused = NO;
    return 1;
}

/* Scroll to top */

// UIKit scrolls to the top after a tap on the status bar only if exactly one scroll view on the screen has
// scrollsToTop. It asks the delegate only if the content is not at the top (UIScrollView.scrollsToTop). The glass views
// are scroll views, so scrollsToTop is turned off for them. Instead, there is a scroll view without a height at the top
// of the glass window. It has a fixed offset, forwards the tap to the shell, and never scrolls, as
// FlutterViewController does in Flutter
@interface MobileFxStatusBarDelegate : NSObject <UIScrollViewDelegate>
@end

@implementation MobileFxStatusBarDelegate

- (BOOL)scrollViewShouldScrollToTop:(UIScrollView *)scrollView {
    mobilefx_host_scroll_to_top(mobile_platform_thread());
    return NO;
}

@end

static IMP glassDidMoveToWindow;

static void movedWithoutScrollToTop(UIScrollView *view, SEL _cmd) {
    ((void (*)(id, SEL)) glassDidMoveToWindow)(view, _cmd);
    view.scrollsToTop = NO;
}

__attribute__((constructor)) static void disableScrollToTopOfGlassViews(void) {
    Class view = objc_getClass("GlassViewGL");
    Method moved = class_getInstanceMethod(view, @selector(didMoveToWindow));
    if (view == nil || moved == NULL) {
        return;
    }
    glassDidMoveToWindow = method_getImplementation(moved);
    class_replaceMethod(view, @selector(didMoveToWindow), (IMP) movedWithoutScrollToTop, method_getTypeEncoding(moved));
}

static UIScrollView *statusBarTaps;
static MobileFxStatusBarDelegate *statusBarDelegate; // kept here, because the scroll view only holds its delegate weakly

static void installStatusBarTaps(UIWindow *window) {
    if (![window isKindOfClass:objc_getClass("GlassMainWindow")] || statusBarTaps.window == window) {
        return;
    }
    if (statusBarTaps == nil) {
        statusBarDelegate = [[MobileFxStatusBarDelegate alloc] init];
        statusBarTaps = [[UIScrollView alloc] init];
        statusBarTaps.autoresizingMask = UIViewAutoresizingFlexibleWidth;
        statusBarTaps.contentSize = CGSizeMake(2, 2);
        statusBarTaps.delegate = statusBarDelegate;
    }
    statusBarTaps.frame = CGRectMake(0, 0, window.bounds.size.width, 0);
    statusBarTaps.contentOffset = CGPointMake(2, 2);
    [window addSubview:statusBarTaps];
}

// The parent of the native views, which has the size of the window. A touch between the native views passes through to
// the views below, as if the native views were added to the window directly
@interface MobileFxNativeViewParent : UIView
@end

@implementation MobileFxNativeViewParent

- (UIView *)hitTest:(CGPoint)point withEvent:(UIEvent *)event {
    UIView *hit = [super hitTest:point withEvent:event];
    return hit == self ? nil : hit;
}

@end

// The view controller for the parent of the native views. WebKit presents the menu of the file picker, the picker, and
// fullscreen video from the view controller above the web view, and does nothing without one. This controller is not a
// child of the root controller for two reasons. UIKit throws if the view of a child is not inside the view of the
// parent, and glass treats every view inside the root view as a stage (GlassViewController.m:55). The view of this
// controller has the edge swipe for touches on native views, similar to the view of a navigation controller in UIKit.
// Touches on glass views do not go through this view, so JavaFX handles their swipes
@interface MobileFxNativeViewsController : UIViewController <UIGestureRecognizerDelegate>
@end

static __weak UIView *nativeViewsHost;

@implementation MobileFxNativeViewsController {
    CGPoint edgeStart; // in the points of the host view, where the finger of the edge swipe went down
}

- (void)loadView {
    UIView *view = [[MobileFxNativeViewParent alloc] init];
    view.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    view.backgroundColor = UIColor.clearColor;
    self.view = view;
    UIScreenEdgePanGestureRecognizer *edge = [[UIScreenEdgePanGestureRecognizer alloc] initWithTarget:self action:@selector(edgeSwiped:)];
    edge.edges = UIRectEdgeLeft;
    edge.maximumNumberOfTouches = 1;
    edge.delegate = self;
    [view addGestureRecognizer:edge];
}

- (void)edgeSwiped:(UIScreenEdgePanGestureRecognizer *)edge {
    void *thread = mobile_platform_thread();
    CGPoint finger = [edge locationInView:nativeViewsHost];
    switch (edge.state) {
        case UIGestureRecognizerStateBegan:
            mobilefx_host_edge_swipe(thread, TOUCH_PRESS, edgeStart.x, edgeStart.y);
            mobilefx_host_edge_swipe(thread, TOUCH_MOVE, finger.x, finger.y);
            break;
        case UIGestureRecognizerStateChanged:
            mobilefx_host_edge_swipe(thread, TOUCH_MOVE, finger.x, finger.y);
            break;
        case UIGestureRecognizerStateEnded:
        case UIGestureRecognizerStateCancelled:
            mobilefx_host_edge_swipe(thread, TOUCH_LIFT, finger.x, finger.y);
            break;
        default:
            break;
    }
}

- (BOOL)gestureRecognizer:(UIGestureRecognizer *)recognizer shouldReceiveTouch:(UITouch *)touch {
    if (recognizer.numberOfTouches == 0) {
        edgeStart = [touch locationInView:nativeViewsHost];
    }
    return YES;
}

// A finger that moves up or down at least as far as across belongs to the native view. The swipe of the shell with the
// JavaFX mouse has the same rule. A fast fling begins before the finger has moved, so no movement counts as a swipe
- (BOOL)gestureRecognizerShouldBegin:(UIGestureRecognizer *)recognizer {
    CGPoint finger = [recognizer locationInView:nativeViewsHost];
    double across = finger.x - edgeStart.x;
    double upOrDown = fabs(finger.y - edgeStart.y);
    if ((across != 0 || upOrDown != 0) && upOrDown >= across) {
        return NO;
    }
    return mobilefx_host_edge_swipe_may_start(mobile_platform_thread(), edgeStart.x, edgeStart.y) != 0;
}

// The scroll views and pans of the native views wait for the edge swipe, which fails immediately if the finger is not
// at the edge
- (BOOL)gestureRecognizer:(UIGestureRecognizer *)recognizer
        shouldBeRequiredToFailByGestureRecognizer:(UIGestureRecognizer *)other {
    return [other isKindOfClass:UIPanGestureRecognizer.class];
}

@end

static MobileFxNativeViewsController *nativeViewsController;

// Native views go below the host view of glass and show through the holes of the transparent stage
static void installNativeViewParent(UIWindow *window) {
    UIView *host = window.rootViewController.view;
    if (host == nil || host == nativeViewsHost || ![host isKindOfClass:objc_getClass("GlassMainView")]) {
        return;
    }
    nativeViewsHost = host;
    __weak UIView *weakHost = host;
    mobile_platform_native_view_set_parent(^(UIView *view) {
        UIView *glassHost = weakHost;
        if (nativeViewsController == nil) {
            nativeViewsController = [[MobileFxNativeViewsController alloc] init];
        }
        MobileFxNativeViewsController *controller = nativeViewsController;
        if (glassHost.superview != nil && controller.view.superview != glassHost.superview) {
            // at the origin of the window, so the frames of the native views stay in window points
            controller.view.frame = glassHost.superview.bounds;
            [glassHost.superview insertSubview:controller.view belowSubview:glassHost];
        }
        [controller.view addSubview:view];
    });
}

/* Touches of native views */

// The view that the touches of a gesture in progress went to, nil for a new gesture. A touch that ends in the same
// event as a new finger goes down still counts. Glass makes any touch of the event its mouse (GlassViewDelegate.m:118),
// and a touch that never ends on its view stays the mouse for good, so no later tap would reach JavaFX
static UIView *gestureView(UIView *host, UIEvent *event) {
    for (UITouch *touch in event.allTouches) {
        if (touch.view != nil && touch.window == host.window) {
            return touch.view;
        }
    }
    return nil;
}

static IMP glassHostHitTest;
// The view that the first finger of the latest touch event went to, nil for glass. Other fingers that go down in the
// same event go there too. A query without an event picks the view again
static __weak UIView *pickedView;
static NSTimeInterval pickedTime = -1;

// The first finger of a gesture goes to the native view whose hole JavaFX picks at its position. Fingers that join
// later go to the same view. The point is in the points of the host view, which are the scene px of the screen
static UIView *hitTestWithNativeViews(UIView *host, SEL _cmd, CGPoint point, UIEvent *event) {
    UIView *hit = ((UIView *(*)(id, SEL, CGPoint, UIEvent *)) glassHostHitTest)(host, _cmd, point, event);
    if (hit == nil || event.type != UIEventTypeTouches || !mobile_platform_native_view_any_shown()) {
        return hit;
    }
    UIView *gesture = gestureView(host, event);
    if (gesture != nil) {
        return [gesture isDescendantOfView:host] ? hit : gesture;
    }
    if (event == nil || event.timestamp != pickedTime) {
        pickedTime = event.timestamp;
        UIView *view = mobile_platform_native_view_at(host, point.x, point.y) == 0 ? nil
                : mobile_platform_native_view_get(mobilefx_host_native_view_pick(mobile_platform_thread(), point.x, point.y));
        pickedView = view == nil ? nil : [view hitTest:[view convertPoint:point fromView:host] withEvent:event];
    }
    return pickedView ?: hit;
}

__attribute__((constructor)) static void installNativeViewHitTest(void) {
    Class host = objc_getClass("GlassMainView");
    Method hitTest = class_getInstanceMethod(host, @selector(hitTest:withEvent:));
    if (host == nil || hitTest == NULL) {
        return;
    }
    glassHostHitTest = method_getImplementation(hitTest);
    class_replaceMethod(host, @selector(hitTest:withEvent:), (IMP) hitTestWithNativeViews, method_getTypeEncoding(hitTest));
}

// Called by HostBridge, on the thread that first used it
void mobilefx_host_observe(void) {
    if (!NSThread.isMainThread) {
        // UIKit is asked on the main thread. This does not wait, since the main thread may be waiting for this thread
        dispatch_async(dispatch_get_main_queue(), ^{
            mobilefx_host_observe();
        });
        return;
    }
    // also sent when the keyboard hides, with an end frame below the window
    [NSNotificationCenter.defaultCenter addObserverForName:UIKeyboardWillChangeFrameNotification object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
        CGRect end = [notification.userInfo[UIKeyboardFrameEndUserInfoKey] CGRectValue];
        if ([notification.userInfo[UIKeyboardIsLocalUserInfoKey] boolValue]) {
            keyboardDocked = CGRectGetHeight(end) > DOCKED_MIN_HEIGHT && CGRectGetMinY(end) < CGRectGetHeight(UIScreen.mainScreen.bounds);
        }
        if (!keyboardReshown) {
            sendKeyboard(notification);
        }
    }];
    for (NSNotificationName shown in @[UIWindowDidBecomeVisibleNotification, UIWindowDidBecomeKeyNotification]) {
        [NSNotificationCenter.defaultCenter addObserverForName:shown object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            installTouchRecognizer(notification.object);
            installStatusBarTaps(notification.object);
            installNativeViewParent(notification.object);
        }];
    }
    [NSNotificationCenter.defaultCenter addObserverForName:UIApplicationDidBecomeActiveNotification object:nil
                                                     queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
        repaintGlassViews(glassWindow());
    }];
    installTouchRecognizer(glassWindow());
    installStatusBarTaps(glassWindow());
    installNativeViewParent(glassWindow());
    installSafeAreaListener();
    sendSafeArea(YES);
}

/* Text input */

// Entry points of TextInput.java
void mobilefx_host_text_edited(void *thread, int basedOn, const unichar *chars, int length,
                               int selectionStart, int selectionEnd, int composingStart, int composingEnd);
void mobilefx_host_text_key(void *thread, int key);
void mobilefx_host_text_bounds(void *thread, int start, int end, double *bounds);
void mobilefx_host_text_node_bounds(void *thread, double *bounds);

// TextInput.java
#define TEXT_NONE 0
#define TEXT_TEXT 1
#define TEXT_PASSWORD 2
#define TEXT_NUMBER 3
#define TEXT_DECIMAL 4
#define TEXT_SIGNED_DECIMAL 5
#define TEXT_PHONE 6
#define TEXT_EMAIL 7
#define TEXT_URL 8
#define TEXT_DATE 9
#define TEXT_ONE_TIME_CODE 10
#define TEXT_CHARACTERS 11
#define RETURN_DEFAULT 0
#define RETURN_DONE 1
#define RETURN_GO 2
#define RETURN_SEARCH 3
#define RETURN_SEND 4
#define RETURN_NEXT 5
#define CAPS_WORDS 1
#define CAPS_SENTENCES 2
#define CAPS_CHARACTERS 3
#define CONTENT_USERNAME 1
#define CONTENT_PASSWORD 2
#define CONTENT_NEW_PASSWORD 3
#define CONTENT_ONE_TIME_CODE 4
#define CONTENT_EMAIL 5
#define CONTENT_PHONE 6
#define CONTENT_URL 7
#define CONTENT_NAME 8
#define CONTENT_GIVEN_NAME 9
#define CONTENT_FAMILY_NAME 10
#define CONTENT_STREET_ADDRESS 11
#define CONTENT_POSTAL_CODE 12
#define CONTENT_CREDIT_CARD_NUMBER 13
#define KEY_ENTER 1
#define KEY_BACKSPACE 2
#define KEY_SHIFT_ENTER 3

@interface MobileFxTextPosition : UITextPosition
@property (nonatomic) NSUInteger index;
@end

@implementation MobileFxTextPosition
+ (instancetype)at:(NSUInteger)index {
    MobileFxTextPosition *position = [[MobileFxTextPosition alloc] init];
    position.index = index;
    return position;
}
@end

@interface MobileFxTextRange : UITextRange
@property (nonatomic) NSRange range;
@end

@implementation MobileFxTextRange
+ (instancetype)of:(NSRange)range {
    MobileFxTextRange *textRange = [[MobileFxTextRange alloc] init];
    textRange.range = range;
    return textRange;
}
- (UITextPosition *)start {
    return [MobileFxTextPosition at:self.range.location];
}
- (UITextPosition *)end {
    return [MobileFxTextPosition at:NSMaxRange(self.range)];
}
- (BOOL)isEmpty {
    return self.range.length == 0;
}
@end

// The editor for the software keyboard. It has the text, selection, and marked text of the node that is focused in
// JavaFX, as sent by TextInput. UIKit edits them with corrections, predictions, and compositions, and every resulting
// state is sent back to the image. The editor has the frame of the node but draws nothing, because JavaFX draws the
// text.
@interface MobileFxTextInput : UIView <UITextInput>
@property (nonatomic) int kind;
@property (nonatomic) int returnKey;
@property (nonatomic) int autocorrect; // 1 for corrections and predictions
@property (nonatomic) int capitalization;
@property (nonatomic) int contentType;
@property (nonatomic) int accessory; // 1 for the bar with Done over the keyboard
@property (nonatomic) int multiLine; // 1 for a TextArea, whose default return key is a new line
@property (nonatomic) int version; // the version of the node state that the edits are based on
@property (nonatomic) BOOL secured; // a secure field used this responder
@property (nonatomic) int readerIdent; // the id of the screen reader element that the editor replaces, 0 for none
- (void)setText:(NSString *)state selection:(NSRange)selection;
- (MobileFxTextInput *)replaceWithNewEditor;
- (void)moveOverNode;
@end

@implementation MobileFxTextInput {
    NSMutableString *text;
    NSRange selected;
    NSRange marked; // NSNotFound without marked text
    UITextInputStringTokenizer *wordsAndLines;
    UIToolbar *bar;
}

@synthesize inputDelegate;
@synthesize markedTextStyle;

- (instancetype)init {
    self = [super initWithFrame:CGRectZero];
    text = [NSMutableString string];
    marked = NSMakeRange(NSNotFound, 0);
    self.userInteractionEnabled = NO;
    return self;
}

- (BOOL)canBecomeFirstResponder {
    return self.kind != TEXT_NONE;
}

- (UIView *)inputAccessoryView {
    if (!self.accessory) {
        return nil;
    }
    if (bar == nil) {
        // UIKit stretches the accessory to the width of the keyboard
        bar = [[UIToolbar alloc] initWithFrame:CGRectZero];
        UIBarButtonItem *done = [[UIBarButtonItem alloc] initWithBarButtonSystemItem:UIBarButtonSystemItemDone
                                                                              target:self action:@selector(done:)];
        bar.items = @[[UIBarButtonItem flexibleSpaceItem], done];
        [bar sizeToFit];
    }
    return bar;
}

// Closes the keyboard. The focus stays in JavaFX, and a tap on the node opens the keyboard again
- (void)done:(UIBarButtonItem *)item {
    [self resignFirstResponder];
}

// Takes the current state of the node, which has no marked text
- (void)setText:(NSString *)state selection:(NSRange)selection {
    BOOL kept = [state isEqualToString:text] && marked.location == NSNotFound;
    if (kept) {
        [self.inputDelegate selectionWillChange:self];
        selected = selection;
        [self.inputDelegate selectionDidChange:self];
        return;
    }
    [self.inputDelegate textWillChange:self];
    [text setString:state];
    selected = selection;
    marked = NSMakeRange(NSNotFound, 0);
    [self.inputDelegate textDidChange:self];
}

// AutoFill keeps offering passwords on a responder that was used by a secure field. The keyboard then tries to present
// UIKeyboardHiddenViewController_Autofill over every plain field. A new editor with the same state avoids this
- (MobileFxTextInput *)replaceWithNewEditor {
    MobileFxTextInput *fresh = [[MobileFxTextInput alloc] init];
    [fresh->text setString:text];
    fresh->selected = selected;
    fresh.version = self.version;
    [self resignFirstResponder];
    [self removeFromSuperview];
    return fresh;
}

- (void)send {
    NSUInteger length = text.length;
    unichar *chars = malloc(sizeof(unichar) * MAX(length, 1));
    if (chars == NULL) {
        return;
    }
    [text getCharacters:chars range:NSMakeRange(0, length)];
    BOOL marks = marked.location != NSNotFound;
    mobilefx_host_text_edited(mobile_platform_thread(), self.version, chars, (int) length, (int) selected.location, (int) NSMaxRange(selected),
            marks ? (int) marked.location : -1, marks ? (int) NSMaxRange(marked) : -1);
    free(chars);
}

// Replaces the range, puts the caret after the new text, and clears the marked text
- (void)replace:(NSRange)range with:(NSString *)replacement {
    [text replaceCharactersInRange:range withString:replacement];
    selected = NSMakeRange(range.location + replacement.length, 0);
    marked = NSMakeRange(NSNotFound, 0);
}

- (NSRange)clamped:(NSRange)range {
    NSUInteger from = MIN(range.location, text.length);
    return NSMakeRange(from, MIN(range.length, text.length - from));
}

/* UIKeyInput */

- (BOOL)hasText {
    return text.length > 0;
}

// A new line goes to JavaFX as the Enter key, which fires the action of a text field. Return on a single-line node and
// Done on a multi-line node then close the keyboard, but the focus stays. A multi-line node keeps the keyboard for Go,
// Search, and Send, like the default keyboard actions in Compose. After Next the image moves the focus and the keyboard
// stays up
- (void)insertText:(NSString *)inserted {
    if ([inserted isEqualToString:@"\n"]) {
        mobilefx_host_text_key(mobile_platform_thread(), KEY_ENTER);
        if (self.multiLine ? self.returnKey == RETURN_DONE : self.returnKey != RETURN_NEXT) {
            [self resignFirstResponder];
        }
        return;
    }
    [self replace:marked.location != NSNotFound ? marked : selected with:inserted];
    [self send];
}

// A hardware Shift+Return in a multi-line node with an action key inserts a new line and keeps the keyboard. A plain
// Return goes to insertText. For other nodes and while text is marked, Shift+Return is left to the keyboard, which
// commits a composition
- (NSArray<UIKeyCommand *> *)keyCommands {
    if (!self.multiLine || self.returnKey == RETURN_DEFAULT || marked.location != NSNotFound) {
        return @[];
    }
    UIKeyCommand *command = [UIKeyCommand keyCommandWithInput:@"\r" modifierFlags:UIKeyModifierShift
                                                       action:@selector(shiftReturn:)];
    command.wantsPriorityOverSystemBehavior = YES;
    return @[command];
}

- (void)shiftReturn:(UIKeyCommand *)command {
    mobilefx_host_text_key(mobile_platform_thread(), KEY_SHIFT_ENTER);
}

// A node that does not share its text may have more before the caret than the editor knows of
- (void)deleteBackward {
    NSRange range = marked.location != NSNotFound ? marked : selected;
    if (range.length == 0) {
        if (range.location == 0) {
            mobilefx_host_text_key(mobile_platform_thread(), KEY_BACKSPACE);
            return;
        }
        range = [text rangeOfComposedCharacterSequenceAtIndex:range.location - 1];
    }
    [self replace:range with:@""];
    [self send];
}

/* UITextInput: the text */

- (NSString *)textInRange:(UITextRange *)range {
    return [text substringWithRange:[self clamped:((MobileFxTextRange *) range).range]];
}

- (void)replaceRange:(UITextRange *)range withText:(NSString *)replacement {
    [self replace:[self clamped:((MobileFxTextRange *) range).range] with:replacement];
    [self send];
}

- (UITextRange *)selectedTextRange {
    return [MobileFxTextRange of:selected];
}

- (void)setSelectedTextRange:(UITextRange *)range {
    selected = [self clamped:((MobileFxTextRange *) range).range];
    [self send];
}

- (UITextRange *)markedTextRange {
    return marked.location == NSNotFound ? nil : [MobileFxTextRange of:marked];
}

- (void)setMarkedText:(NSString *)markedText selectedRange:(NSRange)selectedRange {
    NSString *replacement = markedText == nil ? @"" : markedText;
    NSRange range = marked.location != NSNotFound ? marked : selected;
    [text replaceCharactersInRange:range withString:replacement];
    marked = replacement.length == 0 ? NSMakeRange(NSNotFound, 0) : NSMakeRange(range.location, replacement.length);
    selected = NSMakeRange(range.location + MIN(selectedRange.location, replacement.length), 0);
    selected.length = MIN(selectedRange.length, range.location + replacement.length - selected.location);
    [self send];
}

// Inline predictions come as marked text with the predicted rest after the selection
- (void)setAttributedMarkedText:(NSAttributedString *)markedText selectedRange:(NSRange)selectedRange {
    [self setMarkedText:markedText.string selectedRange:selectedRange];
}

- (void)unmarkText {
    if (marked.location != NSNotFound) {
        marked = NSMakeRange(NSNotFound, 0);
        [self send];
    }
}

/* UITextInput: positions */

- (UITextPosition *)beginningOfDocument {
    return [MobileFxTextPosition at:0];
}

- (UITextPosition *)endOfDocument {
    return [MobileFxTextPosition at:text.length];
}

- (UITextRange *)textRangeFromPosition:(UITextPosition *)fromPosition toPosition:(UITextPosition *)toPosition {
    NSUInteger from = ((MobileFxTextPosition *) fromPosition).index;
    NSUInteger to = ((MobileFxTextPosition *) toPosition).index;
    return [MobileFxTextRange of:NSMakeRange(MIN(from, to), MAX(from, to) - MIN(from, to))];
}

- (UITextPosition *)positionFromPosition:(UITextPosition *)position offset:(NSInteger)offset {
    NSInteger index = (NSInteger) ((MobileFxTextPosition *) position).index + offset;
    return index < 0 || index > (NSInteger) text.length ? nil : [MobileFxTextPosition at:index];
}

// The keyboard sees a single line, so up is back and down is forward
- (UITextPosition *)positionFromPosition:(UITextPosition *)position inDirection:(UITextLayoutDirection)direction offset:(NSInteger)offset {
    BOOL back = direction == UITextLayoutDirectionLeft || direction == UITextLayoutDirectionUp;
    return [self positionFromPosition:position offset:back ? -offset : offset];
}

- (NSComparisonResult)comparePosition:(UITextPosition *)position toPosition:(UITextPosition *)other {
    NSUInteger a = ((MobileFxTextPosition *) position).index;
    NSUInteger b = ((MobileFxTextPosition *) other).index;
    return a < b ? NSOrderedAscending : a > b ? NSOrderedDescending : NSOrderedSame;
}

- (NSInteger)offsetFromPosition:(UITextPosition *)from toPosition:(UITextPosition *)toPosition {
    return (NSInteger) ((MobileFxTextPosition *) toPosition).index - (NSInteger) ((MobileFxTextPosition *) from).index;
}

- (id<UITextInputTokenizer>)tokenizer {
    if (wordsAndLines == nil) {
        wordsAndLines = [[UITextInputStringTokenizer alloc] initWithTextInput:self];
    }
    return wordsAndLines;
}

- (UITextPosition *)positionWithinRange:(UITextRange *)range farthestInDirection:(UITextLayoutDirection)direction {
    BOOL back = direction == UITextLayoutDirectionLeft || direction == UITextLayoutDirectionUp;
    return back ? range.start : range.end;
}

- (UITextRange *)characterRangeByExtendingPosition:(UITextPosition *)position inDirection:(UITextLayoutDirection)direction {
    NSUInteger index = ((MobileFxTextPosition *) position).index;
    BOOL back = direction == UITextLayoutDirectionLeft || direction == UITextLayoutDirectionUp;
    return [MobileFxTextRange of:back ? NSMakeRange(0, index) : NSMakeRange(index, text.length - index)];
}

- (NSWritingDirection)baseWritingDirectionForPosition:(UITextPosition *)position inDirection:(UITextStorageDirection)direction {
    return NSWritingDirectionNatural;
}

- (void)setBaseWritingDirection:(NSWritingDirection)writingDirection forRange:(UITextRange *)range {
}

/* UITextInput: where JavaFX draws the text, for what the system shows next to it */

- (CGRect)boundsOf:(NSRange)range {
    double bounds[4] = {0, 0, 0, 0};
    mobilefx_host_text_bounds(mobile_platform_thread(), (int) range.location, (int) NSMaxRange(range), bounds);
    return [self convertRect:CGRectMake(bounds[0], bounds[1], bounds[2], bounds[3]) fromView:nil];
}

// Moves the editor over the node, because iPadOS points the floating number pad at it
- (void)moveOverNode {
    double bounds[4] = {0, 0, 0, 0};
    mobilefx_host_text_node_bounds(mobile_platform_thread(), bounds);
    CGRect node = CGRectMake(bounds[0], bounds[1], bounds[2], bounds[3]);
    if (!CGRectIsEmpty(node) && self.superview != nil) {
        self.frame = [self.superview convertRect:node fromView:nil];
    }
}

- (CGRect)firstRectForRange:(UITextRange *)range {
    return [self boundsOf:((MobileFxTextRange *) range).range];
}

- (CGRect)caretRectForPosition:(UITextPosition *)position {
    return [self boundsOf:NSMakeRange(((MobileFxTextPosition *) position).index, 0)];
}

- (NSArray<UITextSelectionRect *> *)selectionRectsForRange:(UITextRange *)range {
    return @[];
}

// Touches go to JavaFX, which puts the caret itself
- (UITextPosition *)closestPositionToPoint:(CGPoint)point {
    return [MobileFxTextPosition at:NSMaxRange(selected)];
}

- (UITextPosition *)closestPositionToPoint:(CGPoint)point withinRange:(UITextRange *)range {
    return range.end;
}

- (UITextRange *)characterRangeAtPoint:(CGPoint)point {
    return nil;
}

/* UITextInputTraits */

- (BOOL)isSecureTextEntry {
    return self.kind == TEXT_PASSWORD;
}

- (UIKeyboardType)keyboardType {
    switch (self.kind) {
        case TEXT_NUMBER: return UIKeyboardTypeNumberPad;
        // the number pad of the iPad floats without the bar that offers the code from a message
        case TEXT_ONE_TIME_CODE: return UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad
                ? UIKeyboardTypeDefault : UIKeyboardTypeNumberPad;
        case TEXT_DECIMAL: return UIKeyboardTypeDecimalPad;
        case TEXT_SIGNED_DECIMAL: return UIKeyboardTypeNumbersAndPunctuation;
        case TEXT_PHONE: return UIKeyboardTypePhonePad;
        case TEXT_EMAIL: return UIKeyboardTypeEmailAddress;
        case TEXT_URL: return UIKeyboardTypeURL;
        case TEXT_DATE: return UIKeyboardTypeNumbersAndPunctuation;
        case TEXT_CHARACTERS: return UIKeyboardTypeASCIICapable;
        default: return UIKeyboardTypeDefault;
    }
}

- (UIReturnKeyType)returnKeyType {
    switch (self.returnKey) {
        case RETURN_DONE: return UIReturnKeyDone;
        case RETURN_GO: return UIReturnKeyGo;
        case RETURN_SEARCH: return UIReturnKeySearch;
        case RETURN_SEND: return UIReturnKeySend;
        case RETURN_NEXT: return UIReturnKeyNext;
        default: return UIReturnKeyDefault;
    }
}

- (UITextAutocorrectionType)autocorrectionType {
    return self.autocorrect ? UITextAutocorrectionTypeDefault : UITextAutocorrectionTypeNo;
}

- (UITextSpellCheckingType)spellCheckingType {
    return self.autocorrect ? UITextSpellCheckingTypeDefault : UITextSpellCheckingTypeNo;
}

- (UITextSmartQuotesType)smartQuotesType {
    return self.autocorrect ? UITextSmartQuotesTypeDefault : UITextSmartQuotesTypeNo;
}

- (UITextSmartDashesType)smartDashesType {
    return self.autocorrect ? UITextSmartDashesTypeDefault : UITextSmartDashesTypeNo;
}

- (UITextAutocapitalizationType)autocapitalizationType {
    switch (self.capitalization) {
        case CAPS_WORDS: return UITextAutocapitalizationTypeWords;
        case CAPS_SENTENCES: return UITextAutocapitalizationTypeSentences;
        case CAPS_CHARACTERS: return UITextAutocapitalizationTypeAllCharacters;
        default: return UITextAutocapitalizationTypeNone;
    }
}

// What the system fills in from the passwords, contact card, and messages of the user
- (UITextContentType)textContentType {
    switch (self.contentType) {
        case CONTENT_USERNAME: return UITextContentTypeUsername;
        case CONTENT_PASSWORD: return UITextContentTypePassword;
        case CONTENT_NEW_PASSWORD: return UITextContentTypeNewPassword;
        case CONTENT_ONE_TIME_CODE: return UITextContentTypeOneTimeCode;
        case CONTENT_EMAIL: return UITextContentTypeEmailAddress;
        case CONTENT_PHONE: return UITextContentTypeTelephoneNumber;
        case CONTENT_URL: return UITextContentTypeURL;
        case CONTENT_NAME: return UITextContentTypeName;
        case CONTENT_GIVEN_NAME: return UITextContentTypeGivenName;
        case CONTENT_FAMILY_NAME: return UITextContentTypeFamilyName;
        case CONTENT_STREET_ADDRESS: return UITextContentTypeStreetAddressLine1;
        case CONTENT_POSTAL_CODE: return UITextContentTypePostalCode;
        case CONTENT_CREDIT_CARD_NUMBER: return UITextContentTypeCreditCardNumber;
        default: return nil;
    }
}

- (UITextInlinePredictionType)inlinePredictionType API_AVAILABLE(ios(17.0)) {
    return self.kind == TEXT_TEXT && self.autocorrect ? UITextInlinePredictionTypeYes : UITextInlinePredictionTypeNo;
}

// Allows only the Writing Tools panel. The result replaces the selection as plain text
- (UIWritingToolsBehavior)writingToolsBehavior API_AVAILABLE(ios(18.0)) {
    return self.kind == TEXT_TEXT ? UIWritingToolsBehaviorLimited : UIWritingToolsBehaviorNone;
}

- (UIWritingToolsResultOptions)allowedWritingToolsResultOptions API_AVAILABLE(ios(18.0)) {
    return UIWritingToolsResultPlainText;
}

@end

static MobileFxTextInput *textInput;

static BOOL refuseFirstResponder(id window, SEL _cmd) {
    return NO;
}

// Glass makes its window the first responder for a text control, with a keyboard that only types ASCII into
// it key by key. The editor replaces it
static MobileFxTextInput *editor(void) {
    if (textInput == nil) {
        textInput = [[MobileFxTextInput alloc] init];
        Class glass = objc_getClass("GlassWindow");
        SEL selector = @selector(canBecomeFirstResponder);
        Method inherited = class_getInstanceMethod(glass, selector);
        if (inherited != NULL) {
            class_replaceMethod(glass, selector, (IMP) refuseFirstResponder, method_getTypeEncoding(inherited));
        }
    }
    UIWindow *window = glassWindow();
    if (textInput.window != window) {
        [window addSubview:textInput];
    }
    return textInput;
}

// Called by TextInput on the FX thread. This is the main thread, where the calls of the keyboard also arrive
void mobilefx_host_text_state(int version, const unichar *chars, int length, int selectionStart, int selectionEnd) {
    MobileFxTextInput *input = editor();
    input.version = version;
    NSString *state = [NSString stringWithCharacters:chars length:length];
    NSUInteger from = MIN(selectionStart, length);
    [input setText:state selection:NSMakeRange(from, MIN(selectionEnd, length) - from)];
    [input moveOverNode];
}

// Called by TextInput on the FX thread. The keyboard does not reload if only multiLine changes, because the look of the
// return key does not depend on it.
void mobilefx_host_text_input(int kind, int returnKey, int autocorrect, int capitalization, int contentType, int accessory, int multiLine) {
    MobileFxTextInput *input = editor();
    if (kind == TEXT_NONE) {
        [input resignFirstResponder];
        input.kind = kind;
        input.accessory = accessory;
        return;
    }
    if (kind == TEXT_PASSWORD || contentType == CONTENT_PASSWORD || contentType == CONTENT_NEW_PASSWORD) {
        input.secured = YES;
    } else if (input.secured) {
        textInput = [input replaceWithNewEditor];
        input = editor();
    }
    BOOL sameKeyboard = input.kind == kind && input.returnKey == returnKey && input.autocorrect == autocorrect
            && input.capitalization == capitalization && input.contentType == contentType && input.accessory == accessory;
    input.kind = kind;
    input.returnKey = returnKey;
    input.autocorrect = autocorrect;
    input.capitalization = capitalization;
    input.contentType = contentType;
    input.accessory = accessory;
    input.multiLine = multiLine;
    [input moveOverNode];
    if (!input.isFirstResponder) {
        [input becomeFirstResponder];
    } else if (!sameKeyboard) {
        [input reloadInputViews];
    }
}

void mobilefx_host_text_show(void) {
    // iPadOS closes its floating number pad at a touch outside of it without telling anyone. Only becoming first
    // responder again brings it back
    int kind = textInput == nil ? TEXT_NONE : textInput.kind;
    BOOL pad = kind == TEXT_NUMBER || kind == TEXT_DECIMAL || kind == TEXT_PHONE;
    if (pad && textInput.isFirstResponder && !keyboardDocked && UIDevice.currentDevice.userInterfaceIdiom == UIUserInterfaceIdiomPad) {
        keyboardReshown = YES;
        [textInput resignFirstResponder];
        [textInput moveOverNode];
        [textInput becomeFirstResponder];
        keyboardReshown = NO;
        return;
    }
    if (textInput != nil && textInput.kind != TEXT_NONE && !textInput.isFirstResponder) {
        [textInput moveOverNode];
        [textInput becomeFirstResponder];
    }
}

/* Screen reader */

// Entry points of ScreenReader.java
void mobilefx_host_reader(void *thread, int on);
void mobilefx_host_reader_action(void *thread, int id, int action);

// AccessibleTree.java, the ordinals of Kind and the flags
enum { KIND_BUTTON, KIND_SWITCH, KIND_TOGGLE_BUTTON, KIND_CHECK_BOX, KIND_RADIO_BUTTON, KIND_TEXT_FIELD, KIND_TEXT,
       KIND_LIST_ITEM, KIND_LINK, KIND_SLIDER, KIND_TAB, KIND_POPUP_BUTTON, KIND_SPINNER,
       KIND_PROGRESS, KIND_NATIVE };
#define FLAG_DISABLED 1
#define FLAG_SELECTED 2
#define FLAG_FOCUSED 4
#define FLAG_INDETERMINATE 8
#define FLAG_HEADING 64
#define FLAG_LIVE 128
#define FLAG_NATIVE_CONTENT 256
#define ACTION_ACTIVATE 0
#define ACTION_INCREMENT 1
#define ACTION_DECREMENT 2
#define ACTION_ESCAPE 5

// Traits of UIKit that are not public. The trait of UISwitch makes VoiceOver read the values 1 and 0 of a switch as on
// and off. The traits of UITextField mark text entry and editing
static const UIAccessibilityTraits switchTrait = (UIAccessibilityTraits) 1 << 53;
static const UIAccessibilityTraits textEntryTrait = (UIAccessibilityTraits) 1 << 18;
static const UIAccessibilityTraits editingTrait = (UIAccessibilityTraits) 1 << 21;

// A node of the JavaFX scene sent by the image. It runs the actions requested by VoiceOver in the image
@interface MobileFxReaderElement : UIAccessibilityElement
@property (nonatomic) int ident;
@end

@implementation MobileFxReaderElement

- (BOOL)accessibilityActivate {
    mobilefx_host_reader_action(mobile_platform_thread(), self.ident, ACTION_ACTIVATE);
    return YES;
}

- (void)accessibilityIncrement {
    mobilefx_host_reader_action(mobile_platform_thread(), self.ident, ACTION_INCREMENT);
}

- (void)accessibilityDecrement {
    mobilefx_host_reader_action(mobile_platform_thread(), self.ident, ACTION_DECREMENT);
}

// The two-finger scrub. It closes the top menu, popover, or sheet, or goes back one page, similar to how UIKit
// dismisses a presented view controller or pops a pushed one
- (BOOL)accessibilityPerformEscape {
    mobilefx_host_reader_action(mobile_platform_thread(), self.ident, ACTION_ESCAPE);
    return YES;
}

@end

static NSMutableDictionary<NSNumber *, MobileFxReaderElement *> *readerElements;
static MobileFxReaderElement *editedField; // the focused text field of the last tree, nil for none

// While the editor is the first responder, it replaces the element of the focused text field, because a UITextField is
// both the responder and the element. XCUITest types into the element with the keyboard focus, and VoiceOver stays on
// the field that is being edited. Returns the object that took the place of the field, nil for no change
static id placeEditor(void) {
    NSArray *shown = glassWindow().accessibilityElements;
    if (editedField == nil || shown == nil) {
        textInput.readerIdent = 0;
        return nil;
    }
    NSUInteger at = [shown indexOfObjectPassingTest:^BOOL(id element, NSUInteger index, BOOL *stop) {
        return element == editedField || [element isKindOfClass:MobileFxTextInput.class];
    }];
    if (at == NSNotFound) {
        return nil;
    }
    id place = textInput != nil && textInput.isFirstResponder ? (id) textInput : editedField;
    BOOL moved = place == textInput ? textInput.readerIdent != editedField.ident : shown[at] != editedField;
    if (shown[at] != place) {
        if ([shown[at] isKindOfClass:MobileFxTextInput.class]) {
            ((MobileFxTextInput *) shown[at]).readerIdent = 0;
        }
        NSMutableArray *elements = [shown mutableCopy];
        elements[at] = place;
        glassWindow().accessibilityElements = elements;
    }
    if (place != textInput) {
        textInput.readerIdent = 0;
    } else {
        textInput.readerIdent = editedField.ident;
        textInput.accessibilityLabel = editedField.accessibilityLabel;
        textInput.accessibilityValue = editedField.accessibilityValue;
        textInput.accessibilityTraits = editedField.accessibilityTraits;
        textInput.accessibilityFrame = editedField.accessibilityFrame;
    }
    return moved ? place : nil;
}

static void updateEditorElement(void) {
    id placed = placeEditor();
    if (placed != nil) {
        UIAccessibilityPostNotification(UIAccessibilityLayoutChangedNotification, placed);
    }
}

// Makes the editor the element of the field that it replaces. If the keyboard is up without a tree, e.g., for XCUITest
// without -Dmobilefx.screenReader, the editor is a separate element at the caret
@implementation MobileFxTextInput (Reader)

- (BOOL)becomeFirstResponder {
    BOOL became = [super becomeFirstResponder];
    updateEditorElement();
    return became;
}

- (BOOL)resignFirstResponder {
    BOOL resigned = [super resignFirstResponder];
    updateEditorElement();
    return resigned;
}

- (BOOL)isAccessibilityElement {
    return self.readerIdent != 0 || self.isFirstResponder;
}

- (UIAccessibilityTraits)accessibilityTraits {
    return self.readerIdent != 0 ? [super accessibilityTraits] : textEntryTrait | editingTrait;
}

- (CGRect)accessibilityFrame {
    if (self.readerIdent != 0) {
        return [super accessibilityFrame];
    }
    return UIAccessibilityConvertFrameToScreenCoordinates([self caretRectForPosition:self.selectedTextRange.end], self);
}

- (BOOL)accessibilityActivate {
    if (self.readerIdent == 0) {
        return NO;
    }
    mobilefx_host_reader_action(mobile_platform_thread(), self.readerIdent, ACTION_ACTIVATE);
    return YES;
}

- (BOOL)accessibilityPerformEscape {
    if (self.readerIdent == 0) {
        return NO;
    }
    mobilefx_host_reader_action(mobile_platform_thread(), self.readerIdent, ACTION_ESCAPE);
    return YES;
}

@end

static void sendVoiceOverRunning(void) {
    mobilefx_host_reader(mobile_platform_thread(), UIAccessibilityIsVoiceOverRunning() ? 1 : 0);
}

// Called by ScreenReader on the FX thread
void mobilefx_host_reader_observe(void) {
    dispatch_async(dispatch_get_main_queue(), ^{
        [NSNotificationCenter.defaultCenter addObserverForName:UIAccessibilityVoiceOverStatusDidChangeNotification object:nil
                                                         queue:NSOperationQueue.mainQueue usingBlock:^(NSNotification *notification) {
            if (!UIAccessibilityIsVoiceOverRunning()) {
                // no tree follows, so the elements and native views of the last one are released now
                glassWindow().accessibilityElements = nil;
                readerElements = nil;
                editedField = nil;
            }
            sendVoiceOverRunning();
        }];
        sendVoiceOverRunning();
    });
}

// Called by ScreenReader on the FX thread. The glass window is the container of the elements. The frames of the
// elements are in window points, which are the screen px of JavaFX. An element keeps its object while the node lives,
// so the focus of VoiceOver stays on it across updates
void mobilefx_host_reader_tree(const unichar *chars, int length) {
    UIWindow *window = glassWindow();
    if (window == nil) {
        return;
    }
    NSString *encoded = [NSString stringWithCharacters:chars length:length];
    NSMutableArray *elements = [NSMutableArray array];
    NSMutableDictionary<NSNumber *, MobileFxReaderElement *> *kept = [NSMutableDictionary dictionary];
    NSUInteger reused = 0;
    NSString *announcement = nil;
    BOOL newPane = NO;
    editedField = nil;
    for (NSString *line in [encoded componentsSeparatedByString:@"\n"]) {
        NSArray<NSString *> *fields = [line componentsSeparatedByString:@"\t"];
        // UIKit does not read a title, but moves to the first element of a presented view controller
        if (fields.count == 2 && [fields[0] isEqualToString:@"pane"]) {
            newPane = YES;
            continue;
        }
        if (fields.count < 9) {
            continue;
        }
        NSNumber *ident = @(fields[0].intValue);
        int kind = fields[1].intValue;
        int flags = fields[2].intValue;
        CGRect frame = CGRectMake(fields[3].doubleValue, fields[4].doubleValue, fields[5].doubleValue, fields[6].doubleValue);
        NSString *label = fields[7];
        NSString *value = fields[8];

        // A native view below the glass view takes the place of the node. If the image flags it as having accessible
        // content, e.g., a web page or a map, VoiceOver enters the content. Any other native view is read as one
        // element with the text of the node
        if (kind == KIND_NATIVE) {
            UIView *view = mobile_platform_native_view_get(value.intValue);
            if (view == nil) {
                continue;
            }
            if ((flags & FLAG_NATIVE_CONTENT) != 0) {
                view.isAccessibilityElement = NO;
            } else {
                view.isAccessibilityElement = YES;
                view.accessibilityLabel = label.length > 0 ? label : nil;
            }
            [elements addObject:view];
            continue;
        }

        MobileFxReaderElement *element = readerElements[ident];
        if (element == nil) {
            element = [[MobileFxReaderElement alloc] initWithAccessibilityContainer:window];
            element.ident = ident.intValue;
            // the message of a snackbar, which is announced once when it appears
            if ((flags & FLAG_LIVE) != 0) {
                announcement = label;
            }
        } else {
            reused++;
        }
        BOOL selected = (flags & FLAG_SELECTED) != 0;
        UIAccessibilityTraits traits = UIAccessibilityTraitNone;
        switch (kind) {
            case KIND_BUTTON:
            case KIND_POPUP_BUTTON:
            case KIND_RADIO_BUTTON:
            case KIND_TAB:
                traits = UIAccessibilityTraitButton;
                break;
            case KIND_SWITCH:
                traits = UIAccessibilityTraitButton | switchTrait;
                value = selected ? @"1" : @"0";
                break;
            case KIND_TOGGLE_BUTTON:
            case KIND_CHECK_BOX:
                if (@available(iOS 17.0, *)) {
                    traits = UIAccessibilityTraitToggleButton;
                } else {
                    traits = UIAccessibilityTraitButton;
                }
                value = (flags & FLAG_INDETERMINATE) != 0 ? @"mixed" : selected ? @"1" : @"0";
                break;
            case KIND_TEXT_FIELD:
                traits = textEntryTrait | ((flags & FLAG_FOCUSED) != 0 ? editingTrait : 0);
                break;
            case KIND_TEXT:
                traits = UIAccessibilityTraitStaticText;
                break;
            case KIND_LINK:
                traits = UIAccessibilityTraitLink;
                break;
            case KIND_SLIDER:
            case KIND_SPINNER:
                traits = UIAccessibilityTraitAdjustable;
                break;
            case KIND_PROGRESS:
                traits = UIAccessibilityTraitUpdatesFrequently;
                break;
            default:
                break;
        }
        if (selected && kind != KIND_SWITCH && kind != KIND_TOGGLE_BUTTON && kind != KIND_CHECK_BOX) {
            traits |= UIAccessibilityTraitSelected;
        }
        if ((flags & FLAG_DISABLED) != 0) {
            traits |= UIAccessibilityTraitNotEnabled;
        }
        if ((flags & FLAG_HEADING) != 0) {
            traits |= UIAccessibilityTraitHeader;
        }
        element.accessibilityTraits = traits;
        element.accessibilityLabel = label;
        element.accessibilityValue = value.length > 0 ? value : nil;
        element.accessibilityFrameInContainerSpace = frame;
        [elements addObject:element];
        kept[ident] = element;
        if (kind == KIND_TEXT_FIELD && (flags & FLAG_FOCUSED) != 0 && editedField == nil) {
            editedField = element;
        }
    }
    NSUInteger before = readerElements.count;
    readerElements = kept;
    window.accessibilityElements = elements;
    // If the keyboard came up for a field, VoiceOver moves to the field, also on a new page. This matches a UITextField
    // that became the first responder
    id edited = placeEditor();
    if (newPane && elements.count > 0) {
        UIAccessibilityPostNotification(UIAccessibilityScreenChangedNotification, edited != nil ? edited : elements.firstObject);
    } else {
        // most of what was there is gone: another page
        BOOL newScreen = before > 0 && reused * 2 < before;
        UIAccessibilityPostNotification(newScreen ? UIAccessibilityScreenChangedNotification : UIAccessibilityLayoutChangedNotification, edited);
    }
    if (announcement != nil) {
        UIAccessibilityPostNotification(UIAccessibilityAnnouncementNotification, announcement);
    }
}

// Apple Intelligence's Writing Tools, iOS 18.2 and later
int mobilefx_host_writing_tools_available(void) {
    if (@available(iOS 18.2, *)) {
        return UIWritingToolsCoordinator.isWritingToolsAvailable;
    }
    return 0;
}

// Shows the panel for the selection. The result replaces the selection as plain text (writingToolsBehavior)
void mobilefx_host_writing_tools_show(void) {
    if (@available(iOS 18.2, *)) {
        if (textInput != nil && textInput.kind == TEXT_TEXT && textInput.isFirstResponder
                && [textInput canPerformAction:@selector(showWritingTools:) withSender:nil]) {
            [textInput showWritingTools:nil];
        }
    }
}

/* Frame counter */

// Presents and pulses since the label last read them
static atomic_int presents;
static atomic_int pulses;
static IMP eaglPresent; // the original, back in place while the label is hidden
static UIWindow *counterWindow; // main thread only, while shown
static UILabel *counterLabel;
static NSTimer *counterTimer;
static CFTimeInterval counterSince;

// Counts a present of the JavaFX renderer. Runs on the render thread
static BOOL countPresent(id context, SEL _cmd, NSUInteger target) {
    atomic_fetch_add(&presents, 1);
    return ((BOOL (*)(id, SEL, NSUInteger)) eaglPresent)(context, _cmd, target);
}

// Called by FrameCounter on the FX thread
void mobilefx_host_count_pulse(void) {
    atomic_fetch_add(&pulses, 1);
}

// Places the counter 72 pt below the top of the safe area and 12 pt from the right, also after a rotation. This is
// below the row of a top bar (44 pt with the iOS skin, 64 pt with the Android skin). DalvikFrameCounter has the same
// position
static void placeFrameCounter(void) {
    UIWindow *glass = glassWindow();
    if (counterWindow == nil || glass == nil) {
        return;
    }
    counterWindow.frame = CGRectMake(CGRectGetMaxX(glass.bounds) - glass.safeAreaInsets.right - 12 - 160,
                                     glass.safeAreaInsets.top + 72, 160, 22);
}

static IMP glassSizeTransition;

// Hides the counter while the glass window rotates or resizes, and places it again afterwards. Without this, the window
// of the counter showed a black block
static void sizeWillTransition(UIViewController *controller, SEL _cmd, CGSize size,
                               id<UIViewControllerTransitionCoordinator> coordinator) {
    ((void (*)(id, SEL, CGSize, id)) glassSizeTransition)(controller, _cmd, size, coordinator);
    if (counterWindow == nil) {
        return;
    }
    counterWindow.hidden = YES;
    [coordinator animateAlongsideTransition:nil completion:^(id<UIViewControllerTransitionCoordinatorContext> context) {
        placeFrameCounter();
        counterWindow.hidden = NO;
    }];
}

static void installSizeTransitionListener(void) {
    Class controller = objc_getClass("GlassViewController");
    SEL selector = @selector(viewWillTransitionToSize:withTransitionCoordinator:);
    Method inherited = class_getInstanceMethod(controller, selector);
    if (inherited == NULL || glassSizeTransition != NULL) {
        return;
    }
    glassSizeTransition = method_getImplementation(inherited);
    class_replaceMethod(controller, selector, (IMP) sizeWillTransition, method_getTypeEncoding(inherited));
}

// Shows the counter in a separate window over the glass window, so a new count redraws the label and never the JavaFX
// layer
void mobilefx_host_set_frame_counter_visible(int on) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindow *glass = glassWindow();
        Method present = class_getInstanceMethod(EAGLContext.class, @selector(presentRenderbuffer:));
        if (!on || glass == nil) {
            if (counterWindow == nil) {
                return;
            }
            // eaglPresent is not cleared, because the renderer may still be in countPresent
            method_setImplementation(present, eaglPresent);
            [counterTimer invalidate];
            counterTimer = nil;
            counterWindow.hidden = YES;
            counterWindow = nil;
            counterLabel = nil;
            return;
        }
        if (counterWindow != nil) {
            return;
        }
        eaglPresent = method_setImplementation(present, (IMP) countPresent);
        installSizeTransitionListener();
        counterWindow =[[UIWindow alloc] initWithWindowScene:glass.windowScene];
        counterWindow.windowLevel = UIWindowLevelNormal + 1;
        counterWindow.userInteractionEnabled = NO;
        placeFrameCounter();
        counterWindow.rootViewController = [[UIViewController alloc] init];
        counterLabel = [[UILabel alloc] initWithFrame:counterWindow.bounds];
        counterLabel.font = [UIFont monospacedDigitSystemFontOfSize:12 weight:UIFontWeightRegular];
        counterLabel.textColor = UIColor.whiteColor;
        counterLabel.backgroundColor = [UIColor colorWithWhite:0 alpha:0.6];
        counterLabel.textAlignment = NSTextAlignmentCenter;
        counterLabel.text = @"- fps (- pulses/s)";
        [counterWindow.rootViewController.view addSubview:counterLabel];
        counterWindow.hidden = NO;
        atomic_exchange(&presents, 0);
        atomic_exchange(&pulses, 0);
        counterSince = CACurrentMediaTime();
        // Updates four times a second, so a drop is visible immediately. The label only redraws if the text changed
        counterTimer = [NSTimer timerWithTimeInterval:0.25 repeats:YES block:^(NSTimer *timer) {
            CFTimeInterval now = CACurrentMediaTime();
            double seconds = MAX(0.001, now - counterSince);
            counterSince = now;
            NSString *text = [NSString stringWithFormat:@"%.0f fps (%.0f pulses/s)",
                              atomic_exchange(&presents, 0) / seconds, atomic_exchange(&pulses, 0) / seconds];
            if (![text isEqualToString:counterLabel.text]) {
                counterLabel.text = text;
            }
        }];
        [NSRunLoop.mainRunLoop addTimer:counterTimer forMode:NSRunLoopCommonModes];
    });
}
