package us.hebi.graalvm.mobile.platform.jfx.android;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import us.hebi.graalvm.mobile.platform.android.MobileHost;

import java.util.Arrays;
import java.util.List;

/**
 * Hosts a JavaFX application of a native-image built library: one SurfaceView that glass renders
 * into and that forwards its touches, and the reports of the window that MobileFxPlatform in the
 * image turns into properties. An app declares it in its manifest with the meta-data
 * {@value #APPLICATION} for the Application subclass and needs no code of its own. The library is
 * the one MobileHost finds, unless the activity names another in {@value #LIBRARY}. With
 * {@value #LAUNCH_SCREEN} set to true it covers the window with the window background of its
 * theme until the application calls MobileFxPlatform.hideLaunchScreen, as the SurfaceView shows
 * black until JavaFX drew its first frame.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class FxActivity extends Activity implements SurfaceHolder.Callback2 {

    public static final String LIBRARY = MobileHost.LIBRARY;
    public static final String APPLICATION = "us.hebi.graalvm.mobile.jfx.application";
    public static final String LAUNCH_SCREEN = "us.hebi.graalvm.mobile.jfx.launchScreen";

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
        if (!covered && metaData.getBoolean(LAUNCH_SCREEN)) {
            cover();
        }
        held = new OrientationEventListener(this) {
            @Override
            public void onOrientationChanged(int degrees) {
                heldDegrees = degrees;
            }
        };

        // Android 16 sends no back key to an app that targets it, and versions before 13 have no callback.
        // In between the callback only counts with enableOnBackInvokedCallback in the manifest
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    nativeBack();
                }
            });
        }

        // A recreated activity goes on with the reports the image asked the first one for
        boolean observing = instance != null && instance.observing;
        instance = this;
        if (observing) {
            observe();
        }
    }

    @Override
    public void onBackPressed() {
        nativeBack();
    }

    // On the decor view, so the background sits where the window has it, behind the system bars too
    private void cover() {
        covered = true;
        TypedArray attributes = getTheme().obtainStyledAttributes(new int[]{android.R.attr.windowBackground});
        final View view = new View(this);
        view.setBackground(attributes.getDrawable(0));
        attributes.recycle();
        ((ViewGroup) getWindow().getDecorView()).addView(view,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cover = view;

        // an application that never calls MobileFxPlatform.hideLaunchScreen
        view.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (cover == view) {
                    Log.w(TAG, "nobody hid the launch screen in " + COVER_TIMEOUT_MILLIS + " ms");
                    uncover();
                }
            }
        }, COVER_TIMEOUT_MILLIS);
    }

    private static void uncover() {
        if (cover != null) {
            ((ViewGroup) cover.getParent()).removeView(cover);
            cover = null;
        }
    }

    // MobileFxPlatform in the image, from its FX thread
    static void hideLaunchScreen() {
        instance.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                uncover();
            }
        });
    }

    // MobileFxPlatform in the image, from its FX thread. A rotation keeps the activity if orientation
    // and screenSize are in its configChanges. Unlocked, the sensor turns the app as the phone is held,
    // which a phone lying flat is not, so that one goes back to portrait if the app was before.
    static void lockLandscape(final boolean locked) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (locked) {
                    activity.portraitBeforeLock = activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
                    activity.heldDegrees = OrientationEventListener.ORIENTATION_UNKNOWN;
                    activity.held.enable();
                    activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                    return;
                }
                activity.held.disable();
                if (activity.portraitBeforeLock && activity.heldDegrees == OrientationEventListener.ORIENTATION_UNKNOWN) {
                    activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                }
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
        });
    }

    // MobileFxPlatform in the image, from its FX thread
    static void keepScreenOn(final boolean on) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (on) {
                    activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } else {
                    activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            }
        });
    }

    // MobileFxPlatform in the image, from its FX thread, when a system back found the app at its root
    static void moveToBack() {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.moveTaskToBack(true);
            }
        });
    }

    // MobileFxPlatform in the image, from its FX thread
    static void observeWindow() {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!activity.observing) {
                    activity.observe();
                }
            }
        });
    }

    private void observe() {
        observing = true;
        content = findViewById(android.R.id.content);

        // a rotation lays the content out again
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                sendSafeArea(false);
            }
        });

        // The keyboard as it starts to move. On the decor view, as its content root consumes the insets
        // before they reach the content view, and without an OnApplyWindowInsetsListener there, which
        // lost the navigation bar's inset on Android 16.
        if (Build.VERSION.SDK_INT >= 30) {
            final View decor = getWindow().getDecorView();
            decor.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_STOP) {
                @Override
                public void onPrepare(WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) {
                        keyboardMoving = true;
                    }
                }

                @Override
                public WindowInsetsAnimation.Bounds onStart(WindowInsetsAnimation animation, WindowInsetsAnimation.Bounds bounds) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) {
                        sendKeyboard(decor.getRootWindowInsets(), animation.getDurationMillis() / 1000.0);
                    }
                    return bounds;
                }

                @Override
                public WindowInsets onProgress(WindowInsets insets, List<WindowInsetsAnimation> running) {
                    return insets;
                }

                @Override
                public void onEnd(WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) {
                        keyboardMoving = false;
                        sendKeyboard(decor.getRootWindowInsets(), 0);
                    }
                }
            });
            // After a rotation the keyboard comes back without an animation, and after the content's layout.
            // Not between onPrepare and onEnd, whose layout pass already has the end insets.
            decor.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    if (!keyboardMoving) {
                        sendKeyboard(decor.getRootWindowInsets(), 0);
                    }
                }
            });
        }
        sendSafeArea(true);
    }

    // Top, right, bottom, left of the system bars and cutout that overlap the content view, in dp,
    // which are JavaFX px on Android
    private void sendSafeArea(boolean always) {
        View decor = getWindow().getDecorView();
        WindowInsets insets = decor.getRootWindowInsets();
        if (insets == null) {
            return;
        }
        int top = insets.getSystemWindowInsetTop();
        int right = insets.getSystemWindowInsetRight();
        int bottom = insets.getSystemWindowInsetBottom();
        int left = insets.getSystemWindowInsetLeft();
        if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
            DisplayCutout cutout = insets.getDisplayCutout();
            top = Math.max(top, cutout.getSafeInsetTop());
            right = Math.max(right, cutout.getSafeInsetRight());
            bottom = Math.max(bottom, cutout.getSafeInsetBottom());
            left = Math.max(left, cutout.getSafeInsetLeft());
        }

        int[] location = new int[2];
        content.getLocationInWindow(location);
        double[] values = {
                Math.max(0, top - location[1]) / density,
                Math.max(0, right - (decor.getWidth() - location[0] - content.getWidth())) / density,
                Math.max(0, bottom - (decor.getHeight() - location[1] - content.getHeight())) / density,
                Math.max(0, left - location[0]) / density
        };
        if (always || !Arrays.equals(values, lastSafeArea)) {
            lastSafeArea = values;
            nativeSafeArea(values[0], values[1], values[2], values[3]);
        }
    }

    // The keyboard's overlap of the content view in dp, the seconds and the control points of the
    // curve, the platform's IME curve (InsetsController's SYNC_IME_INTERPOLATOR). Sends only changes.
    private void sendKeyboard(WindowInsets insets, double seconds) {
        if (insets == null) {
            return;
        }
        int[] location = new int[2];
        content.getLocationInWindow(location);
        int below = getWindow().getDecorView().getHeight() - location[1] - content.getHeight();
        double height = Math.max(0, insets.getInsets(WindowInsets.Type.ime()).bottom - below) / density;
        if (height != lastKeyboard) {
            lastKeyboard = height;
            nativeKeyboard(height, seconds, 0.2, 0, 0, 1);
        }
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

    private static native void nativeSafeArea(double top, double right, double bottom, double left);

    private static native void nativeKeyboard(double height, double seconds, double x1, double y1, double x2, double y2);

    private static native void nativeBack();

    private static boolean launched;
    private static volatile FxActivity instance;
    private static View cover; // UI thread only
    private static boolean covered;
    private String application;
    private float density;

    // UI thread only
    private boolean observing;
    private View content;
    private double[] lastSafeArea;
    private double lastKeyboard;
    private boolean keyboardMoving;
    private OrientationEventListener held; // ORIENTATION_UNKNOWN while flat
    private int heldDegrees;
    private boolean portraitBeforeLock;

    private static final long COVER_TIMEOUT_MILLIS = 15000;
    private static final String TAG = "mobile-platform-jfx";

}
