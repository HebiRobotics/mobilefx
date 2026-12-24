package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.stage.WindowEvent;

import java.util.function.BiConsumer;
import java.util.function.BinaryOperator;

/**
 * Tip for a feature of the app that shows in a card at a node. The card is a {@link RichTooltip}. {@link #show} only
 * opens it if all of the following are true:
 * <ul>
 * <li>The tip has not been invalidated.</li>
 * <li>It is enabled ({@link #displayEnabledProperty()}), which is the default.</li>
 * <li>It was shown fewer times than {@link #maxDisplayCountProperty()}, if there is a limit.</li>
 * </ul>
 * A tap on the action invalidates the tip, so it never shows again.
 * <p>
 * The display count and the invalidation are kept in the store that was set when the tip was created (see
 * {@link #setStore}). Without a store they are only kept in the instance. Use one instance per id at a time, because
 * two instances would overwrite the count of each other.
 * <p>
 * Similar to a popover tip in TipKit. On Android it looks like a RichTooltip in Compose.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class Tip implements Overlay {

    /**
     * Sets where new tips keep their state. Each tip uses one string with the key "mobilefx.tip." plus the id. Set it
     * before the first tip is created. MobileFx.persistTips does this and saves the tips in MobileSettings.
     */
    public static void setStore(BinaryOperator<String> load, BiConsumer<String, String> save) {
        Tip.load = load;
        Tip.save = save;
    }

    public Tip(String id) {
        this.id = id;
        tooltip.titleProperty().bind(title);
        tooltip.textProperty().bind(text);
        tooltip.actionTextProperty().bind(actionText);
        tooltip.setOnAction(event -> {
            invalidate();
            if (getOnAction() != null) {
                getOnAction().handle(event);
            }
        });
        tooltip.addEventHandler(WindowEvent.WINDOW_SHOWN, event -> overlayState.update());
        tooltip.addEventHandler(WindowEvent.WINDOW_HIDING, event -> overlayState.update());
        tooltip.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> overlayState.fireHidden());
        if (load != null) {
            restore(load.apply(KEY_PREFIX + id, null));
        }
    }

    /**
     * The id that is part of the key in the store
     */
    public final String getId() {
        return id;
    }

    /**
     * Whether {@link #show} opens the card. The tip must not be invalidated, the display has to be enabled, and the
     * display count has to be below the maximum, if there is one.
     */
    public boolean isEligible() {
        return !isInvalidated() && isDisplayEnabled() && (getMaxDisplayCount() <= 0 || getDisplayCount() < getMaxDisplayCount());
    }

    /**
     * Shows the card at the node and increases the display count. Nothing happens if the tip is not eligible or already
     * open, or if the node has been removed in the meantime.
     */
    public void show(Node owner) {
        if (isShowing() || !isEligible()) {
            return;
        }
        if (!TooltipPress.show(tooltip, owner)) {
            return;
        }
        displayCount.set(getDisplayCount() + 1);
        store();
    }

    @Override
    public void hide() {
        tooltip.hideInScene();
    }

    /**
     * Whether the tip is open. The value turns false as soon as the tip starts to close, even if the animation is still
     * running.
     */
    @Override
    public boolean isShowing() {
        return tooltip.inScene != null;
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    /**
     * Called once the tip is open, before the entrance animation ends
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
     * Called once the tip is gone, after the exit animation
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

    /**
     * Hides the tip and never shows it again. Similar to invalidate(reason:) in TipKit.
     */
    public void invalidate() {
        hide();
        invalidated.set(true);
        store();
    }

    public final StringProperty titleProperty() {
        return title;
    }

    public final String getTitle() {
        return title.get();
    }

    public final void setTitle(String value) {
        title.set(value);
    }

    public final StringProperty textProperty() {
        return text;
    }

    public final String getText() {
        return text.get();
    }

    public final void setText(String value) {
        text.set(value);
    }

    /**
     * The text of the button below the text, null for none. A tap on the button invalidates the tip and then calls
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
     * How often the tip can be shown. The default is 0, which means no limit like in TipKit.
     */
    public final IntegerProperty maxDisplayCountProperty() {
        return maxDisplayCount;
    }

    public final int getMaxDisplayCount() {
        return maxDisplayCount.get();
    }

    public final void setMaxDisplayCount(int value) {
        maxDisplayCount.set(value);
    }

    /**
     * Whether the app allows the tip to show, which can be bound to a condition. The default is true. Similar to a
     * parameter rule in TipKit.
     */
    public final BooleanProperty displayEnabledProperty() {
        return displayEnabled;
    }

    public final boolean isDisplayEnabled() {
        return displayEnabled.get();
    }

    public final void setDisplayEnabled(boolean value) {
        displayEnabled.set(value);
    }

    /**
     * How often the tip was shown. With a store this includes earlier starts of the app.
     */
    public final ReadOnlyIntegerProperty displayCountProperty() {
        return displayCount.getReadOnlyProperty();
    }

    public final int getDisplayCount() {
        return displayCount.get();
    }

    public final ReadOnlyBooleanProperty invalidatedProperty() {
        return invalidated.getReadOnlyProperty();
    }

    public final boolean isInvalidated() {
        return invalidated.get();
    }

    // "3" or "3,invalidated". The instance keeps its count if the saved one is not readable.
    private void restore(String saved) {
        if (saved == null) {
            return;
        }
        String[] parts = saved.split(",");
        try {
            displayCount.set(Integer.parseInt(parts[0]));
        } catch (NumberFormatException unreadable) {
            return;
        }
        invalidated.set(parts.length > 1 && parts[1].equals("invalidated"));
    }

    private void store() {
        if (saveTo != null) {
            saveTo.accept(KEY_PREFIX + id, getDisplayCount() + (isInvalidated() ? ",invalidated" : ""));
        }
    }

    private final String id;
    private final StringProperty title = new SimpleStringProperty(this, "title");
    private final StringProperty text = new SimpleStringProperty(this, "text");
    private final StringProperty actionText = new SimpleStringProperty(this, "actionText");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction");
    private final IntegerProperty maxDisplayCount = new SimpleIntegerProperty(this, "maxDisplayCount");
    private final BooleanProperty displayEnabled = new SimpleBooleanProperty(this, "displayEnabled", true);
    private final ReadOnlyIntegerWrapper displayCount = new ReadOnlyIntegerWrapper(this, "displayCount");
    private final ReadOnlyBooleanWrapper invalidated = new ReadOnlyBooleanWrapper(this, "invalidated");
    private final RichTooltip tooltip = new RichTooltip();
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private final BiConsumer<String, String> saveTo = save;

    static final String KEY_PREFIX = "mobilefx.tip.";
    private static BinaryOperator<String> load;
    private static BiConsumer<String, String> save;

}
