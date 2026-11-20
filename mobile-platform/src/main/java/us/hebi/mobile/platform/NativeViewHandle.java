package us.hebi.mobile.platform;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;

import java.lang.ref.Cleaner;
import java.util.function.Consumer;

/**
 * NativeViewHandle: a view of the platform below the app's, placed in scene px
 * <p>
 * Scene px are points on iOS and dp on Android. The id comes from the platform's add, which a
 * module's own natives call and hand the id back from. Its owner closes it once the view is no longer
 * needed, which frees the native view. A handle that becomes unreachable unclosed closes its view from the
 * cleaner's thread, which is fine since the natives only post to the main thread.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class NativeViewHandle implements AutoCloseable {

    /**
     * @return the one handle of the view with that id, 0 for none, whose calls do nothing (the desktop).
     * A second handle of the same id would close the view under the first
     */
    public static NativeViewHandle of(int id) {
        return new NativeViewHandle(id);
    }

    /** Places the view in scene px, from any thread */
    public void setFrame(double x, double y, double width, double height) {
        if (id != 0) {
            setFrame0(id, x, y, width, height);
        }
    }

    /** Shows or hides the view, which keeps its frame and its contents */
    public void setShown(boolean shown) {
        if (id != 0) {
            setShown0(id, shown ? 1 : 0);
        }
    }

    /** Whether a touch on the view may go to it, true by default. False gives the app every touch there at once */
    public void setInteractive(boolean interactive) {
        if (id != 0) {
            setInteractive0(id, interactive ? 1 : 0);
        }
    }

    /** Light or dark for the view, the handler's if one is set, else iOS's overrideUserInterfaceStyle and nothing on Android */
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

    /** For a view that styles its own contents: gets setAppearance's value on the caller's thread instead of the default */
    public void setOnAppearance(Consumer<MobilePlatform.Appearance> handler) {
        onAppearance = handler;
    }

    /** Removes the view, every later call does nothing */
    @Override
    public void close() {
        closed = true;
        id = 0;
        if (cleanable != null) {
            cleanable.clean();
        }
    }

    /** True once close() was called */
    public boolean isClosed() {
        return closed;
    }

    /** The id the view was added with, which the platform's natives know it by. 0 for none and once closed */
    public int getId() {
        return id;
    }

    private NativeViewHandle(int id) {
        this.id = id;
        this.cleanable = id == 0 ? null : CLEANER.register(this, new Closer(id));
    }

    // Holds only the id, so the handle can become unreachable
    private static final class Closer implements Runnable {

        Closer(int id) {
            this.id = id;
        }

        @Override
        public void run() {
            close0(id);
        }

        private final int id;

    }

    private volatile int id;
    private volatile boolean closed;
    private volatile Consumer<MobilePlatform.Appearance> onAppearance;
    private final Cleaner.Cleanable cleanable;
    private static final Cleaner CLEANER = Cleaner.create();

    // ================== NATIVE SECTION ==================

    private static void setFrame0(int id, double x, double y, double width, double height) {
        MobileNatives.missing();
    }

    private static void setShown0(int id, int shown) {
        MobileNatives.missing();
    }

    private static void setInteractive0(int id, int interactive) {
        MobileNatives.missing();
    }

    private static void setAppearance0(int id, int appearance) {
        MobileNatives.missing();
    }

    private static void close0(int id) {
        MobileNatives.missing();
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
