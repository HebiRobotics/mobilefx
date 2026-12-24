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
 * A list row with a title and an optional muted subtitle. The leading slot can show a status dot, an icon, or a
 * checkbox, and the trailing slot a node such as a tag or an icon button. The row is as tall as its lines require. The
 * theme determines the press effect and the separator: a gray highlight and an inset separator on iOS, and the ripple
 * on Android.
 * <p>
 * The whole row is the touch target if it has an action. Otherwise it only shows state, and just the buttons in it
 * react to taps.
 * <p>
 * Screen readers treat a tappable row as a single button and read the title and the subtitle. A row that only shows
 * state and has a single switch or checkbox is read as this switch with the same text, like a settings row.
 * <p>
 * Similar to UITableViewCell in UIKit and to the list item of Material 3.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@DefaultProperty("trailing")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ListItem extends HBox {

    /**
     * What is shown at the trailing end of the row:
     * <ul>
     * <li>DISCLOSURE: a chevron on iOS, for a row that opens a page. Android does not show anything.</li>
     * <li>CHECKMARK: a check mark in the accent color</li>
     * <li>DETAIL: an info button that calls {@link #onDetailProperty()}</li>
     * </ul>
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
        // both wrap, as on both platforms. An app can turn it off on the label for a row that must stay on one line.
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
        // centered at its preferred height, also an HBox with several nodes
        trailing.setFillHeight(false);
        text.getStyleClass().add("text");
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        // an empty overline or subtitle does not take up a line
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
        // The corners of a grouped row can change with an animation. This only changes the background and does not
        // trigger a layout, so the ripple gets the new corners here.
        backgroundProperty().addListener(obs -> ripple.cover(getWidth(), getHeight(), getBackground()));
        parentProperty().addListener((obs, old, parent) -> moveCellMark(old, parent));
        addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            pressX = event.getX();
            pressY = event.getY();
            pressedButton = isInButton(event.getTarget());
        });
        // A row that opens something takes no selection, like a clickable ListItem in Compose. CellBehaviorBase selects
        // at the press. For a touch it selects at the release, but only if it saw the press.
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
     * Creates a tappable row that opens a page or a sheet, like a settings row. It has the DISCLOSURE accessory, which
     * is a chevron on iOS. The action runs on a tap and when a screen reader activates the row.
     */
    public static ListItem disclosure(String title, Runnable onAction) {
        return disclosure(title, null, onAction);
    }

    /**
     * Creates a disclosure row with a subtitle below the title
     */
    public static ListItem disclosure(String title, String subtitle, Runnable onAction) {
        var row = new ListItem(title, subtitle);
        row.setAccessory(Accessory.DISCLOSURE);
        row.setOnAction(event -> onAction.run());
        return row;
    }

    /**
     * Creates a row with a narrow node at the trailing end, such as a tag or a picker. The title wraps in the remaining
     * space, so a wide node such as a segmented control should be set as the {@link #contentProperty() content} below
     * the title instead.
     */
    public static ListItem control(String title, Node node) {
        return control(title, null, node);
    }

    /**
     * Creates a control row with a subtitle below the title
     */
    public static ListItem control(String title, String subtitle, Node node) {
        var row = new ListItem(title, subtitle);
        row.setTrailing(node);
        return row;
    }

    /**
     * Creates a settings row with a Switch at the trailing end that is bound bidirectionally to the property. On
     * Android a tap anywhere on the row flips the switch. On iOS only a tap on the switch does (-mobile-row-toggles).
     * Similar to a Toggle in a SwiftUI list.
     */
    public static ListItem toggle(String title, BooleanProperty selected) {
        return toggle(title, null, selected);
    }

    /**
     * Creates a toggle row with a subtitle below the title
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
     * Creates a row with a slider below the title that uses the full width. Similar to the brightness row in the iOS
     * settings and to SeekBarPreference on Android.
     */
    public static ListItem slider(String title, Slider slider) {
        var row = new ListItem(title);
        row.setContent(slider);
        return row;
    }

    /**
     * Creates a slider row that also shows the value of the slider as text at the end of the title line
     */
    public static ListItem slider(String title, Slider slider, Function<Double, String> valueText) {
        var row = slider(title, slider);
        row.valueProperty().bind(Bindings.createStringBinding(() -> valueText.apply(slider.getValue()), slider.valueProperty()));
        return row;
    }

    /**
     * Creates a slider row for an integer that changes in steps. The value already changes while the slider is dragged,
     * and the text shows the current value. Keys and screen readers change the value by one step.
     * <p>
     * If the value is bound, it belongs to the model. The slider then can't change it, and the thumb stays at the
     * value. {@link ChipGroup} does the same.
     * <p>
     * Similar to Slider(value:in:step:) in SwiftUI and to Slider(steps) in Compose.
     *
     * @param step has to be positive, otherwise an IllegalArgumentException is thrown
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
        // the snap rule of Slider, for values that are set by code and skip it
        slider.valueProperty().addListener((obs, old, now) -> {
            if (value.isBound()) {
                slider.setValue(value.get());
            } else {
                value.set(Math.clamp(min + Math.round((now.doubleValue() - min) / step) * step, min, max));
            }
        });
        var row = slider(title, slider);
        // only listens to the property while in a scene, so the property does not keep the row alive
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
     * Creates a settings row that shows the current value as text at the trailing end. A tap opens the available
     * values, and picking one sets the property:
     * <ul>
     * <li>iOS: a pull-down menu at the value with a check mark on the current one, like UIMenu</li>
     * <li>Android: a single-choice dialog, like in Material. For a row inside of a SceneDialog it is a Material menu
     * below the value.</li>
     * </ul>
     * A current value that is not in the list is still shown as text, but nothing is checked. The text is empty for a
     * null that is not in the list.
     * <p>
     * Similar to a Picker in a SwiftUI list.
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
     * The tap gestures of the row. Calling this makes the row tappable, even without an onAction handler.
     */
    public Gestures useGestures() {
        gesturesUsed = true;
        updateTappable();
        return gestures;
    }

    /**
     * The main line of the row. It wraps unless the row has a preview.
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
     * The small muted line above the title, hidden if empty. Similar to overlineContent in Compose. UIKit has no cell
     * with an overline, so iOS shows it like Material.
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
     * The muted line below the title, hidden if empty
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
     * The label of the title. For example, setWrapText(false) keeps a long title on one line.
     */
    public Label getTitleLabel() {
        return title;
    }

    /**
     * The label of the subtitle
     */
    public Label getSubtitleLabel() {
        return subtitle;
    }

    /**
     * The label of the overline
     */
    public Label getOverlineLabel() {
        return overline;
    }

    /**
     * The muted preview text below the subtitle, hidden if empty. It is limited to two lines and ends with an ellipsis
     * if it does not fit.
     * <p>
     * This is meant for messages, like in the inbox of iOS Mail and Gmail. In a row with a preview, the title (sender)
     * and the subtitle (subject) stay on one line each, and the value (time) is at the end of the title line.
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
     * The label of the preview
     */
    public Label getPreviewLabel() {
        return preview;
    }

    /**
     * Whether the row is an unread message. iOS shows a dot in the accent color before the title, like Mail. Android
     * shows the title, the subtitle, and the value in bold, like Gmail.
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
     * The status dot, icon, or checkbox at the start of the row. The default is null.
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
     * The node before the accessory, such as a tag or a switch. Use an HBox for several nodes. The default is null.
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
     * The value at the end of the row in the secondary text style, hidden if empty. A trailing node replaces it.
     * <p>
     * The position depends on the row:
     * <ul>
     * <li>Row with content: at the end of the title line, as large as the title</li>
     * <li>Row with a preview: at the end of the title line, as large as the subtitle</li>
     * <li>Other rows: at the trailing end. On iOS the value moves below the title for text sizes of AX3 and larger, or
     * if the title and the value do not fit next to each other.</li>
     * </ul>
     * Similar to the detail text of the value1 style of UITableViewCell in UIKit and to a text as trailingContent in
     * Compose.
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
     * A node below the title and the subtitle, such as a slider or a progress bar. Use a VBox for several nodes. The
     * default is null. Similar to a Slider below its label in a SwiftUI row and to supportingContent in Compose.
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
     * Marks the current row. This is different from {@link #checkedProperty()}, which ticks rows in a selection mode.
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
     * Whether the row is ticked in a selection mode. The mark of a {@link #checkableProperty() checkable} row shows it,
     * and both platforms tint a checked row like a selected one. This is different from {@link #selectedProperty()},
     * which marks the current row.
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
     * Whether the row is in a selection mode. A mark at the start shows whether the row is checked, and a tap on the
     * row toggles it. Screen readers treat the row as a single check box and skip other buttons in it.
     * <p>
     * Similar to the circle of an iOS list in edit mode and to a ListItem with a leading Checkbox in Compose.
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
     * The accessory at the end of the row, after the trailing node. The default is NONE, which is also used for null.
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
     * Called on a tap on the DETAIL accessory. This does not trigger the action of the row.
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

    // the text wraps at the width that layoutChildren gives it, which is different from the one in HBox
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
            // FIRE from a screen reader comes without a press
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

    // The action of a switch or button in the row bubbles up, but it was already handled there, as in a UITableViewCell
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

    // A row is tappable while it has a handler or its gestures are used. This includes the press, the button role, and
    // the tap.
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
            // added after the handler of the gestures, which releases the press first
            addEventHandler(Gestures.CANCELED, rippleCancel);
        } else {
            removeEventHandler(Gestures.CANCELED, rippleCancel);
            gestures.uninstall();
            gestures = null;
            setAccessibleRole(AccessibleRole.PARENT);
        }
    }

    // a press on a switch also presses the row, so both would fire on a tap
    private boolean isInButton(EventTarget target) {
        for (var node = target instanceof Node hit ? hit : null; node != null && node != this; node = node.getParent()) {
            if (node instanceof ButtonBase) {
                return true;
            }
        }
        return false;
    }

    // The value is below the text and starts where the text starts. Both are centered together in the row. The other
    // nodes are where HBox would put them.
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

    // the sender and the subject of a message stay on one line each, and the time goes on the title line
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

    // a content node that is not text, such as a segmented control, keeps -mobile-content-gap to the text above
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

    // The cell of a ListView gets the pseudo-class list-item if it shows a row, either as the graphic or in a SwipeRow.
    // The cell then uses the height and the divider of the row. This is set when the cell gets the row, before the flow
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

    // in the start padding, centered on the first line of the title, at the size set by the theme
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
    private EventHandler<ActionEvent> flip; // the tap on a toggle row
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
