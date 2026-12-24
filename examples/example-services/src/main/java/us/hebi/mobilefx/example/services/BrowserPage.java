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
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Shows the calls of {@code MobileBrowser}. It opens a page, opens a page with all options changed, or closes the page
 * after 5 s.
 * <p>
 * The sign-in uses a server inside the app on 127.0.0.1. The Continue link on its /login page redirects to the callback
 * scheme. The sign-in can also be canceled after 5 s. The label shows how the sign-in ended (the redirect, closed,
 * canceled, or an error) and how often the browser was closed.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
class BrowserPage extends VBox {

    BrowserPage() {
        super(24);
        Button open = new Button("Open");
        open.setOnAction(event -> MobileBrowser.open("https://example.com"));
        Button options = new Button("Options");
        options.setOnAction(event -> MobileBrowser.open("https://example.com", MobileBrowser.Options.DEFAULT
                .withToolbarColor(0xFF1E3A5F)
                .withControlsColor(0xFFE96E38)
                .withShowTitle(true)
                .withBarCollapsing(false)
                .withDismissButton(MobileBrowser.Options.DismissButton.CLOSE)
                .withShowShareButton(false)));
        Button closing = new Button("Close in 5 s");
        closing.setOnAction(event -> {
            MobileBrowser.open("https://example.com");
            CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(MobileBrowser::close);
        });
        Button signIn = new Button("Sign in");
        signIn.setOnAction(event -> signIn());
        Button cancelling = new Button("Cancel sign-in in 5 s");
        cancelling.setOnAction(event -> {
            CompletableFuture<String> result = signIn();
            if (result != null) {
                CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(() -> result.cancel(true));
            }
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, open, options, closing, signIn, cancelling), said);
        sceneProperty().addListener((property, old, scene) -> {
            MobileBrowser.setOnClosed(scene == null ? null : () -> showResult("browser closed " + ++closes), Platform::runLater);
            if (scene == null && server != null) {
                server.stop(0);
                server = null;
            }
        });
    }

    // signs in on the server inside the app. Returns null if the server could not be started.
    private CompletableFuture<String> signIn() {
        try {
            startServer();
        } catch (IOException e) {
            showResult("server failed " + e);
            return null;
        }
        String login = "http://127.0.0.1:" + server.getAddress().getPort() + "/login";
        CompletableFuture<String> result = MobileBrowser.authenticate(login, CALLBACK_SCHEME);
        result.whenComplete((redirect, error) -> Platform.runLater(() -> showResult(result.isCancelled() ? "canceled"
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

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private HttpServer server;
    private int closes;

    // same as -Dmobile.browser.callbackScheme in the pom, which is for Android browsers without an Auth Tab
    private static final String CALLBACK_SCHEME = "us.hebi.services.signin";
    private static final String LOGIN_PAGE = "<!doctype html><meta name=viewport content=\"width=device-width\">"
            + "<h1>Sign in</h1><p><a href=\"/continue\">Continue</a></p>";

}
