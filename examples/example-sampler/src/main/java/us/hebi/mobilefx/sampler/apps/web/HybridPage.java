package us.hebi.mobilefx.sampler.apps.web;

import javafx.beans.InvalidationListener;
import javafx.scene.control.Button;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.MobileOs;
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
 * page's taps() and shows what it returns. The desktop has no web view, so it shows why instead
 */
@Reachable(resources = "page.html")
public final class HybridPage extends Page {

    public HybridPage() {
        super("Hybrid Web View");
        if (webView == null) {
            setContent(new EmptyState(WebApp.GLOBE, "Runs on the phone",
                    "The page shows in WKWebView on iOS and in Android's WebView. The desktop has no web view."));
            return;
        }
        webView.addFunction("deviceInfo", arg -> deviceInfo());
        webView.setOnPageFinished(event -> dark.invalidated(null));

        ask.getStyleClass().add(Styles.FLAT);
        ask.setOnAction(event -> ask());
        getTopAppBar().getActions().add(ask);
        webView.loadContent(read("page.html"));

        // follows the app's light or dark while the page shows: beside a list the shell moves the panes into new views,
        // e.g. on a tab switch
        webView.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                MobileTheme.darkProperty().removeListener(dark);
            } else if (old == null) {
                MobileTheme.darkProperty().addListener(dark);
                dark.invalidated(null);
            }
        });
        setContent(webView);
    }

    @Override
    public void onRemoved() {
        if (webView != null) {
            MobileTheme.darkProperty().removeListener(dark);
            webView.close();
        }
    }

    // the reason instead where the script fails
    private void ask() {
        webView.executeScript("taps()").whenComplete((taps, error) -> Snackbar.show(ask, error == null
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

    private final WebView webView = MobileOs.current() == MobileOs.DESKTOP ? null : new WebView();
    private final Button ask = new Button("Ask");
    private final InvalidationListener dark = obs -> {
        if (!webView.isLoading() && webView.getUrl() != null) {
            webView.executeScript("setTheme(" + MobileTheme.isDark() + ")");
        }
    };

}
