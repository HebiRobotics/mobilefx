package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.CardGrid;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.Locale;

/**
 * Every icon of {@link Icons} with the name below. A phone shows four icons in a row.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class IconsPage {

    static Region create() {
        var grid = new CardGrid();
        grid.setHgap(0);
        grid.setVgap(16);
        grid.setPadding(new Insets(16, 8, 16, 8));
        for (Icons icon : Icons.values()) {
            var name = TextRole.CAPTION_1.createLabel(icon.name().toLowerCase(Locale.ROOT));
            name.getStyleClass().add(Styles.TEXT_MUTED);
            var tile = new VBox(8, icon.create(), name);
            tile.setAlignment(Pos.TOP_CENTER);
            tile.setAccessibleText(icon.getText());
            grid.getChildren().add(tile);
        }
        var name = (Label) grid.getChildren().getFirst().lookup("." + Styles.TEXT_MUTED);
        grid.minColumnWidthProperty().bind(name.fontProperty().map(font -> COLUMN_EMS * font.getSize()));
        return grid;
    }

    // as wide as the longest name, arrow_circle_up
    private static final double COLUMN_EMS = 7.1;

    private IconsPage() {
    }

}
