package us.hebi.mobilefx.web;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;

/**
 * WebView as WKWebView and android.webkit.WebView: a web page in the scene, after JavaFX's WebView, with the style
 * class web-view. Create and use it on the FX thread. Departure from JavaFX: close(), as NativeViewHandle's, frees the
 * native view. It is the normal path: an unclosed WebView that becomes unreachable has its native view closed by the
 * handle's cleaner, but until a GC notices, the page keeps its web content process, timers and audio running. Its
 * properties are not CSS styleable, and there is no fontSmoothingType or userStyleSheetLocation. On the desktop it
 * shows NativeView's placeholder and loads nothing.
 * <p>
 * Back goes into the page's history when the owning Page overrides onBack(), history being getEngine().getHistory():
 * <pre>{@code
 * if (history.getCurrentIndex() > 0) {
 *     history.go(-1);
 *     return true;
 * }
 * return false;
 * }</pre>
 * Cleartext http is up to the app: on Android android:usesCleartextTraffic="true" or a network security config on the
 * application. On iOS NSAppTransportSecurity with NSAllowsArbitraryLoadsInWebContent or NSAllowsLocalNetworking, plus
 * the local network usage description for devices on the LAN.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebView extends Region implements AutoCloseable {

    public WebView() {
        getStyleClass().add("web-view");
        view = MobileFx.nativeView(engine.getHandle());
        getChildren().add(view);
    }

    public final WebEngine getEngine() {
        return engine;
    }

    public final double getZoom() {
        return zoom.get();
    }

    public final void setZoom(double value) {
        zoom.set(value);
    }

    /**
     * The page zoom, exact as pageZoom on iOS, a CSS zoom style on Android that does not run while javaScriptEnabled
     * is false. NaN and values not above zero are ignored
     */
    public final DoubleProperty zoomProperty() {
        return zoom;
    }

    public final double getFontScale() {
        return fontScale.get();
    }

    public final void setFontScale(double value) {
        fontScale.set(value);
    }

    /**
     * The text scale, exact as setTextZoom on Android, a text-size-adjust style on iOS. NaN and values not above zero
     * are ignored
     */
    public final DoubleProperty fontScaleProperty() {
        return fontScale;
    }

    public final Color getPageFill() {
        return pageFill.get();
    }

    public final void setPageFill(Color value) {
        pageFill.set(value);
    }

    /**
     * The color behind the page, which a page's own background covers. Transparent shows what is behind the native
     * view, null is white
     */
    public final ObjectProperty<Color> pageFillProperty() {
        return pageFill;
    }

    public final boolean isContextMenuEnabled() {
        return contextMenuEnabled.get();
    }

    public final void setContextMenuEnabled(boolean value) {
        contextMenuEnabled.set(value);
    }

    /** The menu on a long press of a link or image, iOS only (allowsLinkPreview) as Android's WebView has none */
    public final BooleanProperty contextMenuEnabledProperty() {
        return contextMenuEnabled;
    }

    /** Closes the engine and the native view, later calls do nothing. Not in JavaFX's WebView */
    @Override
    public void close() {
        WebEngine.checkThread();
        if (getChildren().remove(view)) {
            engine.close();
        }
    }

    @Override
    protected void layoutChildren() {
        view.resizeRelocate(snappedLeftInset(), snappedTopInset(),
                getWidth() - snappedLeftInset() - snappedRightInset(),
                getHeight() - snappedTopInset() - snappedBottomInset());
    }

    // JavaFX's WebView's
    @Override
    protected double computePrefWidth(double height) {
        return 800;
    }

    @Override
    protected double computePrefHeight(double width) {
        return 600;
    }

    private final WebEngine engine = new WebEngine();
    private final DoubleProperty zoom = new SimpleDoubleProperty(this, "zoom", 1) {
        @Override
        protected void invalidated() {
            engine.setZoom(get());
        }
    };
    private final DoubleProperty fontScale = new SimpleDoubleProperty(this, "fontScale", 1) {
        @Override
        protected void invalidated() {
            engine.setFontScale(get());
        }
    };
    private final ObjectProperty<Color> pageFill = new SimpleObjectProperty<>(this, "pageFill", Color.WHITE) {
        @Override
        protected void invalidated() {
            engine.setPageFill(get());
        }
    };
    private final BooleanProperty contextMenuEnabled = new SimpleBooleanProperty(this, "contextMenuEnabled", true) {
        @Override
        protected void invalidated() {
            engine.setContextMenuEnabled(get());
        }
    };
    private final NativeView view;

}
