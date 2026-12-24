package us.hebi.mobile.platform.internal;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * The listeners for a callback of a service. Each one runs on the executor that it was added with.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class Listeners<T> {

    /**
     * @param executor runs the listener. Runnable::run calls it on the delivering thread.
     */
    public void add(T listener, Executor executor) {
        registrations.add(new Registration<>(Objects.requireNonNull(listener, "listener"), Objects.requireNonNull(executor, "executor")));
    }

    /** Removes the first listener that equals the given one */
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
     * Calls each listener on its executor. An exception of a listener is logged, since the natives deliver on threads
     * of the host that have no Java frame below to catch it. This only covers direct calls and the handover to the
     * executor. Later exceptions are left to the executor.
     */
    public void deliver(Consumer<? super T> call) {
        for (Registration<T> registration : registrations) {
            try {
                registration.executor.execute(() -> call.accept(registration.listener));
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
        final Executor executor;

    }

    private final List<Registration<T>> registrations = new CopyOnWriteArrayList<>();

}
