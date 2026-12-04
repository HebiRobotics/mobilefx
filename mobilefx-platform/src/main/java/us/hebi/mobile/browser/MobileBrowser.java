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
 * The in-app browser, which shows a web page over the app and returns to it: SFSafariViewController
 * on iOS, and a Chrome Custom Tab on Android. MobilePlatform.openUrl passes a URL to another app instead.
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
     * Opens the URL with the default options, like open(uri, Options.DEFAULT)
     */
    public static void open(URI uri) {
        open(uri, Options.DEFAULT);
    }

    /**
     * Shows the page over the app, from any thread. Returns at once. On Android without a browser
     * that offers Custom Tabs, the default browser opens it. Does nothing on the desktop, where a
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
        Integer controls = options.getControlsColor();
        try (CTypeConversion.CCharPointerHolder url = MobileNatives.toCString(uri.toASCIIString())) {
            open0(url.get(), color != null ? 1 : 0, color != null ? color : 0, options.isShowTitle() ? 1 : 0, options.isReaderMode() ? 1 : 0,
                    options.isBarCollapsing() ? 1 : 0, controls != null ? 1 : 0, controls != null ? controls : 0,
                    options.getDismissButton().ordinal(), options.isShowShareButton() ? 1 : 0);
        }
    }

    /**
     * Dismisses the browser shown by open, from any thread. On Android it brings the app's activity
     * back over the Custom Tab, and does nothing for the default browser used by open without Custom
     * Tabs. Does nothing when no browser is up and on the desktop
     */
    public static void close() {
        close0();
    }

    /**
     * @param listener called once the browser is gone and the app is in front again, null for none.
     *                 On iOS after the user tapped Done or close dismissed it, and on Android when the
     *                 app's activity comes back after open
     * @param executor runs the listener
     */
    public static void setOnClosed(Runnable listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        onClosed = listener == null ? null : () -> executor.execute(listener);
    }

    /**
     * Signs the user in on the system's sheet, ASWebAuthenticationSession on iOS and Chrome's Auth
     * Tab on Android, from any thread. The sheet shares the browser's cookies and closes itself
     * once the page redirects to the callback scheme. On Android without an Auth Tab a Custom Tab
     * shows the page, and the app declares the scheme with the build property mobile.browser.callbackScheme
     *
     * @param uri            an http or https URI, the sign-in page
     * @param callbackScheme the bare scheme of the redirect, "com.example.app" for com.example.app://callback
     * @return the full redirect URI, completed on the host's main thread. Null when the user closed the
     * sheet, and already completed on the desktop. Fails at once with an IllegalStateException while
     * another sign-in is showing, and with a MobileServiceException of reason UNAVAILABLE when the phone
     * cannot show one. Fails later with reason FAILED and the system's message when the sheet fails.
     * Cancelling the future closes the sheet. On iOS that is ASWebAuthenticationSession.cancel. On Android
     * the app's activity is brought back as close does, but only while the app is in front. The future
     * stays cancelled, and the next sign-in can start once the sheet is gone
     * @throws IllegalArgumentException for a URI other than http or https, and for a callback scheme
     *                                  that is not a bare lower-case scheme or is http or https. Android
     *                                  matches the scheme by case, and browsers send it in lower case
     */
    public static CompletableFuture<URI> authenticate(URI uri, String callbackScheme) {
        Objects.requireNonNull(uri, "uri");
        Objects.requireNonNull(callbackScheme, "callbackScheme");
        String scheme = uri.getScheme();
        if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
            throw new IllegalArgumentException("not an http or https URI: " + uri);
        }
        if (!SCHEME.matcher(callbackScheme).matches() || "http".equalsIgnoreCase(callbackScheme) || "https".equalsIgnoreCase(callbackScheme)) {
            throw new IllegalArgumentException("not a lower-case callback scheme: " + callbackScheme);
        }
        if (!signingIn.compareAndSet(false, true)) {
            return CompletableFuture.failedFuture(new IllegalStateException("another sign-in is showing"));
        }
        CompletableFuture<URI> result = new CompletableFuture<>();
        long request = requests.add(result);
        int shown;
        try (CTypeConversion.CCharPointerHolder url = MobileNatives.toCString(uri.toASCIIString());
             CTypeConversion.CCharPointerHolder schemeChars = MobileNatives.toCString(callbackScheme)) {
            shown = authenticate0(url.get(), schemeChars.get(), request);
        } catch (Throwable t) {
            requests.remove(request);
            signingIn.set(false);
            throw t;
        }
        if (shown == 0) {
            authenticationDone(request, null, MobilePlatform.isMobile()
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
     * What the browser looks like. Immutable, so each with method returns a copy.
     */
    public static final class Options {

        /** The system's colors, no title and no reader mode, collapsing bars, Done, and a share button */
        public static final Options DEFAULT = new Options(null, false, false, true, null, DismissButton.DONE, true);

        /** The label of the iOS button that dismisses the browser, in the order of SFSafariViewControllerDismissButtonStyle */
        public enum DismissButton {
            DONE, CLOSE, CANCEL
        }

        /**
         * @return the toolbar's color as 0xAARRGGBB, null for the system's. iOS 27 ignores it and keeps its glass bar
         */
        public Integer getToolbarColor() {
            return toolbarColor;
        }

        /**
         * @param argb 0xAARRGGBB, null for the system's
         */
        public Options withToolbarColor(Integer argb) {
            return new Options(argb, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether Android shows the page's title above its URL. iOS always shows the host only
         */
        public boolean isShowTitle() {
            return showTitle;
        }

        public Options withShowTitle(boolean showTitle) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether iOS opens the page in Safari's reader mode where it has one. Ignored on Android
         */
        public boolean isReaderMode() {
            return readerMode;
        }

        public Options withReaderMode(boolean readerMode) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether the bars collapse as the user scrolls down the page
         */
        public boolean isBarCollapsing() {
            return barCollapsing;
        }

        public Options withBarCollapsing(boolean barCollapsing) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return the color of the iOS buttons as 0xAARRGGBB, null for the system's. Ignored on Android and
         * on iOS 27
         */
        public Integer getControlsColor() {
            return controlsColor;
        }

        /**
         * @param argb 0xAARRGGBB, null for the system's
         */
        public Options withControlsColor(Integer argb) {
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, argb, dismissButton, showShareButton);
        }

        /**
         * @return the label of the button that dismisses the browser on iOS. Ignored on Android
         */
        public DismissButton getDismissButton() {
            return dismissButton;
        }

        public Options withDismissButton(DismissButton dismissButton) {
            Objects.requireNonNull(dismissButton, "dismissButton");
            return new Options(toolbarColor, showTitle, readerMode, barCollapsing, controlsColor, dismissButton, showShareButton);
        }

        /**
         * @return whether Android offers to share the page. iOS always does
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

    // Upcall on the host's main thread. An exception of the listener is logged, since there is no Java frame below
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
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

    // A redirect from the system that java.net.URI rejects fails the sign-in
    private static void authenticationDone(long request, String redirect, MobileServiceException error) {
        CompletableFuture<URI> result = requests.remove(request);
        if (result == null) {
            return;
        }
        signingIn.set(false);
        if (error != null) {
            result.completeExceptionally(error);
            return;
        }
        if (redirect == null) {
            result.complete(null);
            return;
        }
        try {
            result.complete(URI.create(redirect));
        } catch (IllegalArgumentException e) {
            result.completeExceptionally(new MobileServiceException(MobileServiceException.Reason.FAILED, "not a URI: " + redirect, e));
        }
    }

    // Upcall on the host's main thread, once per authenticate0 that returned 1. Null for both means the sheet was
    // closed
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void authenticated(IsolateThread thread, long request, CCharPointer redirect, CCharPointer error) {
        authenticated(request, redirect.isNull() ? null : CTypeConversion.toJavaString(redirect),
                error.isNull() ? null : CTypeConversion.toJavaString(error));
    }

    static void authenticated(long request, String redirect, String error) {
        authenticationDone(request, redirect, error == null ? null : new MobileServiceException(MobileServiceException.Reason.FAILED, error));
    }

    private MobileBrowser() {
    }

    private static volatile Runnable onClosed;
    static final PendingRequests<URI> requests = new PendingRequests<>();
    private static final AtomicBoolean signingIn = new AtomicBoolean();
    private static final Pattern SCHEME = Pattern.compile("[a-z][a-z0-9+.-]*");

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.missing();
        return 0;
    }

    private static void open0(CCharPointer url, int hasToolbarColor, int toolbarArgb, int showTitle, int readerMode,
                              int barCollapsing, int hasControlsColor, int controlsArgb, int dismissButton, int showShareButton) {
        MobileNatives.missing();
    }

    private static void close0() {
        MobileNatives.missing();
    }

    // 0 when no sheet is shown. In that case authenticated is not called
    private static int authenticate0(CCharPointer url, CCharPointer callbackScheme, long request) {
        MobileNatives.missing();
        return 0;
    }

    // Closes the sheet of that request. authenticated then reports it closed
    private static void cancelAuthentication0(long request) {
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
