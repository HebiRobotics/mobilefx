# mobilefx-camera

The camera's live preview as a node: `CameraView`, a `NativeView` over the preview of `mobile-camera`, AVCaptureVideoPreviewLayer on iOS and CameraX's PreviewView on Android. It keeps the preview at its place in the layout, so the app's sheets, dialogs and menus draw over it. `CameraView` is its one class. On the desktop it shows `NativeView`'s placeholder.

[docs/services.md](../docs/services.md#mobilecamera) shows how to use it with `MobileCamera`.
