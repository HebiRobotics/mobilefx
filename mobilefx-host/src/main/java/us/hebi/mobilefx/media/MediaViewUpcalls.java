package us.hebi.mobilefx.media;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;

/**
 * Function pointers to MediaView's upcalls for mobilefx_media_view_create, so only an image that creates a view has
 * them
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({ANDROID.class, IOS.class})
final class MediaViewUpcalls {

    static int create(ObjectHandle handle) {
        return create0(handle, ON_FULLSCREEN.getFunctionPointer(), ON_UNREGISTER.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobilefx_media.c and ios/mobilefx_media.m
    @CFunction("mobilefx_media_view_create")
    private static native int create0(ObjectHandle handle, CFunctionPointer onFullscreen,
            CFunctionPointer onUnregister);

    private MediaViewUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_FULLSCREEN = CEntryPointLiteral.create(
            MediaView.class, "onFullscreen", IsolateThread.class, ObjectHandle.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_UNREGISTER = CEntryPointLiteral.create(
            MediaView.class, "onUnregister", IsolateThread.class, ObjectHandle.class);

}
