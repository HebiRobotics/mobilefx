package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.beans.InvalidationListener;
import javafx.beans.WeakInvalidationListener;
import javafx.scene.Parent;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FakeNavigationBar;

/**
 * Android's gesture navigation handle in the safe area's bottom while the Android theme shows on an iPhone, whose
 * home indicator's band stays empty otherwise, the one the screen exports draw ({@link FakeNavigationBar}). Only
 * drawn, the iPhone's own swipe up goes home there. It follows the theme's platform and dark mode, the root's width
 * and the safe area.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
final class NavigationHandleOverlay extends Region {

    NavigationHandleOverlay(MobileRoot root) {
        this(root, MobileOs.current());
    }

    // on the system given, e.g. a test's iPhone
    NavigationHandleOverlay(MobileRoot root, MobileOs system) {
        this.root = root;
        this.system = system;
        getStyleClass().add(STYLE_CLASS);
        setMouseTransparent(true);
        setManaged(false);
        // the root keeps it while hidden, the theme keeps neither
        root.getProperties().put(NavigationHandleOverlay.class, this);
        MobileTheme.platformProperty().addListener(new WeakInvalidationListener(platformChanged));
        MobileTheme.darkProperty().addListener(new WeakInvalidationListener(changed));
        MobileTheme.systemSafeAreaProperty().addListener(new WeakInvalidationListener(changed));
        show();
    }

    /**
     * Whether the root shows the handle itself, so an export draws none
     */
    static boolean isShowing(Parent root) {
        return root.lookup("." + STYLE_CLASS) != null;
    }

    private void show() {
        if (system == MobileOs.IOS && MobileTheme.getPlatform() == MobileOs.ANDROID) {
            root.showOverlay(this);
        } else {
            root.hideOverlay(this);
        }
    }

    // a new handle only when its band or scheme changed
    @Override
    protected void layoutChildren() {
        var safeArea = Shell.safeArea(root);
        double bottom = safeArea == null ? 0 : safeArea.getBottom();
        var scheme = MobileTheme.isDark() ? ColorScheme.DARK : ColorScheme.LIGHT;
        if (getWidth() != width || bottom != band || scheme != drawn) {
            width = getWidth();
            band = bottom;
            drawn = scheme;
            if (bottom > 0) {
                getChildren().setAll(FakeNavigationBar.androidHandle(scheme, width, bottom));
            } else {
                getChildren().clear();
            }
        }
        for (var handle : getChildren()) {
            handle.setLayoutY(getHeight() - bottom);
        }
    }

    static final String STYLE_CLASS = "navigation-handle-overlay";

    private final MobileRoot root;
    private final MobileOs system;
    private final InvalidationListener platformChanged = obs -> show();
    private final InvalidationListener changed = obs -> requestLayout();
    private double width = -1;
    private double band = -1;
    private ColorScheme drawn;

}
