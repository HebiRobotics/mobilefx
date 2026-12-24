package us.hebi.mobile.browser;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of MobileBrowser for mobile_browser_open and mobile_browser_authenticate. They are
 * in a separate class, so only an image that shows the browser includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileBrowserUpcalls {

    static void open(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
                     int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton) {
        open0(url, hasToolbarColor, toolbarArgb, showTitle, readerMode, barCollapsing, hasControlsColor, controlsArgb,
                dismissButton, showShareButton, ON_CLOSED.getFunctionPointer());
    }

    static int authenticate(CCharPointer url, CCharPointer callbackScheme, long request) {
        return authenticate0(url, callbackScheme, request, ON_AUTHENTICATED.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_browser.c and ios/mobile_browser.m
    @CFunction("mobile_browser_open")
    private static native void open0(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
                                     int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton,
                                     CFunctionPointer onClosed);

    @CFunction("mobile_browser_authenticate")
    private static native int authenticate0(CCharPointer url, CCharPointer callbackScheme, long request,
                                            CFunctionPointer onAuthenticated);

    private MobileBrowserUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_CLOSED = CEntryPointLiteral.create(
            MobileBrowser.class, "onClosed", IsolateThread.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_AUTHENTICATED = CEntryPointLiteral.create(
            MobileBrowser.class, "onAuthenticated", IsolateThread.class, long.class, CCharPointer.class, CCharPointer.class);

}
