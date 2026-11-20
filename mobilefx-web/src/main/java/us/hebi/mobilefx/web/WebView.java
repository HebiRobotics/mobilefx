package us.hebi.mobilefx.web;

import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;

/**
 * WebView as WKWebView and android.webkit.WebView: a web page in the scene, after JavaFX's WebView, with the style
 * class web-view. Create and use it on the FX thread. Departure from JavaFX: close(), as NativeViewHandle's, frees the
 * native view. It is the normal path: an unclosed WebView that becomes unreachable has its native view closed by the
 * handle's cleaner, but until a GC notices, the page keeps its web content process, timers and audio running. On the
 * desktop it shows NativeView's placeholder and loads nothing.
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
    private final NativeView view;

}
