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
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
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
import java.util.List;
import java.util.function.Consumer;

/**
 * The rows of a {@link SceneMenu} from a menu's items. They have the parts, style classes, and columns of the stock
 * ContextMenu's rows, so the themes' rules for those apply: a check or radio mark, the graphic, the text, and a
 * submenu's arrow. Each column is as wide as its widest part, and a SeparatorMenuItem's line is a row of its own.
 * The row under a finger that has not moved highlights and is chosen when the finger lifts. A finger that moves
 * scrolls rows taller than their room as it scrolls a page ({@link FingerScroller}). They fling on with the platform's
 * fling after the lift. Past their ends they stretch with UIScrollView's rubber band in the iOS theme. In the Android
 * theme they stretch like Android 12's EdgeEffect. A Menu's row shows its items in place under a row that leads back,
 * with the rows cross-fading, as UIMenu's child menu does. Views' PopupMenu shows its submenu in place the same way.
 * With -mobile-trailing-marks the check and radio marks sit at the rows' end, as in Material, and the text starts at
 * the rows' start.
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
        // before the rows' own filters, which ask it whether a press caught the rows while they moved
        scrolling = FingerScroller.install(this);
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
        // on iOS glass turns a touch that is held still into a right press and leaves out the release
        addEventFilter(TouchEvent.TOUCH_RELEASED, event -> highlight(null));
        addEventFilter(ScrollEvent.ANY, this::onScroll);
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
            box.getRows().add(new Row(path.get(path.size() - 1), true));
        }
        for (MenuItem item : path.isEmpty() ? roots : List.copyOf(path.get(path.size() - 1).getItems())) {
            if (item instanceof SeparatorMenuItem separator) {
                // the stock menu shows the item's own Separator as the row
                if (separator.getContent() != null) {
                    bind(separator.getContent().visibleProperty(), item.visibleProperty());
                    box.getRows().add(separator.getContent());
                }
            } else if (!(item instanceof CustomMenuItem custom) || custom.getContent() != null) {
                var row = new Row(item, false);
                // a title right after rows starts a section, which the iOS theme separates from the rows like UIMenu
                row.pseudoClassStateChanged(AFTER_ROWS, isTitle(row) && !box.getRows().isEmpty()
                        && box.getRows().getLast() instanceof Row last && !last.back && !isTitle(last));
                box.getRows().add(row);
            }
        }
        requestLayout();
    }

    private static boolean isTitle(Row row) {
        return row.getStyleClass().contains(SceneMenu.TITLE);
    }

    /**
     * Stops following the items' properties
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
        highlight(null);
        pressed = null;
        cleanup.forEach(Runnable::run);
        cleanup.clear();
        box.getRows().clear();
        scroll = 0;
        reveal = -1;
    }

    /**
     * Scrolls the row of the item to the middle of rows that scroll, as far as they go, at the next layout
     */
    void reveal(int index) {
        reveal = index;
        requestLayout();
    }

    /**
     * Highlights the row under a finger that went down outside the menu, such as on the button that opened it
     *
     * @param sceneX of the finger, as sceneY
     */
    void highlightRowAt(double sceneX, double sceneY) {
        Row row = findRowAt(sceneX, sceneY);
        // UIMenu ticks for each row the finger moves onto
        if (row != null && row != active) {
            MobileTheme.playHaptic(MobileTheme.Haptic.SELECTION);
        }
        highlight(row);
    }

    /**
     * Chooses the row that such a finger lifts on, like a tap on it
     */
    void chooseRowAt(double sceneX, double sceneY) {
        Row row = findRowAt(sceneX, sceneY);
        highlight(null);
        if (row != null) {
            choose(row);
        }
    }

    // the visible row at the point
    private Row findRowAt(double sceneX, double sceneY) {
        if (!contains(sceneToLocal(sceneX, sceneY))) {
            return null;
        }
        for (Node node : box.getRows()) {
            if (node instanceof Row row && row.isVisible() && row.contains(row.sceneToLocal(sceneX, sceneY))) {
                return row;
            }
        }
        return null;
    }

    private void onMousePressed(MouseEvent event) {
        if (event.isSynthesized() && event.getButton() != MouseButton.PRIMARY) {
            // iOS's long press, while the finger is still down
            event.consume();
            return;
        }
        start = new Point2D(event.getSceneX(), event.getSceneY());
        moved = false;
        // no row for a press that caught the rows while they moved
        pressed = scrolling.hasScrolledSincePress() ? null : findRowAt(event.getSceneX(), event.getSceneY());
        highlight(pressed);
    }

    // the scroller handles the drag, including past the ends and after the lift
    private void onMouseDragged(MouseEvent event) {
        if (start != null && !moved && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            moved = true;
            highlight(null);
        }
    }

    private void onMouseReleased(MouseEvent event) {
        Row row = moved || start == null || scrolling.hasScrolledSincePress() ? null : pressed;
        start = null;
        pressed = null;
        highlight(null);
        if (row != null && event.getButton() == MouseButton.PRIMARY) {
            choose(row);
        }
    }

    // Direct scroll events come from a touch screen and would scroll the rows a second time. The wheel of a mouse has
    // no drag.
    private void onScroll(ScrollEvent event) {
        if (!event.isDirect() && event.getEventType() == ScrollEvent.SCROLL && !event.isInertia()) {
            scrollPixels(-event.getDeltaY());
        }
        event.consume();
    }

    /**
     * Moves the rows as far as they go, for {@link FingerScroller}
     *
     * @param pixels toward the end, negative toward the start
     * @return the pixels past an end that they could not move
     */
    double scrollPixels(double pixels) {
        double wanted = scroll + pixels;
        double to = Math.max(0, Math.min(wanted, getMaxScroll()));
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

    private void highlight(Row row) {
        if (active != null) {
            active.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        active = row;
        if (row != null) {
            row.pseudoClassStateChanged(Gestures.ACTIVE, true);
        }
    }

    // as the stock menu's row: a check or radio item changes, the item fires, and then the menu closes
    private void choose(Row row) {
        MenuItem item = row.item;
        if (row.isInert()) {
            return;
        }
        if (row.back) {
            closeSubmenu();
            return;
        }
        if (item instanceof Menu menu) {
            openSubmenu(menu);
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

    // UIMenu's and PopupMenu's submenu are not measured. The items replace the rows in place at their top, with a
    // cross-fade of 100 ms while the menu's height follows.
    private void openSubmenu(Menu menu) {
        // tells the app, which may then change the items
        menu.show();
        scrolls.add(scroll);
        path.add(menu);
        replace(0);
    }

    // back to the rows as they were scrolled
    private void closeSubmenu() {
        path.remove(path.size() - 1).hide();
        replace(scrolls.remove(scrolls.size() - 1));
    }

    private void replace(double scroll) {
        stopFade();
        var last = Motion.isAnimated(this) && getWidth() > 0 && getHeight() > 0 ? createPicture() : null;
        build();
        this.scroll = scroll;
        onReplaced.run();
        if (last == null) {
            return;
        }
        getChildren().add(last);
        box.setOpacity(0);
        fade = Motion.createTransition(Motion.SHORT, Interpolator.LINEAR, fraction -> {
            last.setOpacity(1 - fraction);
            box.setOpacity(fraction);
        });
        fade.setOnFinished(event -> stopFade());
        fade.play();
    }

    // a picture of the current rows, which fades out while the next ones fade in
    private ImageView createPicture() {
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

    // [px] how far the rows can scroll, 0 if they fit
    double getMaxScroll() {
        return Math.max(0, computeContentHeight() - getHeight());
    }

    private double computeContentHeight() {
        double height = 0;
        var rows = box.getRows();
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
        var rows = box.getRows();
        for (int i = 0; i < rows.size(); i++) {
            // the row that leads back lays out its own
            if (rows.get(i) instanceof Row row && row.isVisible() && !row.back) {
                leftWidth = Math.max(leftWidth, computePartWidth(row.left));
                graphicWidth = Math.max(graphicWidth, computePartWidth(row.graphic));
                labelWidth = Math.max(labelWidth, computePartWidth(row.label));
                rightWidth = Math.max(rightWidth, computePartWidth(row.right));
            }
        }
    }

    private double computePartWidth(Node part) {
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
        for (Node row : box.getRows()) {
            if (row.isVisible()) {
                width = Math.max(width, snapSizeX(row.prefWidth(-1)));
            }
        }
        return width;
    }

    @Override
    protected double computePrefHeight(double width) {
        return snapSizeY(computeContentHeight());
    }

    @Override
    protected void layoutChildren() {
        measure();
        double width = getWidth();
        double height = getHeight();
        double content = snapSizeY(computeContentHeight());
        if (reveal >= 0) {
            double y = 0;
            int index = 0;
            for (Node row : box.getRows()) {
                if (row instanceof Row && index++ == reveal) {
                    scroll = y + snapSizeY(row.prefHeight(-1)) / 2 - height / 2;
                    break;
                }
                y += row.isVisible() ? snapSizeY(row.prefHeight(-1)) : 0;
            }
            reveal = -1;
        }
        // not snapped itself, since the last steps of a fling are less than a pixel
        scroll = Math.max(0, Math.min(scroll, content - height));
        box.resizeRelocate(0, -snapPositionY(scroll), width, content);
        double y = 0;
        var rows = box.getRows();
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
     * Rounds the rows' corners as the menu's inside its padding. Otherwise a pressed row or a separator at an end
     * would show past the menu's corners
     *
     * @param radius [px]
     */
    void setCornerRadius(double radius) {
        clip.setArcWidth(2 * radius);
        clip.setArcHeight(2 * radius);
    }

    // until the rows stop following the items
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

        ObservableList<Node> getRows() {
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
         * @param back the row of the submenu whose items show, which leads back. It shows the submenu's title after
         *             UIKit's chevron or Material's arrow, whichever the theme shows
         */
        Row(MenuItem item, boolean back) {
            this.item = item;
            this.back = back;
            getStyleClass().addAll(item.getStyleClass());
            setId(item.getId());
            bind(visibleProperty(), item.visibleProperty());
            if (back) {
                getStyleClass().add("submenu-header");
                // inherits the orientation, so a right-to-left menu mirrors it
                graphic = Icons.createBackArrow();
                graphic.getStyleClass().add("graphic-container");
                getChildren().add(graphic);
            }
            if (item instanceof CustomMenuItem custom) {
                getChildren().add(custom.getContent());
            } else {
                Node mark = item instanceof RadioMenuItem ? new Region() : item instanceof CheckMenuItem ? new StackPane(createCheckMark()) : null;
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
                // UIKit reads "Back" and the title. The glyph stands for "Back"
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
                double glyph = computePartWidth(graphic);
                graphic.resize(graphic.prefWidth(-1), graphic.prefHeight(-1));
                positionInArea(graphic, x, 0, glyph, height, 0, HPos.LEFT, VPos.CENTER);
                label.resize(label.prefWidth(-1), label.prefHeight(-1));
                positionInArea(label, x + glyph, 0, computePartWidth(label), height, 0, HPos.LEFT, VPos.CENTER);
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
                return snappedLeftInset() + computePartWidth(graphic) + computePartWidth(label) + snappedRightInset();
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

    // the check mark, the same as in a CheckBox
    private static Region createCheckMark() {
        var mark = new Region();
        mark.getStyleClass().add("mark");
        return mark;
    }

    private final Consumer<MenuItem> onChosen;
    private final Runnable onReplaced;
    private final Box box = new Box();
    private final Rectangle clip = new Rectangle();
    // the rows' own viewport, which goes past an end inside the rounded clip
    private final Pane viewport = new Pane();
    private final Rectangle viewportClip = new Rectangle();
    private final List<Runnable> cleanup = new ArrayList<>();
    // the finger's drag, the fling after it, and the rubber band or stretch past the ends, as on a page
    private final FingerScroller scrolling;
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
            for (Node node : box.getRows()) {
                if (node instanceof Row row) {
                    row.requestLayout();
                }
            }
        }
    };

    private static final PseudoClass CHECKED = PseudoClass.getPseudoClass("checked");
    private static final PseudoClass DISABLED = PseudoClass.getPseudoClass("disabled");
    private static final PseudoClass AFTER_ROWS = PseudoClass.getPseudoClass("after-rows");
    private static final CssMetaData<MenuRows, Boolean> TRAILING_MARKS = Css.createBoolean("-mobile-trailing-marks", false,
            rows -> rows.trailingMarks);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            TRAILING_MARKS);

}
