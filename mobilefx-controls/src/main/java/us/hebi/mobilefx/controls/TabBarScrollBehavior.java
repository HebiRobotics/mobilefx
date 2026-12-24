package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.scene.control.ScrollPane;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * The shell's tab bar on a page's scroll, {@link Shell#tabBarMinimizesOnScrollProperty()}. On iOS it is
 * UITabBarController's tabBarMinimizeBehavior = .onScrollDown of iOS 26. Its capsule shrinks to the selected tab's
 * icon at the leading edge once the page scrolls down. It comes back once the page scrolls up, at its top, or on a
 * tap. On Android it is Material's navigation bar, which hides with the finger as {@link ExitAlwaysBehavior}.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
final class TabBarScrollBehavior {

    TabBarScrollBehavior(Shell shell, Chrome chrome) {
        this.shell = shell;
        this.chrome = chrome;
        exit = new ExitAlwaysBehavior(chrome.getTabBar(), () -> true, this::onHeightOffsetChanged);
    }

    // Moves Material's bar down off the screen. The layout of the shell then places the FAB, a floating toolbar, and a
    // snackbar above the current position of the bar.
    private void onHeightOffsetChanged() {
        chrome.getTabBar().setTranslateY(-exit.getHeightOffset());
        shell.requestLayout();
    }

    // [px] of Material's bar that has gone down, negative, 0 for a whole bar and on iOS
    double getHeightOffset() {
        return exit.getHeightOffset();
    }

    // The current page's ScrollPane, null for none or while the bar stays. Another one starts with the bar whole.
    void setScroll(ScrollPane scroll) {
        boolean material = shell.isMaterial();
        var exits = material ? scroll : null;
        if (exits != exit.getExitScroll()) {
            if (exit.getExitScroll() != null) {
                FingerScroller.removeBarSnapHandler(exit.getExitScroll(), exit);
            }
            exit.setExitScroll(exits);
            if (exits != null) {
                FingerScroller.install(exits).addBarSnapHandler(exit, exit::settle);
            }
        }
        var minimizes = material ? null : scroll;
        if (minimizes == this.scroll) {
            return;
        }
        if (this.scroll != null) {
            this.scroll.vvalueProperty().removeListener(scrolled);
            this.scroll.viewportBoundsProperty().removeListener(rangeChanged);
        }
        this.scroll = minimizes;
        if (minimizes != null) {
            scrollOffset = Scrolling.getVerticalOffset(minimizes);
            travel = 0;
            minimizes.vvalueProperty().addListener(scrolled);
            minimizes.viewportBoundsProperty().addListener(rangeChanged);
        }
        setMinimized(false);
    }

    /**
     * Expands the minimized capsule, such as on a tap on it
     *
     * @return false if it was not minimized
     */
    boolean expand() {
        if (!minimized) {
            return false;
        }
        setMinimized(false);
        return true;
    }

    // whole at once where the tabs leave the bar, such as for the iPad's sidebar
    void snapWhole() {
        minimized = false;
        if (morph.getValue() != 0) {
            morph.setValue(0);
        }
    }

    private void setMinimized(boolean minimized) {
        if (minimized == this.minimized) {
            return;
        }
        this.minimized = minimized;
        double to = minimized ? 1 : 0;
        if (!Motion.isAnimated(shell)) {
            morph.setValue(to);
        } else {
            morph.animateTo(to, Motion.isReduced(shell) ? Motion.TAB_BAR_MINIMIZE_REDUCED : Motion.TAB_BAR_MINIMIZE);
        }
    }

    // 0 for the whole capsule, 1 for the minimized one, which a spring may pass
    private void morph(double progress) {
        var selected = shell.getSelectedTab();
        chrome.setTabBarMinimizeProgress(progress, selected == null ? null : selected.button);
        for (Shell.Tab tab : shell.getTabs()) {
            tab.setMinimizeProgress(progress, tab == selected);
        }
    }

    // A scroll down by more than TRAVEL minimizes. One up by more, or to the top, expands.
    private void onScroll() {
        double offset = Scrolling.getVerticalOffset(scroll);
        double down = offset - scrollOffset;
        scrollOffset = offset;
        travel = travel * down > 0 ? travel + down : down;
        if (offset <= 0 || travel < -TRAVEL) {
            setMinimized(false);
        } else if (travel > TRAVEL) {
            setMinimized(true);
        }
    }

    private final Shell shell;
    private final Chrome chrome;
    private final ExitAlwaysBehavior exit;
    private ScrollPane scroll;
    // [px] of the scroll as of the last change, and how far it went the same way
    private double scrollOffset;
    private double travel;
    private boolean minimized;
    private final SpringTransition morph = new SpringTransition(PRECISION, this::morph);
    private final InvalidationListener scrolled = obs -> onScroll();
    // a new range moves the pixels without a scroll
    private final InvalidationListener rangeChanged = obs -> scrollOffset = Scrolling.getVerticalOffset(scroll);

    // [px] of a scroll the same way, not measured
    private static final double TRAVEL = 20;
    private static final double PRECISION = 0.001;

}
