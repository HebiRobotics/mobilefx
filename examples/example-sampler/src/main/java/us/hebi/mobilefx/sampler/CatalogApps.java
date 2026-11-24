package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.VLineTo;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.List;
import java.util.function.Consumer;

/**
 * The catalog's highlight demos above its list, as the App Store's and Play Store's front pages: cards in two columns
 * over a still preview each, and a tap that opens the demo (catalog-apps.css)
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "catalog-apps.css")
final class CatalogApps extends VBox {

    CatalogApps(List<SamplerPage> demos, Consumer<SamplerPage> open) {
        pages = GRID.stream().map(name -> page(demos, name)).toList();
        var grid = new GridPane();
        for (int i = 0; i < 2; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(50);
            grid.getColumnConstraints().add(column);
        }
        grid.getStyleClass().add("app-grid");
        for (int i = 0; i < pages.size(); i++) {
            grid.add(card(pages.get(i), open), i % 2, i / 2);
        }
        getChildren().addAll(title("Demos"), grid);
        getStyleClass().add("catalog-apps");
        getStylesheets().add(STYLESHEET);
    }

    /**
     * The demos that show as cards, which the list below leaves out
     */
    List<SamplerPage> getPages() {
        return pages;
    }

    /**
     * The platform's segments over a line on what they switch, both ways with {@link MobileTheme#platformProperty()}
     */
    static Node platforms() {
        var ios = new ToggleButton("iOS", LookMenu.IPHONE.create());
        var android = new ToggleButton("Material", Icons.PALETTE.create());
        ios.setOnAction(event -> MobileTheme.setPlatform(MobileOs.IOS));
        android.setOnAction(event -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var segments = new SegmentedControl();
        segments.getSegments().addAll(ios, android);
        segments.selectedIndexProperty().bind(MobileTheme.platformProperty().map(platform -> platform == MobileOs.ANDROID ? 1 : 0));
        segments.setMaxWidth(Double.MAX_VALUE);
        var line = TextRole.FOOTNOTE.label("The same JavaFX code, drawn as each platform draws it.");
        line.getStyleClass().add(Styles.TEXT_MUTED);
        line.setWrapText(true);
        var header = new VBox(segments, line);
        header.getStyleClass().add("catalog-platforms");
        header.getStylesheets().add(STYLESHEET);
        return header;
    }

    /**
     * The demo's preview on a card at the top of its intro, null for a demo without one
     */
    static Node introPreview(String name) {
        var drawing = drawing(name);
        if (drawing == null) {
            return null;
        }
        var card = new Card(preview(drawing));
        card.getStyleClass().add("app-intro");
        card.getStylesheets().add(STYLESHEET);
        return card;
    }

    private static SamplerPage page(List<SamplerPage> demos, String name) {
        return demos.stream().filter(page -> page.getName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No demo " + name));
    }

    /**
     * A section's title, the cards' and the list's below them
     */
    static Label title(String text) {
        var title = TextRole.TITLE_2.label(text);
        title.getStyleClass().add("app-section-title");
        title.getStylesheets().add(STYLESHEET);
        return title;
    }

    private static Card card(SamplerPage page, Consumer<SamplerPage> open) {
        var name = TextRole.HEADLINE.label(page.getName());
        name.getStyleClass().add("app-name");
        var description = TextRole.FOOTNOTE.label(page.getDescription());
        description.getStyleClass().add(Styles.TEXT_MUTED);
        description.setWrapText(true);
        var card = new Card(preview(drawing(page.getName())), name, description);
        card.getStyleClass().add("app-card");
        card.setAccessibleText(page.getName() + ", " + page.getDescription());
        card.setOnAction(event -> open.accept(page));
        return card;
    }

    // a still drawing of what the demo shows, in the theme's colors, null for a demo without one
    private static Node drawing(String name) {
        return switch (name) {
            case "Native Camera" -> aperture();
            case "Live Charts" -> stepResponse();
            case "3D Viewer" -> cubeInOrbit();
            case "Sign-in Flow" -> code();
            case "Swipe Lists" -> alerts();
            case "Photos & Video" -> thumbnails();
            case "Chat" -> bubbles();
            case "Cards & Sheets" -> picture(image("apps/shop/products/t-series-arm.png"));
            case "Native Maps" -> parkAndWater();
            default -> null;
        };
    }

    private static Node preview(Node drawing) {
        var preview = new StackPane(drawing);
        preview.getStyleClass().add("app-preview");
        // scaled down on a card narrower than the drawing, two columns of 154 px on a 360 dp phone (S20 round 93edc7a08)
        preview.setMinWidth(0);
        var scale = Bindings.createDoubleBinding(() -> {
            double width = preview.getWidth() - preview.snappedLeftInset() - preview.snappedRightInset();
            return width <= 0 ? 1 : Math.min(1, width / drawing.getLayoutBounds().getWidth());
        }, preview.widthProperty(), preview.paddingProperty(), drawing.layoutBoundsProperty());
        drawing.scaleXProperty().bind(scale);
        drawing.scaleYProperty().bind(scale);
        return preview;
    }

    // a gray setpoint step and the accent's response that overshoots and settles
    private static Node stepResponse() {
        var setpoint = new Path(new MoveTo(0, 52), new HLineTo(24), new VLineTo(12), new HLineTo(132));
        setpoint.getStyleClass().add("app-preview-setpoint");
        var response = new Path(new MoveTo(0, 52), new HLineTo(24),
                new CubicCurveTo(34, 52, 36, 2, 48, 4),
                new CubicCurveTo(58, 6, 60, 18, 70, 16),
                new CubicCurveTo(80, 14, 84, 11, 94, 12),
                new HLineTo(132));
        response.getStyleClass().add("app-preview-response");
        return new Group(setpoint, response);
    }

    // a lens ring with six blades around the accent's opening
    private static Node aperture() {
        double cx = 66, cy = 32, ring = 28, blade = 26, hole = 10;
        var lens = new Circle(cx, cy, ring);
        lens.getStyleClass().add("app-preview-lens");
        var opening = new Polygon();
        var blades = new Path();
        for (int i = 0; i < 6; i++) {
            double a0 = Math.toRadians(i * 60 + 30);
            double a1 = Math.toRadians(i * 60 + 90);
            double x0 = hole * Math.cos(a0), y0 = hole * Math.sin(a0);
            double x1 = hole * Math.cos(a1), y1 = hole * Math.sin(a1);
            opening.getPoints().addAll(cx + x0, cy + y0);
            // the edge continued past its second corner out to the blades' circle
            double dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy);
            dx /= len;
            dy /= len;
            double b = x1 * dx + y1 * dy;
            double t = -b + Math.sqrt(b * b - (x1 * x1 + y1 * y1 - blade * blade));
            blades.getElements().addAll(new MoveTo(cx + x0, cy + y0), new LineTo(cx + x1 + t * dx, cy + y1 + t * dy));
        }
        opening.getStyleClass().add("app-preview-opening");
        blades.getStyleClass().add("app-preview-blades");
        return new Group(lens, blades, opening);
    }

    // a map tile of blocks with the streets as lighter gaps, the left blocks a park, one water and the accent's pin
    private static Node parkAndWater() {
        var tile = new Rectangle(0, 0, 132, 64);
        tile.setArcWidth(4);
        tile.setArcHeight(4);
        tile.getStyleClass().add("app-preview-tile");
        var blocks = new Group();
        double[] xs = {0, 31, 37, 91, 97, 132};
        double[] ys = {0, 15, 21, 43, 49, 64};
        for (int i = 0; i < xs.length; i += 2) {
            for (int j = 0; j < ys.length; j += 2) {
                blocks.getChildren().add(block(xs[i], ys[j], xs[i + 1], ys[j + 1]));
            }
        }
        blocks.getStyleClass().add("app-preview-blocks");
        var park = new Group(block(0, 0, 31, 15), block(0, 21, 31, 43));
        park.getStyleClass().add("app-preview-park");
        var water = block(97, 49, 132, 64);
        water.getStyleClass().add("app-preview-water");
        // the diagonal street as a band cut off at the tile's edges and corners, so the tile needs no rounded clip
        double half = 3 * Math.hypot(1, 64.0 / 132), run = half * 132 / 64;
        var street = new Polygon(0, 64 - half, 0, 62, 2, 64, run, 64, 132, half, 132, 2, 130, 0, 132 - run, 0);
        street.getStyleClass().add("app-preview-tile-street");
        var pin = new Circle(94, 18, 7);
        pin.getStyleClass().add("app-preview-pin");
        return new Group(tile, blocks, park, water, street, pin);
    }

    // an isometric cube in the accent's orbit, the orbit's back half behind it and its front half with the arrow before
    private static Node cubeInOrbit() {
        double cx = 66, cy = 34, rx = 52, ry = 14;
        var back = new Arc(cx, cy, rx, ry, 0, 180);
        var front = new Arc(cx, cy, rx, ry, 200, 135);
        back.getStyleClass().add("app-preview-orbit");
        front.getStyleClass().add("app-preview-orbit");
        // the arrow at 335 degrees, pointing on along the ellipse
        double a = Math.toRadians(335);
        double px = cx + rx * Math.cos(a), py = cy - ry * Math.sin(a);
        double tx = -rx * Math.sin(a), ty = -ry * Math.cos(a), length = Math.hypot(tx, ty);
        tx /= length;
        ty /= length;
        var head = new Polygon(px + 6 * tx, py + 6 * ty, px - 2 * tx - 4.5 * ty, py - 2 * ty + 4.5 * tx,
                px - 2 * tx + 4.5 * ty, py - 2 * ty - 4.5 * tx);
        head.getStyleClass().add("app-preview-orbit-head");
        // the faces of a cube with its bottom front corner at x, y and edges s long
        double x = 66, y = 55, s = 22, dx = s * Math.cos(Math.toRadians(30)), dy = s / 2;
        var left = new Polygon(x, y, x - dx, y - dy, x - dx, y - dy - s, x, y - s);
        left.getStyleClass().add("app-preview-cube-left");
        var right = new Polygon(x, y, x + dx, y - dy, x + dx, y - dy - s, x, y - s);
        right.getStyleClass().add("app-preview-cube-right");
        var top = new Polygon(x, y - s, x - dx, y - dy - s, x, y - 2 * dy - s, x + dx, y - dy - s);
        top.getStyleClass().add("app-preview-cube-top");
        return new Group(back, left, right, top, front, head);
    }

    private static Node picture(Image image) {
        var picture = new ImageRegion(image);
        picture.setContentScale(ImageRegion.ContentScale.FIT);
        picture.getStyleClass().add("app-preview-picture");
        return picture;
    }

    // three digits typed and the box of the next one focused
    private static Node code() {
        var boxes = new HBox();
        for (String digit : new String[]{"4", "8", "1", ""}) {
            var box = TextRole.HEADLINE.label(digit);
            box.getStyleClass().add("app-preview-code-box");
            if (digit.isEmpty()) {
                box.getStyleClass().add("focused-box");
            }
            boxes.getChildren().add(box);
        }
        boxes.getStyleClass().add("app-preview-code");
        boxes.setAlignment(Pos.CENTER);
        return boxes;
    }

    // three rows, each with the accent's unread dot and a line of text
    private static Node alerts() {
        var rows = new VBox();
        for (double width : new double[]{88, 60, 76}) {
            var dot = new Region();
            dot.getStyleClass().add("app-preview-dot");
            var line = new Region();
            line.getStyleClass().add("app-preview-line");
            line.setPrefWidth(width);
            var row = new HBox(dot, line);
            row.getStyleClass().add("app-preview-row");
            row.setAlignment(Pos.CENTER_LEFT);
            rows.getChildren().add(row);
        }
        rows.getStyleClass().add("app-preview-rows");
        return rows;
    }

    // the Gallery's first pictures, three by two
    private static Node thumbnails() {
        var grid = new GridPane();
        for (int i = 0; i < 3; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(100.0 / 3);
            grid.getColumnConstraints().add(column);
        }
        for (int i = 0; i < 2; i++) {
            var row = new RowConstraints();
            row.setPercentHeight(50);
            grid.getRowConstraints().add(row);
        }
        for (int i = 0; i < THUMBNAILS.size(); i++) {
            var thumbnail = new ImageRegion(image("apps/gallery/photos/" + THUMBNAILS.get(i) + "-thumb.jpg"));
            thumbnail.getStyleClass().add("app-preview-thumbnail");
            grid.add(i < THUMBNAILS.size() - 1 ? thumbnail : new StackPane(thumbnail, playBadge()), i % 3, i / 3);
        }
        grid.getStyleClass().add("app-preview-thumbnails");
        return grid;
    }

    // a gray message on the left, the accent's reply on the right and a shorter gray one below
    private static Node bubbles() {
        var incoming = bubble(0, 0, 84);
        var reply = bubble(48, 23, 84);
        var last = bubble(0, 46, 56);
        incoming.getStyleClass().add("app-preview-bubble");
        reply.getStyleClass().add("app-preview-bubble-sent");
        last.getStyleClass().add("app-preview-bubble");
        return new Group(incoming, reply, last);
    }

    private static Rectangle bubble(double x, double y, double width) {
        var bubble = new Rectangle(x, y, width, 18);
        bubble.setArcWidth(18);
        bubble.setArcHeight(18);
        return bubble;
    }

    // a dark circle with a white triangle, the last thumbnail's a video
    private static Node playBadge() {
        var circle = new Circle(8, 8, 8);
        circle.getStyleClass().add("app-preview-play");
        var triangle = new Polygon(6, 4.5, 6, 11.5, 12, 8);
        triangle.getStyleClass().add("app-preview-play-triangle");
        return new Group(circle, triangle);
    }

    private static Rectangle block(double x0, double y0, double x1, double y1) {
        var block = new Rectangle(x0, y0, x1 - x0, y1 - y0);
        block.setArcWidth(4);
        block.setArcHeight(4);
        return block;
    }

    private static Image image(String path) {
        return new Image(CatalogApps.class.getResource(path).toExternalForm());
    }

    static final String STYLESHEET = CatalogApps.class.getResource("catalog-apps.css").toExternalForm();
    private static final List<String> GRID = List.of("Native Maps", "Native Camera", "Live Charts", "3D Viewer", "Chat",
            "Photos & Video");
    private static final List<String> THUMBNAILS = List.of("allegheny-river", "tready-and-maggie", "r8-under-water",
            "h25", "hexapod-lily", "t5-t8-t25");

    private final List<SamplerPage> pages;

}
