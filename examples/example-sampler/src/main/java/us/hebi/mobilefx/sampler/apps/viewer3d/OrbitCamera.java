package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Point3D;
import javafx.scene.PerspectiveCamera;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Translate;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.MobileTheme;

/**
 * A turntable camera as in CAD: it circles a pivot on the floor's vertical (azimuth), looks down on it from above the
 * floor (elevation) and keeps its distance, all in degrees and the scene's units, with y down as in JavaFX
 */
final class OrbitCamera {

    OrbitCamera(Point3D pivot, double azimuth, double elevation, double distance) {
        homePivot = pivot;
        homeAzimuth = azimuth;
        homeElevation = elevation;
        homeDistance = distance;
        camera.setVerticalFieldOfView(false);
        camera.setFieldOfView(FIELD_OF_VIEW);
        camera.setNearClip(1);
        camera.setFarClip(10 * MAX_DISTANCE);
        var center = new Translate();
        center.xProperty().bind(pivotX);
        center.yProperty().bind(pivotY);
        center.zProperty().bind(pivotZ);
        var turn = new Rotate(0, Rotate.Y_AXIS);
        turn.angleProperty().bind(this.azimuth);
        var tilt = new Rotate(0, Rotate.X_AXIS);
        tilt.angleProperty().bind(this.elevation.negate());
        var back = new Translate();
        back.zProperty().bind(this.distance.negate());
        camera.getTransforms().setAll(center, turn, tilt, back);
        jump(azimuth, elevation, distance);
    }

    PerspectiveCamera getCamera() {
        return camera;
    }

    double getAzimuth() {
        return azimuth.get();
    }

    double getElevation() {
        return elevation.get();
    }

    ReadOnlyDoubleProperty azimuthProperty() {
        return azimuth;
    }

    ReadOnlyDoubleProperty elevationProperty() {
        return elevation;
    }

    double getDistance() {
        return distance.get();
    }

    Point3D getPivot() {
        return new Point3D(pivotX.get(), pivotY.get(), pivotZ.get());
    }

    /** Turns around the pivot by a drag of the pixels: the model follows the finger */
    void orbit(double dx, double dy) {
        stop();
        azimuth.set(azimuth.get() + DEGREES_PER_PIXEL * dx);
        elevation.set(clamp(elevation.get() + DEGREES_PER_PIXEL * dy, MIN_ELEVATION, MAX_ELEVATION));
    }

    /** Moves the pivot in the view's plane by a drag of the pixels across a view of the width */
    void pan(double dx, double dy, double viewWidth) {
        stop();
        double perPixel = 2 * distance.get() * Math.tan(Math.toRadians(FIELD_OF_VIEW / 2)) / viewWidth;
        double az = Math.toRadians(azimuth.get());
        double el = Math.toRadians(elevation.get());
        var right = new Point3D(Math.cos(az), 0, -Math.sin(az));
        var down = new Point3D(-Math.sin(el) * Math.sin(az), Math.cos(el), -Math.sin(el) * Math.cos(az));
        var moved = getPivot().subtract(right.multiply(dx * perPixel)).subtract(down.multiply(dy * perPixel));
        pivotX.set(moved.getX());
        pivotY.set(moved.getY());
        pivotZ.set(moved.getZ());
    }

    /** Moves closer for a factor above 1, further away below it */
    void zoom(double factor) {
        stop();
        distance.set(clamp(distance.get() / factor, MIN_DISTANCE, MAX_DISTANCE));
    }

    /** Straight to the angles around the pivot, e.g. as the phone tilts */
    void lookFrom(double azimuth, double elevation) {
        stop();
        this.azimuth.set(azimuth);
        this.elevation.set(clamp(elevation, MIN_ELEVATION, MAX_ELEVATION));
    }

    /** Back to the home view, on the shorter way around */
    void reset() {
        moveTo(homeAzimuth, homeElevation, homeDistance, RESET, Interpolator.EASE_BOTH);
    }

    /** To the angles around the home pivot at the same distance, on the shorter way around */
    void turnTo(double azimuth, double elevation) {
        moveTo(azimuth, elevation, distance.get(), TURN, Interpolator.EASE_OUT);
    }

    /** Circles the pivot at a steady pace until anything else moves it or {@link #stop()} */
    void spin() {
        stop();
        animation = new Timeline(new KeyFrame(SPIN, new KeyValue(azimuth, azimuth.get() + 360, Interpolator.LINEAR)));
        animation.setCycleCount(Animation.INDEFINITE);
        animation.play();
        spinning.set(true);
    }

    ReadOnlyBooleanProperty spinningProperty() {
        return spinning.getReadOnlyProperty();
    }

    boolean isAnimating() {
        return animation != null;
    }

    /** Leaves a move or the spin where it is */
    void stop() {
        if (animation != null) {
            animation.stop();
            animation = null;
        }
        spinning.set(false);
    }

    private void moveTo(double toAzimuth, double toElevation, double toDistance, Duration duration, Interpolator curve) {
        stop();
        azimuth.set(toAzimuth + Math.IEEEremainder(azimuth.get() - toAzimuth, 360));
        if (MobileTheme.getAnimations() == MobileTheme.Animations.OFF) {
            jump(toAzimuth, toElevation, toDistance);
            return;
        }
        animation = new Timeline(new KeyFrame(duration,
                new KeyValue(pivotX, homePivot.getX(), curve),
                new KeyValue(pivotY, homePivot.getY(), curve),
                new KeyValue(pivotZ, homePivot.getZ(), curve),
                new KeyValue(azimuth, toAzimuth, curve),
                new KeyValue(elevation, toElevation, curve),
                new KeyValue(distance, toDistance, curve)));
        animation.setOnFinished(event -> animation = null);
        animation.play();
    }

    private void jump(double toAzimuth, double toElevation, double toDistance) {
        pivotX.set(homePivot.getX());
        pivotY.set(homePivot.getY());
        pivotZ.set(homePivot.getZ());
        azimuth.set(toAzimuth);
        elevation.set(toElevation);
        distance.set(toDistance);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    // [deg] the view's width and the elevation's range, [deg/px] of a drag, [scene units] the distance's range, a turn
    // of the spin
    static final double FIELD_OF_VIEW = 40;
    static final double MIN_ELEVATION = -5;
    static final double MAX_ELEVATION = 85;
    static final double MIN_DISTANCE = 120;
    static final double MAX_DISTANCE = 1200;
    private static final double DEGREES_PER_PIXEL = 0.4;
    private static final Duration RESET = Duration.millis(350);
    private static final Duration TURN = Duration.millis(300);
    private static final Duration SPIN = Duration.seconds(12);

    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final DoubleProperty pivotX = new SimpleDoubleProperty();
    private final DoubleProperty pivotY = new SimpleDoubleProperty();
    private final DoubleProperty pivotZ = new SimpleDoubleProperty();
    private final DoubleProperty azimuth = new SimpleDoubleProperty();
    private final DoubleProperty elevation = new SimpleDoubleProperty();
    private final DoubleProperty distance = new SimpleDoubleProperty();
    private final Point3D homePivot;
    private final double homeAzimuth;
    private final double homeElevation;
    private final double homeDistance;
    private final ReadOnlyBooleanWrapper spinning = new ReadOnlyBooleanWrapper();
    private Timeline animation;

}
