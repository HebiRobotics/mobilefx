package us.hebi.mobilefx.maps;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Shapes start as black outlines without a fill, get an id per map that their removal drops, are on one map at a time,
 * refuse null points where they are added, and stay in the list of a closed map
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapShapeTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void shapesStartAsBlackOutlinesWithoutAFill() {
        var line = new MapPolyline();
        assertEquals(Color.BLACK, line.getStroke());
        assertEquals(4, line.getStrokeWidth());
        assertTrue(line.getPoints().isEmpty());

        var polygon = new MapPolygon();
        assertEquals(Color.TRANSPARENT, polygon.getFill());
        assertTrue(polygon.getPoints().isEmpty());
        assertTrue(polygon.getHoles().isEmpty());

        var circle = new MapCircle(OFFICE, 250);
        assertEquals(OFFICE, circle.getCenter());
        assertEquals(250, circle.getRadius());
        assertEquals(Color.TRANSPARENT, circle.getFill());
        assertEquals(Color.BLACK, circle.getStroke());
        assertThrows(NullPointerException.class, () -> new MapCircle(null, 250));
    }

    @Test
    public void nullPointsThrowWhereTheyAreAdded() {
        var line = new MapPolyline();
        assertThrows(NullPointerException.class, () -> line.getPoints().add(null));
        assertThrows(NullPointerException.class, () -> line.getPoints().setAll(OFFICE, null));
        assertTrue(line.getPoints().isEmpty());
        line.getPoints().add(OFFICE);
        assertThrows(NullPointerException.class, () -> line.getPoints().set(0, null));
        assertThrows(NullPointerException.class, () -> line.getPoints().addAll(OFFICE, null));
        assertThrows(NullPointerException.class, () -> line.getPoints().setAll(OFFICE, null));
        assertEquals(List.of(OFFICE), line.getPoints());

        var polygon = new MapPolygon();
        assertThrows(NullPointerException.class, () -> polygon.getPoints().add(null));
        assertThrows(NullPointerException.class, () -> polygon.getHoles().add(null));
        assertThrows(NullPointerException.class, () -> polygon.getHoles().add(Arrays.asList(OFFICE, null)));
        assertTrue(polygon.getHoles().isEmpty());
    }

    @Test
    public void shapesGetAnIdPerMapUntilTheyLeave() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var line = new MapPolyline();
            var polygon = new MapPolygon();
            map.getShapes().addAll(line, polygon);
            assertSame(map, line.map);
            assertEquals(1, line.id);
            assertEquals(2, polygon.id);

            var circle = new MapCircle(STADIUM, 100);
            map.getShapes().set(0, circle);
            assertNull(line.map, "replaced");
            assertEquals(0, line.id);
            assertEquals(3, circle.id);

            map.getShapes().add(0, line);
            assertEquals(4, line.id, "a new id for the platform's new shape");
            map.getShapes().remove(polygon);
            assertNull(polygon.map);
            assertEquals(0, polygon.id);
            assertEquals(List.of(line, circle), map.getShapes(), "in drawing order");

            map.getShapes().set(1, circle);
            assertEquals(3, circle.id, "set to itself keeps the shape");
        });
    }

    @Test
    public void aShapeIsOnOneMapAtATime() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var other = new MapView();
            var line = new MapPolyline();
            map.getShapes().add(line);
            assertThrows(IllegalArgumentException.class, () -> other.getShapes().add(line));
            assertThrows(IllegalArgumentException.class, () -> map.getShapes().add(line), "twice on one map");
            assertThrows(NullPointerException.class, () -> map.getShapes().add(null));
            var circle = new MapCircle(STADIUM, 100);
            other.getShapes().add(circle);
            assertThrows(IllegalArgumentException.class, () -> map.getShapes().set(0, circle));
            assertEquals(List.of(line), map.getShapes(), "nothing changed");
            assertEquals(List.of(circle), other.getShapes());
            assertSame(map, line.map);

            map.getShapes().clear();
            other.getShapes().add(line);
            assertSame(other, line.map);
        });
    }

    @Test
    public void closingKeepsTheShapes() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var polygon = new MapPolygon();
            polygon.getPoints().addAll(OFFICE, STADIUM, new LatLng(40.45, -80.0));
            map.getShapes().add(polygon);
            map.close();
            assertEquals(List.of(polygon), map.getShapes(), "the list stays");
            polygon.getHoles().add(List.of(OFFICE, STADIUM, OFFICE));
            polygon.setFill(Color.ORANGE);
            map.getShapes().remove(polygon);
            assertNull(polygon.map);
        });
    }

    @Test
    public void negativeAndNonFiniteSizesAreSentAsZero() {
        assertEquals(0, MapView.size(-1));
        assertEquals(0, MapView.size(Double.NaN));
        assertEquals(0, MapView.size(Double.POSITIVE_INFINITY));
        assertEquals(250, MapView.size(250));
    }

    private static final LatLng OFFICE = new LatLng(40.4589, -79.9584);
    private static final LatLng STADIUM = new LatLng(40.4468, -80.0158);

}
