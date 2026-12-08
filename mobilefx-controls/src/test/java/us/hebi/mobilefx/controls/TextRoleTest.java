package us.hebi.mobilefx.controls;

import javafx.scene.layout.Region;
import us.hebi.mobilefx.testing.FxTest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The text roles of the compiled ios.css and android.css as {@link TextRole} has them, read as text without
 * a toolkit, and no text size outside of them in the themes or in the controls' code
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class TextRoleTest {

    @FxTest
    public void cssAgreesWithTextRole() throws IOException {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var seen = EnumSet.noneOf(TextRole.class);
            for (Rule rule : rules(platform)) {
                for (String selector : rule.selectors) {
                    if (selector.startsWith(".type-")) {
                        var role = Arrays.stream(TextRole.values())
                                .filter(value -> selector.equals("." + value.getStyleClass()))
                                .findFirst()
                                .orElseThrow(() -> new AssertionError(platform + ": no TextRole for " + selector));
                        assertEquals(role.basePx(platform) + "px", rule.fontSize, platform + ": " + rule);
                        if (rule.selectors.size() == 1) {
                            assertEquals(weightCss(platform, role.weight(platform)), rule.fontWeight, platform + ": " + rule);
                        }
                        seen.add(role);
                    }
                }
            }
            assertEquals(EnumSet.allOf(TextRole.class), seen, platform + ": every role in the css");
        }
    }

    @FxTest
    public void labelInARole() {
        var label = TextRole.CAPTION_1.label("12 modules");
        assertEquals("12 modules", label.getText());
        assertEquals(List.of("label", "type-caption-1"), label.getStyleClass());
    }

    // A node has one role, which apply sets once and replaces, the node's other classes stay
    @FxTest
    public void applySetsOneRole() {
        var text = new Region();
        text.getStyleClass().add("subtitle");
        TextRole.SUBHEADLINE.apply(text);
        TextRole.SUBHEADLINE.apply(text);
        assertEquals(List.of("subtitle", "type-subheadline"), text.getStyleClass());
        TextRole.LARGE_TITLE.apply(text);
        assertEquals(List.of("subtitle", "type-large-title"), text.getStyleClass());
    }

    // An absolute font size only in a rule that also has the role's style class, as the type mixin of _type.scss
    // writes it. A relative one (em, %) follows the role of the text it is in.
    @FxTest
    public void cssSizesTextByRole() throws IOException {
        var problems = new ArrayList<String>();
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            for (Rule rule : rules(platform)) {
                if (rule.fontSize != null && !rule.fontSize.endsWith("em") && !rule.fontSize.endsWith("%")
                        && rule.selectors.stream().noneMatch(selector -> selector.startsWith(".type-"))
                        && !NOT_TEXT.contains(String.join(", ", rule.selectors))) {
                    problems.add(platform + ": " + rule);
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    // A size class (.text-*, .title-*) with a font size never comes after the first role, so a role on the same node wins
    @FxTest
    public void rolesFollowSizeClasses() throws IOException {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var rules = rules(platform);
            int firstRole = -1;
            for (int i = 0; i < rules.size(); i++) {
                var rule = rules.get(i);
                if (firstRole < 0 && rule.selectors.stream().anyMatch(selector -> selector.startsWith(".type-"))) {
                    firstRole = i;
                }
                if (firstRole >= 0 && rule.fontSize != null && SIZE_CLASS.matcher(String.join(", ", rule.selectors)).matches()) {
                    fail(platform + ": after the first role: " + rule);
                }
            }
        }
    }

    // No font size in Java but the role sizes of FontScaleSheet, the copies of a node's font and the font loader's
    // nominal size
    @FxTest
    public void javaSizesNoText() throws IOException {
        var problems = new ArrayList<String>();
        var sources = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(sources), sources.toAbsolutePath().toString());
        try (var files = Files.walk(sources)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString();
                if (name.equals("FontScaleSheet.java") || name.equals("WidestItem.java") || name.equals("Magnifier.java")) {
                    continue;
                }
                var lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    boolean loader = name.equals("MobileTheme.java") && line.contains("Font.loadFont(font, 16)");
                    if (CSS_SIZE.matcher(line).find() || (FONT_SIZE.matcher(line).find() && !loader)) {
                        problems.add(name + ":" + (i + 1) + ": " + line.trim());
                    }
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    // The family and weight that _type.scss's emitter writes for a weight, Roboto Medium a family of its own
    private static String weightCss(MobileOs platform, TextRole.Weight weight) {
        return switch (weight) {
            case REGULAR -> null;
            case MEDIUM -> platform == MobileOs.ANDROID ? "\"Roboto Medium\" normal" : "500";
            case SEMIBOLD -> "bold";
        };
    }

    // The style rules of the platform's stylesheet, also those under a media query
    private static List<Rule> rules(MobileOs platform) throws IOException {
        String name = platform == MobileOs.IOS ? "theme/ios.css" : "theme/android.css";
        String css;
        try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        css = COMMENT.matcher(css).replaceAll("");
        var rules = new ArrayList<Rule>();
        var matcher = RULE.matcher(css);
        while (matcher.find()) {
            var selectors = Arrays.stream(matcher.group(1).split(","))
                    .map(selector -> selector.trim().replaceAll("\\s+", " "))
                    .toList();
            String fontSize = null;
            String fontFamily = null;
            String fontWeight = null;
            for (String declaration : matcher.group(2).split(";")) {
                var parts = declaration.split(":", 2);
                if (parts.length == 2) {
                    switch (parts[0].trim()) {
                        case "-fx-font-size" -> fontSize = parts[1].trim();
                        case "-fx-font-family" -> fontFamily = parts[1].trim();
                        case "-fx-font-weight" -> fontWeight = parts[1].trim();
                    }
                }
            }
            if (fontFamily != null) {
                fontWeight = fontFamily + " " + fontWeight;
            }
            rules.add(new Rule(selectors, fontSize, fontWeight));
        }
        return rules;
    }

    private static final class Rule {

        Rule(List<String> selectors, String fontSize, String fontWeight) {
            this.selectors = selectors;
            this.fontSize = fontSize;
            this.fontWeight = fontWeight;
        }

        @Override
        public String toString() {
            return String.join(", ", selectors) + " { -fx-font-size: " + fontSize + "; }";
        }

        final List<String> selectors;
        // null without one
        final String fontSize;
        // the family before the weight if the rule has one, null without either
        final String fontWeight;

    }

    // Sizes that do not follow the text size:
    // - AtlantaFX's context menu of text fields, at its default size,
    // - the arrows of the iOS pagination, sized to make 8 px dots,
    // - an avatar's initials, sized to fit its circle,
    // - the keys and callout of the on-screen keyboard, as on the phones' own keyboards,
    // - the rule labels of the slow path outlines, a debug aid.
    private static final Set<String> NOT_TEXT = Set.of(
            ".slow-paths-overlay > .label",
            ".on-screen-keyboard > .accents > .accent > .glyph",
            ".on-screen-keyboard .key > .glyph, .on-screen-keyboard > .press > .glyph",
            ".on-screen-keyboard .key.special > .glyph, .on-screen-keyboard .key.small > .glyph, "
                    + ".on-screen-keyboard > .press.special > .glyph, .on-screen-keyboard > .press.small > .glyph",
            ".on-screen-keyboard .key.space > .glyph, .on-screen-keyboard > .press.space > .glyph",
            ".on-screen-keyboard .key.large > .glyph, .on-screen-keyboard > .press.large > .glyph",
            ".on-screen-keyboard .key.special.large > .glyph, .on-screen-keyboard > .press.special.large > .glyph",
            ".on-screen-keyboard .key.stacked > .glyph, .on-screen-keyboard > .press.stacked > .glyph",
            ".on-screen-keyboard .key.pad > .glyph, .on-screen-keyboard > .press.pad > .glyph",
            ".on-screen-keyboard .key.pad > .sub, .on-screen-keyboard > .press.pad > .sub",
            ".on-screen-keyboard .key > .sub, .on-screen-keyboard > .press > .sub",
            ".on-screen-keyboard .key.space > .sub, .on-screen-keyboard > .press.space > .sub",
            ".on-screen-keyboard:landscape .key.letter > .glyph, .on-screen-keyboard:landscape > .press.letter > .glyph",
            ".on-screen-keyboard:landscape .key.pad > .glyph, .on-screen-keyboard:landscape > .press.pad > .glyph",
            ".on-screen-keyboard:tablet .key.letter > .glyph, .on-screen-keyboard:tablet > .press.letter > .glyph",
            ".on-screen-keyboard:tablet .key.letter > .sub, .on-screen-keyboard:tablet > .press.letter > .sub",
            ".on-screen-keyboard:tablet .key.pad > .glyph, .on-screen-keyboard:tablet > .press.pad > .glyph",
            ".on-screen-keyboard:tablet:landscape .key.letter > .glyph, .on-screen-keyboard:tablet:landscape > .press.letter > .glyph",
            ".on-screen-keyboard:tablet:landscape .key.letter > .sub, .on-screen-keyboard:tablet:landscape > .press.letter > .sub",
            ".on-screen-keyboard:tablet:landscape .key.pad > .glyph, .on-screen-keyboard:tablet:landscape > .press.pad > .glyph",
            ".on-screen-keyboard:tablet:popover .key.pad > .glyph, .on-screen-keyboard:tablet:popover > .press.pad > .glyph",
            ".on-screen-keyboard:tablet:popover .key.pad > .sub, .on-screen-keyboard:tablet:popover > .press.pad > .sub",
            ".on-screen-keyboard > .callout > .glyph",
            ".on-screen-keyboard:landscape > .callout > .glyph",
            ".avatar.small > .initials",
            ".avatar.medium > .initials",
            ".avatar.large > .initials",
            ".avatar.small:long > .initials",
            ".avatar.medium:long > .initials",
            ".avatar.large:long > .initials",
            ".text-input .context-menu",
            ".pagination > .pagination-control > .control-box > .left-arrow-button, "
                    + ".pagination > .pagination-control > .control-box > .right-arrow-button");
    private static final Pattern SIZE_CLASS = Pattern.compile("\\.(text|title)-[\\w-]+");
    private static final Pattern CSS_SIZE = Pattern.compile("\"[^\"]*-fx-font-size");
    private static final Pattern FONT_SIZE = Pattern.compile("\\bFont\\.(font|loadFont)\\([^)]*\\d|new Font\\(");
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    // innermost blocks, so a rule under a media query starts after the query's brace
    private static final Pattern RULE = Pattern.compile("([^{}]*)\\{([^{}]*)}");

}
