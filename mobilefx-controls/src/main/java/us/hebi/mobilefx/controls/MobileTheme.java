package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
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
 * ({@link LongPressRepair}), and on iOS a button also acts on a lift close to it ({@link ButtonTouch}).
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
         * Follows the system, through JavaFX's platform preferences or the source given to {@link SystemServices#setSystemDark}
         */
        SYSTEM,
        LIGHT,
        DARK
    }

    public enum Animations {
        /**
         * Follows the system's reduced motion, through JavaFX's platform preferences or the source
         * given to {@link SystemServices#setSystemReducedMotion}. The level depends on the theme's platform: REDUCED for
         * iOS's Reduce Motion, CROSS_FADE when Prefer Cross-Fade Transitions is on as well
         * ({@link SystemServices#setSystemCrossFade}), and OFF for Android's Remove animations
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
        Application.setUserAgentStylesheet(getCurrentStylesheet());
        platform.addListener((obs, old, value) -> {
            Application.setUserAgentStylesheet(getCurrentStylesheet());
            Window.getWindows().forEach(MobileTheme::styleWindow);
        });
        appearance.addListener(obs -> restyleWindows());
        // for the scheme of SYSTEM without a source, as on the desktop
        Platform.getPreferences().colorSchemeProperty().addListener(obs -> restyleWindows());
        animations.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        androidMotion.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        accent.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        accentDark.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        // for the level of SYSTEM without a source, as on the desktop
        Platform.getPreferences().reducedMotionProperty().addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(MobileTheme::styleWindow);
            }
        });
        Window.getWindows().forEach(MobileTheme::styleWindow);
    }

    /**
     * Hides the topmost JavaFX popup window over the window, as back does, for example for an app's back handler
     * without a shell. A Dialog or Alert over the window first closes what is open inside it, then closes with its
     * cancel button
     *
     * @return false when none was showing, true also for a Dialog that stays as it has no cancel button
     */
    public static boolean hidePopup(Window window) {
        Stage dialog = findDialogAbove(window);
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
                && pane.lookupButton(SceneDialog.findCancelType(pane)) instanceof Button cancel && !cancel.isDisabled()) {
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
        String name = getStylesheetPath(platform);
        loadFontsFor(platform);
        if (fontFamily != null || platform.isIos() && !isSystemFontSf()) {
            return FontScaleStylesheet.of(platform, 1);
        }
        return Objects.requireNonNull(MobileTheme.class.getResource(name), name).toExternalForm();
    }

    // whether the System font of JavaFX is SF, which is the case on iOS and macOS
    static boolean isSystemFontSf() {
        return MobileOs.current().isIos() || System.getProperty("os.name", "").startsWith("Mac");
    }

    // the path of the platform stylesheet relative to this class
    static String getStylesheetPath(MobileOs platform) {
        return switch (platform) {
            case IOS -> "theme/ios.css";
            case ANDROID -> "theme/android.css";
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    static double getFontScale() {
        double scale = SystemServices.systemFontScale == null ? 1 : SystemServices.systemFontScale.get();
        return scale > 0 && scale < Double.POSITIVE_INFINITY ? scale : 1;
    }

    // the stylesheet of the platform at the text size of the system
    static String getCurrentStylesheet() {
        MobileOs value = platform.get();
        double scale = getFontScale();
        if (scale == 1) {
            return getStylesheet(value);
        }
        loadFontsFor(value);
        return FontScaleStylesheet.of(value, scale);
    }

    // the bundled Roboto where the platform's theme draws in it
    private static void loadFontsFor(MobileOs platform) {
        if (platform.isAndroid() || !isSystemFontSf()) {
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
     * The platform that the theme looks like, which can also be the other platform for a preview. The value has to be
     * IOS or ANDROID, and any other value throws. The default is {@link MobileOs#getDefaultPlatform()}.
     * <p>
     * Menus, action sheets, and modal bottom sheets that are already open keep their form, and only change the colors
     * and sizes. A docked bottom sheet changes the form once it stops moving.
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
     * {@link SystemServices#setSystemDark} or else JavaFX's platform preferences. Also sets :dark on the root of each scene for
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

    static void restyleWindows() {
        updateDark();
        Window.getWindows().forEach(MobileTheme::styleWindow);
    }

    // the platform preferences need the toolkit
    private static void updateDark() {
        if (!installed) {
            return;
        }
        dark.set(switch (appearance.get()) {
            case LIGHT -> false;
            case DARK -> true;
            case SYSTEM -> SystemServices.systemDark != null
                    ? SystemServices.systemDark.get()
                    : Platform.getPreferences().getColorScheme() == ColorScheme.DARK;
        });
    }

    // DARK for light system bars over a black overlay such as the PhotoViewer, null to restore the appearance.
    // One overlay at a time
    static void overrideSystemAppearance(Appearance value) {
        systemOverride = value;
        sendSystemAppearance();
    }

    // true while an overlay such as the PhotoViewer hides the status bar
    static void setSystemStatusBarHidden(boolean hidden) {
        statusBarHidden = hidden;
        if (SystemServices.onStatusBarHiddenChanged != null) {
            SystemServices.onStatusBarHiddenChanged.accept(hidden);
        }
    }

    static void sendSystemAppearance() {
        if (SystemServices.onAppearanceChanged != null) {
            SystemServices.onAppearanceChanged.accept(systemOverride != null ? systemOverride : pageAppearance != null ? pageAppearance : appearance.get());
        }
    }

    /**
     * How much moves in the app. This can be used for an animations setting in the app. {@link Motion#isAnimated} tells
     * whether animations run for a node.
     * <p>
     * The setting changes the reduced motion preference of every scene in a showing window. FULL turns the preference
     * off, REDUCED, CROSS_FADE, and OFF turn it on, and SYSTEM follows the system. A scene that has never been in a
     * showing window keeps its preference, which follows the platform unless the app sets it.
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
            Application.setUserAgentStylesheet(getCurrentStylesheet());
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
     * Goes back to the default colors of the platform for light and dark mode
     */
    public static void clearAccent() {
        setAccent(null, null);
    }

    /**
     * The seeds of one part of the scene and of the sheets, menus, and other overlays it shows. They override the
     * app's, nulls fall back to the app's
     */
    public static void setAccent(Parent part, Color light, Color dark) {
        putAccent(part, TAKEN_ACCENT, null);
        putAccent(part, AccentStylesheet.class, light == null && dark == null ? null
                : AccentStylesheet.createScoped(SCOPED_ACCENT, light, dark != null ? dark : light));
    }

    // Gives an overlay the accent of the anchor node, or of the closest parent that has one. An overlay with a separate
    // accent keeps it.
    static void inheritAccent(Parent overlay, Node anchor) {
        if (overlay.hasProperties() && overlay.getProperties().containsKey(AccentStylesheet.class)) {
            return;
        }
        String sheet = null;
        for (Node node = anchor; node != null && sheet == null; node = node.getParent()) {
            sheet = getAccentStylesheet(node);
        }
        putAccent(overlay, TAKEN_ACCENT, sheet);
    }

    // gives a node that shows parts of another the accent of that one
    static void copyAccent(Node part, Parent to) {
        putAccent(to, TAKEN_ACCENT, getAccentStylesheet(part));
    }

    // the accent stylesheet that was set for the part or that the part took from another node, or null for none
    static String getAccentStylesheet(Node part) {
        if (!part.hasProperties()) {
            return null;
        }
        var properties = part.getProperties();
        return (String) (properties.containsKey(AccentStylesheet.class) ? properties.get(AccentStylesheet.class) : properties.get(TAKEN_ACCENT));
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
        boolean scoped = properties.containsKey(AccentStylesheet.class) || properties.containsKey(TAKEN_ACCENT);
        if (!scoped) {
            classes.remove(SCOPED_ACCENT);
        } else if (!classes.contains(SCOPED_ACCENT)) {
            classes.add(SCOPED_ACCENT);
        }
    }

    /**
     * The safe area given to {@link SystemServices#setSystemSafeArea}, null for none. On an iPhone it includes the band of
     * Android's keys drawn by {@link MobileRoot#showSystemBarsPreview}
     */
    public static ReadOnlyObjectProperty<Insets> systemSafeAreaProperty() {
        return SystemServices.systemSafeArea.getReadOnlyProperty();
    }

    public static Insets getSystemSafeArea() {
        return SystemServices.systemSafeArea.get();
    }

    // as reported by the host, null without a source
    static ObservableValue<Insets> getReportedSafeArea() {
        return SystemServices.reportedSafeArea;
    }

    // replaces the reported one until the host reports again, for example widened by a SystemBarsPreview's keys
    static void bindSystemSafeArea(ObservableValue<Insets> safeArea) {
        SystemServices.systemSafeArea.unbind();
        if (safeArea == null) {
            SystemServices.systemSafeArea.set(null);
        } else {
            SystemServices.systemSafeArea.bind(safeArea);
        }
    }

    // null without a source
    static TouchSamples getSystemTouchSamples() {
        return SystemServices.systemTouchSamples == null ? null : SystemServices.systemTouchSamples.get();
    }

    // 0 without a source
    static long getSystemFrameNanos() {
        return SystemServices.systemFrameNanos == null ? 0 : SystemServices.systemFrameNanos.getAsLong();
    }

    static void showKeyboard(Node node) {
        if (SystemServices.onShowKeyboard != null) {
            SystemServices.onShowKeyboard.accept(node);
        } else {
            node.requestFocus();
        }
    }

    // also for a node around the one the keyboard is up for, such as a composer's box
    static void hideKeyboard(Node node) {
        if (SystemServices.onHideKeyboard == null) {
            return;
        }
        Node owner = SystemServices.systemKeyboardOwner == null ? node : SystemServices.systemKeyboardOwner.getValue();
        for (Node at = owner; at != null; at = at.getParent()) {
            if (at == node) {
                SystemServices.onHideKeyboard.accept(owner);
                return;
            }
        }
    }

    // InputTraits.setKeyboardDismissMode INTERACTIVE at the start of a drag, false where the host cannot hand it over
    static boolean handKeyboardToFinger() {
        return SystemServices.systemKeyboardHandover != null && SystemServices.systemKeyboardHandover.getAsBoolean();
    }

    // for KeyboardDismissMode.INTERACTIVE on systems where the drag moves the software keyboard directly, otherwise
    // null
    static SystemServices.KeyboardScroll getSystemKeyboardScroll() {
        return SystemServices.systemKeyboardScroll;
    }

    // null without a source
    static ObservableValue<Node> getSystemKeyboardOwner() {
        return SystemServices.systemKeyboardOwner;
    }

    // off without a source, as on the desktop
    static boolean isSystemShowPasswords() {
        return SystemServices.systemShowPasswords != null && SystemServices.systemShowPasswords.get();
    }

    // also for a node around the one the keyboard is up for, such as the box of an editable ComboBox's editor
    static boolean hasKeyboard(Node node) {
        if (SystemServices.systemKeyboardOwner == null) {
            return node.getScene() != null && node.getScene().getFocusOwner() == node;
        }
        Node owner = SystemServices.systemKeyboardOwner.getValue();
        for (Node at = node; owner != null && at != null; at = at.getParent()) {
            if (at == owner) {
                return true;
            }
        }
        return false;
    }

    // null without a source
    static String getSystemDateTimePattern(FormatStyle dateStyle, FormatStyle timeStyle) {
        return SystemServices.systemDateTimePatterns == null ? null : SystemServices.systemDateTimePatterns.apply(dateStyle, timeStyle);
    }

    // the hole of the host, otherwise a transparent rectangle
    static Rectangle createHole() {
        if (SystemServices.systemHole != null) {
            return SystemServices.systemHole.get();
        }
        Rectangle hole = new Rectangle();
        hole.setFill(Color.TRANSPARENT);
        return hole;
    }

    // the host's, else null
    static Rectangle createOuterHole(Rectangle hole, MobileRoot root) {
        return SystemServices.systemOuterHole == null ? null : SystemServices.systemOuterHole.apply(hole, root);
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
    public static OrientationLock getAppliedOrientationLock() {
        return orientationLock;
    }

    /**
     * True while the showing shell keeps the phone's screen on, also on the desktop for tests. FX thread.
     */
    public static boolean isKeepingScreenOn() {
        return keepScreenOn;
    }

    // the page that shows or that a navigation goes to, from the shell. Only changes are passed on, so a lock or
    // screen-on set by the app itself stays while its pages keep the defaults
    static void setShownPage(Page page) {
        if (orientationLock != page.getEffectiveOrientationLock()) {
            orientationLock = page.getEffectiveOrientationLock();
            if (SystemServices.onOrientationLockChanged != null) {
                SystemServices.onOrientationLockChanged.accept(orientationLock);
            }
        }
        if (keepScreenOn != page.isScreenKeptOn()) {
            keepScreenOn = page.isScreenKeptOn();
            if (SystemServices.onKeepScreenOnChanged != null) {
                SystemServices.onKeepScreenOnChanged.accept(keepScreenOn);
            }
        }
        if (pageAppearance != page.getSystemBarsAppearance()) {
            pageAppearance = page.getSystemBarsAppearance();
            sendSystemAppearance();
        }
    }

    static void playHaptic(Haptic kind) {
        if (SystemServices.onPlayHaptic != null) {
            SystemServices.onPlayHaptic.accept(kind);
        }
    }

    // the safe area of the node's shell, else the system's, as used by the sheets and popovers
    static Insets getSafeArea(Node node) {
        var safeArea = Shell.findSafeArea(node);
        return safeArea == null ? Insets.EMPTY : safeArea;
    }

    static void styleWindow(Window window) {
        if (!window.getProperties().containsKey(MobileTheme.class)) {
            window.getProperties().put(MobileTheme.class, Boolean.TRUE);
            window.sceneProperty().addListener((obs, old, scene) -> styleScene(scene));
            LongPressRepair.install(window);
            ButtonTouch.install(window);
        }
        styleScene(window.getScene());
    }

    private static void styleScene(Scene scene) {
        if (scene == null) {
            return;
        }
        if (!scene.getProperties().containsKey(MobileTheme.class)) {
            scene.getProperties().put(MobileTheme.class, Boolean.TRUE);
            scene.rootProperty().addListener(obs -> styleScene(scene));
            TooltipPress.install(scene);
        }
        scene.getPreferences().setColorScheme(resolveColorScheme());
        scene.getPreferences().setReducedMotion(resolveReducedMotion());
        // The accent is added first, so the stylesheets of the app override it. The scene of a popup already contains
        // the stylesheets of the owner (PopupWindow).
        var darkSeed = accentDark.get() != null ? accentDark.get() : accent.get();
        putStylesheet(scene, AccentStylesheet.class, AccentStylesheet.of(platform.get(), dark.get(), accent.get(), darkSeed));
        var root = scene.getRoot();
        if (root != null) {
            var states = root.getPseudoClassStates();
            boolean wasIos = states.contains(IOS);
            if ((wasIos || states.contains(ANDROID))
                    && (wasIos != platform.get().isIos() || states.contains(DARK) != dark.get())) {
                skipTransitions(scene, root);
            }
            root.pseudoClassStateChanged(IOS, platform.get().isIos());
            root.pseudoClassStateChanged(ANDROID, platform.get().isAndroid());
            root.pseudoClassStateChanged(DARK, dark.get());
            var level = resolveAnimations();
            root.pseudoClassStateChanged(MOTION_REDUCED, level == Animations.REDUCED || level == Animations.CROSS_FADE);
            root.pseudoClassStateChanged(MOTION_CROSS_FADE, level == Animations.CROSS_FADE);
            root.pseudoClassStateChanged(MOTION_OFF, level == Animations.OFF);
            root.pseudoClassStateChanged(MOTION_STANDARD, androidMotion.get() == AndroidMotion.STANDARD);
            root.pseudoClassStateChanged(MOTION_EXPRESSIVE, androidMotion.get() == AndroidMotion.EXPRESSIVE);
            root.pseudoClassStateChanged(MOTION_VIEWS, androidMotion.get() == AndroidMotion.VIEWS);
        }
    }

    // without the stylesheets' transitions for the next pulse, which would fade some of the colors behind the others
    private static void skipTransitions(Scene scene, Parent root) {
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

    // replaces the previous stylesheet with the same key, null removes it
    private static void putStylesheet(Scene scene, Class<?> key, String sheet) {
        Object old = scene.getProperties().put(key, sheet);
        if (!Objects.equals(sheet, old)) {
            scene.getStylesheets().remove(old);
            if (sheet != null && !scene.getStylesheets().contains(sheet)) {
                scene.getStylesheets().add(0, sheet);
            }
        }
    }

    // null leaves the scene to the platform preferences
    private static ColorScheme resolveColorScheme() {
        return switch (appearance.get()) {
            case LIGHT -> ColorScheme.LIGHT;
            case DARK -> ColorScheme.DARK;
            case SYSTEM -> SystemServices.systemDark == null ? null : SystemServices.systemDark.get() ? ColorScheme.DARK : ColorScheme.LIGHT;
        };
    }

    // null leaves the scene to the platform preferences
    private static Boolean resolveReducedMotion() {
        return switch (animations.get()) {
            case FULL -> false;
            case REDUCED, CROSS_FADE, OFF -> true;
            case SYSTEM -> SystemServices.systemReducedMotion == null ? null : SystemServices.systemReducedMotion.get();
        };
    }

    // all but SYSTEM, which is the system's reduced motion as the theme's platform means it
    private static Animations resolveAnimations() {
        if (animations.get() != Animations.SYSTEM) {
            return animations.get();
        }
        boolean reduced = SystemServices.systemReducedMotion != null ? SystemServices.systemReducedMotion.get() : Platform.getPreferences().isReducedMotion();
        if (!reduced) {
            return Animations.FULL;
        }
        if (platform.get().isAndroid()) {
            return Animations.OFF;
        }
        return SystemServices.systemCrossFade != null && SystemServices.systemCrossFade.get() ? Animations.CROSS_FADE : Animations.REDUCED;
    }

    // one the user dismisses, a menu or a list but not a tooltip, over the window
    static boolean isOwnPopup(Window window, Window over) {
        if (!(window instanceof PopupWindow popup) || !popup.isShowing() || !popup.isAutoHide() || !popup.isHideOnEscape()
                || over == null) {
            return false;
        }
        return findRootOwner(popup) == over;
    }

    // the window itself, or for a popup the window at the end of the chain of owners
    private static Window findRootOwner(Window window) {
        while (window instanceof PopupWindow popup) {
            window = popup.getOwnerWindow();
        }
        return window;
    }

    // The topmost modal stage above the window, such as the stage of a Dialog. It is either owned by the window, or an
    // Alert without an owner.
    private static Stage findDialogAbove(Window window) {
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

    static boolean installed;
    private static boolean fontsLoaded;
    private static final ObjectProperty<MobileOs> platform = new SimpleObjectProperty<>(MobileOs.getDefaultPlatform()) {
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
            sendSystemAppearance();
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
    private static final String SCOPED_ACCENT = "scoped-accent"; // on a part that has an accent
    private static final Object TAKEN_ACCENT = new Object(); // in the properties of an overlay, the stylesheet from inheritAccent
    private static Appearance systemOverride;
    // the system bars' of the page that shows, null for the app's appearance
    private static Appearance pageAppearance;
    static boolean statusBarHidden;
    static OrientationLock orientationLock = OrientationLock.ANY;
    static boolean keepScreenOn;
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
