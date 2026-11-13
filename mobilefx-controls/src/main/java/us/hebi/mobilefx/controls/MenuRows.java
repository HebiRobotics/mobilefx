package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.property.Property;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableProperty;
import javafx.geometry.HPos;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The rows of a {@link SceneMenu} from a menu's items, with the parts, style classes and columns of the stock
 * ContextMenu's rows, so the themes' rules for those apply: a check or radio mark, the graphic, the text and a
 * submenu's arrow, each column as wide as its widest part, and a SeparatorMenuItem's line as a row of its own.
 * The row under a finger that has not moved is lit and chosen at the lift, a finger that moves scrolls rows
 * taller than their room as it scrolls a page ({@link Scrolling}): on with the platform's fling after the lift,
 * past their ends by UIScrollView's rubber band in the iOS theme and stretched like Android 12's EdgeEffect in
 * the Android one. A Menu's row shows its items in place under a row that leads back, UIMenu's child menu and the
 * in-place submenu of Views' PopupMenu, the rows cross-fading. With -mobile-trailing-marks the check and radio marks
 * sit at the rows' end, as Material's, and the text starts at the rows' start.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class MenuRows extends Region {

    /**
     * @param onChosen   gets the item of a row after it fired, for the menu to close
     * @param onReplaced after a submenu's rows took the place of the last ones, before the next layout
     */
    MenuRows(Consumer<MenuItem> onChosen, Runnable onReplaced) {
        this.onChosen = onChosen;
        this.onReplaced = onReplaced;
        getStyleClass().add("menu-rows");
        box.setManaged(false);
        viewport.setManaged(false);
        viewport.setClip(viewportClip);
        viewport.getChildren().add(box);
        getChildren().add(viewport);
        setClip(clip);
        // before the rows' own filters, which ask it whether a press caught the rows on their way
        scrolling = Scrolling.install(this);
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
        // iOS's glass turns a touch held still into a right press and leaves out its release
        addEventFilter(TouchEvent.TOUCH_RELEASED, event -> activate(null));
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
        if (!path.isEmpty()) {
            box.rows().add(new Row(path.get(path.size() - 1), true));
        }
        for (MenuItem item : path.isEmpty() ? roots : List.copyOf(path.get(path.size() - 1).getItems())) {
            if (item instanceof SeparatorMenuItem separator) {
                // the stock menu shows the item's own Separator as the row
                if (separator.getContent() != null) {
                    bind(separator.getContent().visibleProperty(), item.visibleProperty());
                    box.rows().add(separator.getContent());
                }
            } else if (!(item instanceof CustomMenuItem custom) || custom.getContent() != null) {
                var row = new Row(item, false);
                // a caption right after rows starts a section, which the iOS theme parts from them as UIMenu does
                row.pseudoClassStateChanged(AFTER_ROWS, isTitle(row) && !box.rows().isEmpty()
                        && box.rows().getLast() instanceof Row last && !last.back && !isTitle(last));
                box.rows().add(row);
            }
        }
        requestLayout();
    }

    private static boolean isTitle(Row row) {
        return row.getStyleClass().contains(SceneMenu.TITLE);
    }

    /**
     * Lets go of the items, whose properties the rows follow
     */
    void dispose() {
        for (int i = path.size() - 1; i >= 0; i--) {
            path.get(i).hide();
        }
        path.clear();
        scrolls.clear();
        stopFade();
        roots = List.of();
        clear();
    }

    private void clear() {
        scrolling.stop();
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
        Row row = rowAt(sceneX, sceneY);
        // UIMenu ticks for each row the finger comes onto
        if (row != null && row != active) {
            MobileTheme.haptic(MobileTheme.Haptic.SELECTION);
        }
        activate(row);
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
        // none for a press that caught the rows on their way
        pressed = scrolling.scrolledSincePress() ? null : rowAt(event.getSceneX(), event.getSceneY());
        activate(pressed);
    }

    // the drag itself is the scroller's, also past the ends and on after the lift
    private void dragged(MouseEvent event) {
        if (start != null && !moved && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            moved = true;
            activate(null);
        }
    }

    private void released(MouseEvent event) {
        Row row = moved || start == null || scrolling.scrolledSincePress() ? null : pressed;
        start = null;
        pressed = null;
        activate(null);
        if (row != null && event.getButton() == MouseButton.PRIMARY) {
            choose(row);
        }
    }

    // a touch screen's own would scroll the rows a second time, a mouse's wheel has no drag
    private void scrolled(ScrollEvent event) {
        if (!event.isDirect() && event.getEventType() == ScrollEvent.SCROLL && !event.isInertia()) {
            scrollPixels(-event.getDeltaY());
        }
        event.consume();
    }

    /**
     * Moves the rows as far as they go, for {@link Scrolling}
     *
     * @param pixels toward the end, negative toward the start
     * @return the pixels past an end that they could not move
     */
    double scrollPixels(double pixels) {
        double wanted = scroll + pixels;
        double to = Math.max(0, Math.min(wanted, maxScroll()));
        if (to != scroll) {
            scroll = to;
            requestLayout();
        }
        return wanted - to;
    }

    // [px] the rows' way up from rest
    double getScroll() {
        return scroll;
    }

    // what moves past an end
    Node getContent() {
        return box;
    }

    // what goes past an end, the rows as they show
    Node getViewport() {
        return viewport;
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
        if (row.isInert()) {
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

    // TODO: UIMenu's and PopupMenu's submenu are not measured. The items replace the rows in place
    // at their top, a cross-fade of 100 ms while the menu's height follows.
    private void enter(Menu menu) {
        // tells the app, which may change the items then
        menu.show();
        scrolls.add(scroll);
        path.add(menu);
        replace(0);
    }

    // back to the rows as they were scrolled
    private void leave() {
        path.remove(path.size() - 1).hide();
        replace(scrolls.remove(scrolls.size() - 1));
    }

    private void replace(double scroll) {
        stopFade();
        var last = Motion.isOn(this) && getWidth() > 0 && getHeight() > 0 ? picture() : null;
        build();
        this.scroll = scroll;
        onReplaced.run();
        if (last == null) {
            return;
        }
        getChildren().add(last);
        box.setOpacity(0);
        fade = new Transition() {
            {
                setCycleDuration(Motion.SHORT);
                setInterpolator(Interpolator.LINEAR);
            }

            @Override
            protected void interpolate(double fraction) {
                last.setOpacity(1 - fraction);
                box.setOpacity(fraction);
            }
        };
        fade.setOnFinished(event -> stopFade());
        fade.play();
    }

    // the rows as they show, which fade out while the next ones fade in
    private ImageView picture() {
        var window = getScene().getWindow();
        double scaleX = window == null ? 1 : window.getRenderScaleX();
        double scaleY = window == null ? 1 : window.getRenderScaleY();
        var parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(Transform.scale(scaleX, scaleY));
        var picture = new ImageView(snapshot(parameters, null));
        picture.setManaged(false);
        picture.setMouseTransparent(true);
        picture.setFitWidth(getWidth());
        picture.setFitHeight(getHeight());
        return picture;
    }

    private void stopFade() {
        if (fade != null) {
            fade.setOnFinished(null);
            fade.stop();
            fade = null;
        }
        getChildren().retainAll(viewport);
        box.setOpacity(1);
    }

    // [px] how far the rows scroll, 0 for rows that fit
    double maxScroll() {
        return Math.max(0, contentHeight() - getHeight());
    }

    private double contentHeight() {
        double height = 0;
        var rows = box.rows();
        for (int i = 0; i < rows.size(); i++) {
            Node row = rows.get(i);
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
        var rows = box.rows();
        for (int i = 0; i < rows.size(); i++) {
            // the row that leads back lays out its own
            if (rows.get(i) instanceof Row row && row.isVisible() && !row.back) {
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

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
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
        // not snapped itself, the last steps of a fling are less than a pixel
        scroll = Math.max(0, Math.min(scroll, content - height));
        box.resizeRelocate(0, -snapPositionY(scroll), width, content);
        double y = 0;
        var rows = box.rows();
        for (int i = 0; i < rows.size(); i++) {
            Node row = rows.get(i);
            if (row.isVisible()) {
                double rowHeight = snapSizeY(row.prefHeight(-1));
                row.resizeRelocate(0, y, snapSizeX(width), rowHeight);
                y += rowHeight;
            }
        }
        clip.setWidth(width);
        clip.setHeight(height);
        viewport.resize(width, height);
        viewportClip.setWidth(width);
        viewportClip.setHeight(height);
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

    private void listen(Observable value, Runnable onChange) {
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

        /**
         * @param back the row of the submenu whose items show, which leads back: its title after UIKit's chevron
         *             or Material's arrow, the one the theme shows
         */
        Row(MenuItem item, boolean back) {
            this.item = item;
            this.back = back;
            getStyleClass().addAll(item.getStyleClass());
            setId(item.getId());
            bind(visibleProperty(), item.visibleProperty());
            if (back) {
                getStyleClass().add("submenu-header");
                // inherits the orientation, a right-to-left menu mirrors it
                graphic = new StackPane(Icons.BACK.create(), Icons.ARROW_BACK.create());
                graphic.getStyleClass().add("graphic-container");
                getChildren().add(graphic);
            }
            if (item instanceof CustomMenuItem custom) {
                getChildren().add(custom.getContent());
            } else {
                Node mark = item instanceof RadioMenuItem ? new Region() : item instanceof CheckMenuItem ? new StackPane(checkMark()) : null;
                if (mark != null) {
                    mark.getStyleClass().add(item instanceof RadioMenuItem ? "radio" : "check");
                    left = new StackPane(mark);
                    left.getStyleClass().add("left-container");
                    left.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
                    getChildren().add(left);
                }
                if (item.getGraphic() != null && !back) {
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
                if (item instanceof Menu && !back) {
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
            } else if (item.getStyleClass().contains(SceneMenu.TITLE)) {
                // a section's caption, not a dimmed item
                setAccessibleRole(AccessibleRole.TEXT);
            } else if (back) {
                // UIKit reads "Back" and the title, the glyph says the first
                setAccessibleRole(AccessibleRole.BUTTON);
            } else {
                setAccessibleRole(item instanceof Menu ? AccessibleRole.MENU : AccessibleRole.MENU_ITEM);
            }
            listen(item.disableProperty(), () -> pseudoClassStateChanged(DISABLED, isInert()));
            if (item instanceof Menu menu && !back) {
                listen(menu.getItems(), () -> pseudoClassStateChanged(DISABLED, isInert()));
            }
        }

        // as a disabled item, also a submenu without items, which UIMenu dims
        boolean isInert() {
            return item.isDisable() || !back && item instanceof Menu menu && menu.getItems().isEmpty();
        }

        @Override
        protected void layoutChildren() {
            double height = prefHeight(-1);
            double x = snappedLeftInset();
            if (back) {
                double glyph = width(graphic);
                graphic.resize(graphic.prefWidth(-1), graphic.prefHeight(-1));
                positionInArea(graphic, x, 0, glyph, height, 0, HPos.LEFT, VPos.CENTER);
                label.resize(label.prefWidth(-1), label.prefHeight(-1));
                positionInArea(label, x + glyph, 0, width(label), height, 0, HPos.LEFT, VPos.CENTER);
                return;
            }
            boolean trailing = trailingMarks.get();
            // where the columns after the marks start
            double start = trailing ? x : x + leftWidth;
            if (left != null) {
                left.resize(left.prefWidth(-1), left.prefHeight(-1));
                positionInArea(left, trailing ? getWidth() - snappedRightInset() - leftWidth : x, 0, leftWidth, height, 0,
                        trailing ? HPos.RIGHT : HPos.LEFT, VPos.CENTER);
            }
            if (graphic != null) {
                graphic.resize(graphic.prefWidth(-1), graphic.prefHeight(-1));
                positionInArea(graphic, start, 0, graphicWidth, height, 0, HPos.LEFT, VPos.CENTER);
            }
            if (label != null) {
                label.resize(label.prefWidth(-1), label.prefHeight(-1));
                positionInArea(label, start + graphicWidth, 0, labelWidth, height, 0, HPos.LEFT, VPos.CENTER);
            }
            // a submenu's arrow at the row's end, as UIMenu's chevron and Material's trailing icon
            if (right != null) {
                right.resize(right.prefWidth(-1), right.prefHeight(-1));
                positionInArea(right, getWidth() - snappedRightInset() - rightWidth, 0, rightWidth, height, 0, HPos.RIGHT, VPos.CENTER);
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
            if (back) {
                return snappedLeftInset() + width(graphic) + width(label) + snappedRightInset();
            }
            double content = item instanceof CustomMenuItem custom ? custom.getContent().prefWidth(-1) : 0;
            return snappedLeftInset() + Math.max(content, leftWidth + graphicWidth + labelWidth + rightWidth) + snappedRightInset();
        }

        @Override
        public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
            return switch (attribute) {
                case SELECTED -> item instanceof CheckMenuItem check ? check.isSelected()
                        : item instanceof RadioMenuItem radio && radio.isSelected();
                case TEXT -> item.getText();
                // a section's caption is a disabled item that reads as a text
                case DISABLED -> isDisabled() || isInert() && !item.getStyleClass().contains(SceneMenu.TITLE);
                default -> super.queryAccessibleAttribute(attribute, parameters);
            };
        }

        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (action == AccessibleAction.FIRE) {
                choose(this);
            } else {
                super.executeAccessibleAction(action, parameters);
            }
        }

        private final MenuItem item;
        // leads from a submenu's items back to the rows it was in
        private final boolean back;
        private Node left;
        private Node graphic;
        private Node label;
        private Node right;

    }

    // the tick in a check box, as a CheckBox's
    private static Region checkMark() {
        var mark = new Region();
        mark.getStyleClass().add("mark");
        return mark;
    }

    private final Consumer<MenuItem> onChosen;
    private final Runnable onReplaced;
    private final Box box = new Box();
    private final Rectangle clip = new Rectangle();
    // the rows' own, which goes past an end inside the rounded clip
    private final Pane viewport = new Pane();
    private final Rectangle viewportClip = new Rectangle();
    private final List<Runnable> cleanup = new ArrayList<>();
    // the finger's drag, the fling after it and the rubber band or stretch past the ends, as a page's
    private final Scrolling scrolling;
    private List<? extends MenuItem> roots = List.of();
    // the submenus on the way to the one whose items show, none for the menu's own
    private final List<Menu> path = new ArrayList<>();
    // [px] the scroll of the rows of each submenu on the path when it was entered
    private final List<Double> scrolls = new ArrayList<>();
    // the last rows fading out over the next ones
    private Transition fade;
    private double leftWidth;
    private double graphicWidth;
    private double labelWidth;
    private double rightWidth;
    // [px] the rows' way up from rest
    private double scroll;
    private int reveal = -1;
    private Point2D start;
    private boolean moved;
    private Row pressed;
    private Row active;
    private final StyleableBooleanProperty trailingMarks = new SimpleStyleableBooleanProperty(TRAILING_MARKS, this, "trailingMarks") {
        @Override
        protected void invalidated() {
            for (Node node : box.rows()) {
                if (node instanceof Row row) {
                    row.requestLayout();
                }
            }
        }
    };

    private static final PseudoClass CHECKED = PseudoClass.getPseudoClass("checked");
    private static final PseudoClass DISABLED = PseudoClass.getPseudoClass("disabled");
    private static final PseudoClass AFTER_ROWS = PseudoClass.getPseudoClass("after-rows");
    private static final CssMetaData<MenuRows, Boolean> TRAILING_MARKS = new CssMetaData<>("-mobile-trailing-marks",
            StyleConverter.getBooleanConverter(), false) {
        @Override
        public boolean isSettable(MenuRows rows) {
            return !rows.trailingMarks.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(MenuRows rows) {
            return rows.trailingMarks;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(TRAILING_MARKS);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
