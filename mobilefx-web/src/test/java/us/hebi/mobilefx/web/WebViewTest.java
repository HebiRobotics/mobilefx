package us.hebi.mobilefx.web;

import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The view fills itself with its engine's native view and lets it go once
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
    public void nativeViewFillsTheView() throws Exception {
        var view = FxTester.runAndWait(WebView::new);
        var scene = FxTester.showScene(() -> new Scene(new StackPane(view), 300, 400), 300, 400);
        FxTester.runAndWait(() -> {
            FxTester.layoutPulse(scene);
            assertTrue(view.getStyleClass().contains("web-view"));
            assertNotNull(view.getEngine());
            var child = assertInstanceOf(NativeView.class, view.getChildrenUnmodifiable().getFirst());
            assertEquals(300, child.getWidth());
            assertEquals(400, child.getHeight());
        });
    }

    @Test
    public void accessibleTextReachesTheNativeView() {
        FxTester.runAndWait(() -> {
            var view = new WebView();
            view.setAccessibleText("page");
            var child = assertInstanceOf(NativeView.class, view.getChildrenUnmodifiable().getFirst());
            assertEquals("page", child.getAccessibleText());
        });
    }

    @Test
    public void closeOnce() {
        FxTester.runAndWait(() -> {
            var view = new WebView();
            view.close();
            assertTrue(view.getChildrenUnmodifiable().isEmpty());
            view.close();
            view.getEngine().load("https://example.com");
            assertEquals(Worker.State.READY, view.getEngine().getLoadWorker().getState(), "closed");
            view.setFontScale(1.5);
            view.setPageFill(Color.BLACK);
            view.setContextMenuEnabled(false);
        });
    }

    @Test
    public void propertiesHaveJavaFxDefaults() {
        FxTester.runAndWait(() -> {
            var view = new WebView();
            assertEquals(1, view.getFontScale());
            assertEquals(Color.WHITE, view.getPageFill());
            assertTrue(view.isContextMenuEnabled());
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

}
