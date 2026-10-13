package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.PopupWindow;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ComboBox's own skin whose list a finger can scroll and then pick from. The stock skin hides the
 * list on every release, so the end of a drag that scrolled it closed it. The row under a finger that
 * has not moved is {@link Gestures#ACTIVE}, as in {@link MenuDrag}, since a touch leaves :hover on the
 * row it lifted from. The list drops like {@link DropDownChoiceBoxSkin}'s menu, clear of the system bars,
 * and opens on the selected item. For -mobile-motion ios it lies over the box as UIMenu over its button. With
 * a {@link MobileRoot} above the box it shows in the scene ({@link SceneMenu}), else in the stock popup's
 * window. The closed box is as wide as -mobile-width says ({@link BoxWidth}).
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ComboBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingComboBoxSkin<T> extends ComboBoxListViewSkin<T> {

    public ScrollingComboBoxSkin(ComboBox<T> control) {
        super(control);
        setHideOnClick(false);
        getPopupContent().addEventHandler(MouseEvent.MOUSE_PRESSED, onPressed);
        getPopupContent().addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getPopupContent().addEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onBoxPressed);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onBoxReleased);
        registerChangeListener(control.showingProperty(), obs -> {
            activate(null);
            if (!control.isShowing()) {
                control.localToSceneTransformProperty().removeListener(onBoxMoved);
            }
        });
        arrowButton = Skins.part(this, "arrow-button");
        registerChangeListener(control.itemsProperty(), obs -> longestItem.setItems(control.getItems()));
        registerChangeListener(control.converterProperty(), obs -> control.requestLayout());
        longestItem.setItems(control.getItems());
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The box alone for the selected value. For the longest item the stock skin's width, the wider of the box and
    // its list, with the list's as it was before it first opened: the list measures its rows in the box's style
    // until then and the visible ones in the popup's from then on, so the box grew once it had opened. And the box
    // as with the longest item in it, which is wider than that item's row.
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double stock = super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        var list = getPopupContent();
        boolean closed = !shownInScene && (list.getScene() == null || !(list.getScene().getWindow() instanceof PopupWindow));
        if (closed) {
            closedListWidth = list.prefWidth(height);
        }
        @SuppressWarnings("unchecked")
        var control = (ComboBox<T>) getSkinnable();
        // the box as ComboBoxBaseSkin measures it. getDisplayNode puts the value back into an editor that the user
        // is typing in.
        var display = control.isEditable() ? control.getEditor() : getDisplayNode();
        var arrow = arrowButton.getChildrenUnmodifiable().get(0);
        double around = leftInset + arrowButton.snappedLeftInset() + snapSizeX(arrow.prefWidth(-1)) + arrowButton.snappedRightInset() + rightInset;
        double box = around + (display == null ? 0 : display.prefWidth(height));
        if (width.get() == BoxWidth.SELECTED) {
            return box;
        }
        // the stock cells show the converter's text, an app's own may show anything
        double longestBox = display instanceof ListCell<?> cell && control.getButtonCell() == null && control.getCellFactory() == null
                ? around + cell.snappedLeftInset() + longestItem.textWidth(cell.getFont(), control.getConverter()) + cell.snappedRightInset()
                : 0;
        return Math.max(closed ? stock : Math.max(box, closedListWidth), longestBox);
    }

    @Override
    public void dispose() {
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_PRESSED, onPressed);
        getPopupContent().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onBoxPressed);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_RELEASED, onBoxReleased);
        getSkinnable().localToSceneTransformProperty().removeListener(onBoxMoved);
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        if (placed != null) {
            placed.anchorXProperty().removeListener(onPopupMoved);
            placed.anchorYProperty().removeListener(onPopupMoved);
            ((Region) getPopupContent()).heightProperty().removeListener(onMoved);
            ((Region) getPopupContent()).widthProperty().removeListener(onMoved);
        }
        activate(null);
        longestItem.dispose();
        super.dispose();
    }

    @Override
    public void show() {
        var list = (ListView<?>) getPopupContent();
        var root = MobileRoot.of(getSkinnable());
        if (root != null) {
            showInScene(root, list);
            return;
        }
        // before its first show, the list is in the combo's own scene
        if (list.getScene() != null && list.getScene().getWindow() instanceof PopupWindow popup && popup.isShowing()) {
            return;
        }
        if (shownInScene) {
            // back from the menu in the scene, a popup that showed before no longer has the list
            list.setManaged(false);
            if (placed != null && placed.getScene().getRoot() instanceof Pane bridge && list.getParent() != bridge) {
                bridge.getChildren().setAll(list);
            }
        }
        super.show();
        if (list.getScene().getWindow() instanceof PopupWindow popup && popup != placed) {
            // the stock skin moves the list again at the box's next layout (reconfigurePopup), and on the phones
            // the list gets its full height and width only after the show. By the anchor, which the window sets at
            // the end of a move: its x and y report a move only if something read them since place() set them.
            placed = popup;
            popup.anchorXProperty().addListener(onPopupMoved);
            popup.anchorYProperty().addListener(onPopupMoved);
            list.heightProperty().addListener(onMoved);
            list.widthProperty().addListener(onMoved);
        }
        place(list);
        revealSelected(list);
        // The stock skin follows the box's own layout only. A page that scrolls under the open list moves the box
        // too, as when the keyboard that lifted the page goes at the tap that opened the list.
        getSkinnable().localToSceneTransformProperty().addListener(onBoxMoved);
    }

    @Override
    public void hide() {
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        super.hide();
    }

    // With a MobileRoot above the box the list shows in the scene, in place of the stock popup's window. It takes
    // no focus as it does in its window: a box that loses the focus hides its list.
    private void showInScene(MobileRoot root, ListView<?> list) {
        var control = getSkinnable();
        if (sceneMenu == null) {
            sceneMenu = new SceneMenu(control, true, control::hide);
        }
        if (sceneMenu.isShowing()) {
            return;
        }
        shownInScene = true;
        // Out of the box first, where the stock skin keeps it unmanaged (JDK-8115587): the box and its page are not
        // laid out for it. The menu sizes it as its child.
        getChildren().remove(list);
        list.setManaged(true);
        list.setMinHeight(Region.USE_COMPUTED_SIZE);
        list.setPrefHeight(Region.USE_COMPUTED_SIZE);
        sceneMenu.show(root, list, motion.get() == Motion.Style.IOS);
        revealSelected(list);
    }

    private void boxPressed(MouseEvent event) {
        openAtPress = sceneMenu != null && sceneMenu.isShowing();
    }

    // The stock behavior opens the list at any release that finds it closed and leaves an open one open: in a
    // window the press beside it has closed it before the box sees the touch (JDK-8118434)
    private void boxReleased(MouseEvent event) {
        if (openAtPress) {
            openAtPress = false;
            getSkinnable().disarm();
            getSkinnable().hide();
            event.consume();
        }
    }

    private void boxMoved() {
        // read, so that it reports the next move
        getSkinnable().getLocalToSceneTransform();
        placeAgain();
    }

    // Below the box where the list fits, else above where it fits, else on the side with more room and as tall
    // as that room, as DropDownChoiceBoxSkin's menu. The stock skin only fixes it to the screen, whose visual
    // bounds include the system bars on Android.
    private void place(ListView<?> list) {
        var box = getSkinnable().localToScreen(getSkinnable().getLayoutBounds());
        if (box == null || !(list.getScene().getWindow() instanceof PopupWindow popup)) {
            return;
        }
        placing = true;
        try {
            // the stock fix knows only the screen, which includes the system bars on Android
            popup.setAutoFix(false);
            // the stock reconfigurePopup fixes the min height to the pref height of a list it found shorter
            list.setMinHeight(Region.USE_COMPUTED_SIZE);
            list.setPrefHeight(Region.USE_COMPUTED_SIZE);
            double height = snapSizeY(Math.min(list.prefHeight(-1), list.maxHeight(-1)));
            var area = DropDownChoiceBoxSkin.area(getSkinnable(), box);
            // UIMenu lies over its button, from the button's far edge toward the middle of the screen
            boolean over = motion.get() == Motion.Style.IOS;
            double below = area.getMaxY() - box.getMaxY();
            double above = box.getMinY() - area.getMinY();
            boolean down = over ? box.getCenterY() < area.getMinY() + area.getHeight() / 2
                    : height <= below || height > above && below >= above;
            double room = over ? area.getHeight() : Math.max(0, down ? below : above);
            if (height > room) {
                height = room;
                list.setMinHeight(height);
                list.setPrefHeight(height);
            }
            list.resize(list.getWidth(), height);
            list.layout();
            var shown = list.localToScreen(list.getLayoutBounds());
            double top = down ? box.getMaxY() : box.getMinY() - height;
            if (over) {
                // UIMenu's edge is the capsule's, which the theme draws inside the box
                var drawn = Skins.drawnOnScreen(getSkinnable());
                top = Math.max(area.getMinY(), Math.min(down ? drawn.getMinY() : drawn.getMaxY() - height, area.getMaxY() - height));
            }
            double left = Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(shown.getMinX(), area.getMaxX() - TextMenu.MARGIN - shown.getWidth()));
            // glass puts a window on whole px of the screen and reports that as a move, which is none to undo
            if (Math.abs(left - shown.getMinX()) < 1 && Math.abs(top - shown.getMinY()) < 1) {
                return;
            }
            // both from where it was, setX also puts y back at the anchor, which a move inside the window's own
            // updateWindow (the stock reconfigurePopup) leaves at the stock skin's spot
            double x = popup.getX() + left - shown.getMinX();
            double y = popup.getY() + top - shown.getMinY();
            popup.setX(x);
            popup.setY(y);
        } finally {
            placing = false;
        }
    }

    // after the stock skin or a late size moved the list
    private void placeAgain() {
        if (!placing && placed != null && placed.isShowing()) {
            place((ListView<?>) getPopupContent());
        }
    }

    // The selected item in the middle of the list, as far as its rows go, as DropDownChoiceBoxSkin's menu. The
    // stock skin leaves the list where it was, at the top on the first show.
    private void revealSelected(ListView<?> list) {
        var selection = ((ComboBox<?>) getSkinnable()).getSelectionModel();
        int index = selection == null ? -1 : selection.getSelectedIndex();
        if (index < 0 || !(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) {
            return;
        }
        flow.scrollToTop(index);
        flow.layout();
        var cell = flow.getVisibleCell(index);
        if (cell != null) {
            flow.scrollPixels(-(flow.getHeight() - cell.getHeight()) / 2);
        }
    }

    // a handler, so not a press that Scrolling's filter took to stop a fling
    private void pressed(MouseEvent event) {
        start = new Point2D(event.getSceneX(), event.getSceneY());
        activate(cellAt(event));
    }

    private void dragged(MouseEvent event) {
        if (start != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            start = null;
            activate(null);
        }
    }

    // a handler, after the cell has selected a tap, and after Scrolling's filter has seen the drag
    private void released(MouseEvent event) {
        start = null;
        activate(null);
        var list = (ListView<?>) getPopupContent();
        if (list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.scrolling().scrolledSincePress() || isOnScrollBar(event)) {
            return;
        }
        getSkinnable().hide();
        // the caret behind the picked text as in Android's AutoCompleteTextView, the editor's setText left it in front
        if (cellAt(event) instanceof ListCell<?> cell && !cell.isEmpty()
                && getSkinnable() instanceof ComboBox<?> combo && combo.isEditable()) {
            combo.getEditor().end();
        }
    }

    // JDK-8115969, as the stock skin's
    private boolean isOnScrollBar(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ScrollBar) {
                return true;
            }
        }
        return false;
    }

    private void activate(Node cell) {
        if (activeCell != null) {
            activeCell.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        activeCell = cell;
        if (cell != null) {
            cell.pseudoClassStateChanged(Gestures.ACTIVE, true);
        }
    }

    private Node cellAt(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ListCell<?>) {
                return node;
            }
        }
        return null;
    }

    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<MouseEvent> onBoxPressed = this::boxPressed;
    private final EventHandler<MouseEvent> onBoxReleased = this::boxReleased;
    private final InvalidationListener onMoved = observable -> placeAgain();
    private final ChangeListener<Number> onPopupMoved = (observable, old, value) -> placeAgain();
    private final InvalidationListener onBoxMoved = observable -> boxMoved();
    private final Region arrowButton;
    private final LongestItem<T> longestItem = new LongestItem<>(() -> getSkinnable().requestLayout());
    private final StyleableObjectProperty<BoxWidth> width = BoxWidth.property(this, getSkinnable(), WIDTH);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    // [px] the list's pref width while it was still in the box's scene
    private double closedListWidth;
    private PopupWindow placed;
    private boolean placing;
    // the menu in the scene, once the list showed there
    private SceneMenu sceneMenu;
    // from then on the list is the menu's or the popup's, never the box's again
    private boolean shownInScene;
    private boolean openAtPress;
    private Point2D start;
    private Node activeCell;

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<ComboBox<?>, BoxWidth> WIDTH = BoxWidth.metaData(
            control -> ((ScrollingComboBoxSkin<?>) control.getSkin()).width);
    private static final CssMetaData<ComboBox<?>, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((ScrollingComboBoxSkin<?>) control.getSkin()).motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(ComboBoxListViewSkin.getClassCssMetaData());
        list.add(WIDTH);
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
