package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Material 3's outlined text field: the prompt text is the label (style class "floating-label"),
 * inside the field while it is empty and unfocused, otherwise shrunk to 12 of 16 dp on the outline,
 * whose line its background covers. It moves on FastSpatial as Compose's TextField with the standard and
 * expressive schemes, with easing on the emphasized curve in about 400 ms as Views' on the phones. The
 * caret is in the tint.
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
        move.set(isFloating() ? 1 : 0);
        registerInvalidationListener(control.focusedProperty(), obs -> moveLabel());
        registerInvalidationListener(control.textProperty(), obs -> moveLabel());
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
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
        if (target == move.getValue() && move.getStatus() != Animation.Status.RUNNING) {
            return;
        }
        var spring = Motion.Token.FAST_SPATIAL.spring(scheme.get(), getSkinnable());
        if (!Motion.isOn(getSkinnable())) {
            move.set(target);
        } else if (spring != null) {
            move.animateTo(spring, target);
        } else {
            move.animateTo(target, MOVE, Motion.EMPHASIZED);
        }
    }

    // scaled from its left edge, its middle on the outline at the top
    private void showLabel() {
        double progress = move.getValue();
        double scale = 1 - (1 - FLOATING_SCALE) * progress;
        label.setScaleX(scale);
        label.setScaleY(scale);
        label.setTranslateX(-label.getWidth() * (1 - scale) / 2);
        label.setTranslateY(-(label.getLayoutY() + label.getHeight() / 2) * progress);
    }

    private final Label label = new Label();
    // 0 in the field, 1 on the outline
    final SpringTransition move = new SpringTransition(PRECISION, progress -> showLabel());
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);

    // bodySmall over bodyLarge
    private static final double FLOATING_SCALE = 12.0 / 16;
    // measured on the S20 and the Android 16 phone, emphasized in about 403 ms both ways
    private static final Duration MOVE = Duration.millis(400);
    private static final double PRECISION = 0.001;
    private static final CssMetaData<TextField, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof MaterialTextFieldSkin skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(CaretTextFieldSkin.getClassCssMetaData());
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
