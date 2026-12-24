package us.hebi.mobilefx.testing;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.RotateTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Nodes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Outlines over a root without a shell. The first scan runs while the content animates, and a tap or a new screen scans
 * again. A list or scroll pane is scanned after its fling stops. An overlay that keeps moving is scanned once it stops.
 * Outlines switched on before the root is in a scene are drawn once it is. Hidden outlines scan nothing.
 *
 * @author Florian Enner
 * @since 8 Dec 2026
 */
public class SlowPathOutlinesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @AfterEach
    public void stop() {
        FxTestToolkit.runAndWait(() -> turning.forEach(Animation::stop));
    }

    @FxTest
    public void outlinesContentThatAnimates() throws Exception {
        var root = new MobileRoot(screen());
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
        var outlines = SlowPathOutlines.install(root);
        outlines.setShowing(true);
        int[] scans = counted(root);

        FxTestToolkit.advance(Duration.seconds(2));
        assertEquals(List.of("clip"), labels(root));
        assertEquals(1, scans[0], "the animation is no reason to look again");

        FakeTouch.tap(root.getContent());
        FxTestToolkit.advance(Duration.seconds(1));
        assertEquals(2, scans[0], "after a tap");

        var next = screen();
        ((Region) ((BorderPane) next).getTop()).setClip(null);
        root.setContent(next);
        FxTestToolkit.advance(Duration.seconds(1));
        assertEquals(List.of(), labels(root), "the new screen has no slow path");

        outlines.setShowing(false);
        assertNull(root.lookup(".slow-path-outlines"));
        FakeTouch.tap(root.getContent());
        root.setContent(screen());
        FxTestToolkit.advance(Duration.seconds(1));
        assertEquals(2, scans[0], "none once hidden");
        scene.getWindow().hide();
    }

    @FxTest
    public void scansOnceAnOverlayStops() throws Exception {
        var root = new MobileRoot(new Pane());
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
        var outlines = SlowPathOutlines.install(root);
        outlines.setShowing(true);
        FxTestToolkit.waitForIdle(scene);
        int[] scans = counted(root);

        var moving = clipped();
        var overlay = new Pane(moving);
        overlay.setPickOnBounds(false);
        var slide = new TranslateTransition(Duration.seconds(1), overlay);
        slide.setByX(10);
        slide.setAutoReverse(true);
        slide.setCycleCount(Animation.INDEFINITE);
        slide.play();
        root.showOverlay(overlay);
        FxTestToolkit.advance(Duration.seconds(3));
        assertEquals(List.of(), labels(root), "not while it moves");
        assertEquals(0, scans[0]);

        slide.stop();
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("clip"), labels(root));
        assertEquals(1, scans[0]);

        root.hideOverlay(overlay);
        outlines.setShowing(false);
        scene.getWindow().hide();
    }

    @FxTest
    public void outlinesWhereAFlingStops() throws Exception {
        var slow = clipped();
        var spacer = new Region();
        spacer.setPrefHeight(1500);
        var pane = new ScrollPane(new VBox(spacer, slow));
        var root = new MobileRoot(pane);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
        var outlines = SlowPathOutlines.install(root);
        outlines.setShowing(true);
        FxTestToolkit.waitForIdle(scene);

        // the release starts the fling
        var fling = new Timeline(new KeyFrame(Duration.seconds(2), new KeyValue(pane.vvalueProperty(), 1)));
        pane.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> fling.play());
        FakeTouch.tap(pane);
        FxTestToolkit.waitForIdle(scene);
        assertEquals(Nodes.getSceneBounds(slow).getMinY(), label(root).localToScene(0, 0).getY(), 0.5);

        outlines.setShowing(false);
        scene.getWindow().hide();
    }

    @FxTest
    public void outlinesWhereAListFlingStops() throws Exception {
        var list = new ListView<Integer>(FXCollections.observableArrayList(IntStream.range(0, 100).boxed().toList()));
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(item != null && item == 99 ? clipped() : null);
            }
        });
        var root = new MobileRoot(list);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
        var outlines = SlowPathOutlines.install(root);
        outlines.setShowing(true);
        FxTestToolkit.waitForIdle(scene);
        assertFalse(labels(root).contains("clip"), "the last row is out of sight");

        var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
        var fling = new Timeline(new KeyFrame(Duration.seconds(2), new KeyValue(flow.positionProperty(), 1)));
        list.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> fling.play());
        FakeTouch.tap(list);
        FxTestToolkit.waitForIdle(scene);
        var slow = list.lookupAll(".list-cell").stream().map(cell -> ((ListCell<?>) cell).getGraphic())
                .filter(Objects::nonNull).findFirst().orElseThrow();
        assertEquals(Nodes.getSceneBounds(slow).getMinY(), label(root).localToScene(0, 0).getY(), 0.5);

        outlines.setShowing(false);
        scene.getWindow().hide();
    }

    @FxTest
    public void scansOnceTheRootIsShown() throws Exception {
        var root = new MobileRoot();
        var outlines = SlowPathOutlines.install(root);
        outlines.setShowing(true);
        root.setContent(clipped());
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("clip"), labels(root));

        outlines.setShowing(false);
        scene.getWindow().hide();
    }

    // a full-screen region that rotates forever under a clipped bar
    private Node screen() {
        var spinning = new Region();
        spinning.setBackground(Background.fill(Color.DARKGREEN));
        var turn = new RotateTransition(Duration.seconds(4), spinning);
        turn.setByAngle(360);
        turn.setCycleCount(Animation.INDEFINITE);
        turn.play();
        turning.add(turn);
        var screen = new BorderPane(spinning);
        screen.setTop(clipped());
        return screen;
    }

    private static Region clipped() {
        var region = new Region();
        region.setPrefSize(100, 40);
        region.setBackground(Background.fill(Color.RED));
        region.setClip(new Circle(20, 20, 20));
        return region;
    }

    private final List<Animation> turning = new ArrayList<>();

    // counts the scans by the clip labels each one adds
    private static int[] counted(MobileRoot root) {
        int[] scans = {0};
        ((Parent) root.lookup(".slow-path-outlines")).getChildrenUnmodifiable().addListener((ListChangeListener<Node>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(node -> {
                    if (node instanceof Label label && label.getText().equals("clip")) {
                        scans[0]++;
                    }
                });
            }
        });
        return scans;
    }

    // the label of the single clip
    private static Label label(MobileRoot root) {
        return ((Parent) root.lookup(".slow-path-outlines")).getChildrenUnmodifiable().stream()
                .filter(node -> node instanceof Label label && label.getText().equals("clip"))
                .map(Label.class::cast).findFirst().orElseThrow();
    }

    private static List<String> labels(MobileRoot root) {
        return ((Parent) root.lookup(".slow-path-outlines")).getChildrenUnmodifiable().stream()
                .filter(Label.class::isInstance).map(node -> ((Label) node).getText()).sorted().toList();
    }

}
