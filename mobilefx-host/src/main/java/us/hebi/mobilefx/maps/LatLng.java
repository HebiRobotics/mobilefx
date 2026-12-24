package us.hebi.mobilefx.maps;

import java.util.Objects;

/**
 * A point on the map with a latitude and a longitude in degrees. North and east are positive. The latitude is clamped
 * to -90 to 90, and the longitude is wrapped to -180 to 180. NaN and infinity throw an IllegalArgumentException.
 * <p>
 * Similar to LatLng in Google Maps and CLLocationCoordinate2D in MapKit.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public final class LatLng {

    public LatLng(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
            throw new IllegalArgumentException("not finite: " + latitude + ", " + longitude);
        }
        this.latitude = Math.max(-90, Math.min(90, latitude));
        boolean inRange = longitude >= -180 && longitude < 180;
        this.longitude = inRange ? longitude : ((longitude - 180) % 360 + 360) % 360 - 180;
    }

    /** The latitude [deg] */
    public double getLatitude() {
        return latitude;
    }

    /** The longitude [deg] */
    public double getLongitude() {
        return longitude;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof LatLng other
                && Double.compare(latitude, other.latitude) == 0
                && Double.compare(longitude, other.longitude) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(latitude, longitude);
    }

    @Override
    public String toString() {
        return "LatLng [latitude = " + latitude + ", longitude = " + longitude + "]";
    }

    private final double latitude;
    private final double longitude;

}
