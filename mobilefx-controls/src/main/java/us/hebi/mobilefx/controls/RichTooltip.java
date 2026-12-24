package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Tooltip that shows a title, a text, and an optional action in a card ("rich-tooltip"). It can be set like any other
 * tooltip. A long press below a {@link MobileRoot} opens the card, and so does {@link #showInScene}. The card stays
 * open until one of the following happens:
 * <ul>
 * <li>A tap outside or on the node. On Android an outside tap also reaches the page, but not on iOS.</li>
 * <li>A tap on the action</li>
 * <li>Escape is pressed</li>
 * <li>The node leaves the scene</li>
 * <li>The app calls {@link #hideInScene}</li>
 * </ul>
 * Back does not close the card, because the popup on Android does not take the focus.
 * <p>
 * {@link #isShowing()} and {@link #show(Node, double, double)} still refer to the window of the stock tooltip. The card
 * ignores the graphic, wrapText, and the sizes of Tooltip.
 * <p>
 * Similar to RichTooltip in Compose. iOS has no rich tooltip, so there it looks like the popover tip of TipKit.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class RichTooltip extends Tooltip {

    public RichTooltip() {
    }

    public RichTooltip(String title, String text) {
        super(text);
        setTitle(title);
    }

    /**
     * Shows the card above the node, or below it if there is not enough room. It replaces a tooltip that is already
     * open. The show methods of Tooltip open a window instead, which is not used below a root. Nothing is shown if the
     * node has been removed in the meantime, e.g., because the page was closed.
     *
     * @throws IllegalStateException if the node is in a scene without a {@link MobileRoot}, or if
     *                               {@link MobileTheme#install} has not styled the scene yet
     */
    public void showInScene(Node owner) {
        TooltipPress.show(this, owner);
    }

    /**
     * Hides the card that {@link #showInScene} or a long press opened
     */
    public void hideInScene() {
        if (inScene != null) {
            inScene.hide();
        }
    }

    /**
     * Hides the card and the window of the stock tooltip
     */
    @Override
    public void hide() {
        super.hide();
        hideInScene();
    }

    /**
     * The title above the text, null for none
     */
    public final StringProperty titleProperty() {
        return title;
    }

    public final String getTitle() {
        return title.get();
    }

    public final void setTitle(String value) {
        title.set(value);
    }

    /**
     * The text of the button below the text, null for none. A tap on the button hides the card and then calls
     * {@link #onActionProperty()}.
     */
    public final StringProperty actionTextProperty() {
        return actionText;
    }

    public final String getActionText() {
        return actionText.get();
    }

    public final void setActionText(String value) {
        actionText.set(value);
    }

    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    /**
     * Whether the card has a caret that points at the node on Android, like in Compose. The default is false. On iOS
     * the card always has an arrow.
     */
    public final BooleanProperty caretVisibleProperty() {
        return caretVisible;
    }

    public final boolean isCaretVisible() {
        return caretVisible.get();
    }

    public final void setCaretVisible(boolean value) {
        caretVisible.set(value);
    }

    private final StringProperty title = new SimpleStringProperty(this, "title");
    private final StringProperty actionText = new SimpleStringProperty(this, "actionText");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction");
    private final BooleanProperty caretVisible = new SimpleBooleanProperty(this, "caretVisible");
    // the card while it is open
    SceneRichTooltip inScene;
    // the card during the exit animation
    SceneRichTooltip leaving;

}
