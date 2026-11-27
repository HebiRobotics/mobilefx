package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Each theme gives ProgressBar and ProgressIndicator its platform's skin, a known progress fills
 * the bar or the arc, and the indeterminate cycle runs while it is shown, also under reduced motion
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ProgressSkinsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void themesSelectTheSkins() throws Exception {
        FxTester.runAndWait(() -> {
            var iosBar = new ProgressBar(0.5);
            var iosIndicator = new ProgressIndicator(0.5);
            layOut(MobileOs.IOS, iosBar, iosIndicator);
            assertInstanceOf(CupertinoProgressBarSkin.class, iosBar.getSkin());
            assertInstanceOf(CupertinoProgressIndicatorSkin.class, iosIndicator.getSkin());
            assertEquals(4, iosBar.getHeight());
            assertEquals(20, iosIndicator.getWidth());
            assertEquals(20, iosIndicator.getHeight());

            var androidBar = new ProgressBar(0.5);
            var androidIndicator = new ProgressIndicator(0.5);
            layOut(MobileOs.ANDROID, androidBar, androidIndicator);
            assertInstanceOf(MaterialProgressBarSkin.class, androidBar.getSkin());
            assertInstanceOf(MaterialProgressIndicatorSkin.class, androidIndicator.getSkin());
            assertEquals(4, androidBar.getHeight());
            assertEquals(48, androidIndicator.getWidth());
            assertEquals(48, androidIndicator.getHeight());
        });
    }

    // the sampler's switch of the platform at runtime: each skin replaces the other's parts, a known progress and an
    // indeterminate one, also when that one turns on and off
    @FxTest
    public void indicatorSkinsReplaceEachOthersParts() throws Exception {
        FxTester.runAndWait(() -> {
            var known = new ProgressIndicator(0.6);
            var indeterminate = new ProgressIndicator();
            layOut(MobileOs.ANDROID, known, indeterminate);
            var scene = known.getScene();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID, MobileOs.IOS}) {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                for (var control : List.of(known, indeterminate)) {
                    int parts = platform == MobileOs.IOS ? 2 + 8 : 2;
                    assertEquals(parts, control.getChildrenUnmodifiable().size(), platform + " " + parts(control));
                }
            }
            indeterminate.setProgress(0.3);
            indeterminate.layout();
            assertEquals(0, visible(indeterminate, ".spoke").size(), "a ring");
            indeterminate.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
            indeterminate.layout();
            assertEquals(8, visible(indeterminate, ".spoke").size(), "the spokes");
            assertFalse(arc(indeterminate, ".track").isVisible(), "no ring");
        });
    }

    // the same for the bars, a known progress and an indeterminate one
    @FxTest
    public void barSkinsReplaceEachOthersParts() throws Exception {
        FxTester.runAndWait(() -> {
            var known = new ProgressBar(0.6);
            var indeterminate = new ProgressBar();
            layOut(MobileOs.ANDROID, known, indeterminate);
            var scene = known.getScene();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID, MobileOs.IOS}) {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                for (var control : List.of(known, indeterminate)) {
                    int parts = platform == MobileOs.IOS ? 2 : 3 + 2 + 1;
                    assertEquals(parts, control.getChildrenUnmodifiable().size(), platform + " " + parts(control));
                }
            }
        });
    }

    @FxTest
    public void progressFillsTheBar() throws Exception {
        FxTester.runAndWait(() -> {
            var ios = bar(0.4);
            layOut(MobileOs.IOS, ios);
            assertEquals(120, visible(ios, ".bar").getFirst().getWidth());
            assertEquals(300, visible(ios, ".track").getFirst().getWidth());
            ios.setProgress(1);
            assertEquals(300, visible(ios, ".bar").getFirst().getWidth());

            var android = bar(0.4);
            layOut(MobileOs.ANDROID, android);
            var bar = visible(android, ".bar");
            var track = visible(android, ".track");
            assertEquals(1, bar.size());
            assertEquals(120, bar.getFirst().getWidth());
            assertEquals(1, track.size());
            assertEquals(124, track.getFirst().getLayoutX(), "after the gap");
            assertEquals(176, track.getFirst().getWidth());
            var stop = visible(android, ".stop");
            assertEquals(1, stop.size());
            assertEquals(296, stop.getFirst().getLayoutX());
            android.setProgress(1);
            assertEquals(300, visible(android, ".bar").getFirst().getWidth());
            assertEquals(List.of(), visible(android, ".track"));
            assertEquals(List.of(), visible(android, ".stop"));
        });
    }

    @FxTest
    public void progressFillsTheArc() throws Exception {
        FxTester.runAndWait(() -> {
            var ios = new ProgressIndicator(0.25);
            layOut(MobileOs.IOS, ios);
            assertEquals(90, arc(ios, ".indicator").getStartAngle());
            assertEquals(-90, arc(ios, ".indicator").getLength(), 1e-9);
            assertEquals(-360, arc(ios, ".track").getLength());
            assertFalse(ios.lookupAll(".spoke").stream().anyMatch(Node::isVisible));

            var android = new ProgressIndicator(0.25);
            layOut(MobileOs.ANDROID, android);
            var indicator = arc(android, ".indicator");
            var track = arc(android, ".track");
            // 48 with 4 padding and a 4 wide stroke
            assertEquals(18, indicator.getRadiusX());
            assertEquals(-90, indicator.getLength(), 1e-9);
            // a gap of 4 plus the two round caps, in degrees at 18
            double gap = Math.toDegrees(8.0 / 18);
            assertEquals(90 - 90 - gap, track.getStartAngle(), 1e-9);
            assertEquals(-(270 - 2 * gap), track.getLength(), 1e-9);
            android.setProgress(0);
            assertFalse(arc(android, ".indicator").isVisible());
            assertEquals(-360, arc(android, ".track").getLength());
        });
    }

    // UIButton.Configuration's showsActivityIndicator: the spinner beside the title with no gap, in the title's color
    @FxTest
    public void busyButton() throws Exception {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                boolean ios = platform == MobileOs.IOS;
                var idle = new Button("Sign in");
                var busy = new Button("Sign in");
                var indicator = new ProgressIndicator();
                busy.setGraphic(indicator);
                for (var button : List.of(idle, busy)) {
                    button.getStyleClass().add(Styles.ACCENT);
                    // 20.33 is on the phones' 3x grid, not on the whole pixels of a scene without a window
                    button.setSnapToPixel(false);
                }
                layOut(platform, idle, busy);
                String name = platform.name();
                double size = ios ? 20.33 : 18;
                double spinner = indicator.getWidth() - indicator.snappedLeftInset() - indicator.snappedRightInset();
                assertEquals(size, spinner, 1, name);
                assertEquals(size, indicator.getHeight(), 1, name);
                double gap = busy.lookup(".text").getBoundsInParent().getMinX() - indicator.getBoundsInParent().getMinX() - spinner;
                assertEquals(ios ? 0 : busy.getGraphicTextGap(), gap, 0.5, name);
                assertEquals(spinner + gap, busy.prefWidth(-1) - idle.prefWidth(-1), 0.5, name);
                if (ios) {
                    var spoke = (Region) indicator.lookup(".spoke");
                    assertEquals(busy.getTextFill(), spoke.getBackground().getFills().getFirst().getFill(), name);
                } else {
                    var ring = arc(indicator, ".indicator");
                    assertEquals(busy.getTextFill(), ring.getStroke(), name);
                    assertEquals(2, ring.getStrokeWidth(), name);
                }
            }
        });
    }

    // Compose's LinearProgressIndicator and CircularProgressIndicator with the standard and expressive schemes, Views'
    // cycles of Material Components 1.13 with the Views scheme
    @FxTest
    public void indeterminateCyclesByScheme() throws Exception {
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            FxTester.runAndWait(() -> {
                var bar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
                var indicator = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
                layOut(MobileOs.ANDROID, bar, indicator);
                MotionScenes.setAndroidMotion(bar.getScene(), scheme);
                bar.getScene().getRoot().applyCss();
                var barSkin = (MaterialProgressBarSkin) bar.getSkin();
                var arcSkin = (MaterialProgressIndicatorSkin) indicator.getSkin();
                boolean compose = scheme != MobileTheme.AndroidMotion.VIEWS;
                assertEquals(compose ? 1750 : 1800, barSkin.cycle().toMillis(), scheme.name());
                assertEquals(compose ? 6000 : 5400, arcSkin.cycle().toMillis(), scheme.name());
                assertEquals(compose ? 1750 : 1800, barSkin.loop.cycle().toMillis(), scheme.name() + " loop");
                assertEquals(compose ? 6000 : 5400, arcSkin.loop.cycle().toMillis(), scheme.name() + " loop");
                if (!compose) {
                    return;
                }
                // the first line's head from 0 over 1000 ms and its tail from 250, the second line from 650 and 900
                barSkin.runningAt(500, 100);
                double[] ends = barSkin.ends;
                assertEquals(0, ends[0], scheme.name());
                assertEquals(0, ends[1], scheme.name());
                assertEquals(100 * Motion.EXIT.interpolate(0.0, 1.0, 0.25), ends[2], 1e-9, scheme.name());
                assertEquals(100 * Motion.EXIT.interpolate(0.0, 1.0, 0.5), ends[3], 1e-9, scheme.name());
                barSkin.runningAt(1075, 100);
                assertEquals(100 * Motion.EXIT.interpolate(0.0, 1.0, 0.5), ends[1], 1e-9, scheme.name() + " second head");

                // 0.1 of the circle at the start, 0.87 after a half cycle with 1080 / 2 + two quarter turns
                var arc = arc(indicator, ".indicator");
                arcSkin.placeCompose(0);
                assertEquals(90, arc.getStartAngle(), 1e-9);
                assertEquals(-36, arc.getLength(), 1e-9);
                arcSkin.placeCompose(3000);
                assertEquals(90 - 720, arc.getStartAngle(), 1e-9);
                assertEquals(-0.87 * 360, arc.getLength(), 1e-9);
                // half way through the second quarter turn
                arcSkin.placeCompose(1650);
                assertEquals(90 - (1080 * 1650 / 6000.0 + 90 + 45), arc.getStartAngle(), 1e-9);
            });
        }
    }

    // the default scheme never changes, the loops start on its cycle
    @FxTest
    public void defaultSchemeLoopsOnComposeCycles() throws Exception {
        FxTester.runAndWait(() -> {
            var bar = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
            var indicator = new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS);
            layOut(MobileOs.ANDROID, bar, indicator);
            assertEquals(1750, ((MaterialProgressBarSkin) bar.getSkin()).loop.cycle().toMillis());
            assertEquals(6000, ((MaterialProgressIndicatorSkin) indicator.getSkin()).loop.cycle().toMillis());
        });
    }

    @FxTest
    public void indeterminateRunsOnlyWhileShown() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTester.runAndWait(() -> new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS));
            var indicator = FxTester.runAndWait(() -> new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            var root = FxTester.runAndWait(() -> new VBox(bar, indicator));
            var scene = show(platform, root);
            FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());
                bar.setProgress(0.5);
                assertFalse(animating(bar), platform.name() + " determinate");
                indicator.setVisible(false);
                assertFalse(animating(indicator), platform.name() + " hidden");
                indicator.setVisible(true);
                bar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());
                root.getChildren().clear();
                assertFalse(animating(bar), platform.name() + " removed");
                assertFalse(animating(indicator), platform.name() + " removed");
            });
        }
    }

    // e.g. on a tab that is not selected, whose content TabPaneSkin hides
    @FxTest
    public void pausesWhileAnAncestorIsHidden() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTester.runAndWait(() -> new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS));
            var indicator = FxTester.runAndWait(() -> new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            var inner = FxTester.runAndWait(() -> new VBox(bar, indicator));
            var outer = FxTester.runAndWait(() -> new VBox(inner));
            var other = FxTester.runAndWait(() -> new VBox());
            var scene = show(platform, new VBox(outer, other));
            FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());
                outer.setVisible(false);
                assertFalse(animating(bar), platform + " under a hidden parent");
                assertFalse(animating(indicator), platform + " under a hidden parent");
                outer.setVisible(true);
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());

                // moved under another parent that is hidden, then shown
                other.setVisible(false);
                other.getChildren().add(inner);
                assertFalse(animating(bar), platform + " moved under a hidden parent");
                assertFalse(animating(indicator), platform + " moved under a hidden parent");
                other.setVisible(true);
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());
                other.getChildren().clear();
            });
        }
    }

    // a shell hides the pages it lets go
    @FxTest
    public void aHiddenPageIsCollectable() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var page = new VBox(new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS),
                        new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
                layOut(platform, page);
                page.setVisible(false);
                var collectable = new WeakReference<>(page);
                page = null;
                for (int i = 0; i < 20 && collectable.get() != null; i++) {
                    System.gc();
                }
                assertNull(collectable.get(), platform + ": nothing keeps a hidden page");
            });
        }
    }

    @FxTest
    public void standsStillOutOfSight() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTester.runAndWait(() -> bar(ProgressBar.INDETERMINATE_PROGRESS));
            var indicator = FxTester.runAndWait(() -> new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            var scroll = FxTester.runAndWait(() -> {
                var space = new Region();
                space.setMinHeight(1000);
                return new ScrollPane(new VBox(space, bar, indicator));
            });
            var scene = show(platform, scroll);
            FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
            FxTester.waitForEvents();
            String still = FxTester.runAndWait(() -> parts(bar) + parts(indicator));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());
                assertEquals(still, parts(bar) + parts(indicator), platform.name() + " below the viewport");
                scroll.setVvalue(1);
            });
            FxTester.waitFor(5, TimeUnit.SECONDS, () -> FxTester.runAndWait(() -> !still.equals(parts(bar) + parts(indicator))));
        }
    }

    @FxTest
    public void runsUnderReducedMotion() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTester.runAndWait(() -> bar(ProgressBar.INDETERMINATE_PROGRESS));
            var indicator = FxTester.runAndWait(() -> new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            var scene = show(platform, new VBox(bar, indicator));
            FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(animating(bar), platform.name());
                assertTrue(animating(indicator), platform.name());
            });
        }
    }

    @FxTest
    public void stillFramesForSnapshots() throws Exception {
        System.setProperty(ProgressLoop.STILL_PROPERTY, "true");
        try {
            var iosBar = FxTester.runAndWait(() -> bar(ProgressBar.INDETERMINATE_PROGRESS));
            var iosIndicator = FxTester.runAndWait(() -> new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            show(MobileOs.IOS, new VBox(iosBar, iosIndicator));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertFalse(animating(iosBar));
                assertFalse(animating(iosIndicator));
                // a third in the middle, the brightest spoke at the top
                var segment = visible(iosBar, ".bar").getFirst();
                assertEquals(100, segment.getLayoutX());
                assertEquals(100, segment.getWidth());
                assertEquals(0, ((CupertinoProgressIndicatorSkin) iosIndicator.getSkin()).getHead());
                var spokes = iosIndicator.lookupAll(".spoke").stream().toList();
                assertEquals(8, spokes.size());
                assertEquals(1, spokes.getFirst().getOpacity());
                assertEquals(0.3, spokes.get(1).getOpacity(), 1e-9);
            });

            var androidBar = FxTester.runAndWait(() -> bar(ProgressBar.INDETERMINATE_PROGRESS));
            var androidIndicator = FxTester.runAndWait(() -> new ProgressIndicator(ProgressIndicator.INDETERMINATE_PROGRESS));
            show(MobileOs.ANDROID, new VBox(androidBar, androidIndicator));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertFalse(animating(androidBar));
                assertFalse(animating(androidIndicator));
                var bars = visible(androidBar, ".bar");
                assertEquals(1, bars.size());
                assertEquals(100, bars.getFirst().getLayoutX());
                assertEquals(100, bars.getFirst().getWidth());
                assertEquals(2, visible(androidBar, ".track").size(), "the track on either side");
                assertEquals(List.of(), visible(androidBar, ".stop"));
                var arc = arc(androidIndicator, ".indicator");
                assertTrue(arc.isVisible());
                assertEquals(-270, arc.getLength(), 1e-9);
                assertFalse(arc(androidIndicator, ".track").isVisible());
            });
        } finally {
            System.clearProperty(ProgressLoop.STILL_PROPERTY);
        }
    }

    private static ProgressBar bar(double progress) {
        var bar = new ProgressBar(progress);
        bar.setPrefWidth(300);
        return bar;
    }

    private static boolean animating(ProgressIndicator control) {
        return switch (control.getSkin()) {
            case CupertinoProgressBarSkin skin -> skin.isAnimating();
            case MaterialProgressBarSkin skin -> skin.isAnimating();
            case CupertinoProgressIndicatorSkin skin -> skin.isAnimating();
            case MaterialProgressIndicatorSkin skin -> skin.isAnimating();
            default -> throw new AssertionError("no progress skin on " + control);
        };
    }

    private static List<Region> visible(Node control, String selector) {
        return control.lookupAll(selector).stream()
                .filter(node -> node != control && node.isVisible())
                .map(Region.class::cast)
                .toList();
    }

    // where every part is and how it shows
    private static String parts(Parent control) {
        var text = new StringBuilder();
        for (Node part : control.getChildrenUnmodifiable()) {
            text.append(part.getLayoutX()).append(' ').append(part.getLayoutBounds()).append(' ').append(part.getOpacity())
                    .append(' ').append(part.getRotate()).append(' ').append(part.isVisible());
            if (part instanceof Arc arc) {
                text.append(' ').append(arc.getStartAngle()).append(' ').append(arc.getLength());
            }
            text.append('\n');
        }
        return text.toString();
    }

    private static Arc arc(Node control, String selector) {
        return (Arc) control.lookup(selector);
    }

    // set the motion preference afterwards, an installed MobileTheme sets it when the window gets the scene
    private static Scene show(MobileOs platform, Region root) throws Exception {
        return FxTester.showScene(() -> {
            var scene = new Scene(root);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return scene;
        }, 300, 200);
    }

    private static void layOut(MobileOs platform, Node... nodes) {
        var root = new StackPane();
        for (Node node : nodes) {
            root.getChildren().add(new StackPane(node));
        }
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // the first pass creates the skin
        root.applyCss();
        root.applyCss();
        root.layout();
    }

}
