package us.hebi.mobilefx.controls;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Arranges the buttons of a ButtonBar like the actions of UIAlertController on iOS 27. Up to two buttons sit side by
 * side with equal widths, and the dismissing button comes first. Three or more buttons are stacked over the full width,
 * with the dismissing one last and the rest in the order the app added them. Two buttons are also stacked if a title
 * does not fit into half of the width.
 * <p>
 * ButtonBar selects an order for the desktop OS, and this skin replaces that order. An order set by the app stays. The
 * theme sets the gaps on the grid ("container"). Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = ButtonBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CupertinoButtonBarSkin extends SkinBase<ButtonBar> {

    public CupertinoButtonBarSkin(ButtonBar control) {
        super(control);
        container.getStyleClass().add("container");
        getChildren().add(container);
        control.getButtons().addListener(buttonsChanged);
        registerChangeListener(control.buttonOrderProperty(), obs -> arrange());
        arrange();
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        if (width >= 0) {
            fitSideBySide(width - leftInset - rightInset);
            // the height for this width, because a title that wraps takes more lines
            return topInset + container.prefHeight(width - leftInset - rightInset) + bottomInset;
        }
        return super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        fitSideBySide(width);
        super.layoutChildren(x, y, width, height);
    }

    // Stacks two buttons if a title does not fit into half of the width, and only rearranges them when that changes
    private void fitSideBySide(double width) {
        var buttons = container.getChildren();
        if (buttons.size() != 2) {
            return;
        }
        double column = (width - container.snappedLeftInset() - container.snappedRightInset() - container.getHgap()) / 2;
        boolean fits = buttons.stream().allMatch(button -> button.prefWidth(-1) <= column);
        if (fits == stackedForWidth) {
            stackedForWidth = !fits;
            arrange();
        }
    }

    @Override
    public void dispose() {
        getSkinnable().getButtons().removeListener(buttonsChanged);
        getChildren().remove(container);
        super.dispose();
    }

    private void arrange() {
        String order = getSkinnable().getButtonOrder();
        boolean desktop = ButtonBar.BUTTON_ORDER_WINDOWS.equals(order) || ButtonBar.BUTTON_ORDER_MAC_OS.equals(order)
                || ButtonBar.BUTTON_ORDER_LINUX.equals(order);
        var buttons = desktop ? new ArrayList<>(getSkinnable().getButtons()) : sortButtons(order);
        boolean stacked = buttons.size() > 2 || buttons.size() == 2 && stackedForWidth;
        if (desktop) {
            // A stack ends with No and then Cancel. A row starts with Cancel and then No.
            Comparator<Node> dismissingLast = Comparator.comparingInt(CupertinoButtonBarSkin::getDismissRank);
            buttons.sort(stacked ? dismissingLast : dismissingLast.reversed());
        }
        container.getChildren().clear();
        container.getColumnConstraints().clear();
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i) instanceof Region region) {
                region.setMaxWidth(Double.MAX_VALUE);
            }
            container.add(buttons.get(i), stacked ? 0 : i, stacked ? i : 0);
        }
        int columns = stacked ? 1 : buttons.size();
        for (int i = 0; i < columns; i++) {
            var column = new ColumnConstraints();
            column.setPercentWidth(100.0 / columns);
            container.getColumnConstraints().add(column);
        }
    }

    // Sorts by the letters of the order and ignores the gaps, as in ButtonBarSkin. Buttons of the same kind stay in the
    // order of the bar. With BUTTON_ORDER_NONE all buttons stay in the order of the bar.
    private List<Node> sortButtons(String order) {
        var buttons = new ArrayList<Node>();
        if (order.isEmpty()) {
            buttons.addAll(getSkinnable().getButtons());
        }
        for (char letter : order.toUpperCase().toCharArray()) {
            for (Node button : getSkinnable().getButtons()) {
                var data = ButtonBar.getButtonData(button);
                if ((data == null ? ButtonBar.ButtonData.OTHER : data).getTypeCode().charAt(0) == letter && !buttons.contains(button)) {
                    buttons.add(button);
                }
            }
        }
        return buttons;
    }

    // 2 for Cancel, 1 for No and similar buttons, and 0 for the rest
    private static int getDismissRank(Node button) {
        var data = ButtonBar.getButtonData(button);
        return data == ButtonBar.ButtonData.CANCEL_CLOSE ? 2 : data != null && data.isCancelButton() ? 1 : 0;
    }

    private final GridPane container = new GridPane();
    private final ListChangeListener<Node> buttonsChanged = change -> arrange();
    // whether two buttons stack because a title does not fit beside the other
    private boolean stackedForWidth;

}
