package us.hebi.mobile.platform;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;

import us.hebi.mobile.platform.internal.NativeHandles;

import java.util.function.Consumer;

/**
 * A native view that is placed below the view of the app, in scene px. These are points on iOS and dp on Android.
 * <p>
 * The native code of a module adds the view and returns the id for this handle (mobile_platform_native_view_add on iOS,
 * MobileNativeViews.add on Android). The owner has to close the handle once the view is no longer needed. This frees
 * the native view, which stays otherwise.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class NativeViewHandle implements AutoCloseable {

    /**
     * @return the handle of the view with that id. Create only one per id, since a second handle would close the view
     * under the first. The calls of a handle for 0 (the desktop) do nothing.
     */
    public static NativeViewHandle of(int id) {
        return new NativeViewHandle(id);
    }

    /** Places the view in scene px. Can be called from any thread. */
    public void setFrame(double x, double y, double width, double height) {
        if (id != 0) {
            setFrame0(id, x, y, width, height);
        }
    }

    /** Shows or hides the view. A hidden view keeps its frame and its contents. */
    public void setShown(boolean shown) {
        if (id != 0) {
            setShown0(id, shown ? 1 : 0);
        }
    }

    /**
     * Whether the view can receive touches, true by default. If false, the app gets every touch on the view
     * immediately.
     */
    public void setInteractive(boolean interactive) {
        if (id != 0) {
            setInteractive0(id, interactive ? 1 : 0);
        }
    }

    /**
     * Sets the view to light or dark. A handler that was set with setAppearanceHandler replaces the default, which is
     * overrideUserInterfaceStyle on iOS and nothing on Android.
     */
    public void setAppearance(MobilePlatform.Appearance appearance) {
        if (id == 0) {
            return;
        }
        Consumer<MobilePlatform.Appearance> handler = onAppearance;
        if (handler != null) {
            handler.accept(appearance);
            return;
        }
        setAppearance0(id, switch (appearance) {
            case SYSTEM -> -1;
            case LIGHT -> 0;
            case DARK -> 1;
        });
    }

    /**
     * Sets a handler for a view that styles its contents itself. It receives the value of setAppearance on the thread
     * of the caller, and replaces the default.
     */
    public void setAppearanceHandler(Consumer<MobilePlatform.Appearance> handler) {
        onAppearance = handler;
    }

    /** Removes the view. Later calls on this handle do nothing. */
    @Override
    public void close() {
        int closing;
        synchronized (this) {
            closing = id;
            closed = true;
            id = 0;
        }
        if (closing != 0) {
            VIEWS.decrementOpenCount();
            close0(closing);
        }
    }

    /** True once close() was called */
    public boolean isClosed() {
        return closed;
    }

    /** The id that the view was added with, which the natives use to find it. 0 without a view and once closed. */
    public int getId() {
        return id;
    }

    private NativeViewHandle(int id) {
        this.id = id;
        if (id != 0) {
            VIEWS.incrementOpenCount();
        }
    }

    private volatile int id;
    private volatile boolean closed;
    private volatile Consumer<MobilePlatform.Appearance> onAppearance;
    private static final NativeHandles<NativeViewHandle> VIEWS = new NativeHandles<>("native view");

    // ================== NATIVE SECTION ==================

    private static void setFrame0(int id, double x, double y, double width, double height) {
        MobileNatives.requireLinked();
    }

    private static void setShown0(int id, int shown) {
        MobileNatives.requireLinked();
    }

    private static void setInteractive0(int id, int interactive) {
        MobileNatives.requireLinked();
    }

    private static void setAppearance0(int id, int appearance) {
        MobileNatives.requireLinked();
    }

    private static void close0(int id) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobile_platform_native_view.c and ios/mobile_platform_native_view.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(NativeViewHandle.class)
final class NativeViewHandleSubstitutions {

    @Substitute
    @CFunction("mobile_platform_native_view_set_frame")
    private static native void setFrame0(int id, double x, double y, double width, double height);

    @Substitute
    @CFunction("mobile_platform_native_view_set_shown")
    private static native void setShown0(int id, int shown);

    @Substitute
    @CFunction("mobile_platform_native_view_set_interactive")
    private static native void setInteractive0(int id, int interactive);

    @Substitute
    @CFunction("mobile_platform_native_view_set_appearance")
    private static native void setAppearance0(int id, int appearance);

    @Substitute
    @CFunction("mobile_platform_native_view_close")
    private static native void close0(int id);

}
