package us.hebi.mobilefx.media.android;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import us.hebi.mobile.platform.android.MobileNativeViews;

import java.util.HashMap;
import java.util.Map;

/**
 * The views of the image's media views, called by the image through JNI (mobilefx_media.c) on any thread. A view
 * shows one player, which DalvikMediaPlayer puts on the view's SurfaceView, stretched to the frame the image lays out,
 * fitted inside it over the container's bar color, or sized past it to crop, as media3's AspectRatioFrameLayout zooms,
 * clipped to the frame by its container and its own clip bounds.
 * A shutter in the bar color over the surface hides the last frame a SurfaceView keeps until the player renders its first one.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikMediaView {

    // A new media view, the id of its NativeViewHandle in the image
    static int create() {
        final State state = new State();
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
                        }
                    }
                };
                container.setBackgroundColor(state.barColor);
                state.container = container;
                state.surface = new SurfaceView(activity);
                container.addView(state.surface, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                state.shutter = new View(activity);
                state.shutter.setBackgroundColor(state.barColor);
                container.addView(state.shutter, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (state.player != 0) {
                    DalvikMediaPlayer.viewCreated(state.player);
                }
                return container;
            }
        }, new MobileNativeViews.Closer() {
            @Override
            public void close(View view) {
                DalvikMediaPlayer.unbind(state.player, state.id);
                states.remove(state.id);
                state.container = null;
                state.surface = null;
                state.shutter = null;
            }

            @Override
            public void lost(View view) {
                DalvikMediaPlayer.viewLost(state.player);
                state.container = null;
                state.surface = null;
                state.shutter = null;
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
                if (state.container != null) {
                    state.container.setBackgroundColor(argb);
                }
                if (state.shutter != null) {
                    state.shutter.setBackgroundColor(argb);
                }
            }
        });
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

    // On the UI thread: a player that moved to another view or closed no longer shows in this one
    static void forget(int view, int player) {
        State state = states.get(view);
        if (state != null && state.player == player) {
            state.player = 0;
        }
    }

    // One view's player, how it fits the video of its size, its bar color and, once created, its container, surface
    // and the shutter over it
    private static final class State {
        int id;
        int player; // 0 for none
        int mode = FIT;
        int videoWidth, videoHeight; // 0 by 0 to stretch
        int barColor = Color.BLACK;
        FrameLayout container;
        SurfaceView surface;
        View shutter;
    }

    private DalvikMediaView() {
    }

    private static final int FIT = 0;
    private static final int CROP = 1;
    private static final int STRETCH = 2;

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

}
