package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.skin.ChoiceBoxSkin;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * ChoiceBox's own skin whose menu shows in the scene with a {@link MobileRoot} above the box ({@link SceneMenu}). The
 * menu drops below the box like a ComboBox's and a pull-down button's, or opens above it without room below. For
 * -mobile-motion ios it lies over the box as UIMenu does over its button, like {@link ScrollingComboBoxSkin}'s list.
 * Without a root the stock skin shows its menu in a window over the box with the selected item on it, as a desktop's
 * popup button does. The closed box is as wide as set by -mobile-width ({@link BoxWidth}). With -mobile-group-titles
 * false the menu leaves out the groups' titles (a SeparatorMenuItem whose content has the style class title), as in
 * Material's menu, where only a divider separates the groups. Public for the stylesheet, not API.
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
        // The stock skin shows its menu in a window over the box. With a MobileRoot above the box the menu shows
        // in the scene instead.
        var stock = unregisterChangeListeners(control.showingProperty());
        registerChangeListener(control.showingProperty(), observable -> {
            var root = control.isShowing() ? MobileRoot.of(control) : null;
            if (root != null) {
                showInScene(root);
                return;
            }
            if (sceneMenu != null) {
                sceneMenu.dismiss();
            }
            stock.accept(observable);
        });
        registerChangeListener(control.itemsProperty(), observable -> widest.setItems(control.getItems()));
        registerChangeListener(control.converterProperty(), observable -> control.requestLayout());
        widest.setItems(control.getItems());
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
        widest.dispose();
        if (sceneMenu != null) {
            sceneMenu.dismiss();
        }
        super.dispose();
    }

    // The stock behavior opens the menu at any release that finds it closed. That includes the release of a touch that
    // went down on the box of the open menu, when something has closed the menu since (JDK-8118434 for ComboBox)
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

    // As wide as its label and arrow, with the label sized for the selected item or for the widest one. The stock
    // skin takes the menu window's width, shadow included, once the menu has a skin. So the box grew the first time it
    // opened, which a menu that drops below it does not need.
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (getSkinnable().getItems().isEmpty()) {
            return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        double width = 0;
        for (Node child : getChildren()) {
            width += child == label && this.width.get() == BoxWidth.WIDEST
                    ? Math.max(label.prefWidth(-1), label.snappedLeftInset()
                    + widest.textWidth(label.getFont(), getSkinnable().getConverter()) + label.snappedRightInset())
                    : child.prefWidth(-1);
        }
        return leftInset + width + rightInset;
    }

    // The label ends at the arrow. The stock skin lays it across the box under the arrow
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
        var items = items();
        // the selected item's row. The rows count neither the separators nor the titles among the box's items
        var choices = items.stream().filter(RadioMenuItem.class::isInstance).map(RadioMenuItem.class::cast).toList();
        int selected = IntStream.range(0, choices.size()).filter(i -> choices.get(i).isSelected()).findFirst().orElse(-1);
        sceneMenu.show(root, items, selected, motion.get() == Motion.Scheme.IOS);
    }

    // The box's items as the rows of the stock skin's menu, which keeps its own rows private
    private List<MenuItem> items() {
        var control = getSkinnable();
        var selection = control.getSelectionModel();
        var group = new ToggleGroup();
        var items = new ArrayList<MenuItem>();
        for (int i = 0; i < control.getItems().size(); i++) {
            T value = control.getItems().get(i);
            if (value instanceof SeparatorMenuItem separator) {
                if (groupTitles.get() || !isTitle(separator)) {
                    items.add(separator);
                }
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

    private static boolean isTitle(SeparatorMenuItem separator) {
        return separator.getContent() != null && separator.getContent().getStyleClass().contains(SceneMenu.TITLE);
    }

    private final Label label;
    private final Region openButton;
    private final WidestItem<T> widest = new WidestItem<>(() -> getSkinnable().requestLayout());
    private final StyleableObjectProperty<BoxWidth> width = BoxWidth.property(this, getSkinnable(), WIDTH);
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableBooleanProperty groupTitles = new SimpleStyleableBooleanProperty(GROUP_TITLES, this, "groupTitles", true);
    private final EventHandler<MouseEvent> onPressed = event -> openAtPress = getSkinnable().isShowing();
    private final EventHandler<MouseEvent> onReleased = this::released;
    private boolean openAtPress;
    // the menu in the scene, once it showed there
    private SceneMenu sceneMenu;

    // the property belongs to the skin, and only the current skin of a control has it
    private static final CssMetaData<ChoiceBox<?>, BoxWidth> WIDTH = BoxWidth.metaData(
            control -> control.getSkin() instanceof DropDownChoiceBoxSkin<?> skin ? skin.width : null);
    private static final CssMetaData<ChoiceBox<?>, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof DropDownChoiceBoxSkin<?> skin ? skin.motion : null);
    private static final CssMetaData<ChoiceBox<?>, Boolean> GROUP_TITLES = Css.bool("-mobile-group-titles", true,
            control -> control.getSkin() instanceof DropDownChoiceBoxSkin<?> skin ? skin.groupTitles : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(ChoiceBoxSkin.getClassCssMetaData(),
            WIDTH, MOTION, GROUP_TITLES);

}
