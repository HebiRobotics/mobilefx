package us.hebi.mobilefx.testing;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import javax.imageio.ImageIO;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Writes a node's screenshot to its theme's directory
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class ScreenshotsTest {

    @FxTest
    public void writesAPngOfTheNodeInItsThemeDirectory() throws Exception {
        var box = new Region();
        box.setPrefSize(120, 80);
        box.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        FxTester.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        FxTester.waitForEvents();
        Path file = Screenshots.write(box, "ios-light", "screenshots-test");
        assertEquals(Path.of("target", "snapshots", "ios-light", "screenshots-test.png"), file);
        var image = ImageIO.read(file.toFile());
        assertEquals(120, image.getWidth());
        assertEquals(80, image.getHeight());
    }

}
