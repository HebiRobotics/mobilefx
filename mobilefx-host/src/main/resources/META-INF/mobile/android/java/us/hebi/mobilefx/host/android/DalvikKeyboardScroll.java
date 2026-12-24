package us.hebi.mobilefx.host.android;

import android.annotation.TargetApi;
import android.graphics.Insets;
import android.os.CancellationSignal;
import android.view.Choreographer;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimationControlListener;
import android.view.WindowInsetsAnimationController;
import android.view.WindowInsetsController;
import android.widget.Scroller;

/**
 * Moves the software keyboard with a drag. This matches imeNestedScroll in Compose, which uses
 * WindowInsetsNestedScrollConnection (foundation-layout WindowInsetsConnection.android.kt).
 * <p>
 * The drag sets the insets of the keyboard. On release, a fling that is fast enough to go past an end continues with
 * the spline of Android. Otherwise a spring moves the keyboard to the end that is nearer to where the fling would stop.
 * The insets animation callback of the window reports each frame to the image. UI thread only.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@TargetApi(30)
final class DalvikKeyboardScroll implements WindowInsetsAnimationControlListener, Choreographer.FrameCallback {

    DalvikKeyboardScroll(FxActivity activity) {
        this.activity = activity;
    }

    // [dp] positive toward shown. Steps before the controller is ready are ignored, like in Compose
    void moveBy(double dp) {
        stopAnimation();
        released = false;
        if (controller == null) {
            partial = 0;
            requestControl();
            return;
        }
        int hidden = controller.getHiddenStateInsets().bottom;
        int shown = controller.getShownStateInsets().bottom;
        int current = controller.getCurrentInsets().bottom;
        double total = current + dp * activity.density + partial;
        long rounded = Math.round(total);
        partial = total - rounded;
        int next = (int) Math.max(hidden, Math.min(shown, rounded));
        if (next != current) {
            setBottom(next);
        }
    }

    // [dp/s] positive toward shown, 0 to finish at the nearer end. If the controller was requested but is not ready
    // yet, the release waits for it
    void release(double dpPerSecond) {
        stopAnimation();
        partial = 0;
        velocity = dpPerSecond * activity.density;
        if (controller != null) {
            animateToEnd();
        } else {
            released = requested;
        }
    }

    // WindowInsetsNestedScrollConnection.fling
    private void animateToEnd() {
        released = false;
        int hidden = controller.getHiddenStateInsets().bottom;
        int shown = controller.getShownStateInsets().bottom;
        int current = controller.getCurrentInsets().bottom;
        if ((velocity <= 0 && current == hidden) || (velocity >= 0 && current == shown)) {
            finish(current == shown);
            return;
        }
        // Scroller has the same spline as SplineBasedFloatDecayAnimationSpec in Compose, with the same friction and
        // coefficient
        Scroller decay = new Scroller(activity, null, false);
        decay.fling(0, current, 0, (int) Math.round(velocity), 0, 0, Integer.MIN_VALUE, Integer.MAX_VALUE);
        int distance = decay.getFinalY();
        toShown = (distance - hidden) / (double) (shown - hidden) > 0.5;
        target = toShown ? shown : hidden;
        if (distance > shown || distance < hidden) {
            this.decay = decay;
        } else {
            decay.forceFinished(true);
            from = current - target;
            startNanos = System.nanoTime();
        }
        settling = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void doFrame(long frameNanos) {
        if (!settling || controller == null) {
            return;
        }
        if (decay != null) {
            // follow the spline until it leaves the range of the keyboard, then finish at that end
            boolean running = decay.computeScrollOffset();
            int value = decay.getCurrY();
            int hidden = controller.getHiddenStateInsets().bottom;
            int shown = controller.getShownStateInsets().bottom;
            if (!running || value <= hidden || value >= shown) {
                finish(toShown);
                return;
            }
            setBottom(value);
        } else {
            // same as spring() in Compose: critically damped at StiffnessMedium, starting with the speed of the release
            double t = Math.max(0, frameNanos - startNanos) / 1e9;
            double x = (from + (velocity + SPRING_OMEGA * from) * t) * Math.exp(-SPRING_OMEGA * t);
            if (Math.abs(x) < 0.5) {
                finish(toShown);
                return;
            }
            setBottom((int) Math.round(target + x));
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    // Called from onDestroy so that the keyboard does not stay half open, like dispose in Compose
    void close() {
        stopAnimation();
        if (controller != null && controller.isReady()) {
            controller.finish(!controller.getCurrentInsets().equals(controller.getHiddenStateInsets()));
        }
        controller = null;
        cancel.cancel();
    }

    private void requestControl() {
        if (requested) {
            return;
        }
        WindowInsetsController insets = activity.getWindow().getInsetsController();
        if (insets == null) {
            return;
        }
        requested = true;
        if (cancel.isCanceled()) {
            cancel = new CancellationSignal();
        }
        insets.controlWindowInsetsAnimation(WindowInsets.Type.ime(), -1, null, cancel, this);
    }

    private void setBottom(int bottom) {
        Insets current = controller.getCurrentInsets();
        controller.setInsetsAndAlpha(Insets.of(current.left, current.top, current.right, bottom), 1f, 0f);
    }

    private void finish(boolean shown) {
        stopAnimation();
        WindowInsetsAnimationController finished = controller;
        controller = null;
        if (finished != null && finished.isReady()) {
            finished.finish(shown);
        }
    }

    private void stopAnimation() {
        if (settling) {
            settling = false;
            decay = null;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    @Override
    public void onReady(WindowInsetsAnimationController controller, int types) {
        this.controller = controller;
        requested = false;
        activity.shownKeyboardOverlap = activity.computeKeyboardOverlap(controller.getShownStateInsets().bottom);
        if (released) {
            animateToEnd();
        }
    }

    @Override
    public void onFinished(WindowInsetsAnimationController controller) {
        clearControl();
    }

    @Override
    public void onCancelled(WindowInsetsAnimationController controller) {
        clearControl();
    }

    private void clearControl() {
        stopAnimation();
        controller = null;
        requested = false;
        released = false;
        partial = 0;
    }

    private static final double SPRING_OMEGA = Math.sqrt(1500); // [1/s] StiffnessMedium at DampingRatioNoBouncy

    private final FxActivity activity;
    private WindowInsetsAnimationController controller;
    private CancellationSignal cancel = new CancellationSignal();
    private boolean requested;
    private boolean released; // the drag ended before the controller was ready
    private double partial; // [px] rounding remainder of the steps, since the insets are whole pixels
    private double velocity; // [px/s] of the release, positive toward shown
    private boolean settling;
    private Scroller decay; // null for the spring
    private boolean toShown;
    private int target;
    private double from; // [px] start of the spring relative to the target
    private long startNanos;

}
