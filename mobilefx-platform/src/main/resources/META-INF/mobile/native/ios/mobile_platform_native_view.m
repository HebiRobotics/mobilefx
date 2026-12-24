// iOS natives of NativeViewHandle, linked into the image. The table of native views by id is only used on the main
// thread. Frames are in points, like the pixels of the scene.

#import <UIKit/UIKit.h>
#import <QuartzCore/QuartzCore.h>
#include <os/lock.h>
#include <stdatomic.h>
#include "mobile_platform.h"

@interface MobilePlatformNativeView : NSObject
@property (nonatomic) UIView *view;
@property (nonatomic, copy) void (^close)(UIView *view);
@property (nonatomic) CGRect frame;
@property (nonatomic) BOOL shown;
@property (nonatomic) BOOL hasFrame;
@property (nonatomic) BOOL visible;
@property (nonatomic) BOOL interactive;
@end

@implementation MobilePlatformNativeView
@end

// A deferred set_frame, set_shown or set_interactive, the latest of each
@interface MobilePlatformNativeViewChange : NSObject
@property (nonatomic) CGRect frame;
@property (nonatomic) BOOL hasFrame;
@property (nonatomic) BOOL shown;
@property (nonatomic) BOOL hasShown;
@property (nonatomic) BOOL interactive;
@property (nonatomic) BOOL hasInteractive;
@end

@implementation MobilePlatformNativeViewChange
@end

static atomic_int nextId = 1;
static NSMutableDictionary<NSNumber *, MobilePlatformNativeView *> *views; // main thread only
static void (^insertView)(UIView *view); // main thread only
static atomic_int visibleViews;
static atomic_bool deferred;
static os_unfair_lock pendingLock = OS_UNFAIR_LOCK_INIT;
static NSMutableDictionary<NSNumber *, MobilePlatformNativeViewChange *> *pending; // under pendingLock

// Now on the main thread, later from any other
static void onMain(dispatch_block_t block) {
    if (NSThread.isMainThread) {
        block();
    } else {
        dispatch_async(dispatch_get_main_queue(), block);
    }
}

// Snaps the origin and the size to the pixels of the device separately, and hides the view while it is not shown or
// empty. If the caller has an open transaction, the change commits with that transaction
static void updateView(MobilePlatformNativeView *entry) {
    UIView *view = entry.view;
    if (view == nil) {
        return;
    }
    [CATransaction begin];
    [CATransaction setDisableActions:YES];
    if (entry.hasFrame) {
        CGRect frame = entry.frame;
        CGFloat scale = view.window.screen.scale ?: UIScreen.mainScreen.scale;
        CGFloat left = round(frame.origin.x * scale) / scale;
        CGFloat top = round(frame.origin.y * scale) / scale;
        CGSize size = CGSizeMake(round(frame.size.width * scale) / scale, round(frame.size.height * scale) / scale);
        if (CGSizeEqualToSize(view.bounds.size, size) && CGAffineTransformIsIdentity(view.transform)) {
            // a move only, since a frame write makes MKMapView refit its region
            view.center = CGPointMake(left + size.width * view.layer.anchorPoint.x, top + size.height * view.layer.anchorPoint.y);
        } else {
            view.frame = CGRectMake(left, top, size.width, size.height);
        }
    }
    BOOL hidden = !entry.shown || entry.frame.size.width <= 0 || entry.frame.size.height <= 0;
    view.hidden = hidden;
    if (entry.visible == hidden) {
        entry.visible = !hidden;
        atomic_fetch_add(&visibleViews, hidden ? -1 : 1);
    }
    [CATransaction commit];
}

static void insertIntoParent(UIView *view) {
    if (view == nil) {
        return;
    }
    if (insertView != nil) {
        insertView(view);
    } else {
        [mobile_platform_app_window() addSubview:view];
    }
}

int mobile_platform_native_view_add(UIView *(^create)(void), void (^close)(UIView *view)) {
    int viewId = atomic_fetch_add(&nextId, 1);
    __block UIView *(^factory)(void) = create;
    onMain(^{
        MobilePlatformNativeView *entry = [MobilePlatformNativeView new];
        entry.shown = YES;
        entry.interactive = YES;
        entry.view = factory();
        entry.close = close;
        factory = nil;
        if (views == nil) {
            views = [NSMutableDictionary dictionary];
        }
        views[@(viewId)] = entry;
        insertIntoParent(entry.view);
        updateView(entry);
    });
    return viewId;
}

void mobile_platform_native_view_set_parent(void (^insert)(UIView *view)) {
    insertView = insert;
    for (NSNumber *viewId in [views.allKeys sortedArrayUsingSelector:@selector(compare:)]) {
        insertIntoParent(views[viewId].view);
    }
}

void mobile_platform_native_view_defer(void) {
    atomic_store(&deferred, true);
}

// Under pendingLock
static MobilePlatformNativeViewChange *pendingChange(int viewId) {
    if (pending == nil) {
        pending = [NSMutableDictionary new];
    }
    MobilePlatformNativeViewChange *change = pending[@(viewId)];
    if (change == nil) {
        change = [MobilePlatformNativeViewChange new];
        pending[@(viewId)] = change;
    }
    return change;
}

id mobile_platform_native_view_take(void) {
    os_unfair_lock_lock(&pendingLock);
    NSMutableDictionary *taken = pending;
    pending = nil;
    os_unfair_lock_unlock(&pendingLock);
    return taken.count > 0 ? taken : nil;
}

void mobile_platform_native_view_apply(id taken) {
    NSDictionary<NSNumber *, MobilePlatformNativeViewChange *> *changes = taken;
    for (NSNumber *viewId in changes) {
        MobilePlatformNativeView *entry = views[viewId];
        if (entry == nil) {
            continue;
        }
        MobilePlatformNativeViewChange *change = changes[viewId];
        if (change.hasFrame) {
            entry.frame = change.frame;
            entry.hasFrame = YES;
        }
        if (change.hasShown) {
            entry.shown = change.shown;
        }
        if (change.hasInteractive) {
            entry.interactive = change.interactive;
        }
        updateView(entry);
    }
}

int mobile_platform_native_view_any_shown(void) {
    return atomic_load(&visibleViews) > 0;
}

UIView *mobile_platform_native_view_get(int viewId) {
    return views[@(viewId)].view;
}

// The view that was added last is on top, because every new view is inserted above the others
int mobile_platform_native_view_at(UIView *in, double x, double y) {
    CGPoint point = CGPointMake(x, y);
    int found = 0;
    for (NSNumber *viewId in views) {
        MobilePlatformNativeView *entry = views[viewId];
        UIView *view = entry.view;
        if (entry.visible && entry.interactive && viewId.intValue > found && [view pointInside:[view convertPoint:point fromView:in] withEvent:nil]) {
            found = viewId.intValue;
        }
    }
    return found;
}

// The add of a view is queued before anyone knows the id. If the main thread does not find the id yet, the call is
// queued as well, so it runs after the add. Unknown and closed ids do nothing
static void withEntry(int viewId, void (^block)(MobilePlatformNativeView *entry)) {
    if (NSThread.isMainThread && views[@(viewId)] != nil) {
        block(views[@(viewId)]);
        return;
    }
    dispatch_async(dispatch_get_main_queue(), ^{
        MobilePlatformNativeView *entry = views[@(viewId)];
        if (entry != nil) {
            block(entry);
        }
    });
}

// Called by NativeViewHandle
void mobile_platform_native_view_set_frame(int viewId, double x, double y, double width, double height) {
    if (atomic_load(&deferred)) {
        os_unfair_lock_lock(&pendingLock);
        MobilePlatformNativeViewChange *change = pendingChange(viewId);
        change.frame = CGRectMake(x, y, width, height);
        change.hasFrame = YES;
        os_unfair_lock_unlock(&pendingLock);
        return;
    }
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        entry.frame = CGRectMake(x, y, width, height);
        entry.hasFrame = YES;
        updateView(entry);
    });
}

void mobile_platform_native_view_set_shown(int viewId, int shown) {
    if (atomic_load(&deferred)) {
        os_unfair_lock_lock(&pendingLock);
        MobilePlatformNativeViewChange *change = pendingChange(viewId);
        change.shown = shown != 0;
        change.hasShown = YES;
        os_unfair_lock_unlock(&pendingLock);
        return;
    }
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        entry.shown = shown != 0;
        updateView(entry);
    });
}

// Only the touches read it, and the view stays as it is
void mobile_platform_native_view_set_interactive(int viewId, int interactive) {
    if (atomic_load(&deferred)) {
        os_unfair_lock_lock(&pendingLock);
        MobilePlatformNativeViewChange *change = pendingChange(viewId);
        change.interactive = interactive != 0;
        change.hasInteractive = YES;
        os_unfair_lock_unlock(&pendingLock);
        return;
    }
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        entry.interactive = interactive != 0;
    });
}

void mobile_platform_native_view_set_appearance(int viewId, int appearance) {
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        entry.view.overrideUserInterfaceStyle = appearance < 0 ? UIUserInterfaceStyleUnspecified
                : appearance == 0 ? UIUserInterfaceStyleLight : UIUserInterfaceStyleDark;
    });
}

void mobile_platform_native_view_close(int viewId) {
    os_unfair_lock_lock(&pendingLock);
    [pending removeObjectForKey:@(viewId)];
    os_unfair_lock_unlock(&pendingLock);
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        if (entry.visible) {
            atomic_fetch_sub(&visibleViews, 1);
        }
        if (entry.close != nil) {
            entry.close(entry.view);
            entry.close = nil;
        }
        [entry.view removeFromSuperview];
        [views removeObjectForKey:@(viewId)];
    });
}
