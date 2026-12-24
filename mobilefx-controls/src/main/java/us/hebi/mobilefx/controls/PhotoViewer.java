package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Callback;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Fling;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Shows photos in full screen. Swiping sideways moves to the next or previous photo. The behavior is based on iOS
 * Photos and Google Photos, and the gestures on ZoomableImage in Telephoto and on PhotoView:
 * <ul>
 * <li>A pinch zooms around the fingers, up to three times the initial size or the full resolution of the photo,
 * whichever is more. Zooming further springs back.
 * <li>A double tap zooms in at that point, and another one zooms out.
 * <li>A zoomed photo can be moved up to the edges. Dragging further moves to the next photo.
 * <li>Dragging down a photo that is not zoomed shrinks the photo and fades the backdrop ("backdrop"). A longer drag or
 * a flick closes the viewer, and so does navigating back.
 * <li>A tap shows or hides the bars at the top and bottom ("top-bar", "bottom-bar") and the caption ("caption"). The
 * viewer is :immersive while they are hidden.
 * </ul>
 * Apps can add a node on top of a photo, such as the play button of a video. The node moves with the photo and receives
 * taps.
 * <p>
 * On Android the system bars switch to light icons while the viewer is open, because the backdrop is black
 * ({@link SystemServices#setOnAppearanceChanged}). On iOS the status bar is hidden together with the top bar
 * ({@link SystemServices#setOnStatusBarHiddenChanged}).
 * <p>
 * Neither UIKit nor Compose has a component for this.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@DefaultProperty("images")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class PhotoViewer extends Region implements BackClosable, Overlay {

    public PhotoViewer() {
        getStyleClass().add("photo-viewer");
        backdrop.getStyleClass().add("backdrop");
        bar.getStyleClass().add("top-bar");
        bottom.getStyleClass().add("bottom-bar");
        caption.getStyleClass().add("caption");
        caption.setWrapText(true);
        caption.setMouseTransparent(true);
        getChildren().add(backdrop);
        for (int k = 0; k < views.length; k++) {
            var view = new ImageView();
            view.getStyleClass().add("photo");
            view.setPreserveRatio(true);
            view.setSmooth(true);
            view.setManaged(false);
            views[k] = view;
            getChildren().add(view);
        }
        getChildren().addAll(caption, bottom, bar);
        topBar.addListener((obs, old, node) -> bar.getChildren().setAll(node == null ? List.of() : List.of(node)));
        topBar.set(createCloseBar());
        bottomBar.addListener((obs, old, node) -> {
            bottom.getChildren().setAll(node == null ? List.of() : List.of(node));
            padForSafeArea();
        });
        images.addListener((ListChangeListener<Image>) this::onImagesChanged);
        parentProperty().addListener(obs -> updateShowing());
        sceneProperty().addListener(obs -> updateSystemBars());
        selectedIndex.addListener((obs, old, value) -> {
            if (!selecting) {
                if (!closing && !opening) {
                    stopMotion();
                }
                setBase(clampIndex(value.intValue()));
            }
        });
        settle.setOnFinished(event -> runOnSettled());
        addEventFilter(MouseEvent.ANY, onMouse);
        addEventFilter(TouchEvent.ANY, onTouch);
        Gestures.installUnstyled(this).onPinch(this::onPinch);
        chrome.setValue(1);
        state[SHOWN] = 1;
    }

    public PhotoViewer(Collection<? extends Image> images) {
        this();
        this.images.setAll(images);
    }

    /**
     * The photos to show. Replacing a photo keeps the zoom and the position, e.g., when a thumbnail is replaced by the
     * full picture once it has loaded. After adding or removing photos the viewer shows the selected index again
     * without zoom.
     */
    public final ObservableList<Image> getImages() {
        return images;
    }

    /**
     * The index of the current photo. The value changes when a swipe comes to rest on another photo. Setting a value
     * shows that photo immediately and without zoom.
     */
    public final IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public final int getSelectedIndex() {
        return selectedIndex.get();
    }

    public final void setSelectedIndex(int value) {
        selectedIndex.set(value);
    }


    /**
     * The bar at the top edge. The default is a bar with a close button, and null removes the bar. The bar stays clear
     * of the safe area, and a tap on a photo shows or hides it.
     * <p>
     * Apps can set a different bar, e.g., to show the date of the photo. For a counter such as "2 of 5", add a label
     * that is bound to {@link #selectedIndexProperty()}.
     */
    public final ObjectProperty<Node> topBarProperty() {
        return topBar;
    }

    public final Node getTopBar() {
        return topBar.get();
    }

    public final void setTopBar(Node value) {
        topBar.set(value);
    }

    /**
     * The bar at the bottom edge, e.g., with buttons to share or delete the photo. The default is null. The bar stays
     * clear of the safe area and shows and hides together with the top bar. The caption is above the bar.
     */
    public final ObjectProperty<Node> bottomBarProperty() {
        return bottomBar;
    }

    public final Node getBottomBar() {
        return bottomBar.get();
    }

    public final void setBottomBar(Node value) {
        bottomBar.set(value);
    }

    /**
     * The function that returns the caption for the index of a photo, or null for no caption. The caption is at the
     * bottom edge above the bottom bar, and it shows and hides together with the top bar. The factory is called again
     * when another photo shows or when the factory changes.
     * <p>
     * Similar to the description in Google Photos. iOS Photos only shows captions in the info panel.
     */
    public final ObjectProperty<Callback<Integer, String>> captionFactoryProperty() {
        return captionFactory;
    }

    public final Callback<Integer, String> getCaptionFactory() {
        return captionFactory.get();
    }

    public final void setCaptionFactory(Callback<Integer, String> value) {
        captionFactory.set(value);
    }

    /**
     * The function that creates a node on top of a photo, such as a play button for a video. It gets the index of the
     * photo and returns null for no node. The node is centered and moves with the photo. It is hidden while the photo
     * is zoomed or while the viewer opens or closes. The node receives taps, but a drag that starts on the node still
     * moves the photo.
     * <p>
     * The factory is called again when the photos or the factory change.
     */
    public final ObjectProperty<Callback<Integer, Node>> overlayFactoryProperty() {
        return overlayFactory;
    }

    public final Callback<Integer, Node> getOverlayFactory() {
        return overlayFactory.get();
    }

    public final void setOverlayFactory(Callback<Integer, Node> value) {
        overlayFactory.set(value);
    }

    /**
     * The function that finds the thumbnail of a photo in the app, such as a tile in a grid. It gets the index of the
     * photo and returns null if there is no thumbnail. The thumbnail should show a centered crop of the photo.
     * <p>
     * The photo grows out of the thumbnail when the viewer opens, and shrinks into the thumbnail of the current photo
     * when it closes. The thumbnail is hidden during the animation. The viewer fades instead if the thumbnail is not
     * visible on the screen, or with reduced motion.
     * <p>
     * Similar to transitionViewFor of QLPreviewControllerDelegate in UIKit. iOS Photos and Google Photos have the same
     * animation.
     */
    public final ObjectProperty<Callback<Integer, Node>> thumbnailLookupProperty() {
        return thumbnailLookup;
    }

    public final Callback<Integer, Node> getThumbnailLookup() {
        return thumbnailLookup.get();
    }

    public final void setThumbnailLookup(Callback<Integer, Node> value) {
        thumbnailLookup.set(value);
    }

    /**
     * Called once the viewer is open, before the entrance animation ends
     */
    public final ObjectProperty<Runnable> onShownProperty() {
        return overlayState.onShown;
    }

    public final Runnable getOnShown() {
        return overlayState.onShown.get();
    }

    public final void setOnShown(Runnable handler) {
        overlayState.onShown.set(handler);
    }

    /**
     * Called once the viewer is gone, after the exit animation
     */
    public final ObjectProperty<Runnable> onHiddenProperty() {
        return overlayState.onHidden;
    }

    public final Runnable getOnHidden() {
        return overlayState.onHidden.get();
    }

    public final void setOnHidden(Runnable handler) {
        overlayState.onHidden.set(handler);
    }

    /**
     * Shows the viewer on the {@link MobileRoot} that contains the node, on top of everything else. It opens with the
     * photo of the selected index, without zoom and with visible bars. The photo grows out of the thumbnail if
     * {@link #thumbnailLookupProperty()} returns one.
     * <p>
     * Nothing is shown if the node has been removed in the meantime, e.g., because the page was closed. A node in a
     * scene without a MobileRoot throws an IllegalStateException.
     *
     * @param from a node below the root, such as the thumbnail that was tapped
     */
    public void show(Node from) {
        var host = MobileRoot.findLayer(MobileRoot.Layer.SHEET, from);
        if (host == null) {
            return;
        }
        stopMotion();
        closing = false;
        updateShowing();
        setMouseTransparent(false);
        if (getParent() != host) {
            focusReturn.capture(host, null);
        }
        MobileRoot.inheritStyle(this, from);
        host.show(this);
        var insets = Shell.findSafeArea(from);
        safeArea = insets == null || insets.equals(Insets.EMPTY) ? null : insets;
        padForSafeArea();
        setChromeShowing(true);
        chrome.setValue(1);
        setBase(clampIndex(getSelectedIndex()));
        state[DRAG_X] = 0;
        state[DRAG_Y] = 0;
        state[SHOWN] = 0;
        // The next lines read styled values, so the CSS has to be applied now. The motion style decides the spring of
        // the entrance animation.
        applyCss();
        requestFocus();
        openFrom = Motion.isReduced(this) ? 1 : OPEN_FROM;
        startThumbnailFlight(base);
        setTarget(SHOWN, 1);
        opening = true;
        animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.LONG, Motion.ENTER, 0, () -> {
            opening = false;
            endThumbnailFlight();
        });
        updateSystemBars();
    }

    /**
     * Closes the viewer. The photo shrinks into the thumbnail of the selected index, or fades out if there is none.
     */
    @Override
    public void hide() {
        if (getParent() == null || closing) {
            return;
        }
        startClosing();
        setTarget(SHOWN, 0);
        if (startThumbnailFlight(base)) {
            animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.LONG, Motion.EXIT, 0, this::remove);
            return;
        }
        animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.FAST_EFFECTS, Motion.MEDIUM, Motion.EXIT, 0, this::remove);
    }

    /**
     * Whether the viewer is open. The value turns false as soon as the viewer starts to close, even if the animation is
     * still running.
     */
    @Override
    public final boolean isShowing() {
        return getParent() != null && !closing;
    }

    /**
     * Whether the viewer is open, see {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    private void updateShowing() {
        overlayState.update();
        updateSystemBars();
    }

    // keeps the bars clear of the safe area, and the caption as well if there is no bottom bar below it
    private void padForSafeArea() {
        var insets = safeArea;
        Chrome.padForSafeArea(bar, insets == null ? null : new Insets(insets.getTop(), insets.getRight(), 0, insets.getLeft()));
        Chrome.padForSafeArea(bottom, insets == null ? null : new Insets(0, insets.getRight(), insets.getBottom(), insets.getLeft()));
        double below = insets == null || getBottomBar() != null ? 0 : insets.getBottom();
        Chrome.padForSafeArea(caption, insets == null ? null : new Insets(0, insets.getRight(), below, insets.getLeft()));
    }

    // the default top bar, with a close button at the leading edge as in Quick Look and Google Photos
    private Node createCloseBar() {
        var bar = new HBox(new IconButton(Icons.CLOSE, this::hide));
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // Android shows light icons in the system bars over the black backdrop. iOS keeps the status bar of the app as long
    // as the top bar shows, and hides it once the backdrop is black (:immersive), as in Photos. This only applies if
    // the root of the viewer is the root of the window. An embedded viewer has a bar of the app above it, and the
    // system bars follow the app. The appearance of the app is restored when the viewer closes, or when the root is
    // removed from the window.
    private void updateSystemBars() {
        boolean ios = motion.get().isIos();
        var root = MobileRoot.of(this);
        boolean showing = isShowing() && getScene() != null && (root == null || root.getParent() == null);
        boolean dark = showing && !ios;
        if (dark != darkSystemBars) {
            darkSystemBars = dark;
            MobileTheme.overrideSystemAppearance(dark ? MobileTheme.Appearance.DARK : null);
        }
        boolean hidden = showing && ios && !chromeShowing;
        if (hidden != hiddenStatusBar) {
            hiddenStatusBar = hidden;
            MobileTheme.setSystemStatusBarHidden(hidden);
        }
    }

    // screen readers announce the accessible text that is set by the app as the title of the pane
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        Object pane = MobileRoot.queryPaneAttribute(attribute, getAccessibleText());
        return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        backdrop.resizeRelocate(0, 0, width, getHeight());
        bar.resizeRelocate(0, 0, width, snapSizeY(bar.prefHeight(width)));
        double bottomHeight = getBottomBar() == null ? 0 : snapSizeY(bottom.prefHeight(width));
        bottom.resizeRelocate(0, getHeight() - bottomHeight, width, bottomHeight);
        double captionHeight = snapSizeY(Math.min(caption.prefHeight(width), getHeight() * CAPTION_HEIGHTS));
        caption.resizeRelocate(0, getHeight() - bottomHeight - captionHeight, width, captionHeight);
        fit();
        clampToReplaced();
        // Each overlay goes to the middle of the viewer, which is also the middle of the photo without zoom. From there
        // place() moves the overlay along with the photo.
        for (var node : overlays) {
            if (node != null) {
                double overlayWidth = snapSizeX(node.prefWidth(-1));
                double overlayHeight = snapSizeY(node.prefHeight(overlayWidth));
                node.resizeRelocate(snapPositionX((width - overlayWidth) / 2), snapPositionY((getHeight() - overlayHeight) / 2),
                        overlayWidth, overlayHeight);
            }
        }
        place();
    }

    // jumps to the end of a running motion
    void finishMotion() {
        chrome.setValue(chromeShowing ? 1 : 0);
        if (glide.getStatus() == Animation.Status.RUNNING) {
            glide.interpolate(1);
            glide.stop();
        }
        if (settle.getStatus() == Animation.Status.RUNNING) {
            settle.setValue(1);
            runOnSettled();
        }
    }

    boolean isChromeShowing() {
        return chromeShowing;
    }

    // the photo of the index, also for the tests
    ImageView getCurrentView() {
        return views[1];
    }

    Label getCaptionLabel() {
        return caption;
    }

    /* the state, as of the last pulse */

    // in photos from the first one, with a fraction on the way to the next photo
    double getPosition() {
        return state[POSITION];
    }

    // the scale of the current photo, where 1 is the size that fits the viewer
    double getScale() {
        return state[SCALE];
    }

    // [px] from the middle of the viewer to the middle of the zoomed photo
    double getPanX() {
        return state[X];
    }

    double getPanY() {
        return state[Y];
    }

    // [px] distance of a drag that dismisses the viewer
    double getDragY() {
        return state[DRAG_Y];
    }

    // The zoom and pan are relative to the fit. A replaced photo keeps them, so a thumbnail can be followed by a
    // sharper picture. If the new photo has another shape, the pan is limited to the new edges, as in Photos. Any other
    // change starts over without zoom.
    private void onImagesChanged(ListChangeListener.Change<? extends Image> change) {
        boolean replaced = true;
        while (change.next()) {
            replaced &= change.wasReplaced() && change.getAddedSize() == change.getRemovedSize();
        }
        Arrays.fill(overlayIndexes, NO_INDEX);
        if (!replaced) {
            setBase(clampIndex(getSelectedIndex()));
            return;
        }
        for (int k = 0; k < views.length; k++) {
            var image = getImageAt(base + k - 1);
            if (views[k].getImage() != image) {
                attach(views[k], image);
            }
        }
        updateOverlays();
        if (getWidth() > 0) {
            if (!clampOwed) {
                replacedWidth = fitWidths[1];
                replacedHeight = fitHeights[1];
                clampOwed = true;
            }
            fit();
            clampToReplaced();
            place();
        }
    }

    // once the replaced photo has a size, limits the pan and the target of a running motion to the new edges
    private void clampToReplaced() {
        if (!clampOwed || fitWidths[1] <= 0) {
            return;
        }
        clampOwed = false;
        if (fitWidths[1] == replacedWidth && fitHeights[1] == replacedHeight) {
            return;
        }
        state[X] = Numbers.clamp(state[X], -computeLimitX(state[SCALE]), computeLimitX(state[SCALE]));
        state[Y] = Numbers.clamp(state[Y], -computeLimitY(state[SCALE]), computeLimitY(state[SCALE]));
        if (settle.getStatus() == Animation.Status.RUNNING) {
            to[X] = Numbers.clamp(to[X], -computeLimitX(to[SCALE]), computeLimitX(to[SCALE]));
            to[Y] = Numbers.clamp(to[Y], -computeLimitY(to[SCALE]), computeLimitY(to[SCALE]));
        }
        if (glide.getStatus() == Animation.Status.RUNNING) {
            glide.limitX = computeLimitX(state[SCALE]);
            glide.limitY = computeLimitY(state[SCALE]);
        }
    }

    // sets up the three views around the base, which is also the index at rest
    private void setBase(int base) {
        this.base = base;
        clampOwed = false;
        state[POSITION] = base;
        state[SCALE] = 1;
        state[X] = 0;
        state[Y] = 0;
        for (int k = 0; k < views.length; k++) {
            attach(views[k], getImageAt(base + k - 1));
        }
        setSelectedIndexQuietly(base);
        updateCaption(true);
        updateOverlays();
        if (getWidth() > 0) {
            fit();
            place();
        }
    }

    // Updates the overlays of the three photos around the base. The factory is asked once per index until the photos or
    // the factory change. A new overlay goes in front of the photos and behind the caption and the bars, and the layout
    // centers it.
    private void updateOverlays() {
        var factory = getOverlayFactory();
        var next = new Node[overlays.length];
        var nextIndexes = new int[overlays.length];
        for (int k = 0; k < overlays.length; k++) {
            int index = base + k - 1;
            nextIndexes[k] = index;
            int known = findIndex(overlayIndexes, index);
            if (known >= 0) {
                next[k] = overlays[known];
            } else if (factory != null && getImageAt(index) != null) {
                next[k] = factory.call(index);
            }
        }
        var kept = Arrays.asList(next);
        for (var node : overlays) {
            if (node != null && !kept.contains(node)) {
                getChildren().remove(node);
            }
        }
        for (var node : next) {
            if (node != null && node.getParent() != this) {
                getChildren().add(1 + views.length, node);
            }
        }
        System.arraycopy(next, 0, overlays, 0, overlays.length);
        System.arraycopy(nextIndexes, 0, overlayIndexes, 0, overlays.length);
    }

    private static int findIndex(int[] indexes, int index) {
        for (int k = 0; k < indexes.length; k++) {
            if (indexes[k] == index) {
                return k;
            }
        }
        return -1;
    }

    private void attach(ImageView view, Image image) {
        if (view.getImage() != null) {
            removeSizeListeners(view.getImage());
        }
        view.setImage(image);
        if (image != null && !isLoaded(image)) {
            // a photo that loads in the background has no size yet
            image.widthProperty().addListener(imageSized);
            image.errorProperty().addListener(imageSized);
        }
    }

    // A loaded photo keeps the size, so the listeners can be removed. A shared photo then does not keep the viewer in
    // memory.
    private static boolean isLoaded(Image image) {
        return image.getWidth() > 0 || image.isError();
    }

    private void removeSizeListeners(Image image) {
        image.widthProperty().removeListener(imageSized);
        image.errorProperty().removeListener(imageSized);
    }

    // Lays out each photo in the middle of the viewer, as large as it fits. The zoom and pan are a scale and
    // translation on top.
    private void fit() {
        double width = getWidth();
        double height = getHeight();
        for (int k = 0; k < views.length; k++) {
            var view = views[k];
            var image = view.getImage();
            double scale = image == null || image.getWidth() <= 0 || image.getHeight() <= 0 ? 0
                    : Math.min(width / image.getWidth(), height / image.getHeight());
            fitWidths[k] = scale * (image == null ? 0 : image.getWidth());
            fitHeights[k] = scale * (image == null ? 0 : image.getHeight());
            if (scale > 0) {
                view.setFitWidth(fitWidths[k]);
                view.setFitHeight(fitHeights[k]);
                view.setLayoutX((width - fitWidths[k]) / 2);
                view.setLayoutY((height - fitHeights[k]) / 2);
            }
        }
    }

    private void place() {
        double width = getWidth();
        double height = getHeight();
        if (width <= 0) {
            return;
        }
        double stride = width + spacing.get();
        double shown = state[SHOWN];
        // how far a drag down has moved the photo toward closing
        double away = height <= 0 ? 0 : Math.min(1, Math.abs(state[DRAG_Y]) / (height * DISMISS_FADE_HEIGHTS));
        backdrop.setOpacity(shown * (1 - away));
        double grow = openFrom + (1 - openFrom) * shown;
        for (int k = 0; k < views.length; k++) {
            var view = views[k];
            double left = (base + k - 1 - state[POSITION]) * stride;
            boolean visible = fitWidths[k] > 0 && left > -stride && left < stride;
            view.setVisible(visible);
            if (!visible) {
                placeOverlay(k, false, 0, 0);
                continue;
            }
            boolean current = k == 1;
            double scale = current ? state[SCALE] * (1 - DISMISS_SHRINK * away) * (flight == null ? grow : 1) : 1;
            double x = left + (current ? state[X] + state[DRAG_X] : 0);
            double y = current ? state[Y] + state[DRAG_Y] : 0;
            placeOverlay(k, flight == null && shown >= 1 && !closing && !(current && isZoomed()), x, y);
            if (current && flight != null) {
                placeInFlight(view, scale, x, y, shown);
                continue;
            }
            view.setScaleX(scale);
            view.setScaleY(scale);
            view.setTranslateX(x);
            view.setTranslateY(y);
            view.setOpacity(shown);
            view.setClip(null);
        }
        double barShown = chrome.getValue() * shown * (1 - away);
        bar.setOpacity(barShown);
        bar.setVisible(barShown > 0);
        bottom.setOpacity(barShown);
        bottom.setVisible(barShown > 0);
        caption.setOpacity(barShown);
        caption.setVisible(barShown > 0 && caption.getText() != null && !caption.getText().isEmpty());
    }

    // moves with the translation of the photo, but does not scale with it
    private void placeOverlay(int k, boolean visible, double x, double y) {
        var node = overlays[k];
        if (node == null) {
            return;
        }
        node.setVisible(visible);
        node.setTranslateX(x);
        node.setTranslateY(y);
    }

    // Places the current photo between the crop of the thumbnail and the final position, based on how far the viewer is
    // shown. While shown is 0 it covers the thumbnail and is clipped to it.
    private void placeInFlight(ImageView view, double scale, double x, double y, double shown) {
        double width = getWidth();
        double height = getHeight();
        var thumbnail = flight;
        double cover = Math.max(thumbnail.getWidth() / fitWidths[1], thumbnail.getHeight() / fitHeights[1]);
        double s = cover + (scale - cover) * shown;
        double cx = thumbnail.getCenterX() + (width / 2 + x - thumbnail.getCenterX()) * shown;
        double cy = thumbnail.getCenterY() + (height / 2 + y - thumbnail.getCenterY()) * shown;
        view.setScaleX(s);
        view.setScaleY(s);
        view.setTranslateX(cx - width / 2);
        view.setTranslateY(cy - height / 2);
        view.setOpacity(1);
        if (shown >= 1) {
            view.setClip(null);
            return;
        }
        // computed in the coordinates of the viewer, then converted to those of the view around its middle
        double halfWidth = fitWidths[1] * scale / 2;
        double halfHeight = fitHeights[1] * scale / 2;
        double left = thumbnail.getMinX() + (width / 2 + x - halfWidth - thumbnail.getMinX()) * shown;
        double right = thumbnail.getMaxX() + (width / 2 + x + halfWidth - thumbnail.getMaxX()) * shown;
        double top = thumbnail.getMinY() + (height / 2 + y - halfHeight - thumbnail.getMinY()) * shown;
        double bottom = thumbnail.getMaxY() + (height / 2 + y + halfHeight - thumbnail.getMaxY()) * shown;
        crop.setX(fitWidths[1] / 2 + (left - cx) / s);
        crop.setY(fitHeights[1] / 2 + (top - cy) / s);
        crop.setWidth((right - left) / s);
        crop.setHeight((bottom - top) / s);
        view.setClip(crop);
    }

    /**
     * Starts the flight from or to the thumbnail of the photo with this index. The thumbnail is hidden until the flight
     * ends. This needs full motion and a thumbnail that is at least partly visible on the screen.
     *
     * @return false if the viewer has to fade instead
     */
    private boolean startThumbnailFlight(int index) {
        endThumbnailFlight();
        var lookup = getThumbnailLookup();
        var image = getImageAt(index);
        if (lookup == null || image == null || image.getWidth() <= 0 || !Motion.isAnimated(this) || Motion.isReduced(this)) {
            return false;
        }
        var thumbnail = lookup.call(index);
        if (thumbnail == null || thumbnail.getScene() != getScene() || !isOnScreen(thumbnail)) {
            return false;
        }
        flight = sceneToLocal(Nodes.getSceneBounds(thumbnail));
        hidden = thumbnail;
        thumbnail.setVisible(false);
        return true;
    }

    // Shows the thumbnail again. At this point the photo is either at the final position or gone.
    private void endThumbnailFlight() {
        if (hidden != null) {
            hidden.setVisible(true);
            hidden = null;
        }
        flight = null;
    }

    // whether a part of the node is visible inside the scene and all clips above the node, e.g., not scrolled away
    private static boolean isOnScreen(Node node) {
        var scene = node.getScene();
        var bounds = Nodes.getSceneBounds(node);
        double minX = Math.max(0, bounds.getMinX());
        double minY = Math.max(0, bounds.getMinY());
        double maxX = Math.min(scene.getWidth(), bounds.getMaxX());
        double maxY = Math.min(scene.getHeight(), bounds.getMaxY());
        for (var at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
            if (at.getClip() != null) {
                var clip = at.localToScene(at.getClip().getBoundsInParent());
                minX = Math.max(minX, clip.getMinX());
                minY = Math.max(minY, clip.getMinY());
                maxX = Math.min(maxX, clip.getMaxX());
                maxY = Math.min(maxY, clip.getMaxY());
            }
        }
        return minX < maxX && minY < maxY;
    }

    // shows the text of the photo nearest to the current position, so the text changes halfway to the next photo
    private void updateCaption(boolean changed) {
        int nearest = clampIndex((int) Math.round(state[POSITION]));
        if (!changed && nearest == captionIndex) {
            return;
        }
        captionIndex = nearest;
        var factory = getCaptionFactory();
        caption.setText(factory == null || images.isEmpty() ? null : factory.call(nearest));
    }

    /* single finger: tap, double tap, pan, page, and the drag down */

    private void onMouseEvent(MouseEvent event) {
        var type = event.getEventType();
        if (panTouch != NO_TOUCH && type != MouseEvent.MOUSE_PRESSED) {
            return;
        }
        if (type == MouseEvent.MOUSE_PRESSED) {
            onMousePressed(event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            onMouseDragged(event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            onMouseReleased(event);
        }
    }

    private void onMousePressed(MouseEvent event) {
        pressX = Double.NaN;
        panTouch = NO_TOUCH;
        if (event.getButton() != MouseButton.PRIMARY || closing || pinching || isOnBar(event.getPickResult().getIntersectedNode())) {
            return;
        }
        pressOnOverlay = isOnOverlay(event.getPickResult().getIntersectedNode());
        if (opening) {
            finishMotion();
        }
        // a press catches a moving photo where it is and is not a tap, as in a UIScrollView
        caught = settle.getStatus() == Animation.Status.RUNNING || glide.getStatus() == Animation.Status.RUNNING;
        stopMotion();
        // The photo nearest to where the pager was caught becomes the base, so the drag can move on past it. This does
        // not work while the previous photo is still zoomed, because that photo would jump to the size without zoom.
        int nearest = (int) Math.round(state[POSITION]);
        if (caught && nearest != base && !isZoomed()) {
            double at = state[POSITION];
            setBase(nearest);
            state[POSITION] = at;
            place();
        }
        startDrag(event.getX(), event.getY(), event.isSynthesized());
    }

    private void startDrag(double x, double y, boolean byTouch) {
        long now = nanoTime.getAsLong();
        pressX = x;
        pressY = y;
        pressPosition = state[POSITION];
        pressPanX = state[X];
        pressPanY = state[Y];
        fingerX.press(now, pressX, byTouch);
        fingerY.press(now, pressY, byTouch);
        mode = Mode.NONE;
    }

    private void onMouseDragged(MouseEvent event) {
        if (Double.isNaN(pressX)) {
            return;
        }
        double dx = event.getX() - pressX;
        double dy = event.getY() - pressY;
        if (mode == Mode.NONE) {
            if (Math.max(Math.abs(dx), Math.abs(dy)) <= Gestures.TOUCH_SLOP) {
                return;
            }
            // a press that caught the pager between two photos keeps paging
            if (isZoomed() || Math.abs(dx) > Math.abs(dy) || state[POSITION] != base) {
                mode = Mode.PAN;
            } else if (dy > 0) {
                mode = Mode.DISMISS;
            } else {
                // dragging up without zoom does nothing. Both photo apps show the details of the photo here.
                pressX = Double.NaN;
                return;
            }
            // starts where the finger left the touch slop, so the photo does not jump
            pressX = event.getX();
            pressY = event.getY();
            // the overlay releases the press, like a button in a pager, because the viewer handles the drag from here
            // on
            if (pressOnOverlay) {
                Gestures.cancelPress(this, event.getTarget(), this);
            }
        }
        event.consume();
        dragTo(event.getX(), event.getY());
    }

    private void dragTo(double x, double y) {
        long now = nanoTime.getAsLong();
        fingerX.addSample(now, x);
        fingerY.addSample(now, y);
        double dx = x - pressX;
        double dy = y - pressY;
        if (mode == Mode.PAN) {
            pan(dx, dy);
            updateCaption(false);
        } else {
            state[DRAG_X] = dx;
            state[DRAG_Y] = dy;
        }
        place();
    }

    private void onMouseReleased(MouseEvent event) {
        if (Double.isNaN(pressX) || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        pressX = Double.NaN;
        long now = nanoTime.getAsLong();
        var was = mode;
        mode = Mode.NONE;
        if (was == Mode.NONE) {
            // A tap on an overlay belongs to the overlay. A press that stopped a moving pager does not count as a tap.
            if (pressOnOverlay && caught) {
                Gestures.cancelPress(this, event.getTarget(), this);
            }
            if (!caught) {
                if (!pressOnOverlay) {
                    onTapped(event.getX(), event.getY(), now);
                }
            } else if (state[DRAG_X] != 0 || state[DRAG_Y] != 0) {
                releaseDrag(0);
            } else {
                releasePan(0, 0);
            }
            return;
        }
        event.consume();
        double vx = fingerX.getReleaseVelocity(now, motion.get());
        double vy = fingerY.getReleaseVelocity(now, motion.get());
        if (was == Mode.PAN) {
            releasePan(vx, vy);
        } else {
            releaseDrag(vy);
        }
    }

    // The photo first moves up to the edge, and then the pager moves. Only iOS goes past the first and the last photo,
    // like the rubber band of UIScrollView. The vertical axis also uses the rubber band if the photo is taller than the
    // viewer.
    private void pan(double dx, double dy) {
        double width = getWidth();
        double height = getHeight();
        double stride = width + spacing.get();
        double limitX = computeLimitX(state[SCALE]);
        double wantedX = pressPanX + dx;
        double x = Numbers.clamp(wantedX, -limitX, limitX);
        double position = pressPosition - (wantedX - x) / stride;
        double first = base > 0 ? base - 1 : base;
        double last = base < images.size() - 1 ? base + 1 : base;
        double edge = Numbers.clamp(position, first, last);
        boolean band = motion.get().isIos();
        if (position != edge) {
            boolean end = edge == base;
            position = edge + (band && end ? Scrolling.computeRubberBand((position - edge) * stride, width) / stride : 0);
        }
        double limitY = computeLimitY(state[SCALE]);
        double wantedY = pressPanY + dy;
        double y = Numbers.clamp(wantedY, -limitY, limitY);
        if (band && limitY > 0) {
            y += Scrolling.computeRubberBand(wantedY - y, height);
        }
        state[POSITION] = position;
        state[X] = x;
        state[Y] = y;
    }

    /**
     * Moves to a photo if the pager has moved. Otherwise the photo moves back inside the edges or continues with a
     * fling.
     *
     * @param vx [px/s] velocity of the finger, positive to the right
     */
    private void releasePan(double vx, double vy) {
        double x = Numbers.clamp(state[X], -computeLimitX(state[SCALE]), computeLimitX(state[SCALE]));
        double y = Numbers.clamp(state[Y], -computeLimitY(state[SCALE]), computeLimitY(state[SCALE]));
        if (state[POSITION] != base) {
            animateToPhoto(vx, x, y);
        } else if (x != state[X] || y != state[Y]) {
            setTarget(POSITION, base);
            to[X] = x;
            to[Y] = y;
            animateToTarget(Motion.BOUNCE, Motion.Token.DEFAULT_SPATIAL, Motion.PHOTO_ZOOM_VIEWS, Motion.ACCELERATE_DECELERATE, 0, null);
        } else {
            startGlide(vx, vy);
        }
    }

    /**
     * Moves the pager to one of the two photos next to the current position, as in a paged UIScrollView and in
     * CarouselSkin. The current photo also moves back inside the edges.
     */
    private void animateToPhoto(double vx, double x, double y) {
        double at = state[POSITION];
        double stride = getWidth() + spacing.get();
        // [photos/s] toward the next
        double velocity = -vx / stride;
        double rest = Numbers.clamp(Motion.computePageTarget(motion.get(), at, velocity, stride, PagerSkin.MIN_FLING), 0, Math.max(0, images.size() - 1));
        setTarget(POSITION, rest);
        to[X] = x;
        to[Y] = y;
        int next = (int) rest;
        Spring spring = motion.get().isIos() ? Motion.PHOTO_PAGE : Motion.PHOTO_PAGE_COMPOSE;
        animateToTarget(spring, null, Duration.ZERO, null, rest == at ? 0 : velocity / (rest - at), next == base ? null : () -> setBase(next));
    }

    // continues with the fling of a page on the platform and stops at the edges
    private void startGlide(double vx, double vy) {
        boolean android = motion.get().isAndroid();
        Fling fling = android ? Motion.SCROLL_SPLINE : Motion.SCROLL_DECAY;
        double min = android ? Motion.SCROLL_SPLINE_MIN : Motion.SCROLL_DECAY_MIN;
        double limitX = computeLimitX(state[SCALE]);
        double limitY = computeLimitY(state[SCALE]);
        double wayX = limitX > 0 && Math.abs(vx) > min ? fling.computeDistance(vx) : 0;
        double wayY = limitY > 0 && Math.abs(vy) > min ? fling.computeDistance(vy) : 0;
        if (wayX == 0 && wayY == 0) {
            return;
        }
        glide.start(fling, wayX, wayY, limitX, limitY);
        if (!Motion.isAnimated(this)) {
            glide.interpolate(1);
            return;
        }
        glide.playFromStart();
    }

    // Closes the viewer after a long enough drag or a flick, based on the projected path of the finger. Otherwise the
    // photo moves back.
    private void releaseDrag(double vy) {
        double dy = state[DRAG_Y];
        if (dy + vy * DISMISS_PROJECTION_SECONDS > getHeight() * DISMISS_HEIGHTS) {
            startClosing();
            setTarget(SHOWN, 0);
            // the photo flies from where the finger left it into the thumbnail
            if (startThumbnailFlight(base)) {
                animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.LONG, Motion.EXIT, 0, this::remove);
                return;
            }
            // the photo continues in the direction of the finger while it fades
            to[DRAG_Y] = dy + Math.signum(dy) * getHeight() * DISMISS_TRAVEL_HEIGHTS;
            double velocity = to[DRAG_Y] == dy ? 0 : vy / (to[DRAG_Y] - dy);
            animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.FAST_SPATIAL, Motion.MEDIUM, Motion.EXIT, Math.max(0, velocity), this::remove);
            return;
        }
        setTarget(DRAG_X, 0);
        to[DRAG_Y] = 0;
        animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.PHOTO_ZOOM_VIEWS, Motion.ACCELERATE_DECELERATE,
                dy == 0 ? 0 : vy / -dy, null);
    }

    // A second tap within the double-tap timeout and slop of Android zooms. A single tap has to wait for the same
    // timeout.
    private void onTapped(double x, double y, long now) {
        if (singleTap.isPending() && now - tapNanos <= Gestures.DOUBLE_TAP.toMillis() * 1_000_000
                && Math.hypot(x - tapX, y - tapY) <= DOUBLE_TAP_SLOP) {
            singleTap.stop();
            onDoubleTapped(x, y);
            return;
        }
        tapNanos = now;
        tapX = x;
        tapY = y;
        singleTap.start(Gestures.DOUBLE_TAP);
    }

    // Zooms in at the tapped point until the photo fills the viewer or to 2.5 times, whichever is more, up to the
    // maximum. If the photo is already zoomed, it zooms out.
    private void onDoubleTapped(double x, double y) {
        if (fitWidths[1] <= 0) {
            return;
        }
        double scale = state[SCALE];
        if (isZoomed()) {
            zoomTo(1, 0, 0);
            return;
        }
        double fill = Math.max(getWidth() / fitWidths[1], getHeight() / fitHeights[1]);
        double zoom = Math.min(getMaxScale(), Math.max(DOUBLE_TAP_ZOOM, fill));
        double cx = x - getWidth() / 2;
        double cy = y - getHeight() / 2;
        zoomTo(zoom, cx - (cx - state[X]) * zoom / scale, cy - (cy - state[Y]) * zoom / scale);
    }

    private void zoomTo(double scale, double x, double y) {
        setTarget(SCALE, scale);
        to[X] = Numbers.clamp(x, -computeLimitX(scale), computeLimitX(scale));
        to[Y] = Numbers.clamp(y, -computeLimitY(scale), computeLimitY(scale));
        animateToTarget(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.PHOTO_ZOOM_VIEWS, Motion.ACCELERATE_DECELERATE, 0, null);
    }

    /* two fingers: the pinch */

    // A second finger or a pinch on a trackpad takes over from a pan or from paging. A drag down stays with the first
    // finger. The photo follows the middle of the fingers and scales with the distance between them, as in
    // UIScrollView.
    private void onPinch(Gestures.Pinch pinch) {
        if (pinch.isStart()) {
            if (closing || mode == Mode.DISMISS || state[POSITION] != base || fitWidths[1] <= 0) {
                return;
            }
            stopMotion();
            pressX = Double.NaN;
            panTouch = NO_TOUCH;
            mode = Mode.NONE;
            pinching = true;
            pinchScale = state[SCALE];
        } else if (!pinching) {
            return;
        } else if (pinch.isEnd()) {
            pinching = false;
            settleZoom();
            continuePan();
            return;
        } else {
            zoomX = pinch.getX() - pinch.getDeltaX();
            zoomY = pinch.getY() - pinch.getDeltaY();
            pinchScale *= pinch.getZoomFactor();
            zoom(pinch.getX(), pinch.getY());
        }
        zoomX = pinch.getX();
        zoomY = pinch.getY();
    }

    // A finger that stays after a pinch continues to pan, based on the touch events. The mouse events of JavaFX only
    // follow the first finger that went down, and on iOS there are none after that finger has lifted. While the zoom
    // springs back, the finger is ignored.
    private void continuePan() {
        if (panTouch == NO_TOUCH) {
            return;
        }
        if (settle.getStatus() == Animation.Status.RUNNING) {
            panTouch = NO_TOUCH;
            return;
        }
        startDrag(staying.getX(), staying.getY(), true);
        mode = Mode.PAN;
    }

    // Runs before Gestures receives the touch. Finds the touch that is left when a pinch goes down to a single finger.
    // The end of the pinch then hands the touch over.
    private void onTouch(TouchEvent event) {
        if (pinching) {
            panTouch = NO_TOUCH;
            int count = 0;
            for (TouchPoint point : event.getTouchPoints()) {
                if (point.getState() != TouchPoint.State.RELEASED) {
                    count++;
                    panTouch = point.getId();
                    staying = new Point2D(point.getX(), point.getY());
                }
            }
            if (count != 1) {
                panTouch = NO_TOUCH;
            }
            return;
        }
        if (panTouch == NO_TOUCH || Double.isNaN(pressX)) {
            return;
        }
        for (TouchPoint point : event.getTouchPoints()) {
            if (point.getId() != panTouch) {
                continue;
            }
            if (point.getState() == TouchPoint.State.MOVED) {
                dragTo(point.getX(), point.getY());
            } else if (point.getState() == TouchPoint.State.RELEASED) {
                panTouch = NO_TOUCH;
                pressX = Double.NaN;
                mode = Mode.NONE;
                long now = nanoTime.getAsLong();
                releasePan(fingerX.getReleaseVelocity(now, motion.get()), fingerY.getReleaseVelocity(now, motion.get()));
            }
        }
    }

    // the point of the photo below the fingers stays there, also when the fingers move
    private void zoom(double x, double y) {
        double scale = applyRubberBand(pinchScale);
        double cx = x - getWidth() / 2;
        double cy = y - getHeight() / 2;
        double before = zoomX - getWidth() / 2;
        double above = zoomY - getHeight() / 2;
        state[X] = cx - (before - state[X]) * scale / state[SCALE];
        state[Y] = cy - (above - state[Y]) * scale / state[SCALE];
        state[SCALE] = scale;
        place();
    }

    // beyond the limits the zoom uses the rubber band of UIScrollView on the logarithm of the scale
    private double applyRubberBand(double scale) {
        double max = getMaxScale();
        if (scale > max) {
            return max * Math.exp(Scrolling.computeRubberBand(Math.log(scale / max), ZOOM_BAND));
        }
        if (scale < 1) {
            return Math.exp(Scrolling.computeRubberBand(Math.log(scale), ZOOM_BAND));
        }
        return scale;
    }

    // moves back within the zoom limits, around the last point of the fingers, and back inside the edges
    private void settleZoom() {
        double scale = state[SCALE];
        double rest = Numbers.clamp(scale, 1, getMaxScale());
        double cx = zoomX - getWidth() / 2;
        double cy = zoomY - getHeight() / 2;
        double x = rest == scale ? state[X] : cx - (cx - state[X]) * rest / scale;
        double y = rest == scale ? state[Y] : cy - (cy - state[Y]) * rest / scale;
        if (rest == scale && x == Numbers.clamp(x, -computeLimitX(rest), computeLimitX(rest)) && y == Numbers.clamp(y, -computeLimitY(rest), computeLimitY(rest))) {
            return;
        }
        zoomTo(rest, x, y);
    }

    /* motion */

    // changes one target value and keeps the others at the current state
    private void setTarget(int index, double value) {
        System.arraycopy(state, 0, to, 0, STATE);
        to[index] = value;
    }

    /**
     * Moves the state to the target. iOS uses the iOS spring, and Android uses the spring of the token. The Views
     * scheme has no springs, so it uses the duration and the curve. Without a token Android also uses the spring that
     * is passed as {@code ios}.
     *
     * @param velocity [1/s] start velocity of the progress from 0 to 1
     * @param end      called on arrival, or null for nothing
     */
    private void animateToTarget(Spring ios, Motion.Token token, Duration views, Interpolator viewsCurve, double velocity, Runnable end) {
        stopMotion();
        System.arraycopy(state, 0, from, 0, STATE);
        onSettled = end;
        settle.setValue(0);
        if (!Motion.isAnimated(this)) {
            settle.setValue(1);
            runOnSettled();
            return;
        }
        Spring spring = motion.get().isIos() ? ios : token != null ? token.getSpring(scheme.get(), this) : ios;
        if (spring != null) {
            settle.animateTo(1, spring, velocity);
        } else {
            settle.animateTo(1, views, viewsCurve);
        }
        if (settle.getStatus() != Animation.Status.RUNNING) {
            runOnSettled();
        }
    }

    private void setProgress(double p) {
        for (int i = 0; i < STATE; i++) {
            state[i] = from[i] + (to[i] - from[i]) * p;
        }
        updateCaption(false);
        place();
    }

    private void runOnSettled() {
        var end = onSettled;
        onSettled = null;
        if (end != null) {
            end.run();
        }
    }

    private void stopMotion() {
        settle.stop();
        glide.stop();
        onSettled = null;
    }

    // the page below takes taps while the viewer is closing
    private void startClosing() {
        closing = true;
        updateShowing();
        opening = false;
        setMouseTransparent(true);
        singleTap.stop();
        openFrom = Motion.isReduced(this) ? 1 : OPEN_FROM;
    }

    private void remove() {
        for (var view : views) {
            if (view.getImage() != null) {
                removeSizeListeners(view.getImage());
            }
        }
        closing = false;
        setMouseTransparent(false);
        endThumbnailFlight();
        if (getParent() instanceof MobileRoot.LayerRegion host) {
            host.getNodes().remove(this);
            focusReturn.restore(host, motion.get());
        }
        focusReturn.clear();
        overlayState.fireHidden();
    }

    // As in UIKit, the bars fade after the tap. On iOS the backdrop also turns black (:immersive). Not measured.
    private void setChromeShowing(boolean showing) {
        chromeShowing = showing;
        pseudoClassStateChanged(IMMERSIVE, !showing);
        bar.setMouseTransparent(!showing);
        bottom.setMouseTransparent(!showing);
        updateSystemBars();
        if (Motion.isAnimated(this)) {
            chrome.animateTo(showing ? 1 : 0, Motion.PHOTO_CHROME, Interpolator.EASE_BOTH);
        } else {
            chrome.setValue(showing ? 1 : 0);
        }
    }

    private void setSelectedIndexQuietly(int value) {
        selecting = true;
        selectedIndex.set(value);
        selecting = false;
    }

    private boolean isOnBar(Node node) {
        for (var at = node; at != null && at != this; at = at.getParent()) {
            if (at == bar || at == bottom) {
                return true;
            }
        }
        return false;
    }

    private boolean isOnOverlay(Node node) {
        for (var at = node; at != null && at != this; at = at.getParent()) {
            for (var overlay : overlays) {
                if (at == overlay) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isZoomed() {
        return state[SCALE] > 1 + ZOOMED;
    }

    // three times the size that fits, or one pixel of the photo per pixel of the screen, whichever is more
    private double getMaxScale() {
        var image = views[1].getImage();
        if (image == null || fitWidths[1] <= 0) {
            return MAX_ZOOM;
        }
        var window = getScene() == null ? null : getScene().getWindow();
        double outputScale = window == null ? 1 : window.getOutputScaleX();
        return Math.max(MAX_ZOOM, image.getWidth() / (fitWidths[1] * outputScale));
    }

    // [px] how far the middle of the current photo can move from the middle of the viewer, 0 if the photo fits
    private double computeLimitX(double scale) {
        return Math.max(0, (fitWidths[1] * scale - getWidth()) / 2);
    }

    private double computeLimitY(double scale) {
        return Math.max(0, (fitHeights[1] * scale - getHeight()) / 2);
    }

    private int clampIndex(int value) {
        return Math.max(0, Math.min(images.size() - 1, value));
    }

    private Image getImageAt(int i) {
        return i >= 0 && i < images.size() ? images.get(i) : null;
    }

    private enum Mode {NONE, PAN, DISMISS}

    /**
     * Moves the current photo with the fling of the platform on both axes. Each axis stops at the edge.
     */
    final class Glide extends Transition {

        Glide() {
            setInterpolator(Interpolator.LINEAR);
        }

        void start(Fling fling, double wayX, double wayY, double limitX, double limitY) {
            this.fling = fling;
            this.wayX = wayX;
            this.wayY = wayY;
            this.limitX = limitX;
            this.limitY = limitY;
            startX = state[X];
            startY = state[Y];
            setCycleDuration(Duration.seconds(Math.max(fling.computeDuration(wayX), fling.computeDuration(wayY))));
        }

        @Override
        protected void interpolate(double fraction) {
            double seconds = fraction * getCycleDuration().toSeconds();
            state[X] = Numbers.clamp(startX + fling.computePosition(wayX, seconds), -limitX, limitX);
            state[Y] = Numbers.clamp(startY + fling.computePosition(wayY, seconds), -limitY, limitY);
            place();
        }

        private Fling fling;
        private double wayX;
        private double wayY;
        private double limitX;
        private double limitY;
        private double startX;
        private double startY;

    }

    private final Region backdrop = new Region();
    private final StackPane bar = new StackPane();
    private final StackPane bottom = new StackPane();
    // the safe area of the root where the viewer was last shown, or null for none
    private Insets safeArea;
    private final Label caption = new Label();
    // the index of the photo that the current caption belongs to
    private int captionIndex;
    // the photos before, at, and after the base
    private final ImageView[] views = new ImageView[3];
    private final double[] fitWidths = new double[3];
    private final double[] fitHeights = new double[3];
    // whether the pan still has to be limited to the size of a replaced photo, and the size of the previous photo
    private boolean clampOwed;
    private double replacedWidth;
    private double replacedHeight;
    private final ObservableList<Image> images = FXCollections.observableArrayList();
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0);
    private final ObjectProperty<Node> topBar = new SimpleObjectProperty<>(this, "topBar");
    private final ObjectProperty<Node> bottomBar = new SimpleObjectProperty<>(this, "bottomBar");
    private final ObjectProperty<Callback<Integer, String>> captionFactory = new SimpleObjectProperty<>(this, "captionFactory") {
        @Override
        protected void invalidated() {
            updateCaption(true);
            place();
        }
    };
    private final ObjectProperty<Callback<Integer, Node>> overlayFactory = new SimpleObjectProperty<>(this, "overlayFactory") {
        @Override
        protected void invalidated() {
            Arrays.fill(overlayIndexes, NO_INDEX);
            updateOverlays();
            place();
        }
    };
    // the overlays of the photos before, at, and after the base, or null for none, and the index that each one was
    // created for
    private final Node[] overlays = new Node[3];
    private final int[] overlayIndexes = {NO_INDEX, NO_INDEX, NO_INDEX};
    // the press is on an overlay, so a tap belongs to the overlay
    private boolean pressOnOverlay;
    private final ObjectProperty<Callback<Integer, Node>> thumbnailLookup = new SimpleObjectProperty<>(this, "thumbnailLookup");
    // the bounds of the thumbnail in the viewer that the photo flies from or to, or null for a fade. The thumbnail is
    // hidden until the flight ends.
    private Bounds flight;
    private Node hidden;
    // the visible part of the current photo during the flight
    private final Rectangle crop = new Rectangle();
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private final InvalidationListener imageSized = obs -> {
        for (var view : views) {
            if (view.getImage() != null && isLoaded(view.getImage())) {
                removeSizeListeners(view.getImage());
            }
        }
        requestLayout();
    };
    private int base;
    private boolean selecting;

    // the current state, and the start and the end of a motion
    private final double[] state = new double[STATE];
    private final double[] from = new double[STATE];
    private final double[] to = new double[STATE];
    private final SpringTransition settle = new SpringTransition(PRECISION, this::setProgress);
    private Runnable onSettled;
    // package-private for the tests, which advance it manually
    final Glide glide = new Glide();
    // the opacity of the bars and the caption, 1 while they show
    private final SpringTransition chrome = new SpringTransition(PRECISION, value -> place());
    private boolean chromeShowing = true;
    private final Delay singleTap = new Delay(() -> setChromeShowing(!chromeShowing));
    // the scale of the photo when the viewer starts to open and when it has closed
    private double openFrom = OPEN_FROM;
    private boolean opening;
    private boolean closing;
    private boolean darkSystemBars;
    private boolean hiddenStatusBar;
    private final FocusReturn focusReturn = new FocusReturn();

    private final EventHandler<MouseEvent> onMouse = this::onMouseEvent;
    private final EventHandler<TouchEvent> onTouch = this::onTouch;
    private Mode mode = Mode.NONE;
    private double pressX = Double.NaN;
    private double pressY;
    private double pressPosition;
    private double pressPanX;
    private double pressPanY;
    private boolean caught;
    private final DragVelocity fingerX = new DragVelocity(Orientation.HORIZONTAL);
    private final DragVelocity fingerY = new DragVelocity(Orientation.VERTICAL);
    private long tapNanos;
    private double tapX;
    private double tapY;
    private boolean pinching;
    // the finger that continues to pan after a pinch, and where it was when the other finger lifted
    private int panTouch = NO_TOUCH;
    private Point2D staying;
    // the scale of the pinch without the rubber band, and the last point between the fingers
    private double pinchScale;
    private double zoomX;
    private double zoomY;
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;

    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    private final StyleableDoubleProperty spacing = new SimpleStyleableDoubleProperty(SPACING, this, "pageSpacing", DEFAULT_SPACING) {
        @Override
        protected void invalidated() {
            place();
        }
    };

    // the indexes of the values in the state
    private static final int POSITION = 0;
    private static final int SCALE = 1;
    private static final int X = 2;
    private static final int Y = 3;
    private static final int DRAG_X = 4;
    private static final int DRAG_Y = 5;
    // 0 before opening and after closing, 1 while the viewer is open
    private static final int SHOWN = 6;
    private static final int STATE = 7;
    private static final int NO_TOUCH = -1;
    // marks an overlay that was not created yet, because -1 is a valid index before the first photo
    private static final int NO_INDEX = Integer.MIN_VALUE;

    // for the progress of a motion from 0 to 1
    private static final double PRECISION = 0.001;
    private static final double ZOOMED = 1E-3;
    // The maximum zoom if the resolution of the photo is lower. It is the same as in PhotoView and about the same as in
    // Telephoto. Not measured.
    private static final double MAX_ZOOM = 3;
    private static final double DOUBLE_TAP_ZOOM = 2.5;
    // [ln of the scale] the rubber band of a pinch past a limit. Not measured.
    private static final double ZOOM_BAND = Math.log(2);
    // Android's ViewConfiguration DOUBLE_TAP_SLOP in dp. Not measured on iOS.
    private static final double DOUBLE_TAP_SLOP = 100;
    // The drag down closes the viewer if the projected path of the finger is longer than an eighth of the height. The
    // backdrop is gone at half of the height, where the photo has shrunk by a fifth. When closing, the photo moves on
    // by another third of the height. Not measured.
    private static final double DISMISS_HEIGHTS = 0.125;
    private static final double DISMISS_PROJECTION_SECONDS = 0.15;
    private static final double DISMISS_FADE_HEIGHTS = 0.5;
    private static final double DISMISS_SHRINK = 0.2;
    private static final double DISMISS_TRAVEL_HEIGHTS = 1 / 3.0;
    // The maximum height of the caption as a fraction of the height of the viewer. Longer text ends in an ellipsis. Not
    // measured.
    private static final double CAPTION_HEIGHTS = 1 / 3.0;
    // When opening, the photo grows from this scale while it fades in. When closing, it shrinks back. Not measured.
    private static final double OPEN_FROM = 0.92;
    // 20 pt between the photos on iOS. The Android theme sets 16 dp. Neither is measured.
    private static final double DEFAULT_SPACING = 20;
    private static final PseudoClass IMMERSIVE = PseudoClass.getPseudoClass("immersive");

    private static final CssMetaData<PhotoViewer, Motion.Style> MOTION = Motion.createStyleMetaData(viewer -> viewer.motion);
    private static final CssMetaData<PhotoViewer, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(viewer -> viewer.scheme);
    private static final CssMetaData<PhotoViewer, Number> SPACING = Css.createSize("-mobile-page-spacing", DEFAULT_SPACING,
            viewer -> viewer.spacing);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            MOTION, SCHEME, SPACING);

}
