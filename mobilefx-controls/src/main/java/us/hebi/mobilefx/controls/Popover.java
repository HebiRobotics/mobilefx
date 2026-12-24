package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Side;
import javafx.scene.AccessibleAttribute;
import javafx.scene.CacheHint;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * Popover as UIPopoverPresentationController's popover, on Android a menu's surface. It shows content in a bubble
 * ("bubble") pointing at the control that opened it, inside the scene. On iOS the bubble has its arrow ("arrow"). At
 * the compact width it is a bottom sheet, as UIKit adapts it on a phone. It goes below the anchor where it fits, then
 * above, then beside it. The root's keyboard pushes it up. Content taller than the room scrolls ("popover-scroll").
 * A tap outside, back, or Escape through {@link MobileRoot#back} closes it.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("content")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Popover extends StackPane implements BackClosable, Overlay {

    public Popover() {
        getStyleClass().add("scene-popover");
        arrow.getStyleClass().add("arrow");
        arrow.setMouseTransparent(true);
        bubble.getStyleClass().add("bubble");
        scroll.getStyleClass().add("popover-scroll");
        Skins.setVerticalOnly(scroll);
        bubble.getChildren().add(scroll);
        frame.getStyleClass().add("frame");
        // in the layer's coordinates, sized by layoutChildren
        frame.setAutoSizeChildren(false);
        frame.setManaged(false);
        frame.getTransforms().add(grown);
        getChildren().addAll(scrim, frame);
        parentProperty().addListener((obs, old, parent) -> {
            if (!moving) {
                updateShowing();
            }
            if (parent == null) {
                fireHidden();
            }
        });
    }

    public Popover(Region content) {
        this();
        setContent(content);
    }

    /**
     * Shows the popover on the popover layer of the {@link MobileRoot} above the node, pointing at the node. It
     * replaces another popover on that layer. At the compact width of that node's shell, or of the root without one, it
     * shows the content in a bottom sheet. It moves between the two when the shell's width class changes while it
     * shows. A node without a scene or root, such as one of a page that has left its shell, shows nothing. A node in a
     * scene without a root above it throws.
     */
    public void show(Node from) {
        moving = true;
        try {
            showAt(from);
        } finally {
            moving = false;
        }
        updateShowing();
    }

    private void showAt(Node anchor) {
        var shell = Shell.of(anchor);
        var host = MobileRoot.findLayer(MobileRoot.Layer.POPOVER, anchor);
        if (host == null) {
            return;
        }
        for (var node : host.copyChildren()) {
            if (node instanceof Popover previous && previous != this) {
                previous.remove();
            }
        }
        remove();
        boolean compact = !grows && (shell != null ? shell.widthClassProperty().get() == Shell.WidthClass.COMPACT
                : host.getWidth() < Shell.MEDIUM_WIDTH);
        if (inSheet && !compact) {
            // the leaving sheet keeps its height on the way out while the bubble takes the content
            sheet.setPrefHeight(sheet.getHeight());
            hide();
        }
        this.shell = shell;
        this.anchor = anchor;
        if (compact) {
            arrowSide = null;
            scroll.setContent(null);
            if (sheet == null) {
                sheet = new VBox();
                sheet.getStyleClass().addAll("bottom-sheet", "popover-sheet");
                sheet.getProperties().put(SheetContentListener.class, new SheetContentListener() {
                    // the sheet's onClose says when it starts to leave
                    @Override
                    public void onShownChanged() {
                    }

                    @Override
                    public void onRemoved() {
                        fireHidden();
                    }

                    @Override
                    public void onDismissed() {
                        overlayState.markDismissed();
                    }
                });
            }
            sheet.setPrefHeight(Region.USE_COMPUTED_SIZE);
            sheet.getChildren().setAll(getContent());
            // after the sheet replaced by this one reported that it closed
            modal = Shell.showSheet(anchor, sheet, () -> {
                inSheet = false;
                updateShowing();
                if (shell != null) {
                    shell.widthClassProperty().removeListener(widthChanged);
                }
            });
            inSheet = true;
            listenToWidthClass();
            return;
        }
        scroll.setContent(getContent());
        scroll.setVvalue(0);
        // follows the anchor, such as through the bar's layout or a rotation
        anchor.localToSceneTransformProperty().addListener(anchorMoved);
        anchor.layoutBoundsProperty().addListener(anchorMoved);
        anchor.sceneProperty().addListener(anchorMoved);
        MobileRoot.inheritStyle(this, anchor);
        host.show(this);
        listenToWidthClass();
        // Placed in the pulse's layout, also when it was laid out at the same size for another anchor. It grows from
        // the arrow's tip set by the layout.
        requestLayout();
        stopMotion();
        if (grows && Motion.isAnimated(this)) {
            current = animateScale(0, 1, Motion.POPOVER_GROW, null);
        } else if (Motion.isAnimated(this)) {
            playMotion(Motion.createFade(this, 0, 1, Motion.MEDIUM));
        }
    }

    @Override
    public void hide() {
        if (inSheet) {
            inSheet = false;
            updateShowing();
            modal.hide();
            return;
        }
        if (getParent() == null || closing) {
            return;
        }
        closing = true;
        updateShowing();
        // the page underneath takes taps while it fades
        setMouseTransparent(true);
        // from where it is, such as still on its way in
        double shown = current instanceof SpringTransition growing ? growing.getValue() : 1;
        stopMotion();
        if (!Motion.isAnimated(this)) {
            remove();
            return;
        }
        if (grows) {
            current = animateScale(shown, 0, Motion.POPOVER_SHRINK, this::remove);
            return;
        }
        var exit = Motion.createFade(this, 1, 0, Motion.SHORT);
        exit.setOnFinished(event -> remove());
        playMotion(exit);
    }

    /**
     * False once it closes, also while it fades out
     */
    @Override
    public final boolean isShowing() {
        return inSheet || getParent() != null && !closing;
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once it is on its layer, before its entrance motion ends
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
     * Called when the user closed it by a tap beside it, back, or, on a compact width, a drag down of its sheet. It
     * runs once the popover has gone, just before onHidden, like Compose's onDismissRequest and UIKit's
     * presentationControllerDidDismiss. It is not called for hide() or a navigation that closes the popover with it.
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
     * Called once it has gone, after its exit motion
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

    // the user's close by a tap beside it or back
    void dismiss() {
        if (isShowing()) {
            overlayState.markDismissed();
        }
        hide();
    }

    private void updateShowing() {
        overlayState.update();
        var shown = SheetContentListener.of(getContent());
        if (shown != null) {
            shown.onShownChanged();
        }
    }

    // gone from the layer or from the sheet, but not while switching between the two
    private void fireHidden() {
        if (moving || isShowing()) {
            return;
        }
        overlayState.fireHidden();
        var shown = SheetContentListener.of(getContent());
        if (shown != null) {
            shown.onRemoved();
        }
    }

    /**
     * The side of the bubble with the arrow, TOP when it shows below the anchor, null in a sheet
     */
    public Side getArrowSide() {
        return arrowSide;
    }

    /**
     * What the bubble or the sheet shows. Takes effect when it shows next.
     */
    public final ObjectProperty<Region> contentProperty() {
        return content;
    }

    public final Region getContent() {
        return content.get();
    }

    public final void setContent(Region value) {
        content.set(value);
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        // a screen reader comes to "Dismiss popup" after the content, as to UIKit's
        if (attribute == AccessibleAttribute.CHILDREN) {
            return FXCollections.observableArrayList(frame, scrim);
        }
        // the title of Compose's popup window
        Object pane = MobileRoot.queryPaneAttribute(attribute, Messages.get("pane.popup"));
        return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
    }

    // Below, above, or beside the anchor within the padding and the safe area. The arrow is at the anchor's middle but
    // never over a rounded corner.
    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        var area = anchor == null ? null : Shell.findSafeArea(anchor);
        var safe = area == null ? Insets.EMPTY : area;
        double left = snappedLeftInset() + safe.getLeft();
        double top = snappedTopInset() + safe.getTop();
        double right = getWidth() - snappedRightInset() - safe.getRight();
        double bottom = getHeight() - snappedBottomInset() - safe.getBottom();
        // through the property, which reports a move again only once it was read
        Bounds at = anchor == null || anchor.getScene() == null
                ? new BoundingBox(getWidth() / 2, getHeight() / 2, 0, 0)
                : sceneToLocal(anchor.getLocalToSceneTransform().transform(anchor.getLayoutBounds()));
        double arrowWidth = snapSizeX(arrow.prefWidth(-1));
        double arrowHeight = snapSizeY(arrow.prefHeight(-1));

        double width = snapSizeX(Math.min(right - left, Math.max(bubble.minWidth(-1), Math.min(bubble.prefWidth(-1), bubble.maxWidth(-1)))));
        double height = bubble.prefHeight(width);
        double below = bottom - at.getMaxY() - arrowHeight;
        double above = at.getMinY() - top - arrowHeight;
        double after = right - at.getMaxX() - arrowHeight;
        double before = at.getMinX() - left - arrowHeight;
        if (height <= below) {
            arrowSide = Side.TOP;
        } else if (height <= above) {
            arrowSide = Side.BOTTOM;
        } else if (height <= bottom - top && width <= Math.max(after, before)) {
            arrowSide = width <= after ? Side.LEFT : Side.RIGHT;
        } else {
            arrowSide = below >= above ? Side.TOP : Side.BOTTOM;
        }

        double x;
        double y;
        switch (arrowSide) {
            case TOP, BOTTOM -> {
                height = Math.min(height, arrowSide == Side.TOP ? below : above);
                x = Numbers.clamp(at.getCenterX() - width / 2, left, right - width);
                y = arrowSide == Side.TOP ? at.getMaxY() + arrowHeight : at.getMinY() - arrowHeight - height;
            }
            default -> {
                height = Math.min(height, bottom - top);
                x = arrowSide == Side.LEFT ? at.getMaxX() + arrowHeight : at.getMinX() - arrowHeight - width;
                y = Numbers.clamp(at.getCenterY() - height / 2, top, bottom - height);
            }
        }
        // The keyboard pushes the bubble up off its anchor to the margin above the keyboard, and shortens the bubble
        // once the bubble reaches the top.
        var root = MobileRoot.of(this);
        double keyboard = root == null ? 0 : root.getKeyboardOverlap();
        double clear = Math.min(bottom, getHeight() - snappedBottomInset() - keyboard);
        boolean lifted = keyboard > 0 && y + height > clear;
        if (lifted) {
            y = Math.max(top, clear - height);
            height = Math.max(0, clear - y);
        }
        height = snapSizeY(height);
        bubble.resizeRelocate(snapPositionX(x), snapPositionY(y), width, height);
        // Pushed off its anchor above or below, the arrow would point at nothing. Beside it, the arrow still points
        // sideways.
        arrow.setVisible(!lifted || arrowSide == Side.LEFT || arrowSide == Side.RIGHT);

        // the base of the arrow overlaps the bubble by a pixel, so there is no visible seam between them
        double corner = getCornerRadius() + arrowWidth / 2;
        arrow.resize(arrowWidth, arrowHeight);
        double centerX;
        double centerY;
        switch (arrowSide) {
            case TOP, BOTTOM -> {
                centerX = Numbers.clamp(at.getCenterX(), x + corner, x + width - corner);
                centerY = arrowSide == Side.TOP ? y - arrowHeight / 2 + 1 : y + height + arrowHeight / 2 - 1;
            }
            default -> {
                centerX = arrowSide == Side.LEFT ? x - arrowHeight / 2 + 1 : x + width + arrowHeight / 2 - 1;
                centerY = Numbers.clamp(at.getCenterY(), y + corner, y + height - corner);
            }
        }
        arrow.relocate(snapPositionX(centerX - arrowWidth / 2), snapPositionY(centerY - arrowHeight / 2));
        grown.setPivotX(switch (arrowSide) {
            case LEFT -> centerX - arrowHeight / 2;
            case RIGHT -> centerX + arrowHeight / 2;
            default -> centerX;
        });
        grown.setPivotY(switch (arrowSide) {
            case TOP -> centerY - arrowHeight / 2;
            case BOTTOM -> centerY + arrowHeight / 2;
            default -> centerY;
        });
        arrow.setRotate(switch (arrowSide) {
            case TOP -> 0;
            case BOTTOM -> 180;
            case LEFT -> -90;
            case RIGHT -> 90;
        });
    }

    Region getBubble() {
        return bubble;
    }

    Region getArrow() {
        return arrow;
    }

    private double getCornerRadius() {
        var background = bubble.getBackground();
        if (background == null || background.getFills().isEmpty()) {
            return 0;
        }
        return background.getFills().get(0).getRadii().getTopLeftHorizontalRadius();
    }

    // while it shows, as UIKit adapts a presented popover when the size class changes, such as on a rotation
    private void listenToWidthClass() {
        if (shell != null) {
            shell.widthClassProperty().removeListener(widthChanged);
            shell.widthClassProperty().addListener(widthChanged);
        }
    }

    // The popover closes when the anchor leaves the root, such as a row that the app recreated. This compares the roots
    // instead of the scenes, because a root that enters a scene reaches the anchor and the popover at different times.
    private void onAnchorMoved() {
        if (MobileRoot.of(anchor) != MobileRoot.of(this)) {
            hide();
        } else {
            requestLayout();
        }
    }

    private void remove() {
        if (anchor != null) {
            anchor.localToSceneTransformProperty().removeListener(anchorMoved);
            anchor.layoutBoundsProperty().removeListener(anchorMoved);
            anchor.sceneProperty().removeListener(anchorMoved);
        }
        if (shell != null) {
            shell.widthClassProperty().removeListener(widthChanged);
        }
        stopMotion();
        closing = false;
        setMouseTransparent(false);
        if (getParent() instanceof MobileRoot.LayerRegion host) {
            host.getNodes().remove(this);
        }
    }

    // The animation of an action sheet of UIAlertController that opens from a source. The spring animates the opacity,
    // and also the scale from the tip of the arrow unless motion is reduced.
    private SpringTransition animateScale(double from, double to, Spring spring, Runnable end) {
        boolean scales = !Motion.isReduced(this);
        var grow = new SpringTransition(PRECISION, shown -> {
            setOpacity(Math.max(0, Math.min(1, shown)));
            if (scales) {
                grown.setX(Math.max(0, shown));
                grown.setY(Math.max(0, shown));
            }
        });
        grow.setValue(from);
        if (scales) {
            // A scaled shadow renders offscreen every frame. A cached frame scales a texture (as in SceneMenu).
            frame.setCacheHint(CacheHint.SCALE);
            frame.setCache(true);
        }
        Runnable done = () -> {
            uncacheFrame();
            if (end != null) {
                end.run();
            }
        };
        grow.setOnFinished(event -> done.run());
        grow.animateTo(to, spring);
        if (grow.getStatus() == Animation.Status.STOPPED) {
            done.run();
        }
        return grow;
    }

    private void uncacheFrame() {
        frame.setCache(false);
        frame.setCacheHint(CacheHint.DEFAULT);
    }

    private void playMotion(Animation animation) {
        current = animation;
        animation.play();
    }

    private void stopMotion() {
        if (current != null) {
            current.stop();
            current = null;
        }
        setOpacity(1);
        grown.setX(1);
        grown.setY(1);
        uncacheFrame();
    }

    private final ObjectProperty<Region> content = new SimpleObjectProperty<>(this, "content");
    private final Region scrim = Scrims.createWithDismissButton(this::dismiss);
    private final Region arrow = new Region();
    private final StackPane bubble = new StackPane();
    // a bubble shorter than its content scrolls, such as one the keyboard pushed against the top
    private final ScrollPane scroll = new ScrollPane() {
        @Override
        public Orientation getContentBias() {
            // as the content's, so the bubble asks for its height at its width, such as for a wrapped label
            return getContent() == null ? null : getContent().getContentBias();
        }

        @Override
        protected double computeMinHeight(double width) {
            // the skin's minimum would keep a short bubble taller than its content
            return snappedTopInset() + snappedBottomInset();
        }
    };
    private final Group frame = new Group(arrow, bubble);
    // the bubble's scale about the arrow's tip while it grows
    private final Scale grown = new Scale();
    private final InvalidationListener anchorMoved = obs -> onAnchorMoved();
    // Switches between the bubble and the sheet. The bubble stays for a change between medium and expanded.
    private final ChangeListener<Shell.WidthClass> widthChanged = (obs, old, value) -> {
        if ((old == Shell.WidthClass.COMPACT) != (value == Shell.WidthClass.COMPACT) && isShowing() && !this.grows) {
            show(this.anchor);
        }
    };
    // the anchor's, null without one
    private Shell shell;
    private Node anchor;
    // of the content at the compact width
    private ModalSheet modal;
    // Holds the content at the compact width. It is the same each time, so a new show takes over its own sheet
    // (ModalSheet.show).
    private VBox sheet;
    private Side arrowSide;
    private boolean inSheet;
    private boolean closing;
    // between the bubble and the sheet, or to another anchor
    private boolean moving;
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    // on the way in or out, also for the tests
    Animation current;
    // an action sheet's from a source on iOS (ActionSheet). A bubble also at the compact width, growing out of its
    // arrow.
    boolean grows;

    private static final double PRECISION = 0.002;

}
