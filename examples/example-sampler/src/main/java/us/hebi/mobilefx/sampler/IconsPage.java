package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.Locale;

/**
 * Every glyph of {@link Icons} over its name, four to a row at phone width
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class IconsPage {

    static Region create() {
        var grid = new TilePane(0, 16);
        grid.setPrefTileWidth(88);
        grid.setTileAlignment(Pos.TOP_CENTER);
        grid.setPadding(new Insets(16));
        for (Icons icon : Icons.values()) {
            var name = new Label(icon.name().toLowerCase(Locale.ROOT));
            name.getStyleClass().addAll(TextRole.CAPTION.getStyleClass(), Styles.TEXT_MUTED);
            var tile = new VBox(8, icon.create(), name);
            tile.setAlignment(Pos.TOP_CENTER);
            tile.setAccessibleText(icon.getText());
            grid.getChildren().add(tile);
        }
        grid.getStyleClass().add("page");
        return grid;
    }

    private IconsPage() {
    }

}
