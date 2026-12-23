package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.PixelReader;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's handle and iOS's sticky header stay inside of a BottomSheet's round corners
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class SheetPixelsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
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
