package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Draws the system bars in the scene, for screenshots and previews that do not contain the real ones. The status bar is
 * in the safe area at the top, and the navigation bar is in the safe area at the bottom. Both are off by default.
 * <p>
 * The look depends on the skin:
 * <ul>
 * <li>Cupertino: the status bar and the home indicator of an iPhone 14 Pro. Screenshots on an iPhone do not contain
 * them.</li>
 * <li>Material: the status icons of a Pixel, and the handle for gesture navigation or the buttons for 3-button
 * navigation</li>
 * </ul>
 * <p>
 * The preview never takes the focus, and only the buttons of 3-button navigation take touches.
 * {@link MobileRoot#showSystemBarsPreview()} shows a preview of the bars that are missing, and
 * {@link MobileRoot#showSystemOverlay} shows a preview that was set up by the app. The preview stays visible when the
 * page changes, so it only has to be shown once.
 * <p>
 * Similar to WindowInsets.systemBars on Android.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SystemBarsPreview extends Control {

    public SystemBarsPreview() {
        getStyleClass().add("system-bars-preview");
        setFocusTraversable(false);
        setPickOnBounds(false);
    }

    /**
     * Whether the status bar is drawn at the top of the safe area. False by default.
     */
    public final BooleanProperty statusBarVisibleProperty() {
        return statusBarVisible;
    }

    public final boolean isStatusBarVisible() {
        return statusBarVisible.get();
    }

    public final void setStatusBarVisible(boolean value) {
        statusBarVisible.set(value);
    }

    /**
     * Whether the navigation bar is drawn at the bottom of the safe area. This is the home indicator on iOS. On Android
     * it depends on {@link #navigationModeProperty()}. False by default.
     */
    public final BooleanProperty navigationBarVisibleProperty() {
        return navigationBarVisible;
    }

    public final boolean isNavigationBarVisible() {
        return navigationBarVisible.get();
    }

    public final void setNavigationBarVisible(boolean value) {
        navigationBarVisible.set(value);
    }

    /**
     * The navigation modes of Android, named like in the system settings. GESTURE shows a handle, and THREE_BUTTON
     * shows buttons for back, home, and recents.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum NavigationMode {GESTURE, THREE_BUTTON}

    /**
     * How the Material skin draws the navigation bar. The default is GESTURE. On an iPhone,
     * {@link MobileRoot#showSystemBarsPreview()} sets it to THREE_BUTTON. The Cupertino skin ignores this value.
     */
    public final ObjectProperty<NavigationMode> navigationModeProperty() {
        return navigationMode;
    }

    public final NavigationMode getNavigationMode() {
        return navigationMode.get();
    }

    public final void setNavigationMode(NavigationMode value) {
        navigationMode.set(value);
    }

    /**
     * Called on a tap on the back button of 3-button navigation. The app can run the back action here. The home and
     * recents buttons do nothing.
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onBackProperty() {
        return onBack;
    }

    public final EventHandler<ActionEvent> getOnBack() {
        return onBack.get();
    }

    public final void setOnBack(EventHandler<ActionEvent> handler) {
        onBack.set(handler);
    }

    /**
     * [scene px] The safe area that the bars are drawn in. For example, a phone frame on the desktop can use the
     * safeArea of the Shell. Null uses the safe area of the system (MobileTheme.getSystemSafeArea). The default is
     * null.
     */
    public final ObjectProperty<Insets> safeAreaProperty() {
        return safeArea;
    }

    public final Insets getSafeArea() {
        return safeArea.get();
    }

    public final void setSafeArea(Insets value) {
        safeArea.set(value);
    }

    // For MobileRoot.showSystemBarsPreview. Shows the missing bars while the preview is on a layer, and restores the
    // safe area afterward.
    void setUpFor(MobileOs system) {
        setStatusBarVisible(system == MobileOs.DESKTOP);
        if (system.isIos()) {
            setNavigationMode(NavigationMode.THREE_BUTTON);
        }
        InvalidationListener navigationBar = obs -> setNavigationBarVisible(system == MobileOs.DESKTOP
                || system.isIos() && MobileTheme.getPlatform().isAndroid());
        parentProperty().addListener((obs, previous, parent) -> {
            if (parent == null) {
                if (system.isIos()) {
                    MobileTheme.bindSystemSafeArea(MobileTheme.getReportedSafeArea());
                }
                return;
            }
            navigationBar.invalidated(MobileTheme.platformProperty());
            if (system.isIos()) {
                bindSafeAreaForButtons();
            }
        });
        // listens to the theme only while on a window, because the static property would keep a closed scene in memory
        onWindow = sceneProperty().flatMap(Scene::windowProperty).map(window -> true).orElse(false);
        onWindow.addListener((obs, was, now) -> {
            if (now) {
                MobileTheme.platformProperty().addListener(navigationBar);
                navigationBar.invalidated(MobileTheme.platformProperty());
            } else {
                MobileTheme.platformProperty().removeListener(navigationBar);
            }
        });
    }

    private void bindSafeAreaForButtons() {
        var reported = MobileTheme.getReportedSafeArea();
        if (reported == null) {
            return;
        }
        // [pt] In portrait the buttons get a band of 48 dp above the bottom, the navigation_bar_height of Android,
        // which also covers the home indicator. In landscape iOS reports the same inset for both sides, and the buttons
        // are at the right, as for ROTATION_90 on Android. That band is at least as wide as navigation_bar_width and as
        // the inset of the iPhone, and there is no inset at the bottom.
        MobileTheme.bindSystemSafeArea(Bindings.createObjectBinding(() -> {
            var insets = reported.getValue();
            boolean keys = MobileTheme.getPlatform().isAndroid() && getNavigationMode() == NavigationMode.THREE_BUTTON;
            if (insets == null || !keys) {
                return insets;
            }
            boolean landscape = insets.getLeft() > 0 || insets.getRight() > 0;
            return landscape
                    ? new Insets(insets.getTop(), Math.max(48, insets.getRight()), 0, insets.getLeft())
                    : new Insets(insets.getTop(), insets.getRight(), 48, insets.getLeft());
        }, reported, MobileTheme.platformProperty(), navigationMode));
    }

    // for a scene without the stylesheet of the theme
    @Override
    protected Skin<?> createDefaultSkin() {
        return MobileTheme.getPlatform().isIos()
                ? new CupertinoSystemBarsPreviewSkin(this)
                : new MaterialSystemBarsPreviewSkin(this);
    }

    private final BooleanProperty statusBarVisible = new SimpleBooleanProperty(this, "statusBarVisible");
    private final BooleanProperty navigationBarVisible = new SimpleBooleanProperty(this, "navigationBarVisible");
    private final ObjectProperty<NavigationMode> navigationMode = new SimpleObjectProperty<>(this, "navigationMode", NavigationMode.GESTURE);
    private final ObjectProperty<EventHandler<ActionEvent>> onBack = new SimpleObjectProperty<>(this, "onBack");
    private final ObjectProperty<Insets> safeArea = new SimpleObjectProperty<>(this, "safeArea");
    private ObservableValue<Boolean> onWindow;

}
