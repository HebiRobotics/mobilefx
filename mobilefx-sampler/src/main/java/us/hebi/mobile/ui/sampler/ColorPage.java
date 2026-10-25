package us.hebi.mobile.ui.sampler;

import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import us.hebi.mobile.ui.controls.ListGroup;
import us.hebi.mobile.ui.controls.ListItem;

import java.util.Locale;

/**
 * The themes' color tokens as swatches, each looked up by its name, so they follow the platform and the appearance
 * as they change, with the color they resolved to
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class ColorPage {

    static Region create() {
        var page = new VBox(
                group("Primary", "primary", "on-primary", "primary-container", "on-primary-container", "inverse-primary"),
                group("Surface", "surface", "on-surface", "on-surface-variant", "inverse-surface", "inverse-on-surface"),
                group("Containers", "surface-container-low", "surface-container", "surface-container-high",
                        "surface-container-highest", "secondary-container", "on-secondary-container"),
                group("Outline", "outline", "outline-variant"),
                group("Status", "error", "on-error", "success", "on-success", "warning", "on-warning"),
                group("Tints", "tint-red", "tint-orange", "tint-yellow", "tint-green", "tint-mint", "tint-teal", "tint-cyan",
                        "tint-blue", "tint-indigo", "tint-purple", "tint-pink", "tint-brown", "tint-gray"));
        page.getStyleClass().addAll("page", "grouped");
        return page;
    }

    private static ListGroup group(String header, String... tokens) {
        var group = new ListGroup(header);
        for (String token : tokens) {
            group.getRows().add(swatch("-color-" + token));
        }
        return group;
    }

    private static ListItem swatch(String token) {
        var swatch = new Region();
        swatch.setMinSize(28, 28);
        swatch.setMaxSize(28, 28);
        // outlined, so a token as light as the row still shows
        swatch.setStyle("-fx-background-color: " + token + "; -fx-background-radius: 6px;"
                + " -fx-border-color: -color-outline; -fx-border-radius: 6px;");
        var row = new ListItem(false);
        row.setLeading(swatch);
        row.setTitle(token);
        row.subtitleProperty().bind(Bindings.createStringBinding(() -> swatch.getBackground() != null
                && !swatch.getBackground().getFills().isEmpty()
                && swatch.getBackground().getFills().get(0).getFill() instanceof Color color ? web(color) : "", swatch.backgroundProperty()));
        return row;
    }

    // #rrggbb, with the alpha after it while translucent
    private static String web(Color color) {
        String rgb = String.format(Locale.ROOT, "#%02x%02x%02x", channel(color.getRed()), channel(color.getGreen()), channel(color.getBlue()));
        return color.isOpaque() ? rgb : rgb + String.format(Locale.ROOT, ", %.0f %%", 100 * color.getOpacity());
    }

    private static int channel(double value) {
        return (int) Math.round(255 * value);
    }

    private ColorPage() {
    }

}
