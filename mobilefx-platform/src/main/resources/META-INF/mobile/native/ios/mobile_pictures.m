// iOS natives of MobilePictures, linked into the image: the camera for a picture
// (UIImagePickerController), presented on the main thread from the view controller in front. Its
// delegate calls back into the image.

#import <UIKit/UIKit.h>
#import <AVFoundation/AVFoundation.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <objc/runtime.h>
#include "mobile_platform.h"

// An entry point of the image, declared here since the image header is generated after this file compiles
void mobile_platform_permission_result(void *thread, long long request, int granted);

// Entry point of the image, passed by mobile_pictures_take_picture
typedef void (*OnPicture)(void *thread, long long request, char *path);

// A function pointer into the image. It stays valid for the whole process, so the native code can keep it
static OnPicture onPicture;

static char delegateKey; // its address is the key of the camera delegate
static __weak UIViewController *shownPicker; // the camera, main thread

// Main thread. A nil path means no picture
static void answer(long long request, NSString *path) {
    void *thread = mobile_platform_thread();
    if (thread != NULL) {
        onPicture(thread, request, (char *) path.UTF8String);
    }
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

// Writes the picture of the camera as a JPEG and reports it. Each camera has a separate delegate
@interface MobilePicturesCameraDelegate : NSObject <UINavigationControllerDelegate, UIImagePickerControllerDelegate>
@property(nonatomic, copy) NSString *path;
@property(nonatomic) long long request;
@end

@implementation MobilePicturesCameraDelegate

- (void)imagePickerController:(UIImagePickerController *)picker didFinishPickingMediaWithInfo:(NSDictionary<UIImagePickerControllerInfoKey, id> *)info {
    UIImage *image = info[UIImagePickerControllerOriginalImage];
    NSString *path = self.path;
    long long request = self.request;
    // with a delegate the camera stays up until it is dismissed
    [picker dismissViewControllerAnimated:YES completion:nil];
    // The encoding takes a while for a full picture
    dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED, 0), ^{
        NSData *jpeg = image == nil ? nil : UIImageJPEGRepresentation(image, 0.9);
        NSError *error = nil;
        BOOL written = [jpeg writeToFile:path options:NSDataWritingWithoutOverwriting error:&error];
        if (!written) {
            NSLog(@"mobile-pictures: could not write the picture to %@: %@", path, error);
        }
        dispatch_async(dispatch_get_main_queue(), ^{
            answer(request, written ? path : nil);
        });
    });
}

- (void)imagePickerControllerDidCancel:(UIImagePickerController *)picker {
    [picker dismissViewControllerAnimated:YES completion:nil];
    answer(self.request, nil);
}

@end

// iOS ends an app that shows the camera without a usage description
static BOOL isAvailable(void) {
    return [UIImagePickerController isSourceTypeAvailable:UIImagePickerControllerSourceTypeCamera]
            && [NSBundle.mainBundle objectForInfoDictionaryKey:@"NSCameraUsageDescription"] != nil;
}

int mobile_pictures_is_available(void) {
    @autoreleasepool { // a thread of the image has none
        return isAvailable() ? 1 : 0;
    }
}

// The ordinal of PermissionStatus: not determined is DENIED, restricted and denied are BLOCKED
int mobile_pictures_permission(void) {
    @autoreleasepool { // a thread of the image has none
        switch ([AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeVideo]) {
            case AVAuthorizationStatusAuthorized:
                return 0;
            case AVAuthorizationStatusNotDetermined:
                return 1;
            default:
                return 2;
        }
    }
}

// The answer when the user decided before, otherwise -1 and mobile_platform_permission_result follows on the
// main thread
int mobile_pictures_request_permission(long long request) {
    @autoreleasepool { // a thread of the image has none
        AVAuthorizationStatus status = [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeVideo];
        if (status == AVAuthorizationStatusNotDetermined) {
            [AVCaptureDevice requestAccessForMediaType:AVMediaTypeVideo completionHandler:^(BOOL granted) {
                dispatch_async(dispatch_get_main_queue(), ^{
                    void *thread = mobile_platform_thread();
                    if (thread != NULL) {
                        mobile_platform_permission_result(thread, request, granted);
                    }
                });
            }];
            return -1;
        }
        return status == AVAuthorizationStatusAuthorized;
    }
}

int mobile_pictures_take_picture(char *path, long long request, OnPicture pictureUpcall) {
    onPicture = pictureUpcall;
    @autoreleasepool { // a thread of the image has none
        if (!isAvailable()) {
            NSLog(@"mobile-pictures: no camera, or no NSCameraUsageDescription in the Info.plist");
            return 0;
        }
        MobilePicturesCameraDelegate *delegate = [[MobilePicturesCameraDelegate alloc] init];
        delegate.path = [NSString stringWithUTF8String:path];
        delegate.request = request;
        dispatch_async(dispatch_get_main_queue(), ^{
            UIViewController *front = frontViewController();
            // UIKit drops a presentation over a camera or over a controller on its way out, and nobody would answer
            if (front == nil || shownPicker.presentingViewController != nil || front.isBeingDismissed || front.isBeingPresented) {
                NSLog(@"mobile-pictures: no view controller to take a picture from");
                answer(request, nil);
                return;
            }
            UIImagePickerController *camera = [[UIImagePickerController alloc] init];
            camera.sourceType = UIImagePickerControllerSourceTypeCamera;
            camera.mediaTypes = @[UTTypeImage.identifier];
            camera.modalPresentationStyle = UIModalPresentationFullScreen; // a sheet swiped away would answer nobody
            camera.delegate = delegate;
            // the camera only keeps a weak reference
            objc_setAssociatedObject(camera, &delegateKey, delegate, OBJC_ASSOCIATION_RETAIN_NONATOMIC);
            shownPicker = camera;
            [front presentViewController:camera animated:YES completion:nil];
        });
    }
    return 1;
}
