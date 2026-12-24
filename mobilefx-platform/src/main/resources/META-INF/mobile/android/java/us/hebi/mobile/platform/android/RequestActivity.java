package us.hebi.mobile.platform.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

/**
 * Asks for what Android answers only to the asking activity, since the app's activities are not
 * ours: runtime permissions on behalf of the image, and an intent that runs for a result on
 * behalf of a module's Android classes. It shows nothing itself. The manifest of the generated
 * library declares it with a translucent theme, so the system's dialog or the other activity
 * appears over whatever the app shows. One instance serves one request of MobileHost.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class RequestActivity extends Activity {

    static final String PERMISSIONS = "us.hebi.mobile.permissions";
    static final String RATIONALES = "us.hebi.mobile.rationales";
    static final String INTENT = "us.hebi.mobile.intent";
    static final String REQUEST = "us.hebi.mobile.request";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // A recreated instance, after a rotation for example, still gets the answer to the first instance's question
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
        boolean[] rationales = getIntent().getBooleanArrayExtra(RATIONALES);
        for (int i = 0; i < grantResults.length; i++) {
            granted &= grantResults[i] == PackageManager.PERMISSION_GRANTED;
            // A first denial brings the rationale, and a dismissed question leaves it as it was
            if (grantResults[i] != PackageManager.PERMISSION_GRANTED && rationales != null && i < rationales.length
                    && rationales[i] && !shouldShowRequestPermissionRationale(permissions[i])) {
                MobileHost.rememberBlocked(permissions[i]);
            }
        }
        MobileHost.deliverPermissionResult(getIntent().getLongExtra(REQUEST, 0), granted);
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        MobileHost.deliverActivityResult(getIntent().getLongExtra(REQUEST, 0), resultCode, data);
        finish();
    }

    // A new intent for a singleTask activity below finishes this one without an answer. After an answer
    // nobody waits for the request anymore
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!isFinishing()) {
            return;
        }
        long request = getIntent().getLongExtra(REQUEST, 0);
        if (getIntent().hasExtra(PERMISSIONS)) {
            MobileHost.deliverPermissionResult(request, false);
        } else {
            MobileHost.deliverActivityResult(request, RESULT_CANCELED, null);
        }
    }

}
