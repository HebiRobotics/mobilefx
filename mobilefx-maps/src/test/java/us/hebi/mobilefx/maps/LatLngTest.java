package us.hebi.mobilefx.maps;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Out-of-range values clamp and wrap as Google's LatLng, NaN throws in LatLng and MapCamera
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class LatLngTest {

    @Test
    public void clampsLatitudeAndWrapsLongitude() {
        assertEquals(new LatLng(90, -80), new LatLng(91, -80));
        assertEquals(new LatLng(-90, -80), new LatLng(-200, -80));
        assertEquals(new LatLng(40, -180), new LatLng(40, 180));
        assertEquals(new LatLng(40, -170), new LatLng(40, 190));
        assertEquals(new LatLng(40, 170), new LatLng(40, -190));
        assertEquals(new LatLng(40, -80), new LatLng(40, 280 + 720));
        assertEquals(new LatLng(40.44, -80.0), new LatLng(40.44, -80.0));
    }

    @Test
    public void refusesNaN() {
        assertThrows(IllegalArgumentException.class, () -> new LatLng(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new LatLng(0, Double.NaN));
        var target = new LatLng(0, 0);
        assertThrows(IllegalArgumentException.class, () -> new MapCamera(target, Double.NaN, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new MapCamera(target, 2, Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new MapCamera(target, 2, 0, Double.NaN));
    }

}
