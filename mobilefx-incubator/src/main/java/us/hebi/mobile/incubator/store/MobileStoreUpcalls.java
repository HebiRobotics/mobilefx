package us.hebi.mobile.incubator.store;

import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPointLiteral;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.function.CFunctionPointer;
import org.graalvm.nativeimage.c.type.CCharPointer;

/**
 * Function pointer to MobileStore.onReviewed for mobile_store_request_review. It is in a separate class, so only an image
 * that asks for reviews includes it.
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
final class MobileStoreUpcalls {

    static int requestReview(long request) {
        return requestReview0(request, ON_REVIEWED.getFunctionPointer());
    }

    // see META-INF/mobile/native/android/mobile_store.c and ios/mobile_store.m
    @CFunction("mobile_store_request_review")
    private static native int requestReview0(long request, CFunctionPointer onReviewed);

    private MobileStoreUpcalls() {
    }

    private static final CEntryPointLiteral<CFunctionPointer> ON_REVIEWED = CEntryPointLiteral.create(
            MobileStore.class, "onReviewed", IsolateThread.class, long.class, CCharPointer.class);

}
