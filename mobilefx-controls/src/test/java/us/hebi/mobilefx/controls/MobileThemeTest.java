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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The appearance as the scene's color scheme, the animations as its reduced motion and the root's level of
 * motion, Android's motion scheme as the root's pseudo-class and -mobile-motion-scheme, and the platform as the application's stylesheet and the controls' skins, all switched live on a showing scene, the
 * system's text size by the text roles, and the Android theme's own Roboto
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MobileThemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.Host.setSystemDark(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.Host.setSystemReducedMotion(null);
            MobileTheme.androidMotionProperty().set(MobileTheme.AndroidMotion.STANDARD);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @TestFx
    public void systemSafeAreaFollowsItsSource() {
        FxPlatform.runAndWait(() -> {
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
    @TestFx
    public void menusShareTheShellsSafeArea() {
        FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void appearanceSwitchesLive() throws Exception {
        var label = new Label("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxPlatform.waitForEvents();
        assertEquals(FxPlatform.runAndWait(() -> Platform.getPreferences().getColorScheme()),
                FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()), "SYSTEM leaves it to the platform");

        FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
        FxPlatform.waitForEvents();
        assertEquals(ColorScheme.DARK, FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) > 0.5, "light text in dark");

        FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
        FxPlatform.waitForEvents();
        assertTrue(brightness(label) < 0.5, "dark text in light");

        // the phones, where glass has no preferences
        var systemDark = new SimpleBooleanProperty(true);
        FxPlatform.runAndWait(() -> {
            MobileTheme.Host.setSystemDark(systemDark);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
        });
        FxPlatform.waitForEvents();
        assertEquals(ColorScheme.DARK, FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()));
        FxPlatform.runAndWait(() -> systemDark.set(false));
        FxPlatform.waitForEvents();
        assertEquals(ColorScheme.LIGHT, FxPlatform.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) < 0.5);
        FxPlatform.runAndWait(() -> MobileTheme.Host.setSystemDark(null));
    }

    // what the theme draws, for an app's own colors: the property and :dark on the root, also for SYSTEM
    @TestFx
    public void darkFollowsTheAppearance() throws Exception {
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(new Label("plain"))), 300, 200);
        var systemDark = new SimpleBooleanProperty(false);
        try {
            FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM));
            assertDark(scene, FxPlatform.runAndWait(() -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK),
                    "SYSTEM without a source is the platform's");
            FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            assertDark(scene, true, "DARK");
            FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
            assertDark(scene, false, "LIGHT");
            FxPlatform.runAndWait(() -> {
                MobileTheme.Host.setSystemDark(systemDark);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            });
            assertDark(scene, false, "SYSTEM light");
            FxPlatform.runAndWait(() -> systemDark.set(true));
            assertDark(scene, true, "SYSTEM dark");
            FxPlatform.runAndWait(() -> systemDark.set(false));
            assertDark(scene, false, "SYSTEM light again");
            FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            assertDark(scene, true, "DARK over a light system");
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.Host.setSystemDark(null);
            });
        }
    }

    private static void assertDark(Scene scene, boolean dark, String message) {
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(dark, MobileTheme.isDark(), message);
            assertEquals(dark, MobileTheme.darkProperty().get(), message);
            assertEquals(dark, scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("dark")), message);
        });
    }

    // the icons of Android's system bars on a light app under a dark system were white on white
    @TestFx
    public void appearanceTellsTheSystem() {
        var told = new ArrayList<MobileTheme.Appearance>();
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            try {
                MobileTheme.Host.setSystemAppearance(told::add);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            } finally {
                MobileTheme.Host.setSystemAppearance(null);
            }
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK);
        });
        assertEquals(List.of(MobileTheme.Appearance.SYSTEM, MobileTheme.Appearance.LIGHT,
                MobileTheme.Appearance.DARK, MobileTheme.Appearance.SYSTEM), told);
        FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM));
    }

    @TestFx
    public void animationsBecomeReducedMotion() throws Exception {
        var label = new Label("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxPlatform.waitForEvents();
        assertEquals(FxPlatform.runAndWait(() -> Platform.getPreferences().isReducedMotion()),
                FxPlatform.runAndWait(() -> scene.getPreferences().isReducedMotion()), "SYSTEM leaves it to the platform");

        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxPlatform.runAndWait(() -> Motion.isOn(label)));

        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL));
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(() -> Motion.isOn(label)));

        // the phones, where glass has no preferences
        var systemReduced = new SimpleBooleanProperty(true);
        FxPlatform.runAndWait(() -> {
            MobileTheme.Host.setSystemReducedMotion(systemReduced);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
        });
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertTrue(FxPlatform.runAndWait(() -> Motion.isReduced(label)));
        FxPlatform.runAndWait(() -> systemReduced.set(false));
        FxPlatform.waitForEvents();
        assertFalse(FxPlatform.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxPlatform.runAndWait(() -> Motion.isReduced(label)));
        FxPlatform.runAndWait(() -> MobileTheme.Host.setSystemReducedMotion(null));
    }

    // FULL moves, REDUCED leaves out stretches and zooms, CROSS_FADE also fades pages and sheets, OFF changes at once,
    // each also as the root's pseudo-classes for the stylesheets. SYSTEM is iOS's Reduce Motion, with Prefer
    // Cross-Fade Transitions or without, or Android's Remove animations by the theme's platform.
    @TestFx
    public void levelsOfTheAnimations() throws Exception {
        var label = new Label("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        var systemReduced = new SimpleBooleanProperty(false);
        var systemCrossFade = new SimpleBooleanProperty(false);
        try {
            FxPlatform.runAndWait(() -> {
                MobileTheme.Host.setSystemReducedMotion(systemReduced);
                MobileTheme.Host.setSystemCrossFade(systemCrossFade);
            });
            assertLevel(scene, label, MobileTheme.Animations.FULL, "SYSTEM without the system's reduced motion");
            FxPlatform.runAndWait(() -> systemCrossFade.set(true));
            assertLevel(scene, label, MobileTheme.Animations.FULL, "SYSTEM with cross-fade alone");
            FxPlatform.runAndWait(() -> {
                systemReduced.set(true);
                systemCrossFade.set(false);
            });
            assertLevel(scene, label, MobileTheme.Animations.REDUCED, "SYSTEM on iOS");
            FxPlatform.runAndWait(() -> systemCrossFade.set(true));
            assertLevel(scene, label, MobileTheme.Animations.CROSS_FADE, "SYSTEM on iOS with cross-fade");
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
            assertLevel(scene, label, MobileTheme.Animations.OFF, "SYSTEM on Android");

            for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.REDUCED,
                    MobileTheme.Animations.CROSS_FADE, MobileTheme.Animations.OFF}) {
                FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(level));
                assertLevel(scene, label, level, "whatever the system says, on Android");
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
                assertLevel(scene, label, level, "and on iOS");
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
            }
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
                MobileTheme.Host.setSystemReducedMotion(null);
                MobileTheme.Host.setSystemCrossFade(null);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    private static void assertLevel(Scene scene, Label label, MobileTheme.Animations level, String message) {
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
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
    @TestFx
    public void androidMotionSchemes() throws Exception {
        var outer = new Switch();
        var inner = new Switch();
        var part = new StackPane(new VBox(inner));
        part.getStyleClass().add("views-part");
        var scene = FxPlatform.showScene(() -> {
            var content = new Scene(new VBox(new StackPane(outer), part), 300, 200);
            content.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(
                    ".views-part, .views-part * { -mobile-motion-scheme: views; }".getBytes(StandardCharsets.UTF_8)));
            return content;
        }, 300, 200);
        try {
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
            });
            assertEquals(MobileTheme.AndroidMotion.STANDARD, MobileTheme.androidMotionProperty().get(), "the default");
            for (var scheme : List.of(MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE,
                    MobileTheme.AndroidMotion.VIEWS, MobileTheme.AndroidMotion.STANDARD)) {
                FxPlatform.runAndWait(() -> MobileTheme.androidMotionProperty().set(scheme));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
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
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("motion-standard")),
                    "also on iOS, whose motion ignores it"));
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.androidMotionProperty().set(MobileTheme.AndroidMotion.STANDARD);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
        assertThrows(NullPointerException.class, () -> MobileTheme.androidMotionProperty().set(null));
    }

    @TestFx
    public void platformSwapsTheStylesheet() throws Exception {
        var button = new Button("plain");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(button)), 300, 200);
        FxPlatform.waitForEvents();
        assertTrue(Application.getUserAgentStylesheet().endsWith("/ios.css"), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        double iosHeight = FxPlatform.runAndWait(() -> button.getHeight());

        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxPlatform.waitForEvents();
        assertTrue(Application.getUserAgentStylesheet().endsWith("/android.css"), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("android")));
        assertFalse(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        assertEquals(44, iosHeight, 0.5, "iOS touch target");
        assertEquals(48, FxPlatform.runAndWait(() -> button.getHeight()), 0.5, "Android touch target");

        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.setPlatform(MobileOs.DESKTOP));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.platformProperty().set(MobileOs.DESKTOP));
        assertEquals(MobileOs.IOS, MobileTheme.getPlatform(), "the property checks as the setter");
    }

    // a skin that only one theme names goes with the switch, as the stock skin in the other, and leaves each control
    // that the themes give two skins as a new one on the platform: as many parts, cached only where the new one is
    @TestFx
    public void platformSwapsTheSkins() throws Exception {
        List<Supplier<Node>> kinds = List.of(() -> new Button("button"), () -> new ToggleButton("toggle"),
                () -> new RadioButton("radio"), MobileThemeTest::elevated, () -> new ProgressBar(0.5), ProgressBar::new,
                () -> new ProgressIndicator(0.5), ProgressIndicator::new, Slider::new, TextField::new, PasswordField::new,
                TimePicker::new, MobileThemeTest::dialogPane);
        var swapped = FxPlatform.runAndWait(() -> kinds.stream().map(Supplier::get).toList());
        var button = swapped.get(0);
        var toggle = swapped.get(1);
        var radio = swapped.get(2);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        try {
            var scene = FxPlatform.showScene(() -> new Scene(new VBox(new VBox(swapped.toArray(Node[]::new)))), 400, 800);
            FxPlatform.waitForEvents();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxPlatform.waitForEvents();
                boolean ios = platform == MobileOs.IOS;
                assertEquals(ios ? ButtonSkin.class : RippleButtonSkin.class, FxPlatform.runAndWait(() -> ((Button) button).getSkin().getClass()), platform.name());
                assertEquals(ios ? ToggleButtonSkin.class : RippleToggleButtonSkin.class, FxPlatform.runAndWait(() -> ((ToggleButton) toggle).getSkin().getClass()), platform.name());
                assertEquals(ios ? CheckmarkRadioButtonSkin.class : RadioButtonSkin.class, FxPlatform.runAndWait(() -> ((RadioButton) radio).getSkin().getClass()), platform.name());

                var fresh = FxPlatform.runAndWait(() -> kinds.stream().map(Supplier::get).toList());
                var page = (Pane) scene.getRoot();
                FxPlatform.runAndWait(() -> page.getChildren().add(new VBox(fresh.toArray(Node[]::new))));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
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
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // a DatePicker as a new one on the platform: UIDatePicker's compact style takes no text, Android's field does
    @TestFx
    public void platformRemakesTheDatePicker() throws Exception {
        var picker = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 18)));
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        try {
            FxPlatform.showScene(() -> new Scene(new VBox(picker)), 300, 200);
            FxPlatform.waitForEvents();
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxPlatform.waitForEvents();
                boolean ios = platform == MobileOs.IOS;
                assertInstanceOf(CalendarDatePickerSkin.class, FxPlatform.runAndWait(picker::getSkin), platform.name());
                assertEquals(!ios, FxPlatform.runAndWait(picker::isEditable), platform.name());
                assertEquals(ios, FxPlatform.runAndWait(() -> picker.getEditor().isMouseTransparent()), platform.name());
            }
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // a text of the body role follows the system's text size through the scene's FontScaleSheet, swapped in place
    @TestFx
    public void fontScaleSizesTheRoles() throws Exception {
        var row = new ListItem();
        row.setTitle("title");
        var scene = FxPlatform.showScene(() -> new Scene(new StackPane(row)), 300, 200);
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxPlatform.waitForEvents();
                int base = TextRole.BODY.basePx(platform);
                assertEquals(base, titleSize(row), platform + " at 1.0");

                FxPlatform.runAndWait(() -> MobileTheme.Host.setSystemFontScale(1.3));
                FxPlatform.waitForEvents();
                assertEquals(Math.round(base * 1.3), titleSize(row), platform + " at 1.3");

                FxPlatform.runAndWait(() -> MobileTheme.Host.setSystemFontScale(1));
                FxPlatform.waitForEvents();
                assertEquals(base, titleSize(row), platform + " back at 1.0");
            }
            assertEquals(1, FxPlatform.runAndWait(() -> scene.getStylesheets().size()), "one sheet, swapped");
            assertThrows(IllegalArgumentException.class, () -> MobileTheme.Host.setSystemFontScale(0));
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.Host.setSystemFontScale(1);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a seed restyles Android's accent and tinted neutrals, iOS's accent alone, and null brings the stock colors back
    @TestFx
    public void accentRestylesLive() throws Exception {
        var accentProbe = new Region();
        accentProbe.setStyle("-fx-background-color: -color-primary;");
        var neutralProbe = new Region();
        neutralProbe.setStyle("-fx-background-color: -color-surface;");
        var scene = FxPlatform.showScene(() -> new Scene(new VBox(accentProbe, neutralProbe)), 300, 200);
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxPlatform.waitForEvents();
                var stockAccent = fill(accentProbe);
                var stockNeutral = fill(neutralProbe);

                FxPlatform.runAndWait(() -> MobileTheme.setAccent(Color.web("#E96E38")));
                FxPlatform.waitForEvents();
                assertNotEquals(stockAccent, fill(accentProbe), platform + " accent");
                if (platform == MobileOs.ANDROID) {
                    assertEquals(Color.web("#a53c05"), fill(accentProbe), "primary");
                    assertNotEquals(stockNeutral, fill(neutralProbe), "the tinted surface");
                } else {
                    assertEquals(Color.web("#E96E38"), fill(accentProbe), "the seed itself");
                    assertEquals(stockNeutral, fill(neutralProbe), "the system's neutrals");
                }

                FxPlatform.runAndWait(() -> MobileTheme.setAccent(null));
                FxPlatform.waitForEvents();
                assertEquals(stockAccent, fill(accentProbe), platform + " stock accent");
                assertEquals(stockNeutral, fill(neutralProbe), platform + " stock neutral");
            }
            assertEquals(1, FxPlatform.runAndWait(() -> scene.getStylesheets().size()), "the accent's sheet is gone");
        } finally {
            FxPlatform.runAndWait(() -> {
                MobileTheme.setAccent(null);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a dark seed makes the dark scheme and leaves the light one to the light seed, one seed makes both
    @TestFx
    public void accentDarkSeedsTheDarkScheme() throws Exception {
        var accentProbe = new Region();
        accentProbe.setStyle("-fx-background-color: -color-primary;");
        FxPlatform.showScene(() -> new Scene(new VBox(accentProbe)), 300, 200);
        var light = Color.web("#E96E38");
        var dark = Color.web("#3a7bd5");
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxPlatform.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.setAccent(light, dark);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxPlatform.waitForEvents();
                assertEquals(primary(platform, false, light), fill(accentProbe), platform + " light from the light seed");
                FxPlatform.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
                FxPlatform.waitForEvents();
                assertEquals(primary(platform, true, dark), fill(accentProbe), platform + " dark from the dark seed");

                FxPlatform.runAndWait(() -> MobileTheme.setAccent(light, null));
                FxPlatform.waitForEvents();
                assertEquals(primary(platform, true, light), fill(accentProbe), platform + " dark from the one seed");
            }
        } finally {
            FxPlatform.runAndWait(() -> {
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
        return FxPlatform.runAndWait(() -> (Color) region.getBackground().getFills().get(0).getFill());
    }

    // On a system without Roboto the Android theme's text is in the bundled one, bold text in its Bold, and
    // Medium is a family of its own since JavaFX knows a regular and a bold font per family
    @TestFx
    public void androidThemeBringsRoboto() throws Exception {
        var plain = new Label("plain");
        var bold = new Label("bold");
        bold.setStyle("-fx-font-weight: bold;");
        var medium = new Label("medium");
        medium.setStyle("-fx-font-family: \"Roboto Medium\";");
        FxPlatform.showScene(() -> new Scene(new VBox(plain, bold, medium)), 300, 200);
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxPlatform.waitForEvents();
        try {
            assertEquals("Roboto", FxPlatform.runAndWait(() -> plain.getFont().getName()));
            assertEquals("Roboto Bold", FxPlatform.runAndWait(() -> bold.getFont().getName()));
            assertEquals("Roboto Medium", FxPlatform.runAndWait(() -> medium.getFont().getName()));
            var font = Font.font("Roboto", FontWeight.BOLD, 17);
            assertEquals("Roboto Bold", font.getName());
            assertEquals("Bold", font.getStyle());
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    private static double titleSize(ListItem row) {
        return FxPlatform.runAndWait(() -> row.getTitleLabel().getFont().getSize());
    }

    private static double brightness(Labeled labeled) {
        return FxPlatform.runAndWait(() -> ((Color) labeled.getTextFill()).getBrightness());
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
