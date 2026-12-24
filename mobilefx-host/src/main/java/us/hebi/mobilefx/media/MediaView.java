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
 * Shows the video of a MediaPlayer in the scene, with AVPlayerViewController on iOS and PlayerView from media3 on
 * Android. A player can only be in one view at a time, so setting it here sets the mediaPlayer of the previous view to
 * null.
 * <p>
 * The video is letterboxed, cropped, or stretched to the size of the node, see {@link #contentModeProperty()}. The insets of
 * the node only add to the pref size, which is the size of the video. The bars around the video have the color of the
 * first background fill. They are always opaque, because the color is blended over black. The bars are black if there
 * is no fill, or if the first fill is not a plain color (e.g., a gradient).
 * <p>
 * Create and use the view on the FX thread. close() frees the native view. Taps go to the nodes on top of the view,
 * because interactive is false by default. Captions follow the caption setting of the system. The style class is
 * media-view. On the desktop it shows the placeholder of NativeView.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaView extends NativeView {

    /** How the video fills the view: the whole video with bars, cropped to fill the view, or stretched to the view */
    public enum ContentMode {FIT, CROP, STRETCH}

    public MediaView() {
        FxThread.checkThread();
        var self = new MediaView[1];
        ObjectHandle upcalls = VIEWS.create(self);
        var view = NativeViewHandle.of(create0(upcalls));
        if (view.getId() == 0) {
            VIEWS.destroy(upcalls);
        }
        super(MobileFx.createPeer(view));
        self[0] = this;
        getStyleClass().add("media-view");
        setInteractive(false);
        backgroundProperty().addListener(obs -> pushBarColor());
        pushBarColor();
        pushContentMode();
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

    /** The player of the video, or null for none. A player without a view only plays the audio. */
    public final ObjectProperty<MediaPlayer> mediaPlayerProperty() {
        return mediaPlayer;
    }

    public final ContentMode getContentMode() {
        return contentMode.get();
    }

    public final void setContentMode(ContentMode value) {
        contentMode.set(value);
    }

    /** How the video fills the view, FIT by default */
    public final ObjectProperty<ContentMode> contentModeProperty() {
        return contentMode;
    }

    public final boolean isNativeControls() {
        return nativeControls.get();
    }

    public final void setNativeControls(boolean value) {
        nativeControls.set(value);
    }

    /**
     * Whether the view shows the controls of the platform, false by default. The controls can play, seek, enter
     * fullscreen, and select captions and tracks. On iOS they also have picture in picture and AirPlay.
     * <p>
     * The controls only get taps with setInteractive(true). Without it, the controls on Android show once and never
     * come back.
     */
    public final BooleanProperty nativeControlsProperty() {
        return nativeControls;
    }

    /**
     * Shows the video in fullscreen with the controls of the platform. The fullscreen ends when the user leaves it or
     * with {@link #exitFullScreen()}. The player keeps playing, and the fullscreen of another view ends first.
     * <ul>
     * <li>iOS: uses the fullscreen of AVPlayerViewController and does nothing without a player
     * <li>Android: the view covers the app and hides the system bars. Navigating back also leaves the fullscreen
     * </ul>
     * If the view does not show yet, the fullscreen starts once it does. Does nothing on the desktop or if the view is
     * closed.
     */
    public final void enterFullScreen() {
        FxThread.checkThread();
        if (getNativeId() != 0) {
            setFullscreen0(getNativeId(), 1);
        }
    }

    /** Leaves the fullscreen. If enterFullScreen() was called but the fullscreen has not started yet, this cancels it. */
    public final void exitFullScreen() {
        FxThread.checkThread();
        if (getNativeId() != 0) {
            setFullscreen0(getNativeId(), 0);
        }
    }

    public final boolean isFullScreen() {
        return fullScreen.get();
    }

    /**
     * Whether the video shows in fullscreen. The app, the controls of the platform, and navigating back can change
     * this. The value changes a moment after a call, once the platform reports it. It is always false on the desktop
     * and after close().
     */
    public final ReadOnlyBooleanProperty fullScreenProperty() {
        return fullScreen.getReadOnlyProperty();
    }

    /** Closes the native view. The player stays open, and later calls do nothing. */
    @Override
    public void close() {
        FxThread.checkThread();
        if (isClosed()) {
            return;
        }
        mediaPlayer.unbind();
        setMediaPlayer(null);
        fullScreen.set(false);
        super.close();
    }

    @Override
    public Orientation getContentBias() {
        return getMediaWidth() > 0 && getMediaHeight() > 0 && getContentMode() != ContentMode.STRETCH ? Orientation.HORIZONTAL : null;
    }

    @Override
    protected double computePrefWidth(double height) {
        return snappedLeftInset() + getMediaWidth() + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        double content = width - snappedLeftInset() - snappedRightInset();
        double height = getContentBias() != null && width >= 0 ? content * getMediaHeight() / getMediaWidth() : getMediaHeight();
        return snappedTopInset() + height + snappedBottomInset();
    }

    // the fit and media size, sent when they change
    private void pushContentMode() {
        int mode = getContentMode().ordinal();
        int width = getMediaWidth();
        int height = getMediaHeight();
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

    // sends the color of the bars, which is the first background fill over black, or black if the fill is not a plain
    // color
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

    // Called when the platform has entered or left the fullscreen. Does nothing once closed.
    void handleFullScreenChanged(boolean value) {
        if (!isClosed()) {
            fullScreen.set(value);
        }
    }

    private int getMediaWidth() {
        return shown == null ? 0 : shown.getVideoWidth();
    }

    private int getMediaHeight() {
        return shown == null ? 0 : shown.getVideoHeight();
    }

    // the player that is currently shown, null for none. The listeners for the video size are on this player
    private MediaPlayer shown;
    // the fit and media size last sent, -1 before the first
    private int sentMode = -1, sentWidth = -1, sentHeight = -1;
    private final InvalidationListener sizeChanged = obs -> {
        pushContentMode();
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
            pushContentMode();
            requestLayout();
        }
    };
    private final ObjectProperty<ContentMode> contentMode = new SimpleObjectProperty<>(this, "contentMode", ContentMode.FIT) {
        @Override
        protected void invalidated() {
            pushContentMode();
            requestLayout();
        }
    };
    private final BooleanProperty nativeControls = new SimpleBooleanProperty(this, "nativeControls") {
        @Override
        protected void invalidated() {
            pushControls();
        }
    };
    private final ReadOnlyBooleanWrapper fullScreen = new ReadOnlyBooleanWrapper(this, "fullScreen");
    // A one-element holder per view, because create0 needs the handle before the constructor can call super
    private static final NativeHandles<MediaView[]> VIEWS = new NativeHandles<>("media view");

    // ================== UPCALLS ==================

    // Called on the main thread of the OS, which is the FX thread on iOS. 1 for entered, 0 for left
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onFullscreen(IsolateThread thread, ObjectHandle handle, int fullscreen) {
        MediaView[] view = VIEWS.get(handle);
        FxThread.runOnFx(() -> view[0].handleFullScreenChanged(fullscreen != 0));
    }

    // the last step of the native close
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        VIEWS.destroy(handle);
    }

    // ================== NATIVE SECTION ==================

    // the id of a new video view that passes the handle to its upcalls, 0 on the desktop
    private static int create0(ObjectHandle handle) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void setPlayer0(int view, int player) {
        MobileNatives.requireLinked();
    }

    // Fits (0), crops (1), or stretches (2) a video of that size to the frame of the view. The size is 0 by 0 while
    // unknown.
    private static void setFit0(int view, int mode, int width, int height) {
        MobileNatives.requireLinked();
    }

    private static void setBarColor0(int view, int argb) {
        MobileNatives.requireLinked();
    }

    // shows (1) or hides (0) the controls of the platform over the video
    private static void setControls0(int view, int shown) {
        MobileNatives.requireLinked();
    }

    // enters (1) or leaves (0) the fullscreen
    private static void setFullscreen0(int view, int fullscreen) {
        MobileNatives.requireLinked();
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
