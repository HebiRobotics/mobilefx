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
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.Touch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A BottomSheet lies on whole pixels of the device at rest. Its viewport clips to whole pixels, so on a part of one a row
 * of the content showed below an iPhone's card. All sheets and showFullScreen move by whole pixels, and Android's handle
 * and iOS's sticky header stay inside of the round corners
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class SheetPixelsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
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

    // every step of a slow drag, of the springs, and on the way out, else 1 px lines flicker. The sheet moves as long as
    // one that does not snap, and is nowhere more than a pixel off it. The windows are whole at both scales too.
    @FxTest
    public void movesByWholePixels() throws Exception {
        var off = new ArrayList<String>();
        for (double scale : new double[]{3, 2.625}) {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double[] size : new double[][]{{392, 848}, {832, 896}}) {
                    for (var kind : Kind.values()) {
                        if (kind == Kind.PAGE && platform == MobileOs.ANDROID && size[0] > 600) {
                            // grows and shrinks by a scale, as a dialog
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
                            // its detents snap too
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

    // [device px] of the sheet's edges in each frame as it comes up, returns from a slow drag, and goes with one, none once
    // it has gone
    private static List<double[]> steps(MobileOs platform, double width, double height, double scale, Kind kind, boolean snaps) throws Exception {
        var shell = shell(platform, width, height, scale);
        return FxTester.runAndWait(() -> {
            var scene = shell.getScene();
            var root = (MobileRoot) scene.getRoot();
            if (kind == Kind.VIEWS && platform == MobileOs.ANDROID) {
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
                    var sheet = new BottomSheet("Sheet").content(content).footer(new Button("Done"))
                            .detents(kind == Kind.DETENTS ? new Detent[]{Detent.height(240.3), Detent.LARGE} : new Detent[]{Detent.LARGE});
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
                FxTester.advance(Duration.millis(16));
                steps.add(sheet.getScene() == null ? new double[0] : nodes.stream().map(Nodes::sceneBounds)
                        .mapToDouble(bounds -> scale * (sideways ? bounds.getMinX() : bounds.getMinY())).toArray());
            };
            Runnable toRest = () -> {
                for (int i = 0; i < 90; i++) {
                    step.run();
                }
            };
            toRest.run();
            for (double pixels : new double[]{41.3, 600}) {
                var bounds = Nodes.sceneBounds(sheet);
                double x = bounds.getMinX() + 40;
                double y = bounds.getMinY() + 150;
                Touch.press(scene, x, y);
                // slower where only the steps count
                double way = pixels > 100 ? 23.7 : 0.7;
                for (double moved = 0; moved < pixels; moved += way) {
                    double at = 12 + moved;
                    Touch.drag(scene, sideways ? x + at : x, sideways ? y : y + at);
                    step.run();
                }
                // a finger that rests before it lifts
                for (int i = 0; i < 20; i++) {
                    step.run();
                }
                Touch.release(scene, sideways ? x + 12 + pixels : x, sideways ? y : y + 12 + pixels);
                toRest.run();
            }
            assertEquals(kind == Kind.FULL_SCREEN || kind == Kind.PAGE && platform == MobileOs.ANDROID, sheet.getScene() != null, "only the back button closes Android's");
            hide.run();
            toRest.run();
            assertNull(sheet.getScene());
            scene.getWindow().setRenderScaleX(1);
            scene.getWindow().setRenderScaleY(1);
            scene.getWindow().hide();
            return steps;
        });
    }

    // Android's strip that hides the content under the handle stays inside of the round corners and covers the content's
    // text, which starts 20 px from the side
    @FxTest
    public void handleStaysInTheCorners() throws Exception {
        for (double scale : new double[]{3, 2.625}) {
            for (var scheme : ColorScheme.values()) {
                String what = scheme + " at " + scale;
                var shell = shell(MobileOs.ANDROID, 360, 780, scale);
                FxTester.runAndWait(() -> {
                    shell.getScene().getPreferences().setColorScheme(scheme);
                    var content = new Region();
                    content.setMinHeight(1500);
                    content.setStyle("-fx-background-color: red; -fx-background-insets: 0 20;");
                    new BottomSheet().content(content).detents(Detent.LARGE).show(shell);
                    FxTester.settle(shell.getScene());
                    var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                    scroll.setVvalue(0.5);
                    FxTester.settle(shell.getScene());
                    var handle = (Region) scroll.lookup(".handle");
                    int top = (int) Math.rint(Nodes.sceneBounds(scroll).getMinY() * scale);
                    int bottom = (int) Math.floor(Nodes.sceneBounds(handle).getMaxY() * scale);
                    var surface = ((Region) scroll.lookup(".surface")).getBackground().getFills().getFirst();
                    var fill = (Color) surface.getFill();
                    double radius = surface.getRadii().getTopLeftHorizontalRadius() * scale;
                    var with = pixels(shell, scale);
                    handle.setStyle("-fx-background-color: transparent;");
                    FxTester.settle(shell.getScene());
                    var without = pixels(shell, scale);
                    int width = (int) (360 * scale);
                    for (int y = top; y < bottom; y++) {
                        for (int x = 0; x < radius; x++) {
                            // from the corner's center to the pixel's nearest and farthest point
                            double nearest = Math.hypot(radius - x - 1, Math.max(0, radius - (y - top) - 1));
                            double farthest = Math.hypot(radius - x, Math.max(0, radius - (y - top)));
                            for (int side : new int[]{x, width - 1 - x}) {
                                String at = what + " " + side + ", " + (y - top);
                                if (nearest >= radius) {
                                    // the surface's own edge reaches a little into such a pixel too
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

    // The content over the full width, rows in each state, and lists that scroll by themselves, also pulled past the end,
    // where the viewport moves or stretches with its clip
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
        contents.put("red", new BottomSheet().content(red(new Region())));
        contents.put("a red scroll area", new BottomSheet().scrollArea(red(new Region())));
        contents.put("a red ListView", new BottomSheet().content(red(new ListView<>())));
        contents.put("a red TreeView", new BottomSheet().content(red(new TreeView<>())));
        contents.put("a red TableView", new BottomSheet().content(red(new TableView<>())));
        for (String state : List.of("selected", "checked", "pressed", "swipe", "swipe pressed")) {
            contents.put(state + " rows", new BottomSheet().content(rows(state)));
        }
        for (var each : contents.entrySet()) {
            var shell = shell(platform, width, height, scale);
            FxTester.runAndWait(() -> {
                String what = name + " at " + scale + " with " + each.getKey();
                var scene = shell.getScene();
                each.getValue().detents(detents).show(shell);
                FxTester.settle(scene);
                var scroll = (ScrollPane) scene.getRoot().lookup(".sheet-scroll");
                // as on an iPhone, a snapshot shows the cache of the frame before
                scroll.lookup(".viewport").setCache(false);
                scroll.setVvalue(0.5);
                FxTester.settle(scene);
                assertContentInCorners(shell, scroll, scale, what);
                // from medium() the drag moves the sheet up instead
                if (each.getKey().equals("red") && detents.length == 1) {
                    scroll.setVvalue(1);
                    scene.getPreferences().setReducedMotion(false);
                    FxTester.settle(scene);
                    var sheet = Nodes.sceneBounds(scroll.lookup(".surface"));
                    double y = sheet.getMaxY() - 60;
                    Touch.press(scene, sheet.getCenterX(), y);
                    for (int i = 1; i <= 10; i++) {
                        Touch.drag(scene, sheet.getCenterX(), y - 20 * i);
                    }
                    FxTester.layoutPulse(scene);
                    var viewport = scroll.lookup(".viewport");
                    assertFalse(viewport.getTransforms().isEmpty(), what + " pulled");
                    assertContentInCorners(shell, scroll, scale, what + " pulled");
                    Touch.release(scene, sheet.getCenterX(), y - 200);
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
        var sheet = Nodes.sceneBounds(surface);
        int left = (int) Math.rint(sheet.getMinX() * scale);
        int right = (int) Math.rint(sheet.getMaxX() * scale);
        int top = (int) Math.rint(sheet.getMinY() * scale);
        int bottom = (int) Math.rint(sheet.getMaxY() * scale);
        var viewport = scroll.lookup(".viewport");
        var with = pixels(shell, scale);
        viewport.setVisible(false);
        var without = pixels(shell, scale);
        viewport.setVisible(true);
        // over the sheet's middle, clear of the texts and the handle
        var content = with.getColor(right - 2, (top + bottom) / 2);
        for (boolean end : new boolean[]{false, true}) {
            double radius = scale * (end ? radii.getBottomLeftHorizontalRadius() : radii.getTopLeftHorizontalRadius());
            for (int y = 0; y < radius; y++) {
                int row = end ? bottom - 1 - y : top + y;
                for (int x = 0; x < radius; x++) {
                    // from the corner's center to the pixel's nearest point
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

    // Past an end the content moves or stretches under corners that stay in place, and has only one round clip, also after
    // a layout in between. Then all is as before.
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
        FxTester.runAndWait(() -> {
            var scene = shell.getScene();
            var content = red(new Region());
            // over the sheet's padding too
            content.setStyle("-fx-background-color: red; -fx-background-insets: -100 0;");
            new BottomSheet().content(content).detents(detent).show(shell);
            FxTester.settle(scene);
            var scroll = (ScrollPane) scene.getRoot().lookup(".sheet-scroll");
            var viewport = scroll.lookup(".viewport");
            viewport.setCache(false);
            scroll.lookup(".handle").setVisible(false);
            var clip = viewport.getClip();
            var bounce = Scrolling.install(scroll).bounce;
            // a press takes the theme's rubber band or stretch
            Touch.press(scene, width / 2, height - 100);
            Touch.release(scene, width / 2, height - 100);
            for (double pull : new double[]{60, -60}) {
                String what = name + " at " + scale + " by " + pull;
                double moved = platform == MobileOs.IOS ? pull : 0;
                scroll.setVvalue(pull > 0 ? 1 : 0);
                FxTester.settle(scene);
                assertMoved(shell, scroll, scale, 0, what + " before");
                bounce.set(pull);
                // the JVM draws a cache off under the stretch, see Scrolling.cache
                viewport.setCache(false);
                FxTester.layoutPulse(scene);
                assertEquals(platform == MobileOs.ANDROID, viewport.getTransforms().getFirst() instanceof Scale, what);
                assertMoved(shell, scroll, scale, moved, what);
                assertInstanceOf(Rectangle.class, viewport.getClip(), what);
                scroll.requestLayout();
                FxTester.layoutPulse(scene);
                assertMoved(shell, scroll, scale, moved, what + " after a layout");
                assertInstanceOf(Rectangle.class, viewport.getClip(), what + " after a layout");
                bounce.animateTo(Motion.BOUNCE, 0, 0);
                FxTester.advance(Duration.millis(100));
                assertNotEquals(0, bounce.getValue(), what);
                assertMoved(shell, scroll, scale, platform == MobileOs.IOS ? bounce.getValue() : 0, what + " on the way back");
                FxTester.settle(scene);
                assertMoved(shell, scroll, scale, 0, what + " after");
                assertSame(clip, viewport.getClip(), what + " after");
                assertNull(scroll.getClip(), what + " after");
            }
            scene.getWindow().setRenderScaleX(1);
            scene.getWindow().setRenderScaleY(1);
            scene.getWindow().hide();
        });
    }

    // [px] the red content is moved up by, with nothing but the surface's corners cut off
    private static void assertMoved(Shell shell, ScrollPane scroll, double scale, double moved, String what) {
        assertContentInCorners(shell, scroll, scale, what);
        var surface = (Region) scroll.lookup(".surface");
        var fill = surface.getBackground().getFills().getFirst();
        var sheet = Nodes.sceneBounds(surface);
        int left = (int) Math.rint(sheet.getMinX() * scale);
        int right = (int) Math.rint(sheet.getMaxX() * scale);
        int top = (int) Math.rint(sheet.getMinY() * scale);
        int bottom = (int) Math.rint(sheet.getMaxY() * scale);
        var pixels = pixels(shell, scale);
        for (int row = top; row < bottom; row++) {
            boolean end = row > (top + bottom) / 2;
            double radius = scale * (end ? fill.getRadii().getBottomLeftHorizontalRadius() : fill.getRadii().getTopLeftHorizontalRadius());
            double above = Math.max(0, radius - (end ? bottom - 1 - row : row - top));
            // its edges may lie on a part of a pixel
            boolean red = row > top - moved * scale + 1 && row < bottom - moved * scale - 2;
            boolean clear = row < top - moved * scale - 2 || row > bottom - moved * scale + 1;
            for (int x = 0; x < 60 * scale; x++) {
                // from the corner's center to the pixel's farthest point
                if ((red || clear) && Math.hypot(Math.max(0, radius - x), above) < Math.max(0.1, radius - 0.5)) {
                    for (int side : new int[]{left + x, right - 1 - x}) {
                        assertTrue(distance(red ? Color.RED : (Color) fill.getFill(), pixels.getColor(side, row)) < 0.02,
                                what + (red ? " no content at " : " content at ") + (side - left) + ", " + (row - top) + ": " + pixels.getColor(side, row));
                    }
                }
            }
        }
    }

    // iOS's pinned header at the sheet's top stays inside of the round corners, also while the next one pushes it up, and
    // covers the content's text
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
        FxTester.runAndWait(() -> {
            shell.getScene().getPreferences().setColorScheme(scheme);
            var next = section("Next");
            new BottomSheet().content(new VBox(section("Section"), rows(), next, rows())).detents(detents).show(shell);
            FxTester.settle(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            var surface = (Region) scroll.lookup(".surface");
            var fill = surface.getBackground().getFills().getFirst();
            double radius = fill.getRadii().getTopLeftHorizontalRadius() * scale;
            var sheet = Nodes.sceneBounds(surface);
            int left = (int) Math.rint(sheet.getMinX() * scale);
            int top = (int) Math.rint(sheet.getMinY() * scale);
            int right = (int) Math.rint(sheet.getMaxX() * scale);
            for (double pushed : new double[]{0, 1, 6, 14, 22}) {
                scroll.setVvalue(0.2);
                FxTester.settle(shell.getScene());
                var header = (Region) scroll.lookup(".list-header.pinned");
                if (pushed > 0) {
                    double y = Nodes.sceneBounds(next).getMinY() + next.snappedTopInset() - sheet.getMinY();
                    double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
                    scroll.setVvalue(0.2 + (y - header.getHeight() + pushed) / range);
                    FxTester.settle(shell.getScene());
                }
                String what = scheme + " " + name + " pushed by " + pushed;
                assertTrue(header.isVisible(), what);
                assertEquals(sheet.getMinY() - pushed, Nodes.sceneBounds(header.getParent()).getMinY() + header.getLayoutY(), 0.5, what);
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

    // UIKit's line on the last pixel row of iOS's pinned header, which goes up with it and ends at the round corners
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
        FxTester.runAndWait(() -> {
            shell.getScene().getPreferences().setColorScheme(scheme);
            var first = section("Section");
            var next = section("Next");
            new BottomSheet().content(new VBox(first, rows(), next, rows())).detents(detents).show(shell);
            FxTester.settle(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            // as on an iPhone, a snapshot shows the cache of the frame before
            scroll.lookup(".viewport").setCache(false);
            var surface = (Region) scroll.lookup(".surface");
            double radius = surface.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius() * scale;
            var sheet = Nodes.sceneBounds(surface);
            int left = (int) Math.rint(sheet.getMinX() * scale);
            int right = (int) Math.rint(sheet.getMaxX() * scale);
            int top = (int) Math.rint(sheet.getMinY() * scale);
            double pin = platform == MobileOs.ANDROID ? Nodes.sceneBounds(scroll.lookup(".handle")).getMaxY() : sheet.getMinY();
            double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
            double toFirst = Nodes.sceneBounds(first).getMinY() + first.snappedTopInset() - pin;
            double toNext = Nodes.sceneBounds(next).getMinY() + next.snappedTopInset() - pin;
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
                FxTester.settle(shell.getScene());
                String what = platform + " " + scheme + " " + width + " " + List.of(detents) + " scrolled by " + offset;
                if (platform == MobileOs.IOS) {
                    // but for the clip of the content
                    assertEquals(List.of(), SlowPaths.find(scroll).stream().filter(path -> path.node() != scroll.lookup(".viewport")).toList(), what);
                }
                var with = pixels(shell, scale);
                var fill = (Color) surface.getBackground().getFills().getFirst().getFill();
                var line = fill.interpolate(scheme == ColorScheme.LIGHT ? Color.BLACK : Color.WHITE, 0.1);
                int bottom = (int) Math.rint((pin + band) * scale);
                int row = platform == MobileOs.ANDROID || pushed.isNaN() ? -1 : (int) Math.rint((pin + band - pushed) * scale) - 1;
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

    // red where text can be, 20 px from the side
    private static Region rows() {
        var rows = new Region();
        rows.setMinHeight(1500);
        rows.setStyle("-fx-background-color: red; -fx-background-insets: 0 20;");
        return rows;
    }

    // 0 as the one color, 1 as far from it as the other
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
        var sheet = new BottomSheet("Sheet").content(content).footer(new Button("Done")).detents(detents.toArray(Detent[]::new));
        FxTester.runAndWait(() -> {
            if (docked) {
                shell.getCurrentPage().setBottomSheet(sheet);
            } else {
                sheet.show(shell);
            }
        });
        for (var detent : detents) {
            FxTester.runAndWait(() -> sheet.setSelectedDetent(detent));
            FxTester.waitForEvents();
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                var scroll = (ScrollPane) ModalSheet.of(sheet).lookup(".sheet-scroll");
                for (var part : List.of(".viewport", ".surface", ".footer")) {
                    var bounds = Nodes.sceneBounds(scroll.lookup(part));
                    for (double y : new double[]{bounds.getMinY() * scale, bounds.getMaxY() * scale}) {
                        if (Math.abs(y - Math.rint(y)) > 0.001) {
                            off.add(platform + " " + width + " x " + height + (docked ? " docked " : " ") + contentHeight + " " + detents
                                    + " at " + detent + ": " + part + " " + y);
                        }
                    }
                }
            });
        }
        // the one stage of every test
        FxTester.runAndWait(() -> {
            shell.getScene().getWindow().setRenderScaleX(1);
            shell.getScene().getWindow().setRenderScaleY(1);
            shell.getScene().getWindow().hide();
        });
    }

    private static Shell shell(MobileOs platform, double width, double height, double scale) throws Exception {
        var shell = FxTester.runAndWait(() -> {
            var created = new Shell();
            created.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
            created.safeAreaProperty().set(platform == MobileOs.IOS && width < 600 ? new Insets(59, 0, 34, 0) : new Insets(24, 0, 20, 0));
            return created;
        });
        var scene = FxTester.showScene(() -> {
            var created = new Scene(new MobileRoot(shell));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, width, height);
        FxTester.runAndWait(() -> {
            scene.getPreferences().setReducedMotion(true);
            scene.getWindow().setRenderScaleX(scale);
            scene.getWindow().setRenderScaleY(scale);
        });
        FxTester.waitForEvents();
        return shell;
    }

}
