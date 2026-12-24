package us.hebi.mobile.incubator.store;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobileServiceException;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public class MobileStoreTest {

    @Test
    public void desktopHasNoReviewPrompt() {
        assertFalse(MobileStore.isAvailable());
        CompletableFuture<Void> review = MobileStore.requestReview();
        assertTrue(review.isCompletedExceptionally());
        ExecutionException error = assertThrows(ExecutionException.class, review::get);
        MobileServiceException failure = assertInstanceOf(MobileServiceException.class, error.getCause());
        assertEquals(MobileServiceException.Reason.UNAVAILABLE, failure.getReason());
        assertEquals(MobileStore.UNAVAILABLE, error.getCause().getMessage());
    }

    @Test
    public void desktopListingWithoutAnIdOnlyLogs() {
        System.clearProperty(MobileStore.APP_STORE_ID);
        assertDoesNotThrow(MobileStore::openStoreListing);
    }

    @Test
    public void appStoreIdIsNumeric() {
        try {
            System.clearProperty(MobileStore.APP_STORE_ID);
            assertNull(MobileStore.getAppStoreId());
            System.setProperty(MobileStore.APP_STORE_ID, "id123");
            assertNull(MobileStore.getAppStoreId());
            System.setProperty(MobileStore.APP_STORE_ID, "1234567890");
            assertEquals("1234567890", MobileStore.getAppStoreId());
        } finally {
            System.clearProperty(MobileStore.APP_STORE_ID);
        }
    }

}
