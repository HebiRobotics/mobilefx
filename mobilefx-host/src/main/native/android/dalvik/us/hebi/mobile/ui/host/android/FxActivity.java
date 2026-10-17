package us.hebi.mobile.ui.host.android;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Selection;
import android.util.Log;
import android.view.DisplayCutout;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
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
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.autofill.AutofillValue;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import us.hebi.mobile.platform.android.MobileHost;

import java.util.Arrays;
import java.util.List;

/**
 * Hosts a JavaFX application of a native-image built library: one SurfaceView that glass renders
 * into and that forwards its touches and keys, the editor that the software keyboard works on for
 * the node that takes text, and the reports of the window that MobileFxPlatform in the image turns into properties.
 * An app declares it in its manifest with the meta-data
 * {@value #APPLICATION} for the Application subclass and needs no code of its own. The library is
 * the one MobileHost finds, unless the activity names another in {@value #LIBRARY}. The window
 * reaches below the system bars and a display cutout on every Android version, as it does since
 * Android 15, so the application keeps what matters inside MobileFxPlatform's safe area. It covers the
 * window with the window background of its theme until JavaFX rendered its first frame, as the
 * SurfaceView shows black until then. Files of the VIEW and SEND intent filters that the app gives
 * it go to the file open listeners of MobilePlatform, for which it needs the launchMode singleTask: a
 * running app then takes them in onNewIntent, in the place of a second activity in the other app's task.
 * While TalkBack runs, the nodes of the scene that ScreenReader in the image sends are virtual views of the surface.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class FxActivity extends Activity implements SurfaceHolder.Callback2 {

    public static final String LIBRARY = MobileHost.LIBRARY;
    public static final String APPLICATION = "us.hebi.mobile.ui.application";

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
        if (savedInstanceState == null) {
            MobileHost.opened(getIntent());
        }

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFormat(PixelFormat.RGBA_8888);
        density = getResources().getDisplayMetrics().density;
        view = new FxView();
        view.getHolder().addCallback(this);
        setContentView(view);
        drawEdgeToEdge();
        showBarIcons(getResources().getConfiguration());
        if (!covered) {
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

        // A recreated activity goes on with the reports the image asked the first one for, and with the editor's
        // selection, which the editor keeps
        instance = this;
        if (observed) {
            observe();
        }
        textInput.backEndsSelection();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        MobileHost.opened(intent);
    }

    // The orientation sensor of a lock runs while the app is seen
    @Override
    protected void onStart() {
        super.onStart();
        if (orientationLock != LOCK_NONE) {
            held.enable();
        }
    }

    @Override
    protected void onStop() {
        held.disable();
        super.onStop();
    }

    // A finish may come after the next activity's onCreate, and a recreate's onCreate follows in the same
    // message of the main thread, so the image's calls in between still find this one
    @Override
    protected void onDestroy() {
        counter.close();
        cover = null;
        if (instance == this && !isChangingConfigurations()) {
            instance = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        nativeBack();
    }

    // with uiMode in the configChanges, otherwise the activity starts again
    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        showBarIcons(configuration);
    }

    // What Android 15 does by itself for an app that targets it. The navigation bar keeps the scrim the
    // system gives its three buttons. From Android 11 the content lifts itself above the keyboard, so the
    // window must not pan as well, which with the decor not fitting adjustResize does without resizing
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
        }
    }

    // Dark icons unless the system is set to its dark appearance, which is what the application's scene
    // is expected to follow, or the app said which of the two it shows. Before Android 11 the same flags
    // also lay the window out below the bars
    private void showBarIcons(Configuration configuration) {
        boolean dark = appDark < 0
                ? (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                : appDark != 0;
        if (Build.VERSION.SDK_INT >= 30) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : light, light);
            return;
        }
        int below = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(dark ? below : below | light);
    }

    // On the decor view, so the background sits where the window has it, behind the system bars too
    private void cover() {
        covered = true;
        TypedArray attributes = getTheme().obtainStyledAttributes(new int[]{android.R.attr.windowBackground});
        cover = new View(this);
        cover.setBackground(attributes.getDrawable(0));
        attributes.recycle();
        ((ViewGroup) getWindow().getDecorView()).addView(cover,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // mobile_jfx.c, from JavaFX's render thread after its first frame went to the surface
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

    // MobileFxPlatform in the image, from its FX thread: an OrientationLock's order. A rotation keeps the
    // activity if orientation and screenSize are in its configChanges. Unlocked, the sensor turns the app as
    // the phone is held, which a phone lying flat is not, so that one goes back to portrait if the app was before.
    static void setOrientationLock(final int lock) {
        final FxActivity activity = instance;
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (lock != LOCK_NONE) {
                    if (activity.orientationLock == LOCK_NONE) {
                        activity.portraitBeforeLock = activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
                        activity.heldDegrees = OrientationEventListener.ORIENTATION_UNKNOWN;
                        activity.held.enable();
                    }
                    activity.orientationLock = lock;
                    activity.setRequestedOrientation(requestedOrientationOf(lock));
                    return;
                }
                activity.orientationLock = LOCK_NONE;
                activity.held.disable();
                if (activity.portraitBeforeLock && activity.heldDegrees == OrientationEventListener.ORIENTATION_UNKNOWN) {
                    activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                }
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
        });
    }

    // Android's landscape is the phone turned to the left, the reverse one to the right
    private static int requestedOrientationOf(int lock) {
        switch (lock) {
            case LOCK_PORTRAIT: return ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
            case LOCK_PORTRAIT_UPSIDE_DOWN: return ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT;
            case LOCK_LANDSCAPE_LEFT: return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            case LOCK_LANDSCAPE_RIGHT: return ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
            case LOCK_LANDSCAPE: return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            case LOCK_ALL: return ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR;
            default: return ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        }
    }

    // MobileFxPlatform in the image, from its FX thread: 1 dark, 0 light, -1 as the system
    static void appDark(final int dark) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                appDark = dark;
                FxActivity activity = instance;
                if (activity != null) {
                    activity.showBarIcons(activity.getResources().getConfiguration());
                }
            }
        });
    }

    // MobileFxPlatform in the image, from its FX thread
    static void keepScreenOn(final boolean on) {
        final FxActivity activity = instance;
        if (activity == null) {
            return;
        }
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

    // TextInput in the image, from its FX thread: a keyboard that starts on the state it sent before, or none
    static void textInput(int kind) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.textInput(kind);
        }
    }

    // TextInput in the image, from its FX thread, when the user may have closed the keyboard
    static void textShow() {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.textShow();
        }
    }

    // TextInput in the image, from its FX thread: what the node has now, where nothing is composed. The
    // keyboard starts over if that takes away its text or what it composes, and is told about a selection
    // it did not make
    static void textState(int version, String state, int selectionStart, int selectionEnd) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.textInput.textState(version, state, selectionStart, selectionEnd);
        }
    }

    // AndroidVsync in the image, from JavaFX's threads: a pulse in every frame of the display while on
    static void frames(boolean on) {
        FxFrameCounter.frames(on);
    }

    // FrameCounter in the image, from its FX thread
    static void frameCounter(boolean on) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.counter.frameCounter(on);
        }
    }

    // MobileFxPlatform in the image, from its FX thread, when a system back found the app at its root
    static void moveToBack() {
        final FxActivity activity = instance;
        if (activity == null) {
            return;
        }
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
        if (activity == null) {
            return;
        }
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
        observed = true;
        content = findViewById(android.R.id.content);

        // a rotation lays the content out again
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                sendSafeArea(false);
            }
        });

        // The safe area again on every insets dispatch, also one without a layout of the content. The decor's own
        // handling runs first, a listener that replaced it lost the navigation bar's inset on Android 16
        final View decor = getWindow().getDecorView();
        decor.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                WindowInsets applied = view.onApplyWindowInsets(insets);
                sendSafeArea(false);
                return applied;
            }
        });

        // The keyboard as it starts to move. On the decor view, as its content root consumes the insets
        // before they reach the content view
        if (Build.VERSION.SDK_INT >= 30) {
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
    private void sendSafeArea(final boolean always) {
        View decor = getWindow().getDecorView();
        WindowInsets insets = decor.getRootWindowInsets();
        if (insets == null) {
            // not attached yet, a posted runnable waits for it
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
        content.getLocationInWindow(location);
        double[] values = {
                Math.max(0, top - location[1]) / density,
                Math.max(0, right - (decor.getWidth() - location[0] - content.getWidth())) / density,
                Math.max(0, bottom - (decor.getHeight() - location[1] - content.getHeight())) / density,
                Math.max(0, left - location[0]) / density
        };
        if (always || !Arrays.equals(values, lastSafeArea)) {
            lastSafeArea = values;
            logSafeArea(insets, values);
            nativeSafeArea(values[0], values[1], values[2], values[3]);
        }
        counter.followSafeArea();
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
            new Launch(application).start();
        }
    }

    // Static, as it lives as long as the application and would keep this activity otherwise. No lambda,
    // android.jar has no LambdaMetafactory for javac to compile one against
    private static final class Launch extends Thread {

        Launch(String name) {
            super("fx-launch");
            this.name = name;
        }

        @Override
        public void run() {
            if (nativeLaunch(name) != 0) {
                // Crashes the app instead of leaving it on the launch cover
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
        nativeSetSurface(holder.getSurface(), density);
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        nativeSetSurface(null, density);
    }

    // Glass sizes its screen from the ANativeWindow at the time of the request (nativeBridge.c), which right
    // after a rotation can still report the old buffer. The second request is meant to catch the new size,
    // the delay is not measured
    @Override
    public void surfaceRedrawNeeded(SurfaceHolder holder) {
        nativeRedraw();
        getWindow().getDecorView().postDelayed(new Runnable() {
            @Override
            public void run() {
                nativeRedraw();
            }
        }, REDRAW_AGAIN_MILLIS);
    }

    final class FxView extends SurfaceView {

        FxView() {
            super(FxActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            sendTouch(event);
            return true;
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            // back, volume and the like are not for JavaFX
            if (event.isSystem()) {
                return super.dispatchKeyEvent(event);
            }
            sendKey(event);
            return true;
        }

        @Override
        public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            return FxReader.readerOn || reader.hasElements() ? reader : super.getAccessibilityNodeProvider();
        }

        // TalkBack's exploring finger, which does not reach JavaFX while it runs
        @Override
        public boolean dispatchHoverEvent(MotionEvent event) {
            if (!FxReader.readerOn) {
                return super.dispatchHoverEvent(event);
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_MOVE:
                    reader.hover(reader.at(event.getX(), event.getY()));
                    return true;
                case MotionEvent.ACTION_HOVER_EXIT:
                    reader.hover(AccessibilityNodeProvider.HOST_VIEW_ID);
                    return true;
                default:
                    return super.dispatchHoverEvent(event);
            }
        }

        // TextView's own: back ends a selection before the keyboard sees it, which stays up
        @Override
        public boolean onKeyPreIme(int keyCode, KeyEvent event) {
            if (keyCode != KeyEvent.KEYCODE_BACK || FxTextInput.textKind == FxTextInput.TEXT_NONE
                    || Selection.getSelectionStart(FxTextInput.text) == Selection.getSelectionEnd(FxTextInput.text)) {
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
        public int getAutofillType() {
            return textInput.getAutofillType();
        }

        @Override
        public AutofillValue getAutofillValue() {
            return textInput.getAutofillValue();
        }

        @Override
        public void autofill(AutofillValue value) {
            textInput.autofill(value);
        }

    }

    // A key of a hardware keyboard, or one that the software keyboard sends instead of editing the text.
    // The software keyboard's backspace and characters are edits like its others. JavaFX gets the rest
    // as keys, and the editor then gets from TextInput what they did to the node.
    private void sendKey(KeyEvent event) {
        Editable text = FxTextInput.text;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int selectionStart = Selection.getSelectionStart(text);
        int selectionEnd = Selection.getSelectionEnd(text);
        int character = event.getUnicodeChar();
        boolean typed = character >= ' ' && (character & KeyCharacterMap.COMBINING_ACCENT) == 0
                && !event.isCtrlPressed() && !event.isAltPressed() && !event.isMetaPressed();
        boolean software = FxTextInput.textKind != FxTextInput.TEXT_NONE && event.getDeviceId() == KeyCharacterMap.VIRTUAL_KEYBOARD;
        if (software && selectionStart >= 0 && (typed || event.getKeyCode() == KeyEvent.KEYCODE_DEL && selectionEnd > 0)) {
            if (down && typed) {
                text.replace(Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd), new String(Character.toChars(character)));
                textInput.sendText();
            } else if (down && selectionStart != selectionEnd) {
                text.delete(Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd));
                textInput.sendText();
            } else if (down) {
                text.delete(selectionEnd - Character.charCount(Character.codePointBefore(text, selectionEnd)), selectionEnd);
                textInput.sendText();
            }
            return;
        }

        // what the keyboard edited in the same batch comes first, as its correction of the last word before Enter
        textInput.sendText();
        int key = glassKey(event.getKeyCode());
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

    // Android's key as glass's VK, 0 for one that JavaFX only gets the character of
    private static int glassKey(int keyCode) {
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

    // The finger that went down first, which JavaFX's mouse follows, as the system sampled it for MobileFxPlatform
    // in the image: every sample of a batch with its own time and its place in dp, where glass gets the newest
    // one in whole dp. Its lift counts when no finger stays down, as the mouse goes on with one that does
    private void sendSamples(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            sampledPointer = event.getPointerId(0);
            nativeTouchSample(TOUCH_PRESS, eventNanos(event), event.getX() / density, event.getY() / density);
            return;
        }
        int index = event.findPointerIndex(sampledPointer);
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
                nativeTouchSample(TOUCH_MOVE, eventNanos(event), event.getX(index) / density, event.getY(index) / density);
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getActionIndex() == index) {
                    sampledPointer = MotionEvent.INVALID_POINTER_ID;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                sampledPointer = MotionEvent.INVALID_POINTER_ID;
                nativeTouchSample(TOUCH_LIFT, eventNanos(event), event.getX(index) / density, event.getY(index) / density);
                break;
            default:
                break;
        }
    }

    // On the clock of SystemClock.uptimeMillis, in whole milliseconds before Android 14
    private static long eventNanos(MotionEvent event) {
        return Build.VERSION.SDK_INT >= 34 ? event.getEventTimeNanos() : event.getEventTime() * NANOS_PER_MILLI;
    }

    // Logical coordinates, as Monocle's AndroidScreen is the window's pixels over the density
    private void sendTouch(MotionEvent event) {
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

    // ScreenReader in the image, from its FX thread: reports whether TalkBack explores by touch now and each change
    static void readerObserve() {
        FxActivity activity = instance;
        if (activity != null) {
            activity.reader.readerObserve();
        }
    }

    // ScreenReader in the image, from its FX thread: the elements of the scene, one per line
    static void readerTree(String encoded) {
        FxActivity activity = instance;
        if (activity != null) {
            activity.reader.readerTree(encoded);
        }
    }

    // Blocks for the lifetime of the application, nonzero when it could not be launched
    private static native int nativeLaunch(String applicationClass);

    private static native void nativeSetSurface(Surface surface, float density);

    private static native void nativeRedraw();

    private static native void nativeTouch(int count, int[] actions, int[] ids, int[] xs, int[] ys);

    // The time on the clock of SystemClock.uptimeMillis, the place in dp
    private static native void nativeTouchSample(int phase, long nanos, double x, double y);

    // Type, key and modifiers as in com.sun.glass.events.KeyEvent
    static native void nativeKey(int type, int key, char[] chars, int modifiers);

    // UTF-16, with the version of the state from the image that the edit was made on
    static native void nativeTextEdited(int basedOn, String text, int selectionStart, int selectionEnd,
                                        int composingStart, int composingEnd);

    private static native void nativeSafeArea(double top, double right, double bottom, double left);

    private static native void nativeKeyboard(double height, double seconds, double x1, double y1, double x2, double y2);

    private static native void nativeBack();

    static native void nativeTextBack();

    static native void nativeVsync();

    // presents in the upper half, pulses in the lower, each since the last call
    static native long nativeFrames();

    static native void nativeReader(boolean on);

    // The action as in ScreenReader of the image
    static native void nativeReaderAction(int id, int action);

    private static boolean launched;
    private static volatile FxActivity instance; // null after a finish until the next onCreate, the image's calls then have no window to go to
    private static boolean observed; // UI thread only, the image asked for the window's reports, which every activity sends
    private static int appDark = -1; // 1 dark, 0 light, -1 as the system. Main thread, kept when the activity starts again
    private static View cover; // UI thread only
    private static boolean covered;
    private String application;

    float density;
    FxView view;
    private final FxTextInput textInput = new FxTextInput(this);
    private final FxReader reader = new FxReader(this);
    private final FxFrameCounter counter = new FxFrameCounter(this);

    // UI thread only
    private boolean observing;
    View content;
    double[] lastSafeArea;
    private double lastKeyboard;
    private boolean keyboardMoving;
    private OrientationEventListener held; // ORIENTATION_UNKNOWN while flat
    private int heldDegrees;
    private boolean portraitBeforeLock;
    private int orientationLock = LOCK_NONE;
    private int sampledPointer = MotionEvent.INVALID_POINTER_ID; // the id of the finger whose samples go to the image

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String TAG = "mobile-platform";
    private static final long REDRAW_AGAIN_MILLIS = 100;
    private static final long NANOS_PER_MILLI = 1000000;

    // MobileFxPlatform in the image
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_MOVE = 1;
    private static final int TOUCH_LIFT = 2;

    // MobileFxPlatform.OrientationLock in the image
    private static final int LOCK_NONE = 0;
    private static final int LOCK_PORTRAIT = 1;
    private static final int LOCK_PORTRAIT_UPSIDE_DOWN = 2;
    private static final int LOCK_LANDSCAPE_LEFT = 3;
    private static final int LOCK_LANDSCAPE_RIGHT = 4;
    private static final int LOCK_LANDSCAPE = 5;
    private static final int LOCK_ALL = 6;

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
