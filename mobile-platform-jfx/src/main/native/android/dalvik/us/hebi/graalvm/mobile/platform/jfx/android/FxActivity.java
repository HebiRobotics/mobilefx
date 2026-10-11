package us.hebi.graalvm.mobile.platform.jfx.android;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.Window;
import us.hebi.graalvm.mobile.platform.android.MobileHost;

/**
 * Hosts a JavaFX application of a native-image built library: one SurfaceView that glass renders
 * into and that forwards its touches. An app declares it in its manifest with the meta-data
 * {@value #APPLICATION} for the Application subclass and needs no code of its own. The library is
 * the one MobileHost finds, unless the activity names another in {@value #LIBRARY}.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class FxActivity extends Activity implements SurfaceHolder.Callback2 {

    public static final String LIBRARY = MobileHost.LIBRARY;
    public static final String APPLICATION = "us.hebi.graalvm.mobile.jfx.application";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle metaData;
        try {
            metaData = getPackageManager().getActivityInfo(getComponentName(), PackageManager.GET_META_DATA).metaData;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
        String library = metaData == null ? null : metaData.getString(LIBRARY);
        application = metaData == null ? null : metaData.getString(APPLICATION);
        if (application == null) {
            throw new IllegalStateException("The activity needs the meta-data " + APPLICATION + " in the manifest");
        }
        if (library == null) {
            MobileHost.start(this);
        } else {
            MobileHost.start(this, library);
        }

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFormat(PixelFormat.RGBA_8888);
        density = getResources().getDisplayMetrics().density;
        SurfaceView view = new SurfaceView(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                sendTouch(event);
                return true;
            }
        };
        view.getHolder().addCallback(this);
        setContentView(view);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        nativeSetSurface(holder.getSurface(), density);
        if (!launched) {
            launched = true;
            // No lambda, android.jar has no LambdaMetafactory for javac to compile one against
            new Thread("fx-launch") {
                @Override
                public void run() {
                    nativeLaunch(application);
                }
            }.start();
        }
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        nativeSetSurface(holder.getSurface(), density);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        nativeSetSurface(null, density);
    }

    @Override
    public void surfaceRedrawNeeded(SurfaceHolder holder) {
        nativeRedraw();
    }

    // Logical coordinates in whole dp
    private void sendTouch(MotionEvent event) {
        int actionCode = event.getActionMasked();
        int count = event.getPointerCount();
        int[] actions = new int[count];
        int[] ids = new int[count];
        int[] xs = new int[count];
        int[] ys = new int[count];
        for (int i = 0; i < count; i++) {
            boolean pointerAction = actionCode == MotionEvent.ACTION_POINTER_DOWN || actionCode == MotionEvent.ACTION_POINTER_UP;
            actions[i] = !pointerAction || event.getActionIndex() == i ? actionCode : -1;
            ids[i] = event.getPointerId(i);
            xs[i] = (int) (event.getX(i) / density);
            ys[i] = (int) (event.getY(i) / density);
        }
        nativeTouch(count, actions, ids, xs, ys);
    }

    // Blocks for the lifetime of the application
    private static native void nativeLaunch(String applicationClass);

    private static native void nativeSetSurface(Surface surface, float density);

    private static native void nativeRedraw();

    private static native void nativeTouch(int count, int[] actions, int[] ids, int[] xs, int[] ys);

    private static boolean launched;
    private String application;
    private float density;

}
