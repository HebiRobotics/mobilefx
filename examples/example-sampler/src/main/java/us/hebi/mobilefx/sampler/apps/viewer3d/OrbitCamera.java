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
 * A turntable camera as in CAD. It circles a pivot about the floor's vertical (azimuth), looks at it from above or
 * below the floor (elevation), and keeps its distance. All in degrees and the scene's units, with y down as in JavaFX.
 * A tilt may also turn it over the top and roll it, and it levels when the tilt ends.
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
        var roll = new Rotate(0, Rotate.Z_AXIS);
        roll.angleProperty().bind(this.roll);
        var back = new Translate();
        back.zProperty().bind(this.distance.negate());
        camera.getTransforms().setAll(center, turn, tilt, roll, back);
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

    /** [deg] the view's turn about its own axis, nonzero only while it follows a tilt and levels after one */
    double getRoll() {
        return roll.get();
    }

    ReadOnlyDoubleProperty rollProperty() {
        return roll;
    }

    /** The camera's rotation in the scene: its x to the right of the view, y down it and z where it looks */
    Quaternion getOrientation() {
        return computeOrientation(azimuth.get(), elevation.get(), roll.get());
    }

    /** Turns around the pivot by a drag of the pixels: the model follows the finger, also while it levels */
    void orbit(double dx, double dy) {
        if (leveling != null) {
            levelAzimuth += DEGREES_PER_PIXEL * dx;
            levelElevation = Math.clamp(levelElevation + DEGREES_PER_PIXEL * dy, MIN_ELEVATION, MAX_ELEVATION);
            return;
        }
        stop();
        azimuth.set(azimuth.get() + DEGREES_PER_PIXEL * dx);
        elevation.set(Math.clamp(elevation.get() + DEGREES_PER_PIXEL * dy, MIN_ELEVATION, MAX_ELEVATION));
    }

    /** Gives the field of view to the shorter side, so that the model fits a wide view too */
    void setWide(boolean wide) {
        camera.setVerticalFieldOfView(wide);
    }

    /** Moves the pivot in the view's plane by a drag of the pixels across a view of the shorter side */
    void pan(double dx, double dy, double viewSide) {
        stop();
        double perPixel = 2 * distance.get() * Math.tan(Math.toRadians(FIELD_OF_VIEW / 2)) / viewSide;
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
        distance.set(Math.clamp(distance.get() / factor, MIN_DISTANCE, MAX_DISTANCE));
    }

    /**
     * Turns straight to any rotation of the camera around the pivot as the phone tilts, also over the top, rolled, and
     * below the floor
     */
    void lookAlong(Quaternion view) {
        stop();
        cancelLeveling();
        setOrientation(view);
    }

    /**
     * After a tilt, glides from where it left the view to the nearest view of the turntable, upright and within its
     * elevation. Without animations it gets there at once.
     */
    void returnToUpright() {
        var from = getOrientation();
        levelAzimuth = azimuth.get() + Math.IEEEremainder(computeHeading(from) - azimuth.get(), 360);
        levelElevation = Math.clamp(elevation.get(), MIN_ELEVATION, MAX_ELEVATION);
        if (roll.get() == 0 && levelElevation == elevation.get()) {
            return;
        }
        stop();
        cancelLeveling();
        if (MobileTheme.getAnimations() == MobileTheme.Animations.OFF) {
            finishLeveling();
            return;
        }
        var progress = new SimpleDoubleProperty();
        progress.addListener((obs, old, at) -> setOrientation(from.interpolate(computeOrientation(levelAzimuth, levelElevation, 0), at.doubleValue())));
        var timeline = new Timeline(new KeyFrame(LEVEL, new KeyValue(progress, 1, Interpolator.EASE_OUT)));
        timeline.setOnFinished(event -> finishLeveling());
        leveling = timeline;
        timeline.play();
    }

    /**
     * [deg] the azimuth of the turntable's view nearest to the view. Within the turntable's elevation it is where the
     * view looks. Looking straight down it is where the view's top points, and looking straight up the opposite. In
     * between it blends both.
     */
    static double computeHeading(Quaternion view) {
        var ahead = view.apply(0, 0, 1);
        var up = view.apply(0, -1, 0);
        double steep = Math.clamp((Math.abs(ahead.getY()) - STEEP) / (1 - STEEP), 0, 1);
        double look = Math.hypot(ahead.getX(), ahead.getZ());
        double top = Math.signum(ahead.getY()) * Math.hypot(up.getX(), up.getZ());
        double x = (look == 0 ? 0 : (1 - steep) * ahead.getX() / look) + (top == 0 ? 0 : steep * up.getX() / top);
        double z = (look == 0 ? 0 : (1 - steep) * ahead.getZ() / look) + (top == 0 ? 0 : steep * up.getZ() / top);
        return Math.toDegrees(Math.atan2(x, z));
    }

    // in the same order as the transforms: the azimuth about the vertical, then the elevation, and then the roll about
    // the view direction
    private static Quaternion computeOrientation(double azimuth, double elevation, double roll) {
        return Quaternion.createRotation(azimuth, 0, 1, 0)
                .multiply(Quaternion.createRotation(-elevation, 1, 0, 0))
                .multiply(Quaternion.createRotation(roll, 0, 0, 1));
    }

    // the angles of the rotation, exact also next to straight up or down, where the azimuth stays and the roll turns
    private void setOrientation(Quaternion view) {
        var ahead = view.apply(0, 0, 1);
        double look = Math.hypot(ahead.getX(), ahead.getZ());
        double toward = look < 1e-9 ? azimuth.get() : Math.toDegrees(Math.atan2(ahead.getX(), ahead.getZ()));
        double az = azimuth.get() + Math.IEEEremainder(toward - azimuth.get(), 360);
        double el = Math.toDegrees(Math.atan2(ahead.getY(), look));
        var right = computeOrientation(az, el, 0).invert().multiply(view).apply(1, 0, 0);
        azimuth.set(az);
        elevation.set(el);
        roll.set(Math.toDegrees(Math.atan2(right.getY(), right.getX())));
    }

    private void finishLeveling() {
        cancelLeveling();
        azimuth.set(levelAzimuth);
        elevation.set(levelElevation);
        roll.set(0);
    }

    private void cancelLeveling() {
        if (leveling != null) {
            leveling.stop();
            leveling = null;
        }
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
        if (leveling != null) {
            finishLeveling();
        }
        animation = new Timeline(new KeyFrame(SPIN, new KeyValue(azimuth, azimuth.get() + 360, Interpolator.LINEAR)));
        animation.setCycleCount(Animation.INDEFINITE);
        animation.play();
        spinning.set(true);
    }

    ReadOnlyBooleanProperty spinningProperty() {
        return spinning.getReadOnlyProperty();
    }

    boolean isAnimating() {
        return animation != null || leveling != null;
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
        cancelLeveling();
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
                new KeyValue(roll, 0, curve),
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
        roll.set(0);
        distance.set(toDistance);
    }

    // [deg] the view's shorter side
    static final double FIELD_OF_VIEW = 40;
    // [deg] the elevation's range
    static final double MIN_ELEVATION = -85;
    static final double MAX_ELEVATION = 85;
    // [scene units] the distance's range
    static final double MIN_DISTANCE = 120;
    static final double MAX_DISTANCE = 1200;
    // [deg/px] of a drag
    private static final double DEGREES_PER_PIXEL = 0.4;
    private static final Duration RESET = Duration.millis(350);
    private static final Duration TURN = Duration.millis(300);
    // a turn of the spin
    private static final Duration SPIN = Duration.seconds(12);
    private static final Duration LEVEL = Duration.millis(250);
    // [1] the sine of the turntable's highest elevation, from which a view's top joins its heading
    private static final double STEEP = Math.sin(Math.toRadians(MAX_ELEVATION));

    private final PerspectiveCamera camera = new PerspectiveCamera(true);
    private final DoubleProperty pivotX = new SimpleDoubleProperty();
    private final DoubleProperty pivotY = new SimpleDoubleProperty();
    private final DoubleProperty pivotZ = new SimpleDoubleProperty();
    private final DoubleProperty azimuth = new SimpleDoubleProperty();
    private final DoubleProperty elevation = new SimpleDoubleProperty();
    private final DoubleProperty roll = new SimpleDoubleProperty();
    private final DoubleProperty distance = new SimpleDoubleProperty();
    private final Point3D homePivot;
    private final double homeAzimuth;
    private final double homeElevation;
    private final double homeDistance;
    private final ReadOnlyBooleanWrapper spinning = new ReadOnlyBooleanWrapper();
    private Timeline animation;
    // after a tilt, apart from the animation so that a finger can turn it on the way: the glide, and the view it ends
    // at [deg]
    private Timeline leveling;
    private double levelAzimuth;
    private double levelElevation;

}
