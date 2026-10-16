package us.hebi.mobile.ui.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

/**
 * The lens over the text under a finger, on the magnifier layer of the control's {@link MobileRoot} while
 * {@link TextTouch} shows it: UIKit's loupe, which rises out of the line, or Android's Magnifier (style class
 * "text-magnifier", pseudo-class "handle" over a dragged handle, parts "highlight" and "caret").
 * It draws the text again, larger, with its selection and caret, so a move of the finger is a move of that
 * text and nothing is rendered twice. It takes no touch and there is none without a root.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
final class Magnifier {

    /**
     * @param text the skin's, which has the control's text as it shows, e.g. a password's dots
     */
    Magnifier(TextInputControl control, Text text) {
        this.control = control;
        this.text = text;
        lens.getStyleClass().add("text-magnifier");
        highlight.getStyleClass().add("highlight");
        highlight.setStroke(null);
        caret.getStyleClass().add("caret");
        page.getChildren().addAll(highlight, copy, caret);
        page.getTransforms().addAll(middle, new Scale(Motion.MAGNIFIER_ZOOM, Motion.MAGNIFIER_ZOOM), shown);
        content.getChildren().add(page);
        content.setManaged(false);
        content.setClip(clip);
        lens.getChildren().add(content);
        LayoutHooks.install(lens, null, this::afterLayout);
    }

    /**
     * @param line   [control px] the point of the text in the lens's middle, on the middle of its line
     * @param at     [control px] the lens's middle sideways and its lower edge, above which the theme lifts it: on
     *               the top of the line for UIKit's, on its middle for Android's
     * @param handle over a dragged handle
     * @param grows  out of the line point as UIKit's, where the scene allows motion ({@link Motion#isOn})
     */
    void show(Point2D line, Point2D at, boolean handle, boolean grows) {
        var root = MobileRoot.of(control);
        if (root == null) {
            return;
        }
        var host = root.getLayer(MobileRoot.Layer.MAGNIFIER);
        boolean appears = layer != host;
        if (appears) {
            hide();
            layer = host;
            lens.pseudoClassStateChanged(HANDLE, handle);
            layer.children().add(lens);
        }
        draw();
        this.line = line;
        this.at = at;
        // sized by the layer and placed once the text is laid out, which may scroll it
        placing = true;
        lens.requestLayout();
        if (!appears) {
            return;
        }
        if (grows && Motion.isOn(control)) {
            rise.set(0);
            growth.set(START);
            rise.animateTo(Motion.IOS_MAGNIFIER_RISE, 1);
            growth.animateTo(Motion.IOS_MAGNIFIER, 1, START_VELOCITY);
            root.play(rise);
            root.play(growth);
        } else {
            rise.set(1);
            growth.set(1);
        }
    }

    // the line under the lens and its place, from the text as it was laid out in this pulse
    private void afterLayout() {
        if (!placing || layer == null) {
            return;
        }
        placing = false;
        width = lens.getWidth();
        height = lens.getHeight();
        Point2D lineInScene = control.localToScene(line);
        Point2D inText = text.sceneToLocal(lineInScene);
        shown.setX(-inText.getX());
        shown.setY(-inText.getY());
        Point2D onLayer = layer.sceneToLocal(control.localToScene(at));
        x = Math.max(0, Math.min(onLayer.getX() - width / 2, layer.getWidth() - width));
        // below the status bar, as Android's Magnifier stays inside the window's insets
        double top = layer.sceneToLocal(0, MobileTheme.getSafeArea(control).getTop()).getY() - lens.getTranslateY();
        y = Math.max(top, onLayer.getY() - height);
        start = layer.sceneToLocal(lineInScene);
        place();
    }

    // the text's window at the lens's size, which the layer gives it
    private void sizeContent() {
        double width = lens.getWidth();
        double height = lens.getHeight();
        var fills = lens.getBackground() == null ? null : lens.getBackground().getFills();
        double radius = fills == null || fills.isEmpty() ? 0 : fills.get(0).getRadii().getTopLeftHorizontalRadius();
        content.resize(width, height);
        clip.setWidth(width);
        clip.setHeight(height);
        clip.setArcWidth(2 * radius);
        clip.setArcHeight(2 * radius);
        middle.setX(width / 2);
        middle.setY(height / 2);
    }

    void hide() {
        rise.stop();
        growth.stop();
        if (layer != null) {
            layer.children().remove(lens);
            layer = null;
        }
    }

    // the skin's text as it is now, in the same coordinates
    private void draw() {
        copy.setText(text.getText());
        copy.setFont(text.getFont());
        copy.setFill(text.getFill());
        // TextFieldSkin places its text by them
        copy.setX(text.getX());
        copy.setY(text.getY());
        copy.setTextOrigin(text.getTextOrigin());
        copy.setBoundsType(text.getBoundsType());
        copy.setWrappingWidth(text.getWrappingWidth());
        copy.setTextAlignment(text.getTextAlignment());
        copy.setLineSpacing(text.getLineSpacing());
        // a collapsed selection's range in the text is an inline prediction (PredictionPaint), which the lens leaves out
        boolean selected = control.getSelection().getLength() > 0;
        copy.setSelectionStart(selected ? text.getSelectionStart() : -1);
        copy.setSelectionEnd(selected ? text.getSelectionEnd() : -1);
        copy.setSelectionFill(text.getSelectionFill());
        copy.setCaretPosition(text.getCaretPosition());
        copy.setCaretBias(text.isCaretBias());
        PathElement[] selection = copy.getSelectionShape();
        boolean ranged = selection != null && selection.length > 0;
        highlight.getElements().setAll(ranged ? selection : NONE);
        caret.getElements().setAll(ranged || copy.getCaretShape() == null ? NONE : copy.getCaretShape());
    }

    // from its middle on the line point up to its place, wider than its width for a while
    private void place() {
        double risen = rise.getValue();
        lens.setScaleX(growth.getValue());
        lens.setScaleY(START + (1 - START) * risen);
        lens.setOpacity(Math.min(1, risen / OPAQUE));
        if (layer != null) {
            double fromX = start.getX() - width / 2;
            double fromY = start.getY() - height / 2 - lens.getTranslateY();
            lens.relocate(layer.snapPositionX(fromX + (x - fromX) * risen), layer.snapPositionY(fromY + (y - fromY) * risen));
        }
    }

    private final TextInputControl control;
    private final Text text;
    private final Pane lens = new Pane() {
        @Override
        protected void layoutChildren() {
            sizeContent();
        }
    };
    private final Pane content = new Pane();
    private final Rectangle clip = new Rectangle();
    private final Group page = new Group();
    private final Path highlight = new Path();
    private final Text copy = new Text();
    private final Path caret = new Path();
    // the lens's middle, and the text's point that is on it
    private final Translate middle = new Translate();
    private final Translate shown = new Translate();
    // the way up and the height, and the width, also for the tests
    final SpringTransition rise = new SpringTransition(0.001, value -> place());
    final SpringTransition growth = new SpringTransition(0.001, value -> place());
    private MobileRoot.LayerRegion layer;
    // [control px] the line point in the lens's middle and the lens's place, see show
    private Point2D line = Point2D.ZERO;
    private Point2D at = Point2D.ZERO;
    private boolean placing;
    // [layer px] the lens at its full size, before the theme's gap, and the line point it rises from
    private double x, y, width, height;
    private Point2D start = Point2D.ZERO;

    private static final PseudoClass HANDLE = PseudoClass.getPseudoClass("handle");
    private static final PathElement[] NONE = {};
    // UIKit's loupe of iOS 27 is first seen on the line at about a quarter of its size, its width growing by 3.5 sizes
    // a second, and is opaque after about 100 ms, where Motion.IOS_MAGNIFIER_RISE has it at 0.55
    private static final double START = 0.25;
    private static final double START_VELOCITY = 3.5;
    private static final double OPAQUE = 0.45;

}
