// iOS natives of MobileFiles, linked into the image: the share sheet (UIActivityViewController) and
// the document picker (UIDocumentPickerViewController), presented on the main thread from the view
// controller in front. The picker's delegate calls back into the image.

#import <UIKit/UIKit.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <objc/runtime.h>
#include "mobile_platform.h"

// Entry points of the image, whose header does not exist yet when this compiles
void mobile_files_on_picked(void *thread, long long request, char *path);
void mobile_files_on_pick_done(void *thread, long long request);

static char delegateKey; // its address names the picker's delegate
static __weak UIDocumentPickerViewController *shownPicker; // main thread

// Main thread
static void pickDone(long long request) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        mobile_files_on_pick_done(thread, request);
    }
}

// The copies outlive the call, the image frees its strings when it returns
static NSArray<NSString *> *toNSArray(char **strings, int count) {
    NSMutableArray<NSString *> *result = [NSMutableArray array];
    for (int i = 0; i < count; i++) {
        [result addObject:[NSString stringWithUTF8String:strings[i]]];
    }
    return result;
}

static UIViewController *frontViewController(void) {
    UIWindow *window = nil;
    for (UIScene *scene in UIApplication.sharedApplication.connectedScenes) {
        if ([scene isKindOfClass:UIWindowScene.class]) {
            UIWindowScene *windowScene = (UIWindowScene *) scene;
            window = windowScene.keyWindow != nil ? windowScene.keyWindow : windowScene.windows.firstObject;
            if (window != nil && scene.activationState == UISceneActivationStateForegroundActive) {
                break;
            }
        }
    }
    UIViewController *controller = window.rootViewController;
    while (controller.presentedViewController != nil) {
        controller = controller.presentedViewController;
    }
    return controller;
}

// The file's URL or the text plus a subject for mail and the like
@interface MobileFilesShareItem : NSObject <UIActivityItemSource>
@property(nonatomic, strong) id item;
@property(nonatomic, copy) NSString *subject;
@end

@implementation MobileFilesShareItem

- (id)activityViewControllerPlaceholderItem:(UIActivityViewController *)controller {
    return self.item;
}

- (id)activityViewController:(UIActivityViewController *)controller itemForActivityType:(UIActivityType)type {
    return self.item;
}

- (NSString *)activityViewController:(UIActivityViewController *)controller subjectForActivityType:(UIActivityType)type {
    return self.subject;
}

@end

// Moves the picker's copies into the directory and reports them, one per picker
@interface MobileFilesPickerDelegate : NSObject <UIDocumentPickerDelegate>
@property(nonatomic, copy) NSString *directory;
@property(nonatomic, copy) NSArray<NSString *> *extensions;
@property(nonatomic) long long request;
@end

@implementation MobileFilesPickerDelegate

- (void)documentPicker:(UIDocumentPickerViewController *)picker didPickDocumentsAtURLs:(NSArray<NSURL *> *)urls {
    NSFileManager *files = NSFileManager.defaultManager;
    NSMutableSet<NSString *> *names = [NSMutableSet set];
    void *thread = mobile_platform_thread();
    for (NSURL *url in urls) {
        // the types only grey out what the system knows is another kind of file
        if (self.extensions.count > 0 && ![self.extensions containsObject:url.pathExtension.lowercaseString]) {
            NSLog(@"mobile-files: skipped %@", url.lastPathComponent);
            [files removeItemAtURL:url error:nil];
            continue;
        }
        // Two documents of one name in one pick both stay, the second as name-1.txt
        NSString *original = url.lastPathComponent;
        NSString *name = original;
        for (int n = 1; [names containsObject:name]; n++) {
            name = [NSString stringWithFormat:@"%@-%d", original.stringByDeletingPathExtension, n];
            if (original.pathExtension.length > 0) {
                name = [name stringByAppendingPathExtension:original.pathExtension];
            }
        }
        [names addObject:name];
        NSURL *target = [NSURL fileURLWithPath:[self.directory stringByAppendingPathComponent:name]];
        NSError *error = nil;
        [files removeItemAtURL:target error:nil];
        if (![files moveItemAtURL:url toURL:target error:&error]) {
            NSLog(@"mobile-files: could not move %@: %@", url, error);
        } else if (thread != NULL) {
            mobile_files_on_picked(thread, self.request, (char *) target.path.UTF8String);
        }
    }
    pickDone(self.request);
}

// Also a sheet that the user swiped away
- (void)documentPickerWasCancelled:(UIDocumentPickerViewController *)picker {
    pickDone(self.request);
}

@end

// A share and a pick need nothing that an app could lack
int mobile_files_is_available(void) {
    return 1;
}

// From any thread
static void showShareSheet(NSArray *items) {
    dispatch_async(dispatch_get_main_queue(), ^{
        UIViewController *front = frontViewController();
        if (front == nil) {
            NSLog(@"mobile-files: no view controller to share from");
            return;
        }
        UIActivityViewController *sheet = [[UIActivityViewController alloc] initWithActivityItems:items applicationActivities:nil];
        // a popover on the iPad, which needs a source, centered without an arrow
        UIPopoverPresentationController *popover = sheet.popoverPresentationController;
        if (popover != nil) {
            CGRect bounds = front.view.bounds;
            popover.sourceView = front.view;
            popover.sourceRect = CGRectMake(CGRectGetMidX(bounds), CGRectGetMidY(bounds), 0, 0);
            popover.permittedArrowDirections = 0;
        }
        [front presentViewController:sheet animated:YES completion:nil];
    });
}

void mobile_files_share(char **paths, int count, char *subject) {
    @autoreleasepool { // a thread of the image has none
        NSString *subjectString = [NSString stringWithUTF8String:subject];
        NSMutableArray *items = [NSMutableArray array];
        for (NSString *path in toNSArray(paths, count)) {
            MobileFilesShareItem *item = [[MobileFilesShareItem alloc] init];
            item.item = [NSURL fileURLWithPath:path];
            item.subject = subjectString;
            [items addObject:item];
        }
        showShareSheet(items);
    }
}

void mobile_files_share_text(char *text, char *subject) {
    @autoreleasepool {
        MobileFilesShareItem *item = [[MobileFilesShareItem alloc] init];
        item.item = [NSString stringWithUTF8String:text];
        item.subject = [NSString stringWithUTF8String:subject];
        showShareSheet(@[item]);
    }
}

int mobile_files_pick(char *directory, char **extensions, int count, long long request) {
    @autoreleasepool { // a thread of the image has none
        MobileFilesPickerDelegate *delegate = [[MobileFilesPickerDelegate alloc] init];
        delegate.directory = [NSString stringWithUTF8String:directory];
        delegate.extensions = toNSArray(extensions, count);
        delegate.request = request;
        dispatch_async(dispatch_get_main_queue(), ^{
            UIViewController *front = frontViewController();
            // UIKit drops a presentation over a picker or over a controller on its way out, and nobody would answer
            if (front == nil || shownPicker.presentingViewController != nil || front.isBeingDismissed || front.isBeingPresented) {
                NSLog(@"mobile-files: no view controller to pick from");
                pickDone(request);
                return;
            }
            // An extension that no app declares, .hrdf for example, gets a type of its own here
            NSMutableArray<UTType *> *types = [NSMutableArray array];
            for (NSString *extension in delegate.extensions) {
                UTType *extensionType = [UTType typeWithFilenameExtension:extension];
                if (extensionType != nil) {
                    [types addObject:extensionType];
                }
            }
            if (types.count == 0) {
                [types addObject:UTTypeItem];
            }
            UIDocumentPickerViewController *picker = [[UIDocumentPickerViewController alloc] initForOpeningContentTypes:types asCopy:YES];
            picker.delegate = delegate;
            picker.allowsMultipleSelection = YES;
            // the picker only keeps a weak reference
            objc_setAssociatedObject(picker, &delegateKey, delegate, OBJC_ASSOCIATION_RETAIN_NONATOMIC);
            shownPicker = picker;
            [front presentViewController:picker animated:YES completion:nil];
        });
    }
    return 1;
}
