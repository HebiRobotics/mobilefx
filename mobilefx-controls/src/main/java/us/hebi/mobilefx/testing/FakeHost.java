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
 * Replaces the phone in a test. From {@link #install()} on it records what the controls request from the system, such
 * as haptic feedback or the software keyboard. The setters fake the state of the system. {@link #close()} removes
 * everything again. FX thread only.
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
     * Sets the touch samples that the system reports for the current release
     */
    public void setTouchSamples(TouchSamples samples) {
        if (!touchSet) {
            SystemServices.setSystemTouchSamples(() -> touch);
            touchSet = true;
        }
        touch = samples;
    }

    /**
     * Sets the insets in scene pixels that are covered by the system bars and a display cutout
     */
    public void setSafeArea(Insets insets) {
        if (safeArea == null) {
            safeArea = new SimpleObjectProperty<>(insets);
            SystemServices.setSystemSafeArea(safeArea);
        }
        safeArea.set(insets);
    }

    /**
     * Sets the node that the software keyboard is open for, or null if it is closed. Text controls look this up when
     * their skin is created, so the first call has to happen before the scene is created. Without a call, a focused
     * text control accepts keys like on the desktop.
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
     * Sets the text size relative to the default size of the platform. Closing this host resets it to 1.0.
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
     * The nodes for which the controls requested the software keyboard. Each node also gets the focus, like on the
     * phones.
     */
    public List<Node> getShowKeyboardRequests() {
        return showKeyboardRequests;
    }

    public List<Node> getHideKeyboardRequests() {
        return hideKeyboardRequests;
    }

    /**
     * The orientation locks that were applied to the phone. The first entry is the lock at the time of the install.
     */
    public List<OrientationLock> getOrientationLocks() {
        return orientationLocks;
    }

    /**
     * The requests to keep the screen on (true) or to let it turn off (false). The first entry is the state at the time
     * of the install.
     */
    public List<Boolean> getKeepScreenOnStates() {
        return keepScreenOnStates;
    }

    /**
     * The appearances that were requested for the system bars. The first entry is the appearance at the time of the
     * install.
     */
    public List<Appearance> getSystemAppearances() {
        return systemAppearances;
    }

    /**
     * The requests to hide (true) or show (false) the status bar on iOS. The first entry is the state at the time of
     * the install.
     */
    public List<Boolean> getStatusBarHiddenStates() {
        return statusBarHiddenStates;
    }

    /**
     * The holes that were created for native views. Here they are plain transparent rectangles.
     */
    public List<Rectangle> getHoles() {
        return holes;
    }

    /**
     * The outer holes that were created around the holes. Here they are plain transparent rectangles.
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

    // transparent like the placeholder on the desktop, because the default black of a Rectangle covered the page in
    // snapshots
    private static Rectangle add(List<Rectangle> made, Rectangle rectangle) {
        rectangle.setFill(Color.TRANSPARENT);
        made.add(rectangle);
        return rectangle;
    }

    // the lists are mutable, so a test can clear them to start over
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
