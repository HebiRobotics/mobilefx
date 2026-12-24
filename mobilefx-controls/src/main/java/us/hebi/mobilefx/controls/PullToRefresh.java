package us.hebi.mobilefx.controls;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.function.BooleanSupplier;

/**
 * Adds pull to refresh to a ScrollPane or a ListView. Pulling the list down past the top shows a refresh indicator, and
 * releasing it past the threshold refreshes the content. The indicator follows the finger at half the speed. The rest
 * depends on -mobile-motion:
 * <ul>
 * <li>ios: the list moves down together with the indicator, like UIRefreshControl in UIKit</li>
 * <li>android: the list stays in place and the indicator comes down over it, like SwipeRefreshLayout</li>
 * </ul>
 * This is meant for the main scroller of a page. Inside another vertical scroller, a pull works on Android only while
 * the outer scroller is at the top, and never on iOS. This matches the native controls.
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public class PullToRefresh extends StackPane implements FingerScroller.PullHandler {

    /**
     * @param scroll  the scroll pane, which already needs to have the content. On iOS, the content follows the finger
     *                together with a large title or search bar that the app bar of the page puts above it.
     * @param refresh starts the refresh and returns true, or returns false if a refresh is not possible right now and
     *                the list should spring back
     */
    public PullToRefresh(ScrollPane scroll, BooleanSupplier refresh) {
        this(scroll, refresh, () -> false);
    }

    /**
     * @param busy whether the refresh is still running. The indicator keeps turning until it is done.
     */
    public PullToRefresh(ScrollPane scroll, BooleanSupplier refresh, BooleanSupplier busy) {
        this(scroll, scroll, scroll.getContent(), refresh, busy);
        FingerScroller.install(scroll).setPullHandler(this);
    }

    /**
     * @param list the list, which needs the list skin of the theme. On iOS the whole list follows the finger.
     */
    public PullToRefresh(ListView<?> list, BooleanSupplier refresh) {
        this(list, refresh, () -> false);
    }

    /**
     * @param refresh starts the refresh. The indicator turns until refreshing is set to false, similar to endRefreshing
     *                in UIKit. A lambda with a single boolean expression selects the BooleanSupplier constructor
     *                instead, and a lambda with a block selects this one.
     */
    public PullToRefresh(ScrollPane scroll, Runnable refresh) {
        this(scroll, () -> {
            refresh.run();
            return true;
        });
        untilEnded = true;
    }

    /**
     * @param refresh starts the refresh. The indicator turns until refreshing is set to false, similar to endRefreshing
     *                in UIKit. A lambda with a single boolean expression selects the BooleanSupplier constructor
     *                instead, and a lambda with a block selects this one.
     */
    public PullToRefresh(ListView<?> list, Runnable refresh) {
        this(list, () -> {
            refresh.run();
            return true;
        });
        untilEnded = true;
    }

    public PullToRefresh(ListView<?> list, BooleanSupplier refresh, BooleanSupplier busy) {
        this(list, null, list, refresh, busy);
        // the list skin of the theme connects this to the scrolling, including a skin that is set later
        list.getProperties().put(Scrolling.PULL_DOWN, this);
    }

    private PullToRefresh(Control scroller, ScrollPane scroll, Node list, BooleanSupplier refresh, BooleanSupplier busy) {
        super(scroller);
        this.scroller = scroller;
        this.scroll = scroll;
        this.list = list;
        this.refresh = refresh;
        this.busy = busy;
        indicator.getStyleClass().add("pull-indicator");
        indicator.setMouseTransparent(true);
        indicator.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        indicator.setTranslateY(-INDICATOR_SIZE);
        // hidden at rest, as its shadow would show below the header
        indicator.visibleProperty().bind(indicator.translateYProperty().greaterThan(-INDICATOR_SIZE));
        // The spinner of UIRefreshControl, for a theme with the spokes of UIActivityIndicatorView. It stays upright and
        // only turns once all spokes are shown, see showSpokes.
        spinner.visibleProperty().bind(spinner.skinProperty().map(CupertinoProgressIndicatorSkin.class::isInstance).orElse(false));
        spinner.managedProperty().bind(spinner.visibleProperty());
        spinner.progressProperty().bind(Bindings.when(indicator.visibleProperty())
                .then(ProgressIndicator.INDETERMINATE_PROGRESS).otherwise(0));
        spinner.rotateProperty().bind(indicator.rotateProperty().negate());
        StackPane.setAlignment(indicator, Pos.TOP_CENTER);
        layer.setMouseTransparent(true);
        clipToSize(layer);
        getChildren().add(layer);
        getStyleClass().add("list-area");
        clipToSize(this);
    }

    private static void clipToSize(Region region) {
        var clip = new Rectangle();
        clip.widthProperty().bind(region.widthProperty());
        clip.heightProperty().bind(region.heightProperty());
        region.setClip(clip);
    }

    // the ScrollPane or ListView
    Control getScroll() {
        return scroller;
    }

    /**
     * Whether a refresh is running. A pull that refreshes sets this to true until the refresh is no longer busy. With a
     * Runnable refresh, it stays true until the page sets it to false.
     * <p>
     * Setting it to true shows the turning indicator without a pull, and setting it to false moves the indicator back
     * at once. Similar to isRefreshing, beginRefreshing, and endRefreshing of UIRefreshControl in UIKit.
     */
    public final BooleanProperty refreshingProperty() {
        return refreshing;
    }

    public final boolean isRefreshing() {
        return refreshing.get();
    }

    public final void setRefreshing(boolean value) {
        refreshing.set(value);
    }

    @Override
    public void onPulled(double pixels) {
        motion.stop();
        double offset = Math.min(MAX_PULL, pixels * PULL_RESISTANCE);
        getPulledNode().setTranslateY(getListShift(offset));
        placeLayer();
        indicator.setTranslateY(offset - INDICATOR_SIZE);
        indicator.setRotate(offset * DEGREES_PER_PIXEL);
        boolean armed = offset >= REFRESH_PULL;
        // UIRefreshControl marks the pull that refreshes with a haptic thud, SwipeRefreshLayout does not
        if (armed && !indicator.getPseudoClassStates().contains(ARMED) && getListShift(1) != 0) {
            MobileTheme.playHaptic(MobileTheme.Haptic.THRESHOLD);
        }
        indicator.pseudoClassStateChanged(ARMED, armed);
        showSpokes(offset / REFRESH_PULL);
    }

    @Override
    public void onReleased(double pixels, double pixelsPerSecond) {
        releasePull(Math.min(MAX_PULL, pixels * PULL_RESISTANCE) >= REFRESH_PULL);
    }

    @Override
    public void onCanceled(double pixels) {
        releasePull(false);
    }

    // Starts the refresh if the pull is past the threshold (armed). The indicator then moves to the threshold, also if
    // a refresh is already running. Otherwise it moves back.
    private void releasePull(boolean armed) {
        indicator.pseudoClassStateChanged(ARMED, false);
        if (isBusy()) {
            showTurning();
        } else if (armed && untilEnded) {
            // refreshing is set before the refresh runs, as in the native controls, so the refresh can end it at once
            begun = true;
            showTurning();
            refresh.getAsBoolean();
        } else if (armed && refresh.getAsBoolean()) {
            showTurning();
        } else if (!Motion.isAnimated(this)) {
            motion.stop();
            endRefreshing();
            resetPositions();
        } else {
            endRefreshing();
            motion = new Timeline(new KeyFrame(SETTLE,
                    new KeyValue(getPulledNode().translateYProperty(), 0, Motion.ENTER),
                    new KeyValue(indicator.translateYProperty(), -INDICATOR_SIZE, Motion.ENTER)));
            motion.play();
        }
    }

    // turns the indicator as after a pull, also for a refresh started by the page
    void showTurning() {
        // holds at the threshold while the indicator turns at least once, then everything slides back
        setRefreshingQuietly(true);
        motion.stop();
        showSpokes(1);
        placeLayer();
        var follower = getPulledNode();
        if (!Motion.isAnimated(this)) {
            // at the threshold at once. The indicator still turns to show the refresh, like a progress indicator.
            follower.setTranslateY(getListShift(REFRESH_PULL));
            indicator.setTranslateY(REFRESH_PULL - INDICATOR_SIZE);
        }
        motion = new Timeline(
                new KeyFrame(SETTLE, new KeyValue(follower.translateYProperty(), getListShift(REFRESH_PULL), Motion.ENTER),
                        new KeyValue(indicator.translateYProperty(), REFRESH_PULL - INDICATOR_SIZE, Motion.ENTER)),
                new KeyFrame(SETTLE.add(SPIN), new KeyValue(follower.translateYProperty(), getListShift(REFRESH_PULL)),
                        new KeyValue(indicator.translateYProperty(), REFRESH_PULL - INDICATOR_SIZE),
                        new KeyValue(indicator.rotateProperty(), indicator.getRotate() + 360, Motion.ENTER)));
        motion.setOnFinished(event -> turnOrReturn());
        motion.play();
    }

    private void turnOrReturn() {
        if (isBusy() && getScene() == null) {
            // A page that is not in a scene keeps no pulses running. The indicator turns again once the page is back.
            sceneProperty().removeListener(turnWhenBack);
            sceneProperty().addListener(turnWhenBack);
            return;
        }
        if (!isBusy()) {
            slideBack();
            return;
        }
        motion = new Timeline(new KeyFrame(SPIN,
                new KeyValue(indicator.rotateProperty(), indicator.getRotate() + 360, Motion.STANDARD)));
        motion.setOnFinished(event -> turnOrReturn());
        motion.play();
    }

    // slides back from the current position, also during a turn when the page ends the refresh, like endRefreshing
    private void slideBack() {
        motion.stop();
        sceneProperty().removeListener(turnWhenBack);
        endRefreshing();
        if (!Motion.isAnimated(this)) {
            resetPositions();
            return;
        }
        motion = new Timeline(new KeyFrame(SETTLE,
                new KeyValue(getPulledNode().translateYProperty(), 0, Motion.EXIT),
                new KeyValue(indicator.translateYProperty(), -INDICATOR_SIZE, Motion.EXIT)));
        motion.play();
    }

    // whether the refresh of a pull is still busy, or a refresh is held until the page sets refreshing to false
    private boolean isBusy() {
        return busy.getAsBoolean() || begun;
    }

    private void endRefreshing() {
        begun = false;
        setRefreshingQuietly(false);
    }

    private void setRefreshingQuietly(boolean value) {
        quiet = true;
        refreshing.set(value);
        quiet = false;
    }

    private void resetPositions() {
        getPulledNode().setTranslateY(0);
        indicator.setTranslateY(-INDICATOR_SIZE);
    }

    // The whole content of the scroll pane, or the ListView. On iOS the app bar puts the large title and the search bar
    // above the list in the same content, so they move down as well, like for the list of a UIRefreshControl.
    private Node getPulledNode() {
        return scroll != null && scroll.getContent() != null ? scroll.getContent() : list;
    }

    // On Android the indicator comes out below anything that the content has above the list, such as a large title.
    // This matches PullToRefreshBox in Compose, where it comes out below the top app bar. On iOS it comes from the top,
    // above the large title.
    private void placeLayer() {
        if (scroll == null) {
            return;
        }
        double top = 0;
        Node node = list;
        while (node != null && node != scroll.getContent()) {
            top += node.getLayoutY();
            node = node.getParent();
        }
        layer.setTranslateY(node != null && getListShift(1) == 0 ? top : 0);
    }

    // The spokes of UIRefreshControl appear one by one during the pull. Here the last spoke appears at the pull that
    // refreshes. How far the pull of UIRefreshControl goes for the last spoke was not measured.
    private void showSpokes(double fraction) {
        if (spinner.getSkin() instanceof CupertinoProgressIndicatorSkin skin) {
            skin.setSpokesShown(fraction);
        }
    }

    // How far the list moves when the indicator is this far down. It moves with a UIRefreshControl, but not at all with
    // a SwipeRefreshLayout. The theme skin of the scroll pane or list decides, or the platform if there is no such
    // skin.
    private double getListShift(double offset) {
        Motion.Style style = scroller.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getMotion()
                : scroller.getSkin() instanceof ScrollingListViewSkin<?> skin ? skin.getMotion() : null;
        boolean overlay = style != null ? style.isAndroid() : MobileTheme.getPlatform().isAndroid();
        return overlay ? 0 : offset;
    }

    private final Control scroller;
    private final ScrollPane scroll;
    private final Node list;
    private final BooleanSupplier refresh;
    private final BooleanSupplier busy;
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final StackPane indicator = new StackPane(Icons.REFRESH.create(), spinner);
    private final StackPane layer = new StackPane(indicator);
    private boolean untilEnded;
    private boolean begun;
    private boolean quiet;
    private final BooleanProperty refreshing = new SimpleBooleanProperty(this, "refreshing") {
        @Override
        protected void invalidated() {
            // The turns set the value quietly, so this only acts on values set by the page. The value is read in both
            // cases, because a property that was not read since the last change sends no further invalidations.
            boolean value = get();
            if (!quiet) {
                begun = value;
                if (begun) {
                    showTurning();
                } else {
                    slideBack();
                }
            }
        }
    };
    private final ChangeListener<Scene> turnWhenBack = new ChangeListener<>() {
        @Override
        public void changed(ObservableValue<? extends Scene> property, Scene before, Scene scene) {
            if (scene != null) {
                property.removeListener(this);
                turnOrReturn();
            }
        }
    };
    // the animation back, to the threshold, or of the turn, also used by the tests
    Timeline motion = new Timeline();

    private static final PseudoClass ARMED = PseudoClass.getPseudoClass("armed");
    // pulled distances in px after the resistance
    private static final double PULL_RESISTANCE = 0.5;
    private static final double REFRESH_PULL = 64;
    private static final double MAX_PULL = 96;
    // the size of .pull-indicator in _controls.scss
    private static final double INDICATOR_SIZE = 40;
    private static final double DEGREES_PER_PIXEL = 3;
    private static final Duration SETTLE = Motion.MEDIUM;
    private static final Duration SPIN = Duration.millis(500);
    // from the release past the threshold until the indicator is back, if the refresh is not busy longer
    static final Duration REFRESH_DURATION = SETTLE.add(SPIN).add(SETTLE);

}
