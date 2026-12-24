package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleConverter;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.stage.WindowEvent;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;

/**
 * Shows a {@link RichTooltip} on the tooltip layer of a {@link MobileRoot}, above the menus. The title, the text, and
 * the action are in a card with a caret ("caret") that points at the node. Only the card takes taps.
 * <p>
 * The card is above the node, or below it with the caret turned over if there is not enough room. On Android it is
 * centered on the node and stays inside the root, like in Compose. On iOS it is as wide as the root without the
 * margins, like the popover of TipKit.
 * <p>
 * This is not a {@link BackClosable}, so back skips it. {@link TooltipPress} hides it.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class SceneRichTooltip extends Region {

    /**
     * @param onClose called to hide the tooltip, e.g., after a tap on the action
     */
    SceneRichTooltip(RichTooltip tooltip, Node owner, Runnable onClose) {
        this.tooltip = tooltip;
        this.owner = owner;
        this.onClose = onClose;
        setPickOnBounds(false);
        card.setAccessibleRole(AccessibleRole.TOOLTIP);
        title.getStyleClass().add("title");
        text.getStyleClass().add("text");
        action.getStyleClass().add("action");
        caret.getStyleClass().add("caret");
        title.setWrapText(true);
        text.setWrapText(true);
        title.textProperty().bind(tooltip.titleProperty());
        text.textProperty().bind(tooltip.textProperty());
        action.textProperty().bind(tooltip.actionTextProperty());
        title.visibleProperty().bind(tooltip.titleProperty().isNotEmpty());
        title.managedProperty().bind(title.visibleProperty());
        action.visibleProperty().bind(tooltip.actionTextProperty().isNotEmpty());
        action.managedProperty().bind(action.visibleProperty());
        // hidden first, the same as for a snackbar
        action.setOnAction(event -> {
            onClose.run();
            if (tooltip.getOnAction() != null) {
                tooltip.getOnAction().handle(new ActionEvent(tooltip, null));
            }
        });
        caret.setManaged(false);
        caret.setMouseTransparent(true);
        if (ios) {
            caret.setVisible(true);
        } else {
            caret.visibleProperty().bind(tooltip.caretVisibleProperty());
        }
        card.getChildren().addAll(title, text, action, caret);
        card.getTransforms().add(grown);
        getChildren().add(card);
    }

    void show(MobileRoot root) {
        if (tooltip.leaving != null) {
            tooltip.leaving.remove();
        }
        this.root = root;
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_SHOWING));
        card.getStyleClass().setAll("rich-tooltip");
        tooltip.getStyleClass().stream().filter(style -> !style.equals("tooltip")).forEach(card.getStyleClass()::add);
        card.setStyle(tooltip.getStyle());
        card.setId(tooltip.getId());
        MobileRoot.inheritStyle(this, owner);
        root.show(MobileRoot.Layer.TOOLTIP, this);
        owner.sceneProperty().addListener(ownerLeft);
        owner.localToSceneTransformProperty().addListener(ownerMoved);
        owner.layoutBoundsProperty().addListener(ownerMoved);
        tooltip.inScene = this;
        // The card fades and scales at the same time. In Compose it grows from 0.8, and in TipKit it grows out of the
        // tip of the arrow.
        boolean moves = Motion.isAnimated(this);
        size.setValue(moves && !Motion.isReduced(this) ? (ios ? 0 : COMPOSE_FROM) : 1);
        alpha.setValue(moves ? 0 : 1);
        if (moves) {
            size.animateTo(1, ios ? Motion.RICH_TOOLTIP_GROW : getSpring(Motion.Token.FAST_SPATIAL));
            alpha.animateTo(1, ios ? Motion.RICH_TOOLTIP_GROW : getSpring(Motion.Token.FAST_EFFECTS));
        }
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_SHOWN));
    }

    void close() {
        if (getParent() == null || hiding) {
            return;
        }
        tooltip.inScene = null;
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_HIDING));
        hiding = true;
        owner.sceneProperty().removeListener(ownerLeft);
        owner.localToSceneTransformProperty().removeListener(ownerMoved);
        owner.layoutBoundsProperty().removeListener(ownerMoved);
        title.textProperty().unbind();
        text.textProperty().unbind();
        action.textProperty().unbind();
        title.visibleProperty().unbind();
        title.managedProperty().unbind();
        action.visibleProperty().unbind();
        action.managedProperty().unbind();
        caret.visibleProperty().unbind();
        if (!Motion.isAnimated(this)) {
            remove();
            return;
        }
        // stays on the layer during the exit animation, while the page below already takes the taps
        setMouseTransparent(true);
        tooltip.leaving = this;
        size.setOnFinished(event -> removeWhenStill());
        alpha.setOnFinished(event -> removeWhenStill());
        size.animateTo(Motion.isReduced(this) ? size.getValue() : ios ? 0 : COMPOSE_FROM,
                ios ? Motion.RICH_TOOLTIP_SHRINK : getSpring(Motion.Token.FAST_SPATIAL));
        alpha.animateTo(0, ios ? Motion.RICH_TOOLTIP_SHRINK : getSpring(Motion.Token.FAST_EFFECTS));
        removeWhenStill();
    }

    private void removeWhenStill() {
        if (size.getStatus() == Animation.Status.STOPPED && alpha.getStatus() == Animation.Status.STOPPED) {
            remove();
        }
    }

    private void remove() {
        size.setOnFinished(null);
        alpha.setOnFinished(null);
        size.stop();
        alpha.stop();
        if (tooltip.leaving == this) {
            tooltip.leaving = null;
        }
        root.hide(MobileRoot.Layer.TOOLTIP, this);
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_HIDDEN));
    }

    // FastSpatial for the scale and FastEffects for the opacity, like TooltipBox in Compose. The Views scheme uses the
    // springs of the standard scheme.
    private Spring getSpring(Motion.Token token) {
        var scheme = this.scheme.get();
        return token.getSpring(scheme == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : scheme, this);
    }

    void hide() {
        onClose.run();
    }

    // whether the node is part of the card, because a press on the card or the action keeps the tooltip open
    boolean contains(Node node) {
        for (; node != null; node = node.getParent()) {
            if (node == card) {
                return true;
            }
        }
        return false;
    }

    VBox getCard() {
        return card;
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
        double width = ios ? Math.max(0, getWidth() - 2 * IOS_MARGIN)
                : Math.min(Math.min(card.prefWidth(-1), card.maxWidth(-1)), getWidth());
        width = snapSizeX(width);
        double height = Math.min(snapSizeY(card.prefHeight(width)), getHeight());
        Bounds bounds = sceneToLocal(Nodes.getSceneBounds(owner));
        double gap = ios ? IOS_EDGE : GAP;
        // above only if the card stays out of the status bar, otherwise below
        var safe = Shell.findSafeArea(owner);
        double above = bounds.getMinY() - gap - height;
        boolean below = above < (safe == null ? 0 : safe.getTop());
        double x = ios ? IOS_MARGIN : Math.max(0, Math.min(bounds.getCenterX() - width / 2, getWidth() - width));
        double y = Math.max(0, Math.min(below ? bounds.getMaxY() + gap : above, getHeight() - height));
        card.resizeRelocate(snapPositionX(x), snapPositionY(y), width, height);
        // centered on the node and inside the gap, as far as the card goes
        double caretWidth = ios ? IOS_ARROW_WIDTH : CARET_WIDTH;
        double caretHeight = ios ? IOS_ARROW_HEIGHT : CARET_HEIGHT;
        double caretX = Math.max(0, Math.min(bounds.getCenterX() - x - caretWidth / 2, width - caretWidth));
        caret.resizeRelocate(snapPositionX(caretX), below ? -caretHeight : height, caretWidth, caretHeight);
        caret.setScaleY(below ? -1 : 1);
        // The card grows out of the tip of the caret, or out of the middle of the node edge if there is no caret.
        if (caret.isVisible()) {
            grown.setPivotX(caretX + caretWidth / 2);
            grown.setPivotY(below ? -caretHeight : height + caretHeight);
        } else {
            grown.setPivotX(bounds.getCenterX() - x);
            grown.setPivotY((below ? bounds.getMaxY() : bounds.getMinY()) - y);
        }
    }

    private final RichTooltip tooltip;
    private final Node owner;
    private final Runnable onClose;
    // the tooltip closes when the node leaves the scene
    private final InvalidationListener ownerLeft = obs -> hide();
    // the tooltip follows the node, like the popup in Compose and the popover of TipKit
    private final ChangeListener<Object> ownerMoved = (obs, old, now) -> requestLayout();
    private final boolean ios = MobileTheme.getPlatform().isIos();
    private final Button action = new Button();
    private final Card card = new Card(action);
    private final Label title = new Label();
    private final Label text = new Label();
    private final Region caret = new Region();
    private final Scale grown = new Scale();
    private final SpringTransition size = new SpringTransition(PRECISION, value -> {
        grown.setX(Math.max(0, value));
        grown.setY(Math.max(0, value));
    });
    private final SpringTransition alpha = new SpringTransition(PRECISION, value -> card.setOpacity(Math.max(0, Math.min(1, value))));
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    private MobileRoot root;
    private boolean hiding;

    // TooltipBox in Compose: the gap between the node and the card, measured on Android 13, and the 16 x 8 caret
    // inside the gap
    static final double GAP = 8;
    static final double CARET_WIDTH = 16;
    static final double CARET_HEIGHT = 8;
    // The popover tip of TipKit, measured on the iOS 27 simulator: 10 from the edges of the screen, and 14 from the
    // node including the 28 x 12 arrow.
    static final double IOS_MARGIN = 10;
    static final double IOS_EDGE = 14;
    static final double IOS_ARROW_WIDTH = 28;
    static final double IOS_ARROW_HEIGHT = 12;
    // Compose's TooltipBox scales its card from 0.8
    private static final double COMPOSE_FROM = 0.8;
    private static final double PRECISION = 0.002;
    private static final CssMetaData<Card, Number> ACTION_GAP = new CssMetaData<>("-mobile-action-gap",
            StyleConverter.getSizeConverter(), 0) {
        @Override
        public boolean isSettable(Card card) {
            return !card.actionGap.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(Card card) {
            return card.actionGap;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CARD_CSS_META_DATA = Css.merge(VBox.getClassCssMetaData(),
            ACTION_GAP);
    private static final CssMetaData<SceneRichTooltip, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(tooltip -> tooltip.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            SCHEME);

    // adds -mobile-action-gap as a margin above the action, so a tap in the gap stays on the card
    private static final class Card extends VBox {

        Card(Node action) {
            this.action = action;
            effectProperty().addListener((obs, old, value) -> setCache(value != null));
        }

        public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
            return CARD_CSS_META_DATA;
        }

        @Override
        public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
            return CARD_CSS_META_DATA;
        }

        private final Node action;
        private final StyleableDoubleProperty actionGap = new SimpleStyleableDoubleProperty(ACTION_GAP, this, "actionGap") {
            @Override
            protected void invalidated() {
                VBox.setMargin(action, new Insets(get(), 0, 0, 0));
            }
        };

    }

}
