package us.hebi.mobile.platform;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Requests through the callbacks of a service, and Android permissions on other platforms
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public class MobilePermissionTest {

    @Test
    public void anAnswerRightAwayCompletesTheRequest() {
        CompletableFuture<PermissionStatus> granted = MobilePermission.of(() -> PermissionStatus.DENIED.ordinal(), request -> 1).request();
        assertTrue(granted.isDone());
        assertEquals(PermissionStatus.GRANTED, granted.join());

        CompletableFuture<PermissionStatus> refused = MobilePermission.of(() -> PermissionStatus.BLOCKED.ordinal(), request -> 0).request();
        assertTrue(refused.isDone());
        assertEquals(PermissionStatus.BLOCKED, refused.join());
    }

    @Test
    public void aLaterAnswerComesThroughTheResultEntryPoint() {
        AtomicLong asked = new AtomicLong();
        MobilePermission permission = MobilePermission.of(() -> PermissionStatus.DENIED.ordinal(), request -> {
            asked.set(request);
            return -1;
        });

        CompletableFuture<PermissionStatus> granted = permission.request();
        assertFalse(granted.isDone());
        MobilePlatform.onPermissionResult(null, asked.get(), 1);
        assertEquals(PermissionStatus.GRANTED, granted.join());
        MobilePlatform.onPermissionResult(null, asked.get(), 0);
        assertEquals(PermissionStatus.GRANTED, granted.join());

        CompletableFuture<PermissionStatus> refused = permission.request();
        MobilePlatform.onPermissionResult(null, asked.get(), 0);
        assertEquals(PermissionStatus.DENIED, refused.join());
    }

    @Test
    public void aRequestThatThrowsIsRemoved() {
        AtomicLong asked = new AtomicLong();
        MobilePermission permission = MobilePermission.of(() -> PermissionStatus.DENIED.ordinal(), request -> {
            asked.set(request);
            throw new IllegalStateException("no question");
        });
        assertThrows(IllegalStateException.class, permission::request);
        assertNull(MobilePermission.requests.remove(asked.get()));
    }

    @Test
    public void androidPermissionsAreGrantedOffAndroid() {
        MobilePermission camera = MobilePermission.ofAndroid("android.permission.CAMERA");
        assertEquals(PermissionStatus.GRANTED, camera.check());
        CompletableFuture<PermissionStatus> request = camera.request();
        assertTrue(request.isDone());
        assertEquals(PermissionStatus.GRANTED, request.join());
    }

}
