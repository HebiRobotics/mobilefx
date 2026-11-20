package us.hebi.mobilefx.sampler.apps.web;

import javafx.beans.InvalidationListener;
import javafx.concurrent.Worker;
import javafx.scene.control.Button;
import javafx.scene.paint.Color;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.web.WebView;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A page of the app's own in a web view (page.html): its buttons await the app's deviceInfo and show the platform's
 * alert, confirm and prompt. The page has no background of its own, so the web view's fill shows, and it follows the
 * app's light or dark through its setTheme, which runs after each load and on a change. The top bar's Ask runs the
 * page's taps() and shows what it returns
 */
@Reachable(resources = "page.html")
public final class HybridPage extends Page {

    HybridPage() {
        super("Page");
        var engine = webView.getEngine();
        engine.addFunction("deviceInfo", arg -> deviceInfo());
        engine.getLoadWorker().stateProperty().addListener((obs, old, state) -> {
            if (state == Worker.State.SUCCEEDED) {
                dark.invalidated(null);
            }
        });
        ask.getStyleClass().add(Styles.FLAT);
        ask.setOnAction(event -> ask());
        getTopAppBar().getActions().add(ask);
        webView.setPageFill(MobileTheme.isDark() ? DARK : LIGHT);
        engine.loadContent(read("page.html"));

        // follows the app's light or dark while the page shows and closes with the page, which the sampler makes anew
        // for each visit
        webView.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                MobileTheme.darkProperty().removeListener(dark);
                webView.close();
            } else if (old == null) {
                MobileTheme.darkProperty().addListener(dark);
                dark.invalidated(null);
            }
        });
        setContent(webView);
    }

    WebView getWebView() {
        return webView;
    }

    Button getAsk() {
        return ask;
    }

    // the reason instead where the script fails, always on the desktop, which has no web view
    private void ask() {
        webView.getEngine().executeScript("taps()").whenComplete((taps, error) -> Snackbar.show(ask, error == null
                ? "The page counted " + taps + " taps"
                : "The page did not answer: " + error.getMessage()));
    }

    // what the page's app.deviceInfo() resolves to
    private static Map<String, Object> deviceInfo() {
        var info = new LinkedHashMap<String, Object>();
        info.put("theme", MobileTheme.getName());
        info.put("os", System.getProperty("os.name"));
        info.put("java", Runtime.version().toString());
        return info;
    }

    private static String read(String resource) {
        try (InputStream in = HybridPage.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing resource " + resource + " of " + HybridPage.class.getName());
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // UIKit's systemBackground, Material's surface is a shade lighter in dark
    private static final Color LIGHT = Color.WHITE;
    private static final Color DARK = Color.BLACK;

    private final WebView webView = new WebView();
    private final Button ask = new Button("Ask");
    private final InvalidationListener dark = obs -> {
        boolean on = MobileTheme.isDark();
        webView.setPageFill(on ? DARK : LIGHT);
        if (webView.getEngine().getLoadWorker().getState() == Worker.State.SUCCEEDED) {
            webView.getEngine().executeScript("setTheme(" + on + ")");
        }
    };

}
