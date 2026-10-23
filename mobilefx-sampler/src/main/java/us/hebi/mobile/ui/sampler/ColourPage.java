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
 * The themes' colour tokens as swatches, each looked up by its name, so they follow the platform and the appearance
 * as they change, with the colour they resolved to
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class ColourPage {

    static Region create() {
        var page = new VBox(
                group("Accent", "accent", "accent-fg", "accent-emphasis", "accent-muted", "accent-subtle", "fg-on-accent"),
                group("Foreground", "fg-default", "fg-muted", "fg-subtle", "fg-emphasis"),
                group("Background", "bg-default", "bg-subtle", "bg-inset", "bg-overlay"),
                group("Border", "border-default", "border-muted", "border-subtle"),
                group("Neutral", "neutral-emphasis-plus", "neutral-emphasis", "neutral-muted", "neutral-subtle"),
                group("Success", "success-fg", "success-emphasis", "success-muted", "success-subtle"),
                group("Warning", "warning-fg", "warning-emphasis", "warning-muted", "warning-subtle"),
                group("Danger", "danger-fg", "danger-emphasis", "danger-muted", "danger-subtle"),
                group("Base", "base-0", "base-1", "base-2", "base-3", "base-4", "base-5", "base-6", "base-7", "base-8", "base-9"));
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
                + " -fx-border-color: -color-border-default; -fx-border-radius: 6px;");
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

    private ColourPage() {
    }

}
