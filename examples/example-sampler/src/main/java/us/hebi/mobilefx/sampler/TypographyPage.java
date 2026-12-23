package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * The text styles among the {@link TextRole}s, the largest first. Each one shows its name, and the size and weight of
 * the text on the current platform. Line height is not modeled.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class TypographyPage {

    static Region create() {
        var page = new VBox(12);
        var material = MobileTheme.platformProperty().isEqualTo(MobileOs.ANDROID);
        // Android's Large title is smaller than its Title 1
        var iosLargeTitle = step(TextRole.LARGE_TITLE);
        Nodes.bindShown(iosLargeTitle, material.not());
        var materialLargeTitle = step(TextRole.LARGE_TITLE);
        Nodes.bindShown(materialLargeTitle, material);
        page.getChildren().addAll(iosLargeTitle, step(TextRole.TITLE_1), materialLargeTitle);
        for (TextRole role : BELOW_THE_LARGE_TITLES) {
            page.getChildren().add(step(role));
        }
        var materialHeader = TextRole.HEADLINE.label("Material only");
        Nodes.bindShown(materialHeader, material);
        page.getChildren().add(materialHeader);
        for (TextRole role : EnumSet.range(TextRole.TITLE_LARGE, TextRole.LABEL_LARGE)) {
            var step = step(role);
            Nodes.bindShown(step, material);
            page.getChildren().add(step);
        }
        page.setPadding(new Insets(16));
        return page;
    }

    private static Node step(TextRole role) {
        var sample = new Label(readable(role));
        sample.setWrapText(true);
        role.apply(sample);
        var size = new Label();
        size.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
        size.textProperty().bind(Bindings.createStringBinding(() -> px(sample.getFont().getSize())
                + " px, " + weight(sample.getFont()) + ", " + role.getStyleClass(), sample.fontProperty()));
        return new VBox(2, sample, size);
    }

    // LARGE_TITLE to Large title
    private static String readable(TextRole role) {
        var name = role.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    // Android's Medium is a family of its own, Roboto Medium, whose style is Regular
    private static String weight(Font font) {
        return font.getFamily().endsWith(" Medium") ? "Medium" : font.getStyle();
    }

    // to a tenth, which the system's text size leaves on a scaled size
    private static String px(double size) {
        return BigDecimal.valueOf(Math.round(size * 10) / 10.0).stripTrailingZeros().toPlainString();
    }

    // sorted by size on both platforms
    private static final List<TextRole> BELOW_THE_LARGE_TITLES = List.of(TextRole.TITLE_2, TextRole.TITLE_3,
            TextRole.HEADLINE, TextRole.BODY, TextRole.CALLOUT, TextRole.SUBHEADLINE, TextRole.FOOTNOTE,
            TextRole.CAPTION_1, TextRole.CAPTION_2);

    private TypographyPage() {
    }

}
