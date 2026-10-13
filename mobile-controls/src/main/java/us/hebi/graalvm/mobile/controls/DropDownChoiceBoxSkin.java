package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.skin.ChoiceBoxSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ChoiceBox's own skin whose menu drops below the box like a ComboBox's and a pull-down button's,
 * or opens above it where the screen has no room below, and stays clear of the system bars
 * ({@link MobileTheme#setSystemSafeArea}), scrolled to the selected item where it is taller than the
 * room. The stock skin lays the menu over the box with the selected item on it, as a desktop's popup
 * button does. For -mobile-motion ios it lies over the box as UIMenu over its button, like
 * {@link ScrollingComboBoxSkin}'s list. The closed box is as wide as -mobile-width says ({@link BoxWidth}).
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ChoiceBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DropDownChoiceBoxSkin<T> extends ChoiceBoxSkin<T> {

    public DropDownChoiceBoxSkin(ChoiceBox<T> control) {
        super(control);
        label = (Label) Skins.part(this, "label");
        openButton = Skins.part(this, "open-button");
        // The stock skin's shows its menu in a window over the box, which then drops. With a MobileRoot above the
        // box the menu shows in the scene instead.
        var stock = unregisterChangeListeners(control.showingProperty());
        registerChangeListener(control.showingProperty(), observable -> {
            var root = control.isShowing() ? MobileRoot.of(control) : null;
            if (root != null) {
                showInScene(root);
                return;
            }
            if (sceneMenu != null) {
                sceneMenu.hide();
            }
            stock.accept(observable);
            if (control.isShowing()) {
                drop();
            }
        });
        registerChangeListener(control.itemsProperty(), observable -> longest.setItems(control.getItems()));
        registerChangeListener(control.converterProperty(), observable -> control.requestLayout());
        longest.setItems(control.getItems());
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        longest.dispose();
        if (sceneMenu != null) {
            sceneMenu.hide();
        }
        super.dispose();
    }

    // The stock behavior opens the menu at any release that finds it closed, also at the one of a touch that went
    // down on the box of the open menu when something closed it since (JDK-8118434 for ComboBox)
    private void released(MouseEvent event) {
        if (openAtPress) {
            openAtPress = false;
            getSkinnable().hide();
            event.consume();
        }
    }

    // The stock skin takes the menu's min width, which made the box of a short item as wide as UIMenu and its shadow
    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (getSkinnable().getItems().isEmpty()) {
            return super.computeMinWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        return leftInset + label.minWidth(-1) + openButton.minWidth(-1) + rightInset;
    }

    // As wide as its label and arrow, the label with the selected item or as with its longest one. The stock skin
    // takes the menu window's width, shadow included, once the menu has a skin, so the box grew the first time it
    // opened, which a menu that drops below it does not need.
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (getSkinnable().getItems().isEmpty()) {
            return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        double width = 0;
        for (Node child : getChildren()) {
            width += child == label && this.width.get() == BoxWidth.LONGEST
                    ? Math.max(label.prefWidth(-1), label.snappedLeftInset()
                    + longest.textWidth(label.getFont(), getSkinnable().getConverter()) + label.snappedRightInset())
                    : child.prefWidth(-1);
        }
        return leftInset + width + rightInset;
    }

    // The label ends at the arrow, the stock skin lays it across the box under the arrow
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        super.layoutChildren(x, y, w, h);
        label.resize(Math.max(0, w - openButton.prefWidth(-1)), h);
    }

    private void showInScene(MobileRoot root) {
        var control = getSkinnable();
        if (sceneMenu == null) {
            sceneMenu = new SceneMenu(control, true, control::hide);
        }
        var selection = control.getSelectionModel();
        sceneMenu.show(root, items(), selection == null ? -1 : selection.getSelectedIndex(), motion.get() == Motion.Style.IOS);
    }

    // The box's items as the rows of the stock skin's menu, which keeps its own private
    private List<MenuItem> items() {
        var control = getSkinnable();
        var selection = control.getSelectionModel();
        var group = new ToggleGroup();
        var items = new ArrayList<MenuItem>();
        for (int i = 0; i < control.getItems().size(); i++) {
            T value = control.getItems().get(i);
            if (value instanceof SeparatorMenuItem separator) {
                items.add(separator);
            } else if (value instanceof Separator) {
                items.add(new SeparatorMenuItem());
            } else {
                var converter = control.getConverter();
                var item = new RadioMenuItem(converter != null ? converter.toString(value) : value == null ? "" : value.toString());
                item.setId("choice-box-menu-item");
                item.setMnemonicParsing(false);
                item.setToggleGroup(group);
                item.setSelected(selection != null && selection.getSelectedIndex() == i);
                int index = i;
                item.setOnAction(event -> {
                    if (control.getSelectionModel() != null) {
                        control.getSelectionModel().select(index);
                    }
                });
                items.add(item);
            }
        }
        return items;
    }

    // Below the box where the menu fits, else above where it fits, else on the side with more room and as
    // tall as that room, where it scrolls. For -mobile-motion ios over the box, as ScrollingComboBoxSkin's list.
    private void drop() {
        var box = getSkinnable().localToScreen(getSkinnable().getLayoutBounds());
        var menu = menu();
        if (box == null || menu == null || !(menu.getSkin().getNode() instanceof Region content)) {
            return;
        }
        menu.setAutoFix(true);
        // at least as wide as the box, as a ComboBox's list, up to the theme's max width
        content.setPrefWidth(Region.USE_COMPUTED_SIZE);
        content.setPrefWidth(Math.max(content.prefWidth(-1), box.getWidth()));
        content.setPrefHeight(Region.USE_COMPUTED_SIZE);
        double height = content.prefHeight(-1);
        var area = area(getSkinnable(), box);
        // UIMenu lies over its button, from the button's far edge toward the middle of the screen
        boolean over = motion.get() == Motion.Style.IOS;
        double below = area.getMaxY() - box.getMaxY();
        double above = box.getMinY() - area.getMinY();
        boolean down = over ? box.getCenterY() < area.getMinY() + area.getHeight() / 2
                : height <= below || height > above && below >= above;
        double room = over ? area.getHeight() : Math.max(0, down ? below : above);
        // also a menu that the stock content has cut to the screen's height, which is all the room of one over the box
        if (height >= room) {
            height = room;
            content.setPrefHeight(height);
            // the window keeps its height until the next pulse, where the stock fix would push it back over the bars
            menu.setAutoFix(false);
            revealSelected(menu, content, height);
        }
        // the anchor is the menu's top left corner, inside the window's room for the shadow. A menu of short
        // items is as wide as the theme's min width.
        double width = Math.max(content.minWidth(-1), content.prefWidth(-1));
        menu.setAnchorX(Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(box.getMinX(), area.getMaxX() - TextMenu.MARGIN - width)));
        double top = down ? box.getMaxY() : box.getMinY() - height;
        if (over) {
            // UIMenu's edge is the capsule's, which the theme draws inside the box
            var drawn = Skins.drawnOnScreen(getSkinnable());
            top = Math.max(area.getMinY(), Math.min(down ? drawn.getMinY() : drawn.getMaxY() - height, area.getMaxY() - height));
        }
        menu.setAnchorY(top);
    }

    // The selected item in the middle of a menu that scrolls, as far as its rows go
    private void revealSelected(ContextMenu menu, Region content, double height) {
        var selection = getSkinnable().getSelectionModel();
        int index = selection == null ? -1 : selection.getSelectedIndex();
        var rows = List.copyOf(content.lookupAll(".menu-item"));
        if (index < 0 || index >= rows.size()) {
            return;
        }
        // at its new height now, the window gives it that in the next pulse, so that it has its arrows to scroll by
        content.resize(content.prefWidth(-1), height);
        content.layout();
        var row = rows.get(index);
        var bounds = content.sceneToLocal(row.localToScene(row.getLayoutBounds()));
        MenuDrag.scroll(menu, height / 2 - bounds.getCenterY());
    }

    // The screen without what the system bars and a landscape cutout cover of the control's scene, Android's
    // visual bounds include them
    static Rectangle2D area(Node control, Bounds box) {
        var screens = Screen.getScreensForRectangle(box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight());
        var screen = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
        var safe = MobileTheme.getSafeArea(control);
        var scene = control.getScene();
        if (safe.equals(Insets.EMPTY) || scene == null || scene.getWindow() == null) {
            return screen;
        }
        double sceneX = scene.getWindow().getX() + scene.getX();
        double sceneY = scene.getWindow().getY() + scene.getY();
        double left = Math.max(screen.getMinX(), sceneX + safe.getLeft());
        double right = Math.min(screen.getMaxX(), sceneX + scene.getWidth() - safe.getRight());
        double top = Math.max(screen.getMinY(), sceneY + safe.getTop());
        double bottom = Math.min(screen.getMaxY(), sceneY + scene.getHeight() - safe.getBottom());
        return new Rectangle2D(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
    }

    // the stock skin's, which keeps it private
    private ContextMenu menu() {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == getSkinnable() && menu.getSkin() != null) {
                return menu;
            }
        }
        return null;
    }

    private final Label label;
    private final Region openButton;
    private final LongestItem<T> longest = new LongestItem<>(() -> getSkinnable().requestLayout());
    private final StyleableObjectProperty<BoxWidth> width = BoxWidth.property(this, getSkinnable(), WIDTH);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private final EventHandler<MouseEvent> onPressed = event -> openAtPress = getSkinnable().isShowing();
    private final EventHandler<MouseEvent> onReleased = this::released;
    private boolean openAtPress;
    // the menu in the scene, once it showed there
    private SceneMenu sceneMenu;

    // the property is the skin's, which only the current skin of a control has
    private static final CssMetaData<ChoiceBox<?>, BoxWidth> WIDTH = BoxWidth.metaData(
            control -> ((DropDownChoiceBoxSkin<?>) control.getSkin()).width);
    private static final CssMetaData<ChoiceBox<?>, Motion.Style> MOTION = Motion.styleMetaData(
            control -> ((DropDownChoiceBoxSkin<?>) control.getSkin()).motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(ChoiceBoxSkin.getClassCssMetaData());
        list.add(WIDTH);
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
