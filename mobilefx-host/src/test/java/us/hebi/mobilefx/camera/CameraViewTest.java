package us.hebi.mobilefx.camera;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The view closes the camera's preview once, and the next view gets a new one
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public class CameraViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void closeClosesThePreviewOnce() {
        FxTestToolkit.runAndWait(() -> {
            var view = new CameraView();
            var preview = MobileCamera.getPreview();
            assertTrue(view.getStyleClass().containsAll(List.of("native-view", "camera-view")));
            assertFalse(view.isInteractive(), "taps go to the nodes over it");
            assertFalse(view.isNativeAccessibility(), "one element with the accessibleText");

            view.close();
            assertTrue(view.isClosed());
            assertTrue(preview.isClosed(), "the preview closed");
            assertEquals(0, view.getNativeId());
            view.close();
            assertTrue(view.isClosed());

            var next = new CameraView();
            assertNotSame(preview, MobileCamera.getPreview(), "a new preview");
            assertFalse(MobileCamera.getPreview().isClosed());
            next.close();
        });
    }

}
