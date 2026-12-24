package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * Covers the whole {@link MobileRoot} with other content, such as a separate {@link Shell}. It is shown by
 * {@link MobileRoot#showFullScreen}. The transition depends on the platform:
 * <ul>
 * <li>iOS: the cover slides up from the bottom edge with the spring of a sheet, like a full-screen cover in UIKit</li>
 * <li>Android: the cover fades in and moves up a little, like the full-screen dialog in Material 3</li>
 * </ul>
 * With cross-fade the cover only fades. The subclass {@link PageSheet} shows a page and is smaller in some windows.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
class FullScreenCover extends StackPane {

    // A previous cover with the same content is removed immediately. The new cover then returns the focus when it
    // closes.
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
     * @param focusBefore gets the focus back when the cover closes, null for the current focus owner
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
     * Whether the cover is open. The value turns false as soon as the cover starts to close, even if the animation is
     * still running.
     */
    boolean isShowing() {
        return showing;
    }

    // Whether the cover is open and the entrance animation has ended. The content below then does not have to be drawn.
    boolean isFullyShown() {
        return showing && atRest;
    }

    void hide() {
        // continues with the current speed, for example if the cover is still coming up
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
        // the content below takes taps while the cover closes
        setMouseTransparent(true);
        root.updateCoveredVisibility();
        updateShownPage();
        animate(0, velocity, this::remove);
    }

    // Whether a cover is showing above the node. The page of the cover then sets the orientation lock and
    // the screen-on of the phone.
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

    // the visible page below sets the orientation lock and screen-on of the phone again, as after a navigation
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
        // read when the cover opens, so it closes with the same motion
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

    // At 1 the cover is in place. At 0 it is below the screen, or on Android a little lower and faded out.
    void place(double shown) {
        double height = root.getLayer(MobileRoot.Layer.FULL_SCREEN).getHeight();
        double clamped = Math.max(0, Math.min(1, shown));
        // on whole pixels, because lines of 1 px flicker otherwise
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

    // the node that moves when the cover opens and closes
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
    // the fraction of the screen height by which the cover moves up on Android
    static final double MATERIAL_SLIDE = 0.1;

}
