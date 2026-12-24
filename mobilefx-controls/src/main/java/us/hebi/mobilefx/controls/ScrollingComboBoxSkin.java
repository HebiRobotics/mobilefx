package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.ActionEvent;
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

import java.util.List;

/**
 * The skin of a ComboBox with a list that a finger can scroll and then pick from. The stock skin hides the list on
 * every release, so it would also close at the end of a scroll.
 * <p>
 * The list opens at the selected item. It also closes when a screen reader selects a row. The row under a finger that
 * has not moved is {@link Gestures#ACTIVE}, as in {@link MenuRows}, because :hover stays on the row where a touch
 * lifted.
 * <p>
 * With a {@link MobileRoot} above the box, the list shows in the scene ({@link SceneMenu}). It drops down like the menu
 * of {@link DropDownChoiceBoxSkin}. With -mobile-motion ios, it lies over the box like a UIMenu over the button.
 * Without a MobileRoot, the list shows in the popup window of the stock skin.
 * <p>
 * The width of the closed box depends on -mobile-sizing-strategy ({@link SizingStrategy}). Public for the stylesheet, not API.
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
        getPopupContent().addEventHandler(ActionEvent.ACTION, onChosen);
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onBoxPressed);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onBoxReleased);
        registerChangeListener(control.showingProperty(), obs -> highlight(null));
        arrowButton = Skins.findPart(this, "arrow-button");
        registerChangeListener(control.itemsProperty(), obs -> widest.setItems(control.getItems()));
        registerChangeListener(control.converterProperty(), obs -> control.requestLayout());
        widest.setItems(control.getItems());
        if (control.isShowing()) {
            show();
        }
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // SELECTED is the width of the box alone with the selected value. WIDEST is the width of the stock skin, which is
    // the wider of the box and the list. However, the stock width changes when the list opens. Before that, the list
    // measures the rows in the style of the box, and afterwards it measures the visible rows in the style of the popup,
    // so the box would grow. This keeps the width of the list from before it first opened. WIDEST also includes the box
    // with the widest item in it, which is wider than the row of that item.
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
        // Measures the box like ComboBoxBaseSkin. An editable box uses the editor directly, because getDisplayNode puts
        // the value back into an editor while the user is typing.
        var display = control.isEditable() ? control.getEditor() : getDisplayNode();
        var arrow = arrowButton.getChildrenUnmodifiable().get(0);
        double around = leftInset + arrowButton.snappedLeftInset() + snapSizeX(arrow.prefWidth(-1)) + arrowButton.snappedRightInset() + rightInset;
        double box = around + (display == null ? 0 : display.prefWidth(height));
        if (width.get() == SizingStrategy.SELECTED) {
            return box;
        }
        // the stock cells show the text of the converter, but the cells of an app can show anything
        double longestBox = display instanceof ListCell<?> cell && control.getButtonCell() == null && control.getCellFactory() == null
                ? around + cell.snappedLeftInset() + widest.getWidestTextWidth(cell.getFont(), control.getConverter()) + cell.snappedRightInset()
                : 0;
        return Math.max(closed ? stock : Math.max(box, closedListWidth), longestBox);
    }

    @Override
    public void dispose() {
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_PRESSED, onPressed);
        getPopupContent().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        getPopupContent().removeEventHandler(ActionEvent.ACTION, onChosen);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onBoxPressed);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_RELEASED, onBoxReleased);
        if (sceneMenu != null) {
            sceneMenu.close();
        }
        highlight(null);
        widest.dispose();
        super.dispose();
    }

    @Override
    public void show() {
        // The stock constructor calls this for a box that is already showing, before the fields here are set. The
        // constructor of this class shows the list at the end.
        if (motion == null) {
            return;
        }
        var list = (ListView<?>) getPopupContent();
        var root = MobileRoot.of(getSkinnable());
        if (root != null) {
            showInScene(root, list);
            return;
        }
        // before it first shows, the list is in the scene of the combo box
        if (list.getScene() != null && list.getScene().getWindow() instanceof PopupWindow popup && popup.isShowing()) {
            return;
        }
        if (shownInScene) {
            // The list was in the menu in the scene before, so a popup that has shown earlier no longer contains the
            // list
            list.setManaged(false);
            if (bridge != null && list.getParent() != bridge) {
                bridge.getChildren().setAll(list);
            }
        }
        super.show();
        if (list.getScene().getWindow() instanceof PopupWindow popup && popup.getScene().getRoot() instanceof Pane pane) {
            bridge = pane;
        }
        revealSelected(list);
    }

    @Override
    public void hide() {
        if (sceneMenu != null) {
            sceneMenu.close();
        }
        super.hide();
    }

    // Shows the list in the scene instead of the popup window of the stock skin. It takes no focus, the same as in the
    // window. A box that loses the focus hides the list.
    private void showInScene(MobileRoot root, ListView<?> list) {
        var control = getSkinnable();
        if (sceneMenu == null) {
            sceneMenu = new SceneMenu(control, true, control::hide);
        }
        if (sceneMenu.isShowing()) {
            return;
        }
        shownInScene = true;
        // Take the list out of the box first, where the stock skin keeps it unmanaged (JDK-8115587). This way the box
        // and the page are not laid out for the list. The menu sizes the list as a child.
        getChildren().remove(list);
        list.setManaged(true);
        list.setMinHeight(Region.USE_COMPUTED_SIZE);
        list.setPrefHeight(Region.USE_COMPUTED_SIZE);
        sceneMenu.show(root, list, motion.get().isIos());
        revealSelected(list);
    }

    private void onBoxPressed(MouseEvent event) {
        openAtPress = sceneMenu != null && sceneMenu.isShowing();
    }

    // The stock behavior opens a closed list at any release, but it does not close an open list. With the popup window,
    // a press outside of the window closes the list before the box sees the touch (JDK-8118434).
    private void onBoxReleased(MouseEvent event) {
        if (openAtPress) {
            openAtPress = false;
            getSkinnable().disarm();
            getSkinnable().hide();
            event.consume();
        }
    }

    // Scrolls the selected item to the middle of the list as far as possible, like the menu of DropDownChoiceBoxSkin.
    // The stock skin does not scroll the list, so it would be at the top when it first shows.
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

    // a handler, so it does not see a press that the filter of FingerScroller consumed to stop a fling
    private void onMousePressed(MouseEvent event) {
        start = new Point2D(event.getSceneX(), event.getSceneY());
        highlight(findCellAt(event));
    }

    private void onMouseDragged(MouseEvent event) {
        if (start != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            start = null;
            highlight(null);
        }
    }

    // a handler, so it runs after a tap has selected the cell and after the filter of FingerScroller has seen the drag
    private void onMouseReleased(MouseEvent event) {
        start = null;
        highlight(null);
        var list = (ListView<?>) getPopupContent();
        if (list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.getScroller().hasScrolledSincePress() || isOnScrollBar(event)) {
            return;
        }
        getSkinnable().hide();
        // Put the caret after the selected text, like AutoCompleteTextView on Android. setText of the editor leaves it
        // in front.
        if (findCellAt(event) instanceof ListCell<?> cell && !cell.isEmpty()
                && getSkinnable() instanceof ComboBox<?> combo && combo.isEditable()) {
            combo.getEditor().end();
        }
    }

    // a screen reader selected a row (ScrollingListViewSkin), which comes without a release
    private void onChosen(ActionEvent event) {
        event.consume();
        getSkinnable().hide();
        if (getSkinnable() instanceof ComboBox<?> combo && combo.isEditable()) {
            combo.getEditor().end();
        }
    }

    // JDK-8115969, same as in the stock skin
    private boolean isOnScrollBar(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ScrollBar) {
                return true;
            }
        }
        return false;
    }

    private void highlight(Node cell) {
        if (activeCell != null) {
            activeCell.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        activeCell = cell;
        if (cell != null) {
            cell.pseudoClassStateChanged(Gestures.ACTIVE, true);
        }
    }

    private Node findCellAt(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ListCell<?>) {
                return node;
            }
        }
        return null;
    }

    private final EventHandler<MouseEvent> onPressed = this::onMousePressed;
    private final EventHandler<MouseEvent> onDragged = this::onMouseDragged;
    private final EventHandler<MouseEvent> onReleased = this::onMouseReleased;
    private final EventHandler<ActionEvent> onChosen = this::onChosen;
    private final EventHandler<MouseEvent> onBoxPressed = this::onBoxPressed;
    private final EventHandler<MouseEvent> onBoxReleased = this::onBoxReleased;
    private final Region arrowButton;
    private final WidestItemWidth<T> widest = new WidestItemWidth<>(() -> getSkinnable().requestLayout());
    private final StyleableObjectProperty<SizingStrategy> width = SizingStrategy.createProperty(this, getSkinnable(), WIDTH);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    // [px] the pref width of the list while it was still in the scene of the box
    private double closedListWidth;
    // the root of the stock popup, once the list showed in its window
    private Pane bridge;
    // the menu in the scene, once the list has been shown there
    private SceneMenu sceneMenu;
    // from then on the list belongs to the menu or to the popup, never to the box again
    private boolean shownInScene;
    private boolean openAtPress;
    private Point2D start;
    private Node activeCell;

    // the property belongs to the skin, and only the current skin of a control has it
    private static final CssMetaData<ComboBox<?>, SizingStrategy> WIDTH = SizingStrategy.createMetaData(
            control -> control.getSkin() instanceof ScrollingComboBoxSkin<?> skin ? skin.width : null);
    private static final CssMetaData<ComboBox<?>, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof ScrollingComboBoxSkin<?> skin ? skin.motion : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(ComboBoxListViewSkin.getClassCssMetaData(),
            WIDTH, MOTION);

}
