package us.hebi.mobilefx.web;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The view is the native view, the page enters a screen reader and closes once
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void isTheNativeView() {
        var view = new WebView();
        assertTrue(view.getStyleClass().containsAll(List.of("native-view", "web-view")));
        assertTrue(view.isNativeAccessibility(), "a screen reader enters the page");
        view.close();
    }

    @Test
    public void closeOnce() throws Exception {
        var view = FxTestToolkit.runAndWait(() -> new WebView());
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(view), 300, 400), 300, 400);
        FxTestToolkit.runAndWait(() -> {
            FxTestToolkit.runLayoutPulse(scene);
            assertFalse(view.isClosed());
            view.close();
            assertTrue(view.isClosed());
            assertEquals(0, view.getNativeId());
            view.close();
            var errors = new ArrayList<WebErrorEvent>();
            view.setOnError(errors::add);
            view.load("https://example.com");
            assertTrue(errors.isEmpty(), "closed, not failed as on the desktop");
            view.setFontScale(1.5);
            view.setPageFill(Color.BLACK);
        });
    }

    @FxTest
    public void propertiesHaveJavaFxDefaults() {
        var view = new WebView();
        assertEquals(1, view.getFontScale());
        assertEquals(Color.WHITE, view.getPageFill());
        view.close();
    }

    @FxTest
    public void pageFillFromTheStylesheetUnlessSet() {
        var view = new WebView();
        var scene = new Scene(new StackPane(view), 300, 400);
        scene.setUserAgentStylesheet(surfaceCss("#fef7ff"));
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(Color.web("#fef7ff"), view.getPageFill());

        scene.setUserAgentStylesheet(surfaceCss("#141218"));
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(Color.web("#141218"), view.getPageFill(), "follows the surface");

        view.setPageFill(Color.BLACK);
        scene.setUserAgentStylesheet(surfaceCss("#fef7ff"));
        FxTestToolkit.runLayoutPulse(scene);
        assertEquals(Color.BLACK, view.getPageFill(), "the app's own wins");
        view.close();
    }

    @Test
    public void scalesAboveZeroAreSent() {
        assertTrue(WebEngine.isValidScale(1.0));
        assertTrue(WebEngine.isValidScale(1.5));
        assertFalse(WebEngine.isValidScale(Double.NaN));
        assertFalse(WebEngine.isValidScale(0));
        assertFalse(WebEngine.isValidScale(-1));
    }

    @Test
    public void pageFillAsArgb() {
        assertEquals(0xFFFFFFFF, WebEngine.toArgb(null), "the default");
        assertEquals(0xFFFFFFFF, WebEngine.toArgb(Color.WHITE));
        assertEquals(0, WebEngine.toArgb(Color.TRANSPARENT));
        assertEquals(0x80FF4000, WebEngine.toArgb(Color.color(1, 0.25, 0, 0.5)), "rounded");
    }

    // the rule of the theme, which comes as a user agent stylesheet
    private static String surfaceCss(String surface) {
        String css = ".root { -color-surface: " + surface + "; } .web-view { -mobile-page-fill: -color-surface; }";
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
    }

}
