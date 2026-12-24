package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.CssParser;
import javafx.css.ParsedValue;
import javafx.css.Rule;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.mobilefx.testing.FxTest;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks that docs/css-reference.md is up to date. The file lists the public CSS properties and color tokens of the
 * controls and the compiled themes ({@link ThemeTokens}), and the internal properties in a separate table.
 * -DupdateReference=true rewrites it.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public class CssReferenceTest {

    @FxTest
    public void referenceIsCurrent() throws Exception {
        String generated = generate();
        Path file = Path.of("docs", "css-reference.md");
        if (Boolean.getBoolean("updateReference")) {
            Files.writeString(file, generated.replace("\n", System.lineSeparator()), StandardCharsets.UTF_8);
            return;
        }
        String committed = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n") : "";
        assertEquals(generated, committed, "stale, rewrite with -DupdateReference=true");
    }

    // the public properties are in the first table, the internal ones in the second table below it
    @FxTest
    public void referenceListsInternalPropertiesApart() throws Exception {
        String generated = generate();
        int internal = generated.indexOf("\n### May change\n");
        int colors = generated.indexOf("\n## Color tokens\n");
        assertTrue(generated.indexOf("\n## Properties\n") < internal && internal < colors, "the tables' order");
        String publicTable = generated.substring(0, internal);
        String internalTable = generated.substring(internal, colors);
        for (String name : ThemeTokens.PROPERTIES) {
            assertTrue(publicTable.contains("| `" + name + "` |"), name);
            assertFalse(internalTable.contains("`" + name + "`"), name);
        }
        for (String name : ThemeTokens.INTERNAL_PROPERTIES) {
            assertTrue(internalTable.contains("| `" + name + "` |"), name);
            assertFalse(publicTable.contains("`" + name + "`"), name);
        }
    }

    // a new token or property is public or internal, and a listed one still exists
    @FxTest
    public void everyTokenIsClassified() throws Exception {
        var properties = new TreeSet<>(properties().keySet());
        var rootColors = new TreeSet<String>();
        var colors = new TreeSet<String>();
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            for (Rule rule : new CssParser().parse(MobileTheme.class.getResource(MobileTheme.getStylesheetPath(platform))).getRules()) {
                boolean root = rule.getSelectors().stream().anyMatch(selector -> selector.toString().equals("*.root"));
                for (var declaration : rule.getDeclarations()) {
                    String name = declaration.getProperty();
                    if (name.startsWith("-mobile-")) {
                        properties.add(name);
                    } else if (name.startsWith("-color-")) {
                        colors.add(name);
                        if (root) {
                            rootColors.add(name);
                        }
                    }
                }
            }
        }
        for (String name : properties) {
            assertTrue(ThemeTokens.PROPERTIES.contains(name) || ThemeTokens.INTERNAL_PROPERTIES.contains(name)
                            || ThemeTokens.VIEW_PROPERTIES.contains(name),
                    name + " is in none of ThemeTokens.PROPERTIES, INTERNAL_PROPERTIES and VIEW_PROPERTIES");
        }
        for (String name : rootColors) {
            assertTrue(publicColors().contains(name) || ThemeTokens.INTERNAL_ROOT_COLORS.contains(name),
                    name + " is on the root but in neither the public colors of ThemeTokens nor ThemeTokens.INTERNAL_ROOT_COLORS");
        }
        var stale = new TreeSet<>(ThemeTokens.PROPERTIES);
        stale.addAll(ThemeTokens.INTERNAL_PROPERTIES);
        stale.addAll(ThemeTokens.VIEW_PROPERTIES);
        stale.removeAll(properties);
        publicColors().stream().filter(name -> !colors.contains(name)).forEach(stale::add);
        ThemeTokens.INTERNAL_ROOT_COLORS.stream().filter(name -> !rootColors.contains(name)).forEach(stale::add);
        assertEquals(Set.of(), stale, "listed in ThemeTokens but not declared");
        assertEquals(new TreeSet<>(ThemeTokens.PROPERTIES), new TreeSet<>(ThemeTokens.PROPERTY_DESCRIPTIONS.keySet()),
                "ThemeTokens.PROPERTIES and PROPERTY_DESCRIPTIONS differ");
    }

    private static String generate() throws Exception {
        var md = new StringBuilder();
        md.append("# CSS reference\n\n");
        md.append("Generated by `CssReferenceTest` from the `CssMetaData` of the controls and the compiled themes. Do not edit it by hand. ");
        md.append("Regenerate it with `-DupdateReference=true`.\n\n");

        var properties = properties();
        var internal = new TreeMap<>(properties);
        properties.keySet().retainAll(ThemeTokens.PROPERTIES);
        internal.keySet().retainAll(ThemeTokens.INTERNAL_PROPERTIES);
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            collectDefaults(platform, properties);
            collectDefaults(platform, internal);
        }
        md.append("## Properties\n\n");
        md.append("The library has ").append(properties.size())
                .append(" CSS properties that an app may set. The table shows the default in each theme and the controls that use them.\n\n");
        md.append("| Property | Values | Default | Inherits | Controls | Description |\n");
        md.append("|---|---|---|---|---|---|\n");
        for (var property : properties.values()) {
            md.append("| `").append(property.name).append("` | ").append(values(property.initial))
                    .append(" | ").append(defaults(property))
                    .append(" | ").append(property.inherits ? "yes" : "no")
                    .append(" | ").append(String.join(", ", property.classes))
                    .append(" | ").append(ThemeTokens.PROPERTY_DESCRIPTIONS.get(property.name)).append(" |\n");
        }

        md.append("\n### May change\n\n");
        md.append("The themes set ").append(internal.size())
                .append(" properties for internal use by the controls. There is no compatibility promise, so they may change or be removed in any release.\n\n");
        md.append("| Property | Values | Default | Inherits | Controls |\n");
        md.append("|---|---|---|---|---|\n");
        for (var property : internal.values()) {
            md.append("| `").append(property.name).append("` | ").append(values(property.initial))
                    .append(" | ").append(defaults(property))
                    .append(" | ").append(property.inherits ? "yes" : "no")
                    .append(" | ").append(String.join(", ", property.classes)).append(" |\n");
        }

        var tokens = new TreeMap<String, Token>();
        collectTokens(MobileOs.IOS, tokens);
        collectTokens(MobileOs.ANDROID, tokens);
        tokens.keySet().retainAll(publicColors());
        md.append("\n## Color tokens\n\n");
        md.append("The themes have ").append(tokens.size())
                .append(" looked-up colors that an app may read or set. The table shows where each theme declares them, which is on the root or on the control that uses them. ")
                .append("The other tokens of the themes belong to the controls and may change.\n\n");
        md.append("| Token | Declared on | Themes |\n");
        md.append("|---|---|---|\n");
        for (var token : tokens.values()) {
            md.append("| `").append(token.name).append("` | `").append(String.join("`, `", token.selectors))
                    .append("` | ").append(String.join(", ", token.themes)).append(" |\n");
        }
        return md.toString();
    }

    private static Set<String> publicColors() {
        var colors = new TreeSet<>(ThemeTokens.ROLES);
        colors.addAll(ThemeTokens.PLATFORM_COLORS);
        colors.addAll(ThemeTokens.TINTS);
        colors.addAll(ThemeTokens.AVATAR_COLORS);
        return colors;
    }

    private static Map<String, Property> properties() throws Exception {
        Path classes = Path.of(MobileTheme.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var names = new ArrayList<String>();
        try (Stream<Path> files = Files.walk(classes)) {
            for (Path file : files.filter(file -> file.toString().endsWith(".class")).sorted().toList()) {
                String name = classes.relativize(file).toString().replace('\\', '/');
                names.add(name.substring(0, name.length() - ".class".length()).replace('/', '.'));
            }
        }
        var properties = new TreeMap<String, Property>();
        for (String name : names) {
            var type = Class.forName(name, false, CssReferenceTest.class.getClassLoader());
            // the method of the class itself, or the inherited one if a skin adds no properties, e.g. SwitchSkin has
            // the one of MotionSkin
            Method method;
            try {
                method = type.getMethod("getClassCssMetaData");
            } catch (NoSuchMethodException none) {
                try {
                    method = type.getDeclaredMethod("getClassCssMetaData");
                } catch (NoSuchMethodException alsoNone) {
                    continue;
                }
            }
            if (!Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            method.setAccessible(true);
            // an app styles the public classes, so the properties of a skin are listed under the control
            Class<?> styled = skinned(type) != null ? skinned(type) : type;
            boolean exposed = Modifier.isPublic(styled.getModifiers()) && !Modifier.isAbstract(type.getModifiers());
            String control = exposed ? controlName(type) : null;
            for (var metaData : (List<CssMetaData<? extends Styleable, ?>>) method.invoke(null)) {
                if (metaData.getProperty().startsWith("-mobile-")) {
                    var property = properties.computeIfAbsent(metaData.getProperty(), key -> new Property(metaData));
                    if (control != null) {
                        property.classes.add(control);
                    }
                }
            }
        }
        return properties;
    }

    private static String controlName(Class<?> type) {
        Class<?> skinned = skinned(type);
        String name = (skinned != null ? skinned : type).getName();
        return name.substring(name.lastIndexOf('.') + 1).replace('$', '.');
    }

    // the control that the constructor of a skin takes, null for other classes
    private static Class<?> skinned(Class<?> type) {
        if (!Skin.class.isAssignableFrom(type)) {
            return null;
        }
        for (var constructor : type.getConstructors()) {
            if (constructor.getParameterCount() == 1 && Control.class.isAssignableFrom(constructor.getParameterTypes()[0])) {
                return constructor.getParameterTypes()[0];
            }
        }
        return null;
    }

    // The value in the first rule of a theme that declares the property, converted like in JavaFX. A looked-up color is
    // the name of the token.
    private static void collectDefaults(MobileOs platform, Map<String, Property> properties) throws Exception {
        String theme = platform.name().toLowerCase();
        for (Rule rule : new CssParser().parse(MobileTheme.class.getResource(MobileTheme.getStylesheetPath(platform))).getRules()) {
            for (var declaration : rule.getDeclarations()) {
                var property = properties.get(declaration.getProperty());
                if (property != null && !property.defaults.containsKey(theme)) {
                    var converter = (StyleConverter<Object, Object>) property.metaData.getConverter();
                    var value = (ParsedValue<Object, Object>) declaration.getParsedValue();
                    property.defaults.put(theme, value.isLookup() ? value.getValue() : converter.convert(value, null));
                }
            }
        }
    }

    // the values of the themes, or the initial value of the property if neither theme declares it
    private static String defaults(Property property) {
        if (property.defaults.isEmpty()) {
            return css(property.initial);
        }
        // a theme that does not declare the property has the initial value
        var ios = property.defaults.getOrDefault("ios", property.initial);
        var android = property.defaults.getOrDefault("android", property.initial);
        if (css(ios).equals(css(android))) {
            return css(ios);
        }
        var themes = new ArrayList<String>();
        for (var theme : List.of(Map.entry("ios", css(ios)), Map.entry("android", css(android)))) {
            if (!theme.getValue().isEmpty()) {
                themes.add(theme.getValue() + " (" + theme.getKey() + ")");
            }
        }
        return String.join(", ", themes);
    }

    private static String values(Object initial) {
        if (initial instanceof Enum<?> constant) {
            var values = new ArrayList<String>();
            for (Object value : constant.getDeclaringClass().getEnumConstants()) {
                values.add(css(value));
            }
            return String.join(", ", values);
        }
        return initial instanceof Boolean ? "`true`, `false`" : initial instanceof Number ? "number" : initial == null ? "" : initial.getClass().getSimpleName().toLowerCase();
    }

    private static String css(Object value) {
        if (value instanceof Enum<?> constant) {
            return "`" + constant.name().toLowerCase().replace('_', '-') + "`";
        }
        return value == null || value.equals(Double.NaN) ? "" : "`" + value + "`";
    }

    private static Object initial(CssMetaData<? extends Styleable, ?> metaData) {
        try {
            return metaData.getInitialValue(null);
        } catch (RuntimeException needsStyleable) {
            return null;
        }
    }

    private static void collectTokens(MobileOs platform, Map<String, Token> tokens) throws Exception {
        var stylesheet = new CssParser().parse(MobileTheme.class.getResource(MobileTheme.getStylesheetPath(platform)));
        String theme = platform.name().toLowerCase();
        for (Rule rule : stylesheet.getRules()) {
            for (var declaration : rule.getDeclarations()) {
                if (!declaration.getProperty().startsWith("-color-")) {
                    continue;
                }
                // only the first rule of a theme that declares the token, because other rules repeat it for states and
                // variants
                var token = tokens.computeIfAbsent(declaration.getProperty(), Token::new);
                if (token.themes.add(theme)) {
                    token.selectors.add(sortPseudoClasses(rule.getSelectors().get(0).toString().replace("*.", ".")));
                }
            }
        }
    }

    // JavaFX prints the pseudo-classes of a selector in the order the JVM first met them, which differs from run to run
    private static String sortPseudoClasses(String selector) {
        return Pattern.compile("[^>\\s]+").matcher(selector).replaceAll(match -> {
            String[] parts = match.group().split(":");
            Arrays.sort(parts, 1, parts.length);
            return Matcher.quoteReplacement(String.join(":", parts));
        });
    }

    private static class Property {

        Property(CssMetaData<? extends Styleable, ?> metaData) {
            this.metaData = metaData;
            this.name = metaData.getProperty();
            this.initial = initial(metaData);
            this.inherits = metaData.isInherits();
        }

        final CssMetaData<? extends Styleable, ?> metaData;
        final String name;
        final Object initial;
        final boolean inherits;
        final Set<String> classes = new TreeSet<>();
        // by theme, in the order the themes are read
        final Map<String, Object> defaults = new LinkedHashMap<>();

    }

    private static class Token {

        Token(String name) {
            this.name = name;
        }

        final String name;
        final Set<String> selectors = new TreeSet<>();
        final Set<String> themes = new TreeSet<>();

    }

}
