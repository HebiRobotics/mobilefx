package us.hebi.mobilefx.sampler.apps.lottie;

import com.lottie4j.fxplayer.LottiePlayer;
import com.lottie4j.fxplayer.util.FrameTiming;
import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Shell.Tab;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Lottie page: the shown scene loops and the others rest on their last frame, and a press plays each mark.
 * lottie4j times playback with System.nanoTime, which the fixed test pulses don't follow, so the tests only check
 * start and stop.
 *
 * @author Florian Enner
 * @since 08 Dec 2026
 */
public class LottiePageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterEach
    public void restoreAnimations() {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.SYSTEM));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @Test
    public void scenesRestOnTheirLastFrameWithAnimationsOff() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.OFF));
        var shell = show();
        FxTestToolkit.runAndWait(() -> {
            var pager = (Pager) shell.getCurrentPage().getContent().lookup(".pager");
            assertEquals(3, pager.getPageCount());
            assertEquals("Cloud Robotics Abstract by Abdul Latif", caption(shell).getText());
            pager.setSelectedIndex(2);
            assertEquals("Space Boy Developer by yogesh nandal", caption(shell).getText());
            for (LottiePlayer scene : scenes(pager)) {
                assertFalse(scene.isPlaying());
                assertEquals(FrameTiming.getLastRenderableFrame(scene.getAnimation()), scene.getCurrentFrame());
            }
        });
    }

    @Test
    public void theShownSceneLoopsAndLeavingStopsIt() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.FULL));
        var shell = show();
        FxTestToolkit.runAndWait(() -> {
            var pager = (Pager) shell.getCurrentPage().getContent().lookup(".pager");
            var scenes = scenes(pager);
            assertTrue(scenes.get(0).isPlaying());
            assertFalse(scenes.get(1).isPlaying());

            pager.setSelectedIndex(1);
            assertFalse(scenes.get(0).isPlaying());
            var rest = FrameTiming.getLastRenderableFrame(scenes.get(0).getAnimation());
            assertEquals(rest, scenes.get(0).getCurrentFrame());
            assertTrue(scenes.get(1).isPlaying());

            shell.getScene().getWindow().hide();
            for (LottiePlayer scene : scenes) {
                assertFalse(scene.isPlaying());
            }
        });
    }

    // the shell keeps a covered page in the scene, so the window alone does not stop the loop
    @Test
    public void aPushedPageStopsTheLoop() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.FULL));
        var shell = show();
        FxTestToolkit.runAndWait(() -> {
            var page = shell.getCurrentPage();
            var scenes = scenes((Pager) page.getContent().lookup(".pager"));
            assertTrue(scenes.get(0).isPlaying());
            shell.push(new Page("Other"));
            assertNotNull(page.getContent().getScene());
            for (LottiePlayer scene : scenes) {
                assertFalse(scene.isPlaying());
            }
            shell.back();
            assertTrue(scenes.get(0).isPlaying());

            // a mark covered while it plays rests on its last frame instead of half drawn
            var mark = marks(page.getContent(), new ArrayList<>()).get(0);
            mark.getParent().fireEvent(press());
            assertTrue(mark.isPlaying());
            shell.push(new Page("Other"));
            assertFalse(mark.isPlaying());
            assertEquals(FrameTiming.getLastRenderableFrame(mark.getAnimation()), mark.getCurrentFrame());
        });
    }

    @Test
    public void anotherTabStopsTheLoop() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.FULL));
        var other = new ArrayList<Tab>();
        var shell = SamplerTests.show(() -> {
            var tabs = new Shell();
            tabs.addTab("Lottie", Icons.CHECK, new LottiePage());
            other.add(tabs.addTab("Other", Icons.REFRESH, new Page("Other")));
            return tabs;
        }, 393, 852);
        FxTestToolkit.runAndWait(() -> {
            var lottie = shell.getSelectedTab();
            var scenes = scenes((Pager) shell.getCurrentPage().getContent().lookup(".pager"));
            assertTrue(scenes.get(0).isPlaying());
            shell.select(other.get(0));
            for (LottiePlayer scene : scenes) {
                assertFalse(scene.isPlaying());
            }
            shell.select(lottie);
            assertTrue(scenes.get(0).isPlaying());
        });
    }

    // each mark plays from the start on the press, not on the release of a tap
    @Test
    public void marksPlayOnThePress() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.FULL));
        var shell = show();
        FxTestToolkit.runAndWait(() -> {
            var marks = marks(shell.getCurrentPage().getContent(), new ArrayList<>());
            assertEquals(2, marks.size());
            assertTrue(marks.get(0).localToScene(0, 0).getX() < marks.get(1).localToScene(0, 0).getX());
            for (LottiePlayer mark : marks) {
                assertFalse(mark.isPlaying());
                assertEquals(FrameTiming.getLastRenderableFrame(mark.getAnimation()), mark.getCurrentFrame());
                mark.getParent().fireEvent(press());
                assertTrue(mark.isPlaying());
                assertTrue(mark.getCurrentFrame() < FrameTiming.getLastRenderableFrame(mark.getAnimation()));
            }
        });
    }

    // fits on a tall phone, a short phone, and in landscape
    @Test
    public void theScreenFitsWithoutScrolling() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.OFF));
        for (double[] size : new double[][]{{393, 852}, {360, 640}, {852, 393}}) {
            var shell = SamplerTests.show(() -> new Shell(new LottiePage()), size[0], size[1]);
            FxTestToolkit.runAndWait(() -> {
                var at = size[0] + "x" + size[1];
                var content = (Region) shell.getCurrentPage().getContent();
                var bounds = content.localToScene(content.getLayoutBounds());
                assertTrue(bounds.getMaxY() <= size[1] + 0.5, at + " " + bounds);
                for (Node part : content.getChildrenUnmodifiable()) {
                    var children = ((Parent) part).getChildrenUnmodifiable();
                    var lastNode = children.get(children.size() - 1);
                    var last = lastNode.localToScene(lastNode.getLayoutBounds());
                    assertTrue(last.getMaxY() <= bounds.getMaxY() + 0.5 && last.getMaxX() <= bounds.getMaxX() + 0.5,
                            at + " " + last);
                }
                var pager = (Pager) content.lookup(".pager");
                var scene = scenes(pager).get(0);
                assertEquals(scene.getWidth(), scene.getHeight(), at);
                assertTrue(scene.getHeight() <= pager.getHeight() + 0.5 && scene.getWidth() <= pager.getWidth(), at);
                assertTrue(scene.getWidth() >= 140 && scene.getWidth() <= 200, at + " " + scene.getWidth());
            });
        }
    }

    // The fast path of Canvas needs a clip on whole pixels of the buffer, and the buffer uses the output scale rounded
    // up
    @Test
    public void viewportClipsLandOnWholeBufferPixels() throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setAnimations(Animations.OFF));
        for (double[] size : new double[][]{{393, 852}, {360, 640}, {852, 393}}) {
            var shell = SamplerTests.show(() -> new Shell(new LottiePage()), size[0], size[1]);
            FxTestToolkit.runAndWait(() -> {
                var content = shell.getCurrentPage().getContent();
                var players = new ArrayList<>(scenes((Pager) content.lookup(".pager")));
                players.addAll(marks(content, new ArrayList<>()));
                for (LottiePlayer player : players) {
                    for (double renderScale : new double[]{1, 1.25, 1.5, 2, 2.625, 3}) {
                        double bufferScale = Math.ceil(renderScale);
                        for (double edge : viewportClip(player)) {
                            double pixels = edge * bufferScale;
                            assertEquals(Math.rint(pixels), pixels, 1.0 / 256, size[0] + "x" + size[1] + " "
                                    + player.getWidth() + " at " + renderScale + ": " + edge);
                        }
                    }
                }
            });
        }
    }

    // the edges of the clip rect in canvas units, as LottiePlayer.renderFrame and renderAnimationContent compute it
    private static double[] viewportClip(LottiePlayer player) {
        try {
            double viewportWidth = FrameTiming.getAnimationWidth(player.getAnimation())
                    - crop(player, "cropLeft") - crop(player, "cropRight");
            double viewportHeight = FrameTiming.getAnimationHeight(player.getAnimation())
                    - crop(player, "cropTop") - crop(player, "cropBottom");
            double scale = Math.min(player.getWidth() / viewportWidth, player.getHeight() / viewportHeight);
            double x = (player.getWidth() - viewportWidth * scale) / 2;
            double y = (player.getHeight() - viewportHeight * scale) / 2;
            return new double[]{x, y, x + viewportWidth * scale, y + viewportHeight * scale};
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static int crop(LottiePlayer player, String field) throws ReflectiveOperationException {
        var crop = LottiePlayer.class.getDeclaredField(field);
        crop.setAccessible(true);
        return crop.getInt(player);
    }

    private static Shell show() throws Exception {
        return SamplerTests.show(() -> new Shell(new LottiePage()), 393, 852);
    }

    private static List<LottiePlayer> scenes(Pager pager) {
        return pager.getPages().stream().map(page -> (LottiePlayer) ((Pane) page).getChildren().get(0)).toList();
    }

    private static List<LottiePlayer> marks(Node node, List<LottiePlayer> marks) {
        if (node instanceof LottiePlayer player) {
            marks.add(player);
        } else if (node instanceof Parent parent && !(node instanceof Pager)) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                marks(child, marks);
            }
        }
        return marks;
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static Label caption(Shell shell) {
        return (Label) shell.getCurrentPage().getContent().lookupAll(".label").stream()
                .filter(label -> ((Label) label).getText() != null && ((Label) label).getText().contains(" by "))
                .findFirst().orElseThrow();
    }

}
