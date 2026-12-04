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
 * The system's bars drawn in the scene for screenshots and previews, which cannot capture the real ones. It follows
 * Android's system bars (WindowInsets.systemBars): the status bar in the safe area's top and the navigation bar in its
 * bottom. The Cupertino skin draws the iPhone 14 Pro's status bar and home indicator, which an iPhone's own
 * screenshots leave out. The Material skin draws a Pixel's status icons and gesture handle or 3-button navigation.
 * Both are off by default. It takes no focus, and no touch except on 3-button navigation's keys. Show it once with
 * MobileRoot.showSystemBarsPreview, as the system's bars, or with MobileRoot.showSystemOverlay.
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
     * Whether the status bar draws in the safe area's top, false by default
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
     * Whether the navigation bar draws in the safe area's bottom, Android's in its navigationMode or iOS's home
     * indicator. False by default.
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
     * Android's navigation as its Settings call it: gesture navigation's handle, or 3-button navigation's back, home,
     * and recents
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum NavigationMode {GESTURE, THREE_BUTTON}

    /**
     * How the Material skin draws the navigation bar. GESTURE by default, and THREE_BUTTON on an iPhone from
     * MobileRoot.showSystemBarsPreview. The Cupertino skin ignores it.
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
     * Called on a tap of 3-button navigation's back, such as for the app's system back. Home and recents do nothing.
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
     * [scene px] the edges the bars draw in, such as a phone frame's on the desktop as its Shell's safeArea. Null, the
     * default, takes the system's (MobileTheme.getSystemSafeArea).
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

    // As MobileRoot.showSystemBarsPreview shows the system's bars while it is on a layer, then gives the safe area
    // back.
    void follow(MobileOs system) {
        setStatusBarVisible(system == MobileOs.DESKTOP);
        if (system == MobileOs.IOS) {
            setNavigationMode(NavigationMode.THREE_BUTTON);
        }
        InvalidationListener navigationBar = obs -> setNavigationBarVisible(system == MobileOs.DESKTOP
                || system == MobileOs.IOS && MobileTheme.getPlatform() == MobileOs.ANDROID);
        parentProperty().addListener((obs, previous, parent) -> {
            if (parent == null) {
                if (system == MobileOs.IOS) {
                    MobileTheme.bindSystemSafeArea(MobileTheme.getReportedSafeArea());
                }
                return;
            }
            navigationBar.invalidated(MobileTheme.platformProperty());
            if (system == MobileOs.IOS) {
                bindKeys();
            }
        });
        // the theme only while on a window, as the static property would keep a scene the stage released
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

    private void bindKeys() {
        var reported = MobileTheme.getReportedSafeArea();
        if (reported == null) {
            return;
        }
        // [pt] the keys above the iPhone's home indicator in a band of Android's navigation_bar_height, 48 dp. In
        // landscape, where iOS reports both sides alike, down the right as in Android's ROTATION_90. There it is at
        // least its navigation_bar_width and no less than the iPhone's own side, with nothing at the bottom.
        MobileTheme.bindSystemSafeArea(Bindings.createObjectBinding(() -> {
            var insets = reported.getValue();
            boolean keys = MobileTheme.getPlatform() == MobileOs.ANDROID && getNavigationMode() == NavigationMode.THREE_BUTTON;
            if (insets == null || !keys) {
                return insets;
            }
            boolean landscape = insets.getLeft() > 0 || insets.getRight() > 0;
            return landscape
                    ? new Insets(insets.getTop(), Math.max(48, insets.getRight()), 0, insets.getLeft())
                    : new Insets(insets.getTop(), insets.getRight(), 48, insets.getLeft());
        }, reported, MobileTheme.platformProperty(), navigationMode));
    }

    // for a scene without the theme's stylesheet
    @Override
    protected Skin<?> createDefaultSkin() {
        return MobileTheme.getPlatform() == MobileOs.IOS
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
