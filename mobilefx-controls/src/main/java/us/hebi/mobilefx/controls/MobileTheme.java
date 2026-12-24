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
 * Applies the look of the platform to all windows of the app. {@link #install} sets the stylesheet of the platform
 * (ios.css or android.css) as the user-agent stylesheet of the application, so plain JavaFX controls, dialogs, and
 * popups get the look without any app code. All settings can be changed while the app is running, on the FX thread:
 * <ul>
 * <li>{@link #platformProperty()}: the look of iOS or Android</li>
 * <li>{@link #appearanceProperty()}: light, dark, or the setting of the system. It sets the color scheme of each scene,
 * and the colors of the stylesheets follow it.</li>
 * <li>{@link #animationsProperty()}: how much moves. It sets the reduced motion preference of each scene.
 * {@link Motion} and the transitions of the stylesheets follow it.</li>
 * <li>{@link #androidMotionProperty()}: the motion scheme of Android</li>
 * <li>{@link #accentProperty()} and {@link #accentDarkProperty()}: a seed color for the accent. On Android it also
 * changes the neutral colors, which Material tints.</li>
 * <li>{@link #setFontFamily(String, String)}: the fonts of the app</li>
 * </ul>
 * Stylesheets of the app can use the pseudo-classes on the root of each scene: :ios or :android, :dark
 * ({@link #darkProperty()}), and :motion-reduced, :motion-cross-fade, or :motion-off for the animations.
 * <p>
 * The theme also adapts the touch input. A long press on a node shows the tooltip on the {@link MobileRoot}. A
 * button still fires if the finger is held longer than the long press of iOS ({@link LongPressRepair}). With the iOS
 * theme, a button also fires if the finger lifts close to it ({@link ButtonTouch}).
 * <p>
 * The Android theme uses a bundled Roboto, also on Android, because JavaFX only finds the regular weight of Roboto
 * there. The iOS theme uses the system font (SF) on Apple systems. On other systems it uses the bundled Roboto, so the
 * text has the same size on every other desktop.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Object.class, resources = {"theme/ios.css", "theme/android.css", "theme/third-party/*.css", "theme/fonts/*.ttf"})
public final class MobileTheme {

    public enum Appearance {
        /**
         * Follows the system. The value comes from {@link SystemServices#setSystemDark} if it is set, and otherwise
         * from the platform preferences of JavaFX.
         */
        SYSTEM,
        LIGHT,
        DARK
    }

    public enum Animations {
        /**
         * Follows the reduced motion setting of the system. The value comes from
         * {@link SystemServices#setSystemReducedMotion} if it is set, and otherwise from the platform preferences of
         * JavaFX. If the setting is on, the level depends on the platform of the theme:
         * <ul>
         * <li>iOS: REDUCED for Reduce Motion, or CROSS_FADE if Prefer Cross-Fade Transitions is on as well
         * ({@link SystemServices#setSystemCrossFade})</li>
         * <li>Android: OFF for Remove animations</li>
         * </ul>
         */
        SYSTEM,
        /**
         * Shows all animations
         */
        FULL,
        /**
         * Leaves out everything that stretches, zooms, or overshoots. Pages and sheets still slide. Similar to Reduce
         * Motion on iOS.
         */
        REDUCED,
        /**
         * Same as REDUCED, but pages and sheets cross-fade instead of sliding. Similar to Reduce Motion with Prefer
         * Cross-Fade Transitions on iOS.
         */
        CROSS_FADE,
        /**
         * Changes everything immediately, and only the progress indicators still run. Similar to Remove animations on
         * Android.
         */
        OFF
    }

    /**
     * The style of the animations on Android. It does not affect the animations of iOS. Similar to MotionScheme in
     * Compose Material3.
     */
    public enum AndroidMotion {
        /**
         * The default springs of MaterialTheme in Compose, same as MotionScheme.standard()
         */
        STANDARD,
        /**
         * The slower springs of Material 3 Expressive with more bounce, same as MotionScheme.expressive()
         */
        EXPRESSIVE,
        /**
         * The durations and curves of Material Components (Views), which Material used before the springs
         */
        VIEWS
    }

    /**
     * Sets the stylesheet of the platform and starts to style all windows. Calling this again has no effect.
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
        // the color scheme for SYSTEM if there is no source, as on the desktop
        Platform.getPreferences().colorSchemeProperty().addListener(obs -> restyleWindows());
        animations.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        androidMotion.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        accent.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        accentDark.addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        // the animation level for SYSTEM if there is no source, as on the desktop
        Platform.getPreferences().reducedMotionProperty().addListener(obs -> Window.getWindows().forEach(MobileTheme::styleWindow));
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(MobileTheme::styleWindow);
            }
        });
        Window.getWindows().forEach(MobileTheme::styleWindow);
    }

    /**
     * Hides the topmost JavaFX popup above the window, or closes a Dialog or Alert above it. This is meant for the back
     * action of an app without a shell. If a dialog is open, a popup inside the dialog is hidden first, and only the
     * next call closes the dialog with the cancel button.
     *
     * @return true if there was a popup or a dialog, also for a Dialog that stays open because it has no cancel button
     */
    public static boolean hidePopup(Window window) {
        Stage dialog = findDialogAbove(window);
        if (dialog == null) {
            return hideOwnPopup(window);
        }
        if (!hideOwnPopup(dialog) && !fireCancel(dialog)) {
            // Same as the close button of the window, which does nothing for a Dialog without a cancel button. The back
            // action still counts as handled, like the back action of Android on a dialog that is not cancelable.
            Event.fireEvent(dialog, new WindowEvent(dialog, WindowEvent.WINDOW_CLOSE_REQUEST));
        }
        return true;
    }

    // Fires the cancel button if the Dialog has one. The close button of the window is not enough, because a Dialog
    // that was shown before would then return the result from the previous time (Dialog.close). The stage does not give
    // access to the Dialog.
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
        // the list has the order in which the windows were shown, so a submenu comes after its menu
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (windows.get(i) instanceof PopupWindow popup && isOwnPopup(popup, window)) {
                // Don't use onAutoHide here. After a tap on Android the mouse stays above the box, so onAutoHide would
                // handle this as a press on the box (JDK-8118434) and ignore the next tap.
                if (popup instanceof PopupControl control && control.getSkin() != null
                        && control.getSkin().getSkinnable() instanceof ComboBoxBase<?> box) {
                    box.hide();
                    return true;
                }
                // same as the Escape key in the popup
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
     * Returns the stylesheet of a platform at the default text size, e.g., for Application.setUserAgentStylesheet
     * without {@link #install}.
     * <p>
     * Setting it only on a scene is not enough, because stock popups and dialog windows still use the stylesheet of the
     * application, which is Modena by default. The popup of a ComboBox or DatePicker then runs the first CSS pass with
     * Modena, where lookups fail and log warnings. The window of a stock dialog keeps the look of Modena.
     * <p>
     * The result is a URL, or a data: URI if the stylesheet had to be changed. This is the case if the app has set a
     * font ({@link #setFontFamily}), and for iOS on systems not made by Apple, where the bundled Roboto replaces the
     * System font. The first call that needs the bundled Roboto also loads it ({@link #loadFonts}).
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

    // loads the bundled Roboto if the theme of the platform uses it
    private static void loadFontsFor(MobileOs platform) {
        if (platform.isAndroid() || !isSystemFontSf()) {
            loadFonts();
        }
    }

    /**
     * Loads the bundled Roboto. Regular and Bold are available as "Roboto", and Medium as "Roboto Medium". Calling this
     * again has no effect.
     * <p>
     * {@link #install} and {@link #getStylesheet} already load the fonts for Android, and for iOS on systems not made
     * by Apple. Apps only need to call this before the first scene if they set the stylesheet of the Android theme
     * themselves.
     */
    public static void loadFonts() {
        if (fontsLoaded) {
            return;
        }
        fontsLoaded = true;
        // JavaFX only knows a regular and a bold font per family, so Medium becomes a separate family called "Roboto
        // Medium". The Roboto of Android can't replace it. On Android 13 the AndroidFontFinder of JavaFX does not
        // find a system_fonts.xml. It only links Roboto as DroidSans, where regular and bold both point to the default
        // instance of a single variable font.
        for (String weight : List.of("Regular", "Medium", "Bold")) {
            String name = "theme/fonts/Roboto-" + weight + ".ttf";
            try (var font = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
                // returns null if JavaFX can't load the font, and the system font is used instead
                Font.loadFont(font, 16);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        // The System font on Android is also called Roboto, and would replace the bundled font when it is first used.
        // JavaFX keeps the bundled font if it is looked up before that.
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
     * Whether the theme is dark. This follows {@link #appearanceProperty()}. For SYSTEM the value comes from
     * {@link SystemServices#setSystemDark} if it is set, and otherwise from the platform preferences of JavaFX. The
     * root of each scene has the pseudo-class :dark while this is true, so the stylesheets of the app can use it as
     * well. The value is false until {@link #install} is called.
     */
    public static ReadOnlyBooleanProperty darkProperty() {
        return dark.getReadOnlyProperty();
    }

    public static boolean isDark() {
        return dark.get();
    }

    /**
     * The platform and the appearance as a text such as "ios-dark", e.g., for a directory of snapshots. The appearance
     * is light until {@link #install} is called.
     */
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

    // DARK results in light system bars above a black overlay such as the PhotoViewer. Null restores the appearance.
    // This only supports a single overlay at a time.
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
     * The motion scheme of Android. The default is STANDARD.
     * <p>
     * The root of each scene gets the pseudo-class :motion-standard, :motion-expressive, or :motion-views for the
     * transitions of the stylesheets. The stylesheets also use it to set -mobile-motion-scheme on every node, and the
     * skins read it there. A stylesheet of the app can set a different -mobile-motion-scheme for a part of the scene.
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
     * The seed color of the accent, or null for the default colors. On Android the theme creates a Material 3 color
     * scheme with the chroma of the seed. On iOS only the tint changes.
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
     * The seed color of the accent in dark mode, or null to use the same seed as {@link #accentProperty()}. Similar to
     * an AccentColor asset with a dark variant.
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
     * Sets a single font family for all controls. This is the same as {@link #setFontFamily(String, String)} without a
     * medium family.
     */
    public static void setFontFamily(String family) {
        setFontFamily(family, null);
    }

    /**
     * Sets the font families for the text of all controls. Two null values restore the fonts of the theme. The fonts
     * have to be loaded with Font.loadFont first, because JavaFX uses the system font for an unknown family.
     * <p>
     * JavaFX can only select the regular and the bold face of a family. Android also uses medium text (weight 500), so
     * this face needs a separate family such as "Inter Medium". If medium is null, medium text uses the regular face.
     * Bold text uses the bold face of the regular family.
     * <p>
     * Throws an IllegalArgumentException if only the medium family is set, or if a name contains a double quote.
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
     * Sets the seed colors of the accent for light and dark mode. If dark is null, the light seed is used for both.
     */
    public static void setAccent(Color light, Color dark) {
        accent.set(light);
        accentDark.set(dark);
    }

    /**
     * Restores the default colors of the platform for light and dark mode
     */
    public static void clearAccent() {
        setAccent(null, null);
    }

    /**
     * Sets the seed colors of the accent for a part of the scene, including the sheets, menus, and other overlays that
     * are opened from it. If dark is null, the light seed is used for both. If only light is null, light mode keeps
     * the accent of the app. Two null values restore the accent of the app for both.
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

    // gives a node that shows parts of another node the accent of that node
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

    // replaces the previous stylesheet with the same key (null removes it), and keeps the style class as long as the
    // part has any accent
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
     * The safe area of the system, see {@link SystemServices#setSystemSafeArea}. The value is null if there is none. It
     * includes the navigation bar that {@link MobileRoot#showSystemBarsPreview} draws on an iPhone with the Android
     * theme.
     */
    public static ReadOnlyObjectProperty<Insets> systemSafeAreaProperty() {
        return SystemServices.systemSafeArea.getReadOnlyProperty();
    }

    public static Insets getSystemSafeArea() {
        return SystemServices.systemSafeArea.get();
    }

    // the safe area as reported by the host, null without a source
    static ObservableValue<Insets> getReportedSafeArea() {
        return SystemServices.reportedSafeArea;
    }

    // replaces the reported safe area until the host reports it again, such as with the added height of the keys in a
    // SystemBarsPreview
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

    // hides the software keyboard, also if the node is a parent of the node that it is open for, such as the box of a
    // composer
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

    // called at the start of a drag with KeyboardDismissMode.INTERACTIVE, returns false if the host can't hand over the
    // software keyboard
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

    // whether the software keyboard is open for the node or for a parent of it, such as the box of an editable ComboBox
    // around the editor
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

    // the outer hole of the host, otherwise null
    static Rectangle createOuterHole(Rectangle hole, MobileRoot root) {
        return SystemServices.systemOuterHole == null ? null : SystemServices.systemOuterHole.apply(hole, root);
    }

    /**
     * The haptic feedback of the controls. It is used where the native controls of the platform also have one, such as
     * a tick for each row of a wheel picker on iOS. The constants have the same names as in MobilePlatform.Haptic of
     * mobilefx-platform.
     */
    public enum Haptic {
        SELECTION,
        LONG_PRESS,
        THRESHOLD,
        TOGGLE_ON,
        TOGGLE_OFF
    }

    /**
     * The orientation lock that the current shell has applied to the phone. It is also set on the desktop, so tests can
     * check it. FX thread only.
     */
    public static OrientationLock getAppliedOrientationLock() {
        return orientationLock;
    }

    /**
     * Whether the current shell keeps the screen on. It is also set on the desktop, so tests can check it. FX thread
     * only.
     */
    public static boolean isKeepingScreenOn() {
        return keepScreenOn;
    }

    // Called by the shell for the current page, or for the target page of a navigation. Only changes are passed on, so
    // a lock or screen-on setting made by the app itself stays as long as the pages use the defaults.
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

    // the safe area of the shell around the node, otherwise that of the system, used by sheets and popovers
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

    // Turns off the transitions of the stylesheets until the next pulse. Otherwise some colors would fade and change
    // later than the others.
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

    // Returns the effective level. SYSTEM is replaced with the level that the reduced motion setting of the system has
    // on the platform of the theme.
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

    // whether the window is a popup above the other window that the user can dismiss, such as a menu or a list, but not
    // a tooltip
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
    // the appearance of the system bars for the current page, null to use the appearance of the app
    private static Appearance pageAppearance;
    static boolean statusBarHidden;
    static OrientationLock orientationLock = OrientationLock.ANY;
    static boolean keepScreenOn;
    private static final ReadOnlyBooleanWrapper dark = new ReadOnlyBooleanWrapper();

    private static final PseudoClass IOS = PseudoClass.getPseudoClass("ios");
    private static final PseudoClass ANDROID = PseudoClass.getPseudoClass("android");
    private static final PseudoClass DARK = PseudoClass.getPseudoClass("dark");
    private static final PseudoClass THEME_SWITCH = PseudoClass.getPseudoClass("theme-switch");
    // Motion.isReduced and isCrossFade also use these. CROSS_FADE sets both of the first two.
    static final PseudoClass MOTION_REDUCED = PseudoClass.getPseudoClass("motion-reduced");
    static final PseudoClass MOTION_CROSS_FADE = PseudoClass.getPseudoClass("motion-cross-fade");
    static final PseudoClass MOTION_OFF = PseudoClass.getPseudoClass("motion-off");
    static final PseudoClass MOTION_STANDARD = PseudoClass.getPseudoClass("motion-standard");
    static final PseudoClass MOTION_EXPRESSIVE = PseudoClass.getPseudoClass("motion-expressive");
    static final PseudoClass MOTION_VIEWS = PseudoClass.getPseudoClass("motion-views");

}
