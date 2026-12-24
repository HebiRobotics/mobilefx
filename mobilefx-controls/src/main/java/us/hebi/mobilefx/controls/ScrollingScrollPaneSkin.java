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
 * ScrollPane's own skin, scrolled by a finger like a Shell page ({@link Scrolling}). It scrolls sideways when only the
 * horizontal bar may show by the policies the skin is created with. It also scrolls sideways when both or neither may
 * show and the content overflows only sideways. A pane that scrolls already, such as a sheet's, keeps its scrolling.
 * A pane that handles its drags itself gets none, see {@link Scrolling#ownsDrags(javafx.scene.Node)}. Custom drag
 * scrolling is one example. A text area's pane scrolls by the finger. Either goes past an edge by the skin's
 * -mobile-motion.
 * <p>
 * As a {@link Page}'s content it shows on under a bar that floats over its end, and scrolls the end clear of the
 * bar. It also shows above its top where Material's top app bar scrolled away. A list header with the style class
 * sticky pins at its top, as in a plain UITableView. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ScrollPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingScrollPaneSkin extends ScrollPaneSkin {

    public ScrollingScrollPaneSkin(ScrollPane control) {
        super(control);
        if (control.getParent() instanceof TextArea) {
            // A finger on a text area scrolls its text first and the page at its ends. A UITextView in a UIScrollView
            // (measured) and a Compose text field in a verticalScroll do the same. Also on the Views scheme, where an
            // EditText in a ScrollView never scrolls by the finger (measured).
            scrolling = install(control).asTextField();
        } else if (!control.getProperties().containsKey(Scrolling.class)) {
            scrolling = install(control);
        }
        // Rebuilding the stock skin's viewport cache every scrolled frame costs the iPhone more than drawing the page,
        // and the S20 less (autoscrolling a page: iOS +5 to 12 fps without it, the S20 -3 to 7).
        cacheViewport();
        if (touch) {
            keepPressFromPan(control);
        }
        // over the viewport, under the bars
        getChildren().add(getChildren().indexOf(viewport()) + 1, sticky.getNode());
        registerChangeListener(control.vvalueProperty(), obs -> updateSticky());
    }

    @Override
    public void install() {
        super.install();
        if (getSkinnable().getProperties().get(SheetFrame.class) instanceof SheetFrame sheetFrame) {
            frame = sheetFrame;
            frame.show(getChildren(), viewport(), viewportClip());
        }
    }

    private static Scrolling install(ScrollPane control) {
        return control.getVbarPolicy() == ScrollBarPolicy.NEVER && control.getHbarPolicy() != ScrollBarPolicy.NEVER
                ? Scrolling.installHorizontal(control)
                : Scrolling.install(control);
    }

    // With INPUT_TOUCH the stock skin restarts its bar's animation in every pulse from a press until its viewport sees
    // the release (startSBReleasedAnimation). A pager or a swipe back that took the drag consumes the release, and the
    // page then asked for pulses at rest until the next tap on it. Only the stock pan needs that press, on a pane that
    // Scrolling does not scroll.
    private void keepPressFromPan(ScrollPane control) {
        var viewport = viewport();
        var press = viewport.getOnMousePressed();
        viewport.setOnMousePressed(event -> {
            if (!(control.getProperties().get(Scrolling.class) instanceof Scrolling)) {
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
    Motion.Scheme getMotion() {
        return motion.get();
    }

    // -mobile-motion-scheme, from the theme, for android's snap at rest
    MobileTheme.AndroidMotion getScheme() {
        return scheme.get();
    }

    // UIScrollView's adjustedContentInset. The viewport ends above the page's floating bar, and with it the content's
    // scroll range and the bar's indicator. The clip lets the content show on under the bar. The same at the top below
    // the status bar, whose room the shell pads, for a page under the system bars.
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double inset = Math.min(h, Page.contentInset(getSkinnable()));
        layoutOverBar(x, y, w, h - inset);
        if (frame != null) {
            frame.layOut(viewport());
        }
        updateSticky();
        var control = getSkinnable();
        // With both bars allowed or both off the finger scrolls the way the content overflows. The desktop's
        // horizontal bar takes its height from the viewport. That alone made a row of chips as tall as the pane overflow
        // downward too.
        boolean noVertical = control.getVbarPolicy() == ScrollBarPolicy.NEVER;
        boolean noHorizontal = control.getHbarPolicy() == ScrollBarPolicy.NEVER;
        if (scrolling != null && noVertical == noHorizontal) {
            scrolling = scrolling.along(control, overflows(getHorizontalScrollBar()) && !overflowsDown(h - inset));
        }
        if (touch) {
            showVerticalBar(w, h - inset);
            showHorizontalBar(w, h - inset);
        }
        if (frame != null) {
            // as tall as the card, the stock bar covers the pane's padding below it too (ModalSheet.fitCard)
            var bar = getVerticalScrollBar();
            bar.resize(bar.getWidth(), viewport().getHeight());
        }
        under = Math.min(snappedTopInset(), Page.safeTop(control));
        if (inset <= 0 && above <= 0 && under <= 0 && viewportClip == null) {
            return;
        }
        // which the layout above set to the viewport
        var clip = viewportClip();
        clip.setY(-above - under);
        clip.setHeight(clip.getHeight() + inset + above + under);
    }

    // Without a touch screen the stock skin narrows the viewport by the vertical bar (Properties.IS_TOUCH_SUPPORTED).
    // That left a page's rows 6 to 8 px short of the page. Here it lays out as wide as with the bar where the bar
    // shows. So the content takes the pane's width as on a phone, and the bar goes over its end by its translation.
    // One layout at one width, as the content resized twice in a pass, or the bar moved twice, would ask for another
    // layout in every pulse.
    private void layoutOverBar(double x, double y, double w, double h) {
        var control = getSkinnable();
        var bar = getVerticalScrollBar();
        double width = touch || !control.isFitToWidth() ? 0 : snapSizeX(bar.prefWidth(-1));
        if (width > 0 && !barShows(w + width, h)) {
            width = 0;
        }
        super.layoutChildren(x, y, w + width, h);
        bar.setTranslateX(bar.isVisible() ? -width : 0);
    }

    // the stock skin's test for its vertical bar without a touch screen (determineVerticalSBVisible), at the width at
    // which it first lays out the content
    private boolean barShows(double width, double height) {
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
     * @param pixels above the viewport where the content shows on, under a top app bar that scrolled away
     */
    void setAbove(double pixels) {
        if (pixels == above) {
            return;
        }
        var clip = viewportClip();
        clip.setY(-pixels - under);
        clip.setHeight(clip.getHeight() + pixels - above);
        above = pixels;
        updateSticky();
    }

    private Rectangle viewportClip() {
        if (viewportClip == null) {
            for (var child : getChildren()) {
                if (child.getStyleClass().contains("viewport") && child.getClip() instanceof Rectangle clip) {
                    viewportClip = clip;
                }
            }
        }
        return viewportClip;
    }

    // the stock skin's viewRect
    Region viewport() {
        for (var child : getChildren()) {
            if (child.getStyleClass().contains("viewport") && child instanceof Region region) {
                return region;
            }
        }
        throw new IllegalStateException("no viewport in " + getChildren());
    }

    // the stock skin caches it, off on iOS and while the pane is held (CacheHolds)
    void cacheViewport() {
        viewport().setCache(MobileOs.current() != MobileOs.IOS && !CacheHolds.isHeld(getSkinnable()));
    }

    // from the top of what shows of the content, in a bottom sheet from where its frame lets a header pin
    private void updateSticky() {
        var content = getSkinnable().getContent();
        var viewport = viewport();
        if (frame == null) {
            sticky.update(content, viewport, -above, 0);
            return;
        }
        boolean android = getMotion() == Motion.Scheme.ANDROID;
        sticky.update(content, viewport, frame.top(viewport, android), frame.topRadius(android));
        frame.layOutHeader(viewport, sticky.getNode());
    }

    // With INPUT_TOUCH the stock skin shows and places its bar only for 1 s after a press on the viewport
    // (determineVerticalSBVisible). It gets the stock box here and takes no touch, as a tap on its track would page.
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

    // the skin's own measure of the viewport against the content, from the layout above
    private static boolean overflows(ScrollBar bar) {
        return bar.getVisibleAmount() > 0 && bar.getVisibleAmount() * (bar.getMax() - bar.getMin()) < 1;
    }

    // the content's height by the same measure, rounded to a pixel, against a height that includes the horizontal bar's
    private boolean overflowsDown(double height) {
        var bar = getVerticalScrollBar();
        return overflows(bar) && snapPositionY(viewport().getHeight() / (bar.getVisibleAmount() * (bar.getMax() - bar.getMin()))) > height;
    }

    @Override
    public void dispose() {
        if (scrolling != null) {
            scrolling.uninstall();
        }
        if (frame != null) {
            frame.remove(getChildren());
        }
        super.dispose();
    }

    private Scrolling scrolling;
    // null in another pane than a bottom sheet's
    private SheetFrame frame;
    private Rectangle viewportClip;
    private final StickyHeader sticky = new StickyHeader();
    // [px] see setAbove
    private double above;
    // [px] above the viewport where the content shows on under the status bar, from the layout
    private double under;
    // the phones, where the stock skin hides its bars
    private final boolean touch = Platform.isSupported(ConditionalFeature.INPUT_TOUCH);
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);

    private static final CssMetaData<ScrollPane, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.motion : null);
    private static final CssMetaData<ScrollPane, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(ScrollPaneSkin.getClassCssMetaData(),
            MOTION, SCHEME);

}
