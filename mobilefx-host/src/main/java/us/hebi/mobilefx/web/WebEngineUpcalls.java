package us.hebi.mobilefx.web;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.StackValue;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.VoidPointer;
import org.graalvm.nativeimage.c.type.WordPointer;

/**
 * Function pointers to the upcalls of WebEngine for mobilefx_web_create. They are in a separate class, so only an image
 * that creates a web view includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({ANDROID.class, IOS.class})
final class WebEngineUpcalls {

    static int create(ObjectHandle handle) {
        // in the same order as the upcalls in WebEngine and EngineUpcalls in the native code
        WordPointer table = StackValue.get(20, WordPointer.class);
        table.write(0, LOAD_STARTED.getFunctionPointer());
        table.write(1, PROGRESS.getFunctionPointer());
        table.write(2, LOAD_FINISHED.getFunctionPointer());
        table.write(3, LOAD_FAILED.getFunctionPointer());
        table.write(4, TITLE.getFunctionPointer());
        table.write(5, LOCATION.getFunctionPointer());
        table.write(6, SCRIPT_RESULT.getFunctionPointer());
        table.write(7, FUNCTION_CALL.getFunctionPointer());
        table.write(8, BACK_FORWARD.getFunctionPointer());
        table.write(9, DIALOG.getFunctionPointer());
        table.write(10, NAVIGATION.getFunctionPointer());
        table.write(11, PERMISSION.getFunctionPointer());
        table.write(12, HTTP_AUTH.getFunctionPointer());
        table.write(13, HTTP_ERROR.getFunctionPointer());
        table.write(14, PROCESS_GONE.getFunctionPointer());
        table.write(15, DOWNLOAD.getFunctionPointer());
        table.write(16, CONSOLE.getFunctionPointer());
        table.write(17, SCROLL.getFunctionPointer());
        table.write(18, ASSET.getFunctionPointer());
        table.write(19, UNREGISTER.getFunctionPointer());
        return create0(handle, table);
    }

    // see META-INF/mobile/native/android/mobilefx_web.c and ios/mobilefx_web.m
    @CFunction("mobilefx_web_create")
    private static native int create0(ObjectHandle handle, WordPointer upcalls);

    private WebEngineUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> LOAD_STARTED = CEntryPointLiteral.create(
            WebEngine.class, "onLoadStarted", IsolateThread.class, ObjectHandle.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> PROGRESS = CEntryPointLiteral.create(
            WebEngine.class, "onProgress", IsolateThread.class, ObjectHandle.class, double.class);
    private static final CEntryPointLiteral<CFunctionPointer> LOAD_FINISHED = CEntryPointLiteral.create(
            WebEngine.class, "onLoadFinished", IsolateThread.class, ObjectHandle.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> LOAD_FAILED = CEntryPointLiteral.create(
            WebEngine.class, "onLoadFailed", IsolateThread.class, ObjectHandle.class, int.class, CCharPointer.class,
            CCharPointer.class, int.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> TITLE = CEntryPointLiteral.create(
            WebEngine.class, "onTitle", IsolateThread.class, ObjectHandle.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> LOCATION = CEntryPointLiteral.create(
            WebEngine.class, "onLocation", IsolateThread.class, ObjectHandle.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> SCRIPT_RESULT = CEntryPointLiteral.create(
            WebEngine.class, "onScriptResult", IsolateThread.class, ObjectHandle.class, long.class, CCharPointer.class,
            CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> FUNCTION_CALL = CEntryPointLiteral.create(
            WebEngine.class, "onFunctionCall", IsolateThread.class, ObjectHandle.class, long.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> BACK_FORWARD = CEntryPointLiteral.create(
            WebEngine.class, "onBackForward", IsolateThread.class, ObjectHandle.class, int.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> DIALOG = CEntryPointLiteral.create(
            WebEngine.class, "onDialog", IsolateThread.class, ObjectHandle.class, long.class, int.class,
            CCharPointer.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> NAVIGATION = CEntryPointLiteral.create(
            WebEngine.class, "onNavigation", IsolateThread.class, ObjectHandle.class, long.class, CCharPointer.class,
            int.class);
    private static final CEntryPointLiteral<CFunctionPointer> PERMISSION = CEntryPointLiteral.create(
            WebEngine.class, "onPermission", IsolateThread.class, ObjectHandle.class, long.class, CCharPointer.class,
            int.class);
    private static final CEntryPointLiteral<CFunctionPointer> HTTP_AUTH = CEntryPointLiteral.create(
            WebEngine.class, "onHttpAuth", IsolateThread.class, ObjectHandle.class, long.class, CCharPointer.class,
            CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> HTTP_ERROR = CEntryPointLiteral.create(
            WebEngine.class, "onHttpError", IsolateThread.class, ObjectHandle.class, CCharPointer.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> PROCESS_GONE = CEntryPointLiteral.create(
            WebEngine.class, "onProcessGone", IsolateThread.class, ObjectHandle.class);
    private static final CEntryPointLiteral<CFunctionPointer> DOWNLOAD = CEntryPointLiteral.create(
            WebEngine.class, "onDownload", IsolateThread.class, ObjectHandle.class, CCharPointer.class,
            CCharPointer.class, CCharPointer.class, long.class);
    private static final CEntryPointLiteral<CFunctionPointer> CONSOLE = CEntryPointLiteral.create(
            WebEngine.class, "onConsole", IsolateThread.class, ObjectHandle.class, int.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> SCROLL = CEntryPointLiteral.create(
            WebEngine.class, "onScroll", IsolateThread.class, ObjectHandle.class, double.class, double.class);
    private static final CEntryPointLiteral<CFunctionPointer> ASSET = CEntryPointLiteral.create(
            WebEngine.class, "onAsset", IsolateThread.class, ObjectHandle.class, CCharPointer.class, VoidPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> UNREGISTER = CEntryPointLiteral.create(
            WebEngine.class, "onUnregister", IsolateThread.class, ObjectHandle.class);

}
