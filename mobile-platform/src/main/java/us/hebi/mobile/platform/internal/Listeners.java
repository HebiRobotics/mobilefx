package us.hebi.mobile.platform.internal;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Listeners of a service's callbacks, each run by its own executor or on the thread that delivers
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class Listeners<T> {

    /**
     * @param executor runs the listener, null runs it on the delivering thread
     */
    public void add(T listener, Executor executor) {
        registrations.add(new Registration<>(Objects.requireNonNull(listener, "listener"), executor));
    }

    /** Removes the first one that equals the listener */
    public void remove(T listener) {
        for (Registration<T> registration : registrations) {
            if (registration.listener.equals(listener)) {
                registrations.remove(registration);
                return;
            }
        }
    }

    public boolean isEmpty() {
        return registrations.isEmpty();
    }

    /**
     * Hands each listener to the call through its executor. What one throws is logged, as the
     * natives deliver on the host's threads, which have no Java frame below to catch it. Only the
     * direct calls and the hand-over are caught, what a listener throws on its executor is the
     * executor's to handle
     */
    public void deliver(Consumer<? super T> call) {
        for (Registration<T> registration : registrations) {
            try {
                if (registration.executor == null) {
                    call.accept(registration.listener);
                } else {
                    registration.executor.execute(() -> call.accept(registration.listener));
                }
            } catch (Throwable t) {
                System.getLogger("mobile-platform").log(System.Logger.Level.ERROR, "a listener threw", t);
            }
        }
    }

    private static final class Registration<T> {

        Registration(T listener, Executor executor) {
            this.listener = listener;
            this.executor = executor;
        }

        final T listener;
        final Executor executor; // null runs it directly

    }

    private final List<Registration<T>> registrations = new CopyOnWriteArrayList<>();

}
