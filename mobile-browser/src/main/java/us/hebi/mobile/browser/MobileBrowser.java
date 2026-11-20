package us.hebi.mobile.browser;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;

import java.net.URI;
import java.util.Objects;
import java.util.concurrent.Executor;

/**
 * The in-app browser, which shows a web page over the app and returns to it: SFSafariViewController
 * on iOS, a Chrome Custom Tab on Android. MobilePlatform.openUrl hands a URL to another app instead.
 * Neither system lets the app read or change the page.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class MobileBrowser {

    /**
     * @return whether open shows the in-app browser. False on Android without a browser that
     * offers Custom Tabs, where open shows the default browser, and on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Opens the URL with the default options, as open(uri, Options.DEFAULT)
     */
    public static void open(URI uri) {
        open(uri, Options.DEFAULT);
    }

    /**
     * Shows the page over the app, from any thread. Returns at once. On Android without a browser
     * that offers Custom Tabs the default browser opens it. Does nothing on the desktop, where a
     * desktop build of the app uses MobilePlatform.openUrl
     *
     * @param uri an http or https URI, the only ones both systems show
     * @throws IllegalArgumentException for any other scheme
     */
    public static void open(URI uri, Options options) {
        Objects.requireNonNull(uri, "uri");
        Objects.requireNonNull(options, "options");
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("not an http or https URI: " + uri);
        }
        Integer color = options.getToolbarColor();
        try (CTypeConversion.CCharPointerHolder url = MobileNatives.toCString(uri.toASCIIString())) {
            open0(url.get(), color != null ? 1 : 0, color != null ? color : 0, options.isShowTitle() ? 1 : 0, options.isReaderMode() ? 1 : 0);
        }
    }

    /**
     * Dismisses the browser on iOS, from any thread. Does nothing on Android, whose Custom Tab
     * only the user closes, and on the desktop
     */
    public static void close() {
        close0();
    }

    /**
     * @param listener called once the browser is gone and the app is in front again, null for none.
     *                 On iOS after the user tapped Done or close dismissed it, on Android when the
     *                 app's activity comes back after open
     * @param executor runs the listener
     */
    public static void setOnClosed(Runnable listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        onClosed = listener == null ? null : () -> executor.execute(listener);
    }

    /**
     * @param listener called on the platform's thread, as for setOnClosed(listener, executor)
     */
    public static void setOnClosed(Runnable listener) {
        onClosed = listener;
    }

    /**
     * What the browser looks like. Immutable, each with method returns a copy.
     */
    public static final class Options {

        /** The system's colors, no title and no reader mode */
        public static final Options DEFAULT = new Options(null, false, false);

        /**
         * @return the toolbar's color as 0xAARRGGBB, null for the system's
         */
        public Integer getToolbarColor() {
            return toolbarColor;
        }

        /**
         * @param argb 0xAARRGGBB, null for the system's
         */
        public Options withToolbarColor(Integer argb) {
            return new Options(argb, showTitle, readerMode);
        }

        /**
         * @return whether Android shows the page's title above its URL. iOS always shows the host only
         */
        public boolean isShowTitle() {
            return showTitle;
        }

        public Options withShowTitle(boolean showTitle) {
            return new Options(toolbarColor, showTitle, readerMode);
        }

        /**
         * @return whether iOS opens the page in Safari's reader mode where it has one. Ignored on Android
         */
        public boolean isReaderMode() {
            return readerMode;
        }

        public Options withReaderMode(boolean readerMode) {
            return new Options(toolbarColor, showTitle, readerMode);
        }

        private Options(Integer toolbarColor, boolean showTitle, boolean readerMode) {
            this.toolbarColor = toolbarColor;
            this.showTitle = showTitle;
            this.readerMode = readerMode;
        }

        private final Integer toolbarColor;
        private final boolean showTitle;
        private final boolean readerMode;

    }

    // Upcall on the host's main thread. What the listener throws is logged, there is no Java frame below
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(name = "mobile_browser_on_closed")
    static void closed(IsolateThread thread) {
        Runnable listener = onClosed;
        if (listener == null) {
            return;
        }
        try {
            listener.run();
        } catch (Throwable t) {
            System.getLogger("mobile-browser").log(System.Logger.Level.ERROR, "the closed listener threw", t);
        }
    }

    private MobileBrowser() {
    }

    private static volatile Runnable onClosed;

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.missing();
        return 0;
    }

    private static void open0(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode) {
        MobileNatives.missing();
    }

    private static void close0() {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobile_browser.c and ios/mobile_browser.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileBrowser.class)
final class MobileBrowserSubstitutions {

    @Substitute
    @CFunction("mobile_browser_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_browser_open")
    private static native void open0(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode);

    @Substitute
    @CFunction("mobile_browser_close")
    private static native void close0();

}
