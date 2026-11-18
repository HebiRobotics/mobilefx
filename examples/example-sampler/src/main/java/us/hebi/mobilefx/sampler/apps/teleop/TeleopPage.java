package us.hebi.mobilefx.sampler.apps.teleop;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.PermissionStatus;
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
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.sampler.SamplePhotos;

import java.util.Locale;

/**
 * Treadward's camera picture with the controls over it on dark surfaces (teleop.css): the left stick raises the mast,
 * the right one turns the camera both ways, and STOP holds both sticks until Resume. On a phone Photo | Camera
 * switches to the live camera, where the right stick moves a ring over it instead. The battery is the phone's, hidden
 * where the system does not tell, and the screen stays on while the page shows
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
        var modes = surface(live);
        modes.getStyleClass().add("teleop-modes");
        modes.visibleProperty().bind(live.visibleProperty());
        modes.managedProperty().bind(live.managedProperty());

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
        var row = new HBox(6, level, batteryText);
        row.setAlignment(Pos.CENTER);
        battery = surface(row);
        updateBattery();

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
        state.textProperty().bind(Bindings.when(stopped).then("Stopped").otherwise("Connected"));
        stop.textProperty().bind(Bindings.when(stopped).then("Resume").otherwise("STOP"));
        stop.getStyleClass().add(Styles.DESTRUCTIVE);
        stop.setOnAction(event -> stopped.set(!stopped.get()));
        stopped.addListener((obs, old, value) -> {
            content.pseudoClassStateChanged(STOPPED, value);
            Styles.toggleStyleClass(stop, Styles.DESTRUCTIVE);
        });

        back.getStyleClass().add("teleop-surface");
        var bar = new BorderPane();
        var robot = new HBox(8, back, pill());
        robot.setAlignment(Pos.CENTER_LEFT);
        var actions = new HBox(8, modes, battery, stop);
        actions.setAlignment(Pos.CENTER_RIGHT);
        bar.setLeft(robot);
        bar.setRight(actions);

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
        content.getChildren().setAll(picture, overlay);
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

    Button getStop() {
        return stop;
    }

    Label getMast() {
        return mast;
    }

    Label getState() {
        return state;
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
            content.getChildren().setAll(preview, ring, overlay);
        } else {
            content.getChildren().setAll(picture, overlay);
            previewHandle.close();
            previewHandle = null;
            preview = null;
        }
        live.setSelectedIndex(value ? CAMERA : PHOTO);
    }

    boolean isLive() {
        return preview != null && preview.getParent() == content;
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
        double level = MobilePlatform.getBatteryLevel();
        battery.setVisible(!Double.isNaN(level));
        battery.setManaged(battery.isVisible());
        if (battery.isVisible()) {
            batteryLevel.set(level);
            batteryText.setText(String.format(Locale.ROOT, "%.0f %%", level));
            cell.pseudoClassStateChanged(LOW, level <= LOW_BATTERY);
        }
    }

    // the robot's name and its connection, a dot in its color before them
    private Region pill() {
        var dot = new Region();
        dot.getStyleClass().add("teleop-dot");
        var name = TextRole.HEADLINE.label("Treadward");
        state.getStyleClass().addAll(TextRole.SUBHEADLINE.getStyleClass());
        var pill = new HBox(10, dot, name, state);
        pill.getStyleClass().add("teleop-surface");
        return pill;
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
    private static final int PHOTO = 0;
    private static final int CAMERA = 1;
    // [m] the mast at rest and how far a full stick moves it, [1] of the picture's size
    private static final double MAST_HEIGHT = 1.2;
    private static final double MAST_TRAVEL = 0.6;
    private static final double PAN = 0.04;
    // [%] where the battery's fill turns to the error color
    private static final double LOW_BATTERY = 20;

    private final StackPane content = new StackPane();
    private final ImageRegion picture = new ImageRegion(SamplePhotos.photo("treadward-teleop.jpg"));
    private final IconButton back = new IconButton(Icons.ARROW_BACK, button -> MobileRoot.of(button).back());
    private final Label state = new Label();
    private final Label batteryText = new Label();
    private final StackPane cell = new StackPane();
    private final DoubleProperty batteryLevel = new SimpleDoubleProperty();
    private final Runnable onPower = this::updateBattery;
    private final Region battery;
    private final Button stop = new Button();
    private final BooleanProperty stopped = new SimpleBooleanProperty();
    private final Joystick mastStick = new Joystick();
    private final Joystick camera = new Joystick();
    private final Label mast = new Label();
    private final SegmentedControl live = new SegmentedControl("Photo", "Camera");
    private final Region ring = new Region();
    private final BorderPane overlay = new BorderPane();
    private NativeViewHandle previewHandle;
    private NativeView preview;

}
