package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Side;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.ui.controls.motion.Spring;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

/**
 * Popover as UIPopoverPresentationController's popover, on Android a menu's surface: content in a bubble ("bubble")
 * pointing at the control that opened it, inside the scene, with its arrow ("arrow") on iOS, and a bottom sheet at
 * the compact width, as UIKit adapts it on a phone. It goes below the
 * anchor where it fits, then above, then beside it, and the root's keyboard pushes it up. Content taller
 * than the room scrolls ("popover-scroll"). A tap outside, back or Escape through {@link MobileRoot#back}
 * closes it.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("content")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Popover extends StackPane implements Overlay {

    public Popover() {
        getStyleClass().add("scene-popover");
        scrim.getStyleClass().add("scrim");
        // UIKit's "Dismiss popup" over the dimming view, a screen reader cannot tap outside
        scrim.setAccessibleRole(AccessibleRole.BUTTON);
        scrim.setAccessibleText(Strings.get("popup.dismiss"));
        Gestures.area(scrim).onTap(this::hide);
        arrow.getStyleClass().add("arrow");
        arrow.setMouseTransparent(true);
        bubble.getStyleClass().add("bubble");
        scroll.getStyleClass().add("popover-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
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
                hidden();
            }
        });
    }

    public Popover(Region content) {
        this();
        setContent(content);
    }

    /**
     * Points it at the anchor on the popover layer of the {@link MobileRoot} above it, replacing another
     * popover there. At the compact width of the anchor's shell, or of the root without one, it shows the
     * content in a bottom sheet, and moves it between the two when the shell's width class changes while it
     * shows. Without a root above the node it points at it throws.
     */
    public void show(Node anchor) {
        moving = true;
        try {
            showAt(anchor);
        } finally {
            moving = false;
        }
        updateShowing();
    }

    private void showAt(Node anchor) {
        var shell = Shell.of(anchor);
        var host = MobileRoot.host(MobileRoot.Layer.POPOVER, anchor);
        for (var node : host.snapshot()) {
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
                sheet.getProperties().put(SheetContent.class, new SheetContent() {
                    // the sheet's onClose says when it starts to leave
                    @Override
                    public void shownChanged() {
                    }

                    @Override
                    public void removed() {
                        hidden();
                    }
                });
            }
            sheet.setPrefHeight(Region.USE_COMPUTED_SIZE);
            sheet.getChildren().setAll(getContent());
            // after its own sheet that this one replaces said that it closed
            modal = Shell.showSheet(anchor, sheet, () -> {
                inSheet = false;
                updateShowing();
                if (shell != null) {
                    shell.widthClassProperty().removeListener(widthChanged);
                }
            });
            inSheet = true;
            adaptToWidth();
            return;
        }
        scroll.setContent(getContent());
        scroll.setVvalue(0);
        // follows the anchor, e.g. the bar's layout or a rotation
        anchor.localToSceneTransformProperty().addListener(anchorMoved);
        anchor.layoutBoundsProperty().addListener(anchorMoved);
        anchor.sceneProperty().addListener(anchorMoved);
        MobileRoot.takeScheme(this, anchor);
        host.show(this);
        adaptToWidth();
        // placed in the pulse's layout, also when it was laid out at the same size for another anchor, and grows from
        // the arrow's tip that the layout sets
        requestLayout();
        stopMotion();
        if (grows && Motion.isOn(this)) {
            current = grow(0, 1, Motion.POPOVER_GROW, null);
        } else if (Motion.isOn(this)) {
            playMotion(fade(0, 1, Motion.MEDIUM));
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
        // from where it is, e.g. still on its way in
        double shown = current instanceof SpringTransition growing ? growing.getValue() : 1;
        stopMotion();
        if (!Motion.isOn(this)) {
            remove();
            return;
        }
        if (grows) {
            current = grow(shown, 0, Motion.POPOVER_SHRINK, this::remove);
            return;
        }
        var exit = fade(1, 0, Motion.SHORT);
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
        return showing.getReadOnlyProperty();
    }

    /**
     * Called once it has gone, after its exit motion
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onHiddenProperty() {
        return onHidden;
    }

    public final EventHandler<ActionEvent> getOnHidden() {
        return onHidden.get();
    }

    public final void setOnHidden(EventHandler<ActionEvent> handler) {
        onHidden.set(handler);
    }

    private void updateShowing() {
        showing.set(isShowing());
        var shown = SheetContent.of(getContent());
        if (shown != null) {
            shown.shownChanged();
        }
    }

    // gone from the layer or from its sheet, not on the way between the two
    private void hidden() {
        if (moving || isShowing()) {
            return;
        }
        if (getOnHidden() != null) {
            getOnHidden().handle(new ActionEvent(this, null));
        }
        var shown = SheetContent.of(getContent());
        if (shown != null) {
            shown.removed();
        }
    }

    /**
     * The side of the bubble that the arrow sits on, TOP when it shows below the anchor, null in a sheet
     */
    public Side getArrowSide() {
        return arrowSide;
    }

    /**
     * What the bubble or the sheet shows, takes effect when it shows next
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
        Object pane = MobileRoot.pane(attribute, Strings.get("pane.popup"));
        return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
    }

    // Below, above or beside the anchor within the padding and the safe area, the arrow at the
    // anchor's middle but never over a rounded corner
    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        var area = anchor == null ? null : Shell.safeArea(anchor);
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
                x = clamp(at.getCenterX() - width / 2, left, right - width);
                y = arrowSide == Side.TOP ? at.getMaxY() + arrowHeight : at.getMinY() - arrowHeight - height;
            }
            default -> {
                height = Math.min(height, bottom - top);
                x = arrowSide == Side.LEFT ? at.getMaxX() + arrowHeight : at.getMinX() - arrowHeight - width;
                y = clamp(at.getCenterY() - height / 2, top, bottom - height);
            }
        }
        // the keyboard pushes it up off its anchor to the margin above it, and shortens it once it reaches the top
        var root = MobileRoot.of(this);
        double keyboard = root == null ? 0 : root.getKeyboard();
        double clear = Math.min(bottom, getHeight() - snappedBottomInset() - keyboard);
        boolean lifted = keyboard > 0 && y + height > clear;
        if (lifted) {
            y = Math.max(top, clear - height);
            height = Math.max(0, clear - y);
        }
        height = snapSizeY(height);
        bubble.resizeRelocate(snapPositionX(x), snapPositionY(y), width, height);
        // off its anchor above or below the arrow would point at nothing, beside it still points sideways
        arrow.setVisible(!lifted || arrowSide == Side.LEFT || arrowSide == Side.RIGHT);

        // the arrow's base overlaps the bubble by a pixel, so no seam shows between them
        double corner = cornerRadius() + arrowWidth / 2;
        arrow.resize(arrowWidth, arrowHeight);
        double centerX;
        double centerY;
        switch (arrowSide) {
            case TOP, BOTTOM -> {
                centerX = clamp(at.getCenterX(), x + corner, x + width - corner);
                centerY = arrowSide == Side.TOP ? y - arrowHeight / 2 + 1 : y + height + arrowHeight / 2 - 1;
            }
            default -> {
                centerX = arrowSide == Side.LEFT ? x - arrowHeight / 2 + 1 : x + width + arrowHeight / 2 - 1;
                centerY = clamp(at.getCenterY(), y + corner, y + height - corner);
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

    private double cornerRadius() {
        var background = bubble.getBackground();
        if (background == null || background.getFills().isEmpty()) {
            return 0;
        }
        return background.getFills().get(0).getRadii().getTopLeftHorizontalRadius();
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    // while it shows, as UIKit adapts a presented popover when the size class changes, e.g. on a rotation
    private void adaptToWidth() {
        if (shell != null) {
            shell.widthClassProperty().removeListener(widthChanged);
            shell.widthClassProperty().addListener(widthChanged);
        }
    }

    // An anchor that left the root takes its popover along, e.g. a row that the app made anew. By the parents, as
    // a root that comes into a scene reaches the anchor and the popover one after the other.
    private void anchorMoved() {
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
            host.children().remove(this);
        }
    }

    // UIAlertController's action sheet from a source: the alpha on the spring, and the scale out of the arrow's tip
    // unless reduced
    private SpringTransition grow(double from, double to, Spring spring, Runnable end) {
        boolean scales = !Motion.isReduced(this);
        var grow = new SpringTransition(PRECISION, shown -> {
            setOpacity(Math.max(0, Math.min(1, shown)));
            if (scales) {
                grown.setX(Math.max(0, shown));
                grown.setY(Math.max(0, shown));
            }
        });
        grow.set(from);
        if (end != null) {
            grow.setOnFinished(event -> end.run());
        }
        grow.animateTo(spring, to);
        if (end != null && grow.getStatus() == Animation.Status.STOPPED) {
            end.run();
        }
        return grow;
    }

    private FadeTransition fade(double from, double to, Duration duration) {
        var fade = new FadeTransition(duration, this);
        fade.setFromValue(from);
        fade.setToValue(to);
        fade.setInterpolator(Interpolator.LINEAR);
        return fade;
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
    }

    private final ObjectProperty<Region> content = new SimpleObjectProperty<>(this, "content");
    private final Region scrim = new Region() {
        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (!Gestures.fire(this, action)) {
                super.executeAccessibleAction(action, parameters);
            }
        }
    };
    private final Region arrow = new Region();
    private final StackPane bubble = new StackPane();
    // a bubble shorter than its content scrolls, e.g. one the keyboard pushed against the top
    private final ScrollPane scroll = new ScrollPane() {
        @Override
        public Orientation getContentBias() {
            // as the content's, so the bubble asks for its height at its width, e.g. for a wrapped label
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
    private final InvalidationListener anchorMoved = obs -> anchorMoved();
    // the bubble in place of the sheet and back, a move between medium and expanded keeps the bubble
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
    // holds the content at the compact width, the same each time, so a new show takes over its own sheet (ModalSheet.show)
    private VBox sheet;
    private Side arrowSide;
    private boolean inSheet;
    private boolean closing;
    // between the bubble and the sheet, or to another anchor
    private boolean moving;
    private final ReadOnlyBooleanWrapper showing = new ReadOnlyBooleanWrapper(this, "showing");
    private final ObjectProperty<EventHandler<ActionEvent>> onHidden = new SimpleObjectProperty<>(this, "onHidden");
    // on the way in or out, also for the tests
    Animation current;
    // an action sheet's from a source on iOS (ActionSheet): a bubble also at the compact width, growing out of its arrow
    boolean grows;

    private static final double PRECISION = 0.002;

}
