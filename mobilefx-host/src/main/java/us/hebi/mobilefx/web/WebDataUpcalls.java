package us.hebi.mobilefx.web;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointers to the upcalls of WebData for the native code. They are in a separate class, so only an image that
 * uses WebData includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({ANDROID.class, IOS.class})
final class WebDataUpcalls {

    static void getCookies(long call, CCharPointer url) {
        getCookies0(call, url, ON_COOKIES.getFunctionPointer());
    }

    static void setCookie(long call, CCharPointer url, CCharPointer setCookie) {
        setCookie0(call, url, setCookie, ON_DATA_DONE.getFunctionPointer());
    }

    static void clearData(long call, int types) {
        clearData0(call, types, ON_DATA_DONE.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobilefx_web.c and ios/mobilefx_web.m
    @CFunction("mobilefx_web_get_cookies")
    private static native void getCookies0(long call, CCharPointer url, CFunctionPointer onCookies);

    @CFunction("mobilefx_web_set_cookie")
    private static native void setCookie0(long call, CCharPointer url, CCharPointer setCookie,
                                          CFunctionPointer onDataDone);

    @CFunction("mobilefx_web_clear_data")
    private static native void clearData0(long call, int types, CFunctionPointer onDataDone);

    private WebDataUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_COOKIES = CEntryPointLiteral.create(
            WebData.class, "onCookies", IsolateThread.class, long.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_DATA_DONE = CEntryPointLiteral.create(
            WebData.class, "onDataDone", IsolateThread.class, long.class, int.class);

}
