package us.hebi.mobilefx.camera;

import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;

/**
 * The live preview of MobileCamera in the scene, like AVCaptureVideoPreviewLayer on iOS and CameraX's PreviewView on
 * Android, with the style class camera-view. Create and use it on the FX thread. The preview runs from
 * MobileCamera.startPreview() to stopPreview() and shows the whole frame letterboxed unless
 * MobileCamera.setPreviewFill(true). Taps go to the nodes over it, since interactive is false by default. The
 * platform's preview is one view, so one CameraView shows at a time. close() closes the preview, and a CameraView
 * made afterwards gets a new one. On the desktop it shows NativeView's placeholder.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public class CameraView extends NativeView {

    public CameraView() {
        super(MobileFx.createPeer(MobileCamera.getPreview()));
        getStyleClass().add("camera-view");
        setInteractive(false);
    }

}
