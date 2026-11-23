package us.hebi.mobilefx.maps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Each wither changes its one value and leaves the camera as it was
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapCameraTest {

    @Test
    public void eachWitherChangesOneValue() {
        var camera = new MapCamera(new LatLng(40.44, -80.0), 15, 30, 45);
        assertEquals(new MapCamera(new LatLng(1, 2), 15, 30, 45), camera.withTarget(new LatLng(1, 2)));
        assertEquals(new MapCamera(new LatLng(40.44, -80.0), 3, 30, 45), camera.withZoom(3));
        assertEquals(new MapCamera(new LatLng(40.44, -80.0), 15, 90, 45), camera.withBearing(90));
        assertEquals(new MapCamera(new LatLng(40.44, -80.0), 15, 30, 0), camera.withTilt(0));
        assertEquals(new MapCamera(new LatLng(40.44, -80.0), 15, 30, 45), camera);
    }

}
