package us.hebi.mobilefx.maps;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Shapes on a map get their stroke, width, and fill from CSS on each pulse. The stylesheet of the map uses the primary
 * color of the theme. The classes, ids, and inline styles of the app override it, and the setters override both.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapShapeStyleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void theStylesheetFollowsThePrimaryColorUntilTheAppSetsOne() {
        var map = new MapView();
        var scene = newScene(map);
        var line = new MapPolyline();
        var circle = new MapCircle(OFFICE, 250);
        map.getShapes().addAll(line, circle);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(LIGHT, line.getStroke(), "styled without points");
        assertEquals(4, line.getStrokeWidth());
        assertEquals(LIGHT, circle.getStroke());
        assertEquals(Color.web("#6750a440"), circle.getFill(), "the theme's map fill");

        line.setStroke(Color.ORANGE);
        line.setStrokeWidth(2);
        scene.getRoot().setStyle("-color-primary: #d0bcff;");
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(DARK, circle.getStroke(), "a new primary color restyles");
        assertEquals(Color.ORANGE, line.getStroke(), "the setter wins");
        assertEquals(2, line.getStrokeWidth());
    }

    @FxTest
    public void classesIdsAndInlineStylesApply() {
        var map = new MapView();
        var scene = newScene(map);
        var polygon = new MapPolygon();
        polygon.getStyleClass().add("route");
        polygon.setId("home");
        var circle = new MapCircle(OFFICE, 250);
        circle.setStyle("-map-fill: -color-primary;");
        map.getShapes().addAll(polygon, circle);
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(Color.RED, polygon.getStroke());
        assertEquals(6, polygon.getStrokeWidth());
        assertEquals(Color.web("#0000ff40"), polygon.getFill());
        assertEquals(LIGHT, circle.getFill());

        polygon.getStyleClass().remove("route");
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(LIGHT, polygon.getStroke(), "back to the map's stylesheet");
        assertEquals(4, polygon.getStrokeWidth());
    }

    @FxTest
    public void theStyleNodeLeavesWithTheShape() {
        var map = new MapView();
        var scene = newScene(map);
        var line = new MapPolyline();
        map.getShapes().add(line);
        assertTrue(map.getChildrenUnmodifiable().contains(line.styleNode));
        assertFalse(line.styleNode.isVisible());
        assertSame(map, line.getStyleableParent());

        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(LIGHT, line.getStroke());

        map.getShapes().set(0, new MapCircle(OFFICE, 250));
        assertFalse(map.getChildrenUnmodifiable().contains(line.styleNode));
        assertNull(line.getStyleableParent());
        scene.getRoot().setStyle("-color-primary: #d0bcff;");
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(LIGHT, line.getStroke(), "off the map, no longer styled");
    }

    private static Scene newScene(MapView map) {
        var scene = new Scene(new StackPane(map), 400, 400);
        scene.getStylesheets().add(MapShapeStyleTest.class.getResource("map-shape-style.css").toExternalForm());
        return scene;
    }

    private static final LatLng OFFICE = new LatLng(40.4589, -79.9584);
    private static final Color LIGHT = Color.web("#6750a4");
    private static final Color DARK = Color.web("#d0bcff");

}
