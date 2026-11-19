package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.RichTooltip;
import us.hebi.mobilefx.controls.Tip;

/**
 * Rich tooltips that a long press on their button shows: one at the top that has no room above and goes below
 * its button, one whose action names itself in a row, and one with a caret, which the snapshots show open. Below
 * them a Tip that its button shows three times at most, or until its action
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class TipsPage {

    static Region create() {
        var below = new Button("Hold, no room above");
        below.setTooltip(new RichTooltip("Below its button", "A card that does not fit above its button shows below it."));

        var last = new ListItem();
        last.setTitle("Last action");
        last.setValue("None");

        var withAction = new Button("Hold for a rich tooltip");
        withAction.setTooltip(tip("Save for later", last));

        var withCaret = new Button("Hold for one with a caret");
        var caret = tip("Points at its button", last);
        caret.setCaretVisible(true);
        withCaret.setTooltip(caret);
        withCaret.setId(SamplerPages.OPEN);

        var tip = new Tip("sampler.tips.gains");
        tip.setTitle("Keep your gains");
        tip.setText("Save a module's gains to apply them to the next module you connect.");
        tip.setActionText("Got it");
        tip.setMaxDisplayCount(3);
        var showTip = new Button("Show the tip");
        showTip.setOnAction(event -> tip.show(showTip));
        var shown = new ListItem();
        shown.setTitle("Tip");
        shown.valueProperty().bind(Bindings.createStringBinding(() -> tip.isInvalidated()
                ? "invalidated" : "shown " + tip.getDisplayCount() + " of 3", tip.displayCountProperty(), tip.invalidatedProperty()));

        // room above the two below for their cards
        var room = new Region();
        room.setMinHeight(200);
        return SamplerPages.column(below, room, withAction, last, withCaret, showTip, shown);
    }

    private static RichTooltip tip(String title, ListItem last) {
        var tip = new RichTooltip(title, "Keep a module's gains to apply them to the next module you connect.");
        tip.setActionText("Learn more");
        tip.setOnAction(event -> last.setValue(title));
        return tip;
    }

}
