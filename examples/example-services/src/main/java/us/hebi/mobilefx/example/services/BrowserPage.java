package us.hebi.mobilefx.example.services;

import com.sun.net.httpserver.HttpServer;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.browser.MobileBrowser;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * MobileBrowser: opens a page with every option changed, or closes it after 5 s. It also signs in against a server in
 * the app on 127.0.0.1, whose /login page has a Continue link that redirects to the callback scheme, or cancels the
 * sign-in after 5 s. The label shows the redirect, closed, cancelled, or the error, and how often the browser closed.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
class BrowserPage extends VBox {

    BrowserPage() {
        super(24);
        Button open = new Button("Open");
        open.setOnAction(event -> MobileBrowser.open(URI.create("https://example.com")));
        Button options = new Button("Options");
        options.setOnAction(event -> MobileBrowser.open(URI.create("https://example.com"), MobileBrowser.Options.DEFAULT
                .withToolbarColor(0xFF1E3A5F)
                .withControlsColor(0xFFE96E38)
                .withShowTitle(true)
                .withBarCollapsing(false)
                .withDismissButton(MobileBrowser.Options.DismissButton.CLOSE)
                .withShowShareButton(false)));
        Button closing = new Button("Close in 5 s");
        closing.setOnAction(event -> {
            MobileBrowser.open(URI.create("https://example.com"));
            CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(MobileBrowser::close);
        });
        Button signIn = new Button("Sign in");
        signIn.setOnAction(event -> signIn());
        Button cancelling = new Button("Cancel sign-in in 5 s");
        cancelling.setOnAction(event -> {
            CompletableFuture<URI> result = signIn();
            if (result != null) {
                CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(() -> result.cancel(true));
            }
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, open, options, closing, signIn, cancelling), said);
        sceneProperty().addListener((property, old, scene) -> {
            MobileBrowser.setOnClosed(scene == null ? null : () -> say("browser closed " + ++closes), Platform::runLater);
            if (scene == null && server != null) {
                server.stop(0);
                server = null;
            }
        });
    }

    // the sign-in against the server in the app, null when the server failed
    private CompletableFuture<URI> signIn() {
        try {
            startServer();
        } catch (IOException e) {
            say("server failed " + e);
            return null;
        }
        URI login = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/login");
        CompletableFuture<URI> result = MobileBrowser.authenticate(login, CALLBACK_SCHEME);
        result.whenComplete((redirect, error) -> Platform.runLater(() -> say(result.isCancelled() ? "cancelled"
                : error != null ? "sign-in failed " + error.getMessage() : redirect == null ? "closed" : "redirect " + redirect)));
        return result;
    }

    private void startServer() throws IOException {
        if (server != null) {
            return;
        }
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/login", exchange -> {
            byte[] page = LOGIN_PAGE.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, page.length);
            exchange.getResponseBody().write(page);
            exchange.close();
        });
        server.createContext("/continue", exchange -> {
            exchange.getResponseHeaders().set("Location", CALLBACK_SCHEME + "://callback?code=42");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        server.start();
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private HttpServer server;
    private int closes;

    // the pom's -Dmobile.browser.callbackScheme, for Android browsers without an Auth Tab
    private static final String CALLBACK_SCHEME = "us.hebi.services.signin";
    private static final String LOGIN_PAGE = "<!doctype html><meta name=viewport content=\"width=device-width\">"
            + "<h1>Sign in</h1><p><a href=\"/continue\">Continue</a></p>";

}
