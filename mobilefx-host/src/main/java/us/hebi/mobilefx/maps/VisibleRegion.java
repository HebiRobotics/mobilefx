package us.hebi.mobilefx.maps;

import java.util.Objects;

/**
 * VisibleRegion as Google's VisibleRegion: the points of the map in the four corners of the view's area inside the
 * map padding, a trapezoid once the map is tilted. Near is the area's bottom edge, far its top.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class VisibleRegion {

    public VisibleRegion(LatLng nearLeft, LatLng nearRight, LatLng farLeft, LatLng farRight) {
        this.nearLeft = Objects.requireNonNull(nearLeft, "nearLeft");
        this.nearRight = Objects.requireNonNull(nearRight, "nearRight");
        this.farLeft = Objects.requireNonNull(farLeft, "farLeft");
        this.farRight = Objects.requireNonNull(farRight, "farRight");
    }

    /** The point in the padded area's bottom left corner */
    public LatLng getNearLeft() {
        return nearLeft;
    }

    /** The point in the padded area's bottom right corner */
    public LatLng getNearRight() {
        return nearRight;
    }

    /** The point in the padded area's top left corner */
    public LatLng getFarLeft() {
        return farLeft;
    }

    /** The point in the padded area's top right corner */
    public LatLng getFarRight() {
        return farRight;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof VisibleRegion other
                && nearLeft.equals(other.nearLeft)
                && nearRight.equals(other.nearRight)
                && farLeft.equals(other.farLeft)
                && farRight.equals(other.farRight);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nearLeft, nearRight, farLeft, farRight);
    }

    @Override
    public String toString() {
        return "VisibleRegion [nearLeft = " + nearLeft + ", nearRight = " + nearRight + ", farLeft = " + farLeft
                + ", farRight = " + farRight + "]";
    }

    private final LatLng nearLeft;
    private final LatLng nearRight;
    private final LatLng farLeft;
    private final LatLng farRight;

}
