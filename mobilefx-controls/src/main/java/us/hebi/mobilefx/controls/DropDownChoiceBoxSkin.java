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
 * Skin for a ChoiceBox that shows the menu in the scene if there is a {@link MobileRoot} above the box
 * ({@link SceneMenu}). The menu opens below the box like for a ComboBox or a pull-down button, or above it if there is
 * no room below. With -mobile-motion ios the menu lies over the box, like UIMenu in UIKit and the list of
 * {@link ScrollingComboBoxSkin}. Without a root the stock skin shows the menu in a window, with the selected item over
 * the box like a popup button on a desktop.
 * <p>
 * -mobile-sizing-strategy sets the width of the closed box ({@link SizingStrategy}). With -mobile-group-titles false the menu leaves
 * out the titles of the groups, because Material only separates groups with a divider. A title is a SeparatorMenuItem
 * with content that has the style class title.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ChoiceBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class DropDownChoiceBoxSkin<T> extends ChoiceBoxSkin<T> {

    public DropDownChoiceBoxSkin(ChoiceBox<T> control) {
        super(control);
        label = (Label) Skins.findPart(this, "label");
        openButton = Skins.findPart(this, "open-button");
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
                sceneMenu.close();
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
            sceneMenu.close();
        }
        super.dispose();
    }

    // The stock behavior opens the menu at any release while the menu is closed. This includes a touch that went down
    // on the box while the menu was open, if something closed the menu in the meantime (JDK-8118434 for ComboBox).
    private void onMouseReleased(MouseEvent event) {
        if (openAtPress) {
            openAtPress = false;
            getSkinnable().hide();
            event.consume();
        }
    }

    // the stock skin uses the min width of the menu, which made the box of a short item as wide as UIMenu with its
    // shadow
    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (getSkinnable().getItems().isEmpty()) {
            return super.computeMinWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        return leftInset + label.minWidth(-1) + openButton.minWidth(-1) + rightInset;
    }

    // As wide as the label and the arrow, with the label sized for the selected item or for the widest one. The stock
    // skin uses the width of the menu window including the shadow once the menu has a skin, so the box grew the first
    // time it opened. The box does not have to be that wide for a menu that opens below it.
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (getSkinnable().getItems().isEmpty()) {
            return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }
        double width = 0;
        for (Node child : getChildren()) {
            width += child == label && this.width.get() == SizingStrategy.WIDEST
                    ? Math.max(label.prefWidth(-1), label.snappedLeftInset()
                    + widest.getWidestTextWidth(label.getFont(), getSkinnable().getConverter()) + label.snappedRightInset())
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
        var items = createMenuItems();
        // the row of the selected item, without counting the separators and the titles among the items of the box
        var choices = items.stream().filter(RadioMenuItem.class::isInstance).map(RadioMenuItem.class::cast).toList();
        int selected = IntStream.range(0, choices.size()).filter(i -> choices.get(i).isSelected()).findFirst().orElse(-1);
        sceneMenu.show(root, items, selected, motion.get().isIos());
    }

    // the items of the box as menu items, because the stock skin keeps the rows of its menu private
    private List<MenuItem> createMenuItems() {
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
    private final WidestItemWidth<T> widest = new WidestItemWidth<>(() -> getSkinnable().requestLayout());
    private final StyleableObjectProperty<SizingStrategy> width = SizingStrategy.createProperty(this, getSkinnable(), WIDTH);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableBooleanProperty groupTitles = new SimpleStyleableBooleanProperty(GROUP_TITLES, this, "groupTitles", true);
    private final EventHandler<MouseEvent> onPressed = event -> openAtPress = getSkinnable().isShowing();
    private final EventHandler<MouseEvent> onReleased = this::onMouseReleased;
    private boolean openAtPress;
    // the menu in the scene, once it showed there
    private SceneMenu sceneMenu;

    // the property belongs to the skin, and only the current skin of a control has it
    private static final CssMetaData<ChoiceBox<?>, SizingStrategy> WIDTH = SizingStrategy.createMetaData(
            control -> control.getSkin() instanceof DropDownChoiceBoxSkin<?> skin ? skin.width : null);
    private static final CssMetaData<ChoiceBox<?>, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof DropDownChoiceBoxSkin<?> skin ? skin.motion : null);
    private static final CssMetaData<ChoiceBox<?>, Boolean> GROUP_TITLES = Css.createBoolean("-mobile-group-titles", true,
            control -> control.getSkin() instanceof DropDownChoiceBoxSkin<?> skin ? skin.groupTitles : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(ChoiceBoxSkin.getClassCssMetaData(),
            WIDTH, MOTION, GROUP_TITLES);

}
