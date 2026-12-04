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
 * Tip as TipKit's popover tip on iOS. On Android it is a Compose RichTooltip. {@link #show} shows it through a
 * {@link RichTooltip} card at a node and keeps TipKit's display count and invalidation. It shows while it is not
 * invalidated, the app enables its display, and it showed fewer times than its max. Its action invalidates it for good.
 * It keeps its state in the store set when it was made, without a store only in the instance. Use one instance per id
 * at a time, as two would overwrite each other's count.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class Tip implements Overlay {

    /**
     * Where tips made from now on keep their state, one string under "mobilefx.tip." plus the id, for
     * MobileFx.persistTips. Set it before the first tip.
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
     * The key of its state in the store
     */
    public final String getId() {
        return id;
    }

    /**
     * Whether {@link #show} shows it: not invalidated, display enabled, and below its max display count
     */
    public boolean isEligible() {
        return !isInvalidated() && isDisplayEnabled() && (getMaxDisplayCount() <= 0 || getDisplayCount() < getMaxDisplayCount());
    }

    /**
     * Shows the card at the node and counts a display, if it is eligible and not showing yet. A node without a scene
     * shows and counts nothing.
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
     * Whether its card shows. False once it closes, also while it leaves.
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
     * Called once its card is on its layer, before its entrance motion ends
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
     * Called once its card has gone, after its exit motion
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
     * TipKit's invalidate(reason:): hides it and never shows it again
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
     * The text of a text button below the text, null for none. A tap invalidates it, then fires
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
     * How often it shows at most, 0 for no limit as in TipKit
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
     * TipKit's parameter rule for the app to bind, by default true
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
     * How often it showed, also on earlier starts with a store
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

    // "3" or "3,invalidated". An unreadable count keeps the instance's.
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
