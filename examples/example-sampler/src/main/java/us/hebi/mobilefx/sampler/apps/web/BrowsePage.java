package us.hebi.mobilefx.sampler.apps.web;

import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.concurrent.Worker;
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
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.web.WebView;

import java.net.URI;

/**
 * HEBI's site in a web view: the top bar shows the page's title, goes back and forward through the history and
 * reloads, a thin bar along the top shows the progress while a load runs, and the overflow menu sets the text
 * size. A failed load shows the worker's message and a button to try again
 */
public final class BrowsePage extends Page {

    BrowsePage() {
        super("Browse");
        var engine = webView.getEngine();
        var history = engine.getHistory();
        var worker = engine.getLoadWorker();
        var bar = getTopAppBar();
        bar.titleProperty().bind(Bindings.createStringBinding(
                () -> engine.getTitle() == null || engine.getTitle().isBlank() ? "Browse" : engine.getTitle(),
                engine.titleProperty()));
        back.disableProperty().bind(history.currentIndexProperty().lessThanOrEqualTo(0));
        forward.disableProperty().bind(Bindings.createBooleanBinding(
                () -> history.getCurrentIndex() >= history.getEntries().size() - 1,
                history.currentIndexProperty(), history.getEntries()));
        bar.getActions().addAll(back, forward, reload);
        var open = new MenuItem("Open in browser");
        open.setOnAction(event -> MobileBrowser.open(URI.create(engine.getLocation())));
        open.disableProperty().bind(Bindings.createBooleanBinding(
                () -> engine.getLocation() == null || !engine.getLocation().startsWith("http"), engine.locationProperty()));
        bar.getOverflowItems().addAll(percents("Text size", webView.fontScaleProperty()), open);

        // never indeterminate, nothing turns at rest
        progress.progressProperty().bind(Bindings.max(0, worker.progressProperty()));
        progress.visibleProperty().bind(worker.stateProperty().isEqualTo(Worker.State.RUNNING));
        progress.setManaged(false);

        var retry = new Button("Try again");
        retry.getStyleClass().add(Styles.FLAT);
        retry.setOnAction(event -> reload());
        failed.setIcon(Icons.WARNING);
        failed.titleProperty().bind(worker.messageProperty());
        failed.textProperty().bind(Bindings.createStringBinding(
                () -> worker.getException() == null ? null : worker.getException().getMessage(),
                worker.exceptionProperty()));
        failed.setAction(retry);
        failed.visibleProperty().bind(worker.stateProperty().isEqualTo(Worker.State.FAILED));
        webView.visibleProperty().bind(failed.visibleProperty().not());
        engine.load(HOME);

        // closes with the page, which the sampler makes anew for each visit
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                webView.close();
            }
        });
        setContent(content);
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

    // the site again where the first load failed and left no page
    private void reload() {
        if (webView.getEngine().getLocation() == null) {
            webView.getEngine().load(HOME);
        } else {
            webView.getEngine().reload();
        }
    }

    private static Menu percents(String name, DoubleProperty scale) {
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

    // back goes through the site's history first
    @Override
    public boolean onBack() {
        var history = webView.getEngine().getHistory();
        if (history.getCurrentIndex() > 0) {
            history.go(-1);
            return true;
        }
        return false;
    }

    private static final String HOME = "https://www.hebirobotics.com";
    private static final int[] PERCENTS = {100, 125, 150};
    // UIKit's chevron.forward, the mirror of the back chevron
    private static final Icon FORWARD = Icon.ofPath("forward", "Forward", "M9 5l7 7-7 7");

    private final WebView webView = new WebView();
    private final IconButton back = new IconButton(Icons.BACK, () -> webView.getEngine().getHistory().go(-1));
    private final IconButton forward = new IconButton(FORWARD, () -> webView.getEngine().getHistory().go(1));
    private final IconButton reload = new IconButton(Icons.REFRESH, this::reload);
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
