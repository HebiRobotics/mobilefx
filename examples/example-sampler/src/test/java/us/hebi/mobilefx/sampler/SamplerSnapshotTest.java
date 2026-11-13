package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.css.CssParser;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TestFx;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Renders every sampler page in the four themes to target/snapshots/&lt;theme&gt;/&lt;page&gt;.png and a
 * contact sheet per theme to target/snapshots/&lt;theme&gt;.png, for looking at, with the popup of a
 * page's {@link SamplerPages#OPEN} control drawn in, and a demo's tabs opened full screen over its page. The app's
 * catalog goes first, as it starts (catalog.png) and tall enough for all of its rows (catalog-all.png). No pixel
 * asserts yet, only that the stylesheets parse and resolve and that every control got its skin.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SamplerSnapshotTest {

    @BeforeAll
    public static void install() throws Exception {
        System.setProperty("java.awt.headless", "true");
        // still frames of the indeterminate progress, which runs under reduced motion
        System.setProperty("mobilefx.controls.stillProgress", "true");
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            // end states, not a transition caught mid-way
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
        Logger.getLogger("javafx.css").addHandler(warnings);
    }

    @AfterAll
    public static void reset() {
        Logger.getLogger("javafx.css").removeHandler(warnings);
        System.clearProperty("mobilefx.controls.stillProgress");
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @TestFx
    public void snapshotEveryPageInIosLight() throws Exception {
        snapshotEveryPage(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @TestFx
    public void snapshotEveryPageInIosDark() throws Exception {
        snapshotEveryPage(MobileOs.IOS, ColorScheme.DARK);
    }

    @TestFx
    public void snapshotEveryPageInAndroidLight() throws Exception {
        snapshotEveryPage(MobileOs.ANDROID, ColorScheme.LIGHT);
    }

    @TestFx
    public void snapshotEveryPageInAndroidDark() throws Exception {
        snapshotEveryPage(MobileOs.ANDROID, ColorScheme.DARK);
    }

    private static void snapshotEveryPage(MobileOs platform, ColorScheme scheme) throws Exception {
        var problems = new ArrayList<String>();
        warnings.messages.clear();
        String theme = platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
        FxPlatform.runAndWait(() -> {
            CssParser.errorsProperty().clear();
            MobileTheme.setPlatform(platform);
            MobileTheme.appearanceProperty().set(scheme == ColorScheme.DARK ? Appearance.DARK : Appearance.LIGHT);
        });
        var images = new LinkedHashMap<String, BufferedImage>();
        snapshotCatalog(theme, images, problems);
        for (var page : SamplerPages.all()) {
            var content = FxPlatform.runAndWait(page::create);
            // whole, as in the sampler's scroll pane: a page taller than the stage would squeeze its lists
            FxPlatform.runAndWait(() -> content.setMinHeight(Region.USE_PREF_SIZE));
            // in a frame as the sampler's, as tall as the stage like a phone's, so a menu has its room
            // below a short page
            var frame = new MobileRoot(new VBox(content));
            VBox.setVgrow(frame, Priority.ALWAYS);
            var root = new VBox(frame);
            root.setPrefWidth(page.getWidth());
            FxPlatform.showScene(() -> {
                var scene = new Scene(root);
                SamplerFonts.install(scene);
                return scene;
            }, page.getWidth(), STAGE_HEIGHT);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertEquals(scheme, root.getScene().getPreferences().getColorScheme(), theme);
                unskinned(root).forEach(control -> problems.add(theme + "/" + page.getName() + ": no skin on " + control));
            });
            FxPlatform.runAndWait(() -> open(content.lookup("#" + SamplerPages.OPEN)));
            FxPlatform.waitForEvents();
            var image = FxPlatform.runAndWait(() -> withPopups(root, content));
            images.put(page.getName(), image);
            write(image, DIRECTORY.resolve(theme).resolve(fileName(page.getName()) + ".png"));
            if (!page.isDemo()) {
                continue;
            }
            // the demo over its page, then its other tabs
            var demo = FxPlatform.runAndWait(() -> page.openDemo(content));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> unskinned(demo).forEach(control -> problems.add(theme + "/" + page.getName() + " demo: no skin on " + control)));
            var demoImage = FxPlatform.runAndWait(() -> withPopups(root, demo));
            images.put(page.getName() + " - demo", demoImage);
            write(demoImage, DIRECTORY.resolve(theme).resolve(fileName(page.getName() + " - demo") + ".png"));
            // its intro in the sheet of its info button
            FxPlatform.runAndWait(() -> {
                demo.lookup(".info-button").executeAccessibleAction(AccessibleAction.FIRE);
                FxPlatform.finishTransitions();
            });
            FxPlatform.waitForEvents();
            var introImage = FxPlatform.runAndWait(() -> withPopups(root, demo));
            images.put(page.getName() + " - intro", introImage);
            write(introImage, DIRECTORY.resolve(theme).resolve(fileName(page.getName() + " - intro") + ".png"));
            FxPlatform.runAndWait(() -> {
                root.lookupAll(".bottom-sheet").stream().filter(sheet -> sheet instanceof BottomSheet bottom && bottom.isShowing())
                        .forEach(sheet -> ((BottomSheet) sheet).hide());
                FxPlatform.finishTransitions();
            });
            FxPlatform.waitForEvents();
            for (Node tab : FxPlatform.runAndWait(() -> furtherTabs(demo))) {
                String name = page.getName() + " - " + FxPlatform.runAndWait(() -> ((Label) tab.lookup(".label")).getText());
                FxPlatform.runAndWait(() -> {
                    tab.executeAccessibleAction(AccessibleAction.FIRE);
                    FxPlatform.finishTransitions();
                });
                FxPlatform.waitForEvents();
                var tabImage = FxPlatform.runAndWait(() -> withPopups(root, demo));
                images.put(name, tabImage);
                write(tabImage, DIRECTORY.resolve(theme).resolve(fileName(name) + ".png"));
            }
        }
        write(contactSheet(theme, images), DIRECTORY.resolve(theme + ".png"));
        FxPlatform.runAndWait(() -> CssParser.errorsProperty()
                .forEach(error -> problems.add(theme + ": " + error)));
        System.out.println("Snapshots: " + DIRECTORY.toAbsolutePath());
        warnings.messages.forEach(message -> problems.add("javafx.css: " + message));
        assertEquals(List.of(), problems);
    }

    // The sampler as it starts in a phone's window, with its look menu open, then in one as much taller as its catalog's
    // rows scroll below it
    private static void snapshotCatalog(String theme, Map<String, BufferedImage> images, List<String> problems) throws Exception {
        var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
        var scroll = (ScrollPane) FxPlatform.runAndWait(() -> CatalogTest.split(root).getList().getContent());
        double below = FxPlatform.runAndWait(() -> scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
        snapshotCatalog(theme, "Catalog", root, images, problems);
        var look = FxPlatform.runAndWait(() -> (MenuButton) root.lookup("." + LookMenu.STYLE_CLASS));
        FxPlatform.runAndWait(() -> {
            look.show();
            FxPlatform.finishTransitions();
        });
        FxPlatform.waitForEvents();
        var lookImage = FxPlatform.runAndWait(() -> withPopups(root, root));
        images.put("Catalog - look", lookImage);
        write(lookImage, DIRECTORY.resolve(theme).resolve(fileName("Catalog - look") + ".png"));
        FxPlatform.runAndWait(() -> {
            look.hide();
            FxPlatform.finishTransitions();
        });
        FxPlatform.waitForEvents();
        snapshotCatalog(theme, "Catalog - all", CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852 + Math.max(0, below)), images, problems);
    }

    private static void snapshotCatalog(String theme, String name, MobileRoot root, Map<String, BufferedImage> images, List<String> problems) throws IOException {
        FxPlatform.runAndWait(() -> {
            FxPlatform.finishTransitions();
            unskinned(root).forEach(control -> problems.add(theme + "/" + name + ": no skin on " + control));
        });
        FxPlatform.waitForEvents();
        var image = FxPlatform.runAndWait(() -> toBufferedImage(snapshot(root, root.getWidth(), root.getHeight())));
        images.put(name, image);
        write(image, DIRECTORY.resolve(theme).resolve(fileName(name) + ".png"));
    }

    private static List<String> unskinned(Parent parent) {
        var missing = new ArrayList<String>();
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Control control && control.getSkin() == null) {
                missing.add(control.getClass().getSimpleName() + control.getStyleClass());
            }
            if (child instanceof Parent nested) {
                missing.addAll(unskinned(nested));
            }
        }
        return missing;
    }

    private static void open(Node node) {
        if (node instanceof ComboBoxBase<?> box) {
            box.show();
        } else if (node instanceof ChoiceBox<?> box) {
            box.show();
        } else if (node instanceof MenuButton button) {
            button.show();
        } else if (node != null) {
            throw new IllegalArgumentException("cannot open " + node);
        }
    }

    // The names of a shell's tabs after the first, on its tab bar or on Material's rail
    private static List<Node> furtherTabs(Shell shell) {
        return Stream.of(".tab-bar .tab", ".rail .tab")
                .flatMap(selector -> shell.lookupAll(selector).stream())
                .skip(1)
                .toList();
    }

    // The page with the popup windows that show over it drawn in, which a snapshot of the scene leaves out, then hidden
    private static BufferedImage withPopups(Region root, Region content) {
        var popups = Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(window -> (PopupWindow) window)
                .toList();
        var origin = root.localToScreen(0, 0);
        double bottom = content.getHeight();
        for (var popup : popups) {
            bottom = Math.max(bottom, popup.getY() + popup.getScene().getRoot().getBoundsInParent().getMaxY() - origin.getY());
        }
        // a menu in the scene with its shadow, which the snapshot of the scene has, and a dialog's card
        for (String selector : List.of(".scene-menu .menu-surface", ".scene-dialog > .dialog-pane")) {
            for (Node surface : root.lookupAll(selector)) {
                bottom = Math.max(bottom, root.sceneToLocal(surface.localToScene(surface.getBoundsInLocal())).getMaxY());
            }
        }
        var image = toBufferedImage(snapshot(root, root.getWidth(), bottom));
        var graphics = image.createGraphics();
        for (var popup : popups) {
            var popupRoot = popup.getScene().getRoot();
            var params = new SnapshotParameters();
            params.setFill(javafx.scene.paint.Color.TRANSPARENT);
            var bounds = popupRoot.getBoundsInParent();
            graphics.drawImage(toBufferedImage(popupRoot.snapshot(params, null)),
                    (int) Math.round(popup.getX() + bounds.getMinX() - origin.getX()),
                    (int) Math.round(popup.getY() + bounds.getMinY() - origin.getY()), null);
            popup.hide();
        }
        graphics.dispose();
        return image;
    }

    // to the end of a page that is taller than the stage, which draws past its frame
    private static Image snapshot(Region root, double width, double contentHeight) {
        var params = new SnapshotParameters();
        params.setViewport(new Rectangle2D(0, 0, width, Math.ceil(contentHeight)));
        params.setFill(javafx.scene.paint.Color.TRANSPARENT);
        return root.snapshot(params, null);
    }

    private static BufferedImage contactSheet(String theme, Map<String, BufferedImage> pages) {
        int cellWidth = (int) SamplerPages.PHONE_WIDTH;
        int sliceHeight = (int) STAGE_HEIGHT;
        int cellHeight = pages.values().stream().mapToInt(page -> Math.min(cellHeight(page, cellWidth), sliceHeight)).max().orElse(0);
        int cells = pages.values().stream().mapToInt(page -> slices(cellHeight(page, cellWidth), sliceHeight)).sum();
        int rows = (cells + COLUMNS - 1) / COLUMNS;
        var sheet = new BufferedImage(COLUMNS * (cellWidth + GAP) + GAP, rows * (cellHeight + LABEL + GAP) + GAP + LABEL,
                BufferedImage.TYPE_INT_RGB);
        var graphics = sheet.createGraphics();
        graphics.setColor(new Color(0x80, 0x80, 0x80));
        graphics.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        graphics.setColor(Color.WHITE);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        graphics.drawString(theme, GAP, GAP + 12);
        int i = 0;
        for (var page : pages.entrySet()) {
            // a wide page shrinks to the cell
            var image = page.getValue();
            int width = Math.min(cellWidth, image.getWidth());
            int height = cellHeight(image, cellWidth);
            // a page taller than the stage goes on in the next cells, the sheet's rows stay as tall as a phone
            int slices = slices(height, sliceHeight);
            for (int slice = 0; slice < slices; slice++, i++) {
                int x = GAP + (i % COLUMNS) * (cellWidth + GAP);
                int y = GAP + LABEL + (i / COLUMNS) * (cellHeight + LABEL + GAP);
                graphics.drawString(slices == 1 ? page.getKey() : page.getKey() + " (" + (slice + 1) + "/" + slices + ")", x, y + 14);
                int top = slice * sliceHeight;
                int bottom = Math.min(top + sliceHeight, height);
                graphics.drawImage(image, x, y + LABEL, x + width, y + LABEL + bottom - top,
                        0, top * image.getHeight() / height, image.getWidth(), bottom * image.getHeight() / height, null);
            }
        }
        graphics.dispose();
        return sheet;
    }

    private static int slices(int height, int sliceHeight) {
        return Math.max(1, (height + sliceHeight - 1) / sliceHeight);
    }

    private static int cellHeight(BufferedImage image, int cellWidth) {
        return image.getWidth() <= cellWidth ? image.getHeight() : image.getHeight() * cellWidth / image.getWidth();
    }

    /**
     * javafx-swing is not a dependency here, so the ARGB pixels are copied by hand
     */
    private static BufferedImage toBufferedImage(Image image) {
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

    private static void write(BufferedImage image, Path file) throws IOException {
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private static String fileName(String page) {
        return page.toLowerCase().replace(" - ", "-").replace(' ', '-');
    }

    private static class Warnings extends Handler {

        @Override
        public void publish(LogRecord record) {
            if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                messages.add(record.getMessage());
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }

        final List<String> messages = new ArrayList<>();

    }

    private static final Warnings warnings = new Warnings();
    private static final Path DIRECTORY = Path.of("target", "snapshots");
    private static final double STAGE_HEIGHT = 1200;
    private static final int COLUMNS = 6;
    private static final int GAP = 16;
    private static final int LABEL = 22;

}
