package us.hebi.mobilefx.controls;

import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.control.RadioButton;
import javafx.scene.control.skin.RadioButtonSkin;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * RadioButton's own skin as a row of a UIKit list with a single choice: the text at the leading edge and the mark
 * ("radio") at the trailing edge. The iOS theme draws the mark as a checkmark on the selected row. Public for the
 * stylesheet, not API.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = RadioButton.class, classes = {CheckmarkRadioButtonSkin.class, RadioButtonSkin.class}, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CheckmarkRadioButtonSkin extends RadioButtonSkin {

    public CheckmarkRadioButtonSkin(RadioButton control) {
        super(control);
        radio = Skins.findPart(this, "radio");
    }

    // RadioButtonSkin's with the sides swapped. The text takes what the mark leaves
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double radioWidth = snapSizeX(radio.prefWidth(-1));
        double radioHeight = snapSizeY(radio.prefHeight(-1));
        layoutLabelInArea(x, y, width - radioWidth, height, getSkinnable().getAlignment());
        radio.resize(radioWidth, radioHeight);
        positionInArea(radio, x + width - radioWidth, y, radioWidth, height, 0, HPos.CENTER, VPos.CENTER);
    }

    private final Region radio;

}
