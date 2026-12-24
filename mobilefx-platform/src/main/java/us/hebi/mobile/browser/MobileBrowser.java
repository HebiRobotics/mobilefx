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
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.internal.PendingRequests;

import java.net.URI;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Shows a web page on top of the app, with a button to return to the app. The app cannot read or change the page.
 * MobilePlatform.openUrl opens a URL in another app instead.
 * <p>
 * This uses SFSafariViewController on iOS and a Chrome Custom Tab on Android.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class MobileBrowser {

    /**
     * @return whether open shows the page inside the app. False on the desktop, and on Android if no browser supports
     * Custom Tabs. In that case open shows the page in the default browser
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Opens the URL with {@link Options#DEFAULT}
     */
    public static void open(String url) {
        open(url, Options.DEFAULT);
    }

    /**
     * Shows the page on top of the app and returns immediately. Can be called from any thread. If no browser on an
     * Android phone supports Custom Tabs, the page opens in the default browser. Does nothing on the desktop, where
     * apps can use MobilePlatform.openUrl instead.
     *
     * @param url an http or https URL. Other schemes are not supported by both systems
     * @throws IllegalArgumentException for any other scheme and for a malformed URL
     */
    public static void open(String url, Options options) {
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(options, "options");
        URI uri = URI.create(url);
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("not an http or https URL: " + url);
        }
        Integer color = options.getToolbarColor();
        Integer controls = options.getControlsColor();
        try (CTypeConversion.CCharPointerHolder chars = MobileNatives.toCString(uri.toASCIIString())) {
            open0(chars.get(), color != null ? 1 : 0, color != null ? color : 0, options.isShowTitle() ? 1 : 0, options.isReaderMode() ? 1 : 0,
                    options.isBarCollapsing() ? 1 : 0, controls != null ? 1 : 0, controls != null ? controls : 0,
                    options.getDismissButton().ordinal(), options.isShowShareButton() ? 1 : 0);
        }
    }

    /**
     * Closes the browser that was opened by {@link #open}. Can be called from any thread. Does nothing on the desktop
     * or if no browser is open. On Android this brings the activity of the app back on top of the Custom Tab. A page in
     * the default browser cannot be closed.
     */
    public static void close() {
        close0();
    }

    /**
     * @param listener called once the browser is gone and the app is in front again, or null for none. On iOS this is
     *                 after the user tapped Done or after close, and on Android when the activity of the app comes
     *                 back
     * @param executor runs the listener
     */
    public static void setOnClosed(Runnable listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        onClosed = listener == null ? null : () -> executor.execute(listener);
    }

    /**
     * Shows a sign-in page in a sheet of the system, which is ASWebAuthenticationSession on iOS and the Auth Tab of
     * Chrome on Android. The sheet shares the cookies of the browser and closes once the page redirects to the callback
     * scheme. Only one sign-in can be shown at a time. Can be called from any thread.
     * <p>
     * If a browser on Android has no Auth Tab, a Custom Tab shows the page instead. This only works if the app declares
     * the scheme with the build property mobile.browser.callbackScheme.
     * <p>
     * Canceling the future closes the sheet, and the next sign-in can start once the sheet is gone. On Android this
     * brings the activity of the app back like {@link #close()}, but only while the app is in front.
     * <p>
     * The future fails immediately with
     * <ul>
     * <li>an IllegalStateException if another sign-in is showing</li>
     * <li>a MobileServiceException of reason UNAVAILABLE if the phone cannot show a sign-in</li>
     * </ul>
     * It fails later with a MobileServiceException of reason FAILED if the sheet reports an error.
     *
     * @param url            the sign-in page, an http or https URL
     * @param callbackScheme the scheme of the redirect without the rest, e.g., "com.example.app" for
     *                       com.example.app://callback
     * @return the full redirect URL as reported by the system, or null if the user closed the sheet. Completes on the
     *         platform thread, see MobilePlatform. On the desktop it is already completed with null
     * @throws IllegalArgumentException if the URL is malformed or not http or https, or if the callback scheme is http,
     *                                  https, or not a plain scheme in lower case. The case matters because Android
     *                                  compares it, and browsers send the scheme in lower case
     */
    public static CompletableFuture<String> authenticate(String url, String callbackScheme) {
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(callbackScheme, "callbackScheme");
        URI uri = URI.create(url);
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("not an http or https URL: " + url);
        }
        if (!SCHEME.matcher(callbackScheme).matches() || "http".equalsIgnoreCase(callbackScheme) || "https".equalsIgnoreCase(callbackScheme)) {
            throw new IllegalArgumentException("not a lower-case callback scheme: " + callbackScheme);
        }
        if (!signingIn.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(new IllegalStateException("another sign-in is showing"));
        }
        CompletableFuture<String> result = new CompletableFuture<>();
        long request = requests.add(result);
        int shown;
        try (CTypeConversion.CCharPointerHolder chars = MobileNatives.toCString(uri.toASCIIString());
             CTypeConversion.CCharPointerHolder schemeChars = MobileNatives.toCString(callbackScheme)) {
            shown = authenticate0(chars.get(), schemeChars.get(), request);
        } catch (Throwable t) {
            requests.remove(request);
            signingIn.set(false);
            throw t;
        }
        if (shown == 0) {
            completeAuthentication(request, null, MobilePlatform.isMobile()
                    ? new MobileServiceException(MobileServiceException.Reason.UNAVAILABLE, "the sign-in is not available") : null);
        } else {
            result.whenComplete((redirect, error) -> {
                if (result.isCancelled()) {
                    cancelAuthentication0(request);
                }
            });
        }
        return result;
    }

    /**
     * The look of the browser. Options are immutable, so each with method returns a copy.
     */
    public static final class Options {

        /** The colors of the system, no title, no reader mode, collapsing bars, a Done button, and a share button */
        public static final Options DEFAULT = new Options(null, false, false, true, null, DismissButton.DONE, true);

        /** The label of the dismiss button on iOS, in the order of SFSafariViewControllerDismissButtonStyle */
        public enum DismissButton {
            DONE, CLOSE, CANCEL
        }

        /**
         * @return the color of the toolbar as 0xAARRGGBB, or null for the color of the system. iOS 27 ignores the color
         * and keeps the glass bar
         */
        public Integer getToolbarColor() {
            return toolbarColor;
        }

        /**
         * @param argb 0xAARRGGBB, or null for the color of the system
         */
        public Options withToolbarColor(Integer argb) {
            return new Options(argb, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether Android shows the title of the page above the URL. iOS always shows only the host
         */
        public boolean isShowTitle() {
            return showTitle;
        }

        public Options withShowTitle(boolean showTitle) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether iOS opens the page in the reader mode of Safari if the page supports it. Ignored on Android
         */
        public boolean isReaderMode() {
            return readerMode;
        }

        public Options withReaderMode(boolean readerMode) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether the bars collapse when the user scrolls down
         */
        public boolean isBarCollapsing() {
            return barCollapsing;
        }

        public Options withBarCollapsing(boolean barCollapsing) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return the color of the buttons on iOS as 0xAARRGGBB, or null for the color of the system. Ignored on
         * Android and on iOS 27
         */
        public Integer getControlsColor() {
            return controlsColor;
        }

        /**
         * @param argb 0xAARRGGBB, or null for the color of the system
         */
        public Options withControlsColor(Integer argb) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, argb, dismissButton, showShareButton);
        }

        /**
         * @return the label of the button that closes the browser on iOS. Ignored on Android
         */
        public DismissButton getDismissButton() {
            return dismissButton;
        }

        public Options withDismissButton(DismissButton dismissButton) {
            Objects.requireNonNull(dismissButton, "dismissButton");
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether Android shows a share button. iOS always has one
         */
        public boolean isShowShareButton() {
            return showShareButton;
        }

        public Options withShowShareButton(boolean showShareButton) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        private Options(Integer toolbarColor, boolean showTitle, boolean readerMode, boolean barCollapsing, Integer controlsColor,
                        DismissButton dismissButton, boolean showShareButton) {
            this.toolbarColor = toolbarColor;
            this.showTitle = showTitle;
            this.readerMode = readerMode;
            this.barCollapsing = barCollapsing;
            this.controlsColor = controlsColor;
            this.dismissButton = dismissButton;
            this.showShareButton = showShareButton;
        }

        private final Integer toolbarColor;
        private final boolean showTitle;
        private final boolean readerMode;
        private final boolean barCollapsing;
        private final Integer controlsColor;
        private final DismissButton dismissButton;
        private final boolean showShareButton;

    }

    // Upcall on the main thread of the host. An exception of the listener is logged, since there is no Java frame below
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onClosed(IsolateThread thread) {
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

    private static void completeAuthentication(long request, String redirect, MobileServiceException error) {
        CompletableFuture<String> result = requests.remove(request);
        if (result == null) {
            return;
        }
        signingIn.set(false);
        if (error != null) {
            result.completeExceptionally(error);
            return;
        }
        result.complete(redirect);
    }

    // Upcall on the main thread of the host, once per authenticate0 that returned 1. Both strings are null if the sheet
    // was closed
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onAuthenticated(IsolateThread thread, long request, CCharPointer redirect, CCharPointer error) {
        onAuthenticated(request, redirect.isNull() ? null : CTypeConversion.toJavaString(redirect),
                error.isNull() ? null : CTypeConversion.toJavaString(error));
    }

    static void onAuthenticated(long request, String redirect, String error) {
        completeAuthentication(request, redirect, error == null ? null : new MobileServiceException(MobileServiceException.Reason.FAILED, error));
    }

    private MobileBrowser() {
    }

    private static volatile Runnable onClosed;
    static final PendingRequests<String> requests = new PendingRequests<>();
    private static final AtomicBoolean signingIn = new AtomicBoolean();
    private static final Pattern SCHEME = Pattern.compile("[a-z][a-z0-9+.-]*");

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void open0(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
                              int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton) {
        MobileNatives.requireLinked();
    }

    private static void close0() {
        MobileNatives.requireLinked();
    }

    // 0 when no sheet is shown. In that case authenticated is not called
    private static int authenticate0(CCharPointer url, CCharPointer callbackScheme, long request) {
        MobileNatives.requireLinked();
        return 0;
    }

    // Closes the sheet of that request. authenticated then reports it closed
    private static void cancelAuthentication0(long request) {
        MobileNatives.requireLinked();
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
    private static void open0(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
                              int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton) {
        MobileBrowserUpcalls.open(url, hasToolbarColor, toolbarArgb, showTitle, readerMode,
                barCollapsing, hasControlsColor, controlsArgb, dismissButton, showShareButton);
    }

    @Substitute
    @CFunction("mobile_browser_close")
    private static native void close0();

    @Substitute
    private static int authenticate0(CCharPointer url, CCharPointer callbackScheme, long request) {
        return MobileBrowserUpcalls.authenticate(url, callbackScheme, request);
    }

    @Substitute
    @CFunction("mobile_browser_cancel_authentication")
    private static native void cancelAuthentication0(long request);

}
