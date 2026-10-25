package us.hebi.mobile.ui.sampler;

import javafx.beans.binding.Bindings;
import javafx.css.CssParser;
import javafx.css.Declaration;
import javafx.css.Rule;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import us.hebi.mobile.ui.controls.ListGroup;
import us.hebi.mobile.ui.controls.ListItem;
import us.hebi.mobile.ui.controls.MobileTheme;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The color tokens on the root of the platform's stylesheet as swatches, grouped as the roles, the controls' tokens and
 * the tints, each looked up by its name, so they follow the appearance as it changes, with the color they resolved to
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
        for (String token : rootTokens()) {
            groups.get(group(token.substring("-color-".length()))).getRows().add(swatch(token));
        }
        groups.values().removeIf(group -> group.getRows().isEmpty());
        var page = new VBox(groups.values().toArray(Node[]::new));
        page.getStyleClass().addAll("page", "grouped");
        return page;
    }

    // the -color- declarations on .root, light and dark, in the stylesheet's order
    private static Set<String> rootTokens() {
        var tokens = new LinkedHashSet<String>();
        try {
            var url = URI.create(MobileTheme.getStylesheet(MobileTheme.getPlatform())).toURL();
            for (Rule rule : new CssParser().parse(url).getRules()) {
                if (rule.getSelectors().stream().anyMatch(selector -> selector.toString().equals("*.root"))) {
                    rule.getDeclarations().stream().map(Declaration::getProperty)
                            .filter(property -> property.startsWith("-color-")).forEach(tokens::add);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return tokens;
    }

    private static String group(String name) {
        if (name.startsWith("tint-")) {
            return "Tints";
        } else if (!ROLE.matcher(name).matches()) {
            return "Controls";
        } else if (name.startsWith("surface")) {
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
        return "Scrim and shadow";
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

    private static final Pattern ROLE = Pattern.compile(
            "(on-)?(surface|primary|secondary|tertiary|inverse|error|success|warning|outline|scrim|shadow)(-.+)?");
    private static final String[] GROUPS = {"Surface", "On colors", "Primary", "Secondary", "Inverse", "Status", "Outline",
            "Scrim and shadow", "Controls", "Tints"};

}
