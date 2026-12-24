package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A switch, a slider, and a tag inside the style classes dark-scheme and light-scheme have the colors and the accent of
 * that scheme, independent of the scene
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
@Tag("theme-install")
public class ScopedSchemeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void subtreeTakesTheOtherScheme() throws Exception {
        var plain = controls();
        var dark = controls();
        dark.getStyleClass().add("dark-scheme");
        var light = controls();
        light.getStyleClass().add("light-scheme");
        FxTestToolkit.showScene(() -> new Scene(new VBox(plain, dark, light)), 300, 600);
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxTestToolkit.waitForIdle(plain.getScene());
                var lightColors = colors(plain);
                var darkInLight = colors(dark);
                assertEquals(lightColors, colors(light), platform + " light in light");

                FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
                FxTestToolkit.waitForIdle(plain.getScene());
                var darkColors = colors(plain);
                assertNotEquals(lightColors, darkColors, platform + " the schemes differ");
                assertEquals(darkColors, darkInLight, platform + " dark in light");
                assertEquals(darkColors, colors(dark), platform + " dark in dark");
                assertEquals(lightColors, colors(light), platform + " light in dark");
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // with setAccent, a dark-scheme container on a light scene has the tones of the dark seed, and a light-scheme
    // container on a dark scene has the tones of the light seed
    @FxTest
    public void subtreeTakesTheAccentOfItsScheme() throws Exception {
        var plain = controls();
        var dark = controls();
        dark.getStyleClass().add("dark-scheme");
        var light = controls();
        light.getStyleClass().add("light-scheme");
        FxTestToolkit.showScene(() -> new Scene(new VBox(plain, dark, light)), 300, 600);
        var lightSeed = Color.web("#E96E38");
        var darkSeed = Color.web("#3a7bd5");
        try {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    MobileTheme.setAccent(lightSeed, darkSeed);
                    MobileTheme.appearanceProperty().set(MobileTheme.Appearance.LIGHT);
                });
                FxTestToolkit.waitForIdle(plain.getScene());
                assertEquals(primary(platform, false, lightSeed), activeTrack(plain), platform + " light");
                assertEquals(primary(platform, true, darkSeed), activeTrack(dark), platform + " dark in light");
                assertEquals(primary(platform, false, lightSeed), activeTrack(light), platform + " light in light");

                FxTestToolkit.runAndWait(() -> MobileTheme.appearanceProperty().set(MobileTheme.Appearance.DARK));
                FxTestToolkit.waitForIdle(plain.getScene());
                assertEquals(primary(platform, true, darkSeed), activeTrack(plain), platform + " dark");
                assertEquals(primary(platform, true, darkSeed), activeTrack(dark), platform + " dark in dark");
                assertEquals(primary(platform, false, lightSeed), activeTrack(light), platform + " light in dark");
            }
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.clearAccent();
                MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
                MobileTheme.setPlatform(MobileOs.IOS);
            });
        }
    }

    // The accent of a part sets the tones in the part, in a dark-scheme container inside it, and in a sheet that it
    // shows. The controls beside the part keep the stock accent of the app.
    @FxTest
    public void partTakesItsOwnAccent() throws Exception {
        var plain = controls();
        var part = controls();
        var dark = controls();
        dark.getStyleClass().add("dark-scheme");
        part.getChildren().add(dark);
        var shown = controls();
        var lightSeed = Color.web("#C4501B");
        var darkSeed = Color.web("#E96E38");
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new VBox(plain, part))), 300, 800);
        try {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setAccent(part, lightSeed, darkSeed);
                new BottomSheet("Sheet").addScrollArea(shown).show(part);
            });
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (boolean inDark : List.of(false, true)) {
                    FxTestToolkit.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        MobileTheme.appearanceProperty().set(inDark ? MobileTheme.Appearance.DARK : MobileTheme.Appearance.LIGHT);
                    });
                    FxTestToolkit.waitForIdle(plain.getScene());
                    String what = platform + (inDark ? " dark" : " light");
                    var seed = inDark ? darkSeed : lightSeed;
                    assertEquals(primary(platform, inDark, seed), activeTrack(part), what);
                    assertEquals(primary(platform, true, darkSeed), activeTrack(dark), what + " dark-scheme in it");
                    assertEquals(primary(platform, inDark, seed), activeTrack(shown), what + " its sheet");
                    assertNotEquals(primary(platform, inDark, seed), activeTrack(plain), what + " beside it");
                }
            }
            long copies = FxTestToolkit.runAndWait(() -> {
                Node sheet = shown;
                while (!sheet.getStyleClass().contains("scoped-accent")) {
                    sheet = sheet.getParent();
                }
                return ((Parent) sheet).getStylesheets().stream().filter(part.getStylesheets().getFirst()::equals).count();
            });
            assertEquals(1, copies, "the accent's sheet once in its sheet");
            FxTestToolkit.runAndWait(() -> MobileTheme.setAccent(part, null, null));
            FxTestToolkit.waitForIdle(plain.getScene());
            assertEquals(activeTrack(plain), activeTrack(part), "the app's again");
        } finally {
            FxTestToolkit.runAndWait(() -> {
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

    // the track of the slider up to the thumb, in the primary color on both platforms
    private static Paint activeTrack(VBox controls) {
        return FxTestToolkit.runAndWait(() -> ((Region) controls.lookup(".active-track")).getBackground().getFills().get(0).getFill());
    }

    // a switch off and on, a slider half way and a status tag
    private static VBox controls() {
        var on = new Switch();
        on.setSelected(true);
        var tag = new Label("OK");
        tag.getStyleClass().addAll("tag", "ok");
        return new VBox(new Switch(), on, new Slider(0, 1, 0.5), tag);
    }

    // The fills of the switch tracks, the slider tracks, and the tag. The style classes of the slider tracks depend on
    // the skin of the platform.
    private static List<Paint> colors(VBox controls) {
        return FxTestToolkit.runAndWait(() -> {
            var paints = new ArrayList<Paint>();
            for (var node : controls.getChildren()) {
                for (String selector : List.of(".track", ".active-track", ".inactive-track", ".tag")) {
                    for (var part : node.lookupAll(selector)) {
                        var background = ((Region) part).getBackground();
                        if (background != null) {
                            background.getFills().forEach(fill -> paints.add(fill.getFill()));
                        }
                    }
                }
            }
            assertFalse(paints.isEmpty());
            return paints;
        });
    }

}
