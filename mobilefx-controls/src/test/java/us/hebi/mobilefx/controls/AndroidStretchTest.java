package us.hebi.mobilefx.controls;

import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Android's stretch on a large-title page, with the content cached while stretched: a pull past either
 * end grows the rows apart from the pulled edge, along the scroll axis only, and they recede to rest
 * without a jump. Runs in a JVM of its own with -Dmobilefx.controls.platform=android, see the pom.
 * <p>
 * The JVM's JavaFX draws a cache under a Scale along one axis off by the scale of its last repaint, only
 * native images get jfx-static-feature's bugfixes.CacheFilterScale. So this checks the scene graph and
 * not the pixels.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class AndroidStretchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        assumeTrue(Motion.ANDROID, "Android's motion only, -Dmobilefx.controls.platform=android");
        FxPlatform.startOrAttach();
    }

    @Test
    public void pullPastTheBottomStretchesAndRecedes() throws Exception {
        var page = show();
        FxPlatform.runAndWait(() -> page.scroll.setVvalue(1));
        FxPlatform.waitForEvents();
        // the bar's scrolled color fades in first, the headless toolkit pulses without a pause while a transition runs
        FxPlatform.waitOut(Duration.millis(200));
        var rows = page.rows.getChildren();
        Node near = rows.get(rows.size() - 14);
        Node far = rows.get(rows.size() - 2);
        double rest = sceneY(near);
        double gap = sceneY(far) - rest;
        double bottom = bottomY(page);

        pull(page, far, -15);
        assertEquals(1, page.scroll.getVvalue(), 0, "the content stays at its end");
        assertTrue(sceneY(far) - sceneY(near) > gap + 5, "the rows grow apart, a scale and not a shift");
        assertEquals(bottom, bottomY(page), 0.5, "the pulled edge stays");

        assertRecedes(page, near, rest);
    }

    @Test
    public void pullPastTheTopStretchesAndRecedes() throws Exception {
        var page = show();
        var rows = page.rows.getChildren();
        Node near = rows.get(1);
        Node far = rows.get(13);
        double top = sceneY(page.scroll.getContent());
        double rest = sceneY(far);
        double gap = rest - sceneY(near);

        pull(page, near, 15);
        assertEquals(0, page.scroll.getVvalue(), 0);
        assertTrue(sceneY(far) - sceneY(near) > gap + 5, "the rows grow apart, a scale and not a shift");
        assertEquals(top, sceneY(page.scroll.getContent()), 0.5, "the pulled edge, the large title's top, stays");

        assertRecedes(page, far, rest);
    }

    private static RowsPage show() throws Exception {
        var page = new RowsPage();
        page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        FxPlatform.showScene(() -> {
            var scene = new Scene(new MobileRoot(shell), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 700);
        FxPlatform.waitForEvents();
        return page;
    }

    // drag steps from the row, stretched along the scroll axis only and cached while stretched, a texture no taller
    // than the screen where the whole content's outgrows a 3x phone's
    private static void pull(RowsPage page, Node row, double step) {
        double right = rightX(row);
        double y = sceneY(row) + 10;
        FxPlatform.runAndWait(() -> fire(row, MouseEvent.MOUSE_PRESSED, y));
        for (int i = 1; i <= STEPS; i++) {
            double to = y + step * i;
            FxPlatform.runAndWait(() -> fire(row, MouseEvent.MOUSE_DRAGGED, to));
            FxPlatform.waitForEvents();
            var stretched = FxPlatform.runAndWait(() -> stretched(page));
            var cached = FxPlatform.runAndWait(() -> cached(page));
            assertEquals(stretched, cached, "cached while stretched at drag step " + i);
            if (cached != null) {
                double height = FxPlatform.runAndWait(() -> cached.getBoundsInLocal().getHeight());
                assertTrue(height <= page.scroll.getScene().getHeight(), "a cache of " + height + " px at drag step " + i);
            }
            assertEquals(right, rightX(row), 0, "no sideways growth at drag step " + i);
        }
        assertNotNull(FxPlatform.runAndWait(() -> stretched(page)), "stretched at the end of the pull");
        FxPlatform.runAndWait(() -> fire(row, MouseEvent.MOUSE_RELEASED, y + step * STEPS));
    }

    // after the release the row goes back to rest a little each pulse, without growing sideways
    private static void assertRecedes(RowsPage page, Node row, double rest) throws Exception {
        var ys = new ArrayList<Double>();
        var rights = new ArrayList<Double>();
        var done = new CompletableFuture<Void>();
        FxPlatform.runAndWait(() -> new AnimationTimer() {

            @Override
            public void handle(long now) {
                ys.add(row.localToScene(0, 0).getY());
                rights.add(row.localToScene(row.getLayoutBounds().getWidth(), 0).getX());
                if (stretched(page) == null || ys.size() == MAX_PULSES) {
                    stop();
                    done.complete(null);
                }
            }

        }.start());
        done.get(10, TimeUnit.SECONDS);
        assertTrue(ys.size() > 5 && ys.size() < MAX_PULSES, "recedes over " + ys.size() + " pulses");
        double direction = Math.signum(rest - ys.getFirst());
        for (int i = 1; i < ys.size(); i++) {
            double step = (ys.get(i) - ys.get(i - 1)) * direction;
            assertTrue(step > -0.5 && step < MAX_STEP, "a step of " + step + " px at pulse " + i + " of " + ys);
            assertEquals(rights.getFirst(), rights.get(i), 0, "no sideways growth at pulse " + i);
        }
        assertEquals(rest, ys.getLast(), 0.5, "back at rest");
        assertNull(FxPlatform.runAndWait(() -> cached(page)), "the cache goes with the stretch");
        assertNull(FxPlatform.runAndWait(page.scroll::getClip), "no clip at rest");
    }

    // the content or a viewport up to the pane, whichever the stretch is on
    private static Node stretched(RowsPage page) {
        for (Node node = page.scroll.getContent(); node != page.scroll; node = node.getParent()) {
            if (node.getTransforms().stream().anyMatch(t -> t instanceof Scale scale && scale.getY() != 1)) {
                return node;
            }
        }
        return null;
    }

    // a texture that scales, the stock viewport's own cache repaints at each new scale
    private static Node cached(RowsPage page) {
        for (Node node = page.scroll.getContent(); node != page.scroll; node = node.getParent()) {
            if (node.isCache() && node.getCacheHint() == CacheHint.SCALE) {
                return node;
            }
        }
        return null;
    }

    private static double sceneY(Node node) {
        return FxPlatform.runAndWait(() -> node.localToScene(0, 0).getY());
    }

    private static double rightX(Node node) {
        return FxPlatform.runAndWait(() -> node.localToScene(node.getLayoutBounds().getWidth(), 0).getX());
    }

    private static double bottomY(RowsPage page) {
        var last = (Region) page.rows.getChildren().getLast();
        return FxPlatform.runAndWait(() -> last.localToScene(0, last.getHeight()).getY());
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static class RowsPage extends Page {

        RowsPage() {
            super("Modules");
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(37);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
        }

        @Override
        public Node getContent() {
            return scroll;
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

    private static final int STEPS = 20;
    // the headless toolkit pulses every few ms
    private static final int MAX_PULSES = 2000;
    // [px] between two pulses, a 60 Hz recede moves the rows a pixel or two
    private static final double MAX_STEP = 4;

}
