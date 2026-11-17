package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link MobileTheme#color} as CSS resolves the token at the node: in light and dark, inside a dark-scheme container,
 * on each platform, and null for a token that no stylesheet defines
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class ThemeColorTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void tokensResolveAsCssDoes() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var page = show(platform);
            for (var scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
                FxTester.runAndWait(() -> page.scene.getPreferences().setColorScheme(scheme));
                FxTester.waitForEvents();
                for (String token : TOKENS) {
                    String name = platform + " " + scheme + " " + token;
                    assertEquals(page.fill(page.swatches, token), color(page.plain, token), name);
                    assertEquals(page.fill(page.darkSwatches, token), color(page.inDark, token), name + " in dark-scheme");
                }
            }
        }
    }

    @FxTest
    public void followsTheSchemeAndTheContainer() throws Exception {
        var page = show(MobileOs.IOS);
        FxTester.runAndWait(() -> page.scene.getPreferences().setColorScheme(ColorScheme.LIGHT));
        FxTester.waitForEvents();
        var light = color(page.plain, "-color-on-surface");
        var container = color(page.inDark, "-color-on-surface");
        FxTester.runAndWait(() -> page.scene.getPreferences().setColorScheme(ColorScheme.DARK));
        FxTester.waitForEvents();
        var dark = color(page.plain, "-color-on-surface");
        assertNotEquals(light, dark);
        assertEquals(dark, container);
    }

    @FxTest
    public void platformsDiffer() throws Exception {
        var ios = color(show(MobileOs.IOS).plain, "-color-primary");
        var android = color(show(MobileOs.ANDROID).plain, "-color-primary");
        assertNotNull(ios);
        assertNotNull(android);
        assertNotEquals(ios, android);
    }

    @FxTest
    public void unknownTokenIsNull() throws Exception {
        var page = show(MobileOs.IOS);
        assertNull(color(page.plain, "-color-unknown-token"));
    }

    private static Color color(Region node, String token) {
        return FxTester.runAndWait(() -> MobileTheme.color(node, token));
    }

    private static Page show(MobileOs platform) throws Exception {
        var page = new Page();
        page.scene = FxTester.showScene(() -> {
            var dark = new VBox(page.inDark);
            dark.getStyleClass().add(Styles.DARK_SCHEME);
            for (String token : TOKENS) {
                page.swatches.getChildren().add(swatch(token));
                page.darkSwatches.getChildren().add(swatch(token));
            }
            dark.getChildren().add(page.darkSwatches);
            var scene = new Scene(new VBox(page.plain, page.swatches, dark));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return scene;
        }, 300, 400);
        FxTester.waitForEvents();
        return page;
    }

    // a region styled with the token, as CSS resolves it there
    private static Region swatch(String token) {
        var swatch = new Region();
        swatch.setStyle("-fx-background-color: " + token);
        return swatch;
    }

    private static class Page {

        Color fill(StackPane swatches, String token) {
            var swatch = (Region) swatches.getChildren().get(TOKENS.indexOf(token));
            return FxTester.runAndWait(() -> (Color) swatch.getBackground().getFills().get(0).getFill());
        }

        Scene scene;
        final Region plain = new Region();
        final Region inDark = new Region();
        final StackPane swatches = new StackPane();
        final StackPane darkSwatches = new StackPane();

    }

    private static final List<String> TOKENS = List.of("-color-primary", "-color-on-surface", "-color-surface");

}
