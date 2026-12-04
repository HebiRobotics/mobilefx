package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Delivery to the listeners of a service
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public class ListenersTest {

    @Test
    public void executorsRunTheirListeners() {
        Listeners<Consumer<String>> listeners = new Listeners<>();
        List<String> calls = new ArrayList<>();
        List<Runnable> queued = new ArrayList<>();
        listeners.add(value -> calls.add("direct " + value), Runnable::run);
        listeners.add(value -> calls.add("queued " + value), queued::add);
        listeners.deliver(listener -> listener.accept("a"));
        assertEquals(List.of("direct a"), calls);
        assertEquals(1, queued.size());
        queued.get(0).run();
        assertEquals(List.of("direct a", "queued a"), calls);
    }

    @Test
    public void removeTakesTheFirstEqualOne() {
        Listeners<Runnable> listeners = new Listeners<>();
        List<String> calls = new ArrayList<>();
        Runnable listener = () -> calls.add("listener");
        listeners.add(listener, Runnable::run);
        listeners.add(listener, Runnable::run);
        listeners.remove(listener);
        listeners.deliver(Runnable::run);
        assertEquals(List.of("listener"), calls);
        listeners.remove(listener);
        assertTrue(listeners.isEmpty());
    }

    @Test
    public void aNullExecutorIsRefused() {
        Listeners<Runnable> listeners = new Listeners<>();
        assertThrows(NullPointerException.class, () -> listeners.add(() -> {
        }, null));
        assertTrue(listeners.isEmpty());
    }

    @Test
    public void aThrowingListenerDoesNotStopTheOthers() {
        Listeners<Runnable> listeners = new Listeners<>();
        List<String> calls = new ArrayList<>();
        listeners.add(() -> {
            throw new IllegalStateException("expected by the test");
        }, Runnable::run);
        listeners.add(() -> {
            throw new IllegalStateException("never runs");
        }, call -> {
            throw new IllegalStateException("expected by the test, the executor refuses");
        });
        listeners.add(() -> calls.add("last"), Runnable::run);
        listeners.deliver(Runnable::run);
        assertEquals(List.of("last"), calls);
    }

}
