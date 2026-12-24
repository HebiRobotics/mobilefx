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
     * A height where the sheet rests, as UISheetPresentationController's detents. Compose's ModalBottomSheet calls them
     * anchors. A sheet orders its detents by their height where it shows.
     */
    public static final class Detent {

        /**
         * Part of the sheet. On iOS about half the screen (UIKit's medium()). With Compose's motion schemes half the
         * sheet and at most half the screen (PartiallyExpanded). With the Views scheme BottomSheetBehavior's peek
         * height. None where that shows the whole sheet.
         */
        public static final Detent MEDIUM = new Detent("MEDIUM", Double.NaN);

        /**
         * The whole sheet. On iOS it reaches up to the status bar whatever its content (UIKit's large()), or is a form
         * sheet of its full height. On Android it is as tall as its content, as {@link #CONTENT}
         */
        public static final Detent LARGE = new Detent("LARGE", Double.NaN);

        /**
         * The sheet as tall as its content, as a UIKit custom detent that returns the content's height. Compose's
         * Expanded is the same.
         */
        public static final Detent CONTENT = new Detent("CONTENT", Double.NaN);

        /**
         * [px] the sheet this high from its top edge, at most the whole sheet, as UIKit's Detent.custom. Compose's
         * BottomSheetScaffold calls it the peek height. On an iPhone the card's top rises 28.4 pt above that height, as
         * UIKit's does (one sample at 300 pt).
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
         * [px] of {@link #height(double)}, NaN for {@link #MEDIUM}, {@link #LARGE} and {@link #CONTENT}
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
         * Ascending by their height where the sheet shows. Among detents of the same height, LARGE comes above CONTENT
         * above MEDIUM above a fixed one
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
     * The size in an iPad's window, as SwiftUI's presentationSizing
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Sizing {
        /** UIKit's form sheet, 580 px wide and up to 660 px high, for a short list or a question */
        FORM,
        /**
         * UIKit's page sheet, 936 px wide and up to 770 px high. In a window narrower than 1000 px it is as wide as the
         * window, or a card 32 px from its sides where it is as tall as its content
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
        // a screen reader cannot drag the sheet, so the handle expands the sheet below its largest detent and closes
        // the sheet at the largest, as the drag handle of Compose's ModalBottomSheet does. On iOS the handle reads as
        // UIKit's grabber with its detent.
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
        // the surface of an iPhone's card rounds its bottom with a fill that reaches above the footer
        var clip = new Rectangle();
        clip.widthProperty().bind(footer.widthProperty());
        clip.heightProperty().bind(footer.heightProperty());
        footer.setClip(clip);
        // also where they are not in the sheet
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
     * A row that closes the sheet and runs once the sheet has gone. On a docked sheet, which stays, it runs at once
     */
    public BottomSheet addAction(Icon icon, String text, Runnable action, ActionStyle... styles) {
        return addAction(icon, text, null, action, styles);
    }

    /**
     * @param hint a second line at the trailing end, also read as the row's help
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
     * One of several values to pick from, with the current one checked. A tap moves the check, closes the sheet, and
     * runs once the sheet has gone.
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
     * The main buttons at the bottom of the sheet, as a toolbar at the bottom of an iOS sheet. They stay above the safe
     * area and the keyboard while the content scrolls on under them. On iOS the content fades out under them, as in
     * UIKit's scroll edge effect. Material's sheet lets the content pass under without a line. Last for a screen
     * reader.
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
     * Any node below what came before, as the content of Compose's ModalBottomSheet. On iOS it is the content of a
     * SwiftUI sheet. It spans the sheet edge to edge without the rows' inset and scrolls with the sheet.
     */
    public BottomSheet add(Node node) {
        append(Objects.requireNonNull(node, "node"));
        return this;
    }

    /**
     * A list below what came before, which stays put while the list scrolls. The list fills the rest
     * of the sheet, and a drag down at its top drags the sheet.
     */
    public BottomSheet addScrollArea(Node content) {
        var scroll = new ScrollPane(Objects.requireNonNull(content, "content")) {
            // the sheet measures a node without a bias at no width. That counted a wrapped line as one and left the
            // list's end below a sheet that had room for it (sampler intros, on the phones)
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
     * The heights where the sheet rests, as UISheetPresentationController's detents. A drag moves it between them. A
     * drag up from below the largest expands it before its content scrolls. {@link Detent#CONTENT} alone by default.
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
     * The detent the sheet rests at. A drag changes the detent. While the sheet shows, a new value moves the sheet to
     * that detent. Null, the default, opens the sheet at its smallest detent. The value goes back to null when the
     * sheet closes, as Compose's show() opens its sheet at the partially expanded state each time. A detent set before
     * the sheet shows opens the sheet at that detent.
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
     * The sheet's size in an iPad's window, {@link Sizing#FORM} by default. Android and windows less than 600 px wide or
     * 480 px high ignore it.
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
     * Shows the sheet over the {@link MobileRoot} above the node, through the shell above the node where there is one.
     * It shows on top of any sheet already shown on that root. A node in no scene and under no root, such as one of a
     * page that has left its shell, shows nothing. One in a scene without a root above it throws.
     */
    public void show(Node from) {
        Shell.showSheet(from, this, null);
    }

    /**
     * Closes it, not one docked on a page
     */
    @Override
    public void hide() {
        var sheet = ModalSheet.of(this);
        if (sheet != null) {
            sheet.hide();
        }
    }

    /**
     * Closes it and runs then once it has gone, as a tapped row does, for example from a button that pushes a page.
     * Runs at once without motion, on a sheet docked on a page, and on one that is already closing
     */
    public void hide(Runnable then) {
        Objects.requireNonNull(then, "then");
        overlayState.hideThen(ModalSheet.of(this), then);
    }

    /**
     * False once it closes, also while it leaves. True while it is docked on a page.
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
     * Called when the user closed it by a drag down, a tap on the scrim, or back. It runs once the sheet has gone, just
     * before onHidden, like Compose's onDismissRequest and UIKit's presentationControllerDidDismiss. It is not called
     * for hide(), a tapped row, or a navigation that closes the sheet with it.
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

    // the one that shows this sheet as its content, not one further up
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

    // as tall as its sheet's viewport while that fills the screen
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

    // back into the sheet, those that no SheetChrome shows
    void placeRows() {
        for (var row : List.of(handle, footer)) {
            if (row.getParent() == null) {
                row.setTranslateY(0);
                row.pseudoClassStateChanged(ModalSheet.CONTENT_UNDER, false);
                row.place.getChildren().add(row);
            }
        }
    }

    // A row that stays while the sheet's content scrolls. It shows in the sheet's SheetChrome, and its place keeps it free
    // in the content. The place shows the row itself in a sheet without a SheetChrome, such as one in a page.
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
