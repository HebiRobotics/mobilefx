package us.hebi.mobilefx.media.android;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import androidx.media3.common.Player;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import us.hebi.mobile.platform.android.MobileHost;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The views of the image's media views, called by the image through JNI (mobilefx_media.c) on any thread. A view is
 * media3's PlayerView, which shows one player that DalvikMediaPlayer sets on it, fitted inside the frame the image lays
 * out over the bar color, zoomed past it to crop or stretched to it, with the player's captions styled by the system's
 * caption setting and a shutter in the bar color, black while fullscreen, until the player renders its first frame.
 * Its controls show while they are on, toggled by a tap on the video, with the fullscreen button entering and leaving
 * the fullscreen as the image's calls do. The artwork and the auto-shown controls of a paused player are off.
 * Fullscreen fills the content frame with the view in place, as moving it out of its window would lose the view,
 * hides the views beside it and the system bars and turns the controls on, until back or the image leaves it, and
 * tells the image each enter and leave.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikMediaView {

    // A new media view that calls back with the handle, the id of its NativeViewHandle in the image
    static int create(long handle) {
        final State state = new State();
        state.handle = handle;
        state.id = MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                PlayerView view = new PlayerView(activity) {
                    // shown with its controls while they are on
                    @Override
                    public void setPlayer(Player player) {
                        super.setPlayer(player);
                        applyControls(state);
                    }

                    // the image's frame while fullscreen, applied when it leaves
                    @Override
                    public void setLayoutParams(ViewGroup.LayoutParams params) {
                        if (state.fullscreen && params instanceof FrameLayout.LayoutParams) {
                            state.frame = new FrameLayout.LayoutParams((FrameLayout.LayoutParams) params);
                            fill((FrameLayout.LayoutParams) params);
                        }
                        super.setLayoutParams(params);
                    }

                    // hidden by the image leaves the fullscreen, which would show nothing, an enter before it showed
                    // waits for it
                    @Override
                    public void setVisibility(int visibility) {
                        if (visibility != VISIBLE && state.fullscreen) {
                            leaveFullscreen(state);
                        }
                        super.setVisibility(visibility);
                        if (visibility == VISIBLE && state.pendingFullscreen) {
                            enterFullscreen(state);
                        }
                    }
                };
                state.view = view;
                view.setArtworkDisplayMode(PlayerView.ARTWORK_DISPLAY_MODE_OFF);
                view.setControllerAutoShow(false);
                view.setShowSubtitleButton(true);
                view.setFullscreenButtonClickListener(new PlayerView.FullscreenButtonClickListener() {
                    @Override
                    public void onFullscreenButtonClick(boolean fullscreen) {
                        if (fullscreen) {
                            enterFullscreen(state);
                        } else {
                            leaveFullscreen(state);
                        }
                    }
                });
                applyFit(state);
                applyBarColor(state);
                applyControls(state);
                if (state.player != 0) {
                    DalvikMediaPlayer.viewCreated(state.player);
                }
                return view;
            }
        }, new MobileNativeViews.Closer() {
            @Override
            public void close(View view) {
                state.pendingFullscreen = false;
                leaveFullscreen(state);
                DalvikMediaPlayer.unbind(state.player, state.id);
                states.remove(state.id);
                state.view = null;
                nativeUnregister(state.handle);
            }

            @Override
            public void lost(View view) {
                leaveFullscreen(state);
                DalvikMediaPlayer.viewLost(state.player);
                state.view = null;
            }
        });
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                states.put(state.id, state);
            }
        });
        return state.id;
    }

    // Shows a player in the view, 0 for none. A player that another view shows moves here
    static void setPlayer(final int view, final int player) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null || state.player == player) {
                    return;
                }
                DalvikMediaPlayer.unbind(state.player, view);
                state.player = player;
                DalvikMediaPlayer.bind(player, view);
            }
        });
    }

    // Fits (0), crops (1) or stretches (2) the video to the view's frame. PlayerView takes the size from the player
    static void setFit(final int view, final int mode, int width, int height) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null) {
                    return;
                }
                state.mode = mode;
                applyFit(state);
            }
        });
    }

    // The color of the bars around a fitted video and of the view where no video shows
    static void setBarColor(final int view, final int argb) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null) {
                    return;
                }
                state.barColor = argb;
                applyBarColor(state);
            }
        });
    }

    // Shows or hides the controls over the video
    static void setControls(final int view, final boolean shown) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null || state.controlsShown == shown) {
                    return;
                }
                state.controlsShown = shown;
                applyControls(state);
            }
        });
    }

    // Enters or leaves the fullscreen, an enter before the view shows once it does
    static void setFullscreen(final int view, final boolean fullscreen) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null) {
                    return;
                }
                state.pendingFullscreen = fullscreen;
                if (state.view == null || state.view.getVisibility() != View.VISIBLE) {
                    return;
                }
                if (fullscreen) {
                    enterFullscreen(state);
                } else {
                    leaveFullscreen(state);
                }
            }
        });
    }

    // On the UI thread: the view in black over its content frame, with the views beside it gone, as are the
    // system bars until a swipe, and the controls on, until back. A view that is fullscreen leaves first, as back is a
    // single override, and hands over the bars it hid
    private static void enterFullscreen(final State state) {
        state.pendingFullscreen = false;
        if (state.fullscreen) {
            return;
        }
        int barsShown = -1;
        for (State other : states.values()) {
            if (other.fullscreen) {
                barsShown = other.barsShown;
                leaveFullscreen(other);
            }
        }
        PlayerView view = state.view;
        ViewGroup parent = (ViewGroup) view.getParent();
        state.hidden = new ArrayList<>();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child != view && child.getVisibility() == View.VISIBLE) {
                child.setVisibility(View.GONE);
                state.hidden.add(child);
            }
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
        state.frame = new FrameLayout.LayoutParams(params);
        fill(params);
        view.setLayoutParams(params);
        state.fullscreen = true;
        view.setFullscreenButtonState(true);
        applyBarColor(state);
        applyControls(state);
        Activity activity = (Activity) view.getContext();
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController bars = window.getInsetsController();
            WindowInsets insets = window.getDecorView().getRootWindowInsets();
            // each type on its own, as a mask is visible only when all are and a phone has no caption bar. The insets
            // show the bars that the view before brings back only later
            state.barsShown = barsShown;
            if (barsShown < 0) {
                state.barsShown = 0;
                for (int type : new int[]{WindowInsets.Type.statusBars(), WindowInsets.Type.navigationBars()}) {
                    if (insets == null || insets.isVisible(type)) {
                        state.barsShown |= type;
                    }
                }
            }
            state.barsBehavior = bars.getSystemBarsBehavior();
            bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsets.Type.systemBars());
        } else {
            View decor = window.getDecorView();
            state.immersive = decor.getSystemUiVisibility() & IMMERSIVE;
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() | IMMERSIVE);
        }
        state.back = new Runnable() {
            @Override
            public void run() {
                leaveFullscreen(state);
            }
        };
        MobileHost.setBackOverride(state.back);
        nativeFullscreen(state.handle, true);
    }

    // On the UI thread: the view back in the image's frame and its bar color, and the views, bars and controls as
    // before
    private static void leaveFullscreen(State state) {
        if (!state.fullscreen) {
            return;
        }
        state.fullscreen = false;
        PlayerView view = state.view;
        view.setFullscreenButtonState(false);
        view.setLayoutParams(state.frame);
        state.frame = null;
        for (View child : state.hidden) {
            if (child.getVisibility() == View.GONE) {
                child.setVisibility(View.VISIBLE);
            }
        }
        state.hidden = null;
        applyBarColor(state);
        applyControls(state);
        Activity activity = (Activity) view.getContext();
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController bars = window.getInsetsController();
            if (state.barsShown != 0) {
                bars.show(state.barsShown);
            }
            bars.setSystemBarsBehavior(state.barsBehavior);
        } else {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() & ~IMMERSIVE | state.immersive);
        }
        if (state.back != null) {
            MobileHost.clearBackOverride(state.back);
            state.back = null;
        }
        nativeFullscreen(state.handle, false);
    }

    // Over the whole parent
    private static void fill(FrameLayout.LayoutParams params) {
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        params.setMargins(0, 0, 0, 0);
    }

    // On the UI thread: black while fullscreen, else the bar color, on the view and its shutter
    private static void applyBarColor(State state) {
        int color = state.fullscreen ? Color.BLACK : state.barColor;
        if (state.view != null) {
            state.view.setBackgroundColor(color);
            state.view.setShutterBackgroundColor(color);
        }
    }

    // On the UI thread: fitted, cropped or stretched as PlayerView's resize modes
    private static void applyFit(State state) {
        if (state.view != null) {
            state.view.setResizeMode(state.mode == CROP ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    : state.mode == STRETCH ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                    : AspectRatioFrameLayout.RESIZE_MODE_FIT);
        }
    }

    // On the UI thread: the PlayerView of a view, null for none and before the view was created
    static PlayerView playerView(int view) {
        State state = states.get(view);
        return state == null ? null : state.view;
    }

    // On the UI thread: the controls on, shown with a player and toggled by a tap on the video, or off and hidden.
    // Always on while fullscreen
    private static void applyControls(State state) {
        if (state.view == null) {
            return;
        }
        boolean on = state.controlsShown || state.fullscreen;
        state.view.setUseController(on);
        if (on && state.view.getPlayer() != null) {
            state.view.showController();
        }
    }

    // On the UI thread: a player that moved to another view or closed no longer shows in this one
    static void forget(int view, int player) {
        State state = states.get(view);
        if (state != null && state.player == player) {
            state.player = 0;
        }
    }

    // One view's player, how it fits the video, its bar color, whether its controls are on and, once created, its
    // PlayerView. While fullscreen the image's frame, the views it hid and the bars and back callback from before
    private static final class State {
        long handle; // the image's, passed by every upcall
        int id;
        int player; // 0 for none
        int mode = FIT;
        int barColor = Color.BLACK;
        boolean controlsShown;
        PlayerView view;
        boolean fullscreen;
        boolean pendingFullscreen; // entered before the view showed
        FrameLayout.LayoutParams frame;
        List<View> hidden;
        int barsShown; // the status and navigation bars shown before, Android 11 and later
        int barsBehavior; // Android 11 and later
        int immersive; // the IMMERSIVE flags set before, before Android 11
        Runnable back; // the back that leaves the fullscreen
    }

    private DalvikMediaView() {
    }

    // Entered or left the fullscreen
    private static native void nativeFullscreen(long handle, boolean fullscreen);

    // The close's last step: the image releases the handle
    private static native void nativeUnregister(long handle);

    private static final int FIT = 0;
    private static final int CROP = 1;
    private static final int STRETCH = 2;
    private static final int IMMERSIVE = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

}
