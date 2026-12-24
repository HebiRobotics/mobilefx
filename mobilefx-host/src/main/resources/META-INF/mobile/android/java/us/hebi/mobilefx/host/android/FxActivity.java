package us.hebi.mobilefx.host.android;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Selection;
import android.util.Log;
import android.util.SparseArray;
import android.view.DisplayCutout;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStructure;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.autofill.AutofillValue;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.window.OnBackInvokedCallback;
import android.widget.FrameLayout;
import android.window.OnBackInvokedDispatcher;
import us.hebi.mobile.platform.android.MobileHost;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.Arrays;
import java.util.List;

/**
 * Hosts a JavaFX application of a library that was built with native-image. The activity has one SurfaceView that glass
 * renders into. It forwards the touches and keys, has the editor for the software keyboard, and sends the window
 * reports that MobileFx in the image turns into properties.
 * <p>
 * mobilefx-host declares it as the launcher activity. It starts the library found by MobileHost and launches the main
 * class from the application meta-data {@value MobileHost#MAIN_CLASS}, so the app does not need any code or a separate
 * activity.
 * <p>
 * The window extends below the system bars and a display cutout on every Android version, which is the default since
 * Android 15. The application has to keep important content inside the safe area of MobileFx. The SurfaceView is black
 * until JavaFX has rendered the first frame, so the activity covers it with the window background of the theme until
 * then.
 * <p>
 * Files from VIEW and SEND intents go to the file open listeners of MobilePlatform. The app has to add the intent
 * filters and the launchMode singleTask to the activity. With singleTask, a running app receives the files in
 * onNewIntent. Otherwise Android would start a second activity in the task of the other app.
 * <p>
 * While TalkBack runs, the nodes of the scene that ScreenReader in the image sends are virtual views of the surface.
 * <p>
 * The surface is translucent and on top of the window. The views of MobileNativeViews are below the surface and get the
 * gestures for which JavaFX picks their holes (DalvikNativeTouch).
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class FxActivity extends Activity implements SurfaceHolder.Callback2 {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // The DayNight theme of the manifest requires Android 10. Older versions use the platform default, as without a
        // theme
        if (Build.VERSION.SDK_INT < 29) {
            setTheme(android.R.style.Theme_DeviceDefault_Light_DarkActionBar);
        }
        super.onCreate(savedInstanceState);
        Bundle metaData;
        try {
            metaData = getPackageManager().getApplicationInfo(getPackageName(), PackageManager.GET_META_DATA).metaData;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
        application = metaData == null ? null : metaData.getString(MobileHost.MAIN_CLASS);
        if (application == null) {
            throw new IllegalStateException("The application has no meta-data " + MobileHost.MAIN_CLASS + " in the manifest");
        }
        MobileNativeViews.setParent(BELOW_FX);
        MobileHost.start(this);
        if (savedInstanceState == null) {
            MobileHost.deliverIntent(getIntent());
        }

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFormat(PixelFormat.RGBA_8888);
        density = getResources().getDisplayMetrics().density;
        view = new FxView();
        view.getHolder().addCallback(this);
        // Above the native views, which show where the scene is clear. This is set before the surface exists, so the
        // surface does not have to be recreated
        view.setZOrderOnTop(true);
        view.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        setContentView(view);
        drawEdgeToEdge();
        MobileHost.setBarIconColors(this, getResources().getConfiguration());
        if (!covered) {
            showLaunchScreen();
        }

        // Android 16 sends no back key to an app that targets it, and versions before 13 have no callback.
        // In between, the callback only counts with enableOnBackInvokedCallback in the manifest
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    MobileHost.back();
                }
            });
        }

        // A recreated activity continues the reports that the image requested from the first one. The editor keeps the
        // selection, so back has to end the selection in the new activity as well
        instance = this;
        if (observed) {
            addWindowListeners();
        }
        textInput.setBackEndsSelection(textInput.hasSelection());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        MobileHost.deliverIntent(intent);
    }

    // The next activity may be created before this one is destroyed. When an activity is recreated, onCreate follows in
    // the same message of the main thread, so calls from the image in between still find this activity
    @Override
    protected void onDestroy() {
        counter.close();
        if (keyboardScroll != null) {
            keyboardScroll.close();
        }
        cover = null;
        if (instance == this && !isChangingConfigurations()) {
            instance = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        MobileHost.back();
    }

    // requires uiMode in the configChanges, otherwise the activity starts again
    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        MobileHost.setBarIconColors(this, configuration);
    }

    // Does what Android 15 does by default for an app that targets it. The navigation bar keeps the scrim that the
    // system adds behind the three buttons. On Android 11 and later the content moves above the keyboard by itself, so
    // the window must not pan as well. With adjustResize it does not pan, and it also does not resize because the decor
    // does not fit the system windows. Before Android 11, flags of the decor view lay out the window below the bars
    private void drawEdgeToEdge() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attributes);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        } else {
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    // Added to the decor view, so the background is at the same place as in the window, also behind the system bars
    private void showLaunchScreen() {
        covered = true;
        TypedArray attributes = getTheme().obtainStyledAttributes(new int[]{android.R.attr.windowBackground});
        cover = new View(this);
        cover.setBackground(attributes.getDrawable(0));
        attributes.recycle();
        ((ViewGroup) getWindow().getDecorView()).addView(cover,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // Called by mobilefx_host.c on the render thread of JavaFX after the first frame went to the surface
    static void hideLaunchScreen() {
        FxActivity activity = instance;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (cover != null) {
                    ((ViewGroup) cover.getParent()).removeView(cover);
                    cover = null;
                }
            }
        });
    }

    // Called by TextInput on the FX thread of the image. Opens a keyboard for the text that TextInput sent before, or
    // closes it for TEXT_NONE
    static void setKeyboardType(int kind, int returnKey, boolean autocorrect, int capitalization, int contentType, boolean multiLine) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.setKeyboardType(kind, returnKey, autocorrect, capitalization, contentType, multiLine);
        }
    }

    // Called by TextInput on the FX thread of the image, when the user may have closed the keyboard
    static void reopenKeyboard() {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.reopenKeyboard();
        }
    }

    // Called by TextInput on the FX thread of the image with the current state of the node, which has no composed text.
    // The keyboard starts over if the text changed or if it was composing. Otherwise it is only told about the
    // selection
    static void setKeyboardText(int version, String state, int selectionStart, int selectionEnd) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.setKeyboardText(version, state, selectionStart, selectionEnd);
        }
    }

    // Called by AutofillForm on the FX thread of the image with the fields of the form around the node that takes text,
    // one per line
    static void setAutofillForm(String encoded) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.setAutofillForm(encoded);
        }
    }

    // Called by AutofillForm on the FX thread of the image
    static void commitAutofill() {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.commitAutofill();
        }
    }

    // Called by mobilefx_host.c on the render thread of JavaFX after a frame went into a buffer of the old size. The
    // redraw of glass uses the env of the main thread (nativeBridge.c)
    static void redraw() {
        MAIN.post(REDRAW);
    }

    // Called by AndroidVsync on JavaFX's threads: a pulse in every frame of the display until stopPulses
    static void startPulses() {
        DalvikVsync.startPulses();
    }

    static void stopPulses() {
        DalvikVsync.stopPulses();
    }

    // Called by FrameCounter on the FX thread of the image
    static void setFrameCounterVisible(boolean on) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.counter.setVisible(on);
        }
    }

    // Called by HostBridge on the FX thread of the image
    static void startWindowReports() {
        final FxActivity activity = instance;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!activity.observing) {
                    activity.addWindowListeners();
                }
            }
        });
    }

    private void addWindowListeners() {
        observing = true;
        observed = true;
        content = findViewById(android.R.id.content);

        // a rotation lays the content out again
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                sendSafeAreaIfChanged();
            }
        });

        // Sends the safe area on every insets dispatch, even if the content does not get a layout. The decor handles
        // the insets first, because a listener that replaced this lost the inset of the navigation bar on Android 16
        final View decor = getWindow().getDecorView();
        decor.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                WindowInsets applied = view.onApplyWindowInsets(insets);
                sendSafeAreaIfChanged();
                return applied;
            }
        });

        // Reports the keyboard as it starts to move. The callback is on the decor view, because its content root
        // consumes the insets before they reach the content view
        if (Build.VERSION.SDK_INT >= 30) {
            decor.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(WindowInsetsAnimation.Callback.DISPATCH_MODE_STOP) {
                @Override
                public void onPrepare(WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) {
                        keyboardMoving = true;
                        controlledShown = null;
                    }
                }

                @Override
                public WindowInsetsAnimation.Bounds onStart(WindowInsetsAnimation animation, WindowInsetsAnimation.Bounds bounds) {
                    // the animation of DalvikKeyboardScroll has no duration, and onProgress sends each frame
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0 && animation.getDurationMillis() >= 0) {
                        sendKeyboard(decor.getRootWindowInsets(), animation.getDurationMillis() / 1000.0);
                    }
                    return bounds;
                }

                @Override
                public WindowInsets onProgress(WindowInsets insets, List<WindowInsetsAnimation> running) {
                    for (WindowInsetsAnimation animation : running) {
                        if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0 && animation.getDurationMillis() < 0) {
                            sendKeyboard(insets, 0);
                            break;
                        }
                    }
                    return insets;
                }

                @Override
                public void onEnd(WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) == 0) {
                        return;
                    }
                    keyboardMoving = false;
                    if (animation.getDurationMillis() >= 0) {
                        sendKeyboard(decor.getRootWindowInsets(), 0);
                        return;
                    }
                    // The animation of DalvikKeyboardScroll has ended. The root insets have the keyboard hidden until
                    // the control returns the visibility, even if the animation finished shown. That is one message
                    // later on Android 13, and later still on Android 16. The last frame of the animation
                    // stays until the root insets agree with it.
                    controlledShown = lastKeyboard > 0;
                    sendRootKeyboard();
                }
            });
            // After a rotation the keyboard comes back without an animation, and after the layout of the content.
            // This is skipped between onPrepare and onEnd, because their layout pass already has the end insets.
            decor.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    if (!keyboardMoving) {
                        sendRootKeyboard();
                    }
                }
            });
        }
        sendSafeArea();
    }

    private void sendSafeArea() {
        sendSafeArea(true);
    }

    private void sendSafeAreaIfChanged() {
        sendSafeArea(false);
    }

    // Top, right, bottom, left of the system bars and cutout that overlap the FxView, in dp,
    // which are JavaFX px on Android
    private void sendSafeArea(final boolean always) {
        View decor = getWindow().getDecorView();
        WindowInsets insets = decor.getRootWindowInsets();
        if (insets == null) {
            // not attached yet, so a posted runnable waits for it
            decor.post(new Runnable() {
                @Override
                public void run() {
                    sendSafeArea(always);
                }
            });
            return;
        }
        int top;
        int right;
        int bottom;
        int left;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            top = bars.top;
            right = bars.right;
            bottom = bars.bottom;
            left = bars.left;
        } else {
            top = insets.getSystemWindowInsetTop();
            right = insets.getSystemWindowInsetRight();
            bottom = insets.getSystemWindowInsetBottom();
            left = insets.getSystemWindowInsetLeft();
        }
        if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
            DisplayCutout cutout = insets.getDisplayCutout();
            top = Math.max(top, cutout.getSafeInsetTop());
            right = Math.max(right, cutout.getSafeInsetRight());
            bottom = Math.max(bottom, cutout.getSafeInsetBottom());
            left = Math.max(left, cutout.getSafeInsetLeft());
        }

        int[] location = new int[2];
        view.getLocationInWindow(location);
        double[] values = {
                Math.max(0, top - location[1]) / density,
                Math.max(0, right - (decor.getWidth() - location[0] - view.getWidth())) / density,
                Math.max(0, bottom - (decor.getHeight() - location[1] - view.getHeight())) / density,
                Math.max(0, left - location[0]) / density
        };
        if (always || !Arrays.equals(values, lastSafeArea)) {
            lastSafeArea = values;
            logSafeArea(insets, values);
            nativeSafeArea(values[0], values[1], values[2], values[3]);
        }
        counter.moveToSafeArea();
    }

    private static void logSafeArea(WindowInsets insets, double[] values) {
        String bottoms = "";
        if (Build.VERSION.SDK_INT >= 30) {
            bottoms = ", bottom px of systemBars " + insets.getInsets(WindowInsets.Type.systemBars()).bottom
                    + " navigationBars " + insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                    + " tappableElement " + insets.getInsets(WindowInsets.Type.tappableElement()).bottom
                    + " mandatorySystemGestures " + insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom;
        }
        Log.i(TAG, "safe area dp top, right, bottom, left " + Arrays.toString(values) + bottoms);
    }

    // Sends the keyboard of the root insets once they agree with how the control of DalvikKeyboardScroll finished
    private void sendRootKeyboard() {
        WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
        if (controlledShown != null) {
            if (insets == null || (insets.getInsets(WindowInsets.Type.ime()).bottom > 0) != controlledShown) {
                return;
            }
            controlledShown = null;
        }
        sendKeyboard(insets, 0);
    }

    // Sends how far the keyboard covers the FxView in dp, the duration in seconds, and the control points of the curve,
    // but only if the overlap changed. The curve is the IME curve of the platform (SYNC_IME_INTERPOLATOR in
    // InsetsController).
    private void sendKeyboard(WindowInsets insets, double seconds) {
        if (insets == null) {
            return;
        }
        double height = computeKeyboardOverlap(insets.getInsets(WindowInsets.Type.ime()).bottom);
        // only from the root insets, which have the whole keyboard, and not from the frames of DalvikKeyboardScroll
        if (height > 0 && (!keyboardMoving || seconds > 0)) {
            shownKeyboardOverlap = height;
        }
        if (height != lastKeyboard) {
            lastKeyboard = height;
            nativeKeyboard(height, seconds, 0.2, 0, 0, 1);
        }
    }

    // [dp] how far the keyboard covers the FxView, for a bottom inset in px
    double computeKeyboardOverlap(int ime) {
        int[] location = new int[2];
        view.getLocationInWindow(location);
        int below = getWindow().getDecorView().getHeight() - location[1] - view.getHeight();
        // the FxView is rounded up to whole dp and may extend below the window. This part only counts under a keyboard,
        // otherwise it would be reported as a keyboard
        return ime == 0 ? 0 : Math.max(0, ime - below) / density;
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        Rect frame = holder.getSurfaceFrame();
        nativeSetSurface(holder.getSurface(), frame.width(), frame.height(), density);
        DalvikVsync.resumePulses();
        if (!launched) {
            launched = true;
            new LaunchThread(application).start();
        }
    }

    // static, because the thread lives as long as the application and would otherwise keep this activity
    private static final class LaunchThread extends Thread {

        LaunchThread(String name) {
            super("fx-launch");
            this.name = name;
        }

        @Override
        public void run() {
            if (nativeLaunch(name) != 0) {
                // Crashes the app instead of leaving it on the launch screen
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        throw new RuntimeException("Could not launch the JavaFX application " + name + ", the log has why");
                    }
                });
            }
        }

        private final String name;

    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        nativeSetSurface(holder.getSurface(), width, height, density);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        DalvikVsync.pausePulses();
        nativeSetSurface(null, 0, 0, density);
    }

    @Override
    public void surfaceRedrawNeeded(SurfaceHolder holder) {
        nativeRedraw();
    }

    final class FxView extends SurfaceView {

        FxView() {
            super(FxActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            // for the fields of a form, since the view itself has no value
            setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_YES);
        }

        // AndroidScreen in Monocle truncates the surface to whole dp, and Prism draws upward from the bottom of the
        // surface. The surface therefore extends to whole dp past the right and the bottom of the content, under the
        // bars. The height also extends to whole px, because the top edge in Prism is the dp height in px rounded down
        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int height = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension((int) Math.ceil(Math.ceil(width / density) * density), roundUpToWholeDpAndPx(height));
        }

        // With a density of n/160, whole dp are also whole px at least once every 160 dp. A less exact density keeps
        // the rounded up value
        private int roundUpToWholeDpAndPx(int px) {
            int first = (int) Math.ceil(px / density);
            for (int dp = first; dp < first + 160; dp++) {
                float scaled = dp * density;
                if (scaled == (int) scaled && (int) (scaled / density) == dp) {
                    return (int) scaled;
                }
            }
            return (int) Math.ceil(first * density);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            nativeTouch.dispatch(event);
            return true;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            // back, volume, and the like are not for JavaFX
            if (event.isSystem()) {
                return super.dispatchKeyEvent(event);
            }
            sendKey(event);
            return true;
        }

        @Override
        public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            return DalvikAccessibilityProvider.readerOn || reader.hasElements() ? reader : super.getAccessibilityNodeProvider();
        }

        // The finger that explores the screen with TalkBack. It does not reach JavaFX while TalkBack runs
        @Override
        public boolean dispatchHoverEvent(MotionEvent event) {
            if (!DalvikAccessibilityProvider.readerOn) {
                return super.dispatchHoverEvent(event);
            }
            int action = event.getActionMasked();
            View under = action == MotionEvent.ACTION_HOVER_EXIT ? null : reader.findNativeViewAt(event.getX(), event.getY());
            if (hoveredNative != null && hoveredNative != under) {
                hoverNative(hoveredNative, event, MotionEvent.ACTION_HOVER_EXIT);
                hoveredNative = null;
            }
            if (under != null && (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE)) {
                reader.setHovered(AccessibilityNodeProvider.HOST_VIEW_ID);
                hoverNative(under, event, hoveredNative == null ? MotionEvent.ACTION_HOVER_ENTER : MotionEvent.ACTION_HOVER_MOVE);
                hoveredNative = under;
                return true;
            }
            switch (action) {
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_MOVE:
                    reader.setHovered(reader.findIdAt(event.getX(), event.getY()));
                    return true;
                case MotionEvent.ACTION_HOVER_EXIT:
                    reader.setHovered(AccessibilityNodeProvider.HOST_VIEW_ID);
                    return true;
                default:
                    return super.dispatchHoverEvent(event);
            }
        }

        // Passes the finger to a platform view below the surface, in the coordinates of that view. The
        // dispatchHoverEvent method of the view is protected, so this uses the generic dispatch
        private void hoverNative(View target, MotionEvent event, int action) {
            int[] from = new int[2];
            int[] to = new int[2];
            getLocationInWindow(from);
            target.getLocationInWindow(to);
            MotionEvent copy = MotionEvent.obtain(event);
            copy.setAction(action);
            copy.offsetLocation(from[0] - to[0], from[1] - to[1]);
            target.dispatchGenericMotionEvent(copy);
            copy.recycle();
        }

        // Same as TextView: back ends a selection before the keyboard sees the key, so the keyboard stays up
        @Override
        public boolean onKeyPreIme(int keyCode, KeyEvent event) {
            if (keyCode != KeyEvent.KEYCODE_BACK || DalvikTextInput.textKind == DalvikTextInput.TEXT_NONE
                    || Selection.getSelectionStart(DalvikTextInput.text) == Selection.getSelectionEnd(DalvikTextInput.text)) {
                return super.onKeyPreIme(keyCode, event);
            }
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                nativeTextBack();
            }
            return true;
        }

        @Override
        public InputConnection onCreateInputConnection(EditorInfo attributes) {
            return textInput.onCreateInputConnection(attributes);
        }

        @Override
        public void onProvideAutofillVirtualStructure(ViewStructure structure, int flags) {
            textInput.onProvideAutofillVirtualStructure(structure);
        }

        @Override
        public void autofill(SparseArray<AutofillValue> values) {
            textInput.autofill(values);
        }

        private View hoveredNative; // UI thread only, the platform view under the exploring finger

    }

    // Handles a key of a hardware keyboard, or a key that the software keyboard sends instead of editing the text.
    // Backspace and characters from the software keyboard are applied as edits. JavaFX gets all other keys, and
    // TextInput then sends the resulting text back to the editor.
    private void sendKey(KeyEvent event) {
        Editable text = DalvikTextInput.text;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int selectionStart = Selection.getSelectionStart(text);
        int selectionEnd = Selection.getSelectionEnd(text);
        int character = event.getUnicodeChar();
        boolean typed = character >= ' ' && (character & KeyCharacterMap.COMBINING_ACCENT) == 0
                && !event.isCtrlPressed() && !event.isAltPressed() && !event.isMetaPressed();
        boolean software = DalvikTextInput.textKind != DalvikTextInput.TEXT_NONE && event.getDeviceId() == KeyCharacterMap.VIRTUAL_KEYBOARD;
        if (software && selectionStart >= 0 && (typed || event.getKeyCode() == KeyEvent.KEYCODE_DEL && selectionEnd > 0)) {
            if (down && typed) {
                // puts the caret after the text as in QwertyKeyListener, because a replace keeps the start of the
                // selection
                String chars = new String(Character.toChars(character));
                int from = Math.min(selectionStart, selectionEnd);
                text.replace(from, Math.max(selectionStart, selectionEnd), chars);
                Selection.setSelection(text, from + chars.length());
                textInput.sendText();
            } else if (down && selectionStart != selectionEnd) {
                text.delete(Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd));
                textInput.sendText();
            } else if (down) {
                text.delete(DalvikTextInput.findBackspaceStart(view, text, selectionEnd), selectionEnd);
                textInput.sendText();
            }
            return;
        }

        // what the keyboard edited in the same batch comes first, such as its correction of the last word before Enter
        textInput.sendText();
        int key = toGlassKey(event.getKeyCode());
        int state = event.getMetaState();
        int modifiers = ((state & KeyEvent.META_SHIFT_MASK) != 0 ? MODIFIER_SHIFT : 0)
                | ((state & KeyEvent.META_CTRL_MASK) != 0 ? MODIFIER_CONTROL : 0)
                | ((state & KeyEvent.META_ALT_MASK) != 0 ? MODIFIER_ALT : 0)
                | ((state & KeyEvent.META_META_MASK) != 0 ? MODIFIER_WINDOWS : 0);
        if (event.getAction() == KeyEvent.ACTION_UP) {
            nativeKey(KEY_RELEASE, key, NO_CHARS, modifiers);
        } else if (down) {
            nativeKey(KEY_PRESS, key, NO_CHARS, modifiers);
            if (character > 0 && (character & KeyCharacterMap.COMBINING_ACCENT) == 0) {
                nativeKey(KEY_TYPED, 0, Character.toChars(character), modifiers);
            }
        } else if (event.getCharacters() != null) {
            nativeKey(KEY_TYPED, 0, event.getCharacters().toCharArray(), modifiers);
        }
    }

    // Converts an Android key code to the VK code of glass. For 0, JavaFX only gets the character
    private static int toGlassKey(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z) {
            return 'A' + keyCode - KeyEvent.KEYCODE_A;
        }
        if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
            return '0' + keyCode - KeyEvent.KEYCODE_0;
        }
        if (keyCode >= KeyEvent.KEYCODE_F1 && keyCode <= KeyEvent.KEYCODE_F12) {
            return 0x70 + keyCode - KeyEvent.KEYCODE_F1;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DEL: return VK_BACKSPACE;
            case KeyEvent.KEYCODE_TAB: return 0x09;
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return 0x0A;
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return 0x10;
            case KeyEvent.KEYCODE_CTRL_LEFT:
            case KeyEvent.KEYCODE_CTRL_RIGHT: return 0x11;
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT: return 0x12;
            case KeyEvent.KEYCODE_ESCAPE: return 0x1B;
            case KeyEvent.KEYCODE_SPACE: return 0x20;
            case KeyEvent.KEYCODE_PAGE_UP: return 0x21;
            case KeyEvent.KEYCODE_PAGE_DOWN: return 0x22;
            case KeyEvent.KEYCODE_MOVE_END: return 0x23;
            case KeyEvent.KEYCODE_MOVE_HOME: return 0x24;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 0x25;
            case KeyEvent.KEYCODE_DPAD_UP: return 0x26;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 0x27;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 0x28;
            case KeyEvent.KEYCODE_FORWARD_DEL: return 0x7F;
            default: return 0;
        }
    }

    // Sends the samples of the finger that went down first to HostBridge in the image. The JavaFX mouse follows the
    // same finger. Every sample of a batch is sent with a separate time and position in dp, while glass gets only the
    // newest one in whole dp. If another finger stays down when the first one lifts, no lift is sent, because the mouse
    // continues with the other finger
    private void sendSamples(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            sampledPointer = event.getPointerId(0);
            nativeTouchSample(TOUCH_PRESS, getEventNanos(event), event.getX() / density, event.getY() / density);
            return;
        }
        int index = event.findPointerIndex(sampledPointer);
        if (action == MotionEvent.ACTION_CANCEL) {
            // glass also turns a cancel into a release, even if the first finger lifted while another one stayed down
            int at = Math.max(index, 0);
            sampledPointer = MotionEvent.INVALID_POINTER_ID;
            nativeTouchSample(TOUCH_CANCEL, getEventNanos(event), event.getX(at) / density, event.getY(at) / density);
            return;
        }
        if (index < 0) {
            return;
        }
        switch (action) {
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getHistorySize(); i++) {
                    long nanos = Build.VERSION.SDK_INT >= 34 ? event.getHistoricalEventTimeNanos(i)
                            : event.getHistoricalEventTime(i) * NANOS_PER_MILLI;
                    nativeTouchSample(TOUCH_MOVE, nanos, event.getHistoricalX(index, i) / density,
                            event.getHistoricalY(index, i) / density);
                }
                nativeTouchSample(TOUCH_MOVE, getEventNanos(event), event.getX(index) / density, event.getY(index) / density);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getActionIndex() == index) {
                    sampledPointer = MotionEvent.INVALID_POINTER_ID;
                }
                break;
            case MotionEvent.ACTION_UP:
                sampledPointer = MotionEvent.INVALID_POINTER_ID;
                nativeTouchSample(TOUCH_LIFT, getEventNanos(event), event.getX(index) / density, event.getY(index) / density);
                break;
            default:
                break;
        }
    }

    // On the clock of SystemClock.uptimeMillis, in whole milliseconds before Android 14
    private static long getEventNanos(MotionEvent event) {
        return Build.VERSION.SDK_INT >= 34 ? event.getEventTimeNanos() : event.getEventTime() * NANOS_PER_MILLI;
    }

    // In logical coordinates, because AndroidScreen in Monocle has the pixels of the window divided by the density
    void sendTouch(MotionEvent event) {
        if (observing) {
            sendSamples(event);
        }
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

    // Called by HostBridge on the FX thread of the image on Android 11 and later: [dp] how far a drag moved the
    // keyboard, positive toward shown
    static void moveKeyboardBy(final double dp) {
        final FxActivity activity = instance;
        if (activity == null || Build.VERSION.SDK_INT < 30) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                // the step may have been posted before onDestroy, which already gave the keyboard back
                if (!activity.isDestroyed()) {
                    activity.getKeyboardScroll().moveBy(dp);
                }
            }
        });
    }

    // Called by HostBridge on the FX thread of the image: [dp/s] the velocity of the drag that moved the keyboard and
    // was released, positive toward shown
    static void releaseKeyboard(final double dpPerSecond) {
        final FxActivity activity = instance;
        if (activity == null || Build.VERSION.SDK_INT < 30) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                // the release may have been posted before onDestroy, which already gave the keyboard back
                if (!activity.isDestroyed()) {
                    activity.getKeyboardScroll().release(dpPerSecond);
                }
            }
        });
    }

    // Called by HostBridge on the FX thread of the image when a drag takes over the keyboard: [dp] how far the fully
    // shown keyboard covers the FxView, 0 for unknown
    static double getShownKeyboardOverlap() {
        FxActivity activity = instance;
        return activity == null ? 0 : activity.shownKeyboardOverlap;
    }

    // UI thread only, Android 11 and later
    private DalvikKeyboardScroll getKeyboardScroll() {
        if (keyboardScroll == null) {
            keyboardScroll = new DalvikKeyboardScroll(this);
        }
        return keyboardScroll;
    }

    // Called by HostBridge on the FX thread of the image: the native view that the waiting gesture goes to, 0 for
    // JavaFX
    static void onNativeViewPicked(final int id) {
        final FxActivity activity = instance;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.nativeTouch.onViewPicked(id);
            }
        });
    }

    // Called by ScreenReader on the FX thread of the image. Reports whether TalkBack explores by touch, now and on each
    // change
    static void startReaderReports() {
        FxActivity activity = instance;
        if (activity != null) {
            activity.reader.startReaderReports();
        }
    }

    // Called by ScreenReader on the FX thread of the image: the elements of the scene, one per line
    static void setReaderTree(String encoded) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.reader.setReaderTree(encoded);
        }
    }

    // Blocks for the lifetime of the application. Returns nonzero if the application could not be launched
    private static native int nativeLaunch(String applicationClass);

    private static native void nativeSetSurface(Surface surface, int width, int height, float density);

    private static native void nativeRedraw();

    private static native void nativeTouch(int count, int[] actions, int[] ids, int[] xs, int[] ys);

    // The time on the clock of SystemClock.uptimeMillis, the position in dp
    private static native void nativeTouchSample(int phase, long nanos, double x, double y);

    // [dp] of the content frame, answered through onNativeViewPicked
    static native void nativePickNativeView(double x, double y);

    // Type, key, and modifiers as in com.sun.glass.events.KeyEvent
    static native void nativeKey(int type, int key, char[] chars, int modifiers);

    // UTF-16, with the version of the image state that the edit was based on
    static native void nativeTextEdited(int basedOn, String text, int selectionStart, int selectionEnd,
                                        int composingStart, int composingEnd);

    private static native void nativeSafeArea(double top, double right, double bottom, double left);

    private static native void nativeKeyboard(double height, double seconds, double x1, double y1, double x2, double y2);

    static native void nativeTextBack();

    // UTF-16, the text of the autofill service for the field with that id in AutofillForm of the image
    static native void nativeAutofilled(int id, String value);

    static native void nativeVsync();

    // presented frames in the upper half and pulses in the lower half, both since the last call
    static native long nativeFrames();

    static native void nativeReader(boolean on);

    // The action as in ScreenReader of the image
    static native void nativeReaderAction(int id, int action);

    private static boolean launched;
    private static volatile FxActivity instance; // null after a finish until the next onCreate, while calls from the image have no window
    private static boolean observed; // UI thread only, the image asked for the window reports, which every activity sends
    private static View cover; // UI thread only
    private static boolean covered;
    private String application;

    float density;
    FxView view;
    private final DalvikTextInput textInput = new DalvikTextInput(this);
    private final DalvikAccessibilityProvider reader = new DalvikAccessibilityProvider(this);
    private final DalvikFrameCounter counter = new DalvikFrameCounter(this);
    private final DalvikNativeTouch nativeTouch = new DalvikNativeTouch(this);

    // UI thread only
    private boolean observing;
    View content;
    double[] lastSafeArea;
    private double lastKeyboard;
    private boolean keyboardMoving;
    volatile double shownKeyboardOverlap; // [dp] written on the UI thread, read on the FX thread
    private Boolean controlledShown; // how DalvikKeyboardScroll finished while the root insets disagree, otherwise null
    private DalvikKeyboardScroll keyboardScroll; // UI thread only, Android 11 and later
    private int sampledPointer = MotionEvent.INVALID_POINTER_ID; // the id of the finger whose samples go to the image

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String TAG = "mobilefx-host";
    private static final Runnable REDRAW = FxActivity::nativeRedraw;

    // Adds the views below the FxView in the content frame, each one above the earlier ones. Static, because
    // MobileNativeViews keeps it
    private static final MobileNativeViews.Parent BELOW_FX = new MobileNativeViews.Parent() {
        @Override
        public void add(Activity activity, View view, FrameLayout.LayoutParams params) {
            ViewGroup content = (ViewGroup) activity.findViewById(android.R.id.content);
            // the current activity may be one the app added, RequestActivity never is
            int below = activity instanceof FxActivity ? content.indexOfChild(((FxActivity) activity).view) : -1;
            content.addView(view, below, params);
        }
    };
    private static final long NANOS_PER_MILLI = 1000000;

    // HostBridge in the image
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_MOVE = 1;
    private static final int TOUCH_LIFT = 2;
    private static final int TOUCH_CANCEL = 3;

    // com.sun.glass.events.KeyEvent
    static final int KEY_PRESS = 111;
    static final int KEY_RELEASE = 112;
    private static final int KEY_TYPED = 113;
    private static final int MODIFIER_SHIFT = 1;
    private static final int MODIFIER_CONTROL = 1 << 2;
    private static final int MODIFIER_ALT = 1 << 3;
    private static final int MODIFIER_WINDOWS = 1 << 4;
    static final int VK_BACKSPACE = 0x08;
    static final char[] NO_CHARS = {};

}
