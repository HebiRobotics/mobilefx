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
 * The software keyboard moved by a drag in the image, as Compose's imeNestedScroll does through
 * WindowInsetsNestedScrollConnection (foundation-layout WindowInsetsConnection.android.kt). The drag sets the
 * keyboard's insets. The release flings them on with Android's spline past an end, or else animates them to the
 * nearer end with a spring. The window's insets animation callback reports each frame to the image. UI thread only.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@TargetApi(30)
final class DalvikKeyboardScroll implements WindowInsetsAnimationControlListener, Choreographer.FrameCallback {

    DalvikKeyboardScroll(FxActivity activity) {
        this.activity = activity;
    }

    // [dp] positive toward shown. Before the controller is ready the steps go nowhere, as Compose's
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

    // [dp/s] positive toward shown, 0 to finish at the nearer end. Waits for a controller that is still on its way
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
        // Scroller's spline is Compose's SplineBasedFloatDecayAnimationSpec, with the same friction and coefficient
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
            // the spline until it leaves the keyboard's range, then the keyboard is at that end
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
            // Compose's spring(): critically damped at StiffnessMedium, from the release's speed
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

    // From onDestroy, as Compose's dispose: the keyboard is not left half way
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
    private boolean released; // let go before the controller was ready
    private double partial; // [px] the fraction of the steps that the insets' whole pixels left over
    private double velocity; // [px/s] of the release, positive toward shown
    private boolean settling;
    private Scroller decay; // null for the spring
    private boolean toShown;
    private int target;
    private double from; // [px] the spring's start from the target
    private long startNanos;

}
