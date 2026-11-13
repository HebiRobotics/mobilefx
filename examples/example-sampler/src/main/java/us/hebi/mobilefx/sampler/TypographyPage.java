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
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.math.BigDecimal;

/**
 * The type scale of the current platform, each step in the {@link TextRole} of its size with the size and weight
 * that the text resolved to. Material's Display Small has no role, and line height is not modeled.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class TypographyPage {

    static Region create() {
        var ios = scale(MobileOs.IOS,
                step("Large Title", TextRole.LARGE_TITLE),
                step("Title 1", TextRole.HEADLINE),
                step("Title 2", TextRole.DISPLAY),
                step("Title 3", TextRole.TITLE_3),
                step("Headline", TextRole.EMPHASIS),
                step("Body", TextRole.BODY),
                step("Callout", TextRole.CALLOUT),
                step("Subheadline", TextRole.SECONDARY),
                step("Footnote", TextRole.SMALL),
                step("Caption 1", TextRole.CAPTION),
                step("Caption 2", TextRole.CAPTION_2));
        var android = scale(MobileOs.ANDROID,
                step("Display Large", TextRole.TIME),
                step("Display Medium", TextRole.TIME_INPUT),
                step("Headline Large", TextRole.HEADLINE),
                step("Headline Medium", TextRole.LARGE_TITLE),
                step("Headline Small", TextRole.DISPLAY),
                step("Title Large", TextRole.TITLE),
                step("Title Medium", TextRole.EMPHASIS),
                step("Title Small", TextRole.SECTION),
                step("Body Large", TextRole.BODY),
                step("Body Medium", TextRole.SECONDARY),
                step("Body Small", TextRole.SMALL),
                step("Label Large", TextRole.LABEL),
                step("Label Medium", TextRole.TAB),
                step("Label Small", TextRole.CAPTION_2));
        var page = new VBox(ios, android);
        page.getStyleClass().add("page");
        return page;
    }

    // the platform's steps, shown while it is the theme's
    private static Region scale(MobileOs platform, Node... steps) {
        var column = new VBox(12, steps);
        column.setPadding(new Insets(16));
        column.visibleProperty().bind(MobileTheme.platformProperty().isEqualTo(platform));
        column.managedProperty().bind(column.visibleProperty());
        return column;
    }

    private static Node step(String name, TextRole role) {
        var sample = new Label(name);
        sample.setWrapText(true);
        TextRole.apply(sample, role);
        var size = new Label();
        size.getStyleClass().addAll(TextRole.CAPTION.getStyleClass(), Styles.TEXT_MUTED);
        size.textProperty().bind(Bindings.createStringBinding(() -> px(sample.getFont().getSize())
                + " px, " + weight(sample.getFont()) + ", " + role.getStyleClass(), sample.fontProperty()));
        return new VBox(2, sample, size);
    }

    // Android's Medium is a family of its own, Roboto Medium, whose style is Regular
    private static String weight(Font font) {
        return font.getFamily().endsWith(" Medium") ? "Medium" : font.getStyle();
    }

    // to a tenth, which the system's text size leaves on a scaled size
    private static String px(double size) {
        return BigDecimal.valueOf(Math.round(size * 10) / 10.0).stripTrailingZeros().toPlainString();
    }

    private TypographyPage() {
    }

}
