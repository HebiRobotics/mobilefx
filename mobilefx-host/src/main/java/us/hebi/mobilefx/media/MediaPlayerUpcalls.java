package us.hebi.mobilefx.media;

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
import org.graalvm.nativeimage.c.type.WordPointer;

/**
 * Function pointers to the upcalls of MediaPlayer for mobilefx_media_player_create. They are in a separate class, so
 * only an image that creates a player includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({ANDROID.class, IOS.class})
final class MediaPlayerUpcalls {

    // The order of PlayerUpcalls in the natives: ready, video size, state, time, buffer, end, error, unregister
    static int create(ObjectHandle handle, CCharPointer url, CCharPointer headers) {
        WordPointer table = StackValue.get(8, WordPointer.class);
        table.write(0, ON_READY.getFunctionPointer());
        table.write(1, ON_VIDEO_SIZE.getFunctionPointer());
        table.write(2, ON_STATE.getFunctionPointer());
        table.write(3, ON_TIME.getFunctionPointer());
        table.write(4, ON_BUFFER.getFunctionPointer());
        table.write(5, ON_END.getFunctionPointer());
        table.write(6, ON_ERROR.getFunctionPointer());
        table.write(7, ON_UNREGISTER.getFunctionPointer());
        return create0(handle, url, headers, table);
    }

    // see META-INF/mobile/native/android/mobilefx_media.c and ios/mobilefx_media.m
    @CFunction("mobilefx_media_player_create")
    private static native int create0(ObjectHandle handle, CCharPointer url, CCharPointer headers, WordPointer upcalls);

    private MediaPlayerUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_READY = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerReady", IsolateThread.class, ObjectHandle.class, long.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_VIDEO_SIZE = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerVideoSize", IsolateThread.class, ObjectHandle.class, int.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_STATE = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerState", IsolateThread.class, ObjectHandle.class, int.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_TIME = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerTime", IsolateThread.class, ObjectHandle.class, long.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_BUFFER = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerBuffer", IsolateThread.class, ObjectHandle.class, long.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_END = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerEnd", IsolateThread.class, ObjectHandle.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_ERROR = CEntryPointLiteral.create(
            MediaPlayer.class, "onPlayerError", IsolateThread.class, ObjectHandle.class, int.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_UNREGISTER = CEntryPointLiteral.create(
            MediaPlayer.class, "onUnregister", IsolateThread.class, ObjectHandle.class);

}
