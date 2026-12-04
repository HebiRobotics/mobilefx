package us.hebi.mobile.browser.android;

import android.app.Activity;
import android.os.Bundle;

/**
 * Receives the redirect to the app's callback scheme that ends a sign-in in a plain Custom Tab, where
 * the browser has no Auth Tab. It shows nothing. It passes the address to DalvikBrowser and finishes.
 * DalvikBrowser brings the app's activity back over the tab when a sign-in waits for that scheme. The
 * build adds its intent filter for -Dmobile.browser.callbackScheme.
 *
 * @author Florian Enner
 * @since 22 Nov 2026
 */
public final class RedirectActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DalvikBrowser.redirected(this, getIntent().getData());
        finish();
    }

}
