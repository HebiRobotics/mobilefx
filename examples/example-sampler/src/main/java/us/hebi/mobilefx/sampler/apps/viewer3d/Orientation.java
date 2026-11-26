package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.geometry.Point3D;

/**
 * A rotation as a unit quaternion, w first, so that the 3D tilt can follow the phone in any pose
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
final class Orientation {

    Orientation(double w, double x, double y, double z) {
        double norm = Math.sqrt(w * w + x * x + y * y + z * z);
        this.w = w / norm;
        this.x = x / norm;
        this.y = y / norm;
        this.z = z / norm;
    }

    /** By the degrees about the axis of unit length, in the sense of JavaFX's Rotate */
    static Orientation about(double degrees, double axisX, double axisY, double axisZ) {
        double half = Math.toRadians(degrees) / 2;
        double sin = Math.sin(half);
        return new Orientation(Math.cos(half), axisX * sin, axisY * sin, axisZ * sin);
    }

    /** This one after the other: the other's rotation first, then this one's */
    Orientation times(Orientation o) {
        return new Orientation(
                w * o.w - x * o.x - y * o.y - z * o.z,
                w * o.x + x * o.w + y * o.z - z * o.y,
                w * o.y - x * o.z + y * o.w + z * o.x,
                w * o.z + x * o.y - y * o.x + z * o.w);
    }

    Orientation inverse() {
        return new Orientation(w, -x, -y, -z);
    }

    Point3D apply(double vx, double vy, double vz) {
        // v + w t + q x t with t = 2 q x v
        double tx = 2 * (y * vz - z * vy);
        double ty = 2 * (z * vx - x * vz);
        double tz = 2 * (x * vy - y * vx);
        return new Point3D(vx + w * tx + y * tz - z * ty, vy + w * ty + z * tx - x * tz, vz + w * tz + x * ty - y * tx);
    }

    /** The fraction of the way to the target on the shorter way around, q and -q being the same rotation */
    Orientation toward(Orientation target, double fraction) {
        double dot = w * target.w + x * target.x + y * target.y + z * target.z;
        double sign = dot < 0 ? -1 : 1;
        dot = Math.abs(dot);
        double from = 1 - fraction;
        double to = fraction;
        if (dot < NEARLY_PARALLEL) {
            double angle = Math.acos(dot);
            from = Math.sin(from * angle) / Math.sin(angle);
            to = Math.sin(to * angle) / Math.sin(angle);
        }
        to *= sign;
        return new Orientation(from * w + to * target.w, from * x + to * target.x, from * y + to * target.y, from * z + to * target.z);
    }

    /** [deg] the angle of the rotation from this one to the other */
    double degreesTo(Orientation o) {
        double dot = Math.min(1, Math.abs(w * o.w + x * o.x + y * o.y + z * o.z));
        return Math.toDegrees(2 * Math.acos(dot));
    }

    // [1] the cosine of half the angle below which the two are interpolated in a straight line
    private static final double NEARLY_PARALLEL = 0.9995;

    private final double w;
    private final double x;
    private final double y;
    private final double z;

}
