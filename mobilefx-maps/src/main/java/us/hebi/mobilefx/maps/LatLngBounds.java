package us.hebi.mobilefx.maps;

import java.util.Objects;

/**
 * LatLngBounds as Google's LatLngBounds: the area between a southwest and a northeast corner, across the 180th
 * meridian where the northeast's longitude is the smaller.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class LatLngBounds {

    public LatLngBounds(LatLng southwest, LatLng northeast) {
        this.southwest = Objects.requireNonNull(southwest, "southwest");
        this.northeast = Objects.requireNonNull(northeast, "northeast");
        if (southwest.getLatitude() > northeast.getLatitude()) {
            throw new IllegalArgumentException("southwest is north of northeast: " + this);
        }
    }

    /** The corner of the smallest latitude and the western longitude */
    public LatLng getSouthwest() {
        return southwest;
    }

    /** The corner of the largest latitude and the eastern longitude */
    public LatLng getNortheast() {
        return northeast;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof LatLngBounds other
                && southwest.equals(other.southwest)
                && northeast.equals(other.northeast);
    }

    @Override
    public int hashCode() {
        return Objects.hash(southwest, northeast);
    }

    @Override
    public String toString() {
        return "LatLngBounds [southwest = " + southwest + ", northeast = " + northeast + "]";
    }

    private final LatLng southwest;
    private final LatLng northeast;

}
