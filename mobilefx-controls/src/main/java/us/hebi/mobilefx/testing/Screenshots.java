package us.hebi.mobilefx.testing;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.paint.Color;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Screenshots of nodes in the themes, written to target/snapshots/&lt;theme&gt;/&lt;name&gt;.png
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class Screenshots {

    /**
     * The theme installed with its end states, still progress and no animations, until it is closed. From any thread.
     */
    public static StillLook stillLook() {
        try {
            FxTester.startOrAttach();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return new StillLook();
    }

    /**
     * Switches to the platform and color scheme, returns the theme's name such as ios-light. From any thread.
     */
    public static String useTheme(MobileOs platform, ColorScheme scheme) {
        FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.setAppearance(scheme == ColorScheme.DARK ? Appearance.DARK : Appearance.LIGHT);
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        });
        return platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
    }

    /**
     * The node as it shows now on a transparent fill, so settle the scene or finish its transitions first. FX thread
     * only.
     */
    public static BufferedImage snapshot(Node node) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("not on the FX thread: " + Thread.currentThread().getName());
        }
        var params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return toBufferedImage(node.snapshot(params, null));
    }

    /**
     * The image as ARGB pixels, e.g. of a snapshot with its own parameters
     */
    public static BufferedImage toBufferedImage(Image image) {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        var buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var row = new int[width];
        var format = PixelFormat.getIntArgbInstance();
        for (int y = 0; y < height; y++) {
            image.getPixelReader().getPixels(0, y, width, 1, format, row, 0, width);
            buffered.setRGB(0, y, width, 1, row, 0, width);
        }
        return buffered;
    }

    /**
     * Writes target/snapshots/&lt;theme&gt;/&lt;name&gt;.png in the working directory, Maven's module directory
     */
    public static Path write(BufferedImage image, String theme, String name) {
        var file = DIRECTORY.resolve(theme).resolve(name + ".png");
        try {
            Files.createDirectories(file.getParent());
            ImageIO.write(image, "png", file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    public static Path write(Node node, String theme, String name) {
        return write(snapshot(node), theme, name);
    }

    /**
     * The animations, appearance, platform and stylesheet from before {@link #stillLook}, which close puts back
     */
    public static final class StillLook implements AutoCloseable {

        private StillLook() {
            System.setProperty(STILL_PROGRESS, "true");
            FxTester.runAndWait(() -> {
                animations = MobileTheme.getAnimations();
                appearance = MobileTheme.getAppearance();
                platform = MobileTheme.getPlatform();
                stylesheet = Application.getUserAgentStylesheet();
                MobileTheme.install();
                // again after a test class before this one reset it, install runs once per JVM
                Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
                // end states, not a transition caught mid-way
                MobileTheme.setAnimations(Animations.OFF);
            });
        }

        @Override
        public void close() {
            System.clearProperty(STILL_PROGRESS);
            FxTester.runAndWait(() -> {
                MobileTheme.setAnimations(animations);
                MobileTheme.setAppearance(appearance);
                MobileTheme.setPlatform(platform);
                Application.setUserAgentStylesheet(stylesheet);
            });
        }

        private Animations animations;
        private Appearance appearance;
        private MobileOs platform;
        private String stylesheet;

    }

    private Screenshots() {
    }

    private static final Path DIRECTORY = Path.of("target", "snapshots");
    // read by ProgressLoop, still frames of the indeterminate progress, which runs under reduced motion
    private static final String STILL_PROGRESS = "mobilefx.controls.stillProgress";

}
