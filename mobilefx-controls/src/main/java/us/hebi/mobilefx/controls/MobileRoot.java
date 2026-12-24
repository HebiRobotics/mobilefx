package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.application.Platform;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The root of the scene. It holds the content of the app, usually a {@link Shell}, and shows overlays above it.
 * Controls find the root of a node with {@link #of}.
 * <p>
 * The overlays are on separate layers above the content. From bottom to top, these are full-screen content
 * ({@link #showFullScreen}) and pages in a sheet ({@link #showSheet}), sheets, dialogs, popovers, snackbars, menus, and
 * tooltips. A few layers are only used internally: the handles of a text selection ({@link SelectionHandles}) are
 * between the snackbars and the menus, the lens over the text ({@link Magnifier}) is above the tooltips, and
 * {@link #showSystemOverlay} is above everything else.
 * <p>
 * Every layer is unmanaged and therefore a separate layout root. An overlay that shows, moves, or resizes never causes
 * a layout of the content, and the other way around. An empty layer has no background and is not picked, so touches go
 * through to the content.
 * <p>
 * Things to know:
 * <ul>
 * <li>A sheet, dialog, popover, or snackbar throws an exception if it is shown from a node in a scene without a
 * MobileRoot</li>
 * <li>Escape closes the overlay that was shown last, the same as {@link #back}</li>
 * <li>Sheets and dialogs return the focus when they close</li>
 * <li>Setting -mobile-tooltips to false in CSS disables the tooltips that show on a long press</li>
 * <li>{@link #overlayShowingProperty} tells an app when to hide a native view that is drawn above the scene</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@DefaultProperty("content")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class MobileRoot extends Region {

    // bottom to top
    enum Layer {FULL_SCREEN, SHEET, DIALOG, POPOVER, SNACKBAR, TEXT_HANDLE, MENU, TOOLTIP, MAGNIFIER, SYSTEM_OVERLAY}

    public MobileRoot() {
        getStyleClass().add("mobile-root");
        for (Layer layer : Layer.values()) {
            var region = new LayerRegion(layer != Layer.TEXT_HANDLE && layer != Layer.MAGNIFIER);
            layers.put(layer, region);
            getChildren().add(region);
        }
        // the lens is over a finger and never takes a tap
        layers.get(Layer.MAGNIFIER).setMouseTransparent(true);
        InvalidationListener covering = obs -> overlayShowing.set(Arrays.stream(COVERING)
                .anyMatch(layer -> !layers.get(layer).getNodes().isEmpty()));
        for (Layer layer : COVERING) {
            layers.get(layer).getNodes().addListener(covering);
        }
        layers.get(Layer.FULL_SCREEN).getNodes().addListener((InvalidationListener) obs -> updateCoveredVisibility());
        content.addListener((obs, old, node) -> {
            if (old != null) {
                closeForContent();
                // if the focus left with the content, the scene would focus the first control, such as a field of the
                // new content
                if (getScene() != null && isIn(old, getScene().getFocusOwner())) {
                    requestFocus();
                }
                getChildren().remove(old);
            }
            if (node != null) {
                getChildren().add(0, node);
                // Styled now, so changes that the skins make in a second CSS pass are already in the first frame and
                // don't start a transition, e.g., the outline and prompt of an outlined field on a new page. A skin
                // from -fx-skin is styled a pulse late. Only a skin from createDefaultSkin gets the second pass
                // immediately (Control.doProcessCSS).
                node.applyCss();
            }
            updateCoveredVisibility();
        });
        // The layout for the keyboard runs before the CSS pass. A value that is set in an event still needs a pulse.
        keyboard.addListener(obs -> {
            keyboardChanged = true;
            Platform.requestNextPulse();
        });
        // the overlap depends on the keyboard and on the position of the root in the scene
        keyboard.addListener(keyboardMoved);
        localToSceneTransformProperty().addListener(keyboardMoved);
        layoutBoundsProperty().addListener(keyboardMoved);
        preLayoutHooks.add(this::applyKeyboardOverlap);
        postLayoutHooks.add(this::runAfterLayoutActions);
        // The handler of Control would show the menu in a window, so this runs before it
        addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, this::onContextMenuRequested);
        // on the scene, since without a focus owner the key event targets the scene and never reaches the root
        sceneProperty().addListener((obs, previous, scene) -> {
            if (previous != null) {
                previous.removeEventFilter(KeyEvent.KEY_RELEASED, escape);
                previous.focusOwnerProperty().removeListener(focus);
                previous.removePreLayoutPulseListener(preLayoutHooks);
                previous.removePostLayoutPulseListener(postLayoutHooks);
                previous.heightProperty().removeListener(keyboardMoved);
                if (MobileTheme.getSystemKeyboardOwner() != null) {
                    MobileTheme.getSystemKeyboardOwner().removeListener(keyboardOwner);
                }
                keyboardFor = null;
            }
            hookedScene = scene;
            if (scene != null) {
                scene.addEventFilter(KeyEvent.KEY_RELEASED, escape);
                scene.focusOwnerProperty().addListener(focus);
                scene.addPreLayoutPulseListener(preLayoutHooks);
                scene.addPostLayoutPulseListener(postLayoutHooks);
                scene.heightProperty().addListener(keyboardMoved);
                if (MobileTheme.getSystemKeyboardOwner() != null) {
                    MobileTheme.getSystemKeyboardOwner().addListener(keyboardOwner);
                }
                // a node can join a scene after the pre-layout listeners of this pulse, e.g., a node that a skin
                // creates in the CSS pass or a node that was added during layout
                preLayoutHooks.run();
                // Without a focus owner JavaFX focuses the first control of the scene in the next pulse
                // (Scene.focusInitial). For a search field this would open the keyboard. On a native screen nothing has
                // the focus until a tap.
                if (scene.getFocusOwner() == null) {
                    requestFocus();
                }
            }
            keyboardOverlap.set(computeKeyboardOverlap());
        });
    }

    public MobileRoot(Node content) {
        this();
        setContent(content);
    }

    /**
     * Returns the closest root that contains the node, or the node if it is a root. Null if there is none.
     */
    public static MobileRoot of(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof MobileRoot root) {
                return root;
            }
        }
        return null;
    }

    /**
     * The content of the app. It fills the root and determines the min, pref, and max size of the root.
     */
    public final ObjectProperty<Node> contentProperty() {
        return content;
    }

    public final Node getContent() {
        return content.get();
    }

    /**
     * Sets the content of the app. If there was a previous content, all menus, popovers, sheets, dialogs, and
     * full-screen contents above it are closed. Snackbars and overlays from {@link #showOverlay} stay.
     * <p>
     * Similar to setting a new rootViewController in UIKit.
     */
    public final void setContent(Node content) {
        this.content.set(content);
    }

    /**
     * Shows a custom overlay above sheets and dialogs, but below menus and tooltips. The overlay gets the size of the
     * root and places the visible parts in layoutChildren. {@link #getKeyboardOverlap} tells how much the keyboard
     * covers.
     * <p>
     * If pickOnBounds is false, touches go through the areas where the overlay draws nothing. Navigating back does not
     * close the overlay.
     */
    public void showOverlay(Region overlay) {
        show(Layer.POPOVER, overlay);
    }

    public void hideOverlay(Region overlay) {
        hide(Layer.POPOVER, overlay);
    }

    /**
     * Shows an overlay above all other layers, for things that the system normally draws, such as the system bars in a
     * screenshot. The overlay gets the size of the root.
     * <p>
     * The overlay has to set pickOnBounds to false, because it would otherwise take every touch of the app. Parts that
     * should not take touches need to be mouse transparent. For example, in {@link SystemBarsPreview} only the keys of
     * 3-button navigation take touches.
     * <p>
     * The overlay does not change {@link #overlayShowingProperty()}, and it does not react to back or to the keyboard.
     *
     * @throws IllegalArgumentException if pickOnBounds is true
     */
    public void showSystemOverlay(Region overlay) {
        if (overlay.isPickOnBounds()) {
            throw new IllegalArgumentException("a system overlay with pickOnBounds true would take every touch of the app");
        }
        layers.get(Layer.SYSTEM_OVERLAY).show(overlay);
    }

    public void hideSystemOverlay(Region overlay) {
        hide(Layer.SYSTEM_OVERLAY, overlay);
    }

    /**
     * Shows a {@link SystemBarsPreview} in cases where a screenshot does not contain the system bars:
     * <ul>
     * <li>Desktop: both bars, for a preview of the safe area of a phone (-Dmobilefx.safeArea)</li>
     * <li>iPhone with the Android theme: the navigation bar of Android with 3 buttons. The buttons take up a band of
     * the system safe area.</li>
     * <li>Android: nothing, because the phone draws the bars</li>
     * </ul>
     *
     * @return the preview. The app should set onBack to the back action of the app and can change the navigationMode.
     */
    public SystemBarsPreview showSystemBarsPreview() {
        return showSystemBarsPreview(MobileOs.current());
    }

    /**
     * Same as {@link #showSystemBarsPreview()} for the given system, e.g., to test an iPhone on the desktop.
     * {@link #hideSystemOverlay} restores the safe area.
     */
    public SystemBarsPreview showSystemBarsPreview(MobileOs system) {
        var bars = new SystemBarsPreview();
        bars.setUpFor(system);
        showSystemOverlay(bars);
        return bars;
    }

    /**
     * Shows content that covers the whole root, such as a separate {@link Shell} with other tabs. The content has to
     * draw a background.
     * <p>
     * The content slides up from the bottom on iOS. On Android it moves up a little while it fades in. Sheets,
     * popovers, and menus that are already open get closed, the same as on a navigation. Overlays that are shown from
     * the content appear above it.
     * <p>
     * Navigating back first goes back in the shell of the content, and then hides the content.
     * <p>
     * Similar to fullScreenCover in SwiftUI and to a full-screen Dialog in Compose.
     */
    public void showFullScreen(Region content) {
        FullScreenCover.show(this, content);
    }

    public void hideFullScreen(Region content) {
        for (Node node : layers.get(Layer.FULL_SCREEN).copyChildren()) {
            if (node instanceof FullScreenCover cover && cover.getContent() == content) {
                cover.hide();
            }
        }
    }

    /**
     * Whether any full-screen content is open. The value turns false as soon as the content starts to hide. A page in a
     * sheet ({@link #showSheet}) does not count.
     */
    public boolean isFullScreenShowing() {
        return layers.get(Layer.FULL_SCREEN).getNodes().stream()
                .anyMatch(node -> node instanceof FullScreenCover cover && !(cover instanceof PageSheet) && cover.isShowing());
    }

    /**
     * Shows a page in a sheet with a close button, for example the settings of an app. The form depends on the size of
     * the root:
     * <ul>
     * <li>At least 600 px wide: a card in the middle</li>
     * <li>Narrower than 600 px: a sheet up to the status bar on iOS, and a full-screen dialog on Android</li>
     * <li>Lower than 480 px: the page covers the whole root, regardless of the width</li>
     * </ul>
     * The form changes together with the size, and the page keeps its state.
     * <p>
     * The page is shown in a separate {@link Shell}, so it can push other pages and show dialogs and sheets. The close
     * button is the navigation of the top app bar, unless the page already has one. Navigating back first goes back in
     * the shell, and then closes the sheet.
     * <p>
     * Similar to a sheet with a NavigationStack in SwiftUI.
     */
    public void showSheet(Page page) {
        showSheet(page, null);
    }

    /**
     * Shows a page in a sheet, see {@link #showSheet(Page)}. If the page is already open in a sheet, the sheet stays
     * open and only onHidden is replaced.
     *
     * @param onHidden called once the sheet is gone, after the exit animation. Null for none
     */
    public void showSheet(Page page, Runnable onHidden) {
        PageSheet.show(this, page, onHidden);
    }

    /**
     * Closes the sheet that shows the page, see {@link #showSheet(Page)}. Nothing happens if the page is not in a sheet.
     */
    public void hideSheet(Page page) {
        for (Node node : layers.get(Layer.FULL_SCREEN).copyChildren()) {
            if (node instanceof PageSheet sheet && sheet.getPage() == page) {
                sheet.hide();
            }
        }
    }

    /**
     * Whether anything covers the content, i.e., full-screen content, a sheet, a dialog, a popover, a menu, or a custom
     * overlay. The value stays true until the exit animation has ended. Snackbars and tooltips do not count.
     * <p>
     * Apps with a native view that is drawn above the scene, such as a camera preview, should hide or pause the view
     * while this is true. This does not happen automatically.
     */
    public final ReadOnlyBooleanProperty overlayShowingProperty() {
        return overlayShowing.getReadOnlyProperty();
    }

    public final boolean isOverlayShowing() {
        return overlayShowing.get();
    }

    /**
     * Closes the overlay that was shown last. This can be a tooltip, menu, popover, sheet, search view, or dialog.
     * If there is no overlay, it goes back in the shell of the topmost full-screen content. The full-screen content is
     * hidden if the shell has nothing left to go back to, or if there is no shell.
     * <p>
     * There are a few special cases:
     * <ul>
     * <li>A dialog is canceled, but it may stay open</li>
     * <li>With the motion schemes of Compose, a sheet at the largest of several detents moves to the next
     * smaller one instead</li>
     * <li>On Android, a selection in the focused text is cleared first</li>
     * <li>Snackbars stay open</li>
     * </ul>
     *
     * @return false if there was nothing to close
     */
    public boolean back() {
        if (getScene() != null && TextTouch.endSelectionOnBack(getScene().getFocusOwner())) {
            return true;
        }
        Node last = null;
        for (Layer layer : BACK_ORDER) {
            var children = layers.get(layer).getNodes();
            for (int i = children.size() - 1; i >= 0; i--) {
                var overlay = children.get(i);
                // a dialog takes the back also while it closes or when it is not cancelable
                boolean takesBack = overlay instanceof SceneDialog || overlay instanceof BackClosable closable && closable.isShowing();
                if (takesBack && (last == null || LayerRegion.getShowOrder(overlay) > LayerRegion.getShowOrder(last))) {
                    last = overlay;
                }
            }
        }
        if (last instanceof SceneDialog dialog) {
            dialog.back();
        } else if (last instanceof ModalSheet sheet) {
            sheet.back();
        } else if (last instanceof SideSheet sideSheet) {
            sideSheet.dismiss();
        } else if (last instanceof Popover popover) {
            popover.dismiss();
        } else if (last instanceof BackClosable overlay) {
            overlay.hide();
        }
        return last != null || goBackInFullScreen();
    }

    // Goes back in the shell of the topmost cover. This does not use Shell.back, because that would call back() here.
    private boolean goBackInFullScreen() {
        var covers = layers.get(Layer.FULL_SCREEN).getNodes();
        for (int i = covers.size() - 1; i >= 0; i--) {
            if (covers.get(i) instanceof FullScreenCover cover && cover.isShowing()) {
                if (!(cover.lookup(".shell") instanceof Shell shell && shell.backInShell())) {
                    cover.hide();
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Updates everything that has to stay clear of the software keyboard: the overlays, the shells, and the ScrollPane
     * around a focused field in the content. The change is animated in step with the keyboard of the system:
     * <ul>
     * <li>Android: with the duration and the curve</li>
     * <li>iOS: with the keyboard spring of UIKit, because the duration and the curve of the notification do not
     * describe it</li>
     * </ul>
     *
     * @param overlap [px] how far the keyboard covers the scene from the bottom edge, 0 when it hides
     */
    public void setKeyboardOverlap(double overlap, Duration duration, Interpolator curve) {
        if (keyboardUp && overlap <= 0) {
            clearFocusOnKeyboardHide();
        }
        keyboardUp = overlap > 0;
        if (keyboardMotion != null) {
            keyboardMotion.stop();
            keyboardMotion = null;
        }
        if (!Motion.isAnimated(this) || duration.lessThanOrEqualTo(Duration.ZERO)) {
            keyboard.set(overlap);
            return;
        }
        keyboardMotion = KeyboardPadding.animate(keyboard, overlap, duration, curve);
        keyboardMotion.setOnFinished(e -> keyboardMotion = null);
    }

    // InputTraits.setClearFocusOnKeyboardHide moves the focus from the field to the root. This only applies to the field that
    // the keyboard was open for, and not to a field that was focused while the keyboard went down.
    private void clearFocusOnKeyboardHide() {
        var scene = getScene();
        var focused = scene == null ? null : scene.getFocusOwner();
        for (Node at = focused; keyboardFor != null && at != null; at = at.getParent()) {
            if (at == keyboardFor) {
                if (KeyboardPadding.takesText(focused) && InputTraits.blursOnKeyboardHide(keyboardFor)) {
                    scene.getRoot().requestFocus();
                }
                return;
            }
        }
    }

    /**
     * [scene px] How far the keyboard covers this root. The value follows the keyboard animation and also changes if
     * the root moves. It includes the area of the home indicator or navigation bar.
     * <p>
     * This is not the height of the keyboard. For example, the floating keyboard of an iPad has an overlap of 0.
     */
    public final ReadOnlyDoubleProperty keyboardOverlapProperty() {
        return keyboardOverlap.getReadOnlyProperty();
    }

    public final double getKeyboardOverlap() {
        return keyboardOverlap.get();
    }

    // the value from setKeyboardOverlap including the animation, which is the overlap of the scene and not of the root
    double getHostKeyboardOverlap() {
        return keyboard.get();
    }

    // the keyboard first covers the part of the scene below the root, such as a safe area that the app pads the scene
    // by
    private double computeKeyboardOverlap() {
        double overlap = keyboard.get();
        var scene = getScene();
        if (overlap <= 0 || scene == null) {
            return overlap;
        }
        double below = scene.getHeight() - getLocalToSceneTransform().transform(getLayoutBounds()).getMaxY();
        return Math.max(0, overlap - below);
    }

    // Value of -mobile-tooltips. If true, which is the default, a long press shows the tooltips below this root, see
    // TooltipPress.
    boolean isTooltipsEnabled() {
        return tooltips.get();
    }

    // value of -mobile-motion, for an overlay that is a different control on each platform (ActionSheet)
    Motion.Style getMotion() {
        return motion.get();
    }

    /**
     * Adds a hook that runs in every pulse of the scene before the CSS pass, and once when the root is added to a
     * scene. Hooks run on the FX thread in the order they were added. A hook may add or remove hooks.
     */
    void addPreLayoutHook(Runnable hook) {
        preLayoutHooks.add(hook);
    }

    void removePreLayoutHook(Runnable hook) {
        preLayoutHooks.remove(hook);
    }

    // Whether the hooks have already run for the scene. A node gets the scene before the root above it does. The root
    // runs the hooks right after, so a hook that was added in between would run twice.
    boolean hasRunHooksFor(Scene scene) {
        return hookedScene == scene;
    }

    /**
     * Adds a hook that runs in every pulse of the scene after the layout pass, when all sizes and positions are final
     */
    void addPostLayoutHook(Runnable hook) {
        postLayoutHooks.add(hook);
    }

    void removePostLayoutHook(Runnable hook) {
        postLayoutHooks.remove(hook);
    }

    // Runs the action once after the next layout pass, when all sizes and positions are final. For example, Gestures
    // clears :canceled this way after the CSS pass has seen it.
    void runAfterNextLayout(Runnable action) {
        afterLayout.add(action);
        Platform.requestNextPulse();
    }

    private void runAfterLayoutActions() {
        try {
            // by index, so an action that is added by another action still runs in the same pass
            for (int i = 0; i < afterLayout.size(); i++) {
                afterLayout.get(i).run();
            }
        } finally {
            afterLayout.clear();
        }
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    void show(Layer layer, Node overlay) {
        layers.get(layer).show(overlay);
        // Styled as it joins, as in setContent. A keyboard frame in the same event would otherwise lay it out before
        // the CSS pass.
        overlay.applyCss();
    }

    void hide(Layer layer, Node overlay) {
        layers.get(layer).getNodes().remove(overlay);
    }

    LayerRegion getLayer(Layer layer) {
        return layers.get(layer);
    }

    // Adds a node right above the content or the layer that contains the given node, such as the outer hole for the
    // hole of a native view. The node places itself.
    void addOuterHole(Node outerHole, Node over) {
        outerHole.setManaged(false);
        outerHole.setMouseTransparent(true);
        Node top = over;
        while (top.getParent() != this) {
            top = top.getParent();
        }
        outerHoles.add(outerHole);
        getChildren().add(getChildren().indexOf(top) + 1, outerHole);
    }

    void removeOuterHole(Node outerHole) {
        outerHoles.remove(outerHole);
        getChildren().remove(outerHole);
    }

    // Shared by all text controls and created on first use, because only one selection or caret shows at a time
    SelectionHandles.Panes getTextHandles() {
        if (textHandles == null) {
            textHandles = new SelectionHandles.Panes(layers.get(Layer.TEXT_HANDLE));
        }
        return textHandles;
    }

    Magnifier.Lens getMagnifier() {
        if (magnifier == null) {
            magnifier = new Magnifier.Lens(layers.get(Layer.MAGNIFIER));
        }
        return magnifier;
    }

    // Runs the action after the next layout pass of the root, or of the scene if there is no root. Without a scene it
    // runs immediately.
    static void runAfterNextLayout(Node node, Runnable action) {
        var root = of(node);
        var scene = node.getScene();
        if (root != null) {
            root.runAfterNextLayout(action);
        } else if (scene != null) {
            scene.addPostLayoutPulseListener(new Runnable() {
                @Override
                public void run() {
                    scene.removePostLayoutPulseListener(this);
                    action.run();
                }
            });
            Platform.requestNextPulse();
        } else {
            action.run();
        }
    }

    // The layer of the root that contains the node. Null for a detached node, and the overlay then shows nothing. A
    // node in a scene without a root throws, because that is a mistake in the app and there is no window to fall back
    // on.
    static LayerRegion findLayer(Layer layer, Node from) {
        if (isDetached(from)) {
            return null;
        }
        var root = of(from);
        if (root == null) {
            throw new IllegalStateException("No MobileRoot above " + from + " to show the overlay on."
                    + " Make one the root of the scene, e.g. new Scene(new MobileRoot(shell))");
        }
        return root.layers.get(layer);
    }

    // Whether the node has no scene and no root, such as a page that has left the shell. Overlays from such a node show
    // nothing, the same as in Compose (a scope that is gone) and in UIKit (a view that is not in a window).
    static boolean isDetached(Node node) {
        return node.getScene() == null && of(node) == null;
    }

    // Gives the overlay the color scheme and the accent of the node it is shown from, as for a presented controller in
    // UIKit and a popup in Compose. The scheme comes from the closest container with dark-scheme or light-scheme.
    // Without such a container the overlay uses the scheme of the scene. A class from an earlier show is removed, but a
    // class that the app has set on the overlay stays.
    static void inheritStyle(Node overlay, Node anchor) {
        copyStylesheets(overlay, anchor);
        if (overlay instanceof Parent part) {
            MobileTheme.inheritAccent(part, anchor);
        }
        String scheme = null;
        for (Node node = anchor; node != null && scheme == null; node = node.getParent()) {
            var classes = node.getStyleClass();
            scheme = classes.contains(Styles.DARK_SCHEME) ? Styles.DARK_SCHEME
                    : classes.contains(Styles.LIGHT_SCHEME) ? Styles.LIGHT_SCHEME : null;
        }
        var taken = overlay.getProperties().get(SCHEME);
        if (Objects.equals(taken, scheme)) {
            return;
        }
        var classes = overlay.getStyleClass();
        classes.remove(taken);
        overlay.getProperties().remove(SCHEME);
        if (scheme != null && !classes.contains(Styles.DARK_SCHEME) && !classes.contains(Styles.LIGHT_SCHEME)) {
            classes.add(scheme);
            overlay.getProperties().put(SCHEME, scheme);
        }
    }

    // Copies the stylesheets of the anchor and its parents below the root to the overlay, as a Popup uses the
    // stylesheets of the owner scene. The copies come first, with the outermost at the start. They replace the copies
    // of an earlier show, and the other stylesheets of the overlay stay. The accent sheets are left to inheritAccent.
    private static void copyStylesheets(Node overlay, Node anchor) {
        if (!(overlay instanceof Parent parent)) {
            return;
        }
        var stylesheets = parent.getStylesheets();
        var taken = overlay.getProperties().get(STYLESHEETS) instanceof List<?> list ? list : List.of();
        var above = new LinkedHashSet<String>();
        for (Node node = anchor; node != null && !(node instanceof MobileRoot); node = node.getParent()) {
            if (node instanceof Parent styled) {
                var own = new ArrayList<>(styled.getStylesheets().reversed());
                own.remove(MobileTheme.getAccentStylesheet(styled));
                above.addAll(own);
            }
        }
        var sheets = new ArrayList<>(above.reversed());
        sheets.removeIf(sheet -> stylesheets.contains(sheet) && !taken.contains(sheet));
        if (sheets.equals(taken)) {
            return;
        }
        taken.forEach(stylesheets::remove);
        stylesheets.addAll(0, sheets);
        overlay.getProperties().put(STYLESHEETS, List.copyOf(sheets));
    }

    // the overlays of all layers from bottom to top
    List<Node> getOverlays() {
        var overlays = new ArrayList<Node>();
        for (Layer layer : OVERLAYS) {
            overlays.addAll(layers.get(layer).getNodes());
        }
        return overlays;
    }

    // If the focus leaves with an overlay, JavaFX focuses the first control of the scene, and the page then scrolls to
    // that control. To avoid this, the root takes the focus first, and then the node that had the focus before the
    // show. On iOS the keyboard opens again if it was open for that node. On Android it stays closed, because
    // Android 13 keeps the keyboard down after a sheet until a tap on the field.
    static void returnFocus(LayerRegion host, Node before, Motion.Style style) {
        var scene = host.getScene();
        var caret = before == null ? null : before.getProperties().remove(MobileRoot.class);
        boolean keyboard = before != null && before.getProperties().remove(KEYBOARD_BEFORE) != null;
        if (scene != null && (scene.getFocusOwner() == null || scene.getFocusOwner().getScene() != scene)) {
            of(host).requestFocus();
            if (before != null && before.getScene() == scene) {
                if (style.isIos() && keyboard) {
                    MobileTheme.showKeyboard(before);
                } else {
                    before.requestFocus();
                }
                if (before instanceof TextField field && caret instanceof Integer position && scene.getFocusOwner() == field) {
                    field.positionCaret(position);
                }
            }
        }
    }

    // Returns the focus owner of the scene for returnFocus. Also stores the caret of a text field, and whether the
    // keyboard was open for the node. A text field loses the caret position together with the focus, and it selects all
    // text if the focus comes back in any other way than by a touch (TextFieldBehavior).
    static Node rememberFocusOwner(LayerRegion host) {
        var owner = host.getScene() == null ? null : host.getScene().getFocusOwner();
        if (owner instanceof TextField field) {
            field.getProperties().put(MobileRoot.class, field.getCaretPosition());
        }
        if (owner != null && MobileTheme.hasKeyboard(owner)) {
            owner.getProperties().put(KEYBOARD_BEFORE, true);
        } else if (owner != null) {
            owner.getProperties().remove(KEYBOARD_BEFORE);
        }
        return owner;
    }

    private static boolean isIn(Node parent, Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    // a navigation closes the sheets, popovers, and menus of the previous page, but a dialog stays
    void closeForNavigation() {
        for (Layer layer : NAVIGATION_ORDER) {
            for (Node overlay : layers.get(layer).copyChildren()) {
                if (overlay instanceof BackClosable closing) {
                    closing.hide();
                }
            }
        }
    }

    // new content closes all overlays of the old content, including dialogs that are not cancelable
    private void closeForContent() {
        closeForNavigation();
        for (Node overlay : layers.get(Layer.DIALOG).copyChildren()) {
            if (overlay instanceof SceneDialog dialog) {
                dialog.closeForContent();
            }
        }
        for (Node overlay : layers.get(Layer.FULL_SCREEN).copyChildren()) {
            if (overlay instanceof FullScreenCover cover) {
                cover.hide();
            }
        }
    }

    // Content and covers are not drawn while a cover above them is fully shown. They become visible again as soon as
    // that cover starts to hide.
    void updateCoveredVisibility() {
        boolean covered = false;
        var covers = layers.get(Layer.FULL_SCREEN).getNodes();
        for (int i = covers.size() - 1; i >= 0; i--) {
            covers.get(i).setVisible(!covered);
            covered |= covers.get(i) instanceof FullScreenCover cover && cover.isFullyShown();
        }
        var hidden = covered ? getContent() : null;
        if (hiddenContent != hidden) {
            if (hiddenContent != null) {
                hiddenContent.setVisible(true);
            }
            hiddenContent = hidden;
            if (hidden != null) {
                hidden.setVisible(false);
            }
        }
    }

    // Whether an open cover is above the node. For example, the shell of the content then leaves the snackbars to the
    // shell of the cover.
    boolean isCovered(Node node) {
        var covers = layers.get(Layer.FULL_SCREEN).getNodes();
        for (int i = covers.size() - 1; i >= 0; i--) {
            var cover = covers.get(i);
            for (Node parent = node; parent != null; parent = parent.getParent()) {
                if (parent == cover) {
                    return false;
                }
            }
            if (cover instanceof FullScreenCover shown && shown.isShowing()) {
                return true;
            }
        }
        return false;
    }

    // the keyboard overlap of the shell has changed, handled in the next pre-layout
    void addKeyboardShell(Shell shell) {
        if (!keyboardShells.contains(shell)) {
            keyboardShells.add(shell);
        }
    }

    // Applies a keyboard frame after the animations of the pulse. It updates the paddings of the overlays, shells, and
    // lifts, runs a layout, and then sets the scroll positions. This has to run before the CSS pass, because
    // StickyHeader and :scrolled of the TopAppBar depend on the scroll positions.
    private void applyKeyboardOverlap() {
        if (!keyboardChanged && keyboardShells.isEmpty() && !liftChanged) {
            return;
        }
        boolean overlays = keyboardChanged && padOverlaysForKeyboard();
        var shells = new ArrayList<Shell>();
        for (Shell shell : keyboardShells) {
            // A shell that moved to another root was laid out by that root. A shell that needs a layout for another
            // reason measures after that layout.
            if (of(shell) == this && shell.padPages(!shell.isNeedsLayout())) {
                shells.add(shell);
            }
        }
        var lifts = keyboardChanged || liftChanged ? padScroll() : List.<KeyboardPadding>of();
        keyboardChanged = false;
        liftChanged = false;
        keyboardShells.clear();
        if (!overlays && shells.isEmpty() && lifts.isEmpty()) {
            return;
        }
        layout();
        lifts.forEach(KeyboardPadding::restoreScrollAndRevealFocus);
        shells.forEach(Shell::revealPageField);
        if (overlays) {
            revealFocusOwner();
        }
    }

    // Pads the ScrollPane around the focused field of the content up to the keyboard. If the focus moves to another
    // ScrollPane, the previous one loses the padding in the same frame. If the field loses the focus while the keyboard
    // hides, the padding follows the keyboard down. Returns the lifts that have changed, so they can reveal the field
    // after the layout.
    private List<KeyboardPadding> padScroll() {
        double height = keyboard.get();
        var focused = getScene() == null ? null : getScene().getFocusOwner();
        var scroll = height <= 0 ? null
                : KeyboardPadding.takesText(focused) ? findScrollPane(focused)
                : lift == null ? null : lift.getScrollPane();
        var lifts = new ArrayList<KeyboardPadding>(2);
        if (lift != null && lift.getScrollPane() != scroll) {
            // a ScrollPane that has left the root also loses the padding, but is not part of this layout
            if (lift.pad(0) && of(lift.getScrollPane()) == this) {
                lifts.add(lift);
            }
            lift = null;
        }
        if (scroll != null) {
            if (lift == null) {
                lift = new KeyboardPadding(scroll);
            }
            if (lift.pad(height)) {
                lifts.add(lift);
            }
        }
        return lifts;
    }

    // Returns the ScrollPane closest to a field in the content or in a full-screen cover. Null for a field in an
    // overlay, on a page of a shell (the shell pads those), or in a nested root that handles the keyboard. The search
    // starts at the parent of the field, so it does not find the ScrollPane inside a text control.
    private ScrollPane findScrollPane(Node field) {
        ScrollPane scroll = null;
        Node child = field;
        for (Node node = field.getParent(); node != this; child = node, node = node.getParent()) {
            if (node == null || node instanceof MobileRoot root && root.getKeyboardOverlap() > 0
                    || node instanceof Shell shell && shell.findPageView(field) != null) {
                return null;
            }
            if (scroll == null && node instanceof ScrollPane pane) {
                scroll = pane;
            }
        }
        return child == getContent() || child == layers.get(Layer.FULL_SCREEN) ? scroll : null;
    }

    // Updates the overlays for the keyboard. A sheet stays a gap above it, the body of a side sheet ends above it, and
    // a snackbar pads for it, even if the shell has no layout. Any other overlay places itself in a layout. The size of
    // the layer does not change, so the layout has to be requested. Returns false if there are no overlays.
    private boolean padOverlaysForKeyboard() {
        double height = getKeyboardOverlap();
        var overlays = getOverlays();
        for (Node overlay : overlays) {
            if (overlay instanceof ModalSheet sheet) {
                sheet.setKeyboardOverlap(height);
            } else if (overlay instanceof SideSheet side) {
                side.setKeyboardOverlap(height);
            } else if (overlay instanceof Snackbar snackbar) {
                snackbar.pad();
                snackbar.requestLayout();
            } else if (overlay instanceof Parent parent) {
                parent.requestLayout();
            }
        }
        return !overlays.isEmpty();
    }

    // only for the focused field of an overlay, the content is handled in padScroll
    private void revealFocusOwner() {
        for (Layer overlays : OVERLAYS) {
            var layer = layers.get(overlays);
            if (!layer.getNodes().isEmpty()) {
                KeyboardPadding.revealFocusOwner(layer);
            }
        }
    }

    // Scrolls to the next field while the keyboard is open. If the field is in a different ScrollPane, the lift moves
    // to it in the pre-layout.
    private void onFocusOwner() {
        if (keyboard.get() > 0) {
            revealFocusOwner();
            var focused = getScene().getFocusOwner();
            if (KeyboardPadding.takesText(focused) && findScrollPane(focused) != (lift == null ? null : lift.getScrollPane())) {
                liftChanged = true;
                Platform.requestNextPulse();
            } else if (lift != null) {
                KeyboardPadding.revealFocusOwner(lift.getScrollPane());
            }
        }
    }

    // Shows the ContextMenu of the innermost control as a menu in the scene, at the position of the request. Text
    // fields use the request for the edit menu (TextTouch).
    private void onContextMenuRequested(ContextMenuEvent event) {
        var control = findContextMenuOwner(event.getTarget() instanceof Node target ? target : null);
        if (control != null) {
            // the menu is already open if the long press was also reported by the glass
            if (!contextMenuPress.hasOpenedMenu()) {
                SceneMenu.show(control.getContextMenu(), control, event.getSceneX(), event.getSceneY());
            }
            event.consume();
        }
    }

    // the innermost control with a ContextMenu that contains the node, null inside a text control
    Control findContextMenuOwner(Node from) {
        for (Node node = from; node != null && node != this; node = node.getParent()) {
            if (node instanceof TextInputControl) {
                return null;
            }
            if (node instanceof Control control && control.getContextMenu() != null) {
                return control;
            }
        }
        return null;
    }

    private void onKeyReleased(KeyEvent event) {
        // ignores events that an earlier filter has consumed
        if (!event.isConsumed() && event.getCode() == KeyCode.ESCAPE && (TooltipPress.hideRich(getScene()) || back())) {
            event.consume();
        }
    }

    @Override
    protected void layoutChildren() {
        double x = snappedLeftInset();
        double y = snappedTopInset();
        double width = getWidth() - x - snappedRightInset();
        double height = getHeight() - y - snappedBottomInset();
        for (Node child : getChildren()) {
            if (!outerHoles.contains(child)) {
                child.resizeRelocate(x, y, width, height);
            }
        }
    }

    // whether the parent resizes the child to all of the space inside the insets, as the root, the full-screen layer,
    // and a StackPane do
    static boolean fills(Region parent, Node child) {
        return parent instanceof MobileRoot || parent instanceof LayerRegion layer && layer.fills
                || parent instanceof StackPane && StackPane.getMargin(child) == null
                && child.maxWidth(-1) == Double.MAX_VALUE && child.maxHeight(-1) == Double.MAX_VALUE;
    }

    // A screen reader only sees the topmost full-screen content, sheet, dialog, popover, or menu, and everything above
    // it. The page below is left out, as for a modal view in UIKit and Compose.
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.CHILDREN) {
            var system = layers.get(Layer.SYSTEM_OVERLAY);
            var children = getChildrenUnmodifiable().filtered(child -> child != system && !outerHoles.contains(child));
            for (int i = children.size() - 1; i >= 0; i--) {
                if (children.get(i) instanceof LayerRegion layer) {
                    var overlays = layer.getNodes();
                    for (int j = overlays.size() - 1; j >= 0; j--) {
                        if (isModal(overlays.get(j))) {
                            var shown = FXCollections.observableArrayList(overlays.subList(j, overlays.size()));
                            shown.addAll(children.subList(i + 1, children.size()));
                            return shown;
                        }
                    }
                }
            }
            return children;
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    // Describes a sheet, dialog, menu, or page to a screen reader as a pane with a title, like paneTitle in Compose.
    // TalkBack reads the title as the pane appears. AccessibleTree in mobilefx-host uses the role description. Null for
    // any other attribute.
    static Object queryPaneAttribute(AccessibleAttribute attribute, String title) {
        return switch (attribute) {
            case ROLE_DESCRIPTION -> "pane";
            case TEXT -> title;
            default -> null;
        };
    }

    private static boolean isModal(Node overlay) {
        return overlay instanceof SceneDialog || overlay instanceof FullScreenCover cover && cover.isShowing()
                || (overlay instanceof ModalSheet || overlay instanceof SideSheet
                || overlay instanceof Popover || overlay instanceof SceneMenu || overlay instanceof PhotoViewer) && ((BackClosable) overlay).isShowing()
                || overlay instanceof SearchView search && search.isModal();
    }

    @Override
    public Orientation getContentBias() {
        return getContent() == null ? null : getContent().getContentBias();
    }

    @Override
    protected double computeMinWidth(double height) {
        return snappedLeftInset() + snappedRightInset() + (getContent() == null ? 0 : getContent().minWidth(height));
    }

    @Override
    protected double computeMinHeight(double width) {
        return snappedTopInset() + snappedBottomInset() + (getContent() == null ? 0 : getContent().minHeight(width));
    }

    @Override
    protected double computePrefWidth(double height) {
        return snappedLeftInset() + snappedRightInset() + (getContent() == null ? 0 : getContent().prefWidth(height));
    }

    @Override
    protected double computePrefHeight(double width) {
        return snappedTopInset() + snappedBottomInset() + (getContent() == null ? 0 : getContent().prefHeight(width));
    }

    @Override
    protected double computeMaxWidth(double height) {
        return getContent() == null ? Double.MAX_VALUE
                : snappedLeftInset() + snappedRightInset() + getContent().maxWidth(height);
    }

    @Override
    protected double computeMaxHeight(double width) {
        return getContent() == null ? Double.MAX_VALUE
                : snappedTopInset() + snappedBottomInset() + getContent().maxHeight(width);
    }

    // Each overlay gets the size of the layer minus the padding, and places the visible parts itself. An empty layer
    // has nothing to lay out, style, or pick.
    static final class LayerRegion extends Region {

        /**
         * @param fills true to resize each overlay to the size of the layer. False for nodes that have a separate size
         *              and position, such as a text handle, or that use the pref size if they are managed, such as the
         *              lens of the magnifier.
         */
        LayerRegion(boolean fills) {
            this.fills = fills;
            setManaged(false);
            setPickOnBounds(false);
        }

        ObservableList<Node> getNodes() {
            return getChildren();
        }

        // a copy for iterating while the overlays close
        List<Node> copyChildren() {
            return List.copyOf(getChildren());
        }

        // adds the overlay on top of the other overlays of the layer and marks it as the last one shown, see back
        void show(Node overlay) {
            if (!getChildren().contains(overlay)) {
                getChildren().add(overlay);
            }
            overlay.getProperties().put(LayerRegion.class, ++shows);
        }

        // the number of the last show of the overlay, 0 if it was never shown
        static long getShowOrder(Node overlay) {
            return overlay.getProperties().get(LayerRegion.class) instanceof Long count ? count : 0;
        }

        @Override
        protected void layoutChildren() {
            if (!fills) {
                super.layoutChildren();
                return;
            }
            double x = snappedLeftInset();
            double y = snappedTopInset();
            double width = getWidth() - x - snappedRightInset();
            double height = getHeight() - y - snappedBottomInset();
            for (Node child : getChildren()) {
                child.resizeRelocate(x, y, width, height);
            }
        }

        private final boolean fills;

        // counts the shows of all roots, on the FX thread
        private static long shows;

    }

    // A single listener on the scene for many hooks, because the scene copies the listener list on every change. A hook
    // that is removed during a run is set to null and dropped afterward. A hook that is added during a run starts with
    // the next pulse.
    private static final class Hooks implements Runnable {

        void add(Runnable hook) {
            hooks.add(Objects.requireNonNull(hook));
        }

        void remove(Runnable hook) {
            int index = hooks.indexOf(hook);
            if (index < 0) {
                return;
            }
            if (running > 0) {
                hooks.set(index, null);
                cleared = true;
            } else {
                hooks.remove(index);
            }
        }

        @Override
        public void run() {
            running++;
            try {
                for (int i = 0, count = hooks.size(); i < count; i++) {
                    var hook = hooks.get(i);
                    if (hook != null) {
                        hook.run();
                    }
                }
            } finally {
                if (--running == 0 && cleared) {
                    hooks.removeIf(Objects::isNull);
                    cleared = false;
                }
            }
        }

        private final List<Runnable> hooks = new ArrayList<>();
        private int running;
        private boolean cleared;

    }

    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");
    private final Map<Layer, LayerRegion> layers = new EnumMap<>(Layer.class);
    private final List<Node> outerHoles = new ArrayList<>();
    private SelectionHandles.Panes textHandles;
    private Magnifier.Lens magnifier;
    private final DoubleProperty keyboard = new SimpleDoubleProperty();
    private final ReadOnlyDoubleWrapper keyboardOverlap = new ReadOnlyDoubleWrapper(this, "keyboardOverlap");
    // the updates always read these properties, because an InvalidationListener only fires again after a read
    private final InvalidationListener keyboardMoved = obs -> keyboardOverlap.set(computeKeyboardOverlap());
    private final ReadOnlyBooleanWrapper overlayShowing = new ReadOnlyBooleanWrapper(this, "overlayShowing");
    private final ContextMenuPress contextMenuPress = ContextMenuPress.install(this);
    private final EventHandler<KeyEvent> escape = this::onKeyReleased;
    private final ChangeListener<Node> focus = (obs, old, owner) -> onFocusOwner();
    private final Hooks preLayoutHooks = new Hooks();
    private final Hooks postLayoutHooks = new Hooks();
    private final List<Runnable> afterLayout = new ArrayList<>();
    private Scene hookedScene;
    private Animation keyboardMotion;
    private boolean keyboardUp;
    // the last node that the system keyboard was open for, see clearFocusOnKeyboardHide
    private Node keyboardFor;
    private final ChangeListener<Node> keyboardOwner = (obs, old, owner) -> {
        if (owner != null) {
            keyboardFor = owner;
        }
    };
    // whether the keyboard has changed since the last pre-layout, see applyKeyboardOverlap
    private boolean keyboardChanged;
    private final List<Shell> keyboardShells = new ArrayList<>();
    // the ScrollPane of the content that the keyboard pads, see padScroll
    private KeyboardPadding lift;
    private boolean liftChanged;
    // the content while a full-screen cover hides it, see updateCoveredVisibility
    private Node hiddenContent;
    private final StyleableBooleanProperty tooltips = new SimpleStyleableBooleanProperty(TOOLTIPS, this, "tooltips", true);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);

    private static final CssMetaData<MobileRoot, Boolean> TOOLTIPS = Css.createBoolean("-mobile-tooltips", true,
            root -> root.tooltips);
    private static final CssMetaData<MobileRoot, Motion.Style> MOTION = Motion.createStyleMetaData(root -> root.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            TOOLTIPS, MOTION);

    private static final Object KEYBOARD_BEFORE = new Object(); // in the properties of the node from rememberFocusOwner
    private static final Object SCHEME = new Object(); // in the properties of an overlay, the class inheritStyle gave it
    private static final Object STYLESHEETS = new Object(); // in the properties of an overlay, the ones copyStylesheets gave it
    // From top to bottom. Snackbars are left out, because the back action on Android does not close them either.
    private static final Layer[] BACK_ORDER = {Layer.TOOLTIP, Layer.MENU, Layer.POPOVER, Layer.DIALOG, Layer.SHEET};
    private static final Layer[] NAVIGATION_ORDER = {Layer.MENU, Layer.POPOVER, Layer.SHEET};
    // the layers of what covers the app, for overlayShowing
    private static final Layer[] COVERING = {Layer.FULL_SCREEN, Layer.SHEET, Layer.DIALOG, Layer.POPOVER, Layer.MENU};
    // the layers of what an app shows, reached by the keyboard and a finished transition
    static final Layer[] OVERLAYS = {Layer.SHEET, Layer.DIALOG, Layer.POPOVER, Layer.SNACKBAR, Layer.MENU, Layer.TOOLTIP};

}
