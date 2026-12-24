package us.hebi.mobile.incubator.notifications;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of MobilePush for the native code. They are in a separate class, so only an image
 * that uses push messages includes them.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobilePushUpcalls {

    static void listen() {
        listen0(ON_TOKEN.getFunctionPointer(), ON_MESSAGE.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_push.c and ios/mobile_push.m
    @CFunction("mobile_push_listen")
    private static native void listen0(CFunctionPointer onToken, CFunctionPointer onMessage);

    private MobilePushUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_TOKEN = CEntryPointLiteral.create(
            MobilePush.class, "onToken", IsolateThread.class, CCharPointer.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_MESSAGE = CEntryPointLiteral.create(
            MobilePush.class, "onMessage", IsolateThread.class, CCharPointer.class, int.class, int.class);

}
