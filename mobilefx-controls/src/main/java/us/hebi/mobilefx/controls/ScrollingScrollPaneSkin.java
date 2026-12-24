package us.hebi.mobilefx.controls;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ScrollPane.ScrollBarPolicy;
import javafx.scene.control.TextArea;
import javafx.scene.control.skin.ScrollPaneSkin;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * The skin of a ScrollPane with finger scrolling like the page of a Shell ({@link FingerScroller}).
 * <p>
 * It scrolls sideways if only the horizontal bar may show, according to the bar policies when the skin is created. If
 * both bars or neither may show, it scrolls sideways when the content overflows only sideways. The behavior past an
 * edge depends on -mobile-motion of the skin.
 * <p>
 * Some panes are different. A pane that already scrolls, such as the one of a sheet, keeps that scrolling. A pane that
 * handles its drags itself gets no finger scrolling, see {@link Scrolling#claimDrags(javafx.scene.Node)}. Custom drag
 * scrolling is one example. The pane of a text area scrolls with the finger.
 * <p>
 * As the content of a {@link Page}, it also shows under a bar that floats over the end, and the end scrolls clear of
 * the bar. It also shows above the top when the top app bar in Material has scrolled away. A list header with the style
 * class sticky pins at the top, as in a plain UITableView in UIKit.
 * <p>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ScrollPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingScrollPaneSkin extends ScrollPaneSkin {

    public ScrollingScrollPaneSkin(ScrollPane control) {
        super(control);
        if (control.getParent() instanceof TextArea) {
            // A finger on a text area scrolls the text first, and the page once the text is at an end. A UITextView in
            // a UIScrollView (measured) and a text field in a verticalScroll in Compose do the same. This also applies
            // to the Views scheme, although an EditText in a ScrollView never scrolls with the finger (measured).
            scrolling = install(control).setTextField(true);
        } else if (!control.getProperties().containsKey(Scrolling.class)) {
            scrolling = install(control);
        }
        // The stock skin caches the viewport. On the iPhone, rebuilding this cache for every scrolled frame costs more
        // than drawing the page, on a Galaxy S20 less. Autoscrolling a page without the cache was 5 to 12 fps faster on
        // iOS and 3 to 7 fps slower on the Galaxy S20.
        cacheViewport();
        if (touch) {
            keepPressFromPan(control);
        }
        // above the viewport, below the bars
        getChildren().add(getChildren().indexOf(findViewport()) + 1, sticky.getNode());
        registerChangeListener(control.vvalueProperty(), obs -> updateSticky());
    }

    @Override
    public void install() {
        super.install();
        if (getSkinnable().getProperties().get(SheetChrome.class) instanceof SheetChrome sheetChrome) {
            chrome = sheetChrome;
            chrome.addTo(getChildren(), findViewport(), findViewportClip());
        }
    }

    private static FingerScroller install(ScrollPane control) {
        return control.getVbarPolicy() == ScrollBarPolicy.NEVER && control.getHbarPolicy() != ScrollBarPolicy.NEVER
                ? FingerScroller.installHorizontal(control)
                : FingerScroller.install(control);
    }

    // With INPUT_TOUCH the stock skin restarts the animation of the scroll bar in every pulse after a press, until the
    // viewport gets the release (startSBReleasedAnimation). A pager or a swipe back that takes the drag also consumes
    // the release, so the page would ask for pulses at rest until the next tap on it. Only the pan of the stock skin
    // needs the press, and that pan is only used if FingerScroller does not scroll the pane.
    private void keepPressFromPan(ScrollPane control) {
        var viewport = findViewport();
        var press = viewport.getOnMousePressed();
        viewport.setOnMousePressed(event -> {
            if (!(control.getProperties().get(Scrolling.class) instanceof FingerScroller)) {
                press.handle(event);
            }
        });
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // -mobile-motion, from the theme
    Motion.Style getMotion() {
        return motion.get();
    }

    // -mobile-motion-scheme, from the theme, for the snap on Android at rest
    MobileTheme.AndroidMotion getScheme() {
        return scheme.get();
    }

    // Same as adjustedContentInset of UIScrollView. The viewport ends above the floating bar of the page, and so do the
    // scroll range of the content and the indicator of the scroll bar. The clip lets the content show under the bar.
    // The same applies at the top for a page under the system bars. It starts below the status bar, for which the shell
    // adds padding.
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double inset = Math.min(h, Page.getScrollerInset(getSkinnable()));
        layoutOverBar(x, y, w, h - inset);
        if (chrome != null) {
            chrome.layOut(findViewport());
        }
        updateSticky();
        var control = getSkinnable();
        // With both bars allowed or both off, the finger scrolls the way the content overflows. The horizontal bar on
        // the desktop takes its height from the viewport. Without the check of the full height, a row of chips as tall
        // as the pane would also overflow downward.
        boolean noVertical = control.getVbarPolicy() == ScrollBarPolicy.NEVER;
        boolean noHorizontal = control.getHbarPolicy() == ScrollBarPolicy.NEVER;
        if (scrolling != null && noVertical == noHorizontal) {
            scrolling = scrolling.switchDirection(control, overflows(getHorizontalScrollBar()) && !overflowsDown(h - inset));
        }
        if (touch) {
            showVerticalBar(w, h - inset);
            showHorizontalBar(w, h - inset);
        }
        if (chrome != null) {
            // as tall as the card, because the bar of the stock skin also covers the padding below it (see
            // ModalSheet.fitCard)
            var bar = getVerticalScrollBar();
            bar.resize(bar.getWidth(), findViewport().getHeight());
        }
        under = Math.min(snappedTopInset(), Page.getTopSafeArea(control));
        if (inset <= 0 && above <= 0 && under <= 0 && viewportClip == null) {
            return;
        }
        // the layout above has set the clip to the viewport
        var clip = findViewportClip();
        clip.setY(-above - under);
        clip.setHeight(clip.getHeight() + inset + above + under);
    }

    // Without a touch screen the stock skin narrows the viewport by the vertical bar (Properties.IS_TOUCH_SUPPORTED),
    // so the rows of a page would be 6 to 8 px too narrow. If the bar shows, this lays out the skin wider by the width
    // of the bar. The content then fills the width of the pane like on a phone, and the bar is translated over the end
    // of the content. There is only one layout at one width, because resizing the content or moving the bar twice in a
    // pass would ask for another layout in every pulse.
    private void layoutOverBar(double x, double y, double w, double h) {
        var control = getSkinnable();
        var bar = getVerticalScrollBar();
        double width = touch || !control.isFitToWidth() ? 0 : snapSizeX(bar.prefWidth(-1));
        if (width > 0 && !shouldShowBar(w + width, h)) {
            width = 0;
        }
        super.layoutChildren(x, y, w + width, h);
        bar.setTranslateX(bar.isVisible() ? -width : 0);
    }

    // Same test as the stock skin for the vertical bar without a touch screen (determineVerticalSBVisible), at the
    // width of the first layout of the content
    private boolean shouldShowBar(double width, double height) {
        var control = getSkinnable();
        var content = control.getContent();
        if (control.getVbarPolicy() != ScrollBarPolicy.AS_NEEDED || content == null) {
            return control.getVbarPolicy() == ScrollBarPolicy.ALWAYS;
        }
        if (!content.isResizable()) {
            return content.getLayoutBounds().getHeight() > height;
        }
        if (control.isFitToHeight()) {
            return content.minHeight(-1) > height;
        }
        double along = content.getContentBias() == Orientation.HORIZONTAL
                ? snapSizeX(Math.clamp(width, content.minWidth(-1), Math.max(content.minWidth(-1), content.maxWidth(-1)))) : -1;
        return snapSizeY(Math.clamp(content.prefHeight(along), content.minHeight(along),
                Math.max(content.minHeight(along), content.maxHeight(along)))) > height;
    }

    /**
     * @param pixels above the viewport where the content still shows, under a top app bar that scrolled away
     */
    void setShownAbove(double pixels) {
        if (pixels == above) {
            return;
        }
        var clip = findViewportClip();
        clip.setY(-pixels - under);
        clip.setHeight(clip.getHeight() + pixels - above);
        above = pixels;
        updateSticky();
    }

    private Rectangle findViewportClip() {
        if (viewportClip == null) {
            for (var child : getChildren()) {
                if (child.getStyleClass().contains("viewport") && child.getClip() instanceof Rectangle clip) {
                    viewportClip = clip;
                }
            }
        }
        return viewportClip;
    }

    // the viewRect of the stock skin
    Region findViewport() {
        for (var child : getChildren()) {
            if (child.getStyleClass().contains("viewport") && child instanceof Region region) {
                return region;
            }
        }
        throw new IllegalStateException("no viewport in " + getChildren());
    }

    // the stock skin caches the viewport. The cache is off on iOS and while the cache of the pane is suspended
    // (CacheSuspension).
    void cacheViewport() {
        findViewport().setCache(!MobileOs.current().isIos() && !CacheSuspension.isSuspended(getSkinnable()));
    }

    // starts at the top of the visible content, or in a bottom sheet at the top that SheetChrome computes
    private void updateSticky() {
        var content = getSkinnable().getContent();
        var viewport = findViewport();
        if (chrome == null) {
            sticky.update(content, viewport, -above, 0);
            return;
        }
        boolean android = getMotion().isAndroid();
        sticky.update(content, viewport, chrome.computeHeaderTop(viewport, android), chrome.getHeaderCornerRadius(android));
        chrome.layOutHeader(viewport, sticky.getNode());
    }

    // With INPUT_TOUCH the stock skin shows and places the bar only for 1 s after a press on the viewport
    // (determineVerticalSBVisible). Here the bar gets the bounds of the stock skin. It ignores touches, because a tap
    // on the track would page.
    private void showVerticalBar(double w, double h) {
        var control = getSkinnable();
        var bar = getVerticalScrollBar();
        if (bar.isVisible() || !overflows(bar) || control.getVbarPolicy() == ScrollBarPolicy.NEVER) {
            return;
        }
        var padding = control.getPadding();
        double right = snapSizeX(padding.getRight());
        double top = snapSizeY(padding.getTop());
        double width = snapSizeX(bar.prefWidth(-1));
        bar.setMouseTransparent(true);
        bar.setVisible(true);
        bar.resizeRelocate(snappedLeftInset() + w - width + (right < 1 ? 0 : right - 1), snappedTopInset() - top,
                width, h + top + snapSizeY(padding.getBottom()));
    }

    // the same for the bar of a pane that scrolls sideways (determineHorizontalSBVisible)
    private void showHorizontalBar(double w, double h) {
        var control = getSkinnable();
        var bar = getHorizontalScrollBar();
        if (bar.isVisible() || !overflows(bar) || control.getHbarPolicy() == ScrollBarPolicy.NEVER) {
            return;
        }
        var padding = control.getPadding();
        double bottom = snapSizeY(padding.getBottom());
        double left = snapSizeX(padding.getLeft());
        double height = snapSizeY(bar.prefHeight(-1));
        bar.setMouseTransparent(true);
        bar.setVisible(true);
        bar.resizeRelocate(snappedLeftInset() - left, snappedTopInset() + h - height + (bottom < 1 ? 0 : bottom - 1),
                w + left + snapSizeX(padding.getRight()), height);
    }

    // compares the viewport with the content by the values that the layout above gave the bar
    private static boolean overflows(ScrollBar bar) {
        return bar.getVisibleAmount() > 0 && bar.getVisibleAmount() * (bar.getMax() - bar.getMin()) < 1;
    }

    // whether the content is taller than the height, by the same values and rounded to a pixel. The height includes the
    // horizontal bar.
    private boolean overflowsDown(double height) {
        var bar = getVerticalScrollBar();
        return overflows(bar) && snapPositionY(findViewport().getHeight() / (bar.getVisibleAmount() * (bar.getMax() - bar.getMin()))) > height;
    }

    @Override
    public void dispose() {
        if (scrolling != null) {
            scrolling.uninstall();
        }
        if (chrome != null) {
            chrome.removeFrom(getChildren());
        }
        super.dispose();
    }

    private FingerScroller scrolling;
    // null if this is not the pane of a bottom sheet
    private SheetChrome chrome;
    private Rectangle viewportClip;
    private final StickyHeader sticky = new StickyHeader();
    // [px] see setShownAbove
    private double above;
    // [px] height above the viewport where the content shows under the status bar, set in the layout
    private double under;
    // true on the phones, where the stock skin hides the bars
    private final boolean touch = Platform.isSupported(ConditionalFeature.INPUT_TOUCH);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);

    private static final CssMetaData<ScrollPane, Motion.Style> MOTION = Motion.createStyleMetaData(
            control -> control.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.motion : null);
    private static final CssMetaData<ScrollPane, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(
            control -> control.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(ScrollPaneSkin.getClassCssMetaData(),
            MOTION, SCHEME);

}
