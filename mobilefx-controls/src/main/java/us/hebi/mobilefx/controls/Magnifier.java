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
 * The lens above the text under a finger, which {@link TextTouch} shows. On iOS it is the loupe of UIKit, which rises
 * out of the line. On Android it is the Magnifier of the platform.
 * <p>
 * The lens draws the text again in a larger size, together with the selection and the caret. When the finger moves,
 * only this copy moves, so nothing is rendered twice.
 * <p>
 * Each {@link MobileRoot} has a single {@link Lens} on the magnifier layer. The control under the finger draws and
 * places it. Without a root there is no lens. The lens has the style class "text-magnifier", the pseudo-class "handle"
 * while the finger drags a handle, and the parts "highlight" and "caret". It ignores touches.
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
final class Magnifier {

    /**
     * @param text the text node of the skin, which has the text as it is shown, such as the dots of a password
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
        // below the status bar, similar to Magnifier in Android, which stays inside the window insets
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

    // the current text of the skin, in the same coordinates
    private void draw() {
        var copy = lens.copy;
        copy.setText(text.getText());
        copy.setFont(text.getFont());
        copy.setFill(text.getFill());
        // TextFieldSkin places the text with x and y
        copy.setX(text.getX());
        copy.setY(text.getY());
        copy.setTextOrigin(text.getTextOrigin());
        copy.setBoundsType(text.getBoundsType());
        copy.setWrappingWidth(text.getWrappingWidth());
        copy.setTextAlignment(text.getTextAlignment());
        copy.setLineSpacing(text.getLineSpacing());
        // if nothing is selected, the selection range of the text is an inline prediction (PredictionPainter). The lens
        // leaves it out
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

    // moves the lens from the point of the line up to its place, for a while wider than the final width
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
     * The nodes of the lens on the magnifier layer of a {@link MobileRoot}, shared by all text controls. The control
     * under the finger draws and places the lens. The nodes stay on the layer, and are hidden while no control uses
     * them.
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

        // the layer sets the size of the lens, and the visible part of the text gets the same size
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
        // the middle of the lens, and the point of the text that is shown there
        private final Translate middle = new Translate();
        final Translate shown = new Translate();
        // the control that shows it, else null
        Magnifier owner;

    }

    private final TextInputControl control;
    private final Text text;
    // rise moves the lens up and grows the height, growth grows the width. Package-private for the tests.
    final SpringTransition rise = new SpringTransition(0.001, value -> place());
    final SpringTransition growth = new SpringTransition(0.001, value -> place());
    // the lens of the root while this control uses it, or null
    private Lens lens;
    // [control px] the point of the line in the middle of the lens, and the place of the lens, see show
    private Point2D line = Point2D.ZERO;
    private Point2D at = Point2D.ZERO;
    private boolean placing;
    // [layer px] the place and the full size of the lens before the gap of the theme, and the point of the line where
    // it starts
    private double x, y, width, height;
    private Point2D start = Point2D.ZERO;

    private static final PseudoClass HANDLE = PseudoClass.getPseudoClass("handle");
    private static final PathElement[] NONE = {};
    // The loupe of iOS 27 starts on the line at about a quarter of the full size, and the width grows by 3.5 sizes a
    // second. It is opaque after about 100 ms, where Motion.IOS_MAGNIFIER_RISE is at 0.55.
    private static final double START = 0.25;
    private static final double START_VELOCITY = 3.5;
    private static final double OPAQUE = 0.45;

}
