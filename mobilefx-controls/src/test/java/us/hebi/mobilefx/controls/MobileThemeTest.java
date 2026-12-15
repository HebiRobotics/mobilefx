package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ButtonSkin;
import javafx.scene.control.skin.RadioButtonSkin;
import javafx.scene.control.skin.ToggleButtonSkin;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The appearance as the scene's color scheme, the animations as its reduced motion and the root's level of
 * motion, Android's motion scheme as the root's pseudo-class and -mobile-motion-scheme, and the platform as the application's stylesheet and the controls' skins, all switched live on a showing scene, the
 * system's text size by the text roles, and the Android theme's own Roboto
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Tag("theme-install")
public class MobileThemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.startOrAttach();
        FxTester.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.Host.setSystemDark(null);
            MobileTheme.Host.setSystemReducedMotion(null);
            MobileTheme.Host.setSystemFontScale(null);
        });
        FxTester.resetTheme();
    }

    @FxTest
    public void systemSafeAreaFollowsItsSource() {
        FxTester.runAndWait(() -> {
            var source = new SimpleObjectProperty<>(new Insets(59, 0, 34, 0));
            try {
                MobileTheme.Host.setSystemSafeArea(source);
                assertEquals(source.get(), MobileTheme.getSystemSafeArea());
                source.set(new Insets(0, 59, 21, 59));
                assertEquals(source.get(), MobileTheme.systemSafeAreaProperty().get(), "as the source changes");
                assertFalse(MobileTheme.systemSafeAreaProperty() instanceof ObjectProperty, "read-only");
            } finally {
                MobileTheme.Host.setSystemSafeArea(null);
            }
            assertNull(MobileTheme.getSystemSafeArea());
        });
    }

    // the menus' safe area is the sheets' and popovers': the shell's, else the system's, also for an empty one outside a frame
    @FxTest
    public void menusShareTheShellsSafeArea() {
        FxTester.runAndWait(() -> {
            var shell = new Shell();
            var node = new StackPane();
            shell.getChildren().add(node);
            var system = new Insets(59, 0, 34, 0);
            try {
                MobileTheme.Host.setSystemSafeArea(new SimpleObjectProperty<>(system));
                assertEquals(system, MobileTheme.getSafeArea(node), "the system's");
                shell.safeAreaProperty().set(new Insets(30, 0, 40, 0));
                assertEquals(new Insets(30, 0, 40, 0), MobileTheme.getSafeArea(node), "the app's");
                shell.safeAreaProperty().set(Insets.EMPTY);
                assertEquals(system, MobileTheme.getSafeArea(node), "an empty one falls through");
                assertEquals(Shell.safeArea(node), MobileTheme.getSafeArea(node));
                new StackPane(new MobileRoot(shell));
                assertEquals(Insets.EMPTY, MobileTheme.getSafeArea(node), "none under a root in a frame");
            } finally {
                MobileTheme.Host.setSystemSafeArea(null);
            }
            shell.safeAreaProperty().set(null);
            assertEquals(Insets.EMPTY, MobileTheme.getSafeArea(node), "none without either");
        });
    }

    @FxTest
    public void appearanceSwitchesLive() throws Exception {
        var label = new Label("plain");
        var scene = FxTester.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxTester.waitForEvents();
        assertEquals(FxTester.runAndWait(() -> Platform.getPreferences().getColorScheme()),
                FxTester.runAndWait(() -> scene.getPreferences().getColorScheme()), "SYSTEM leaves it to the platform");

        FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
        FxTester.waitForEvents();
        assertEquals(ColorScheme.DARK, FxTester.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) > 0.5, "light text in dark");

        FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
        FxTester.waitForEvents();
        assertTrue(brightness(label) < 0.5, "dark text in light");

        // the phones, where glass has no preferences
        var systemDark = new SimpleBooleanProperty(true);
        FxTester.runAndWait(() -> {
            MobileTheme.Host.setSystemDark(systemDark);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
        });
        FxTester.waitForEvents();
        assertEquals(ColorScheme.DARK, FxTester.runAndWait(() -> scene.getPreferences().getColorScheme()));
        FxTester.runAndWait(() -> systemDark.set(false));
        FxTester.waitForEvents();
        assertEquals(ColorScheme.LIGHT, FxTester.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) < 0.5);
        FxTester.runAndWait(() -> MobileTheme.Host.setSystemDark(null));
    }

    // what the theme draws, for an app's own colors: the property and :dark on the root, also for SYSTEM
    @FxTest
    public void darkFollowsTheAppearance() throws Exception {
        var scene = FxTester.showScene(() -> new Scene(new StackPane(new Label("plain"))), 300, 200);
        var systemDark = new SimpleBooleanProperty(false);
        try {
            FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM));
            assertDark(scene, FxTester.runAndWait(() -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK),
                    "SYSTEM without a source is the platform's");
            FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            assertDark(scene, true, "DARK");
            FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
            assertDark(scene, false, "LIGHT");
            FxTester.runAndWait(() -> {
                MobileTheme.Host.setSystemDark(systemDark);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            });
            assertDark(scene, false, "SYSTEM light");
            FxTester.runAndWait(() -> systemDark.set(true));
            assertDark(scene, true, "SYSTEM dark");
            FxTester.runAndWait(() -> systemDark.set(false));
            assertDark(scene, false, "SYSTEM light again");
            FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            assertDark(scene, true, "DARK over a light system");
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.Host.setSystemDark(null);
            });
        }
    }

    @FxTest
    public void fakeHostSetsTheSystemDark() throws Exception {
        var scene = FxTester.showScene(() -> new Scene(new StackPane(new Label("plain"))), 300, 200);
        boolean platformDark = FxTester.runAndWait(() -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK);
        var host = FxTester.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            return FakeHost.install();
        });
        try {
            FxTester.runAndWait(() -> host.setDark(!platformDark));
            assertDark(scene, !platformDark, "the fake system's");
            FxTester.runAndWait(() -> host.setDark(platformDark));
            assertDark(scene, platformDark, "as it changes");
            FxTester.runAndWait(() -> host.setDark(!platformDark));
        } finally {
            FxTester.runAndWait(host::close);
        }
        assertDark(scene, platformDark, "the platform's again after close");
    }

    private static void assertDark(Scene scene, boolean dark, String message) {
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertEquals(dark, MobileTheme.isDark(), message);
            assertEquals(dark, MobileTheme.darkProperty().get(), message);
            assertEquals(dark, scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("dark")), message);
        });
    }

    // the icons of Android's system bars on a light app under a dark system were white on white
    @FxTest
    public void appearanceTellsTheSystem() {
        var told = FxTester.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            List<MobileTheme.Appearance> appearances;
            try (var host = FakeHost.install()) {
                appearances = host.getSystemAppearances();
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            }
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK);
            return appearances;
        });
        assertEquals(List.of(MobileTheme.Appearance.SYSTEM, MobileTheme.Appearance.LIGHT,
                MobileTheme.Appearance.DARK, MobileTheme.Appearance.SYSTEM), told);
        FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM));
    }

    @FxTest
    public void animationsBecomeReducedMotion() throws Exception {
        var label = new Label("plain");
        var scene = FxTester.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxTester.waitForEvents();
        assertEquals(FxTester.runAndWait(() -> Platform.getPreferences().isReducedMotion()),
                FxTester.runAndWait(() -> scene.getPreferences().isReducedMotion()), "SYSTEM leaves it to the platform");

        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        FxTester.waitForEvents();
        assertTrue(FxTester.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxTester.runAndWait(() -> Motion.isOn(label)));

        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL));
        FxTester.waitForEvents();
        assertTrue(FxTester.runAndWait(() -> Motion.isOn(label)));

        // the phones, where glass has no preferences
        var systemReduced = new SimpleBooleanProperty(true);
        FxTester.runAndWait(() -> {
            MobileTheme.Host.setSystemReducedMotion(systemReduced);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
        });
        FxTester.waitForEvents();
        assertTrue(FxTester.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertTrue(FxTester.runAndWait(() -> Motion.isReduced(label)));
        FxTester.runAndWait(() -> systemReduced.set(false));
        FxTester.waitForEvents();
        assertFalse(FxTester.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxTester.runAndWait(() -> Motion.isReduced(label)));
        FxTester.runAndWait(() -> MobileTheme.Host.setSystemReducedMotion(null));
    }

    // FULL moves, REDUCED leaves out stretches and zooms, CROSS_FADE also fades pages and sheets, OFF changes at once,
    // each also as the root's pseudo-classes for the stylesheets. SYSTEM is iOS's Reduce Motion, with Prefer
    // Cross-Fade Transitions or without, or Android's Remove animations by the theme's platform.
    @FxTest
    public void levelsOfTheAnimations() throws Exception {
        var label = new Label("plain");
        var scene = FxTester.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        var systemReduced = new SimpleBooleanProperty(false);
        var systemCrossFade = new SimpleBooleanProperty(false);
        try {
            FxTester.runAndWait(() -> {
                MobileTheme.Host.setSystemReducedMotion(systemReduced);
                MobileTheme.Host.setSystemCrossFade(systemCrossFade);
            });
            assertLevel(scene, label, MobileTheme.Animations.FULL, "SYSTEM without the system's reduced motion");
            FxTester.runAndWait(() -> systemCrossFade.set(true));
            assertLevel(scene, label, MobileTheme.Animations.FULL, "SYSTEM with cross-fade alone");
            FxTester.runAndWait(() -> {
                systemReduced.set(true);
                systemCrossFade.set(false);
            });
            assertLevel(scene, label, MobileTheme.Animations.REDUCED, "SYSTEM on iOS");
            FxTester.runAndWait(() -> systemCrossFade.set(true));
            assertLevel(scene, label, MobileTheme.Animations.CROSS_FADE, "SYSTEM on iOS with cross-fade");
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
            assertLevel(scene, label, MobileTheme.Animations.OFF, "SYSTEM on Android");

            for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.REDUCED,
                    MobileTheme.Animations.CROSS_FADE, MobileTheme.Animations.OFF}) {
                FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(level));
                assertLevel(scene, label, level, "whatever the system says, on Android");
                FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
                assertLevel(scene, label, level, "and on iOS");
                FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
            }
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
                MobileTheme.Host.setSystemReducedMotion(null);
                MobileTheme.Host.setSystemCrossFade(null);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    private static void assertLevel(Scene scene, Label label, MobileTheme.Animations level, String message) {
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var root = scene.getRoot().getPseudoClassStates();
            boolean reduced = level == MobileTheme.Animations.REDUCED || level == MobileTheme.Animations.CROSS_FADE;
            boolean crossFade = level == MobileTheme.Animations.CROSS_FADE;
            assertEquals(level != MobileTheme.Animations.FULL, scene.getPreferences().isReducedMotion(), level + " " + message);
            assertEquals(level != MobileTheme.Animations.OFF, Motion.isOn(label), level + " " + message);
            assertEquals(reduced, Motion.isReduced(label), level + " " + message);
            assertEquals(crossFade, Motion.isCrossFade(label), level + " " + message);
            assertEquals(reduced, root.contains(PseudoClass.getPseudoClass("motion-reduced")), level + " " + message);
            assertEquals(crossFade, root.contains(PseudoClass.getPseudoClass("motion-cross-fade")), level + " " + message);
            assertEquals(level == MobileTheme.Animations.OFF, root.contains(PseudoClass.getPseudoClass("motion-off")), level + " " + message);
        });
    }

    // STANDARD by default, each scheme as one pseudo-class on the root and as -mobile-motion-scheme on every node,
    // which an app's stylesheet sets for a part of the scene. The levels of the animations stay as they were.
    @FxTest
    public void androidMotionSchemes() throws Exception {
        var outer = new Switch();
        var inner = new Switch();
        var part = new StackPane(new VBox(inner));
        part.getStyleClass().add("views-part");
        var scene = FxTester.showScene(() -> {
            var content = new Scene(new VBox(new StackPane(outer), part), 300, 200);
            content.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(
                    ".views-part, .views-part * { -mobile-motion-scheme: views; }".getBytes(StandardCharsets.UTF_8)));
            return content;
        }, 300, 200);
        try {
            FxTester.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
            });
            assertEquals(MobileTheme.AndroidMotion.STANDARD, MobileTheme.androidMotionProperty().get(), "the default");
            for (var scheme : List.of(MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE,
                    MobileTheme.AndroidMotion.VIEWS, MobileTheme.AndroidMotion.STANDARD)) {
                FxTester.runAndWait(() -> MobileTheme.androidMotionProperty().set(scheme));
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> {
                    var root = scene.getRoot().getPseudoClassStates();
                    for (var each : MobileTheme.AndroidMotion.values()) {
                        assertEquals(each == scheme, root.contains(PseudoClass.getPseudoClass("motion-" + each.name().toLowerCase())),
                                scheme + " " + each);
                    }
                    assertFalse(root.contains(PseudoClass.getPseudoClass("motion-reduced")), scheme + " full motion");
                    assertEquals(scheme, ((SwitchSkin) outer.getSkin()).getMotionScheme(), scheme + " on a node in the scene");
                    assertEquals(MobileTheme.AndroidMotion.VIEWS, ((SwitchSkin) inner.getSkin()).getMotionScheme(), scheme + " the app's part");
                });
            }
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("motion-standard")),
                    "also on iOS, whose motion ignores it"));
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.androidMotionProperty().set(MobileTheme.AndroidMotion.STANDARD);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
        assertThrows(NullPointerException.class, () -> MobileTheme.androidMotionProperty().set(null));
    }

    @FxTest
    public void platformSwapsTheStylesheet() throws Exception {
        var button = new Button("plain");
        var scene = FxTester.showScene(() -> new Scene(new StackPane(button)), 300, 200);
        FxTester.waitForEvents();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        double iosHeight = FxTester.runAndWait(() -> button.getHeight());

        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTester.waitForEvents();
        assertTrue(Application.getUserAgentStylesheet().endsWith("/android.css"), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("android")));
        assertFalse(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        assertEquals(44, iosHeight, 0.5, "iOS touch target");
        assertEquals(48, FxTester.runAndWait(() -> button.getHeight()), 0.5, "Android touch target");

        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.setPlatform(MobileOs.DESKTOP));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.platformProperty().set(MobileOs.DESKTOP));
        assertEquals(MobileOs.IOS, MobileTheme.getPlatform(), "the property checks as the setter");
    }

    // a skin that only one theme names goes with the switch, as the stock skin in the other, and leaves each control
    // that the themes give two skins as a new one on the platform: as many parts, cached only where the new one is
    @FxTest
    public void platformSwapsTheSkins() throws Exception {
        List<Supplier<Node>> kinds = List.of(() -> new Button("button"), () -> new ToggleButton("toggle"),
                () -> new RadioButton("radio"), MobileThemeTest::elevated, () -> new ProgressBar(0.5), ProgressBar::new,
                () -> new ProgressIndicator(0.5), ProgressIndicator::new, Slider::new, TextField::new, PasswordField::new,
                TimePicker::new, MobileThemeTest::dialogPane);
        var swapped = FxTester.runAndWait(() -> kinds.stream().map(Supplier::get).toList());
        var button = swapped.get(0);
        var toggle = swapped.get(1);
        var radio = swapped.get(2);
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        try {
            var scene = FxTester.showScene(() -> new Scene(new VBox(new VBox(swapped.toArray(Node[]::new)))), 400, 800);
            FxTester.waitForEvents();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxTester.waitForEvents();
                boolean ios = platform == MobileOs.IOS;
                assertEquals(ios ? ButtonSkin.class : RippleButtonSkin.class, FxTester.runAndWait(() -> ((Button) button).getSkin().getClass()), platform.name());
                assertEquals(ios ? ToggleButtonSkin.class : RippleToggleButtonSkin.class, FxTester.runAndWait(() -> ((ToggleButton) toggle).getSkin().getClass()), platform.name());
                assertEquals(ios ? CheckmarkRadioButtonSkin.class : RadioButtonSkin.class, FxTester.runAndWait(() -> ((RadioButton) radio).getSkin().getClass()), platform.name());

                var fresh = FxTester.runAndWait(() -> kinds.stream().map(Supplier::get).toList());
                var page = (Pane) scene.getRoot();
                FxTester.runAndWait(() -> page.getChildren().add(new VBox(fresh.toArray(Node[]::new))));
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> {
                    for (int i = 0; i < kinds.size(); i++) {
                        var was = parts(swapped.get(i));
                        var now = parts(fresh.get(i));
                        String at = platform + " " + was;
                        assertEquals(now.getChildrenUnmodifiable().size(), was.getChildrenUnmodifiable().size(), at + " " + was.getChildrenUnmodifiable());
                        assertEquals(now.isCache(), was.isCache(), at + " cached");
                    }
                    page.getChildren().removeLast();
                });
            }
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // a stock style class on another control picks a skin of the wrong type. JavaFX logs that and keeps the stock skin
    @FxTest
    public void otherControlsStyleClassKeepsTheStockSkin() throws Exception {
        var button = FxTester.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var created = new Button("button");
            created.getStyleClass().add("menu-button");
            return created;
        });
        try {
            FxTester.showScene(() -> new Scene(new MobileRoot(new VBox(button))), 300, 200);
            FxTester.waitForEvents();
            assertEquals(ButtonSkin.class, FxTester.runAndWait(() -> button.getSkin().getClass()));
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // a DatePicker as a new one on the platform: UIDatePicker's compact style takes no text, Android's field does
    @FxTest
    public void platformRemakesTheDatePicker() throws Exception {
        var picker = FxTester.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 18)));
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        try {
            FxTester.showScene(() -> new Scene(new VBox(picker)), 300, 200);
            FxTester.waitForEvents();
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxTester.waitForEvents();
                boolean ios = platform == MobileOs.IOS;
                assertInstanceOf(CalendarDatePickerSkin.class, FxTester.runAndWait(picker::getSkin), platform.name());
                assertEquals(!ios, FxTester.runAndWait(picker::isEditable), platform.name());
                assertEquals(ios, FxTester.runAndWait(() -> picker.getEditor().isMouseTransparent()), platform.name());
            }
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // a text of the body role follows the system's text size through the application's stylesheet, the shipped one at 1.0
    @FxTest
    public void fontScaleSizesTheRoles() throws Exception {
        var row = new ListItem();
        row.setTitle("title");
        var scene = FxTester.showScene(() -> new Scene(new StackPane(row)), 300, 200);
        var host = FxTester.runAndWait(() -> FakeHost.install());
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxTester.waitForEvents();
                int base = TextRole.BODY.basePx(platform);
                assertEquals(base, titleSize(row), platform + " at 1.0");

                FxTester.runAndWait(() -> host.setFontScale(1.3));
                FxTester.waitForEvents();
                assertEquals(Math.round(FontScaleTables.px(platform, TextRole.BODY, 1.3)), titleSize(row), platform + " at 1.3");

                FxTester.runAndWait(() -> host.setFontScale(1));
                FxTester.waitForEvents();
                assertEquals(base, titleSize(row), platform + " back at 1.0");
                assertEquals(MobileTheme.getStylesheet(platform), Application.getUserAgentStylesheet(), platform + " at 1.0");
            }
            assertEquals(List.of(), FxTester.runAndWait(() -> List.copyOf(scene.getStylesheets())), "no sheet of its own");
            assertThrows(IllegalArgumentException.class, () -> host.setFontScale(0));
        } finally {
            FxTester.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a plain label, sized by the root's rule, and a button, by its own, follow the system's text size too
    @FxTest
    public void fontScaleSizesTheControls() throws Exception {
        var label = new Label("label");
        var button = new Button("button");
        FxTester.showScene(() -> new Scene(new VBox(label, button)), 300, 200);
        var host = FxTester.runAndWait(() -> FakeHost.install());
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    host.setFontScale(1.3);
                });
                FxTester.waitForEvents();
                assertEquals(Math.round(FontScaleTables.px(platform, TextRole.BODY, 1.3)), fontSize(label), platform + " label");
                assertEquals(Math.round(FontScaleTables.px(platform, TextRole.BUTTON, 1.3)), fontSize(button), platform + " button");
                FxTester.runAndWait(() -> host.setFontScale(1));
            }
        } finally {
            FxTester.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // on iOS the symbols beside text grow with it as UIKit's, the bar's stop at its cap; Android's icons and a form field's
    // leading icon, as UITextField's leftView, keep their size
    @FxTest
    public void fontScaleGrowsTheSymbolsOnIos() throws Exception {
        var row = new ListItem();
        row.setTitle("title");
        row.setLeading(Icons.WIFI.create());
        row.setAccessory(ListItem.Accessory.DISCLOSURE);
        var checked = new ListItem();
        checked.setTitle("checked");
        checked.setAccessory(ListItem.Accessory.CHECKMARK);
        var detail = new ListItem();
        detail.setTitle("detail");
        detail.setAccessory(ListItem.Accessory.DETAIL);
        var field = new FormField("field", "text");
        field.setLeadingIcon(Icons.SEARCH);
        field.setTrailing(new IconButton(Icons.CLOSE, () -> {
        }));
        var pane = new TitledPane("title", new Label("content"));
        var search = new SearchBar();
        var bar = new TopAppBar("title");
        bar.getActions().add(new IconButton(Icons.ADD, () -> {
        }));
        FxTester.showScene(() -> new Scene(new VBox(bar, search, row, checked, detail, field, pane)), 400, 600);
        var host = FxTester.runAndWait(() -> FakeHost.install());
        var symbols = List.of(".list-item > .accessory .icon", ".list-item > .leading > .icon", ".titled-pane .arrow-button > .icon",
                ".search-icon", ".top-app-bar .icon-button > .icon", ".list-item > .accessory.checkmark .icon",
                ".list-item > .accessory.detail .icon", ".form-field .leading > .icon", ".form-field .trailing .icon");
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var sizes = new LinkedHashMap<String, List<Double>>();
                for (double scale : new double[]{1, 2, 3}) {
                    FxTester.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        host.setFontScale(scale);
                    });
                    FxTester.waitForEvents();
                    for (var symbol : symbols) {
                        var icon = (Region) FxTester.runAndWait(() -> pane.getScene().getRoot().lookup(symbol));
                        sizes.computeIfAbsent(symbol, key -> new ArrayList<>()).add(FxTester.runAndWait(icon::getPrefWidth));
                    }
                    for (var target : List.of(".accessory.detail > .icon-button", ".form-field .trailing > .icon-button")) {
                        var button = (Region) FxTester.runAndWait(() -> pane.getScene().getRoot().lookup(target));
                        var icon = (Region) FxTester.runAndWait(() -> button.lookup(".icon"));
                        assertTrue(FxTester.runAndWait(() -> button.getWidth() >= icon.getWidth()), platform + " " + target + " holds its icon at " + scale);
                    }
                }
                sizes.forEach((symbol, size) -> {
                    if (platform == MobileOs.ANDROID || symbol.equals(".form-field .leading > .icon")) {
                        assertEquals(List.of(24.0, 24.0, 24.0), size, platform + " " + symbol);
                    } else if (symbol.startsWith(".top-app-bar")) {
                        assertTrue(size.get(1) > size.get(0) && size.get(2).equals(size.get(1)), platform + " " + symbol + " " + size);
                    } else {
                        assertTrue(size.get(1) > size.get(0) && size.get(2) > size.get(1), platform + " " + symbol + " " + size);
                    }
                });
                FxTester.runAndWait(() -> host.setFontScale(1));
            }
        } finally {
            FxTester.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // an app's rule of one class wins over the theme's longer selector of the role at any text size
    @FxTest
    public void appRuleBeatsThemeAtScale() throws Exception {
        var row = new ListItem();
        row.setTitle("title");
        FxTester.runAndWait(() -> row.getTitleLabel().getStyleClass().add("my-title"));
        FxTester.showScene(() -> {
            var scene = new Scene(new StackPane(row));
            scene.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(
                    ".my-title { -fx-font-size: 24px; }".getBytes(StandardCharsets.UTF_8)));
            return scene;
        }, 300, 200);
        var host = FxTester.runAndWait(() -> FakeHost.install());
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    host.setFontScale(1.3);
                });
                FxTester.waitForEvents();
                assertEquals(24, titleSize(row), platform + " at 1.3");
            }
        } finally {
            FxTester.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a font from code wins over the theme's size of the control, as over any user-agent rule
    @FxTest
    public void setFontSurvivesScale() throws Exception {
        var button = FxTester.runAndWait(() -> {
            var plain = new Button("button");
            plain.setFont(Font.font(30));
            return plain;
        });
        FxTester.showScene(() -> new Scene(new VBox(button)), 300, 200);
        var host = FxTester.runAndWait(() -> FakeHost.install());
        try {
            FxTester.runAndWait(() -> host.setFontScale(1.3));
            FxTester.waitForEvents();
            assertEquals(30, fontSize(button), "at 1.3");
        } finally {
            FxTester.runAndWait(host::close);
        }
    }

    // the scaled theme is a data: URI without a base, so nothing in it may resolve against the theme's location
    @Test
    public void themesResolveNothing() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            String name = MobileTheme.themeResource(platform);
            String css;
            try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
                css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            for (var reference : List.of("url(", "@import", "@font-face")) {
                assertFalse(css.contains(reference), name + " " + reference);
            }
        }
    }

    // app fonts replace the theme families. The medium family goes into the Roboto Medium rules, or else the regular
    // family does. Null brings the theme families back
    private static long count(String sheet, String family) {
        return Pattern.compile('"' + family + '"').matcher(sheet).results().count();
    }

    @FxTest
    public void fontReplacesTheThemesFonts() throws Exception {
        var label = new Label("label");
        label.getStyleClass().add("type-label-large");
        FxTester.showScene(() -> new Scene(new VBox(label)), 300, 200);
        var host = FxTester.runAndWait(() -> FakeHost.install());
        try {
            for (double scale : List.of(1.0, 1.3)) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setPlatform(MobileOs.ANDROID);
                    host.setFontScale(scale);
                });
                // the default theme rules
                long medium = count(sheet(MobileOs.ANDROID, scale), "Roboto Medium");
                long regular = count(sheet(MobileOs.ANDROID, scale), "Roboto");
                assertTrue(medium > 0 && regular > 0, medium + " medium and " + regular + " regular rules at " + scale);
                FxTester.runAndWait(() -> {
                    MobileTheme.setFontFamily("X", "X Medium");
                });
                String android = sheet(MobileOs.ANDROID, scale);
                assertFalse(android.contains("\"Roboto"), "Android at " + scale);
                assertEquals(medium, count(android, "X Medium"), "Android's medium rules at " + scale);
                String ios = sheet(MobileOs.IOS, scale);
                assertFalse(ios.contains("\"System\"") || ios.contains("\"Roboto"), "iOS at " + scale);
                assertTrue(ios.contains("-fx-font-family: \"X\";"), "iOS at " + scale);

                FxTester.runAndWait(() -> MobileTheme.setFontFamily("Inter", null));
                assertEquals(medium + regular, count(sheet(MobileOs.ANDROID, scale), "Inter"),
                        "Android's regular and medium rules at " + scale);

                FxTester.runAndWait(() -> MobileTheme.setFontFamily("Roboto", null));
                FxTester.waitForEvents();
                assertEquals("Roboto", FxTester.runAndWait(() -> label.getFont().getFamily()), "at " + scale);
                FxTester.runAndWait(() -> MobileTheme.setFontFamily("Roboto", "Roboto Medium"));
                FxTester.waitForEvents();
                assertEquals("Roboto Medium", FxTester.runAndWait(() -> label.getFont().getFamily()), "at " + scale);
                FxTester.runAndWait(() -> MobileTheme.setFontFamily(null, null));
                FxTester.waitForEvents();
                assertEquals("Roboto Medium", FxTester.runAndWait(() -> label.getFont().getFamily()), "at " + scale);
                assertTrue(sheet(MobileOs.ANDROID, scale).contains("\"Roboto Medium\""), "restored at " + scale);
            }
        } finally {
            FxTester.runAndWait(() -> {
                host.close();
                MobileTheme.setFontFamily(null, null);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a medium family needs a regular one, and no name may close the CSS string
    @Test
    public void fontFamilyRejectsBadNames() {
        var noRegular = assertThrows(IllegalArgumentException.class, () -> MobileTheme.setFontFamily(null, "X Medium"));
        assertTrue(noRegular.getMessage().contains("X Medium"), noRegular.getMessage());
        var quote = assertThrows(IllegalArgumentException.class, () -> MobileTheme.setFontFamily("X", "X\" Medium"));
        assertTrue(quote.getMessage().contains("X\" Medium"), quote.getMessage());
        assertNull(MobileTheme.getFontFamily());
    }

    // the cached sheet follows a change of the medium family alone
    @FxTest
    public void sheetFollowsTheMediumFamily() throws Exception {
        try {
            FxTester.runAndWait(() -> MobileTheme.setFontFamily("X", "X Medium"));
            String medium = sheet(MobileOs.ANDROID, 1);
            FxTester.runAndWait(() -> MobileTheme.setFontFamily("X", "X Semibold"));
            String semibold = sheet(MobileOs.ANDROID, 1);
            assertTrue(medium.contains("\"X Medium\""));
            assertTrue(semibold.contains("\"X Semibold\"") && !semibold.contains("\"X Medium\""));
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setFontFamily(null, null));
        }
    }

    // a seed restyles Android's accent and tinted neutrals, iOS's accent alone, and null brings the stock colors back
    @FxTest
    public void accentRestylesLive() throws Exception {
        var accentProbe = new Region();
        accentProbe.setStyle("-fx-background-color: -color-primary;");
        var neutralProbe = new Region();
        neutralProbe.setStyle("-fx-background-color: -color-surface;");
        var scene = FxTester.showScene(() -> new Scene(new VBox(accentProbe, neutralProbe)), 300, 200);
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxTester.waitForEvents();
                var stockAccent = fill(accentProbe);
                var stockNeutral = fill(neutralProbe);

                FxTester.runAndWait(() -> MobileTheme.setAccent(Color.web("#E96E38")));
                FxTester.waitForEvents();
                assertNotEquals(stockAccent, fill(accentProbe), platform + " accent");
                if (platform == MobileOs.ANDROID) {
                    assertEquals(Color.web("#a53c05"), fill(accentProbe), "primary");
                    assertNotEquals(stockNeutral, fill(neutralProbe), "the tinted surface");
                } else {
                    assertEquals(Color.web("#E96E38"), fill(accentProbe), "the seed itself");
                    assertEquals(stockNeutral, fill(neutralProbe), "the system's neutrals");
                }

                FxTester.runAndWait(() -> MobileTheme.setAccent(null));
                FxTester.waitForEvents();
                assertEquals(stockAccent, fill(accentProbe), platform + " stock accent");
                assertEquals(stockNeutral, fill(neutralProbe), platform + " stock neutral");
            }
            assertEquals(0, FxTester.runAndWait(() -> scene.getStylesheets().size()), "the accent's sheet is gone");
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.setAccent(null);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a dark seed makes the dark scheme and leaves the light one to the light seed, one seed makes both
    @FxTest
    public void accentDarkSeedsTheDarkScheme() throws Exception {
        var accentProbe = new Region();
        accentProbe.setStyle("-fx-background-color: -color-primary;");
        FxTester.showScene(() -> new Scene(new VBox(accentProbe)), 300, 200);
        var light = Color.web("#E96E38");
        var dark = Color.web("#3a7bd5");
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxTester.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.setAccent(light, dark);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxTester.waitForEvents();
                assertEquals(primary(platform, false, light), fill(accentProbe), platform + " light from the light seed");
                FxTester.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
                FxTester.waitForEvents();
                assertEquals(primary(platform, true, dark), fill(accentProbe), platform + " dark from the dark seed");

                FxTester.runAndWait(() -> MobileTheme.setAccent(light, null));
                FxTester.waitForEvents();
                assertEquals(primary(platform, true, light), fill(accentProbe), platform + " dark from the one seed");
            }
        } finally {
            FxTester.runAndWait(() -> {
                MobileTheme.setAccent(null, null);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    private static Color primary(MobileOs platform, boolean dark, Color seed) {
        int argb = 0xff000000 | (int) Math.round(seed.getRed() * 255) << 16 | (int) Math.round(seed.getGreen() * 255) << 8
                | (int) Math.round(seed.getBlue() * 255);
        return Color.web(AccentSheet.tokens(platform, dark, argb).get("primary"));
    }

    private static Color fill(Region region) {
        return FxTester.runAndWait(() -> (Color) region.getBackground().getFills().get(0).getFill());
    }

    // On a system without Roboto the Android theme's text is in the bundled one, bold text in its Bold, and
    // Medium is a family of its own since JavaFX knows a regular and a bold font per family
    @FxTest
    public void androidThemeBringsRoboto() throws Exception {
        var plain = new Label("plain");
        var bold = new Label("bold");
        bold.setStyle("-fx-font-weight: bold;");
        var medium = new Label("medium");
        medium.setStyle("-fx-font-family: \"Roboto Medium\";");
        FxTester.showScene(() -> new Scene(new VBox(plain, bold, medium)), 300, 200);
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTester.waitForEvents();
        try {
            assertEquals("Roboto", FxTester.runAndWait(() -> plain.getFont().getName()));
            assertEquals("Roboto Bold", FxTester.runAndWait(() -> bold.getFont().getName()));
            assertEquals("Roboto Medium", FxTester.runAndWait(() -> medium.getFont().getName()));
            var font = Font.font("Roboto", FontWeight.BOLD, 17);
            assertEquals("Roboto Bold", font.getName());
            assertEquals("Bold", font.getStyle());
        } finally {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // Off Apple's systems the iOS theme draws in the bundled Roboto, on them in the System font, SF
    @FxTest
    public void iosThemeDrawsInSfOrRoboto() throws Exception {
        var plain = new Label("plain");
        var bold = new Label("bold");
        bold.setStyle("-fx-font-weight: bold;");
        FxTester.showScene(() -> new Scene(new VBox(plain, bold)), 300, 200);
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        FxTester.waitForEvents();
        boolean sf = MobileTheme.systemFontIsSf();
        assertEquals(sf ? "System" : "Roboto", FxTester.runAndWait(() -> plain.getFont().getFamily()));
        assertEquals(sf ? "System" : "Roboto", FxTester.runAndWait(() -> bold.getFont().getFamily()));
        assertEquals(sf ? "System Bold" : "Roboto Bold", FxTester.runAndWait(() -> bold.getFont().getName()));
    }

    private static double titleSize(ListItem row) {
        return FxTester.runAndWait(() -> row.getTitleLabel().getFont().getSize());
    }

    private static String sheet(MobileOs platform, double scale) {
        String uri = FontScaleSheet.of(platform, scale);
        return new String(Base64.getDecoder().decode(uri.substring(uri.indexOf(',') + 1)), StandardCharsets.UTF_8);
    }

    private static double fontSize(Labeled labeled) {
        return FxTester.runAndWait(() -> labeled.getFont().getSize());
    }

    private static double brightness(Labeled labeled) {
        return FxTester.runAndWait(() -> ((Color) labeled.getTextFill()).getBrightness());
    }

    // Material's raised button, which casts a shadow on Android only
    private static Button elevated() {
        var button = new Button("elevated");
        button.getStyleClass().add("elevated");
        return button;
    }

    private static DialogPane dialogPane() {
        var pane = new DialogPane();
        pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        return pane;
    }

    // the control whose parts a skin makes, the button bar of a dialog pane
    private static Parent parts(Node node) {
        return node instanceof DialogPane pane ? (Parent) pane.lookup(".button-bar") : (Parent) node;
    }

}
