package us.hebi.mobile.platform.internal;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Futures for calls that the natives answer later through an id, such as permission requests
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class PendingRequests<T> {

    /**
     * @return a new id that the natives answer with
     */
    public long add(CompletableFuture<T> future) {
        long id = lastId.incrementAndGet();
        futures.put(id, future);
        return id;
    }

    /**
     * @return the future of the id, or null for an unknown id. Every id can only be removed once.
     */
    public CompletableFuture<T> remove(long id) {
        return futures.remove(id);
    }

    private final Map<Long, CompletableFuture<T>> futures = new ConcurrentHashMap<>();
    private final AtomicLong lastId = new AtomicLong();

}
