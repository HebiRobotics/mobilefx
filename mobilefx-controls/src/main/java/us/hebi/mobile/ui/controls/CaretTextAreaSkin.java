package us.hebi.mobile.ui.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.TextArea;
import javafx.scene.control.skin.TextAreaSkin;
import javafx.scene.text.HitInfo;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * TextArea's own skin with the caret in the tint, blinking by -mobile-motion ({@link Caret}), the
 * phones' handles at the ends of a selection ({@link SelectionHandles}) and their touch editing with the
 * edit menu ({@link TextTouch}), and iOS's inline prediction like the placeholder ({@link PredictionPaint})
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextArea.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CaretTextAreaSkin extends TextAreaSkin {

    public CaretTextAreaSkin(TextArea control) {
        super(control);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // Caret blinks instead. TextInputControlSkin's own Timeline started with every move of the caret, also without the
    // focus, and pulsed in every frame for a caret that Caret draws
    @Override
    public void setCaretAnimating(boolean value) {
        super.setCaretAnimating(false);
    }

    // the caret and the text are inside the scroll pane, which has its nodes once it has a skin
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        if (caret == null) {
            caret = Caret.find(getSkinnable(), getChildren(), motion);
        }
        if (handles == null) {
            handles = SelectionHandles.find(getSkinnable(), getChildren(), motion);
            if (handles != null) {
                touch = new TextTouch(getSkinnable(), handles, this::hit, motion, handlesCross);
                prediction = new PredictionPaint(getSkinnable(), handles.text(), highlightTextFillProperty(), promptTextFillProperty());
            }
        } else {
            handles.invalidate();
        }
    }

    // getIndex takes the coordinates of the content, which scrolls inside the area
    private HitInfo hit(double x, double y) {
        Node content = handles.text().getParent().getParent();
        Point2D local = content.sceneToLocal(getSkinnable().localToScene(x, y));
        return getIndex(local.getX(), local.getY());
    }

    // null until the first layout found the text
    TextTouch touch() {
        return touch;
    }

    @Override
    public void dispose() {
        if (prediction != null) {
            prediction.dispose();
        }
        if (touch != null) {
            touch.dispose();
        }
        if (handles != null) {
            handles.dispose();
        }
        if (caret != null) {
            caret.dispose();
        }
        super.dispose();
    }

    private Caret caret;
    private SelectionHandles handles;
    private TextTouch touch;
    private PredictionPaint prediction;
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableBooleanProperty handlesCross = TextTouch.crossProperty(this, HANDLES_CROSS);

    private static final CssMetaData<TextArea, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof CaretTextAreaSkin skin ? skin.motion : null);
    private static final CssMetaData<TextArea, Boolean> HANDLES_CROSS = TextTouch.crossMetaData(
            control -> control.getSkin() instanceof CaretTextAreaSkin skin ? skin.handlesCross : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(TextAreaSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(HANDLES_CROSS);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
