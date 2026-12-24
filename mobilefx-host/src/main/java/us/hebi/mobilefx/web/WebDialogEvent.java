package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;
import us.hebi.mobilefx.host.internal.FxThread;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * The page opened an alert, confirm, or prompt. The page waits until the app answers with confirm() or cancel(), now or
 * later.
 * <p>
 * Similar to the JavaScript panels of WKUIDelegate on iOS and to onJsAlert, onJsConfirm, and onJsPrompt of
 * WebChromeClient on Android.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebDialogEvent extends Event {

    /** The supertype of all web dialog events */
    public static final EventType<WebDialogEvent> ANY = new EventType<>(Event.ANY, "WEB_DIALOG");

    /** The page called alert. Both answers close it. */
    public static final EventType<WebDialogEvent> ALERT = new EventType<>(ANY, "ALERT");

    /** The page called confirm, which returns true for confirm() */
    public static final EventType<WebDialogEvent> CONFIRM = new EventType<>(ANY, "CONFIRM");

    /** The page called prompt, which returns the confirmed text and null for cancel() */
    public static final EventType<WebDialogEvent> PROMPT = new EventType<>(ANY, "PROMPT");

    // the answer gets ok and the text, which is only set for a prompt. Copies of the event share it
    WebDialogEvent(Object source, EventType<WebDialogEvent> type, String message, String defaultValue, BiConsumer<Boolean, String> answer) {
        super(source, null, type);
        this.message = message;
        this.defaultValue = defaultValue;
        this.answer = answer;
    }

    public String getMessage() {
        return message;
    }

    /** The default text of a prompt, null for none and for an alert or confirm */
    public String getDefaultValue() {
        return defaultValue;
    }

    /** Answers with OK. A prompt returns the default text. Only the first answer counts. FX thread only. */
    public void confirm() {
        confirm(defaultValue);
    }

    /**
     * Answers with OK. A prompt returns the text, null for empty, and an alert or confirm ignores it. Only the first
     * answer counts. FX thread only.
     */
    public void confirm(String text) {
        answer(true, getEventType() == PROMPT ? Objects.requireNonNullElse(text, "") : null);
    }

    /** Cancels the dialog. Only the first answer counts. FX thread only. */
    public void cancel() {
        answer(false, null);
    }

    private void answer(boolean ok, String text) {
        FxThread.checkThread();
        if (answered.compareAndSet(false, true)) {
            answer.accept(ok, text);
        }
    }

    @Override
    public String toString() {
        return String.format("WebDialogEvent [source = %s, eventType = %s, message = %s, defaultValue = %s]",
                getSource(), getEventType(), getMessage(), getDefaultValue());
    }

    private final String message;
    private final String defaultValue;
    private final transient BiConsumer<Boolean, String> answer;
    private final AtomicBoolean answered = new AtomicBoolean();

}
