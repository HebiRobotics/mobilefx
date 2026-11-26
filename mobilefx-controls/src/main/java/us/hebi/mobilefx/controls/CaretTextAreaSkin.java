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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * TextArea's own skin with the caret in the tint, blinking by -mobile-motion ({@link Caret}), the
 * phones' handles at the ends of a selection ({@link SelectionHandles}) and their touch editing with the
 * edit menu ({@link TextTouch}), iOS's inline prediction like the placeholder ({@link PredictionPaint}) and the rows
 * that grow with the text up to {@link InputTraits#setMaxRows}. Public for the stylesheet, not API.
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

    // the height of the text itself, the content's pref height holds the viewport's and would never shrink. Rows are
    // empty lines in the text's bounds type: TextAreaSkin's row height is from before the CSS and varies with earlier
    // measures (PrismTextLayout keeps a stale cacheKey for "", not filed). A font's line gap goes between the lines
    // only, so n rows are measured as n lines rather than n times one
    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double pref = super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
        TextArea area = getSkinnable();
        int maxRows = InputTraits.getMaxRows(area);
        // the text before the first layout too, a parent asks for the pref before it and keeps the answer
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
        // the text has no more lines than its height holds rows, so a larger max, such as FormField's Integer.MAX_VALUE
        // for no limit, is measured one row above that instead of as that many empty lines
        int held = (int) Math.min(Math.ceil(textHeight / rowsHeight(1)) + 1, Integer.MAX_VALUE);
        int cap = Math.max(Math.min(maxRows, held), prefRows);
        double rows = Math.min(Math.max(textHeight, rowsHeight(prefRows)), rowsHeight(cap));
        // wrapped text never scrolls sideways, but the stock pref keeps room for the horizontal scroll bar
        double chrome = area.isWrapText()
                ? topInset + scrollPane.snappedTopInset() + scrollPane.snappedBottomInset() + bottomInset
                : pref - scrollPane.snapSpaceY(scrollPane.getPrefViewportHeight());
        return chrome + content.snappedTopInset() + rows + content.snappedBottomInset();
    }

    // the first line's baseline below the scroll pane's padding too, which TextAreaSkin leaves out
    @Override
    public double computeBaselineOffset(double topInset, double rightInset, double bottomInset, double leftInset) {
        double baseline = super.computeBaselineOffset(topInset, rightInset, bottomInset, leftInset);
        return getChildren().get(0) instanceof ScrollPane scrollPane ? baseline + scrollPane.snappedTopInset() : baseline;
    }

    // the scroll pane's min can be taller than the measured pref and changes with earlier layouts
    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double min = super.computeMinHeight(width, topInset, rightInset, bottomInset, leftInset);
        return Math.min(min, computePrefHeight(width, topInset, rightInset, bottomInset, leftInset));
    }

    // one row as computePrefHeight measures it, also for an area whose pref was never asked
    double rowHeight() {
        if (text == null) {
            text = SelectionHandles.findText(getChildren());
        }
        if (text == null) {
            return 0;
        }
        lines.setFont(text.getFont());
        lines.setBoundsType(text.getBoundsType());
        return rowsHeight(1);
    }

    // n rows as the first line and n - 1 steps to a second, so a huge min lays out no string of that many lines
    private double rowsHeight(int count) {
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
    private HitInfo hit(double x, double y) {
        Node content = handles.text().getParent().getParent();
        Point2D local = content.sceneToLocal(getSkinnable().localToScene(x, y));
        return getIndex(local.getX(), local.getY());
    }

    // null until the first layout found the text
    TextTouch touch() {
        return touch;
    }

    // Compose's rule for a field without singleLine: with an action as its return key Return is that action, which a
    // multiline FormField runs its onAction for. Shift+Return from a hardware keyboard is a new line with any return
    // key, as JavaFX binds only an unshifted Enter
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
    private PredictionPaint prediction;
    private Text text;
    private final Text lines = new Text();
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
