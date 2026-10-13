package us.hebi.graalvm.mobile.platform.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * Asks for what Android only answers to the activity that asked, since the app's activities are
 * not ours: runtime permissions on behalf of the image, and an intent that runs for a result on
 * behalf of a module's Android classes. It shows nothing itself: the manifest of the generated
 * library declares it with a translucent theme, so the system's dialog or the other activity
 * appears over whatever the app shows. One instance serves one request of MobileHost.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class RequestActivity extends Activity {

    static final String PERMISSIONS = "us.hebi.graalvm.mobile.permissions";
    static final String INTENT = "us.hebi.graalvm.mobile.intent";
    static final String REQUEST = "us.hebi.graalvm.mobile.request";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // A recreated instance, after a rotation for example, still gets the answer to the first one's question
        if (savedInstanceState != null) {
            return;
        }
        String[] permissions = getIntent().getStringArrayExtra(PERMISSIONS);
        if (permissions != null) {
            requestPermissions(permissions, 0);
            return;
        }
        try {
            startActivityForResult((Intent) getIntent().getParcelableExtra(INTENT), 0);
        } catch (ActivityNotFoundException e) {
            onActivityResult(0, RESULT_CANCELED, null);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        // An interrupted request arrives without results
        boolean granted = grantResults.length > 0;
        for (int result : grantResults) {
            granted &= result == PackageManager.PERMISSION_GRANTED;
        }
        MobileHost.permissionResult(getIntent().getLongExtra(REQUEST, 0), granted);
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        MobileHost.activityResult(getIntent().getLongExtra(REQUEST, 0), resultCode, data);
        finish();
    }

    // A new intent for a singleTask activity below finishes this one without an answer. After an answer
    // nobody waits for the request any more
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!isFinishing()) {
            return;
        }
        long request = getIntent().getLongExtra(REQUEST, 0);
        if (getIntent().hasExtra(PERMISSIONS)) {
            MobileHost.permissionResult(request, false);
        } else {
            MobileHost.activityResult(request, RESULT_CANCELED, null);
        }
    }

}
