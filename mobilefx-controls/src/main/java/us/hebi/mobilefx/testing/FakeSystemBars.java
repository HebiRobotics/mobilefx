package us.hebi.mobilefx.testing;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;

/**
 * The system's bars drawn in the scene for screenshots, which cannot capture the real ones, as Android's
 * system bars (WindowInsets.systemBars): the status bar in the safe area's top and the navigation bar in its
 * bottom. The Cupertino skin draws the iPhone 14 Pro's status bar and home indicator, which an iPhone's own
 * screenshots leave out, the Material skin a Pixel's status icons and gesture handle. Both are off by default.
 * It takes no touch and no focus. Shown once with MobileRoot.showSystemOverlay.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class FakeSystemBars extends Control {

    public FakeSystemBars() {
        getStyleClass().add("fake-system-bars");
        setMouseTransparent(true);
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
     * Whether the navigation bar draws in the safe area's bottom, Android's gesture handle and nothing on iOS, false by
     * default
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
     * [scene px] the edges the bars draw in, null, the default, takes the system's (MobileTheme.getSystemSafeArea),
     * e.g. a phone frame's on the desktop as its Shell's safeArea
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

    // for a scene without the theme's stylesheet
    @Override
    protected Skin<?> createDefaultSkin() {
        return MobileTheme.getPlatform() == MobileOs.IOS
                ? new CupertinoFakeSystemBarsSkin(this)
                : new MaterialFakeSystemBarsSkin(this);
    }

    private final BooleanProperty statusBarVisible = new SimpleBooleanProperty(this, "statusBarVisible");
    private final BooleanProperty navigationBarVisible = new SimpleBooleanProperty(this, "navigationBarVisible");
    private final ObjectProperty<Insets> safeArea = new SimpleObjectProperty<>(this, "safeArea");

}
