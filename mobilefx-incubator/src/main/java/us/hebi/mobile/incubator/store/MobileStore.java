package us.hebi.mobile.incubator.store;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.internal.PendingRequests;

import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Shows the review prompt of the system and opens the store page of the app. iOS and Android don't tell the app whether
 * the prompt was shown or whether the user wrote a review.
 * <p>
 * On iOS the store page needs the build property mobile.app.appStoreId, which is the number in the App Store URL of the
 * app.
 * <p>
 * This uses SKStoreReviewController on iOS and Play In-App Review on Android.
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public final class MobileStore {

    /**
     * @return whether requestReview can ask the system. Android needs the Play Store. Always true on iOS and false on
     * the desktop.
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Asks the system to show the review prompt over the app, from any thread. The system decides whether it is shown:
     * <ul>
     * <li>Android: only in builds that were installed from Play, and limited by a quota of Play</li>
     * <li>iOS: at most three times a year. Builds that run from Xcode always show it, and TestFlight builds never
     * do.</li>
     * </ul>
     * The future fails with a MobileServiceException:
     * <ul>
     * <li>UNAVAILABLE on the desktop</li>
     * <li>FAILED if the app has no activity or scene in front, or if the review service of Play fails</li>
     * </ul>
     *
     * @return completed on the main thread of the host once the system has handled the request. This does not mean that
     * the prompt was shown or that a review was written.
     */
    public static CompletableFuture<Void> requestReview() {
        CompletableFuture<Void> result = new CompletableFuture<>();
        long request = requests.add(result);
        int asked;
        try {
            asked = requestReview0(request);
        } catch (Throwable t) {
            requests.remove(request);
            throw t;
        }
        if (asked == 0) {
            completeReview(request, new MobileServiceException(MobileServiceException.Reason.UNAVAILABLE, UNAVAILABLE));
        }
        return result;
    }

    /**
     * Opens the store page of the app, from any thread. The call returns immediately, and a page that does not open is
     * logged, same as in MobilePlatform.openUrl.
     * <ul>
     * <li>Android: the page in the Play Store, or the web page if the phone has no Play Store</li>
     * <li>iOS: the review page in the App Store</li>
     * <li>Desktop: the web page of the App Store, if mobile.app.appStoreId is set</li>
     * </ul>
     *
     * @throws IllegalStateException on iOS if mobile.app.appStoreId is missing or not a number
     */
    public static void openStoreListing() {
        if (MobilePlatform.isAndroid()) {
            openStoreListing0();
            return;
        }
        String id = getAppStoreId();
        if (MobilePlatform.isIos()) {
            if (id == null) {
                throw new IllegalStateException(NO_APP_STORE_ID);
            }
            MobilePlatform.openUrl("itms-apps://apps.apple.com/app/id" + id + "?action=write-review");
        } else if (id == null || !MobilePlatform.openUrl("https://apps.apple.com/app/id" + id)) {
            System.getLogger("mobile-store").log(System.Logger.Level.WARNING, id == null ? NO_APP_STORE_ID : "the desktop did not open the store page");
        }
    }

    // null if the id is missing or not a number
    static String getAppStoreId() {
        String id = System.getProperty(APP_STORE_ID, "");
        return DIGITS.matcher(id).matches() ? id : null;
    }

    private static void completeReview(long request, MobileServiceException error) {
        CompletableFuture<Void> result = requests.remove(request);
        if (result == null) {
            return;
        }
        if (error != null) {
            result.completeExceptionally(error);
        } else {
            result.complete(null);
        }
    }

    // Upcall on the main thread of the host, once per requestReview0 that returned 1. The error is null if the request
    // was handled
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onReviewed(IsolateThread thread, long request, CCharPointer error) {
        completeReview(request, error.isNull() ? null : new MobileServiceException(MobileServiceException.Reason.FAILED, CTypeConversion.toJavaString(error)));
    }

    private MobileStore() {
    }

    static final String APP_STORE_ID = "mobile.app.appStoreId";
    static final String UNAVAILABLE = "the review prompt is unavailable";
    private static final String NO_APP_STORE_ID = "the store page is unavailable without an App Store id in -D" + APP_STORE_ID;
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final PendingRequests<Void> requests = new PendingRequests<>();

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Returns 0 if the system was not asked. In that case there is no upcall
    private static int requestReview0(long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    // Android only
    private static void openStoreListing0() {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobile_store.c and ios/mobile_store.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileStore.class)
final class MobileStoreSubstitutions {

    @Substitute
    @CFunction("mobile_store_is_available")
    private static native int isAvailable0();

    @Substitute
    private static int requestReview0(long request) {
        return MobileStoreUpcalls.requestReview(request);
    }

}

// see META-INF/mobile/native/android/mobile_store.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobileStore.class)
final class MobileStoreAndroid {

    @Substitute
    @CFunction("mobile_store_open_listing")
    private static native void openStoreListing0();

}
