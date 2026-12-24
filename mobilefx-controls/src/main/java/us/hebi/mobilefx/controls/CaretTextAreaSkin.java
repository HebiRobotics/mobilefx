package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.skin.TextAreaSkin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.text.HitInfo;
import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * TextAreaSkin with the features of the text areas on the phones:
 * <ul>
 * <li>a caret in the tint that blinks as set by -mobile-motion ({@link Caret})</li>
 * <li>handles at the ends of a selection ({@link SelectionHandles})</li>
 * <li>touch editing with the edit menu ({@link TextTouch})</li>
 * <li>the inline predictions of iOS, drawn like the placeholder ({@link PredictionPainter})</li>
 * <li>rows that grow with the text up to {@link InputTraits#setMaxRows}</li>
 * </ul>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = TextArea.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CaretTextAreaSkin extends TextAreaSkin {

    public CaretTextAreaSkin(TextArea control) {
        super(control);
        control.addEventFilter(KeyEvent.KEY_PRESSED, onReturn);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The class Caret does the blinking instead. The Timeline of the stock skin runs whenever the caret moves, even
    // without the focus (jfx27u TextInputControlSkin.java:812).
    @Override
    public void setCaretAnimating(boolean value) {
        super.setCaretAnimating(false);
    }

    // the caret and the text are inside the scroll pane, which has its nodes once it has a skin
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        if (caret == null) {
            caret = Caret.create(getSkinnable(), getChildren(), motion);
        }
        if (handles == null) {
            handles = SelectionHandles.create(getSkinnable(), getChildren(), motion);
            if (handles != null) {
                touch = new TextTouch(getSkinnable(), handles, this::hitTest, motion, handlesCross);
                prediction = new PredictionPainter(getSkinnable(), handles.getTextNode(), highlightTextFillProperty(), promptTextFillProperty());
            }
        } else {
            handles.invalidate();
        }
    }

    // Measures the height of the text, because the pref height of the content includes the viewport and never shrinks.
    // The rows are measured as empty lines with the bounds type of the text, because the row height of TextAreaSkin is
    // from before the CSS (jfx27u TextAreaSkin.java:1044).
    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double pref = super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
        TextArea area = getSkinnable();
        int maxRows = InputTraits.getMaxRows(area);
        // also find the text before the first layout, because a parent asks for the pref height before that and keeps
        // the result
        if (text == null) {
            text = SelectionHandles.findText(getChildren());
        }
        if (text == null || !(getChildren().get(0) instanceof ScrollPane scrollPane)
                || !(scrollPane.getContent() instanceof Region content)) {
            return pref;
        }
        lines.setFont(text.getFont());
        lines.setBoundsType(text.getBoundsType());
        int prefRows = area.getPrefRowCount();
        double textHeight = text.getLayoutBounds().getHeight();
        // if the max is above the lines of the text, such as Integer.MAX_VALUE in FormField, one row more than the text
        // is enough
        int held = (int) Math.min(Math.ceil(textHeight / computeRowsHeight(1)) + 1, Integer.MAX_VALUE);
        int cap = Math.max(Math.min(maxRows, held), prefRows);
        double rows = Math.min(Math.max(textHeight, computeRowsHeight(prefRows)), computeRowsHeight(cap));
        // wrapped text never scrolls sideways, but the stock pref keeps room for the horizontal scroll bar
        double chrome = area.isWrapText()
                ? topInset + scrollPane.snappedTopInset() + scrollPane.snappedBottomInset() + bottomInset
                : pref - scrollPane.snapSpaceY(scrollPane.getPrefViewportHeight());
        return chrome + content.snappedTopInset() + rows + content.snappedBottomInset();
    }

    // the baseline of the first line, including the padding of the scroll pane that TextAreaSkin leaves out
    @Override
    public double computeBaselineOffset(double topInset, double rightInset, double bottomInset, double leftInset) {
        double baseline = super.computeBaselineOffset(topInset, rightInset, bottomInset, leftInset);
        return getChildren().get(0) instanceof ScrollPane scrollPane ? baseline + scrollPane.snappedTopInset() : baseline;
    }

    // the min height of the scroll pane can be above the measured pref height, and it changes with earlier layouts
    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double min = super.computeMinHeight(width, topInset, rightInset, bottomInset, leftInset);
        return Math.min(min, computePrefHeight(width, topInset, rightInset, bottomInset, leftInset));
    }

    // one row as computePrefHeight measures it, also for an area whose pref was never requested
    double computeRowHeight() {
        if (text == null) {
            text = SelectionHandles.findText(getChildren());
        }
        if (text == null) {
            return 0;
        }
        lines.setFont(text.getFont());
        lines.setBoundsType(text.getBoundsType());
        return computeRowsHeight(1);
    }

    // the first line plus count - 1 times the height of another line, so a huge count does not lay out that many lines
    private double computeRowsHeight(int count) {
        if (count <= 0) {
            return 0;
        }
        lines.setText("");
        double one = lines.getLayoutBounds().getHeight();
        if (count == 1) {
            return one;
        }
        lines.setText("\n");
        return one + (count - 1) * (lines.getLayoutBounds().getHeight() - one);
    }

    // getIndex takes the coordinates of the content, which scrolls inside the area
    private HitInfo hitTest(double x, double y) {
        Node content = handles.getTextNode().getParent().getParent();
        Point2D local = content.sceneToLocal(getSkinnable().localToScene(x, y));
        return getIndex(local.getX(), local.getY());
    }

    // null until the first layout found the text
    TextTouch getTextTouch() {
        return touch;
    }

    // As in Compose without singleLine, Return runs the action if the return key is set to one. Shift+Return still adds
    // a new line. JavaFX only binds Enter without Shift (jfx27u TextAreaBehavior.java:99), so this is done here.
    private void returnPressed(KeyEvent event) {
        TextArea area = getSkinnable();
        InputTraits.ReturnKey returnKey = InputTraits.getReturnKey(area);
        boolean action = returnKey != null && returnKey != InputTraits.ReturnKey.DEFAULT;
        if (event.getCode() != KeyCode.ENTER || !action && !event.isShiftDown()
                || event.isControlDown() || event.isAltDown() || event.isMetaDown()) {
            return;
        }
        event.consume();
        if (!event.isShiftDown()) {
            area.fireEvent(new ActionEvent(area, area));
        } else if (area.isEditable()) {
            area.replaceSelection("\n");
        }
    }

    @Override
    public void dispose() {
        if (getSkinnable() != null) {
            getSkinnable().removeEventFilter(KeyEvent.KEY_PRESSED, onReturn);
        }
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

    private final EventHandler<KeyEvent> onReturn = this::returnPressed;
    private Caret caret;
    private SelectionHandles handles;
    private TextTouch touch;
    private PredictionPainter prediction;
    private Text text;
    private final Text lines = new Text();
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableBooleanProperty handlesCross = TextTouch.createHandlesCrossProperty(this, HANDLES_CROSS);

    private static final CssMetaData<TextArea, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof CaretTextAreaSkin skin ? skin.motion : null);
    private static final CssMetaData<TextArea, Boolean> HANDLES_CROSS = TextTouch.createCrossMetaData(
            control -> control.getSkin() instanceof CaretTextAreaSkin skin ? skin.handlesCross : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(TextAreaSkin.getClassCssMetaData(),
            MOTION, HANDLES_CROSS);

}
