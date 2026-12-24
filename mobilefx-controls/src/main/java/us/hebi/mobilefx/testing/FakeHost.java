package us.hebi.mobilefx.testing;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.MobileTheme.Haptic;
import us.hebi.mobilefx.controls.OrientationLock;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.controls.TouchSamples;

import java.util.ArrayList;
import java.util.List;

/**
 * The phone's host in a test. It records what the controls ask of the system from {@link #install()} on, and fakes
 * the system state set by each setter. {@link #close()} removes every hook it set. FX thread.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class FakeHost implements AutoCloseable {

    public static FakeHost install() {
        return new FakeHost();
    }

    private FakeHost() {
        SystemServices.setOnPlayHaptic(haptics::add);
        SystemServices.setOnShowKeyboard(node -> {
            showKeyboardRequests.add(node);
            node.requestFocus();
        });
        SystemServices.setOnHideKeyboard(hideKeyboardRequests::add);
        SystemServices.setOnOrientationLockChanged(orientationLocks::add);
        SystemServices.setOnKeepScreenOnChanged(keepScreenOnStates::add);
        SystemServices.setOnAppearanceChanged(systemAppearances::add);
        SystemServices.setOnStatusBarHiddenChanged(statusBarHiddenStates::add);
        SystemServices.setNativeViewHoleFactories(() -> add(holes, new Rectangle()), (hole, root) -> add(outerHoles, new Rectangle()));
    }

    /**
     * The finger behind the release being handled, as the system sampled it
     */
    public void setTouchSamples(TouchSamples samples) {
        if (!touchSet) {
            SystemServices.setSystemTouchSamples(() -> touch);
            touchSet = true;
        }
        touch = samples;
    }

    /**
     * [scene px] the edges the system bars and a cutout cover
     */
    public void setSafeArea(Insets insets) {
        if (safeArea == null) {
            safeArea = new SimpleObjectProperty<>(insets);
            SystemServices.setSystemSafeArea(safeArea);
        }
        safeArea.set(insets);
    }

    /**
     * The node the software keyboard is up for, null while it is down. Read when a text control's skin is created, so
     * the first call goes before the scene. Until then a focused text control takes keys as on the desktop
     */
    public void setKeyboardOwner(Node owner) {
        if (keyboardOwner == null) {
            keyboardOwner = new SimpleObjectProperty<>(owner);
            SystemServices.setSystemKeyboardOwner(keyboardOwner);
        }
        keyboardOwner.set(owner);
    }

    public void setDark(boolean dark) {
        if (this.dark == null) {
            this.dark = new SimpleBooleanProperty(dark);
            SystemServices.setSystemDark(this.dark);
        }
        this.dark.set(dark);
    }

    public void setReducedMotion(boolean reduced) {
        if (reducedMotion == null) {
            reducedMotion = new SimpleBooleanProperty(reduced);
            SystemServices.setSystemReducedMotion(reducedMotion);
        }
        reducedMotion.set(reduced);
    }

    public void setShowPasswords(boolean show) {
        if (showPasswords == null) {
            showPasswords = new SimpleBooleanProperty(show);
            SystemServices.setSystemShowPasswords(showPasswords);
        }
        showPasswords.set(show);
    }

    /**
     * Of the platform's default text size, reset to 1.0 on close
     */
    public void setFontScale(double scale) {
        if (!(scale > 0) || Double.isInfinite(scale)) {
            throw new IllegalArgumentException("font scale " + scale);
        }
        if (fontScale == null) {
            fontScale = new SimpleDoubleProperty(scale);
            SystemServices.setSystemFontScale(fontScale);
        }
        fontScale.set(scale);
    }

    public List<Haptic> getHaptics() {
        return haptics;
    }

    /**
     * The nodes the controls asked to show the keyboard for, each given the focus as on the phones
     */
    public List<Node> getShowKeyboardRequests() {
        return showKeyboardRequests;
    }

    public List<Node> getHideKeyboardRequests() {
        return hideKeyboardRequests;
    }

    /**
     * The locks applied to the phone, starting with the one at install
     */
    public List<OrientationLock> getOrientationLocks() {
        return orientationLocks;
    }

    /**
     * True to keep the screen on and false to let it dim, starting with the state at install
     */
    public List<Boolean> getKeepScreenOnStates() {
        return keepScreenOnStates;
    }

    /**
     * The appearances for the system bars, starting with the one at install
     */
    public List<Appearance> getSystemAppearances() {
        return systemAppearances;
    }

    /**
     * True to hide iOS's status bar and false to show it again, starting with the state at install
     */
    public List<Boolean> getStatusBarHiddenStates() {
        return statusBarHiddenStates;
    }

    /**
     * The holes made for native views, plain transparent rectangles
     */
    public List<Rectangle> getHoles() {
        return holes;
    }

    /**
     * The outer holes made for the holes, plain transparent rectangles
     */
    public List<Rectangle> getOuterHoles() {
        return outerHoles;
    }

    @Override
    public void close() {
        SystemServices.setOnPlayHaptic(null);
        SystemServices.setOnShowKeyboard(null);
        SystemServices.setOnHideKeyboard(null);
        SystemServices.setOnOrientationLockChanged(null);
        SystemServices.setOnKeepScreenOnChanged(null);
        SystemServices.setOnAppearanceChanged(null);
        SystemServices.setOnStatusBarHiddenChanged(null);
        SystemServices.setNativeViewHoleFactories(null, null);
        if (touchSet) {
            SystemServices.setSystemTouchSamples(null);
        }
        if (safeArea != null) {
            SystemServices.setSystemSafeArea(null);
        }
        if (keyboardOwner != null) {
            SystemServices.setSystemKeyboardOwner(null);
        }
        if (dark != null) {
            SystemServices.setSystemDark(null);
        }
        if (reducedMotion != null) {
            SystemServices.setSystemReducedMotion(null);
        }
        if (showPasswords != null) {
            SystemServices.setSystemShowPasswords(null);
        }
        if (fontScale != null) {
            SystemServices.setSystemFontScale(null);
        }
    }

    // transparent as the desktop's placeholder, since a Rectangle's default black covered the page in a snapshot
    private static Rectangle add(List<Rectangle> made, Rectangle rectangle) {
        rectangle.setFill(Color.TRANSPARENT);
        made.add(rectangle);
        return rectangle;
    }

    // the recorded lists stay mutable, so a test can clear one to start over
    private final List<Haptic> haptics = new ArrayList<>();
    private final List<Node> showKeyboardRequests = new ArrayList<>();
    private final List<Node> hideKeyboardRequests = new ArrayList<>();
    private final List<OrientationLock> orientationLocks = new ArrayList<>();
    private final List<Boolean> keepScreenOnStates = new ArrayList<>();
    private final List<Appearance> systemAppearances = new ArrayList<>();
    private final List<Boolean> statusBarHiddenStates = new ArrayList<>();
    private final List<Rectangle> holes = new ArrayList<>();
    private final List<Rectangle> outerHoles = new ArrayList<>();
    private TouchSamples touch;
    private boolean touchSet;
    private ObjectProperty<Insets> safeArea;
    private ObjectProperty<Node> keyboardOwner;
    private BooleanProperty dark;
    private BooleanProperty reducedMotion;
    private BooleanProperty showPasswords;
    private DoubleProperty fontScale;

}
