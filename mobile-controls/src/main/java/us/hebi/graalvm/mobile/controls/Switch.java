package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.TranslateTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * On/off state of a setting. Shows the value only, the row around it is the touch target. The
 * thumb slides across when the value changes, on iOS with UIKit's spring, which a quick second
 * tap turns around mid-way.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Switch extends StackPane {

    public Switch() {
        getStyleClass().add("switch");
        thumb.getStyleClass().add("thumb");
        thumb.setMouseTransparent(true);
        StackPane.setAlignment(thumb, Pos.CENTER_LEFT);
        getChildren().add(thumb);
        slide.setInterpolator(Motion.ACCELERATE_DECELERATE);
        value.addListener(obs -> update(true));
        update(false);
    }

    public BooleanProperty valueProperty() {
        return value;
    }

    private void update(boolean animate) {
        boolean on = value.get();
        pseudoClassStateChanged(ON, on);
        double x = on ? TRAVEL : 0;
        slide.stop();
        if (!animate || !Motion.isOn(this)) {
            spring.set(x);
        } else if (Motion.ANDROID) {
            slide.setToX(x);
            slide.playFromStart();
        } else {
            if (spring.getStatus() == Animation.Status.STOPPED) {
                spring.set(thumb.getTranslateX());
            }
            spring.animateTo(Motion.SWITCH, x);
        }
    }

    private final Region thumb = new Region();
    private final BooleanProperty value = new SimpleBooleanProperty();
    private final TranslateTransition slide = new TranslateTransition(Motion.SWITCH_SLIDE, thumb);
    private final SpringTransition spring = new SpringTransition(PRECISION, thumb::setTranslateX);

    private static final PseudoClass ON = PseudoClass.getPseudoClass("on");
    // the track width minus its padding and the thumb, see .switch in _controls.scss
    private static final double TRAVEL = 20;
    private static final double PRECISION = 0.05;

}
