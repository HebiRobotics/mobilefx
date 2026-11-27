package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.DoubleStream;

/**
 * A sheet over a scrim on the root's sheet layer ("overlay"), as {@link Shell#showSheet} shows it: the
 * content in a ScrollPane ("sheet-scroll") at the bottom, on an iPhone at its large detent from the status bar down, or
 * in the middle for UIAlertController's action sheet. It slides up over the fading scrim and can be dragged down, and
 * between the {@link BottomSheet}'s detents, as the platform moves its own (see {@link Motion}): a drag up below the
 * largest detent moves the sheet before its content scrolls, as UISheetPresentationController's
 * prefersScrollingExpandsWhenScrolledToEdge and the nested scrolling of Compose's ModalBottomSheet. The action sheet's
 * card moves as the alert instead. It takes the focus while it shows and stays a gap above the keyboard. A sheet
 * {@link #dock}ed on a page has no scrim and does not close.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class ModalSheet extends StackPane implements LayerEntry {

    /**
     * Shows the content over the root above the node, on top of a sheet that shows there, which stays as it is under
     * the new one's scrim, as UIKit's sheet presented from a sheet and Compose's stacked ModalBottomSheets. A detached
     * node shows nothing, runs onClose at once and returns null.
     *
     * @param onClose runs when the sheet goes away, null for none
     */
    static ModalSheet show(Node from, Region content, Runnable onClose) {
        var host = MobileRoot.host(MobileRoot.Layer.SHEET, from);
        if (host == null) {
            if (onClose != null) {
                onClose.run();
            }
            return null;
        }
        var overlays = host.children();
        Node focusBefore = null;
        boolean handedOver = false;
        for (Node node : host.snapshot()) {
            if (node instanceof ModalSheet previous && previous.content == content) {
                // the content's sheet shown before goes at once, and the new one gives the focus back in its place, also
                // for one that is still on its way out
                focusBefore = previous.focusReturn.take();
                // the content stays with the new sheet, so the app sees no hide
                previous.handedOver = true;
                handedOver = true;
                previous.finishMotion();
                previous.closed();
                previous.releaseArea();
                if (previous.getParent() != null) {
                    overlays.remove(previous);
                }
            }
        }
        var sheet = new ModalSheet(from, host, host, content, onClose);
        sheet.focusReturn.capture(host, focusBefore);
        MobileRoot.inheritStyle(sheet, from);
        host.show(sheet);
        // styled as it joins, as MobileRoot.setContent does, and its motion style decides what it is, where and how it
        // comes in, and its padding
        sheet.applyCss();
        sheet.appear();
        sheet.shownChanged();
        var shown = SheetContent.of(content);
        if (handedOver && shown != null) {
            shown.handedOver();
        }
        return sheet;
    }

    /**
     * Docks the sheet at the bottom of a page's content, as Compose's BottomSheetScaffold and UIKit's sheet up to its
     * largestUndimmedDetentIdentifier: without a scrim, so the content behind it takes taps, at its selected detent or
     * its smallest, and a drag moves it between its detents but not away. One docked before goes and the new one rests
     * where it did, e.g. in each new view of the page.
     */
    static ModalSheet dock(Region area, BottomSheet content) {
        if (content.getProperties().get(ModalSheet.class) instanceof ModalSheet previous) {
            previous.handOver();
        }
        var sheet = new ModalSheet(content, null, area, content, null);
        content.getProperties().put(ModalSheet.class, sheet);
        sheet.setPickOnBounds(false);
        // what lies below its peek ends where the content does, above a floating bar
        sheet.setClip(new Rectangle());
        StackPane.setAlignment(sheet.scroll, Pos.BOTTOM_CENTER);
        // on iOS's spring until its first layout tells it the platform it is styled for
        sheet.progress = new SpringTransition(PRECISION, sheet::place);
        sheet.progress.set(1);
        Chrome.padForSafeArea(content, Insets.EMPTY);
        var chosen = content.getSelectedDetent();
        sheet.restAt(chosen != null && sheet.detents().contains(chosen) ? chosen : sheet.smallestDetent());
        sheet.shownChanged();
        return sheet;
    }

    /**
     * Takes the sheet off the page it was docked on, and the app hears that it has gone
     */
    static void undock(BottomSheet content) {
        if (content != null && content.getProperties().remove(ModalSheet.class) instanceof ModalSheet sheet) {
            sheet.closed();
            sheet.releaseArea();
            sheet.finishMotion();
            content.pseudoClassStateChanged(CARD, false);
            if (sheet.list != null) {
                sheet.list.removePull(sheet.pull);
            }
            var shown = SheetContent.of(content);
            if (shown != null) {
                shown.removed();
            }
        }
    }

    /**
     * The sheet that shows the node, null when it is in none
     */
    static ModalSheet of(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof ModalSheet sheet) {
                return sheet;
            }
            // a docked one, also before its scroll pane's skin holds the content
            if (parent.hasProperties() && parent.getProperties().get(ModalSheet.class) instanceof ModalSheet sheet) {
                return sheet;
            }
        }
        return null;
    }

    private ModalSheet(Node from, MobileRoot.LayerRegion host, Region area, Region content, Runnable onClose) {
        this.from = from;
        this.host = host;
        this.area = area;
        docked = host == null;
        this.content = content;
        this.onClose = onClose;
        bottomSheet = content instanceof BottomSheet sheet ? sheet : null;
        getStyleClass().add("overlay");
        // scrolls when taller than the screen, e.g. the action sheet on a phone in landscape
        scroll = new ScrollPane(content) {
            @Override
            protected double computePrefHeight(double width) {
                if (fillsScreen()) {
                    return largeHeight();
                }
                // the skin asks the content without a width, which counts a wrapped message as one line
                double contentWidth = Math.min(area.getWidth() - 2 * cardSide, MAX_SHEET_WIDTH) - snappedLeftInset() - snappedRightInset();
                return snappedTopInset() + content.prefHeight(contentWidth) + snappedBottomInset() - cardBelow;
            }

            @Override
            protected double computeMaxHeight(double width) {
                // as tall as the sheet, a fixed maximum would stretch it and leave the sheet at its top
                if (fillsScreen()) {
                    return largeHeight();
                }
                return Math.min(computePrefHeight(width), docked && material ? scaffoldHeight() : area.getHeight() * MAX_SHEET_HEIGHT);
            }
        };
        scroll.getStyleClass().add("sheet-scroll");
        Skins.verticalOnly(scroll);
        scroll.setMaxWidth(MAX_SHEET_WIDTH);
        pull = new Scrolling.Pull() {

            @Override
            public void pulled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                if (Double.isNaN(origin)) {
                    origin = rest();
                    if (motion != null) {
                        // caught on its way, the finger takes it from where it is
                        motion.stop();
                        motion = null;
                        motionEnd = null;
                        origin = scroll.getTranslateY() - pixels;
                        if (!material) {
                            // one caught while it fades with cross-fade shows whole
                            scroll.setOpacity(1);
                        }
                    }
                }
                double down = origin + pixels;
                if (pixels <= -roomUp()) {
                    // up at its largest detent or back above where the finger caught it, the content scrolls from here
                    origin = Double.NaN;
                    pending = null;
                    restAt(largestDetent());
                    settle(down, 0, Motion.Token.DEFAULT_SPATIAL);
                    return;
                }
                // docked, it stops at its smallest
                moveTo(docked ? Math.min(down, rest(smallestDetent())) : down);
            }

            @Override
            public void released(double pixels, double pixelsPerSecond) {
                if (!showing || alert) {
                    return;
                }
                double down = (Double.isNaN(origin) ? rest() : origin) + pixels;
                origin = Double.NaN;
                var chosen = pending;
                pending = null;
                if (material && scheme.get() != MobileTheme.AndroidMotion.VIEWS) {
                    pixelsPerSecond = dampened(pixelsPerSecond, scroll.getHeight() - down);
                }
                double hidden = material ? scroll.getHeight() : travel();
                double to = settles(material ? scheme.get() : null, rests(), hidden, down, pixelsPerSecond);
                if (to >= hidden && !docked) {
                    hide(pixelsPerSecond);
                } else {
                    // to the one the app selected while the finger held it, else where it was let go, a docked one from
                    // away back to its smallest
                    restAt(chosen != null ? chosen : to >= hidden ? smallestDetent() : detentAt(to));
                    settle(down, pixelsPerSecond, Motion.Token.DEFAULT_SPATIAL);
                }
            }

            @Override
            public void canceled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                // back to its detent however far it was, or the one the app selected meanwhile, a drag's change needs the
                // finger to let go
                double down = (Double.isNaN(origin) ? rest() : origin) + pixels;
                origin = Double.NaN;
                if (pending != null) {
                    restAt(pending);
                    pending = null;
                }
                settle(down, 0, Motion.Token.DEFAULT_SPATIAL);
            }

            @Override
            public double roomUp() {
                if (!showing || alert) {
                    return 0;
                }
                double start = Double.isNaN(origin) ? rest() : Math.min(rest(), origin);
                return Math.max(0, start - rest(largestDetent()));
            }

        };
        Scrolling.install(scroll).onPullDown(pull);
        // a sheet with a list of its own fits the screen, only the list scrolls
        if (content instanceof BottomSheet bottomSheet && bottomSheet.getScrollArea() != null) {
            scroll.setFitToHeight(true);
            list = Scrolling.install(bottomSheet.getScrollArea()).onPullDown(pull);
        }
        // an iPhone's card follows the sheet and the screen's width, and the sheet's height in layout
        scroll.translateYProperty().addListener(fit);
        area.widthProperty().addListener(fit);
        if (bottomSheet != null) {
            bottomSheet.selectedDetentProperty().addListener(selected);
            bottomSheet.getDetents().addListener(detentsChanged);
            // its footer stays where the sheet shows, also while it scrolls, moves or the keyboard squeezes it
            InvalidationListener pin = obs -> bottomSheet.pinFooter();
            scroll.vvalueProperty().addListener(pin);
            scroll.translateYProperty().addListener(pin);
            scroll.viewportBoundsProperty().addListener(pin);
        }
        scroll.heightProperty().addListener(resized);
        area.heightProperty().addListener(resized);
        // the safe area that pad sets and the stylesheet's padding, which the scroll pane's skin styles in its CSS pass
        content.insetsProperty().addListener(obs -> {
            if (showing && !docked) {
                setKeyboard(keyboard);
            }
        });
        if (docked) {
            getChildren().add(scroll);
        } else {
            getChildren().addAll(scrim, scroll);
        }
    }

    /**
     * Closes the sheet, not a docked one
     */
    @Override
    public void hide() {
        if (!docked) {
            hide(Double.NaN);
        }
    }

    /**
     * From the largest detent to the next smaller one with Compose's motion schemes, as its ModalBottomSheet does on
     * back, else closes
     */
    void back() {
        var rests = rests();
        if (showing && material && scheme.get() != MobileTheme.AndroidMotion.VIEWS && rests.length > 1 && rest() == rests[0]) {
            bottomSheet.setSelectedDetent(detentAt(rests[1]));
        } else {
            hide();
        }
    }

    // the drag handle's action for a screen reader, which expands the sheet below its largest detent as Compose's drag
    // handle, else closes it, or collapses a docked one to its smallest as BottomSheetScaffold's
    void grabbed() {
        if (showing && bottomSheet != null && !at.equals(largestDetent())) {
            bottomSheet.setSelectedDetent(largestDetent());
        } else if (docked) {
            bottomSheet.setSelectedDetent(smallestDetent());
        } else {
            hide();
        }
    }

    /**
     * False once it closes, also while it leaves
     */
    @Override
    public boolean isShowing() {
        return showing;
    }

    // the sheet's title, else Compose's pane title of a ModalBottomSheet
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        String title = content instanceof BottomSheet sheet ? sheet.getTitle() : content instanceof ActionSheet sheet ? sheet.getTitle() : null;
        Object pane = MobileRoot.pane(attribute, title == null || title.isBlank() ? Strings.get("pane.sheet") : title);
        return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    Region getContent() {
        return content;
    }

    // [px] of the content below what shows of it: scrolled below the viewport, and below the screen down to the smallest
    // detent, where a sheet that rests there still shows its bottom, unless an iPhone's card ends its viewport there
    double hiddenBelow() {
        double below = 0;
        var viewport = scroll.getViewportBounds();
        double range = scroll.getVmax() - scroll.getVmin();
        if (viewport != null && range > 0) {
            double scrolled = Math.clamp((scroll.getVvalue() - scroll.getVmin()) / range, 0, 1);
            below = Math.max(0, content.getHeight() - viewport.getHeight()) * (1 - scrolled);
        }
        return below + Math.max(0, Math.clamp(scroll.getTranslateY(), 0, rest(smallestDetent())) - cardBelow);
    }

    // The content's padding for the safe area of the shell it came from, else the system's
    void pad() {
        var insets = Shell.safeArea(from);
        boolean none = insets == null || insets.equals(Insets.EMPTY);
        // a card in the middle stays out of the status bar as well
        boolean centered = StackPane.getAlignment(scroll) == Pos.CENTER;
        Chrome.padForSafeArea(content, none ? null : new Insets(centered ? insets.getTop() : 0, 0, insets.getBottom(), 0));
        setKeyboard(keyboard);
    }

    // Lifts the sheet a gap above the keyboard, which covers the sheet's own padding for the home indicator
    // first. A sheet squeezed between the keyboard and the status bar scrolls.
    void setKeyboard(double height) {
        keyboard = height;
        cardChanged();
        if (height <= 0 && getPadding().getTop() == 0 && getPadding().getBottom() == 0) {
            return;
        }
        // the content's padding as it is now, a restyle of it lifts the sheet again (constructor)
        double sheetPadding = showing ? content.snappedBottomInset() : 0;
        var safe = Shell.safeArea(from);
        double statusBar = height <= 0 || safe == null ? 0 : safe.getTop();
        setPadding(new Insets(statusBar, 0, height <= 0 ? 0 : Math.max(0, height - sheetPadding + Shell.KEYBOARD_GAP), 0));
    }

    // docked, it moves as the platform it is styled for, known from the CSS pass before its first layout
    @Override
    protected void layoutChildren() {
        boolean android = style.get() == Motion.Scheme.ANDROID;
        if (docked && android != material && motion == null && Double.isNaN(origin)) {
            material = android;
            placeShown();
        }
        // UIKit's sheet at its content's height follows that content, which lays it out when it changes, see resized
        if (at == BottomSheet.Detent.CONTENT && fillsScreen()) {
            resized.invalidated(bottomSheet.getChildren());
        }
        // UIKit's docked content keeps out of the home indicator where the dock ends at the screen's bottom, see Chrome.apply
        if (docked) {
            var safe = Shell.safeArea(from);
            boolean bottom = !material && safe != null && dockedBottom() >= screenHeight() - 0.5;
            Chrome.padForSafeArea(content, new Insets(0, 0, bottom ? safe.getBottom() : 0, 0));
        }
        // a docked one's rest follows its bottom and the screen's height, which only its own layout knows, after the area's
        if (docked && (dockedBottom() != restBottom || screenHeight() != restScreen)) {
            restBottom = dockedBottom();
            restScreen = screenHeight();
            resized.invalidated(heightProperty());
        }
        // an iPhone's card where the sheet is, again where its new height moved the detents
        double height = scroll.getHeight();
        fitCard();
        layOutScroll();
        if (scroll.getHeight() != height && fitCard()) {
            layOutScroll();
        }
    }

    // a docked one's clip ends above its bottom padding, and one that fills the screen reaches up from there over the
    // top app bar, as does a Material one taller than the area
    private void layOutScroll() {
        double bottom = getHeight() - snappedBottomInset();
        double top = 0;
        if (docked && fillsScreen()) {
            top = bottom - largeHeight();
        } else if (docked && material) {
            top = Math.min(0, bottom - Math.min(scroll.prefHeight(-1), scroll.maxHeight(-1)));
        }
        if (getClip() instanceof Rectangle clip) {
            clip.setY(top);
            clip.setWidth(getWidth());
            clip.setHeight(bottom - top);
        }
        if (top < 0) {
            double left = snappedLeftInset();
            layoutInArea(scroll, left, top, getWidth() - left - snappedRightInset(), bottom - top, 0, StackPane.getMargin(scroll),
                    HPos.CENTER, VPos.BOTTOM);
        } else {
            super.layoutChildren();
        }
    }

    // jumps a running slide to its end
    void finishMotion() {
        if (motion != null) {
            var end = motionEnd;
            motion.stop();
            motion = null;
            motionEnd = null;
            end.run();
        }
    }

    private void appear() {
        // for the sheet's whole life, so its drag and close match how it came up
        material = style.get() == Motion.Scheme.ANDROID;
        // UIAlertController's action sheet of iOS 27 without a source is a card in the middle
        alert = content instanceof ActionSheet && !material;
        // at the selected detent, else the smallest, as UISheetPresentationController and Compose's show()
        var chosen = bottomSheet != null ? bottomSheet.getSelectedDetent() : null;
        restAt(chosen != null && detents().contains(chosen) ? chosen : smallestDetent());
        StackPane.setAlignment(scroll, alert ? Pos.CENTER : Pos.BOTTOM_CENTER);
        var root = MobileRoot.of(host);
        keyboard = root == null ? 0 : root.getKeyboardOverlap();
        pad();
        // a text field under the scrim would keep its keyboard up
        requestFocus();
        if (alert) {
            scroll.setOpacity(0);
            alert(1, Motion.isReduced(this) ? 1 : ALERT_FROM, this::placeShown);
        } else if (Motion.isCrossFade(this) && !material) {
            // UIKit's sheet fades in where it shows, together with its dim
            progress = new SpringTransition(PRECISION, this::place);
            progress.set(1);
            scroll.setOpacity(0);
            fade(1, this::placeShown);
        } else if (material && !Motion.isCrossFade(this) && scheme.get() != MobileTheme.AndroidMotion.VIEWS) {
            // Compose's ModalBottomSheet from below the screen on its showMotionSpec, DefaultSpatial
            scrim.setOpacity(0);
            slide(sheetHeight(), rest(), 0, Motion.Token.DEFAULT_SPATIAL.spring(scheme.get(), this), 1, this::placeShown);
        } else if (material) {
            // the dialog's window of the Views scheme comes up a little and fades in over its dim, only fades with
            // cross-fade
            scrim.setOpacity(0);
            scroll.setOpacity(0);
            scroll.setTranslateY(rest() + (Motion.isCrossFade(this) ? 0 : area.getHeight() * OPEN_SLIDE));
            play(this::placeShown, new Timeline(
                    new KeyFrame(Motion.SHEET_OPEN, new KeyValue(scroll.translateYProperty(), rest(), Motion.ENTER),
                            new KeyValue(scroll.opacityProperty(), 1, Motion.ENTER)),
                    scrimFrame(1, Motion.SCRIM_IN)));
        } else {
            progress = new SpringTransition(PRECISION, this::place);
            progress.set(0);
            spring(1, 0, () -> progress.set(1));
        }
    }

    /**
     * @param fingerPixelsPerSecond downward at the release of a drag, NaN without one
     */
    private void hide(double fingerPixelsPerSecond) {
        if (!showing) {
            return;
        }
        showing = false;
        shownChanged();
        // the page underneath takes taps while the sheet is on its way out
        setMouseTransparent(true);
        if (motion != null) {
            motion.stop();
            motion = null;
        }
        boolean dragged = !Double.isNaN(fingerPixelsPerSecond);
        boolean fades = Motion.isCrossFade(this) && !dragged;
        // Compose's with its spring schemes, none for the Views scheme's window and cross-fade's fade
        Spring spring = !material || fades ? null
                : (dragged ? Motion.Token.DEFAULT_SPATIAL : Motion.Token.FAST_EFFECTS).spring(scheme.get(), this);
        if (alert) {
            alert(0, 1, this::remove);
        } else if (fades && !material) {
            // from where it is, e.g. while still fading in. A dragged one leaves with the finger as without cross-fade.
            // a drag to dismiss under Prefer Cross-Fade Transitions is not measured on iOS 27
            fade(0, this::remove);
        } else if (!material) {
            // from where it is with the speed it has, e.g. while still coming up
            spring(0, dragged ? -fingerPixelsPerSecond / way() : progress.getVelocity(), this::remove);
        } else if (spring != null) {
            // Compose's ModalBottomSheet: a released drag flings it to Hidden on its DefaultSpatial spring, a hide() on
            // its hideMotionSpec, FastEffects
            slide(scroll.getTranslateY(), sheetHeight(), dragged ? fingerPixelsPerSecond : 0, spring, 0, this::remove);
        } else if (dragged) {
            // the sheet settles out of the screen while the dialog's dim fades, as BottomSheetBehavior
            var settle = Motion.settleDuration(scroll.getHeight() - scroll.getTranslateY(), fingerPixelsPerSecond, area.getWidth(), area.getHeight());
            play(this::remove, new Timeline(
                    new KeyFrame(settle, new KeyValue(scroll.translateYProperty(), scroll.getHeight(), Motion.QUINTIC_OUT)),
                    scrimFrame(0, Motion.SCRIM_OUT)));
        } else {
            double down = fades ? 0 : area.getHeight() * CLOSE_SLIDE;
            play(this::remove, new Timeline(
                    new KeyFrame(Motion.SHEET_CLOSE, new KeyValue(scroll.opacityProperty(), 0, Motion.SHEET_CLOSING),
                            new KeyValue(scroll.translateYProperty(), scroll.getTranslateY() + down, Motion.SHEET_CLOSING)),
                    scrimFrame(0, Motion.SCRIM_OUT)));
        }
        closed();
    }

    // the dialog's linear dim, Compose's DefaultEffects with its springs (ModalBottomSheet's scrim)
    private KeyFrame scrimFrame(double opacity, Duration eased) {
        Spring effects = Motion.Token.DEFAULT_EFFECTS.spring(scheme.get(), this);
        return new KeyFrame(Motion.duration(effects, eased),
                new KeyValue(scrim.opacityProperty(), opacity, Motion.curve(effects, Interpolator.LINEAR)));
    }

    private void closed() {
        showing = false;
        shownChanged();
        pending = null;
        if (bottomSheet != null) {
            bottomSheet.selectedDetentProperty().removeListener(selected);
            bottomSheet.getDetents().removeListener(detentsChanged);
            // opens at its smallest the next time, as Compose's show()
            bottomSheet.setSelectedDetent(null);
        }
        var closed = onClose;
        onClose = null;
        if (closed != null) {
            closed.run();
        }
    }

    // a new view of the page docked the content, which keeps its detent
    private void handOver() {
        handedOver = true;
        showing = false;
        finishMotion();
        bottomSheet.selectedDetentProperty().removeListener(selected);
        bottomSheet.getDetents().removeListener(detentsChanged);
        releaseArea();
        if (list != null) {
            list.removePull(pull);
        }
    }

    // the screen, which outlives the sheet
    private void releaseArea() {
        area.widthProperty().removeListener(fit);
        area.heightProperty().removeListener(resized);
    }

    private void remove() {
        if (getParent() != null) {
            host.children().remove(this);
            // a sheet above that leaves after this one, e.g. both on a navigation, gives the focus back in its place
            for (Node node : host.children()) {
                if (node instanceof ModalSheet above && above.focusReturn.before() != null && of(above.focusReturn.before()) == this) {
                    focusReturn.handOver(above.focusReturn);
                }
            }
            focusReturn.restore(host, style.get());
            var shown = SheetContent.of(content);
            if (shown != null && !handedOver) {
                shown.removed();
            }
            // a BottomSheet that the app keeps would show as a card in its next sheet
            if (!handedOver) {
                content.pseudoClassStateChanged(CARD, false);
            }
        }
        // a sheet that the app keeps would hold on to the page's node
        focusReturn.clear();
        releaseArea();
        // a BottomSheet that the app keeps would drag the sheet that went
        if (list != null) {
            list.removePull(pull);
        }
    }

    private void shownChanged() {
        var shown = SheetContent.of(content);
        if (shown != null && !handedOver) {
            shown.shownChanged();
        }
    }

    private void play(Runnable end, Animation animation) {
        if (!Motion.isOn(this)) {
            end.run();
            return;
        }
        motionEnd = end;
        motion = animation;
        motion.setOnFinished(e -> finishMotion());
        motion.play();
    }

    // the sheet and its scrim together with cross-fade, on the slide's spring (Motion.SHEET)
    private void fade(double opacity, Runnable end) {
        var fade = new SpringTransition(PRECISION, value -> {
            double clamped = Math.max(0, Math.min(1, value));
            scroll.setOpacity(clamped);
            scrim.setOpacity(clamped);
        });
        fade.set(scroll.getOpacity());
        motionEnd = end;
        motion = fade;
        fade.setOnFinished(e -> finishMotion());
        fade.animateTo(Motion.SHEET, opacity);
        if (fade.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    // UIAlertController's one spring for the dim and the alpha from where they are, on the way in also the scale
    private void alert(double opacity, double scaleFrom, Runnable end) {
        if (!Motion.isOn(this)) {
            end.run();
            return;
        }
        var alert = new SpringTransition(PRECISION, shown -> {
            double clamped = Math.max(0, Math.min(1, shown));
            double scale = scaleFrom + (1 - scaleFrom) * shown;
            scroll.setOpacity(clamped);
            scrim.setOpacity(clamped);
            scroll.setScaleX(scale);
            scroll.setScaleY(scale);
        });
        alert.set(scroll.getOpacity());
        motionEnd = end;
        motion = alert;
        alert.setOnFinished(e -> finishMotion());
        alert.animateTo(Motion.ALERT, opacity);
        if (alert.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    /**
     * @param velocity [progress/s]
     */
    private void spring(double target, double velocity, Runnable end) {
        if (!Motion.isOn(this)) {
            end.run();
            return;
        }
        motionEnd = end;
        motion = progress;
        progress.setOnFinished(e -> finishMotion());
        progress.animateTo(Motion.SHEET, target, velocity);
        if (progress.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    // 1 shows the sheet at its detent, 0 has it just below the screen, and the scrim follows it below its smallest detent
    private void place(double progress) {
        double down = travel() - progress * way();
        scroll.setTranslateY(down);
        double lowest = travel() - rest(smallestDetent());
        scrim.setOpacity(lowest > 0 ? Math.max(0, Math.min(1, (travel() - down) / lowest)) : 1);
    }

    private void placeShown() {
        scrim.setOpacity(1);
        scroll.setOpacity(1);
        scroll.setTranslateY(rest());
        scroll.setScaleX(1);
        scroll.setScaleY(1);
    }

    // the screen's height until the first layout
    private double travel() {
        return scroll.getHeight() > 0 ? scroll.getHeight() : area.getHeight();
    }

    // [px] from the detent to just below the screen, the progress of iOS's spring
    private double way() {
        return Math.max(1, travel() - rest());
    }

    // [px] down to where it shows, which the scrim follows, without motion
    private void moveTo(double down) {
        if (material) {
            scroll.setTranslateY(down);
        } else {
            progress.set((travel() - down) / way());
        }
    }

    /**
     * From where it is to its detent: on iOS on its sheet spring, on Android on the spring of Compose's AnchoredDraggable
     * that the motion scheme has and with the Views scheme as BottomSheetBehavior settles, also the fade of a sheet that
     * was caught while it came up
     *
     * @param down            [px] the sheet's translateY
     * @param pixelsPerSecond downward, 0 for none
     */
    private void settle(double down, double pixelsPerSecond, Motion.Token token) {
        double to = rest();
        if (!material) {
            progress.set((travel() - down) / way());
            spring(1, -pixelsPerSecond / way(), () -> progress.set(1));
            return;
        }
        Spring spring = token.spring(scheme.get(), this);
        if (down == to || !Motion.isOn(this)) {
            placeShown();
        } else if (spring == null) {
            var settle = Motion.settleDuration(down - to, pixelsPerSecond, area.getWidth(), area.getHeight());
            play(this::placeShown, new Timeline(new KeyFrame(settle, new KeyValue(scroll.translateYProperty(), to, Motion.QUINTIC_OUT),
                    new KeyValue(scroll.opacityProperty(), 1, Motion.QUINTIC_OUT),
                    new KeyValue(scrim.opacityProperty(), 1, Motion.QUINTIC_OUT))));
        } else {
            slide(down, to, pixelsPerSecond, spring, 1, this::placeShown);
        }
    }

    /**
     * Compose's ModalBottomSheet on Android's spring schemes: the sheet on the spring of its SheetState from where it
     * is, with the finger's speed, and the scrim on its own DefaultEffects animation
     *
     * @param down            [px] the sheet's translateY to start from
     * @param pixelsPerSecond downward, 0 for none
     * @param dim             the scrim's opacity at the end
     */
    private void slide(double down, double to, double pixelsPerSecond, Spring spring, double dim, Runnable end) {
        if (!Motion.isOn(this)) {
            end.run();
            return;
        }
        // one caught while it fades with cross-fade shows whole
        scroll.setOpacity(1);
        dimFrom = scrim.getOpacity();
        dimTo = dim;
        Spring effects = Motion.Token.DEFAULT_EFFECTS.spring(scheme.get(), this);
        dimCurve = Motion.curve(effects);
        dimSeconds = Motion.duration(effects).toSeconds();
        slide.set(down);
        motionEnd = end;
        motion = slide;
        slide.setOnFinished(e -> finishMotion());
        slide.animateTo(spring, to, pixelsPerSecond);
        if (slide.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    private void slid(double down) {
        // stops at its top where the spring overshoots, which Compose's verticalScaleUp covers by stretching the sheet
        scroll.setTranslateY(Math.max(0, down));
        double eased = dimCurve.interpolate(0.0, 1.0, Math.min(1, slide.getCurrentTime().toSeconds() / dimSeconds));
        scrim.setOpacity(dimFrom + (dimTo - dimFrom) * eased);
    }

    /**
     * Compose's modalBottomSheetFlingBehavior slows a fling down within its BoundaryDampeningZone above Hidden, no slower
     * than the velocity threshold where it was a fling
     *
     * @param above [px] from the sheet to Hidden
     */
    static double dampened(double pixelsPerSecond, double above) {
        if (pixelsPerSecond <= 0 || above >= DAMPENING_ZONE) {
            return pixelsPerSecond;
        }
        double factor = Math.max(0, above) / DAMPENING_ZONE;
        double dampened = pixelsPerSecond * factor * factor;
        return pixelsPerSecond >= DISMISS_FLING ? Math.max(dampened, DISMISS_FLING) : dampened;
    }

    // UIKit's sheet with a large() detent, which reaches up to the status bar whatever its content (measured), also a
    // docked one over the top app bar, at the compact width only until the iPad's page and form sheets are built
    private boolean fillsScreen() {
        return !material && !alert && bottomSheet != null && detents().contains(BottomSheet.Detent.LARGE)
                && area.getWidth() < Shell.MEDIUM_WIDTH;
    }

    // [px] the content's least height, its viewport's while it fills the screen, so its surface and footer reach the bottom
    double fillHeight() {
        return fillsScreen() ? scroll.getHeight() - scroll.snappedTopInset() - scroll.snappedBottomInset() : 0;
    }

    // UIKit's sheet below large() on an iPhone floats as a card in from the sides and the bottom of the screen, here as
    // the scroll pane's margin at the sides, where its skin would put the scroll bar into a padding, and its bottom
    // padding: down to the smallest detent its viewport ends at the card's bottom, which the viewport draws, and below
    // it the card moves down whole. Above the keyboard the gap takes the bottom inset's place. In layout, true where
    // its margin changed.
    private boolean fitCard() {
        boolean card = floats();
        double down = scroll.getTranslateY();
        double inset = card ? scroll.snapSpaceX(cardInset(down)) : 0;
        cardBelow = card ? scroll.snapSpaceY(Math.clamp(down, 0, rest(smallestDetent()))) : 0;
        var padding = new Insets(0, 0, cardBelow + (keyboard > 0 ? 0 : inset), 0);
        if (!padding.equals(scroll.getPadding())) {
            scroll.setPadding(padding);
        }
        // in step where only a new height took the inset across zero, e.g. on a rotation, styled in the next pulse
        styleCard(inset > 0);
        if (inset == cardSide) {
            return false;
        }
        cardSide = inset;
        StackPane.setMargin(scroll, inset > 0 ? new Insets(0, inset, 0, inset) : null);
        return true;
    }

    // before the pulse's CSS pass, the card's look where the sheet's move, the screen's width or the keyboard takes its
    // inset across zero, and its inset and padding in the layout after
    private void cardChanged() {
        styleCard(floats() && scroll.snapSpaceX(cardInset(scroll.getTranslateY())) > 0);
        requestLayout();
    }

    private void styleCard(boolean card) {
        scroll.pseudoClassStateChanged(CARD, card);
        content.pseudoClassStateChanged(CARD, card);
    }

    // as UIKit's sheet on an iPhone, docked as its undimmed one, see fitCard
    private boolean floats() {
        return !material && style.get() != Motion.Scheme.ANDROID && !alert && bottomSheet != null
                && area.getWidth() < Shell.MEDIUM_WIDTH;
    }

    // [px] the card's inset, which closes on the way from the next detent below large() up to it and is none for a sheet
    // with large() alone
    private double cardInset(double down) {
        if (!fillsScreen()) {
            return CARD_INSETS[0];
        }
        double next = Double.POSITIVE_INFINITY;
        for (var detent : detents()) {
            double rest = rest(detent);
            if (rest > 0) {
                next = Math.min(next, rest);
            }
        }
        if (next == Double.POSITIVE_INFINITY) {
            return 0;
        }
        double up = Math.clamp(1 - down / next, 0, 1);
        int i = 1;
        while (CARD_PROGRESS[i] < up) {
            i++;
        }
        double along = (up - CARD_PROGRESS[i - 1]) / (CARD_PROGRESS[i] - CARD_PROGRESS[i - 1]);
        return CARD_INSETS[i - 1] + along * (CARD_INSETS[i] - CARD_INSETS[i - 1]);
    }

    // [px] from the status bar to the bottom of the screen, a docked one's to its bottom above a floating bar
    private double largeHeight() {
        var safe = Shell.safeArea(from);
        double statusBar = safe == null ? 0 : safe.getTop();
        return (docked ? dockedBottom() : area.getHeight()) - statusBar;
    }

    // [px] from the shell's top to a docked one's bottom above a floating bar, where it lies by layout, which a slide of
    // the page does not move
    private double dockedBottom() {
        double below = 0;
        for (Node node = this; node != null && !(node instanceof Shell); node = node.getParent()) {
            below += node.getLayoutY();
        }
        return below + getHeight() - snappedBottomInset();
    }

    // [px] the screen's height, a docked one's its shell's
    private double screenHeight() {
        var shell = docked ? Shell.of(this) : null;
        return shell != null ? shell.getHeight() : area.getHeight();
    }

    // [px] a docked Material sheet's most, from the page view's top to its bottom above a floating bar, as
    // BottomSheetScaffold measures its sheet in the whole scaffold, whose top is the window's edge to edge
    private double scaffoldHeight() {
        return getLayoutY() + getHeight() - snappedBottomInset();
    }

    // [px] as tall as its content, as a sheet that does not fill the screen, capped as one
    private double contentHeight() {
        double width = Math.min(area.getWidth() - 2 * cardSide, MAX_SHEET_WIDTH) - scroll.snappedLeftInset() - scroll.snappedRightInset();
        double height = scroll.snappedTopInset() + bottomSheet.contentHeight(width) + scroll.snappedBottomInset() - cardBelow;
        return Math.min(height, area.getHeight() * MAX_SHEET_HEIGHT);
    }

    // the height it has, or will have until its first layout
    private double sheetHeight() {
        return scroll.getHeight() > 0 ? scroll.getHeight() : Math.min(scroll.prefHeight(-1), scroll.maxHeight(-1));
    }

    // to a detent the app selected while it shows, as Compose's expand() and partialExpand() and on iOS on its sheet
    // spring (not measured)
    private void select(BottomSheet.Detent detent) {
        if (!showing || alert || detent == null || !detents().contains(detent)) {
            return;
        }
        if (!Double.isNaN(origin)) {
            // a finger holds it, which keeps it until it lets go and the sheet settles at the app's detent
            pending = detent;
            return;
        }
        if (detent.equals(at)) {
            return;
        }
        double down = scroll.getTranslateY();
        // [px/s] of a sheet on its way, e.g. while it comes up
        double pixelsPerSecond = material || motion != progress ? 0 : -progress.getVelocity() * way();
        if (motion != null) {
            motion.stop();
            motion = null;
            motionEnd = null;
        }
        if (!material) {
            // one that fades in with cross-fade shows whole
            scroll.setOpacity(1);
        }
        boolean up = rest(detent) < down;
        restAt(detent);
        settle(down, pixelsPerSecond, up ? Motion.Token.DEFAULT_SPATIAL : Motion.Token.FAST_EFFECTS);
    }

    // the app's new detents while it shows size it anew, at its detent or the largest where that went
    private void detentsChanged() {
        scroll.requestLayout();
        if (!detents().contains(at)) {
            restAt(largestDetent());
        }
        resized.invalidated(bottomSheet.getDetents());
    }

    // rests at the detent from here on and tells the app
    private void restAt(BottomSheet.Detent detent) {
        at = detent;
        if (bottomSheet != null) {
            bottomSheet.setSelectedDetent(detent);
        }
    }

    private List<BottomSheet.Detent> detents() {
        return bottomSheet != null && !bottomSheet.getDetents().isEmpty() ? bottomSheet.getDetents() : List.of(BottomSheet.Detent.CONTENT);
    }

    BottomSheet.Detent largestDetent() {
        return Collections.max(detents(), byHeight);
    }

    private BottomSheet.Detent smallestDetent() {
        return Collections.min(detents(), byHeight);
    }

    // the one that rests there, the larger of two at one height
    private BottomSheet.Detent detentAt(double rest) {
        BottomSheet.Detent found = null;
        for (var detent : detents()) {
            if (rest(detent) == rest && (found == null || byHeight.compare(detent, found) > 0)) {
                found = detent;
            }
        }
        return found != null ? found : largestDetent();
    }

    // [px] down to where the sheet shows at each detent, from its largest
    private double[] rests() {
        return detents().stream().mapToDouble(this::rest).distinct().sorted().toArray();
    }

    private double rest() {
        return rest(at);
    }

    /**
     * @return [px] the sheet's translateY at the detent, 0 shows all of it
     */
    private double rest(BottomSheet.Detent detent) {
        if (detent == BottomSheet.Detent.LARGE || alert) {
            return 0;
        }
        double height = sheetHeight();
        if (detent == BottomSheet.Detent.CONTENT) {
            return fillsScreen() ? Math.max(0, height - contentHeight()) : 0;
        }
        if (detent != BottomSheet.Detent.MEDIUM) {
            double above = detent.getHeight();
            if (floats() && (!docked || dockedBottom() >= screenHeight() - 0.5)) {
                // UIKit's custom detent on an iPhone, a card as high as the height and the home indicator's safe area
                // scaled to its width, 8 pt above the bottom (native-reference.md "Sheet with one custom detent, rule"),
                // docked where it ends at the screen's bottom
                var safe = Shell.safeArea(from);
                double width = area.getWidth();
                double card = (above + (safe == null ? 0 : safe.getBottom())) * (width - 2 * CARD_INSETS[0]) / width;
                above = card + CARD_INSETS[0];
            } else if (floats()) {
                // on a dock not ending at the screen's bottom a card as high as the height, as UIKit's is never shorter
                above += CARD_INSETS[0];
            }
            return Math.max(0, height - above);
        }
        double screen = area.getHeight();
        double medium;
        if (!material && !docked) {
            // UIKit's medium(), its card's top where the iPhone 14 Pro's is, the only screen measured
            medium = screen * (1 - MEDIUM_TOP);
        } else if (!material && floats()) {
            // docked, its card's top where the undimmed sheet's is in the screen (native-reference.md "Undimmed sheet"),
            // above a floating bar a shorter card, none on a dock that ends above that top
            medium = Math.max(0, dockedBottom() - screenHeight() * MEDIUM_TOP);
        } else if (!material) {
            // a docked one's medium() "approximately half the height of the screen", not measured
            medium = screen / 2;
        } else if (scheme.get() == MobileTheme.AndroidMotion.VIEWS) {
            // BottomSheetBehavior's calculatePeekHeight with its default auto peek height
            medium = Math.max(PEEK_HEIGHT_MIN, screen - area.getWidth() * 9 / 16);
        } else {
            // Compose's calculatePartiallyExpandedOffset with its default isBottomSheetPartiallyExpandedDeterministicEnabled
            medium = Math.min(screen / 2, height / 2);
        }
        return Math.max(0, height - medium);
    }

    /**
     * Where the sheet goes from where a drag let go of it, to one of its detents or away. With Compose's motion schemes
     * as its ModalBottomSheet: a fling goes on to the next one in its direction, a slower finger as well once it is past
     * the positional threshold from the one behind it, one at rest to the nearest (AnchoredDraggable's computeTarget).
     * With the Views scheme as BottomSheetBehavior with fitToContents (onViewReleased, shouldHide), whose collapsed
     * state is the smallest detent. On iOS a fast finger goes on to the next one in its direction (not measured), a
     * slower one takes it away once it is past half of what shows of it at the smallest detent (measured), else to the
     * nearest.
     *
     * @param scheme          null on iOS
     * @param rests           [px] down to each detent, from the largest
     * @param hidden          [px] down to just below the screen
     * @param down            [px] where it was let go
     * @param pixelsPerSecond downward at the release
     * @return one of the rests or hidden
     */
    static double settles(MobileTheme.AndroidMotion scheme, double[] rests, double hidden, double down, double pixelsPerSecond) {
        double expanded = rests[0];
        double lowest = rests[rests.length - 1];
        if (scheme == null) {
            if (Math.abs(pixelsPerSecond) > DISMISS_VELOCITY) {
                var anchors = DoubleStream.concat(DoubleStream.of(rests), DoubleStream.of(hidden)).toArray();
                return next(anchors, down, pixelsPerSecond > 0);
            }
            return down - lowest > (hidden - lowest) * DISMISS_FRACTION ? hidden : nearest(rests, down);
        }
        if (scheme == MobileTheme.AndroidMotion.VIEWS) {
            if (pixelsPerSecond < 0) {
                return expanded;
            }
            if (down >= lowest && Math.abs(down + HIDE_FRICTION * pixelsPerSecond - lowest) / (hidden - lowest) > HIDE_THRESHOLD) {
                return pixelsPerSecond > HIDE_VELOCITY || down > (hidden + expanded) / 2 ? hidden : expanded;
            }
            if (pixelsPerSecond == 0) {
                return Math.abs(down - expanded) < Math.abs(down - lowest) ? expanded : lowest;
            }
            return lowest;
        }
        var anchors = DoubleStream.concat(DoubleStream.of(rests), DoubleStream.of(hidden)).toArray();
        if (pixelsPerSecond == 0) {
            return nearest(anchors, down);
        }
        boolean forward = pixelsPerSecond > 0;
        if (Math.abs(pixelsPerSecond) >= DISMISS_FLING) {
            return next(anchors, down, forward);
        }
        double above = next(anchors, down, false);
        double below = next(anchors, down, true);
        boolean past = Math.abs((forward ? above : below) - down) >= DISMISS_DISTANCE;
        return forward == past ? below : above;
    }

    // as DraggableAnchors.closestAnchor, the later one of two as near
    private static double nearest(double[] anchors, double down) {
        double nearest = anchors[0];
        for (double anchor : anchors) {
            if (Math.abs(down - anchor) <= Math.abs(down - nearest)) {
                nearest = anchor;
            }
        }
        return nearest;
    }

    // as DraggableAnchors.closestAnchor(position, searchUpwards): the nearest at or past it in the direction, else the last
    private static double next(double[] anchors, double down, boolean downward) {
        double next = anchors[anchors.length - 1];
        double distance = Double.POSITIVE_INFINITY;
        for (double anchor : anchors) {
            double ahead = downward ? anchor - down : down - anchor;
            if (ahead >= 0 && ahead <= distance) {
                next = anchor;
                distance = ahead;
            }
        }
        return next;
    }

    private final Node from;
    // the root's layer, null for a docked sheet
    private final MobileRoot.LayerRegion host;
    // the layer, or the page's content that a docked sheet is on, whose size is the sheet's screen
    private final Region area;
    private final boolean docked;
    private final Region content;
    // the content when it is one, null otherwise, which rests only at CONTENT
    private final BottomSheet bottomSheet;
    private final ChangeListener<BottomSheet.Detent> selected = (obs, old, detent) -> select(detent);
    // the detents by the height each has here, the smallest first
    private final Comparator<BottomSheet.Detent> byHeight = BottomSheet.Detent.byHeight(detent -> -rest(detent));
    private BottomSheet.Detent at = BottomSheet.Detent.CONTENT;
    private final Region scrim = Scrim.create(this::hide);
    private final ScrollPane scroll;
    private final Scrolling.Pull pull;
    private final StyleableObjectProperty<Motion.Scheme> style = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private Runnable onClose;
    private boolean showing = true;
    // a new sheet took the content over
    private boolean handedOver;
    private boolean material;
    // the action sheet's card in the middle on iOS, which moves as UIAlertController's alert and is not dragged
    private boolean alert;
    // [px] the keyboard's overlap of the root
    private double keyboard;
    // the scene's focus owner when it was shown, until it has gone
    private final FocusReturn focusReturn = new FocusReturn();
    // on the way in or out, also for the tests
    Animation motion;
    private SpringTransition progress;
    // Android's sheet on Compose's springs, see slide
    private final SpringTransition slide = new SpringTransition(SLIDE_PRECISION, this::slid);
    private double dimFrom;
    private double dimTo;
    private Interpolator dimCurve;
    private double dimSeconds;
    private Runnable motionEnd;
    // [px] the sheet's translateY where the finger's pull started, NaN while no finger holds it
    private double origin = Double.NaN;
    // the detent the app selected while a finger held the sheet, where the release takes it
    private BottomSheet.Detent pending;
    // a medium detent's rest follows the sheet's and the screen's height, e.g. after the first layout or the keyboard,
    // and a content detent's its content's
    private final InvalidationListener resized = obs -> {
        if (showing && !alert && motion == null && Double.isNaN(origin)) {
            moveTo(rest());
        }
    };
    // [px] a docked one's bottom and screen height at its last layout, see layoutChildren
    private double restBottom = Double.NaN;
    private double restScreen = Double.NaN;
    private final InvalidationListener detentsChanged = obs -> detentsChanged();
    private final InvalidationListener fit = obs -> cardChanged();
    // [px] of the scroll pane's bottom padding that ends an iPhone's card where the screen shows it, see fitCard
    private double cardBelow;
    // [px] of the scroll pane's margin at either side, see fitCard
    private double cardSide;
    // of a BottomSheet's own list, which the pull drags down too
    private Scrolling list;

    private static final double MAX_SHEET_HEIGHT = 0.92;
    private static final double MAX_SHEET_WIDTH = 600;
    private static final double PRECISION = 0.001;
    // [px] of the slide on a spring of Compose's
    private static final double SLIDE_PRECISION = 0.1;
    // the card's scale as it comes in, measured on UIAlertController's action sheet without a source
    private static final double ALERT_FROM = 1.2;
    // BottomSheetDialog's window of the Views scheme comes 15 % of the screen up and leaves 12 % down
    private static final double OPEN_SLIDE = 0.15;
    private static final double CLOSE_SLIDE = 0.12;
    // UIKit's medium() card's top on the iPhone 14 Pro, 403.69 of its 852 pt (native-reference.md "Sheets and popovers")
    private static final double MEDIUM_TOP = 403.69 / 852;
    // UIKit's card's inset [pt] by its way up to large(): 8 pt at rest below it, closing continuously while dragged up
    // from medium (native-reference.md "Sheets and popovers", p17)
    private static final double[] CARD_PROGRESS = {0, 0.10, 0.25, 0.50, 0.75, 0.90, 1};
    private static final double[] CARD_INSETS = {8, 6.0, 5.1, 4.1, 1.8, 0.6, 0};
    // a drag that dismisses the sheet on iOS, of its height at the smallest detent (native-reference.md "Sheets and
    // popovers", slow-drag dismiss threshold: large-only 793 pt gone after 415, medium 440.3 pt after 230, not at 220.2),
    // and a fling [px/s] that goes on to the next, not measured
    private static final double DISMISS_FRACTION = 0.5;
    private static final double DISMISS_VELOCITY = 1000;
    // Compose's BottomSheetDefaults.PositionalThreshold [dp] and AnchoredDraggableMinFlingVelocity [dp/s]
    private static final double DISMISS_DISTANCE = 56;
    private static final double DISMISS_FLING = 125;
    // [dp] Compose's BottomSheetDefaults.BoundaryDampeningZone
    private static final double DAMPENING_ZONE = 125;
    // BottomSheetBehavior's DEFAULT_SIGNIFICANT_VEL_THRESHOLD, in the device's pixels there, its HIDE_FRICTION [s] and
    // HIDE_THRESHOLD of the peek height
    private static final double HIDE_VELOCITY = 500;
    private static final double HIDE_FRICTION = 0.1;
    private static final double HIDE_THRESHOLD = 0.5;
    // [dp] BottomSheetBehavior's design_bottom_sheet_peek_height_min
    private static final double PEEK_HEIGHT_MIN = 64;
    private static final PseudoClass CARD = PseudoClass.getPseudoClass("card");

    private static final CssMetaData<ModalSheet, Motion.Scheme> MOTION = Motion.styleMetaData(sheet -> sheet.style);
    private static final CssMetaData<ModalSheet, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(sheet -> sheet.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION, SCHEME);

}
