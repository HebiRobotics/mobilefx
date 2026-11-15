package us.hebi.mobilefx.testing;

import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;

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
        FxTester.startOrAttach();
    }

    @FxTest
    public void recordsUntilClosed() {
        FxTester.runAndWait(() -> {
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
                assertEquals(List.of(MobileTheme.isAppliedKeepScreenOn()), host.getKeepScreenOnStates());
                assertEquals(List.of(MobileTheme.getAppearance()), host.getSystemAppearances());
                assertEquals(List.of(false), host.getStatusBarHiddenStates());

                InputTraits.showKeyboard(field);
                assertEquals(List.of(field), host.getShownKeyboards());
                assertSame(field, scene.getFocusOwner(), "focused as on the phones");
                host.setKeyboardOwner(field);
                InputTraits.hideKeyboard(field);
                assertEquals(List.of(field), host.getHiddenKeyboards());
            } finally {
                host.close();
                MobileTheme.setPlatform(before);
            }
            InputTraits.showKeyboard(other);
            assertSame(other, scene.getFocusOwner(), "the desktop's requestFocus again");
            assertEquals(List.of(field), host.getShownKeyboards(), "no more after close");
        });
    }

}
