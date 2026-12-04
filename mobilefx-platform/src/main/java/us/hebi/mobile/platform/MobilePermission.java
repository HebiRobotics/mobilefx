package us.hebi.mobile.platform;

import us.hebi.mobile.platform.internal.PendingRequests;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntSupplier;
import java.util.function.LongToIntFunction;

/**
 * A permission that a service needs, either through its own natives or as Android runtime
 * permissions. The service picks the one for the system it runs on.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class MobilePermission {

    /**
     * Android runtime permissions by manifest name, which the app's manifest has to list as well (a
     * module's META-INF/mobile/android/manifest.xml does that). GRANTED when all are granted, otherwise BLOCKED if
     * any is blocked, else DENIED. GRANTED on iOS and the desktop, which have no runtime permissions
     */
    public static MobilePermission android(String... names) {
        String[] permissions = names.clone();
        return of(() -> {
            if (!MobilePlatform.isAndroid()) {
                return PermissionStatus.GRANTED.ordinal();
            }
            for (String permission : permissions) {
                if (MobilePlatform.checkPermission(permission) != PermissionStatus.GRANTED) {
                    return blockedOrDenied(permissions).ordinal();
                }
            }
            return PermissionStatus.GRANTED.ordinal();
        }, request -> {
            if (!MobilePlatform.isAndroid() || permissions.length == 0) {
                return 1;
            }
            int state = MobilePlatform.requestPermissions(permissions, request); // 0 is later, -1 nobody to ask
            return state == 0 ? -1 : state > 0 ? 1 : 0;
        });
    }

    /**
     * @param check returns the ordinal of PermissionStatus, from any thread
     * @param ask   gets a request id and returns 1 for granted, 0 for not granted (the result is then
     *              check()), or -1 when the answer comes later through
     *              mobile_platform_permission_result(thread, id, granted)
     */
    public static MobilePermission of(IntSupplier check, LongToIntFunction ask) {
        return new MobilePermission(Objects.requireNonNull(check, "check"), Objects.requireNonNull(ask, "ask"));
    }

    /** Whether the app has it now, from any thread */
    public PermissionStatus check() {
        return PermissionStatus.values()[check.getAsInt()];
    }

    /**
     * Asks the user for what is not granted yet, over whatever the app has in front.
     *
     * @return GRANTED, otherwise what check() returns after the question. Already completed without a
     * question, otherwise completed on the thread that answers
     */
    public CompletableFuture<PermissionStatus> request() {
        CompletableFuture<Boolean> granted = new CompletableFuture<>();
        long request = requests.add(granted);
        int state;
        try {
            state = ask.applyAsInt(request);
        } catch (Throwable e) {
            requests.remove(request);
            throw e;
        }
        if (state >= 0) {
            requests.remove(request);
            granted.complete(state > 0);
        }
        return granted.thenApply(yes -> yes ? PermissionStatus.GRANTED : check());
    }

    // BLOCKED if any is blocked, DENIED otherwise, for Android names that are not all granted
    private static PermissionStatus blockedOrDenied(String[] permissions) {
        for (String permission : permissions) {
            if (MobilePlatform.checkPermission(permission) == PermissionStatus.BLOCKED) {
                return PermissionStatus.BLOCKED;
            }
        }
        return PermissionStatus.DENIED;
    }

    private MobilePermission(IntSupplier check, LongToIntFunction ask) {
        this.check = check;
        this.ask = ask;
    }

    private final IntSupplier check;
    private final LongToIntFunction ask;

    // completed by mobile_platform_permission_result
    static final PendingRequests<Boolean> requests = new PendingRequests<>();

}
