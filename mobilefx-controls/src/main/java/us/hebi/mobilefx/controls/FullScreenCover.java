package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * An app of its own over the whole {@link MobileRoot}, from {@link MobileRoot#showFullScreen}. On iOS it slides up
 * from the bottom edge on the sheet's spring, as UIKit's full-screen cover. On Android it comes up a little and fades
 * in, as Material 3's full-screen dialog. With cross-fade it only fades. A {@link PageSheet} is one that is smaller in some
 * windows.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
class FullScreenCover extends StackPane {

    // the cover shown before with this content goes at once, and the new one gives the focus back in its place
    static void show(MobileRoot root, Region content) {
        var host = root.getLayer(MobileRoot.Layer.FULL_SCREEN);
        Node focusBefore = null;
        for (Node node : host.copyChildren()) {
            if (node instanceof FullScreenCover previous && previous.content == content) {
                focusBefore = previous.focusReturn.getAndClear();
                previous.progress.stop();
                host.getNodes().remove(previous);
            }
        }
        root.closeForNavigation();
        new FullScreenCover(root, content).showOnRoot(focusBefore);
    }

    /**
     * @param focusBefore gets the focus back, null for the focus owner
     */
    void showOnRoot(Node focusBefore) {
        focusReturn.capture(root.getLayer(MobileRoot.Layer.FULL_SCREEN), focusBefore);
        root.show(MobileRoot.Layer.FULL_SCREEN, this);
        appear();
    }

    FullScreenCover(MobileRoot root, Region content) {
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
    boolean isFullyShown() {
        return showing && atRest;
    }

    void hide() {
        // from where it is with its current speed, such as while still coming up
        hide(progress.getVelocity());
    }

    /**
     * @param velocity [progress/s] where 1 is the whole way from hidden to shown. Only used on iOS
     */
    void hide(double velocity) {
        if (!showing) {
            return;
        }
        showing = false;
        atRest = false;
        // what is below takes taps while it leaves
        setMouseTransparent(true);
        root.updateCoveredVisibility();
        updateShownPage();
        animate(0, velocity, this::remove);
    }

    // a showing cover above the node, whose page sets the phone's orientation lock and screen-on
    static boolean isCovered(MobileRoot root, Node node) {
        Node own = node;
        while (own != null && !(own instanceof FullScreenCover) && own != root.getContent()) {
            own = own.getParent();
        }
        if (own == null) {
            // in a layer above the covers
            return false;
        }
        boolean above = own == root.getContent();
        for (Node child : root.getLayer(MobileRoot.Layer.FULL_SCREEN).getNodes()) {
            if (above && child instanceof FullScreenCover cover && cover.isShowing()) {
                return true;
            }
            above |= child == own;
        }
        return false;
    }

    // [px] how far the cover around the node is below its place while it comes up or leaves, 0 without one
    static double getOffset(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at instanceof FullScreenCover cover) {
                return cover.getMovingNode().getTranslateY();
            }
        }
        return 0;
    }

    // the page showing below takes back the phone's orientation lock and screen-on, as on a navigation
    private void updateShownPage() {
        Node below = root.getContent();
        for (Node node : root.getLayer(MobileRoot.Layer.FULL_SCREEN).getNodes()) {
            if (node instanceof FullScreenCover cover && cover.isShowing()) {
                below = cover;
            }
        }
        if (below != null && below.lookup(".shell") instanceof Shell shell && shell.getCurrentPage() != null) {
            MobileTheme.setShownPage(shell.getCurrentPage());
        }
    }

    private void appear() {
        // for its whole life, so it leaves as it came
        material = root.getMotion().isAndroid();
        fades = Motion.isCrossFade(this);
        // a text field below would keep its keyboard up
        requestFocus();
        progress.setValue(0);
        animateIntoPlace(0);
    }

    /**
     * @param velocity [progress/s] where 1 is the whole way from hidden to shown. Only used on iOS
     */
    void animateIntoPlace(double velocity) {
        animate(1, velocity, () -> {
            atRest = true;
            root.updateCoveredVisibility();
        });
    }

    private void animate(double shown, double velocity, Runnable end) {
        progress.setOnFinished(null);
        if (!Motion.isAnimated(this)) {
            progress.setValue(shown);
            end.run();
            return;
        }
        if (material) {
            progress.animateTo(shown, shown == 1 ? Motion.FULL_SCREEN_IN : Motion.FULL_SCREEN_OUT, shown == 1 ? Motion.ENTER : Motion.EXIT);
        } else {
            progress.animateTo(shown, Motion.SHEET, velocity);
        }
        if (progress.getStatus() == Animation.Status.STOPPED) {
            end.run();
        } else {
            progress.setOnFinished(e -> end.run());
        }
    }

    // 1 shows it in place, 0 has it below the screen, or on Android a little lower and faded out
    void place(double shown) {
        double height = root.getLayer(MobileRoot.Layer.FULL_SCREEN).getHeight();
        double clamped = Math.max(0, Math.min(1, shown));
        // by whole pixels, else 1 px lines flicker
        if (fades) {
            setOpacity(clamped);
        } else if (material) {
            setOpacity(clamped);
            setTranslateY(snapPositionY((1 - shown) * height * MATERIAL_SLIDE));
        } else {
            setTranslateY(snapPositionY((1 - shown) * height));
        }
    }

    void remove() {
        var host = root.getLayer(MobileRoot.Layer.FULL_SCREEN);
        if (getParent() == host) {
            host.getNodes().remove(this);
            focusReturn.restore(host, root.getMotion());
        }
        // a cover that the app keeps would hold on to the node below
        focusReturn.clear();
    }

    // what comes up and leaves
    Region getMovingNode() {
        return this;
    }

    final MobileRoot root;
    private final Region content;
    final SpringTransition progress = new SpringTransition(PRECISION, this::place);
    private boolean showing = true;
    private boolean atRest;
    private boolean material;
    boolean fades;
    // the focus owner before the show, which gets the focus back
    private final FocusReturn focusReturn = new FocusReturn();

    private static final double PRECISION = 0.001;
    // of the screen's height, from where Android's comes up
    static final double MATERIAL_SLIDE = 0.1;

}
