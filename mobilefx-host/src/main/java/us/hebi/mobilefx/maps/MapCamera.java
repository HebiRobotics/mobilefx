package us.hebi.mobilefx.maps;

import java.util.Objects;

/**
 * The map's camera, as Google's CameraPosition: the point at the map's center, Google's zoom level, where 0 shows the
 * world in 256 points and each level doubles it, the bearing clockwise from north [deg], and the tilt from straight
 * down [deg]. NaN and infinity are refused.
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

    /** The point at the map's center */
    public LatLng getTarget() {
        return target;
    }

    /** Google's zoom level, 0 for the world in 256 points, twice as large per level */
    public double getZoom() {
        return zoom;
    }

    /** The direction up on the map, clockwise from north [deg] */
    public double getBearing() {
        return bearing;
    }

    /** The view's angle from straight down [deg] */
    public double getTilt() {
        return tilt;
    }

    /** This camera on another point */
    public MapCamera withTarget(LatLng target) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    /** This camera at another zoom level */
    public MapCamera withZoom(double zoom) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    /** This camera turned to another bearing */
    public MapCamera withBearing(double bearing) {
        return new MapCamera(target, zoom, bearing, tilt);
    }

    /** This camera at another tilt */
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
