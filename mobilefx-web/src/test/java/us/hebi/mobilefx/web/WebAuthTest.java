package us.hebi.mobilefx.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A server's login request reaches the handler as one event, which is answered once, now or later
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebAuthTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void createEngine() {
        FxTester.runAndWait(() -> {
            view = new WebView(1000);
            engine = view.engine();
        });
    }

    @Test
    public void handlerSeesHostAndRealm() {
        FxTester.runAndWait(() -> {
            var events = new ArrayList<WebAuthEvent>();
            view.setOnHttpAuthRequest(events::add);
            request("example.com", "users");
            assertEquals(WebAuthEvent.HTTP_AUTH_REQUEST, events.get(0).getEventType());
            assertSame(view, events.get(0).getSource());
            assertEquals("example.com", events.get(0).getHost());
            assertEquals("users", events.get(0).getRealm());
            assertNotNull(events.get(0).toString());
            events.get(0).cancel();
        });
    }

    @Test
    public void answersCarryUserAndPassword() {
        FxTester.runAndWait(() -> {
            view.setOnHttpAuthRequest(event -> event.proceed("user", "passwd"));
            assertEquals(List.of("proceed user passwd"), request("example.com", null));
            view.setOnHttpAuthRequest(event -> event.proceed(null, null));
            assertEquals(List.of("proceed  "), request("example.com", null));
            view.setOnHttpAuthRequest(WebAuthEvent::cancel);
            assertEquals(List.of("cancel"), request("example.com", null));
        });
    }

    @Test
    public void answerGivenLater() {
        var events = new ArrayList<WebAuthEvent>();
        var answers = FxTester.runAndWait(() -> {
            view.setOnHttpAuthRequest(events::add);
            return request("example.com", "users");
        });
        FxTester.runAndWait(() -> {
            assertEquals(List.of(), answers);
            events.get(0).proceed("user", "later");
            assertEquals(List.of("proceed user later"), answers);
        });
    }

    @Test
    public void secondAnswerDoesNothing() {
        FxTester.runAndWait(() -> {
            view.setOnHttpAuthRequest(event -> {
                event.cancel();
                event.proceed("user", "passwd");
                ((WebAuthEvent) event.copyFor(view, null)).proceed("user", "passwd");
            });
            assertEquals(List.of("cancel"), request("example.com", null));
        });
    }

    @Test
    public void answersOffTheFxThreadFail() {
        var event = new WebAuthEvent(view, WebAuthEvent.HTTP_AUTH_REQUEST, "example.com", null, (user, password) -> fail());
        assertThrows(IllegalStateException.class, event::cancel);
    }

    @Test
    public void missingHandlerOrClosedEngineCancels() {
        FxTester.runAndWait(() -> {
            assertEquals(List.of("cancel"), request("example.com", null));
            engine.httpAuthRequested(1, "example.com", null);
            var events = new ArrayList<WebAuthEvent>();
            view.setOnHttpAuthRequest(events::add);
            engine.httpAuthRequested(2, "example.com", "users");
            view.close();
            events.get(0).proceed("user", "passwd");
            engine.httpAuthRequested(3, "example.com", "users");
            assertEquals(1, events.size());
        });
    }

    @Test
    public void throwingHandlerCancelsAndReports() {
        FxTester.runAndWait(() -> {
            var thread = Thread.currentThread();
            var previous = thread.getUncaughtExceptionHandler();
            var reported = new ArrayList<Throwable>();
            thread.setUncaughtExceptionHandler((t, e) -> reported.add(e));
            try {
                var failure = new IllegalStateException("handler");
                view.setOnHttpAuthRequest(event -> {
                    throw failure;
                });
                assertEquals(List.of("cancel"), request("example.com", null));
                engine.httpAuthRequested(1, "example.com", null);
                assertEquals(List.of(failure, failure), reported);
            } finally {
                thread.setUncaughtExceptionHandler(previous);
            }
        });
    }

    // the answers as "proceed user password" or "cancel"
    private List<String> request(String host, String realm) {
        var answers = new ArrayList<String>();
        engine.requestHttpAuth(host, realm, (user, password) -> answers.add(user == null ? "cancel" : "proceed " + user + " " + password));
        return answers;
    }

    private WebView view;
    private WebEngine engine;

}
