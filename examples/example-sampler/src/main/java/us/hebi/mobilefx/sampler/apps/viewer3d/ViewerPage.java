package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.geometry.Insets;
import javafx.geometry.Point3D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.CullFace;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Tag;

import java.util.List;

/**
 * The T8 actuator standing on a floor grid in a 3D view over the page's surface (viewer3d.css): one finger or the mouse
 * turns it, two fingers, the secondary button or shift move it, a pinch or the wheel zooms, and a double tap or the
 * home button goes back to the home view
 */
@Reachable(resources = {"viewer3d.css", "t8-actuator.mesh"})
final class ViewerPage extends Page {

    ViewerPage() {
        super("T8 actuator");
        // the file is z up in metres, the scene y down in millimetres
        var model = new Group(parts.toArray(MeshView[]::new));
        model.getTransforms().addAll(new Rotate(90, Rotate.X_AXIS), new Scale(MM, MM, MM));
        var bounds = model.getBoundsInParent();
        var center = new Point3D((bounds.getMinX() + bounds.getMaxX()) / 2, (bounds.getMinY() + bounds.getMaxY()) / 2,
                (bounds.getMinZ() + bounds.getMaxZ()) / 2);
        orbit = new OrbitCamera(center, HOME_AZIMUTH, HOME_ELEVATION, HOME_DISTANCE);

        // no lights, so that JavaFX's default light at the camera shades it as in Scope
        var world = new Group(model, grid(center));
        view = new SubScene(world, 1, 1, true, SceneAntialiasing.BALANCED);
        view.setFill(Color.TRANSPARENT);
        view.setCamera(orbit.getCamera());
        view.setManaged(false);

        swatch.getStyleClass().add("viewer3d-grid");
        swatch.setManaged(false);
        swatch.backgroundProperty().addListener(obs -> takeGridColor());
        content.backgroundProperty().addListener(obs -> takeGridColor());

        var part = new Tag(Tag.Kind.MUTED, "A-2475");
        StackPane.setAlignment(part, Pos.BOTTOM_LEFT);
        StackPane.setMargin(part, new Insets(16));
        content.getStyleClass().add("viewer3d");
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(swatch, view, part);
        content.addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
        content.addEventHandler(MouseEvent.MOUSE_DRAGGED, this::dragged);
        content.addEventHandler(MouseEvent.MOUSE_RELEASED, this::released);
        content.addEventHandler(TouchEvent.ANY, this::touched);
        content.addEventHandler(ScrollEvent.SCROLL, this::scrolled);
        content.addEventHandler(ZoomEvent.ZOOM, this::zoomed);

        var reset = new IconButton(Icons.HOME, orbit::reset);
        reset.setAccessibleText("Reset view");
        getTopAppBar().getActions().add(reset);
        setContent(content);
    }

    OrbitCamera getOrbit() {
        return orbit;
    }

    List<MeshView> getParts() {
        return parts;
    }

    StackPane getView() {
        return content;
    }

    private void pressed(MouseEvent event) {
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
            orbit.pan(dx, dy, content.getWidth());
        } else {
            orbit.orbit(dx, dy);
        }
    }

    private void released(MouseEvent event) {
        if (event.getClickCount() == 2 && !moved && !twoFingers) {
            orbit.reset();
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
                orbit.pan(x - fingerX, y - fingerY, content.getWidth());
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

    // an unlit color, so that the floor shows as the theme's at any angle, a translucent one over the surface
    private void takeGridColor() {
        if (fill(swatch) instanceof Color line && fill(content) instanceof Color surface) {
            var pixel = new WritableImage(1, 1);
            var opaque = Color.color(line.getRed(), line.getGreen(), line.getBlue());
            pixel.getPixelWriter().setColor(0, 0, surface.interpolate(opaque, line.getOpacity()));
            gridMaterial.setSelfIlluminationMap(pixel);
        }
    }

    private static Paint fill(Region region) {
        var background = region.getBackground();
        return background == null || background.getFills().isEmpty() ? null : background.getFills().get(0).getFill();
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
    // [mm/m], the floor's cells and lines [mm] just below the base, the home view [deg, deg, mm], [1/px] of the wheel
    private static final double MM = 1000;
    private static final int CELLS = 10;
    private static final double CELL = 20;
    private static final double LINE = 0.6;
    private static final float FLOOR = 0.1f;
    private static final double HOME_AZIMUTH = -30;
    private static final double HOME_ELEVATION = 25;
    private static final double HOME_DISTANCE = 320;
    private static final double ZOOM_PER_PIXEL = 0.004;
    private static final double TAP_SLOP = 8;

    private final List<MeshView> parts = MeshFile.load(ViewerPage.class, "t8-actuator.mesh");
    private final PhongMaterial gridMaterial = new PhongMaterial(Color.BLACK);
    private final Region swatch = new Region();
    private final OrbitCamera orbit;
    private final SubScene view;
    private final StackPane content = new StackPane() {
        @Override
        protected void layoutChildren() {
            view.setWidth(getWidth());
            view.setHeight(getHeight());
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
