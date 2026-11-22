package us.hebi.mobilefx.maps;

import java.util.Objects;

/**
 * LatLng as Google's LatLng and MapKit's CLLocationCoordinate2D: a point on the map in degrees, north and east
 * positive.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public final class LatLng {

    public LatLng(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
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
