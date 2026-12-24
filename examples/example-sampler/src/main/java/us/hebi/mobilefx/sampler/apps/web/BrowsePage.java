package us.hebi.mobilefx.sampler.apps.web;

import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.StackPane;
import us.hebi.mobile.browser.MobileBrowser;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.web.WebErrorEvent;
import us.hebi.mobilefx.web.WebView;


/**
 * The website of HEBI in a web view. The top bar shows the title of the page and has buttons to go back, forward, and
 * to reload. A thin bar along the top shows the progress of a load. The overflow menu sets the text size and can open
 * the page in the browser. If a load fails, the page shows the error message and a button to try again.
 */
public final class BrowsePage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Browse", HybridPage.GLOBE, new BrowsePage());
        return shell;
    }

    BrowsePage() {
        super("Browse");
        var bar = getTopAppBar();
        bar.titleProperty().bind(Bindings.createStringBinding(
                () -> webView.getTitle() == null || webView.getTitle().isBlank() ? "Browse" : webView.getTitle(),
                webView.titleProperty()));
        back.disableProperty().bind(webView.canGoBackProperty().not());
        forward.disableProperty().bind(webView.canGoForwardProperty().not());
        bar.getActions().addAll(back, forward, reload);
        var open = new MenuItem("Open in browser");
        open.setOnAction(event -> MobileBrowser.open(webView.getUrl()));
        open.disableProperty().bind(Bindings.createBooleanBinding(
                () -> webView.getUrl() == null || !webView.getUrl().startsWith("http"), webView.urlProperty()));
        bar.getOverflowItems().addAll(createPercentMenu("Text size", webView.fontScaleProperty()), open);

        // the progress is never indeterminate, so nothing animates while the bar is hidden
        progress.progressProperty().bind(webView.progressProperty());
        progress.visibleProperty().bind(webView.loadingProperty());
        progress.setManaged(false);

        var retry = new Button("Try again");
        retry.getStyleClass().add(Styles.FLAT);
        retry.setOnAction(event -> webView.reload());
        failed.setIcon(Icons.WARNING);
        failed.setTitle("Loading failed");
        failed.setAction(retry);
        failed.setVisible(false);
        webView.setOnPageStarted(event -> failed.setVisible(false));
        webView.setOnError(event -> {
            if (event.getEventType() == WebErrorEvent.LOAD_FAILED) {
                failed.setText(event.getMessage());
                failed.setVisible(true);
            }
        });
        webView.visibleProperty().bind(failed.visibleProperty().not());
        webView.load(HOME);
        setContent(content);
    }

    @Override
    public void onRemoved() {
        webView.close();
    }

    WebView getWebView() {
        return webView;
    }

    IconButton getBack() {
        return back;
    }

    IconButton getForward() {
        return forward;
    }

    ProgressBar getProgress() {
        return progress;
    }

    EmptyState getFailed() {
        return failed;
    }

    private static Menu createPercentMenu(String name, DoubleProperty scale) {
        var menu = new Menu(name);
        var group = new ToggleGroup();
        for (int percent : PERCENTS) {
            var item = new RadioMenuItem(percent + "%");
            item.setToggleGroup(group);
            item.setSelected(percent == 100);
            item.setOnAction(event -> {
                scale.set(percent / 100.0);
                item.setSelected(true);
            });
            menu.getItems().add(item);
        }
        return menu;
    }

    // navigating back first goes through the history of the site
    @Override
    public boolean onBack() {
        if (webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return false;
    }

    private static final String HOME = "https://www.hebirobotics.com";
    private static final int[] PERCENTS = {100, 125, 150};
    // UIKit's chevron.forward, the mirror of the back chevron
    private static final Icon FORWARD = Icon.ofPath("forward", "Forward", "M9 5l7 7-7 7");

    private final WebView webView = new WebView();
    private final IconButton back = new IconButton(Icons.BACK, () -> webView.goBack());
    private final IconButton forward = new IconButton(FORWARD, () -> webView.goForward());
    private final IconButton reload = new IconButton(Icons.REFRESH, () -> webView.reload());
    private final ProgressBar progress = new ProgressBar(0);
    private final EmptyState failed = new EmptyState();
    private final StackPane content = new StackPane(webView, failed, progress) {
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            progress.resizeRelocate(0, 0, getWidth(), progress.prefHeight(-1));
        }
    };

}
