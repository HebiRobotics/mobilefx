package us.hebi.mobilefx.sampler.apps.web;

import javafx.beans.InvalidationListener;
import javafx.scene.control.Button;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.Samples;
import us.hebi.mobilefx.web.WebView;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A page that comes with the app (page.html), shown in a web view.
 * <ul>
 * <li>One button of the page calls the deviceInfo function of the app. The other buttons show the native alert,
 * confirm, and prompt dialogs.
 * <li>The page has a transparent background, so the fill of the web view shows behind it.
 * <li>The page follows the light or dark mode of the app. The app calls setTheme after each load and whenever the mode
 * changes.
 * <li>The Ask button in the top bar calls taps() in the page and shows the result.
 * </ul>
 * The desktop has no web view, so it shows a placeholder instead.
 */
@Reachable(resources = "page.html")
public final class HybridPage extends Page {

    public HybridPage() {
        super("Web View");
        if (webView == null) {
            setContent(new EmptyState(GLOBE, "Runs on the phone",
                    "The page shows in WKWebView on iOS and in Android's WebView. The desktop has no web view."));
            return;
        }
        webView.addFunction("deviceInfo", arg -> getDeviceInfo());
        webView.setOnPageFinished(event -> dark.invalidated(null));

        ask.getStyleClass().add(Styles.FLAT);
        ask.setOnAction(event -> ask());
        getTopAppBar().getActions().add(ask);
        webView.loadContent(Samples.readText(HybridPage.class, "page.html"));

        // Follows the light or dark mode of the app while the page is in the scene. If the page is beside a list, the
        // shell sometimes moves it into a new view, e.g., on a tab switch.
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

    // shows the error message if the script fails
    private void ask() {
        webView.executeScript("taps()").whenComplete((taps, error) -> Snackbar.show(ask, error == null
                ? "The page counted " + taps + " taps"
                : "The page did not answer: " + error.getMessage()));
    }

    // the result of app.deviceInfo() in the page
    private static Map<String, Object> getDeviceInfo() {
        var info = new LinkedHashMap<String, Object>();
        info.put("theme", MobileTheme.getName());
        info.put("os", System.getProperty("os.name"));
        info.put("java", Runtime.version().toString());
        return info;
    }

    // after Material's public, a globe
    public static final Icon GLOBE = Icon.ofPath("public", "Browse", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM3 12h18"
            + "M12 3c2.5 2.5 3.8 5.5 3.8 9s-1.3 6.5-3.8 9c-2.5-2.5-3.8-5.5-3.8-9S9.5 5.5 12 3z");

    private final WebView webView = MobileOs.current() == MobileOs.DESKTOP ? null : new WebView();
    private final Button ask = new Button("Ask");
    private final InvalidationListener dark = obs -> {
        if (!webView.isLoading() && webView.getUrl() != null) {
            webView.executeScript("setTheme(" + MobileTheme.isDark() + ")");
        }
    };

}
