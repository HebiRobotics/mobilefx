package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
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
import java.util.Objects;
import java.util.stream.DoubleStream;

/**
 * A sheet over a scrim on the root's sheet layer ("overlay"), as shown by {@link Shell#showSheet}. The content sits
 * in a ScrollPane ("sheet-scroll") at the bottom. On an iPhone at the large detent it reaches from the status bar
 * down, on an iPad it is a form sheet's card, and UIAlertController's action sheet sits in the middle. The sheet slides
 * up over the fading scrim. It can be dragged down and between the {@link BottomSheet}'s detents, as the platform moves
 * its own (see {@link Motion}). A
 * drag up below the largest detent moves the sheet before its content scrolls, as UISheetPresentationController's
 * prefersScrollingExpandsWhenScrolledToEdge and the nested scrolling of Compose's ModalBottomSheet do. The action
 * sheet's card moves as the alert does instead. The sheet takes the focus while it shows and stays a gap above the
 * keyboard. A sheet {@link #dock}ed on a page has no scrim and does not close.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class ModalSheet extends StackPane implements LayerEntry {

    /**
     * Shows the content over the root above the node, on top of any sheet already shown on that root. The earlier sheet
     * stays as it is under the new sheet's scrim, as with UIKit's sheet presented from a sheet. Compose's stacked
     * ModalBottomSheets do the same. A detached node shows nothing, runs onClose at once, and returns null.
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
                // the sheet shown before with this content goes at once, also one still on its way out. The new sheet
                // gives the focus back in its place
                focusBefore = previous.focusReturn.take();
                // the content stays with the new sheet, so the app sees no hide
                previous.handedOver = true;
                handedOver = true;
                previous.finishMotion();
                previous.closed();
                previous.release();
                if (previous.getParent() != null) {
                    overlays.remove(previous);
                }
            }
        }
        var sheet = new ModalSheet(from, host, host, content, onClose);
        sheet.focusReturn.capture(host, focusBefore);
        MobileRoot.inheritStyle(sheet, from);
        host.show(sheet);
        // styled as it joins, since the next lines read its styled values. Its motion style decides what it is, where
        // and how it comes in, and its padding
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
     * Docks the sheet at the bottom of a page's content, as Compose's BottomSheetScaffold does. UIKit's sheet does the
     * same up to its largestUndimmedDetentIdentifier. It has no scrim, so the content behind it takes taps. It rests at
     * its selected detent or its smallest, and a drag moves it between its detents but not away. A sheet docked before
     * goes, and the new one rests where it did, for example in each new view of the page.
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
     * Takes the sheet off the page it was docked on and tells the app
     */
    static void undock(BottomSheet content) {
        if (content != null && content.getProperties().remove(ModalSheet.class) instanceof ModalSheet sheet) {
            sheet.closed();
            sheet.release();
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
        // scrolls when taller than the screen, such as the action sheet on a phone in landscape
        scroll = new ScrollPane(content) {
            @Override
            protected double computePrefHeight(double width) {
                if (fillsScreen()) {
                    return largeHeight();
                }
                // the skin asks the content without a width, which counts a wrapped message as one line
                return snappedTopInset() + content.prefHeight(contentWidth()) + snappedBottomInset() - cardBelow;
            }

            @Override
            protected double computeMaxHeight(double width) {
                // as tall as the sheet, a fixed maximum would stretch it and leave the sheet at its top
                if (fillsScreen()) {
                    return largeHeight();
                }
                return Math.min(computePrefHeight(width), docked && material ? scaffoldHeight() : mostHeight());
            }

            @Override
            protected double computeMaxWidth(double height) {
                // a card is as wide as its margins leave it, see fitCard
                return fillsScreen() || floats() ? Double.MAX_VALUE : MAX_SHEET_WIDTH;
            }
        };
        scroll.getStyleClass().add("sheet-scroll");
        if (bottomSheet != null) {
            scroll.getStyleClass().add("bottom-sheet-scroll");
            frame = new SheetFrame(bottomSheet, scroll);
            scroll.getProperties().put(SheetFrame.class, frame);
        } else {
            frame = null;
        }
        Skins.verticalOnly(scroll);
        pull = new Scrolling.Pull() {

            @Override
            public void pulled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                if (Double.isNaN(origin)) {
                    origin = rest();
                    if (motion != null) {
                        // caught on its way, the drag continues from where it is
                        motion.stop();
                        motion = null;
                        motionEnd = null;
                        origin = moved.get() - pixels;
                        if (!material) {
                            // one caught while it fades with cross-fade shows whole
                            scroll.setOpacity(1);
                        }
                    }
                }
                double down = origin + pixels;
                if (pixels <= -roomUp()) {
                    // at the largest detent or back above where the drag caught it, the content scrolls from here on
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
                    dismiss(pixelsPerSecond);
                } else {
                    // snaps to the detent the app selected during the drag, else to the one the release picked. A
                    // docked sheet dragged away returns to its smallest detent
                    restAt(chosen != null ? chosen : to >= hidden ? smallestDetent() : detentAt(to));
                    settle(down, pixelsPerSecond, Motion.Token.DEFAULT_SPATIAL);
                }
            }

            @Override
            public void canceled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                // back to its detent however far it was, or to the one the app selected meanwhile. A changed detent
                // only applies once the touch ends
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
        area.widthProperty().addListener(screen);
        area.heightProperty().addListener(screen);
        if (bottomSheet != null) {
            bottomSheet.selectedDetentProperty().addListener(selected);
            bottomSheet.getDetents().addListener(detentsChanged);
            // its footer stays where the sheet shows, also while it moves or the keyboard squeezes it
            scroll.vvalueProperty().addListener(pin);
            scroll.translateYProperty().addListener(pin);
            scroll.viewportBoundsProperty().addListener(pin);
        }
        scroll.heightProperty().addListener(resized);
        area.heightProperty().addListener(resized);
        // the safe area set by pad and the stylesheet's padding, styled by the scroll pane's skin in its CSS pass
        content.insetsProperty().addListener(padded);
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
     * Goes from the largest detent to the next smaller one with Compose's motion schemes, as its ModalBottomSheet
     * does on back, else closes
     */
    void back() {
        var rests = rests();
        if (showing && material && scheme.get() != MobileTheme.AndroidMotion.VIEWS && rests.length > 1 && rest() == rests[0]) {
            bottomSheet.setSelectedDetent(detentAt(rests[1]));
        } else if (!docked) {
            dismiss(Double.NaN);
        }
    }

    // the drag handle's action for a screen reader. It expands the sheet below its largest detent as Compose's drag
    // handle does, else closes it. A docked one collapses to its smallest detent as in BottomSheetScaffold
    void grabbed() {
        if (showing && bottomSheet != null && !at.equals(largestDetent())) {
            bottomSheet.setSelectedDetent(largestDetent());
        } else if (docked) {
            bottomSheet.setSelectedDetent(smallestDetent());
        } else {
            dismiss(Double.NaN);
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

    // Up from the viewport's bottom by what is below the screen down to the smallest detent. A sheet resting there still
    // shows its footer, unless an iPhone's card ends its viewport there. :content-under while content runs on under it
    void pinFooter() {
        double below = Math.max(0, Math.clamp(scroll.getTranslateY(), 0, rest(smallestDetent())) - cardBelow);
        var footer = bottomSheet.getFooter();
        footer.setTranslateY(-below);
        footer.pseudoClassStateChanged(CONTENT_UNDER, scrollRange() - scrolled() + below >= 0.5);
    }

    // The content's padding for the safe area of the shell it came from, else the system's
    void pad() {
        var insets = Shell.safeArea(from);
        boolean none = insets == null || insets.equals(Insets.EMPTY);
        if (isForm()) {
            // its card ends above the home indicator
            Chrome.padForSafeArea(content, Insets.EMPTY);
        } else {
            // a card in the middle stays out of the status bar as well
            boolean centered = StackPane.getAlignment(scroll) == Pos.CENTER;
            boolean sides = isFullScreen();
            Chrome.padForSafeArea(content, none ? null : new Insets(centered ? insets.getTop() : 0, sides ? insets.getRight() : 0,
                    insets.getBottom(), sides ? insets.getLeft() : 0));
        }
        setKeyboard(keyboard);
    }

    // Lifts the sheet a gap above the keyboard. The keyboard covers the sheet's own padding for the home indicator
    // first. A sheet squeezed between the keyboard and the status bar scrolls. A centered card moves up only as far as
    // the keyboard needs, see cardGap.
    void setKeyboard(double height) {
        keyboard = height;
        cardChanged();
        if (height <= 0 && getPadding().getTop() == 0 && getPadding().getBottom() == 0) {
            return;
        }
        // the content's current padding, a restyle lifts the sheet again (constructor)
        double sheetPadding = showing ? content.snappedBottomInset() : 0;
        double top = height <= 0 ? 0 : isCentered() ? Math.min(FORM_KEYBOARD_TOP, (area.getHeight() - largeHeight()) / 2) : topEdge();
        setPadding(new Insets(top, 0, height <= 0 ? 0 : Math.max(0, height - sheetPadding + Shell.KEYBOARD_GAP), 0));
    }

    private void paddingChanged() {
        if (showing && !docked) {
            setKeyboard(keyboard);
        }
    }

    // docked, it moves as the platform it is styled for, known from the CSS pass before its first layout
    @Override
    protected void layoutChildren() {
        boolean android = style.get() == Motion.Scheme.ANDROID;
        if (docked && android != material && motion == null && Double.isNaN(origin)) {
            material = android;
            placeShown();
        }
        // UIKit's sheet at its content's height follows that content, which lays the sheet out when it changes, see
        // resized
        if (at == BottomSheet.Detent.CONTENT && fillsScreen()) {
            resized.invalidated(bottomSheet.getChildren());
        }
        // UIKit's docked content keeps out of the home indicator where the dock ends at the screen's bottom, see
        // Chrome.apply
        if (docked) {
            var safe = Shell.safeArea(from);
            boolean bottom = !material && safe != null && dockedBottom() >= screenHeight() - 0.5;
            Chrome.padForSafeArea(content, new Insets(0, 0, bottom ? safe.getBottom() : 0, 0));
        }
        // a docked one's rest follows its bottom and the screen's height, which only its own layout knows, after the
        // area's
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

    // a docked sheet's clip ends above its bottom padding. One that fills the screen reaches up from there over the
    // top app bar, and so does a Material one taller than the area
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
        // not only the part above the keyboard and below the status bar, see setKeyboard
        scrim.resizeRelocate(0, 0, getWidth(), getHeight());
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
        // at the selected detent, else the smallest, as UISheetPresentationController and Compose's show() do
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
            // the dialog's window of the Views scheme comes up a little and fades in over its dim. With cross-fade it
            // only fades
            scrim.setOpacity(0);
            scroll.setOpacity(0);
            moved.set(rest() + (Motion.isCrossFade(this) ? 0 : area.getHeight() * OPEN_SLIDE));
            play(this::placeShown, new Timeline(
                    new KeyFrame(Motion.SHEET_OPEN, new KeyValue(moved, rest(), Motion.ENTER),
                            new KeyValue(scroll.opacityProperty(), 1, Motion.ENTER)),
                    scrimFrame(1, Motion.SCRIM_IN)));
        } else {
            progress = new SpringTransition(PRECISION, this::place);
            progress.set(0);
            spring(1, 0, () -> progress.set(1));
        }
    }

    // the user's close by a drag, a tap on the scrim, back, or the drag handle's action. The content passes it on to
    // the app.
    private void dismiss(double fingerPixelsPerSecond) {
        var shown = SheetContent.of(content);
        if (showing && shown != null && !handedOver) {
            shown.dismissed();
        }
        hide(fingerPixelsPerSecond);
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
            // from where it is, for example while still fading in. A dragged one leaves with the finger as without
            // cross-fade. A drag to dismiss under Prefer Cross-Fade Transitions is not measured on iOS 27
            fade(0, this::remove);
        } else if (!material) {
            // from where it is with its current speed, for example while still coming up
            spring(0, dragged ? -fingerPixelsPerSecond / way() : progress.getVelocity(), this::remove);
        } else if (spring != null) {
            // Compose's ModalBottomSheet: a released drag flings it to Hidden on its DefaultSpatial spring, and a
            // hide() uses its hideMotionSpec, FastEffects
            slide(moved.get(), sheetHeight(), dragged ? fingerPixelsPerSecond : 0, spring, 0, this::remove);
        } else if (dragged) {
            // the sheet slides out of the screen while the dialog's dim fades, as in BottomSheetBehavior
            var settle = Motion.settleDuration(scroll.getHeight() - moved.get(), fingerPixelsPerSecond, area.getWidth(), area.getHeight());
            play(this::remove, new Timeline(
                    new KeyFrame(settle, new KeyValue(moved, scroll.getHeight(), Motion.QUINTIC_OUT)),
                    scrimFrame(0, Motion.SCRIM_OUT)));
        } else {
            double down = fades ? 0 : area.getHeight() * CLOSE_SLIDE;
            play(this::remove, new Timeline(
                    new KeyFrame(Motion.SHEET_CLOSE, new KeyValue(scroll.opacityProperty(), 0, Motion.SHEET_CLOSING),
                            new KeyValue(moved, moved.get() + down, Motion.SHEET_CLOSING)),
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
        release();
        if (list != null) {
            list.removePull(pull);
        }
    }

    // the screen and the content, which outlive the sheet
    private void release() {
        area.widthProperty().removeListener(screen);
        area.heightProperty().removeListener(screen);
        area.heightProperty().removeListener(resized);
        content.insetsProperty().removeListener(padded);
        scroll.vvalueProperty().removeListener(pin);
        scroll.translateYProperty().removeListener(pin);
        scroll.viewportBoundsProperty().removeListener(pin);
        if (frame != null) {
            frame.release();
        }
    }

    private void remove() {
        if (getParent() != null) {
            host.children().remove(this);
            // a sheet above that leaves after this one, for example both on a navigation, gives the focus back in its
            // place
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
        release();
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

    // UIAlertController's one spring for the dim and the alpha from where they are, and on the way in also the scale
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

    // 1 shows the sheet at its detent and 0 has it just below the screen. Below its smallest detent the scrim follows
    // it
    private void place(double progress) {
        double down = travel() - progress * way();
        moved.set(down);
        double lowest = travel() - rest(smallestDetent());
        scrim.setOpacity(lowest > 0 ? Math.max(0, Math.min(1, (travel() - down) / lowest)) : 1);
    }

    private void placeShown() {
        scrim.setOpacity(1);
        scroll.setOpacity(1);
        moved.set(rest());
        scroll.setScaleX(1);
        scroll.setScaleY(1);
    }

    // [px] from the sheet's top to the bottom of the screen, the screen's height until the first layout
    private double travel() {
        return scroll.getHeight() > 0 ? scroll.getHeight() + cardGap : area.getHeight();
    }

    // [px] from the detent to just below the screen, the progress of iOS's spring
    private double way() {
        return Math.max(1, travel() - rest());
    }

    // [px] down to where it shows, which the scrim follows, without motion
    private void moveTo(double down) {
        if (material) {
            moved.set(down);
        } else {
            progress.set((travel() - down) / way());
        }
    }

    /**
     * Moves from where it is to its detent. On iOS it uses the sheet spring. On Android it uses the motion scheme's
     * spring of Compose's AnchoredDraggable, and with the Views scheme the motion of BottomSheetBehavior. Also fades in
     * a sheet that was caught while it came up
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
            play(this::placeShown, new Timeline(new KeyFrame(settle, new KeyValue(moved, to, Motion.QUINTIC_OUT),
                    new KeyValue(scroll.opacityProperty(), 1, Motion.QUINTIC_OUT),
                    new KeyValue(scrim.opacityProperty(), 1, Motion.QUINTIC_OUT))));
        } else {
            slide(down, to, pixelsPerSecond, spring, 1, this::placeShown);
        }
    }

    /**
     * Compose's ModalBottomSheet on Android's spring schemes. The sheet moves on the spring of its SheetState from
     * where it is, with the finger's speed, and the scrim on its own DefaultEffects animation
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
        moved.set(Math.max(0, down));
        double eased = dimCurve.interpolate(0.0, 1.0, Math.min(1, slide.getCurrentTime().toSeconds() / dimSeconds));
        scrim.setOpacity(dimFrom + (dimTo - dimFrom) * eased);
    }

    /**
     * Slows a fling down within the BoundaryDampeningZone above Hidden, as Compose's modalBottomSheetFlingBehavior
     * does. A fling stays at least as fast as the velocity threshold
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

    // UIKit's sheet with a large() detent reaches up to the status bar whatever its content (measured). A docked one
    // reaches over the top app bar, in compact width only. A form sheet's card has its own height at large().
    private boolean fillsScreen() {
        return !material && !alert && bottomSheet != null && detents().contains(BottomSheet.Detent.LARGE)
                && (!docked || area.getWidth() < Shell.MEDIUM_WIDTH);
    }

    // UIKit's regular width and height, such as an iPad's window
    private boolean isRegular() {
        return !material && !alert && !docked && bottomSheet != null
                && area.getWidth() >= Shell.MEDIUM_WIDTH && area.getHeight() >= Shell.RAIL_HEIGHT;
    }

    // UIKit's form or page sheet there: a card in the middle, or above the bottom where it has a choice of detents. In a
    // window too narrow for its margins a page sheet with other detents than its content is as an iPhone's, from the
    // form's top edge.
    private boolean isForm() {
        return isRegular() && (!isPage() || area.getWidth() >= PAGE_WIDTH + 2 * FORM_MARGIN
                || detents().equals(List.of(BottomSheet.Detent.CONTENT)));
    }

    private boolean isPage() {
        return bottomSheet.getSizing() == BottomSheet.Sizing.PAGE;
    }

    private boolean isCentered() {
        return isForm() && detents().size() == 1
                && (detents().contains(BottomSheet.Detent.CONTENT) || detents().contains(BottomSheet.Detent.LARGE));
    }

    // UIKit's sheet in compact height, such as a wide phone's landscape, where its other detents are inactive (Apple's
    // docs). One without large() stays at the bottom.
    private boolean isFullScreen() {
        return !docked && fillsScreen() && area.getWidth() >= Shell.MEDIUM_WIDTH && area.getHeight() < Shell.RAIL_HEIGHT;
    }

    // [px] of the content above the viewport
    private double scrolled() {
        double range = scroll.getVmax() - scroll.getVmin();
        return range > 0 ? scrollRange() * Math.clamp((scroll.getVvalue() - scroll.getVmin()) / range, 0, 1) : 0;
    }

    // [px]
    private double scrollRange() {
        var viewport = scroll.getViewportBounds();
        return viewport == null ? 0 : Math.max(0, content.getHeight() - viewport.getHeight());
    }

    // [px] the content's least height, the viewport's height while the sheet fills the screen
    double fillHeight() {
        return fillsScreen() ? scroll.getHeight() - scroll.snappedTopInset() - scroll.snappedBottomInset() : 0;
    }

    // UIKit's sheet below large() on an iPhone floats as a card, inset from the sides and the bottom of the screen.
    // Here that is the scroll pane's margin at the sides, since its skin would put the scroll bar into a padding, and
    // its bottom padding. Down to the smallest detent the viewport ends at the card's bottom, and with it the surface.
    // Below that detent the card moves down whole. Above the keyboard the gap replaces the bottom inset. A form sheet's
    // card ends above the bottom by a margin instead, so that the scrim takes the taps below it. Runs in layout, true
    // where its margin changed.
    private boolean fitCard() {
        boolean card = floats();
        double down = scroll.getTranslateY();
        double inset = card ? scroll.snapSpaceX(cardInset(down)) : 0;
        cardBelow = card ? scroll.snapSpaceY(Math.clamp(down, 0, rest(smallestDetent()))) : 0;
        var padding = new Insets(0, 0, cardBelow + (keyboard > 0 || isForm() ? 0 : inset), 0);
        if (!padding.equals(scroll.getPadding())) {
            scroll.setPadding(padding);
        }
        // in step where only a new height took the inset across zero, such as on a rotation, styled in the next pulse
        styleCard(inset > 0);
        cardSide = inset;
        cardGap = isForm() ? scroll.snapSpaceY(formGap()) : 0;
        var margin = inset > 0 ? new Insets(0, inset, cardGap, inset) : null;
        if (Objects.equals(margin, StackPane.getMargin(scroll))) {
            return false;
        }
        StackPane.setMargin(scroll, margin);
        return true;
    }

    // [px] from a form sheet's card down to the bottom of the screen or the keyboard's lift
    private double formGap() {
        if (isCentered()) {
            return Math.max(0, (area.getHeight() - scroll.maxHeight(-1)) / 2 - snappedBottomInset());
        }
        return keyboard > 0 ? 0 : FORM_GAP;
    }

    // before the pulse's CSS pass, the card's look where a move of the sheet, the screen's width, or the keyboard takes
    // its inset across zero. Its inset and padding follow in the layout after
    private void cardChanged() {
        styleCard(floats() && scroll.snapSpaceX(cardInset(scroll.getTranslateY())) > 0);
        requestLayout();
    }

    // the window's size changes a modal sheet's form, whose content keeps out of another part of the safe area
    private void screenChanged() {
        if (docked || material || !showing) {
            cardChanged();
        } else {
            pad();
        }
    }

    private void styleCard(boolean card) {
        boolean form = card && isRegular();
        boolean centered = form && isCentered();
        styleCard(scroll, card, form, centered);
        styleCard(content, card, form, centered);
        scroll.pseudoClassStateChanged(WIDE, form && !isForm());
        scroll.pseudoClassStateChanged(FULL_SCREEN, isFullScreen());
        boolean compact = area.getWidth() < Shell.MEDIUM_WIDTH;
        scroll.pseudoClassStateChanged(COMPACT, compact);
        scroll.pseudoClassStateChanged(HOME_INDICATOR, compact && endsAtHomeIndicator());
    }

    // at the bottom of a screen with a safe area there, and with it round corners on an iPhone
    private boolean endsAtHomeIndicator() {
        var safe = Shell.safeArea(from);
        return keyboard <= 0 && safe != null && safe.getBottom() > 0 && (!docked || dockedBottom() >= screenHeight() - 0.5);
    }

    private static void styleCard(Node part, boolean card, boolean form, boolean centered) {
        part.pseudoClassStateChanged(CARD, card);
        part.pseudoClassStateChanged(FORM, form);
        part.pseudoClassStateChanged(CENTERED, centered);
    }

    // as UIKit's sheet on an iPhone, docked as its undimmed one, and as its form sheet, see fitCard
    private boolean floats() {
        return !material && style.get() != Motion.Scheme.ANDROID && !alert && bottomSheet != null
                && (area.getWidth() < Shell.MEDIUM_WIDTH || isRegular());
    }

    // [px] the card's inset. It closes on the way from the next detent below large() up to large(), and is zero for a
    // sheet with large() alone. A form sheet's is what its width leaves at either side.
    private double cardInset(double down) {
        if (isForm()) {
            return Math.max(FORM_MARGIN, (area.getWidth() - (isPage() ? PAGE_WIDTH : FORM_WIDTH)) / 2);
        }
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

    // [px] from the status bar to the bottom of the screen, a docked one's to its bottom above a floating bar, and a
    // form sheet's to its card's
    private double largeHeight() {
        if (isCentered()) {
            return Math.min(isPage() ? PAGE_HEIGHT : FORM_HEIGHT, area.getHeight() - 2 * FORM_MARGIN);
        }
        return (docked ? dockedBottom() : area.getHeight()) - topEdge() - (isForm() ? FORM_GAP : 0);
    }

    // [px] the sheet's top at large(), below the status bar
    private double topEdge() {
        if (isRegular()) {
            return FORM_MARGIN;
        }
        var safe = Shell.safeArea(from);
        return safe == null ? 0 : safe.getTop();
    }

    // [px] as tall as a sheet gets with its content
    private double mostHeight() {
        return isRegular() ? largeHeight() : area.getHeight() * MAX_SHEET_HEIGHT;
    }

    // [px] of the content in the sheet
    private double contentWidth() {
        return Math.min(area.getWidth() - 2 * cardSide, scroll.maxWidth(-1)) - scroll.snappedLeftInset() - scroll.snappedRightInset();
    }

    // [px] from the shell's top to a docked one's bottom above a floating bar, by layout, so a slide of the page does
    // not move it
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

    // [px] as tall as its content, as for a sheet that does not fill the screen, and capped as one
    private double contentHeight() {
        double height = scroll.snappedTopInset() + bottomSheet.contentHeight(contentWidth()) + scroll.snappedBottomInset() - cardBelow;
        return Math.min(height, mostHeight());
    }

    // the height it has, or will have until its first layout
    private double sheetHeight() {
        return scroll.getHeight() > 0 ? scroll.getHeight() : Math.min(scroll.prefHeight(-1), scroll.maxHeight(-1));
    }

    // to a detent the app selected while the sheet shows, as Compose's expand() and partialExpand() do. On iOS it moves
    // on the sheet spring (not measured)
    private void select(BottomSheet.Detent detent) {
        if (!showing || alert || detent == null || !detents().contains(detent)) {
            return;
        }
        if (!Double.isNaN(origin)) {
            // while a touch holds the sheet, the app's detent waits until the touch ends
            pending = detent;
            return;
        }
        if (detent.equals(at)) {
            return;
        }
        double down = moved.get();
        // [px/s] of a sheet on its way, such as while it comes up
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

    // new detents set by the app while the sheet shows size the sheet again, at its detent or at the largest if its
    // detent is gone
    private void detentsChanged() {
        scroll.requestLayout();
        if (!docked) {
            // out of the safe area as its new form needs
            pad();
        }
        if (!detents().contains(at)) {
            restAt(largestDetent());
        }
        resized.invalidated(bottomSheet.getDetents());
    }

    // the app set another BottomSheet.Sizing
    void sizingChanged() {
        if (showing) {
            detentsChanged();
        }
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

    // the detent that rests at that position, the larger of two at one height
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
        if (detent == BottomSheet.Detent.LARGE || alert || isFullScreen()) {
            return 0;
        }
        double height = sheetHeight();
        if (detent == BottomSheet.Detent.CONTENT) {
            return fillsScreen() ? snappedRest(height - contentHeight()) : 0;
        }
        if (detent != BottomSheet.Detent.MEDIUM) {
            double above = detent.getHeight();
            if (isForm()) {
                // as high as the height, without the safe area (measured on the iPad)
                return snappedRest(height - above);
            }
            if (floats() && (!docked || dockedBottom() >= screenHeight() - 0.5)) {
                // UIKit's custom detent on an iPhone: a card as high as the height plus the home indicator's safe
                // area scaled to its width, 8 pt above the bottom, docked where it ends at the screen's bottom
                var safe = Shell.safeArea(from);
                double width = area.getWidth();
                double card = (above + (safe == null ? 0 : safe.getBottom())) * (width - 2 * CARD_INSETS[0]) / width;
                above = card + CARD_INSETS[0];
            } else if (floats()) {
                // on a dock not ending at the screen's bottom a card as high as the height, as UIKit's is never shorter
                above += CARD_INSETS[0];
            }
            return snappedRest(height - above);
        }
        double screen = area.getHeight();
        double medium;
        if (isRegular()) {
            // a narrow page sheet's height counts the gap below its card
            double below = isForm() ? 0 : CARD_INSETS[0];
            medium = below + (largeHeight() - below) * FORM_MEDIUM;
        } else if (!material && !docked) {
            // UIKit's medium(), its card's top where the iPhone 14 Pro's is, the only screen measured
            medium = screen * (1 - MEDIUM_TOP);
        } else if (!material && floats()) {
            // docked, its card's top is where the undimmed sheet's is in the screen. Above a floating bar the card is
            // shorter, and there is none on a dock that ends above that top
            medium = Math.max(0, dockedBottom() - screenHeight() * MEDIUM_TOP);
        } else if (!material) {
            // a docked one's medium() "approximately half the height of the screen", not measured
            medium = screen / 2;
        } else if (scheme.get() == MobileTheme.AndroidMotion.VIEWS) {
            // BottomSheetBehavior's calculatePeekHeight with its default auto peek height
            medium = Math.max(PEEK_HEIGHT_MIN, screen - area.getWidth() * 9 / 16);
        } else {
            // Compose's calculatePartiallyExpandedOffset with its default
            // isBottomSheetPartiallyExpandedDeterministicEnabled
            medium = Math.min(screen / 2, height / 2);
        }
        return snappedRest(height - medium);
    }

    // on a whole pixel, as the viewport's clip, below which a row of the content would show
    private double snappedRest(double down) {
        return scroll.snapPositionY(Math.max(0, down));
    }

    /**
     * Where the sheet goes after a drag is released, to one of its detents or away. With Compose's motion schemes it
     * follows ModalBottomSheet (AnchoredDraggable's computeTarget). A fling goes on to the next detent in its
     * direction. A slower release does too once it is past the positional threshold from the detent behind it. A
     * release at rest goes to the nearest. With the Views scheme it follows BottomSheetBehavior with fitToContents
     * (onViewReleased, shouldHide), whose collapsed state is the smallest detent. On iOS a fast release goes on to the
     * next detent in its direction (not measured). A slower one dismisses the sheet once it is past half of its visible
     * part at the smallest detent (measured), else goes to the nearest.
     *
     * @param scheme          null on iOS
     * @param rests           [px] down to each detent, from the largest
     * @param hidden          [px] down to just below the screen
     * @param down            [px] where it was released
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

    // as DraggableAnchors.closestAnchor(position, searchUpwards): the nearest at or past it in the direction, else the
    // last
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
    // the content when it is a BottomSheet, null otherwise, in which case the sheet rests only at CONTENT
    private final BottomSheet bottomSheet;
    // what of a BottomSheet stays in place, null for other content
    private final SheetFrame frame;
    private final ChangeListener<BottomSheet.Detent> selected = (obs, old, detent) -> select(detent);
    // the detents by the height each has here, the smallest first
    private final Comparator<BottomSheet.Detent> byHeight = BottomSheet.Detent.byHeight(detent -> -rest(detent));
    private BottomSheet.Detent at = BottomSheet.Detent.CONTENT;
    private final Region scrim = Scrim.create(() -> dismiss(Double.NaN));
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
    // [px] down as the finger or the motion has it. The sheet shows on the nearest whole pixel, else 1 px lines flicker
    private final DoubleProperty moved = new SimpleDoubleProperty() {
        @Override
        protected void invalidated() {
            scroll.setTranslateY(scroll.snapPositionY(get()));
        }
    };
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
    // [px] the sheet's translateY where the drag started, NaN while no touch holds it
    private double origin = Double.NaN;
    // the detent the app selected while a touch held the sheet, applied on release
    private BottomSheet.Detent pending;
    // a medium detent's rest follows the sheet's and the screen's height, for example after the first layout or the
    // keyboard. A content detent's rest follows its content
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
    private final InvalidationListener pin = obs -> pinFooter();
    private final InvalidationListener padded = obs -> paddingChanged();
    private final InvalidationListener screen = obs -> screenChanged();
    // [px] of the scroll pane's bottom padding that ends an iPhone's card where the screen shows it, see fitCard
    private double cardBelow;
    // [px] of the scroll pane's margin at either side, see fitCard
    private double cardSide;
    // [px] of the scroll pane's margin below a form sheet's card, see fitCard
    private double cardGap;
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
    // UIKit's medium() card's top on the iPhone 14 Pro, 403.69 of its 852 pt
    private static final double MEDIUM_TOP = 403.69 / 852;
    // the inset of UIKit's card [pt] on its way up to large(): 8 pt at rest below it, closing continuously while
    // dragged up from medium
    private static final double[] CARD_PROGRESS = {0, 0.10, 0.25, 0.50, 0.75, 0.90, 1};
    private static final double[] CARD_INSETS = {8, 6.0, 5.1, 4.1, 1.8, 0.6, 0};
    // UIKit's form sheet (measured on the iPad): 580 x 660 in the middle, or with a choice of detents 20 pt above the
    // bottom and at large() up to 32 pt from the top. 32 pt is also the least margin in a small window, as the page
    // sheet's, which is 936 x 770. medium() is 438 of 782 pt at large() in landscape and 648.5 of 1158 in portrait, the
    // page sheet's there 655.67 of 1170.
    static final double FORM_WIDTH = 580;
    static final double FORM_HEIGHT = 660;
    private static final double PAGE_WIDTH = 936;
    private static final double PAGE_HEIGHT = 770;
    static final double FORM_MARGIN = 32;
    private static final double FORM_GAP = 20;
    private static final double FORM_MEDIUM = 0.56;
    // where a centered card stops above the keyboard (measured on the iPad)
    static final double FORM_KEYBOARD_TOP = 42;
    // a drag that dismisses the sheet on iOS, as a share of its height at the smallest detent (a slow drag: large-only
    // 793 pt gone after 415, medium 440.3 pt after 230, not at 220.2), and a fling [px/s] that goes on to the next
    // detent, not measured
    private static final double DISMISS_FRACTION = 0.5;
    private static final double DISMISS_VELOCITY = 1000;
    // Compose's BottomSheetDefaults.PositionalThreshold [dp] and AnchoredDraggableMinFlingVelocity [dp/s]
    private static final double DISMISS_DISTANCE = 56;
    private static final double DISMISS_FLING = 125;
    // [dp] Compose's BottomSheetDefaults.BoundaryDampeningZone
    private static final double DAMPENING_ZONE = 125;
    // BottomSheetBehavior's DEFAULT_SIGNIFICANT_VEL_THRESHOLD, in the device's pixels on Android, its HIDE_FRICTION [s]
    // and HIDE_THRESHOLD of the peek height
    private static final double HIDE_VELOCITY = 500;
    private static final double HIDE_FRICTION = 0.1;
    private static final double HIDE_THRESHOLD = 0.5;
    // [dp] BottomSheetBehavior's design_bottom_sheet_peek_height_min
    private static final double PEEK_HEIGHT_MIN = 64;
    private static final PseudoClass CARD = PseudoClass.getPseudoClass("card");
    private static final PseudoClass FORM = PseudoClass.getPseudoClass("form");
    private static final PseudoClass CENTERED = PseudoClass.getPseudoClass("centered");
    // a page sheet as wide as the window, whose card has corners of its own
    private static final PseudoClass WIDE = PseudoClass.getPseudoClass("wide");
    private static final PseudoClass FULL_SCREEN = PseudoClass.getPseudoClass("full-screen");
    // an iPhone's width, and there above the home indicator, for the ends of the scroll bar
    private static final PseudoClass COMPACT = PseudoClass.getPseudoClass("compact");
    private static final PseudoClass HOME_INDICATOR = PseudoClass.getPseudoClass("home-indicator");
    static final PseudoClass CONTENT_UNDER = PseudoClass.getPseudoClass("content-under");

    private static final CssMetaData<ModalSheet, Motion.Scheme> MOTION = Motion.styleMetaData(sheet -> sheet.style);
    private static final CssMetaData<ModalSheet, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(sheet -> sheet.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION, SCHEME);

}
