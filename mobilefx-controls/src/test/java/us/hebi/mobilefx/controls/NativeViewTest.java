package us.hebi.mobilefx.controls;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The calls that a NativeView makes to the native side, and the holes it makes in the scene. The frame is in scene px,
 * snapped to device pixels, and only sent after a move. The view is shown while it is visible in a showing window, and
 * interactive is sent when the view is attached and when the value changes. A root holds the outer hole right above the
 * content. The parents of an attached view are not cached. After close nothing is called anymore.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void installHoleFactories() {
        FxTestToolkit.runAndWait(() -> SystemServices.setNativeViewHoleFactories(Rectangle::new, (hole, root) -> {
            var outerHole = new Rectangle();
            outerHoles.add(outerHole);
            return outerHole;
        }));
    }

    @AfterEach
    public void removeHole() {
        FxTestToolkit.runAndWait(() -> SystemServices.setNativeViewHoleFactories(null, null));
    }

    @FxTest
    public void snappedFrameOnAMove() throws Exception {
        var view = new NativeView(handle);
        view.setPrefSize(100, 50);
        view.setLayoutX(10.4);
        view.setLayoutY(20);
        view.setTranslateY(0.6);
        var scene = FxTestToolkit.showScene(() -> new Scene(new Pane(view), 300, 400), 300, 400);
        FxTestToolkit.runLayoutPulse(scene);
        double scaleX = scene.getWindow().getRenderScaleX();
        double scaleY = scene.getWindow().getRenderScaleY();
        double minX = Math.round(10.4 * scaleX) / scaleX;
        double minY = Math.round(20.6 * scaleY) / scaleY;
        var expected = new BoundingBox(minX, minY, Math.round(100 * scaleX) / scaleX, Math.round(50 * scaleY) / scaleY);
        assertEquals(List.of(expected), frames);
        var hole = view.getChildrenUnmodifiable().getFirst();
        assertEquals(expected, Nodes.getSceneBounds(hole));
        assertEquals(List.of(true), shown);
        assertEquals(List.of(), outerHoles, "outside a root");

        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(1, frames.size(), "not moved");
    }

    @FxTest
    public void sameSizeAtAnyOffset() throws Exception {
        var view = new NativeView(handle);
        view.setPrefSize(100.5, 50.5);
        var scene = FxTestToolkit.showScene(() -> new Scene(new Pane(view), 300, 400), 300, 400);
        for (int i = 0; i < 8; i++) {
            view.setTranslateY(i * 0.3);
            FxTestToolkit.runLayoutPulse(scene);
        }
        assertEquals(1, frames.stream().map(frame -> List.of(frame.getWidth(), frame.getHeight())).distinct().count(), frames.toString());
    }

    @FxTest
    public void shownWhileVisibleInTheScene() throws Exception {
        var view = new NativeView(handle);
        view.setPrefSize(100, 50);
        var parent = new Pane(view);
        var scene = FxTestToolkit.showScene(() -> new Scene(new Pane(parent), 300, 400), 300, 400);
        FxTestToolkit.runLayoutPulse(scene);
        parent.setVisible(false);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(List.of(true, false), shown);
        parent.setVisible(true);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(List.of(true, false, true), shown);
        assertEquals(2, frames.size(), "sent again");

        parent.getChildren().clear();
        assertEquals(List.of(true, false, true, false), shown);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(2, frames.size());
    }

    @FxTest
    public void outerHoleAboveTheContent() throws Exception {
        var view = new NativeView(handle);
        var root = new MobileRoot();
        var scene = FxTestToolkit.showScene(() -> new Scene(root, 300, 400), 300, 400);
        root.setContent(view);
        assertEquals(1, outerHoles.size());
        var outerHole = outerHoles.getFirst();
        assertSame(outerHole, root.getChildrenUnmodifiable().get(1), "right above the content");
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(new BoundingBox(0, 0, 300, 400), bounds(outerHole));

        view.setTranslateX(30);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(new BoundingBox(30, 0, 300, 400), bounds(outerHole));

        // the hole is hidden as soon as the content changes, before the next pulse
        root.setContent(null);
        assertFalse(outerHole.isVisible());
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(List.of(), root.getChildrenUnmodifiable().stream().filter(node -> !(node instanceof MobileRoot.LayerRegion)).toList());
    }

    @FxTest
    public void cardUncachedWhileAttached() throws Exception {
        var card = new Card();
        card.setEffect(new DropShadow());
        FxTestToolkit.showScene(() -> new Scene(new Pane(card), 300, 400), 300, 400);
        assertTrue(card.isCache());
        var view = new NativeView(handle);
        card.getChildren().add(view);
        assertFalse(card.isCache(), "attached");
        card.getChildren().remove(view);
        assertTrue(card.isCache(), "removed");
    }

    @FxTest
    public void holeFollowsTheProperties() {
        var view = new NativeView(handle);
        var hole = (Rectangle) view.getChildrenUnmodifiable().getFirst();
        assertFalse(hole.isMouseTransparent());
        view.setInteractive(false);
        assertTrue(hole.isMouseTransparent(), "JavaFX gets the touches");
        view.setBackground(new Background(new BackgroundFill(Color.BLACK, new CornerRadii(8), null)));
        assertEquals(16, hole.getArcWidth());
        assertEquals(16, hole.getArcHeight());
    }

    @FxTest
    public void interactiveSentOnAttachAndChange() throws Exception {
        var view = new NativeView(handle);
        view.setInteractive(false);
        var parent = new Pane();
        FxTestToolkit.showScene(() -> new Scene(parent, 300, 400), 300, 400);
        assertEquals(List.of(), interactive, "not attached");
        parent.getChildren().add(view);
        assertEquals(List.of(false), interactive, "attached");
        view.setInteractive(false);
        view.setInteractive(true);
        assertEquals(List.of(false, true), interactive, "changed");

        parent.getChildren().clear();
        view.setInteractive(false);
        assertEquals(List.of(false, true), interactive, "detached");
        parent.getChildren().add(view);
        assertEquals(List.of(false, true, false), interactive, "attached again");
    }

    @FxTest
    public void closedOutOfTheScene() throws Exception {
        var view = new NativeView(handle);
        view.setPrefSize(100, 50);
        var card = new Card();
        card.setEffect(new DropShadow());
        card.getChildren().add(view);
        var scene = FxTestToolkit.showScene(() -> new Scene(new Pane(card), 300, 400), 300, 400);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(5, view.getNativeId());
        assertFalse(card.isCache());

        view.close();
        assertEquals(List.of(true, false), shown);
        assertEquals(1, closes);
        assertTrue(view.isClosed());
        assertEquals(0, view.getNativeId());
        assertTrue(card.isCache(), "released");
        assertFalse(view.getChildrenUnmodifiable().getFirst().isVisible(), "no hole");
        view.setTranslateX(30);
        view.setInteractive(false);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(1, frames.size(), "no pulse");
        assertEquals(List.of(true, false), shown);
        assertEquals(List.of(true), interactive);

        view.close();
        assertEquals(1, closes, "once");
    }

    @FxTest
    public void closedCallsNothingInAScene() throws Exception {
        var view = new NativeView(handle);
        view.setPrefSize(100, 50);
        view.close();
        assertEquals(1, closes);
        var card = new Card();
        card.setEffect(new DropShadow());
        var scene = FxTestToolkit.showScene(() -> new Scene(new Pane(card), 300, 400), 300, 400);
        card.getChildren().add(view);
        FxTestToolkit.runLayoutPulse(scene);
        assertTrue(card.isCache(), "no holds");
        assertEquals(List.of(), frames);
        assertEquals(List.of(), shown);
        assertEquals(List.of(), interactive);
        card.getChildren().clear();
        assertEquals(List.of(), shown);
    }

    private static Bounds bounds(Rectangle outerHole) {
        return new BoundingBox(outerHole.getX(), outerHole.getY(), outerHole.getWidth(), outerHole.getHeight());
    }

    private final List<Bounds> frames = new ArrayList<>();
    private final List<Boolean> shown = new ArrayList<>();
    private final List<Boolean> interactive = new ArrayList<>();
    private final List<Rectangle> outerHoles = new ArrayList<>();
    private int closes;
    private final NativeView.Peer handle = new NativeView.Peer() {
        @Override
        public void setFrame(double x, double y, double width, double height) {
            frames.add(new BoundingBox(x, y, width, height));
        }

        @Override
        public void setShown(boolean shown) {
            NativeViewTest.this.shown.add(shown);
        }

        @Override
        public void setInteractive(boolean interactive) {
            NativeViewTest.this.interactive.add(interactive);
        }

        @Override
        public int getId() {
            return 5;
        }

        @Override
        public void close() {
            closes++;
        }
    };

}
