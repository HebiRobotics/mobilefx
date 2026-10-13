package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.skin.ButtonBarSkin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ButtonBar's own skin for the buttons of a Material 3 dialog: the dismissing actions before the
 * confirming ones, all at the trailing edge. ButtonBar picks its order by the desktop OS, which this
 * replaces, an order that the app set stays.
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
    }

    @Override
    public void dispose() {
        if (BUTTON_ORDER.equals(getSkinnable().getButtonOrder())) {
            getSkinnable().setButtonOrder(previousOrder);
        }
        super.dispose();
    }

    private final String previousOrder;

    // help at the leading edge, then cancel, no and back before next, apply, yes, finish and OK
    static final String BUTTON_ORDER = "L_HE+UCNBXAYIO_R";

}
