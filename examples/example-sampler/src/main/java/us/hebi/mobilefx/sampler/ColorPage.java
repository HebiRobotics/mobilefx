package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.ThemeTokens;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * Shows the public color tokens of the theme as swatches with the resolved color ({@link ThemeTokens}). The tokens are
 * grouped into the roles, the platform colors, the tints, and the avatar colors. Each swatch looks up the token by name
 * in CSS, so it follows changes of the appearance.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class ColorPage {

    static Region create() {
        var groups = new LinkedHashMap<String, ListGroup>();
        for (String header : GROUPS) {
            groups.put(header, new ListGroup(header));
        }
        for (String token : ThemeTokens.ROLES) {
            groups.get(getGroupName(token.substring("-color-".length()))).getRows().add(createSwatch(token));
        }
        add(groups.get("Platform"), ThemeTokens.PLATFORM_COLORS);
        add(groups.get("Tints"), ThemeTokens.TINTS);
        add(groups.get("Avatar"), ThemeTokens.AVATAR_COLORS);
        var page = new VBox(groups.values().toArray(Node[]::new));
        page.getStyleClass().add(Styles.GROUPED);
        return page;
    }

    private static void add(ListGroup group, List<String> tokens) {
        for (String token : tokens) {
            group.getRows().add(createSwatch(token));
        }
    }

    private static String getGroupName(String name) {
        if (name.startsWith("surface")) {
            return "Surface";
        } else if (name.startsWith("on-")) {
            return "On colors";
        } else if (name.startsWith("primary")) {
            return "Primary";
        } else if (name.startsWith("secondary")) {
            return "Secondary";
        } else if (name.startsWith("inverse")) {
            return "Inverse";
        } else if (name.startsWith("error") || name.startsWith("success") || name.startsWith("warning")) {
            return "Status";
        } else if (name.startsWith("outline")) {
            return "Outline";
        }
        return "Scrim, shadow, and pressed";
    }

    private static ListItem createSwatch(String token) {
        var swatch = new Region();
        swatch.setMinSize(28, 28);
        swatch.setMaxSize(28, 28);
        if (ThemeTokens.AVATAR_COLORS.contains(token)) {
            // the avatar colors are only declared on an avatar. The style below overrides the fill and the shape.
            swatch.getStyleClass().add("avatar");
        }
        // with a hairline, so a token as light as the row is still visible
        swatch.setStyle("-fx-background-color: " + token + "; -fx-background-radius: 6px;"
                + " -fx-border-color: -color-outline-variant; -fx-border-radius: 6px;");
        var row = new ListItem();
        row.setLeading(swatch);
        row.setTitle(token);
        row.subtitleProperty().bind(Bindings.createStringBinding(() -> swatch.getBackground() != null
                && !swatch.getBackground().getFills().isEmpty()
                && swatch.getBackground().getFills().get(0).getFill() instanceof Color color ? formatColor(color) : "", swatch.backgroundProperty()));
        return row;
    }

    // #rrggbb, followed by the opacity if the color is translucent
    private static String formatColor(Color color) {
        String rgb = String.format(Locale.ROOT, "#%02x%02x%02x", toByteValue(color.getRed()), toByteValue(color.getGreen()), toByteValue(color.getBlue()));
        return color.isOpaque() ? rgb : rgb + String.format(Locale.ROOT, ", %.0f %%", 100 * color.getOpacity());
    }

    private static int toByteValue(double value) {
        return (int) Math.round(255 * value);
    }

    private ColorPage() {
    }

    private static final String[] GROUPS = {"Surface", "On colors", "Primary", "Secondary", "Inverse", "Status", "Outline",
            "Scrim, shadow, and pressed", "Platform", "Tints", "Avatar"};

}
