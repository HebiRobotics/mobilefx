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

import java.net.HttpCookie;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Device checks for the web view. Each row pushes a web view with one fixture (checks/web) or Java action. Every result
 * is shown below the view, and is logged for the device scripts as "sampler: web", the name of the check, and the
 * result.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(resources = {"checks/web/*.html", "checks/web/assets/*"})
final class WebChecksPage {

    static Shell create() {
        var shell = new Shell();
        var rows = new VBox(
                createRow(shell, "app", "App on a page without a base", WebChecksPage::setUpApp),
                createRow(shell, "dialogs", "Alert, confirm, and prompt", WebChecksPage::setUpDialogs),
                createRow(shell, "auth", "An HTTP login", WebChecksPage::setUpAuth),
                createRow(shell, "request", "Headers, a post, and a replaced load", WebChecksPage::setUpRequests),
                createRow(shell, "ends", "Loads that never start a page", WebChecksPage::setUpLoadEnds),
                createRow(shell, "console", "Console lines", WebChecksPage::setUpConsole),
                createRow(shell, "cookies", "Cookies, cache, and storage", WebChecksPage::setUpCookies),
                createRow(shell, "media", "Camera and microphone", check -> setUpPermissions(check, "media.html")),
                createRow(shell, "location", "Location", check -> setUpPermissions(check, "location.html")),
                createRow(shell, "download", "Downloads", WebChecksPage::setUpDownload),
                createRow(shell, "file", "File inputs", check -> check.load("file.html")),
                createRow(shell, "forms", "Form inputs and a fullscreen video", check -> check.load("forms.html")),
                createRow(shell, "timer", "A timer while the app is home", WebChecksPage::setUpTimer),
                createRow(shell, "history", "Pushed states and the history", WebChecksPage::setUpHistory),
                createRow(shell, "close", "Closed from a url listener", WebChecksPage::setUpClose),
                createRow(shell, "crash", "A killed renderer", WebChecksPage::setUpCrash),
                createRow(shell, "cert", "Bad certificates", WebChecksPage::setUpCertificates),
                createRow(shell, "scroll", "Scroll offsets and zoom", WebChecksPage::setUpScroll),
                createRow(shell, "scheme", "Light and dark pages", check -> check.load("scheme.html")),
                createRow(shell, "autoplay", "Autoplay with sound", WebChecksPage::setUpAutoplay),
                createRow(shell, "assets", "Bundled pages", WebChecksPage::setUpAssets),
                createRow(shell, "open", "Open native views", WebChecksPage::setUpOpenCounts));
        shell.addTab("Web", Icons.CHECK, new Page("Web checks", Page.createScrollPane(rows)));
        return shell;
    }

    private static ListItem createRow(Shell shell, String name, String title, Consumer<Check> setup) {
        return ListItem.disclosure(title, () -> {
            var check = new Check(name, title);
            setup.accept(check);
            shell.push(check);
        });
    }

    // shows the typeof app that Java reads from the page. The page also calls app.ping(1) and reports the result.
    private static void setUpApp(Check check) {
        var webView = check.webView;
        webView.addFunction("ping", arg -> ((Number) arg).intValue() + 1);
        check.loaded = () -> check.logOutcome("typeof app", webView.executeScript("typeof app"));
        check.load("app.html");
    }

    // without a handler the platform shows the dialogs, otherwise the app answers later on the FX thread
    private static void setUpDialogs(Check check) {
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

    // without a handler the 401 page of the server is shown, otherwise the app logs in or cancels later on the FX
    // thread
    private static void setUpAuth(Check check) {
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
                    check.log((index.intValue() == 1 ? "answered " : "canceled ") + event.getHost() + " " + event.getRealm());
                })));
        check.buttons.getChildren().add(handler);
        check.addButton("Load", () -> webView.load(AUTH));
        webView.load(AUTH);
    }

    // The server echoes the request as the page text. If a load is replaced by another one, the view must stay loading.
    private static void setUpRequests(Check check) {
        var webView = check.webView;
        check.loaded = () -> check.logOutcome("echo", webView.executeScript(
                "document.body.innerText.replace(/\\s+/g, ' ').slice(0, 400)"));
        check.addButton("Header", () -> webView.load(ECHO + "/headers", Map.of("X-Mfx", "1")));
        check.addButton("Post", () -> webView.post(ECHO + "/post", "mfx=1".getBytes(StandardCharsets.UTF_8)));
        check.addButton("Reload", webView::reload);
        check.addButton("Replace a load", () -> {
            ChangeListener<Boolean> changed = (obs, old, loading) -> check.log("loading " + loading);
            webView.loadingProperty().addListener(changed);
            webView.load(ECHO + "/delay/3");
            webView.load(ECHO + "/delay/2");
            runLater(5, () -> webView.loadingProperty().removeListener(changed));
        });
        webView.load(ECHO + "/headers", Map.of("X-Mfx", "1"));
    }

    // Loading must also end if the response has no page, or if the app denies a redirect. A reload must repeat a first
    // load that failed. "Fail, reload" has to be tapped first after opening the row, because it needs a view without a
    // page.
    private static void setUpLoadEnds(Check check) {
        var webView = check.webView;
        webView.setNavigationHandler(request -> {
            var allowed = "httpbin.org".equals(URI.create(request.getUrl()).getHost());
            if (!allowed) {
                check.log("denied " + request.getUrl());
            }
            return allowed;
        });
        check.addButton("Fail, reload", () -> {
            webView.load("https://mfx.invalid/");
            runLater(2, () -> {
                webView.reload();
                runLater(1, () -> check.log("loading " + webView.isLoading() + " " + webView.getUrl()));
            });
        });
        check.addButton("204", () -> {
            webView.load(ECHO + "/status/204");
            runLater(2, () -> check.log("loading " + webView.isLoading()));
        });
        check.addButton("Denied redirect", () -> {
            webView.load(ECHO + "/redirect-to?url=https%3A%2F%2Fexample.com%2F");
            runLater(2, () -> check.log("loading " + webView.isLoading()));
        });
    }

    private static void setUpConsole(Check check) {
        check.webView.setOnConsoleMessage(event -> check.log(event.getEventType().getName() + " " + event.getMessage()));
        check.load("console.html");
    }

    private static void setUpCookies(Check check) {
        var webView = check.webView;
        check.loaded = () -> check.logOutcome("document.cookie", webView.executeScript("document.cookie"));
        check.addButton("Set", () -> check.logOutcome("set", WebData.setCookie(SITE, new HttpCookie("mfx", "1"))));
        check.addButton("Load", () -> webView.load(SITE));
        check.addButton("Get", () -> check.logOutcome("get", WebData.getCookies(SITE)));
        check.addButton("Clear cookies", () -> check.logOutcome("clear cookies", WebData.clearCookies()));
        check.addButton("Clear cache", () -> check.logOutcome("clear cache", WebData.clearCache()));
        check.addButton("Clear storage", () -> check.logOutcome("clear storage", WebData.clearStorage()));
    }

    // The fixture has the origin of the site, which is a secure context. Without a handler (None), the platform answers
    // the request.
    private static void setUpPermissions(Check check, String fixture) {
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
            default -> runLater(2, () -> {
                event.grant();
                check.log("granted after 2 s");
            });
        }
    }

    // The view should no longer be loading a second after a tap, so this logs whether it still is
    private static void setUpDownload(Check check) {
        var webView = check.webView;
        webView.setOnDownload(event -> check.log("download " + event.getUrl() + " " + event.getContentType() + " "
                + event.getSuggestedName() + " " + event.getContentLength()));
        webView.addFunction("tapped", link -> {
            check.log("tap " + link);
            runLater(1, () -> check.log("loading " + webView.isLoading()));
            return null;
        });
        check.load("download.html");
    }

    // only logged, because the page already shows the count and the app should not redraw every second
    private static void setUpTimer(Check check) {
        check.webView.addFunction("tick", ticks -> {
            Sampler.log("sampler: web timer " + ticks);
            return null;
        });
        check.load("timer.html");
    }

    private static void setUpHistory(Check check) {
        var webView = check.webView;
        InvalidationListener changed = obs -> check.log("back " + webView.canGoBack() + " forward "
                + webView.canGoForward());
        webView.canGoBackProperty().addListener(changed);
        webView.canGoForwardProperty().addListener(changed);
        check.addButton("Go back", webView::goBack);
        check.addButton("Reload", webView::reload);
        webView.addFunction("pushed", length -> {
            check.log("page length " + length);
            return null;
        });
        check.load("history.html");
    }

    // closes the view while the url changes to the next page, like a login flow that has reached the callback
    private static void setUpClose(Check check) {
        var webView = check.webView;
        webView.urlProperty().addListener((obs, old, url) -> {
            if (old != null && !old.isEmpty() && url != null && !url.equals(old)) {
                webView.close();
                check.log("closed at " + url);
                runLater(1, () -> check.log("alive after close at " + url + " loading " + webView.isLoading()));
            }
        });
        webView.load(SITE);
    }

    // Loads the app fixture again after the renderer is gone. The ping shows that the new page can talk to the app.
    private static void setUpCrash(Check check) {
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
        check.addButton("Kill the renderer", () -> {
            if (MobilePlatform.isIos()) {
                check.log("kill out of reach on iOS");
            }
            webView.load("chrome://crash");
        });
        check.load("app.html");
    }

    // The load must fail with a reason and a code, and no page may show after the platform has canceled the connection.
    private static void setUpCertificates(Check check) {
        var webView = check.webView;
        webView.setOnPageStarted(event -> check.log("started " + event.getUrl()));
        webView.setOnError(event -> check.log("error " + event.getEventType() + " " + event.getReason() + " "
                + event.getErrorCode() + " " + event.getUrl()));
        check.addButton("Expired", () -> webView.load("https://expired.badssl.com/"));
        check.addButton("Expired, no slash", () -> webView.load("https://expired.badssl.com"));
        check.addButton("Self-signed", () -> webView.load("https://self-signed.badssl.com/"));
        check.addButton("Good", () -> webView.load("https://badssl.com/"));
    }

    // the offsets that the view reports, and the ones that the page reads after a tap on the button
    private static void setUpScroll(Check check) {
        var webView = check.webView;
        webView.setOnScrollChanged(event -> check.log(String.format("scroll %.1f %.1f",
                event.getScrollX(), event.getScrollY())));
        check.addButton("Page offset", () -> check.logOutcome("page", webView.executeScript(
                "window.scrollX.toFixed(1) + ' ' + window.scrollY.toFixed(1) + ' scale ' + visualViewport.scale")));
        check.addButton("To 1000", () -> webView.executeScript("window.scrollTo(0, 1000)"));
        check.load("scroll.html");
    }

    // The fixture with the origin of the site, or the site itself. Autoplay can be switched while a page is open. Probe
    // shows what must survive a switch.
    private static void setUpAutoplay(Check check) {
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
        check.addButton("Fixture", () -> check.load("autoplay.html", SITE + "/"));
        check.addButton("Site", () -> webView.load(SITE));
        check.addButton("Probe", () -> check.logOutcome("probe", webView.executeScript(
                "console.log('mfx probe'); typeof app + ' ' + navigator.userAgent")));
        check.load("autoplay.html", SITE + "/");
    }

    // Loads the fixture folder from the asset origin. The page logs what the script, the style, and the fetches got.
    private static void setUpAssets(Check check) {
        var webView = check.webView;
        webView.setOnConsoleMessage(event -> check.log(event.getEventType().getName() + " " + event.getMessage()));
        webView.setAssetFolder(ASSETS);
        webView.load(webView.getAssetOrigin() + "/index.html");
    }

    // The number of open handles of each kind. It has to go back down after a view was closed. On Android this happens
    // after the main thread has unregistered the handles.
    private static void setUpOpenCounts(Check check) {
        check.addButton("Log the counts", () -> logOpenCounts(check));
        check.addButton("Open and close a view", () -> {
            var view = new WebView();
            logOpenCounts(check);
            view.close();
            runLater(0.5, () -> logOpenCounts(check));
        });
        logOpenCounts(check);
    }

    private static void logOpenCounts(Check check) {
        NativeHandles.getOpenCounts().forEach((kind, count) -> check.log(kind + " " + count));
    }

    private static void runLater(double seconds, Runnable action) {
        var pause = new PauseTransition(Duration.seconds(seconds));
        pause.setOnFinished(event -> action.run());
        pause.play();
    }

    // The pushed page of a check, with the buttons above the web view and the last result below. The web view is closed
    // when leaving the page.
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
            setContent(content);
        }

        @Override
        public void onRemoved() {
            webView.close();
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
        void logOutcome(String what, CompletableFuture<?> future) {
            future.whenComplete((value, error) -> log(what + (error != null ? " failed " + error.getMessage()
                    : value == null ? " ok" : " ok " + value)));
        }

        void addButton(String text, Runnable action) {
            var button = new Button(text);
            button.setOnAction(event -> action.run());
            buttons.getChildren().add(button);
        }

        void load(String fixture) {
            load(fixture, null);
        }

        void load(String fixture, String baseUrl) {
            webView.loadContent(Samples.readText(WebChecksPage.class, "checks/web/head.html")
                    + Samples.readText(WebChecksPage.class, "checks/web/" + fixture), "text/html", baseUrl);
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
