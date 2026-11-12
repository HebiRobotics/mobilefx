package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Futures that the natives answer by id
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public class PendingRequestsTest {

    @Test
    public void eachIdAnswersOnce() {
        PendingRequests<Boolean> requests = new PendingRequests<>();
        CompletableFuture<Boolean> first = new CompletableFuture<>();
        CompletableFuture<Boolean> second = new CompletableFuture<>();
        long firstId = requests.add(first);
        long secondId = requests.add(second);
        assertNotEquals(firstId, secondId);
        assertSame(second, requests.remove(secondId));
        assertNull(requests.remove(secondId));
        assertSame(first, requests.remove(firstId));
        assertNull(requests.remove(firstId + secondId + 1));
    }

}
