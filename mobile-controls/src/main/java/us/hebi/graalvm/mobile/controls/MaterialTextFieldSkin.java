package us.hebi.graalvm.mobile.controls;

import javafx.animation.Transition;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Material 3's outlined text field: the prompt text is the label (style class "floating-label"),
 * inside the field while it is empty and unfocused, otherwise shrunk to 12 of 16 dp on the outline,
 * whose line its background covers. It moves with the emphasized curve in about 400 ms as on the
 * phones, the caret is in the tint.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextField.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialTextFieldSkin extends CaretTextFieldSkin {

    public MaterialTextFieldSkin(TextField control) {
        super(control);
        label.getStyleClass().add("floating-label");
        label.textProperty().bind(control.promptTextProperty());
        label.visibleProperty().bind(control.promptTextProperty().isNotEmpty());
        label.setManaged(false);
        label.setMouseTransparent(true);
        getChildren().add(label);
        progress = isFloating() ? 1 : 0;
        registerInvalidationListener(control.focusedProperty(), obs -> moveLabel());
        registerInvalidationListener(control.textProperty(), obs -> moveLabel());
    }

    @Override
    public void dispose() {
        move.stop();
        getChildren().remove(label);
        super.dispose();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        double labelWidth = snapSizeX(Math.min(label.prefWidth(-1), width + label.snappedLeftInset() + label.snappedRightInset()));
        double labelHeight = snapSizeY(label.prefHeight(-1));
        // the text where the field's text starts, the background's padding before it
        label.resizeRelocate(snapPositionX(x - label.snappedLeftInset()), snapPositionY(y + (height - labelHeight) / 2),
                labelWidth, labelHeight);
        showLabel();
    }

    private boolean isFloating() {
        var control = getSkinnable();
        return control.isFocused() || (control.getText() != null && !control.getText().isEmpty());
    }

    private void moveLabel() {
        double target = isFloating() ? 1 : 0;
        if (target == progress && move.getStatus() != Transition.Status.RUNNING) {
            return;
        }
        move.stop();
        from = progress;
        to = target;
        if (Motion.isOn(getSkinnable())) {
            move.playFromStart();
        } else {
            progress = target;
            showLabel();
        }
    }

    // scaled from its left edge, its middle on the outline at the top
    private void showLabel() {
        double scale = 1 - (1 - FLOATING_SCALE) * progress;
        label.setScaleX(scale);
        label.setScaleY(scale);
        label.setTranslateX(-label.getWidth() * (1 - scale) / 2);
        label.setTranslateY(-(label.getLayoutY() + label.getHeight() / 2) * progress);
    }

    private final Label label = new Label();
    private double progress;
    private double from;
    private double to;

    private final Transition move = new Transition() {
        {
            setCycleDuration(MOVE);
            setInterpolator(Motion.EMPHASIZED);
        }

        @Override
        protected void interpolate(double fraction) {
            progress = from + (to - from) * fraction;
            showLabel();
        }
    };

    // bodySmall over bodyLarge
    private static final double FLOATING_SCALE = 12.0 / 16;
    // measured on the S20 and the Android 16 phone, emphasized in about 403 ms both ways
    private static final Duration MOVE = Duration.millis(400);

}
