package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TreeView;
import javafx.scene.image.PixelReader;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Transform;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A BottomSheet at rest is on whole pixels of the device. The viewport clips to whole pixels, so at a fraction of a pixel
 * a row of the content showed below the card on an iPhone. All sheets and showFullScreen move by whole pixels. The handle
 * on Android and the sticky header on iOS stay inside of the round corners.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class SheetPixelsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void restsOnWholePixels() throws Exception {
        var off = new ArrayList<String>();
        for (var detents : List.of(List.of(Detent.MEDIUM, Detent.LARGE), List.of(Detent.MEDIUM), List.of(Detent.CONTENT),
                List.of(Detent.height(240.3), Detent.LARGE), List.of(Detent.height(240.3), Detent.CONTENT))) {
            for (double content : new double[]{217.3, 1500.3}) {
                for (boolean docked : new boolean[]{false, true}) {
                    check(MobileOs.IOS, 393, 852, 3, docked, content, detents, off);
                    check(MobileOs.IOS, 1210, 834, 2, docked, content, detents, off);
                    check(MobileOs.IOS, 834, 1210, 2, docked, content, detents, off);
                    check(MobileOs.ANDROID, 360, 780, 3, docked, content, detents, off);
                    check(MobileOs.ANDROID, 411, 891, 2.625, docked, content, detents, off);
                }
            }
        }
        assertEquals(List.of(), off);
    }

    // Every step of a slow drag, of the springs, and of the exit has to be on whole pixels, otherwise 1 px lines flicker.
    // The sheet moves for as long as one that does not snap, and is never more than a pixel away from it. The sizes of
    // the windows are whole pixels at both scales as well.
    @FxTest
    public void movesByWholePixels() throws Exception {
        var off = new ArrayList<String>();
        for (double scale : new double[]{3, 2.625}) {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double[] size : new double[][]{{392, 848}, {832, 896}}) {
                    for (var kind : Kind.values()) {
                        if (kind == Kind.PAGE && platform.isAndroid() && size[0] > 600) {
                            // grows and shrinks with a scale, like a dialog
                            continue;
                        }
                        String what = platform + " " + size[0] + " at " + scale + " " + kind;
                        var steps = steps(platform, size[0], size[1], scale, kind, true);
                        for (int i = 0; i < steps.size(); i++) {
                            for (double at : steps.get(i)) {
                                if (Math.abs(at - Math.rint(at)) > 0.001) {
                                    off.add(what + " step " + i + ": " + at);
                                }
                            }
                        }
                        if (kind == Kind.DETENTS) {
                            // the detents snap as well
                            continue;
                        }
                        var free = steps(platform, size[0], size[1], scale, kind, false);
                        for (int i = 0; i < free.size(); i++) {
                            assertArrayEquals(free.get(i), steps.get(i), 1, what + " step " + i);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), off);
    }

    private enum Kind {LARGE, VIEWS, DETENTS, PAGE, SIDE, FULL_SCREEN}

    // [device px] The edges of the sheet in each frame while it opens, returns from a slow drag, and closes with a drag.
    // Empty after it is gone.
    private static List<double[]> steps(MobileOs platform, double width, double height, double scale, Kind kind, boolean snaps) throws Exception {
        var shell = shell(platform, width, height, scale);
        return FxTestToolkit.runAndWait(() -> {
            var scene = shell.getScene();
            var root = (MobileRoot) scene.getRoot();
            if (kind == Kind.VIEWS && platform.isAndroid()) {
                MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.VIEWS);
            }
            scene.getPreferences().setReducedMotion(false);
            var content = new Region();
            content.setMinHeight(1500.3);
            String moving = ".sheet-scroll";
            var parts = List.of(".surface", ".handle", ".footer");
            Runnable hide = null;
            switch (kind) {
                case PAGE -> {
                    var page = new Page("Page", new ScrollPane(content));
                    root.showSheet(page);
                    hide = () -> root.hideSheet(page);
                    moving = ".sheet-card";
                    parts = List.of();
                }
                case FULL_SCREEN -> {
                    root.showFullScreen(content);
                    hide = () -> root.hideFullScreen(content);
                    moving = ".full-screen-cover";
                    parts = List.of();
                }
                case SIDE -> {
                    var side = new SideSheet("Side", new StackPane());
                    side.show(shell);
                    hide = side::hide;
                    side.getPanel().setId("moving");
                    moving = "#moving";
                    parts = List.of();
                }
                default -> {
                    var sheet = new BottomSheet("Sheet").add(content).setFooter(new Button("Done"))
                            .setDetents(kind == Kind.DETENTS ? new Detent[]{Detent.height(240.3), Detent.LARGE} : new Detent[]{Detent.LARGE});
                    sheet.show(shell);
                    hide = sheet::hide;
                }
            }
            var sheet = (Region) root.lookup(moving);
            sheet.setSnapToPixel(snaps);
            var nodes = new ArrayList<Node>(List.of(sheet));
            for (var part : parts) {
                nodes.add(sheet.lookup(part));
            }
            boolean sideways = kind == Kind.SIDE;
            var steps = new ArrayList<double[]>();
            Runnable step = () -> {
                FxTestToolkit.advance(Duration.millis(16));
                steps.add(sheet.getScene() == null ? new double[0] : nodes.stream().map(Nodes::getSceneBounds)
                        .mapToDouble(bounds -> scale * (sideways ? bounds.getMinX() : bounds.getMinY())).toArray());
            };
            Runnable toRest = () -> {
                for (int i = 0; i < 90; i++) {
                    step.run();
                }
            };
            toRest.run();
            for (double pixels : new double[]{41.3, 600}) {
                var bounds = Nodes.getSceneBounds(sheet);
                double x = bounds.getMinX() + 40;
                double y = bounds.getMinY() + 150;
                FakeTouch.press(scene, x, y);
                // slower if only the steps matter
                double way = pixels > 100 ? 23.7 : 0.7;
                for (double moved = 0; moved < pixels; moved += way) {
                    double at = 12 + moved;
                    FakeTouch.moveTo(scene, sideways ? x + at : x, sideways ? y : y + at);
                    step.run();
                }
                // the finger rests before the release
                for (int i = 0; i < 20; i++) {
                    step.run();
                }
                FakeTouch.release(scene, sideways ? x + 12 + pixels : x, sideways ? y : y + 12 + pixels);
                toRest.run();
            }
            assertEquals(kind == Kind.FULL_SCREEN || kind == Kind.PAGE && platform.isAndroid(), sheet.getScene() != null, "only the back button closes Android's");
            hide.run();
            toRest.run();
            assertNull(sheet.getScene());
            scene.getWindow().setRenderScaleX(1);
            scene.getWindow().setRenderScaleY(1);
            scene.getWindow().hide();
            return steps;
        });
    }

    // On Android a strip hides the content behind the handle. It stays inside of the round corners and covers the text of
    // the content, which starts 20 px from the side.
    @FxTest
    public void handleStaysInTheCorners() throws Exception {
        for (double scale : new double[]{3, 2.625}) {
            for (var scheme : ColorScheme.values()) {
                String what = scheme + " at " + scale;
                var shell = shell(MobileOs.ANDROID, 360, 780, scale);
                FxTestToolkit.runAndWait(() -> {
                    shell.getScene().getPreferences().setColorScheme(scheme);
                    var content = new Region();
                    content.setMinHeight(1500);
                    content.setStyle("-fx-background-color: red; -fx-background-insets: 0 20;");
                    new BottomSheet().add(content).setDetents(Detent.LARGE).show(shell);
                    FxTestToolkit.waitForIdle(shell.getScene());
                    var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                    scroll.setVvalue(0.5);
                    FxTestToolkit.waitForIdle(shell.getScene());
                    var handle = (Region) scroll.lookup(".handle");
                    int top = (int) Math.rint(Nodes.getSceneBounds(scroll).getMinY() * scale);
                    int bottom = (int) Math.floor(Nodes.getSceneBounds(handle).getMaxY() * scale);
                    var surface = ((Region) scroll.lookup(".surface")).getBackground().getFills().getFirst();
                    var fill = (Color) surface.getFill();
                    double radius = surface.getRadii().getTopLeftHorizontalRadius() * scale;
                    var with = pixels(shell, scale);
                    handle.setStyle("-fx-background-color: transparent;");
                    FxTestToolkit.waitForIdle(shell.getScene());
                    var without = pixels(shell, scale);
                    int width = (int) (360 * scale);
                    for (int y = top; y < bottom; y++) {
                        for (int x = 0; x < radius; x++) {
                            // from the center of the corner to the nearest and the farthest point of the pixel
                            double nearest = Math.hypot(radius - x - 1, Math.max(0, radius - (y - top) - 1));
                            double farthest = Math.hypot(radius - x, Math.max(0, radius - (y - top)));
                            for (int side : new int[]{x, width - 1 - x}) {
                                String at = what + " " + side + ", " + (y - top);
                                if (nearest >= radius) {
                                    // the edge of the surface also reaches a little into such a pixel
                                    assertTrue(share(without.getColor(side, y), with.getColor(side, y), fill) < 0.2, at + " outside");
                                } else if (farthest <= radius && x >= 20 * scale) {
                                    assertTrue(share(fill, with.getColor(side, y), Color.RED) < 0.5, at + " shows the content");
                                }
                            }
                        }
                    }
                    shell.getScene().getWindow().setRenderScaleX(1);
                    shell.getScene().getWindow().setRenderScaleY(1);
                    shell.getScene().getWindow().hide();
                });
            }
        }
    }

    // Content over the full width, rows in each state, and lists that scroll themselves. Also while pulled past the end,
    // where the viewport moves or stretches together with the clip.
    @FxTest
    public void contentStaysInTheCorners() throws Exception {
        for (double scale : new double[]{3, 2.625}) {
            checkContent(MobileOs.IOS, 392, 848, scale, "iPhone at large", Detent.LARGE);
            checkContent(MobileOs.IOS, 392, 848, scale, "iPhone's card", Detent.MEDIUM, Detent.LARGE);
            checkContent(MobileOs.IOS, 1208, 832, scale, "form sheet above the bottom", Detent.MEDIUM, Detent.LARGE);
            checkContent(MobileOs.IOS, 1208, 832, scale, "form sheet in the middle", Detent.LARGE);
            checkContent(MobileOs.ANDROID, 392, 848, scale, "Android", Detent.LARGE);
        }
    }

    private static void checkContent(MobileOs platform, double width, double height, double scale, String name, Detent... detents) throws Exception {
        var contents = new LinkedHashMap<String, BottomSheet>();
        contents.put("red", new BottomSheet().add(red(new Region())));
        contents.put("a red scroll area", new BottomSheet().addScrollArea(red(new Region())));
        contents.put("a red ListView", new BottomSheet().add(red(new ListView<>())));
        contents.put("a red TreeView", new BottomSheet().add(red(new TreeView<>())));
        contents.put("a red TableView", new BottomSheet().add(red(new TableView<>())));
        for (String state : List.of("selected", "checked", "pressed", "swipe", "swipe pressed")) {
            contents.put(state + " rows", new BottomSheet().add(rows(state)));
        }
        for (var each : contents.entrySet()) {
            var shell = shell(platform, width, height, scale);
            FxTestToolkit.runAndWait(() -> {
                String what = name + " at " + scale + " with " + each.getKey();
                var scene = shell.getScene();
                each.getValue().setDetents(detents).show(shell);
                FxTestToolkit.waitForIdle(scene);
                var scroll = (ScrollPane) scene.getRoot().lookup(".sheet-scroll");
                // as on an iPhone, a snapshot shows the cache of the frame before
                scroll.lookup(".viewport").setCache(false);
                scroll.setVvalue(0.5);
                FxTestToolkit.waitForIdle(scene);
                assertContentInCorners(shell, scroll, scale, what);
                // from medium() the drag moves the sheet up instead
                if (each.getKey().equals("red") && detents.length == 1) {
                    scroll.setVvalue(1);
                    scene.getPreferences().setReducedMotion(false);
                    FxTestToolkit.waitForIdle(scene);
                    var sheet = Nodes.getSceneBounds(scroll.lookup(".surface"));
                    double y = sheet.getMaxY() - 60;
                    FakeTouch.press(scene, sheet.getCenterX(), y);
                    for (int i = 1; i <= 10; i++) {
                        FakeTouch.moveTo(scene, sheet.getCenterX(), y - 20 * i);
                    }
                    FxTestToolkit.runLayoutPulse(scene);
                    var viewport = scroll.lookup(".viewport");
                    assertFalse(viewport.getTransforms().isEmpty(), what + " pulled");
                    assertContentInCorners(shell, scroll, scale, what + " pulled");
                    FakeTouch.release(scene, sheet.getCenterX(), y - 200);
                }
                scene.getWindow().setRenderScaleX(1);
                scene.getWindow().setRenderScaleY(1);
                scene.getWindow().hide();
            });
        }
    }

    private static void assertContentInCorners(Shell shell, ScrollPane scroll, double scale, String what) {
        var surface = (Region) scroll.lookup(".surface");
        var radii = surface.getBackground().getFills().getFirst().getRadii();
        var sheet = Nodes.getSceneBounds(surface);
        int left = (int) Math.rint(sheet.getMinX() * scale);
        int right = (int) Math.rint(sheet.getMaxX() * scale);
        int top = (int) Math.rint(sheet.getMinY() * scale);
        int bottom = (int) Math.rint(sheet.getMaxY() * scale);
        var viewport = scroll.lookup(".viewport");
        var with = pixels(shell, scale);
        viewport.setVisible(false);
        var without = pixels(shell, scale);
        viewport.setVisible(true);
        // in the middle of the sheet, clear of the texts and the handle
        var content = with.getColor(right - 2, (top + bottom) / 2);
        for (boolean end : new boolean[]{false, true}) {
            double radius = scale * (end ? radii.getBottomLeftHorizontalRadius() : radii.getTopLeftHorizontalRadius());
            for (int y = 0; y < radius; y++) {
                int row = end ? bottom - 1 - y : top + y;
                for (int x = 0; x < radius; x++) {
                    // from the center of the corner to the nearest point of the pixel
                    if (Math.hypot(Math.max(0, radius - x - 1), Math.max(0, radius - y - 1)) < radius) {
                        break;
                    }
                    for (int side : new int[]{left + x, right - 1 - x}) {
                        assertTrue(share(without.getColor(side, row), with.getColor(side, row), content) < 0.2, what + " outside at " + side + ", " + row);
                    }
                }
            }
        }
    }

    private static Region red(Region content) {
        content.setMinHeight(1500);
        content.setStyle("-fx-background-color: red;");
        return content;
    }

    private static Region rows(String state) {
        var rows = new VBox();
        for (int i = 0; i < 40; i++) {
            var row = new ListItem("Row " + i);
            row.setSelected(state.contains("selected"));
            row.setCheckable(state.contains("checked"));
            row.setChecked(state.contains("checked"));
            row.pseudoClassStateChanged(Gestures.ACTIVE, state.contains("pressed"));
            rows.getChildren().add(state.contains("swipe") ? new SwipeRow(row) : row);
        }
        return rows;
    }

    // Past an end the content moves or stretches while the corners stay in place. It only has one round clip, also after a
    // layout in between. Afterwards everything is as before.
    @FxTest
    public void pulledContentMovesUnderTheCorners() throws Exception {
        for (double scale : new double[]{3, 2.625}) {
            checkPulled(MobileOs.IOS, 392, 848, scale, "iPhone's card", Detent.MEDIUM);
            checkPulled(MobileOs.ANDROID, 392, 848, scale, "Android", Detent.LARGE);
        }
        checkPulled(MobileOs.IOS, 1208, 832, 3, "form sheet above the bottom", Detent.MEDIUM);
        checkPulled(MobileOs.IOS, 1208, 832, 2.625, "form sheet in the middle", Detent.LARGE);
    }

    private static void checkPulled(MobileOs platform, double width, double height, double scale, String name, Detent detent) throws Exception {
        var shell = shell(platform, width, height, scale);
        FxTestToolkit.runAndWait(() -> {
            var scene = shell.getScene();
            var content = red(new Region());
            // also covers the padding of the sheet
            content.setStyle("-fx-background-color: red; -fx-background-insets: -100 0;");
            new BottomSheet().add(content).setDetents(detent).show(shell);
            FxTestToolkit.waitForIdle(scene);
            var scroll = (ScrollPane) scene.getRoot().lookup(".sheet-scroll");
            var viewport = scroll.lookup(".viewport");
            viewport.setCache(false);
            scroll.lookup(".handle").setVisible(false);
            var clip = viewport.getClip();
            var bounce = FingerScroller.install(scroll).bounce;
            // a press applies the rubber band or the stretch of the theme
            FakeTouch.press(scene, width / 2, height - 100);
            FakeTouch.release(scene, width / 2, height - 100);
            for (double pull : new double[]{60, -60}) {
                String what = name + " at " + scale + " by " + pull;
                double moved = platform.isIos() ? pull : 0;
                scroll.setVvalue(pull > 0 ? 1 : 0);
                FxTestToolkit.waitForIdle(scene);
                assertMoved(shell, scroll, scale, 0, what + " before");
                bounce.setValue(pull);
                // the JVM draws the cache of a stretched node with an offset, see FingerScroller.cache
                viewport.setCache(false);
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(platform.isAndroid(), viewport.getTransforms().getFirst() instanceof Scale, what);
                assertMoved(shell, scroll, scale, moved, what);
                assertInstanceOf(Rectangle.class, viewport.getClip(), what);
                scroll.requestLayout();
                FxTestToolkit.runLayoutPulse(scene);
                assertMoved(shell, scroll, scale, moved, what + " after a layout");
                assertInstanceOf(Rectangle.class, viewport.getClip(), what + " after a layout");
                bounce.animateTo(0, Motion.BOUNCE, 0);
                FxTestToolkit.advance(Duration.millis(100));
                assertNotEquals(0, bounce.getValue(), what);
                assertMoved(shell, scroll, scale, platform.isIos() ? bounce.getValue() : 0, what + " on the way back");
                FxTestToolkit.waitForIdle(scene);
                assertMoved(shell, scroll, scale, 0, what + " after");
                assertSame(clip, viewport.getClip(), what + " after");
                assertNull(scroll.getClip(), what + " after");
            }
            scene.getWindow().setRenderScaleX(1);
            scene.getWindow().setRenderScaleY(1);
            scene.getWindow().hide();
        });
    }

    // The red content is moved up by "moved" [px], and only the corners of the surface are cut off.
    private static void assertMoved(Shell shell, ScrollPane scroll, double scale, double moved, String what) {
        assertContentInCorners(shell, scroll, scale, what);
        var surface = (Region) scroll.lookup(".surface");
        var fill = surface.getBackground().getFills().getFirst();
        var sheet = Nodes.getSceneBounds(surface);
        int left = (int) Math.rint(sheet.getMinX() * scale);
        int right = (int) Math.rint(sheet.getMaxX() * scale);
        int top = (int) Math.rint(sheet.getMinY() * scale);
        int bottom = (int) Math.rint(sheet.getMaxY() * scale);
        var pixels = pixels(shell, scale);
        for (int row = top; row < bottom; row++) {
            boolean end = row > (top + bottom) / 2;
            double radius = scale * (end ? fill.getRadii().getBottomLeftHorizontalRadius() : fill.getRadii().getTopLeftHorizontalRadius());
            double above = Math.max(0, radius - (end ? bottom - 1 - row : row - top));
            // the edges of the content can be at a fraction of a pixel
            boolean red = row > top - moved * scale + 1 && row < bottom - moved * scale - 2;
            boolean clear = row < top - moved * scale - 2 || row > bottom - moved * scale + 1;
            for (int x = 0; x < 60 * scale; x++) {
                // from the center of the corner to the farthest point of the pixel
                if ((red || clear) && Math.hypot(Math.max(0, radius - x), above) < Math.max(0.1, radius - 0.5)) {
                    for (int side : new int[]{left + x, right - 1 - x}) {
                        assertTrue(distance(red ? Color.RED : (Color) fill.getFill(), pixels.getColor(side, row)) < 0.02,
                                what + (red ? " no content at " : " content at ") + (side - left) + ", " + (row - top) + ": " + pixels.getColor(side, row));
                    }
                }
            }
        }
    }

    // On iOS the pinned header at the top of the sheet stays inside of the round corners, also while the next header
    // pushes it up. It covers the text of the content.
    @FxTest
    public void stickyHeaderStaysInTheCorners() throws Exception {
        for (var scheme : ColorScheme.values()) {
            checkHeader(scheme, 393, 852, 3, "iPhone at large", Detent.LARGE);
            checkHeader(scheme, 393, 852, 3, "iPhone's card", Detent.MEDIUM, Detent.LARGE);
            checkHeader(scheme, 1210, 834, 2, "form sheet above the bottom", Detent.MEDIUM, Detent.LARGE);
            checkHeader(scheme, 1210, 834, 2, "form sheet in the middle", Detent.LARGE);
        }
    }

    private static void checkHeader(ColorScheme scheme, double width, double height, double scale, String name, Detent... detents) throws Exception {
        var shell = shell(MobileOs.IOS, width, height, scale);
        FxTestToolkit.runAndWait(() -> {
            shell.getScene().getPreferences().setColorScheme(scheme);
            var next = section("Next");
            new BottomSheet().add(new VBox(section("Section"), rows(), next, rows())).setDetents(detents).show(shell);
            FxTestToolkit.waitForIdle(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            var surface = (Region) scroll.lookup(".surface");
            var fill = surface.getBackground().getFills().getFirst();
            double radius = fill.getRadii().getTopLeftHorizontalRadius() * scale;
            var sheet = Nodes.getSceneBounds(surface);
            int left = (int) Math.rint(sheet.getMinX() * scale);
            int top = (int) Math.rint(sheet.getMinY() * scale);
            int right = (int) Math.rint(sheet.getMaxX() * scale);
            for (double pushed : new double[]{0, 1, 6, 14, 22}) {
                scroll.setVvalue(0.2);
                FxTestToolkit.waitForIdle(shell.getScene());
                var header = (Region) scroll.lookup(".list-header.pinned");
                if (pushed > 0) {
                    double y = Nodes.getSceneBounds(next).getMinY() + next.snappedTopInset() - sheet.getMinY();
                    double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
                    scroll.setVvalue(0.2 + (y - header.getHeight() + pushed) / range);
                    FxTestToolkit.waitForIdle(shell.getScene());
                }
                String what = scheme + " " + name + " pushed by " + pushed;
                assertTrue(header.isVisible(), what);
                assertEquals(sheet.getMinY() - pushed, Nodes.getSceneBounds(header.getParent()).getMinY() + header.getLayoutY(), 0.5, what);
                int bottom = (int) Math.floor((sheet.getMinY() + header.getHeight() - pushed) * scale);
                var with = pixels(shell, scale);
                var parts = List.of(header, scroll.lookup(".header-surface"));
                parts.forEach(part -> part.setOpacity(0));
                var without = pixels(shell, scale);
                parts.forEach(part -> part.setOpacity(1));
                for (int y = top; y < bottom; y++) {
                    for (int x = 0; x < (right - left) / 2; x++) {
                        double nearest = Math.hypot(Math.max(0, radius - x - 1), Math.max(0, radius - (y - top) - 1));
                        double farthest = Math.hypot(Math.max(0, radius - x), Math.max(0, radius - (y - top)));
                        for (int side : new int[]{left + x, right - 1 - x}) {
                            String at = what + " " + x + ", " + (y - top);
                            if (nearest >= radius) {
                                assertTrue(share(without.getColor(side, y), with.getColor(side, y), (Color) fill.getFill()) < 0.2, at + " outside");
                            } else if (farthest <= radius && x >= 20 * scale) {
                                var color = with.getColor(side, y);
                                assertTrue(color.getRed() - color.getGreen() < 0.5, at + " shows the content");
                            }
                        }
                    }
                }
            }
            shell.getScene().getWindow().setRenderScaleX(1);
            shell.getScene().getWindow().setRenderScaleY(1);
            shell.getScene().getWindow().hide();
        });
    }

    // On iOS the last pixel row of the pinned header is a line, like in UIKit. It moves up with the header and ends at the
    // round corners.
    @FxTest
    public void stickyHeaderHasALineOnIos() throws Exception {
        for (var scheme : ColorScheme.values()) {
            checkLine(MobileOs.IOS, scheme, 393, 852, 3, Detent.LARGE);
            checkLine(MobileOs.IOS, scheme, 393, 852, 3, Detent.MEDIUM, Detent.LARGE);
            checkLine(MobileOs.IOS, scheme, 1210, 834, 2, Detent.MEDIUM, Detent.LARGE);
            checkLine(MobileOs.IOS, scheme, 1210, 834, 2, Detent.LARGE);
            checkLine(MobileOs.ANDROID, scheme, 360, 780, 3, Detent.LARGE);
        }
    }

    private static void checkLine(MobileOs platform, ColorScheme scheme, double width, double height, double scale, Detent... detents) throws Exception {
        var shell = shell(platform, width, height, scale);
        FxTestToolkit.runAndWait(() -> {
            shell.getScene().getPreferences().setColorScheme(scheme);
            var first = section("Section");
            var next = section("Next");
            new BottomSheet().add(new VBox(first, rows(), next, rows())).setDetents(detents).show(shell);
            FxTestToolkit.waitForIdle(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            // as on an iPhone, a snapshot shows the cache of the frame before
            scroll.lookup(".viewport").setCache(false);
            var surface = (Region) scroll.lookup(".surface");
            double radius = surface.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius() * scale;
            var sheet = Nodes.getSceneBounds(surface);
            int left = (int) Math.rint(sheet.getMinX() * scale);
            int right = (int) Math.rint(sheet.getMaxX() * scale);
            int top = (int) Math.rint(sheet.getMinY() * scale);
            double pin = platform.isAndroid() ? Nodes.getSceneBounds(scroll.lookup(".handle")).getMaxY() : sheet.getMinY();
            double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
            double toFirst = Nodes.getSceneBounds(first).getMinY() + first.snappedTopInset() - pin;
            double toNext = Nodes.getSceneBounds(next).getMinY() + next.snappedTopInset() - pin;
            double band = first.getHeight() - first.snappedTopInset();
            // clear of the texts and the handle
            int column = (int) (left + (right - left) * 0.8);

            var at = new LinkedHashMap<Double, Double>();
            at.put(0d, Double.NaN);
            at.put(toFirst, Double.NaN);
            at.put(toFirst + 1 / scale, 0d);
            at.put(toFirst + 200, 0d);
            for (double pushed : new double[]{0, 4, 12, 20}) {
                at.put(toNext - band + pushed, pushed);
            }
            at.put(toNext, Double.NaN);
            at.put(toNext + 200, 0d);
            at.forEach((offset, pushed) -> {
                scroll.setVvalue(offset / range);
                FxTestToolkit.waitForIdle(shell.getScene());
                String what = platform + " " + scheme + " " + width + " " + List.of(detents) + " scrolled by " + offset;
                if (platform.isIos()) {
                    // except for the clip of the content
                    assertEquals(List.of(), SlowPaths.find(scroll).stream().filter(path -> path.node() != scroll.lookup(".viewport")).toList(), what);
                }
                var with = pixels(shell, scale);
                var fill = (Color) surface.getBackground().getFills().getFirst().getFill();
                var line = fill.interpolate(scheme == ColorScheme.LIGHT ? Color.BLACK : Color.WHITE, 0.1);
                int bottom = (int) Math.rint((pin + band) * scale);
                int row = platform.isAndroid() || pushed.isNaN() ? -1 : (int) Math.rint((pin + band - pushed) * scale) - 1;
                for (int y = top + 1; y < bottom + 2; y++) {
                    assertEquals(y == row, distance(line, with.getColor(column, y)) < 0.02, what + ": " + with.getColor(column, y) + " at " + (y - bottom));
                }
                if (row < 0) {
                    return;
                }
                var node = scroll.lookup(".header-line");
                node.setOpacity(0);
                var without = pixels(shell, scale);
                node.setOpacity(1);
                for (int x = 0; x < 20 * scale; x++) {
                    double nearest = Math.hypot(Math.max(0, radius - x - 1), Math.max(0, radius - (row - top) - 1));
                    double farthest = Math.hypot(Math.max(0, radius - x), Math.max(0, radius - (row - top)));
                    for (int side : new int[]{left + x, right - 1 - x}) {
                        if (nearest >= radius) {
                            assertEquals(without.getColor(side, row), with.getColor(side, row), what + " outside at " + x);
                        } else if (farthest <= radius) {
                            assertTrue(distance(line, with.getColor(side, row)) < 0.02, what + " no line at " + x);
                        }
                    }
                }
            });
            shell.getScene().getWindow().setRenderScaleX(1);
            shell.getScene().getWindow().setRenderScaleY(1);
            shell.getScene().getWindow().hide();
        });
    }

    private static ListSection section(String text) {
        var section = new ListSection(text);
        section.setSticky(true);
        return section;
    }

    // red where text can be, starting 20 px from the side
    private static Region rows() {
        var rows = new Region();
        rows.setMinHeight(1500);
        rows.setStyle("-fx-background-color: red; -fx-background-insets: 0 20;");
        return rows;
    }

    // 0 if it is the from color, 1 if it is as far away as the to color
    private static double share(Color from, Color color, Color to) {
        return distance(from, color) / Math.max(0.01, distance(from, to));
    }

    private static double distance(Color a, Color b) {
        return Math.abs(a.getRed() - b.getRed()) + Math.abs(a.getGreen() - b.getGreen()) + Math.abs(a.getBlue() - b.getBlue());
    }

    private static PixelReader pixels(Shell shell, double scale) {
        var params = new SnapshotParameters();
        params.setTransform(Transform.scale(scale, scale));
        params.setViewport(new Rectangle2D(0, 0, shell.getScene().getWidth() * scale, shell.getScene().getHeight() * scale));
        return shell.getScene().getRoot().snapshot(params, null).getPixelReader();
    }

    private static void check(MobileOs platform, double width, double height, double scale, boolean docked, double contentHeight,
                              List<Detent> detents, List<String> off) throws Exception {
        var shell = shell(platform, width, height, scale);
        var content = new Region();
        content.setMinHeight(contentHeight);
        var sheet = new BottomSheet("Sheet").add(content).setFooter(new Button("Done")).setDetents(detents.toArray(Detent[]::new));
        FxTestToolkit.runAndWait(() -> {
            if (docked) {
                shell.getCurrentPage().setBottomSheet(sheet);
            } else {
                sheet.show(shell);
            }
        });
        for (var detent : detents) {
            FxTestToolkit.runAndWait(() -> sheet.setSelectedDetent(detent));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var scroll = (ScrollPane) ModalSheet.of(sheet).lookup(".sheet-scroll");
                for (var part : List.of(".viewport", ".surface", ".footer")) {
                    var bounds = Nodes.getSceneBounds(scroll.lookup(part));
                    for (double y : new double[]{bounds.getMinY() * scale, bounds.getMaxY() * scale}) {
                        if (Math.abs(y - Math.rint(y)) > 0.001) {
                            off.add(platform + " " + width + " x " + height + (docked ? " docked " : " ") + contentHeight + " " + detents
                                    + " at " + detent + ": " + part + " " + y);
                        }
                    }
                }
            });
        }
        // all tests share the same stage
        FxTestToolkit.runAndWait(() -> {
            shell.getScene().getWindow().setRenderScaleX(1);
            shell.getScene().getWindow().setRenderScaleY(1);
            shell.getScene().getWindow().hide();
        });
    }

    private static Shell shell(MobileOs platform, double width, double height, double scale) throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> {
            var created = new Shell();
            created.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
            created.safeAreaProperty().set(platform.isIos() && width < 600 ? new Insets(59, 0, 34, 0) : new Insets(24, 0, 20, 0));
            return created;
        });
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new MobileRoot(shell));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, width, height);
        FxTestToolkit.runAndWait(() -> {
            scene.getPreferences().setReducedMotion(true);
            scene.getWindow().setRenderScaleX(scale);
            scene.getWindow().setRenderScaleY(scale);
        });
        FxTestToolkit.waitForEvents();
        return shell;
    }

}
