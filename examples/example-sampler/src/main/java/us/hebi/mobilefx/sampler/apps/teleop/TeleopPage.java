package us.hebi.mobilefx.sampler.apps.teleop;

import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.SamplePhotos;
import us.hebi.mobilefx.sampler.SamplerPages;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Treadward's camera picture with the controls over it on dark surfaces (teleop.css): the left stick raises the mast,
 * the right one turns the camera both ways, and the red stop button holds both sticks until its play button resumes
 * them. The status dot is green while connected and red while stopped. On a phone Photo | Camera switches to the live
 * camera, where the right stick moves a ring over it instead. The battery is the phone's, hidden where the system does
 * not tell, and the screen stays on while the page shows. The link's bars and latency are fixed values, and the compass
 * tape follows the camera's heading. On the live camera the shutter beside stop saves a still to the cache and flashes
 * the picture
 */
@Reachable(resources = "teleop.css")
final class TeleopPage extends Page {

    TeleopPage() {
        super("Treadward");
        mastStick.getStyleClass().add(ON_MEDIA);
        mastStick.setAxis(Joystick.Axis.VERTICAL);
        mastStick.disableProperty().bind(stopped);
        camera.getStyleClass().add(ON_MEDIA);
        camera.setAxis(Joystick.Axis.BOTH);
        camera.disableProperty().bind(stopped);

        // the camera turns with the right stick within the picture's margin
        picture.setScaleX(1 + 2 * PAN);
        picture.setScaleY(1 + 2 * PAN);
        picture.translateXProperty().bind(camera.xProperty().multiply(picture.widthProperty()).multiply(-PAN));
        picture.translateYProperty().bind(camera.yProperty().multiply(picture.heightProperty()).multiply(PAN));

        // on the live camera the right stick moves the ring up to the image's edges instead
        ring.getStyleClass().add("teleop-ring");
        ring.setMouseTransparent(true);
        ring.disableProperty().bind(stopped);
        ring.translateXProperty().bind(Bindings.createDoubleBinding(() -> camera.getX() * (content.getWidth() - ring.getWidth()) / 2,
                camera.xProperty(), content.widthProperty(), ring.widthProperty()));
        ring.translateYProperty().bind(Bindings.createDoubleBinding(() -> -camera.getY() * (content.getHeight() - ring.getHeight()) / 2,
                camera.yProperty(), content.heightProperty(), ring.heightProperty()));
        live.setSelectedIndex(PHOTO);
        live.selectedIndexProperty().addListener((obs, old, index) -> {
            if (index.intValue() == CAMERA && !isLive()) {
                startLive();
            } else if (index.intValue() != CAMERA && isLive()) {
                MobileCamera.stopPreview();
                setLive(false);
            }
        });
        live.setVisible(MobileCamera.isAvailable());
        live.setManaged(live.isVisible());

        // a cell with a nub whose fill follows the level
        var fill = new Region();
        fill.getStyleClass().add("teleop-battery-fill");
        fill.maxWidthProperty().bind(Bindings.createDoubleBinding(() -> batteryLevel.get() / 100
                * (cell.getWidth() - cell.snappedLeftInset() - cell.snappedRightInset()), batteryLevel, cell.widthProperty()));
        cell.getStyleClass().add("teleop-battery-cell");
        cell.setAlignment(Pos.CENTER_LEFT);
        cell.getChildren().add(fill);
        var nub = new Region();
        nub.getStyleClass().add("teleop-battery-nub");
        var level = new HBox(1, cell, nub);
        level.setAlignment(Pos.CENTER);
        batteryText.getStyleClass().addAll(TextRole.SUBHEADLINE.getStyleClass());
        battery = new HBox(6, level, batteryText);
        battery.setAlignment(Pos.CENTER);
        updateBattery();

        // the link's bars, each up to its height, the rest dimmed
        for (int i = 0; i < 4; i++) {
            var bar = new Region();
            bar.getStyleClass().add("teleop-signal-bar");
            bar.setMinHeight(4 + 3 * i);
            bar.setMaxHeight(4 + 3 * i);
            signal.getChildren().add(bar);
        }
        signal.getStyleClass().add("teleop-signal");
        signal.setAlignment(Pos.BOTTOM_CENTER);
        signal.setMaxHeight(Region.USE_PREF_SIZE);
        for (int i = 0; i < 4; i++) {
            signal.getChildren().get(i).pseudoClassStateChanged(ON, i < LINK_LEVEL);
        }
        latency.getStyleClass().addAll(TextRole.SUBHEADLINE.getStyleClass());
        latency.setText(LATENCY_MS + " ms");

        // the phone's battery only while shown, back to the picture on leaving
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (old == null && scene != null) {
                MobilePlatform.addPowerListener(onPower, Platform::runLater);
                updateBattery();
            } else if (scene == null) {
                MobilePlatform.removePowerListener(onPower);
                live.setSelectedIndex(PHOTO);
            }
        });

        mast.textProperty().bind(Bindings.createStringBinding(() -> String.format(Locale.ROOT, "Mast %.1f m",
                MAST_HEIGHT + mastStick.getY() * MAST_TRAVEL), mastStick.yProperty()));
        stop.iconProperty().bind(Bindings.when(stopped).then(Icons.PLAY).otherwise(Icons.STOP));
        stop.accessibleTextProperty().bind(Bindings.when(stopped).then("Resume").otherwise("Stop"));
        stop.getStyleClass().addAll("teleop-surface", "teleop-stop", Styles.DESTRUCTIVE);
        stop.setOnAction(event -> stopped.set(!stopped.get()));
        stopped.addListener((obs, old, value) -> {
            content.pseudoClassStateChanged(STOPPED, value);
            Styles.toggleStyleClass(stop, Styles.DESTRUCTIVE);
        });

        shutter.getStyleClass().add("teleop-surface");
        shutter.setVisible(false);
        shutter.setManaged(false);
        shutter.disableProperty().bind(stopped);
        flash.getStyleClass().add("teleop-flash");
        flash.setMouseTransparent(true);
        flash.setOpacity(0);
        back.getStyleClass().add("teleop-surface");
        settings.getStyleClass().add("teleop-surface");
        var bar = new BorderPane() {
            // the tape shrinks first, then the robot's name, the latency, the battery and the compass go
            // while the bar is wider than the phone, the dot still shows the state (phones round 93edc7a08)
            @Override
            protected void layoutChildren() {
                double width = getWidth() - snappedLeftInset() - snappedRightInset();
                var optional = batteryKnown ? List.of(name, latency, battery, getCenter())
                        : List.of(name, latency, getCenter());
                optional.forEach(node -> setShown(node, true));
                for (Node node : optional) {
                    double center = getCenter().isManaged() ? getCenter().minWidth(-1) : 0;
                    if (getLeft().prefWidth(-1) + center + getRight().prefWidth(-1) <= width) {
                        break;
                    }
                    setShown(node, false);
                }
                super.layoutChildren();
            }

            // BorderPane's is its sides' preferred widths, which would keep the bar as wide as with all of them
            @Override
            protected double computeMinWidth(double height) {
                return snappedLeftInset() + getLeft().minWidth(-1) + getCenter().minWidth(-1) + getRight().minWidth(-1)
                        + snappedRightInset();
            }
        };
        var robot = new HBox(6, back, pill());
        robot.setAlignment(Pos.CENTER_LEFT);
        robot.setFillHeight(false);
        var actions = new HBox(6, live, shutter, stop, settings);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setFillHeight(false);
        bar.setLeft(robot);
        bar.setRight(actions);
        // apart from its neighbors also while the tape shrinks
        var center = new StackPane(compass());
        center.setPadding(new Insets(0, 6, 0, 6));
        bar.setCenter(center);

        var readouts = new VBox(8, surface(mast));
        readouts.setAlignment(Pos.BOTTOM_CENTER);
        readouts.setFillWidth(false);
        var sticks = new HBox(16, mastStick, readouts, camera);
        sticks.setAlignment(Pos.BOTTOM_CENTER);
        HBox.setHgrow(readouts, Priority.ALWAYS);
        overlay.setTop(bar);
        overlay.setBottom(sticks);
        overlay.getStyleClass().add("teleop-overlay");
        // the picture under the system bars, the controls out of them
        safeAreaProperty().addListener((obs, old, insets) -> StackPane.setMargin(overlay, insets));

        content.getStyleClass().addAll("teleop", Styles.DARK_SCHEME);
        content.getStylesheets().add(STYLESHEET);
        content.getChildren().setAll(picture, flash, overlay);
        setContent(content);
        setTopAppBarVisible(false);
        setTabBarVisible(false);
        setExtendsUnderSystemBars(true);
        // light status bar icons over the picture
        setSystemBarsAppearance(MobileTheme.Appearance.DARK);
        setOrientationLock(ScreenOrientation.LANDSCAPE);
        setKeepScreenOn(true);
    }

    Joystick getMastStick() {
        return mastStick;
    }

    Joystick getCamera() {
        return camera;
    }

    ImageRegion getPicture() {
        return picture;
    }

    IconButton getStop() {
        return stop;
    }

    Label getMast() {
        return mast;
    }

    Region getDot() {
        return dot;
    }

    SegmentedControl getLive() {
        return live;
    }

    Region getBattery() {
        return battery;
    }

    Region getRing() {
        return ring;
    }

    IconButton getSettings() {
        return settings;
    }

    IconButton getShutter() {
        return shutter;
    }

    Label getHeading() {
        return heading;
    }

    NativeViewHandle getPreviewHandle() {
        return previewHandle;
    }

    // the live camera with the ring under the controls, or the picture with the camera's view closed
    void setLive(boolean value) {
        if (value == isLive()) {
            return;
        }
        if (value) {
            previewHandle = MobileCamera.getPreview();
            preview = MobileFx.nativeView(previewHandle);
            preview.setInteractive(false);
            content.getChildren().setAll(preview, ring, flash, overlay);
        } else {
            content.getChildren().setAll(picture, flash, overlay);
            previewHandle.close();
            previewHandle = null;
            preview = null;
        }
        shutter.setVisible(value);
        shutter.setManaged(value);
        live.setSelectedIndex(value ? CAMERA : PHOTO);
    }

    boolean isLive() {
        return preview != null && preview.getParent() == content;
    }

    // a still in the cache with a flash over the picture, a snackbar for how it went
    void takeStill() {
        if (!isLive()) {
            new Snackbar("No still: the camera is not running").show(getShell());
            return;
        }
        var fade = new FadeTransition(Duration.millis(150), flash);
        fade.setFromValue(0.7);
        fade.setToValue(0);
        fade.playFromStart();
        var file = MobilePlatform.getCacheDirectory().resolve("teleop-" + STILL_TIME.format(LocalDateTime.now()) + ".jpg");
        MobileCamera.takeStill(file).whenCompleteAsync((saved, error) -> new Snackbar(error == null ? "Still saved"
                : "No still: " + (error.getCause() == null ? error : error.getCause()).getMessage()).show(getShell()), Platform::runLater);
    }

    // asks for the camera the first time, back on Photo without it
    private void startLive() {
        MobileCamera.setPreviewFill(true);
        MobileCamera.requestPermission().thenAcceptAsync(status -> {
            if (live.getSelectedIndex() != CAMERA) {
                return;
            }
            if (status == PermissionStatus.GRANTED && content.getScene() != null && MobileCamera.startPreview()) {
                setLive(true);
            } else {
                live.setSelectedIndex(PHOTO);
            }
        }, Platform::runLater);
    }

    // the level as the fill and in percent, all hidden while unknown
    private void updateBattery() {
        updateBattery(MobilePlatform.getBatteryLevel());
    }

    void updateBattery(double level) {
        batteryKnown = !Double.isNaN(level);
        setShown(battery, batteryKnown);
        if (batteryKnown) {
            batteryLevel.set(level);
            batteryText.setText(String.format(Locale.ROOT, "%.0f %%", level));
            cell.pseudoClassStateChanged(LOW, level <= LOW_BATTERY);
        }
    }

    // a tape of ticks and directions scrolled under a fixed caret, two turns wide to wrap at any heading
    private Region compass() {
        var row = new Pane();
        for (int degrees = -180; degrees <= 540; degrees += 15) {
            double x = (degrees + 180) * PX_PER_DEGREE;
            var tick = new Region();
            tick.getStyleClass().add("teleop-tick");
            tick.relocate(x, 11);
            row.getChildren().add(tick);
            if (degrees % 45 == 0) {
                tick.getStyleClass().add("major");
                var direction = TextRole.BADGE.label(DIRECTIONS[Math.floorMod(degrees, 360) / 45]);
                direction.setMinWidth(DIRECTION_WIDTH);
                direction.setMaxWidth(DIRECTION_WIDTH);
                direction.setAlignment(Pos.CENTER);
                direction.relocate(x - DIRECTION_WIDTH / 2, 0);
                row.getChildren().add(direction);
            }
        }
        row.setManaged(false);
        var tape = new StackPane(row);
        tape.getStyleClass().add("teleop-tape");
        var clip = new Rectangle();
        clip.widthProperty().bind(tape.widthProperty());
        clip.heightProperty().bind(tape.heightProperty());
        tape.setClip(clip);
        row.translateXProperty().bind(Bindings.createDoubleBinding(() -> tape.getWidth() / 2 - (getHeadingDegrees() + 180) * PX_PER_DEGREE,
                camera.xProperty(), tape.widthProperty()));
        var caret = new Region();
        caret.getStyleClass().add("teleop-caret");
        StackPane.setAlignment(caret, Pos.BOTTOM_CENTER);
        tape.getChildren().add(caret);
        heading.getStyleClass().addAll(TextRole.FOOTNOTE.getStyleClass());
        heading.textProperty().bind(Bindings.createStringBinding(() -> Math.round(getHeadingDegrees()) % 360 + "°", camera.xProperty()));
        var strip = new VBox(tape, heading);
        strip.setAlignment(Pos.CENTER);
        var surface = surface(strip);
        surface.getStyleClass().add("teleop-compass");
        surface.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return surface;
    }

    // [deg] 0..360, the camera's turn added to the robot's heading
    private double getHeadingDegrees() {
        double degrees = (HEADING + camera.getX() * HEADING_TRAVEL) % 360;
        return degrees < 0 ? degrees + 360 : degrees;
    }

    // the robot's name and its connection, a dot in its color before them, the phone's battery after them
    private Region pill() {
        dot.getStyleClass().add("teleop-dot");
        dot.setAccessibleRole(AccessibleRole.TEXT);
        dot.accessibleTextProperty().bind(Bindings.when(stopped).then("Stopped").otherwise("Connected"));
        var pill = new HBox(10, dot, name, signal, latency, battery);
        pill.getStyleClass().add("teleop-surface");
        return pill;
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private static Region surface(Node node) {
        var surface = new StackPane(node);
        surface.getStyleClass().add("teleop-surface");
        return surface;
    }

    private static final String STYLESHEET = TeleopPage.class.getResource("teleop.css").toExternalForm();
    private static final String ON_MEDIA = "on-media";
    private static final PseudoClass STOPPED = PseudoClass.getPseudoClass("stopped");
    private static final PseudoClass LOW = PseudoClass.getPseudoClass("low");
    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    private static final DateTimeFormatter STILL_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
    private static final int PHOTO = 0;
    private static final int CAMERA = 1;
    // [m] the mast at rest and how far a full stick moves it, [1] of the picture's size
    private static final double MAST_HEIGHT = 1.2;
    private static final double MAST_TRAVEL = 0.6;
    private static final double PAN = 0.04;
    // [%] where the battery's fill turns to the error color
    private static final double LOW_BATTERY = 20;
    // [1] of the link's 4 bars, [ms] its latency
    private static final int LINK_LEVEL = 3;
    private static final int LATENCY_MS = 24;
    // [deg] the robot's heading and how far a full stick turns the camera, [px] of the tape per degree and per direction
    private static final double HEADING = 300;
    private static final double HEADING_TRAVEL = 60;
    private static final double PX_PER_DEGREE = 2;
    private static final double DIRECTION_WIDTH = 24;
    private static final String[] DIRECTIONS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private final StackPane content = new StackPane();
    private final ImageRegion picture = new ImageRegion(SamplePhotos.photo("treadward-teleop.jpg"));
    private final IconButton back = new IconButton(Icons.ARROW_BACK, button -> MobileRoot.of(button).back());
    private final IconButton settings = new IconButton(Icons.SETTINGS, SamplerPages::showInfo);
    private final Label name = TextRole.HEADLINE.label("Treadward");
    private final Region dot = new Region();
    private final Label batteryText = new Label();
    private final StackPane cell = new StackPane();
    private final DoubleProperty batteryLevel = new SimpleDoubleProperty();
    private final Runnable onPower = this::updateBattery;
    private final HBox signal = new HBox(2);
    private final Label latency = new Label();
    private final Label heading = new Label();
    private final HBox battery;
    private boolean batteryKnown;
    private final IconButton stop = new IconButton();
    private final BooleanProperty stopped = new SimpleBooleanProperty();
    private final Joystick mastStick = new Joystick();
    private final Joystick camera = new Joystick();
    private final Label mast = new Label();
    private final SegmentedControl live = new SegmentedControl("Photo", "Camera");
    private final Region ring = new Region();
    private final Region flash = new Region();
    private final IconButton shutter = new IconButton(Icons.CAMERA, this::takeStill);
    private final BorderPane overlay = new BorderPane();
    private NativeViewHandle previewHandle;
    private NativeView preview;

}
