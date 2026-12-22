package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point3D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobilefx.controls.AssistChip;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.FloatingToolbar;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Styles;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The T8 actuator standing on a floor grid in a 3D view over the page's surface (viewer3d.css).
 * <ul>
 * <li>One finger or the mouse turns it.
 * <li>Two fingers, the secondary button, or shift move it.
 * <li>A pinch or the wheel zooms.
 * <li>A double tap or the home button goes back to the home view.
 * </ul>
 * A card at the bottom turns it to the Front, Top, or Iso preset at its distance until a finger turns it. Iso is the
 * home view. The card also spins it as a turntable until anything else moves it or the page is left. On a phone with
 * an orientation sensor, tilt makes the phone a window onto it, until a finger, a preset, home, the turntable, or
 * leaving the page ends it. A chip at the top opens a sheet of its specs.
 * <p>
 * The controls are the platform's, so iOS and Android differ in the stylesheets only.
 */
@Reachable(resources = {"viewer3d.css", "t8-actuator.mesh"})
final class ViewerPage extends Page {

    ViewerPage() {
        super("3D Viewer");
        // the file is z up in metres, the scene y down in millimetres
        var model = new Group(parts.toArray(MeshView[]::new));
        model.getTransforms().addAll(new Rotate(90, Rotate.X_AXIS), new Scale(MM, MM, MM));
        var bounds = model.getBoundsInParent();
        var center = new Point3D((bounds.getMinX() + bounds.getMaxX()) / 2, (bounds.getMinY() + bounds.getMaxY()) / 2,
                (bounds.getMinZ() + bounds.getMaxZ()) / 2);
        orbit = new OrbitCamera(center, HOME_AZIMUTH, HOME_ELEVATION, HOME_DISTANCE);

        // no lights, so that JavaFX's default light at the camera shades it
        var world = new Group(model, grid(center));
        view = new ViewerScene(world);
        view.setFill(Color.TRANSPARENT);
        view.setCamera(orbit.getCamera());
        view.setManaged(false);

        InvalidationListener colors = obs -> takeGridColor();
        view.gridColorProperty().addListener(colors);
        view.surfaceColorProperty().addListener(colors);

        for (int i = 0; i < PRESETS.length; i++) {
            double[] angles = PRESET_ANGLES[i];
            var segment = new ToggleButton(PRESETS[i]);
            segment.setOnAction(event -> {
                tilt.setSelected(false);
                orbit.turnTo(angles[0], angles[1]);
            });
            presets.getSegments().add(segment);
        }
        presets.setSelectedIndex(HOME_PRESET);
        presets.getStyleClass().add("viewer3d-presets");
        presets.getStylesheets().add(STYLESHEET);
        turntable.setToggleable(true);
        turntable.setAccessibleText("Turntable");
        turntable.selectedProperty().addListener((obs, old, on) -> {
            if (on && !orbit.spinningProperty().get()) {
                tilt.setSelected(false);
                orbit.spin();
                presets.setSelectedIndex(-1);
            } else if (!on) {
                orbit.stop();
            }
        });
        orbit.spinningProperty().addListener((obs, old, on) -> turntable.setSelected(on));
        tilt.setToggleable(true);
        tilt.setAccessibleText("Tilt with phone");
        tilt.selectedProperty().addListener((obs, old, on) -> {
            if (on) {
                turntable.setSelected(false);
                orbit.stop();
                presets.setSelectedIndex(-1);
                tiltTurn = null;
                MobileSensors.start(Sensor.ORIENTATION, TILT_HZ, this::onTilt);
            } else {
                MobileSensors.stop(Sensor.ORIENTATION);
                orbit.level();
            }
        });
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var controls = MobileSensors.isAvailable(Sensor.ORIENTATION) ? new FloatingToolbar(presets, spacer, tilt, turntable)
                : new FloatingToolbar(presets, spacer, turntable);

        specs = specs(bounds);
        summary.setIcon(Icons.INFO);
        summary.setText("T8 actuator · A-2475-08 · 575 g");
        summary.getStyleClass().add(Styles.ELEVATED);
        summary.setOnAction(event -> specs.show(summary));
        StackPane.setAlignment(summary, Pos.TOP_LEFT);
        StackPane.setMargin(summary, new Insets(16));
        // the model under the home indicator, the summary out of the system bars
        safeAreaProperty().addListener((obs, old, insets) -> StackPane.setMargin(summary, new Insets(16 + insets.getTop(),
                16 + insets.getRight(), 16, 16 + insets.getLeft())));
        keepTouches(controls);
        keepTouches(summary);

        content.getStyleClass().add("viewer3d");
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(view, summary);
        content.addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
        content.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::dragged);
        content.addEventHandler(MouseEvent.MOUSE_RELEASED, this::released);
        content.addEventHandler(TouchEvent.ANY, this::touched);
        content.addEventHandler(ScrollEvent.SCROLL, this::scrolled);
        content.addEventHandler(ZoomEvent.ZOOM, this::zoomed);
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                tilt.setSelected(false);
                orbit.stop();
            }
        });

        var reset = new IconButton(Icons.HOME, this::reset);
        reset.setAccessibleText("Reset view");
        getTopAppBar().getActions().add(reset);
        setFloatingToolbar(controls);
        setContent(content);
        setExtendsUnderSystemBars(true);
    }

    OrbitCamera getOrbit() {
        return orbit;
    }

    StackPane getView() {
        return content;
    }

    SegmentedControl getPresets() {
        return presets;
    }

    IconButton getTurntable() {
        return turntable;
    }

    AssistChip getSummary() {
        return summary;
    }

    BottomSheet getSpecs() {
        return specs;
    }

    IconButton getTilt() {
        return tilt;
    }

    /**
     * Turns the view with the phone as a window onto the model, smoothed. The camera takes the phone's whole
     * orientation, so it looks where the screen's back points, with the screen's top up. It looks from the side while
     * the phone is upright, from above while it lies flat, and on over the top. The model stays level as the phone
     * rolls. Only the turn about the vertical is relative: it circles the model from the azimuth where the tilt
     * started.
     *
     * @param rotation [deg] the interface's turn on the phone, MobilePlatform.getDisplayRotation. It keeps the screen's
     *                 top as the view's top at any interface rotation.
     * @param w [1] the orientation's quaternion from the phone, x to the right, y up the screen and z out of it, to a
     *          frame with z up
     */
    void applyTiltSample(int rotation, double w, double x, double y, double z) {
        // no orientation in a zero or broken sample, and a NaN view would never move again
        double norm = w * w + x * x + y * y + z * z;
        if (!(norm > 0 && Double.isFinite(norm))) {
            return;
        }
        // the screen's axes are the phone's turned back by the rotation about z
        var screen = Orientation.about(-rotation, 0, 0, 1);
        var camera = SENSORS_TO_SCENE.times(new Orientation(w, x, y, z)).times(screen).times(CAMERA_TO_SCREEN);
        if (tiltTurn == null) {
            tiltTurn = Orientation.about(orbit.getAzimuth() - OrbitCamera.headingOf(camera), 0, 1, 0);
            tiltView = tiltShown = orbit.getOrientation();
        }
        tiltView = tiltView.toward(tiltTurn.times(camera), TILT_SMOOTHING);
        if (tiltView.degreesTo(tiltShown) >= TILT_REST) {
            tiltShown = tiltView;
            orbit.lookAlong(tiltView);
        }
    }

    // on the sensors' thread: the latest sample, taken on the FX thread at most once per pulse
    private void onTilt(long nanos, double w, double x, double y, double z) {
        if (sample.getAndSet(new double[]{w, x, y, z}) == null) {
            Platform.runLater(() -> {
                double[] q = sample.getAndSet(null);
                if (tilt.isSelected()) {
                    applyTiltSample(MobilePlatform.getDisplayRotation(), q[0], q[1], q[2], q[3]);
                }
            });
        }
    }

    // the home view is the Iso preset's
    private void reset() {
        tilt.setSelected(false);
        orbit.reset();
        presets.setSelectedIndex(HOME_PRESET);
    }

    private void pressed(MouseEvent event) {
        tilt.setSelected(false);
        pressX = lastX = event.getSceneX();
        pressY = lastY = event.getSceneY();
        moved = false;
    }

    // a finger that stays within the slop is a tap, and two fingers leave the mouse's drags alone until all lift
    private void dragged(MouseEvent event) {
        double dx = event.getSceneX() - lastX;
        double dy = event.getSceneY() - lastY;
        lastX = event.getSceneX();
        lastY = event.getSceneY();
        moved |= Math.hypot(lastX - pressX, lastY - pressY) > TAP_SLOP;
        if (twoFingers || !moved) {
            return;
        }
        if (event.isSecondaryButtonDown() || event.isMiddleButtonDown() || event.isShiftDown()) {
            orbit.pan(dx, dy, shorterSide());
        } else {
            orbit.orbit(dx, dy);
            presets.setSelectedIndex(-1);
        }
    }

    private double shorterSide() {
        return Math.min(content.getWidth(), content.getHeight());
    }

    private void released(MouseEvent event) {
        if (event.getClickCount() == 2 && !moved && !twoFingers) {
            reset();
        }
    }

    // The fingers' middle moves the pivot and their spread zooms at once. A finger more or less starts from where
    // they are, a first one starts anew.
    private void touched(TouchEvent event) {
        if (event.getEventType() == TouchEvent.TOUCH_PRESSED && event.getTouchCount() == 1) {
            twoFingers = false;
            fingers = 0;
        }
        int count = 0;
        double x = 0;
        double y = 0;
        for (TouchPoint point : event.getTouchPoints()) {
            if (point.getState() != TouchPoint.State.RELEASED) {
                count++;
                x += point.getSceneX();
                y += point.getSceneY();
            }
        }
        if (count >= 2) {
            x /= count;
            y /= count;
            double spread = 0;
            for (TouchPoint point : event.getTouchPoints()) {
                if (point.getState() != TouchPoint.State.RELEASED) {
                    spread += Math.hypot(point.getSceneX() - x, point.getSceneY() - y);
                }
            }
            if (count == fingers && spread > 0 && fingerSpread > 0) {
                orbit.pan(x - fingerX, y - fingerY, shorterSide());
                orbit.zoom(spread / fingerSpread);
            }
            twoFingers = true;
            fingerX = x;
            fingerY = y;
            fingerSpread = spread;
        }
        fingers = count;
    }

    // the wheel or a trackpad, a touch screen's scrolls and zooms come from the touches
    private void scrolled(ScrollEvent event) {
        if (!event.isDirect() && !event.isInertia() && event.getDeltaY() != 0) {
            orbit.zoom(Math.exp(event.getDeltaY() * ZOOM_PER_PIXEL));
            event.consume();
        }
    }

    private void zoomed(ZoomEvent event) {
        if (!event.isDirect() && !event.isInertia()) {
            orbit.zoom(event.getZoomFactor());
            event.consume();
        }
    }

    // HEBI's T-Series catalog for the variants and the mass, the size of the model as it stands
    private static BottomSheet specs(Bounds bounds) {
        var size = String.format(Locale.ROOT, "%.0f × %.0f × %.0f mm", bounds.getWidth(), bounds.getDepth(), bounds.getHeight());
        var actuator = new ListGroup(null,
                row("Part number", "A-2475-08"),
                row("Mass", "575 g"),
                row("Size", size),
                row("Current at 24 V", "1.5 A, 3.8 A peak"));
        var variants = new ListGroup("Variants",
                variant("T8-3+", "8 N·m peak, 4 N·m continuous", "110 RPM"),
                variant("T8-9+", "23 N·m peak, 10 N·m continuous", "39 RPM"),
                variant("T8-16+", "44 N·m peak, 20 N·m continuous", "20 RPM"));
        return new BottomSheet("T8 actuator").detents(BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .content(actuator).content(variants);
    }

    private static ListItem row(String title, String value) {
        var row = new ListItem(title);
        row.setValue(value);
        return row;
    }

    private static ListItem variant(String title, String torque, String speed) {
        var row = new ListItem(title, torque);
        row.setValue(speed);
        return row;
    }

    // touches on the controls stay off the view
    private static void keepTouches(Node node) {
        node.addEventHandler(MouseEvent.ANY, Event::consume);
        node.addEventHandler(TouchEvent.ANY, Event::consume);
        node.addEventHandler(ScrollEvent.ANY, Event::consume);
        node.addEventHandler(ZoomEvent.ANY, Event::consume);
    }

    // an unlit color, so that the floor shows as the theme's at any angle, a translucent one over the surface
    private void takeGridColor() {
        var line = view.gridColorProperty().get();
        var pixel = new WritableImage(1, 1);
        var opaque = Color.color(line.getRed(), line.getGreen(), line.getBlue());
        pixel.getPixelWriter().setColor(0, 0, view.surfaceColorProperty().get().interpolate(opaque, line.getOpacity()));
        gridMaterial.setSelfIlluminationMap(pixel);
    }

    // thin quads on the floor around the model's middle, just below it so that its base does not fight them
    private MeshView grid(Point3D center) {
        var mesh = new TriangleMesh();
        mesh.getTexCoords().addAll(0, 0);
        double half = CELLS * CELL / 2;
        for (int i = 0; i <= CELLS; i++) {
            double at = -half + i * CELL;
            line(mesh, center.getX() + at, center.getZ() - half, center.getX() + at, center.getZ() + half);
            line(mesh, center.getX() - half, center.getZ() + at, center.getX() + half, center.getZ() + at);
        }
        var grid = new MeshView(mesh);
        grid.setCullFace(CullFace.NONE);
        grid.setMaterial(gridMaterial);
        grid.setMouseTransparent(true);
        return grid;
    }

    private static void line(TriangleMesh mesh, double x0, double z0, double x1, double z1) {
        double length = Math.hypot(x1 - x0, z1 - z0);
        float nx = (float) (-(z1 - z0) / length * LINE / 2);
        float nz = (float) ((x1 - x0) / length * LINE / 2);
        int first = mesh.getPoints().size() / 3;
        mesh.getPoints().addAll(
                (float) x0 - nx, FLOOR, (float) z0 - nz,
                (float) x0 + nx, FLOOR, (float) z0 + nz,
                (float) x1 + nx, FLOOR, (float) z1 + nz,
                (float) x1 - nx, FLOOR, (float) z1 - nz);
        mesh.getFaces().addAll(first, 0, first + 1, 0, first + 2, 0, first, 0, first + 2, 0, first + 3, 0);
    }

    private static final String STYLESHEET = ViewerPage.class.getResource("viewer3d.css").toExternalForm();
    // [mm/m]
    private static final double MM = 1000;
    // the floor's cells
    private static final int CELLS = 10;
    // [mm] a floor cell
    private static final double CELL = 20;
    // [mm] a floor line
    private static final double LINE = 0.6;
    // [mm] the floor, just below the base
    private static final float FLOOR = 0.1f;
    // [deg] the home view's azimuth
    private static final double HOME_AZIMUTH = 115;
    // [deg] the home view's elevation
    private static final double HOME_ELEVATION = 55;
    // [mm] the home view's distance
    private static final double HOME_DISTANCE = 200;
    // [1/px] of the wheel
    private static final double ZOOM_PER_PIXEL = 0.004;
    private static final double TAP_SLOP = 8;
    // [deg, deg] Top as high as a finger turns it, Iso the home view
    private static final String[] PRESETS = {"Front", "Top", "Iso"};
    private static final double[][] PRESET_ANGLES = {{0, 0}, {0, OrbitCamera.MAX_ELEVATION}, {HOME_AZIMUTH, HOME_ELEVATION}};
    private static final int HOME_PRESET = 2;
    // after SF Symbols' rotate.3d, an arrow circling an upright axis
    private static final Icon TURNTABLE = Icon.ofPath("turntable", "Turntable", "M17.2 17.3A9 4 0 1 1 21 14"
            + "M18.5 12.5l2.5 2 2-2.5M12 3v11");
    // a phone between two arcs, rocking
    private static final Icon TILT = Icon.ofPath("tilt", "Tilt with phone", "M10 4h4a1.5 1.5 0 0 1 1.5 1.5v13"
            + "a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-13A1.5 1.5 0 0 1 10 4zM4.5 8.5a8 8 0 0 0 0 7M19.5 8.5a8 8 0 0 1 0 7");
    // [Hz] the orientation's rate
    private static final double TILT_HZ = 60;
    // [1] the share of the way to a new pose per sample
    private static final double TILT_SMOOTHING = 0.25;
    // [deg] a change too small to show
    private static final double TILT_REST = 0.05;
    // the sensors' frame, z up, into the scene's, y down
    private static final Orientation SENSORS_TO_SCENE = Orientation.about(90, 1, 0, 0);
    // the screen's axes, x right, y up and z out of it, into the camera's, x right, y down and z where it looks
    private static final Orientation CAMERA_TO_SCREEN = Orientation.about(180, 1, 0, 0);

    private final List<MeshView> parts = MeshFile.load(ViewerPage.class, "t8-actuator.mesh");
    private final PhongMaterial gridMaterial = new PhongMaterial(Color.BLACK);
    private final SegmentedControl presets = new SegmentedControl();
    private final IconButton turntable = new IconButton(TURNTABLE, () -> {});
    private final IconButton tilt = new IconButton(TILT, () -> {});
    // the sensors' latest quaternion as a whole, w first, null once taken
    private final AtomicReference<double[]> sample = new AtomicReference<>();
    // the turn about the vertical that keeps the azimuth where the tilt started, null before its first sample
    private Orientation tiltTurn;
    // the smoothed view
    private Orientation tiltView;
    // the view last shown
    private Orientation tiltShown;
    private final AssistChip summary = new AssistChip();
    private final BottomSheet specs;
    private final OrbitCamera orbit;
    private final ViewerScene view;
    private final StackPane content = new StackPane() {
        @Override
        protected void layoutChildren() {
            view.setWidth(getWidth());
            view.setHeight(getHeight());
            orbit.setWide(getWidth() > getHeight());
            super.layoutChildren();
        }
    };
    private double pressX;
    private double pressY;
    private double lastX;
    private double lastY;
    private boolean moved;
    private boolean twoFingers;
    private int fingers;
    private double fingerX;
    private double fingerY;
    private double fingerSpread;

}
