package us.hebi.graalvm.mobile.platform.jfx.android;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.Selection;
import android.text.Spanned;
import android.text.TextWatcher;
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
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import us.hebi.graalvm.mobile.platform.android.MobileHost;

import java.util.Arrays;
import java.util.List;

/**
 * Hosts a JavaFX application of a native-image built library: one SurfaceView that glass renders
 * into and that forwards its touches and keys, the software keyboard for the node that takes
 * text, and the reports of the window that MobileFxPlatform in the image turns into properties.
 * An app declares it in its manifest with the meta-data
 * {@value #APPLICATION} for the Application subclass and needs no code of its own. The library is
 * the one MobileHost finds, unless the activity names another in {@value #LIBRARY}. The window
 * reaches below the system bars and a display cutout on every Android version, as it does since
 * Android 15, so the application keeps what matters inside MobileFxPlatform's safe area. It covers the
 * window with the window background of its theme until JavaFX rendered its first frame, as the
 * SurfaceView shows black until then.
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

    // with uiMode in the configChanges, otherwise the activity starts again
    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        showBarIcons(configuration);
    }

    // What Android 15 does by itself for an app that targets it. The navigation bar keeps the scrim the
    // system gives its three buttons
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
        }
    }

    // Dark icons unless the system is set to its dark appearance, which is what the application's scene
    // is expected to follow. Before Android 11 the same flags also lay the window out below the bars
    private void showBarIcons(Configuration configuration) {
        boolean dark = (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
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

    // AndroidLaunchScreen in the image, from JavaFX's render thread after its first frame
    static void hideLaunchScreen() {
        instance.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (cover != null) {
                    ((ViewGroup) cover.getParent()).removeView(cover);
                    cover = null;
                }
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

    // AndroidTextInput in the image, from its FX thread
    static void showKeyboard(final boolean shown) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                InputMethodManager keyboards = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (shown) {
                    activity.view.requestFocus();
                    // another node has the focus, whose text is not the one typed so far
                    keyboards.restartInput(activity.view);
                    keyboards.showSoftInput(activity.view, 0);
                } else {
                    keyboards.hideSoftInputFromWindow(activity.view.getWindowToken(), 0);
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

    // After a rotation the window still says its old size and glass draws into a buffer of that size.
    // Both are new with the next buffer, so glass is asked again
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

    private final class FxView extends SurfaceView {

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
        public InputConnection onCreateInputConnection(EditorInfo attributes) {
            attributes.inputType = InputType.TYPE_CLASS_TEXT;
            // no editor of the keyboard's own over the app in landscape
            attributes.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN;
            typed = new TypedText(this);
            return typed;
        }

    }

    /**
     * What the software keyboard typed since it last connected. It edits this text, with its
     * predictions and corrections, and JavaFX gets every change as keys: backspaces for what went
     * away from the end and the characters that came. That fits while JavaFX's caret is behind
     * what was typed, so a touch or another key makes the keyboard start with an empty text again.
     */
    private final class TypedText extends BaseInputConnection implements TextWatcher {

        TypedText(View view) {
            super(view, true);
            getEditable().setSpan(this, 0, 0, Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        }

        // JavaFX takes a new line as the key only
        @Override
        public boolean commitText(CharSequence text, int newCursorPosition) {
            if (text != null && "\n".contentEquals(text)) {
                sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
                sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
                return true;
            }
            return super.commitText(text, newCursorPosition);
        }

        // Keyboards delete this way instead of sending the key, also what was there before they connected
        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            for (int i = Math.max(0, Selection.getSelectionStart(getEditable())); i < beforeLength; i++) {
                sendBackspace();
            }
            return super.deleteSurroundingText(beforeLength, afterLength);
        }

        void deleteLast() {
            Editable text = getEditable();
            text.delete(text.length() - Character.charCount(Character.codePointBefore(text, text.length())), text.length());
        }

        @Override
        public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            before = text.toString();
        }

        @Override
        public void onTextChanged(CharSequence text, int start, int removed, int count) {
            String now = text.toString();
            int same = 0;
            int shorter = Math.min(before.length(), now.length());
            while (same < shorter && before.charAt(same) == now.charAt(same)) {
                same++;
            }
            if (same > 0 && Character.isHighSurrogate(now.charAt(same - 1))) {
                same--;
            }
            for (int i = before.codePointCount(same, before.length()); i > 0; i--) {
                sendBackspace();
            }
            if (same < now.length()) {
                nativeKey(KEY_TYPED, 0, now.substring(same).toCharArray(), 0);
            }
        }

        @Override
        public void afterTextChanged(Editable text) {
        }

        private void sendBackspace() {
            nativeKey(KEY_PRESS, VK_BACKSPACE, NO_CHARS, 0);
            nativeKey(KEY_RELEASE, VK_BACKSPACE, NO_CHARS, 0);
        }

        private String before = "";

    }

    private void startOver() {
        if (typed != null && typed.getEditable().length() > 0) {
            typed = null;
            ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(view);
        }
    }

    // A key of a hardware keyboard, or one that the software keyboard sends instead of editing its text
    private void sendKey(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (event.getKeyCode() == KeyEvent.KEYCODE_DEL && typed != null && typed.getEditable().length() > 0) {
            if (down) {
                typed.deleteLast();
            }
            return;
        }
        if (down) {
            startOver();
        }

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
            int character = event.getUnicodeChar();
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

    // Logical coordinates in whole dp
    private void sendTouch(MotionEvent event) {
        int actionCode = event.getActionMasked();
        if (actionCode == MotionEvent.ACTION_DOWN) {
            startOver();
        }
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

    // Type, key and modifiers as in com.sun.glass.events.KeyEvent
    private static native void nativeKey(int type, int key, char[] chars, int modifiers);

    private static native void nativeSafeArea(double top, double right, double bottom, double left);

    private static native void nativeKeyboard(double height, double seconds, double x1, double y1, double x2, double y2);

    private static native void nativeBack();

    private static boolean launched;
    private static volatile FxActivity instance;
    private static View cover; // UI thread only
    private static boolean covered;
    private String application;
    private float density;
    private FxView view;
    private TypedText typed; // UI thread only

    // UI thread only
    private boolean observing;
    private View content;
    private double[] lastSafeArea;
    private double lastKeyboard;
    private boolean keyboardMoving;
    private OrientationEventListener held; // ORIENTATION_UNKNOWN while flat
    private int heldDegrees;
    private boolean portraitBeforeLock;

    private static final long REDRAW_AGAIN_MILLIS = 100;

    // com.sun.glass.events.KeyEvent
    private static final int KEY_PRESS = 111;
    private static final int KEY_RELEASE = 112;
    private static final int KEY_TYPED = 113;
    private static final int MODIFIER_SHIFT = 1;
    private static final int MODIFIER_CONTROL = 1 << 2;
    private static final int MODIFIER_ALT = 1 << 3;
    private static final int MODIFIER_WINDOWS = 1 << 4;
    private static final int VK_BACKSPACE = 0x08;
    private static final char[] NO_CHARS = {};

}
