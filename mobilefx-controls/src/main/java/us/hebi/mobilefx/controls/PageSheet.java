package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows a page above the app, see {@link MobileRoot#showSheet}. The page is in a separate {@link Shell} inside a card
 * ("sheet-card") above a scrim. The size of the root decides where the card goes: over the whole root, up to the status
 * bar, or in the middle. The page stays in the same shell when the size changes.
 * <p>
 * Similar to a navigation controller in a page sheet in UIKit, or in a form sheet if the window is wide.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
final class PageSheet extends FullScreenCover {

    private enum Placement {FULL_SCREEN, FULL_WIDTH, CENTERED}

    static void show(MobileRoot root, Page page, Runnable onHidden) {
        for (Node node : root.getLayer(MobileRoot.Layer.FULL_SCREEN).copyChildren()) {
            if (node instanceof PageSheet previous && previous.page == page) {
                if (previous.isShowing()) {
                    previous.onHidden = onHidden;
                    return;
                }
                // the previous sheet is still closing
                previous.progress.stop();
                previous.remove();
                // the onHidden of the previous sheet may have shown the page again already
                show(root, page, onHidden);
                return;
            }
        }
        root.closeForNavigation();
        var sheet = new PageSheet(root, page);
        sheet.onHidden = onHidden;
        sheet.showOnRoot(null);
    }

    /**
     * Whether the shell was created by a page sheet
     */
    static boolean isInSheet(Shell shell) {
        return shell.getParent() != null && shell.getParent().getParent() instanceof PageSheet;
    }

    private PageSheet(MobileRoot root, Page page) {
        super(root, new StackPane());
        this.page = page;
        getStyleClass().add("page-sheet");
        card.getStyleClass().add("sheet-card");
        getChildren().addFirst(scrim);

        first = page instanceof ListDetailPage split ? split.getList() : page;
        // a back button may be left from a push in another shell
        Shell.clearBackButton(first);
        if (first.getTopAppBar().getNavigationIcon() == null) {
            first.getTopAppBar().setNavigationIcon(closeButton);
        }
        shell = new Shell(page);
        // the values of the page below, because a sheet in UIKit and a dialog in Compose do not change them either
        shell.setOrientationLock(MobileTheme.getAppliedOrientationLock());
        shell.setKeepScreenOn(MobileTheme.isKeepingScreenOn());
        card.getChildren().add(shell);
        shell.safeAreaProperty().bind(Bindings.createObjectBinding(this::computeShellSafeArea, placement, MobileTheme.systemSafeAreaProperty()));
        // the top edge of the card also depends on the status bar
        shell.safeAreaProperty().addListener((InvalidationListener) obs -> requestLayout());

        // listeners, so the pseudo-classes change before the CSS pass of the pulse
        root.widthProperty().addListener(resized);
        root.heightProperty().addListener(resized);
        root.keyboardOverlapProperty().addListener(keyboard);
        // the clip uses the corner radius of the stylesheet
        card.backgroundProperty().addListener(obs -> updateClip());
        // At rest, a top app bar with a surface has the round corners. Without one, or while pages slide, the content
        // would fill the corners, so the card needs a clip.
        var sliding = shell.createSlidingBinding();
        var chrome = shell.currentPageProperty().flatMap(Page::chromeVisibleProperty).orElse(true);
        var bar = shell.currentPageProperty().flatMap(Page::topAppBarVisibleProperty).orElse(true);
        var transparent = shell.currentPageProperty().flatMap(Page::topAppBarTransparentProperty).orElse(false);
        clipped = Bindings.createBooleanBinding(() -> sliding.get() || !chrome.getValue() || !bar.getValue() || transparent.getValue(),
                sliding, chrome, bar, transparent);
        clipped.addListener(obs -> {
            pseudoClassStateChanged(RESTING, !clipped.get());
            updateClip();
        });
        pseudoClassStateChanged(RESTING, !clipped.get());
        updatePlacement();

        addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
        addEventFilter(Gestures.CANCELED, this::onCanceled);
    }

    Page getPage() {
        return page;
    }

    @Override
    boolean isFullyShown() {
        return isFullScreen() && super.isFullyShown();
    }

    @Override
    Region getMovingNode() {
        return card;
    }

    @Override
    void remove() {
        super.remove();
        root.widthProperty().removeListener(resized);
        root.heightProperty().removeListener(resized);
        root.keyboardOverlapProperty().removeListener(keyboard);
        releaseScrollers();
        clipped.dispose();
        shell.safeAreaProperty().unbind();
        shell.releasePages();
        if (first.getTopAppBar().getNavigationIcon() == closeButton) {
            first.getTopAppBar().setNavigationIcon(null);
        }
        if (onHidden != null) {
            onHidden.run();
        }
    }

    private boolean isMaterial() {
        return root.getMotion().isAndroid();
    }

    private boolean isFullScreen() {
        return placement.get() == Placement.FULL_SCREEN;
    }

    private boolean isFullWidth() {
        return placement.get() == Placement.FULL_WIDTH;
    }

    private boolean isCentered() {
        return placement.get() == Placement.CENTERED;
    }

    private void updatePlacement() {
        boolean wide = root.getWidth() >= Shell.MEDIUM_WIDTH;
        boolean covers = root.getHeight() < Shell.RAIL_HEIGHT || !wide && isMaterial();
        placement.set(covers ? Placement.FULL_SCREEN : wide ? Placement.CENTERED : Placement.FULL_WIDTH);
        pseudoClassStateChanged(FULL_WIDTH, isFullWidth());
        pseudoClassStateChanged(CENTERED, isCentered());
        scrim.setVisible(!covers);
        // without a max size, the shell takes the size class from the scene
        double max = covers ? Double.MAX_VALUE : Region.USE_PREF_SIZE;
        card.setMaxSize(max, max);
        root.updateCoveredVisibility();
        requestLayout();
    }

    // the part of the system safe area that the shell reaches, or null if it is unknown
    private Insets computeShellSafeArea() {
        var system = MobileTheme.getSystemSafeArea();
        return switch (placement.get()) {
            case FULL_SCREEN -> system;
            case FULL_WIDTH -> system == null ? null : new Insets(0, 0, system.getBottom(), 0);
            case CENTERED -> Insets.EMPTY;
        };
    }

    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        double width = getWidth();
        double height = getHeight();
        if (isFullWidth()) {
            height -= getTopEdge();
        } else if (isCentered()) {
            width = snapSizeX(Math.min(isMaterial() ? DIALOG_WIDTH : ModalSheet.FORM_WIDTH, width - 2 * ModalSheet.FORM_MARGIN));
            height = snapSizeY(Math.min(ModalSheet.FORM_HEIGHT, height - 2 * ModalSheet.FORM_MARGIN));
        }
        card.resizeRelocate(snapPositionX((getWidth() - width) / 2), computeCardTop(height), width, height);
        updateClip();
        // a new placement or height changes the distance to the hidden position
        place(progress.getValue());
    }

    private double getTopEdge() {
        var system = MobileTheme.getSystemSafeArea();
        return system == null ? 0 : system.getTop();
    }

    // [px] a card in the middle moves up as far as the keyboard needs, like the card of a form sheet
    private double computeCardTop(double height) {
        double middle = (getHeight() - height) / 2;
        return switch (placement.get()) {
            case FULL_SCREEN -> 0;
            case FULL_WIDTH -> getTopEdge();
            case CENTERED -> snapPositionY(Math.min(middle,
                    Math.max(ModalSheet.FORM_KEYBOARD_TOP, getHeight() - root.getKeyboardOverlap() - height)));
        };
    }

    // Clips the pages to the round corners. A sheet with the full width leaves the corners to the stylesheet while it
    // is :resting, because the clip costs an offscreen pass per frame.
    private void updateClip() {
        double radius = 0;
        boolean clips = isCentered() || isFullWidth() && clipped.get();
        if (clips && card.getBackground() != null && !card.getBackground().getFills().isEmpty()) {
            radius = card.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius();
        }
        if (radius <= 0) {
            card.setClip(null);
            return;
        }
        corners.setWidth(card.getWidth());
        corners.setHeight(card.getHeight() + (isFullWidth() ? radius : 0));
        corners.setArcWidth(2 * radius);
        corners.setArcHeight(2 * radius);
        card.setClip(corners);
    }

    // On Android a card in the middle grows like the card of SceneDialog, and only fades out. In all other cases the
    // card moves like a full-screen cover.
    @Override
    void place(double shown) {
        double clamped = Math.clamp(shown, 0, 1);
        boolean covers = isFullScreen();
        boolean grows = isMaterial() && !covers && !fades && isShowing();
        double scale = grows ? SceneDialog.MATERIAL_FROM + (1 - SceneDialog.MATERIAL_FROM) * clamped : 1;
        scrim.setOpacity(clamped);
        card.setOpacity(isMaterial() || fades ? clamped : 1);
        card.setScaleX(scale);
        card.setScaleY(scale);
        double way = fades ? 0 : !isMaterial() ? getHideDistance() : covers ? getHeight() * MATERIAL_SLIDE : 0;
        // on whole pixels, because lines of 1 px flicker otherwise
        card.setTranslateY(card.snapPositionY((1 - shown) * way));
    }

    // [px] from the place of the card to below the screen
    private double getHideDistance() {
        return Math.max(1, root.getHeight() - card.getLayoutY());
    }

    // on iOS a drag down closes the sheet, unless it covers the whole window
    private boolean isDraggable() {
        return isShowing() && !isMaterial() && !isFullScreen();
    }

    // A drag down on a scroller that is at the top moves the sheet. A scroller that already has a pull handler keeps
    // it, such as the one of a PullToRefresh. A drag beside a scroller, such as on the top app bar, moves the sheet
    // directly.
    private void onMousePressed(MouseEvent event) {
        releaseScrollers();
        start = Double.NaN;
        if (event.getButton() != MouseButton.PRIMARY || !isDraggable() || event.getTarget() == scrim) {
            return;
        }
        boolean scrolls = false;
        for (Node node = (Node) event.getTarget(); node != card && node != null; node = node.getParent()) {
            var scroller = node instanceof ListView<?> list && list.getSkin() instanceof ScrollingListViewSkin<?> skin
                    ? skin.getFlow() : node;
            if (scroller.hasProperties() && scroller.getProperties().get(Scrolling.class) instanceof FingerScroller scrolling
                    && !scrolling.isHorizontal()) {
                scrolls = true;
                if (scrolling.getPull() == null) {
                    scrollers.add(scrolling.setPullHandler(pull));
                }
            }
        }
        if (!scrolls && !Scrolling.isClaimed((Node) event.getTarget(), card, false)) {
            start = event.getSceneY();
            startX = event.getSceneX();
            pressNanos = ControlClock.nanos();
            dragging = false;
            finger.press(pressNanos, start, event.isSynthesized());
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (Double.isNaN(start)) {
            return;
        }
        double down = event.getSceneY() - start;
        if (!dragging) {
            if (Math.abs(down) <= Gestures.TOUCH_SLOP || Math.abs(down) < Math.abs(event.getSceneX() - startX)) {
                return;
            }
            if (Gestures.isKeptByControl(event.getTarget(), card, ControlClock.nanos() - pressNanos)) {
                start = Double.NaN;
                return;
            }
            dragging = true;
            Gestures.cancelPress(this, event.getTarget(), card);
        }
        finger.addSample(ControlClock.nanos(), event.getSceneY());
        pull.onPulled(Math.max(0, down));
    }

    private void onMouseReleased(MouseEvent event) {
        if (!Double.isNaN(start) && dragging) {
            pull.onReleased(Math.max(0, event.getSceneY() - start), finger.getReleaseVelocity(ControlClock.nanos(), Motion.Style.IOS));
        }
        start = Double.NaN;
    }

    private void onCanceled(Event event) {
        if (!Double.isNaN(start) && !Gestures.isCanceling(this)) {
            if (dragging) {
                pull.onCanceled(0);
            }
            start = Double.NaN;
        }
    }

    private void releaseScrollers() {
        scrollers.forEach(scrolling -> scrolling.removePullHandler(pull));
        scrollers.clear();
    }

    private final FingerScroller.PullHandler pull = new FingerScroller.PullHandler() {

        @Override
        public void onPulled(double pixels) {
            if (!isShowing()) {
                return;
            }
            if (Double.isNaN(origin)) {
                // if the card is still moving, the drag continues from the current position
                progress.stop();
                // the card also follows the finger with cross-fade, like a bottom sheet
                fades = false;
                origin = (1 - progress.getValue()) * getHideDistance();
            }
            if (pixels <= 0) {
                // the finger is back above the start of the drag, so the content scrolls from here on
                onCanceled(0);
                return;
            }
            progress.setValue(1 - (origin + pixels) / getHideDistance());
        }

        @Override
        public void onReleased(double pixels, double pixelsPerSecond) {
            if (!isShowing()) {
                return;
            }
            double down = (Double.isNaN(origin) ? 0 : origin) + pixels;
            origin = Double.NaN;
            if (ModalSheet.computeSettleOffset(null, new double[]{0}, getHideDistance(), down, pixelsPerSecond) > 0) {
                hide(-pixelsPerSecond / getHideDistance());
            } else {
                animateIntoPlace(-pixelsPerSecond / getHideDistance());
            }
        }

        @Override
        public void onCanceled(double pixels) {
            origin = Double.NaN;
            if (isShowing()) {
                animateIntoPlace(0);
            }
        }

        // [px] how far the card was below its place at the start of the drag, NaN without a drag
        private double origin = Double.NaN;

    };

    @Override
    void hide() {
        if (!isShowing()) {
            return;
        }
        // read again, because a drag may have turned the cross-fade off
        fades = Motion.isCrossFade(this);
        super.hide();
    }

    private final Page page;
    // null for none
    private Runnable onHidden;
    // the page with the close button
    private final Page first;
    private final Shell shell;
    // whether the pages have to be clipped while the sheet has the full width
    private final BooleanBinding clipped;
    private final StackPane card = (StackPane) getContent();
    private final Region scrim = Scrims.create(this::hide);
    private final Rectangle corners = new Rectangle();
    private final IconButton closeButton = new IconButton(Icons.CLOSE, () -> hide());
    private final ObjectProperty<Placement> placement = new SimpleObjectProperty<>(this, "placement", Placement.FULL_SCREEN);
    private final InvalidationListener resized = obs -> updatePlacement();
    // immediately, because the shell uses the position of the card to pad the pages for the keyboard
    private final InvalidationListener keyboard = obs -> card.setLayoutY(computeCardTop(card.getHeight()));

    // the scrollers that have the pull handler until the next press
    private final List<FingerScroller> scrollers = new ArrayList<>();
    // [scene px] of a press beside a scroller, NaN without one
    private double start = Double.NaN;
    private double startX;
    private long pressNanos;
    private boolean dragging;
    private final DragVelocity finger = new DragVelocity(Orientation.VERTICAL);

    // DialogMaxWidth in Compose (AlertDialog.kt:411, androidx 0fdef378). Compose has no height for a page, so the
    // height and the margins are the ones of the form sheet in UIKit.
    private static final double DIALOG_WIDTH = 560;
    private static final PseudoClass FULL_WIDTH = PseudoClass.getPseudoClass("full-width");
    private static final PseudoClass CENTERED = PseudoClass.getPseudoClass("centered");
    private static final PseudoClass RESTING = PseudoClass.getPseudoClass("resting");

}
