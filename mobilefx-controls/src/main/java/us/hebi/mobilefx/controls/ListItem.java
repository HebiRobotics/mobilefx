package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.Property;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.SetChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Slider;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

/**
 * ListItem as UITableViewCell and Material 3's list item: a two-line row with a leading slot (status dot or
 * checkbox), the title over a muted subtitle, and a trailing node such as a tag or an icon button. The whole row is
 * the touch target, unless it only shows state and its buttons are the targets. A tappable row is one button for a
 * screen reader, which reads the title and the subtitle. A row that only shows state with one switch or checkbox
 * reads as that switch with the same words, as a settings row does. Its height follows the lines it shows. The press
 * and the separator are the platform's (a gray highlight and an inset separator on iOS, the ripple on Android).
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@DefaultProperty("trailing")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ListItem extends HBox {

    /**
     * The trailing end. DISCLOSURE is iOS's chevron of a row that opens a page and shows nothing on Android.
     * CHECKMARK is a check in the accent. DETAIL is an info button that fires {@link #onDetailProperty()}
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum Accessory {NONE, DISCLOSURE, CHECKMARK, DETAIL}

    public ListItem(String title) {
        this(title, null);
    }

    public ListItem(String title, String subtitle) {
        this();
        setTitle(title);
        setSubtitle(subtitle);
    }

    public ListItem() {
        getStyleClass().add("list-item");
        overline.getStyleClass().add("overline");
        TextRole.CAPTION_2.apply(overline);
        title.getStyleClass().add("title");
        TextRole.BODY.apply(title);
        subtitle.getStyleClass().add("subtitle");
        TextRole.SUBHEADLINE.apply(subtitle);
        // both wrap, as on both platforms. A row that must stay one line sets that on its label
        title.setWrapText(true);
        subtitle.setWrapText(true);
        preview.getStyleClass().add("preview");
        TextRole.SUBHEADLINE.apply(preview);
        preview.setWrapText(true);
        preview.managedProperty().bind(preview.textProperty().isNotEmpty());
        preview.textProperty().addListener(obs -> updatePreview());
        leading.getStyleClass().add("leading");
        // a row without a status dot or icon starts with its text
        leading.managedProperty().bind(Bindings.isNotEmpty(leading.getChildren()));
        trailing.getStyleClass().add("trailing");
        value.getStyleClass().add("value");
        TextRole.VALUE.apply(value);
        value.textProperty().addListener(obs -> updateTrailing());
        trailing.managedProperty().bind(Bindings.isNotEmpty(trailing.getChildren()));
        // at its own height in the middle, also an HBox of several
        trailing.setFillHeight(false);
        text.getStyleClass().add("text");
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        // an empty overline or subtitle takes no line
        overline.managedProperty().bind(overline.textProperty().isNotEmpty());
        overline.textProperty().addListener(obs -> updateLines());
        subtitle.managedProperty().bind(subtitle.textProperty().isNotEmpty());
        subtitle.textProperty().addListener(obs -> updateLines());
        text.getChildren().addListener((InvalidationListener) obs -> updateLines());
        text.spacingProperty().addListener(obs -> updateContentGap());
        InvalidationListener words = obs -> widestWord = -1;
        for (var label : List.of(title, subtitle)) {
            label.textProperty().addListener(words);
            label.fontProperty().addListener(words);
        }
        accessory.getStyleClass().add("accessory");
        // the theme hides the disclosure on Android
        accessory.managedProperty().bind(accessory.visibleProperty().and(Bindings.isNotEmpty(accessory.getChildren())));
        accessory.setMinWidth(Region.USE_PREF_SIZE);
        divider.getStyleClass().add("divider");
        divider.setManaged(false);
        divider.setMouseTransparent(true);
        getChildren().addAll(ripple, leading, text, trailing, accessory, divider);
        // the ripple follows the corners of a grouped row while they morph, which lays out nothing
        backgroundProperty().addListener(obs -> ripple.cover(getWidth(), getHeight(), getBackground()));
        parentProperty().addListener((obs, old, parent) -> moveCellMark(old, parent));
        addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            pressX = event.getX();
            pressY = event.getY();
            pressedButton = isInButton(event.getTarget());
        });
        // A row that opens something takes no selection, as Compose's clickable ListItem. CellBehaviorBase selects at
        // the press, or at a touch's release after it saw the press.
        addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
            if ((getOnAction() != null || isCheckable()) && isInCell()) {
                event.consume();
            }
        });
        getPseudoClassStates().addListener((SetChangeListener<PseudoClass>) change -> {
            if (change.getElementAdded() == Gestures.ACTIVE && ripple.isVisible()) {
                ripple.press(pressX, pressY, Motion.isAnimated(this));
            } else if (change.getElementRemoved() == Gestures.ACTIVE) {
                ripple.release(Motion.isAnimated(this));
            }
        });
    }

    /**
     * A tappable row with the DISCLOSURE accessory that opens a page or a sheet, as a settings row with iOS's chevron.
     * It runs onAction on a tap and for a screen reader's FIRE
     */
    public static ListItem disclosure(String title, Runnable onAction) {
        return disclosure(title, null, onAction);
    }

    /**
     * A disclosure row with a subtitle under the title
     */
    public static ListItem disclosure(String title, String subtitle, Runnable onAction) {
        var row = new ListItem(title, subtitle);
        row.setAccessory(Accessory.DISCLOSURE);
        row.setOnAction(event -> onAction.run());
        return row;
    }

    /**
     * A row with a narrow node such as a tag or a picker at its trailing end. A wide one such as a segmented control
     * goes under the title as the content, since the title wraps in the room beside it
     */
    public static ListItem control(String title, Node node) {
        return control(title, null, node);
    }

    /**
     * A control row with a subtitle under the title
     */
    public static ListItem control(String title, String subtitle, Node node) {
        var row = new ListItem(title, subtitle);
        row.setTrailing(node);
        return row;
    }

    /**
     * A settings row with a Switch at its trailing end, bound both ways to selected, as SwiftUI's Toggle in a list.
     * On Android a tap anywhere on the row flips it, on iOS only a tap on the switch (-mobile-row-toggles)
     */
    public static ListItem toggle(String title, BooleanProperty selected) {
        return toggle(title, null, selected);
    }

    /**
     * A toggle row with a subtitle under the title
     */
    public static ListItem toggle(String title, String subtitle, BooleanProperty selected) {
        var on = new Switch();
        on.selectedProperty().bindBidirectional(selected);
        var row = control(title, subtitle, on);
        row.flip = event -> on.fire();
        row.updateAction();
        return row;
    }

    /**
     * A row with the slider full width under its title, as iOS Settings' brightness row. Android's SeekBarPreference
     * looks the same.
     */
    public static ListItem slider(String title, Slider slider) {
        var row = new ListItem(title);
        row.setContent(slider);
        return row;
    }

    /**
     * A slider row with valueText of the slider's value at the end of the title line
     */
    public static ListItem slider(String title, Slider slider, Function<Double, String> valueText) {
        var row = slider(title, slider);
        row.valueProperty().bind(Bindings.createStringBinding(() -> valueText.apply(slider.getValue()), slider.valueProperty()));
        return row;
    }

    /**
     * A slider row for an integer in steps, as SwiftUI's Slider(value:in:step:). Compose has Slider(steps) for it. The
     * value moves in steps while the slider is dragged, and the text shows the value. A key or a screen reader moves
     * the value by a step. A bound value belongs to the model and stays as it is, and the thumb stays with it, as with
     * ChipGroup's chips.
     *
     * @param step positive, or an IllegalArgumentException
     */
    public static ListItem slider(String title, int min, int max, int step, IntegerProperty value,
                                  IntFunction<String> valueText) {
        if (step <= 0) {
            throw new IllegalArgumentException("A slider's step is positive: " + step);
        }
        var slider = new Slider(min, max, value.get());
        slider.setMajorTickUnit(step);
        slider.setMinorTickCount(0);
        slider.setSnapToTicks(true);
        slider.setBlockIncrement(step);
        slider.setAccessibleText(title);
        // Slider's snap rule, for a value set by code that skips it
        slider.valueProperty().addListener((obs, old, now) -> {
            if (value.isBound()) {
                slider.setValue(value.get());
            } else {
                value.set(Math.clamp(min + Math.round((now.doubleValue() - min) / step) * step, min, max));
            }
        });
        var row = slider(title, slider);
        // on the app's property only while in a scene, so the property keeps no row
        ChangeListener<Number> follow = (obs, old, now) -> slider.setValue(now.intValue());
        row.sceneProperty().addListener((obs, old, scene) -> {
            value.removeListener(follow);
            if (scene != null) {
                slider.setValue(value.get());
                value.addListener(follow);
            }
        });
        row.valueProperty().bind(Bindings.createStringBinding(() -> valueText.apply(value.get()), value));
        return row;
    }

    /**
     * A settings row with the current value's text at its trailing end, as SwiftUI's Picker in a list. A tap opens
     * UIMenu's pull-down at the value with a checkmark on the current one on iOS, and Material's single-choice dialog
     * on Android. In a SceneDialog it opens Material's menu below the value on Android. Picking one sets value. A value
     * that is not among the values shows through text with nothing checked. A null that is not among them shows no
     * text.
     */
    public static <T> ListItem choice(String title, List<T> values, Function<T, String> text, Property<T> value) {
        var row = new ListItem(title);
        row.valueProperty().bind(Bindings.createStringBinding(
                () -> value.getValue() == null && findIndex(values, null) < 0 ? "" : text.apply(value.getValue()), value));
        row.setOnAction(event -> {
            int current = findIndex(values, value.getValue());
            var root = MobileRoot.of(row);
            boolean android = MobileTheme.getPlatform().isAndroid();
            if (android && (root == null || !isInDialog(row))) {
                SceneDialog.choose(row, title, values.stream().map(text).toList(), current,
                        index -> value.setValue(values.get(index)));
            } else if (root != null) {
                var group = new ToggleGroup();
                var items = new ArrayList<MenuItem>();
                for (T each : values) {
                    var item = new RadioMenuItem(text.apply(each));
                    item.setMnemonicParsing(false);
                    item.setToggleGroup(group);
                    item.setSelected(Objects.equals(each, value.getValue()));
                    item.setOnAction(chosen -> value.setValue(each));
                    items.add(item);
                }
                new SceneMenu(row.value, false, () -> {
                }).show(root, items, current, !android);
            }
        });
        return row;
    }

    // the single-choice dialog would replace the dialog that contains the row
    private static boolean isInDialog(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at instanceof SceneDialog) {
                return true;
            }
        }
        return false;
    }

    // supports null, because indexOf of a List.of throws for null
    private static int findIndex(List<?> values, Object value) {
        return IntStream.range(0, values.size()).filter(i -> Objects.equals(values.get(i), value))
                .findFirst().orElse(-1);
    }

    /**
     * The row's taps, which keep it tappable without an onAction handler
     */
    public Gestures useGestures() {
        gesturesUsed = true;
        updateTappable();
        return gestures;
    }

    /**
     * The row's main line, which wraps unless the row has a preview
     */
    public final StringProperty titleProperty() {
        return title.textProperty();
    }

    public final String getTitle() {
        return title.getText();
    }

    public final void setTitle(String value) {
        title.setText(value);
    }

    /**
     * Compose's overlineContent, the small muted line above the title, left out when empty. iOS has no overline cell,
     * so it shows Material's line as well.
     */
    public final StringProperty overlineProperty() {
        return overline.textProperty();
    }

    public final String getOverline() {
        return overline.getText();
    }

    public final void setOverline(String value) {
        overline.setText(value);
    }

    /**
     * The muted line under the title, left out when empty
     */
    public final StringProperty subtitleProperty() {
        return subtitle.textProperty();
    }

    public final String getSubtitle() {
        return subtitle.getText();
    }

    public final void setSubtitle(String value) {
        subtitle.setText(value);
    }

    /**
     * The title's label, for example to keep a long title to one line with setWrapText(false)
     */
    public Label getTitleLabel() {
        return title;
    }

    /**
     * The subtitle's label
     */
    public Label getSubtitleLabel() {
        return subtitle;
    }

    /**
     * The overline's label
     */
    public Label getOverlineLabel() {
        return overline;
    }

    /**
     * The muted preview under the subtitle, clamped to two lines with an ellipsis, as the message preview of an iOS
     * Mail inbox row. A Gmail inbox row shows the same. Left out when empty. A row with a preview keeps its title and
     * subtitle to one line, as the sender and the subject, and shows its value at the end of the title line, as the
     * time.
     */
    public final StringProperty previewProperty() {
        return preview.textProperty();
    }

    public final String getPreview() {
        return preview.getText();
    }

    public final void setPreview(String value) {
        preview.setText(value);
    }

    /**
     * The preview's label
     */
    public Label getPreviewLabel() {
        return preview;
    }

    /**
     * An unread message: iOS Mail's dot in the accent before the title on iOS, and Gmail's bold title, subtitle, and
     * value on Android
     */
    public final BooleanProperty unreadProperty() {
        return unread;
    }

    public final boolean isUnread() {
        return unread.get();
    }

    public final void setUnread(boolean value) {
        unread.set(value);
    }

    /**
     * The status dot, icon, or checkbox at the start, null for none
     */
    public final ObjectProperty<Node> leadingProperty() {
        return leadingNode;
    }

    public final Node getLeading() {
        return leadingNode.get();
    }

    public final void setLeading(Node node) {
        leadingNode.set(node);
    }

    /**
     * The node before the accessory, such as a tag or a switch, null for none. Several go in an HBox.
     */
    public final ObjectProperty<Node> trailingProperty() {
        return trailingNode;
    }

    public final Node getTrailing() {
        return trailingNode.get();
    }

    public final void setTrailing(Node node) {
        trailingNode.set(node);
    }

    /**
     * The value at the end of the row in the secondary text role, as UITableViewCell's value1 detail and Compose's
     * trailingContent text. Left out when empty, and replaced by a trailing node. A row with content shows it at the
     * end of the title line in the title's size. A row with a preview shows it there in the subtitle's size. Other rows
     * show it at the trailing end. On iOS it goes under the title from the AX3 text size on.
     */
    public final StringProperty valueProperty() {
        return value.textProperty();
    }

    public final String getValue() {
        return value.getText();
    }

    public final void setValue(String text) {
        value.setText(text);
    }

    /**
     * A node under the title and the subtitle, such as a slider or a progress bar, as a SwiftUI row with a Slider under
     * its label. Compose has supportingContent for it. Null for none. Several go in a VBox.
     */
    public final ObjectProperty<Node> contentProperty() {
        return contentNode;
    }

    public final Node getContent() {
        return contentNode.get();
    }

    public final void setContent(Node node) {
        contentNode.set(node);
    }

    /**
     * The current row, or a toggle row's on state, unlike checked, which ticks rows in a selection mode
     */
    public final BooleanProperty selectedProperty() {
        return selected;
    }

    public final boolean isSelected() {
        return selected.get();
    }

    public final void setSelected(boolean value) {
        selected.set(value);
    }

    /**
     * Ticked in a selection mode, as shown by the mark of a checkable row. Selected is different, it marks the current
     * row. Both platforms tint a checked row as a selected row.
     */
    public final BooleanProperty checkedProperty() {
        return checked;
    }

    public final boolean isChecked() {
        return checked.get();
    }

    public final void setChecked(boolean value) {
        checked.set(value);
    }

    /**
     * A row in a selection mode. The platform's mark at the start shows whether it is checked, and a tap on the row
     * toggles it. This matches the circle of an iOS list in edit mode and Compose's ListItem with a leading Checkbox. A
     * screen reader reaches the row as one check box, without the other buttons in it.
     */
    public final BooleanProperty checkableProperty() {
        return checkable;
    }

    public final boolean isCheckable() {
        return checkable.get();
    }

    public final void setCheckable(boolean value) {
        checkable.set(value);
    }

    /**
     * The accessory at the row's end, after the trailing node. NONE by default, as for null.
     */
    public final ObjectProperty<Accessory> accessoryProperty() {
        return accessoryType;
    }

    public final Accessory getAccessory() {
        return accessoryType.get();
    }

    public final void setAccessory(Accessory value) {
        accessoryType.set(value);
    }

    /**
     * Called on a tap and when a screen reader activates the row. The tap handler of {@link #useGestures()} runs first.
     * The row is tappable while a handler is set.
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public final EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public final void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    private void applyAccessory(Accessory value) {
        accessory.getStyleClass().setAll("accessory");
        switch (value) {
            case NONE -> accessory.getChildren().clear();
            case DISCLOSURE -> accessory.getChildren().setAll(Icons.CHEVRON.create());
            case CHECKMARK -> accessory.getChildren().setAll(Icons.CHECK.create());
            case DETAIL -> accessory.getChildren().setAll(new IconButton(Icons.INFO, () -> {
                if (getOnDetail() != null) {
                    getOnDetail().handle(new ActionEvent(this, null));
                }
            }));
        }
        if (value != Accessory.NONE) {
            accessory.getStyleClass().add(value.name().toLowerCase());
        }
    }

    /**
     * Called on a tap of the DETAIL accessory, which the row's own tap does not get
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onDetailProperty() {
        return onDetail;
    }

    public final EventHandler<ActionEvent> getOnDetail() {
        return onDetail.get();
    }

    public final void setOnDetail(EventHandler<ActionEvent> handler) {
        onDetail.set(handler);
    }

    // the text wraps in the width layoutChildren leaves it, not in the one HBox would
    @Override
    protected double computePrefHeight(double width) {
        if (width < 0 || text.getContentBias() != Orientation.HORIZONTAL) {
            return super.computePrefHeight(width);
        }
        if (!trailing.isManaged()) {
            return Math.max(super.computePrefHeight(width), computeWrappedHeight(computeSharedWidth(width)));
        }
        Insets insets = getInsets();
        double room = computeSharedWidth(width);
        double height = 0;
        for (Node node : getManagedChildren()) {
            if (node != text && node != trailing) {
                height = Math.max(height, node.prefHeight(-1));
            }
        }
        if (shouldStackTrailing(width)) {
            double column = room + snapSpaceX(getSpacing());
            double block = text.prefHeight(column) + computeStackGap() + trailing.prefHeight(computeValueWidth(column));
            // the row grows by the lines past the first, as UIKit's cell keeps the margins of a one-line row
            return Math.max(insets.getTop() + Math.max(height, block) + insets.getBottom(),
                    minHeight(width) + block - text.prefHeight(-1));
        }
        double trailingWidth = computeTrailingWidth(room);
        height = Math.max(height, Math.max(text.prefHeight(room - trailingWidth), trailing.prefHeight(trailingWidth)));
        return Math.max(insets.getTop() + height + insets.getBottom(), computeWrappedHeight(room - trailingWidth));
    }

    // The height of a row with a wrapped subtitle, or 0 without a subtitle or for a single line. It is the three-line
    // height plus every line past the second, as in Compose's ListItem. The pseudo-class three-line would style the row
    // a pulse late.
    private double computeWrappedHeight(double textWidth) {
        if (isEmpty(subtitle.getText())) {
            return 0;
        }
        double line = computeLineHeight(subtitle, subtitle.prefHeight(-1));
        long lines = Math.round(subtitle.prefHeight(textWidth) / line);
        return lines < 2 ? 0 : threeLineHeight.get() + (lines - 2) * line;
    }

    @Override
    protected void layoutChildren() {
        if (shouldStackTrailing(getWidth())) {
            layoutStacked();
        } else if (trailing.isManaged()) {
            // HBox would split the width evenly, so the trailing node gets a fixed width while HBox does the layout.
            // Moving the node after the layout caused a layout of the row in every pulse.
            double trailingWidth = computeTrailingWidth(computeSharedWidth(getWidth()));
            trailing.setMinWidth(trailingWidth);
            trailing.setMaxWidth(trailingWidth);
            super.layoutChildren();
            trailing.setMinWidth(USE_COMPUTED_SIZE);
            trailing.setMaxWidth(USE_COMPUTED_SIZE);
        } else {
            super.layoutChildren();
        }
        ripple.cover(getWidth(), getHeight(), getBackground());
        if (unreadDot != null) {
            layoutUnreadDot();
        }
        // under the text, not under the leading icon
        double x = text.getLayoutX();
        double height = divider.prefHeight(-1);
        divider.resizeRelocate(x, getHeight() - height, getWidth() - x, height);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        var toggle = findOnlyToggle();
        if (attribute == AccessibleAttribute.TEXT && (gestures != null || toggle != null || isUnread()) && getAccessibleText() == null) {
            String text = subtitle.getText();
            String said = text == null || text.isEmpty() ? title.getText() : title.getText() + ", " + text;
            said = isEmpty(preview.getText()) ? said : said + ", " + preview.getText();
            return isUnread() ? Messages.get("unread") + ", " + said : said;
        }
        if (toggle != null && attribute == AccessibleAttribute.CHILDREN) {
            return FXCollections.emptyObservableList();
        }
        if (toggle != null && TOGGLE_ATTRIBUTES.contains(attribute)) {
            return toggle.queryAccessibleAttribute(attribute, parameters);
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        var toggle = findOnlyToggle();
        if (toggle != null && action == AccessibleAction.FIRE) {
            toggle.executeAccessibleAction(action, parameters);
        } else {
            // a screen reader's FIRE comes without a press
            pressedButton = false;
            if (!Gestures.fire(this, action)) {
                super.executeAccessibleAction(action, parameters);
            }
        }
    }

    // The switch or checkbox of a row that only shows state. A screen reader reads it as the row with the title, like a
    // native settings row. Null if there is none, if the row has other buttons, or if the row is tappable. A toggle row
    // on Android is tappable, but still returns its switch. For a checkable row this is the mark.
    private ButtonBase findOnlyToggle() {
        if (isCheckable()) {
            return mark;
        }
        if (gestures != null && (gesturesUsed || getOnAction() != null)) {
            return null;
        }
        ButtonBase toggle = null;
        for (var parts : List.of(leading.getChildren(), trailing.getChildren())) {
            for (Node node : parts) {
                if (node instanceof ButtonBase button && button.isVisible()) {
                    if (toggle != null || !(button instanceof ToggleButton || button instanceof CheckBox)) {
                        return null;
                    }
                    toggle = button;
                }
            }
        }
        return toggle;
    }

    // A switch or button in the row handles its own tap and its action bubbles up, as a control in a UITableViewCell
    private void updateAction() {
        var handler = getEffectiveAction();
        setEventHandler(ActionEvent.ACTION, handler == null ? null : event -> {
            if (event.getTarget() == this) {
                handler.handle(event);
            }
        });
        updateTappable();
    }

    // The mark of a checkable row comes first, then the handler of the app, and then the switch of a toggle row if the
    // theme lets the whole row toggle
    private EventHandler<ActionEvent> getEffectiveAction() {
        if (isCheckable()) {
            return event -> mark.fire();
        }
        return getOnAction() == null && flip != null && rowToggles.get() ? flip : getOnAction();
    }

    // A row is tappable while it has a handler or its gestures are used: the press, the button role, and the tap
    private void updateTappable() {
        boolean tappable = getEffectiveAction() != null || gesturesUsed;
        if (tappable == (gestures != null)) {
            return;
        }
        if (tappable) {
            gestures = Gestures.install(this).onAfterTap(() -> {
                if (!pressedButton) {
                    fireEvent(new ActionEvent());
                }
            });
            setAccessibleRole(AccessibleRole.BUTTON);
            // after the gestures' own, which release the press first
            addEventHandler(Gestures.CANCELED, rippleCancel);
        } else {
            removeEventHandler(Gestures.CANCELED, rippleCancel);
            gestures.uninstall();
            gestures = null;
            setAccessibleRole(AccessibleRole.PARENT);
        }
    }

    // a switch takes no press from the row, so the row's tap fires along with the switch's own
    private boolean isInButton(EventTarget target) {
        for (var node = target instanceof Node hit ? hit : null; node != null && node != this; node = node.getParent()) {
            if (node instanceof ButtonBase) {
                return true;
            }
        }
        return false;
    }

    // the value under the text at the text's start, both centered together in the row, the others where HBox puts
    // them
    private void layoutStacked() {
        Insets insets = getInsets();
        double top = insets.getTop();
        double height = getHeight() - top - insets.getBottom();
        double spacing = snapSpaceX(getSpacing());
        double column = computeSharedWidth(getWidth()) + spacing;
        double x = insets.getLeft();
        for (Node node : getManagedChildren()) {
            if (node == text) {
                double textHeight = snapSizeY(text.prefHeight(column));
                double valueWidth = computeValueWidth(column);
                double valueHeight = snapSizeY(trailing.prefHeight(valueWidth));
                double gap = computeStackGap();
                double y = snapPositionY(top + (height - textHeight - gap - valueHeight) / 2);
                text.resizeRelocate(x, y, column, textHeight);
                trailing.resizeRelocate(x, y + textHeight + gap, valueWidth, valueHeight);
                x += column + spacing;
            } else if (node != trailing) {
                double width = snapSizeX(node.prefWidth(-1));
                layoutInArea(node, x, top, width, height, 0, HPos.LEFT, VPos.CENTER);
                x += width + spacing;
            }
        }
    }

    // UIKit's valueCell: the value goes under the title from AX3 on, or where the two do not fit side by side in one
    // line each
    private boolean shouldStackTrailing(double width) {
        if (width < 0 || !trailing.isManaged()) {
            return false;
        }
        if (getPseudoClassStates().contains(VALUE)) {
            return valueStacks.get() && (FontScaleTables.isAx3OrLarger(MobileTheme.getFontScale())
                    || text.prefWidth(-1) + trailing.prefWidth(-1) > computeSharedWidth(width));
        }
        // This fallback has no native counterpart. Compose and UIKit never move a trailing control and squeeze the
        // title into broken words instead.
        double room = computeSharedWidth(width);
        return room - computeTrailingWidth(room) < computeWidestWord();
    }

    // a control below the text has the same gap as the content slot. A value is right below the title.
    private double computeStackGap() {
        return getPseudoClassStates().contains(VALUE) ? 0 : snapSpaceY(Math.max(contentGap.get(), text.getSpacing()));
    }

    // the widest word of the title and the subtitle, each measured in the font of its label
    private double computeWidestWord() {
        if (widestWord < 0) {
            widestWord = Math.max(computeWidestWord(title), computeWidestWord(subtitle));
        }
        return widestWord;
    }

    private static double computeWidestWord(Label label) {
        if (isEmpty(label.getText())) {
            return 0;
        }
        double widest = 0;
        for (String word : label.getText().split("\\s+")) {
            widest = Math.max(widest, TextUtils.getWidth(label.getFont(), word));
        }
        return widest;
    }

    // the preferred width, but at most the width of the text, so it starts where the text starts
    private double computeValueWidth(double column) {
        return snapSizeX(Math.min(trailing.prefWidth(-1), column));
    }

    // the width that the text and the trailing node share in a row of this width, without the other nodes and the
    // spacing
    private double computeSharedWidth(double width) {
        var managed = getManagedChildren();
        double room = width - getInsets().getLeft() - getInsets().getRight() - snapSpaceX(getSpacing()) * (managed.size() - 1);
        for (Node node : managed) {
            if (node != text && node != trailing) {
                room -= snapSizeX(node.prefWidth(-1));
            }
        }
        return room;
    }

    // The trailing node gets its preferred width within the room, and the text wraps in the rest. The trailing content
    // of a ListItem in Compose and the accessory view of a cell in UIKit are measured the same way. A value next to the
    // text shares the room with it.
    private double computeTrailingWidth(double room) {
        if (!getPseudoClassStates().contains(VALUE)) {
            return snapSizeX(Math.min(trailing.prefWidth(-1), room));
        }
        double kept = Math.min(text.prefWidth(-1), room / 2);
        return snapSizeX(Math.max(trailing.minWidth(-1), Math.min(trailing.prefWidth(-1), room - kept)));
    }

    // the trailing node, otherwise the value if it has a text and is not on the title line
    private Node getShownTrailing() {
        return getTrailing() != null ? getTrailing() : isEmpty(value.getText()) || isValueOnTitleLine() ? null : value;
    }

    // A row with content or a preview and no trailing node shows the value at the end of the title line. Examples are
    // the value of a slider row and the time of a message.
    private boolean isValueOnTitleLine() {
        return (getContent() != null || !isEmpty(preview.getText())) && getTrailing() == null && !isEmpty(value.getText());
    }

    // a message's sender and subject stay one line each, its time goes on the title line
    private void updatePreview() {
        boolean message = !isEmpty(preview.getText());
        pseudoClassStateChanged(PREVIEW, message);
        title.setWrapText(!message);
        subtitle.setWrapText(!message);
        updateTrailing();
    }

    private void updateTrailing() {
        var shown = getShownTrailing();
        trailing.getChildren().setAll(shown == null ? List.of() : List.of(shown));
        if (isValueOnTitleLine()) {
            (isEmpty(preview.getText()) ? TextRole.BODY : TextRole.SUBHEADLINE).apply(value);
            value.setMinWidth(Region.USE_PREF_SIZE);
            if (titleLine == null) {
                titleLine = new HBox();
                titleLine.getStyleClass().add("title-line");
                HBox.setHgrow(title, Priority.ALWAYS);
            }
            if (title.getParent() != titleLine) {
                title.setMaxWidth(Double.MAX_VALUE);
                text.getChildren().set(text.getChildren().indexOf(title), titleLine);
                titleLine.getChildren().setAll(title, value);
            }
        } else {
            TextRole.VALUE.apply(value);
            value.setMinWidth(Region.USE_COMPUTED_SIZE);
            if (titleLine != null && title.getParent() == titleLine) {
                titleLine.getChildren().clear();
                title.setMaxWidth(Region.USE_COMPUTED_SIZE);
                text.getChildren().set(text.getChildren().indexOf(titleLine), title);
            }
        }
        updateLines();
    }

    // a content node that is not text keeps -mobile-content-gap from the text above it, as a segmented control
    private void updateContentGap() {
        var node = getContent();
        if (node != null && !(node instanceof Label || node instanceof Text)) {
            VBox.setMargin(node, new Insets(Math.max(0, contentGap.get() - text.getSpacing()), 0, 0, 0));
        }
    }

    private void updateLines() {
        int lines = 1 + (isEmpty(overline.getText()) ? 0 : 1) + (isEmpty(subtitle.getText()) ? 0 : 1)
                + (isEmpty(preview.getText()) ? 0 : 1) + (getContent() != null ? 1 : 0);
        pseudoClassStateChanged(TWO_LINE, lines == 2);
        pseudoClassStateChanged(THREE_LINE, lines == 3);
        // a title and a value beside it, UIKit's valueCell
        pseudoClassStateChanged(VALUE, lines == 1 && getShownTrailing() instanceof Label label && !(label instanceof Tag));
    }

    // A ListView's cell that shows a row, as its graphic or in a SwipeRow, gets the pseudo-class list-item. With it
    // the cell uses the row's height and divider instead of its own. Set as the cell takes the row, before the flow
    // styles the cell.
    static void moveCellMark(Node old, Node parent) {
        if (old instanceof ListCell<?>) {
            old.pseudoClassStateChanged(IN_CELL, false);
        }
        if (parent instanceof ListCell<?>) {
            parent.pseudoClassStateChanged(IN_CELL, true);
        }
    }

    private boolean isInCell() {
        var parent = getParent();
        return parent instanceof ListCell<?> || parent instanceof SwipeRow && parent.getParent() instanceof ListCell<?>;
    }

    // in the start padding, centered on the title's first line, at the size the theme gives it
    private void layoutUnreadDot() {
        double width = snapSizeX(unreadDot.prefWidth(-1));
        double height = snapSizeY(unreadDot.prefHeight(-1));
        // the title line is laid out after the row, but its title is needed in place now
        text.layout();
        var top = sceneToLocal(title.localToScene(0, title.getInsets().getTop()));
        double line = top == null ? 0 : top.getY() + computeLineHeight(title, title.prefHeight(-1)) / 2;
        unreadDot.resizeRelocate(snapPositionX((getInsets().getLeft() - width) / 2), snapPositionY(line - height / 2),
                width, height);
    }

    // The height of one line as the skin of the label measures it, computed from the height without wrapping, where
    // each paragraph is one line. A Text in the same font measures a little less, so a label as tall as that many Text
    // lines would show one line fewer.
    private static double computeLineHeight(Label label, double unwrapped) {
        Insets insets = label.getInsets();
        long paragraphs = 1 + (label.getText() == null ? 0 : label.getText().chars().filter(c -> c == '\n').count());
        return (unwrapped - insets.getTop() - insets.getBottom()) / paragraphs;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    private final StackPane leading = new StackPane();
    private final Label overline = new Label();
    private final Label title = new Label();
    private final Label subtitle = new Label();
    private final Label preview = new Label() {
        // the skin ends text that does not fit with an ellipsis
        @Override
        protected double computePrefHeight(double width) {
            double lines = computeLineHeight(this, super.computePrefHeight(-1)) * PREVIEW_LINES;
            return Math.min(super.computePrefHeight(width), snappedTopInset() + lines + snappedBottomInset());
        }
    };
    private Region unreadDot; // added with the first unread
    private CheckBox mark; // created when the row first becomes checkable
    private final VBox text = new VBox(overline, title, subtitle, preview);
    private final HBox trailing = new HBox();
    private final Label value = new Label();
    private HBox titleLine; // the title and the value of a row with content
    private double widestWord = -1; // of the title and the subtitle, measured again as they change
    private final StackPane accessory = new StackPane();
    private final Region divider = new Region();
    private final Ripple ripple = new Ripple();
    private Gestures gestures;
    private boolean gesturesUsed;
    private EventHandler<ActionEvent> flip; // a toggle row's tap
    private final EventHandler<Event> rippleCancel = event -> ripple.cancel();
    private final ObjectProperty<Node> leadingNode = new SimpleObjectProperty<>(this, "leading") {
        @Override
        protected void invalidated() {
            leading.getChildren().setAll(get() == null ? List.of() : List.of(get()));
        }
    };
    private final ObjectProperty<Node> trailingNode = new SimpleObjectProperty<>(this, "trailing") {
        @Override
        protected void invalidated() {
            updateTrailing();
        }
    };
    private final ObjectProperty<Node> contentNode = new SimpleObjectProperty<>(this, "content") {
        @Override
        protected void invalidated() {
            if (shown != null) {
                text.getChildren().remove(shown);
                VBox.setMargin(shown, null);
            }
            shown = get();
            if (shown != null) {
                text.getChildren().add(shown);
            }
            updateContentGap();
            updateTrailing();
        }

        private Node shown;
    };
    private final BooleanProperty selected = new SimpleBooleanProperty(this, "selected") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(SELECTED, get());
        }
    };
    private final BooleanProperty unread = new SimpleBooleanProperty(this, "unread") {
        @Override
        protected void invalidated() {
            if (get() && unreadDot == null) {
                unreadDot = new Region();
                unreadDot.getStyleClass().add("unread-dot");
                unreadDot.setManaged(false);
                unreadDot.setMouseTransparent(true);
                getChildren().add(unreadDot);
            }
            pseudoClassStateChanged(UNREAD, get());
            notifyAccessibleAttributeChanged(AccessibleAttribute.TEXT);
        }
    };
    private final BooleanProperty checked = new SimpleBooleanProperty(this, "checked") {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(CHECKED, get());
            if (isCheckable()) {
                notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
            }
        }
    };
    private final BooleanProperty checkable = new SimpleBooleanProperty(this, "checkable") {
        @Override
        protected void invalidated() {
            if (get() && mark == null) {
                mark = new CheckBox();
                mark.getStyleClass().add("selection-mark");
                mark.setMouseTransparent(true);
                mark.setFocusTraversable(false);
                mark.selectedProperty().bindBidirectional(checked);
                getChildren().add(getChildren().indexOf(leading), mark);
            }
            if (mark != null) {
                mark.setVisible(get());
                mark.setManaged(get());
            }
            updateAction();
        }
    };
    private final ObjectProperty<Accessory> accessoryType = new SimpleObjectProperty<>(this, "accessory", Accessory.NONE) {
        @Override
        protected void invalidated() {
            applyAccessory(Objects.requireNonNullElse(get(), Accessory.NONE));
        }
    };
    private final ObjectProperty<EventHandler<ActionEvent>> onAction = new SimpleObjectProperty<>(this, "onAction") {
        @Override
        protected void invalidated() {
            updateAction();
        }
    };
    private final ObjectProperty<EventHandler<ActionEvent>> onDetail = new SimpleObjectProperty<>(this, "onDetail");
    private final StyleableBooleanProperty valueStacks = new SimpleStyleableBooleanProperty(VALUE_STACKS, this, "valueStacks") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final StyleableBooleanProperty rowToggles = new SimpleStyleableBooleanProperty(ROW_TOGGLES, this, "rowToggles", true) {
        @Override
        protected void invalidated() {
            updateAction();
        }
    };
    private final StyleableDoubleProperty contentGap = new SimpleStyleableDoubleProperty(CONTENT_GAP, this, "contentGap") {
        @Override
        protected void invalidated() {
            updateContentGap();
        }
    };
    private final StyleableDoubleProperty threeLineHeight = new SimpleStyleableDoubleProperty(THREE_LINE_HEIGHT, this, "threeLineHeight") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private double pressX;
    private double pressY;
    private boolean pressedButton;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass CHECKED = PseudoClass.getPseudoClass("checked");
    private static final Set<AccessibleAttribute> TOGGLE_ATTRIBUTES = EnumSet.of(AccessibleAttribute.ROLE,
            AccessibleAttribute.ROLE_DESCRIPTION, AccessibleAttribute.SELECTED, AccessibleAttribute.INDETERMINATE,
            AccessibleAttribute.DISABLED);
    private static final PseudoClass TWO_LINE = PseudoClass.getPseudoClass("two-line");
    private static final PseudoClass THREE_LINE = PseudoClass.getPseudoClass("three-line");
    private static final PseudoClass IN_CELL = PseudoClass.getPseudoClass("list-item");
    private static final PseudoClass VALUE = PseudoClass.getPseudoClass("value");
    private static final PseudoClass PREVIEW = PseudoClass.getPseudoClass("preview");
    private static final PseudoClass UNREAD = PseudoClass.getPseudoClass("unread");
    private static final int PREVIEW_LINES = 2;
    private static final CssMetaData<ListItem, Boolean> VALUE_STACKS = Css.createBoolean("-mobile-value-stacks", false,
            row -> row.valueStacks);
    private static final CssMetaData<ListItem, Boolean> ROW_TOGGLES = Css.createBoolean("-mobile-row-toggles", true,
            row -> row.rowToggles);
    private static final CssMetaData<ListItem, Number> CONTENT_GAP = new CssMetaData<>("-mobile-content-gap",
            StyleConverter.getSizeConverter(), 0) {
        @Override
        public boolean isSettable(ListItem row) {
            return !row.contentGap.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(ListItem row) {
            return row.contentGap;
        }
    };
    private static final CssMetaData<ListItem, Number> THREE_LINE_HEIGHT = Css.createSize("-mobile-three-line-height", 0,
            row -> row.threeLineHeight);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(HBox.getClassCssMetaData(),
            VALUE_STACKS, ROW_TOGGLES, CONTENT_GAP, THREE_LINE_HEIGHT);

}
