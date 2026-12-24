package us.hebi.mobilefx.controls;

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
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * The lens over the text under a finger, on the magnifier layer of the control's {@link MobileRoot}, while
 * {@link TextTouch} shows it. On iOS it is UIKit's loupe, which rises out of the line. On Android it is the platform's
 * Magnifier. The lens has the style class "text-magnifier", the pseudo-class "handle" over a dragged handle, and the
 * parts "highlight" and "caret". It draws the text again, larger, with its selection and caret, so a move of the finger
 * moves that text and nothing is rendered twice. It takes no touch, and there is none without a root. A root has one
 * lens ({@link Lens}), drawn and placed by the control under the finger.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
final class Magnifier {

    /**
     * @param text the skin's, which has the control's text as shown, such as a password's dots
     */
    Magnifier(TextInputControl control, Text text) {
        this.control = control;
        this.text = text;
    }

    /**
     * @param line   [control px] the point of the text that is in the middle of the lens, on the middle of the line
     * @param at     [control px] the horizontal middle and the lower edge of the lens, before the theme moves it up.
     *               This is the top of the line for UIKit, and the middle of the line for Android
     * @param handle whether the finger drags a handle
     * @param grows  whether it grows out of the line as in UIKit, if the scene allows motion ({@link Motion#isAnimated})
     */
    void show(Point2D line, Point2D at, boolean handle, boolean grows) {
        var root = MobileRoot.of(control);
        if (root == null) {
            return;
        }
        var shared = root.getMagnifier();
        boolean appears = lens != shared;
        if (appears) {
            hide();
            if (shared.owner != null) {
                shared.owner.hide();
            }
            shared.owner = this;
            lens = shared;
            MobileRoot.inheritStyle(lens.pane, control);
            lens.pane.pseudoClassStateChanged(HANDLE, handle);
            lens.pane.setVisible(true);
        }
        draw();
        this.line = line;
        this.at = at;
        // sized by the layer and placed once the text is laid out, since the layout may scroll it
        placing = true;
        lens.pane.requestLayout();
        if (!appears) {
            return;
        }
        if (grows && Motion.isAnimated(control)) {
            rise.setValue(0);
            growth.setValue(START);
            rise.animateTo(1, Motion.IOS_MAGNIFIER_RISE);
            growth.animateTo(1, Motion.IOS_MAGNIFIER, START_VELOCITY);
            rise.play();
            growth.play();
        } else {
            rise.setValue(1);
            growth.setValue(1);
        }
    }

    // places the lens and the line in it, for the text as it was laid out in this pulse
    private void onAfterLayout() {
        if (!placing || lens == null) {
            return;
        }
        placing = false;
        var pane = lens.pane;
        var layer = lens.layer;
        width = pane.getWidth();
        height = pane.getHeight();
        Point2D lineInScene = control.localToScene(line);
        Point2D inText = text.sceneToLocal(lineInScene);
        lens.shown.setX(-inText.getX());
        lens.shown.setY(-inText.getY());
        Point2D onLayer = layer.sceneToLocal(control.localToScene(at));
        x = Math.max(0, Math.min(onLayer.getX() - width / 2, layer.getWidth() - width));
        // below the status bar, as Android's Magnifier stays inside the window's insets
        double top = layer.sceneToLocal(0, MobileTheme.getSafeArea(control).getTop()).getY() - pane.getTranslateY();
        y = Math.max(top, onLayer.getY() - height);
        start = layer.sceneToLocal(lineInScene);
        place();
    }

    void hide() {
        rise.stop();
        growth.stop();
        if (lens != null) {
            lens.pane.setVisible(false);
            lens.owner = null;
            lens = null;
        }
    }

    // the skin's current text, in the same coordinates
    private void draw() {
        var copy = lens.copy;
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
        // a collapsed selection's range in the text is an inline prediction (PredictionPainter), which the lens leaves
        // out
        boolean selected = control.getSelection().getLength() > 0;
        copy.setSelectionStart(selected ? text.getSelectionStart() : -1);
        copy.setSelectionEnd(selected ? text.getSelectionEnd() : -1);
        copy.setSelectionFill(text.getSelectionFill());
        copy.setCaretPosition(text.getCaretPosition());
        copy.setCaretBias(text.isCaretBias());
        PathElement[] selection = copy.getSelectionShape();
        boolean ranged = selection != null && selection.length > 0;
        lens.highlight.getElements().setAll(ranged ? selection : NONE);
        lens.caret.getElements().setAll(ranged || copy.getCaretShape() == null ? NONE : copy.getCaretShape());
    }

    // from its middle on the line point up to its place, wider than its width for a while
    private void place() {
        if (lens == null) {
            return;
        }
        var pane = lens.pane;
        double risen = rise.getValue();
        pane.setScaleX(growth.getValue());
        pane.setScaleY(START + (1 - START) * risen);
        pane.setOpacity(Math.min(1, risen / OPAQUE));
        double fromX = start.getX() - width / 2;
        double fromY = start.getY() - height / 2 - pane.getTranslateY();
        pane.relocate(lens.layer.snapPositionX(fromX + (x - fromX) * risen), lens.layer.snapPositionY(fromY + (y - fromY) * risen));
    }

    /**
     * The nodes of the lens on the magnifier layer of a {@link MobileRoot}, one for all its text controls. The control
     * under the finger draws and places it. It stays on the layer and is hidden while no control shows it.
     */
    static final class Lens {

        Lens(MobileRoot.LayerRegion layer) {
            this.layer = layer;
            pane.getStyleClass().add("text-magnifier");
            highlight.getStyleClass().add("highlight");
            highlight.setStroke(null);
            caret.getStyleClass().add("caret");
            page.getChildren().addAll(highlight, copy, caret);
            page.getTransforms().addAll(middle, new Scale(Motion.MAGNIFIER_ZOOM, Motion.MAGNIFIER_ZOOM), shown);
            content.getChildren().add(page);
            content.setManaged(false);
            content.setClip(clip);
            pane.getChildren().add(content);
            pane.setVisible(false);
            layer.getNodes().add(pane);
            LayoutHooks.install(pane, null, () -> {
                if (owner != null) {
                    owner.onAfterLayout();
                }
            });
        }

        // the text's window at the lens's size, which the layer gives it
        private void sizeContent() {
            double width = pane.getWidth();
            double height = pane.getHeight();
            var fills = pane.getBackground() == null ? null : pane.getBackground().getFills();
            double radius = fills == null || fills.isEmpty() ? 0 : fills.get(0).getRadii().getTopLeftHorizontalRadius();
            content.resize(width, height);
            clip.setWidth(width);
            clip.setHeight(height);
            clip.setArcWidth(2 * radius);
            clip.setArcHeight(2 * radius);
            middle.setX(width / 2);
            middle.setY(height / 2);
        }

        final MobileRoot.LayerRegion layer;
        final Pane pane = new Pane() {
            @Override
            protected void layoutChildren() {
                sizeContent();
            }
        };
        private final Pane content = new Pane();
        private final Rectangle clip = new Rectangle();
        private final Group page = new Group();
        final Path highlight = new Path();
        final Text copy = new Text();
        final Path caret = new Path();
        // the lens's middle, and the point of the text on it
        private final Translate middle = new Translate();
        final Translate shown = new Translate();
        // the control that shows it, else null
        Magnifier owner;

    }

    private final TextInputControl control;
    private final Text text;
    // the way up and the height, and the width, also for the tests
    final SpringTransition rise = new SpringTransition(0.001, value -> place());
    final SpringTransition growth = new SpringTransition(0.001, value -> place());
    // the root's while this control shows it, else null
    private Lens lens;
    // [control px] the line point in the lens's middle and the lens's place, see show
    private Point2D line = Point2D.ZERO;
    private Point2D at = Point2D.ZERO;
    private boolean placing;
    // [layer px] the lens at its full size, before the theme's gap, and the line point it rises from
    private double x, y, width, height;
    private Point2D start = Point2D.ZERO;

    private static final PseudoClass HANDLE = PseudoClass.getPseudoClass("handle");
    private static final PathElement[] NONE = {};
    // UIKit's loupe of iOS 27 first shows on the line at about a quarter of its size, its width growing by 3.5 sizes
    // a second. It is opaque after about 100 ms, where Motion.IOS_MAGNIFIER_RISE has it at 0.55
    private static final double START = 0.25;
    private static final double START_VELOCITY = 3.5;
    private static final double OPAQUE = 0.45;

}
