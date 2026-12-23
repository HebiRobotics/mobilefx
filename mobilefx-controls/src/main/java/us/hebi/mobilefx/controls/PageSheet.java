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
 * A page over the app from {@link MobileRoot#showSheet}, as UIKit's page sheet of a navigation controller, in a wide window its
 * form sheet. The page's shell sits in one card ("sheet-card") over a scrim. The card's place follows the root's size: the whole window, up to the status
 * bar, or in the middle. So the page stays in its shell as the window changes.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
final class PageSheet extends FullScreenCover {

    private enum Form {FULL_SCREEN, BOTTOM, CENTERED}

    static void show(MobileRoot root, Page page, Runnable onHidden) {
        for (Node node : root.getLayer(MobileRoot.Layer.FULL_SCREEN).snapshot()) {
            if (node instanceof PageSheet previous && previous.page == page) {
                if (previous.isShowing()) {
                    previous.onHidden = onHidden;
                    return;
                }
                // still on its way out
                previous.progress.stop();
                previous.remove();
                // its onHidden may have shown the page already
                show(root, page, onHidden);
                return;
            }
        }
        root.closeForNavigation();
        var sheet = new PageSheet(root, page);
        sheet.onHidden = onHidden;
        sheet.join(null);
    }

    /**
     * Whether the shell is the one that a sheet made for its page
     */
    static boolean holds(Shell shell) {
        return shell.getParent() != null && shell.getParent().getParent() instanceof PageSheet;
    }

    private PageSheet(MobileRoot root, Page page) {
        super(root, new StackPane());
        this.page = page;
        getStyleClass().add("page-sheet");
        card.getStyleClass().add("sheet-card");
        getChildren().addFirst(scrim);

        first = page instanceof ListDetailPage split ? split.getList() : page;
        // one left from a push in another shell
        Shell.clearBackButton(first);
        if (first.getTopAppBar().getNavigation() == null) {
            first.getTopAppBar().setNavigation(closeButton);
        }
        shell = new Shell(page);
        // what the page below asks for, as a sheet in UIKit and a dialog in Compose leave both alone
        shell.setOrientationLock(MobileTheme.getAppliedOrientationLock());
        shell.setKeepScreenOn(MobileTheme.isAppliedKeepScreenOn());
        card.getChildren().add(shell);
        shell.safeAreaProperty().bind(Bindings.createObjectBinding(this::shellSafeArea, form, MobileTheme.systemSafeAreaProperty()));
        // also for the status bar above it
        shell.safeAreaProperty().addListener((InvalidationListener) obs -> requestLayout());

        // before the pulse's CSS pass
        root.widthProperty().addListener(resized);
        root.heightProperty().addListener(resized);
        root.keyboardOverlapProperty().addListener(keyboard);
        // the clip has the corners of the stylesheet
        card.backgroundProperty().addListener(obs -> clip());
        // a page's content fills the corners where no top app bar with a surface is above it
        var sliding = shell.sliding();
        var chrome = shell.currentPageProperty().flatMap(Page::chromeVisibleProperty).orElse(true);
        var bar = shell.currentPageProperty().flatMap(Page::topAppBarVisibleProperty).orElse(true);
        var transparent = shell.currentPageProperty().flatMap(Page::topAppBarTransparentProperty).orElse(false);
        cuts = Bindings.createBooleanBinding(() -> sliding.get() || !chrome.getValue() || !bar.getValue() || transparent.getValue(),
                sliding, chrome, bar, transparent);
        cuts.addListener(obs -> {
            pseudoClassStateChanged(RESTING, !cuts.get());
            clip();
        });
        pseudoClassStateChanged(RESTING, !cuts.get());
        followRoot();

        addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
        addEventFilter(Gestures.CANCELED, this::canceled);
    }

    Page getPage() {
        return page;
    }

    @Override
    boolean covers() {
        return form.get() == Form.FULL_SCREEN && super.covers();
    }

    @Override
    Region moving() {
        return card;
    }

    @Override
    void remove() {
        super.remove();
        root.widthProperty().removeListener(resized);
        root.heightProperty().removeListener(resized);
        root.keyboardOverlapProperty().removeListener(keyboard);
        releaseScrollers();
        cuts.dispose();
        shell.safeAreaProperty().unbind();
        shell.release();
        if (first.getTopAppBar().getNavigation() == closeButton) {
            first.getTopAppBar().setNavigation(null);
        }
        if (onHidden != null) {
            onHidden.run();
        }
    }

    private boolean isMaterial() {
        return root.getMotion() == Motion.Scheme.ANDROID;
    }

    private void followRoot() {
        boolean wide = root.getWidth() >= Shell.MEDIUM_WIDTH;
        boolean covers = root.getHeight() < Shell.RAIL_HEIGHT || !wide && isMaterial();
        form.set(covers ? Form.FULL_SCREEN : wide ? Form.CENTERED : Form.BOTTOM);
        pseudoClassStateChanged(BOTTOM, form.get() == Form.BOTTOM);
        pseudoClassStateChanged(CENTERED, form.get() == Form.CENTERED);
        scrim.setVisible(!covers);
        // unbounded, the shell takes its size class from the scene
        double max = covers ? Double.MAX_VALUE : Region.USE_PREF_SIZE;
        card.setMaxSize(max, max);
        root.cover();
        requestLayout();
    }

    // The part of the window's that the shell reaches
    private Insets shellSafeArea() {
        var system = MobileTheme.getSystemSafeArea();
        return switch (form.get()) {
            case FULL_SCREEN -> system;
            case BOTTOM -> system == null ? null : new Insets(0, 0, system.getBottom(), 0);
            case CENTERED -> Insets.EMPTY;
        };
    }

    @Override
    protected void layoutChildren() {
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
        double width = getWidth();
        double height = getHeight();
        if (form.get() == Form.BOTTOM) {
            height -= topEdge();
        } else if (form.get() == Form.CENTERED) {
            width = snapSizeX(Math.min(isMaterial() ? DIALOG_WIDTH : ModalSheet.FORM_WIDTH, width - 2 * ModalSheet.FORM_MARGIN));
            height = snapSizeY(Math.min(ModalSheet.FORM_HEIGHT, height - 2 * ModalSheet.FORM_MARGIN));
        }
        card.resizeRelocate(snapPositionX((getWidth() - width) / 2), cardTop(height), width, height);
        clip();
        // a new form or height moves it from another place
        place(progress.getValue());
    }

    private double topEdge() {
        var system = MobileTheme.getSystemSafeArea();
        return system == null ? 0 : system.getTop();
    }

    // [px] in the middle, moved up as far as the keyboard needs, as a form sheet's card
    private double cardTop(double height) {
        double middle = (getHeight() - height) / 2;
        return switch (form.get()) {
            case FULL_SCREEN -> 0;
            case BOTTOM -> topEdge();
            case CENTERED -> snapPositionY(Math.min(middle,
                    Math.max(ModalSheet.FORM_KEYBOARD_TOP, getHeight() - root.getKeyboardOverlap() - height)));
        };
    }

    // Cuts the pages under the round corners. At rest a sheet at the bottom leaves that to the stylesheet (:resting), since
    // the clip costs an offscreen pass per frame.
    private void clip() {
        double radius = 0;
        boolean clips = form.get() == Form.CENTERED || form.get() == Form.BOTTOM && cuts.get();
        if (clips && card.getBackground() != null && !card.getBackground().getFills().isEmpty()) {
            radius = card.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius();
        }
        if (radius <= 0) {
            card.setClip(null);
            return;
        }
        corners.setWidth(card.getWidth());
        corners.setHeight(card.getHeight() + (form.get() == Form.BOTTOM ? radius : 0));
        corners.setArcWidth(2 * radius);
        corners.setArcHeight(2 * radius);
        card.setClip(corners);
    }

    // A dialog grows as SceneDialog's card does, and only fades out. The others move as a full-screen cover.
    @Override
    void place(double shown) {
        double clamped = Math.clamp(shown, 0, 1);
        boolean covers = form.get() == Form.FULL_SCREEN;
        boolean grows = isMaterial() && !covers && !fades && isShowing();
        double scale = grows ? SceneDialog.MATERIAL_FROM + (1 - SceneDialog.MATERIAL_FROM) * clamped : 1;
        scrim.setOpacity(clamped);
        card.setOpacity(isMaterial() || fades ? clamped : 1);
        card.setScaleX(scale);
        card.setScaleY(scale);
        double way = fades ? 0 : !isMaterial() ? way() : covers ? getHeight() * MATERIAL_SLIDE : 0;
        // by whole pixels, else 1 px lines flicker
        card.setTranslateY(card.snapPositionY((1 - shown) * way));
    }

    // [px] from its place to below the screen
    private double way() {
        return Math.max(1, root.getHeight() - card.getLayoutY());
    }

    // iOS's sheet and card, which a drag down closes
    private boolean isDraggable() {
        return isShowing() && !isMaterial() && form.get() != Form.FULL_SCREEN;
    }

    // The scrollers under the finger give a drag down at their top to the sheet. One with a pull of its own keeps it,
    // such as a PullToRefresh. A drag beside a scroller, such as on the top app bar, moves the sheet itself.
    private void pressed(MouseEvent event) {
        releaseScrollers();
        start = Double.NaN;
        if (event.getButton() != MouseButton.PRIMARY || !isDraggable() || event.getTarget() == scrim) {
            return;
        }
        boolean scrolls = false;
        for (Node node = (Node) event.getTarget(); node != card && node != null; node = node.getParent()) {
            var scroller = node instanceof ListView<?> list && list.getSkin() instanceof ScrollingListViewSkin<?> skin
                    ? skin.flow() : node;
            if (scroller.hasProperties() && scroller.getProperties().get(Scrolling.class) instanceof Scrolling scrolling
                    && !scrolling.isHorizontal()) {
                scrolls = true;
                if (scrolling.getPull() == null) {
                    scrollers.add(scrolling.onPullDown(pull));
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

    private void dragged(MouseEvent event) {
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
        finger.add(ControlClock.nanos(), event.getSceneY());
        pull.pulled(Math.max(0, down));
    }

    private void released(MouseEvent event) {
        if (!Double.isNaN(start) && dragging) {
            pull.released(Math.max(0, event.getSceneY() - start), finger.lift(ControlClock.nanos(), Motion.Scheme.IOS));
        }
        start = Double.NaN;
    }

    private void canceled(Event event) {
        if (!Double.isNaN(start) && !Gestures.isCanceling(this)) {
            if (dragging) {
                pull.canceled(0);
            }
            start = Double.NaN;
        }
    }

    private void releaseScrollers() {
        scrollers.forEach(scrolling -> scrolling.removePull(pull));
        scrollers.clear();
    }

    private final Scrolling.Pull pull = new Scrolling.Pull() {

        @Override
        public void pulled(double pixels) {
            if (!isShowing()) {
                return;
            }
            if (Double.isNaN(origin)) {
                // caught on its way, the drag continues from where it is
                progress.stop();
                // with cross-fade the card still goes with the finger, as a sheet does
                fades = false;
                origin = (1 - progress.getValue()) * way();
            }
            if (pixels <= 0) {
                // back above where the drag caught it, the content scrolls from here on
                canceled(0);
                return;
            }
            progress.set(1 - (origin + pixels) / way());
        }

        @Override
        public void released(double pixels, double pixelsPerSecond) {
            if (!isShowing()) {
                return;
            }
            double down = (Double.isNaN(origin) ? 0 : origin) + pixels;
            origin = Double.NaN;
            if (ModalSheet.settles(null, new double[]{0}, way(), down, pixelsPerSecond) > 0) {
                hide(-pixelsPerSecond / way());
            } else {
                rest(-pixelsPerSecond / way());
            }
        }

        @Override
        public void canceled(double pixels) {
            origin = Double.NaN;
            if (isShowing()) {
                rest(0);
            }
        }

        // [px] of the card below its place where the drag started, NaN while none holds it
        private double origin = Double.NaN;

    };

    @Override
    void hide() {
        if (!isShowing()) {
            return;
        }
        // a drag before took it off
        fades = Motion.isCrossFade(this);
        super.hide();
    }

    private final Page page;
    // null for none
    private Runnable onHidden;
    // the page with the close button
    private final Page first;
    private final Shell shell;
    // its pages at the bottom
    private final BooleanBinding cuts;
    private final StackPane card = (StackPane) getContent();
    private final Region scrim = Scrim.create(this::hide);
    private final Rectangle corners = new Rectangle();
    private final IconButton closeButton = new IconButton(Icons.CLOSE, () -> hide());
    private final ObjectProperty<Form> form = new SimpleObjectProperty<>(this, "form", Form.FULL_SCREEN);
    private final InvalidationListener resized = obs -> followRoot();
    // at once, since the shell pads its pages for the keyboard from where the card is
    private final InvalidationListener keyboard = obs -> card.setLayoutY(cardTop(card.getHeight()));

    // the scrollers that have the pull until the next press
    private final List<Scrolling> scrollers = new ArrayList<>();
    // [scene px] of a press beside a scroller, NaN without one
    private double start = Double.NaN;
    private double startX;
    private long pressNanos;
    private boolean dragging;
    private final DragVelocity finger = new DragVelocity(Orientation.VERTICAL);

    // Compose's DialogMaxWidth (AlertDialog.kt:411, androidx 0fdef378). It has no height for a page, so that and the margins are
    // UIKit's form sheet's.
    private static final double DIALOG_WIDTH = 560;
    private static final PseudoClass BOTTOM = PseudoClass.getPseudoClass("bottom");
    private static final PseudoClass CENTERED = PseudoClass.getPseudoClass("centered");
    private static final PseudoClass RESTING = PseudoClass.getPseudoClass("resting");

}
