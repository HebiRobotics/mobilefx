package us.hebi.mobilefx.maps;

import javafx.geometry.Point2D;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The answers of the platform complete the queries of the map. A query fails without a map, on a closed map, and if the
 * map closes before the answer. The visible region compares by its corners.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapQueryTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void thePlatformsAnswersCompleteTheQueries() {
        var map = new MapView();
        var region = new CompletableFuture<VisibleRegion>();
        var point = new CompletableFuture<Point2D>();
        var coordinate = new CompletableFuture<LatLng>();
        long regionRequest = map.registerQuery(region, MapView::toVisibleRegion);
        long pointRequest = map.registerQuery(point, MapView::toPoint);
        long coordinateRequest = map.registerQuery(coordinate, MapView::toLatLng);

        map.completeQuery(pointRequest, new double[]{120.5, 300.25});
        map.completeQuery(regionRequest, new double[]{40.44, -80.01, 40.44, -79.95, 40.46, -80.01, 40.46, -79.95});
        map.completeQuery(coordinateRequest + 1, new double[]{0, 0});
        assertFalse(coordinate.isDone(), "an unknown request answers nothing");
        map.completeQuery(coordinateRequest, null);

        assertEquals(new Point2D(120.5, 300.25), point.join());
        assertEquals(new VisibleRegion(new LatLng(40.44, -80.01), new LatLng(40.44, -79.95),
                new LatLng(40.46, -80.01), new LatLng(40.46, -79.95)), region.join());
        assertFailed(coordinate, "the map has no answer");
        map.completeQuery(pointRequest, new double[]{0, 0});
        assertEquals(new Point2D(120.5, 300.25), point.join(), "each request answers once");
    }

    @FxTest
    public void queriesFailWithoutAMapAndOnceClosed() {
        var map = new MapView();
        var office = new LatLng(40.4589, -79.9584);
        assertFailed(map.queryVisibleRegion(), "no map on the desktop");
        assertFailed(map.queryPoint(office), "no map on the desktop");
        assertFailed(map.queryCoordinate(new Point2D(10, 20)), "no map on the desktop");
        assertFailed(map.snapshot(), "no map on the desktop");
        assertThrows(NullPointerException.class, () -> map.queryPoint(null));
        assertThrows(NullPointerException.class, () -> map.queryCoordinate(null));

        map.close();
        assertFailed(map.queryVisibleRegion(), "the map is closed");
        assertFailed(map.queryPoint(office), "the map is closed");
        assertFailed(map.queryCoordinate(new Point2D(10, 20)), "the map is closed");
        assertFailed(map.snapshot(), "the map is closed");
    }

    @FxTest
    public void closingFailsThePendingQueries() {
        var map = new MapView();
        var region = new CompletableFuture<VisibleRegion>();
        long request = map.registerQuery(region, MapView::toVisibleRegion);
        map.close();
        assertFailed(region, "the map is closed");
        map.completeQuery(request, new double[]{0, 0, 0, 0, 0, 0, 0, 0});
        assertFailed(region, "the map is closed");
        assertDoesNotThrow(map::close, "once");
    }

    @Test
    public void theVisibleRegionComparesByItsCorners() {
        var nearLeft = new LatLng(40.44, -80.01);
        var nearRight = new LatLng(40.44, -79.95);
        var farLeft = new LatLng(40.46, -80.01);
        var farRight = new LatLng(40.46, -79.95);
        var region = new VisibleRegion(nearLeft, nearRight, farLeft, farRight);
        assertEquals(region, new VisibleRegion(new LatLng(40.44, -80.01), new LatLng(40.44, -79.95),
                new LatLng(40.46, -80.01), new LatLng(40.46, -79.95)));
        assertEquals(region.hashCode(), new VisibleRegion(nearLeft, nearRight, farLeft, farRight).hashCode());
        assertNotEquals(region, new VisibleRegion(nearRight, nearLeft, farLeft, farRight));
        assertNotEquals(region, new VisibleRegion(nearLeft, nearRight, farRight, farLeft));
        assertSame(nearLeft, region.getNearLeft());
        assertSame(nearRight, region.getNearRight());
        assertSame(farLeft, region.getFarLeft());
        assertSame(farRight, region.getFarRight());
        assertThrows(NullPointerException.class, () -> new VisibleRegion(nearLeft, null, farLeft, farRight));
    }

    private static void assertFailed(CompletableFuture<?> future, String message) {
        var failure = assertThrows(CompletionException.class, future::join);
        assertInstanceOf(IllegalStateException.class, failure.getCause());
        assertEquals(message, failure.getCause().getMessage());
    }

}
