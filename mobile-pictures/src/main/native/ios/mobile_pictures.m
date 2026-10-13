// iOS natives of MobilePictures, linked into the image: the camera for a picture
// (UIImagePickerController), presented on the main thread from the view controller in front. Its
// delegate calls back into the image.

#import <UIKit/UIKit.h>
#import <UniformTypeIdentifiers/UniformTypeIdentifiers.h>
#import <objc/runtime.h>
#include <jni.h>
#include "mobile_platform.h"

static JavaVM *imageVM;
static jclass picturesClass; // MobilePictures, a global ref in the image
static jmethodID onPictureMethod;
static char delegateKey; // its address names the camera's delegate
static __weak UIViewController *shownPicker; // the camera, main thread

// Statically linked JNI libraries announce themselves with JNI_OnLoad_<name> (JEP 178)
JNIEXPORT jint JNICALL JNI_OnLoad_mobile_pictures(JavaVM *vm, void *reserved) {
    imageVM = vm;
    return JNI_VERSION_1_8;
}

// The image's JNIEnv on the main thread, which stays attached: a detach would take it from every
// other caller of mobile_platform_thread()
static JNIEnv *imageEnv(void) {
    JNIEnv *env;
    if (mobile_platform_thread() == NULL || (*imageVM)->GetEnv(imageVM, (void **) &env, JNI_VERSION_1_8) != JNI_OK) {
        NSLog(@"mobile-pictures: could not attach to the image");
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

// Main thread, a nil path is no picture
static void answer(jlong request, NSString *path) {
    JNIEnv *env = imageEnv();
    if (env != NULL) {
        jstring imagePath = NULL;
        if (path != nil) {
            unichar *chars = malloc(path.length * sizeof(unichar));
            [path getCharacters:chars range:NSMakeRange(0, path.length)];
            imagePath = (*env)->NewString(env, chars, (jsize) path.length);
            free(chars);
        }
        (*env)->CallStaticVoidMethod(env, picturesClass, onPictureMethod, request, imagePath);
        clearException(env);
        if (imagePath != NULL) {
            (*env)->DeleteLocalRef(env, imagePath);
        }
    }
}

// JNI's UTF-8 is a modified one, which a name with an emoji differs in
static NSString *toNSString(JNIEnv *env, jstring string) {
    const jchar *chars = (*env)->GetStringChars(env, string, NULL);
    NSString *result = [NSString stringWithCharacters:chars length:(*env)->GetStringLength(env, string)];
    (*env)->ReleaseStringChars(env, string, chars);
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

// Writes the camera's picture as a JPEG and reports it, one per camera
@interface MobilePicturesCameraDelegate : NSObject <UINavigationControllerDelegate, UIImagePickerControllerDelegate>
@property(nonatomic, copy) NSString *path;
@property(nonatomic) jlong request;
@end

@implementation MobilePicturesCameraDelegate

- (void)imagePickerController:(UIImagePickerController *)picker didFinishPickingMediaWithInfo:(NSDictionary<UIImagePickerControllerInfoKey, id> *)info {
    UIImage *image = info[UIImagePickerControllerOriginalImage];
    NSString *path = self.path;
    jlong request = self.request;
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
static BOOL canTakePicture(void) {
    return [UIImagePickerController isSourceTypeAvailable:UIImagePickerControllerSourceTypeCamera]
            && [NSBundle.mainBundle objectForInfoDictionaryKey:@"NSCameraUsageDescription"] != nil;
}

// The upcall of a picture, before the first block for the main thread, which reads it. False with
// the image's exception pending
static jboolean findUpcalls(JNIEnv *env, jclass type) {
    if (picturesClass == NULL) {
        onPictureMethod = (*env)->GetStaticMethodID(env, type, "onPicture", "(JLjava/lang/String;)V");
        if (onPictureMethod == NULL) {
            return JNI_FALSE;
        }
        picturesClass = (*env)->NewGlobalRef(env, type);
    }
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_pictures_MobilePictures_canTakePictureNative(JNIEnv *env, jclass type) {
    @autoreleasepool { // a thread of the image has none
        return canTakePicture() ? JNI_TRUE : JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_us_hebi_graalvm_mobile_pictures_MobilePictures_takePictureNative(
        JNIEnv *env, jclass type, jstring path, jlong request) {
    if (!findUpcalls(env, type)) {
        return JNI_FALSE;
    }
    @autoreleasepool { // a thread of the image has none
        if (!canTakePicture()) {
            NSLog(@"mobile-pictures: no camera, or no NSCameraUsageDescription in the Info.plist");
            return JNI_FALSE;
        }
        MobilePicturesCameraDelegate *delegate = [[MobilePicturesCameraDelegate alloc] init];
        delegate.path = toNSString(env, path);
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
            camera.modalPresentationStyle = UIModalPresentationFullScreen; // a sheet swiped away answers nobody
            camera.delegate = delegate;
            // the camera only keeps a weak reference
            objc_setAssociatedObject(camera, &delegateKey, delegate, OBJC_ASSOCIATION_RETAIN_NONATOMIC);
            shownPicker = camera;
            [front presentViewController:camera animated:YES completion:nil];
        });
    }
    return JNI_TRUE;
}
