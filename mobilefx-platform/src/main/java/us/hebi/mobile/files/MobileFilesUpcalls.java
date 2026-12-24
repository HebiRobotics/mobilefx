package us.hebi.mobile.files;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CCharPointerPointer;

/**
 * Function pointers to the upcalls of MobileFiles for mobile_files_pick and mobile_files_pick_photos. They are in a
 * separate class, so only an image that picks files includes them.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileFilesUpcalls {

    static int pick(CCharPointer directory, CCharPointerPointer extensions, int count, long request) {
        return pick0(directory, extensions, count, request, ON_PICKED.getFunctionPointer(), ON_PICK_DONE.getFunctionPointer());
    }

    static int pickPhotos(CCharPointer directory, int maxCount, long request) {
        return pickPhotos0(directory, maxCount, request, ON_PICKED.getFunctionPointer(), ON_PICK_DONE.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_files.c and ios/mobile_files.m
    @CFunction("mobile_files_pick")
    private static native int pick0(CCharPointer directory, CCharPointerPointer extensions, int count, long request,
                                    CFunctionPointer onPicked, CFunctionPointer onPickDone);

    @CFunction("mobile_files_pick_photos")
    private static native int pickPhotos0(CCharPointer directory, int maxCount, long request,
                                          CFunctionPointer onPicked, CFunctionPointer onPickDone);

    private MobileFilesUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_PICKED = CEntryPointLiteral.create(
            MobileFiles.class, "onPicked", IsolateThread.class, long.class, CCharPointer.class);
    private static final CEntryPointLiteral<CFunctionPointer> ON_PICK_DONE = CEntryPointLiteral.create(
            MobileFiles.class, "onPickDone", IsolateThread.class, long.class);

}
