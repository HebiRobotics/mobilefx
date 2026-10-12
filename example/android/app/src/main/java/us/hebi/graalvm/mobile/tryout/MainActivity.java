package us.hebi.graalvm.mobile.tryout;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.ScrollView;
import android.widget.TextView;
import us.hebi.graalvm.mobile.platform.android.MobileHost;
import us.hebi.graalvm.mobile.stub.hostlib.android.DalvikHostLibStub;

/**
 * Shows what the Java code in libhello.so reports about itself and the phone.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MobileHost.addStartParam("-Dhello.host=" + getClass().getSimpleName());
        MobileHost.start(this);
        DalvikHostLibStub.start(this);
        String text = NativeHello.hello() + "\nhost threads " + callers();
        Log.i("hello", text);

        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(18);
        view.setPadding(48, 96, 48, 48);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        setContentView(scroll);
    }

    // Four more threads call into the library, the count includes this one
    private static int callers() {
        Thread[] threads = new Thread[4];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(NativeHello::callers);
            threads[i].start();
        }
        try {
            for (Thread thread : threads) {
                thread.join();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return NativeHello.callers();
    }

}
