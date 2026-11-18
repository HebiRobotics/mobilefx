package us.hebi.mobilefx.sampler;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.VLineTo;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Card;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The catalog's apps above its components, as the App Store's and Play Store's front pages: Teleop's picture across
 * the width, the other demos as cards in two columns over a still preview each, and a tap that opens the demo
 * (catalog-apps.css)
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "catalog-apps.css")
final class CatalogApps extends VBox {

    CatalogApps(List<SamplerPage> demos, Consumer<SamplerPage> open) {
        groups = demos.stream().map(SamplerPage::getGroup).collect(Collectors.toSet());
        var grid = new GridPane();
        for (int i = 0; i < 2; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(50);
            grid.getColumnConstraints().add(column);
        }
        grid.getStyleClass().add("app-grid");
        for (int i = 0; i < GRID.size(); i++) {
            grid.add(card(page(demos, GRID.get(i)), open), i % 2, i / 2);
        }
        getChildren().addAll(title("Apps"), hero(page(demos, HERO), open), grid, title("Components"));
        getStyleClass().add("catalog-apps");
        getStylesheets().add(STYLESHEET);
    }

    /**
     * The groups of the demos that show as cards, which the list below leaves out
     */
    Set<String> getGroups() {
        return groups;
    }

    /**
     * The platform's segments over a line on what they switch, both ways with {@link MobileTheme#platformProperty()}
     */
    static Node platforms() {
        var ios = new ToggleButton("iOS", LookMenu.IPHONE.create());
        var android = new ToggleButton("Android", LookMenu.BUGDROID.create());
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

    private static SamplerPage page(List<SamplerPage> demos, String name) {
        return demos.stream().filter(page -> page.getName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No demo " + name));
    }

    private static Label title(String text) {
        var title = TextRole.TITLE_2.label(text);
        title.getStyleClass().add("app-section-title");
        return title;
    }

    // the picture cut to the card, its text in white over a shade at the bottom
    private static Card hero(SamplerPage page, Consumer<SamplerPage> open) {
        var picture = new ImageRegion(SamplePhotos.photo("treadward-teleop.jpg"));
        var shade = new Region();
        shade.getStyleClass().add("app-hero-shade");
        var name = TextRole.TITLE_2.label(page.getName());
        var description = TextRole.SUBHEADLINE.label(page.getDescription());
        description.setWrapText(true);
        var text = new VBox(name, description);
        text.getStyleClass().add("app-hero-text");
        text.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(text, Pos.BOTTOM_LEFT);
        var stack = new StackPane(picture, shade, text);
        VBox.setVgrow(stack, Priority.ALWAYS);
        var hero = new Card(stack);
        hero.getStyleClass().add("app-hero");
        hero.setAccessibleText(page.getName() + ", " + page.getDescription());
        hero.setOnAction(event -> open.accept(page));
        return hero;
    }

    private static Card card(SamplerPage page, Consumer<SamplerPage> open) {
        var name = TextRole.HEADLINE.label(page.getName());
        name.getStyleClass().add("app-name");
        var description = TextRole.FOOTNOTE.label(page.getDescription());
        description.getStyleClass().add(Styles.TEXT_MUTED);
        description.setWrapText(true);
        var card = new Card(preview(page.getName()), name, description);
        card.getStyleClass().add("app-card");
        card.setAccessibleText(page.getName() + ", " + page.getDescription());
        card.setOnAction(event -> open.accept(page));
        return card;
    }

    // a still drawing of what the demo shows, in the theme's colors
    private static Node preview(String name) {
        var preview = new StackPane(switch (name) {
            case "PID controller" -> stepResponse();
            case "3D viewer" -> picture(SamplePhotos.avatar("T-Series"));
            case "Sign in" -> code();
            case "Alerts" -> alerts();
            case "Gallery" -> thumbnails();
            case "Shop" -> picture(image("apps/shop/products/t-series-arm.png"));
            case "Maps" -> streets();
            default -> throw new IllegalArgumentException("No preview of " + name);
        });
        preview.getStyleClass().add("app-preview");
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

    // a grid of streets, one across it, and the accent's pin at a corner
    private static Node streets() {
        var streets = new Path(new MoveTo(0, 18), new HLineTo(132), new MoveTo(0, 46), new HLineTo(132),
                new MoveTo(34, 0), new VLineTo(64), new MoveTo(94, 0), new VLineTo(64), new MoveTo(0, 64), new LineTo(132, 0));
        streets.getStyleClass().add("app-preview-streets");
        var pin = new Circle(94, 18, 7);
        pin.getStyleClass().add("app-preview-pin");
        return new Group(streets, pin);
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
            grid.add(thumbnail, i % 3, i / 3);
        }
        grid.getStyleClass().add("app-preview-thumbnails");
        return grid;
    }

    private static Image image(String path) {
        return new Image(CatalogApps.class.getResource(path).toExternalForm());
    }

    private static final String STYLESHEET = CatalogApps.class.getResource("catalog-apps.css").toExternalForm();
    private static final String HERO = "Teleop";
    private static final List<String> GRID = List.of("PID controller", "3D viewer", "Sign in", "Alerts", "Gallery", "Shop",
            "Maps");
    private static final List<String> THUMBNAILS = List.of("allegheny-river", "tready-and-maggie", "r8-under-water",
            "h25", "hexapod-lily", "t5-t8-t25");

    private final Set<String> groups;

}
