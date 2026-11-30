package us.hebi.mobile.camera;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.camera.MobileCamera.Failure;
import us.hebi.mobile.camera.MobileCamera.Frame;
import us.hebi.mobile.camera.MobileCamera.RecordingListener;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * @author Florian Enner
 * @since 17 Nov 2026
 */
class MobileCameraTest {

    @Test
    void desktopRecordingTellsTheFailureListener() {
        List<Failure> failures = new ArrayList<>();
        Consumer<Failure> listener = failures::add;
        MobileCamera.addFailureListener(listener, Runnable::run);
        try {
            assertFalse(MobileCamera.isAvailable());
            MobileCamera.startRecording(Path.of("recording.mp4"), 30, false, new RecordingListener() {
                @Override
                public void onStarted(int width, int height, int fps, int rotationDegrees, boolean audio) {
                }

                @Override
                public void onFrame(Frame frame) {
                }
            });
            assertEquals(List.of(Failure.INTERNAL), failures);
        } finally {
            MobileCamera.stopRecording();
            MobileCamera.removeFailureListener(listener);
        }
    }

}
