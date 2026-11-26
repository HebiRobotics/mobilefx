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
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PageIndicator;
import us.hebi.mobilefx.controls.Pager;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.List;

/**
 * The Onboarding / Welcome Flow pattern: a multi-slide {@link Pager} with a synchronized {@link PageIndicator}, Skip
 * and Continue / Get Started transitions, and theme-reactive vector hero illustrations that adapt to Light/Dark mode
 * and the active accent color.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
@Reachable(resources = "onboarding.css")
public final class OnboardingPage extends Page {

    record Slide(String title, String body, HeroKind hero) {
    }

    enum HeroKind {NATIVE_UI, CHARTS_3D, SENSORS_MAPS, PRODUCTION}

    /**
     * Opens the onboarding flow in a full-screen shell of its own
     */
    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Onboarding", Icons.HOME, new OnboardingPage());
        return shell;
    }

    public OnboardingPage() {
        super("Onboarding");
        setTabBarVisible(false);

        skipButton.getStyleClass().addAll(Styles.FLAT, "onboarding-skip");
        skipButton.setOnAction(event -> finish(true));
        var topBar = new HBox(skipButton);
        topBar.setAlignment(Pos.CENTER_RIGHT);
        topBar.getStyleClass().add("onboarding-top");

        for (Slide slide : SLIDES) {
            pager.getPages().add(slideView(slide));
        }
        pager.setSelectedIndex(0);
        pager.selectedIndexProperty().addListener((obs, old, idx) -> updateControls(idx.intValue()));

        indicator.setPager(pager);

        ctaButton.getStyleClass().addAll(Styles.ACCENT, Styles.FILL_WIDTH, "onboarding-cta");
        ctaButton.setMaxWidth(Double.MAX_VALUE);
        ctaButton.setOnAction(event -> advance());

        var bottom = new VBox(20, indicator, ctaButton);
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
            MobilePlatform.haptic(Haptic.SELECTION);
            pager.setSelectedIndex(current + 1);
        } else {
            finish(false);
        }
    }

    private void finish(boolean skipped) {
        completed = true;
        MobilePlatform.haptic(skipped ? Haptic.TAP : Haptic.SUCCESS);
        String message = skipped ? "Onboarding skipped" : "Welcome to MobileFX";
        if (getShell() != null) {
            new Snackbar(message).action("Replay", () -> {
                completed = false;
                pager.setSelectedIndex(0);
            }).show(getShell());
        }
    }

    private void updateControls(int index) {
        boolean last = index >= SLIDES.size() - 1;
        ctaButton.setText(last ? "Get Started" : "Continue");
        skipButton.setVisible(!last);
        skipButton.setManaged(!last);
    }

    private Node slideView(Slide slide) {
        var hero = heroIllustration(slide.hero());
        var title = TextRole.TITLE_1.label(slide.title());
        title.getStyleClass().add("onboarding-title");
        title.setWrapText(true);
        title.setAlignment(Pos.CENTER);

        var body = TextRole.BODY.label(slide.body());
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

    private static StackPane heroIllustration(HeroKind kind) {
        var halo = new Circle(92);
        halo.getStyleClass().add("onboarding-halo");
        var graphic = switch (kind) {
            case NATIVE_UI -> nativeUiArt();
            case CHARTS_3D -> charts3dArt();
            case SENSORS_MAPS -> sensorsMapsArt();
            case PRODUCTION -> productionArt();
        };
        var container = new StackPane(halo, graphic);
        container.getStyleClass().add("onboarding-hero");
        container.setMinSize(220, 210);
        container.setPrefSize(220, 210);
        container.setMaxSize(220, 210);
        return container;
    }

    // Two overlapping stylized phone cards (UIKit & Material 3) reacting to theme tokens
    private static Node nativeUiArt() {
        var canvas = new Pane();
        canvas.setPrefSize(200, 190);
        canvas.setMaxSize(200, 190);

        // Back card (Material 3)
        var backCard = new Rectangle(84, 18, 86, 134);
        backCard.setArcWidth(22);
        backCard.setArcHeight(22);
        backCard.setRotate(9);
        backCard.getStyleClass().add("hero-card-secondary");

        var backBar = new Rectangle(98, 42, 54, 8);
        backBar.setArcWidth(8);
        backBar.setArcHeight(8);
        backBar.setRotate(9);
        backBar.getStyleClass().add("hero-line-muted");

        var backFab = new Circle(142, 126, 12);
        backFab.getStyleClass().add("hero-accent-soft");

        // Front card (iOS)
        var frontCard = new Rectangle(30, 32, 92, 140);
        frontCard.setArcWidth(24);
        frontCard.setArcHeight(24);
        frontCard.setRotate(-7);
        frontCard.getStyleClass().add("hero-card-primary");

        var innerPanel = new Rectangle(40, 62, 72, 42);
        innerPanel.setArcWidth(12);
        innerPanel.setArcHeight(12);
        innerPanel.setRotate(-7);
        innerPanel.getStyleClass().add("hero-panel");

        var toggleTrack = new Rectangle(80, 69, 24, 12);
        toggleTrack.setArcWidth(12);
        toggleTrack.setArcHeight(12);
        toggleTrack.setRotate(-7);
        toggleTrack.getStyleClass().add("hero-accent-fill");

        var toggleThumb = new Circle(97, 74, 4.5);
        toggleThumb.getStyleClass().add("hero-on-accent");

        var row1 = new Rectangle(48, 120, 56, 6);
        row1.setArcWidth(6);
        row1.setArcHeight(6);
        row1.setRotate(-7);
        row1.getStyleClass().add("hero-accent-fill");

        var row2 = new Rectangle(50, 134, 42, 6);
        row2.setArcWidth(6);
        row2.setArcHeight(6);
        row2.setRotate(-7);
        row2.getStyleClass().add("hero-line-muted");

        canvas.getChildren().addAll(backCard, backBar, backFab, frontCard, innerPanel, toggleTrack, toggleThumb, row1, row2);
        return canvas;
    }

    // Live chart waveform + isometric wireframe cube
    private static Node charts3dArt() {
        var canvas = new Pane();
        canvas.setPrefSize(200, 190);
        canvas.setMaxSize(200, 190);

        var card = new Rectangle(24, 34, 152, 122);
        card.setArcWidth(24);
        card.setArcHeight(24);
        card.getStyleClass().add("hero-card-surface");

        // Subtle grid lines
        for (int i = 1; i <= 3; i++) {
            var hLine = new Line(38, 34 + i * 30, 162, 34 + i * 30);
            hLine.getStyleClass().add("hero-grid-line");
            canvas.getChildren().add(hLine);
        }

        // PID step-response curve
        var curve = new Polyline(38, 132, 56, 130, 72, 66, 90, 54, 108, 76, 126, 68, 146, 72, 162, 71);
        curve.getStyleClass().add("hero-accent-stroke");

        // Floating accent dot on peak
        var peak = new Circle(90, 54, 5.5);
        peak.getStyleClass().add("hero-accent-fill");

        // Small isometric diamond badge
        var diamond = new Polygon(146, 104, 164, 114, 146, 124, 128, 114);
        diamond.getStyleClass().add("hero-accent-soft");

        canvas.getChildren().addAll(card, curve, peak, diamond);
        card.toBack();
        return canvas;
    }

    // Native map pin + radar/sensor arcs
    private static Node sensorsMapsArt() {
        var canvas = new Pane();
        canvas.setPrefSize(200, 190);
        canvas.setMaxSize(200, 190);

        var card = new Rectangle(28, 34, 144, 122);
        card.setArcWidth(24);
        card.setArcHeight(24);
        card.getStyleClass().add("hero-card-surface");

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

    // Production shield / check mark emblem
    private static Node productionArt() {
        var canvas = new Pane();
        canvas.setPrefSize(200, 190);
        canvas.setMaxSize(200, 190);

        var badge = new Circle(100, 95, 54);
        badge.getStyleClass().add("hero-accent-soft");

        var inner = new Circle(100, 95, 38);
        inner.getStyleClass().add("hero-accent-fill");

        var check = new Polyline(84, 96, 95, 107, 117, 83);
        check.getStyleClass().add("hero-check-stroke");

        canvas.getChildren().addAll(badge, inner, check);
        return canvas;
    }

    private static final List<Slide> SLIDES = List.of(
            new Slide("One Codebase,\nNative Feel",
                    "Build once in JavaFX and render authentic UIKit on iOS and Material 3 on Android.",
                    HeroKind.NATIVE_UI),
            new Slide("Hardware Charts\n& Live 3D",
                    "Drive 200 Hz telemetry plots and interactive 3D meshes with zero bridge overhead.",
                    HeroKind.CHARTS_3D),
            new Slide("Maps, Camera\n& Sensors",
                    "Combine native maps, 1080p camera previews, IMU sensors, and platform haptics.",
                    HeroKind.SENSORS_MAPS),
            new Slide("Ready for\nProduction",
                    "Compiled ahead of time with GraalVM Native Image for instant startup everywhere.",
                    HeroKind.PRODUCTION));

    private static final String STYLESHEET = OnboardingPage.class.getResource("onboarding.css").toExternalForm();

    private final BorderPane root = new BorderPane();
    private final Pager pager = new Pager();
    private final PageIndicator indicator = new PageIndicator();
    private final Button skipButton = new Button("Skip");
    private final Button ctaButton = new Button("Continue");
    private boolean completed;

}
