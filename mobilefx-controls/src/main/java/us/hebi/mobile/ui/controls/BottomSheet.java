package us.hebi.mobile.ui.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;

/**
 * BottomSheet as UISheetPresentationController's sheet and Material 3's modal bottom sheet: a sheet that slides
 * over the bottom of the screen, shown by {@link #show}. Holds grouped
 * actions (the selection's action sheet), a message with buttons (a confirmation) or a list that
 * scrolls below a fixed top (Add robot). It rests at its {@link #detents(Detent...)}, the whole sheet by default.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class BottomSheet extends VBox {

    /**
     * A height where the sheet rests, UISheetPresentationController's detents and the anchors of Compose's
     * ModalBottomSheet
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Detent {
        /**
         * Part of the sheet: about half the screen on iOS (UIKit's medium()), with Compose's motion schemes half the
         * sheet and at most half the screen (PartiallyExpanded), with the Views scheme BottomSheetBehavior's peek
         * height. None where that shows the whole sheet.
         */
        MEDIUM,
        /**
         * The whole sheet, as tall as its content up to most of the screen (Compose's Expanded)
         */
        LARGE
    }

    public BottomSheet() {
        getStyleClass().add("bottom-sheet");
        getProperties().put(SheetContent.class, new SheetContent() {
            @Override
            public void shownChanged() {
                updateShowing();
            }

            @Override
            public void removed() {
                hidden();
            }
        });
        var grab = new Region() {
            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                if (attribute == AccessibleAttribute.VALUE_STRING && MobileTheme.getPlatform() == MobileOs.IOS) {
                    return Strings.get(getSelectedDetent() == Detent.MEDIUM ? "sheet.half.ios" : "sheet.full.ios");
                }
                return super.queryAccessibleAttribute(attribute, parameters);
            }

            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                var sheet = action == AccessibleAction.FIRE ? ModalSheet.of(this) : null;
                if (sheet != null) {
                    sheet.grabbed();
                } else {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        grab.getStyleClass().add("grab");
        // a screen reader cannot drag the sheet, so the handle expands it below its largest detent and closes it there,
        // as the drag handle of Compose's ModalBottomSheet. On iOS it reads as UIKit's grabber with its detent.
        grab.setAccessibleRole(AccessibleRole.BUTTON);
        grab.accessibleTextProperty().bind(Bindings.createStringBinding(
                () -> Strings.get(MobileTheme.getPlatform() == MobileOs.IOS ? "sheet.grabber.ios"
                        : getSelectedDetent() != null && getSelectedDetent() != largestDetent() ? "sheet.expand.android" : "sheet.close.android"),
                selectedDetent, detents, MobileTheme.platformProperty()));
        selectedDetent.addListener(obs -> grab.notifyAccessibleAttributeChanged(AccessibleAttribute.VALUE_STRING));
        titleLabel.getStyleClass().addAll("title", TextRole.TITLE.getStyleClass());
        titleLabel.setWrapText(true);
        getChildren().addAll(new StackPane(grab), titleLabel);
    }

    public BottomSheet(String title) {
        this();
        setTitle(title);
    }

    public final StringProperty titleProperty() {
        return titleLabel.textProperty();
    }

    public final String getTitle() {
        return titleLabel.getText();
    }

    public final void setTitle(String value) {
        titleLabel.setText(value);
    }

    public BottomSheet section(String name) {
        var label = new Label(name);
        label.getStyleClass().addAll("section", TextRole.SECTION.getStyleClass());
        getChildren().add(label);
        return this;
    }

    public BottomSheet action(Icon icon, String text, String hint, Runnable action, ActionStyle... styles) {
        var row = new HBox(icon.create()) {
            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                if (attribute == AccessibleAttribute.SELECTED) {
                    return getPseudoClassStates().contains(SELECTED);
                }
                return super.queryAccessibleAttribute(attribute, parameters);
            }

            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                if (!Gestures.fire(this, action)) {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        row.getStyleClass().add("action");
        row.setAccessibleRole(AccessibleRole.BUTTON);
        row.setAccessibleText(text);
        row.setAccessibleHelp(hint);
        var label = new Label(text);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        row.getChildren().add(label);
        if (hint != null) {
            var hintLabel = new Label(hint);
            hintLabel.getStyleClass().addAll("hint", TextRole.SECONDARY.getStyleClass());
            row.getChildren().add(hintLabel);
        }
        Gestures.install(row).onTap(action);
        for (ActionStyle style : styles) {
            switch (style) {
                case DESTRUCTIVE -> row.getStyleClass().add("destructive");
                case DISABLED -> row.setDisable(true);
            }
        }
        getChildren().add(row);
        lastAction = row;
        return this;
    }

    /**
     * One of several values to pick from, the current one checked
     */
    public BottomSheet choice(String text, boolean selected, Runnable action) {
        action(Icons.CHECK, text, null, action);
        lastAction.getStyleClass().add("choice");
        lastAction.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        lastAction.pseudoClassStateChanged(SELECTED, selected);
        return this;
    }

    public BottomSheet message(String text) {
        var label = new Label(text);
        label.getStyleClass().add("message");
        label.setWrapText(true);
        getChildren().add(label);
        return this;
    }

    public BottomSheet buttons(Node... buttons) {
        var row = new HBox(buttons);
        row.getStyleClass().add("buttons");
        for (Node button : buttons) {
            HBox.setHgrow(button, Priority.ALWAYS);
            if (button instanceof Region region) {
                region.setMaxWidth(Double.MAX_VALUE);
            }
        }
        getChildren().add(row);
        return this;
    }

    /**
     * A list below what came before, which stays put while the list scrolls. The list fills the rest
     * of the sheet, and a drag down at its top drags the sheet.
     */
    public BottomSheet scrollArea(ScrollPane scroll) {
        scroll.getStyleClass().add("sheet-list");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().add(scroll);
        scrollArea = scroll;
        return this;
    }

    /**
     * The heights where the sheet rests, as UISheetPresentationController's detents. A drag moves it between them and
     * one up from below the largest expands it before its content scrolls. {@link Detent#LARGE} alone by default.
     */
    public BottomSheet detents(Detent... detents) {
        if (detents.length == 0) {
            throw new IllegalArgumentException("A sheet rests at one detent at least");
        }
        this.detents.setAll(EnumSet.copyOf(Arrays.asList(detents)));
        return this;
    }

    /**
     * The detents in ascending order, as {@link #detents(Detent...)} sets them. Empty rests at {@link Detent#LARGE}.
     */
    public final ObservableList<Detent> getDetents() {
        return detents;
    }

    /**
     * The detent it rests at, which a drag changes, and a new one moves it there while it shows. Null, the default,
     * opens it at its smallest, and it goes back to null when the sheet closes, as Compose's show() opens its sheet at
     * the partially expanded state each time. One set before the sheet shows opens it there.
     */
    public final ObjectProperty<Detent> selectedDetentProperty() {
        return selectedDetent;
    }

    public final Detent getSelectedDetent() {
        return selectedDetent.get();
    }

    public final void setSelectedDetent(Detent value) {
        selectedDetent.set(value);
    }

    /**
     * Shows it over the {@link MobileRoot} above the node, through the shell above it where there is one, on top of
     * a sheet that shows there. Without a root above the node it throws.
     */
    public void show(Node from) {
        Shell.showSheet(from, this, null);
    }

    public void hide() {
        var sheet = ModalSheet.of(this);
        if (sheet != null) {
            sheet.hide();
        }
    }

    /**
     * False once it closes, also while it leaves
     */
    public final boolean isShowing() {
        var sheet = ModalSheet.of(this);
        return sheet != null && sheet.isShowing();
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
    }

    private void hidden() {
        if (getOnHidden() != null) {
            getOnHidden().handle(new ActionEvent(this, null));
        }
    }

    Detent largestDetent() {
        return getDetents().isEmpty() ? Detent.LARGE : Collections.max(getDetents());
    }

    ScrollPane getScrollArea() {
        return scrollArea;
    }

    private final Label titleLabel = new Label();
    private final ObservableList<Detent> detents = FXCollections.observableArrayList(Detent.LARGE);
    private final ObjectProperty<Detent> selectedDetent = new SimpleObjectProperty<>(this, "selectedDetent");
    private final ReadOnlyBooleanWrapper showing = new ReadOnlyBooleanWrapper(this, "showing");
    private final ObjectProperty<EventHandler<ActionEvent>> onHidden = new SimpleObjectProperty<>(this, "onHidden");
    private Node lastAction;
    private ScrollPane scrollArea;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}
