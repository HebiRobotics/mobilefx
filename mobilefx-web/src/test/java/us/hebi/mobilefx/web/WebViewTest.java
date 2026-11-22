package us.hebi.mobilefx.web;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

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
        FxTester.startOrAttach();
    }

    @Test
    public void isTheNativeView() {
        FxTester.runAndWait(() -> {
            var view = new WebView();
            assertTrue(view.getStyleClass().containsAll(List.of("native-view", "web-view")));
            assertTrue(view.isNativeAccessibility(), "a screen reader enters the page");
            view.close();
        });
    }

    @Test
    public void closeOnce() throws Exception {
        var view = FxTester.runAndWait(() -> new WebView());
        var scene = FxTester.showScene(() -> new Scene(new StackPane(view), 300, 400), 300, 400);
        FxTester.runAndWait(() -> {
            FxTester.layoutPulse(scene);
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

    @Test
    public void propertiesHaveJavaFxDefaults() {
        FxTester.runAndWait(() -> {
            var view = new WebView();
            assertEquals(1, view.getFontScale());
            assertEquals(Color.WHITE, view.getPageFill());
            view.close();
        });
    }

    @Test
    public void pageFillFromTheStylesheetUnlessSet() {
        FxTester.runAndWait(() -> {
            var view = new WebView();
            var scene = new Scene(new StackPane(view), 300, 400);
            scene.setUserAgentStylesheet(surfaceCss("#fef7ff"));
            FxTester.layoutPulse(scene);
            assertEquals(Color.web("#fef7ff"), view.getPageFill());

            scene.setUserAgentStylesheet(surfaceCss("#141218"));
            FxTester.layoutPulse(scene);
            assertEquals(Color.web("#141218"), view.getPageFill(), "follows the surface");

            view.setPageFill(Color.BLACK);
            scene.setUserAgentStylesheet(surfaceCss("#fef7ff"));
            FxTester.layoutPulse(scene);
            assertEquals(Color.BLACK, view.getPageFill(), "the app's own wins");
            view.close();
        });
    }

    @Test
    public void scalesAboveZeroAreSent() {
        assertTrue(WebEngine.sendsScale(1.0));
        assertTrue(WebEngine.sendsScale(1.5));
        assertFalse(WebEngine.sendsScale(Double.NaN));
        assertFalse(WebEngine.sendsScale(0));
        assertFalse(WebEngine.sendsScale(-1));
    }

    @Test
    public void pageFillAsArgb() {
        assertEquals(0xFFFFFFFF, WebEngine.argb(null), "the default");
        assertEquals(0xFFFFFFFF, WebEngine.argb(Color.WHITE));
        assertEquals(0, WebEngine.argb(Color.TRANSPARENT));
        assertEquals(0x80FF4000, WebEngine.argb(Color.color(1, 0.25, 0, 0.5)), "rounded");
    }

    // the theme's rule, which comes as a user agent stylesheet
    private static String surfaceCss(String surface) {
        String css = ".root { -color-surface: " + surface + "; } .web-view { -mobile-page-fill: -color-surface; }";
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
    }

}
