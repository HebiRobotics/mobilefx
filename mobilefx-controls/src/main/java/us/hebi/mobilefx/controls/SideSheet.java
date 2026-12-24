package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.DefaultProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;
import java.util.function.LongSupplier;

/**
 * Shows a panel with a title and a close button at the end edge of the screen, on top of the current page. It can be
 * closed with the close button, by a tap on the dimmed background (scrim), by swiping it toward the edge, or by
 * navigating back. This is useful for the filters of a list on a tablet, for example.
 * <p>
 * The panel has the style class "panel". The body gets shorter when the software keyboard opens, so a ScrollPane in the
 * content can keep the focused field above the keyboard.
 * <p>
 * The class is also the base of the {@link NavigationDrawer}, which opens at the start edge.
 * <p>
 * Similar to the modal side sheet in Material 3. iOS has no side sheet, so the panel uses the spring of a bottom sheet
 * there. On Android it uses the curves of Material, and the drawer uses the springs of Compose if the motion scheme has
 * them.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("content")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SideSheet extends StackPane implements BackClosable, Overlay {

    /**
     * Creates an empty sheet at the end edge
     */
    public SideSheet() {
        this(false);
        heading.getStyleClass().addAll("title", TextRole.TITLE_LARGE.getStyleClass());
        heading.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(heading, Priority.ALWAYS);
        var header = new HBox(heading, new IconButton(Icons.CLOSE, this::hide));
        header.getStyleClass().add("header");
        body.getChildren().add(header);
        content.addListener((obs, old, node) -> {
            body.getChildren().remove(old);
            if (node != null) {
                VBox.setVgrow(node, Priority.ALWAYS);
                body.getChildren().add(node);
            }
        });
    }

    public SideSheet(String title, Node content) {
        this();
        setTitle(title);
        setContent(content);
    }

    /**
     * The heading of the sheet. For a drawer it is the headline above the items.
     */
    public final StringProperty titleProperty() {
        return heading.textProperty();
    }

    public final String getTitle() {
        return heading.getText();
    }

    public final void setTitle(String value) {
        heading.setText(value);
    }

    /**
     * The node below the heading. For a drawer it is below the items.
     */
    public final ObjectProperty<Node> contentProperty() {
        return content;
    }

    public final Node getContent() {
        return content.get();
    }

    public final void setContent(Node value) {
        content.set(value);
    }

    SideSheet(boolean start) {
        this.start = start;
        getStyleClass().add("side-sheet");
        body.getStyleClass().add("body");
        panel.getStyleClass().add("panel");
        panel.getChildren().add(body);
        getChildren().addAll(scrim, panel);
        progress.addListener(obs -> place());
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
        parentProperty().addListener((obs, old, parent) -> {
            overlayState.update();
            // a tiled drawer that leaves the frame of the shell was never shown
            if (parent == null && !tiled) {
                overlayState.fireHidden();
            }
        });
    }

    /**
     * Shows the sheet on the {@link MobileRoot} that contains the node. It replaces a side sheet or drawer that is
     * already open. If the node is inside a {@link Shell}, the content of the sheet stays clear of the safe area.
     * <p>
     * Nothing is shown if the node has been removed in the meantime, e.g., because the page was closed. A node in a
     * scene without a MobileRoot throws an IllegalStateException. A drawer that already shows beside the pages does not
     * change.
     *
     * @param from a node below the root, such as the shell
     */
    public void show(Node from) {
        if (tiled || !addToLayer(from)) {
            return;
        }
        // Shown by the app, so a close by the user counts as a dismissal. An edge swipe that is released before the
        // sheet has opened does not count.
        opened = true;
        animateTo(1, Double.NaN);
    }

    @Override
    public void hide() {
        if (getParent() == null || closing || tiled) {
            return;
        }
        closing = true;
        overlayState.update();
        animateTo(0, Double.NaN);
    }

    // the user closes the sheet by a tap on the scrim or by navigating back
    void dismiss() {
        if (isShowing() && opened) {
            overlayState.markDismissed();
        }
        hide();
    }

    /**
     * Whether the sheet is open. The value turns false as soon as the sheet starts to close, even if the animation is
     * still running. A drawer that shows beside the pages does not count as open.
     */
    @Override
    public final boolean isShowing() {
        return getParent() != null && !closing && !tiled;
    }

    /**
     * Whether the sheet is open, see {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once the sheet is open, before the entrance animation ends
     */
    public final ObjectProperty<Runnable> onShownProperty() {
        return overlayState.onShown;
    }

    public final Runnable getOnShown() {
        return overlayState.onShown.get();
    }

    public final void setOnShown(Runnable handler) {
        overlayState.onShown.set(handler);
    }

    /**
     * Called when the user closes the sheet by swiping it toward the edge, by tapping on the scrim, or by navigating
     * back. It is not called when the sheet closes for another reason, such as {@link #hide()}, the close button, or a
     * page change. It is also not called if an edge swipe is released before the sheet has opened.
     * <p>
     * Runs once the sheet is gone, right before {@link #onHiddenProperty()}. Similar to onDismissRequest in Compose and
     * presentationControllerDidDismiss in UIKit.
     */
    public final ObjectProperty<Runnable> onDismissedProperty() {
        return overlayState.onDismissed;
    }

    public final Runnable getOnDismissed() {
        return overlayState.onDismissed.get();
    }

    public final void setOnDismissed(Runnable handler) {
        overlayState.onDismissed.set(handler);
    }

    /**
     * Called once the sheet is gone, after the exit animation
     */
    public final ObjectProperty<Runnable> onHiddenProperty() {
        return overlayState.onHidden;
    }

    public final Runnable getOnHidden() {
        return overlayState.onHidden.get();
    }

    public final void setOnHidden(Runnable handler) {
        overlayState.onHidden.set(handler);
    }

    // the title, otherwise the default pane title of a navigation drawer in Compose, which has no other side sheet
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        Object pane = MobileRoot.queryPaneAttribute(attribute, getTitle() == null || getTitle().isBlank() ? Messages.get("pane.drawer") : getTitle());
        return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        double width = computePanelWidth();
        panel.resizeRelocate(start ? 0 : getWidth() - width, 0, width, getHeight());
        place();
    }

    VBox getBody() {
        return body;
    }

    Region getPanel() {
        return panel;
    }

    boolean isStart() {
        return start;
    }

    // -mobile-motion of the stylesheet, which is the style of Android on Material
    ObservableValue<Motion.Style> motionProperty() {
        return motion;
    }

    // Whether the drawer shows in the frame of the shell beside the pages (:tiled). It then neither slides nor closes.
    // If it was open on a layer, it leaves the layer immediately.
    void setTiled(boolean tiled) {
        stopMotion();
        if (tiled && getParent() instanceof MobileRoot.LayerRegion) {
            remove();
        }
        this.tiled = tiled;
        progress.set(tiled ? 1 : 0);
        snapScrim(progress.get());
        Nodes.setShown(scrim, !tiled);
        pseudoClassStateChanged(TILED, tiled);
        overlayState.update();
    }

    // [px] how much of the bottom the keyboard covers. The body ends above the keyboard, and the panel stays full
    // height.
    void setKeyboardOverlap(double height) {
        if (keyboard != height) {
            keyboard = height;
            panel.requestLayout();
        }
    }

    // for the edge swipe of the shell, which then calls dragTo and endDrag
    void showDragged(Node from, double sceneX, boolean byTouch) {
        addToLayer(from);
        startDrag(sceneX, byTouch);
        shownDragged = true;
    }

    // True from showDragged until the drag ends. An animation, tiling, or a drag of the panel itself also ends it.
    boolean isShownDragged() {
        return shownDragged;
    }

    void startDrag(double sceneX, boolean byTouch) {
        stopMotion();
        closing = false;
        overlayState.update();
        dragOrigin = sceneX;
        dragFrom = progress.get();
        // the position of the finger as it left the touch slop is the first sample
        finger.press(nanoTime.getAsLong(), sceneX, byTouch);
    }

    void dragTo(double sceneX) {
        finger.addSample(nanoTime.getAsLong(), sceneX);
        if (panel.getWidth() > 0) {
            progress.set(Math.max(0, Math.min(1, dragFrom + toOpeningDirection(sceneX - dragOrigin) / panel.getWidth())));
        }
        // the target state of the modal rail flips at half the width (WideNavigationRail.kt:688-700, :1322)
        if (isModalRail()) {
            fadeScrim(progress.get() > 0.5 ? 1 : 0);
        }
    }

    // A fling decides. Without a fling, the panel opens if more than half of it is visible, as in DrawerLayout and in
    // the modal rail of Compose (WideNavigationRail.kt:1319-1324).
    void endDrag() {
        // [px/s] towards opening, none for a finger that stopped before it lifted
        double velocity = toOpeningDirection(finger.getReleaseVelocity(nanoTime.getAsLong(), motion.get()));
        double fling = isModalRail() ? MODAL_RAIL_MIN_FLING_VELOCITY : MIN_FLING_VELOCITY;
        boolean open = Math.abs(velocity) >= fling ? velocity > 0 : progress.get() > 0.5;
        if (!open && isShowing() && opened) {
            overlayState.markDismissed();
        }
        closing = !open;
        overlayState.update();
        animateTo(open ? 1 : 0, velocity);
    }

    // false for a detached node
    private boolean addToLayer(Node from) {
        var host = MobileRoot.findLayer(MobileRoot.Layer.SHEET, from);
        if (host == null) {
            return false;
        }
        if (getParent() != host) {
            var overlays = host.getNodes();
            focusReturn.capture(host, null);
            for (var node : host.copyChildren()) {
                if (node instanceof SideSheet previous) {
                    previous.stopMotion();
                    previous.closing = false;
                    // this sheet returns the focus in place of the previous one
                    previous.focusReturn.handOver(focusReturn);
                    overlays.remove(previous);
                }
            }
            stopMotion();
            progress.set(0);
            opened = false;
            snapScrim(0);
            host.show(this);
            // a text field under the scrim would keep its keyboard up
            requestFocus();
        }
        MobileRoot.inheritStyle(this, from);
        closing = false;
        overlayState.update();
        var shell = Shell.of(from);
        if (shell != null) {
            shell.padSideSheet(this);
        }
        var root = MobileRoot.of(host);
        setKeyboardOverlap(root == null ? 0 : root.getKeyboardOverlap());
        // The next lines read styled values, so the CSS has to be applied now. The motion style decides the animation
        // and how the focus returns, also for a sheet that closes before the next pulse.
        applyCss();
        return true;
    }

    // [px] towards the side that opens it
    private double toOpeningDirection(double dx) {
        return start ? dx : -dx;
    }

    // On the motion schemes of Compose the drawer is a ModalWideNavigationRail with hideOnCollapse
    private boolean isModalRail() {
        return start && motion.get().isAndroid() && scheme.get() != MobileTheme.AndroidMotion.VIEWS;
    }

    // Fades the scrim of the modal rail to the target state with DefaultEffects, independent of the panel
    // (WideNavigationRail.kt:688-700)
    private void fadeScrim(double target) {
        if (target == scrimTarget) {
            return;
        }
        if (!Motion.isAnimated(this)) {
            snapScrim(target);
            return;
        }
        scrimTarget = target;
        var spring = Motion.Token.DEFAULT_EFFECTS.getSpring(scheme.get(), this);
        scrimFade.stop();
        scrimFade.getKeyFrames().setAll(new KeyFrame(Motion.computeDuration(spring), new KeyValue(scrim.opacityProperty(), target, Motion.createCurve(spring))));
        scrimFade.playFromStart();
    }

    private void snapScrim(double opacity) {
        scrimFade.stop();
        scrimTarget = opacity;
        scrim.setOpacity(opacity);
    }

    /**
     * @param pixelsPerSecond speed of a released drag, positive toward opening. NaN without a drag.
     */
    private void animateTo(double target, double pixelsPerSecond) {
        stopMotion();
        // the page below takes taps while the sheet is closing
        setMouseTransparent(target == 0);
        if (target == 0) {
            opened = false;
        }
        Runnable end = target == 0 ? this::remove : () -> opened = true;
        double way = Math.abs(target - progress.get()) * panel.getWidth();
        boolean fades = Motion.isCrossFade(this) && Double.isNaN(pixelsPerSecond);
        // A sheet that has no layout yet is removed immediately. The entrance does not need the width.
        if (!Motion.isAnimated(this) || progress.get() == target || panel.getWidth() <= 0 && target == 0) {
            progress.set(target);
            snapScrim(target);
            end.run();
            return;
        }
        motionTarget = target;
        // the modal rail in Compose finishes a released drag with DefaultSpatial, starting at the speed of the finger
        boolean released = isModalRail() && !Double.isNaN(pixelsPerSecond);
        if (isModalRail() && !fades) {
            fadeScrim(target);
        }
        if (fades) {
            // Cross-fade replaces the slide with a fade. A released drag still slides on with the finger. Not measured.
            double from = progress.get();
            progress.set(1);
            panel.setOpacity(from);
            snapScrim(from);
            var timeline = new Timeline(new KeyFrame(Motion.CROSS_FADE, new KeyValue(panel.opacityProperty(), target),
                    new KeyValue(scrim.opacityProperty(), target)));
            timeline.setOnFinished(event -> {
                stopMotion();
                progress.set(target);
                end.run();
            });
            current = timeline;
            timeline.play();
        } else if (motion.get().isAndroid() && !released) {
            Duration duration;
            Interpolator curve;
            // the modal rail uses DefaultSpatial in both directions (modalStateAnimationSpec in WideNavigationRail.kt)
            Spring spring = isModalRail() ? Motion.Token.DEFAULT_SPATIAL.getSpring(scheme.get(), this) : null;
            if (spring != null) {
                duration = Motion.computeDuration(spring);
                curve = Motion.createCurve(spring);
            } else if (Double.isNaN(pixelsPerSecond) && (target == 1 || !start)) {
                duration = target == 1 ? Motion.SIDE_SHEET_OPEN : Motion.SIDE_SHEET_CLOSE;
                curve = Motion.EMPHASIZED;
            } else {
                // DrawerLayout finishes a released drawer with its ViewDragHelper. It does the same without a speed
                // when the drawer closes, and for a speed below the minimum fling. The whole way takes 512 ms, measured
                // on Android 13 (91 % after 200 ms).
                double speed = Double.isNaN(pixelsPerSecond) || Math.abs(pixelsPerSecond) < MIN_FLING_VELOCITY ? 0 : pixelsPerSecond;
                duration = Motion.computeSettleDuration(way, speed, getWidth(), panel.getWidth());
                curve = Motion.QUINTIC_OUT;
            }
            var timeline = new Timeline(new KeyFrame(duration, new KeyValue(progress, target, curve)));
            timeline.setOnFinished(event -> end.run());
            current = timeline;
            timeline.play();
        } else {
            var spring = new SpringTransition(PRECISION, progress::set);
            spring.setValue(progress.get());
            spring.setOnFinished(event -> end.run());
            current = spring;
            spring.animateTo(target, released ? Motion.Token.DEFAULT_SPATIAL.getSpring(scheme.get(), this) : Motion.SHEET,
                    Double.isNaN(pixelsPerSecond) ? 0 : pixelsPerSecond / panel.getWidth());
            if (spring.getStatus() == Animation.Status.STOPPED) {
                current = null;
                end.run();
            }
        }
    }

    private void stopMotion() {
        shownDragged = false;
        if (current != null) {
            current.stop();
            current = null;
            // after a fade
            panel.setOpacity(1);
            place();
        }
    }

    private void remove() {
        closing = false;
        setMouseTransparent(false);
        if (getParent() instanceof MobileRoot.LayerRegion host) {
            host.getNodes().remove(this);
            focusReturn.restore(host, motion.get());
        }
        focusReturn.clear();
    }

    // At 0 the panel is just outside of the edge, and at 1 it is fully visible. The scrim follows, except for the modal
    // rail.
    private void place() {
        double p = progress.get();
        // on whole pixels, because lines of 1 px flicker otherwise
        panel.setTranslateX(panel.snapPositionX((start ? -1 : 1) * (1 - p) * panel.getWidth()));
        if (!isModalRail()) {
            scrim.setOpacity(p);
        }
    }

    // the width from the stylesheet within the min and max width, but at most the width of the sheet inside the
    // padding, so a strip of the scrim stays visible
    private double computePanelWidth() {
        double available = getWidth() - snappedLeftInset() - snappedRightInset();
        double width = Math.max(panel.minWidth(-1), Math.min(panel.prefWidth(-1), panel.maxWidth(-1)));
        return snapSizeX(Math.max(0, Math.min(available, width)));
    }

    /* The swipe toward the edge. It starts on the panel or the scrim. On the modal rail it only starts on the panel,
       because the scrim there only takes taps (WideNavigationRail.kt:1345-1391, Scrim.kt:61). */

    private void onMousePressed(MouseEvent event) {
        pressedAt = null;
        dragging = false;
        if (event.getButton() == MouseButton.PRIMARY && !closing && !tiled && !Drag.isInDraggable(event.getPickResult().getIntersectedNode())
                && (!isModalRail() || event.getTarget() instanceof Node node && isOnPanel(node))) {
            pressedAt = new Point2D(event.getSceneX(), event.getSceneY());
        }
    }

    private boolean isOnPanel(Node node) {
        for (; node != null && node != this; node = node.getParent()) {
            if (node == panel) {
                return true;
            }
        }
        return false;
    }

    private void onMouseDragged(MouseEvent event) {
        if (pressedAt == null) {
            return;
        }
        if (!dragging) {
            if (pressedAt.distance(event.getSceneX(), event.getSceneY()) <= Gestures.TOUCH_SLOP) {
                return;
            }
            if (-toOpeningDirection(event.getSceneX() - pressedAt.getX()) <= Math.abs(event.getSceneY() - pressedAt.getY())) {
                // a scroll or a drag in the opening direction, so the content keeps the touch
                pressedAt = null;
                return;
            }
            // not consumed, so an item under the finger sees it leave the touch slop and releases
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
            dragging = true;
            startDrag(event.getSceneX(), event.isSynthesized());
            return;
        }
        event.consume();
        dragTo(event.getSceneX());
    }

    private void onMouseReleased(MouseEvent event) {
        if (pressedAt == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        pressedAt = null;
        if (dragging) {
            dragging = false;
            event.consume();
            endDrag();
        }
    }

    private final boolean start;
    private final Region scrim = Scrims.create(this::dismiss);
    private final StackPane panel = new StackPane() {
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            // the keyboard covers the padding for the home indicator first
            double covered = keyboard - snappedBottomInset();
            if (covered > 0) {
                body.resize(body.getWidth(), Math.max(0, body.getHeight() - covered));
            }
        }
    };
    private final VBox body = new VBox();
    private final Label heading = new Label();
    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");
    private double keyboard;
    // the focus owner of the scene from before the sheet was shown, kept until the sheet is gone
    private final FocusReturn focusReturn = new FocusReturn();
    // 0 hidden, 1 showing
    private final DoubleProperty progress = new SimpleDoubleProperty();
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    // the running entrance or exit animation, also used by the tests
    Animation current;
    private double motionTarget;
    private boolean closing;
    // Shown by the app, or released open after an edge swipe. Only then does a close by the user count as a dismissal.
    private boolean opened;
    private boolean tiled;
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private Point2D pressedAt;
    private boolean dragging;
    private boolean shownDragged;
    private double dragOrigin;
    private double dragFrom;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    // the scrim of the modal rail fades separately from the panel
    private final Timeline scrimFade = new Timeline();
    private double scrimTarget;
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;

    private static final PseudoClass TILED = PseudoClass.getPseudoClass("tiled");
    private static final double PRECISION = 0.001;
    // [dp/s] the min fling of DrawerLayout, for the side sheet and for the drawer of the Views scheme
    private static final double MIN_FLING_VELOCITY = 400;
    // [dp/s] the min fling of the modal rail, AnchoredDraggableMinFlingVelocity (AnchoredDraggable.kt:1716-1717)
    private static final double MODAL_RAIL_MIN_FLING_VELOCITY = 125;

    private static final CssMetaData<SideSheet, Motion.Style> MOTION = Motion.createStyleMetaData(sheet -> sheet.motion);
    private static final CssMetaData<SideSheet, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(sheet -> sheet.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION, SCHEME);

}
