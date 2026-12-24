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
 * Root of the scene. It holds the app as its content, usually a {@link Shell}. Above the content it has one layer
 * each for full-screen content ({@link #showFullScreen}) and pages in a sheet ({@link #showSheet}), sheets, dialogs,
 * popovers, snackbars, menus, and tooltips, in that order. A layer is unmanaged and so a layout root of its own. An
 * overlay that shows, moves, or resizes never lays out the content, and the content never lays out an overlay. An
 * empty layer has no background and is not picked, so a touch goes through to the content. A control finds its root
 * with {@link #of}. A sheet, dialog, popover, or snackbar shown from a node without a root throws. Escape closes the
 * overlay shown last, as {@link #back} does, and a sheet or a dialog gives the focus back when it closes. The
 * handles of the focused text control have a layer between the snackbars and the menus ({@link SelectionHandles}).
 * The lens over its text has a layer above the others ({@link Magnifier}). Each has one set of nodes for the root.
 * What draws as the system's has the topmost layer ({@link #showSystemOverlay}). With -mobile-tooltips false a long
 * press shows no tooltip below the root. {@link #overlayShowingProperty} tells an app when to hide a native view
 * drawn above the scene.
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
        // the lens over a finger never takes a tap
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
                // a focus that left with the content would go to the scene's first control, such as the new content's
                // field
                if (getScene() != null && isIn(old, getScene().getFocusOwner())) {
                    requestFocus();
                }
                getChildren().remove(old);
            }
            if (node != null) {
                getChildren().add(0, node);
                // styled now, so what its skins add in a second CSS pass is in the first frame instead of transitioned
                // into, such as the outline and prompt of an outlined field on a new page. A skin from -fx-skin is
                // styled a pulse late, only one from createDefaultSkin gets the second pass at once
                // (Control.doProcessCSS)
                node.applyCss();
            }
            updateCoveredVisibility();
        });
        // laid out in the pre-layout, a direct set from an event still gets a pulse
        keyboard.addListener(obs -> {
            keyboardChanged = true;
            Platform.requestNextPulse();
        });
        // the root's overlap follows the keyboard and the root's place in the scene
        keyboard.addListener(keyboardMoved);
        localToSceneTransformProperty().addListener(keyboardMoved);
        layoutBoundsProperty().addListener(keyboardMoved);
        preLayoutHooks.add(this::applyKeyboardOverlap);
        postLayoutHooks.add(this::runAfterLayoutActions);
        // runs before the handler of Control, which would show the menu in a window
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
                // a node can join a scene after this pulse's pre-layout listeners, such as a skin's part created in the
                // CSS pass or a node added during the layout
                preLayoutHooks.run();
                // JavaFX gives a scene without a focus owner its first control in the next pulse (Scene.focusInitial),
                // such as a search field, whose keyboard then comes up. On a native screen nothing has the focus until
                // a tap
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
     * The nearest root above the node or the node itself, null without one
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
     * The app, which fills the root and gives it its minimum, preferred and maximum size
     */
    public final ObjectProperty<Node> contentProperty() {
        return content;
    }

    public final Node getContent() {
        return content.get();
    }

    /**
     * Sets the content. A new content closes the menus, popovers, sheets, dialogs, and full-screen contents shown over
     * the old one, as a new rootViewController does. A snackbar and {@link #showOverlay} stay
     */
    public final void setContent(Node content) {
        this.content.set(content);
    }

    /**
     * Shows an app's own overlay above sheets and dialogs and below menus and tooltips. It gets the root's
     * size and places what it shows in its layoutChildren, and finds the keyboard through
     * {@link #getKeyboardOverlap}. With pickOnBounds false a touch goes through where it draws nothing. Back leaves
     * it alone.
     */
    public void showOverlay(Region overlay) {
        show(Layer.POPOVER, overlay);
    }

    public void hideOverlay(Region overlay) {
        hide(Layer.POPOVER, overlay);
    }

    /**
     * Shows what draws as the system does above the app, such as the bars in a screenshot, over all other layers at
     * the root's size. It takes every touch it picks. So it needs pickOnBounds false and mouse transparent nodes where
     * it takes none, such as SystemBarsPreview except for 3-button navigation's keys. It throws with pickOnBounds true.
     * It leaves overlayShowing false, and back and the keyboard leave it alone.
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
     * Shows a {@link SystemBarsPreview} as the system's bars where screenshots miss them. On the desktop's preview of a
     * phone's safe area (-Dmobilefx.safeArea) it shows both bars. On an iPhone under the Android theme it shows
     * Android's navigation bar in 3-button navigation, whose keys take a band of the system's safe area. An Android
     * phone draws its own.
     *
     * @return the preview. The app sets its onBack to its system back and may pick its navigationMode
     */
    public SystemBarsPreview showSystemBarsPreview() {
        return showSystemBarsPreview(MobileOs.current());
    }

    /**
     * The same for the given system, such as a test's iPhone on the desktop. hideSystemOverlay restores the safe area
     */
    public SystemBarsPreview showSystemBarsPreview(MobileOs system) {
        var bars = new SystemBarsPreview();
        bars.setUpFor(system);
        showSystemOverlay(bars);
        return bars;
    }

    /**
     * Shows an app of its own over the whole root, such as a {@link Shell} with its own tabs, as SwiftUI's
     * fullScreenCover does. A full-screen Compose Dialog does the same. It comes up from the bottom edge on iOS, and
     * moves a little up as it fades in on Android. Its sheets, dialogs, and menus show above it. Those of the screen
     * below close as on a navigation. Back goes back in the content's shell first, then hides the content. The content
     * draws its own background.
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
     * Whether a full-screen content shows, false once it hides. A page of {@link #showSheet} does not count.
     */
    public boolean isFullScreenShowing() {
        return layers.get(Layer.FULL_SCREEN).getNodes().stream()
                .anyMatch(node -> node instanceof FullScreenCover cover && !(cover instanceof PageSheet) && cover.isShowing());
    }

    /**
     * Shows a page in a sheet with a close button, as SwiftUI's sheet with a NavigationStack in it. In a window at least
     * 600 px wide it is a card in the middle, and a smaller one gets iOS's sheet or Android's full-screen dialog. In one
     * lower than 480 px it covers the window. The form follows the window, and the page keeps its state. The page gets a
     * {@link Shell} for its pushes, dialogs, and sheets. The close button is the navigation of its top app bar, unless the
     * page has one already. Back goes back in the shell first, then closes the sheet.
     */
    public void showSheet(Page page) {
        showSheet(page, null);
    }

    /**
     * A page that shows already stays, with the new onHidden in place of the one it had
     *
     * @param onHidden runs once the sheet has gone, after its exit motion, null for none
     */
    public void showSheet(Page page, Runnable onHidden) {
        PageSheet.show(this, page, onHidden);
    }

    public void hideSheet(Page page) {
        for (Node node : layers.get(Layer.FULL_SCREEN).copyChildren()) {
            if (node instanceof PageSheet sheet && sheet.getPage() == page) {
                sheet.hide();
            }
        }
    }

    /**
     * Whether a full-screen content, sheet, dialog, popover, menu, or an app's own overlay is on the root, from its
     * show until its exit animation ends. While it is true, an app hides or pauses a native view drawn above the scene,
     * such as a camera preview. The library never touches one. A snackbar or a tooltip does not count.
     */
    public final ReadOnlyBooleanProperty overlayShowingProperty() {
        return overlayShowing.getReadOnlyProperty();
    }

    public final boolean isOverlayShowing() {
        return overlayShowing.get();
    }

    /**
     * Closes the tooltip, menu, popover, sheet, or search view shown last, or cancels the dialog when it was shown
     * last. The dialog may stay open. With Compose's motion schemes a sheet at the largest of several detents goes to
     * the next smaller one instead. A snackbar stays. On Android a selection in the focused text ends first. Without an
     * overlay the shell of the topmost full-screen content goes back. The content hides when it has nothing left or
     * no shell.
     *
     * @return false when none showed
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
     * Tells the overlays, shells, and the ScrollPane around a focused field of the content about the keyboard, in step
     * with the system's own animation. On Android that uses the duration and curve. On iOS it uses UIKit's spring for
     * the keyboard, which the notification's duration and curve do not describe
     *
     * @param overlap [px] the keyboard's overlap of the scene from its bottom edge, 0 when it hides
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
     * [scene px] how far the keyboard covers this root, also during its animation and as the root moves. This is an
     * overlap, not the keyboard's height (0 for the iPad's floating keyboard, with the home indicator or navigation
     * bar)
     */
    public final ReadOnlyDoubleProperty keyboardOverlapProperty() {
        return keyboardOverlap.getReadOnlyProperty();
    }

    public final double getKeyboardOverlap() {
        return keyboardOverlap.get();
    }

    // what setKeyboardOverlap was given, in its animation: the keyboard's overlap of the scene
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

    // -mobile-motion, for an overlay that is a different control on each platform (ActionSheet)
    Motion.Style getMotion() {
        return motion.get();
    }

    /**
     * Runs the hook in every pulse of the root's scene before its CSS pass, and once when the root gets a scene.
     * Hooks run in the order they were added, on the FX thread, and may add or remove hooks while they run.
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
     * Runs the hook in every pulse of the root's scene after its layout pass, when all sizes and places are final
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
            // by index, so an action that adds one runs it in the same pass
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
        // styled as it joins, as in setContent, since a keyboard frame in the same event lays it out before the CSS
        // pass
        overlay.applyCss();
    }

    void hide(Layer layer, Node overlay) {
        layers.get(layer).getNodes().remove(overlay);
    }

    LayerRegion getLayer(Layer layer) {
        return layers.get(layer);
    }

    // a node right above the content or layer that holds the given node, where it places itself, such as the outer hole of
    // a native view's hole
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

    // Gives the overlay the scheme of the nearest dark-scheme or light-scheme container from the anchor up, else the
    // scene's scheme, and the accent of the anchor. UIKit's presented controller takes the style of where it comes
    // from. A Compose popup does too. It drops the class of an earlier show from such a container. An overlay with the
    // app's own class keeps it.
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

    // JavaFX gives a focus that left with an overlay to the scene's first control, which scrolls a page to it. Instead
    // the root takes the focus, then the node that had it before the show. With iOS's motion that node gets its
    // keyboard back if it had the keyboard before the show. With Android's motion the node does not, since the S20
    // keeps the keyboard down after a sheet until a tap on the field.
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

    // The scene's focus owner for returnFocus, with a text field's caret and whether it had the keyboard. The field
    // drops the caret with the focus and selects all its text when the focus comes back other than by a touch
    // (TextFieldBehavior).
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

    // a navigation takes the sheets, popovers and menus of the page it leaves with it, a dialog stays
    void closeForNavigation() {
        for (Layer layer : NAVIGATION_ORDER) {
            for (Node overlay : layers.get(layer).copyChildren()) {
                if (overlay instanceof BackClosable closing) {
                    closing.hide();
                }
            }
        }
    }

    // a new content closes what shows over the old one, also a dialog that is not cancelable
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

    // The content and the covers below a cover at rest are not drawn, and are drawn again from the start of its hide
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

    // Whether a showing cover lies above the node, such as the content's shell, which then leaves the snackbars to
    // the cover's shell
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

    // the shell's keyboard changed, for the next pre-layout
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
            // a shell that moved to another root was laid out by that root. One that changed otherwise measures after
            // its layout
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

    // A sheet stays a gap above the keyboard, a side sheet's body ends above it, and a shell's snackbar pads for it,
    // also when the shell is not laid out. Any other overlay places itself by the keyboard, since its layer would not
    // lay it out again at the same size. False without one.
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

    // the focused field of an overlay, the content looks after its own
    private void revealFocusOwner() {
        for (Layer overlays : OVERLAYS) {
            var layer = layers.get(overlays);
            if (!layer.getNodes().isEmpty()) {
                KeyboardPadding.revealFocusOwner(layer);
            }
        }
    }

    // the next field under the keyboard while it is up. One under another scroll pane moves the lift in the
    // pre-layout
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

    // Shows the ContextMenu of the innermost control with one as a menu in the scene, at the request's point. A text
    // field keeps the request for its edit menu (TextTouch).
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
        // not one taken by an earlier filter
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

    // whether the parent lays the child out over all of its insides, as the root, its full-screen layer, and a
    // StackPane do
    static boolean fills(Region parent, Node child) {
        return parent instanceof MobileRoot || parent instanceof LayerRegion layer && layer.fills
                || parent instanceof StackPane && StackPane.getMargin(child) == null
                && child.maxWidth(-1) == Double.MAX_VALUE && child.maxHeight(-1) == Double.MAX_VALUE;
    }

    // A screen reader gets the full-screen content, sheet, dialog, popover, or menu on top and what lies above it, not
    // the page below, as the platforms do with a modal view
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

    // A sheet's, dialog's, menu's, or page's answer to a screen reader: a pane with a title, which TalkBack reads out
    // as the pane appears, as Compose's paneTitle. AccessibleTree in mobilefx-host takes the role description, null
    // for another attribute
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

    // Each overlay gets the layer's size minus its padding and places what it shows itself. Without
    // children it has nothing to lay out, style or pick.
    static final class LayerRegion extends Region {

        /**
         * @param fills false for a layer of nodes that keep their own size and place, such as a text handle, or take
         *              their preferred size where they are managed, such as the magnifier's lens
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

        // on top of the layer's other overlays, and the first that back closes
        void show(Node overlay) {
            if (!getChildren().contains(overlay)) {
                getChildren().add(overlay);
            }
            overlay.getProperties().put(LayerRegion.class, ++shows);
        }

        // the count of the overlay's last show on a layer, 0 for one that was never shown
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

        // of all roots, on the FX thread
        private static long shows;

    }

    // One listener on the scene for many hooks, since the scene would copy its list at every change. A hook removed
    // while they run is cleared and dropped after. One added runs from the next pulse.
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
    // the content while a full-screen cover covers it, see cover
    private Node hiddenContent;
    private final StyleableBooleanProperty tooltips = new SimpleStyleableBooleanProperty(TOOLTIPS, this, "tooltips", true);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);

    private static final CssMetaData<MobileRoot, Boolean> TOOLTIPS = Css.createBoolean("-mobile-tooltips", true,
            root -> root.tooltips);
    private static final CssMetaData<MobileRoot, Motion.Style> MOTION = Motion.createStyleMetaData(root -> root.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            TOOLTIPS, MOTION);

    private static final Object KEYBOARD_BEFORE = new Object(); // in the properties of rememberFocusOwner's node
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
