package us.hebi.mobile.store.android;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.play.core.review.ReviewInfo;
import com.google.android.play.core.review.ReviewManager;
import com.google.android.play.core.review.ReviewManagerFactory;
import us.hebi.mobile.platform.android.MobileHost;

/**
 * The review prompt of MobileStore, Play In-App Review, called by the image through JNI (mobile_store.c). Only an
 * app that asks for reviews has this class and the Play library, which the module's metadata adds with it.
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public final class DalvikStoreReview {

    // Answers with nativeReviewed on the main thread, once. Play's tasks complete on it as well
    static void requestReview(final long request) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                Activity activity = MobileHost.getCurrentActivity();
                if (activity == null) {
                    nativeReviewed(request, NO_ACTIVITY);
                    return;
                }
                final ReviewManager manager = ReviewManagerFactory.create(activity.getApplicationContext());
                manager.requestReviewFlow().addOnCompleteListener(new OnCompleteListener<ReviewInfo>() {
                    @Override
                    public void onComplete(Task<ReviewInfo> info) {
                        if (!info.isSuccessful()) {
                            nativeReviewed(request, "the review prompt is unavailable: " + info.getException());
                            return;
                        }
                        Activity current = MobileHost.getCurrentActivity();
                        if (current == null) {
                            nativeReviewed(request, NO_ACTIVITY);
                            return;
                        }
                        manager.launchReviewFlow(current, info.getResult()).addOnCompleteListener(new OnCompleteListener<Void>() {
                            @Override
                            public void onComplete(Task<Void> flow) {
                                nativeReviewed(request, flow.isSuccessful() ? null : "the review prompt failed: " + flow.getException());
                            }
                        });
                    }
                });
            }
        });
    }

    private static native void nativeReviewed(long request, String error);

    private DalvikStoreReview() {
    }

    private static final String NO_ACTIVITY = "the review prompt is unavailable, the app has no activity in front";

}
