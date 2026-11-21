package us.hebi.mobilefx.sampler;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.internal.NativeHandles;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.web.WebData;
import us.hebi.mobilefx.web.WebErrorEvent;
import us.hebi.mobilefx.web.WebPermissionEvent;
import us.hebi.mobilefx.web.WebView;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.HttpCookie;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The web view's device checks: each row pushes a web view with one fixture (checks/web) or Java action, and every
 * result shows under the view and is logged as "sampler: web check result" for the device scripts
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(resources = {"checks/web/*.html", "checks/web/assets/*"})
final class WebChecksPage {

    static Shell create() {
        var shell = new Shell();
        var rows = new VBox(
                row(shell, "app", "App on a page without a base", WebChecksPage::app),
                row(shell, "dialogs", "Alert, confirm and prompt", WebChecksPage::dialogs),
                row(shell, "auth", "An HTTP login", WebChecksPage::auth),
                row(shell, "request", "Headers, a post and a replaced load", WebChecksPage::request),
                row(shell, "ends", "Loads that never start a page", WebChecksPage::ends),
                row(shell, "console", "Console lines", WebChecksPage::console),
                row(shell, "cookies", "Cookies, cache and storage", WebChecksPage::cookies),
                row(shell, "media", "Camera and microphone", check -> permissions(check, "media.html")),
                row(shell, "location", "Location", check -> permissions(check, "location.html")),
                row(shell, "download", "Downloads", WebChecksPage::download),
                row(shell, "file", "File inputs", check -> check.load("file.html")),
                row(shell, "forms", "Form inputs and a fullscreen video", check -> check.load("forms.html")),
                row(shell, "timer", "A timer while the app is home", WebChecksPage::timer),
                row(shell, "history", "Pushed states and the history", WebChecksPage::history),
                row(shell, "close", "Closed from a url listener", WebChecksPage::close),
                row(shell, "crash", "A killed renderer", WebChecksPage::crash),
                row(shell, "cert", "Bad certificates", WebChecksPage::cert),
                row(shell, "scroll", "Scroll offsets and zoom", WebChecksPage::scroll),
                row(shell, "scheme", "Light and dark pages", check -> check.load("scheme.html")),
                row(shell, "autoplay", "Autoplay with sound", WebChecksPage::autoplay),
                row(shell, "assets", "Bundled pages", WebChecksPage::assets),
                row(shell, "open", "Open native views", WebChecksPage::open));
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
        var webView = check.webView;
        webView.addFunction("ping", arg -> ((Number) arg).intValue() + 1);
        check.loaded = () -> check.outcome("typeof app", webView.executeScript("typeof app"));
        check.load("app.html");
    }

    // the platform's dialogs without a handler, else the app's answer on a later turn of the FX thread
    private static void dialogs(Check check) {
        var webView = check.webView;
        var handler = new SegmentedControl("None", "App, later");
        handler.setSelectedIndex(0);
        handler.selectedIndexProperty().addListener((obs, old, index) -> webView.setOnDialog(index.intValue() <= 0
                ? null : event -> Platform.runLater(() -> {
                    event.confirm("from the app");
                    check.log("answered " + event.getEventType() + " " + event.getMessage());
                })));
        check.buttons.getChildren().add(handler);
        check.load("dialogs.html");
    }

    // the server's 401 page without a handler, else the app's login or cancel on a later turn of the FX thread
    private static void auth(Check check) {
        var webView = check.webView;
        var handler = new SegmentedControl("None", "App, later", "Cancel");
        handler.setSelectedIndex(0);
        handler.selectedIndexProperty().addListener((obs, old, index) -> webView.setOnHttpAuthRequest(index.intValue() <= 0
                ? null : event -> Platform.runLater(() -> {
                    if (index.intValue() == 1) {
                        event.proceed("user", "passwd");
                    } else {
                        event.cancel();
                    }
                    check.log((index.intValue() == 1 ? "answered " : "cancelled ") + event.getHost() + " " + event.getRealm());
                })));
        check.buttons.getChildren().add(handler);
        check.button("Load", () -> webView.load(AUTH));
        webView.load(AUTH);
    }

    // what the server saw of the request, echoed as the page text; a load replaced by another must stay loading
    private static void request(Check check) {
        var webView = check.webView;
        check.loaded = () -> check.outcome("echo", webView.executeScript(
                "document.body.innerText.replace(/\\s+/g, ' ').slice(0, 400)"));
        check.button("Header", () -> webView.load(ECHO + "/headers", Map.of("X-Mfx", "1")));
        check.button("Post", () -> webView.post(ECHO + "/post", "mfx=1".getBytes(StandardCharsets.UTF_8)));
        check.button("Reload", webView::reload);
        check.button("Replace a load", () -> {
            ChangeListener<Boolean> changed = (obs, old, loading) -> check.log("loading " + loading);
            webView.loadingProperty().addListener(changed);
            webView.load(ECHO + "/delay/3");
            webView.load(ECHO + "/delay/2");
            later(5, () -> webView.loadingProperty().removeListener(changed));
        });
        webView.load(ECHO + "/headers", Map.of("X-Mfx", "1"));
    }

    // a response without a page and a redirect the app denies must end loading, and a reload repeats a first load
    // that failed, so Fail, reload goes first on a fresh row
    private static void ends(Check check) {
        var webView = check.webView;
        webView.setNavigationHandler(request -> {
            var allowed = "httpbin.org".equals(URI.create(request.getUrl()).getHost());
            if (!allowed) {
                check.log("denied " + request.getUrl());
            }
            return allowed;
        });
        check.button("Fail, reload", () -> {
            webView.load("https://mfx.invalid/");
            later(2, () -> {
                webView.reload();
                later(1, () -> check.log("loading " + webView.isLoading() + " " + webView.getUrl()));
            });
        });
        check.button("204", () -> {
            webView.load(ECHO + "/status/204");
            later(2, () -> check.log("loading " + webView.isLoading()));
        });
        check.button("Denied redirect", () -> {
            webView.load(ECHO + "/redirect-to?url=https%3A%2F%2Fexample.com%2F");
            later(2, () -> check.log("loading " + webView.isLoading()));
        });
    }

    private static void console(Check check) {
        check.webView.setOnConsoleMessage(event -> check.log(event.getEventType().getName() + " " + event.getMessage()));
        check.load("console.html");
    }

    private static void cookies(Check check) {
        var webView = check.webView;
        check.loaded = () -> check.outcome("document.cookie", webView.executeScript("document.cookie"));
        check.button("Set", () -> check.outcome("set", WebData.setCookie(SITE, new HttpCookie("mfx", "1"))));
        check.button("Load", () -> webView.load(SITE));
        check.button("Get", () -> check.outcome("get", WebData.getCookies(SITE)));
        check.button("Clear cookies", () -> check.outcome("clear cookies", WebData.clearCookies()));
        check.button("Clear cache", () -> check.outcome("clear cache", WebData.clearCache()));
        check.button("Clear storage", () -> check.outcome("clear storage", WebData.clearStorage()));
    }

    // on the site's origin, a secure context, with the handler picked: none for the platform's own answer
    private static void permissions(Check check, String fixture) {
        var webView = check.webView;
        var handler = new SegmentedControl("None", "Grant", "Deny", "Later");
        handler.setSelectedIndex(0);
        handler.selectedIndexProperty().addListener((obs, old, index) -> webView.setOnPermissionRequest(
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

    // whether the view loads a second after a tap, which must not stay on
    private static void download(Check check) {
        var webView = check.webView;
        webView.setOnDownload(event -> check.log("download " + event.getUrl() + " " + event.getContentType() + " "
                + event.getSuggestedName() + " " + event.getContentLength()));
        webView.addFunction("tapped", link -> {
            check.log("tap " + link);
            later(1, () -> check.log("loading " + webView.isLoading()));
            return null;
        });
        check.load("download.html");
    }

    // logged only, the page shows the count, so the app does not redraw each second
    private static void timer(Check check) {
        check.webView.addFunction("tick", ticks -> {
            Sampler.log("sampler: web timer " + ticks);
            return null;
        });
        check.load("timer.html");
    }

    private static void history(Check check) {
        var webView = check.webView;
        InvalidationListener changed = obs -> check.log("back " + webView.canGoBack() + " forward "
                + webView.canGoForward());
        webView.canGoBackProperty().addListener(changed);
        webView.canGoForwardProperty().addListener(changed);
        check.button("Go back", webView::goBack);
        check.button("Reload", webView::reload);
        webView.addFunction("pushed", length -> {
            check.log("page length " + length);
            return null;
        });
        check.load("history.html");
    }

    // closed inside the url's change to the next page, as a login flow does once it reaches its callback
    private static void close(Check check) {
        var webView = check.webView;
        webView.urlProperty().addListener((obs, old, url) -> {
            if (old != null && !old.isEmpty() && url != null && !url.equals(old)) {
                webView.close();
                check.log("closed at " + url);
                later(1, () -> check.log("alive after close at " + url + " loading " + webView.isLoading()));
            }
        });
        webView.load(SITE);
    }

    // the app fixture again after the renderer is gone, whose ping shows that the new page talks to the app
    private static void crash(Check check) {
        var webView = check.webView;
        webView.addFunction("ping", arg -> ((Number) arg).intValue() + 1);
        webView.setOnError(event -> {
            if (event.getEventType() == WebErrorEvent.LOAD_FAILED) {
                check.log("load FAILED " + event.getMessage());
                return;
            }
            check.log("error " + event.getEventType() + " " + event.getMessage());
            check.log("view " + (check.webView.isClosed() ? "closed" : "open"));
            check.load("app.html");
        });
        check.button("Kill the renderer", () -> {
            if (MobilePlatform.isIos()) {
                check.log("kill out of reach on iOS");
            }
            webView.load("chrome://crash");
        });
        check.load("app.html");
    }

    // a failed load with its reason and code, and no page after the platform cancelled the connection
    private static void cert(Check check) {
        var webView = check.webView;
        webView.setOnPageStarted(event -> check.log("started " + event.getUrl()));
        webView.setOnError(event -> check.log("error " + event.getEventType() + " " + event.getReason() + " "
                + event.getErrorCode() + " " + event.getUrl()));
        check.button("Expired", () -> webView.load("https://expired.badssl.com/"));
        check.button("Expired, no slash", () -> webView.load("https://expired.badssl.com"));
        check.button("Self-signed", () -> webView.load("https://self-signed.badssl.com/"));
        check.button("Good", () -> webView.load("https://badssl.com/"));
    }

    // the offsets as the view reports them, and as the page reads them on a tap
    private static void scroll(Check check) {
        var webView = check.webView;
        webView.setOnScrollChanged(event -> check.log(String.format("scroll %.1f %.1f",
                event.getScrollX(), event.getScrollY())));
        check.button("Page offset", () -> check.outcome("page", webView.executeScript(
                "window.scrollX.toFixed(1) + ' ' + window.scrollY.toFixed(1) + ' scale ' + visualViewport.scale")));
        check.button("To 1000", () -> webView.executeScript("window.scrollTo(0, 1000)"));
        check.load("scroll.html");
    }

    // the fixture on the site's origin, or a site to switch on mid-page; Probe shows what must survive a switch
    private static void autoplay(Check check) {
        var webView = check.webView;
        webView.setUserAgent("MfxCheck/1");
        webView.setOnConsoleMessage(event -> check.log(event.getEventType().getName() + " " + event.getMessage()));
        var toggle = new SegmentedControl("Off", "On");
        toggle.setSelectedIndex(0);
        toggle.selectedIndexProperty().addListener((obs, old, index) -> {
            webView.setAutoplay(index.intValue() == 1);
            check.log("autoplay " + webView.isAutoplay());
        });
        check.buttons.getChildren().add(toggle);
        check.button("Fixture", () -> check.load("autoplay.html", SITE + "/"));
        check.button("Site", () -> webView.load(SITE));
        check.button("Probe", () -> check.outcome("probe", webView.executeScript(
                "console.log('mfx probe'); typeof app + ' ' + navigator.userAgent")));
        check.load("autoplay.html", SITE + "/");
    }

    // the fixture folder from the asset origin, whose page logs what its script, style and fetches got
    private static void assets(Check check) {
        var webView = check.webView;
        webView.setOnConsoleMessage(event -> check.log(event.getEventType().getName() + " " + event.getMessage()));
        webView.setAssets(ASSETS);
        webView.load(webView.getAssetOrigin() + "/index.html");
    }

    // the open handles of each kind, which come back down once a closed view is gone, on Android after its main thread
    // unregistered it
    private static void open(Check check) {
        check.button("Log the counts", () -> logOpenCounts(check));
        check.button("Open and close a view", () -> {
            var view = new WebView();
            logOpenCounts(check);
            view.close();
            later(0.5, () -> logOpenCounts(check));
        });
        logOpenCounts(check);
    }

    private static void logOpenCounts(Check check) {
        NativeHandles.getOpenCounts().forEach((kind, count) -> check.log(kind + " " + count));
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
            webView.addFunction("log", line -> {
                log(String.valueOf(line));
                return null;
            });
            webView.setOnError(event -> {
                if (event.getEventType() == WebErrorEvent.LOAD_FAILED) {
                    log("load FAILED " + event.getMessage());
                }
            });
            webView.setOnPageFinished(event -> {
                log("load SUCCEEDED");
                if (loaded != null) {
                    loaded.run();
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
            webView.loadContent(read("checks/web/head.html") + read("checks/web/" + fixture), "text/html",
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
    private static final String ASSETS = "/us/hebi/mobilefx/sampler/checks/web/assets";
    private static final String ECHO = "https://httpbin.org";
    private static final String AUTH = ECHO + "/basic-auth/user/passwd"; // a login for user and passwd

}
