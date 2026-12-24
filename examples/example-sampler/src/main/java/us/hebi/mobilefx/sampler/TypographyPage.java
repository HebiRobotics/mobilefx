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
        // the Large title is smaller than Title 1 on Android, so the order depends on the platform
        var iosLargeTitle = createStep(TextRole.LARGE_TITLE);
        Nodes.bindShown(iosLargeTitle, material.not());
        var materialLargeTitle = createStep(TextRole.LARGE_TITLE);
        Nodes.bindShown(materialLargeTitle, material);
        page.getChildren().addAll(iosLargeTitle, createStep(TextRole.TITLE_1), materialLargeTitle);
        for (TextRole role : BELOW_THE_LARGE_TITLES) {
            page.getChildren().add(createStep(role));
        }
        var materialHeader = TextRole.HEADLINE.createLabel("Material only");
        Nodes.bindShown(materialHeader, material);
        page.getChildren().add(materialHeader);
        for (TextRole role : EnumSet.range(TextRole.TITLE_LARGE, TextRole.LABEL_LARGE)) {
            var step = createStep(role);
            Nodes.bindShown(step, material);
            page.getChildren().add(step);
        }
        page.setPadding(new Insets(16));
        return page;
    }

    private static Node createStep(TextRole role) {
        var sample = new Label(formatName(role));
        sample.setWrapText(true);
        role.apply(sample);
        var size = new Label();
        size.getStyleClass().addAll(TextRole.CAPTION_1.getStyleClass(), Styles.TEXT_MUTED);
        size.textProperty().bind(Bindings.createStringBinding(() -> formatSize(sample.getFont().getSize())
                + " px, " + getWeight(sample.getFont()) + ", " + role.getStyleClass(), sample.fontProperty()));
        return new VBox(2, sample, size);
    }

    // LARGE_TITLE to Large title
    private static String formatName(TextRole role) {
        var name = role.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    // Medium is a separate font family on Android (Roboto Medium), and the style of that family is Regular
    private static String getWeight(Font font) {
        return font.getFamily().endsWith(" Medium") ? "Medium" : font.getStyle();
    }

    // rounded to a tenth, because sizes that are scaled by the text size of the system have more digits
    private static String formatSize(double size) {
        return BigDecimal.valueOf(Math.round(size * 10) / 10.0).stripTrailingZeros().toPlainString();
    }

    // sorted by size on both platforms
    private static final List<TextRole> BELOW_THE_LARGE_TITLES = List.of(TextRole.TITLE_2, TextRole.TITLE_3,
            TextRole.HEADLINE, TextRole.BODY, TextRole.CALLOUT, TextRole.SUBHEADLINE, TextRole.FOOTNOTE,
            TextRole.CAPTION_1, TextRole.CAPTION_2);

    private TypographyPage() {
    }

}
