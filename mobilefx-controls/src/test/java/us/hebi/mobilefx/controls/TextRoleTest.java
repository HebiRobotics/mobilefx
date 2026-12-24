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
 * The text roles in the compiled ios.css and android.css match {@link TextRole}, and neither the themes nor the code of
 * the controls set any other text sizes. The test reads the files as text and does not need a toolkit.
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
                        assertEquals(role.getBasePx(platform) + "px", rule.fontSize, platform + ": " + rule);
                        if (rule.selectors.size() == 1) {
                            assertEquals(weightCss(platform, role.getWeight(platform)), rule.fontWeight, platform + ": " + rule);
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
        var label = TextRole.CAPTION_1.createLabel("12 modules");
        assertEquals("12 modules", label.getText());
        assertEquals(List.of("label", "type-caption-1"), label.getStyleClass());
    }

    // A node has only one role, so apply replaces an earlier role. Other style classes stay.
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

    // Only a rule that also has the style class of a role may set an absolute font size, as written by the type mixin
    // in _type.scss. Relative sizes (em, %) are fine, because they follow the role of the surrounding text.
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

    // All size classes (.text-*, .title-*) with a font size come before the first role, so a role on the same node wins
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

    // The Java code sets no font sizes. The only exceptions are the role sizes in FontScaleStylesheet, the copied font
    // in Magnifier, and the nominal size for the font loader.
    @FxTest
    public void javaCodeSetsNoFontSizes() throws IOException {
        var problems = new ArrayList<String>();
        var sources = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(sources), sources.toAbsolutePath().toString());
        try (var files = Files.walk(sources)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                String name = file.getFileName().toString();
                if (name.equals("FontScaleStylesheet.java") || name.equals("Magnifier.java")) {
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

    // The font family and weight that _type.scss writes for a weight. Roboto Medium is a separate family.
    private static String weightCss(MobileOs platform, TextRole.Weight weight) {
        return switch (weight) {
            case REGULAR -> null;
            case MEDIUM -> platform.isAndroid() ? "\"Roboto Medium\" normal" : "500";
            case SEMIBOLD -> "bold";
        };
    }

    // The style rules in the stylesheet of the platform, including rules inside a media query
    private static List<Rule> rules(MobileOs platform) throws IOException {
        String name = platform.isIos() ? "theme/ios.css" : "theme/android.css";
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
        // null if the rule has none
        final String fontSize;
        // starts with the font family if the rule has one, null if the rule has neither
        final String fontWeight;

    }

    // Sizes that do not follow the text size:
    // - the context menu of text fields in AtlantaFX, at the default size,
    // - the arrows of the iOS pagination, sized to make 8 px dots,
    // - the initials of an avatar, sized to fit the circle,
    // - the keys and the callout of the on-screen keyboard, as on the system keyboards of the phones,
    // - the rule labels of the slow path outlines, which are a debug aid.
    private static final Set<String> NOT_TEXT = Set.of(
            ".slow-path-outlines > .label",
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
    // matches only the innermost blocks, so a rule inside a media query starts after the brace of the query
    private static final Pattern RULE = Pattern.compile("([^{}]*)\\{([^{}]*)}");

}
