package us.hebi.mobile.store.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Log;
import us.hebi.mobile.platform.android.MobileHost;

/**
 * The Android API calls of MobileStore that work without a Play library, called by the image through JNI
 * (mobile_store.c). They open the page of the app in the Play Store. The review prompt is in DalvikStoreReview.
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public final class DalvikStore {

    // Android 11 and later need the <queries> entry in the store.xml of the module to see the Play Store. A disabled
    // Play Store does not count, because a review request would fail
    static boolean isAvailable(Context context) {
        try {
            return context.getPackageManager().getApplicationInfo(PLAY_STORE, 0).enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    // Opens the page in the Play Store, or the web page if there is no Play Store, from any thread. The intent sets the
    // package, since another store app could otherwise open market://
    static void openListing(Context context) {
        String id = context.getPackageName();
        if (!open(context, new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + id)).setPackage(PLAY_STORE))) {
            if (!open(context, new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + id)))) {
                Log.e(TAG, "no app opens the store page of " + id);
            }
        }
    }

    private static boolean open(Context context, Intent view) {
        Activity activity = MobileHost.getCurrentActivity();
        try {
            if (activity != null) {
                activity.startActivity(view);
            } else {
                context.startActivity(view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    private DalvikStore() {
    }

    private static final String PLAY_STORE = "com.android.vending";
    private static final String TAG = "mobile-store";

}
