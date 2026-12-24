package us.hebi.mobilefx.controls;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.ToDoubleFunction;

/**
 * Shows actions, choices, a message, or other content on top of the current page. The sheet slides up from the bottom
 * of the screen and can be dismissed by dragging it down, by tapping on the dimmed background (scrim), or by navigating
 * back.
 * <p>
 * The sheet is as tall as the content by default, and {@link #setDetents(Detent...)} sets other heights where the sheet
 * can rest.
 * <p>
 * On an iPad the sheet is a card in the middle of the window or just above the bottom, 580 px wide with
 * {@link Sizing#FORM} and 936 px wide with {@link Sizing#PAGE}.
 * <p>
 * {@link Page#setBottomSheet} docks a sheet at the bottom of a page instead. A docked sheet has no scrim and can't be
 * dismissed.
 * <p>
 * Similar to UISheetPresentationController in UIKit and to the modal bottom sheet in Compose. A docked sheet is similar
 * to BottomSheetScaffold in Compose.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class BottomSheet extends VBox implements Overlay {

    /**
     * A height where the sheet can rest. Users can drag the sheet from one detent to another. The sheet sorts the
     * detents by the actual height on the screen, so the order does not matter.
     * <p>
     * The name comes from UIKit. Compose calls them anchors.
     */
    public static final class Detent {

        /**
         * Shows a part of the sheet. The height depends on the platform:
         * <ul>
         * <li>iOS: about half of the screen, like medium() in UIKit</li>
         * <li>Android: half of the sheet, but at most half of the screen, like PartiallyExpanded in Compose</li>
         * <li>Android with {@link MobileTheme.AndroidMotion#VIEWS}: the default peek height of BottomSheetBehavior</li>
         * </ul>
         * A sheet that is shorter than this height is always shown completely.
         */
        public static final Detent MEDIUM = new Detent("MEDIUM", Double.NaN);

        /**
         * Shows the whole sheet. On an iPhone the sheet always reaches up to the status bar, like large() in UIKit. On
         * Android the sheet is only as tall as the content, so this is the same as {@link #CONTENT}.
         * <p>
         * On an iPad a sheet with only this detent is a card in the middle with the full height of the {@link Sizing}. A
         * sheet with several detents, or one that is as wide as the window, reaches up to 32 px below the top of the
         * window.
         */
        public static final Detent LARGE = new Detent("LARGE", Double.NaN);

        /**
         * Shows the sheet as tall as the content. Similar to Expanded in Compose and to a custom detent in UIKit that
         * returns the height of the content.
         */
        public static final Detent CONTENT = new Detent("CONTENT", Double.NaN);

        /**
         * Creates a detent with a fixed height in pixels. A sheet that is shorter than this height is shown completely.
         * <p>
         * On an iPhone the sheet floats as a card above the bottom of the screen, so the top is higher than the given
         * height, e.g., at 328.4 pt for a height of 300 pt. This matches UIKit, but only this height was measured.
         * <p>
         * Similar to Detent.custom in UIKit and to the peek height of BottomSheetScaffold in Compose.
         */
        public static Detent height(double pixels) {
            if (!(pixels > 0) || Double.isInfinite(pixels)) {
                throw new IllegalArgumentException("A detent's height is positive and finite: " + pixels);
            }
            return new Detent(null, pixels);
        }

        private Detent(String name, double height) {
            this.name = name;
            this.height = height;
        }

        /**
         * [px] the height given to {@link #height(double)}, NaN for {@link #MEDIUM}, {@link #LARGE}, and
         * {@link #CONTENT}
         */
        public double getHeight() {
            return height;
        }

        @Override
        public boolean equals(Object obj) {
            return this == obj || obj instanceof Detent other && name == null && other.name == null && height == other.height;
        }

        @Override
        public int hashCode() {
            return name != null ? name.hashCode() : Double.hashCode(height);
        }

        @Override
        public String toString() {
            return name != null ? name : "height(" + height + ")";
        }

        /**
         * Sorts by the actual height on the screen, the smallest first. Detents of the same height are sorted as fixed
         * height, MEDIUM, CONTENT, and LARGE.
         */
        static Comparator<Detent> createHeightComparator(ToDoubleFunction<Detent> resolved) {
            return Comparator.comparingDouble(resolved).thenComparingInt(Detent::getRank).thenComparingDouble(Detent::getHeight);
        }

        private int getRank() {
            return this == LARGE ? 3 : this == CONTENT ? 2 : this == MEDIUM ? 1 : 0;
        }

        private final String name;
        private final double height;

    }

    /**
     * The size of the sheet on an iPad. Similar to presentationSizing in SwiftUI.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Sizing {
        /**
         * Shows a card that is 580 px wide, for a short list or a question. In the middle of the window the card is up
         * to 660 px high. Similar to the form sheet in UIKit.
         */
        FORM,
        /**
         * Shows a card that is 936 px wide. In the middle of the window the card is up to 770 px high. Similar to the
         * page sheet in UIKit.
         * <p>
         * In a window narrower than 1000 px the sheet is as wide as the window. If {@link Detent#CONTENT} is the only
         * detent, it stays a card with a margin of 32 px on each side.
         */
        PAGE
    }

    public BottomSheet() {
        getStyleClass().add("bottom-sheet");
        getProperties().put(SheetContentListener.class, new SheetContentListener() {
            @Override
            public void onShownChanged() {
                overlayState.update();
            }

            @Override
            public void onRemoved() {
                overlayState.fireHidden();
            }

            @Override
            public void onDismissed() {
                overlayState.markDismissed();
            }

            @Override
            public void onHandedOver() {
                overlayState.runAfterHidden();
            }
        });
        var grab = new Region() {
            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                if (attribute == AccessibleAttribute.VALUE_STRING && MobileTheme.getPlatform().isIos()) {
                    var detent = getSelectedDetent();
                    boolean part = detent == Detent.MEDIUM || detent != null && detent != Detent.LARGE && !detent.equals(getLargestDetent());
                    return Messages.get(part ? "sheet.half.ios" : "sheet.full.ios");
                }
                return super.queryAccessibleAttribute(attribute, parameters);
            }

            @Override
            public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                var sheet = action == AccessibleAction.FIRE ? ModalSheet.of(this) : null;
                if (sheet != null) {
                    sheet.fireDragHandle();
                } else {
                    super.executeAccessibleAction(action, parameters);
                }
            }
        };
        grab.getStyleClass().add("grab");
        // Screen readers can't drag the sheet, so the handle works like a button. The button expands the sheet to the
        // largest detent. At the largest detent, the button closes the sheet, or moves a docked sheet back to the
        // smallest detent. This matches the drag handle in Compose. On iOS the handle is announced as "Sheet grabber"
        // with the current detent, like in UIKit.
        grab.setAccessibleRole(AccessibleRole.BUTTON);
        grab.accessibleTextProperty().bind(Bindings.createStringBinding(
                () -> Messages.get(MobileTheme.getPlatform().isIos() ? "sheet.grabber.ios"
                        : getSelectedDetent() != null && !getSelectedDetent().equals(getLargestDetent()) ? "sheet.expand.android" : "sheet.close.android"),
                selectedDetent, detents, MobileTheme.platformProperty()));
        selectedDetent.addListener(obs -> grab.notifyAccessibleAttributeChanged(AccessibleAttribute.VALUE_STRING));
        titleLabel.getStyleClass().addAll("title", TextRole.TITLE_LARGE.getStyleClass());
        titleLabel.setWrapText(true);
        handle.getStyleClass().add("handle");
        handle.setAlignment(Pos.CENTER);
        handle.getChildren().add(grab);
        getChildren().addAll(handle.place, titleLabel);
        footer.getStyleClass().add("footer");
        footer.setManaged(false);
        footer.setVisible(false);
        // the footer background that rounds the bottom of an iPhone card also reaches above the footer, so it gets
        // clipped
        var clip = new Rectangle();
        clip.widthProperty().bind(footer.widthProperty());
        clip.heightProperty().bind(footer.heightProperty());
        footer.setClip(clip);
        // the handle and the footer can be outside of the sheet (see PinnedRow), so they do not inherit the disabled
        // state
        handle.disableProperty().bind(disableProperty());
        footer.disableProperty().bind(disableProperty());
        placeRows();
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

    /**
     * Shows a close button at the trailing end of the title row and sets the action that it runs. A tap closes the sheet
     * and runs the action once the sheet is gone. A docked sheet stays open, so the action runs immediately. Calling this
     * again replaces the action.
     * <p>
     * Similar to the circular X of an iOS sheet and to the close icon button in Material.
     */
    public BottomSheet setCloseAction(Runnable action) {
        Objects.requireNonNull(action, "action");
        if (closeButton == null) {
            closeButton = new IconButton();
            closeButton.setIcon(Icons.CLOSE);
            closeButton.accessibleTextProperty().bind(Bindings.createStringBinding(
                    () -> MobileTheme.getPlatform().isIos() ? null : Messages.get("sheet.close.android"),
                    MobileTheme.platformProperty()));
            getOrCreateHeader().getChildren().add(closeButton);
            placeClose();
        }
        closeButton.setOnAction(event -> overlayState.hideThen(ModalSheet.of(this), action));
        return this;
    }

    /**
     * Sets the action at the trailing end of the title row. The {@link #setCloseAction} button then moves to the leading
     * end, as it does on both platforms. Calling this again replaces the action.
     * <p>
     * Similar to Done in the navigation bar of an iOS sheet and to Save in the top app bar of a full-screen dialog in
     * Material.
     */
    public BottomSheet setHeaderAction(Node node) {
        Objects.requireNonNull(node, "node");
        var row = getOrCreateHeader().getChildren();
        row.remove(headerAction);
        row.add(node);
        headerAction = node;
        placeClose();
        return this;
    }

    private HBox getOrCreateHeader() {
        if (header == null) {
            titleLabel.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(titleLabel, Priority.ALWAYS);
            int index = getChildren().indexOf(titleLabel);
            header = new HBox(titleLabel);
            header.getStyleClass().add("header");
            getChildren().add(index, header);
        }
        return header;
    }

    // leading beside an action, else trailing
    private void placeClose() {
        if (closeButton != null && headerAction != null && header.getChildren().getFirst() != closeButton) {
            header.getChildren().remove(closeButton);
            header.getChildren().addFirst(closeButton);
            header.getStyleClass().add(LEADING_CLOSE);
        }
    }

    public BottomSheet addSection(String name) {
        var label = new Label(name);
        label.getStyleClass().addAll("section", TextRole.TITLE_SMALL.getStyleClass());
        append(label);
        return this;
    }

    /**
     * Adds a row with an icon and a text. A tap closes the sheet and runs the action once the sheet is gone. A docked
     * sheet stays open, so the action runs immediately.
     */
    public BottomSheet addAction(Icon icon, String text, Runnable action, ActionStyle... styles) {
        return addAction(icon, text, null, action, styles);
    }

    /**
     * @param hint a second text at the trailing end of the row, which screen readers read as the help
     */
    public BottomSheet addAction(Icon icon, String text, String hint, Runnable action, ActionStyle... styles) {
        Objects.requireNonNull(action, "action");
        return addRow(icon, text, hint, () -> overlayState.hideThen(ModalSheet.of(this), action), styles);
    }

    private BottomSheet addRow(Icon icon, String text, String hint, Runnable tap, ActionStyle... styles) {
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
            hintLabel.getStyleClass().addAll("hint", TextRole.SUBHEADLINE.getStyleClass());
            label.setMinWidth(Region.USE_PREF_SIZE);
            hintLabel.setMinWidth(0);
            row.getChildren().add(hintLabel);
        }
        Gestures.install(row).onTap(tap);
        for (ActionStyle style : styles) {
            switch (style) {
                case DESTRUCTIVE -> row.getStyleClass().add("destructive");
                case DISABLED -> row.setDisable(true);
            }
        }
        append(row);
        lastAction = row;
        return this;
    }

    /**
     * Adds a row for one of several values. A check mark shows the selected value. A tap moves the check mark to the
     * tapped row, closes the sheet, and runs the action once the sheet is gone.
     */
    public BottomSheet addChoice(String text, boolean selected, Runnable action) {
        return addChoice(text, null, selected, action);
    }

    public BottomSheet addChoice(String text, String hint, boolean selected, Runnable action) {
        Objects.requireNonNull(action, "action");
        var row = new Node[1];
        addRow(Icons.CHECK, text, hint, () -> {
            for (Node child : getChildren()) {
                if (child.getStyleClass().contains(CHOICE)) {
                    child.pseudoClassStateChanged(SELECTED, child == row[0]);
                    child.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
                }
            }
            overlayState.hideThen(ModalSheet.of(this), action);
        });
        row[0] = lastAction;
        lastAction.getStyleClass().add(CHOICE);
        lastAction.setAccessibleRole(AccessibleRole.RADIO_BUTTON);
        lastAction.pseudoClassStateChanged(SELECTED, selected);
        return this;
    }

    public BottomSheet addMessage(String text) {
        var label = new Label(text);
        label.getStyleClass().add("message");
        label.setWrapText(true);
        append(label);
        return this;
    }

    public BottomSheet addButtons(Node... buttons) {
        append(createButtonRow("buttons", buttons));
        return this;
    }

    /**
     * Sets the main buttons at the bottom of the sheet. Calling this again replaces the buttons. The buttons stay above
     * the safe area and the keyboard while the content scrolls behind them. Screen readers read the buttons last.
     * <p>
     * On iOS the content fades out behind the buttons, like the scroll edge effect in UIKit. On Android there is no
     * divider line, like in Material sheets.
     */
    public BottomSheet setFooter(Node... buttons) {
        setButtons(footer, buttons);
        footer.setManaged(true);
        footer.setVisible(true);
        if (!getChildren().contains(footer.place)) {
            getChildren().add(footer.place);
        }
        return this;
    }

    private static HBox createButtonRow(String styleClass, Node... buttons) {
        var row = new HBox();
        row.getStyleClass().add(styleClass);
        setButtons(row, buttons);
        return row;
    }

    private static void setButtons(HBox row, Node... buttons) {
        row.getChildren().setAll(buttons);
        for (Node button : buttons) {
            HBox.setHgrow(button, Priority.ALWAYS);
            if (button instanceof Region region) {
                region.setMaxWidth(Double.MAX_VALUE);
            }
        }
    }

    // before the footer, which stays last
    private void append(Node node) {
        int last = getChildren().indexOf(footer.place);
        getChildren().add(last < 0 ? getChildren().size() : last, node);
    }

    /**
     * Adds a node below the previous content. The node spans the full width without the inset of the rows, and scrolls
     * with the sheet.
     * <p>
     * Similar to the content of a SwiftUI sheet and of ModalBottomSheet in Compose.
     */
    public BottomSheet add(Node node) {
        append(Objects.requireNonNull(node, "node"));
        return this;
    }

    /**
     * Adds a scrolling list that fills the remaining height of the sheet. Content that was added before the list stays
     * in place. Dragging down at the top of the list moves the sheet.
     */
    public BottomSheet addScrollArea(Node content) {
        var scroll = new ScrollPane(Objects.requireNonNull(content, "content")) {
            // The sheet measures a node without a content bias at no particular width, so a wrapped line would count as
            // a single line and the sheet would be too short for the list.
            @Override
            public Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }
        };
        scroll.getStyleClass().add("sheet-list");
        Skins.setVerticalOnly(scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        append(scroll);
        scrollArea = scroll;
        return this;
    }

    /**
     * Sets the heights where the sheet can rest. Users can drag the sheet from one detent to another. Dragging up
     * expands the sheet to the largest detent before the content scrolls. The default is only {@link Detent#CONTENT}.
     * <p>
     * Similar to the detents of UISheetPresentationController in UIKit.
     */
    public BottomSheet setDetents(Detent... detents) {
        if (detents.length == 0) {
            throw new IllegalArgumentException("A sheet rests at one detent at least");
        }
        this.detents.setAll(new LinkedHashSet<>(List.of(detents)));
        return this;
    }

    /**
     * The heights where the sheet can rest. {@link #setDetents(Detent...)} sets them without duplicates. The sheet sorts
     * them by the actual height on the screen. If the list is empty, the sheet rests at {@link Detent#CONTENT}.
     */
    public final ObservableList<Detent> getDetents() {
        return detents;
    }

    /**
     * The detent where the sheet currently rests. The value changes when users drag the sheet, and setting a value
     * moves an open sheet to that detent.
     * <p>
     * The default is null, which opens the sheet at the smallest detent. To open the sheet at a different detent, set
     * the value before calling {@link #show}. The value is reset to null whenever the sheet closes. This matches
     * Compose, where a sheet always opens partially expanded.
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
     * The size of the sheet on an iPad. The default is {@link Sizing#FORM}. This has no effect on Android, for docked
     * sheets, and in windows that are narrower than 600 px or lower than 480 px.
     */
    public final ObjectProperty<Sizing> sizingProperty() {
        return sizing;
    }

    public final Sizing getSizing() {
        return sizing.get();
    }

    public final void setSizing(Sizing value) {
        sizing.set(value);
    }

    /**
     * Shows the sheet on the {@link MobileRoot} that contains the node. The sheet goes on top of any sheets that are
     * already open. If the node is inside a {@link Shell}, {@link Shell#hideSheets()} also closes the sheet.
     * <p>
     * Nothing is shown if the node has been removed in the meantime, e.g., because the page was closed. A node in a
     * scene without a MobileRoot throws an IllegalStateException.
     */
    public void show(Node from) {
        Shell.showSheet(from, this, null);
    }

    /**
     * Closes the sheet. A sheet that is docked on a page stays open.
     */
    @Override
    public void hide() {
        var sheet = ModalSheet.of(this);
        if (sheet != null) {
            sheet.hide();
        }
    }

    /**
     * Closes the sheet and runs the action once the sheet is gone. This is useful for custom buttons in the sheet,
     * e.g., a button that opens another page.
     * <p>
     * The action runs immediately if animations are off, if the sheet is docked on a page, or if the sheet is not open
     * or already closing.
     */
    public void hide(Runnable then) {
        Objects.requireNonNull(then, "then");
        overlayState.hideThen(ModalSheet.of(this), then);
    }

    /**
     * Whether the sheet is open. The value turns false as soon as the sheet starts to close, even if the animation is
     * still running. A docked sheet counts as open.
     */
    @Override
    public final boolean isShowing() {
        var sheet = ModalSheet.of(this);
        return sheet != null && sheet.isShowing();
    }

    /**
     * Follows {@link #isShowing()}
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
     * Called when the user closes the sheet by dragging it down, by tapping on the scrim, or by navigating back. It is
     * not called when the sheet closes for another reason, such as {@link #hide()}, a tapped row, or a page change.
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

    // the ModalSheet that has this sheet as the content, null if this sheet is only nested in the content of another
    // one
    private ModalSheet getModalSheet() {
        var sheet = ModalSheet.of(this);
        return sheet != null && sheet.getContent() == this ? sheet : null;
    }

    // An open sheet knows the actual heights. Otherwise this is LARGE, CONTENT, or the last detent in the list.
    Detent getLargestDetent() {
        var sheet = getModalSheet();
        if (sheet != null) {
            return sheet.getLargestDetent();
        }
        return getDetents().contains(Detent.LARGE) ? Detent.LARGE
                : getDetents().isEmpty() || getDetents().contains(Detent.CONTENT) ? Detent.CONTENT : getDetents().getLast();
    }

    ScrollPane getScrollArea() {
        return scrollArea;
    }

    // [px] the height of the content alone, without the minimum height of a sheet that fills the screen
    double computeContentHeight(double width) {
        return Math.max(super.computeMinHeight(width), computePrefHeight(width));
    }

    // at least as tall as the viewport of a sheet that fills the screen
    @Override
    protected double computeMinHeight(double width) {
        var sheet = getModalSheet();
        return Math.max(super.computeMinHeight(width), sheet == null ? 0 : sheet.getMinContentHeight());
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        var sheet = getModalSheet();
        if (sheet != null) {
            sheet.pinFooter();
        }
    }

    Region getHandle() {
        return handle;
    }

    Region getFooter() {
        return footer;
    }

    // puts the rows back into the sheet if no SheetChrome shows them
    void placeRows() {
        for (var row : List.of(handle, footer)) {
            if (row.getParent() == null) {
                row.setTranslateY(0);
                row.pseudoClassStateChanged(ModalSheet.CONTENT_UNDER, false);
                row.place.getChildren().add(row);
            }
        }
    }

    // A row that stays in place while the content of the sheet scrolls. SheetChrome shows the row, and the place keeps
    // the space for it in the content. In a sheet without a SheetChrome the place shows the row, such as in a sheet
    // that is part of a page.
    private static final class PinnedRow extends HBox {

        PinnedRow() {
            place.getStyleClass().add("pinned-row");
        }

        @Override
        public void requestLayout() {
            super.requestLayout();
            // null in the super constructor
            if (place != null) {
                place.requestLayout();
            }
        }

        private final Pane place = new Pane() {

            @Override
            public Orientation getContentBias() {
                return PinnedRow.this.getContentBias();
            }

            @Override
            protected double computePrefWidth(double height) {
                return PinnedRow.this.prefWidth(height);
            }

            @Override
            protected double computeMinHeight(double width) {
                return PinnedRow.this.minHeight(width);
            }

            @Override
            protected double computePrefHeight(double width) {
                return PinnedRow.this.prefHeight(width);
            }

            @Override
            protected void layoutChildren() {
                for (var row : getChildren()) {
                    row.resizeRelocate(0, 0, getWidth(), getHeight());
                }
            }

        };

    }

    private final PinnedRow handle = new PinnedRow();
    private final PinnedRow footer = new PinnedRow();
    private final Label titleLabel = new Label();
    private final ObservableList<Detent> detents = FXCollections.observableArrayList(Detent.CONTENT);
    private final ObjectProperty<Detent> selectedDetent = new SimpleObjectProperty<>(this, "selectedDetent");
    private final ObjectProperty<Sizing> sizing = new SimpleObjectProperty<>(this, "sizing", Sizing.FORM) {
        @Override
        protected void invalidated() {
            var sheet = getModalSheet();
            if (sheet != null) {
                sheet.onSizingChanged();
            }
        }
    };
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private Node lastAction;
    private IconButton closeButton;
    private HBox header;
    private Node headerAction;
    private ScrollPane scrollArea;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final String CHOICE = "choice";
    private static final String LEADING_CLOSE = "leading-close";

}
