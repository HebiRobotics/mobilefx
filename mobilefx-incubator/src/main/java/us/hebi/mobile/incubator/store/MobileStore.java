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
 * The app in its store: the system's review prompt (SKStoreReviewController on iOS, Play In-App
 * Review on Android) and the app's store page. Neither system tells the app whether
 * the prompt showed or whether the user wrote a review. On iOS the App Store id of the app comes from the
 * build property mobile.app.appStoreId, the number in the app's App Store URL.
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public final class MobileStore {

    /**
     * @return whether requestReview can ask the system: with the Play Store installed on Android,
     * always on iOS, and never on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Asks the system to show its review prompt over the app, from any thread. The system decides
     * whether the prompt shows: iOS at most three times a year, and Play by its own quota. On
     * Android it shows only in a build installed from Play. On iOS it always shows in a build run
     * from Xcode, and never in TestFlight.
     *
     * @return completed on the host's main thread once the system handled the request. Completion does
     * not mean that the prompt showed or a review was written, since both systems hide that. Fails with a
     * MobileServiceException of reason UNAVAILABLE at once on the desktop, and of reason FAILED when
     * the app has no activity or scene in front or Play's review service fails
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
     * Asks the system to open the app's store page, from any thread, and returns at once: the Play
     * Store's on Android, its web page when the phone has no Play Store, and the App Store's review page
     * on iOS. On the desktop the browser shows the App Store's page when mobile.app.appStoreId is set.
     * A page that does not open is logged, as in MobilePlatform.openUrl.
     *
     * @throws IllegalStateException on iOS without a numeric mobile.app.appStoreId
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

    // Upcall on the host's main thread, once per requestReview0 that returned 1. A null error means the request was
    // handled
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

    // 0 when the system is not asked. In that case reviewed is not called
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
