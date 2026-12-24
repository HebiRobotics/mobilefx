package us.hebi.mobilefx.sampler.apps.teleop;

import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.DeviceKind;
import us.hebi.mobile.platform.MobilePlatform.Haptic;
import us.hebi.mobilefx.camera.CameraView;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.OrientationLock;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.AppearanceButton;
import us.hebi.mobilefx.sampler.DemoButtons;

import java.util.Locale;
import java.util.Optional;

/**
 * The Robot Teleop pattern. Two {@link Joystick}s (DRIVE and STEER) control a simulated rover on a grid. The rover is
 * seen from above and turns on the screen, while north always stays up. On phones with a camera, Sim | Camera switches
 * the background to a live {@link CameraView}.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
@Reachable(resources = "teleop.css")
public final class TeleopPage extends Page {

    public enum ViewMode {SIM, CAMERA}

    public enum SpeedMode {
        SLOW(0.45, 0.70, "Slow"),
        NORMAL(1.20, 1.50, "Normal");

        SpeedMode(double maxLinear, double maxAngular, String label) {
            this.maxLinear = maxLinear;
            this.maxAngular = maxAngular;
            this.label = label;
        }

        double getMaxLinearVelocity() {
            return maxLinear;
        }

        double getMaxAngularVelocity() {
            return maxAngular;
        }

        String getLabel() {
            return label;
        }

        private final double maxLinear;
        private final double maxAngular;
        private final String label;
    }

    /**
     * Creates a full-screen shell that only contains this page
     */
    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Robot Teleop", Icons.PLAY, new TeleopPage());
        return shell;
    }

    public TeleopPage() {
        super("Robot Teleop");
        setOrientationLock(getOrientationLockFor(MobilePlatform.getDeviceKind()));
        setKeepScreenOn(true);
        setTopAppBarVisible(false);
        setTabBarVisible(false);
        setExtendsUnderSystemBars(true);
        setSystemBarsAppearance(MobileTheme.Appearance.DARK);

        close.getStyleClass().addAll(SURFACE, "close-button");
        look.getStyleClass().add(SURFACE);
        info.getStyleClass().addAll(SURFACE, "info-button");

        var dot = new Region();
        dot.getStyleClass().add("teleop-dot");
        var signal = Icons.WIFI.create();
        signal.getStyleClass().add("teleop-signal");
        signal.setAccessibleText("Connected");
        var battery = TextRole.CAPTION_1.createLabel("84%");
        battery.getStyleClass().add("teleop-telemetry-sub");
        var statusBox = new HBox(8, dot, signal, battery);
        statusBox.setAlignment(Pos.CENTER_LEFT);

        viewMode.getStyleClass().add(Styles.ON_MEDIA);
        viewMode.setSelectedIndex(ViewMode.SIM.ordinal());
        viewMode.selectedIndexProperty().addListener((obs, old, idx) -> onViewModeChanged(idx.intValue()));

        speedMode.getStyleClass().add(Styles.ON_MEDIA);
        speedMode.setSelectedIndex(SpeedMode.NORMAL.ordinal());
        speedMode.selectedIndexProperty().addListener((obs, old, idx) -> {
            MobilePlatform.playHaptic(Haptic.SELECTION);
            updateTelemetry();
            viewport.redraw();
        });

        var spacerLeft = new Region();
        var spacerRight = new Region();
        HBox.setHgrow(spacerLeft, Priority.ALWAYS);
        HBox.setHgrow(spacerRight, Priority.ALWAYS);
        var hudBar = new HBox(12, statusBox, spacerLeft, viewMode, spacerRight, speedMode);
        hudBar.setAlignment(Pos.CENTER_LEFT);
        hudBar.getStyleClass().add("teleop-hud-bar");
        HBox.setHgrow(hudBar, Priority.ALWAYS);

        topRow.getChildren().addAll(close, hudBar, look, info);
        topRow.setAlignment(Pos.CENTER_LEFT);
        // the compass is below the row, so it has to follow when the row moves with the margin of the safe area
        ChangeListener<Number> belowTopRow = (obs, old, value) -> viewport.redraw();
        topRow.layoutYProperty().addListener(belowTopRow);
        topRow.heightProperty().addListener(belowTopRow);
        overlay.layoutYProperty().addListener(belowTopRow);

        driveStick.setAxis(Joystick.Axis.VERTICAL);
        driveStick.getStyleClass().addAll(Styles.ON_MEDIA, "teleop-stick");
        steerStick.setAxis(Joystick.Axis.HORIZONTAL);
        steerStick.getStyleClass().addAll(Styles.ON_MEDIA, "teleop-stick");

        driveStick.yProperty().addListener((obs, old, val) -> onStickChanged());
        driveStick.activeProperty().addListener((obs, old, val) -> onStickChanged());
        steerStick.xProperty().addListener((obs, old, val) -> onStickChanged());
        steerStick.activeProperty().addListener((obs, old, val) -> onStickChanged());

        var driveColumn = createStickColumn("DRIVE", driveStick, driveReadout);
        var steerColumn = createStickColumn("STEER", steerStick, steerReadout);

        stopButton.getStyleClass().addAll(Styles.DESTRUCTIVE, "teleop-stop");
        stopButton.setOnAction(event -> toggleEmergencyStop());
        deadmanLabel.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), "teleop-deadman");
        var centerControls = new VBox(8, stopButton, deadmanLabel);
        centerControls.setAlignment(Pos.BOTTOM_CENTER);
        centerControls.setPadding(new Insets(0, 0, 4, 0));

        var bottomSpacerLeft = new Region();
        var bottomSpacerRight = new Region();
        HBox.setHgrow(bottomSpacerLeft, Priority.ALWAYS);
        HBox.setHgrow(bottomSpacerRight, Priority.ALWAYS);
        var bottomRow = new HBox(16, driveColumn, bottomSpacerLeft, centerControls, bottomSpacerRight, steerColumn);
        bottomRow.setAlignment(Pos.BOTTOM_CENTER);
        bottomRow.getStyleClass().add("teleop-bottom");
        bottomRow.setPickOnBounds(false);

        overlay.setTop(topRow);
        overlay.setBottom(bottomRow);
        overlay.getStyleClass().add("teleop-overlay");
        overlay.setPickOnBounds(false);
        // the simulation or the camera covers the area under the system bars, but the controls stay inside the safe
        // area
        safeAreaProperty().addListener((obs, old, insets) -> StackPane.setMargin(overlay, insets));

        content.getStyleClass().addAll("teleop", Styles.DARK_SCHEME);
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().addAll(viewport, overlay);
        setContent(content);

        updateTelemetry();
    }

    /**
     * Landscape on phones and the desktop, or null on tablets. iPadOS refuses an orientation lock for resizable
     * windows.
     */
    static OrientationLock getOrientationLockFor(Optional<DeviceKind> device) {
        return device.orElse(DeviceKind.PHONE) == DeviceKind.TABLET ? null : OrientationLock.LANDSCAPE;
    }

    @Override
    public void onShow() {
        shown = true;
        if (getViewMode() == ViewMode.CAMERA && MobileCamera.isAvailable()) {
            startCamera();
        }
    }

    @Override
    public void onHide() {
        shown = false;
        stopLoop();
        stopCamera();
    }

    @Override
    public void onRemoved() {
        stopLoop();
        stopCamera();
    }

    /**
     * The selected speed limit
     */
    public SpeedMode getSpeedMode() {
        return SpeedMode.values()[speedMode.getSelectedIndex()];
    }

    /**
     * Whether the background shows the simulation or the camera
     */
    public ViewMode getViewMode() {
        return ViewMode.values()[viewMode.getSelectedIndex()];
    }

    /**
     * Whether the emergency stop is engaged. It stays engaged until it is reset.
     */
    public boolean isEmergencyStopped() {
        return emergencyStopped;
    }

    /**
     * Commanded linear velocity in m/s
     */
    public double getLinearVelocity() {
        return linearVelocity;
    }

    /**
     * Commanded angular velocity in rad/s
     */
    public double getAngularVelocity() {
        return angularVelocity;
    }

    /**
     * The rotation of the rover on the screen in degrees, clockwise like on the canvas
     */
    double getRoverRotation() {
        return -Math.toDegrees(heading);
    }

    /**
     * Simulated rover position east of the start in meters
     */
    double getEastMeters() {
        return positionX;
    }

    /**
     * Simulated rover position north of the start in meters
     */
    double getNorthMeters() {
        return positionY;
    }

    SegmentedControl getViewModeControl() {
        return viewMode;
    }

    SegmentedControl getSpeedModeControl() {
        return speedMode;
    }

    Button getStopButton() {
        return stopButton;
    }

    Label getDriveReadout() {
        return driveReadout;
    }

    Label getSteerReadout() {
        return steerReadout;
    }

    Label getDeadmanLabel() {
        return deadmanLabel;
    }

    /**
     * Applies synthetic joystick inputs for testing or scripted demos
     */
    void setCommand(double drive, double steer) {
        syntheticDrive = Math.clamp(drive, -1, 1);
        syntheticSteer = Math.clamp(steer, -1, 1);
        useSynthetic = Math.abs(syntheticDrive) > 1e-4 || Math.abs(syntheticSteer) > 1e-4;
        onStickChanged();
    }

    private VBox createStickColumn(String caption, Joystick stick, Label readout) {
        var title = TextRole.CAPTION_2.createLabel(caption);
        title.getStyleClass().add("teleop-stick-label");
        readout.getStyleClass().add("teleop-readout");
        var col = new VBox(6, title, stick, readout);
        col.setAlignment(Pos.CENTER);
        return col;
    }

    private void onViewModeChanged(int index) {
        if (index == ViewMode.CAMERA.ordinal()) {
            if (!MobileCamera.isAvailable()) {
                MobilePlatform.playHaptic(Haptic.ERROR);
                Snackbar.show(viewMode, "There is no camera on the desktop");
                viewMode.setSelectedIndex(ViewMode.SIM.ordinal());
                return;
            }
            MobilePlatform.playHaptic(Haptic.SELECTION);
            viewport.setVisible(false);
            if (shown) {
                startCamera();
            }
        } else {
            MobilePlatform.playHaptic(Haptic.SELECTION);
            stopCamera();
            viewport.setVisible(true);
            viewport.redraw();
        }
    }

    private void startCamera() {
        MobileCamera.setPreviewFill(true);
        MobileCamera.requestPermission().thenAcceptAsync(status -> {
            if (!shown || getViewMode() != ViewMode.CAMERA) {
                return;
            }
            if (status.isGranted() && MobileCamera.startPreview()) {
                if (cameraPreview == null) {
                    cameraPreview = new CameraView();
                    content.getChildren().addFirst(cameraPreview);
                }
            } else {
                viewMode.setSelectedIndex(ViewMode.SIM.ordinal());
                Snackbar.show(viewMode, "Allow the camera to see the live picture");
            }
        }, Platform::runLater);
    }

    private void stopCamera() {
        if (cameraPreview != null) {
            MobileCamera.stopPreview();
            content.getChildren().remove(cameraPreview);
            cameraPreview.close();
            cameraPreview = null;
        }
    }

    private void toggleEmergencyStop() {
        emergencyStopped = !emergencyStopped;
        stopButton.getStyleClass().removeAll(Styles.DESTRUCTIVE, Styles.SUCCESS);
        stopButton.getStyleClass().add(emergencyStopped ? Styles.SUCCESS : Styles.DESTRUCTIVE);
        stopButton.setText(emergencyStopped ? "RESET" : "STOP");
        MobilePlatform.playHaptic(emergencyStopped ? Haptic.ERROR : Haptic.SUCCESS);
        if (emergencyStopped) {
            linearVelocity = 0;
            angularVelocity = 0;
            stopLoop();
        }
        updateTelemetry();
        viewport.redraw();
    }

    private void onStickChanged() {
        boolean active = driveStick.isActive() || steerStick.isActive() || useSynthetic;
        double driveInput = driveStick.isActive() ? driveStick.getY() : (useSynthetic ? syntheticDrive : 0);
        double steerInput = steerStick.isActive() ? steerStick.getX() : (useSynthetic ? syntheticSteer : 0);

        if (emergencyStopped) {
            linearVelocity = 0;
            angularVelocity = 0;
        } else {
            var mode = getSpeedMode();
            linearVelocity = driveInput * mode.getMaxLinearVelocity();
            // Positive steer stick (right) rotates clockwise (negative rad/s in standard robotics Z-up)
            angularVelocity = -steerInput * mode.getMaxAngularVelocity();
        }

        updateTelemetry();
        viewport.redraw();

        if (!emergencyStopped && (active || Math.abs(linearVelocity) > 1e-3 || Math.abs(angularVelocity) > 1e-3)) {
            startLoop();
        } else {
            stopLoop();
        }
    }

    private void updateTelemetry() {
        driveReadout.setText(formatReadout(linearVelocity) + " m/s");
        steerReadout.setText(formatReadout(angularVelocity) + " rad/s");
        boolean driving = !emergencyStopped && (driveStick.isActive() || steerStick.isActive() || useSynthetic);
        if (emergencyStopped) {
            deadmanLabel.setText("E-STOP engaged · Tap RESET");
        } else if (driving) {
            deadmanLabel.setText("Driving · " + getSpeedMode().getLabel());
        } else {
            deadmanLabel.setText("Hold sticks to drive");
        }
        deadmanLabel.pseudoClassStateChanged(STOPPED_STATE, emergencyStopped);
    }

    // a small negative speed would read -0.00
    private static String formatReadout(double value) {
        return String.format(Locale.ROOT, "%.2f", Math.round(value * 100) / 100.0);
    }

    private void startLoop() {
        if (!loopRunning) {
            lastFrameNanos = 0;
            loopRunning = true;
            loop.start();
        }
    }

    private void stopLoop() {
        if (loopRunning) {
            loop.stop();
            loopRunning = false;
            lastFrameNanos = 0;
        }
    }

    private void stepSimulation(long now) {
        if (lastFrameNanos == 0) {
            lastFrameNanos = now;
            return;
        }
        double dt = Math.min(0.05, (now - lastFrameNanos) * 1e-9);
        lastFrameNanos = now;
        if (dt <= 0) {
            return;
        }
        // the heading is counterclockwise from north, so a right turn (negative rad/s) decreases it
        heading += angularVelocity * dt;
        positionX -= Math.sin(heading) * linearVelocity * dt;
        positionY += Math.cos(heading) * linearVelocity * dt;
        if (Math.abs(linearVelocity) > 1e-3 || Math.abs(angularVelocity) > 1e-3) {
            driveTime += dt;
            if (trailCount == 0 || driveTime - trailTime[(trailHead + TRAIL_CAPACITY - 1) % TRAIL_CAPACITY] >= TRAIL_INTERVAL) {
                trailX[trailHead] = positionX;
                trailY[trailHead] = positionY;
                trailTime[trailHead] = driveTime;
                trailHead = (trailHead + 1) % TRAIL_CAPACITY;
                trailCount = Math.min(trailCount + 1, TRAIL_CAPACITY);
            }
        }
        viewport.redraw();
    }

    /**
     * Number of trail samples in the ring. Only the ones from the last few seconds of driving are drawn.
     */
    int getTrailSampleCount() {
        return trailCount;
    }

    /**
     * Seconds that the rover has been moving, which determines the age of the trail samples
     */
    double getDriveTime() {
        return driveTime;
    }

    /**
     * Computes the path for the next 1.5 s at the current velocities. The points are pixels relative to the rover, with
     * the nose pointing up.
     */
    void computePreviewPath(double[] xs, double[] ys) {
        double theta = 0;
        double dt = 0.05;
        xs[0] = 0;
        ys[0] = 0;
        for (int i = 1; i < xs.length; i++) {
            theta += angularVelocity * dt;
            xs[i] = xs[i - 1] - Math.sin(theta) * linearVelocity * dt * PIXELS_PER_METER;
            ys[i] = ys[i - 1] - Math.cos(theta) * linearVelocity * dt * PIXELS_PER_METER;
        }
    }

    // shades of the accent color that fade from the rover to the end of the trail
    private static Color[] createTrailShades(int count) {
        var shades = new Color[count];
        for (int i = 0; i < count; i++) {
            shades[i] = ACCENT_CYAN.deriveColor(0, 1, 1, 0.85 * (1 - i / (double) count));
        }
        return shades;
    }

    /**
     * Zoom of the world in the viewport. It is 1x on a phone (393 pt tall in landscape) and up to 2x on tablets.
     */
    static double computeWorldZoom(double width, double height) {
        return Math.clamp(Math.min(width, height) / 393.0, 1.0, 2.0);
    }

    /**
     * Canvas that shows the rover at the center with north up. The compass is at the top, and a preview shows the path
     * of the rover.
     */
    private final class RoverViewport extends Pane {

        RoverViewport() {
            getChildren().add(canvas);
        }

        @Override
        protected void layoutChildren() {
            double w = getWidth();
            double h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            if (Math.abs(canvas.getWidth() - w) > 0.5 || Math.abs(canvas.getHeight() - h) > 0.5) {
                canvas.setWidth(w);
                canvas.setHeight(h);
                redraw();
            }
        }

        void redraw() {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);

            // radial gradient background
            g.setFill(new RadialGradient(0, 0, w * 0.5, h * 0.48, Math.max(w, h) * 0.65, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#141923")),
                    new Stop(1, Color.web("#090C12"))));
            g.fillRect(0, 0, w, h);

            double cx = w * 0.5;
            double cy = h * 0.55;
            double zoom = computeWorldZoom(w, h);

            g.save();
            zoomAround(g, cx, cy, zoom);
            drawGridLines(g, w, h, cx, cy, zoom);
            g.restore();
            drawGridFade(g, w, h, cx, cy);

            g.save();
            zoomAround(g, cx, cy, zoom);
            drawTrail(g, cx, cy);
            drawTrajectoryAndVector(g, cx, cy);
            drawRover(g, cx, cy);
            g.restore();

            drawCompassStrip(g, cx, getTopRowBottom() + 26, Math.min(260, w * 0.42));
        }

        private void zoomAround(GraphicsContext g, double cx, double cy, double zoom) {
            g.translate(cx, cy);
            g.scale(zoom, zoom);
            g.translate(-cx, -cy);
        }

        private double getTopRowBottom() {
            return sceneToLocal(topRow.localToScene(0, topRow.getHeight())).getY();
        }

        private void drawGridLines(GraphicsContext g, double w, double h, double cx, double cy, double zoom) {
            g.save();
            g.translate(cx, cy);
            double reach = Math.hypot(Math.max(cx, w - cx), Math.max(cy, h - cy)) / zoom;
            double cell = GRID_CELL * PIXELS_PER_METER;
            double ox = positionX * PIXELS_PER_METER;
            double oy = positionY * PIXELS_PER_METER;
            g.setLineWidth(1.0 / zoom);
            g.setStroke(GRID_MINOR);
            strokeGridLines(g, reach, cell, ox, oy, false);
            g.setStroke(GRID_MAJOR);
            strokeGridLines(g, reach, cell, ox, oy, true);
            g.restore();
        }

        private void drawGridFade(GraphicsContext g, double w, double h, double cx, double cy) {
            // fades out the edges of the grid
            g.setFill(new RadialGradient(0, 0, cx, cy, Math.max(w, h) * 0.52, false, CycleMethod.NO_CYCLE,
                    new Stop(0.45, Color.TRANSPARENT),
                    new Stop(1.0, Color.web("#090C12", 0.92))));
            g.fillRect(0, 0, w, h);
        }

        // grid lines of the world around the rover, with x to the east and y to the north, which is up on the screen
        private void strokeGridLines(GraphicsContext g, double reach, double cell, double ox, double oy, boolean major) {
            long first = (long) Math.floor((ox - reach) / cell);
            long last = (long) Math.ceil((ox + reach) / cell);
            for (long k = first; k <= last; k++) {
                if ((Math.floorMod(k, GRID_MAJOR_EVERY) == 0) == major) {
                    double x = k * cell - ox;
                    g.strokeLine(x, -reach, x, reach);
                }
            }
            first = (long) Math.floor((oy - reach) / cell);
            last = (long) Math.ceil((oy + reach) / cell);
            for (long k = first; k <= last; k++) {
                if ((Math.floorMod(k, GRID_MAJOR_EVERY) == 0) == major) {
                    double y = oy - k * cell;
                    g.strokeLine(-reach, y, reach, y);
                }
            }
        }

        private void drawTrail(GraphicsContext g, double cx, double cy) {
            if (trailCount == 0) {
                return;
            }
            g.save();
            g.translate(cx, cy);
            g.setLineWidth(2.4);
            g.setLineCap(StrokeLineCap.BUTT);
            g.setLineJoin(StrokeLineJoin.ROUND);

            // newest sample first, from the rover back to the tail, one path per shade
            int shade = 0;
            g.setStroke(TRAIL_SHADES[shade]);
            g.beginPath();
            g.moveTo(0, 0);
            for (int i = 0; i < trailCount; i++) {
                int index = (trailHead + TRAIL_CAPACITY - 1 - i) % TRAIL_CAPACITY;
                double age = driveTime - trailTime[index];
                if (age > TRAIL_SECONDS) {
                    break;
                }
                double x = (trailX[index] - positionX) * PIXELS_PER_METER;
                double y = (positionY - trailY[index]) * PIXELS_PER_METER;
                g.lineTo(x, y);
                int next = (int) (age / TRAIL_SECONDS * (TRAIL_SHADES.length - 1));
                if (next != shade) {
                    g.stroke();
                    shade = next;
                    g.setStroke(TRAIL_SHADES[shade]);
                    g.beginPath();
                    g.moveTo(x, y);
                }
            }
            g.stroke();
            g.restore();
        }

        private void drawCompassStrip(GraphicsContext g, double cx, double y, double width) {
            g.save();
            double half = width * 0.5;
            double bearingDeg = -Math.toDegrees(heading);
            double tickSpacing = 8.0;
            double pxPerDeg = tickSpacing / 5.0;
            int ticks = (int) (half / tickSpacing);
            g.setFont(COMPASS_FONT);
            g.setTextAlign(TextAlignment.CENTER);

            for (int i = -ticks; i <= ticks; i++) {
                double deg = Math.round(bearingDeg / 5.0) * 5.0 + i * 5.0;
                double dx = (deg - bearingDeg) * pxPerDeg;
                double x = cx + dx;
                if (x < cx - half || x > cx + half) {
                    continue;
                }
                double alpha = 1.0 - Math.abs(dx) / half;
                boolean major = ((int) Math.round(deg)) % 15 == 0;
                double len = major ? 10 : 5;
                g.setStroke(Color.rgb(180, 210, 235, alpha * (major ? 0.65 : 0.35)));
                g.setLineWidth(major ? 1.4 : 1.0);
                g.strokeLine(x, y, x, y - len);
                int rounded = (int) Math.round(deg);
                if (rounded % 90 == 0) {
                    g.setFill(Color.rgb(180, 210, 235, alpha * 0.8));
                    g.fillText(CARDINALS[Math.floorMod(rounded, 360) / 90], x, y + 13);
                }
            }

            // pointer triangle
            g.setFill(ACCENT_CYAN);
            g.fillPolygon(new double[]{cx - 4.5, cx + 4.5, cx}, new double[]{y - 17, y - 17, y - 11}, 3);
            g.restore();
        }

        private void drawTrajectoryAndVector(GraphicsContext g, double cx, double cy) {
            g.save();
            // everything is drawn with the nose up, and rotated around the center of the rover
            g.translate(cx, cy);
            g.rotate(getRoverRotation());
            g.translate(-cx, -cy);
            double v = linearVelocity;
            double omega = angularVelocity;
            if (Math.abs(v) < 0.02 && Math.abs(omega) < 0.02) {
                // ring around the rover
                g.setStroke(Color.rgb(64, 212, 255, 0.16));
                g.setLineWidth(1.2);
                g.setLineDashes(3, 6);
                g.strokeOval(cx - 52, cy - 52, 104, 104);
                g.restore();
                return;
            }

            // path of the next 1.5 s at the current command
            g.setStroke(Color.rgb(64, 212, 255, 0.55));
            g.setLineWidth(1.6);
            g.setLineDashes(2, 6);
            g.setLineCap(StrokeLineCap.ROUND);
            // from the nose when driving forward, from the tail in reverse
            double startY = v < 0 ? ROVER_NOSE : -ROVER_NOSE;
            computePreviewPath(previewX, previewY);
            g.translate(cx, cy + startY);
            g.strokePolyline(previewX, previewY, previewX.length);
            g.translate(-cx, -cy - startY);
            g.setLineDashes(null);

            // velocity arrow
            double vecLen = Math.clamp(v / getSpeedMode().getMaxLinearVelocity(), -1, 1) * 76;
            if (Math.abs(vecLen) > 4) {
                double ex = cx;
                double ey = cy - vecLen;
                g.setStroke(Color.rgb(64, 212, 255, 0.28));
                g.setLineWidth(7.0);
                g.setLineCap(StrokeLineCap.ROUND);
                g.strokeLine(cx, cy, ex, ey);

                g.setStroke(ACCENT_CYAN);
                g.setLineWidth(2.6);
                g.strokeLine(cx, cy, ex, ey);

                double dir = Math.signum(vecLen);
                g.setFill(ACCENT_CYAN);
                g.fillPolygon(
                        new double[]{ex, ex - 6, ex + 6},
                        new double[]{ey - dir * 8, ey + dir * 2, ey + dir * 2}, 3);
            }
            g.restore();
        }

        private void drawRover(GraphicsContext g, double cx, double cy) {
            g.save();
            g.translate(cx, cy);
            g.rotate(getRoverRotation());

            // Ground shadow
            g.setFill(Color.rgb(0, 0, 0, 0.45));
            g.fillOval(-42, -26, 84, 56);

            // left and right tracks
            drawTrack(g, -34, -30, 14, 60);
            drawTrack(g, 20, -30, 14, 60);

            // Main chassis body
            g.setFill(new LinearGradient(0, -28, 0, 28, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#2B3342")),
                    new Stop(0.5, Color.web("#1C222D")),
                    new Stop(1, Color.web("#12161E"))));
            g.fillRoundRect(-22, -26, 44, 52, 10, 10);

            g.setStroke(Color.rgb(140, 175, 210, 0.45));
            g.setLineWidth(1.4);
            g.setLineJoin(StrokeLineJoin.ROUND);
            g.strokeRoundRect(-22, -26, 44, 52, 10, 10);

            // Top chamfer panel
            g.setFill(Color.web("#232A37"));
            g.fillRoundRect(-15, -16, 30, 34, 6, 6);

            // front light bar, cyan when ready and red when stopped
            Color led = emergencyStopped ? Color.web("#FF453A") : ACCENT_CYAN;
            g.setFill(led.deriveColor(0, 1, 1, 0.35));
            g.fillRoundRect(-14, -25, 28, 6, 3, 3);
            g.setFill(led);
            g.fillRoundRect(-11, -24, 22, 3, 1.5, 1.5);

            g.restore();
        }

        private void drawTrack(GraphicsContext g, double x, double y, double w, double h) {
            g.setFill(Color.web("#161A22"));
            g.fillRoundRect(x, y, w, h, 6, 6);
            g.setStroke(Color.rgb(120, 140, 165, 0.35));
            g.setLineWidth(1.1);
            g.strokeRoundRect(x, y, w, h, 6, 6);
            // Track treads
            g.setStroke(Color.rgb(90, 108, 130, 0.45));
            for (double ty = y + 6; ty < y + h - 4; ty += 7) {
                g.strokeLine(x + 2, ty, x + w - 2, ty);
            }
        }

        private final Canvas canvas = new Canvas();
        private final double[] previewX = new double[31];
        private final double[] previewY = new double[31];
    }

    private static final String STYLESHEET = TeleopPage.class.getResource("teleop.css").toExternalForm();
    private static final String SURFACE = "teleop-surface";
    private static final PseudoClass STOPPED_STATE = PseudoClass.getPseudoClass("stopped");
    private static final Color ACCENT_CYAN = Color.web("#38D6FF");
    private static final double PIXELS_PER_METER = 60.0;
    private static final double GRID_CELL = 0.5;
    private static final int GRID_MAJOR_EVERY = 5;
    private static final Color GRID_MINOR = Color.rgb(120, 160, 210, 0.08);
    private static final Color GRID_MAJOR = Color.rgb(120, 160, 210, 0.17);
    private static final double ROVER_NOSE = 30;
    private static final Font COMPASS_FONT = Font.font(10);
    private static final String[] CARDINALS = {"N", "E", "S", "W"};
    private static final double TRAIL_SECONDS = 4.0;
    private static final double TRAIL_INTERVAL = 0.04;
    private static final int TRAIL_CAPACITY = 128;
    private static final Color[] TRAIL_SHADES = createTrailShades(12);

    private final StackPane content = new StackPane();
    private final RoverViewport viewport = new RoverViewport();
    private final BorderPane overlay = new BorderPane();
    private final HBox topRow = new HBox(8);
    private final IconButton close = new IconButton(Icons.CLOSE, button -> MobileRoot.of(button).back());
    private final IconButton look = AppearanceButton.create();
    private final IconButton info = new IconButton(Icons.INFO, DemoButtons::showInfo);
    private final SegmentedControl viewMode = new SegmentedControl("Sim", "Camera");
    private final SegmentedControl speedMode = new SegmentedControl("Slow", "Normal");
    private final Joystick driveStick = new Joystick();
    private final Joystick steerStick = new Joystick();
    private final Label driveReadout = new Label("0.00 m/s");
    private final Label steerReadout = new Label("0.00 rad/s");
    private final Button stopButton = new Button("STOP");
    private final Label deadmanLabel = new Label("Hold sticks to drive");
    private final AnimationTimer loop = new AnimationTimer() {
        @Override
        public void handle(long now) {
            stepSimulation(now);
        }
    };

    private CameraView cameraPreview;
    private boolean shown;
    private boolean emergencyStopped;
    private boolean loopRunning;
    private long lastFrameNanos;
    private double linearVelocity;
    private double angularVelocity;
    private double heading;
    private double positionX;
    private double positionY;
    private double driveTime;
    private final double[] trailX = new double[TRAIL_CAPACITY];
    private final double[] trailY = new double[TRAIL_CAPACITY];
    private final double[] trailTime = new double[TRAIL_CAPACITY];
    private int trailHead;
    private int trailCount;
    private boolean useSynthetic;
    private double syntheticDrive;
    private double syntheticSteer;

}
