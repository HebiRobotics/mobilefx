package us.hebi.mobilefx.media.android;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import androidx.media3.common.Player;
import androidx.media3.common.text.Cue;
import androidx.media3.ui.PlayerControlView;
import androidx.media3.ui.SubtitleView;
import us.hebi.mobile.platform.android.MobileHost;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The views of the image's media views, called by the image through JNI (mobilefx_media.c) on any thread. A view
 * shows one player, which DalvikMediaPlayer puts on the view's SurfaceView, stretched to the frame the image lays out,
 * fitted inside it over the container's bar color, or sized past it to crop, as media3's AspectRatioFrameLayout zooms,
 * clipped to the frame by its container and its own clip bounds.
 * The player's captions show over the surface, placed against a fitted video's rectangle as in media3's PlayerView and
 * against the view frame otherwise, styled by the system's caption setting. A shutter in the bar color, black while
 * fullscreen, over both hides the last frame a SurfaceView keeps until the player renders its first one. media3's
 * PlayerControlView over all of them shows while the controls are on, toggled by a tap on the video as in PlayerView,
 * with its fullscreen button, which shows once it has a listener, entering and leaving the fullscreen as the image's
 * calls do.
 * Fullscreen fills the content frame with the container in place, as moving it out of its window would lose the view,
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
                FrameLayout container = new FrameLayout(activity) {
                    @Override
                    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                        super.onLayout(changed, left, top, right, bottom);
                        if (state.surface == null) {
                            return;
                        }
                        if (state.mode == STRETCH || state.videoWidth <= 0 || state.videoHeight <= 0) {
                            state.surface.setClipBounds(null);
                        } else {
                            int width = right - left;
                            int height = bottom - top;
                            float scaleX = (float) width / state.videoWidth;
                            float scaleY = (float) height / state.videoHeight;
                            float scale = state.mode == CROP ? Math.max(scaleX, scaleY) : Math.min(scaleX, scaleY);
                            int surfaceWidth = Math.round(state.videoWidth * scale);
                            int surfaceHeight = Math.round(state.videoHeight * scale);
                            state.surface.measure(MeasureSpec.makeMeasureSpec(surfaceWidth, MeasureSpec.EXACTLY),
                                    MeasureSpec.makeMeasureSpec(surfaceHeight, MeasureSpec.EXACTLY));
                            int x = (width - surfaceWidth) / 2;
                            int y = (height - surfaceHeight) / 2;
                            state.surface.layout(x, y, x + surfaceWidth, y + surfaceHeight);
                            state.surface.setClipBounds(new Rect(-x, -y, width - x, height - y));
                            if (state.mode == FIT) {
                                state.subtitles.measure(MeasureSpec.makeMeasureSpec(surfaceWidth, MeasureSpec.EXACTLY),
                                        MeasureSpec.makeMeasureSpec(surfaceHeight, MeasureSpec.EXACTLY));
                                state.subtitles.layout(x, y, x + surfaceWidth, y + surfaceHeight);
                            }
                        }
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
                state.container = container;
                state.surface = new SurfaceView(activity);
                container.addView(state.surface, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                state.subtitles = new SubtitleView(activity);
                state.subtitles.setUserDefaultStyle();
                state.subtitles.setUserDefaultTextSize();
                container.addView(state.subtitles, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                state.shutter = new View(activity);
                applyBarColor(state);
                container.addView(state.shutter, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                state.controls = new PlayerControlView(activity);
                state.controls.setShowSubtitleButton(true);
                addFullscreenButton(state);
                state.controls.hideImmediately();
                container.addView(state.controls, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                applyControls(state);
                if (state.player != 0) {
                    DalvikMediaPlayer.viewCreated(state.player);
                }
                return container;
            }
        }, new MobileNativeViews.Closer() {
            @Override
            public void close(View view) {
                state.pendingFullscreen = false;
                leaveFullscreen(state);
                DalvikMediaPlayer.unbind(state.player, state.id);
                states.remove(state.id);
                state.container = null;
                state.surface = null;
                state.subtitles = null;
                state.shutter = null;
                state.controls = null;
                nativeUnregister(state.handle);
            }

            @Override
            public void lost(View view) {
                leaveFullscreen(state);
                DalvikMediaPlayer.viewLost(state.player);
                state.container = null;
                state.surface = null;
                state.subtitles = null;
                state.shutter = null;
                state.controls = null;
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

    // Fits (0), crops (1) or stretches (2) a video of that size to the view's frame, a size of 0 by 0 stretches
    static void setFit(final int view, final int mode, final int width, final int height) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null) {
                    return;
                }
                state.mode = mode;
                state.videoWidth = width;
                state.videoHeight = height;
                if (state.surface != null) {
                    state.surface.requestLayout();
                }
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
                if (state.container == null || state.container.getVisibility() != View.VISIBLE) {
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

    // On the UI thread: the container in black over its content frame, with the views beside it gone, as are the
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
        FrameLayout container = state.container;
        ViewGroup parent = (ViewGroup) container.getParent();
        state.hidden = new ArrayList<>();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child != container && child.getVisibility() == View.VISIBLE) {
                child.setVisibility(View.GONE);
                state.hidden.add(child);
            }
        }
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) container.getLayoutParams();
        state.frame = new FrameLayout.LayoutParams(params);
        fill(params);
        container.setLayoutParams(params);
        state.fullscreen = true;
        state.controls.updateIsFullscreen(true);
        applyBarColor(state);
        applyControls(state);
        Activity activity = (Activity) container.getContext();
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

    // On the UI thread: the container back in the image's frame and its bar color, and the views, bars and controls as
    // before
    private static void leaveFullscreen(State state) {
        if (!state.fullscreen) {
            return;
        }
        state.fullscreen = false;
        state.controls.updateIsFullscreen(false);
        FrameLayout container = state.container;
        container.setLayoutParams(state.frame);
        state.frame = null;
        for (View child : state.hidden) {
            if (child.getVisibility() == View.GONE) {
                child.setVisibility(View.VISIBLE);
            }
        }
        state.hidden = null;
        applyBarColor(state);
        applyControls(state);
        Activity activity = (Activity) container.getContext();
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

    // media3 deprecates the listener in favor of PlayerView's, which a PlayerControlView on its own has none of
    @SuppressWarnings("deprecation")
    private static void addFullscreenButton(final State state) {
        state.controls.setOnFullScreenModeChangedListener(new PlayerControlView.OnFullScreenModeChangedListener() {
            @Override
            public void onFullScreenModeChanged(boolean fullscreen) {
                if (fullscreen) {
                    enterFullscreen(state);
                } else {
                    leaveFullscreen(state);
                }
            }
        });
    }

    // Over the whole parent
    private static void fill(FrameLayout.LayoutParams params) {
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        params.setMargins(0, 0, 0, 0);
    }

    // On the UI thread: black while fullscreen, else the bar color, on the container and the shutter
    private static void applyBarColor(State state) {
        int color = state.fullscreen ? Color.BLACK : state.barColor;
        if (state.container != null) {
            state.container.setBackgroundColor(color);
        }
        if (state.shutter != null) {
            state.shutter.setBackgroundColor(color);
        }
    }

    // On the UI thread: the surface of a view, null for none and before the view was created
    static SurfaceView surface(int view) {
        State state = states.get(view);
        return state == null ? null : state.surface;
    }

    // On the UI thread: covers the surface until a player rendered a frame on it, nothing before the view was created
    static void setShutter(int view, boolean shown) {
        State state = states.get(view);
        if (state != null && state.shutter != null) {
            state.shutter.setVisibility(shown ? View.VISIBLE : View.GONE);
        }
    }

    // On the UI thread: the captions to show, null for none, nothing before the view was created
    static void setCues(int view, List<Cue> cues) {
        State state = states.get(view);
        if (state != null && state.subtitles != null) {
            state.subtitles.setCues(cues);
        }
    }

    // On the UI thread: the player the controls work, shown with them while they are on, or null for none, which hides
    // them. Nothing before the view was created
    static void setControlsPlayer(int view, Player player) {
        State state = states.get(view);
        if (state != null && state.controls != null) {
            state.controls.setPlayer(player);
            if (player == null) {
                state.controls.hideImmediately();
            } else if (state.controlsShown || state.fullscreen) {
                state.controls.show();
            }
        }
    }

    // On the UI thread: the controls on, toggled by a tap on the video as in media3's PlayerView, or off and hidden.
    // Always on while fullscreen
    private static void applyControls(final State state) {
        if (state.container == null) {
            return;
        }
        if (!state.controlsShown && !state.fullscreen) {
            state.container.setOnClickListener(null);
            state.container.setClickable(false);
            state.controls.hideImmediately();
            return;
        }
        state.container.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (state.controls == null || state.controls.getPlayer() == null) {
                    return;
                }
                if (state.controls.isFullyVisible()) {
                    state.controls.hide();
                } else {
                    state.controls.show();
                }
            }
        });
        if (state.controls.getPlayer() != null) {
            state.controls.show();
        }
    }

    // On the UI thread: a player that moved to another view or closed no longer shows in this one
    static void forget(int view, int player) {
        State state = states.get(view);
        if (state != null && state.player == player) {
            state.player = 0;
        }
    }

    // One view's player, how it fits the video of its size, its bar color, whether its controls are on and, once
    // created, its container, surface and the captions, shutter and controls over it. While fullscreen the image's
    // frame, the views it hid and the bars and back callback from before
    private static final class State {
        long handle; // the image's, passed by every upcall
        int id;
        int player; // 0 for none
        int mode = FIT;
        int videoWidth, videoHeight; // 0 by 0 to stretch
        int barColor = Color.BLACK;
        boolean controlsShown;
        FrameLayout container;
        SurfaceView surface;
        SubtitleView subtitles;
        View shutter;
        PlayerControlView controls;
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
