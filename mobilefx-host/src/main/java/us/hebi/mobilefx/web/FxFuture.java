package us.hebi.mobilefx.web;

import javafx.application.Platform;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * A future that completes on the FX thread. Calling get or join on that thread throws until the future has completed,
 * because the call would wait forever.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
final class FxFuture<T> extends CompletableFuture<T> {

    @Override
    public T get() throws InterruptedException, ExecutionException {
        checkWait();
        return super.get();
    }

    @Override
    public T get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        checkWait();
        return super.get(timeout, unit);
    }

    @Override
    public T join() {
        checkWait();
        return super.join();
    }

    @Override
    public <U> CompletableFuture<U> newIncompleteFuture() {
        return new FxFuture<>();
    }

    private void checkWait() {
        if (!isDone() && Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Waiting on the FX thread, which completes this future");
        }
    }

}
