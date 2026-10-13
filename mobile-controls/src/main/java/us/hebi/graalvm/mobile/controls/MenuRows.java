package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.Property;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.HPos;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The rows of a {@link SceneMenu} from a menu's items, with the parts, style classes and columns of the stock
 * ContextMenu's rows, so the themes' rules for those apply: a check or radio mark, the graphic, the text and a
 * submenu's arrow, each column as wide as its widest part, and a SeparatorMenuItem's line as a row of its own.
 * The row under a finger that has not moved is lit and chosen at the lift, a finger that moves scrolls rows
 * taller than their room, past their ends by UIScrollView's rubber band in the iOS theme and stretched like
 * Android 12's EdgeEffect in the Android one. A Menu's row shows its items in place under a row that leads back.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class MenuRows extends Region {

    /**
     * @param onChosen gets the item of a row after it fired, for the menu to close
     */
    MenuRows(Consumer<MenuItem> onChosen) {
        this.onChosen = onChosen;
        box.setManaged(false);
        getChildren().add(box);
        setClip(clip);
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
        // iOS's glass turns a touch held still into a right press and leaves out its release
        addEventFilter(TouchEvent.TOUCH_RELEASED, event -> lifted());
        addEventFilter(ScrollEvent.ANY, this::scrolled);
    }

    /**
     * Builds the rows, at rest at the top
     */
    void setItems(List<? extends MenuItem> items) {
        dispose();
        roots = List.copyOf(items);
        build();
    }

    private void build() {
        clear();
        android = MobileTheme.getPlatform() == MobileOs.ANDROID;
        if (!path.isEmpty()) {
            var back = new Row(path.get(path.size() - 1));
            back.back = true;
            box.rows().add(back);
        }
        for (MenuItem item : path.isEmpty() ? roots : List.copyOf(path.get(path.size() - 1).getItems())) {
            if (item instanceof SeparatorMenuItem separator) {
                // the stock menu shows the item's own Separator as the row
                if (separator.getContent() != null) {
                    bind(separator.getContent().visibleProperty(), item.visibleProperty());
                    box.rows().add(separator.getContent());
                }
            } else if (!(item instanceof CustomMenuItem custom) || custom.getContent() != null) {
                box.rows().add(new Row(item));
            }
        }
        requestLayout();
    }

    /**
     * Lets go of the items, whose properties the rows follow
     */
    void dispose() {
        for (int i = path.size() - 1; i >= 0; i--) {
            path.get(i).hide();
        }
        path.clear();
        roots = List.of();
        clear();
    }

    private void clear() {
        bounce.stop();
        held = false;
        past = 0;
        showOverscroll(0);
        activate(null);
        pressed = null;
        cleanup.forEach(Runnable::run);
        cleanup.clear();
        box.rows().clear();
        scroll = 0;
        reveal = -1;
    }

    /**
     * The row of the item in the middle of rows that scroll, as far as they go, at the next layout
     */
    void reveal(int index) {
        reveal = index;
        requestLayout();
    }

    /**
     * Lights the row under a finger that went down outside the menu, e.g. on the button that opened it
     *
     * @param sceneX of the finger, as sceneY
     */
    void slideOver(double sceneX, double sceneY) {
        activate(rowAt(sceneX, sceneY));
    }

    /**
     * Chooses the row that such a finger lifts on, like a tap on it
     */
    void liftOver(double sceneX, double sceneY) {
        Row row = rowAt(sceneX, sceneY);
        activate(null);
        if (row != null) {
            choose(row);
        }
    }

    // the row that shows at the point
    private Row rowAt(double sceneX, double sceneY) {
        if (!contains(sceneToLocal(sceneX, sceneY))) {
            return null;
        }
        for (Node node : box.rows()) {
            if (node instanceof Row row && row.isVisible() && row.contains(row.sceneToLocal(sceneX, sceneY))) {
                return row;
            }
        }
        return null;
    }

    private void pressed(MouseEvent event) {
        if (event.isSynthesized() && event.getButton() != MouseButton.PRIMARY) {
            // iOS's long press, the finger is still down
            event.consume();
            return;
        }
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
        // the finger catches a spring where it is
        bounce.stop();
        held = true;
        past = android ? overscroll : Scrolling.rubberBandOvershoot(overscroll, getHeight());
        pressed = rowAt(event.getSceneX(), event.getSceneY());
        activate(pressed);
    }

    private void dragged(MouseEvent event) {
        if (start == null) {
            return;
        }
        if (!moved && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            moved = true;
            activate(null);
            lastY = event.getSceneY();
        }
        if (moved) {
            scrollBy(lastY - event.getSceneY());
            lastY = event.getSceneY();
        }
    }

    private void released(MouseEvent event) {
        Row row = moved || start == null ? null : pressed;
        start = null;
        pressed = null;
        lifted();
        if (row != null && event.getButton() == MouseButton.PRIMARY) {
            choose(row);
        }
    }

    // springs the rows back to the edge from rest, jumps under reduced motion
    private void lifted() {
        activate(null);
        if (!held) {
            return;
        }
        held = false;
        past = 0;
        if (overscroll == 0) {
            return;
        }
        if (!Motion.isOn(this)) {
            showOverscroll(0);
            return;
        }
        side = Math.signum(overscroll);
        bounce.set(overscroll);
        bounce.animateTo(android ? Motion.STRETCH : Motion.BOUNCE, 0, 0);
    }

    // a touch screen's own would scroll the rows a second time, a mouse's wheel has no drag
    private void scrolled(ScrollEvent event) {
        if (!event.isDirect() && event.getEventType() == ScrollEvent.SCROLL && !event.isInertia()) {
            double to = Math.max(0, Math.min(scroll - event.getDeltaY(), maxScroll()));
            if (to != scroll) {
                scroll = to;
                requestLayout();
            }
        }
        event.consume();
    }

    // by the finger's pixels, positive toward the end, and past the edge where the rows stop
    private void scrollBy(double pixels) {
        if (past != 0) {
            // back toward the rows takes the overscroll first
            double next = past + pixels;
            if (next * past > 0) {
                past = next;
                showOverscroll(android ? past : Scrolling.rubberBand(past, getHeight()));
                return;
            }
            past = 0;
            showOverscroll(0);
            pixels = next;
        }
        double wanted = scroll + pixels;
        double to = Math.max(0, Math.min(wanted, maxScroll()));
        if (to != scroll) {
            scroll = to;
            requestLayout();
        }
        double rest = wanted - to;
        if (rest != 0 && Motion.isOn(this) && getHeight() > 0) {
            past = rest;
            showOverscroll(android ? past : Scrolling.rubberBand(past, getHeight()));
        }
    }

    private void bounced(double value) {
        // the stretch's spring passes the edge a little
        if (value * side < 0) {
            bounce.stop();
            showOverscroll(0);
        } else {
            showOverscroll(value);
        }
    }

    /**
     * @param value pixels past the end, negative past the start, the rows' offset on iOS and the stretch's
     *              pull on Android
     */
    private void showOverscroll(double value) {
        overscroll = value;
        if (!android) {
            box.setTranslateY(-value);
            return;
        }
        if (value == 0) {
            box.getTransforms().remove(stretch);
            box.setCache(false);
            box.setCacheHint(CacheHint.DEFAULT);
            return;
        }
        if (!box.getTransforms().contains(stretch)) {
            box.getTransforms().add(stretch);
            // a stretch repaints the rows at each scale, cached ones scale a texture, see Scrolling.cache
            box.setCacheHint(CacheHint.SCALE);
            box.setCache(true);
        }
        stretch.setY(1 + Scrolling.stretch(value, getHeight()));
        stretch.setPivotY(Scrolling.stretchPivot(value, scroll, getHeight()));
    }

    private void activate(Row row) {
        if (active != null) {
            active.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        active = row;
        if (row != null) {
            row.pseudoClassStateChanged(Gestures.ACTIVE, true);
        }
    }

    // as the stock menu's row: a check or radio item changes, the item fires, then the menu closes
    private void choose(Row row) {
        MenuItem item = row.item;
        if (item.isDisable()) {
            return;
        }
        if (row.back) {
            leave();
            return;
        }
        if (item instanceof Menu menu) {
            enter(menu);
            return;
        }
        if (item instanceof CheckMenuItem check) {
            check.setSelected(!check.isSelected());
        } else if (item instanceof RadioMenuItem radio) {
            radio.setSelected(radio.getToggleGroup() != null || !radio.isSelected());
        }
        item.fire();
        if (!(item instanceof CustomMenuItem custom) || custom.isHideOnClick()) {
            onChosen.accept(item);
        }
    }

    // TODO: UIMenu's and PopupMenu's submenu are not measured (B.57 section 7), neither the row that leads back
    // nor a transition. The items replace the rows in place.
    private void enter(Menu menu) {
        // tells the app, which may fill the items then
        menu.show();
        path.add(menu);
        build();
    }

    private void leave() {
        path.remove(path.size() - 1).hide();
        build();
    }

    private double maxScroll() {
        return Math.max(0, contentHeight() - getHeight());
    }

    private double contentHeight() {
        double height = 0;
        for (Node row : box.rows()) {
            if (row.isVisible()) {
                height += snapSizeY(row.prefHeight(-1));
            }
        }
        return height;
    }

    // the columns' widths, as the stock menu's computeVisualMetrics
    private void measure() {
        leftWidth = 0;
        graphicWidth = 0;
        labelWidth = 0;
        rightWidth = 0;
        for (Node node : box.rows()) {
            if (node instanceof Row row && row.isVisible()) {
                leftWidth = Math.max(leftWidth, width(row.left));
                graphicWidth = Math.max(graphicWidth, width(row.graphic));
                labelWidth = Math.max(labelWidth, width(row.label));
                rightWidth = Math.max(rightWidth, width(row.right));
            }
        }
    }

    private double width(Node part) {
        if (part == null) {
            return 0;
        }
        return snapSizeX(part.prefWidth(part.getContentBias() == Orientation.VERTICAL ? snapSizeY(part.prefHeight(-1)) : -1));
    }

    @Override
    protected double computeMinWidth(double height) {
        return 0;
    }

    @Override
    protected double computeMinHeight(double width) {
        return 0;
    }

    @Override
    protected double computePrefWidth(double height) {
        measure();
        double width = 0;
        for (Node row : box.rows()) {
            if (row.isVisible()) {
                width = Math.max(width, snapSizeX(row.prefWidth(-1)));
            }
        }
        return width;
    }

    @Override
    protected double computePrefHeight(double width) {
        return snapSizeY(contentHeight());
    }

    @Override
    protected void layoutChildren() {
        measure();
        double width = getWidth();
        double height = getHeight();
        double content = snapSizeY(contentHeight());
        if (reveal >= 0) {
            double y = 0;
            int index = 0;
            for (Node row : box.rows()) {
                if (row instanceof Row && index++ == reveal) {
                    scroll = y + snapSizeY(row.prefHeight(-1)) / 2 - height / 2;
                    break;
                }
                y += row.isVisible() ? snapSizeY(row.prefHeight(-1)) : 0;
            }
            reveal = -1;
        }
        scroll = snapPositionY(Math.max(0, Math.min(scroll, content - height)));
        box.resizeRelocate(0, -scroll, width, content);
        double y = 0;
        for (Node row : box.rows()) {
            if (row.isVisible()) {
                double rowHeight = snapSizeY(row.prefHeight(-1));
                row.resizeRelocate(0, y, snapSizeX(width), rowHeight);
                y += rowHeight;
            }
        }
        clip.setWidth(width);
        clip.setHeight(height);
    }

    /**
     * Rounds the rows' corners as the menu inside its padding, where a pressed row or a separator at an end
     * would show past the menu's corners
     *
     * @param radius [px]
     */
    void setCornerRadius(double radius) {
        clip.setArcWidth(2 * radius);
        clip.setArcHeight(2 * radius);
    }

    // until the rows let go of the items
    private <T> void bind(Property<T> property, ObservableValue<T> value) {
        property.bind(value);
        cleanup.add(property::unbind);
    }

    private void listen(ObservableValue<?> value, Runnable onChange) {
        InvalidationListener listener = observable -> onChange.run();
        value.addListener(listener);
        cleanup.add(() -> value.removeListener(listener));
        onChange.run();
    }

    // lays the rows out with their viewport
    private static final class Box extends Region {

        ObservableList<Node> rows() {
            return getChildren();
        }

        @Override
        protected void layoutChildren() {
        }

    }

    /**
     * One item, the stock menu's MenuItemContainer
     */
    private final class Row extends Region {

        Row(MenuItem item) {
            this.item = item;
            getStyleClass().addAll(item.getStyleClass());
            setId(item.getId());
            bind(visibleProperty(), item.visibleProperty());
            if (item instanceof CustomMenuItem custom) {
                getChildren().add(custom.getContent());
            } else {
                Node mark = item instanceof RadioMenuItem ? new Region() : item instanceof CheckMenuItem ? new StackPane() : null;
                if (mark != null) {
                    mark.getStyleClass().add(item instanceof RadioMenuItem ? "radio" : "check");
                    left = new StackPane(mark);
                    left.getStyleClass().add("left-container");
                    left.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
                    getChildren().add(left);
                }
                if (item.getGraphic() != null) {
                    graphic = new StackPane(item.getGraphic());
                    graphic.getStyleClass().add("graphic-container");
                    getChildren().add(graphic);
                }
                var text = new Label();
                text.setMnemonicParsing(item.isMnemonicParsing());
                text.setLabelFor(this);
                text.setMouseTransparent(true);
                bind(text.textProperty(), item.textProperty());
                bind(text.styleProperty(), item.styleProperty());
                label = text;
                getChildren().add(label);
                if (item instanceof Menu && !path.contains(item)) {
                    var arrow = new Region();
                    arrow.getStyleClass().add("arrow");
                    var container = new StackPane(arrow);
                    container.setMaxWidth(Math.max(arrow.prefWidth(-1), 10));
                    container.getStyleClass().add("right-container");
                    container.setMouseTransparent(true);
                    right = container;
                    getChildren().add(right);
                }
            }
            if (item instanceof RadioMenuItem radio) {
                setAccessibleRole(AccessibleRole.RADIO_MENU_ITEM);
                listen(radio.selectedProperty(), () -> pseudoClassStateChanged(CHECKED, radio.isSelected()));
            } else if (item instanceof CheckMenuItem check) {
                setAccessibleRole(AccessibleRole.CHECK_MENU_ITEM);
                listen(check.selectedProperty(), () -> pseudoClassStateChanged(CHECKED, check.isSelected()));
            } else {
                setAccessibleRole(item instanceof Menu ? AccessibleRole.MENU : AccessibleRole.MENU_ITEM);
            }
            listen(item.disableProperty(), () -> pseudoClassStateChanged(DISABLED, item.isDisable()));
        }

        @Override
        protected void layoutChildren() {
            double height = prefHeight(-1);
            double x = snappedLeftInset();
            if (left != null) {
                left.resize(left.prefWidth(-1), left.prefHeight(-1));
                positionInArea(left, x, 0, leftWidth, height, 0, HPos.LEFT, VPos.CENTER);
            }
            if (graphic != null) {
                graphic.resize(graphic.prefWidth(-1), graphic.prefHeight(-1));
                positionInArea(graphic, x + leftWidth, 0, graphicWidth, height, 0, HPos.LEFT, VPos.CENTER);
            }
            if (label != null) {
                label.resize(label.prefWidth(-1), label.prefHeight(-1));
                positionInArea(label, x + leftWidth + graphicWidth, 0, labelWidth, height, 0, HPos.LEFT, VPos.CENTER);
            }
            if (right != null) {
                right.resize(right.prefWidth(-1), right.prefHeight(-1));
                positionInArea(right, x + leftWidth + graphicWidth + labelWidth, 0, rightWidth, height, 0, HPos.RIGHT, VPos.CENTER);
            }
            if (item instanceof CustomMenuItem custom) {
                Node content = custom.getContent();
                content.resize(content.prefWidth(-1), content.prefHeight(-1));
                positionInArea(content, x, 0, getWidth(), height, 0, HPos.LEFT, VPos.CENTER);
            }
        }

        @Override
        protected double computePrefHeight(double width) {
            double height = 0;
            for (Node child : getChildren()) {
                height = Math.max(height, child.prefHeight(-1));
            }
            return snappedTopInset() + height + snappedBottomInset();
        }

        @Override
        protected double computePrefWidth(double height) {
            double content = item instanceof CustomMenuItem custom ? custom.getContent().prefWidth(-1) : 0;
            return snappedLeftInset() + Math.max(content, leftWidth + graphicWidth + labelWidth + rightWidth) + snappedRightInset();
        }

        @Override
        public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
            return switch (attribute) {
                case SELECTED -> item instanceof CheckMenuItem check ? check.isSelected()
                        : item instanceof RadioMenuItem radio && radio.isSelected();
                case TEXT -> item.getText();
                default -> super.queryAccessibleAttribute(attribute, parameters);
            };
        }

        private final MenuItem item;
        private Node left;
        private Node graphic;
        private Node label;
        private Node right;
        // leads from a submenu's items back to the rows it was in
        private boolean back;

    }

    private final Consumer<MenuItem> onChosen;
    private final Box box = new Box();
    private final Rectangle clip = new Rectangle();
    private final List<Runnable> cleanup = new ArrayList<>();
    private final SpringTransition bounce = new SpringTransition(BOUNCE_PRECISION, this::bounced);
    private final Scale stretch = new Scale();
    private List<? extends MenuItem> roots = List.of();
    // the submenus on the way to the one whose items show, none for the menu's own
    private final List<Menu> path = new ArrayList<>();
    private boolean android;
    private double leftWidth;
    private double graphicWidth;
    private double labelWidth;
    private double rightWidth;
    // [px] the rows' way up from rest
    private double scroll;
    private int reveal = -1;
    private Point2D start;
    private double lastY;
    private boolean moved;
    private boolean held;
    private Row pressed;
    private Row active;
    // finger pixels past the edge, positive past the end
    private double past;
    private double overscroll;
    private double side;

    private static final PseudoClass CHECKED = PseudoClass.getPseudoClass("checked");
    private static final PseudoClass DISABLED = PseudoClass.getPseudoClass("disabled");
    private static final double BOUNCE_PRECISION = 0.5;

}
