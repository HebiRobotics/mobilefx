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
 * or sized past it to crop, as media3's AspectRatioFrameLayout zooms, clipped to the frame by its container and its
 * own clip bounds.
 * A black shutter over the surface hides the last frame a SurfaceView keeps until the player renders its first one.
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
                        if (state.cropWidth <= 0 || state.cropHeight <= 0) {
                            state.surface.setClipBounds(null);
                        } else {
                            int width = right - left;
                            int height = bottom - top;
                            float scale = Math.max((float) width / state.cropWidth, (float) height / state.cropHeight);
                            int cropWidth = Math.round(state.cropWidth * scale);
                            int cropHeight = Math.round(state.cropHeight * scale);
                            state.surface.measure(MeasureSpec.makeMeasureSpec(cropWidth, MeasureSpec.EXACTLY),
                                    MeasureSpec.makeMeasureSpec(cropHeight, MeasureSpec.EXACTLY));
                            int x = (width - cropWidth) / 2;
                            int y = (height - cropHeight) / 2;
                            state.surface.layout(x, y, x + cropWidth, y + cropHeight);
                            state.surface.setClipBounds(new Rect(-x, -y, width - x, height - y));
                        }
                    }
                };
                state.surface = new SurfaceView(activity);
                container.addView(state.surface, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                state.shutter = new View(activity);
                state.shutter.setBackgroundColor(Color.BLACK);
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
                state.surface = null;
                state.shutter = null;
            }

            @Override
            public void lost(View view) {
                DalvikMediaPlayer.viewLost(state.player);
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

    // Crops a video of that size to the view's frame, 0 by 0 to stretch it there
    static void setCrop(final int view, final int width, final int height) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.get(view);
                if (state == null) {
                    return;
                }
                state.cropWidth = width;
                state.cropHeight = height;
                if (state.surface != null) {
                    state.surface.requestLayout();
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

    // One view's player, the video size it crops to and, once created, its surface and the shutter over it
    private static final class State {
        int id;
        int player; // 0 for none
        int cropWidth, cropHeight; // 0 by 0 to stretch
        SurfaceView surface;
        View shutter;
    }

    private DalvikMediaView() {
    }

    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

}
