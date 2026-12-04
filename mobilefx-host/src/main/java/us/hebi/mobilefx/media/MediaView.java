package us.hebi.mobilefx.media;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.layout.Background;
import javafx.scene.paint.Color;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobile.platform.internal.NativeHandles;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.internal.FxThread;

/**
 * The video of a MediaPlayer in the scene, with AVPlayerViewController on iOS and media3's PlayerView on Android, and
 * with the style class media-view. Create and use it on the FX thread. The video fills the whole layout size,
 * letterboxed, cropped, or stretched by fit. The pref size is the media's, and padding only pads the pref size. The
 * bars are the view's background color when its first fill is a plain color, composited over black so they are
 * always opaque, and black otherwise (gradient fills are not supported). Taps go to the nodes over it, since
 * interactive is false by default. A player shows in one view at a time, so binding it here sets the other view's
 * mediaPlayer to null. Captions follow the system's caption setting. close() frees the native view. On the desktop
 * it shows NativeView's placeholder.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaView extends NativeView {

    /** How the video fills the view: whole and letterboxed, cropped to fill it, or stretched to it */
    public enum Fit {FIT, CROP, STRETCH}

    public MediaView() {
        FxThread.checkThread();
        var self = new MediaView[1];
        ObjectHandle upcalls = VIEWS.create(self);
        var view = NativeViewHandle.of(create0(upcalls));
        if (view.getId() == 0) {
            VIEWS.destroy(upcalls);
        }
        super(MobileFx.handleOf(view));
        self[0] = this;
        getStyleClass().add("media-view");
        setInteractive(false);
        backgroundProperty().addListener(obs -> pushBarColor());
        pushBarColor();
        pushFit();
        pushControls();
    }

    public MediaView(MediaPlayer mediaPlayer) {
        this();
        setMediaPlayer(mediaPlayer);
    }

    public final MediaPlayer getMediaPlayer() {
        return mediaPlayer.get();
    }

    public final void setMediaPlayer(MediaPlayer value) {
        mediaPlayer.set(value);
    }

    /** The player whose video shows here, null for none. A player without a view plays only its audio */
    public final ObjectProperty<MediaPlayer> mediaPlayerProperty() {
        return mediaPlayer;
    }

    public final Fit getFit() {
        return fit.get();
    }

    public final void setFit(Fit value) {
        fit.set(value);
    }

    /** How the video fills the view, FIT by default. The native view letterboxes or crops it in its whole area */
    public final ObjectProperty<Fit> fitProperty() {
        return fit;
    }

    public final boolean isNativeControls() {
        return nativeControls.get();
    }

    public final void setNativeControls(boolean value) {
        nativeControls.set(value);
    }

    /**
     * The platform's own controls over the video, false by default: play, seek, fullscreen and the caption and track
     * menu, with picture in picture and AirPlay on iOS only. They need setInteractive(true) to take taps: without it
     * Android's controls show once and never come back
     */
    public final BooleanProperty nativeControlsProperty() {
        return nativeControls;
    }

    /**
     * Shows the video over the whole screen with the platform's controls until the user or exitFullscreen leaves it:
     * AVPlayerViewController's own fullscreen on iOS, on Android the view grown over the app without the system bars,
     * which back leaves. Another view's fullscreen ends first and the player keeps playing. A call before the view
     * shows waits for it, nothing on the desktop or once closed
     */
    public final void enterFullscreen() {
        FxThread.checkThread();
        if (getNativeId() != 0) {
            setFullscreen0(getNativeId(), 1);
        }
    }

    /** Leaves the fullscreen of enterFullscreen, nothing when not fullscreen */
    public final void exitFullscreen() {
        FxThread.checkThread();
        if (getNativeId() != 0) {
            setFullscreen0(getNativeId(), 0);
        }
    }

    public final boolean isFullscreen() {
        return fullscreen.get();
    }

    /**
     * The video shows over the whole screen, entered by enterFullscreen or the platform's controls and left by them or
     * back, as the platform reports it a moment later. Never on the desktop, false again after close()
     */
    public final ReadOnlyBooleanProperty fullscreenProperty() {
        return fullscreen.getReadOnlyProperty();
    }

    /** Closes the native view, never the player, later calls do nothing */
    @Override
    public void close() {
        FxThread.checkThread();
        if (isClosed()) {
            return;
        }
        mediaPlayer.unbind();
        setMediaPlayer(null);
        fullscreen.set(false);
        super.close();
    }

    @Override
    public Orientation getContentBias() {
        return mediaWidth() > 0 && mediaHeight() > 0 && getFit() != Fit.STRETCH ? Orientation.HORIZONTAL : null;
    }

    @Override
    protected double computePrefWidth(double height) {
        return snappedLeftInset() + mediaWidth() + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        double content = width - snappedLeftInset() - snappedRightInset();
        double height = getContentBias() != null && width >= 0 ? content * mediaHeight() / mediaWidth() : mediaHeight();
        return snappedTopInset() + height + snappedBottomInset();
    }

    // the fit and media size, sent when they change
    private void pushFit() {
        int mode = getFit().ordinal();
        int width = mediaWidth();
        int height = mediaHeight();
        if ((mode != sentMode || width != sentWidth || height != sentHeight) && getNativeId() != 0) {
            setFit0(getNativeId(), mode, width, height);
        }
        sentMode = mode;
        sentWidth = width;
        sentHeight = height;
    }

    private void pushControls() {
        if (getNativeId() != 0) {
            setControls0(getNativeId(), isNativeControls() ? 1 : 0);
        }
    }

    // the first fill's color over black for the bars if it is a plain color, else black
    private void pushBarColor() {
        Background background = getBackground();
        Color color = background != null && !background.getFills().isEmpty()
                && background.getFills().getFirst().getFill() instanceof Color fill ? fill : Color.BLACK;
        double alpha = color.getOpacity();
        if (getNativeId() != 0) {
            setBarColor0(getNativeId(), 0xFF << 24
                    | (int) Math.round(color.getRed() * alpha * 255) << 16
                    | (int) Math.round(color.getGreen() * alpha * 255) << 8
                    | (int) Math.round(color.getBlue() * alpha * 255));
        }
    }

    // the platform entered or left the fullscreen, nothing once closed
    void fullscreenChanged(boolean value) {
        if (!isClosed()) {
            fullscreen.set(value);
        }
    }

    private int mediaWidth() {
        return shown == null ? 0 : shown.getVideoWidth();
    }

    private int mediaHeight() {
        return shown == null ? 0 : shown.getVideoHeight();
    }

    // the player bound here, whose video size this view follows
    private MediaPlayer shown;
    // the fit and media size last sent, -1 before the first
    private int sentMode = -1, sentWidth = -1, sentHeight = -1;
    private final InvalidationListener sizeChanged = obs -> {
        pushFit();
        requestLayout();
    };
    private final ObjectProperty<MediaPlayer> mediaPlayer = new SimpleObjectProperty<>(this, "mediaPlayer") {
        @Override
        protected void invalidated() {
            FxThread.checkThread();
            MediaPlayer player = get();
            if (player == shown) {
                return;
            }
            if (shown != null) {
                shown.videoWidthProperty().removeListener(sizeChanged);
                shown.videoHeightProperty().removeListener(sizeChanged);
                if (shown.view == MediaView.this) {
                    shown.view = null;
                }
            }
            if (player != null && player.view != null) {
                player.view.mediaPlayer.unbind();
                player.view.setMediaPlayer(null);
            }
            shown = player;
            if (player != null) {
                player.view = MediaView.this;
                player.videoWidthProperty().addListener(sizeChanged);
                player.videoHeightProperty().addListener(sizeChanged);
            }
            if (getNativeId() != 0) {
                setPlayer0(getNativeId(), player == null ? 0 : player.getId());
            }
            pushFit();
            requestLayout();
        }
    };
    private final ObjectProperty<Fit> fit = new SimpleObjectProperty<>(this, "fit", Fit.FIT) {
        @Override
        protected void invalidated() {
            pushFit();
            requestLayout();
        }
    };
    private final BooleanProperty nativeControls = new SimpleBooleanProperty(this, "nativeControls") {
        @Override
        protected void invalidated() {
            pushControls();
        }
    };
    private final ReadOnlyBooleanWrapper fullscreen = new ReadOnlyBooleanWrapper(this, "fullscreen");
    // to a one-element holder per view, since the handle goes to create0 before the constructor's super
    private static final NativeHandles<MediaView[]> VIEWS = new NativeHandles<>("media view");

    // ================== UPCALLS ==================

    // On the OS's main thread, which is the FX thread on iOS: 1 entered, 0 left
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onFullscreen(IsolateThread thread, ObjectHandle handle, int fullscreen) {
        MediaView[] view = VIEWS.get(handle);
        FxThread.onFx(() -> view[0].fullscreenChanged(fullscreen != 0));
    }

    // the native close's last step
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        VIEWS.destroy(handle);
    }

    // ================== NATIVE SECTION ==================

    // the id of a new video view that passes the handle to its upcalls, 0 on the desktop
    private static int create0(ObjectHandle handle) {
        MobileNatives.missing();
        return 0;
    }

    private static void setPlayer0(int view, int player) {
        MobileNatives.missing();
    }

    // fits (0), crops (1) or stretches (2) a video of that size to the view's frame, 0 by 0 while unknown
    private static void setFit0(int view, int mode, int width, int height) {
        MobileNatives.missing();
    }

    private static void setBarColor0(int view, int argb) {
        MobileNatives.missing();
    }

    // shows (1) or hides (0) the platform's controls over the video
    private static void setControls0(int view, int shown) {
        MobileNatives.missing();
    }

    // enters (1) or leaves (0) the fullscreen
    private static void setFullscreen0(int view, int fullscreen) {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobilefx_media.c and ios/mobilefx_media.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(MediaView.class)
final class MediaViewSubstitutions {

    @Substitute
    private static int create0(ObjectHandle handle) {
        return MediaViewUpcalls.create(handle);
    }

    @Substitute
    @CFunction("mobilefx_media_view_set_player")
    private static native void setPlayer0(int view, int player);

    @Substitute
    @CFunction("mobilefx_media_view_set_fit")
    private static native void setFit0(int view, int mode, int width, int height);

    @Substitute
    @CFunction("mobilefx_media_view_set_bar_color")
    private static native void setBarColor0(int view, int argb);

    @Substitute
    @CFunction("mobilefx_media_view_set_controls")
    private static native void setControls0(int view, int shown);

    @Substitute
    @CFunction("mobilefx_media_view_set_fullscreen")
    private static native void setFullscreen0(int view, int fullscreen);

}
