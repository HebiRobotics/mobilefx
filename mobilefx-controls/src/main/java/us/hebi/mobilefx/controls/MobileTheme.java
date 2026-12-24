package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableDoubleValue;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.DialogPane;
import javafx.scene.control.PopupControl;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.stage.Modality;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The look of the platform for every window of the app. The platform's stylesheet (ios.css or
 * android.css) is the user-agent stylesheet of the whole application, so plain JavaFX controls,
 * dialogs, and popups get it without app code. The appearance sets each scene's color scheme, and the dark
 * tokens of the stylesheets follow it. The animations set each scene's reduced motion preference and
 * :motion-reduced, :motion-cross-fade, or :motion-off on its root. {@link Motion} and the stylesheets'
 * transitions follow these and Android's motion scheme ({@link #androidMotionProperty()}). The root of each
 * scene also gets :ios or :android and :dark ({@link #darkProperty()}) for the app's own stylesheets.
 * A seed color ({@link #accentProperty()}, for dark {@link #accentDarkProperty()}) restyles the accent, and on
 * Android also the neutrals tinted by Material.
 * A long press shows a node's tooltip on its root. A finger held past iOS's long press still acts when it lifts
 * ({@link TouchHold}), and on iOS a button also acts on a lift close to it ({@link LiftBand}).
 * Everything switches live, on the FX thread. The Android theme brings its own Roboto, also for Android,
 * where JavaFX finds Roboto as a regular font only. The iOS theme draws in the system font, SF, on Apple's systems and
 * in the same Roboto elsewhere, so its text measures the same on every other desktop.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Object.class, resources = {"theme/ios.css", "theme/android.css", "theme/third-party/*.css", "theme/fonts/*.ttf"})
public final class MobileTheme {

    public enum Appearance {
        /**
         * Follows the system, through JavaFX's platform preferences or the source given to {@link Host#setSystemDark}
         */
        SYSTEM,
        LIGHT,
        DARK
    }

    public enum Animations {
        /**
         * Follows the system's reduced motion, through JavaFX's platform preferences or the source
         * given to {@link Host#setSystemReducedMotion}. The level depends on the theme's platform: REDUCED for
         * iOS's Reduce Motion, CROSS_FADE when Prefer Cross-Fade Transitions is on as well
         * ({@link Host#setSystemCrossFade}), and OFF for Android's Remove animations
         */
        SYSTEM,
        /**
         * Everything moves
         */
        FULL,
        /**
         * As iOS's Reduce Motion. Nothing stretches, zooms, or overshoots. Pages and sheets still slide
         */
        REDUCED,
        /**
         * As iOS's Reduce Motion with Prefer Cross-Fade Transitions. Same as REDUCED, and pages and sheets cross-fade
         * instead of sliding
         */
        CROSS_FADE,
        /**
         * As Android's Remove animations. Everything changes at once, and only the progress indicators run
         */
        OFF
    }

    /**
     * How Android's motion moves, as Compose Material3's MotionScheme. iOS's motion does not change with it.
     */
    public enum AndroidMotion {
        /**
         * MotionScheme.standard(), the springs of Compose's MaterialTheme
         */
        STANDARD,
        /**
         * MotionScheme.expressive(), the bouncier and slower springs of Material 3 Expressive
         */
        EXPRESSIVE,
        /**
         * Material Components (Views) easing, the durations and curves from before the springs
         */
        VIEWS
    }

    /**
     * Sets the stylesheet and starts following the windows, once
     */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        updateDark();
        Application.setUserAgentStylesheet(themeSheet());
        platform.addListener((obs, old, value) -> {
            Application.setUserAgentStylesheet(themeSheet());
            Window.getWindows().forEach(MobileTheme::follow);
        });
        appearance.addListener(obs -> followScheme());
        // for the scheme of SYSTEM without a source, as on the desktop
        Platform.getPreferences().colorSchemeProperty().addListener(obs -> followScheme());
        animations.addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        androidMotion.addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        accent.addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        accentDark.addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        // for the level of SYSTEM without a source, as on the desktop
        Platform.getPreferences().reducedMotionProperty().addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(MobileTheme::follow);
            }
        });
        Window.getWindows().forEach(MobileTheme::follow);
    }

    /**
     * Hides the topmost JavaFX popup window over the window, as back does, for example for an app's back handler
     * without a shell. A Dialog or Alert over the window first closes what is open inside it, then closes with its
     * cancel button
     *
     * @return false when none was showing, true also for a Dialog that stays as it has no cancel button
     */
    public static boolean hidePopup(Window window) {
        Stage dialog = dialogOver(window);
        if (dialog == null) {
            return hideOwnPopup(window);
        }
        if (!hideOwnPopup(dialog) && !fireCancel(dialog)) {
            // as its close button, which a Dialog without a cancel button refuses. Back then stays with the dialog,
            // as Android's back does on a dialog that is not cancelable
            Event.fireEvent(dialog, new WindowEvent(dialog, WindowEvent.WINDOW_CLOSE_REQUEST));
        }
        return true;
    }

    // The cancel button itself where the Dialog has one. The close button closes a Dialog shown before with the
    // result left over from then (Dialog.close), and the stage does not expose its Dialog
    private static boolean fireCancel(Stage dialog) {
        if (dialog.getScene() != null && dialog.getScene().getRoot() instanceof DialogPane pane
                && pane.lookupButton(SceneDialog.cancelType(pane)) instanceof Button cancel && !cancel.isDisabled()) {
            cancel.fire();
            return true;
        }
        return false;
    }

    private static boolean hideOwnPopup(Window window) {
        var windows = Window.getWindows();
        // Windows lists them in the order they came up, a submenu after its menu
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (windows.get(i) instanceof PopupWindow popup && isOwnPopup(popup, window)) {
                // not through its onAutoHide, which treats the mouse left over the box by Android's tap as a press
                // on it (JDK-8118434) and drops the next tap
                if (popup instanceof PopupControl control && control.getSkin() != null
                        && control.getSkin().getSkinnable() instanceof ComboBoxBase<?> box) {
                    box.hide();
                    return true;
                }
                // as its own Escape would
                popup.hide();
                if (popup.getOnAutoHide() != null) {
                    popup.getOnAutoHide().handle(new Event(popup, popup, Event.ANY));
                }
                return true;
            }
        }
        return false;
    }

    /**
     * The stylesheet of a platform, for example for Application.setUserAgentStylesheet without {@link #install}.
     * Set on a scene only, it leaves stock popups and dialog windows under the application's stylesheet, Modena. In
     * that case the popup of a ComboBox or DatePicker runs its first CSS pass under Modena, where lookups fail and log
     * warnings, and a stock dialog's own window keeps Modena's look. It is a URL, or a data: URI for iOS off Apple's
     * systems, where the theme's System font becomes the bundled Roboto. It is also a data: URI when the app sets a
     * font ({@link #setFontFamily}). The first call for Android, and for iOS off Apple's systems, loads that Roboto
     * ({@link #loadFonts}). It uses the default text size.
     */
    public static String getStylesheet(MobileOs platform) {
        String name = themeResource(platform);
        loadFontsFor(platform);
        if (fontFamily != null || platform == MobileOs.IOS && !systemFontIsSf()) {
            return FontScaleSheet.of(platform, 1);
        }
        return Objects.requireNonNull(MobileTheme.class.getResource(name), name).toExternalForm();
    }

    // iOS and macOS, where JavaFX's System font is SF
    static boolean systemFontIsSf() {
        return MobileOs.current() == MobileOs.IOS || System.getProperty("os.name", "").startsWith("Mac");
    }

    // the platform's stylesheet relative to this class
    static String themeResource(MobileOs platform) {
        return switch (platform) {
            case IOS -> "theme/ios.css";
            case ANDROID -> "theme/android.css";
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    static double fontScale() {
        double scale = systemFontScale == null ? 1 : systemFontScale.get();
        return scale > 0 && scale < Double.POSITIVE_INFINITY ? scale : 1;
    }

    // the platform's stylesheet at the system's text size
    private static String themeSheet() {
        MobileOs value = platform.get();
        double scale = fontScale();
        if (scale == 1) {
            return getStylesheet(value);
        }
        loadFontsFor(value);
        return FontScaleSheet.of(value, scale);
    }

    // the bundled Roboto where the platform's theme draws in it
    private static void loadFontsFor(MobileOs platform) {
        if (platform == MobileOs.ANDROID || !systemFontIsSf()) {
            loadFonts();
        }
    }

    /**
     * Loads the bundled Roboto, Regular and Bold as "Roboto" and Medium as "Roboto Medium", once. {@link #install}
     * and {@link #getStylesheet} do this for Android, and for iOS off Apple's systems. An app that sets the Android
     * theme's stylesheet itself calls it before the first scene.
     */
    public static void loadFonts() {
        if (fontsLoaded) {
            return;
        }
        fontsLoaded = true;
        // JavaFX knows a regular and a bold font per family, so Medium becomes a family of its own, "Roboto Medium".
        // Android's own Roboto lacks it. On Android 13 (S20) JavaFX's AndroidFontFinder has no system_fonts.xml. It
        // links Roboto only as DroidSans, with regular and bold both pointing to the default instance of one variable
        // font.
        for (String weight : List.of("Regular", "Medium", "Bold")) {
            String name = "theme/fonts/Roboto-" + weight + ".ttf";
            try (var font = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
                // null where JavaFX cannot load it, the system's font stays in that case
                Font.loadFont(font, 16);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        // Android's System font is also named Roboto and would replace the bundled one when it is first used.
        // JavaFX keeps the bundled one if it is looked up before that.
        Font.font("Roboto");
    }

    /**
     * IOS or ANDROID, initially {@link MobileOs#family()}. Picks the stylesheet, also on the phones, for example for a
     * preview of the other platform. Throws for any other value. Open menus, action sheets, and modal bottom sheets
     * keep the form they opened with. They take only the new colors and sizes. A docked bottom sheet takes the new
     * form once it stops moving.
     */
    public static ObjectProperty<MobileOs> platformProperty() {
        return platform;
    }

    public static MobileOs getPlatform() {
        return platform.get();
    }

    public static void setPlatform(MobileOs value) {
        platform.set(value);
    }

    public static ObjectProperty<Appearance> appearanceProperty() {
        return appearance;
    }

    public static Appearance getAppearance() {
        return appearance.get();
    }

    public static void setAppearance(Appearance value) {
        appearance.set(value);
    }

    /**
     * Whether the theme draws dark. This follows the appearance, and for SYSTEM the source given to
     * {@link Host#setSystemDark} or else JavaFX's platform preferences. Also sets :dark on the root of each scene for
     * the app's own stylesheets. False until {@link #install}.
     */
    public static ReadOnlyBooleanProperty darkProperty() {
        return dark.getReadOnlyProperty();
    }

    public static boolean isDark() {
        return dark.get();
    }

    /** The platform and whether it draws dark, such as "ios-dark" for a directory of snapshots. Light until {@link #install}. */
    public static String getName() {
        return platform.get().name().toLowerCase(Locale.ROOT) + (dark.get() ? "-dark" : "-light");
    }

    private static void followScheme() {
        updateDark();
        Window.getWindows().forEach(MobileTheme::follow);
    }

    // the platform preferences need the toolkit
    private static void updateDark() {
        if (!installed) {
            return;
        }
        dark.set(switch (appearance.get()) {
            case LIGHT -> false;
            case DARK -> true;
            case SYSTEM -> systemDark != null
                    ? systemDark.get()
                    : Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        });
    }

    // DARK for light system bars over a black overlay such as the PhotoViewer, null to restore the appearance.
    // One overlay at a time
    static void overrideSystemAppearance(Appearance value) {
        systemOverride = value;
        tellAppearance();
    }

    // true while an overlay such as the PhotoViewer shows without a status bar
    static void hideSystemStatusBar(boolean hidden) {
        statusBarHidden = hidden;
        if (systemStatusBarHidden != null) {
            systemStatusBarHidden.accept(hidden);
        }
    }

    private static void tellAppearance() {
        if (systemAppearance != null) {
            systemAppearance.accept(systemOverride != null ? systemOverride : pageAppearance != null ? pageAppearance : appearance.get());
        }
    }

    /**
     * For example an app's Animations setting. All but FULL also set the scenes' reduced motion preference.
     * {@link Motion#isOn} tells whether a node's animations run, also under a reduced motion set by the app on the
     * scene itself. A scene gets this setting only while it is in a showing window. A scene that never was in one
     * keeps its reduced motion preference. That preference follows the platform unless the app sets it.
     */
    public static ObjectProperty<Animations> animationsProperty() {
        return animations;
    }

    public static Animations getAnimations() {
        return animations.get();
    }

    public static void setAnimations(Animations value) {
        animations.set(value);
    }

    /**
     * STANDARD by default. Sets :motion-standard, :motion-expressive or :motion-views on the root of each scene for
     * the stylesheets' transitions. Through them it also sets -mobile-motion-scheme on every node for the skins. An
     * app's stylesheet may set that on a part of the scene.
     */
    public static ObjectProperty<AndroidMotion> androidMotionProperty() {
        return androidMotion;
    }

    public static AndroidMotion getAndroidMotion() {
        return androidMotion.get();
    }

    public static void setAndroidMotion(AndroidMotion value) {
        androidMotion.set(value);
    }

    /**
     * The accent's seed, null for the stock colors. Android builds a Material 3 scheme at the seed's chroma, iOS uses
     * it as the tint alone
     */
    public static ObjectProperty<Color> accentProperty() {
        return accent;
    }

    public static Color getAccent() {
        return accent.get();
    }

    public static void setAccent(Color value) {
        accent.set(value);
    }

    /**
     * The accent's seed in dark, as an AccentColor asset with a dark variant, null for the seed of
     * {@link #accentProperty()}
     */
    public static ObjectProperty<Color> accentDarkProperty() {
        return accentDark;
    }

    public static Color getAccentDark() {
        return accentDark.get();
    }

    public static void setAccentDark(Color value) {
        accentDark.set(value);
    }

    /**
     * {@link #setFontFamily(String, String)} with Android's medium text in the same family
     */
    public static void setFontFamily(String family) {
        setFontFamily(family, null);
    }

    /**
     * Sets the font families for the text of every control. Null and null bring back the theme fonts. JavaFX picks a
     * face only as bold or regular, so Android's medium text (weight 500) would draw in the regular face. The medium
     * family is the family of that face, such as "Inter Medium", and with a null medium that text stays regular. Bold
     * text resolves inside the regular family. Load the fonts with Font.loadFont first, because JavaFX draws an unknown
     * family in the system font. A null regular with a medium, or a name with a double quote, throws an
     * IllegalArgumentException.
     */
    public static void setFontFamily(String regular, String medium) {
        if (regular == null && medium != null) {
            throw new IllegalArgumentException("medium font family " + medium + " without a regular one");
        }
        for (String name : new String[]{regular, medium}) {
            if (name != null && name.indexOf('"') >= 0) {
                throw new IllegalArgumentException("font family with a double quote: " + name);
            }
        }
        if (Objects.equals(regular, fontFamily) && Objects.equals(medium, mediumFontFamily)) {
            return;
        }
        fontFamily = regular;
        mediumFontFamily = medium;
        if (installed) {
            Application.setUserAgentStylesheet(themeSheet());
        }
    }

    public static String getFontFamily() {
        return fontFamily;
    }

    public static String getMediumFontFamily() {
        return mediumFontFamily;
    }

    /**
     * One seed for light and one for dark. A null dark uses the light seed for both
     */
    public static void setAccent(Color light, Color dark) {
        accent.set(light);
        accentDark.set(dark);
    }

    /**
     * The seeds of one part of the scene and of the sheets, menus, and other overlays it shows. They override the
     * app's, nulls fall back to the app's
     */
    public static void setAccent(Parent part, Color light, Color dark) {
        putAccent(part, TAKEN_ACCENT, null);
        putAccent(part, AccentSheet.class, light == null && dark == null ? null
                : AccentSheet.scoped(SCOPED_ACCENT, light, dark != null ? dark : light));
    }

    // gives an overlay without its own accent the accent of the nearest part, from the anchor up, that has one
    static void takeAccent(Parent overlay, Node anchor) {
        if (overlay.hasProperties() && overlay.getProperties().containsKey(AccentSheet.class)) {
            return;
        }
        String sheet = null;
        for (Node node = anchor; node != null && sheet == null; node = node.getParent()) {
            sheet = accentSheet(node);
        }
        putAccent(overlay, TAKEN_ACCENT, sheet);
    }

    // gives a node that shows parts of another the accent of that one
    static void copyAccent(Node part, Parent to) {
        putAccent(to, TAKEN_ACCENT, accentSheet(part));
    }

    // the accent sheet of a part, its own or taken, null for none
    static String accentSheet(Node part) {
        if (!part.hasProperties()) {
            return null;
        }
        var properties = part.getProperties();
        return (String) (properties.containsKey(AccentSheet.class) ? properties.get(AccentSheet.class) : properties.get(TAKEN_ACCENT));
    }

    // in place of the one before under the same key, null for none, with the style class while the part has one
    private static void putAccent(Parent part, Object key, String sheet) {
        var properties = part.getProperties();
        Object old = sheet == null ? properties.remove(key) : properties.put(key, sheet);
        if (!Objects.equals(sheet, old)) {
            part.getStylesheets().remove(old);
            if (sheet != null) {
                part.getStylesheets().add(0, sheet);
            }
        }
        var classes = part.getStyleClass();
        boolean scoped = properties.containsKey(AccentSheet.class) || properties.containsKey(TAKEN_ACCENT);
        if (!scoped) {
            classes.remove(SCOPED_ACCENT);
        } else if (!classes.contains(SCOPED_ACCENT)) {
            classes.add(SCOPED_ACCENT);
        }
    }

    /**
     * The safe area given to {@link Host#setSystemSafeArea}, null for none. On an iPhone it includes the band of
     * Android's keys drawn by {@link MobileRoot#showSystemBarsPreview}
     */
    public static ReadOnlyObjectProperty<Insets> systemSafeAreaProperty() {
        return systemSafeArea.getReadOnlyProperty();
    }

    public static Insets getSystemSafeArea() {
        return systemSafeArea.get();
    }

    // as reported by the host, null without a source
    static ObservableValue<Insets> getReportedSafeArea() {
        return reportedSafeArea;
    }

    // replaces the reported one until the host reports again, for example widened by a SystemBarsPreview's keys
    static void bindSystemSafeArea(ObservableValue<Insets> safeArea) {
        systemSafeArea.unbind();
        if (safeArea == null) {
            systemSafeArea.set(null);
        } else {
            systemSafeArea.bind(safeArea);
        }
    }

    // null without a source
    static TouchSamples getSystemTouch() {
        return systemTouch == null ? null : systemTouch.get();
    }

    // 0 without a source
    static long getSystemFrameNanos() {
        return systemFrameNanos == null ? 0 : systemFrameNanos.getAsLong();
    }

    static void showKeyboard(Node node) {
        if (systemShowKeyboard != null) {
            systemShowKeyboard.accept(node);
        } else {
            node.requestFocus();
        }
    }

    // also for a node around the one the keyboard is up for, such as a composer's box
    static void hideKeyboard(Node node) {
        if (systemHideKeyboard == null) {
            return;
        }
        Node owner = systemKeyboardOwner == null ? node : systemKeyboardOwner.getValue();
        for (Node at = owner; at != null; at = at.getParent()) {
            if (at == node) {
                systemHideKeyboard.accept(owner);
                return;
            }
        }
    }

    // InputTraits.setKeyboardDismissMode INTERACTIVE at the start of a drag, false where the host cannot hand it over
    static boolean keyboardFollowsFinger() {
        return systemKeyboardFollowsFinger != null && systemKeyboardFollowsFinger.getAsBoolean();
    }

    // InputTraits.setKeyboardDismissMode INTERACTIVE where the drag moves the keyboard itself, null elsewhere
    static Host.KeyboardScroll keyboardScroll() {
        return systemKeyboardScroll;
    }

    // null without a source
    static ObservableValue<Node> getSystemKeyboardOwner() {
        return systemKeyboardOwner;
    }

    // off without a source, as on the desktop
    static boolean isSystemShowPasswords() {
        return systemShowPasswords != null && systemShowPasswords.get();
    }

    // also for a node around the one the keyboard is up for, such as the box of an editable ComboBox's editor
    static boolean hasKeyboard(Node node) {
        if (systemKeyboardOwner == null) {
            return node.getScene() != null && node.getScene().getFocusOwner() == node;
        }
        Node owner = systemKeyboardOwner.getValue();
        for (Node at = node; owner != null && at != null; at = at.getParent()) {
            if (at == owner) {
                return true;
            }
        }
        return false;
    }

    // null without a source
    static String getSystemDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        return systemDateTimePatterns == null ? null : systemDateTimePatterns.apply(dateStyle, timeStyle);
    }

    // the host's, else a transparent rectangle
    static Rectangle newHole() {
        if (systemHole != null) {
            return systemHole.get();
        }
        Rectangle hole = new Rectangle();
        hole.setFill(Color.TRANSPARENT);
        return hole;
    }

    // the host's, else null
    static Rectangle newCut(Rectangle hole, MobileRoot root) {
        return systemCut == null ? null : systemCut.apply(hole, root);
    }

    /**
     * The haptic feedback of the controls where the platform's own controls give one, such as a tick for each row of
     * a wheel picker on iOS. The names match MobilePlatform.Haptic of mobilefx-platform
     */
    public enum Haptic {
        SELECTION,
        LONG_PRESS,
        THRESHOLD,
        TOGGLE_ON,
        TOGGLE_OFF
    }

    /**
     * The orientation lock applied to the phone by the showing shell, also on the desktop for tests. FX thread.
     */
    public static ScreenOrientation getAppliedOrientationLock() {
        return orientationLock;
    }

    /**
     * True while the showing shell keeps the phone's screen on, also on the desktop for tests. FX thread.
     */
    public static boolean isAppliedKeepScreenOn() {
        return keepScreenOn;
    }

    // the page that shows or that a navigation goes to, from the shell. Only changes are passed on, so a lock or
    // screen-on set by the app itself stays while its pages keep the defaults
    static void followPage(Page page) {
        if (orientationLock != page.orientationLock()) {
            orientationLock = page.orientationLock();
            if (systemOrientationLock != null) {
                systemOrientationLock.accept(orientationLock);
            }
        }
        if (keepScreenOn != page.keepScreenOn()) {
            keepScreenOn = page.keepScreenOn();
            if (systemKeepScreenOn != null) {
                systemKeepScreenOn.accept(keepScreenOn);
            }
        }
        if (pageAppearance != page.getSystemBarsAppearance()) {
            pageAppearance = page.getSystemBarsAppearance();
            tellAppearance();
        }
    }

    static void haptic(Haptic kind) {
        if (systemHaptics != null) {
            systemHaptics.accept(kind);
        }
    }

    // the safe area of the node's shell, else the system's, as used by the sheets and popovers
    static Insets getSafeArea(Node node) {
        var safeArea = Shell.safeArea(node);
        return safeArea == null ? Insets.EMPTY : safeArea;
    }

    /**
     * System features missing from JavaFX, passed on to the controls by mobilefx-host. Not for apps
     */
    public static final class Host {

        /**
         * The stylesheet {@link MobileTheme#install} sets, for the platform and the system's text size
         */
        public static String getStylesheet() {
            return themeSheet();
        }

        /**
         * The system's dark mode for {@link Appearance#SYSTEM} where JavaFX's platform preferences do not
         * have it. The iOS and Android ports of glass report none, so an app on the phones passes the
         * platform's dark property here (MobileFx.systemDarkProperty() of mobilefx-host). Takes effect at once.
         *
         * @param dark null for JavaFX's own preferences, as on the desktop
         */
        public static void setSystemDark(ObservableBooleanValue dark) {
            if (systemDark != null) {
                systemDark.removeListener(systemListener);
            }
            systemDark = dark;
            if (dark != null) {
                dark.addListener(systemListener);
            }
            if (installed) {
                followScheme();
            }
        }

        /**
         * The appearance for what the system draws over and next to the scene (MobilePlatform.setAppearance of
         * mobilefx-platform). On Android these are the icons of the status and navigation bar, which otherwise stay
         * white on a light app under a dark system. On iOS this is the style of the window, which the status bar, the
         * keyboard, and the system's sheets follow. Takes effect at once and follows every change of the appearance.
         *
         * @param appearance gets the appearance on the FX thread, SYSTEM for the system to follow itself. Null for
         *                   none, as on the desktop
         */
        public static void setSystemAppearance(Consumer<Appearance> appearance) {
            systemAppearance = appearance;
            tellAppearance();
        }

        /**
         * Hides iOS's status bar, as UIViewController's prefersStatusBarHidden does, for example over the PhotoViewer's
         * black as in Photos. Takes effect at once and gets the current state when set.
         *
         * @param hidden gets true to hide it and false to show it again, on the FX thread. Null for none, as on the
         *               desktop
         *               and on Android, whose status bar the overlays do not hide
         */
        public static void setSystemStatusBarHidden(Consumer<Boolean> hidden) {
            systemStatusBarHidden = hidden;
            if (hidden != null) {
                hidden.accept(statusBarHidden);
            }
        }

        /**
         * The system's reduced motion for {@link Animations#SYSTEM} where JavaFX's platform preferences
         * do not have it. The iOS and Android ports of glass do not report it either
         * (MobileFx.reducedMotionProperty() of mobilefx-host). Takes effect at once.
         *
         * @param reduced null for JavaFX's own preferences, as on the desktop
         */
        public static void setSystemReducedMotion(ObservableBooleanValue reduced) {
            if (systemReducedMotion != null) {
                systemReducedMotion.removeListener(systemListener);
            }
            systemReducedMotion = reduced;
            if (reduced != null) {
                reduced.addListener(systemListener);
            }
            if (installed) {
                Window.getWindows().forEach(MobileTheme::follow);
            }
        }

        /**
         * iOS's Prefer Cross-Fade Transitions, which turns the system's reduced motion into
         * {@link Animations#CROSS_FADE} for {@link Animations#SYSTEM} (MobileFx.crossFadeProperty() of mobilefx-host).
         * JavaFX has no such preference. Takes effect at once.
         *
         * @param crossFade null for none, as on the desktop
         */
        public static void setSystemCrossFade(ObservableBooleanValue crossFade) {
            if (systemCrossFade != null) {
                systemCrossFade.removeListener(systemListener);
            }
            systemCrossFade = crossFade;
            if (crossFade != null) {
                crossFade.addListener(systemListener);
            }
            if (installed) {
                Window.getWindows().forEach(MobileTheme::follow);
            }
        }

        /**
         * Whether a password field briefly shows the last typed character. This is Android's Show passwords and always
         * true on iOS (MobileFx.showPasswordsProperty() of mobilefx-host). JavaFX has no such preference.
         *
         * @param showPasswords null for off, as without mobilefx-host
         */
        public static void setSystemShowPasswords(ObservableBooleanValue showPasswords) {
            systemShowPasswords = showPasswords;
        }

        /**
         * The edges of the scene covered by the system bars and a cutout. Used by a {@link Shell} without its own safe
         * area and by the menus on a {@link MobileRoot}, such as a ChoiceBox's. Android's screen bounds include the
         * bars (MobileFx.safeAreaProperty() of mobilefx-host). Takes effect at once.
         *
         * @param safeArea [scene px] null for none, as on the desktop
         */
        public static void setSystemSafeArea(ObservableValue<Insets> safeArea) {
            reportedSafeArea = safeArea;
            bindSystemSafeArea(safeArea);
        }

        /**
         * The system's text size. The controls' text follows it by its {@link TextRole}, also on an app's own
         * nodes. 1.0 is the platform's default size. Takes effect at once on every window after
         * {@link MobileTheme#install()}.
         *
         * @param scale of the platform's default size, such as Android's fontScale. Null for 1.0, as on the desktop
         */
        public static void setSystemFontScale(ObservableDoubleValue scale) {
            double old = fontScale();
            if (systemFontScale != null) {
                systemFontScale.removeListener(fontScaleListener);
            }
            systemFontScale = scale;
            if (scale != null) {
                scale.addListener(fontScaleListener);
            }
            if (installed && fontScale() != old) {
                Application.setUserAgentStylesheet(themeSheet());
            }
        }

        /**
         * The system's samples of the touch behind the mouse event being handled, for the release speed of a
         * {@link WheelPicker}, for example. JavaFX's events carry no time, and their handlers run in bunches while
         * the FX thread is busy. The samples come from the host, passed on by MobileApplication of mobilefx-host.
         * Takes effect at once.
         *
         * @param touch asked on the FX thread in a handler of the release, null for the handlers' times, as on
         *              the desktop
         */
        public static void setSystemTouch(Supplier<TouchSamples> touch) {
            systemTouch = touch;
        }

        /**
         * The system's time of the frame being rendered, on the clock of the touch samples ({@link #setSystemTouch}).
         * A drag uses it to resample the finger's position for each frame. Takes effect at once.
         *
         * @param frameNanos asked on the FX thread during a pulse, 0 where unknown, null for the pulses' times, as on
         *                   the desktop
         */
        public static void setSystemFrameNanos(LongSupplier frameNanos) {
            systemFrameNanos = frameNanos;
        }

        /**
         * Focuses a node and brings up its software keyboard. Used by {@link InputTraits#showKeyboard} and by
         * controls that bring up the keyboard with a field, such as a date picker dialog in input mode. The host
         * provides it, passed on by MobileApplication of mobilefx-host. Takes effect at once.
         *
         * @param show gives the node the focus and asks for its keyboard, null for its requestFocus, as on the desktop
         */
        public static void setSystemShowKeyboard(Consumer<Node> show) {
            systemShowKeyboard = show;
        }

        /**
         * Hides the software keyboard of a node that keeps the focus. A tap on the node brings it back. Material's date
         * picker dialog does this for the field it opened from. The host provides it, passed on by MobileApplication of
         * mobilefx-host. Takes effect at once.
         *
         * @param hide null for none, as on the desktop
         */
        public static void setSystemHideKeyboard(Consumer<Node> hide) {
            systemHideKeyboard = hide;
        }

        /**
         * The node that the software keyboard is up for, null while it is down. A focused text control shows and blinks
         * its caret only while the keyboard is up for it. iOS's sheets, side sheets, and dialogs give the keyboard back
         * to that node when they close. The host provides it, passed on by MobileApplication of mobilefx-host. Read
         * when a text control's skin is created, so set it before {@link MobileTheme#install} and the first scene.
         *
         * @param owner null for the focus owner, as on the desktop, where a focused text control always takes keys
         */
        public static void setSystemKeyboardOwner(ObservableValue<Node> owner) {
            systemKeyboardOwner = owner;
        }

        /**
         * Hands the software keyboard to a drag that starts to scroll a container with
         * {@link KeyboardDismissMode#INTERACTIVE}. The drag then moves the keyboard as in UIScrollView's interactive
         * mode, reported to {@link MobileRoot#applyKeyboard} in each frame. The host provides it on iOS, passed on by
         * MobileApplication of mobilefx-host. Takes effect at once.
         *
         * @param follow whether it handed the keyboard over, null for none. Where it did not, INTERACTIVE hides the
         *               keyboard as ON_DRAG does
         */
        public static void setSystemKeyboardFollowsFinger(BooleanSupplier follow) {
            systemKeyboardFollowsFinger = follow;
        }

        /**
         * Moves the software keyboard with a drag in a container with {@link KeyboardDismissMode#INTERACTIVE}, as
         * Compose's imeNestedScroll does. A drag down closes the keyboard before the content scrolls. A drag up past
         * the content's end opens it. The host provides it on Android 11 and later, passed on by MobileApplication of
         * mobilefx-host. Takes effect at once.
         *
         * @param scroll null for none, INTERACTIVE then hides the keyboard as ON_DRAG does
         */
        public static void setSystemKeyboardScroll(KeyboardScroll scroll) {
            systemKeyboardScroll = scroll;
        }

        /**
         * The keyboard as Compose's WindowInsetsNestedScrollConnection moves it, in scene px, positive up
         */
        public interface KeyboardScroll {

            /**
             * @param pixels how far the finger moved it, positive toward shown
             */
            void scrolled(double pixels);

            /**
             * The touch ended, and the keyboard animates to shown or hidden
             *
             * @param pixelsPerSecond the release speed the keyboard continues with, positive toward shown, 0 to go to
             *                        the nearer state
             */
            void released(double pixelsPerSecond);

            /**
             * The keyboard's overlap once shown, as the host has it also after a rotation, 0 before it knows
             */
            double shown();

        }

        /**
         * The system's date and time patterns, used by the controls as UIKit's use them. They set the medium date of
         * an iOS DatePicker and the order of the wheels of a {@link WheelDatePicker} and a {@link TimePicker}.
         * iOS's own table of the styles differs from the JDK's CLDR. For example, English in Austria has "dd.MM.y" as
         * the medium date where the JDK has "d MMM y" (MobilePlatform.getDateTimePattern of mobilefx-platform). Read
         * when a skin is created, so set it before {@link MobileTheme#install} and the first scene.
         *
         * @param patterns gets the style of the date and of the time, either null for none, and gives a pattern of
         *                 DateTimeFormatter.ofPattern or null for the JDK's. Null for the JDK's, as on the desktop
         */
        public static void setSystemDateTimePatterns(BiFunction<FormatStyle, FormatStyle, String> patterns) {
            systemDateTimePatterns = patterns;
        }

        /**
         * The haptic feedback of the controls (MobilePlatform.haptic of mobilefx-platform). Takes effect at once.
         *
         * @param haptics plays the feedback, asked on the FX thread. Null for none, as on the desktop
         */
        public static void setSystemHaptics(Consumer<Haptic> haptics) {
            systemHaptics = haptics;
        }

        /**
         * Locks the phone to the {@link Page#orientationLockProperty() orientations} of the page that shows
         * (MobilePlatform.setOrientationLock of mobilefx-platform). Takes effect at once and gets the current lock when
         * set.
         *
         * @param lock gets the lock on the FX thread. Null for none, as on the desktop
         */
        public static void setSystemOrientationLock(Consumer<ScreenOrientation> lock) {
            systemOrientationLock = lock;
            if (lock != null) {
                lock.accept(orientationLock);
            }
        }

        /**
         * Keeps the screen on while the page that shows or its {@link Shell#keepScreenOnProperty() shell} asks for it
         * (MobilePlatform.setKeepScreenOn of mobilefx-platform). Takes effect at once and gets the current state when
         * set.
         *
         * @param on gets true to keep it on and false to let it dim again, on the FX thread. Null for none, as on the
         *           desktop
         */
        public static void setSystemKeepScreenOn(Consumer<Boolean> on) {
            systemKeepScreenOn = on;
            if (on != null) {
                on.accept(keepScreenOn);
            }
        }

        /**
         * The hole that shows the platform's view through a native view, and its cut. Both need JavaFX's renderer
         * internals (NativeViewHole and NativeViewCut of mobilefx-host). Read when a native view joins a scene.
         *
         * @param hole makes a rectangle that erases what the scene drew below it. Null for a transparent rectangle, as
         *             on the desktop
         * @param cut  makes a rectangle for a hole and the root it shows under. The root holds it, and it erases the
         *             hole's shape from the frame where an ancestor renders the hole into a texture. Null for none, as
         *             on the desktop
         */
        public static void setSystemHole(Supplier<Rectangle> hole, BiFunction<Rectangle, MobileRoot, Rectangle> cut) {
            systemHole = hole;
            systemCut = cut;
        }

        /**
         * Whether a shell around a native view swipes back or opens its drawer for a touch that starts on the
         * platform's view. JavaFX does not get that view's touches
         *
         * @param sceneX [scene px] where the finger went down
         * @param sceneY [scene px] where the finger went down
         */
        public static boolean startsEdgeSwipe(NativeView view, double sceneX, double sceneY) {
            for (Node node = view; node != null; node = node.getParent()) {
                if (node instanceof Shell shell && shell.startsSwipeOver(view, sceneX, sceneY)) {
                    return true;
                }
            }
            return false;
        }

        private Host() {
        }

    }

    private static void follow(Window window) {
        if (!window.getProperties().containsKey(MobileTheme.class)) {
            window.getProperties().put(MobileTheme.class, Boolean.TRUE);
            window.sceneProperty().addListener((obs, old, scene) -> apply(scene));
            TouchHold.follow(window);
            LiftBand.follow(window);
        }
        apply(window.getScene());
    }

    private static void apply(Scene scene) {
        if (scene == null) {
            return;
        }
        if (!scene.getProperties().containsKey(MobileTheme.class)) {
            scene.getProperties().put(MobileTheme.class, Boolean.TRUE);
            scene.rootProperty().addListener(obs -> apply(scene));
            TooltipPress.follow(scene);
        }
        scene.getPreferences().setColorScheme(colorScheme());
        scene.getPreferences().setReducedMotion(reducedMotion());
        // first, so the app's own stylesheets win over it. A popup's scene has its owner's (PopupWindow) already.
        var darkSeed = accentDark.get() != null ? accentDark.get() : accent.get();
        putSheet(scene, AccentSheet.class, AccentSheet.of(platform.get(), dark.get(), accent.get(), darkSeed));
        var root = scene.getRoot();
        if (root != null) {
            var states = root.getPseudoClassStates();
            boolean wasIos = states.contains(IOS);
            if ((wasIos || states.contains(ANDROID))
                    && (wasIos != (platform.get() == MobileOs.IOS) || states.contains(DARK) != dark.get())) {
                switchAtOnce(scene, root);
            }
            root.pseudoClassStateChanged(IOS, platform.get() == MobileOs.IOS);
            root.pseudoClassStateChanged(ANDROID, platform.get() == MobileOs.ANDROID);
            root.pseudoClassStateChanged(DARK, dark.get());
            var level = level();
            root.pseudoClassStateChanged(MOTION_REDUCED, level == Animations.REDUCED || level == Animations.CROSS_FADE);
            root.pseudoClassStateChanged(MOTION_CROSS_FADE, level == Animations.CROSS_FADE);
            root.pseudoClassStateChanged(MOTION_OFF, level == Animations.OFF);
            root.pseudoClassStateChanged(MOTION_STANDARD, androidMotion.get() == AndroidMotion.STANDARD);
            root.pseudoClassStateChanged(MOTION_EXPRESSIVE, androidMotion.get() == AndroidMotion.EXPRESSIVE);
            root.pseudoClassStateChanged(MOTION_VIEWS, androidMotion.get() == AndroidMotion.VIEWS);
        }
    }

    // without the stylesheets' transitions for the next pulse, which would fade some of the colors behind the others
    private static void switchAtOnce(Scene scene, Parent root) {
        if (root.getPseudoClassStates().contains(THEME_SWITCH)) {
            return;
        }
        root.pseudoClassStateChanged(THEME_SWITCH, true);
        scene.addPostLayoutPulseListener(new Runnable() {
            @Override
            public void run() {
                scene.removePostLayoutPulseListener(this);
                root.pseudoClassStateChanged(THEME_SWITCH, false);
            }
        });
    }

    // in place of the one before under the same key, null for none
    private static void putSheet(Scene scene, Class<?> key, String sheet) {
        Object old = scene.getProperties().put(key, sheet);
        if (!Objects.equals(sheet, old)) {
            scene.getStylesheets().remove(old);
            if (sheet != null && !scene.getStylesheets().contains(sheet)) {
                scene.getStylesheets().add(0, sheet);
            }
        }
    }

    // null leaves the scene to the platform preferences
    private static ColorScheme colorScheme() {
        return switch (appearance.get()) {
            case LIGHT -> ColorScheme.LIGHT;
            case DARK -> ColorScheme.DARK;
            case SYSTEM -> systemDark == null ? null : systemDark.get() ? ColorScheme.DARK : ColorScheme.LIGHT;
        };
    }

    // null leaves the scene to the platform preferences
    private static Boolean reducedMotion() {
        return switch (animations.get()) {
            case FULL -> false;
            case REDUCED, CROSS_FADE, OFF -> true;
            case SYSTEM -> systemReducedMotion == null ? null : systemReducedMotion.get();
        };
    }

    // all but SYSTEM, which is the system's reduced motion as the theme's platform means it
    private static Animations level() {
        if (animations.get() != Animations.SYSTEM) {
            return animations.get();
        }
        boolean reduced = systemReducedMotion != null ? systemReducedMotion.get() : Platform.getPreferences().isReducedMotion();
        if (!reduced) {
            return Animations.FULL;
        }
        if (platform.get() == MobileOs.ANDROID) {
            return Animations.OFF;
        }
        return systemCrossFade != null && systemCrossFade.get() ? Animations.CROSS_FADE : Animations.REDUCED;
    }

    // one the user dismisses, a menu or a list but not a tooltip, over the window
    static boolean isOwnPopup(Window window, Window over) {
        if (!(window instanceof PopupWindow popup) || !popup.isShowing() || !popup.isAutoHide() || !popup.isHideOnEscape()
                || over == null) {
            return false;
        }
        return rootOwner(popup) == over;
    }

    // the window itself, or the window that owns its popup and that popup's popups
    private static Window rootOwner(Window window) {
        while (window instanceof PopupWindow popup) {
            window = popup.getOwnerWindow();
        }
        return window;
    }

    // the topmost modal stage over the window, such as a Dialog's. Either one owned by the window or an Alert
    // without an owner
    private static Stage dialogOver(Window window) {
        var windows = Window.getWindows();
        for (int i = windows.size() - 1; window != null && i >= 0; i--) {
            if (windows.get(i) instanceof Stage stage && stage != window && stage.getModality() != Modality.NONE
                    && (isOwnedBy(stage, window) || stage.getOwner() == null && stage.getModality() == Modality.APPLICATION_MODAL)) {
                return stage;
            }
        }
        return null;
    }

    private static boolean isOwnedBy(Window window, Window owner) {
        while (window != null) {
            window = window instanceof Stage stage ? stage.getOwner()
                    : window instanceof PopupWindow popup ? popup.getOwnerWindow() : null;
            if (window == owner) {
                return true;
            }
        }
        return false;
    }

    private MobileTheme() {
    }

    private static boolean installed;
    private static boolean fontsLoaded;
    private static final ObjectProperty<MobileOs> platform = new SimpleObjectProperty<>(MobileOs.family()) {
        @Override
        public void set(MobileOs value) {
            if (value != MobileOs.IOS && value != MobileOs.ANDROID) {
                throw new IllegalArgumentException("no theme for " + value);
            }
            super.set(value);
        }
    };
    private static final ObjectProperty<Appearance> appearance = new SimpleObjectProperty<>(Appearance.SYSTEM) {
        @Override
        public void set(Appearance value) {
            super.set(Objects.requireNonNull(value));
        }

        @Override
        protected void invalidated() {
            tellAppearance();
        }
    };
    private static final ObjectProperty<Animations> animations = new SimpleObjectProperty<>(Animations.SYSTEM) {
        @Override
        public void set(Animations value) {
            super.set(Objects.requireNonNull(value));
        }
    };
    private static final ObjectProperty<AndroidMotion> androidMotion = new SimpleObjectProperty<>(AndroidMotion.STANDARD) {
        @Override
        public void set(AndroidMotion value) {
            super.set(Objects.requireNonNull(value));
        }
    };
    private static final ObjectProperty<Color> accent = new SimpleObjectProperty<>();
    private static final ObjectProperty<Color> accentDark = new SimpleObjectProperty<>();
    private static String fontFamily;
    private static String mediumFontFamily;
    private static final String SCOPED_ACCENT = "scoped-accent"; // on a part with an accent of its own or taken
    private static final Object TAKEN_ACCENT = new Object(); // in the properties of an overlay, the sheet takeAccent gave it
    private static ObservableBooleanValue systemDark;
    private static Consumer<Appearance> systemAppearance;
    private static Appearance systemOverride;
    // the system bars' of the page that shows, null for the app's appearance
    private static Appearance pageAppearance;
    private static Consumer<Boolean> systemStatusBarHidden;
    private static boolean statusBarHidden;
    private static ObservableBooleanValue systemReducedMotion;
    private static ObservableBooleanValue systemCrossFade;
    private static ObservableBooleanValue systemShowPasswords;
    private static final ReadOnlyObjectWrapper<Insets> systemSafeArea = new ReadOnlyObjectWrapper<>();
    private static ObservableValue<Insets> reportedSafeArea;
    private static ObservableDoubleValue systemFontScale;
    private static Supplier<TouchSamples> systemTouch;
    private static LongSupplier systemFrameNanos;
    private static Consumer<Node> systemShowKeyboard;
    private static Consumer<Node> systemHideKeyboard;
    private static ObservableValue<Node> systemKeyboardOwner;
    private static BooleanSupplier systemKeyboardFollowsFinger;
    private static Host.KeyboardScroll systemKeyboardScroll;
    private static BiFunction<FormatStyle, FormatStyle, String> systemDateTimePatterns;
    private static Consumer<Haptic> systemHaptics;
    private static Consumer<ScreenOrientation> systemOrientationLock;
    private static ScreenOrientation orientationLock = ScreenOrientation.ANY;
    private static Consumer<Boolean> systemKeepScreenOn;
    private static boolean keepScreenOn;
    private static Supplier<Rectangle> systemHole;
    private static BiFunction<Rectangle, MobileRoot, Rectangle> systemCut;
    private static final InvalidationListener systemListener = obs -> followScheme();
    private static final ChangeListener<Number> fontScaleListener = (obs, old, value) -> {
        if (installed) {
            Application.setUserAgentStylesheet(themeSheet());
        }
    };
    private static final ReadOnlyBooleanWrapper dark = new ReadOnlyBooleanWrapper();

    private static final PseudoClass IOS = PseudoClass.getPseudoClass("ios");
    private static final PseudoClass ANDROID = PseudoClass.getPseudoClass("android");
    private static final PseudoClass DARK = PseudoClass.getPseudoClass("dark");
    private static final PseudoClass THEME_SWITCH = PseudoClass.getPseudoClass("theme-switch");
    // also for Motion.isReduced and isCrossFade. CROSS_FADE sets both of the first two.
    static final PseudoClass MOTION_REDUCED = PseudoClass.getPseudoClass("motion-reduced");
    static final PseudoClass MOTION_CROSS_FADE = PseudoClass.getPseudoClass("motion-cross-fade");
    static final PseudoClass MOTION_OFF = PseudoClass.getPseudoClass("motion-off");
    static final PseudoClass MOTION_STANDARD = PseudoClass.getPseudoClass("motion-standard");
    static final PseudoClass MOTION_EXPRESSIVE = PseudoClass.getPseudoClass("motion-expressive");
    static final PseudoClass MOTION_VIEWS = PseudoClass.getPseudoClass("motion-views");

}
