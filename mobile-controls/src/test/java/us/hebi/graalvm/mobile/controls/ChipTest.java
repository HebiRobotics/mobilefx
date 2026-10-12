package us.hebi.graalvm.mobile.controls;

import javafx.scene.Scene;
import javafx.scene.control.ContentDisplay;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The touch target of the platform around the chip, the check only on a selected Android chip
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ChipTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void targetAndCheck() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var chip = new Chip("Arms");
                var root = new StackPane(chip);
                var scene = new Scene(root, 393, 200);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                assertEquals(platform == MobileOs.IOS ? 44 : 48, chip.getHeight(), platform.name());
                assertEquals(ContentDisplay.TEXT_ONLY, chip.getContentDisplay(), platform.name());
                chip.setSelected(true);
                root.applyCss();
                assertEquals(platform == MobileOs.IOS ? ContentDisplay.TEXT_ONLY : ContentDisplay.LEFT, chip.getContentDisplay(), platform.name());
            });
        }
    }

}
