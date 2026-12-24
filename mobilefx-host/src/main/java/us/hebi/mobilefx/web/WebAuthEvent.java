package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;
import us.hebi.mobilefx.host.internal.FxThread;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * A server asks for a user and password (HTTP basic or digest). The load waits until the app answers with proceed() or
 * cancel(), now or later.
 * <p>
 * Similar to WebViewClient.onReceivedHttpAuthRequest on Android and to the authentication challenge of
 * WKNavigationDelegate on iOS.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebAuthEvent extends Event {

    /** The supertype of all web auth events */
    public static final EventType<WebAuthEvent> ANY = new EventType<>(Event.ANY, "WEB_AUTH");

    /** The server asks for a login */
    public static final EventType<WebAuthEvent> HTTP_AUTH_REQUEST = new EventType<>(ANY, "HTTP_AUTH_REQUEST");

    // the answer gets the user and password, both null for cancel. Copies of the event share it
    WebAuthEvent(Object source, EventType<WebAuthEvent> type, String host, String realm, BiConsumer<String, String> answer) {
        super(source, null, type);
        this.host = host;
        this.realm = realm;
        this.answer = answer;
    }

    /** The host that asks */
    public String getHost() {
        return host;
    }

    /** The realm sent by the server, null for none */
    public String getRealm() {
        return realm;
    }

    /** Logs in with the user and password, null for empty. Only the first answer counts. FX thread only. */
    public void proceed(String user, String password) {
        answer(Objects.requireNonNullElse(user, ""), Objects.requireNonNullElse(password, ""));
    }

    /** Cancels the login. Only the first answer counts. FX thread only. */
    public void cancel() {
        answer(null, null);
    }

    private void answer(String user, String password) {
        FxThread.checkThread();
        if (answered.compareAndSet(false, true)) {
            answer.accept(user, password);
        }
    }

    @Override
    public String toString() {
        return String.format("WebAuthEvent [source = %s, eventType = %s, host = %s, realm = %s]",
                getSource(), getEventType(), getHost(), getRealm());
    }

    private final String host;
    private final String realm;
    private final transient BiConsumer<String, String> answer;
    private final AtomicBoolean answered = new AtomicBoolean();

}
