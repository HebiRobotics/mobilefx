package us.hebi.mobilefx.sampler.apps.onboarding;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.Haptic;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.List;

/**
 * The Onboarding pattern with slides in a {@link Pager}, a {@link PageIndicator}, and two buttons. Skip
 * ends the flow before the last slide. Continue goes to the next slide. On the last slide it turns into Get Started
 * and ends the flow.
 * <p>
 * If the page was pushed from a list, ending the flow goes back to that list. If the list is beside the page, a
 * placeholder points to the list and offers a replay. The illustrations are vector graphics that use the colors of the
 * theme.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
@Reachable(resources = "onboarding.css")
public final class OnboardingPage extends Page {

    record Slide(String title, String body, HeroKind hero) {
    }

    enum HeroKind {NATIVE_UI, CHARTS_3D, SENSORS_MAPS, PRODUCTION}

    public OnboardingPage() {
        super("Onboarding");
        setTabBarVisible(false);

        skipButton.getStyleClass().add(Styles.FLAT);
        skipButton.setOnAction(event -> skip());
        topBar.getChildren().add(skipButton);
        topBar.setAlignment(Pos.CENTER_RIGHT);
        topBar.getStyleClass().add("onboarding-top");

        for (Slide slide : SLIDES) {
            pager.getPages().add(createSlideView(slide));
        }
        pager.setSelectedIndex(0);
        pager.selectedIndexProperty().addListener((obs, old, idx) -> updateControls(idx.intValue()));

        indicator.setPager(pager);

        ctaButton.getStyleClass().addAll(Styles.ACCENT, Styles.FILL_WIDTH, "onboarding-cta");
        ctaButton.setMaxWidth(Double.MAX_VALUE);
        ctaButton.setOnAction(event -> advance());

        bottom.getChildren().addAll(indicator, ctaButton);
        bottom.setAlignment(Pos.CENTER);
        bottom.getStyleClass().add("onboarding-bottom");

        root.setTop(topBar);
        root.setCenter(pager);
        root.setBottom(bottom);
        root.getStyleClass().add("onboarding");
        root.getStylesheets().add(STYLESHEET);
        setContent(root);

        updateControls(0);
    }

    Pager getPager() {
        return pager;
    }

    PageIndicator getIndicator() {
        return indicator;
    }

    Button getSkipButton() {
        return skipButton;
    }

    Button getCtaButton() {
        return ctaButton;
    }

    boolean isCompleted() {
        return completed;
    }

    private void advance() {
        int current = pager.getSelectedIndex();
        if (current < SLIDES.size() - 1) {
            MobilePlatform.playHaptic(Haptic.SELECTION);
            pager.setSelectedIndex(current + 1);
        } else {
            complete();
        }
    }

    private void skip() {
        finish(Haptic.TAP, "Onboarding skipped");
    }

    private void complete() {
        finish(Haptic.SUCCESS, "Welcome to MobileFX");
    }

    // goes back if the page was pushed, points to the list if it is beside the page, or shows a snackbar otherwise
    private void finish(Haptic haptic, String message) {
        completed = true;
        MobilePlatform.playHaptic(haptic);
        var shell = getShell();
        var navigation = getTopAppBar().getNavigationIcon();
        if (shell != null && shell.getCurrentPage() == this && navigation != null && navigation.getStyleClass().contains("back-button")) {
            shell.back();
        } else if (shell != null && shell.getCurrentPage() instanceof ListDetailPage) {
            var replay = new Button("Replay");
            replay.getStyleClass().add(Styles.FLAT);
            replay.setOnAction(event -> replay());
            var end = new EmptyState(Icons.ARROW_BACK, "Pick a demo", "The demos and app screens are in the list.");
            end.setAction(replay);
            root.setTop(null);
            root.setCenter(end);
            root.setBottom(null);
        } else {
            new Snackbar(message).setAction("Replay", this::replay).show(getContent());
        }
    }

    private void replay() {
        completed = false;
        pager.setSelectedIndex(0);
        root.setTop(topBar);
        root.setCenter(pager);
        root.setBottom(bottom);
    }

    private void updateControls(int index) {
        boolean last = index >= SLIDES.size() - 1;
        ctaButton.setText(last ? "Get Started" : "Continue");
        Nodes.setShown(skipButton, !last);
    }

    private Node createSlideView(Slide slide) {
        var hero = createHeroIllustration(slide.hero());
        var title = TextRole.TITLE_1.createLabel(slide.title());
        title.getStyleClass().add("onboarding-title");
        title.setWrapText(true);
        title.setAlignment(Pos.CENTER);

        var body = TextRole.BODY.createLabel(slide.body());
        body.getStyleClass().addAll(Styles.TEXT_MUTED, "onboarding-body");
        body.setWrapText(true);
        body.setAlignment(Pos.CENTER);

        var copy = new VBox(12, title, body);
        copy.setAlignment(Pos.CENTER);
        copy.setMaxWidth(320);

        var slideBox = new VBox(28, hero, copy);
        slideBox.setAlignment(Pos.CENTER);
        slideBox.setPadding(new Insets(12, 24, 12, 24));
        VBox.setVgrow(slideBox, Priority.ALWAYS);
        return slideBox;
    }

    private static StackPane createHeroIllustration(HeroKind kind) {
        var halo = new Circle(92);
        halo.getStyleClass().add("onboarding-halo");
        var graphic = switch (kind) {
            case NATIVE_UI -> createNativeUiArt();
            case CHARTS_3D -> createCharts3dArt();
            case SENSORS_MAPS -> createSensorsMapsArt();
            case PRODUCTION -> createProductionArt();
        };
        var container = new StackPane(halo, graphic);
        container.setMinSize(220, 210);
        container.setPrefSize(220, 210);
        container.setMaxSize(220, 210);
        return container;
    }

    // two phone cards, the Material one behind the iOS one
    private static Node createNativeUiArt() {
        var canvas = createCanvas();

        // back card, Material
        var backCard = createRoundedRectangle(84, 18, 86, 134, 22, 9, "hero-card-secondary");
        var backBar = createRoundedRectangle(98, 42, 54, 8, 8, 9, "hero-line-muted");

        var backFab = new Circle(142, 126, 12);
        backFab.getStyleClass().add("hero-accent-soft");

        // front card, iOS
        var frontCard = createRoundedRectangle(30, 32, 92, 140, 24, -7, "hero-card-primary");
        var innerPanel = createRoundedRectangle(40, 62, 72, 42, 12, -7, "hero-panel");
        var toggleTrack = createRoundedRectangle(80, 69, 24, 12, 12, -7, "hero-accent-fill");

        var toggleThumb = new Circle(97, 74, 4.5);
        toggleThumb.getStyleClass().add("hero-on-accent");

        var row1 = createRoundedRectangle(48, 120, 56, 6, 6, -7, "hero-accent-fill");
        var row2 = createRoundedRectangle(50, 134, 42, 6, 6, -7, "hero-line-muted");

        canvas.getChildren().addAll(backCard, backBar, backFab, frontCard, innerPanel, toggleTrack, toggleThumb, row1, row2);
        return canvas;
    }

    // chart waveform and a diamond badge
    private static Node createCharts3dArt() {
        var canvas = createCanvas();

        var card = createRoundedRectangle(24, 34, 152, 122, 24, 0, "hero-card-surface");

        // grid lines
        for (int i = 1; i <= 3; i++) {
            var hLine = new Line(38, 34 + i * 30, 162, 34 + i * 30);
            hLine.getStyleClass().add("hero-grid-line");
            canvas.getChildren().add(hLine);
        }

        // step response
        var curve = new Polyline(38, 132, 56, 130, 72, 66, 90, 54, 108, 76, 126, 68, 146, 72, 162, 71);
        curve.getStyleClass().add("hero-accent-stroke");

        // peak dot
        var peak = new Circle(90, 54, 5.5);
        peak.getStyleClass().add("hero-accent-fill");

        // diamond badge
        var diamond = new Polygon(146, 104, 164, 114, 146, 124, 128, 114);
        diamond.getStyleClass().add("hero-accent-soft");

        canvas.getChildren().addAll(card, curve, peak, diamond);
        card.toBack();
        return canvas;
    }

    // map pin and sensor arcs
    private static Node createSensorsMapsArt() {
        var canvas = createCanvas();

        var card = createRoundedRectangle(28, 34, 144, 122, 24, 0, "hero-card-surface");

        var ringOuter = new Arc(100, 98, 46, 46, 20, 140);
        ringOuter.setType(ArcType.OPEN);
        ringOuter.getStyleClass().add("hero-accent-ring");

        var ringInner = new Arc(100, 98, 28, 28, 30, 120);
        ringInner.setType(ArcType.OPEN);
        ringInner.getStyleClass().add("hero-accent-ring");

        var pin = new SVGPath();
        pin.setContent("M100 66 C87 66 78 76 78 88 C78 104 100 128 100 128 C100 128 122 104 122 88 C122 76 113 66 100 66 Z");
        pin.getStyleClass().add("hero-accent-fill");

        var pinHole = new Circle(100, 88, 7.5);
        pinHole.getStyleClass().add("hero-on-accent");

        canvas.getChildren().addAll(card, ringOuter, ringInner, pin, pinHole);
        return canvas;
    }

    // round badge with a check mark
    private static Node createProductionArt() {
        var canvas = createCanvas();

        var badge = new Circle(100, 95, 54);
        badge.getStyleClass().add("hero-accent-soft");

        var inner = new Circle(100, 95, 38);
        inner.getStyleClass().add("hero-accent-fill");

        var check = new Polyline(84, 96, 95, 107, 117, 83);
        check.getStyleClass().add("hero-check-stroke");

        canvas.getChildren().addAll(badge, inner, check);
        return canvas;
    }

    private static Pane createCanvas() {
        var canvas = new Pane();
        canvas.setPrefSize(200, 190);
        canvas.setMaxSize(200, 190);
        return canvas;
    }

    private static Rectangle createRoundedRectangle(double x, double y, double width, double height, double arc, double rotate, String style) {
        var rectangle = new Rectangle(x, y, width, height);
        rectangle.setArcWidth(arc);
        rectangle.setArcHeight(arc);
        rectangle.setRotate(rotate);
        rectangle.getStyleClass().add(style);
        return rectangle;
    }

    private static final List<Slide> SLIDES = List.of(
            new Slide("One Codebase",
                    "Single JavaFX app with a native look and feel on all platforms.",
                    HeroKind.NATIVE_UI),
            new Slide("Charts and 3D",
                    "Live charts with ChartFX and 3D models with JavaFX 3D.",
                    HeroKind.CHARTS_3D),
            new Slide("Platform Views",
                    "JavaFX controls on top of native maps and the camera, with the phone's sensors and haptics.",
                    HeroKind.SENSORS_MAPS),
            new Slide("AOT Compiled",
                    "The app is compiled ahead of time with GraalVM Native Image.",
                    HeroKind.PRODUCTION));

    private static final String STYLESHEET = OnboardingPage.class.getResource("onboarding.css").toExternalForm();

    private final BorderPane root = new BorderPane();
    private final HBox topBar = new HBox();
    private final VBox bottom = new VBox(20);
    private final Pager pager = new Pager();
    private final PageIndicator indicator = new PageIndicator();
    private final Button skipButton = new Button("Skip");
    private final Button ctaButton = new Button("Continue");
    private boolean completed;

}
