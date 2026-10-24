package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

/**
 * An app of its own over the whole {@link MobileRoot}, from {@link MobileRoot#showFullScreen}: on iOS it slides up from
 * the bottom edge on the sheet's spring as UIKit's full-screen cover, on Android it comes up a little and fades in as
 * Material 3's full-screen dialog. With cross-fade it only fades.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class FullScreenCover extends StackPane {

    // the content's cover shown before goes at once, and the new one gives the focus back in its place
    static void show(MobileRoot root, Region content) {
        var host = root.getLayer(MobileRoot.Layer.FULL_SCREEN);
        Node focusBefore = null;
        for (Node node : host.snapshot()) {
            if (node instanceof FullScreenCover previous && previous.content == content) {
                focusBefore = previous.focusBefore;
                previous.progress.stop();
                host.children().remove(previous);
            }
        }
        root.closeForNavigation();
        if (focusBefore == null) {
            focusBefore = MobileRoot.focusOwner(host);
        }
        var cover = new FullScreenCover(root, content);
        cover.focusBefore = focusBefore;
        root.show(MobileRoot.Layer.FULL_SCREEN, cover);
        cover.appear();
    }

    private FullScreenCover(MobileRoot root, Region content) {
        this.root = root;
        this.content = content;
        getStyleClass().add("full-screen-cover");
        getChildren().add(content);
    }

    Region getContent() {
        return content;
    }

    /**
     * False once it hides, also while it leaves
     */
    boolean isShowing() {
        return showing;
    }

    // shown and at rest after its enter, so what it covers needs no drawing
    boolean covers() {
        return showing && atRest;
    }

    void hide() {
        if (!showing) {
            return;
        }
        showing = false;
        atRest = false;
        // what is below takes taps while it leaves
        setMouseTransparent(true);
        root.cover();
        animate(0, this::remove);
    }

    private void appear() {
        // for its whole life, so it leaves as it came
        material = root.getMotion() == Motion.Scheme.ANDROID;
        fades = Motion.isCrossFade(this);
        // a text field below would keep its keyboard up
        requestFocus();
        progress.set(0);
        animate(1, () -> {
            atRest = true;
            root.cover();
        });
    }

    private void animate(double shown, Runnable end) {
        progress.setOnFinished(null);
        if (!Motion.isOn(this)) {
            progress.set(shown);
            end.run();
            return;
        }
        if (material) {
            progress.animateTo(shown, shown == 1 ? Motion.FULL_SCREEN_IN : Motion.FULL_SCREEN_OUT, shown == 1 ? Motion.ENTER : Motion.EXIT);
        } else {
            // from where it is with the speed it has, e.g. while still coming up
            progress.animateTo(Motion.SHEET, shown);
        }
        if (progress.getStatus() == Animation.Status.STOPPED) {
            end.run();
        } else {
            progress.setOnFinished(e -> end.run());
        }
    }

    // 1 shows it in place, 0 has it below the screen, or on Android a little lower and faded out
    private void place(double shown) {
        double height = root.getLayer(MobileRoot.Layer.FULL_SCREEN).getHeight();
        double clamped = Math.max(0, Math.min(1, shown));
        if (fades) {
            setOpacity(clamped);
        } else if (material) {
            setOpacity(clamped);
            setTranslateY((1 - shown) * height * MATERIAL_SLIDE);
        } else {
            setTranslateY((1 - shown) * height);
        }
    }

    private void remove() {
        var host = root.getLayer(MobileRoot.Layer.FULL_SCREEN);
        if (getParent() == host) {
            host.children().remove(this);
            MobileRoot.returnFocus(host, focusBefore, root.getMotion());
        }
        // a cover that the app keeps would hold on to the node below
        focusBefore = null;
    }

    private final MobileRoot root;
    private final Region content;
    private final SpringTransition progress = new SpringTransition(PRECISION, this::place);
    private boolean showing = true;
    private boolean atRest;
    private boolean material;
    private boolean fades;
    // the focus owner before the show, which gets the focus back
    private Node focusBefore;

    private static final double PRECISION = 0.001;
    // of the screen's height, from where Android's comes up
    private static final double MATERIAL_SLIDE = 0.1;

}
