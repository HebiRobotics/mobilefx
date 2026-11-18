package us.hebi.mobilefx.sampler.apps.teleop;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.sampler.SamplePhotos;

import java.util.Locale;

/**
 * Treadward's camera picture with the controls over it on dark surfaces (teleop.css): the left stick raises the mast,
 * the right one turns the camera both ways, and STOP holds both sticks until Resume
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
        var actions = new HBox(8, surface(battery), stop);
        actions.setAlignment(Pos.CENTER_RIGHT);
        bar.setLeft(robot);
        bar.setRight(actions);

        var readouts = new VBox(8, surface(mast));
        readouts.setAlignment(Pos.BOTTOM_CENTER);
        readouts.setFillWidth(false);
        var sticks = new HBox(16, mastStick, readouts, camera);
        sticks.setAlignment(Pos.BOTTOM_CENTER);
        HBox.setHgrow(readouts, Priority.ALWAYS);
        var overlay = new BorderPane(null, bar, null, sticks, null);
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

    private static Region surface(Label label) {
        var surface = new StackPane(label);
        surface.getStyleClass().add("teleop-surface");
        return surface;
    }

    private static final String STYLESHEET = TeleopPage.class.getResource("teleop.css").toExternalForm();
    private static final String ON_MEDIA = "on-media";
    private static final PseudoClass STOPPED = PseudoClass.getPseudoClass("stopped");
    // [m] the mast at rest and how far a full stick moves it, [1] of the picture's size
    private static final double MAST_HEIGHT = 1.2;
    private static final double MAST_TRAVEL = 0.6;
    private static final double PAN = 0.04;

    private final StackPane content = new StackPane();
    private final ImageRegion picture = new ImageRegion(SamplePhotos.photo("treadward-teleop.jpg"));
    private final IconButton back = new IconButton(Icons.ARROW_BACK, button -> MobileRoot.of(button).back());
    private final Label state = new Label();
    private final Label battery = new Label("78 %");
    private final Button stop = new Button();
    private final BooleanProperty stopped = new SimpleBooleanProperty();
    private final Joystick mastStick = new Joystick();
    private final Joystick camera = new Joystick();
    private final Label mast = new Label();

}
