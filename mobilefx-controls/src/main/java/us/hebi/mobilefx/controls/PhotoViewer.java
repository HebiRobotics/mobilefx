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
 * Photos full screen and paged sideways, after iOS Photos. It also follows Google Photos. Neither UIKit nor Compose
 * ships a photo viewer. The gestures follow Telephoto's ZoomableImage and PhotoView:
 * <ul>
 * <li>A pinch zooms around the fingers from the fit to three times or the photo's own pixels. Past those limits a
 * rubber band springs back.
 * <li>A double tap zooms into its point and back.
 * <li>A zoomed photo pans to its edges. From there the drag goes on to the next photo.
 * <li>At the fit a drag down follows the finger, shrinks the photo, and fades the backdrop ("backdrop"). Past a
 * distance or with a flick it closes the viewer, as back does.
 * <li>A tap shows or hides the app's top and bottom bars ("top-bar", "bottom-bar", :immersive while hidden) and the
 * photo's caption ("caption").
 * </ul>
 * An app's node over a photo, such as a video's play button, pages with it and takes its own taps. Over the black
 * backdrop, Android's system bars turn light on dark through {@link MobileTheme.Host#setSystemAppearance}. iOS's
 * status bar hides with the top bar through {@link MobileTheme.Host#setSystemStatusBarHidden}.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@DefaultProperty("images")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class PhotoViewer extends Region implements LayerEntry, Overlay {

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
        topBar.set(closeBar());
        bottomBar.addListener((obs, old, node) -> {
            bottom.getChildren().setAll(node == null ? List.of() : List.of(node));
            padForSafeArea();
        });
        images.addListener((ListChangeListener<Image>) this::imagesChanged);
        parentProperty().addListener(obs -> updateShowing());
        sceneProperty().addListener(obs -> updateSystemBars());
        selectedIndex.addListener((obs, old, value) -> {
            if (!selecting) {
                if (!closing && !opening) {
                    stopMotion();
                }
                rebase(clampIndex(value.intValue()));
            }
        });
        settle.setOnFinished(event -> settled());
        addEventFilter(MouseEvent.ANY, onMouse);
        addEventFilter(TouchEvent.ANY, onTouch);
        Gestures.area(this).onPinch(this::pinched);
        chrome.set(1);
        state[SHOWN] = 1;
    }

    public PhotoViewer(Collection<? extends Image> images) {
        this();
        this.images.setAll(images);
    }

    /**
     * The photos. A replaced one, such as a thumbnail replaced by the full picture once it loaded, swaps in place and
     * keeps the zoom and pan. An added or removed one shows the selected index at its fit.
     */
    public final ObservableList<Image> getImages() {
        return images;
    }

    /**
     * The photo that shows. It changes when the pager comes to rest on another one. Setting it shows that photo at once
     * at its fit.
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
     * The bar over the top edge, a close button by default, null for none. An app's own bar can add the photo's date,
     * for example. A tap on a photo shows or hides it, and it stays out of the safe area. An "n of N" counter is a
     * label in it bound to {@link #selectedIndexProperty()}.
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
     * The bar over the bottom edge, such as share and delete as both platforms' photo apps have them. Null for none,
     * the default. It shows and hides with the top bar and stays out of the safe area. The caption sits above it.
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
     * The text under the photo of an index, such as what it shows, null for none. It shows at the bottom edge
     * ("caption") above a bottom bar, and shows and hides with the top bar. Google Photos shows a description this way,
     * iOS Photos keeps it in its info panel. Asked again when the photo or the factory changes.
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
     * The node over the middle of the photo of an index, such as a play button on a video's poster, null for none. It
     * pages with its photo and hides while the photo is zoomed in or flies. It takes its own taps, while a drag from it
     * still pages. Asked again when the photos or the factory change.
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
     * The thumbnail of an index that shows a centered crop of its photo, such as a tile of the app's grid, null for
     * none. This is QLPreviewControllerDelegate's transitionViewFor. On the show the photo grows out of the tapped
     * thumbnail. On the close it shrinks into the thumbnail of the selected index. It goes from the square crop to the
     * fit and back, and the thumbnail hides while the photo flies, as iOS Photos does. Google Photos does the same.
     * Without a thumbnail on the screen, and under reduced motion, it fades.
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
     * Called once it is on its layer, before its entrance motion ends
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
     * Called once the viewer has gone, after its motion, whether back, a swipe down, or {@link #hide} hid it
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
     * Shows it over everything on the sheet layer of the {@link MobileRoot} above the node. It opens at the photo of
     * the selected index at its fit and with the top bar. The photo grows out of its thumbnail where
     * {@link #thumbnailLookupProperty()} has one. A node without a scene or root, such as one of a page that has left
     * its shell, shows nothing. A node in a scene without a root above it throws.
     *
     * @param from a node below the root, such as the thumbnail that was tapped
     */
    public void show(Node from) {
        var host = MobileRoot.host(MobileRoot.Layer.SHEET, from);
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
        var insets = Shell.safeArea(from);
        safeArea = insets == null || insets.equals(Insets.EMPTY) ? null : insets;
        padForSafeArea();
        setChromeShowing(true);
        chrome.set(1);
        rebase(clampIndex(getSelectedIndex()));
        state[DRAG_X] = 0;
        state[DRAG_Y] = 0;
        state[SHOWN] = 0;
        // Styled as it joins, since the next lines read its styled values. Its motion style decides its opening spring.
        applyCss();
        requestFocus();
        openFrom = Motion.isReduced(this) ? 1 : OPEN_FROM;
        flyFrom(base);
        target(SHOWN, 1);
        opening = true;
        settle(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.LONG, Motion.ENTER, 0, () -> {
            opening = false;
            land();
        });
        updateSystemBars();
    }

    /**
     * Shrinks it into the thumbnail of the selected index, or fades it out from where it is. Then takes it off its
     * layer.
     */
    @Override
    public void hide() {
        if (getParent() == null || closing) {
            return;
        }
        leave();
        target(SHOWN, 0);
        if (flyFrom(base)) {
            settle(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.LONG, Motion.EXIT, 0, this::remove);
            return;
        }
        settle(Motion.PHOTO_ZOOM, Motion.Token.FAST_EFFECTS, Motion.MEDIUM, Motion.EXIT, 0, this::remove);
    }

    /**
     * False once it closes, also while it leaves
     */
    @Override
    public final boolean isShowing() {
        return getParent() != null && !closing;
    }

    /**
     * Follows {@link #isShowing()}
     */
    public final ReadOnlyBooleanProperty showingProperty() {
        return overlayState.showing.getReadOnlyProperty();
    }

    private void updateShowing() {
        overlayState.update();
        updateSystemBars();
    }

    // the bars out of the safe area, the caption above a bottom bar
    private void padForSafeArea() {
        var insets = safeArea;
        Chrome.padForSafeArea(bar, insets == null ? null : new Insets(insets.getTop(), insets.getRight(), 0, insets.getLeft()));
        Chrome.padForSafeArea(bottom, insets == null ? null : new Insets(0, insets.getRight(), insets.getBottom(), insets.getLeft()));
        double below = insets == null || getBottomBar() != null ? 0 : insets.getBottom();
        Chrome.padForSafeArea(caption, insets == null ? null : new Insets(0, insets.getRight(), below, insets.getLeft()));
    }

    // the default top bar, a close button at the leading edge as Quick Look's and Google Photos' bars have it
    private Node closeBar() {
        var bar = new HBox(new IconButton(Icons.CLOSE, this::hide));
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // Light system bars over the black backdrop on Android. iOS keeps the app's status bar with the top bar and hides
    // it once the backdrop is black (:immersive), as Photos does. Only on the window's own root. An embedded viewer has
    // the app's bar above it, which follows the app. The app's appearance comes back as the viewer leaves, or as its
    // root leaves the window.
    private void updateSystemBars() {
        boolean ios = motion.get() == Motion.Scheme.IOS;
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
            MobileTheme.hideSystemStatusBar(hidden);
        }
    }

    // a screen reader announces the app's accessible text as the pane's title
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        Object pane = MobileRoot.pane(attribute, getAccessibleText());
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
        // each overlay in the middle of its photo's fit, which is the middle of the viewer. From that spot place() pages
        // and drags the overlay with the photo.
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

    // jumps a running motion to where it goes
    void finishMotion() {
        chrome.set(chromeShowing ? 1 : 0);
        if (glide.getStatus() == Animation.Status.RUNNING) {
            glide.interpolate(1);
            glide.stop();
        }
        if (settle.getStatus() == Animation.Status.RUNNING) {
            settle.set(1);
            settled();
        }
    }

    boolean isChromeShowing() {
        return chromeShowing;
    }

    // the photo of the index, also for the tests
    ImageView current() {
        return views[1];
    }

    Label caption() {
        return caption;
    }

    /* the state, as of the last pulse */

    // in photos from the first one, a fraction on the way to the next
    double getPosition() {
        return state[POSITION];
    }

    // of the current photo, 1 at its fit
    double getScale() {
        return state[SCALE];
    }

    // [px] of the current photo's middle from the viewer's middle while zoomed
    double getPanX() {
        return state[X];
    }

    double getPanY() {
        return state[Y];
    }

    // [px] of a drag that dismisses it
    double getDragY() {
        return state[DRAG_Y];
    }

    // A replaced photo swaps into its view and keeps the zoom and pan, which are relative to the fit. So a sharper
    // picture can follow a thumbnail. One of another shape keeps the pan inside its own edges, as in Photos. Anything
    // else starts over at the fit.
    private void imagesChanged(ListChangeListener.Change<? extends Image> change) {
        boolean replaced = true;
        while (change.next()) {
            replaced &= change.wasReplaced() && change.getAddedSize() == change.getRemovedSize();
        }
        Arrays.fill(overlayIndexes, NO_INDEX);
        if (!replaced) {
            rebase(clampIndex(getSelectedIndex()));
            return;
        }
        for (int k = 0; k < views.length; k++) {
            var image = imageAt(base + k - 1);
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

    // once the replaced photo has a fit, moves the pan and a motion's target inside its edges if they moved
    private void clampToReplaced() {
        if (!clampOwed || fitWidths[1] <= 0) {
            return;
        }
        clampOwed = false;
        if (fitWidths[1] == replacedWidth && fitHeights[1] == replacedHeight) {
            return;
        }
        state[X] = Numbers.clamp(state[X], -limitX(state[SCALE]), limitX(state[SCALE]));
        state[Y] = Numbers.clamp(state[Y], -limitY(state[SCALE]), limitY(state[SCALE]));
        if (settle.getStatus() == Animation.Status.RUNNING) {
            to[X] = Numbers.clamp(to[X], -limitX(to[SCALE]), limitX(to[SCALE]));
            to[Y] = Numbers.clamp(to[Y], -limitY(to[SCALE]), limitY(to[SCALE]));
        }
        if (glide.getStatus() == Animation.Status.RUNNING) {
            glide.limitX = limitX(state[SCALE]);
            glide.limitY = limitY(state[SCALE]);
        }
    }

    // the three views around the base, which becomes the index at rest
    private void rebase(int base) {
        this.base = base;
        clampOwed = false;
        state[POSITION] = base;
        state[SCALE] = 1;
        state[X] = 0;
        state[Y] = 0;
        for (int k = 0; k < views.length; k++) {
            attach(views[k], imageAt(base + k - 1));
        }
        settleOn(base);
        updateCaption(true);
        updateOverlays();
        if (getWidth() > 0) {
            fit();
            place();
        }
    }

    // The overlays of the three photos around the base, each index asked once until the photos or the factory change.
    // A new one joins in front of the photos and behind the caption and the bars. The layout centers it.
    private void updateOverlays() {
        var factory = getOverlayFactory();
        var next = new Node[overlays.length];
        var nextIndexes = new int[overlays.length];
        for (int k = 0; k < overlays.length; k++) {
            int index = base + k - 1;
            nextIndexes[k] = index;
            int known = indexOf(overlayIndexes, index);
            if (known >= 0) {
                next[k] = overlays[known];
            } else if (factory != null && imageAt(index) != null) {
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

    private static int indexOf(int[] indexes, int index) {
        for (int k = 0; k < indexes.length; k++) {
            if (indexes[k] == index) {
                return k;
            }
        }
        return -1;
    }

    private void attach(ImageView view, Image image) {
        if (view.getImage() != null) {
            unlisten(view.getImage());
        }
        view.setImage(image);
        if (image != null && !isLoaded(image)) {
            // a photo that loads in the background has no size yet
            image.widthProperty().addListener(imageSized);
            image.errorProperty().addListener(imageSized);
        }
    }

    // a loaded photo keeps its size, so a shared one keeps no viewer alive
    private static boolean isLoaded(Image image) {
        return image.getWidth() > 0 || image.isError();
    }

    private void unlisten(Image image) {
        image.widthProperty().removeListener(imageSized);
        image.errorProperty().removeListener(imageSized);
    }

    // Each photo as large as it fits, in the middle of the viewer, its zoom and pan as a scale and translation of that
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
        // how far a drag down has taken it on its way out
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
                fly(view, scale, x, y, shown);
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

    // with its photo's translation, not its scale
    private void placeOverlay(int k, boolean visible, double x, double y) {
        var node = overlays[k];
        if (node == null) {
            return;
        }
        node.setVisible(visible);
        node.setTranslateX(x);
        node.setTranslateY(y);
    }

    // The current photo between the thumbnail's crop and its place at rest with the scale and the translation, as far
    // as it showed. At the crop it covers the thumbnail and is clipped to it.
    private void fly(ImageView view, double scale, double x, double y, double shown) {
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
        // in the viewer, then in the view's own coordinates around its middle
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
     * Where the photo of the index flies from or to. That is the bounds of its thumbnail in the viewer, hidden until
     * the flight ends, where any of it shows on the screen and motion is full.
     *
     * @return false for the fade
     */
    private boolean flyFrom(int index) {
        land();
        var lookup = getThumbnailLookup();
        var image = imageAt(index);
        if (lookup == null || image == null || image.getWidth() <= 0 || !Motion.isOn(this) || Motion.isReduced(this)) {
            return false;
        }
        var thumbnail = lookup.call(index);
        if (thumbnail == null || thumbnail.getScene() != getScene() || !isOnScreen(thumbnail)) {
            return false;
        }
        flight = sceneToLocal(Nodes.sceneBounds(thumbnail));
        hidden = thumbnail;
        thumbnail.setVisible(false);
        return true;
    }

    // shows the thumbnail again, once the photo at its fit or gone no longer covers it
    private void land() {
        if (hidden != null) {
            hidden.setVisible(true);
            hidden = null;
        }
        flight = null;
    }

    // visible, with some of it inside the scene and its ancestors' clips, so not scrolled away
    private static boolean isOnScreen(Node node) {
        var scene = node.getScene();
        var bounds = Nodes.sceneBounds(node);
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

    // the text of the photo nearest to the pager, so it swaps halfway to the next one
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

    private void mouse(MouseEvent event) {
        var type = event.getEventType();
        if (panTouch != NO_TOUCH && type != MouseEvent.MOUSE_PRESSED) {
            return;
        }
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressed(event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            dragged(event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            released(event);
        }
    }

    private void pressed(MouseEvent event) {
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
        // The photo nearest to where the pager was caught becomes the base, so the drag can go on past it. Not when the
        // photo it leaves is still zoomed, which would jump to its fit.
        int nearest = (int) Math.round(state[POSITION]);
        if (caught && nearest != base && !isZoomed()) {
            double at = state[POSITION];
            rebase(nearest);
            state[POSITION] = at;
            place();
        }
        press(event.getX(), event.getY(), event.isSynthesized());
    }

    private void press(double x, double y, boolean byTouch) {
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

    private void dragged(MouseEvent event) {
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
                // up at the fit, where both apps show the photo's details
                pressX = Double.NaN;
                return;
            }
            // from where the finger left the touch slop, without a jump
            pressX = event.getX();
            pressY = event.getY();
            // the overlay releases the press, as a button in a pager does, since the drag events are the viewer's
            if (pressOnOverlay) {
                Gestures.cancelPress(this, event.getTarget(), this);
            }
        }
        event.consume();
        follow(event.getX(), event.getY());
    }

    private void follow(double x, double y) {
        long now = nanoTime.getAsLong();
        fingerX.add(now, x);
        fingerY.add(now, y);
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

    private void released(MouseEvent event) {
        if (Double.isNaN(pressX) || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        pressX = Double.NaN;
        long now = nanoTime.getAsLong();
        var was = mode;
        mode = Mode.NONE;
        if (was == Mode.NONE) {
            // A tap on an overlay is the overlay's own. One that caught the pager is no tap.
            if (pressOnOverlay && caught) {
                Gestures.cancelPress(this, event.getTarget(), this);
            }
            if (!caught) {
                if (!pressOnOverlay) {
                    tapped(event.getX(), event.getY(), now);
                }
            } else if (state[DRAG_X] != 0 || state[DRAG_Y] != 0) {
                releaseDrag(0);
            } else {
                releasePan(0, 0);
            }
            return;
        }
        event.consume();
        double vx = fingerX.lift(now, motion.get());
        double vy = fingerY.lift(now, motion.get());
        if (was == Mode.PAN) {
            releasePan(vx, vy);
        } else {
            releaseDrag(vy);
        }
    }

    // The photo moves to its edge, then the pager moves. The pager goes past the first and the last photo only on iOS,
    // as a UIScrollView's rubber band. The photo's other axis uses the rubber band where it overflows.
    private void pan(double dx, double dy) {
        double width = getWidth();
        double height = getHeight();
        double stride = width + spacing.get();
        double limitX = limitX(state[SCALE]);
        double wantedX = pressPanX + dx;
        double x = Numbers.clamp(wantedX, -limitX, limitX);
        double position = pressPosition - (wantedX - x) / stride;
        double first = base > 0 ? base - 1 : base;
        double last = base < images.size() - 1 ? base + 1 : base;
        double edge = Numbers.clamp(position, first, last);
        boolean band = motion.get() == Motion.Scheme.IOS;
        if (position != edge) {
            boolean end = edge == base;
            position = edge + (band && end ? Scrolling.rubberBand((position - edge) * stride, width) / stride : 0);
        }
        double limitY = limitY(state[SCALE]);
        double wantedY = pressPanY + dy;
        double y = Numbers.clamp(wantedY, -limitY, limitY);
        if (band && limitY > 0) {
            y += Scrolling.rubberBand(wantedY - y, height);
        }
        state[POSITION] = position;
        state[X] = x;
        state[Y] = y;
    }

    /**
     * Onto a photo when the pager moved, otherwise back inside the edges or on with the finger
     *
     * @param vx [px/s] of the finger to the right
     */
    private void releasePan(double vx, double vy) {
        double x = Numbers.clamp(state[X], -limitX(state[SCALE]), limitX(state[SCALE]));
        double y = Numbers.clamp(state[Y], -limitY(state[SCALE]), limitY(state[SCALE]));
        if (state[POSITION] != base) {
            page(vx, x, y);
        } else if (x != state[X] || y != state[Y]) {
            target(POSITION, base);
            to[X] = x;
            to[Y] = y;
            settle(Motion.BOUNCE, Motion.Token.DEFAULT_SPATIAL, Motion.PHOTO_ZOOM_VIEWS, Motion.ACCELERATE_DECELERATE, 0, null);
        } else {
            glide(vx, vy);
        }
    }

    /**
     * Moves the pager onto the photo before or after the finger, as a paged UIScrollView or CarouselSkin does, and the
     * current photo inside its edges
     */
    private void page(double vx, double x, double y) {
        double at = state[POSITION];
        double stride = getWidth() + spacing.get();
        // [photos/s] toward the next
        double velocity = -vx / stride;
        double rest = Numbers.clamp(Motion.pageTarget(motion.get(), at, velocity, stride, PagerSkin.MIN_FLING), 0, Math.max(0, images.size() - 1));
        target(POSITION, rest);
        to[X] = x;
        to[Y] = y;
        int next = (int) rest;
        Spring spring = motion.get() == Motion.Scheme.IOS ? Motion.PHOTO_PAGE : Motion.PHOTO_PAGE_COMPOSE;
        settle(spring, null, Duration.ZERO, null, rest == at ? 0 : velocity / (rest - at), next == base ? null : () -> rebase(next));
    }

    // Glides with the platform's fling of a page and stops at the edges
    private void glide(double vx, double vy) {
        boolean android = motion.get() == Motion.Scheme.ANDROID;
        Fling fling = android ? Motion.SCROLL_SPLINE : Motion.SCROLL_DECAY;
        double min = android ? Motion.SCROLL_SPLINE_MIN : Motion.SCROLL_DECAY_MIN;
        double limitX = limitX(state[SCALE]);
        double limitY = limitY(state[SCALE]);
        double wayX = limitX > 0 && Math.abs(vx) > min ? fling.distance(vx) : 0;
        double wayY = limitY > 0 && Math.abs(vy) > min ? fling.distance(vy) : 0;
        if (wayX == 0 && wayY == 0) {
            return;
        }
        glide.start(fling, wayX, wayY, limitX, limitY);
        if (!Motion.isOn(this)) {
            glide.interpolate(1);
            return;
        }
        glide.playFromStart();
    }

    // Closes past a distance or with a flick down, judged by the finger's projected path. Otherwise back to the fit.
    private void releaseDrag(double vy) {
        double dy = state[DRAG_Y];
        if (dy + vy * DISMISS_PROJECTION_SECONDS > getHeight() * DISMISS_HEIGHTS) {
            leave();
            target(SHOWN, 0);
            // from where the finger left it into the thumbnail
            if (flyFrom(base)) {
                settle(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.LONG, Motion.EXIT, 0, this::remove);
                return;
            }
            // on in the finger's direction while it fades
            to[DRAG_Y] = dy + Math.signum(dy) * getHeight() * DISMISS_TRAVEL_HEIGHTS;
            double velocity = to[DRAG_Y] == dy ? 0 : vy / (to[DRAG_Y] - dy);
            settle(Motion.PHOTO_ZOOM, Motion.Token.FAST_SPATIAL, Motion.MEDIUM, Motion.EXIT, Math.max(0, velocity), this::remove);
            return;
        }
        target(DRAG_X, 0);
        to[DRAG_Y] = 0;
        settle(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.PHOTO_ZOOM_VIEWS, Motion.ACCELERATE_DECELERATE,
                dy == 0 ? 0 : vy / -dy, null);
    }

    // A second tap within Android's double-tap timeout and slop zooms. A single tap waits as long for it.
    private void tapped(double x, double y, long now) {
        if (singleTap.isPending() && now - tapNanos <= Gestures.DOUBLE_TAP.toMillis() * 1_000_000
                && Math.hypot(x - tapX, y - tapY) <= DOUBLE_TAP_SLOP) {
            singleTap.stop();
            doubleTapped(x, y);
            return;
        }
        tapNanos = now;
        tapX = x;
        tapY = y;
        singleTap.start(Gestures.DOUBLE_TAP);
    }

    // Into the tapped point to fill the viewer or to 2.5 times, whichever is more, up to the maximum. Or back to the
    // fit.
    private void doubleTapped(double x, double y) {
        if (fitWidths[1] <= 0) {
            return;
        }
        double scale = state[SCALE];
        if (isZoomed()) {
            zoomTo(1, 0, 0);
            return;
        }
        double fill = Math.max(getWidth() / fitWidths[1], getHeight() / fitHeights[1]);
        double zoom = Math.min(maxScale(), Math.max(DOUBLE_TAP_ZOOM, fill));
        double cx = x - getWidth() / 2;
        double cy = y - getHeight() / 2;
        zoomTo(zoom, cx - (cx - state[X]) * zoom / scale, cy - (cy - state[Y]) * zoom / scale);
    }

    private void zoomTo(double scale, double x, double y) {
        target(SCALE, scale);
        to[X] = Numbers.clamp(x, -limitX(scale), limitX(scale));
        to[Y] = Numbers.clamp(y, -limitY(scale), limitY(scale));
        settle(Motion.PHOTO_ZOOM, Motion.Token.DEFAULT_SPATIAL, Motion.PHOTO_ZOOM_VIEWS, Motion.ACCELERATE_DECELERATE, 0, null);
    }

    /* two fingers: the pinch */

    // A second finger or a trackpad's pinch takes over from a pan or a page. A drag down keeps the first finger. The
    // fingers' middle moves the photo and their spread scales it at once, as in a UIScrollView.
    private void pinched(Gestures.Pinch pinch) {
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
            handOver();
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

    // A finger that stays pans on from where it is, by its touches. JavaFX's mouse follows only the first finger down,
    // and on iOS no finger after that one lifted. A zoom that springs back keeps it still.
    private void handOver() {
        if (panTouch == NO_TOUCH) {
            return;
        }
        if (settle.getStatus() == Animation.Status.RUNNING) {
            panTouch = NO_TOUCH;
            return;
        }
        press(staying.getX(), staying.getY(), true);
        mode = Mode.PAN;
    }

    // Before Gestures sees the touch. The touch that leaves a pinch with a single finger, handed over by the pinch's
    // end.
    private void touched(TouchEvent event) {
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
                follow(point.getX(), point.getY());
            } else if (point.getState() == TouchPoint.State.RELEASED) {
                panTouch = NO_TOUCH;
                pressX = Double.NaN;
                mode = Mode.NONE;
                long now = nanoTime.getAsLong();
                releasePan(fingerX.lift(now, motion.get()), fingerY.lift(now, motion.get()));
            }
        }
    }

    // the point under the fingers stays under them, also when they move
    private void zoom(double x, double y) {
        double scale = banded(pinchScale);
        double cx = x - getWidth() / 2;
        double cy = y - getHeight() / 2;
        double before = zoomX - getWidth() / 2;
        double above = zoomY - getHeight() / 2;
        state[X] = cx - (before - state[X]) * scale / state[SCALE];
        state[Y] = cy - (above - state[Y]) * scale / state[SCALE];
        state[SCALE] = scale;
        place();
    }

    // Past the fit or the maximum the scale follows UIScrollView's rubber band on its logarithm
    private double banded(double scale) {
        double max = maxScale();
        if (scale > max) {
            return max * Math.exp(Scrolling.rubberBand(Math.log(scale / max), ZOOM_BAND));
        }
        if (scale < 1) {
            return Math.exp(Scrolling.rubberBand(Math.log(scale), ZOOM_BAND));
        }
        return scale;
    }

    // back within the fit and the maximum around the fingers' last point, and back inside the edges
    private void settleZoom() {
        double scale = state[SCALE];
        double rest = Numbers.clamp(scale, 1, maxScale());
        double cx = zoomX - getWidth() / 2;
        double cy = zoomY - getHeight() / 2;
        double x = rest == scale ? state[X] : cx - (cx - state[X]) * rest / scale;
        double y = rest == scale ? state[Y] : cy - (cy - state[Y]) * rest / scale;
        if (rest == scale && x == Numbers.clamp(x, -limitX(rest), limitX(rest)) && y == Numbers.clamp(y, -limitY(rest), limitY(rest))) {
            return;
        }
        zoomTo(rest, x, y);
    }

    /* motion */

    // a target of the motion, the rest as it is
    private void target(int index, double value) {
        System.arraycopy(state, 0, to, 0, STATE);
        to[index] = value;
    }

    /**
     * Moves the state to the target. iOS uses its spring, Android the spring of the token. With the Views scheme or
     * without a token, both use the Android spring, or the duration and curve for the Views scheme.
     *
     * @param velocity of the progress from 0 to 1 at the start [1/s]
     * @param end      when it arrived, null for nothing
     */
    private void settle(Spring ios, Motion.Token token, Duration views, Interpolator viewsCurve, double velocity, Runnable end) {
        stopMotion();
        System.arraycopy(state, 0, from, 0, STATE);
        onSettled = end;
        settle.set(0);
        if (!Motion.isOn(this)) {
            settle.set(1);
            settled();
            return;
        }
        Spring spring = motion.get() == Motion.Scheme.IOS ? ios : token != null ? token.spring(scheme.get(), this) : ios;
        if (spring != null) {
            settle.animateTo(spring, 1, velocity);
        } else {
            settle.animateTo(1, views, viewsCurve);
        }
        if (settle.getStatus() != Animation.Status.RUNNING) {
            settled();
        }
    }

    private void progress(double p) {
        for (int i = 0; i < STATE; i++) {
            state[i] = from[i] + (to[i] - from[i]) * p;
        }
        updateCaption(false);
        place();
    }

    private void settled() {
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

    // the page underneath takes taps while it is on its way out
    private void leave() {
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
                unlisten(view.getImage());
            }
        }
        closing = false;
        setMouseTransparent(false);
        land();
        if (getParent() instanceof MobileRoot.LayerRegion host) {
            host.children().remove(this);
            focusReturn.restore(host, motion.get());
        }
        focusReturn.clear();
        overlayState.fireHidden();
    }

    // UIKit's bars fade with the tap, and on iOS the backdrop goes black behind them (:immersive). Not measured.
    private void setChromeShowing(boolean showing) {
        chromeShowing = showing;
        pseudoClassStateChanged(IMMERSIVE, !showing);
        bar.setMouseTransparent(!showing);
        bottom.setMouseTransparent(!showing);
        updateSystemBars();
        if (Motion.isOn(this)) {
            chrome.animateTo(showing ? 1 : 0, Motion.PHOTO_CHROME, Interpolator.EASE_BOTH);
        } else {
            chrome.set(showing ? 1 : 0);
        }
    }

    private void settleOn(int value) {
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

    // three times the fit or one pixel of the photo on one of the screen's, whichever is more
    private double maxScale() {
        var image = views[1].getImage();
        if (image == null || fitWidths[1] <= 0) {
            return MAX_ZOOM;
        }
        var window = getScene() == null ? null : getScene().getWindow();
        double outputScale = window == null ? 1 : window.getOutputScaleX();
        return Math.max(MAX_ZOOM, image.getWidth() / (fitWidths[1] * outputScale));
    }

    // [px] how far the current photo's middle may move from the viewer's, 0 where it fits
    private double limitX(double scale) {
        return Math.max(0, (fitWidths[1] * scale - getWidth()) / 2);
    }

    private double limitY(double scale) {
        return Math.max(0, (fitHeights[1] * scale - getHeight()) / 2);
    }

    private int clampIndex(int value) {
        return Math.max(0, Math.min(images.size() - 1, value));
    }

    private Image imageAt(int i) {
        return i >= 0 && i < images.size() ? images.get(i) : null;
    }

    private enum Mode {NONE, PAN, DISMISS}

    /**
     * Moves the current photo's pan along the platform's fling on both axes, each stopped at its edge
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
            setCycleDuration(Duration.seconds(Math.max(fling.seconds(wayX), fling.seconds(wayY))));
        }

        @Override
        protected void interpolate(double fraction) {
            double seconds = fraction * getCycleDuration().toSeconds();
            state[X] = Numbers.clamp(startX + fling.position(wayX, seconds), -limitX, limitX);
            state[Y] = Numbers.clamp(startY + fling.position(wayY, seconds), -limitY, limitY);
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
    // of the root it last showed on, null for none
    private Insets safeArea;
    private final Label caption = new Label();
    // the photo whose text the caption has
    private int captionIndex;
    // the photos before, at and after the base
    private final ImageView[] views = new ImageView[3];
    private final double[] fitWidths = new double[3];
    private final double[] fitHeights = new double[3];
    // the current photo's fit before it was replaced, until the new one has a fit of its own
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
    // the overlays of the photos before, at and after the base, null for none, and the index each was asked for
    private final Node[] overlays = new Node[3];
    private final int[] overlayIndexes = {NO_INDEX, NO_INDEX, NO_INDEX};
    // the press is on an overlay, whose own tap it is
    private boolean pressOnOverlay;
    private final ObjectProperty<Callback<Integer, Node>> thumbnailLookup = new SimpleObjectProperty<>(this, "thumbnailLookup");
    // the thumbnail the photo flies from or to in the viewer, hidden until the flight ends, null for the fade
    private Bounds flight;
    private Node hidden;
    // the current photo's part that shows while it flies
    private final Rectangle crop = new Rectangle();
    private final OverlayState overlayState = new OverlayState(this, this::isShowing);
    private final InvalidationListener imageSized = obs -> {
        for (var view : views) {
            if (view.getImage() != null && isLoaded(view.getImage())) {
                unlisten(view.getImage());
            }
        }
        requestLayout();
    };
    private int base;
    private boolean selecting;

    // where it is, and where a motion goes from and to
    private final double[] state = new double[STATE];
    private final double[] from = new double[STATE];
    private final double[] to = new double[STATE];
    private final SpringTransition settle = new SpringTransition(PRECISION, this::progress);
    private Runnable onSettled;
    // package-private for the tests, which play it by hand
    final Glide glide = new Glide();
    // the top bar's opacity, 1 while it shows
    private final SpringTransition chrome = new SpringTransition(PRECISION, value -> place());
    private boolean chromeShowing = true;
    private final Delay singleTap = new Delay(() -> setChromeShowing(!chromeShowing));
    // the scale of the photo at the start of the show and the end of a close
    private double openFrom = OPEN_FROM;
    private boolean opening;
    private boolean closing;
    private boolean darkSystemBars;
    private boolean hiddenStatusBar;
    private final FocusReturn focusReturn = new FocusReturn();

    private final EventHandler<MouseEvent> onMouse = this::mouse;
    private final EventHandler<TouchEvent> onTouch = this::touched;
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
    // the finger that pans on after a pinch, where it was when the other one lifted
    private int panTouch = NO_TOUCH;
    private Point2D staying;
    // the fingers' scale without the rubber band and their last point
    private double pinchScale;
    private double zoomX;
    private double zoomY;
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;

    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private final StyleableDoubleProperty spacing = new SimpleStyleableDoubleProperty(SPACING, this, "pageSpacing", DEFAULT_SPACING) {
        @Override
        protected void invalidated() {
            place();
        }
    };

    // the state's parts
    private static final int POSITION = 0;
    private static final int SCALE = 1;
    private static final int X = 2;
    private static final int Y = 3;
    private static final int DRAG_X = 4;
    private static final int DRAG_Y = 5;
    // 0 before the show and after the close, 1 while it shows
    private static final int SHOWN = 6;
    private static final int STATE = 7;
    private static final int NO_TOUCH = -1;
    // of an overlay not asked for, as the index before the first photo is one
    private static final int NO_INDEX = Integer.MIN_VALUE;

    // of the progress of a motion
    private static final double PRECISION = 0.001;
    private static final double ZOOMED = 1E-3;
    // the maximum where the photo's own pixels allow less, PhotoView's and about Telephoto's. Not measured.
    private static final double MAX_ZOOM = 3;
    private static final double DOUBLE_TAP_ZOOM = 2.5;
    // [ln of the scale] the rubber band of a pinch past a limit, not measured
    private static final double ZOOM_BAND = Math.log(2);
    // Android's ViewConfiguration DOUBLE_TAP_SLOP in dp. Not measured on iOS.
    private static final double DOUBLE_TAP_SLOP = 100;
    // The drag down, not measured. It closes when the finger's projected path reaches past an eighth of the height. The
    // backdrop is gone at half the height, where the photo has shrunk by a fifth. A close goes on a further third.
    private static final double DISMISS_HEIGHTS = 0.125;
    private static final double DISMISS_PROJECTION_SECONDS = 0.15;
    private static final double DISMISS_FADE_HEIGHTS = 0.5;
    private static final double DISMISS_SHRINK = 0.2;
    private static final double DISMISS_TRAVEL_HEIGHTS = 1 / 3.0;
    // the caption's maximum, of the viewer's height, before its text ends in an ellipsis. Not measured.
    private static final double CAPTION_HEIGHTS = 1 / 3.0;
    // A show grows the photo from this scale while it fades in, a close shrinks it back. Not measured.
    private static final double OPEN_FROM = 0.92;
    // iOS's 20 pt between the photos, Android's 16 dp in the theme. Neither measured.
    private static final double DEFAULT_SPACING = 20;
    private static final PseudoClass IMMERSIVE = PseudoClass.getPseudoClass("immersive");

    private static final CssMetaData<PhotoViewer, Motion.Scheme> MOTION = Motion.styleMetaData(viewer -> viewer.motion);
    private static final CssMetaData<PhotoViewer, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(viewer -> viewer.scheme);
    private static final CssMetaData<PhotoViewer, Number> SPACING = Css.size("-mobile-page-spacing", DEFAULT_SPACING,
            viewer -> viewer.spacing);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(Region.getClassCssMetaData(),
            MOTION, SCHEME, SPACING);

}
