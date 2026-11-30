package us.hebi.mobile.pictures;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointer to MobilePictures.onPicture for mobile_pictures_take_picture, so only an image that takes pictures has it
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobilePicturesUpcalls {

    static int takePicture(CCharPointer path, long request) {
        return takePicture0(path, request, ON_PICTURE.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_pictures.c and ios/mobile_pictures.m
    @CFunction("mobile_pictures_take_picture")
    private static native int takePicture0(CCharPointer path, long request, CFunctionPointer onPicture);

    private MobilePicturesUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_PICTURE = CEntryPointLiteral.create(
            MobilePictures.class, "onPicture", IsolateThread.class, long.class, CCharPointer.class);

}
