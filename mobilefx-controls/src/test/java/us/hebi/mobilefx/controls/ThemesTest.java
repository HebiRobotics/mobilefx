package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.css.CssParser;
import javafx.css.Rule;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Background;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The compiled themes as JavaFX reads them. There are no parse errors, every looked-up color resolves, and both themes
 * set a skin for the same selectors. The dark tokens are under a top level prefers-color-scheme in the user-agent
 * stylesheet, which also applies when the color scheme of the scene changes live.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class ThemesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void parsesWithoutErrors() throws Exception {
        for (String name : THEMES) {
            var errors = FxTestToolkit.runAndWait(() -> {
                CssParser.errorsProperty().clear();
                var url = Objects.requireNonNull(ThemesTest.class.getResource(PATH + name), name);
                var stylesheet = new CssParser().parse(url);
                assertFalse(stylesheet.getRules().isEmpty(), name);
                var messages = CssParser.errorsProperty().stream().map(CssParser.ParseError::toString).toList();
                CssParser.errorsProperty().clear();
                return messages;
            });
            assertEquals(List.of(), errors, name);
            try (var in = ThemesTest.class.getResourceAsStream(PATH + name)) {
                var css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(css.lines().anyMatch(line -> line.equals("@media (prefers-color-scheme: dark) {")),
                        name + " has the dark tokens at the top level");
            }
        }
    }

    // CSS never resets the skin of a control, so a skin that only one theme sets would stay after a switch of the
    // platform
    @FxTest
    public void bothThemesNameTheSkins() throws Exception {
        var skinned = new ArrayList<Set<String>>();
        for (String name : THEMES) {
            var selectors = new TreeSet<String>();
            for (Rule rule : new CssParser().parse(ThemesTest.class.getResource(PATH + name)).getRules()) {
                if (rule.getDeclarations().stream().anyMatch(declaration -> declaration.getProperty().equals("-fx-skin"))) {
                    rule.getSelectors().forEach(selector -> selectors.add(selector.toString()));
                }
            }
            skinned.add(selectors);
        }
        assertEquals(skinned.get(0), skinned.get(1));
    }

    // The stylesheet of an app reads the same tokens on both platforms, and a token of only one theme is a lookup
    // warning on the other. Only the tokens of the root reach every node.
    @FxTest
    public void bothThemesDeclareTheSameTokens() throws Exception {
        var declared = new ArrayList<Set<String>>();
        for (String name : THEMES) {
            var tokens = new TreeSet<String>();
            for (Rule rule : new CssParser().parse(ThemesTest.class.getResource(PATH + name)).getRules()) {
                if (rule.getSelectors().stream().noneMatch(selector -> selector.toString().equals("*.root"))) {
                    continue;
                }
                rule.getDeclarations().stream().map(declaration -> declaration.getProperty())
                        .filter(property -> property.startsWith("-color-")).forEach(tokens::add);
            }
            declared.add(tokens);
        }
        var iosOnly = new TreeSet<>(declared.get(0));
        iosOnly.removeAll(declared.get(1));
        var androidOnly = new TreeSet<>(declared.get(1));
        androidOnly.removeAll(declared.get(0));
        // Disabled colors of UIKit without a role in Material (the secondary text and the text field of a disabled
        // cell), and highlighted colors where Material draws a state layer over the color of the control. Also the ring
        // of the selection mark in a list row, which Material draws as a check box.
        assertEquals(Set.of("-color-content-disabled-variant", "-color-text-field-disabled", "-color-text-field-border-disabled",
                "-color-button-gray-fill-pressed", "-color-button-gray-fg-pressed", "-color-button-primary-pressed",
                "-color-button-on-primary-pressed", "-color-button-primary-container-pressed",
                "-color-button-on-primary-container-pressed", "-color-button-success-pressed", "-color-button-on-success-pressed",
                "-color-button-error-pressed", "-color-button-on-error-pressed", "-color-hyperlink-text-pressed",
                "-color-alert-field-bg-pressed", "-color-segment-fg-pressed", "-color-list-item-mark",
                "-color-calendar-today", "-color-calendar-day-pressed"),
                iosOnly, "only in ios.css");
        // The secondary colors of M3 for the label of the navigation bar and the selected tonal icon toggle, the
        // tertiary roles of the chat composer, and disabled colors of Compose without a counterpart in UIKit. iOS does
        // not read them.
        assertEquals(Set.of("-color-on-secondary", "-color-secondary", "-color-selection-control-inside", "-color-tab-label-selected",
                "-color-tertiary", "-color-on-tertiary", "-color-tertiary-container", "-color-on-tertiary-container",
                "-color-container-disabled", "-color-content-disabled-opaque",
                "-color-container-disabled-opaque", "-color-switch-track-disabled", "-color-icon-button-outline-disabled",
                "-color-filled-field-indicator-disabled", "-color-calendar-selected-disabled",
                "-color-calendar-selected-fg-disabled", "-color-pressed-primary", "-color-pressed-black",
                "-color-surface-container-lowest"),
                androidOnly, "only in android.css");
    }

    @FxTest
    public void colorSchemeRestylesLive() throws Exception {
        for (String name : THEMES) {
            var url = ThemesTest.class.getResource(PATH + name).toExternalForm();
            var label = new Label("plain");
            var scene = FxTestToolkit.showScene(() -> {
                var root = new VBox(label);
                var created = new Scene(root);
                created.setUserAgentStylesheet(url);
                created.getPreferences().setColorScheme(ColorScheme.LIGHT);
                return created;
            }, 300, 200);
            FxTestToolkit.waitForEvents();
            var light = FxTestToolkit.runAndWait(() -> textFill(label));
            var lightRoot = FxTestToolkit.runAndWait(() -> rootFill(scene));

            FxTestToolkit.runAndWait(() -> scene.getPreferences().setColorScheme(ColorScheme.DARK));
            FxTestToolkit.waitForEvents();
            var dark = FxTestToolkit.runAndWait(() -> textFill(label));
            var darkRoot = FxTestToolkit.runAndWait(() -> rootFill(scene));

            assertTrue(brightness(light) < 0.5, name + " light text " + light);
            assertTrue(brightness(dark) > 0.5, name + " dark text " + dark);
            assertTrue(brightness(lightRoot) > brightness(darkRoot), name + " background " + lightRoot + " -> " + darkRoot);
        }
    }

    @FxTest
    public void lookupsResolve() throws Exception {
        var warnings = new ArrayList<String>();
        var handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        var logger = Logger.getLogger("javafx.css");
        logger.addHandler(handler);
        try {
            for (String name : THEMES) {
                for (var scheme : ColorScheme.values()) {
                    var url = ThemesTest.class.getResource(PATH + name).toExternalForm();
                    FxTestToolkit.showScene(() -> {
                        var combo = new ComboBox<String>();
                        combo.getItems().addAll("a", "b");
                        var list = new ListView<String>();
                        list.getItems().addAll("a", "b");
                        var scene = new Scene(new VBox(new Label("label"), new Button("button"), new CheckBox("check"),
                                new TextField("text"), new Slider(), combo, list));
                        scene.setUserAgentStylesheet(url);
                        scene.getPreferences().setColorScheme(scheme);
                        return scene;
                    }, 400, 600);
                    FxTestToolkit.waitForEvents();
                }
            }
        } finally {
            logger.removeHandler(handler);
        }
        assertEquals(List.of(), warnings);
    }

    @FxTest
    public void motionReachesSkinsInsideControls() throws Exception {
        for (String name : THEMES) {
            var url = ThemesTest.class.getResource(PATH + name).toExternalForm();
            var toggle = new ToggleButton("switch");
            toggle.getStyleClass().add("switch");
            FxTestToolkit.showScene(() -> {
                var created = new Scene(new VBox(new ScrollPane(new VBox(toggle))));
                created.setUserAgentStylesheet(url);
                return created;
            }, 300, 200);
            FxTestToolkit.waitForEvents();
            var expected = name.equals("ios.css") ? Motion.Style.IOS : Motion.Style.ANDROID;
            assertEquals(expected, FxTestToolkit.runAndWait(() -> ((MotionSkin<?>) toggle.getSkin()).getMotion()), name);
        }
    }

    // an icon above the text stays inside the capsule of the button, and a plain button keeps the height of the target
    @FxTest
    public void buttonCapsuleHoldsContentDisplayTop() {
        for (String name : THEMES) {
            FxTestToolkit.runAndWait(() -> {
                var icon = new Region();
                icon.setPrefSize(24, 24);
                var stacked = new Button("Scan", icon);
                stacked.setContentDisplay(ContentDisplay.TOP);
                var plain = new Button("Scan");
                var root = new VBox(stacked, plain);
                new Scene(root).setUserAgentStylesheet(ThemesTest.class.getResource(PATH + name).toExternalForm());
                root.applyCss();
                root.layout();
                boolean ios = name.equals("ios.css");
                double inset = ios ? 5 : 4;
                var text = stacked.lookup(".text").getBoundsInParent();
                double content = 24 + stacked.getGraphicTextGap() + text.getHeight();
                assertTrue(stacked.getHeight() >= content + 2 * inset, name + " " + stacked.getHeight());
                assertTrue(icon.getBoundsInParent().getMinY() >= inset, name + " icon inside the capsule");
                assertTrue(text.getMaxY() <= stacked.getHeight() - inset, name + " text inside the capsule");
                assertEquals(ios ? 44 : 48, plain.getHeight(), name + " plain button");
                assertEquals(plain.getHeight() / 2, plain.lookup(".text").getBoundsInParent().getCenterY(), 0.5, name);
            });
        }
    }

    // the label on a primary fill follows -color-on-primary, a destructive fill keeps -color-on-error
    @FxTest
    public void onPrimaryReachesPrimaryFillsOnly() {
        for (String name : THEMES) {
            FxTestToolkit.runAndWait(() -> {
                var accent = new Button("Save");
                accent.setDefaultButton(true);
                var destructive = new Button("Delete");
                destructive.getStyleClass().add(Styles.DESTRUCTIVE);
                var root = new VBox(accent, destructive);
                root.setStyle("-color-on-primary: red;");
                new Scene(root).setUserAgentStylesheet(ThemesTest.class.getResource(PATH + name).toExternalForm());
                root.applyCss();
                assertEquals(Color.RED, textFill(accent), name + " default button");
                assertNotEquals(Color.RED, textFill(destructive), name + " destructive button");
            });
        }
    }

    // a destructive button is filled in the error color, but a destructive action in a dialog keeps the look of the
    // dialog buttons
    @FxTest
    public void destructiveFillsButtonsOutsideDialogs() {
        for (String name : THEMES) {
            FxTestToolkit.runAndWait(() -> {
                var destructive = new Button("Delete");
                destructive.getStyleClass().add(Styles.DESTRUCTIVE);
                var dialog = new DialogPane();
                dialog.getButtonTypes().add(ButtonType.OK);
                var action = (Button) dialog.lookupButton(ButtonType.OK);
                action.getStyleClass().add(Styles.DESTRUCTIVE);
                action.setDefaultButton(false);
                var root = new VBox(destructive, dialog);
                root.setStyle("-color-error: red;");
                new Scene(root).setUserAgentStylesheet(ThemesTest.class.getResource(PATH + name).toExternalForm());
                root.applyCss();
                root.layout();
                root.applyCss();
                assertEquals(Color.RED, fill(destructive), name + " destructive button");
                assertNotEquals(Color.RED, fill(action), name + " destructive dialog button");
            });
        }
    }

    private static Color textFill(Labeled labeled) {
        return (Color) labeled.getTextFill();
    }

    private static Color fill(Region region) {
        var fills = region.getBackground().getFills();
        return (Color) fills.getLast().getFill();
    }

    private static Color rootFill(Scene scene) {
        Background background = ((VBox) scene.getRoot()).getBackground();
        return (Color) background.getFills().get(0).getFill();
    }

    private static double brightness(Color color) {
        return color.getBrightness();
    }

    private static final String PATH = "/us/hebi/mobilefx/controls/theme/";
    private static final List<String> THEMES = List.of("ios.css", "android.css");

}
