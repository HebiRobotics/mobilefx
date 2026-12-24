package us.hebi.mobilefx.testing;

import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.Background;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.NativeView;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Records what the controls ask of the host until it closes
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FakeHostTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void recordsUntilClosed() {
        FxTestToolkit.runAndWait(() -> {
            var before = MobileTheme.getPlatform();
            MobileTheme.setPlatform(MobileOs.IOS);
            var field = new TextField();
            var other = new TextField();
            var host = FakeHost.install();
            Scene scene;
            try {
                host.setKeyboardOwner(null);
                scene = new Scene(new MobileRoot(new VBox(field, other)), 400, 800);
                assertEquals(List.of(MobileTheme.getAppliedOrientationLock()), host.getOrientationLocks(), "the lock at install");
                assertEquals(List.of(MobileTheme.isKeepingScreenOn()), host.getKeepScreenOnStates());
                assertEquals(List.of(MobileTheme.getAppearance()), host.getSystemAppearances());
                assertEquals(List.of(false), host.getStatusBarHiddenStates());

                InputTraits.showKeyboard(field);
                assertEquals(List.of(field), host.getShowKeyboardRequests());
                assertSame(field, scene.getFocusOwner(), "focused as on the phones");
                host.setKeyboardOwner(field);
                InputTraits.hideKeyboard(field);
                assertEquals(List.of(field), host.getHideKeyboardRequests());
            } finally {
                host.close();
                MobileTheme.setPlatform(before);
            }
            InputTraits.showKeyboard(other);
            assertSame(other, scene.getFocusOwner(), "the desktop's requestFocus again");
            assertEquals(List.of(field), host.getShowKeyboardRequests(), "no more after close");
        });
    }

    @FxTest
    public void snapshotShowsThroughTheHoleAndTheOuterHole() throws Exception {
        var host = FakeHost.install();
        try {
            var view = new NativeView(new NativeView.Peer() {
                @Override
                public void setFrame(double x, double y, double width, double height) {
                }

                @Override
                public void setShown(boolean shown) {
                }

                @Override
                public void setInteractive(boolean interactive) {
                }

                @Override
                public int getId() {
                    return 0;
                }

                @Override
                public void close() {
                }
            });
            var page = new StackPane(view);
            page.setBackground(Background.fill(Color.RED));
            var root = new MobileRoot(page);
            var scene = FxTestToolkit.showScene(() -> new Scene(root, 300, 400), 300, 400);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, host.getHoles().size());
            assertEquals(1, host.getOuterHoles().size());
            var image = root.snapshot(null, null);
            assertEquals(Color.RED, image.getPixelReader().getColor(150, 200), "the page below the view");
        } finally {
            host.close();
        }
    }

}
