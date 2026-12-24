// iOS natives of MobileFiles, linked into the image: the share sheet (UIActivityViewController), the
// document picker (UIDocumentPickerViewController), and the photo picker (PHPickerViewController),
// presented on the main thread from the view controller in front. The picker delegate calls back
// into the image.

#import <UIKit/UIKit.h>
#import <PhotosUI/PhotosUI.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <objc/runtime.h>
#include "mobile_platform.h"

// Entry points of the image, passed by mobile_files_pick and mobile_files_pick_photos
typedef void (*OnPicked)(void *thread, long long request, char *path);
typedef void (*OnPickDone)(void *thread, long long request);

// Function pointers into the image. They stay valid for the whole process, so the native code can keep them
static OnPicked onPicked;
static OnPickDone onPickDone;

static char delegateKey; // its address is the key of the picker delegate
static __weak UIViewController *shownPicker; // main thread

// Main thread
static void reportPickDone(long long request) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onPickDone(thread, request);
    }
}

// The copies outlive the call, since the image frees its strings when it returns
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

// Two documents with the same name in one pick are both kept, the second as name-1.txt
static NSString *reserveName(NSString *original, NSMutableSet<NSString *> *names) {
    NSString *name = original;
    for (int n = 1; [names containsObject:name]; n++) {
        name = [NSString stringWithFormat:@"%@-%d", original.stringByDeletingPathExtension, n];
        if (original.pathExtension.length > 0) {
            name = [name stringByAppendingPathExtension:original.pathExtension];
        }
    }
    [names addObject:name];
    return name;
}

// The name of the photo in the library if the picker reports it, with the extension of the loaded file
static NSString *photoName(NSString *suggested, NSURL *file) {
    if (suggested.length == 0) {
        return file.lastPathComponent;
    }
    NSString *name = [suggested stringByReplacingOccurrencesOfString:@"/" withString:@"_"];
    NSString *extension = file.pathExtension;
    if (extension.length == 0 || [name.pathExtension caseInsensitiveCompare:extension] == NSOrderedSame) {
        return name;
    }
    return [name stringByAppendingPathExtension:extension];
}

// The file URL or the text to share, with a subject for mail and similar apps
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

// Moves the copies made by the picker into the directory and reports them. Each picker has a separate delegate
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
        // the picker only grays out files that the system knows to have another type
        if (self.extensions.count > 0 && ![self.extensions containsObject:url.pathExtension.lowercaseString]) {
            NSLog(@"mobile-files: skipped %@", url.lastPathComponent);
            [files removeItemAtURL:url error:nil];
            continue;
        }
        NSString *name = reserveName(url.lastPathComponent, names);
        NSURL *target = [NSURL fileURLWithPath:[self.directory stringByAppendingPathComponent:name]];
        NSError *error = nil;
        [files removeItemAtURL:target error:nil];
        if (![files moveItemAtURL:url toURL:target error:&error]) {
            NSLog(@"mobile-files: could not move %@: %@", url, error);
        } else if (thread != NULL) {
            onPicked(thread, self.request, (char *) target.path.UTF8String);
        }
    }
    reportPickDone(self.request);
}

// Also a sheet that the user swiped away
- (void)documentPickerWasCancelled:(UIDocumentPickerViewController *)picker {
    reportPickDone(self.request);
}

@end

// Copies the picked photos into the directory and reports them. Each picker has a separate delegate
@interface MobileFilesPhotoPickerDelegate : NSObject <PHPickerViewControllerDelegate, UIAdaptivePresentationControllerDelegate>
@property(nonatomic, copy) NSString *directory;
@property(nonatomic) long long request;
@property(nonatomic) BOOL done; // main thread
@end

@implementation MobileFilesPhotoPickerDelegate

- (void)picker:(PHPickerViewController *)picker didFinishPicking:(NSArray<PHPickerResult *> *)results {
    // the picker does not dismiss itself, also not on a cancel
    [picker dismissViewControllerAnimated:YES completion:nil];
    if (self.done) {
        return;
    }
    self.done = YES;
    long long request = self.request;
    NSString *directory = self.directory;
    NSString *type = UTTypeImage.identifier;
    NSMutableArray *staged = [NSMutableArray array]; // main thread, per result NSNull or the staged file and its name
    for (NSUInteger i = 0; i < results.count; i++) {
        [staged addObject:NSNull.null];
    }
    dispatch_group_t loads = dispatch_group_create();
    for (NSUInteger i = 0; i < results.count; i++) {
        NSItemProvider *provider = results[i].itemProvider;
        if (![provider hasItemConformingToTypeIdentifier:type]) {
            NSLog(@"mobile-files: skipped a picked item that is no image");
            continue;
        }
        NSString *suggested = provider.suggestedName;
        dispatch_group_enter(loads);
        // A photo may come from iCloud
        [provider loadFileRepresentationForTypeIdentifier:type completionHandler:^(NSURL *url, NSError *error) {
            // On a queue of the provider, which deletes the file once this returns
            NSURL *copy = nil;
            NSString *name = nil;
            if (url == nil) {
                NSLog(@"mobile-files: could not load a picked photo: %@", error);
            } else {
                NSString *part = [NSString stringWithFormat:@".%@.part", NSUUID.UUID.UUIDString];
                copy = [NSURL fileURLWithPath:[directory stringByAppendingPathComponent:part]];
                NSError *copyError = nil;
                if ([NSFileManager.defaultManager copyItemAtURL:url toURL:copy error:&copyError]) {
                    name = photoName(suggested, url);
                } else {
                    NSLog(@"mobile-files: could not copy %@: %@", url, copyError);
                    copy = nil;
                }
            }
            dispatch_async(dispatch_get_main_queue(), ^{
                if (copy != nil) {
                    staged[i] = @[copy, name];
                }
                dispatch_group_leave(loads);
            });
        }];
    }
    dispatch_group_notify(loads, dispatch_get_main_queue(), ^{
        NSFileManager *files = NSFileManager.defaultManager;
        NSMutableSet<NSString *> *names = [NSMutableSet set];
        void *thread = mobile_platform_thread();
        for (id entry in staged) {
            if (entry == NSNull.null) {
                continue;
            }
            NSURL *copy = entry[0];
            NSURL *target = [NSURL fileURLWithPath:[directory stringByAppendingPathComponent:reserveName(entry[1], names)]];
            NSError *error = nil;
            [files removeItemAtURL:target error:nil];
            if (![files moveItemAtURL:copy toURL:target error:&error]) {
                NSLog(@"mobile-files: could not move %@: %@", copy, error);
                [files removeItemAtURL:copy error:nil];
            } else if (thread != NULL) {
                onPicked(thread, request, (char *) target.path.UTF8String);
            }
        }
        reportPickDone(request);
    });
}

// The picker does not report a cancel if the user swiped the sheet away
- (void)presentationControllerDidDismiss:(UIPresentationController *)controller {
    if (!self.done) {
        self.done = YES;
        reportPickDone(self.request);
    }
}

@end

// Sharing and picking have no requirements that an app could miss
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

int mobile_files_pick(char *directory, char **extensions, int count, long long request,
        OnPicked pickedUpcall, OnPickDone pickDoneUpcall) {
    onPicked = pickedUpcall;
    onPickDone = pickDoneUpcall;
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
                reportPickDone(request);
                return;
            }
            // An extension that no app declares, such as .hrdf, still gets a type here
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

// Needs no permission, since the picker runs outside of the app process and only passes on what the user picks
int mobile_files_pick_photos(char *directory, int maxCount, long long request,
        OnPicked pickedUpcall, OnPickDone pickDoneUpcall) {
    onPicked = pickedUpcall;
    onPickDone = pickDoneUpcall;
    @autoreleasepool { // a thread of the image has none
        MobileFilesPhotoPickerDelegate *delegate = [[MobileFilesPhotoPickerDelegate alloc] init];
        delegate.directory = [NSString stringWithUTF8String:directory];
        delegate.request = request;
        dispatch_async(dispatch_get_main_queue(), ^{
            UIViewController *front = frontViewController();
            // UIKit drops a presentation over a picker or over a controller on its way out, and nobody would answer
            if (front == nil || shownPicker.presentingViewController != nil || front.isBeingDismissed || front.isBeingPresented) {
                NSLog(@"mobile-files: no view controller to pick from");
                reportPickDone(request);
                return;
            }
            PHPickerConfiguration *configuration = [[PHPickerConfiguration alloc] init];
            configuration.filter = PHPickerFilter.imagesFilter;
            configuration.selectionLimit = maxCount;
            configuration.preferredAssetRepresentationMode = PHPickerConfigurationAssetRepresentationModeCompatible;
            PHPickerViewController *picker = [[PHPickerViewController alloc] initWithConfiguration:configuration];
            picker.delegate = delegate;
            picker.presentationController.delegate = delegate;
            // the picker and its presentation only keep weak references
            objc_setAssociatedObject(picker, &delegateKey, delegate, OBJC_ASSOCIATION_RETAIN_NONATOMIC);
            shownPicker = picker;
            [front presentViewController:picker animated:YES completion:nil];
        });
    }
    return 1;
}
