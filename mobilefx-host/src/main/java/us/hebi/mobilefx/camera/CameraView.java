package us.hebi.mobilefx.camera;

import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;

/**
 * Shows the live preview of MobileCamera in the scene. The preview runs from MobileCamera.startPreview() until
 * stopPreview(). It shows the whole frame, with empty bars if the view has a different shape. With
 * MobileCamera.setPreviewFill(true) the frame is cropped to fill the view instead.
 * <p>
 * Create and use the view on the FX thread. There is only one native preview, so only one CameraView can show it at a
 * time. close() closes the preview, and a CameraView that is created afterwards gets a new one. Taps go to the nodes on
 * top of the view, because interactive is false by default. The style class is camera-view. On the desktop it shows the
 * placeholder of NativeView.
 * <p>
 * Similar to AVCaptureVideoPreviewLayer in iOS and PreviewView in CameraX.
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
