package us.hebi.mobile.ui.host.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.Selection;
import android.util.Log;
import android.view.Choreographer;
import android.view.DisplayCutout;
import android.view.Gravity;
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
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.autofill.AutofillManager;
import android.view.autofill.AutofillValue;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.CompletionInfo;
import android.view.inputmethod.CorrectionInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import us.hebi.mobile.platform.android.MobileHost;

import java.util.ArrayList;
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
 * it go to the open listeners of MobilePlatform, for which it needs the launchMode singleTask: a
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
        boolean observing = instance != null && instance.observing;
        instance = this;
        if (observing) {
            observe();
        }
        backEndsSelection();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        MobileHost.opened(intent);
    }

    // The orientation sensor of a landscape lock runs while the app is seen
    @Override
    protected void onStart() {
        super.onStart();
        if (landscapeLocked) {
            held.enable();
        }
    }

    @Override
    protected void onStop() {
        held.disable();
        super.onStop();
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
                activity.landscapeLocked = locked;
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

    // MobileFxPlatform in the image, from its FX thread: 1 dark, 0 light, -1 as the system
    static void appDark(final int dark) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                appDark = dark;
                activity.showBarIcons(activity.getResources().getConfiguration());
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

    // TextInput in the image, from its FX thread: a keyboard that starts on the state it sent before, or none
    static void textInput(final int kind) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textKind = kind;
                activity.backEndsSelection();
                activity.offerAutofill();
                InputMethodManager keyboards = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (kind == TEXT_NONE) {
                    keyboards.hideSoftInputFromWindow(activity.view.getWindowToken(), 0);
                    return;
                }
                activity.view.requestFocus();
                keyboards.restartInput(activity.view);
                keyboards.showSoftInput(activity.view, 0);
            }
        });
    }

    // TextInput in the image, from its FX thread, when the user may have closed the keyboard
    static void textShow() {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (textKind != TEXT_NONE) {
                    activity.view.requestFocus();
                    ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(activity.view, 0);
                }
            }
        });
    }

    // TextInput in the image, from its FX thread: what the node has now, where nothing is composed. The
    // keyboard starts over if that takes away its text or what it composes, and is told about a selection
    // it did not make
    static void textState(final int version, final String state, final int selectionStart, final int selectionEnd) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textVersion = version;
                boolean kept = state.contentEquals(text) && BaseInputConnection.getComposingSpanStart(text) < 0;
                if (!kept) {
                    text.replace(0, text.length(), state);
                    BaseInputConnection.removeComposingSpans(text);
                }
                Selection.setSelection(text, Math.min(selectionStart, text.length()), Math.min(selectionEnd, text.length()));
                sentText = state;
                sentSelectionStart = Selection.getSelectionStart(text);
                sentSelectionEnd = Selection.getSelectionEnd(text);
                sentComposingStart = BaseInputConnection.getComposingSpanStart(text);
                sentComposingEnd = BaseInputConnection.getComposingSpanEnd(text);
                activity.backEndsSelection();
                if (textKind == TEXT_NONE) {
                    return;
                }
                InputMethodManager keyboards = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (kept) {
                    activity.tellKeyboard(keyboards);
                } else {
                    keyboards.restartInput(activity.view);
                }
            }
        });
    }

    private static int inputType(int kind) {
        switch (kind) {
            case TEXT_PASSWORD:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
            case TEXT_NUMBER:
            case TEXT_ONE_TIME_CODE:
                return InputType.TYPE_CLASS_NUMBER;
            case TEXT_DECIMAL:
                return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
            case TEXT_SIGNED_DECIMAL:
                return InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;
            case TEXT_PHONE:
                return InputType.TYPE_CLASS_PHONE;
            case TEXT_EMAIL:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
            case TEXT_URL:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
            case TEXT_DATE:
                return InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE;
            case TEXT_CHARACTERS:
                return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;
            default:
                return InputType.TYPE_CLASS_TEXT;
        }
    }

    // The state the keyboard brought the editor to, for TextInput in the image to apply to the node
    private void sendText() {
        String state = text.toString();
        int selectionStart = Selection.getSelectionStart(text);
        int selectionEnd = Selection.getSelectionEnd(text);
        int composingStart = BaseInputConnection.getComposingSpanStart(text);
        int composingEnd = BaseInputConnection.getComposingSpanEnd(text);
        if (state.equals(sentText) && selectionStart == sentSelectionStart && selectionEnd == sentSelectionEnd
                && composingStart == sentComposingStart && composingEnd == sentComposingEnd) {
            return;
        }
        sentText = state;
        sentSelectionStart = selectionStart;
        sentSelectionEnd = selectionEnd;
        sentComposingStart = composingStart;
        sentComposingEnd = composingEnd;
        nativeTextEdited(textVersion, state, Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd),
                Math.min(composingStart, composingEnd), Math.max(composingStart, composingEnd));
        tellKeyboard((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE));
        backEndsSelection();
    }

    // The autofill service's code from a message for a one-time code, the phone number from the contact card for a
    // phone number. The view keeps the focus from field to field, so it enters and leaves autofill itself
    private void offerAutofill() {
        AutofillManager autofill = getSystemService(AutofillManager.class);
        if (autofill == null) {
            return;
        }
        if (autofilled()) {
            view.setAutofillHints(textKind == TEXT_PHONE ? View.AUTOFILL_HINT_PHONE : AUTOFILL_HINT_SMS_OTP);
            autofill.notifyViewEntered(view);
        } else {
            autofill.notifyViewExited(view);
        }
    }

    private static boolean autofilled() {
        return textKind == TEXT_ONE_TIME_CODE || textKind == TEXT_PHONE;
    }

    // onKeyPreIme's on Android 13 and later, whose back reaches no key handler with enableOnBackInvokedCallback.
    // Above the keyboard's own callback, which hides it
    private void backEndsSelection() {
        boolean selected = textKind != TEXT_NONE && Selection.getSelectionStart(text) != Selection.getSelectionEnd(text);
        if (Build.VERSION.SDK_INT < 33 || selected == (selectionBack != null)) {
            return;
        }
        if (selected) {
            selectionBack = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    nativeTextBack();
                }
            };
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, selectionBack);
        } else {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(selectionBack);
            selectionBack = null;
        }
    }

    // What an editor owes the keyboard after every change, whoever made it
    private void tellKeyboard(InputMethodManager keyboards) {
        keyboards.updateSelection(view, sentSelectionStart, sentSelectionEnd, sentComposingStart, sentComposingEnd);
        if (extracting) {
            keyboards.updateExtractedText(view, extractedToken, extractedText());
        }
    }

    private static ExtractedText extractedText() {
        ExtractedText extracted = new ExtractedText();
        extracted.text = text.toString();
        extracted.partialStartOffset = -1;
        extracted.partialEndOffset = -1;
        extracted.selectionStart = Selection.getSelectionStart(text);
        extracted.selectionEnd = Selection.getSelectionEnd(text);
        return extracted;
    }

    // AndroidVsync in the image, from JavaFX's threads: a pulse in every frame of the display while on
    static void frames(final boolean on) {
        instance.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (on) {
                    Choreographer.getInstance().postFrameCallback(FRAME);
                } else {
                    Choreographer.getInstance().removeFrameCallback(FRAME);
                }
            }
        });
    }

    // FrameCounter in the image, from its FX thread
    static void frameCounter(final boolean on) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.showFrameCounter(on);
            }
        });
    }

    // In a window of its own over the activity's, so a new count redraws the label and never JavaFX's surface.
    // Added once the decor view is attached, whose window is the label's parent
    private void showFrameCounter(boolean on) {
        if (!on) {
            if (frameCounter != null) {
                frameCounter.removeCallbacks(countFrames);
                getWindowManager().removeView(frameCounter);
                frameCounter = null;
            }
            return;
        }
        if (frameCounter != null) {
            return;
        }
        frameCounter = new TextView(this);
        frameCounter.setTextColor(Color.WHITE);
        frameCounter.setBackgroundColor(0x99000000);
        frameCounter.setTextSize(12);
        int padding = Math.round(4 * density);
        frameCounter.setPadding(2 * padding, padding, 2 * padding, padding);
        final View decor = getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                if (frameCounter == null || frameCounter.getParent() != null) {
                    return;
                }
                WindowManager.LayoutParams attributes = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                        PixelFormat.TRANSLUCENT);
                attributes.token = decor.getWindowToken();
                attributes.gravity = Gravity.TOP | Gravity.END;
                placeFrameCounter(attributes);
                getWindowManager().addView(frameCounter, attributes);
                nativeFrames();
                framesMillis = SystemClock.uptimeMillis();
                frameCounter.setText("- fps (- pulses/s)");
                frameCounter.postDelayed(countFrames, COUNT_MILLIS);
            }
        });
    }

    // Whether the frame counter's place changed, which follows the safe area and the content after a rotation
    private boolean placeFrameCounter(WindowManager.LayoutParams attributes) {
        double[] safe = lastSafeArea != null ? lastSafeArea : new double[4];
        int[] location = new int[2];
        content.getLocationInWindow(location);
        int x = getWindow().getDecorView().getWidth() - location[0] - content.getWidth() + (int) Math.round((safe[1] + COUNTER_RIGHT) * density);
        int y = location[1] + (int) Math.round((safe[0] + COUNTER_TOP) * density);
        boolean moved = x != attributes.x || y != attributes.y;
        attributes.x = x;
        attributes.y = y;
        return moved;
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
        if (frameCounter != null && frameCounter.getParent() != null) {
            WindowManager.LayoutParams attributes = (WindowManager.LayoutParams) frameCounter.getLayoutParams();
            if (placeFrameCounter(attributes)) {
                getWindowManager().updateViewLayout(frameCounter, attributes);
            }
        }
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
            final String name = application;
            // No lambda, android.jar has no LambdaMetafactory for javac to compile one against
            new Thread("fx-launch") {
                @Override
                public void run() {
                    if (nativeLaunch(name) != 0) {
                        // Crashes the app instead of leaving it on the launch cover
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                throw new RuntimeException("Could not launch the JavaFX application " + name + ", the log has why");
                            }
                        });
                    }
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
        public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            return readerOn || reader.hasElements() ? reader : super.getAccessibilityNodeProvider();
        }

        // TalkBack's exploring finger, which does not reach JavaFX while it runs
        @Override
        public boolean dispatchHoverEvent(MotionEvent event) {
            if (!readerOn) {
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
            if (keyCode != KeyEvent.KEYCODE_BACK || textKind == TEXT_NONE || Selection.getSelectionStart(text) == Selection.getSelectionEnd(text)) {
                return super.onKeyPreIme(keyCode, event);
            }
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                nativeTextBack();
            }
            return true;
        }

        @Override
        public InputConnection onCreateInputConnection(EditorInfo attributes) {
            if (textKind == TEXT_NONE) {
                return null;
            }
            extracting = false;
            attributes.inputType = inputType(textKind);
            // no editor of the keyboard's own over the app in landscape
            attributes.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN;
            attributes.initialSelStart = Selection.getSelectionStart(text);
            attributes.initialSelEnd = Selection.getSelectionEnd(text);
            // the keyboard suggests from the words around the caret before it asks for them, a long text only near the caret
            if (Build.VERSION.SDK_INT >= 30) {
                int from = Math.max(0, Math.min(attributes.initialSelStart, attributes.initialSelEnd) - SURROUNDING_CHARS);
                int to = Math.min(text.length(), Math.max(attributes.initialSelStart, attributes.initialSelEnd) + SURROUNDING_CHARS);
                attributes.setInitialSurroundingSubText(text.subSequence(from, to), from);
            }
            TextConnection connection = new TextConnection(this);
            attributes.initialCapsMode = connection.getCursorCapsMode(attributes.inputType);
            return connection;
        }

        // Autofill only for a one-time code and a phone number, nothing else of the app is offered or saved
        @Override
        public int getAutofillType() {
            return autofilled() ? AUTOFILL_TYPE_TEXT : AUTOFILL_TYPE_NONE;
        }

        @Override
        public AutofillValue getAutofillValue() {
            return autofilled() ? AutofillValue.forText(text.toString()) : null;
        }

        @Override
        public void autofill(AutofillValue value) {
            if (autofilled() && value.isText()) {
                text.replace(0, text.length(), value.getTextValue());
                BaseInputConnection.removeComposingSpans(text);
                Selection.setSelection(text, text.length());
                sendText();
                ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).restartInput(this);
            }
        }

    }

    /**
     * The editor the software keyboard works on: the text, selection and composed text of the
     * node that has the focus in JavaFX, as TextInput in the image sent them. The keyboard edits
     * it with its predictions and corrections, and every state it leaves behind goes back to the
     * image, at the end of a batch if the keyboard makes one.
     */
    private final class TextConnection extends BaseInputConnection {

        TextConnection(View view) {
            super(view, true);
        }

        @Override
        public Editable getEditable() {
            return text;
        }

        // The whole text with the absolute place of the caret, which the keyboard can ask to be kept told of
        @Override
        public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
            if ((flags & GET_EXTRACTED_TEXT_MONITOR) != 0 && request != null) {
                extracting = true;
                extractedToken = request.token;
            }
            return extractedText();
        }

        @Override
        public boolean beginBatchEdit() {
            batches++;
            return true;
        }

        @Override
        public boolean endBatchEdit() {
            if (batches > 0 && --batches == 0) {
                sendText();
            }
            return batches > 0;
        }

        private boolean edited(boolean result) {
            if (batches == 0) {
                sendText();
            }
            return result;
        }

        // JavaFX takes a new line as the key, which is the action of a text field
        @Override
        public boolean commitText(CharSequence committed, int newCursorPosition) {
            if (committed != null && "\n".contentEquals(committed)) {
                sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
                sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
                return true;
            }
            return edited(super.commitText(committed, newCursorPosition));
        }

        @Override
        public boolean commitCompletion(CompletionInfo completion) {
            return edited(super.commitCompletion(completion));
        }

        @Override
        public boolean commitCorrection(CorrectionInfo correction) {
            return edited(super.commitCorrection(correction));
        }

        @Override
        public boolean setComposingText(CharSequence composing, int newCursorPosition) {
            return edited(super.setComposingText(composing, newCursorPosition));
        }

        @Override
        public boolean setComposingRegion(int start, int end) {
            return edited(super.setComposingRegion(start, end));
        }

        @Override
        public boolean finishComposingText() {
            return edited(super.finishComposingText());
        }

        @Override
        public boolean setSelection(int start, int end) {
            return edited(super.setSelection(start, end));
        }

        // A node that does not tell its text has more before the caret than the editor knows of
        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            for (int i = Math.max(0, Selection.getSelectionStart(text)); i < beforeLength; i++) {
                nativeKey(KEY_PRESS, VK_BACKSPACE, NO_CHARS, 0);
                nativeKey(KEY_RELEASE, VK_BACKSPACE, NO_CHARS, 0);
            }
            return edited(super.deleteSurroundingText(beforeLength, afterLength));
        }

        @Override
        public boolean deleteSurroundingTextInCodePoints(int beforeLength, int afterLength) {
            return edited(super.deleteSurroundingTextInCodePoints(beforeLength, afterLength));
        }

        private int batches;

    }

    // A key of a hardware keyboard, or one that the software keyboard sends instead of editing the text.
    // The software keyboard's backspace and characters are edits like its others. JavaFX gets the rest
    // as keys, and the editor then gets from TextInput what they did to the node.
    private void sendKey(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int selectionStart = Selection.getSelectionStart(text);
        int selectionEnd = Selection.getSelectionEnd(text);
        int character = event.getUnicodeChar();
        boolean typed = character >= ' ' && (character & KeyCharacterMap.COMBINING_ACCENT) == 0
                && !event.isCtrlPressed() && !event.isAltPressed() && !event.isMetaPressed();
        boolean software = textKind != TEXT_NONE && event.getDeviceId() == KeyCharacterMap.VIRTUAL_KEYBOARD;
        if (software && selectionStart >= 0 && (typed || event.getKeyCode() == KeyEvent.KEYCODE_DEL && selectionEnd > 0)) {
            if (down && typed) {
                text.replace(Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd), new String(Character.toChars(character)));
                sendText();
            } else if (down && selectionStart != selectionEnd) {
                text.delete(Math.min(selectionStart, selectionEnd), Math.max(selectionStart, selectionEnd));
                sendText();
            } else if (down) {
                text.delete(selectionEnd - Character.charCount(Character.codePointBefore(text, selectionEnd)), selectionEnd);
                sendText();
            }
            return;
        }

        // what the keyboard edited in the same batch comes first, as its correction of the last word before Enter
        sendText();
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
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                final AccessibilityManager manager = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
                manager.addTouchExplorationStateChangeListener(new AccessibilityManager.TouchExplorationStateChangeListener() {
                    @Override
                    public void onTouchExplorationStateChanged(boolean enabled) {
                        readerOn = enabled;
                        nativeReader(enabled);
                    }
                });
                readerOn = manager.isTouchExplorationEnabled();
                nativeReader(readerOn);
            }
        });
    }

    // ScreenReader in the image, from its FX thread: the elements of the scene, one per line
    static void readerTree(final String encoded) {
        final FxActivity activity = instance;
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                activity.reader.take(encoded);
            }
        });
    }

    /**
     * The nodes of the JavaFX scene that the image sent, as virtual views of the surface: TalkBack reads them,
     * moves its focus over them by swipes and touch, and its double tap runs the node's action in the image.
     */
    private final class Reader extends AccessibilityNodeProvider {

        void take(String encoded) {
            List<ReaderElement> taken = new ArrayList<ReaderElement>();
            String pane = null;
            for (String line : encoded.split("\n")) {
                String[] fields = line.split("\t", -1);
                if (fields.length >= 9) {
                    taken.add(new ReaderElement(fields));
                } else if (fields.length == 2 && fields[0].equals("pane")) {
                    pane = fields[1];
                }
            }
            ReaderElement before = find(focused);
            List<ReaderElement> previous = elements;
            elements = taken;
            ReaderElement after = find(focused);
            if (after == null) {
                focused = HOST_VIEW_ID;
            }
            send(HOST_VIEW_ID, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE);
            // a new sheet, dialog, menu or page, whose title TalkBack says as Compose's pane appears
            if (pane != null && Build.VERSION.SDK_INT >= 28 && readerOn && view.getParent() != null) {
                AccessibilityEvent event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
                event.setPackageName(getPackageName());
                event.setSource(view);
                event.setClassName(view.getClass().getName());
                event.setContentChangeTypes(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED);
                event.getText().add(pane);
                view.getParent().requestSendAccessibilityEvent(view, event);
            }
            // TalkBack says the new state of the node it is on, as for a native switch
            if (before != null && after != null && (before.flags != after.flags || !before.value.equals(after.value))) {
                send(focused, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_STATE_DESCRIPTION);
            }
            // a live region that appeared, e.g. a snackbar's message, which TalkBack says as the new text of a live TextView
            for (ReaderElement element : taken) {
                boolean appeared = (element.flags & READER_LIVE) != 0;
                for (ReaderElement old : previous) {
                    appeared &= old.id != element.id;
                }
                if (appeared) {
                    send(element.id, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT);
                }
            }
        }

        // also without TalkBack, while the image keeps its tree going for a check
        boolean hasElements() {
            return !elements.isEmpty();
        }

        private ReaderElement find(int id) {
            for (ReaderElement element : elements) {
                if (element.id == id) {
                    return element;
                }
            }
            return null;
        }

        // The smallest one that holds the place, a menu's row over its full-screen "Dismiss popup", of equal ones
        // the last, which lies on top
        int at(float x, float y) {
            ReaderElement found = null;
            for (int i = elements.size() - 1; i >= 0; i--) {
                ReaderElement element = elements.get(i);
                if (x >= element.x * density && x < (element.x + element.width) * density
                        && y >= element.y * density && y < (element.y + element.height) * density
                        && (found == null || element.width * element.height < found.width * found.height)) {
                    found = element;
                }
            }
            return found == null ? HOST_VIEW_ID : found.id;
        }

        void hover(int id) {
            if (id == hovered) {
                return;
            }
            int left = hovered;
            hovered = id;
            if (id != HOST_VIEW_ID) {
                send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER, 0);
            }
            if (left != HOST_VIEW_ID) {
                send(left, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT, 0);
            }
        }

        @Override
        public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
            if (id == HOST_VIEW_ID) {
                AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(view);
                view.onInitializeAccessibilityNodeInfo(info);
                for (ReaderElement element : elements) {
                    info.addChild(view, element.id);
                }
                return info;
            }
            ReaderElement element = find(id);
            if (element == null) {
                return null;
            }
            AccessibilityNodeInfo info = AccessibilityNodeInfo.obtain(view, id);
            info.setPackageName(getPackageName());
            info.setParent(view);
            info.setClassName(element.className());
            boolean selected = (element.flags & READER_SELECTED) != 0;
            if (element.kind == KIND_TEXT_FIELD) {
                info.setText(element.value);
                info.setHintText(element.label);
                info.setEditable(true);
                info.setFocusable(true);
                info.setFocused((element.flags & READER_FOCUSED) != 0);
            } else {
                info.setText(element.label);
            }
            if (element.kind == KIND_SWITCH || element.kind == KIND_TOGGLE_BUTTON || element.kind == KIND_CHECK_BOX) {
                info.setCheckable(true);
                info.setChecked(selected);
                if (Build.VERSION.SDK_INT >= 30) {
                    info.setStateDescription(element.kind == KIND_SWITCH || element.kind == KIND_TOGGLE_BUTTON
                            ? (selected ? "On" : "Off") : (selected ? "Checked" : "Not checked"));
                }
            } else if (element.kind == KIND_RADIO_BUTTON) {
                info.setCheckable(true);
                info.setChecked(selected);
            } else {
                info.setSelected(selected);
            }
            // as Compose's delegate, which leaves out the actions of a disabled node, so TalkBack says "disabled"
            boolean enabled = (element.flags & READER_DISABLED) == 0;
            if ((element.kind == KIND_SLIDER || element.kind == KIND_SPINNER) && enabled) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            }
            if (element.kind == KIND_SLIDER || element.kind == KIND_SPINNER || element.kind == KIND_PROGRESS) {
                // the value as the state description, as Compose's Slider and ProgressIndicator, and TalkBack says
                // "Volume, 40%, seek control"
                if (Build.VERSION.SDK_INT >= 30) {
                    info.setStateDescription(element.value.isEmpty() ? null : element.value);
                } else {
                    info.setText(element.labelAndValue());
                }
            }
            if (element.kind != KIND_TEXT && element.kind != KIND_PROGRESS && enabled) {
                info.setClickable(true);
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
            }
            info.setEnabled(enabled);
            if (Build.VERSION.SDK_INT >= 28) {
                info.setHeading((element.flags & READER_HEADING) != 0);
            }
            // Compose's snackbar is a polite live region
            if ((element.flags & READER_LIVE) != 0) {
                info.setLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            }
            info.setVisibleToUser(true);
            info.setImportantForAccessibility(true);
            info.setScreenReaderFocusable(true);
            info.setAccessibilityFocused(id == focused);
            info.addAction(id == focused ? AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                    : AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
            Rect bounds = new Rect(Math.round(element.x * density), Math.round(element.y * density),
                    Math.round((element.x + element.width) * density), Math.round((element.y + element.height) * density));
            info.setBoundsInParent(bounds);
            int[] origin = new int[2];
            view.getLocationOnScreen(origin);
            bounds.offset(origin[0], origin[1]);
            info.setBoundsInScreen(bounds);
            return info;
        }

        @Override
        public boolean performAction(int id, int action, Bundle arguments) {
            if (id == HOST_VIEW_ID) {
                return view.performAccessibilityAction(action, arguments);
            }
            ReaderElement element = find(id);
            if (element == null) {
                return false;
            }
            boolean enabled = (element.flags & READER_DISABLED) == 0;
            switch (action) {
                case AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS:
                    if (focused == id) {
                        return false;
                    }
                    if (focused != HOST_VIEW_ID) {
                        send(focused, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED, 0);
                    }
                    focused = id;
                    view.invalidate();
                    send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED, 0);
                    return true;
                case AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS:
                    if (focused != id) {
                        return false;
                    }
                    focused = HOST_VIEW_ID;
                    view.invalidate();
                    send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED, 0);
                    return true;
                case AccessibilityNodeInfo.ACTION_CLICK:
                    if (!enabled) {
                        return false;
                    }
                    nativeReaderAction(id, READER_ACTIVATE);
                    send(id, AccessibilityEvent.TYPE_VIEW_CLICKED, 0);
                    return true;
                case AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:
                    if (!enabled) {
                        return false;
                    }
                    nativeReaderAction(id, READER_INCREMENT);
                    return true;
                case AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:
                    if (!enabled) {
                        return false;
                    }
                    nativeReaderAction(id, READER_DECREMENT);
                    return true;
                default:
                    return false;
            }
        }

        private void send(int id, int type, int changes) {
            if (!readerOn || view.getParent() == null) {
                return;
            }
            AccessibilityEvent event = AccessibilityEvent.obtain(type);
            event.setPackageName(getPackageName());
            if (id == HOST_VIEW_ID) {
                event.setSource(view);
                event.setClassName(view.getClass().getName());
            } else {
                ReaderElement element = find(id);
                event.setSource(view, id);
                if (element != null) {
                    event.setClassName(element.className());
                    event.getText().add(element.kind == KIND_TEXT_FIELD ? element.value : element.label);
                    event.setChecked((element.flags & READER_SELECTED) != 0);
                    event.setEnabled((element.flags & READER_DISABLED) == 0);
                }
            }
            if (changes != 0) {
                event.setContentChangeTypes(changes);
            }
            view.getParent().requestSendAccessibilityEvent(view, event);
        }

        // UI thread only
        private List<ReaderElement> elements = new ArrayList<ReaderElement>();
        private int focused = HOST_VIEW_ID; // the element with TalkBack's focus
        private int hovered = HOST_VIEW_ID; // under the exploring finger

    }

    // A line of ScreenReader's tree in the image: id, kind, flags, x, y, width, height in dp, label and value
    private static final class ReaderElement {

        ReaderElement(String[] fields) {
            id = Integer.parseInt(fields[0]);
            kind = Integer.parseInt(fields[1]);
            flags = Integer.parseInt(fields[2]);
            x = Float.parseFloat(fields[3]);
            y = Float.parseFloat(fields[4]);
            width = Float.parseFloat(fields[5]);
            height = Float.parseFloat(fields[6]);
            label = fields[7];
            value = fields[8];
        }

        // "Volume, 40%" below API 30, which has no state description, without the comma of a part that is empty,
        // e.g. an unnamed slider's
        String labelAndValue() {
            return label.isEmpty() ? value : value.isEmpty() ? label : label + ", " + value;
        }

        // What TalkBack names the role by
        String className() {
            switch (kind) {
                case KIND_SWITCH: return "android.widget.Switch";
                case KIND_TOGGLE_BUTTON: return "android.widget.ToggleButton";
                case KIND_CHECK_BOX: return "android.widget.CheckBox";
                case KIND_RADIO_BUTTON: return "android.widget.RadioButton";
                case KIND_TEXT_FIELD: return "android.widget.EditText";
                case KIND_TEXT: return "android.widget.TextView";
                case KIND_SLIDER: return "android.widget.SeekBar";
                case KIND_POPUP_BUTTON: return "android.widget.Spinner";
                case KIND_LIST_ITEM: return "android.view.View";
                case KIND_SPINNER: return "android.widget.NumberPicker";
                case KIND_PROGRESS: return "android.widget.ProgressBar";
                default: return "android.widget.Button";
            }
        }

        final int id;
        final int kind;
        final int flags;
        final float x;
        final float y;
        final float width;
        final float height;
        final String label;
        final String value;

    }

    // Blocks for the lifetime of the application, nonzero when it could not be launched
    private static native int nativeLaunch(String applicationClass);

    private static native void nativeSetSurface(Surface surface, float density);

    private static native void nativeRedraw();

    private static native void nativeTouch(int count, int[] actions, int[] ids, int[] xs, int[] ys);

    // The time on the clock of SystemClock.uptimeMillis, the place in dp
    private static native void nativeTouchSample(int phase, long nanos, double x, double y);

    // Type, key and modifiers as in com.sun.glass.events.KeyEvent
    private static native void nativeKey(int type, int key, char[] chars, int modifiers);

    // UTF-16, with the version of the state from the image that the edit was made on
    private static native void nativeTextEdited(int basedOn, String text, int selectionStart, int selectionEnd,
                                                int composingStart, int composingEnd);

    private static native void nativeSafeArea(double top, double right, double bottom, double left);

    private static native void nativeKeyboard(double height, double seconds, double x1, double y1, double x2, double y2);

    private static native void nativeBack();

    private static native void nativeTextBack();

    private static native void nativeVsync();

    // presents in the upper half, pulses in the lower, each since the last call
    private static native long nativeFrames();

    private static native void nativeReader(boolean on);

    // The action as in ScreenReader of the image
    private static native void nativeReaderAction(int id, int action);

    private static boolean launched;
    private static volatile FxActivity instance;
    private static int appDark = -1; // 1 dark, 0 light, -1 as the system. Main thread, kept when the activity starts again
    private static View cover; // UI thread only
    private static boolean covered;
    private String application;

    // UI thread only: the editor, the node's state it is based on and what the image knows of it
    private static final Editable text = Editable.Factory.getInstance().newEditable("");
    private static int textKind;
    private static int textVersion;
    private static String sentText = "";
    private static int sentSelectionStart;
    private static int sentSelectionEnd;
    private static int sentComposingStart = -1;
    private static int sentComposingEnd = -1;
    private static boolean extracting; // the keyboard asked to be kept told of the whole text
    private static int extractedToken;
    private float density;
    private FxView view;
    private final Reader reader = new Reader();
    private static boolean readerOn; // UI thread only, TalkBack explores by touch

    // UI thread only
    private boolean observing;
    private View content;
    private double[] lastSafeArea;
    private double lastKeyboard;
    private boolean keyboardMoving;
    private OrientationEventListener held; // ORIENTATION_UNKNOWN while flat
    private int heldDegrees;
    private boolean portraitBeforeLock;
    private boolean landscapeLocked;
    private int sampledPointer = MotionEvent.INVALID_POINTER_ID; // the id of the finger whose samples go to the image
    private OnBackInvokedCallback selectionBack; // while the editor has a selection, Android 13 and later
    private TextView frameCounter; // UI thread only, while shown
    private long framesMillis;
    // Presented frames and JavaFX's pulses per second, four times a second so a drop shows at once. setText invalidates the label also for the same text
    private final Runnable countFrames = new Runnable() {
        @Override
        public void run() {
            long counts = nativeFrames();
            long now = SystemClock.uptimeMillis();
            double seconds = Math.max(1, now - framesMillis) / 1000.0;
            framesMillis = now;
            String text = Math.round((counts >>> 32) / seconds) + " fps ("
                    + Math.round((counts & 0xFFFFFFFFL) / seconds) + " pulses/s)";
            if (!text.contentEquals(frameCounter.getText())) {
                frameCounter.setText(text);
            }
            frameCounter.postDelayed(this, COUNT_MILLIS);
        }
    };

    private static final Choreographer.FrameCallback FRAME = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            Choreographer.getInstance().postFrameCallback(this);
            nativeVsync();
        }
    };
    private static final String TAG = "mobile-platform";
    private static final long REDRAW_AGAIN_MILLIS = 100;
    private static final long NANOS_PER_MILLI = 1000000;
    private static final int SURROUNDING_CHARS = 1024; // each side of the selection, EditorInfo keeps no more for a long text
    // [dp] from the safe area's top right to the frame counter's: below the sampler's bar (62 with the iOS skin, 72 with
    // Android's) and in line with its settings button, the same as mobile_jfx.m
    private static final double COUNTER_TOP = 72;
    private static final double COUNTER_RIGHT = 12;
    private static final long COUNT_MILLIS = 250;

    // MobileFxPlatform in the image
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_MOVE = 1;
    private static final int TOUCH_LIFT = 2;

    // KeyboardType in the image, by its order
    private static final int TEXT_NONE = 0;
    private static final int TEXT_PASSWORD = 2;
    private static final int TEXT_NUMBER = 3;
    private static final int TEXT_DECIMAL = 4;
    private static final int TEXT_SIGNED_DECIMAL = 5;
    private static final int TEXT_PHONE = 6;
    private static final int TEXT_EMAIL = 7;
    private static final int TEXT_URL = 8;
    private static final int TEXT_DATE = 9;
    private static final int TEXT_ONE_TIME_CODE = 10;
    private static final int TEXT_CHARACTERS = 11;
    private static final String AUTOFILL_HINT_SMS_OTP = "smsOTPCode"; // androidx HintConstants', the platform has none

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

    // AccessibleTree in the image: Kind by its order, the flags and ScreenReader's actions
    private static final int KIND_SWITCH = 1;
    private static final int KIND_TOGGLE_BUTTON = 2;
    private static final int KIND_CHECK_BOX = 3;
    private static final int KIND_RADIO_BUTTON = 4;
    private static final int KIND_TEXT_FIELD = 5;
    private static final int KIND_TEXT = 6;
    private static final int KIND_LIST_ITEM = 7;
    private static final int KIND_SLIDER = 9;
    private static final int KIND_POPUP_BUTTON = 11;
    private static final int KIND_SPINNER = 12;
    private static final int KIND_PROGRESS = 13;
    private static final int READER_DISABLED = 1;
    private static final int READER_SELECTED = 1 << 1;
    private static final int READER_FOCUSED = 1 << 2;
    private static final int READER_HEADING = 1 << 6;
    private static final int READER_LIVE = 1 << 7;
    private static final int READER_ACTIVATE = 0;
    private static final int READER_INCREMENT = 1;
    private static final int READER_DECREMENT = 2;

}
