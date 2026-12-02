package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public class MobileServiceExceptionTest {

    @Test
    public void carriesReasonMessageAndCause() {
        IOException cause = new IOException("link lost");
        MobileServiceException error = new MobileServiceException(MobileServiceException.Reason.FAILED, "did not work", cause);
        assertEquals(MobileServiceException.Reason.FAILED, error.getReason());
        assertEquals("did not work", error.getMessage());
        assertSame(cause, error.getCause());
        assertNull(new MobileServiceException(MobileServiceException.Reason.DISABLED, "off").getCause());
    }

    @Test
    public void arrivesBehindACompletionException() {
        CompletableFuture<Void> future = new CompletableFuture<>();
        future.completeExceptionally(new MobileServiceException(MobileServiceException.Reason.NOT_PERMITTED, "no"));
        CompletionException error = assertThrows(CompletionException.class, future::join);
        MobileServiceException cause = assertInstanceOf(MobileServiceException.class, error.getCause());
        assertEquals(MobileServiceException.Reason.NOT_PERMITTED, cause.getReason());
    }

}
