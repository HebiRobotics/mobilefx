package us.hebi.graalvm.mobile.controls;

import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.PixelReader;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Scale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Android's stretch on a large-title page as it is drawn, with the content cached while stretched:
 * a pull past either end grows the rows apart from the pulled edge, also after the content repaints
 * mid-pull (e.g. a ripple that fades), and they recede to rest without a jump. Runs in a JVM of its
 * own with -Dmobile.controls.platform=android, see the pom.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class AndroidStretchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        assumeTrue(Motion.ANDROID, "Android's motion only, -Dmobile.controls.platform=android");
        FxPlatform.startOrAttach();
    }

    @Test
    public void pullPastTheBottomStretchesAndRecedes() throws Exception {
        var page = show();
        FxPlatform.runAndWait(() -> page.scroll.setVvalue(1));
        FxPlatform.waitForEvents();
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

    private static StripedPage show() throws Exception {
        var page = new StripedPage();
        page.getTopBar().setTitleSize(TopBar.TitleSize.LARGE);
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        FxPlatform.showScene(() -> {
            var scene = new Scene(shell, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 700);
        FxPlatform.waitForEvents();
        return page;
    }

    // drag steps from the row, the content repaints halfway, and every step is drawn where it is laid out
    private static void pull(StripedPage page, Node row, double step) {
        double y = sceneY(row) + 10;
        FxPlatform.runAndWait(() -> fire(row, MouseEvent.MOUSE_PRESSED, y));
        for (int i = 1; i <= STEPS; i++) {
            double to = y + step * i;
            FxPlatform.runAndWait(() -> fire(row, MouseEvent.MOUSE_DRAGGED, to));
            if (i == STEPS / 2) {
                FxPlatform.runAndWait(() -> ((Region) page.scroll.getContent()).setBackground(Background.fill(Color.WHITE)));
            }
            FxPlatform.waitForEvents();
            assertEquals(0, FxPlatform.runAndWait(() -> drawnOff(page)), MAX_DRAWN_OFF, "drawn at drag step " + i);
        }
        FxPlatform.runAndWait(() -> fire(row, MouseEvent.MOUSE_RELEASED, y + step * STEPS));
    }

    // after the release the row goes back to rest a little each pulse, drawn where it is laid out
    private static void assertRecedes(StripedPage page, Node row, double rest) throws Exception {
        var ys = new ArrayList<Double>();
        var off = new ArrayList<Double>();
        var done = new CompletableFuture<Void>();
        var content = page.scroll.getContent();
        FxPlatform.runAndWait(() -> new AnimationTimer() {

            @Override
            public void handle(long now) {
                ys.add(row.localToScene(0, 0).getY());
                off.add(drawnOff(page));
                boolean stretched = content.getTransforms().stream().anyMatch(t -> t instanceof Scale scale && scale.getY() != 1);
                if (!stretched || ys.size() == MAX_PULSES) {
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
        }
        assertEquals(rest, ys.getLast(), 0.5, "back at rest");
        for (int i = 0; i < off.size(); i++) {
            assertEquals(0, off.get(i), MAX_DRAWN_OFF, "drawn at pulse " + i);
        }
        assertFalse(FxPlatform.runAndWait(content::isCache), "the cache goes with the stretch");
    }

    /**
     * The largest distance of a row's top as the content's own cache draws it from where the scene graph
     * has it, over the rows in the viewport. The content node alone, the headless toolkit leaves the
     * ScrollPane's viewport cache stale.
     */
    private static double drawnOff(StripedPage page) {
        var content = page.scroll.getContent();
        var parent = content.getParent();
        var origin = content.getBoundsInParent();
        PixelReader pixels = content.snapshot(null, null).getPixelReader();
        var viewport = page.scroll.localToScene(page.scroll.getLayoutBounds());
        double worst = 0;
        for (Node row : page.rows.getChildren()) {
            var top = row.localToScene(0, 0);
            if (top.getY() < viewport.getMinY() || top.getY() > viewport.getMaxY()) {
                continue;
            }
            double expected = parent.sceneToLocal(top).getY() - origin.getMinY();
            double drawn = Double.NaN;
            for (int d = 0; d < SEARCH && Double.isNaN(drawn); d++) {
                for (int y : new int[]{(int) Math.round(expected) - d, (int) Math.round(expected) + d}) {
                    if (y > 0 && y < origin.getHeight() && isDark(pixels.getColor(PROBE_X, y - 1)) != isDark(pixels.getColor(PROBE_X, y))) {
                        drawn = y;
                        break;
                    }
                }
            }
            worst = Math.max(worst, Double.isNaN(drawn) ? SEARCH : Math.abs(drawn - expected));
        }
        return worst;
    }

    private static boolean isDark(Color color) {
        return color.getBrightness() < 0.5;
    }

    private static double sceneY(Node node) {
        return FxPlatform.runAndWait(() -> node.localToScene(0, 0).getY());
    }

    private static double bottomY(StripedPage page) {
        var last = (Region) page.rows.getChildren().getLast();
        return FxPlatform.runAndWait(() -> last.localToScene(0, last.getHeight()).getY());
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // black and white rows, whose tops show as edges in a snapshot
    private static class StripedPage extends Page {

        StripedPage() {
            super("Modules");
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(37);
                row.setBackground(Background.fill(i % 2 == 0 ? Color.BLACK : Color.WHITE));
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
    // [px] the snapshot rounds to whole pixels
    private static final double MAX_DRAWN_OFF = 2;
    private static final int SEARCH = 60;
    private static final int PROBE_X = 200;

}
