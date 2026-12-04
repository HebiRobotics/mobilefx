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
 * Compose's RichTooltip on Android. iOS has no rich tooltip, so there it is TipKit's popover tip. It shows a title,
 * the tooltip's text as the body, and an optional action in a card ("rich-tooltip") with a caret at its node. Set it
 * as any tooltip. A long press under a {@link MobileRoot} shows it, or {@link #showInScene} does. It stays until a
 * tap outside or on its node, its action, Escape, its node leaving the scene, or {@link #hideInScene}. An outside tap
 * goes on to the page on Android but not on iOS. Back leaves it, as the Android popup takes no focus.
 * {@link #isShowing()} and {@link #show(Node, double, double)} are the stock tooltip window's. The card uses none of
 * Tooltip's graphic, wrapText, or sizes.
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
     * Shows it above the node on the root's tooltip layer, in place of a tooltip that shows. Tooltip's show methods
     * open its window, which a root does not use. A node without a scene, such as one of a page that has left its
     * shell, shows nothing.
     *
     * @throws IllegalStateException in a scene without a {@link MobileRoot} above the node, or in a scene that
     *                               {@link MobileTheme#install} does not follow yet
     */
    public void showInScene(Node owner) {
        TooltipPress.show(this, owner);
    }

    /**
     * Hides it where {@link #showInScene} or a long press showed it
     */
    public void hideInScene() {
        if (inScene != null) {
            inScene.hide();
        }
    }

    /**
     * Hides the stock tooltip window and the card
     */
    @Override
    public void hide() {
        super.hide();
        hideInScene();
    }

    /**
     * The headline above the text, null for none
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
     * The text of a text button below the text, null for none. A tap hides it, then fires {@link #onActionProperty()}.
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
     * Compose's caret at the node, by default false. iOS always has its arrow.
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
    // the card while it shows
    SceneRichTooltip inScene;
    // the card in its hide motion
    SceneRichTooltip leaving;

}
