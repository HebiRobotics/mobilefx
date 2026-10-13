package us.hebi.graalvm.mobile.controls;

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

/**
 * The lens over the text under a finger, on the magnifier layer of the control's {@link MobileRoot} while
 * {@link TextTouch} shows it: UIKit's loupe, which grows out of the finger, or Android's Magnifier (style class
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
        lens.setManaged(false);
    }

    /**
     * @param line   [control px] the point of the text in the lens's middle, on the middle of its line
     * @param at     [control px] the lens's middle sideways and its lower edge, above which the theme lifts it: on
     *               the top of the line for UIKit's, on its middle for Android's
     * @param handle over a dragged handle
     * @param grows  out of its lower edge as UIKit's, where the scene does not prefer reduced motion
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
            // for its size at once
            lens.applyCss();
        }
        draw();
        width = Skins.width(lens);
        height = Skins.height(lens);
        var fills = lens.getBackground() == null ? null : lens.getBackground().getFills();
        double radius = fills == null || fills.isEmpty() ? 0 : fills.get(0).getRadii().getTopLeftHorizontalRadius();
        lens.resize(width, height);
        content.resize(width, height);
        clip.setWidth(width);
        clip.setHeight(height);
        clip.setArcWidth(2 * radius);
        clip.setArcHeight(2 * radius);
        middle.setX(width / 2);
        middle.setY(height / 2);
        Point2D inText = text.sceneToLocal(control.localToScene(line));
        shown.setX(-inText.getX());
        shown.setY(-inText.getY());
        Point2D onLayer = layer.sceneToLocal(control.localToScene(at));
        x = Math.max(0, Math.min(onLayer.getX() - width / 2, layer.getWidth() - width));
        y = onLayer.getY() - height;
        if (!appears) {
            scale(growth.getValue());
        } else if (grows && Motion.isOn(control)) {
            growth.set(START);
            growth.animateTo(Motion.IOS_MAGNIFIER, 1, START_VELOCITY);
            root.play(growth);
        } else {
            growth.set(1);
        }
    }

    void hide() {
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
        copy.setSelectionStart(text.getSelectionStart());
        copy.setSelectionEnd(text.getSelectionEnd());
        copy.setSelectionFill(text.getSelectionFill());
        copy.setCaretPosition(text.getCaretPosition());
        copy.setCaretBias(text.isCaretBias());
        PathElement[] selection = copy.getSelectionShape();
        boolean ranged = selection != null && selection.length > 0;
        highlight.getElements().setAll(ranged ? selection : NONE);
        caret.getElements().setAll(ranged || copy.getCaretShape() == null ? NONE : copy.getCaretShape());
    }

    // about the middle of its lower edge, opaque from 100 ms on
    private void scale(double value) {
        lens.setScaleX(value);
        lens.setScaleY(value);
        lens.setOpacity(Math.max(0, Math.min(1, (value - START) / (OPAQUE - START))));
        if (layer != null) {
            lens.relocate(layer.snapPositionX(x), layer.snapPositionY(y + (1 - value) * height / 2));
        }
    }

    private final TextInputControl control;
    private final Text text;
    private final Pane lens = new Pane();
    private final Pane content = new Pane();
    private final Rectangle clip = new Rectangle();
    private final Group page = new Group();
    private final Path highlight = new Path();
    private final Text copy = new Text();
    private final Path caret = new Path();
    // the lens's middle, and the text's point that is on it
    private final Translate middle = new Translate();
    private final Translate shown = new Translate();
    private final SpringTransition growth = new SpringTransition(0.001, this::scale);
    private MobileRoot.LayerRegion layer;
    // [layer px] the lens at its full size, before the theme's gap
    private double x, y, width, height;

    private static final PseudoClass HANDLE = PseudoClass.getPseudoClass("handle");
    private static final PathElement[] NONE = {};
    // UIKit's loupe of iOS 27 is first seen at about a third of its size, growing by 4 sizes a second, and is
    // opaque after 100 ms, where Motion.IOS_MAGNIFIER has it at 0.68
    private static final double START = 0.3;
    private static final double START_VELOCITY = 4;
    private static final double OPAQUE = 0.68;

}
