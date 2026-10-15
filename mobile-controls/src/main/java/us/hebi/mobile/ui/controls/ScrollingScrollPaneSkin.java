package us.hebi.mobile.ui.controls;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ScrollPane.ScrollBarPolicy;
import javafx.scene.control.TextArea;
import javafx.scene.control.skin.ScrollPaneSkin;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ScrollPane's own skin that a finger scrolls like a Shell page ({@link Scrolling}), sideways when
 * only the horizontal bar may show by the policies the skin is created with, or when both may and the
 * content overflows only sideways. A pane that scrolls
 * already keeps its own, e.g. a sheet's, and a text area's scrolls by the finger except with -mobile-motion android
 * on the easing scheme.
 * Either goes past an edge by the skin's -mobile-motion. As a {@link Page}'s content it shows on under a bar
 * that floats over its end and scrolls the end clear of the bar, and on above its top where Material's top app
 * bar scrolled away. A list header with the style class sticky pins at its top, as in a plain UITableView.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ScrollPane.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingScrollPaneSkin extends ScrollPaneSkin {

    public ScrollingScrollPaneSkin(ScrollPane control) {
        super(control);
        if (control.getParent() instanceof TextArea) {
            motion.addListener(textScrolling);
            scheme.addListener(textScrolling);
            followMotion();
        } else if (!(control.getProperties().get(Scrolling.class) instanceof Scrolling)) {
            scrolling = install(control);
        }
        // over the viewport, under the bars
        getChildren().add(getChildren().indexOf(viewport()) + 1, sticky.getNode());
        registerChangeListener(control.vvalueProperty(), obs -> updateSticky());
    }

    private static Scrolling install(ScrollPane control) {
        return control.getVbarPolicy() == ScrollBarPolicy.NEVER && control.getHbarPolicy() != ScrollBarPolicy.NEVER
                ? Scrolling.installHorizontal(control)
                : Scrolling.install(control);
    }

    // A text area's finger scrolls its text first and the page at its ends, as a UITextView's in a UIScrollView
    // (measured) and a Compose text field's in a verticalScroll do, and only the page on Views' easing scheme,
    // where an EditText in a ScrollView never scrolls by the finger (measured)
    private void followMotion() {
        boolean scrolls = getMotion() != Motion.Style.ANDROID || getScheme() != MobileTheme.AndroidMotion.EASING;
        if (scrolls && scrolling == null) {
            scrolling = install(getSkinnable()).asTextField();
        } else if (!scrolls && scrolling != null) {
            scrolling.uninstall();
            scrolling = null;
        }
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

    // -mobile-motion-scheme, from the theme, for android's snap at rest
    MobileTheme.AndroidMotion getScheme() {
        return scheme.get();
    }

    // UIScrollView's adjustedContentInset: the viewport ends above the page's floating bar, and with it the way
    // the content scrolls and the bar's indicator, and the clip lets the content show on under the bar
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double inset = Math.min(h, Page.contentInset(getSkinnable()));
        super.layoutChildren(x, y, w, h - inset);
        updateSticky();
        var control = getSkinnable();
        // with both bars allowed the finger goes the way the content overflows
        if (scrolling != null && control.getVbarPolicy() != ScrollBarPolicy.NEVER && control.getHbarPolicy() != ScrollBarPolicy.NEVER) {
            scrolling = scrolling.along(control, overflows(getHorizontalScrollBar()) && !overflows(getVerticalScrollBar()));
        }
        if (touch) {
            showVerticalBar(w, h - inset);
            showHorizontalBar(w, h - inset);
        }
        if (inset <= 0 && above <= 0 && viewportClip == null) {
            return;
        }
        // which the layout above set to the viewport
        var clip = viewportClip();
        clip.setY(-above);
        clip.setHeight(clip.getHeight() + inset + above);
    }

    /**
     * @param pixels above the viewport where the content shows on, under a top app bar that scrolled away
     */
    void setAbove(double pixels) {
        if (pixels == above) {
            return;
        }
        var clip = viewportClip();
        clip.setY(-pixels);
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
    private Region viewport() {
        for (var child : getChildren()) {
            if (child.getStyleClass().contains("viewport") && child instanceof Region region) {
                return region;
            }
        }
        throw new IllegalStateException("no viewport in " + getChildren());
    }

    // from the top of what shows of the content
    private void updateSticky() {
        sticky.update(getSkinnable().getContent(), viewport(), -above);
    }

    // With INPUT_TOUCH the stock skin shows and places its bar only for 1 s after a press on the viewport
    // (determineVerticalSBVisible). It gets the stock box here and takes no touch, a tap on its track would page.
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

    @Override
    public void dispose() {
        motion.removeListener(textScrolling);
        scheme.removeListener(textScrolling);
        if (scrolling != null) {
            scrolling.uninstall();
        }
        super.dispose();
    }

    private Scrolling scrolling;
    private Rectangle viewportClip;
    private final StickyHeader sticky = new StickyHeader();
    // [px] see setAbove
    private double above;
    // the phones, where the stock skin hides its bars
    private final boolean touch = Platform.isSupported(ConditionalFeature.INPUT_TOUCH);
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private final InvalidationListener textScrolling = obs -> followMotion();

    private static final CssMetaData<ScrollPane, Motion.Style> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.motion : null);
    private static final CssMetaData<ScrollPane, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(
            control -> control.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.scheme : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(ScrollPaneSkin.getClassCssMetaData());
        list.add(MOTION);
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
