package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Orientation;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Circle;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polygon;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.CardGrid;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;

import java.util.List;
import java.util.function.Consumer;

/**
 * The highlight demos as cards above the list of the Showcase, like on the front pages of the App Store and the Play
 * Store. The cards are in two columns, or in one column at the largest text sizes. Each card has a still preview, and a
 * tap opens the demo or pattern (catalog-apps.css).
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = {"catalog-apps.css", "previews/maps-light.png", "previews/maps-dark.png"})
final class DemoCards extends VBox {

    DemoCards(List<SamplerPage> demos, Consumer<SamplerPage> open) {
        pages = GRID.stream().map(name -> findPage(demos, name)).toList();
        var grid = new CardGrid(pages.stream().map(page -> createCard(page, open)).toArray(Node[]::new));
        grid.getStyleClass().add("app-grid");
        // two columns if they are wide enough for the words of a title, or one column at the largest text sizes
        grid.setMaxColumns(2);
        var name = (Label) grid.getChildren().getFirst().lookup(".app-name");
        grid.minColumnWidthProperty().bind(name.fontProperty().map(font -> COLUMN_EMS * font.getSize()));
        getChildren().addAll(createSectionTitle("Demos"), grid);
        getStyleClass().add("catalog-apps");
        getStylesheets().add(STYLESHEET);
    }

    /**
     * The demos that are shown as cards, so the list below can leave them out
     */
    List<SamplerPage> getPages() {
        return pages;
    }

    /**
     * The segments that switch between the looks of the platforms, with a line of text below. They set and follow
     * {@link MobileTheme#platformProperty()}.
     */
    static Node createPlatformHeader() {
        var ios = new ToggleButton("iOS", AppearanceButton.IPHONE.create());
        var android = new ToggleButton("Material", AppearanceButton.MATERIAL.create());
        ios.setOnAction(event -> MobileTheme.setPlatform(MobileOs.IOS));
        android.setOnAction(event -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var segments = new SegmentedControl();
        segments.getSegments().addAll(ios, android);
        segments.selectedIndexProperty().bind(MobileTheme.platformProperty().map(platform -> platform.isAndroid() ? 1 : 0));
        segments.setMaxWidth(Double.MAX_VALUE);
        var line = TextRole.FOOTNOTE.createLabel("One JavaFX codebase styled for each platform.");
        line.getStyleClass().add(Styles.TEXT_MUTED);
        line.setWrapText(true);
        var header = new VBox(segments, line);
        header.getStyleClass().add("catalog-platforms");
        header.getStylesheets().add(STYLESHEET);
        return header;
    }

    private static SamplerPage findPage(List<SamplerPage> demos, String name) {
        return demos.stream().filter(page -> page.getName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No demo " + name));
    }

    /**
     * The title of a section, used for the cards and for the lists below them
     */
    static Label createSectionTitle(String text) {
        var title = TextRole.TITLE_2.createLabel(text);
        title.getStyleClass().add("app-section-title");
        title.getStylesheets().add(STYLESHEET);
        title.setWrapText(true);
        return title;
    }

    private static Card createCard(SamplerPage page, Consumer<SamplerPage> open) {
        var name = TextRole.HEADLINE.createLabel(page.getName());
        name.getStyleClass().add("app-name");
        name.setWrapText(true);
        var description = TextRole.FOOTNOTE.createLabel(page.getDescription());
        description.getStyleClass().addAll(Styles.TEXT_MUTED, "app-description");
        description.setWrapText(true);
        var card = new Card(createPreview(page.getName()), name, description);
        card.getStyleClass().add("app-card");
        card.setAccessibleText(page.getName() + ", " + page.getDescription());
        card.setOnAction(event -> open.accept(page));
        return card;
    }

    private static Node createPreview(String name) {
        return switch (name) {
            case "Native Maps" -> createMapPreview();
            case "Live Charts" -> createScaledPreview(createStepResponse(), true);
            case "Native Camera" -> createScaledPreview(createAperture(), false);
            case "3D Viewer" -> {
                var preview = createScaledPreview(createCubeInOrbit(), false);
                preview.getStyleClass().add("orbit");
                yield preview;
            }
            default -> createScaledPreview(new Group(), false);
        };
    }

    private static Preview createScaledPreview(Node drawing, boolean edgeToEdge) {
        var preview = new Preview(drawing);
        if (edgeToEdge) {
            preview.getStyleClass().add("edge-to-edge");
        }
        // scaled down on narrow cards, such as two columns of 154 px on a 360 dp phone, and scaled up on wide
        // cards
        var scale = Bindings.createDoubleBinding(() -> {
            double width = preview.getWidth() - preview.snappedLeftInset() - preview.snappedRightInset();
            double height = preview.getHeight() - preview.snappedTopInset() - preview.snappedBottomInset();
            var bounds = drawing.getLayoutBounds();
            if (width <= 0 || height <= 0 || bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
                return 1.0;
            }
            return Math.min(MAX_SCALE, Math.min(width / bounds.getWidth(), height / bounds.getHeight()));
        }, preview.widthProperty(), preview.heightProperty(), preview.paddingProperty(), drawing.layoutBoundsProperty());
        drawing.scaleXProperty().bind(scale);
        drawing.scaleYProperty().bind(scale);
        return preview;
    }

    /**
     * The preview of a card, which gets taller with the width of the card
     */
    private static final class Preview extends StackPane {

        Preview(Node... children) {
            super(children);
            getStyleClass().add("app-preview");
            setMinWidth(0);
        }

        @Override
        public Orientation getContentBias() {
            return Orientation.HORIZONTAL;
        }

        @Override
        protected double computePrefHeight(double width) {
            return width < 0 ? MIN_HEIGHT : Math.clamp(width * HEIGHT_PER_WIDTH, MIN_HEIGHT, MAX_HEIGHT);
        }

        @Override
        protected double computeMaxHeight(double width) {
            return computePrefHeight(width);
        }

    }

    // map tile that fills the whole card, with a teardrop pin
    private static Node createMapPreview() {
        var tile = new ImageRegion();
        tile.imageProperty().bind(MobileTheme.darkProperty().map(dark -> dark ? MAP_DARK : MAP_LIGHT));
        tile.getStyleClass().add("app-preview-map");
        tile.setMinWidth(0);
        tile.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        var shadow = new Ellipse(0, 14, 7.5, 2.5);
        shadow.setStroke(null);
        shadow.getStyleClass().add("app-preview-pin-shadow");

        var pin = new Path(
                new MoveTo(0, 13),
                new CubicCurveTo(-2.5, 8.5, -10.5, 2.5, -10.5, -4),
                new CubicCurveTo(-10.5, -10, -5.8, -14.5, 0, -14.5),
                new CubicCurveTo(5.8, -14.5, 10.5, -10, 10.5, -4),
                new CubicCurveTo(10.5, 2.5, 2.5, 8.5, 0, 13),
                new ClosePath());
        pin.getStyleClass().add("app-preview-pin");

        var dot = new Circle(0, -4, 3.6);
        dot.setStroke(null);
        dot.getStyleClass().add("app-preview-pin-dot");

        var preview = new Preview(tile, new Group(shadow, pin, dot));
        preview.getStyleClass().add("edge-to-edge");
        return preview;
    }

    // grid, dashed setpoint, step response with overshoot and a gradient under the curve
    private static Node createStepResponse() {
        double w = 152, h = 84;
        var grid = new Path();
        for (int i = 1; i <= 3; i++) {
            double x = w * i / 4.0;
            grid.getElements().addAll(new MoveTo(x, 6), new LineTo(x, h - 6));
        }
        for (int j = 1; j <= 2; j++) {
            double y = 6 + (h - 12) * j / 3.0;
            grid.getElements().addAll(new MoveTo(4, y), new LineTo(w - 4, y));
        }
        grid.setFill(null);
        grid.getStyleClass().add("app-preview-grid");

        var setpoint = new Path(new MoveTo(4, 28), new HLineTo(w - 4));
        setpoint.setFill(null);
        setpoint.getStyleClass().add("app-preview-setpoint");

        var fill = new Path(
                new MoveTo(4, 72),
                new HLineTo(20),
                new CubicCurveTo(32, 72, 36, 10, 50, 12),
                new CubicCurveTo(64, 14, 68, 36, 82, 33),
                new CubicCurveTo(96, 30, 102, 25, 116, 28),
                new HLineTo(w - 4),
                new LineTo(w - 4, h - 4),
                new LineTo(4, h - 4),
                new ClosePath());
        fill.setStroke(null);
        fill.getStyleClass().add("app-preview-response-fill");

        var response = new Path(
                new MoveTo(4, 72),
                new HLineTo(20),
                new CubicCurveTo(32, 72, 36, 10, 50, 12),
                new CubicCurveTo(64, 14, 68, 36, 82, 33),
                new CubicCurveTo(96, 30, 102, 25, 116, 28),
                new HLineTo(w - 4));
        response.setFill(null);
        response.getStyleClass().add("app-preview-response");

        return new Group(grid, setpoint, fill, response);
    }

    // shutter of six blades in the accent color around the lens opening
    private static Node createAperture() {
        double cx = 66, cy = 36, ring = 31, blade = 28.5, hole = 11;
        var lens = new Circle(cx, cy, ring);
        lens.getStyleClass().add("app-preview-lens");

        var opening = new Polygon();
        var bladesGroup = new Group();
        var seams = new Path();
        double[] hx = new double[6], hy = new double[6];
        double[] ox = new double[6], oy = new double[6];
        for (int i = 0; i < 6; i++) {
            double a0 = Math.toRadians(i * 60 + 30);
            double a1 = Math.toRadians(i * 60 + 90);
            double x0 = hole * Math.cos(a0), y0 = hole * Math.sin(a0);
            double x1 = hole * Math.cos(a1), y1 = hole * Math.sin(a1);
            hx[i] = cx + x0;
            hy[i] = cy + y0;
            opening.getPoints().addAll(hx[i], hy[i]);
            double dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy);
            dx /= len;
            dy /= len;
            double b = x1 * dx + y1 * dy;
            double t = -b + Math.sqrt(b * b - (x1 * x1 + y1 * y1 - blade * blade));
            ox[i] = cx + x1 + t * dx;
            oy[i] = cy + y1 + t * dy;
            seams.getElements().addAll(new MoveTo(hx[i], hy[i]), new LineTo(ox[i], oy[i]));
        }
        for (int i = 0; i < 6; i++) {
            int next = (i + 1) % 6;
            double aStart = Math.atan2(oy[i] - cy, ox[i] - cx);
            double aEnd = Math.atan2(oy[next] - cy, ox[next] - cx);
            if (aEnd < aStart) {
                aEnd += 2 * Math.PI;
            }
            double aMid = (aStart + aEnd) / 2;
            var poly = new Polygon(
                    hx[i], hy[i],
                    ox[i], oy[i],
                    cx + blade * Math.cos(aMid), cy + blade * Math.sin(aMid),
                    ox[next], oy[next],
                    hx[next], hy[next]);
            poly.setStroke(null);
            poly.getStyleClass().add(i % 2 == 0 ? "app-preview-blade-a" : "app-preview-blade-b");
            bladesGroup.getChildren().add(poly);
        }
        seams.setFill(null);
        seams.getStyleClass().add("app-preview-blades");

        opening.setStroke(null);
        opening.getStyleClass().add("app-preview-opening");

        var glint = new Circle(cx - 3.2, cy - 3.2, 2.4);
        glint.setStroke(null);
        glint.getStyleClass().add("app-preview-glint");

        var outerRing = new Circle(cx, cy, ring);
        outerRing.setFill(null);
        outerRing.getStyleClass().add("app-preview-lens-ring");

        return new Group(lens, bladesGroup, seams, opening, glint, outerRing);
    }

    // isometric cube on a floor grid with an orbit arc
    private static Node createCubeInOrbit() {
        double cx = 66, cy = 42;
        var grid = new Path();
        double gx = 16, gy = 7.5;
        for (int i = -2; i <= 2; i++) {
            double x0 = cx + i * gx - 2 * gx, y0 = cy + 16 + i * gy + 2 * gy;
            double x1 = cx + i * gx + 2 * gx, y1 = cy + 16 + i * gy - 2 * gy;
            grid.getElements().addAll(new MoveTo(x0, y0), new LineTo(x1, y1));
            double x2 = cx - i * gx - 2 * gx, y2 = cy + 16 + i * gy - 2 * gy;
            double x3 = cx - i * gx + 2 * gx, y3 = cy + 16 + i * gy + 2 * gy;
            grid.getElements().addAll(new MoveTo(x2, y2), new LineTo(x3, y3));
        }
        grid.setFill(null);
        grid.getStyleClass().add("app-preview-grid");

        double rx = 54, ry = 15, orbitY = 39;
        var back = new Arc(cx, orbitY, rx, ry, 5, 170);
        back.setFill(null);
        back.getStyleClass().add("app-preview-orbit-back");

        var front = new Arc(cx, orbitY, rx, ry, 198, 138);
        front.setFill(null);
        front.getStyleClass().add("app-preview-orbit");

        double a = Math.toRadians(336);
        double px = cx + rx * Math.cos(a), py = orbitY - ry * Math.sin(a);
        double tx = -rx * Math.sin(a), ty = -ry * Math.cos(a), length = Math.hypot(tx, ty);
        tx /= length;
        ty /= length;
        var head = new Polygon(
                px + 6 * tx, py + 6 * ty,
                px - 2 * tx - 4.2 * ty, py - 2 * ty + 4.2 * tx,
                px - 2 * tx + 4.2 * ty, py - 2 * ty - 4.2 * tx);
        head.setStroke(null);
        head.getStyleClass().add("app-preview-orbit-head");

        // isometric cube with bottom front corner at (x, y) and edge length s
        double x = 66, y = 58, s = 23, dx = s * Math.cos(Math.toRadians(30)), dy = s / 2;
        var left = new Polygon(x, y, x - dx, y - dy, x - dx, y - dy - s, x, y - s);
        left.setStroke(null);
        left.getStyleClass().add("app-preview-cube-left");

        var right = new Polygon(x, y, x + dx, y - dy, x + dx, y - dy - s, x, y - s);
        right.setStroke(null);
        right.getStyleClass().add("app-preview-cube-right");

        var top = new Polygon(x, y - s, x - dx, y - dy - s, x, y - 2 * dy - s, x + dx, y - dy - s);
        top.setStroke(null);
        top.getStyleClass().add("app-preview-cube-top");

        var hidden = new Path(
                new MoveTo(x, y - 2 * dy - s), new LineTo(x, y - 2 * dy),
                new MoveTo(x, y - 2 * dy), new LineTo(x - dx, y - dy),
                new MoveTo(x, y - 2 * dy), new LineTo(x + dx, y - dy));
        hidden.setFill(null);
        hidden.getStyleClass().add("app-preview-cube-hidden");

        var edges = new Path(
                new MoveTo(x, y), new LineTo(x - dx, y - dy), new LineTo(x - dx, y - dy - s),
                new LineTo(x, y - 2 * dy - s), new LineTo(x + dx, y - dy - s), new LineTo(x + dx, y - dy),
                new ClosePath(),
                new MoveTo(x, y), new LineTo(x, y - s),
                new MoveTo(x, y - s), new LineTo(x - dx, y - dy - s),
                new MoveTo(x, y - s), new LineTo(x + dx, y - dy - s));
        edges.setFill(null);
        edges.getStyleClass().add("app-preview-cube-edges");

        return new Group(grid, back, left, right, top, hidden, edges, front, head);
    }

    private static Image loadImage(String path) {
        return new Image(DemoCards.class.getResource(path).toExternalForm());
    }

    static final String STYLESHEET = DemoCards.class.getResource("catalog-apps.css").toExternalForm();
    private static final Image MAP_LIGHT = loadImage("previews/maps-light.png");
    private static final Image MAP_DARK = loadImage("previews/maps-dark.png");
    private static final List<String> GRID = List.of("Live Charts", "3D Viewer", "Native Maps", "Native Camera");
    // [em] of a title, which results in two columns of 154 px on a 360 dp phone from the default text size up to 1.3x
    private static final double COLUMN_EMS = 7;
    // The height of a preview is 0.55 of the width, but at least 96 px (in a 154 px column on a 360 dp phone) and at
    // most 160 px (on tablets and desktops).
    private static final double MIN_HEIGHT = 96, MAX_HEIGHT = 160, HEIGHT_PER_WIDTH = 0.55;
    // the maximum scale of a drawing, so it still looks like a line drawing on a desktop card
    private static final double MAX_SCALE = 1.6;

    private final List<SamplerPage> pages;

}
