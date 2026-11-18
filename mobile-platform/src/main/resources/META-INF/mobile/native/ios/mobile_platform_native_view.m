// iOS natives of NativeViewHandle, linked into the image: a table of platform views by id, which only
// the main thread touches. Frames are in points, as the scene's pixels are.

#import <UIKit/UIKit.h>
#import <QuartzCore/QuartzCore.h>
#include <stdatomic.h>
#include "mobile_platform.h"

@interface MobilePlatformNativeView : NSObject
@property (nonatomic) UIView *view;
@property (nonatomic) CGRect frame;
@property (nonatomic) BOOL shown;
@property (nonatomic) BOOL hasFrame;
@end

@implementation MobilePlatformNativeView
@end

static atomic_int nextId = 1;
static NSMutableDictionary<NSNumber *, MobilePlatformNativeView *> *views; // main thread only

// Now on the main thread, later from any other
static void onMain(dispatch_block_t block) {
    if (NSThread.isMainThread) {
        block();
    } else {
        dispatch_async(dispatch_get_main_queue(), block);
    }
}

// Snapped to the device's pixels, and hidden while not shown or empty
static void apply(MobilePlatformNativeView *entry) {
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
        CGFloat right = round((frame.origin.x + frame.size.width) * scale) / scale;
        CGFloat bottom = round((frame.origin.y + frame.size.height) * scale) / scale;
        view.frame = CGRectMake(left, top, right - left, bottom - top);
    }
    view.hidden = !entry.shown || entry.frame.size.width <= 0 || entry.frame.size.height <= 0;
    [CATransaction commit];
}

int mobile_platform_native_view_add(UIView *(^create)(void)) {
    int viewId = atomic_fetch_add(&nextId, 1);
    __block UIView *(^factory)(void) = create;
    onMain(^{
        MobilePlatformNativeView *entry = [MobilePlatformNativeView new];
        entry.shown = YES;
        entry.view = factory();
        factory = nil;
        if (views == nil) {
            views = [NSMutableDictionary dictionary];
        }
        views[@(viewId)] = entry;
        [mobile_platform_app_window() addSubview:entry.view];
        apply(entry);
    });
    return viewId;
}

// An id's add is queued before anyone knows it, so a call that misses on the main thread goes after
// it. Unknown and closed ids are a no-op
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

// NativeViewHandle in the image calls these directly
void mobile_platform_native_view_set_frame(int viewId, double x, double y, double width, double height) {
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        entry.frame = CGRectMake(x, y, width, height);
        entry.hasFrame = YES;
        apply(entry);
    });
}

void mobile_platform_native_view_set_shown(int viewId, int shown) {
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        entry.shown = shown != 0;
        apply(entry);
    });
}

void mobile_platform_native_view_close(int viewId) {
    withEntry(viewId, ^(MobilePlatformNativeView *entry) {
        [entry.view removeFromSuperview];
        [views removeObjectForKey:@(viewId)];
    });
}
