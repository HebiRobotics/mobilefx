package us.hebi.mobilefx.sampler;

import javafx.animation.PauseTransition;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.concurrent.Worker;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.web.WebData;
import us.hebi.mobilefx.web.WebPermissionEvent;
import us.hebi.mobilefx.web.WebView;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.ref.WeakReference;
import java.net.HttpCookie;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The web view's device checks: each row pushes a web view with one fixture (checks/web) or Java action, and every
 * result shows under the view and is logged as "sampler: web check result" for the device scripts
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(resources = "checks/web/*.html")
final class WebChecksPage {

    static Shell create() {
        var shell = new Shell();
        var rows = new VBox(
                row(shell, "app", "App on a page without a base", WebChecksPage::app),
                row(shell, "dialogs", "Alert, confirm and prompt", check -> check.load("dialogs.html")),
                row(shell, "cookies", "Cookies, cache and storage", WebChecksPage::cookies),
                row(shell, "media", "Camera and microphone", check -> permissions(check, "media.html")),
                row(shell, "location", "Location", check -> permissions(check, "location.html")),
                row(shell, "download", "Downloads", WebChecksPage::download),
                row(shell, "file", "File inputs", check -> check.load("file.html")),
                row(shell, "timer", "A timer while the app is home", WebChecksPage::timer),
                row(shell, "history", "Pushed states and the history", WebChecksPage::history),
                row(shell, "crash", "A killed renderer", WebChecksPage::crash),
                row(shell, "gc", "An unclosed view dropped", check -> check.button("Drop an unclosed view",
                        () -> dropUnclosed(check))));
        shell.addTab("Web", Icons.CHECK, new Page("Web checks", Page.scrollPane(rows)));
        return shell;
    }

    private static ListItem row(Shell shell, String name, String title, Consumer<Check> setup) {
        return ListItem.disclosure(title, () -> {
            var check = new Check(name, title);
            setup.accept(check);
            shell.push(check);
        });
    }

    // typeof app as the app reads it, the page's await app.ping(1) through its report
    private static void app(Check check) {
        var engine = check.webView.getEngine();
        engine.addFunction("ping", arg -> ((Number) arg).intValue() + 1);
        check.loaded = () -> check.outcome("typeof app", engine.executeScript("typeof app"));
        check.load("app.html");
    }

    private static void cookies(Check check) {
        var engine = check.webView.getEngine();
        check.loaded = () -> check.outcome("document.cookie", engine.executeScript("document.cookie"));
        check.button("Set", () -> check.outcome("set", WebData.setCookie(SITE, new HttpCookie("mfx", "1"))));
        check.button("Load", () -> engine.load(SITE));
        check.button("Get", () -> check.outcome("get", WebData.getCookies(SITE)));
        check.button("Clear cookies", () -> check.outcome("clear cookies", WebData.clearCookies()));
        check.button("Clear cache", () -> check.outcome("clear cache", WebData.clearCache()));
        check.button("Clear storage", () -> check.outcome("clear storage", WebData.clearStorage()));
    }

    // on the site's origin, a secure context, with the handler picked: none for the platform's own answer
    private static void permissions(Check check, String fixture) {
        var engine = check.webView.getEngine();
        var handler = new SegmentedControl("None", "Grant", "Deny", "Grant in 2 s");
        handler.setSelectedIndex(0);
        handler.selectedIndexProperty().addListener((obs, old, index) -> engine.setOnPermissionRequest(
                index.intValue() <= 0 ? null : event -> answer(check, event, index.intValue())));
        check.buttons.getChildren().add(handler);
        check.load(fixture, SITE + "/");
    }

    private static void answer(Check check, WebPermissionEvent event, int choice) {
        check.log("request " + event.getOrigin() + " " + event.getPermissions());
        switch (choice) {
            case 1 -> {
                event.grant();
                check.log("granted");
            }
            case 2 -> {
                event.deny();
                check.log("denied");
            }
            default -> later(2, () -> {
                event.grant();
                check.log("granted after 2 s");
            });
        }
    }

    // the load worker a second after a tap, which must not stay running
    private static void download(Check check) {
        var engine = check.webView.getEngine();
        engine.setOnDownload(event -> check.log("download " + event.getUrl() + " " + event.getContentType() + " "
                + event.getSuggestedName() + " " + event.getContentLength()));
        engine.addFunction("tapped", link -> {
            check.log("tap " + link);
            later(1, () -> check.log("worker " + engine.getLoadWorker().getState()));
            return null;
        });
        check.load("download.html");
    }

    // logged only, the page shows the count, so the app does not redraw each second
    private static void timer(Check check) {
        check.webView.getEngine().addFunction("tick", ticks -> {
            Sampler.log("sampler: web timer " + ticks);
            return null;
        });
        check.load("timer.html");
    }

    private static void history(Check check) {
        var engine = check.webView.getEngine();
        var history = engine.getHistory();
        InvalidationListener changed = obs -> check.log("entries " + history.getEntries().size() + " index "
                + history.getCurrentIndex());
        history.getEntries().addListener(changed);
        history.currentIndexProperty().addListener(changed);
        engine.addFunction("pushed", length -> {
            check.log("page length " + length);
            return null;
        });
        check.load("history.html");
    }

    // the app fixture again after the renderer is gone, whose ping shows that the new page talks to the app
    private static void crash(Check check) {
        var engine = check.webView.getEngine();
        engine.addFunction("ping", arg -> ((Number) arg).intValue() + 1);
        engine.setOnError(event -> {
            check.log("error " + event.getEventType() + " " + event.getMessage());
            check.log("view " + (check.webView.getChildrenUnmodifiable().isEmpty() ? "closed" : "open"));
            check.load("app.html");
        });
        check.button("Kill the renderer", () -> {
            if (MobilePlatform.isIos()) {
                check.log("kill out of reach on iOS");
            }
            engine.load("chrome://crash");
        });
        check.load("app.html");
    }

    // NativeViewHandle's cleaner is private, so what shows is the view becoming unreachable, which the cleaner follows
    private static void dropUnclosed(Check check) {
        var view = new WebView();
        view.setPrefHeight(80);
        check.content.getChildren().add(view);
        var dropped = new WeakReference<>(view);
        later(1, () -> {
            check.content.getChildren().remove(dropped.get());
            check.log("dropped");
            collect(check, dropped, 5);
        });
    }

    private static void collect(Check check, WeakReference<WebView> dropped, int tries) {
        System.gc();
        later(0.2, () -> {
            if (dropped.get() == null) {
                check.log("collected");
            } else if (tries > 1) {
                collect(check, dropped, tries - 1);
            } else {
                check.log("still reachable");
            }
        });
    }

    private static void later(double seconds, Runnable action) {
        var pause = new PauseTransition(Duration.seconds(seconds));
        pause.setOnFinished(event -> action.run());
        pause.play();
    }

    private static String read(String resource) {
        try (InputStream in = WebChecksPage.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing resource " + resource + " of " + WebChecksPage.class.getName());
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // a pushed check: its buttons over the web view and the last result below, closed on leaving
    static final class Check extends Page {

        Check(String name, String title) {
            super(title);
            this.name = name;
            var engine = webView.getEngine();
            engine.addFunction("log", line -> {
                log(String.valueOf(line));
                return null;
            });
            engine.getLoadWorker().stateProperty().addListener((obs, old, state) -> {
                if (state == Worker.State.FAILED) {
                    log("load FAILED " + engine.getLoadWorker().getException().getMessage());
                } else if (state == Worker.State.SUCCEEDED) {
                    log("load SUCCEEDED");
                    if (loaded != null) {
                        loaded.run();
                    }
                }
            });
            buttons.setHgap(8);
            buttons.setVgap(8);
            buttons.setPadding(new Insets(8, 16, 8, 16));
            buttons.managedProperty().bind(Bindings.isNotEmpty(buttons.getChildren()));
            buttons.visibleProperty().bind(buttons.managedProperty());
            result.setWrapText(true);
            result.setPadding(new Insets(8, 16, 8, 16));
            VBox.setVgrow(webView, Priority.ALWAYS);
            content.getChildren().addAll(buttons, webView, result);

            // the sampler makes the check anew for each visit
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

        Label getResult() {
            return result;
        }

        void log(String line) {
            result.setText(line);
            Sampler.log("sampler: web " + name + " " + line);
        }

        // ok with the value, or failed with the reason
        void outcome(String what, CompletableFuture<?> future) {
            future.whenComplete((value, error) -> log(what + (error != null ? " failed " + error.getMessage()
                    : value == null ? " ok" : " ok " + value)));
        }

        void button(String text, Runnable action) {
            var button = new Button(text);
            button.setOnAction(event -> action.run());
            buttons.getChildren().add(button);
        }

        void load(String fixture) {
            load(fixture, null);
        }

        void load(String fixture, String baseUrl) {
            webView.getEngine().loadContent(read("checks/web/head.html") + read("checks/web/" + fixture), "text/html",
                    baseUrl);
        }

        private final String name;
        private final WebView webView = new WebView();
        private final FlowPane buttons = new FlowPane();
        private final Label result = new Label();
        private final VBox content = new VBox();
        private Runnable loaded;

    }

    private WebChecksPage() {
    }

    private static final String SITE = "https://www.hebirobotics.com";

}
