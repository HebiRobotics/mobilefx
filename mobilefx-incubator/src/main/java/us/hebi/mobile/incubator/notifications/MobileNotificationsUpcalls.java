package us.hebi.mobile.incubator.notifications;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of MobileNotifications for the native code. They are in a separate class, so only an
 * image that uses notifications includes them.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileNotificationsUpcalls {

    static void schedule(long request, CCharPointer record) {
        schedule0(request, record, ON_SCHEDULED.getFunctionPointer());
    }

    static void requestPending(long request) {
        pending0(request, ON_PENDING.getFunctionPointer());
    }

    static void listenForTaps() {
        listenForTaps0(ON_TAP.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_notifications.c and ios/mobile_notifications.m
    @CFunction("mobile_notifications_schedule")
    private static native void schedule0(long request, CCharPointer record, CFunctionPointer onScheduled);

    @CFunction("mobile_notifications_pending")
    private static native void pending0(long request, CFunctionPointer onPending);

    @CFunction("mobile_notifications_listen_for_taps")
    private static native void listenForTaps0(CFunctionPointer onTap);

    private MobileNotificationsUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_SCHEDULED = CEntryPointLiteral.create(
            MobileNotifications.class, "onScheduled", IsolateThread.class, long.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_PENDING = CEntryPointLiteral.create(
            MobileNotifications.class, "onPending", IsolateThread.class, long.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_TAP = CEntryPointLiteral.create(
            MobileNotifications.class, "onTap", IsolateThread.class, CCharPointer.class, CCharPointer.class);

}
