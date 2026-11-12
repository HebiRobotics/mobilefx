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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ComboBox's own skin whose list a finger can scroll and then pick from. The stock skin hides the
 * list on every release, so the end of a drag that scrolled it closed it. The row under a finger that
 * has not moved is {@link Gestures#ACTIVE}, as in {@link MenuRows}, since a touch leaves :hover on the
 * row it lifted from. The list opens on the selected item and closes on a screen reader's choice too. With a {@link MobileRoot} above the box it shows
 * in the scene ({@link SceneMenu}), where it drops like {@link DropDownChoiceBoxSkin}'s menu and for
 * -mobile-motion ios lies over the box as UIMenu over its button, else in the stock popup's window where the
 * stock skin puts it. The closed box is as wide as -mobile-width says ({@link BoxWidth}).
 * Public for the stylesheet, not API.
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
        registerChangeListener(control.showingProperty(), obs -> activate(null));
        arrowButton = Skins.part(this, "arrow-button");
        registerChangeListener(control.itemsProperty(), obs -> widest.setItems(control.getItems()));
        registerChangeListener(control.converterProperty(), obs -> control.requestLayout());
        widest.setItems(control.getItems());
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // The box alone for the selected value. For the widest item the stock skin's width, the wider of the box and
    // its list, with the list's as it was before it first opened: the list measures its rows in the box's style
    // until then and the visible ones in the popup's from then on, so the box grew once it had opened. And the box
    // as with the widest item in it, which is wider than that item's row.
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
                ? around + cell.snappedLeftInset() + widest.textWidth(cell.getFont(), control.getConverter()) + cell.snappedRightInset()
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
            sceneMenu.dismiss();
        }
        activate(null);
        widest.dispose();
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
            sceneMenu.dismiss();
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
        sceneMenu.show(root, list, motion.get() == Motion.Scheme.IOS);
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

    // a screen reader's choice of a row (ScrollingListViewSkin), which comes without a release
    private void chosen(ActionEvent event) {
        event.consume();
        getSkinnable().hide();
        if (getSkinnable() instanceof ComboBox<?> combo && combo.isEditable()) {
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
    private final EventHandler<ActionEvent> onChosen = this::chosen;
    private final EventHandler<MouseEvent> onBoxPressed = this::boxPressed;
    private final EventHandler<MouseEvent> onBoxReleased = this::boxReleased;
    private final Region arrowButton;
    private final WidestItem<T> widest = new WidestItem<>(() -> getSkinnable().requestLayout());
    private final StyleableObjectProperty<BoxWidth> width = BoxWidth.property(this, getSkinnable(), WIDTH);
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    // [px] the list's pref width while it was still in the box's scene
    private double closedListWidth;
    // the root of the stock popup, once the list showed in its window
    private Pane bridge;
    // the menu in the scene, once the list showed there
    private SceneMenu sceneMenu;
    // from then on the list is the menu's or the popup's, never the box's again
    private boolean shownInScene;
    private boolean openAtPress;
    private Point2D start;
    private Node activeCell;

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<ComboBox<?>, BoxWidth> WIDTH = BoxWidth.metaData(
            control -> control.getSkin() instanceof ScrollingComboBoxSkin<?> skin ? skin.width : null);
    private static final CssMetaData<ComboBox<?>, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof ScrollingComboBoxSkin<?> skin ? skin.motion : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(ComboBoxListViewSkin.getClassCssMetaData());
        list.add(WIDTH);
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
