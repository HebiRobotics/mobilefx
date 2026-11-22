package us.hebi.mobilefx.maps;

import javafx.geometry.Insets;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.maps.MapView.MapType;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.maps.MapCameraEvent.*;

/**
 * The map's properties start as the platforms' maps do, its values compare by their fields, the platform's camera
 * comes back as the property and then its event, a closed map ignores the camera, and a null camera throws
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public class MapViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void propertiesStartAsThePlatformsMaps() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            assertTrue(map.getStyleClass().contains("native-view"));
            assertTrue(map.isNativeAccessibility(), "screen readers enter the map");
            assertEquals(MapType.STANDARD, map.getMapType());
            assertFalse(map.isShowsUserLocation());
            assertEquals(Insets.EMPTY, map.getMapPadding());
            assertTrue(map.isShowsCompass());
            assertTrue(map.isShowsBuildings());
            assertFalse(map.isShowsTraffic());
            assertTrue(map.isShowsPointsOfInterest());
            assertTrue(map.isScrollGesturesEnabled());
            assertTrue(map.isZoomGesturesEnabled());
            assertTrue(map.isRotateGesturesEnabled());
            assertTrue(map.isTiltGesturesEnabled());
            assertTrue(Double.isNaN(map.getMinZoom()), "the platform's own");
            assertTrue(Double.isNaN(map.getMaxZoom()), "the platform's own");
            assertNull(map.getCameraBounds());
            assertEquals(3, MapType.TERRAIN.ordinal(), "the natives' type");
            map.setMapType(MapType.HYBRID);
            map.setShowsUserLocation(true);
            map.setShowsUserLocation(false);
            assertEquals(MapType.HYBRID, map.getMapType());
            assertFalse(map.isShowsUserLocation());
        });
    }

    @Test
    public void valuesCompareByTheirFields() {
        var office = new LatLng(40.4589, -79.9584);
        assertEquals(office, new LatLng(40.4589, -79.9584));
        assertEquals(office.hashCode(), new LatLng(40.4589, -79.9584).hashCode());
        assertNotEquals(office, new LatLng(-79.9584, 40.4589));
        assertEquals(40.4589, office.getLatitude());
        assertEquals(-79.9584, office.getLongitude());

        var camera = new MapCamera(office, 16.25, 90, 30);
        assertEquals(camera, new MapCamera(new LatLng(40.4589, -79.9584), 16.25, 90, 30));
        assertEquals(camera.hashCode(), new MapCamera(new LatLng(40.4589, -79.9584), 16.25, 90, 30).hashCode());
        assertNotEquals(camera, new MapCamera(office, 16.25, 0, 30));
        assertNotEquals(camera, new MapCamera(office, 16.25, 90, 0));
        assertNotEquals(camera, new MapCamera(office, 17, 90, 30));
        assertSame(office, camera.getTarget());

        var pittsburgh = new LatLngBounds(new LatLng(40.36, -80.10), office);
        assertEquals(pittsburgh, new LatLngBounds(new LatLng(40.36, -80.10), new LatLng(40.4589, -79.9584)));
        assertEquals(pittsburgh.hashCode(),
                new LatLngBounds(new LatLng(40.36, -80.10), new LatLng(40.4589, -79.9584)).hashCode());
        assertNotEquals(pittsburgh, new LatLngBounds(new LatLng(40.36, -80.10), new LatLng(40.5, -79.9584)));
        assertThrows(IllegalArgumentException.class, () -> new LatLngBounds(office, new LatLng(40.36, -80.10)));
        assertEquals("MapCamera [target = LatLng [latitude = 40.4589, longitude = -79.9584], zoom = 16.25, bearing = 90.0,"
                + " tilt = 30.0]", camera.toString());
    }

    @Test
    public void theDesktopShowsTheLastMove() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            assertEquals(new MapCamera(new LatLng(0, 0), 2, 0, 0), map.getCamera());
            var office = new MapCamera(new LatLng(40.4589, -79.9584), 16, 0, 0);
            map.moveCamera(office);
            assertEquals(office, map.getCamera());
            var tilted = new MapCamera(new LatLng(40.4415, -80.0086), 12, 90, 30);
            map.animateCamera(tilted, Duration.seconds(1));
            assertEquals(tilted, map.getCamera());
        });
    }

    @Test
    public void thePlatformsCameraComesBeforeItsEvent() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var events = new ArrayList<String>();
            map.addEventHandler(ANY, event -> {
                assertSame(map.getCamera(), event.getCamera(), "the property first");
                events.add(event.getEventType() + " " + event.isGesture() + " " + event.getCamera().getZoom());
            });
            var handled = new ArrayList<String>();
            map.setOnCameraMoveStarted(event -> handled.add("started"));
            map.setOnCameraMove(event -> handled.add("move"));
            map.setOnCameraIdle(event -> handled.add("idle"));

            map.cameraChanged(0, 40.4589, -79.9584, 15, 0, 0, true);
            map.cameraChanged(1, 40.4589, -79.9584, 15.5, 0, 0, true);
            map.cameraChanged(1, 40.4589, -79.9584, 16, 0, 0, false);
            map.cameraChanged(2, 40.4589, -79.9584, 16, 45, 30, true);
            map.cameraChanged(0, 40.4589, -79.9584, 16, 45, 30, false);
            assertEquals(new MapCamera(new LatLng(40.4589, -79.9584), 16, 45, 30), map.getCamera());
            assertEquals(List.of("CAMERA_MOVE_STARTED true 15.0", "CAMERA_MOVE false 15.5",
                    "CAMERA_MOVE false 16.0", "CAMERA_IDLE false 16.0", "CAMERA_MOVE_STARTED false 16.0"), events);
            assertEquals(List.of("started", "move", "move", "idle", "started"), handled);

            map.setOnCameraMove(null);
            map.cameraChanged(1, 0, 0, 3, 0, 0, false);
            assertEquals(5, handled.size(), "the handler went with its property");
            assertNull(map.getOnCameraMove());
        });
    }

    @Test
    public void aClosedMapGetsNoCamera() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var events = new ArrayList<MapCameraEvent>();
            map.addEventHandler(ANY, events::add);
            map.close();
            map.cameraChanged(0, 40.4589, -79.9584, 15, 0, 0, true);
            map.moveCamera(new MapCamera(new LatLng(40.4415, -80.0086), 12, 0, 0));
            assertEquals(new MapCamera(new LatLng(0, 0), 2, 0, 0), map.getCamera());
            assertTrue(events.isEmpty());
        });
    }

    @Test
    public void thePlatformsPressesReachTheHandlersUntilTheClose() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var handled = new ArrayList<String>();
            map.setOnMapClicked(event -> handled.add(event.getEventType() + " " + event.getLatLng()));
            map.setOnMapLongPressed(event -> handled.add(event.getEventType() + " " + event.getLatLng()));

            map.pressed(0, 40.4589, -79.9584);
            map.pressed(1, 40.4415, -80.0086);
            assertEquals(List.of("MAP_CLICKED " + new LatLng(40.4589, -79.9584),
                    "MAP_LONG_PRESSED " + new LatLng(40.4415, -80.0086)), handled);

            map.close();
            map.pressed(0, 40.4589, -79.9584);
            map.pressed(1, 40.4415, -80.0086);
            assertEquals(2, handled.size(), "nothing once closed");
        });
    }

    @Test
    public void aClosedMapIgnoresTheCamera() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            map.close();
            assertTrue(map.isClosed());
            assertEquals(0, map.getNativeId());
            var camera = new MapCamera(new LatLng(40.4415, -80.0086), 12, 0, 0);
            assertDoesNotThrow(() -> map.moveCamera(camera));
            assertDoesNotThrow(() -> map.animateCamera(camera, Duration.seconds(1)));
            assertDoesNotThrow(() -> map.setMapType(MapType.SATELLITE));
        });
    }

    @Test
    public void aNullCameraThrows() {
        FxTester.runAndWait(() -> {
            var map = new MapView();
            var camera = new MapCamera(new LatLng(40.4415, -80.0086), 12, 0, 0);
            assertThrows(NullPointerException.class, () -> map.moveCamera(null));
            assertThrows(NullPointerException.class, () -> map.animateCamera(null, Duration.seconds(1)));
            assertThrows(NullPointerException.class, () -> map.animateCamera(camera, null));
            map.close();
            assertThrows(NullPointerException.class, () -> map.moveCamera(null), "closed too");
        });
    }

}
