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
import us.hebi.mobilefx.controls.MobileTheme.Host;
import us.hebi.mobilefx.controls.ScreenOrientation;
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
        Host.setSystemHaptics(haptics::add);
        Host.setSystemShowKeyboard(node -> {
            shownKeyboards.add(node);
            node.requestFocus();
        });
        Host.setSystemHideKeyboard(hiddenKeyboards::add);
        Host.setSystemOrientationLock(orientationLocks::add);
        Host.setSystemKeepScreenOn(keepScreenOnStates::add);
        Host.setSystemAppearance(systemAppearances::add);
        Host.setSystemStatusBarHidden(statusBarHiddenStates::add);
        Host.setSystemHole(() -> add(holes, new Rectangle()), (hole, root) -> add(cuts, new Rectangle()));
    }

    /**
     * The finger behind the release being handled, as the system sampled it
     */
    public void setTouch(TouchSamples samples) {
        if (!touchSet) {
            Host.setSystemTouch(() -> touch);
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
            Host.setSystemSafeArea(safeArea);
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
            Host.setSystemKeyboardOwner(keyboardOwner);
        }
        keyboardOwner.set(owner);
    }

    public void setDark(boolean dark) {
        if (this.dark == null) {
            this.dark = new SimpleBooleanProperty(dark);
            Host.setSystemDark(this.dark);
        }
        this.dark.set(dark);
    }

    public void setReducedMotion(boolean reduced) {
        if (reducedMotion == null) {
            reducedMotion = new SimpleBooleanProperty(reduced);
            Host.setSystemReducedMotion(reducedMotion);
        }
        reducedMotion.set(reduced);
    }

    public void setShowPasswords(boolean show) {
        if (showPasswords == null) {
            showPasswords = new SimpleBooleanProperty(show);
            Host.setSystemShowPasswords(showPasswords);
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
            Host.setSystemFontScale(fontScale);
        }
        fontScale.set(scale);
    }

    public List<Haptic> getHaptics() {
        return haptics;
    }

    /**
     * The nodes the controls asked to show the keyboard for, each given the focus as on the phones
     */
    public List<Node> getShownKeyboards() {
        return shownKeyboards;
    }

    public List<Node> getHiddenKeyboards() {
        return hiddenKeyboards;
    }

    /**
     * The locks applied to the phone, starting with the one at install
     */
    public List<ScreenOrientation> getOrientationLocks() {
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
     * The cuts made for the holes, plain transparent rectangles
     */
    public List<Rectangle> getCuts() {
        return cuts;
    }

    @Override
    public void close() {
        Host.setSystemHaptics(null);
        Host.setSystemShowKeyboard(null);
        Host.setSystemHideKeyboard(null);
        Host.setSystemOrientationLock(null);
        Host.setSystemKeepScreenOn(null);
        Host.setSystemAppearance(null);
        Host.setSystemStatusBarHidden(null);
        Host.setSystemHole(null, null);
        if (touchSet) {
            Host.setSystemTouch(null);
        }
        if (safeArea != null) {
            Host.setSystemSafeArea(null);
        }
        if (keyboardOwner != null) {
            Host.setSystemKeyboardOwner(null);
        }
        if (dark != null) {
            Host.setSystemDark(null);
        }
        if (reducedMotion != null) {
            Host.setSystemReducedMotion(null);
        }
        if (showPasswords != null) {
            Host.setSystemShowPasswords(null);
        }
        if (fontScale != null) {
            Host.setSystemFontScale(null);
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
    private final List<Node> shownKeyboards = new ArrayList<>();
    private final List<Node> hiddenKeyboards = new ArrayList<>();
    private final List<ScreenOrientation> orientationLocks = new ArrayList<>();
    private final List<Boolean> keepScreenOnStates = new ArrayList<>();
    private final List<Appearance> systemAppearances = new ArrayList<>();
    private final List<Boolean> statusBarHiddenStates = new ArrayList<>();
    private final List<Rectangle> holes = new ArrayList<>();
    private final List<Rectangle> cuts = new ArrayList<>();
    private TouchSamples touch;
    private boolean touchSet;
    private ObjectProperty<Insets> safeArea;
    private ObjectProperty<Node> keyboardOwner;
    private BooleanProperty dark;
    private BooleanProperty reducedMotion;
    private BooleanProperty showPasswords;
    private DoubleProperty fontScale;

}
