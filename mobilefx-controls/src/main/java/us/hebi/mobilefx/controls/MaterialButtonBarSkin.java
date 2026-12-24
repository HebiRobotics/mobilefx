package us.hebi.mobilefx.controls;

import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.skin.ButtonBarSkin;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * Arranges the buttons of a ButtonBar as in a Material 3 dialog. All buttons sit at the trailing edge, with the
 * dismissing actions before the confirming ones. Each button is as wide as the label. Buttons that do not fit side by
 * side go onto separate rows with the confirming one on top, as in the FlowRow of Compose's AlertDialog.
 * <p>
 * ButtonBar selects the order and the min width by the desktop OS, and makes the buttons equally wide. This skin
 * replaces that, but an order set by the app stays. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = ButtonBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialButtonBarSkin extends ButtonBarSkin {

    public MaterialButtonBarSkin(ButtonBar control) {
        super(control);
        previousOrder = control.getButtonOrder();
        if (ButtonBar.BUTTON_ORDER_WINDOWS.equals(previousOrder) || ButtonBar.BUTTON_ORDER_MAC_OS.equals(previousOrder)
                || ButtonBar.BUTTON_ORDER_LINUX.equals(previousOrder)) {
            control.setButtonOrder(BUTTON_ORDER);
        }
        previousMinWidth = control.getButtonMinWidth();
        control.setButtonMinWidth(BUTTON_MIN_WIDTH);
        control.getButtons().addListener(buttonsChanged);
        clearUniformWidths();
        // ButtonBarSkin sets the 10 px between the buttons in Java, so a user-agent stylesheet can't change them. The
        // constructor of ButtonBarSkin adds the row last, after any children that are left from the skin of the other
        // theme.
        row = getChildren().getLast() instanceof HBox box ? box : null;
        if (row != null) {
            row.setSpacing(BUTTON_SPACING);
        }
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double rowWidth = (width >= 0 ? width : getSkinnable().getWidth()) - leftInset - rightInset;
        var rows = splitIntoRows(rowWidth);
        if (rows.size() < 2) {
            // the height for this width, because a label that wraps takes more lines
            return rows.isEmpty() ? super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset)
                    : topInset + row.prefHeight(rowWidth) + bottomInset;
        }
        double height = row.snappedTopInset() + (rows.size() - 1) * ROW_SPACING + row.snappedBottomInset();
        for (List<Node> buttons : rows) {
            height += computeRowHeight(buttons, computeMaxButtonWidth(rowWidth));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        var rows = splitIntoRows(width);
        if (rows.size() > 1 != stacked) {
            // the dialog may have asked for the height before it had a width
            stacked = rows.size() > 1;
            getSkinnable().requestLayout();
        }
        // Buttons on separate rows are unmanaged, because the layout of the HBox would squeeze them side by side
        for (List<Node> buttons : rows) {
            buttons.forEach(button -> button.setManaged(!stacked));
        }
        if (!stacked) {
            return;
        }
        double top = row.snappedTopInset();
        double room = computeMaxButtonWidth(row.getWidth());
        for (List<Node> buttons : rows) {
            double right = row.getWidth() - row.snappedRightInset();
            double rowHeight = computeRowHeight(buttons, room);
            for (Node button : buttons) {
                double buttonWidth = Math.min(computeWidth(button), room);
                right -= buttonWidth;
                button.resizeRelocate(snapPositionX(right), snapPositionY(top), buttonWidth, computeHeight(button, buttonWidth));
                right -= BUTTON_SPACING;
            }
            top += rowHeight + ROW_SPACING;
        }
    }

    // Splits the visible buttons into rows. The first row starts with the confirming button, and each row is filled
    // from the trailing edge. There is only one row if all buttons fit.
    private List<List<Node>> splitIntoRows(double width) {
        var rows = new ArrayList<List<Node>>();
        if (row == null || width <= 0) {
            return rows;
        }
        var shown = row.getChildren().stream()
                .filter(node -> node.isVisible() && getSkinnable().getButtons().contains(node))
                .toList();
        // the padding of the row and the gaps from the button order (at the min width) leave less space for the buttons
        width -= row.snappedLeftInset() + row.snappedRightInset();
        for (Node node : row.getChildren()) {
            if (node.isManaged() && !getSkinnable().getButtons().contains(node)) {
                width -= snapSizeX(node.minWidth(-1)) + BUTTON_SPACING;
            }
        }
        List<Node> current = new ArrayList<>();
        double used = 0;
        for (Node button : shown.reversed()) {
            double buttonWidth = computeWidth(button);
            if (!current.isEmpty() && used + BUTTON_SPACING + buttonWidth > width) {
                rows.add(current);
                current = new ArrayList<>();
                used = 0;
            }
            used += (current.isEmpty() ? 0 : BUTTON_SPACING) + buttonWidth;
            current.add(button);
        }
        if (!current.isEmpty()) {
            rows.add(current);
        }
        return rows;
    }

    // as the HBox would size it, but at least the min size, such as the 48 dp target around the 40 dp button
    private double computeWidth(Node button) {
        return snapSizeX(Math.max(button.minWidth(-1), button.prefWidth(-1)));
    }

    // the height for a given width, because a label that wraps takes more lines
    private double computeHeight(Node button, double width) {
        return snapSizeY(Math.max(button.minHeight(width), button.prefHeight(width)));
    }

    private double computeRowHeight(List<Node> buttons, double room) {
        double height = 0;
        for (Node button : buttons) {
            height = Math.max(height, computeHeight(button, Math.min(computeWidth(button), room)));
        }
        return height;
    }

    // the max width of a button, which is the width of the row without the padding
    private double computeMaxButtonWidth(double rowWidth) {
        return snapSizeX(rowWidth - row.snappedLeftInset() - row.snappedRightInset());
    }

    @Override
    public void dispose() {
        if (BUTTON_ORDER.equals(getSkinnable().getButtonOrder())) {
            getSkinnable().setButtonOrder(previousOrder);
        }
        if (getSkinnable().getButtonMinWidth() == BUTTON_MIN_WIDTH) {
            getSkinnable().setButtonMinWidth(previousMinWidth);
        }
        getSkinnable().getButtons().removeListener(buttonsChanged);
        hugging.forEach(button -> ButtonBar.setButtonUniformSize(button, true));
        getSkinnable().getButtons().forEach(button -> button.setManaged(true));
        super.dispose();
    }

    // Turns off the uniform width of ButtonBar for the buttons, and clears the width that is already set
    private void clearUniformWidths() {
        for (Node button : getSkinnable().getButtons()) {
            if (ButtonBar.isButtonUniformSize(button)) {
                ButtonBar.setButtonUniformSize(button, false);
                hugging.add(button);
                if (button instanceof Region region) {
                    region.setPrefWidth(Region.USE_COMPUTED_SIZE);
                }
            }
            // ButtonBar only sets the min width when it orders the buttons
            if (button instanceof Region region) {
                region.setMinWidth(BUTTON_MIN_WIDTH);
            }
        }
    }

    private final HBox row;
    // whether the last layout put the buttons onto rows
    private boolean stacked;
    private final String previousOrder;
    private final double previousMinWidth;
    private final List<Node> hugging = new ArrayList<>();
    private final ListChangeListener<Node> buttonsChanged = change -> clearUniformWidths();

    // help at the leading edge, then cancel, no, and back before next, apply, yes, finish, and OK
    static final String BUTTON_ORDER = "L_HE+UCNBXAYIO_R";
    // The min width of a text button in a dialog of Material Components for Android (m3_btn_dialog_btn_min_width, from
    // memory). It fits the native dialog, where the text of OK ends 47 dp before the edge of the card. That is 24 dp
    // plus half of 64 - 18 dp.
    static final double BUTTON_MIN_WIDTH = 64;
    // between two buttons (m3_btn_dialog_btn_spacing, from memory), about 9 dp in a screenshot of the native dialog
    static final double BUTTON_SPACING = 8;
    // Compose's ButtonsCrossAxisSpacing of 8 dp less what the 48 dp target adds to the 40 dp button
    static final double ROW_SPACING = 0;

}
