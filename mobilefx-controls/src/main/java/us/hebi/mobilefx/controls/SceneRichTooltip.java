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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A {@link RichTooltip} on the tooltip layer of a {@link MobileRoot}, above its menus, where only its card takes
 * taps: its title, text and action in a card with a caret ("caret", which points down at the node and is turned over below it).
 * On Android it is Compose's, centered above the node, else below, inside the root. On iOS it is TipKit's popover,
 * as wide as the root less its margins, with its arrow at the node. Not a {@link LayerEntry}, so back passes it by,
 * {@link TooltipPress} hides it.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class SceneRichTooltip extends Region {

    /**
     * @param onClose hides it for the action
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
        // hidden first, as a snackbar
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
        // fades and scales together, Compose's from 0.8, TipKit's out of the arrow's tip
        boolean moves = Motion.isOn(this);
        size.set(moves && !Motion.isReduced(this) ? (ios ? 0 : COMPOSE_FROM) : 1);
        alpha.set(moves ? 0 : 1);
        if (moves) {
            size.animateTo(ios ? Motion.RICH_TOOLTIP_GROW : spring(Motion.Token.FAST_SPATIAL), 1);
            alpha.animateTo(ios ? Motion.RICH_TOOLTIP_GROW : spring(Motion.Token.FAST_EFFECTS), 1);
        }
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_SHOWN));
    }

    void dismiss() {
        if (getParent() == null || hiding) {
            return;
        }
        Event.fireEvent(tooltip, new WindowEvent(tooltip, WindowEvent.WINDOW_HIDING));
        hiding = true;
        owner.sceneProperty().removeListener(ownerLeft);
        owner.localToSceneTransformProperty().removeListener(ownerMoved);
        owner.layoutBoundsProperty().removeListener(ownerMoved);
        tooltip.inScene = null;
        title.textProperty().unbind();
        text.textProperty().unbind();
        action.textProperty().unbind();
        title.visibleProperty().unbind();
        title.managedProperty().unbind();
        action.visibleProperty().unbind();
        action.managedProperty().unbind();
        caret.visibleProperty().unbind();
        if (!Motion.isOn(this)) {
            remove();
            return;
        }
        // in the layer until it has gone, while the page underneath takes the taps
        setMouseTransparent(true);
        tooltip.leaving = this;
        size.setOnFinished(event -> removeWhenStill());
        alpha.setOnFinished(event -> removeWhenStill());
        size.animateTo(ios ? Motion.RICH_TOOLTIP_SHRINK : spring(Motion.Token.FAST_SPATIAL),
                Motion.isReduced(this) ? size.getValue() : ios ? 0 : COMPOSE_FROM);
        alpha.animateTo(ios ? Motion.RICH_TOOLTIP_SHRINK : spring(Motion.Token.FAST_EFFECTS), 0);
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

    // Compose's TooltipBox: the scale on FastSpatial, the alpha on FastEffects, also under the Views scheme
    private Spring spring(Motion.Token token) {
        var scheme = this.scheme.get();
        return token.spring(scheme == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : scheme, this);
    }

    void hide() {
        onClose.run();
    }

    // a press on the card or its action, which keeps it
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
        Bounds bounds = sceneToLocal(owner.localToScene(owner.getLayoutBounds()));
        double gap = ios ? IOS_EDGE : GAP;
        // above only where it stays out of the status bar, else below (sampler Tips, S20 polish8)
        var safe = Shell.safeArea(owner);
        double above = bounds.getMinY() - gap - height;
        boolean below = above < (safe == null ? 0 : safe.getTop());
        double x = ios ? IOS_MARGIN : Math.max(0, Math.min(bounds.getCenterX() - width / 2, getWidth() - width));
        double y = Math.max(0, Math.min(below ? bounds.getMaxY() + gap : above, getHeight() - height));
        card.resizeRelocate(snapPositionX(x), snapPositionY(y), width, height);
        // centered on the node, in the gap, as far as the card goes
        double caretWidth = ios ? IOS_ARROW_WIDTH : CARET_WIDTH;
        double caretHeight = ios ? IOS_ARROW_HEIGHT : CARET_HEIGHT;
        double caretX = Math.max(0, Math.min(bounds.getCenterX() - x - caretWidth / 2, width - caretWidth));
        caret.resizeRelocate(snapPositionX(caretX), below ? -caretHeight : height, caretWidth, caretHeight);
        caret.setScaleY(below ? -1 : 1);
        // it grows out of the caret's tip, without one out of the middle of the node's edge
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
    // an owner that leaves the scene takes it along
    private final InvalidationListener ownerLeft = obs -> hide();
    // and it follows the node, as Compose's popup and TipKit's popover do
    private final ChangeListener<Object> ownerMoved = (obs, old, now) -> requestLayout();
    private final boolean ios = MobileTheme.getPlatform() == MobileOs.IOS;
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
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private MobileRoot root;
    private boolean hiding;

    // Compose's TooltipBox between the node and the card, measured on the S20, with its 16 x 8 caret in it
    static final double GAP = 8;
    static final double CARET_WIDTH = 16;
    static final double CARET_HEIGHT = 8;
    // TipKit's popover tip, measured on the iOS 27 simulator: 10 from the screen's edges, 14 from the anchor with its 28 x 12 arrow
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
    private static final List<CssMetaData<? extends Styleable, ?>> CARD_CSS_META_DATA;
    private static final CssMetaData<SceneRichTooltip, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(tooltip -> tooltip.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
        var cardList = new ArrayList<>(VBox.getClassCssMetaData());
        cardList.add(ACTION_GAP);
        CARD_CSS_META_DATA = Collections.unmodifiableList(cardList);
    }

    // its -mobile-action-gap above the action, so that a tap in it stays on the card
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
