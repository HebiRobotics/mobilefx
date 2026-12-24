package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.css.CssParser;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleAction;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.ControlClock;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.OnScreenKeyboard;
import us.hebi.mobilefx.controls.RichTooltip;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Renders every sampler page in the four themes to target/snapshots/&lt;theme&gt;/&lt;page&gt;.png, with a contact
 * sheet per theme in target/snapshots/&lt;theme&gt;.png. The pictures are for looking at and include the popup of the
 * {@link Samples#OPEN} control of a page. There are no pixel asserts yet, only checks that the stylesheets parse and
 * resolve and that every control has a skin.
 * <p>
 * The tabs of the app come first:
 * <ul>
 * <li>showcase.png and showcase-look.png with the look sheet open
 * <li>showcase-all.png in a window that is tall enough for all rows
 * <li>components.png with the Components tab, and components-all.png in a window that is tall enough for all its rows
 * <li>showcase-tablet.png with a pattern beside the Showcase on a tablet
 * </ul>
 * A demo is opened in full screen over its page. There are also pictures of the info sheet of the demo, the other tabs,
 * the page with the bottom app bar, the expanded rail of Material, and the tab bar at the top of the iPad once the
 * sidebar is hidden. A pattern is pushed on the Showcase of a phone.
 * <p>
 * With -Dmobilefx.docPictures=true it also writes one picture per tagged section of a component page to
 * target/doc-pictures for the docs.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SamplerSnapshotTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.ensureStarted();
        frozen = FxTestToolkit.freezeMotion();
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        Logger.getLogger("javafx.css").addHandler(warnings);
        snapshots = SnapshotWriter.toDirectory(DIRECTORY);
        snapshots.setScale(1);
        if (DOC_PICTURES) {
            pictures = SnapshotWriter.toDirectory(Path.of("target", "doc-pictures"));
            pictures.setScale(1);
        }
    }

    @AfterAll
    public static void reset() throws IOException {
        snapshots.close();
        if (DOC_PICTURES) {
            pictures.close();
            Files.write(Path.of("target", "doc-pictures", "sections.tsv"), sections);
        }
        Logger.getLogger("javafx.css").removeHandler(warnings);
        frozen.close();
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void snapshotEveryPageInIosLight() throws Exception {
        snapshotEveryPage(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @FxTest
    public void snapshotEveryPageInIosDark() throws Exception {
        snapshotEveryPage(MobileOs.IOS, ColorScheme.DARK);
    }

    @FxTest
    public void snapshotEveryPageInAndroidLight() throws Exception {
        snapshotEveryPage(MobileOs.ANDROID, ColorScheme.LIGHT);
    }

    @FxTest
    public void snapshotEveryPageInAndroidDark() throws Exception {
        snapshotEveryPage(MobileOs.ANDROID, ColorScheme.DARK);
    }

    private static void snapshotEveryPage(MobileOs platform, ColorScheme scheme) throws Exception {
        var problems = new ArrayList<String>();
        warnings.messages.clear();
        FxTestToolkit.runAndWait(() -> CssParser.errorsProperty().clear());
        FxTestToolkit.useTheme(platform, scheme);
        String theme = FxTestToolkit.runAndWait(MobileTheme::getName);
        assertEquals(platform.name().toLowerCase() + "-" + scheme.name().toLowerCase(), theme);
        snapshots.setDirectory(theme);
        var images = new LinkedHashMap<String, Image>();
        snapshotTabs(theme, images, problems);
        for (var page : Samples.getAll()) {
            if (page.isPattern()) {
                snapshotPattern(theme, page, images, problems);
                continue;
            }
            var content = FxTestToolkit.runAndWait(page::createContent);
            // at full height as in the sampler, since a page taller than the stage would squeeze its lists
            FxTestToolkit.runAndWait(() -> content.setMinHeight(Region.USE_PREF_SIZE));
            // in a frame like the one of the sampler, which is as tall as the stage like on a phone, so a menu has room
            // below a short page
            var frame = new MobileRoot(new VBox(content));
            VBox.setVgrow(frame, Priority.ALWAYS);
            var root = new VBox(frame);
            root.setPrefWidth(width(page));
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(root);
                SamplerFonts.install(scene);
                return scene;
            }, width(page), STAGE_HEIGHT);
            FxTestToolkit.waitForEvents();
            // grows with a page that is taller than the stage, so that the background of the root reaches the end of
            // the page
            FxTestToolkit.runAndWait(() -> root.getScene().getWindow().setHeight(Math.max(STAGE_HEIGHT, frame.getHeight())));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(scheme, root.getScene().getPreferences().getColorScheme(), theme);
                unskinned(root).forEach(control -> problems.add(theme + "/" + page.getName() + ": no skin on " + control));
            });
            if (DOC_PICTURES && DOC_GROUPS.contains(page.getGroup())) {
                FxTestToolkit.runAndWait(() -> writeSections(theme, page, root, content));
            }
            FxTestToolkit.runAndWait(() -> open(content.lookup("#" + Samples.OPEN)));
            FxTestToolkit.waitForEvents();
            var image = FxTestToolkit.runAndWait(() -> withPopups(root, content));
            images.put(page.getName(), image);
            snapshots.write(SamplerExport.toFileName(page.getName()), image);
            if (!page.isDemo()) {
                continue;
            }
            // the demo over its page, then its other tabs
            var demo = FxTestToolkit.runAndWait(() -> page.openDemo(content));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> CatalogPageTest.stopRunning(demo));
            FxTestToolkit.runAndWait(() -> unskinned(demo).forEach(control -> problems.add(theme + "/" + page.getName() + " demo: no skin on " + control)));
            var demoImage = FxTestToolkit.runAndWait(() -> withPopups(root, demo));
            images.put(page.getName() + " - demo", demoImage);
            snapshots.write(SamplerExport.toFileName(page.getName() + " - demo"), demoImage);
            // its intro in the sheet of its info button
            FxTestToolkit.runAndWait(() -> {
                demo.lookup(".info-button").executeAccessibleAction(AccessibleAction.FIRE);
                FxTestToolkit.waitForIdle();
            });
            FxTestToolkit.waitForEvents();
            var introImage = FxTestToolkit.runAndWait(() -> withPopups(root, demo));
            images.put(page.getName() + " - intro", introImage);
            snapshots.write(SamplerExport.toFileName(page.getName() + " - intro"), introImage);
            FxTestToolkit.runAndWait(() -> {
                root.lookupAll(".bottom-sheet").stream().filter(sheet -> sheet instanceof BottomSheet bottom && bottom.isShowing())
                        .forEach(sheet -> ((BottomSheet) sheet).hide());
                FxTestToolkit.waitForIdle();
            });
            FxTestToolkit.waitForEvents();
            for (Node tab : FxTestToolkit.runAndWait(() -> furtherTabs(demo))) {
                String name = page.getName() + " - " + FxTestToolkit.runAndWait(() -> ((Label) tab.lookup(".label")).getText());
                FxTestToolkit.runAndWait(() -> {
                    tab.executeAccessibleAction(AccessibleAction.FIRE);
                    FxTestToolkit.waitForIdle();
                });
                FxTestToolkit.waitForEvents();
                var tabImage = FxTestToolkit.runAndWait(() -> withPopups(root, demo));
                images.put(name, tabImage);
                snapshots.write(SamplerExport.toFileName(name), tabImage);
            }
            // The page with the bottom app bar, pushed by a row of the last tab, and then back again. Material has a
            // flexible bar with the FAB above it, and iOS has a UIToolbar with the action of the FAB.
            var bottomBarRow = FxTestToolkit.runAndWait(() -> demo.lookupAll(".list-item").stream()
                    .filter(node -> node instanceof ListItem item && "With a bottom app bar".equals(item.getTitle()))
                    .findFirst().orElse(null));
            if (bottomBarRow != null) {
                String name = page.getName() + " - bottom app bar";
                FxTestToolkit.runAndWait(() -> {
                    bottomBarRow.executeAccessibleAction(AccessibleAction.FIRE);
                    FxTestToolkit.waitForIdle();
                });
                FxTestToolkit.waitForEvents();
                var barImage = FxTestToolkit.runAndWait(() -> withPopups(root, demo));
                images.put(name, barImage);
                snapshots.write(SamplerExport.toFileName(name), barImage);
                FxTestToolkit.runAndWait(() -> {
                    demo.back();
                    FxTestToolkit.waitForIdle();
                });
                FxTestToolkit.waitForEvents();
            }
            // Material's rail expanded by its menu button, iOS has none
            var railMenu = FxTestToolkit.runAndWait(() -> demo.lookup(".rail > .header > .icon-button"));
            if (railMenu != null && FxTestToolkit.runAndWait(railMenu::isVisible)) {
                String name = page.getName() + " - expanded rail";
                FxTestToolkit.runAndWait(() -> {
                    railMenu.executeAccessibleAction(AccessibleAction.FIRE);
                    FxTestToolkit.waitForIdle();
                });
                FxTestToolkit.waitForEvents();
                var railImage = FxTestToolkit.runAndWait(() -> withPopups(root, demo));
                images.put(name, railImage);
                snapshots.write(SamplerExport.toFileName(name), railImage);
            }
            // the button on the iPad that replaces the tab sidebar with the tab bar at the top, Android has none
            var sidebarToggle = FxTestToolkit.runAndWait(() -> demo.lookup(".rail .sidebar-toggle"));
            if (sidebarToggle != null && FxTestToolkit.runAndWait(sidebarToggle::isVisible)) {
                String name = page.getName() + " - top tab bar";
                FxTestToolkit.runAndWait(() -> {
                    sidebarToggle.executeAccessibleAction(AccessibleAction.FIRE);
                    FxTestToolkit.waitForIdle();
                });
                FxTestToolkit.waitForEvents();
                var topImage = FxTestToolkit.runAndWait(() -> withPopups(root, demo));
                images.put(name, topImage);
                snapshots.write(SamplerExport.toFileName(name), topImage);
            }
        }
        var sheet = FxTestToolkit.runAndWait(() -> contactSheet(theme, images));
        snapshots.setDirectory("");
        snapshots.write(theme, sheet);
        snapshots.setDirectory(theme);
        FxTestToolkit.runAndWait(() -> CssParser.errorsProperty()
                .forEach(error -> problems.add(theme + ": " + error)));
        System.out.println("Snapshots: " + DIRECTORY.toAbsolutePath());
        warnings.messages.forEach(message -> problems.add("javafx.css: " + message));
        assertEquals(List.of(), problems);
    }

    // The sampler in the window of a phone, first as it starts, then with the look sheet open, and then in a window
    // that is tall enough for all rows of the Showcase. The Components tab follows without the sheet, and then the
    // Showcase on a tablet.
    private static void snapshotTabs(String theme, Map<String, Image> images, List<String> problems) throws Exception {
        var root = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852);
        double below = below((ScrollPane) FxTestToolkit.runAndWait(() -> CatalogPageTest.showcase(root).getContent()));
        snapshotTab(theme, "Showcase", root, images, problems);
        var look = FxTestToolkit.runAndWait(() -> (IconButton) root.lookup("." + AppearanceButton.STYLE_CLASS));
        FxTestToolkit.runAndWait(() -> {
            look.fire();
            FxTestToolkit.waitForIdle();
        });
        FxTestToolkit.waitForEvents();
        var lookImage = FxTestToolkit.runAndWait(() -> withPopups(root, root));
        images.put("Showcase - look", lookImage);
        snapshots.write(SamplerExport.toFileName("Showcase - look"), lookImage);
        FxTestToolkit.runAndWait(() -> {
            root.lookupAll(".bottom-sheet").stream().map(BottomSheet.class::cast).filter(BottomSheet::isShowing)
                    .findFirst().orElseThrow().hide();
            FxTestToolkit.waitForIdle();
        });
        FxTestToolkit.waitForEvents();
        snapshotTab(theme, "Showcase - all", CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852 + below), images, problems);

        var components = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852);
        below = below((ScrollPane) FxTestToolkit.runAndWait(() -> CatalogPageTest.components(components).getList().getContent()));
        snapshotTab(theme, "Components", components, images, problems);
        var all = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852 + below);
        CatalogPageTest.components(all);
        snapshotTab(theme, "Components - all", all, images, problems);

        // the cards of the Showcase in the list column of a tablet in landscape, beside a pattern
        var tablet = CatalogPageTest.startSampler(1180, 820);
        CatalogPageTest.open(FxTestToolkit.runAndWait(() -> (ListDetailPage) ((Shell) tablet.getContent()).getCurrentPage()), "Product Catalog");
        snapshotTab(theme, "Showcase - tablet", tablet, images, problems);
    }

    // a picture of each tagged section at full width, from below the header to the next one, before the popup of the
    // page opens
    private static void writeSections(String theme, Samples.SamplerPage page, Region root, Region content) {
        var area = root.sceneToLocal(content.localToScene(content.getBoundsInLocal()));
        var image = snapshot(root, root.getWidth(), area.getMaxY());
        var tags = content.lookupAll(".api-tag").stream()
                .sorted(Comparator.comparingDouble(tag -> bounds(root, header(tag)).getMinY()))
                .toList();
        var keys = new HashSet<String>();
        for (int i = 0; i < tags.size(); i++) {
            var header = header(tags.get(i));
            String title = header instanceof ListSection section ? section.getText()
                    : ((Labeled) ((Parent) header).getChildrenUnmodifiable().get(0)).getText();
            String key = SamplerExport.toFileName(page.getName()) + "--" + slug(title);
            for (int n = 2; !keys.add(key); n++) {
                key = SamplerExport.toFileName(page.getName()) + "--" + slug(title) + "-" + n;
            }
            int x = (int) Math.max(0, Math.round(area.getMinX()));
            int y = (int) Math.ceil(bounds(root, header).getMaxY());
            int width = (int) Math.min(image.getWidth(), Math.round(area.getMaxX())) - x;
            double next = i + 1 < tags.size() ? bounds(root, header(tags.get(i + 1))).getMinY() : area.getMaxY();
            int height = (int) Math.min(image.getHeight(), Math.floor(next)) - y;
            if (height < 8) {
                System.out.println("Doc pictures: skipped " + theme + "/" + key + ", " + height + " px");
                continue;
            }
            pictures.setDirectory(theme);
            pictures.write(key, new WritableImage(image.getPixelReader(), x, y, width, height));
            sections.add(String.join("\t", theme, key, page.getName(), title, ((Labeled) tags.get(i)).getText(),
                    String.valueOf(x), String.valueOf(y), String.valueOf(width), String.valueOf(height)));
        }
    }

    // the header of a tag, which is the ListSection of a group or the row with the title and the tag of a section
    private static Node header(Node tag) {
        for (Node node = tag; node != null; node = node.getParent()) {
            if (node instanceof ListSection) {
                return node;
            }
        }
        return tag.getParent();
    }

    private static Bounds bounds(Region root, Node node) {
        return root.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
    }

    private static String slug(String title) {
        return title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    // a pattern as the Showcase pushes it on a phone, with its own bars
    private static void snapshotPattern(String theme, Samples.SamplerPage page, Map<String, Image> images,
            List<String> problems) throws Exception {
        var root = CatalogPageTest.startSampler(width(page), 852);
        CatalogPageTest.open(FxTestToolkit.runAndWait(() -> (ListDetailPage) ((Shell) root.getContent()).getCurrentPage()), page.getName());
        snapshotTab(theme, page.getName(), root, images, problems);
    }

    // how far the content of the scroll pane extends below the viewport
    private static double below(ScrollPane scroll) {
        return FxTestToolkit.runAndWait(() -> Math.max(0, scroll.getContent().getLayoutBounds().getHeight()
                - scroll.getViewportBounds().getHeight()));
    }

    private static void snapshotTab(String theme, String name, MobileRoot root, Map<String, Image> images, List<String> problems) {
        FxTestToolkit.runAndWait(() -> {
            FxTestToolkit.waitForIdle();
            unskinned(root).forEach(control -> problems.add(theme + "/" + name + ": no skin on " + control));
        });
        FxTestToolkit.waitForEvents();
        var image = FxTestToolkit.runAndWait(() -> snapshot(root, root.getWidth(), root.getHeight()));
        images.put(name, image);
        snapshots.write(SamplerExport.toFileName(name), image);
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

    static void open(Node node) {
        if (node instanceof ComboBoxBase<?> box) {
            box.show();
        } else if (node instanceof ChoiceBox<?> box) {
            box.show();
        } else if (node instanceof MenuButton button) {
            button.show();
        } else if (node instanceof Control control && control.getTooltip() instanceof RichTooltip tooltip) {
            tooltip.showInScene(control);
        } else if (node instanceof OnScreenKeyboard keyboard) {
            // past the delay of the long-press list of the e key, on the stepped clock
            ControlClock.setMode(ControlClock.Mode.MANUAL);
            hold(keyboard, "e");
            ControlClock.advance(1_000_000_000L);
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
        } else if (node != null) {
            throw new IllegalArgumentException("cannot open " + node);
        }
    }

    // Presses a letter key without releasing it, which shows its held look
    private static void hold(OnScreenKeyboard keyboard, String letter) {
        var key = keyboard.lookupAll(".key").stream()
                .filter(node -> node instanceof Parent parent && parent.getChildrenUnmodifiable().stream()
                        .anyMatch(child -> child instanceof Text text && letter.equalsIgnoreCase(text.getText())))
                .findFirst().orElseThrow();
        key.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null));
    }

    // the tabs of a shell after the first one, in the tab bar or the rail
    private static List<Node> furtherTabs(Shell shell) {
        return Stream.of(".tab-bar .tab", ".rail .tab")
                .flatMap(selector -> shell.lookupAll(selector).stream())
                .skip(1)
                .toList();
    }

    // The page with the open popup windows drawn in, because a snapshot of the scene leaves them out. Hides the popups
    // afterwards.
    static Image withPopups(Region root, Region content) {
        var popups = Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(window -> (PopupWindow) window)
                .toList();
        var origin = root.localToScreen(0, 0);
        double bottom = content.getHeight();
        for (var popup : popups) {
            bottom = Math.max(bottom, popup.getY() + popup.getScene().getRoot().getBoundsInParent().getMaxY() - origin.getY());
        }
        // makes room for a menu with its shadow and for the card of a dialog, which are already in the snapshot of the
        // scene
        for (String selector : List.of(".scene-menu .menu-surface", ".scene-dialog > .dialog-pane")) {
            for (Node surface : root.lookupAll(selector)) {
                bottom = Math.max(bottom, root.sceneToLocal(surface.localToScene(surface.getBoundsInLocal())).getMaxY());
            }
        }
        var image = snapshot(root, root.getWidth(), bottom);
        if (popups.isEmpty()) {
            return image;
        }
        var composite = new Group(new ImageView(image));
        for (var popup : popups) {
            var popupRoot = popup.getScene().getRoot();
            var bounds = popupRoot.getBoundsInParent();
            var view = new ImageView(popupRoot.snapshot(transparent(), null));
            view.setX(Math.round(popup.getX() + bounds.getMinX() - origin.getX()));
            view.setY(Math.round(popup.getY() + bounds.getMinY() - origin.getY()));
            composite.getChildren().add(view);
            popup.hide();
        }
        var params = transparent();
        params.setViewport(new Rectangle2D(0, 0, image.getWidth(), image.getHeight()));
        return composite.snapshot(params, null);
    }

    // Goes down to the end of a page that is taller than the stage and draws past the frame. The fill is the background
    // of the root.
    private static Image snapshot(Region root, double width, double contentHeight) {
        var params = transparent();
        if (root.getBackground() != null && !root.getBackground().getFills().isEmpty()) {
            params.setFill(root.getBackground().getFills().get(0).getFill());
        }
        params.setViewport(new Rectangle2D(0, 0, width, Math.ceil(contentHeight)));
        return root.snapshot(params, null);
    }

    private static SnapshotParameters transparent() {
        var params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return params;
    }

    static Image contactSheet(String theme, Map<String, Image> pages) {
        int cellWidth = (int) Samples.PHONE_WIDTH;
        int sliceHeight = (int) STAGE_HEIGHT;
        int cellHeight = pages.values().stream().mapToInt(page -> Math.min(cellHeight(page, cellWidth), sliceHeight)).max().orElse(0);
        int cells = pages.values().stream().mapToInt(page -> slices(cellHeight(page, cellWidth), sliceHeight)).sum();
        int rows = (cells + COLUMNS - 1) / COLUMNS;
        int sheetWidth = COLUMNS * (cellWidth + GAP) + GAP;
        int sheetHeight = rows * (cellHeight + LABEL + GAP) + GAP + LABEL;
        var sheet = new Group(new Rectangle(sheetWidth, sheetHeight, Color.rgb(0x80, 0x80, 0x80)), label(theme, GAP, GAP + 12));
        int i = 0;
        for (var page : pages.entrySet()) {
            // a wide page shrinks to the cell
            var image = page.getValue();
            int imageWidth = (int) image.getWidth();
            int imageHeight = (int) image.getHeight();
            int width = Math.min(cellWidth, imageWidth);
            int height = cellHeight(image, cellWidth);
            // a page taller than the stage continues in the next cells, so no row of the sheet is taller than the stage
            int slices = slices(height, sliceHeight);
            for (int slice = 0; slice < slices; slice++, i++) {
                int x = GAP + (i % COLUMNS) * (cellWidth + GAP);
                int y = GAP + LABEL + (i / COLUMNS) * (cellHeight + LABEL + GAP);
                sheet.getChildren().add(label(slices == 1 ? page.getKey() : page.getKey() + " (" + (slice + 1) + "/" + slices + ")", x, y + 14));
                int top = slice * sliceHeight;
                int bottom = Math.min(top + sliceHeight, height);
                var view = new ImageView(image);
                view.setViewport(new Rectangle2D(0, top * imageHeight / height, imageWidth,
                        bottom * imageHeight / height - top * imageHeight / height));
                view.setX(x);
                view.setY(y + LABEL);
                view.setFitWidth(width);
                view.setFitHeight(bottom - top);
                sheet.getChildren().add(view);
            }
        }
        var params = new SnapshotParameters();
        params.setViewport(new Rectangle2D(0, 0, sheetWidth, sheetHeight));
        return sheet.snapshot(params, null);
    }

    private static Text label(String text, double x, double baseline) {
        var label = new Text(x, baseline, text);
        label.setFill(Color.WHITE);
        label.setFont(Font.font("SansSerif", FontWeight.BOLD, 16));
        return label;
    }

    private static int slices(int height, int sliceHeight) {
        return Math.max(1, (height + sliceHeight - 1) / sliceHeight);
    }

    private static int cellHeight(Image image, int cellWidth) {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        return width <= cellWidth ? height : height * cellWidth / width;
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

    private static FxTestToolkit.FrozenMotion frozen;
    private static SnapshotWriter snapshots;
    private static final Warnings warnings = new Warnings();
    private static final boolean DOC_PICTURES = Boolean.getBoolean("mobilefx.docPictures");
    private static final List<String> DOC_GROUPS = List.of(Samples.CONTROLS, Samples.CONTENT, Samples.NAVIGATION);
    private static final List<String> sections = new ArrayList<>(List.of("theme\tkey\tpage\ttitle\tapi\tx\ty\twidth\theight"));
    private static SnapshotWriter pictures;
    private static final String WIDTH = System.getProperty("mobilefx.snapshotWidth");
    static final String WIDTH_SUFFIX = WIDTH == null ? "" : "-" + WIDTH;
    private static final Path DIRECTORY = Path.of("target", "snapshots" + WIDTH_SUFFIX);
    static final double STAGE_HEIGHT = 1200;

    /** Page width, or the mobilefx.snapshotWidth for every page when set. */
    static double width(Samples.SamplerPage page) {
        return WIDTH == null ? page.getWidth() : Double.parseDouble(WIDTH);
    }
    private static final int COLUMNS = 6;
    private static final int GAP = 16;
    private static final int LABEL = 22;

}
