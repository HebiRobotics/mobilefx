package us.hebi.mobile.browser.android;

import android.app.Activity;
import android.os.Bundle;

/**
 * Receives the redirect to the callback scheme at the end of a sign-in in a Custom Tab, which is used if the browser
 * has no Auth Tab. The activity shows nothing. It passes the URL to DalvikBrowser and finishes, and DalvikBrowser
 * brings the activity of the app back if a sign-in is waiting for that scheme.
 * <p>
 * The build adds the intent filter for the scheme in -Dmobile.browser.callbackScheme.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public final class RedirectActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DalvikBrowser.onRedirect(this, getIntent().getData());
        finish();
    }

}
