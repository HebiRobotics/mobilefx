package us.hebi.mobilefx.maps;

import java.util.Objects;

/**
 * The camera of a map, which consists of the target at the center, the zoom level, the bearing, and the tilt. NaN and
 * infinity throw an IllegalArgumentException.
 * <p>
 * Similar to CameraPosition in Google Maps.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public final class MapCamera {

    public MapCamera(LatLng target, double zoom, double bearing, double tilt) {
        this.target = Objects.requireNonNull(target, "target");
        if (!Double.isFinite(zoom) || !Double.isFinite(bearing) || !Double.isFinite(tilt)) {
            throw new IllegalArgumentException(
                    "not finite: zoom " + zoom + ", bearing " + bearing + ", tilt " + tilt);
        }
        this.zoom = zoom;
        this.bearing = bearing;
        this.tilt = tilt;
    }

    /** The point at the center of the map. With a map padding it is at the center of the remaining area. */
    public LatLng getTarget() {
        return target;
    }

    /** The zoom level as in Google Maps. Level 0 shows the world in 256 points, and each level doubles the size. */
    public double getZoom() {
        return zoom;
    }

    /** The direction that is up on the map, clockwise from north [deg] */
    public double getBearing() {
        return bearing;
    }

    /** The viewing angle, measured from straight down [deg] */
    public double getTilt() {
        return tilt;
    }

    /** Returns a copy of this camera with a different target */
    public MapCamera withTarget(LatLng target) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    /** Returns a copy of this camera with a different zoom level */
    public MapCamera withZoom(double zoom) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    /** Returns a copy of this camera with a different bearing */
    public MapCamera withBearing(double bearing) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    /** Returns a copy of this camera with a different tilt */
    public MapCamera withTilt(double tilt) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof MapCamera other
                && target.equals(other.target)
                && Double.compare(zoom, other.zoom) == 0
                && Double.compare(bearing, other.bearing) == 0
                && Double.compare(tilt, other.tilt) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(target, zoom, bearing, tilt);
    }

    @Override
    public String toString() {
        return "MapCamera [target = " + target + ", zoom = " + zoom + ", bearing = " + bearing + ", tilt = " + tilt + "]";
    }

    private final LatLng target;
    private final double zoom;
    private final double bearing;
    private final double tilt;

}
