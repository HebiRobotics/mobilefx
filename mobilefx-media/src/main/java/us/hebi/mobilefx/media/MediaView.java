package us.hebi.mobilefx.media;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.geometry.Rectangle2D;
import javafx.scene.layout.Region;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.MobileFx;

/**
 * MediaView as AVPlayerLayer and media3's SurfaceView: the video of a MediaPlayer in the scene, after JavaFX's
 * MediaView, with the style class media-view. Create and use it on the FX thread. The video fits the view's layout
 * size, letterboxed in the view's own background with preserveRatio, and the pref size is the media's. Taps go to the
 * nodes over it. A player shows in one view at a time, so binding it here sets the other view's mediaPlayer to null.
 * Departures from JavaFX: no fitWidth, fitHeight, x, y, viewport or smooth, as the layout size is the fit box, and
 * close() frees the native view, which a cleaner does otherwise once a GC notices. On the desktop it shows
 * NativeView's placeholder.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaView extends Region implements AutoCloseable {

    public MediaView() {
        getStyleClass().add("media-view");
        view = MobileFx.nativeView(handle);
        view.setInteractive(false);
        view.accessibleTextProperty().bind(accessibleTextProperty());
        getChildren().add(view);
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

    public final boolean isPreserveRatio() {
        return preserveRatio.get();
    }

    public final void setPreserveRatio(boolean value) {
        preserveRatio.set(value);
    }

    /** Whether the video keeps its aspect ratio, true by default, else it stretches to the view */
    public final BooleanProperty preserveRatioProperty() {
        return preserveRatio;
    }

    /** Closes the native view, never the player, later calls do nothing. Not in JavaFX's MediaView */
    @Override
    public void close() {
        MediaPlayer.checkThread();
        mediaPlayer.unbind();
        setMediaPlayer(null);
        if (getChildren().remove(view)) {
            handle.close();
        }
    }

    @Override
    protected void layoutChildren() {
        Rectangle2D fit = fit(Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset()),
                Math.max(0, getHeight() - snappedTopInset() - snappedBottomInset()),
                mediaWidth(), mediaHeight(), isPreserveRatio());
        view.resizeRelocate(snappedLeftInset() + fit.getMinX(), snappedTopInset() + fit.getMinY(), fit.getWidth(), fit.getHeight());
    }

    @Override
    public Orientation getContentBias() {
        return mediaWidth() > 0 && mediaHeight() > 0 && isPreserveRatio() ? Orientation.HORIZONTAL : null;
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

    // the video's place in an area of that size, centered at the media's aspect ratio, the whole area while unknown
    static Rectangle2D fit(double width, double height, int mediaWidth, int mediaHeight, boolean preserveRatio) {
        if (!preserveRatio || mediaWidth <= 0 || mediaHeight <= 0) {
            return new Rectangle2D(0, 0, width, height);
        }
        double scale = Math.min(width / mediaWidth, height / mediaHeight);
        double fitWidth = mediaWidth * scale;
        double fitHeight = mediaHeight * scale;
        return new Rectangle2D((width - fitWidth) / 2, (height - fitHeight) / 2, fitWidth, fitHeight);
    }

    private int mediaWidth() {
        return shown == null ? 0 : shown.getMedia().getWidth();
    }

    private int mediaHeight() {
        return shown == null ? 0 : shown.getMedia().getHeight();
    }

    private final NativeViewHandle handle = NativeViewHandle.of(create0());
    private final NativeView view;
    // the player bound here, whose media size this view follows
    private MediaPlayer shown;
    private final InvalidationListener sizeChanged = obs -> requestLayout();
    private final ObjectProperty<MediaPlayer> mediaPlayer = new SimpleObjectProperty<>(this, "mediaPlayer") {
        @Override
        protected void invalidated() {
            MediaPlayer.checkThread();
            MediaPlayer player = get();
            if (player == shown) {
                return;
            }
            if (shown != null) {
                shown.getMedia().widthProperty().removeListener(sizeChanged);
                shown.getMedia().heightProperty().removeListener(sizeChanged);
                if (shown.view == MediaView.this) {
                    shown.view = null;
                }
            }
            if (player != null && player.view != null) {
                player.view.setMediaPlayer(null);
            }
            shown = player;
            if (player != null) {
                player.view = MediaView.this;
                player.getMedia().widthProperty().addListener(sizeChanged);
                player.getMedia().heightProperty().addListener(sizeChanged);
            }
            if (handle.getId() != 0) {
                setPlayer0(handle.getId(), player == null ? 0 : player.getId());
            }
            requestLayout();
        }
    };
    private final BooleanProperty preserveRatio = new SimpleBooleanProperty(this, "preserveRatio", true) {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };

    // ================== NATIVE SECTION ==================

    // the id of a new video view, 0 on the desktop
    private static int create0() {
        MobileNatives.missing();
        return 0;
    }

    private static void setPlayer0(int view, int player) {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobilefx_media.c and ios/mobilefx_media.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(MediaView.class)
final class MediaViewSubstitutions {

    @Substitute
    @CFunction("mobilefx_media_view_create")
    private static native int create0();

    @Substitute
    @CFunction("mobilefx_media_view_set_player")
    private static native void setPlayer0(int view, int player);

}
