// iOS natives of MobileFiles, linked into the image: the share sheet (UIActivityViewController) and
// the document picker (UIDocumentPickerViewController), presented on the main thread from the view
// controller in front. The picker's delegate calls back into the image.

#import <UIKit/UIKit.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <objc/runtime.h>
#include <jni.h>
#include "mobile_platform.h"

static JavaVM *imageVM;
static jclass filesClass; // MobileFiles, a global ref in the image
static jmethodID onPickedMethod;
static jmethodID onPickDoneMethod;
static char delegateKey; // its address names the picker's delegate
static __weak UIDocumentPickerViewController *shownPicker; // main thread

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178)
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_files(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return JNI_VERSION_1_8;
}

// The image's JNIEnv on the main thread, which stays attached: a detach would take it from every
// other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_8) != JNI_OK) {
        NSLog(@"mobile-files: could not attach to the image");
        return NULL;
    }
    return env;
}

static void clearException(JNIEnv *env) {
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

// Main thread
static void pickDone(jlong request) {
    JNIEnv *env = imageEnv();
    if (env != NULL) {
        (*env)->CallStaticVoidMethod(env, filesClass, onPickDoneMethod, request);
        clearException(env);
    }
}

// JNI's UTF-8 is a modified one, which a name with an emoji differs in
static NSString *toNSString(JNIEnv *env, jstring string) {
    const jchar *chars = (*env)->GetStringChars(env, string, NULL);
    NSString *result = [NSString stringWithCharacters:chars length:(*env)->GetStringLength(env, string)];
    (*env)->ReleaseStringChars(env, string, chars);
    return result;
}

static NSArray<NSString *> *toNSArray(JNIEnv *env, jobjectArray strings) {
    NSMutableArray<NSString *> *result = [NSMutableArray array];
    jsize count = (*env)->GetArrayLength(env, strings);
    for (jsize i = 0; i < count; i++) {
        jstring string = (*env)->GetObjectArrayElement(env, strings, i);
        [result addObject:toNSString(env, string)];
        (*env)->DeleteLocalRef(env, string);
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
@property(nonatomic) jlong request;
@end

@implementation MobileFilesPickerDelegate

- (void)documentPicker:(UIDocumentPickerViewController *)picker didPickDocumentsAtURLs:(NSArray<NSURL *> *)urls {
    NSFileManager *files = NSFileManager.defaultManager;
    NSMutableSet<NSString *> *names = [NSMutableSet set];
    JNIEnv *env = imageEnv();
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
        } else if (env != NULL) {
            NSString *path = target.path;
            unichar *chars = malloc(path.length * sizeof(unichar));
            [path getCharacters:chars range:NSMakeRange(0, path.length)];
            jstring imagePath = (*env)->NewString(env, chars, (jsize) path.length);
            free(chars);
            (*env)->CallStaticVoidMethod(env, filesClass, onPickedMethod, self.request, imagePath);
            clearException(env);
            (*env)->DeleteLocalRef(env, imagePath);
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
JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_isAvailableNative(JNIEnv *env, jclass type) {
    return JNI_TRUE;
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

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_shareNative(
        JNIEnv *env, jclass type, jobjectArray paths, jstring subject) {
    @autoreleasepool { // a thread of the image has none
        NSString *subjectString = toNSString(env, subject);
        NSMutableArray *items = [NSMutableArray array];
        for (NSString *path in toNSArray(env, paths)) {
            MobileFilesShareItem *item = [[MobileFilesShareItem alloc] init];
            item.item = [NSURL fileURLWithPath:path];
            item.subject = subjectString;
            [items addObject:item];
        }
        showShareSheet(items);
    }
}

JNIEXPORT void JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_shareTextNative(
        JNIEnv *env, jclass type, jstring text, jstring subject) {
    @autoreleasepool {
        MobileFilesShareItem *item = [[MobileFilesShareItem alloc] init];
        item.item = toNSString(env, text);
        item.subject = toNSString(env, subject);
        showShareSheet(@[item]);
    }
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_files_MobileFiles_pickNative(
        JNIEnv *env, jclass type, jstring directory, jobjectArray extensions, jlong request) {
    // Before the first block for the main thread, which reads them
    if (filesClass == NULL) {
        onPickedMethod = (*env)->GetStaticMethodID(env, type, "onPicked", "(JLjava/lang/String;)V");
        onPickDoneMethod = onPickedMethod == NULL ? NULL : (*env)->GetStaticMethodID(env, type, "onPickDone", "(J)V");
        if (onPickDoneMethod == NULL) {
            return JNI_FALSE; // with the image's exception pending
        }
        filesClass = (*env)->NewGlobalRef(env, type);
    }
    @autoreleasepool { // a thread of the image has none
        MobileFilesPickerDelegate *delegate = [[MobileFilesPickerDelegate alloc] init];
        delegate.directory = toNSString(env, directory);
        delegate.extensions = toNSArray(env, extensions);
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
    return JNI_TRUE;
}
