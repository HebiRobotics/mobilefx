package us.hebi.mobilefx.controls;

import javafx.scene.control.ProgressIndicator;
import javafx.util.Duration;

/**
 * Base of the progress skins: the endless cycle ({@link ProgressLoop}), and the parts placed in every layout, at a
 * change of the progress, and in every frame of the cycle. The pref size is the skin's.
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
abstract class ProgressSkin<C extends ProgressIndicator> extends MotionSkin<C> {

    ProgressSkin(C control, Duration cycle) {
        super(control);
        registerChangeListener(control.progressProperty(), obs -> placeParts());
        loop = new ProgressLoop(control, cycle, this::placeParts);
    }

    @Override
    public void dispose() {
        loop.dispose();
        super.dispose();
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefWidth(height);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return getSkinnable().prefHeight(width);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        placeParts();
    }

    boolean isAnimating() {
        return loop.isRunning();
    }

    abstract void placeParts();

    final ProgressLoop loop;

}
