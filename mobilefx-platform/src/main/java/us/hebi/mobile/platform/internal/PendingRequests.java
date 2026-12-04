package us.hebi.mobile.platform.internal;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Futures of calls answered later by the natives through an id, as for the permission questions
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class PendingRequests<T> {

    /**
     * @return a fresh id for the natives to answer with
     */
    public long add(CompletableFuture<T> future) {
        long id = lastId.incrementAndGet();
        futures.put(id, future);
        return id;
    }

    /**
     * @return the future of the id, which is then forgotten, or null for an unknown one
     */
    public CompletableFuture<T> remove(long id) {
        return futures.remove(id);
    }

    private final Map<Long, CompletableFuture<T>> futures = new ConcurrentHashMap<>();
    private final AtomicLong lastId = new AtomicLong();

}
