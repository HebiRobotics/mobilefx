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
 * ButtonBar's own skin for the buttons of a Material 3 dialog: the dismissing actions before the confirming ones, all
 * at the trailing edge, each as wide as its label. Buttons that do not fit side by side go onto rows below, with the
 * confirming one on top, as in the FlowRow of Compose's AlertDialog. ButtonBar picks its order and the least width by
 * the desktop OS and makes the buttons equally wide. This skin replaces that, but an order set by the app stays.
 * Public for the stylesheet, not API.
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
        hugLabels();
        // ButtonBarSkin's row, whose 10 px between the buttons are set in Java, out of a user-agent stylesheet's reach.
        // ButtonBarSkin's constructor adds the row last, after the children that the other theme's skin may have left.
        row = getChildren().getLast() instanceof HBox box ? box : null;
        if (row != null) {
            row.setSpacing(BUTTON_SPACING);
        }
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double rowWidth = (width >= 0 ? width : getSkinnable().getWidth()) - leftInset - rightInset;
        var rows = rows(rowWidth);
        if (rows.size() < 2) {
            // the row's for the width, since at that width a label that wraps takes more lines
            return rows.isEmpty() ? super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset)
                    : topInset + row.prefHeight(rowWidth) + bottomInset;
        }
        double height = row.snappedTopInset() + (rows.size() - 1) * ROW_SPACING + row.snappedBottomInset();
        for (List<Node> buttons : rows) {
            height += rowHeight(buttons, room(rowWidth));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        super.layoutChildren(x, y, width, height);
        var rows = rows(width);
        if (rows.size() > 1 != stacked) {
            // a dialog that asked before it had a width
            stacked = rows.size() > 1;
            getSkinnable().requestLayout();
        }
        // the buttons out of the row's own layout while they are on rows, since that layout would squeeze them side by
        // side
        for (List<Node> buttons : rows) {
            buttons.forEach(button -> button.setManaged(!stacked));
        }
        if (!stacked) {
            return;
        }
        double top = row.snappedTopInset();
        double room = room(row.getWidth());
        for (List<Node> buttons : rows) {
            double right = row.getWidth() - row.snappedRightInset();
            double rowHeight = rowHeight(buttons, room);
            for (Node button : buttons) {
                double buttonWidth = Math.min(width(button), room);
                right -= buttonWidth;
                button.resizeRelocate(snapPositionX(right), snapPositionY(top), buttonWidth, height(button, buttonWidth));
                right -= BUTTON_SPACING;
            }
            top += rowHeight + ROW_SPACING;
        }
    }

    // The shown buttons from the confirming one on, each row filled from the trailing edge, and one row while they fit
    private List<List<Node>> rows(double width) {
        var rows = new ArrayList<List<Node>>();
        if (row == null || width <= 0) {
            return rows;
        }
        var shown = row.getChildren().stream()
                .filter(node -> node.isVisible() && getSkinnable().getButtons().contains(node))
                .toList();
        // what the row leaves them: its padding, and the gaps from the button order at their least width
        width -= row.snappedLeftInset() + row.snappedRightInset();
        for (Node node : row.getChildren()) {
            if (node.isManaged() && !getSkinnable().getButtons().contains(node)) {
                width -= snapSizeX(node.minWidth(-1)) + BUTTON_SPACING;
            }
        }
        List<Node> current = new ArrayList<>();
        double used = 0;
        for (Node button : shown.reversed()) {
            double buttonWidth = width(button);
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

    // as the row would size it, at least its least size, such as the 48 dp target around the 40 dp button
    private double width(Node button) {
        return snapSizeX(Math.max(button.minWidth(-1), button.prefWidth(-1)));
    }

    // at its width, at most the row's own, where a label that wraps takes more lines
    private double height(Node button, double width) {
        return snapSizeY(Math.max(button.minHeight(width), button.prefHeight(width)));
    }

    private double rowHeight(List<Node> buttons, double room) {
        double height = 0;
        for (Node button : buttons) {
            height = Math.max(height, height(button, Math.min(width(button), room)));
        }
        return height;
    }

    // what a button on a row of its own may take, the row's width without its padding
    private double room(double rowWidth) {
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

    // Takes the buttons out of ButtonBar's uniform width and clears the width it left on them
    private void hugLabels() {
        for (Node button : getSkinnable().getButtons()) {
            if (ButtonBar.isButtonUniformSize(button)) {
                ButtonBar.setButtonUniformSize(button, false);
                hugging.add(button);
                if (button instanceof Region region) {
                    region.setPrefWidth(Region.USE_COMPUTED_SIZE);
                }
            }
            // ButtonBar puts its least width on the buttons only when it orders them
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
    private final ListChangeListener<Node> buttonsChanged = change -> hugLabels();

    // help at the leading edge, then cancel, no and back before next, apply, yes, finish and OK
    static final String BUTTON_ORDER = "L_HE+UCNBXAYIO_R";
    // a dialog's text button in Material Components for Android (m3_btn_dialog_btn_min_width, from memory), which
    // fits the native dialog: the text of its OK ends 47 dp before the card's edge, 24 dp and half of 64 - 18 dp
    static final double BUTTON_MIN_WIDTH = 64;
    // between two of them (m3_btn_dialog_btn_spacing, from memory), about 9 dp in the native dialog's shot
    static final double BUTTON_SPACING = 8;
    // Compose's ButtonsCrossAxisSpacing of 8 dp less what the 48 dp target adds to the 40 dp button
    static final double ROW_SPACING = 0;

}
