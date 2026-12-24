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
import us.hebi.mobilefx.testing.FxTestToolkit;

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
 * The settings of MobileTheme on a showing scene: the appearance, the level of the animations, the motion scheme of
 * Android, the platform with the stylesheet and the skins, the accent, the fonts, and the text size of the system
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Tag("theme-install")
public class MobileThemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.install();
            // set again, because install runs once per JVM and an earlier test class may have reset it
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemDark(null);
            SystemServices.setSystemReducedMotion(null);
            SystemServices.setSystemFontScale(null);
        });
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void systemSafeAreaFollowsItsSource() {
        FxTestToolkit.runAndWait(() -> {
            var source = new SimpleObjectProperty<>(new Insets(59, 0, 34, 0));
            try {
                SystemServices.setSystemSafeArea(source);
                assertEquals(source.get(), MobileTheme.getSystemSafeArea());
                source.set(new Insets(0, 59, 21, 59));
                assertEquals(source.get(), MobileTheme.systemSafeAreaProperty().get(), "as the source changes");
                assertFalse(MobileTheme.systemSafeAreaProperty() instanceof ObjectProperty, "read-only");
            } finally {
                SystemServices.setSystemSafeArea(null);
            }
            assertNull(MobileTheme.getSystemSafeArea());
        });
    }

    // Menus have the same safe area as sheets and popovers. It comes from the shell, or from the system if the shell
    // has none or an empty one. A root in a frame does not fall back to the system.
    @FxTest
    public void menusShareTheShellsSafeArea() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var node = new StackPane();
            shell.getChildren().add(node);
            var system = new Insets(59, 0, 34, 0);
            try {
                SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(system));
                assertEquals(system, MobileTheme.getSafeArea(node), "the system's");
                shell.safeAreaProperty().set(new Insets(30, 0, 40, 0));
                assertEquals(new Insets(30, 0, 40, 0), MobileTheme.getSafeArea(node), "the app's");
                shell.safeAreaProperty().set(Insets.EMPTY);
                assertEquals(system, MobileTheme.getSafeArea(node), "an empty one falls through");
                assertEquals(Shell.findSafeArea(node), MobileTheme.getSafeArea(node));
                new StackPane(new MobileRoot(shell));
                assertEquals(Insets.EMPTY, MobileTheme.getSafeArea(node), "none under a root in a frame");
            } finally {
                SystemServices.setSystemSafeArea(null);
            }
            shell.safeAreaProperty().set(null);
            assertEquals(Insets.EMPTY, MobileTheme.getSafeArea(node), "none without either");
        });
    }

    @FxTest
    public void appearanceSwitchesLive() throws Exception {
        var label = new Label("plain");
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxTestToolkit.waitForEvents();
        assertEquals(FxTestToolkit.runAndWait(() -> Platform.getPreferences().getColorScheme()),
                FxTestToolkit.runAndWait(() -> scene.getPreferences().getColorScheme()), "SYSTEM leaves it to the platform");

        FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
        FxTestToolkit.waitForEvents();
        assertEquals(ColorScheme.DARK, FxTestToolkit.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) > 0.5, "light text in dark");

        FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
        FxTestToolkit.waitForEvents();
        assertTrue(brightness(label) < 0.5, "dark text in light");

        // the phones, where glass has no preferences
        var systemDark = new SimpleBooleanProperty(true);
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemDark(systemDark);
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
        });
        FxTestToolkit.waitForEvents();
        assertEquals(ColorScheme.DARK, FxTestToolkit.runAndWait(() -> scene.getPreferences().getColorScheme()));
        FxTestToolkit.runAndWait(() -> systemDark.set(false));
        FxTestToolkit.waitForEvents();
        assertEquals(ColorScheme.LIGHT, FxTestToolkit.runAndWait(() -> scene.getPreferences().getColorScheme()));
        assertTrue(brightness(label) < 0.5);
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemDark(null));
    }

    // the property and :dark on the root tell an app what the theme draws, also for SYSTEM
    @FxTest
    public void darkFollowsTheAppearance() throws Exception {
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(new Label("plain"))), 300, 200);
        var systemDark = new SimpleBooleanProperty(false);
        try {
            FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM));
            assertDark(scene, FxTestToolkit.runAndWait(() -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK),
                    "SYSTEM without a source is the platform's");
            FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            assertDark(scene, true, "DARK");
            FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT));
            assertDark(scene, false, "LIGHT");
            FxTestToolkit.runAndWait(() -> {
                SystemServices.setSystemDark(systemDark);
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            });
            assertDark(scene, false, "SYSTEM light");
            FxTestToolkit.runAndWait(() -> systemDark.set(true));
            assertDark(scene, true, "SYSTEM dark");
            FxTestToolkit.runAndWait(() -> systemDark.set(false));
            assertDark(scene, false, "SYSTEM light again");
            FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
            assertDark(scene, true, "DARK over a light system");
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                SystemServices.setSystemDark(null);
            });
        }
    }

    @FxTest
    public void fakeHostSetsTheSystemDark() throws Exception {
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(new Label("plain"))), 300, 200);
        boolean platformDark = FxTestToolkit.runAndWait(() -> Platform.getPreferences().getColorScheme() == ColorScheme.DARK);
        var host = FxTestToolkit.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            return FakeHost.install();
        });
        try {
            FxTestToolkit.runAndWait(() -> host.setDark(!platformDark));
            assertDark(scene, !platformDark, "the fake system's");
            FxTestToolkit.runAndWait(() -> host.setDark(platformDark));
            assertDark(scene, platformDark, "as it changes");
            FxTestToolkit.runAndWait(() -> host.setDark(!platformDark));
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
        assertDark(scene, platformDark, "the platform's again after close");
    }

    private static void assertDark(Scene scene, boolean dark, String message) {
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(dark, MobileTheme.isDark(), message);
            assertEquals(dark, MobileTheme.darkProperty().get(), message);
            assertEquals(dark, scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("dark")), message);
        });
    }

    // a light app under a dark system needs dark icons in the system bars of Android, otherwise they are white on white
    @FxTest
    public void appearanceIsSentToTheSystem() {
        var told = FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM));
    }

    @FxTest
    public void animationsBecomeReducedMotion() throws Exception {
        var label = new Label("plain");
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        FxTestToolkit.waitForEvents();
        assertEquals(FxTestToolkit.runAndWait(() -> Platform.getPreferences().isReducedMotion()),
                FxTestToolkit.runAndWait(() -> scene.getPreferences().isReducedMotion()), "SYSTEM leaves it to the platform");

        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        FxTestToolkit.waitForEvents();
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxTestToolkit.runAndWait(() -> Motion.isAnimated(label)));

        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL));
        FxTestToolkit.waitForEvents();
        assertTrue(FxTestToolkit.runAndWait(() -> Motion.isAnimated(label)));

        // the phones, where glass has no preferences
        var systemReduced = new SimpleBooleanProperty(true);
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemReducedMotion(systemReduced);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
        });
        FxTestToolkit.waitForEvents();
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertTrue(FxTestToolkit.runAndWait(() -> Motion.isReduced(label)));
        FxTestToolkit.runAndWait(() -> systemReduced.set(false));
        FxTestToolkit.waitForEvents();
        assertFalse(FxTestToolkit.runAndWait(() -> scene.getPreferences().isReducedMotion()));
        assertFalse(FxTestToolkit.runAndWait(() -> Motion.isReduced(label)));
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemReducedMotion(null));
    }

    // FULL moves, REDUCED leaves out stretches and zooms, CROSS_FADE also fades pages and sheets, and OFF changes at
    // once. Each level also sets pseudo-classes on the root for the stylesheets. SYSTEM depends on the platform of the
    // theme. On iOS it follows Reduce Motion with or without Prefer Cross-Fade Transitions, and on Android it follows
    // Remove animations.
    @FxTest
    public void levelsOfTheAnimations() throws Exception {
        var label = new Label("plain");
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(label)), 300, 200);
        var systemReduced = new SimpleBooleanProperty(false);
        var systemCrossFade = new SimpleBooleanProperty(false);
        try {
            FxTestToolkit.runAndWait(() -> {
                SystemServices.setSystemReducedMotion(systemReduced);
                SystemServices.setSystemCrossFade(systemCrossFade);
            });
            assertLevel(scene, label, MobileTheme.Animations.FULL, "SYSTEM without the system's reduced motion");
            FxTestToolkit.runAndWait(() -> systemCrossFade.set(true));
            assertLevel(scene, label, MobileTheme.Animations.FULL, "SYSTEM with cross-fade alone");
            FxTestToolkit.runAndWait(() -> {
                systemReduced.set(true);
                systemCrossFade.set(false);
            });
            assertLevel(scene, label, MobileTheme.Animations.REDUCED, "SYSTEM on iOS");
            FxTestToolkit.runAndWait(() -> systemCrossFade.set(true));
            assertLevel(scene, label, MobileTheme.Animations.CROSS_FADE, "SYSTEM on iOS with cross-fade");
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
            assertLevel(scene, label, MobileTheme.Animations.OFF, "SYSTEM on Android");

            for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.REDUCED,
                    MobileTheme.Animations.CROSS_FADE, MobileTheme.Animations.OFF}) {
                FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(level));
                assertLevel(scene, label, level, "whatever the system says, on Android");
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
                assertLevel(scene, label, level, "and on iOS");
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
                SystemServices.setSystemReducedMotion(null);
                SystemServices.setSystemCrossFade(null);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    private static void assertLevel(Scene scene, Label label, MobileTheme.Animations level, String message) {
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var root = scene.getRoot().getPseudoClassStates();
            boolean reduced = level == MobileTheme.Animations.REDUCED || level == MobileTheme.Animations.CROSS_FADE;
            boolean crossFade = level == MobileTheme.Animations.CROSS_FADE;
            assertEquals(level != MobileTheme.Animations.FULL, scene.getPreferences().isReducedMotion(), level + " " + message);
            assertEquals(level != MobileTheme.Animations.OFF, Motion.isAnimated(label), level + " " + message);
            assertEquals(reduced, Motion.isReduced(label), level + " " + message);
            assertEquals(crossFade, Motion.isCrossFade(label), level + " " + message);
            assertEquals(reduced, root.contains(PseudoClass.getPseudoClass("motion-reduced")), level + " " + message);
            assertEquals(crossFade, root.contains(PseudoClass.getPseudoClass("motion-cross-fade")), level + " " + message);
            assertEquals(level == MobileTheme.Animations.OFF, root.contains(PseudoClass.getPseudoClass("motion-off")), level + " " + message);
        });
    }

    // STANDARD is the default. Each scheme is one pseudo-class on the root and -mobile-motion-scheme on every node,
    // which the stylesheet of an app can set for a part of the scene. The levels of the animations do not change.
    @FxTest
    public void androidMotionSchemes() throws Exception {
        var outer = new Switch();
        var inner = new Switch();
        var part = new StackPane(new VBox(inner));
        part.getStyleClass().add("views-part");
        var scene = FxTestToolkit.showScene(() -> {
            var content = new Scene(new VBox(new StackPane(outer), part), 300, 200);
            content.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(
                    ".views-part, .views-part * { -mobile-motion-scheme: views; }".getBytes(StandardCharsets.UTF_8)));
            return content;
        }, 300, 200);
        try {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
            });
            assertEquals(MobileTheme.AndroidMotion.STANDARD, MobileTheme.androidMotionProperty().get(), "the default");
            for (var scheme : List.of(MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE,
                    MobileTheme.AndroidMotion.VIEWS, MobileTheme.AndroidMotion.STANDARD)) {
                FxTestToolkit.runAndWait(() -> MobileTheme.androidMotionProperty().set(scheme));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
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
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("motion-standard")),
                    "also on iOS, whose motion ignores it"));
        } finally {
            FxTestToolkit.runAndWait(() -> {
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
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(button)), 300, 200);
        FxTestToolkit.waitForEvents();
        assertEquals(MobileTheme.getStylesheet(MobileOs.IOS), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        double iosHeight = FxTestToolkit.runAndWait(() -> button.getHeight());

        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTestToolkit.waitForEvents();
        assertTrue(Application.getUserAgentStylesheet().endsWith("/android.css"), Application.getUserAgentStylesheet());
        assertTrue(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("android")));
        assertFalse(scene.getRoot().getPseudoClassStates().contains(PseudoClass.getPseudoClass("ios")));
        assertEquals(44, iosHeight, 0.5, "iOS touch target");
        assertEquals(48, FxTestToolkit.runAndWait(() -> button.getHeight()), 0.5, "Android touch target");

        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.setPlatform(MobileOs.DESKTOP));
        assertThrows(IllegalArgumentException.class, () -> MobileTheme.platformProperty().set(MobileOs.DESKTOP));
        assertEquals(MobileOs.IOS, MobileTheme.getPlatform(), "the property checks as the setter");
    }

    // After a switch of the platform, a control has as many parts and the same caching as a new one. A skin for only
    // one platform goes away, because the other theme sets the stock skin.
    @FxTest
    public void platformSwapsTheSkins() throws Exception {
        List<Supplier<Node>> kinds = List.of(() -> new Button("button"), () -> new ToggleButton("toggle"),
                () -> new RadioButton("radio"), MobileThemeTest::elevated, () -> new ProgressBar(0.5), ProgressBar::new,
                () -> new ProgressIndicator(0.5), ProgressIndicator::new, Slider::new, TextField::new, PasswordField::new,
                TimePicker::new, MobileThemeTest::dialogPane);
        var swapped = FxTestToolkit.runAndWait(() -> kinds.stream().map(Supplier::get).toList());
        var button = swapped.get(0);
        var toggle = swapped.get(1);
        var radio = swapped.get(2);
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        try {
            var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(new VBox(swapped.toArray(Node[]::new)))), 400, 800);
            FxTestToolkit.waitForEvents();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxTestToolkit.waitForEvents();
                boolean ios = platform.isIos();
                assertEquals(ios ? ButtonSkin.class : RippleButtonSkin.class, FxTestToolkit.runAndWait(() -> ((Button) button).getSkin().getClass()), platform.name());
                assertEquals(ios ? ToggleButtonSkin.class : RippleToggleButtonSkin.class, FxTestToolkit.runAndWait(() -> ((ToggleButton) toggle).getSkin().getClass()), platform.name());
                assertEquals(ios ? CheckmarkRadioButtonSkin.class : RadioButtonSkin.class, FxTestToolkit.runAndWait(() -> ((RadioButton) radio).getSkin().getClass()), platform.name());

                var fresh = FxTestToolkit.runAndWait(() -> kinds.stream().map(Supplier::get).toList());
                var page = (Pane) scene.getRoot();
                FxTestToolkit.runAndWait(() -> page.getChildren().add(new VBox(fresh.toArray(Node[]::new))));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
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
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // a stock style class on another control picks a skin of the wrong type. JavaFX logs that and keeps the stock skin
    @FxTest
    public void otherControlsStyleClassKeepsTheStockSkin() throws Exception {
        var button = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var created = new Button("button");
            created.getStyleClass().add("menu-button");
            return created;
        });
        try {
            FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new VBox(button))), 300, 200);
            FxTestToolkit.waitForEvents();
            assertEquals(ButtonSkin.class, FxTestToolkit.runAndWait(() -> button.getSkin().getClass()));
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // After a switch of the platform, a DatePicker is like a new one. The compact style of UIDatePicker takes no text,
    // the field on Android does.
    @FxTest
    public void platformRemakesTheDatePicker() throws Exception {
        var picker = FxTestToolkit.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 18)));
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        try {
            FxTestToolkit.showScene(() -> new Scene(new VBox(picker)), 300, 200);
            FxTestToolkit.waitForEvents();
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxTestToolkit.waitForEvents();
                boolean ios = platform.isIos();
                assertInstanceOf(CalendarDatePickerSkin.class, FxTestToolkit.runAndWait(picker::getSkin), platform.name());
                assertEquals(!ios, FxTestToolkit.runAndWait(picker::isEditable), platform.name());
                assertEquals(ios, FxTestToolkit.runAndWait(() -> picker.getEditor().isMouseTransparent()), platform.name());
            }
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // text of the body role follows the text size of the system through the stylesheet of the application, which is the
    // shipped one at 1.0
    @FxTest
    public void fontScaleSizesTheRoles() throws Exception {
        var row = new ListItem();
        row.setTitle("title");
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(row)), 300, 200);
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
                FxTestToolkit.waitForEvents();
                int base = TextRole.BODY.getBasePx(platform);
                assertEquals(base, titleSize(row), platform + " at 1.0");

                FxTestToolkit.runAndWait(() -> host.setFontScale(1.3));
                FxTestToolkit.waitForEvents();
                assertEquals(Math.round(FontScaleTables.computeFontSize(platform, TextRole.BODY, 1.3)), titleSize(row), platform + " at 1.3");

                FxTestToolkit.runAndWait(() -> host.setFontScale(1));
                FxTestToolkit.waitForEvents();
                assertEquals(base, titleSize(row), platform + " back at 1.0");
                assertEquals(MobileTheme.getStylesheet(platform), Application.getUserAgentStylesheet(), platform + " at 1.0");
            }
            assertEquals(List.of(), FxTestToolkit.runAndWait(() -> List.copyOf(scene.getStylesheets())), "no sheet of its own");
            assertThrows(IllegalArgumentException.class, () -> host.setFontScale(0));
        } finally {
            FxTestToolkit.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a plain label sized by the rule of the root and a button sized by a separate rule also follow the text size of
    // the system
    @FxTest
    public void fontScaleSizesTheControls() throws Exception {
        var label = new Label("label");
        var button = new Button("button");
        FxTestToolkit.showScene(() -> new Scene(new VBox(label, button)), 300, 200);
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    host.setFontScale(1.3);
                });
                FxTestToolkit.waitForEvents();
                assertEquals(Math.round(FontScaleTables.computeFontSize(platform, TextRole.BODY, 1.3)), fontSize(label), platform + " label");
                assertEquals(Math.round(FontScaleTables.computeFontSize(platform, TextRole.BUTTON, 1.3)), fontSize(button), platform + " button");
                FxTestToolkit.runAndWait(() -> host.setFontScale(1));
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // On iOS the symbols beside text grow with it like in UIKit, and the symbols of the bar stop at a maximum. Icons on
    // Android keep their size, and so does the leading icon of a form field, like the leftView of a UITextField.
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
        FxTestToolkit.showScene(() -> new Scene(new VBox(bar, search, row, checked, detail, field, pane)), 400, 600);
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        var symbols = List.of(".list-item > .accessory .icon", ".list-item > .leading > .icon", ".titled-pane .arrow-button > .icon",
                ".search-icon", ".top-app-bar .icon-button > .icon", ".list-item > .accessory.checkmark .icon",
                ".list-item > .accessory.detail .icon", ".form-field .leading > .icon", ".form-field .trailing .icon");
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var sizes = new LinkedHashMap<String, List<Double>>();
                for (double scale : new double[]{1, 2, 3}) {
                    FxTestToolkit.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        host.setFontScale(scale);
                    });
                    FxTestToolkit.waitForEvents();
                    for (var symbol : symbols) {
                        var icon = (Region) FxTestToolkit.runAndWait(() -> pane.getScene().getRoot().lookup(symbol));
                        sizes.computeIfAbsent(symbol, key -> new ArrayList<>()).add(FxTestToolkit.runAndWait(icon::getPrefWidth));
                    }
                    for (var target : List.of(".accessory.detail > .icon-button", ".form-field .trailing > .icon-button")) {
                        var button = (Region) FxTestToolkit.runAndWait(() -> pane.getScene().getRoot().lookup(target));
                        var icon = (Region) FxTestToolkit.runAndWait(() -> button.lookup(".icon"));
                        assertTrue(FxTestToolkit.runAndWait(() -> button.getWidth() >= icon.getWidth()), platform + " " + target + " holds its icon at " + scale);
                    }
                }
                sizes.forEach((symbol, size) -> {
                    if (platform.isAndroid() || symbol.equals(".form-field .leading > .icon")) {
                        assertEquals(List.of(24.0, 24.0, 24.0), size, platform + " " + symbol);
                    } else if (symbol.startsWith(".top-app-bar")) {
                        assertTrue(size.get(1) > size.get(0) && size.get(2).equals(size.get(1)), platform + " " + symbol + " " + size);
                    } else {
                        assertTrue(size.get(1) > size.get(0) && size.get(2) > size.get(1), platform + " " + symbol + " " + size);
                    }
                });
                FxTestToolkit.runAndWait(() -> host.setFontScale(1));
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // an app rule with one class wins over the longer selector of the theme for the role, at any text size
    @FxTest
    public void appRuleBeatsThemeAtScale() throws Exception {
        var row = new ListItem();
        row.setTitle("title");
        FxTestToolkit.runAndWait(() -> row.getTitleLabel().getStyleClass().add("my-title"));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(row));
            scene.getStylesheets().add("data:text/css;base64," + Base64.getEncoder().encodeToString(
                    ".my-title { -fx-font-size: 24px; }".getBytes(StandardCharsets.UTF_8)));
            return scene;
        }, 300, 200);
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    host.setFontScale(1.3);
                });
                FxTestToolkit.waitForEvents();
                assertEquals(24, titleSize(row), platform + " at 1.3");
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                host.close();
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // a font set by code wins over the size in the theme, like over any user-agent rule
    @FxTest
    public void setFontSurvivesScale() throws Exception {
        var button = FxTestToolkit.runAndWait(() -> {
            var plain = new Button("button");
            plain.setFont(Font.font(30));
            return plain;
        });
        FxTestToolkit.showScene(() -> new Scene(new VBox(button)), 300, 200);
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        try {
            FxTestToolkit.runAndWait(() -> host.setFontScale(1.3));
            FxTestToolkit.waitForEvents();
            assertEquals(30, fontSize(button), "at 1.3");
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    // the scaled theme is a data: URI without a base, so nothing in it may depend on the location of the theme
    @Test
    public void themesContainNoUrlOrImport() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            String name = MobileTheme.getStylesheetPath(platform);
            String css;
            try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
                css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            for (var reference : List.of("url(", "@import", "@font-face")) {
                assertFalse(css.contains(reference), name + " " + reference);
            }
        }
    }

    private static long count(String sheet, String family) {
        return Pattern.compile('"' + family + '"').matcher(sheet).results().count();
    }

    // App fonts replace the theme families. The medium family goes into the Roboto Medium rules, or else the regular
    // family does. Null brings the theme families back.
    @FxTest
    public void fontReplacesTheThemesFonts() throws Exception {
        var label = new Label("label");
        label.getStyleClass().add("type-label-large");
        FxTestToolkit.showScene(() -> new Scene(new VBox(label)), 300, 200);
        var host = FxTestToolkit.runAndWait(() -> FakeHost.install());
        try {
            for (double scale : List.of(1.0, 1.3)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(MobileOs.ANDROID);
                    host.setFontScale(scale);
                });
                // the default theme rules
                long medium = count(sheet(MobileOs.ANDROID, scale), "Roboto Medium");
                long regular = count(sheet(MobileOs.ANDROID, scale), "Roboto");
                assertTrue(medium > 0 && regular > 0, medium + " medium and " + regular + " regular rules at " + scale);
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setFontFamily("X", "X Medium");
                });
                String android = sheet(MobileOs.ANDROID, scale);
                assertFalse(android.contains("\"Roboto"), "Android at " + scale);
                assertEquals(medium, count(android, "X Medium"), "Android's medium rules at " + scale);
                String ios = sheet(MobileOs.IOS, scale);
                assertFalse(ios.contains("\"System\"") || ios.contains("\"Roboto"), "iOS at " + scale);
                assertTrue(ios.contains("-fx-font-family: \"X\";"), "iOS at " + scale);

                FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily("Inter", null));
                assertEquals(medium + regular, count(sheet(MobileOs.ANDROID, scale), "Inter"),
                        "Android's regular and medium rules at " + scale);

                FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily("Roboto", null));
                FxTestToolkit.waitForEvents();
                assertEquals("Roboto", FxTestToolkit.runAndWait(() -> label.getFont().getFamily()), "at " + scale);
                FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily("Roboto", "Roboto Medium"));
                FxTestToolkit.waitForEvents();
                assertEquals("Roboto Medium", FxTestToolkit.runAndWait(() -> label.getFont().getFamily()), "at " + scale);
                FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily(null, null));
                FxTestToolkit.waitForEvents();
                assertEquals("Roboto Medium", FxTestToolkit.runAndWait(() -> label.getFont().getFamily()), "at " + scale);
                assertTrue(sheet(MobileOs.ANDROID, scale).contains("\"Roboto Medium\""), "restored at " + scale);
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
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
            FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily("X", "X Medium"));
            String medium = sheet(MobileOs.ANDROID, 1);
            FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily("X", "X Semibold"));
            String semibold = sheet(MobileOs.ANDROID, 1);
            assertTrue(medium.contains("\"X Medium\""));
            assertTrue(semibold.contains("\"X Semibold\"") && !semibold.contains("\"X Medium\""));
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setFontFamily(null, null));
        }
    }

    // a seed restyles Android's accent and tinted neutrals, iOS's accent alone, and null brings the stock colors back
    @FxTest
    public void accentRestylesLive() throws Exception {
        var accentProbe = new Region();
        accentProbe.setStyle("-fx-background-color: -color-primary;");
        var neutralProbe = new Region();
        neutralProbe.setStyle("-fx-background-color: -color-surface;");
        var scene = FxTestToolkit.showScene(() -> new Scene(new VBox(accentProbe, neutralProbe)), 300, 200);
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxTestToolkit.waitForEvents();
                var stockAccent = fill(accentProbe);
                var stockNeutral = fill(neutralProbe);

                FxTestToolkit.runAndWait(() -> MobileTheme.setAccent(Color.web("#E96E38")));
                FxTestToolkit.waitForEvents();
                assertNotEquals(stockAccent, fill(accentProbe), platform + " accent");
                if (platform.isAndroid()) {
                    assertEquals(Color.web("#a53c05"), fill(accentProbe), "primary");
                    assertNotEquals(stockNeutral, fill(neutralProbe), "the tinted surface");
                } else {
                    assertEquals(Color.web("#E96E38"), fill(accentProbe), "the seed itself");
                    assertEquals(stockNeutral, fill(neutralProbe), "the system's neutrals");
                }

                FxTestToolkit.runAndWait(() -> MobileTheme.setAccent(null));
                FxTestToolkit.waitForEvents();
                assertEquals(stockAccent, fill(accentProbe), platform + " stock accent");
                assertEquals(stockNeutral, fill(neutralProbe), platform + " stock neutral");
            }
            assertEquals(0, FxTestToolkit.runAndWait(() -> scene.getStylesheets().size()), "the accent's sheet is gone");
        } finally {
            FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.showScene(() -> new Scene(new VBox(accentProbe)), 300, 200);
        var light = Color.web("#E96E38");
        var dark = Color.web("#3a7bd5");
        try {
            for (var platform : List.of(MobileOs.ANDROID, MobileOs.IOS)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.setAccent(light, dark);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxTestToolkit.waitForEvents();
                assertEquals(primary(platform, false, light), fill(accentProbe), platform + " light from the light seed");
                FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
                FxTestToolkit.waitForEvents();
                assertEquals(primary(platform, true, dark), fill(accentProbe), platform + " dark from the dark seed");

                FxTestToolkit.runAndWait(() -> MobileTheme.setAccent(light, null));
                FxTestToolkit.waitForEvents();
                assertEquals(primary(platform, true, light), fill(accentProbe), platform + " dark from the one seed");
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.clearAccent();
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    private static Color primary(MobileOs platform, boolean dark, Color seed) {
        int argb = 0xff000000 | (int) Math.round(seed.getRed() * 255) << 16 | (int) Math.round(seed.getGreen() * 255) << 8
                | (int) Math.round(seed.getBlue() * 255);
        return Color.web(AccentStylesheet.createTokens(platform, dark, argb).get("primary"));
    }

    private static Color fill(Region region) {
        return FxTestToolkit.runAndWait(() -> (Color) region.getBackground().getFills().get(0).getFill());
    }

    // On a system without Roboto, the Android theme uses the bundled one, and Roboto Bold for bold text. Medium is a
    // separate family, because JavaFX only knows a regular and a bold font per family.
    @FxTest
    public void androidThemeBringsRoboto() throws Exception {
        var plain = new Label("plain");
        var bold = new Label("bold");
        bold.setStyle("-fx-font-weight: bold;");
        var medium = new Label("medium");
        medium.setStyle("-fx-font-family: \"Roboto Medium\";");
        FxTestToolkit.showScene(() -> new Scene(new VBox(plain, bold, medium)), 300, 200);
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        FxTestToolkit.waitForEvents();
        try {
            assertEquals("Roboto", FxTestToolkit.runAndWait(() -> plain.getFont().getName()));
            assertEquals("Roboto Bold", FxTestToolkit.runAndWait(() -> bold.getFont().getName()));
            assertEquals("Roboto Medium", FxTestToolkit.runAndWait(() -> medium.getFont().getName()));
            var font = Font.font("Roboto", FontWeight.BOLD, 17);
            assertEquals("Roboto Bold", font.getName());
            assertEquals("Bold", font.getStyle());
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        }
    }

    // the iOS theme uses the System font (SF) on Apple systems and the bundled Roboto on other ones
    @FxTest
    public void iosThemeDrawsInSfOrRoboto() throws Exception {
        var plain = new Label("plain");
        var bold = new Label("bold");
        bold.setStyle("-fx-font-weight: bold;");
        FxTestToolkit.showScene(() -> new Scene(new VBox(plain, bold)), 300, 200);
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.IOS));
        FxTestToolkit.waitForEvents();
        boolean sf = MobileTheme.isSystemFontSf();
        assertEquals(sf ? "System" : "Roboto", FxTestToolkit.runAndWait(() -> plain.getFont().getFamily()));
        assertEquals(sf ? "System" : "Roboto", FxTestToolkit.runAndWait(() -> bold.getFont().getFamily()));
        assertEquals(sf ? "System Bold" : "Roboto Bold", FxTestToolkit.runAndWait(() -> bold.getFont().getName()));
    }

    private static double titleSize(ListItem row) {
        return FxTestToolkit.runAndWait(() -> row.getTitleLabel().getFont().getSize());
    }

    private static String sheet(MobileOs platform, double scale) {
        String uri = FontScaleStylesheet.of(platform, scale);
        return new String(Base64.getDecoder().decode(uri.substring(uri.indexOf(',') + 1)), StandardCharsets.UTF_8);
    }

    private static double fontSize(Labeled labeled) {
        return FxTestToolkit.runAndWait(() -> labeled.getFont().getSize());
    }

    private static double brightness(Labeled labeled) {
        return FxTestToolkit.runAndWait(() -> ((Color) labeled.getTextFill()).getBrightness());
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

    // the control whose parts a skin creates, which is the button bar for a dialog pane
    private static Parent parts(Node node) {
        return node instanceof DialogPane pane ? (Parent) pane.lookup(".button-bar") : (Parent) node;
    }

}
