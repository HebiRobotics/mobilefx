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
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shows a T8 actuator on a floor grid in a 3D view (viewer3d.css). The background is the surface color of the page.
 * <ul>
 * <li>One finger or the mouse turns the model.
 * <li>Two fingers, the secondary button, or shift move the model.
 * <li>A pinch or the wheel zooms.
 * <li>A double tap or the home button goes back to the home view.
 * </ul>
 * The toolbar at the bottom has presets and toggles:
 * <ul>
 * <li>Front, Top, and Iso turn the model without changing the distance. Iso has the same angles as the home view.
 * <li>The turntable spins the model until something else moves it or the user leaves the page.
 * <li>Tilt turns the phone into a window onto the model. This needs a phone with an orientation sensor. It ends when
 * the user touches the model, selects a preset, the home view, or the turntable, or leaves the page.
 * </ul>
 * A chip at the top opens a sheet with the specs. All controls come from the platform theme, so iOS and Android only
 * differ in the stylesheets.
 */
@Reachable(resources = {"viewer3d.css", "t8-actuator.mesh"})
public final class ViewerPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("3D Viewer", Icons.VISIBILITY, new ViewerPage());
        return shell;
    }

    ViewerPage() {
        super("3D Viewer");
        // the file is z up in meters, and the scene is y down in millimeters
        var model = new Group(parts.toArray(MeshView[]::new));
        model.getTransforms().addAll(new Rotate(90, Rotate.X_AXIS), new Scale(MM, MM, MM));
        var bounds = model.getBoundsInParent();
        var center = new Point3D((bounds.getMinX() + bounds.getMaxX()) / 2, (bounds.getMinY() + bounds.getMaxY()) / 2,
                (bounds.getMinZ() + bounds.getMaxZ()) / 2);
        orbit = new OrbitCamera(center, HOME_AZIMUTH, HOME_ELEVATION, HOME_DISTANCE);

        // no lights, so the model is shaded by the default light that JavaFX puts at the camera
        var world = new Group(model, createGrid(center));
        view = new ViewerScene(world);
        view.setFill(Color.TRANSPARENT);
        view.setCamera(orbit.getCamera());
        view.setManaged(false);

        InvalidationListener colors = obs -> updateGridColor();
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
                orbit.returnToUpright();
            }
        });
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var controls = MobileSensors.isAvailable(Sensor.ORIENTATION) ? new FloatingToolbar(presets, spacer, tilt, turntable)
                : new FloatingToolbar(presets, spacer, turntable);

        specs = createSpecs(bounds);
        summary.setIcon(Icons.INFO);
        summary.setText("T8 actuator · A-2475-08 · 575 g");
        summary.getStyleClass().add(Styles.ELEVATED);
        summary.setOnAction(event -> specs.show(summary));
        StackPane.setAlignment(summary, Pos.TOP_LEFT);
        StackPane.setMargin(summary, new Insets(16));
        // the model also covers the area under the home indicator, but the summary stays out of the system bars
        safeAreaProperty().addListener((obs, old, insets) -> StackPane.setMargin(summary, new Insets(16 + insets.getTop(),
                16 + insets.getRight(), 16, 16 + insets.getLeft())));
        consumeInputEvents(controls);
        consumeInputEvents(summary);

        content.getStyleClass().add("viewer3d");
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(view, summary);
        content.addEventHandler(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        content.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        content.addEventHandler(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
        content.addEventHandler(TouchEvent.ANY, this::onTouch);
        content.addEventHandler(ScrollEvent.SCROLL, this::onScroll);
        content.addEventHandler(ZoomEvent.ZOOM, this::onZoom);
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
     * Turns the view with the phone, as if the phone were a window onto the model. The movement is smoothed.
     * <p>
     * The camera uses the full orientation of the phone. It looks in the direction of the back of the screen, with the
     * top of the screen up. This is from the side while the phone is upright, from above while it lies flat, and it can
     * also go over the top. The model stays level when the phone rolls. Only the rotation around the vertical axis is
     * relative, because it starts at the azimuth where the tilt began.
     *
     * @param rotation [deg] the rotation of the interface on the phone, see MobilePlatform.getDisplayRotation. It keeps
     *                 the top of the screen at the top of the view in every orientation.
     * @param w [1] the quaternion of the orientation sensor. It rotates from the frame of the phone (x to the right, y
     *          up the screen, and z out of it) to a frame with z up.
     */
    void applyTiltSample(int rotation, double w, double x, double y, double z) {
        // A zero or broken sample has no orientation. If the view ever became NaN, it would never move again.
        double norm = w * w + x * x + y * y + z * z;
        if (!(norm > 0 && Double.isFinite(norm))) {
            return;
        }
        // the axes of the screen are the axes of the phone, turned back around z by the rotation of the interface
        var screen = Quaternion.createRotation(-rotation, 0, 0, 1);
        var camera = SENSORS_TO_SCENE.multiply(new Quaternion(w, x, y, z)).multiply(screen).multiply(CAMERA_TO_SCREEN);
        if (tiltTurn == null) {
            tiltTurn = Quaternion.createRotation(orbit.getAzimuth() - OrbitCamera.computeHeading(camera), 0, 1, 0);
            tiltView = tiltShown = orbit.getOrientation();
        }
        tiltView = tiltView.interpolate(tiltTurn.multiply(camera), TILT_SMOOTHING);
        if (tiltView.computeAngleDegrees(tiltShown) >= TILT_REST) {
            tiltShown = tiltView;
            orbit.lookAlong(tiltView);
        }
    }

    // Runs on the sensor thread. The FX thread takes the latest sample at most once per pulse.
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

    // the home view matches the Iso preset
    private void reset() {
        tilt.setSelected(false);
        orbit.reset();
        presets.setSelectedIndex(HOME_PRESET);
    }

    private void onMousePressed(MouseEvent event) {
        tilt.setSelected(false);
        pressX = lastX = event.getSceneX();
        pressY = lastY = event.getSceneY();
        moved = false;
    }

    // A finger that stays within the slop is a tap. After a touch with two fingers, mouse drags are ignored until all
    // fingers are lifted.
    private void onMouseDragged(MouseEvent event) {
        double dx = event.getSceneX() - lastX;
        double dy = event.getSceneY() - lastY;
        lastX = event.getSceneX();
        lastY = event.getSceneY();
        moved |= Math.hypot(lastX - pressX, lastY - pressY) > TAP_SLOP;
        if (twoFingers || !moved) {
            return;
        }
        if (event.isSecondaryButtonDown() || event.isMiddleButtonDown() || event.isShiftDown()) {
            orbit.pan(dx, dy, getShorterSide());
        } else {
            orbit.orbit(dx, dy);
            presets.setSelectedIndex(-1);
        }
    }

    private double getShorterSide() {
        return Math.min(content.getWidth(), content.getHeight());
    }

    private void onMouseReleased(MouseEvent event) {
        if (event.getClickCount() == 2 && !moved && !twoFingers) {
            reset();
        }
    }

    // The center of the fingers moves the pivot, and the spread zooms at the same time. When a finger is added or
    // lifted, the gesture continues from the current position. A new first finger starts over.
    private void onTouch(TouchEvent event) {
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
                orbit.pan(x - fingerX, y - fingerY, getShorterSide());
                orbit.zoom(spread / fingerSpread);
            }
            twoFingers = true;
            fingerX = x;
            fingerY = y;
            fingerSpread = spread;
        }
        fingers = count;
    }

    // Zooms with the wheel or a trackpad. The scroll and zoom events of a touch screen are ignored, because onTouch
    // handles the touches.
    private void onScroll(ScrollEvent event) {
        if (!event.isDirect() && !event.isInertia() && event.getDeltaY() != 0) {
            orbit.zoom(Math.exp(event.getDeltaY() * ZOOM_PER_PIXEL));
            event.consume();
        }
    }

    private void onZoom(ZoomEvent event) {
        if (!event.isDirect() && !event.isInertia()) {
            orbit.zoom(event.getZoomFactor());
            event.consume();
        }
    }

    // The variants and the mass are from the T-Series catalog of HEBI. The size is computed from the model.
    private static BottomSheet createSpecs(Bounds bounds) {
        var size = String.format(Locale.ROOT, "%.0f × %.0f × %.0f mm", bounds.getWidth(), bounds.getDepth(), bounds.getHeight());
        var actuator = new ListGroup(null,
                createRow("Part number", "A-2475-08"),
                createRow("Mass", "575 g"),
                createRow("Size", size),
                createRow("Current at 24 V", "1.5 A, 3.8 A peak"));
        var variants = new ListGroup("Variants",
                createVariantRow("T8-3+", "8 N·m peak, 4 N·m continuous", "110 RPM"),
                createVariantRow("T8-9+", "23 N·m peak, 10 N·m continuous", "39 RPM"),
                createVariantRow("T8-16+", "44 N·m peak, 20 N·m continuous", "20 RPM"));
        return new BottomSheet("T8 actuator").setDetents(BottomSheet.Detent.MEDIUM, BottomSheet.Detent.LARGE)
                .add(actuator).add(variants);
    }

    private static ListItem createRow(String title, String value) {
        var row = new ListItem(title);
        row.setValue(value);
        return row;
    }

    private static ListItem createVariantRow(String title, String torque, String speed) {
        var row = new ListItem(title, torque);
        row.setValue(speed);
        return row;
    }

    // keeps touches on the controls away from the view
    private static void consumeInputEvents(Node node) {
        node.addEventHandler(MouseEvent.ANY, Event::consume);
        node.addEventHandler(TouchEvent.ANY, Event::consume);
        node.addEventHandler(ScrollEvent.ANY, Event::consume);
        node.addEventHandler(ZoomEvent.ANY, Event::consume);
    }

    // An unlit color, so the floor has the same theme color at any angle. A translucent color is blended with the
    // surface.
    private void updateGridColor() {
        var line = view.gridColorProperty().get();
        var pixel = new WritableImage(1, 1);
        var opaque = Color.color(line.getRed(), line.getGreen(), line.getBlue());
        pixel.getPixelWriter().setColor(0, 0, view.surfaceColorProperty().get().interpolate(opaque, line.getOpacity()));
        gridMaterial.setSelfIlluminationMap(pixel);
    }

    // Thin quads on the floor around the center of the model. The floor is just below the base, because surfaces at the
    // same height would flicker.
    private MeshView createGrid(Point3D center) {
        var mesh = new TriangleMesh();
        mesh.getTexCoords().addAll(0, 0);
        double half = CELLS * CELL / 2;
        for (int i = 0; i <= CELLS; i++) {
            double at = -half + i * CELL;
            addLine(mesh, center.getX() + at, center.getZ() - half, center.getX() + at, center.getZ() + half);
            addLine(mesh, center.getX() - half, center.getZ() + at, center.getX() + half, center.getZ() + at);
        }
        var grid = new MeshView(mesh);
        grid.setCullFace(CullFace.NONE);
        grid.setMaterial(gridMaterial);
        grid.setMouseTransparent(true);
        return grid;
    }

    private static void addLine(TriangleMesh mesh, double x0, double z0, double x1, double z1) {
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
    // the number of floor cells along each side
    private static final int CELLS = 10;
    // [mm] the size of a floor cell
    private static final double CELL = 20;
    // [mm] the width of a floor line
    private static final double LINE = 0.6;
    // [mm] y of the floor, just below the base
    private static final float FLOOR = 0.1f;
    // [deg] the azimuth of the home view
    private static final double HOME_AZIMUTH = 115;
    // [deg] the elevation of the home view
    private static final double HOME_ELEVATION = 55;
    // [mm] the distance of the home view
    private static final double HOME_DISTANCE = 200;
    // [1/px] the zoom of the wheel
    private static final double ZOOM_PER_PIXEL = 0.004;
    private static final double TAP_SLOP = 8;
    // [deg, deg] azimuth and elevation. Top is as high as a finger can turn the view, and Iso is the home view.
    private static final String[] PRESETS = {"Front", "Top", "Iso"};
    private static final double[][] PRESET_ANGLES = {{0, 0}, {0, OrbitCamera.MAX_ELEVATION}, {HOME_AZIMUTH, HOME_ELEVATION}};
    private static final int HOME_PRESET = 2;
    // after SF Symbols' rotate.3d, an arrow circling an upright axis
    private static final Icon TURNTABLE = Icon.ofPath("turntable", "Turntable", "M17.2 17.3A9 4 0 1 1 21 14"
            + "M18.5 12.5l2.5 2 2-2.5M12 3v11");
    // a phone between two arcs, rocking
    private static final Icon TILT = Icon.ofPath("tilt", "Tilt with phone", "M10 4h4a1.5 1.5 0 0 1 1.5 1.5v13"
            + "a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-13A1.5 1.5 0 0 1 10 4zM4.5 8.5a8 8 0 0 0 0 7M19.5 8.5a8 8 0 0 1 0 7");
    // [Hz] the rate of the orientation sensor
    private static final double TILT_HZ = 60;
    // [1] the weight of a new pose in the smoothed view
    private static final double TILT_SMOOTHING = 0.25;
    // [deg] changes below this are too small to show
    private static final double TILT_REST = 0.05;
    // from the frame of the sensors (z up) to the scene (y down)
    private static final Quaternion SENSORS_TO_SCENE = Quaternion.createRotation(90, 1, 0, 0);
    // from the axes of the screen (x right, y up, z out of it) to the axes of the camera (x right, y down, z in the
    // view direction)
    private static final Quaternion CAMERA_TO_SCREEN = Quaternion.createRotation(180, 1, 0, 0);

    private final List<MeshView> parts = MeshLoader.load(ViewerPage.class, "t8-actuator.mesh");
    private final PhongMaterial gridMaterial = new PhongMaterial(Color.BLACK);
    private final SegmentedControl presets = new SegmentedControl();
    private final IconButton turntable = new IconButton(TURNTABLE, () -> {});
    private final IconButton tilt = new IconButton(TILT, () -> {});
    // the latest quaternion of the sensor with w first, or null once it has been taken
    private final AtomicReference<double[]> sample = new AtomicReference<>();
    // the rotation around the vertical axis that keeps the azimuth where the tilt started, or null before the first
    // sample
    private Quaternion tiltTurn;
    // the smoothed view
    private Quaternion tiltView;
    // the view last shown
    private Quaternion tiltShown;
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
