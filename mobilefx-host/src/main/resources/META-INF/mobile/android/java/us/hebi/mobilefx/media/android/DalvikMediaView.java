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
import java.util.function.Consumer;

/**
 * Holds a PlayerView from media3 for each media view of the image. The image calls this class through JNI
 * (mobilefx_media.c) on any thread. Each view shows one player, which DalvikMediaPlayer sets on it.
 * <p>
 * The video is fitted, cropped, or stretched to the frame that the image lays out, with the bar color behind it. A
 * shutter covers the view until the player renders the first frame. It has the bar color, or black while fullscreen.
 * Captions use the caption setting of the system. The artwork is off, and the controls do not show automatically for a
 * paused player.
 * <p>
 * If the controls are on, a tap on the video toggles them. The fullscreen button does the same as the fullscreen calls
 * of the image.
 * <p>
 * In fullscreen, the view stays in the same window, because it would be lost outside of it. The view fills the content
 * frame, hides the system bars and the views beside it, and turns the controls on. Navigating back or a call from the
 * image ends the fullscreen. The image is told about each enter and leave.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikMediaView {

    // Creates a media view that calls back with the handle. Returns the id of the NativeViewHandle in the image.
    static int create(long handle) {
        final State state = new State();
        state.handle = handle;
        state.id = MobileNativeViews.add(new MobileNativeViews.Factory() {
            @Override
            public View create(Activity activity) {
                PlayerView view = new PlayerView(activity) {
                    // a new player shows the controls if they are on
                    @Override
                    public void setPlayer(Player player) {
                        super.setPlayer(player);
                        applyControls(state);
                    }

                    // the frame from the image is stored while fullscreen, and applied when it ends
                    @Override
                    public void setLayoutParams(ViewGroup.LayoutParams params) {
                        if (state.fullscreen && params instanceof FrameLayout.LayoutParams) {
                            state.frame = new FrameLayout.LayoutParams((FrameLayout.LayoutParams) params);
                            fill((FrameLayout.LayoutParams) params);
                        }
                        super.setLayoutParams(params);
                    }

                    // A hidden view leaves the fullscreen, because it would show nothing. An enter that came before the
                    // view was visible starts once it is.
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
                    DalvikMediaPlayer.onViewCreated(state.player);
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
            public void onLost(View view) {
                leaveFullscreen(state);
                DalvikMediaPlayer.onViewLost(state.player);
                state.view = null;
            }
        });
        MAIN.post(() -> states.put(state.id, state));
        return state.id;
    }

    // Shows a player in the view, 0 for none. The player moves here if another view shows it.
    static void setPlayer(int view, int player) {
        runWithState(view, state -> {
            if (state.player == player) {
                return;
            }
            DalvikMediaPlayer.unbind(state.player, view);
            state.player = player;
            DalvikMediaPlayer.bind(player, view);
        });
    }

    // Fits (0), crops (1), or stretches (2) the video to the frame of the view. PlayerView takes the size from the
    // player.
    static void setFit(int view, int mode, int width, int height) {
        runWithState(view, state -> {
            state.mode = mode;
            applyFit(state);
        });
    }

    // The color of the bars around a fitted video and of the view where no video shows
    static void setBarColor(int view, int argb) {
        runWithState(view, state -> {
            state.barColor = argb;
            applyBarColor(state);
        });
    }

    // Shows or hides the controls over the video
    static void setControlsShown(int view, boolean shown) {
        runWithState(view, state -> {
            if (state.controlsShown == shown) {
                return;
            }
            state.controlsShown = shown;
            applyControls(state);
        });
    }

    // Enters or leaves the fullscreen. An enter before the view is visible waits until it is.
    static void setFullscreen(int view, boolean fullscreen) {
        runWithState(view, state -> {
            state.pendingFullscreen = fullscreen;
            if (state.view == null || state.view.getVisibility() != View.VISIBLE) {
                return;
            }
            if (fullscreen) {
                enterFullscreen(state);
            } else {
                leaveFullscreen(state);
            }
        });
    }

    // Runs the action later on the UI thread with the state of the view. Skipped if the view is closed by then
    private static void runWithState(int view, Consumer<State> action) {
        MAIN.post(() -> {
            State state = states.get(view);
            if (state != null) {
                action.accept(state);
            }
        });
    }

    // On the UI thread: fills the content frame with the view over black and turns the controls on, until back. The
    // views beside it are hidden, and the system bars are hidden until a swipe. Another fullscreen view leaves first,
    // because there is only one back override, and restores the bars that it hid.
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
            // Each type is checked separately, because a mask is only visible if all types are, and a phone has no
            // caption bar. After another fullscreen view, use the bars that it had stored, because the insets only show
            // the restored bars later.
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

    // On the UI thread: restores the frame from the image, the bar color, the hidden views, the system bars, and the
    // controls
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

    // On the UI thread: applies the fit, crop, or stretch as the resize mode of PlayerView
    private static void applyFit(State state) {
        if (state.view != null) {
            state.view.setResizeMode(state.mode == CROP ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    : state.mode == STRETCH ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                    : AspectRatioFrameLayout.RESIZE_MODE_FIT);
        }
    }

    // On the UI thread: the PlayerView of a view, null for none and before the view was created
    static PlayerView getPlayerView(int view) {
        State state = states.get(view);
        return state == null ? null : state.view;
    }

    // On the UI thread: turns the controls on or off. If they are on, they show with a player and a tap on the video
    // toggles them. They are always on while fullscreen.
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

    // On the UI thread: removes a player that was closed or moved to another view
    static void clearPlayer(int view, int player) {
        State state = states.get(view);
        if (state != null && state.player == player) {
            state.player = 0;
        }
    }

    // The state of a view, and the PlayerView once it is created. While fullscreen, it also has the frame from the
    // image, the views that it hid, the previous state of the system bars, and the back callback.
    private static final class State {
        long handle; // the handle of the image, passed by every upcall
        int id;
        int player; // 0 for none
        int mode = FIT;
        int barColor = Color.BLACK;
        boolean controlsShown;
        PlayerView view;
        boolean fullscreen;
        boolean pendingFullscreen; // an enter that waits until the view is visible
        FrameLayout.LayoutParams frame;
        List<View> hidden;
        int barsShown; // the status and navigation bars shown before, Android 11 and later
        int barsBehavior; // Android 11 and later
        int immersive; // the IMMERSIVE flags set before, before Android 11
        Runnable back; // the back callback that leaves the fullscreen
    }

    private DalvikMediaView() {
    }

    // Entered or left the fullscreen
    private static native void nativeFullscreen(long handle, boolean fullscreen);

    // The last step of a close, where the image releases the handle
    private static native void nativeUnregister(long handle);

    private static final int FIT = 0;
    private static final int CROP = 1;
    private static final int STRETCH = 2;
    private static final int IMMERSIVE = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

}
