package us.hebi.mobilefx.maps;

import javafx.geometry.Insets;
import javafx.geometry.Point2D;

/**
 * Converts coordinates to the points of a view [local px] and back, using Web Mercator on a flat map.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
final class MapProjection {

    /**
     * Without a tilt: the target is at the center of the area inside the padding, and the map is turned by the bearing
     */
    static MapProjection of(MapCamera camera, double width, double height, Insets padding) {
        double centerX = padding.getLeft() + (width - padding.getLeft() - padding.getRight()) / 2;
        double centerY = padding.getTop() + (height - padding.getTop() - padding.getBottom()) / 2;
        double bearing = Math.toRadians(camera.getBearing());
        double cos = Math.cos(bearing);
        double sin = Math.sin(bearing);
        double[] forward = {cos, sin, centerX, -sin, cos, centerY, 0, 0, 1};
        LatLng target = camera.getTarget();
        return new MapProjection(target.getLongitude(),
                computeMercatorX(target.getLongitude()), computeMercatorY(target.getLatitude()),
                256 * Math.pow(2, camera.getZoom()), forward, invert(forward));
    }

    /**
     * For any tilt on a flat map: uses the homography through four corners. Each corner has x [local px], y [local px],
     * latitude, and longitude. Returns null if the corners do not span an area.
     */
    static MapProjection ofCorners(double[] corners) {
        double referenceLongitude = corners[3];
        double[] mx = new double[4];
        double[] my = new double[4];
        double centroidX = 0, centroidY = 0;
        for (int i = 0; i < 4; i++) {
            mx[i] = computeMercatorX(unwrap(corners[4 * i + 3], referenceLongitude));
            my[i] = computeMercatorY(corners[4 * i + 2]);
            centroidX += mx[i] / 4;
            centroidY += my[i] / 4;
        }
        double extent = 0;
        for (int i = 0; i < 4; i++) {
            extent = Math.max(extent, Math.max(Math.abs(mx[i] - centroidX), Math.abs(my[i] - centroidY)));
        }
        if (!(extent > 0)) {
            return null;
        }
        double scale = 0.5 / extent;

        // h11 u + h12 v + h13 - h31 u x - h32 v x = x, likewise for y, with h33 = 1
        double[][] system = new double[8][9];
        for (int i = 0; i < 4; i++) {
            double u = (mx[i] - centroidX) * scale;
            double v = (my[i] - centroidY) * scale;
            double x = corners[4 * i];
            double y = corners[4 * i + 1];
            system[2 * i] = new double[]{u, v, 1, 0, 0, 0, -u * x, -v * x, x};
            system[2 * i + 1] = new double[]{0, 0, 0, u, v, 1, -u * y, -v * y, y};
        }
        double[] solution = solve(system);
        if (solution == null) {
            return null;
        }
        double[] forward = new double[9];
        System.arraycopy(solution, 0, forward, 0, 8);
        forward[8] = 1;
        double[] inverse = invert(forward);
        return inverse == null ? null
                : new MapProjection(referenceLongitude, centroidX, centroidY, scale, forward, inverse);
    }

    /** Returns null if the coordinate is behind the camera */
    Point2D toLocal(double latitude, double longitude) {
        double u = (computeMercatorX(unwrap(longitude, referenceLongitude)) - referenceX) * scale;
        double v = (computeMercatorY(latitude) - referenceY) * scale;
        double w = forward[6] * u + forward[7] * v + forward[8];
        if (!(w > 0)) {
            return null;
        }
        return new Point2D((forward[0] * u + forward[1] * v + forward[2]) / w,
                (forward[3] * u + forward[4] * v + forward[5]) / w);
    }

    /** Returns null if the point is beyond the horizon or beyond the top and bottom edges of the world */
    LatLng fromLocal(double x, double y) {
        double w = inverse[6] * x + inverse[7] * y + inverse[8];
        if (!(w > 0)) {
            return null;
        }
        double mx = referenceX + (inverse[0] * x + inverse[1] * y + inverse[2]) / w / scale;
        double my = referenceY + (inverse[3] * x + inverse[4] * y + inverse[5]) / w / scale;
        if (!(my >= 0 && my <= 1)) {
            return null;
        }
        double latitude = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * my))));
        double longitude = mx * 360 - 180;
        return new LatLng(latitude, longitude - 360 * Math.floor((longitude + 180) / 360));
    }

    private MapProjection(double referenceLongitude, double referenceX, double referenceY, double scale,
                          double[] forward, double[] inverse) {
        this.referenceLongitude = referenceLongitude;
        this.referenceX = referenceX;
        this.referenceY = referenceY;
        this.scale = scale;
        this.forward = forward;
        this.inverse = inverse;
    }

    private static double computeMercatorX(double longitude) {
        return (longitude + 180) / 360;
    }

    private static double computeMercatorY(double latitude) {
        double clamped = Math.toRadians(Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, latitude)));
        return 0.5 - Math.log(Math.tan(Math.PI / 4 + clamped / 2)) / (2 * Math.PI);
    }

    /** The longitude in the 360 deg window nearest the reference */
    private static double unwrap(double longitude, double reference) {
        return longitude + 360 * Math.rint((reference - longitude) / 360);
    }

    /** Gaussian elimination with partial pivoting on an augmented n x (n + 1) system. Null when singular. */
    private static double[] solve(double[][] system) {
        int n = system.length;
        double largest = 0;
        for (double[] row : system) {
            for (int col = 0; col < n; col++) {
                largest = Math.max(largest, Math.abs(row[col]));
            }
        }
        for (int col = 0; col < n; col++) {
            int pivot = col;
            for (int row = col + 1; row < n; row++) {
                if (Math.abs(system[row][col]) > Math.abs(system[pivot][col])) {
                    pivot = row;
                }
            }
            if (!(Math.abs(system[pivot][col]) > 1e-12 * largest)) {
                return null;
            }
            double[] swap = system[col];
            system[col] = system[pivot];
            system[pivot] = swap;
            for (int row = col + 1; row < n; row++) {
                double factor = system[row][col] / system[col][col];
                for (int k = col; k <= n; k++) {
                    system[row][k] -= factor * system[col][k];
                }
            }
        }
        double[] solution = new double[n];
        for (int row = n - 1; row >= 0; row--) {
            double sum = system[row][n];
            for (int k = row + 1; k < n; k++) {
                sum -= system[row][k] * solution[k];
            }
            solution[row] = sum / system[row][row];
        }
        return solution;
    }

    /** The inverse of a row-major 3x3 matrix. Null when singular. */
    private static double[] invert(double[] m) {
        double[] adjugate = {
                m[4] * m[8] - m[5] * m[7], m[2] * m[7] - m[1] * m[8], m[1] * m[5] - m[2] * m[4],
                m[5] * m[6] - m[3] * m[8], m[0] * m[8] - m[2] * m[6], m[2] * m[3] - m[0] * m[5],
                m[3] * m[7] - m[4] * m[6], m[1] * m[6] - m[0] * m[7], m[0] * m[4] - m[1] * m[3]};
        double determinant = m[0] * adjugate[0] + m[1] * adjugate[3] + m[2] * adjugate[6];
        if (determinant == 0 || !Double.isFinite(determinant)) {
            return null;
        }
        for (int i = 0; i < 9; i++) {
            adjugate[i] /= determinant;
        }
        return adjugate;
    }

    private static final double MAX_LATITUDE = 85.05112878;

    private final double referenceLongitude;
    private final double referenceX;
    private final double referenceY;
    private final double scale;
    private final double[] forward;
    private final double[] inverse;

}
