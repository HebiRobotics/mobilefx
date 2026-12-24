package us.hebi.mobilefx.maps;

import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The projection converts coordinates back and forth at any zoom, and honors the padding, the bearing, and the
 * antimeridian. The homography of the corners matches the untilted projection and a hand-built perspective.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapProjectionTest {

    @Test
    public void untiltedRoundTripsAtAnyZoom() {
        for (double zoom : new double[]{2, 7.5, 12, 19}) {
            var projection = MapProjection.of(new MapCamera(new LatLng(40.44, -80.0), zoom, 25, 0),
                    400, 800, Insets.EMPTY);
            for (double[] coordinate : new double[][]{{40.44, -80.0}, {40.4401, -79.9998}, {-12.5, 100.25}}) {
                Point2D local = projection.toLocal(coordinate[0], coordinate[1]);
                assertLatLng(coordinate[0], coordinate[1], projection.fromLocal(local.getX(), local.getY()));
            }
            LatLng coordinate = projection.fromLocal(123.5, 456.25);
            assertPoint(123.5, 456.25, projection.toLocal(coordinate.getLatitude(), coordinate.getLongitude()));
        }
    }

    @Test
    public void theTargetLandsOnThePaddedCenter() {
        var projection = MapProjection.of(new MapCamera(new LatLng(40.44, -80.0), 15, 0, 0),
                400, 800, new Insets(100, 20, 0, 60));
        assertPoint(60 + 320 / 2.0, 100 + 700 / 2.0, projection.toLocal(40.44, -80.0));
    }

    @Test
    public void northIsUpAndBearingNinetyPutsEastUp() {
        var camera = new MapCamera(new LatLng(40.44, -80.0), 15, 0, 0);
        var north = MapProjection.of(camera, 400, 800, Insets.EMPTY);
        Point2D above = north.toLocal(40.441, -80.0);
        assertEquals(200, above.getX(), 1e-6);
        assertTrue(above.getY() < 400, "north is up");

        var east = MapProjection.of(camera.withBearing(90), 400, 800, Insets.EMPTY);
        Point2D up = east.toLocal(40.44, -79.999);
        assertTrue(up.getY() < 400, "east is up");
        assertEquals(200, up.getX(), 1e-6);
    }

    @Test
    public void aViewAcrossTheAntimeridianRoundTrips() {
        var projection = MapProjection.of(new MapCamera(new LatLng(10, 179.9), 10, 0, 0), 400, 800, Insets.EMPTY);
        Point2D east = projection.toLocal(10, -179.95);
        assertTrue(east.getX() > 200 && east.getX() < 400, "east of the antimeridian is right of the center");
        assertLatLng(10, -179.95, projection.fromLocal(east.getX(), east.getY()));
        Point2D west = projection.toLocal(10, 179.8);
        assertLatLng(10, 179.8, projection.fromLocal(west.getX(), west.getY()));
    }

    @Test
    public void cornersReproduceTheUntiltedProjection() {
        var untilted = MapProjection.of(new MapCamera(new LatLng(40.44, -80.0), 15, 30, 0),
                400, 800, new Insets(50, 0, 10, 0));
        double[] corners = new double[16];
        double[][] points = {{0, 0}, {400, 0}, {0, 800}, {400, 800}};
        for (int i = 0; i < 4; i++) {
            LatLng coordinate = untilted.fromLocal(points[i][0], points[i][1]);
            corners[4 * i] = points[i][0];
            corners[4 * i + 1] = points[i][1];
            corners[4 * i + 2] = coordinate.getLatitude();
            corners[4 * i + 3] = coordinate.getLongitude();
        }
        var projection = MapProjection.ofCorners(corners);
        for (double[] coordinate : new double[][]{{40.44, -80.0}, {40.4423, -80.0031}, {40.437, -79.996}}) {
            Point2D expected = untilted.toLocal(coordinate[0], coordinate[1]);
            assertPoint(expected.getX(), expected.getY(), projection.toLocal(coordinate[0], coordinate[1]));
        }
    }

    @Test
    public void aTiltedPerspectiveRoundTripsAndEndsAtTheHorizon() {
        double[] corners = new double[16];
        double[][] points = {{0, 0}, {400, 0}, {0, 800}, {400, 800}};
        for (int i = 0; i < 4; i++) {
            LatLng coordinate = perspective(points[i][0], points[i][1]);
            corners[4 * i] = points[i][0];
            corners[4 * i + 1] = points[i][1];
            corners[4 * i + 2] = coordinate.getLatitude();
            corners[4 * i + 3] = coordinate.getLongitude();
        }
        var projection = MapProjection.ofCorners(corners);
        for (int i = 0; i < 4; i++) {
            assertPoint(corners[4 * i], corners[4 * i + 1], projection.toLocal(corners[4 * i + 2], corners[4 * i + 3]));
        }
        for (double[] point : new double[][]{{200, 400}, {37, 712}, {390, -150}}) {
            LatLng expected = perspective(point[0], point[1]);
            LatLng coordinate = projection.fromLocal(point[0], point[1]);
            assertLatLng(expected.getLatitude(), expected.getLongitude(), coordinate);
            assertPoint(point[0], point[1], projection.toLocal(coordinate.getLatitude(), coordinate.getLongitude()));
        }
        assertNull(projection.fromLocal(200, -300), "beyond the horizon");
    }

    @Test
    public void collinearCornersSpanNoArea() {
        assertNull(MapProjection.ofCorners(new double[]{
                0, 0, 40.44, -80.0,
                100, 100, 40.44, -79.99,
                200, 200, 40.44, -79.98,
                300, 300, 40.44, -79.97}));
    }

    /** A camera looking north with its horizon at y = -200, the far edge spanning more map than the near edge */
    private static LatLng perspective(double x, double y) {
        double mx = (-80.0 + 180) / 360 + 0.001 * (x - 200) / (y + 200);
        double my = 0.5 - Math.log(Math.tan(Math.PI / 4 + Math.toRadians(40.44) / 2)) / (2 * Math.PI) - 0.1 / (y + 200);
        return new LatLng(Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * my)))), mx * 360 - 180);
    }

    private static void assertPoint(double x, double y, Point2D actual) {
        assertNotNull(actual);
        assertEquals(x, actual.getX(), 1e-6, "x");
        assertEquals(y, actual.getY(), 1e-6, "y");
    }

    private static void assertLatLng(double latitude, double longitude, LatLng actual) {
        assertNotNull(actual);
        assertEquals(latitude, actual.getLatitude(), 1e-9, "latitude");
        assertEquals(longitude, actual.getLongitude(), 1e-9, "longitude");
    }

}
