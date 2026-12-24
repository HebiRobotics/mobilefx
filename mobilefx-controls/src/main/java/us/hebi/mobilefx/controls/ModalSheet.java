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
class ModalSheet extends StackPane implements BackClosable {

    /**
     * Shows the content over the root above the node, on top of any sheet already shown on that root. The earlier sheet
     * stays as it is under the new sheet's scrim, as with UIKit's sheet presented from a sheet. Compose's stacked
     * ModalBottomSheets do the same. A detached node shows nothing, runs onClose at once, and returns null.
     *
     * @param onClose runs when the sheet goes away, null for none
     */
    static ModalSheet show(Node from, Region content, Runnable onClose) {
        var host = MobileRoot.findLayer(MobileRoot.Layer.SHEET, from);
        if (host == null) {
            if (onClose != null) {
                onClose.run();
            }
            return null;
        }
        var overlays = host.getNodes();
        Node focusBefore = null;
        boolean handedOver = false;
        for (Node node : host.copyChildren()) {
            if (node instanceof ModalSheet previous && previous.content == content) {
                // A previous sheet with this content is removed immediately, even if it is still closing. The new sheet
                // returns the focus in its place.
                focusBefore = previous.focusReturn.getAndClear();
                // the content stays with the new sheet, so the app sees no hide
                previous.handedOver = true;
                handedOver = true;
                previous.finishMotion();
                previous.stopShowing();
                previous.removeListeners();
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
        sheet.notifyShownChanged();
        var shown = SheetContentListener.of(content);
        if (handedOver && shown != null) {
            shown.onHandedOver();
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
        sheet.progress.setValue(1);
        Chrome.padForSafeArea(content, Insets.EMPTY);
        var chosen = content.getSelectedDetent();
        sheet.setCurrentDetent(chosen != null && sheet.getEffectiveDetents().contains(chosen) ? chosen : sheet.getSmallestDetent());
        sheet.notifyShownChanged();
        return sheet;
    }

    /**
     * Takes the sheet off the page it was docked on and tells the app
     */
    static void undock(BottomSheet content) {
        if (content != null && content.getProperties().remove(ModalSheet.class) instanceof ModalSheet sheet) {
            sheet.stopShowing();
            sheet.removeListeners();
            sheet.finishMotion();
            content.pseudoClassStateChanged(CARD, false);
            if (sheet.list != null) {
                sheet.list.removePullHandler(sheet.pull);
            }
            var shown = SheetContentListener.of(content);
            if (shown != null) {
                shown.onRemoved();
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
                if (hasLargeHeight()) {
                    return getLargeHeight();
                }
                // the skin asks the content without a width, which counts a wrapped message as one line
                return snappedTopInset() + content.prefHeight(getContentWidth()) + snappedBottomInset() - cardBelow;
            }

            @Override
            protected double computeMaxHeight(double width) {
                // As tall as the sheet. A fixed maximum would stretch the ScrollPane and leave the sheet at the top of
                // it.
                if (hasLargeHeight()) {
                    return getLargeHeight();
                }
                return Math.min(computePrefHeight(width), docked && material ? getScaffoldHeight() : computeMaxSheetHeight());
            }

            @Override
            protected double computeMaxWidth(double height) {
                // the margins determine the width of a card, see fitCard
                return hasLargeHeight() || isCard() ? Double.MAX_VALUE : MAX_SHEET_WIDTH;
            }
        };
        scroll.getStyleClass().add("sheet-scroll");
        if (bottomSheet != null) {
            scroll.getStyleClass().add("bottom-sheet-scroll");
            chrome = new SheetChrome(bottomSheet, scroll);
            scroll.getProperties().put(SheetChrome.class, chrome);
        } else {
            chrome = null;
        }
        Skins.setVerticalOnly(scroll);
        pull = new FingerScroller.PullHandler() {

            @Override
            public void onPulled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                if (Double.isNaN(origin)) {
                    origin = getDetentOffset();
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
                if (pixels <= -getPullUpRange()) {
                    // The sheet is at the largest detent, or back above the position where the drag caught it. The
                    // content scrolls from here on.
                    origin = Double.NaN;
                    pending = null;
                    setCurrentDetent(getLargestDetent());
                    animateToDetent(down, 0, Motion.Token.DEFAULT_SPATIAL);
                    return;
                }
                // a docked sheet stops at the smallest detent
                moveTo(docked ? Math.min(down, getDetentOffset(getSmallestDetent())) : down);
            }

            @Override
            public void onReleased(double pixels, double pixelsPerSecond) {
                if (!showing || alert) {
                    return;
                }
                double down = (Double.isNaN(origin) ? getDetentOffset() : origin) + pixels;
                origin = Double.NaN;
                var chosen = pending;
                pending = null;
                if (material && scheme.get() != MobileTheme.AndroidMotion.VIEWS) {
                    pixelsPerSecond = dampenFling(pixelsPerSecond, scroll.getHeight() - down);
                }
                double hidden = material ? scroll.getHeight() : getHiddenOffset();
                double to = computeSettleOffset(material ? scheme.get() : null, getDetentOffsets(), hidden, down, pixelsPerSecond);
                if (to >= hidden && !docked) {
                    dismiss(pixelsPerSecond);
                } else {
                    // Moves to the detent that the app selected during the drag, otherwise to the one for this release.
                    // A docked sheet that was dragged away returns to the smallest detent.
                    setCurrentDetent(chosen != null ? chosen : to >= hidden ? getSmallestDetent() : findDetentAt(to));
                    animateToDetent(down, pixelsPerSecond, Motion.Token.DEFAULT_SPATIAL);
                }
            }

            @Override
            public void onCanceled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                // back to its detent however far it was, or to the one the app selected meanwhile. A changed detent
                // only applies once the touch ends
                double down = (Double.isNaN(origin) ? getDetentOffset() : origin) + pixels;
                origin = Double.NaN;
                if (pending != null) {
                    setCurrentDetent(pending);
                    pending = null;
                }
                animateToDetent(down, 0, Motion.Token.DEFAULT_SPATIAL);
            }

            @Override
            public double getPullUpRange() {
                if (!showing || alert) {
                    return 0;
                }
                double start = Double.isNaN(origin) ? getDetentOffset() : Math.min(getDetentOffset(), origin);
                return Math.max(0, start - getDetentOffset(getLargestDetent()));
            }

        };
        FingerScroller.install(scroll).setPullHandler(pull);
        // a sheet with a scroll area fits the screen, so only the scroll area scrolls
        if (content instanceof BottomSheet bottomSheet && bottomSheet.getScrollArea() != null) {
            scroll.setFitToHeight(true);
            list = FingerScroller.install(bottomSheet.getScrollArea()).setPullHandler(pull);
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
        var rests = getDetentOffsets();
        if (showing && material && scheme.get() != MobileTheme.AndroidMotion.VIEWS && rests.length > 1 && getDetentOffset() == rests[0]) {
            bottomSheet.setSelectedDetent(findDetentAt(rests[1]));
        } else if (!docked) {
            dismiss(Double.NaN);
        }
    }

    // the drag handle's action for a screen reader. It expands the sheet below its largest detent as Compose's drag
    // handle does, else closes it. A docked one collapses to its smallest detent as in BottomSheetScaffold
    void fireDragHandle() {
        if (showing && bottomSheet != null && !at.equals(getLargestDetent())) {
            bottomSheet.setSelectedDetent(getLargestDetent());
        } else if (docked) {
            bottomSheet.setSelectedDetent(getSmallestDetent());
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
        Object pane = MobileRoot.queryPaneAttribute(attribute, title == null || title.isBlank() ? Messages.get("pane.sheet") : title);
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
        double below = Math.max(0, Math.clamp(scroll.getTranslateY(), 0, getDetentOffset(getSmallestDetent())) - cardBelow);
        var footer = bottomSheet.getFooter();
        footer.setTranslateY(-below);
        footer.pseudoClassStateChanged(CONTENT_UNDER, getScrollRange() - getScrollOffset() + below >= 0.5);
    }

    // The content's padding for the safe area of the shell it came from, else the system's
    void pad() {
        var insets = Shell.findSafeArea(from);
        boolean none = insets == null || insets.equals(Insets.EMPTY);
        if (isIpadCard()) {
            // its card ends above the home indicator
            Chrome.padForSafeArea(content, Insets.EMPTY);
        } else {
            // a card in the middle stays out of the status bar as well
            boolean centered = StackPane.getAlignment(scroll) == Pos.CENTER;
            boolean sides = isFullScreen();
            Chrome.padForSafeArea(content, none ? null : new Insets(centered ? insets.getTop() : 0, sides ? insets.getRight() : 0,
                    insets.getBottom(), sides ? insets.getLeft() : 0));
        }
        setKeyboardOverlap(keyboard);
    }

    // Lifts the sheet a gap above the keyboard. The keyboard covers the padding of the sheet for the home indicator
    // first. A sheet that does not fit between the keyboard and the status bar scrolls. A card in the middle on an iPad
    // only moves up as far as needed, see getFormGap.
    void setKeyboardOverlap(double height) {
        keyboard = height;
        updateCard();
        if (height <= 0 && getPadding().getTop() == 0 && getPadding().getBottom() == 0) {
            return;
        }
        // the content's current padding, a restyle lifts the sheet again (constructor)
        double sheetPadding = showing ? content.snappedBottomInset() : 0;
        double top = height <= 0 ? 0 : isCentered() ? Math.min(FORM_KEYBOARD_TOP, (area.getHeight() - getLargeHeight()) / 2) : getTopEdge();
        setPadding(new Insets(top, 0, height <= 0 ? 0 : Math.max(0, height - sheetPadding + Shell.KEYBOARD_GAP), 0));
    }

    private void onPaddingChanged() {
        if (showing && !docked) {
            setKeyboardOverlap(keyboard);
        }
    }

    // docked, it moves as the platform it is styled for, known from the CSS pass before its first layout
    @Override
    protected void layoutChildren() {
        boolean android = style.get().isAndroid();
        if (docked && android != material && motion == null && Double.isNaN(origin)) {
            material = android;
            placeShown();
        }
        // If an iOS sheet that fills the screen rests at CONTENT, the position follows the height of the content. A
        // change of the content triggers this layout, see resized.
        if (at == BottomSheet.Detent.CONTENT && hasLargeHeight()) {
            resized.invalidated(bottomSheet.getChildren());
        }
        // UIKit's docked content keeps out of the home indicator where the dock ends at the screen's bottom, see
        // Chrome.apply
        if (docked) {
            var safe = Shell.findSafeArea(from);
            boolean bottom = !material && safe != null && getDockedBottom() >= getScreenHeight() - 0.5;
            Chrome.padForSafeArea(content, new Insets(0, 0, bottom ? safe.getBottom() : 0, 0));
        }
        // The position of a docked sheet depends on the bottom of the dock and the height of the screen. Only this
        // layout knows them, because it runs after the layout of the area.
        if (docked && (getDockedBottom() != restBottom || getScreenHeight() != restScreen)) {
            restBottom = getDockedBottom();
            restScreen = getScreenHeight();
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
        if (docked && hasLargeHeight()) {
            top = bottom - getLargeHeight();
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
        material = style.get().isAndroid();
        // UIAlertController's action sheet of iOS 27 without a source is a card in the middle
        alert = content instanceof ActionSheet && !material;
        // at the selected detent, else the smallest, as UISheetPresentationController and Compose's show() do
        var chosen = bottomSheet != null ? bottomSheet.getSelectedDetent() : null;
        setCurrentDetent(chosen != null && getEffectiveDetents().contains(chosen) ? chosen : getSmallestDetent());
        StackPane.setAlignment(scroll, alert ? Pos.CENTER : Pos.BOTTOM_CENTER);
        var root = MobileRoot.of(host);
        keyboard = root == null ? 0 : root.getKeyboardOverlap();
        pad();
        // a text field under the scrim would keep its keyboard up
        requestFocus();
        if (alert) {
            scroll.setOpacity(0);
            animateAlert(1, Motion.isReduced(this) ? 1 : ALERT_FROM, this::placeShown);
        } else if (Motion.isCrossFade(this) && !material) {
            // UIKit's sheet fades in where it shows, together with its dim
            progress = new SpringTransition(PRECISION, this::place);
            progress.setValue(1);
            scroll.setOpacity(0);
            fade(1, this::placeShown);
        } else if (material && !Motion.isCrossFade(this) && scheme.get() != MobileTheme.AndroidMotion.VIEWS) {
            // Compose's ModalBottomSheet from below the screen on its showMotionSpec, DefaultSpatial
            scrim.setOpacity(0);
            slide(getSheetHeight(), getDetentOffset(), 0, Motion.Token.DEFAULT_SPATIAL.getSpring(scheme.get(), this), 1, this::placeShown);
        } else if (material) {
            // the dialog's window of the Views scheme comes up a little and fades in over its dim. With cross-fade it
            // only fades
            scrim.setOpacity(0);
            scroll.setOpacity(0);
            moved.set(getDetentOffset() + (Motion.isCrossFade(this) ? 0 : area.getHeight() * OPEN_SLIDE));
            play(this::placeShown, new Timeline(
                    new KeyFrame(Motion.SHEET_OPEN, new KeyValue(moved, getDetentOffset(), Motion.ENTER),
                            new KeyValue(scroll.opacityProperty(), 1, Motion.ENTER)),
                    createScrimFrame(1, Motion.SCRIM_IN)));
        } else {
            progress = new SpringTransition(PRECISION, this::place);
            progress.setValue(0);
            animateProgress(1, 0, () -> progress.setValue(1));
        }
    }

    // the user's close by a drag, a tap on the scrim, back, or the drag handle's action. The content passes it on to
    // the app.
    private void dismiss(double fingerPixelsPerSecond) {
        var shown = SheetContentListener.of(content);
        if (showing && shown != null && !handedOver) {
            shown.onDismissed();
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
        notifyShownChanged();
        // the page below takes taps while the sheet is closing
        setMouseTransparent(true);
        if (motion != null) {
            motion.stop();
            motion = null;
        }
        boolean dragged = !Double.isNaN(fingerPixelsPerSecond);
        boolean fades = Motion.isCrossFade(this) && !dragged;
        // Compose's with its spring schemes, none for the Views scheme's window and cross-fade's fade
        Spring spring = !material || fades ? null
                : (dragged ? Motion.Token.DEFAULT_SPATIAL : Motion.Token.FAST_EFFECTS).getSpring(scheme.get(), this);
        if (alert) {
            animateAlert(0, 1, this::remove);
        } else if (fades && !material) {
            // from where it is, for example while still fading in. A dragged one leaves with the finger as without
            // cross-fade. A drag to dismiss under Prefer Cross-Fade Transitions is not measured on iOS 27
            fade(0, this::remove);
        } else if (!material) {
            // from the current position with the current speed, e.g., while the sheet is still coming up
            animateProgress(0, dragged ? -fingerPixelsPerSecond / getHideDistance() : progress.getVelocity(), this::remove);
        } else if (spring != null) {
            // As in ModalBottomSheet in Compose, a released drag flings the sheet to Hidden with DefaultSpatial, and
            // hide() uses hideMotionSpec, which is FastEffects
            slide(moved.get(), getSheetHeight(), dragged ? fingerPixelsPerSecond : 0, spring, 0, this::remove);
        } else if (dragged) {
            // the sheet slides off the screen while the dim of the dialog fades, as in BottomSheetBehavior
            var settle = Motion.computeSettleDuration(scroll.getHeight() - moved.get(), fingerPixelsPerSecond, area.getWidth(), area.getHeight());
            play(this::remove, new Timeline(
                    new KeyFrame(settle, new KeyValue(moved, scroll.getHeight(), Motion.QUINTIC_OUT)),
                    createScrimFrame(0, Motion.SCRIM_OUT)));
        } else {
            double down = fades ? 0 : area.getHeight() * CLOSE_SLIDE;
            play(this::remove, new Timeline(
                    new KeyFrame(Motion.SHEET_CLOSE, new KeyValue(scroll.opacityProperty(), 0, Motion.SHEET_CLOSING),
                            new KeyValue(moved, moved.get() + down, Motion.SHEET_CLOSING)),
                    createScrimFrame(0, Motion.SCRIM_OUT)));
        }
        stopShowing();
    }

    // the linear dim of the dialog, or DefaultEffects with the springs of Compose (scrim of ModalBottomSheet)
    private KeyFrame createScrimFrame(double opacity, Duration eased) {
        Spring effects = Motion.Token.DEFAULT_EFFECTS.getSpring(scheme.get(), this);
        return new KeyFrame(Motion.computeDuration(effects, eased),
                new KeyValue(scrim.opacityProperty(), opacity, Motion.createCurve(effects, Interpolator.LINEAR)));
    }

    private void stopShowing() {
        showing = false;
        notifyShownChanged();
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
        removeListeners();
        if (list != null) {
            list.removePullHandler(pull);
        }
    }

    // the screen and the content, which outlive the sheet
    private void removeListeners() {
        area.widthProperty().removeListener(screen);
        area.heightProperty().removeListener(screen);
        area.heightProperty().removeListener(resized);
        content.insetsProperty().removeListener(padded);
        scroll.vvalueProperty().removeListener(pin);
        scroll.translateYProperty().removeListener(pin);
        scroll.viewportBoundsProperty().removeListener(pin);
        if (chrome != null) {
            chrome.uninstall();
        }
    }

    private void remove() {
        if (getParent() != null) {
            host.getNodes().remove(this);
            // A sheet above this one can close later, for example if a navigation closes both. That sheet then returns
            // the focus in place of this one.
            for (Node node : host.getNodes()) {
                if (node instanceof ModalSheet above && above.focusReturn.getFocusBefore() != null && of(above.focusReturn.getFocusBefore()) == this) {
                    focusReturn.handOver(above.focusReturn);
                }
            }
            focusReturn.restore(host, style.get());
            var shown = SheetContentListener.of(content);
            if (shown != null && !handedOver) {
                shown.onRemoved();
            }
            // a BottomSheet that the app keeps would show as a card in its next sheet
            if (!handedOver) {
                content.pseudoClassStateChanged(CARD, false);
            }
        }
        // a sheet that the app keeps would hold on to the page's node
        focusReturn.clear();
        removeListeners();
        // a BottomSheet that the app keeps would drag the sheet that went
        if (list != null) {
            list.removePullHandler(pull);
        }
    }

    private void notifyShownChanged() {
        var shown = SheetContentListener.of(content);
        if (shown != null && !handedOver) {
            shown.onShownChanged();
        }
    }

    private void play(Runnable end, Animation animation) {
        if (!Motion.isAnimated(this)) {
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
        fade.setValue(scroll.getOpacity());
        motionEnd = end;
        motion = fade;
        fade.setOnFinished(e -> finishMotion());
        fade.animateTo(opacity, Motion.SHEET);
        if (fade.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    // UIAlertController uses one spring for the dim and the alpha from the current values, and on the way in also for
    // the scale
    private void animateAlert(double opacity, double scaleFrom, Runnable end) {
        if (!Motion.isAnimated(this)) {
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
        alert.setValue(scroll.getOpacity());
        motionEnd = end;
        motion = alert;
        alert.setOnFinished(e -> finishMotion());
        alert.animateTo(opacity, Motion.ALERT);
        if (alert.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    /**
     * @param velocity [progress/s]
     */
    private void animateProgress(double target, double velocity, Runnable end) {
        if (!Motion.isAnimated(this)) {
            end.run();
            return;
        }
        motionEnd = end;
        motion = progress;
        progress.setOnFinished(e -> finishMotion());
        progress.animateTo(target, Motion.SHEET, velocity);
        if (progress.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    // 1 shows the sheet at its detent and 0 has it just below the screen. Below its smallest detent the scrim follows
    // it
    private void place(double progress) {
        double down = getHiddenOffset() - progress * getHideDistance();
        moved.set(down);
        double lowest = getHiddenOffset() - getDetentOffset(getSmallestDetent());
        scrim.setOpacity(lowest > 0 ? Math.max(0, Math.min(1, (getHiddenOffset() - down) / lowest)) : 1);
    }

    private void placeShown() {
        scrim.setOpacity(1);
        scroll.setOpacity(1);
        moved.set(getDetentOffset());
        scroll.setScaleX(1);
        scroll.setScaleY(1);
    }

    // [px] from the sheet's top to the bottom of the screen, the screen's height until the first layout
    private double getHiddenOffset() {
        return scroll.getHeight() > 0 ? scroll.getHeight() + cardGap : area.getHeight();
    }

    // [px] from the detent to just below the screen, the progress of iOS's spring
    private double getHideDistance() {
        return Math.max(1, getHiddenOffset() - getDetentOffset());
    }

    // [px] down to where it shows, which the scrim follows, without motion
    private void moveTo(double down) {
        if (material) {
            moved.set(down);
        } else {
            progress.setValue((getHiddenOffset() - down) / getHideDistance());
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
    private void animateToDetent(double down, double pixelsPerSecond, Motion.Token token) {
        double to = getDetentOffset();
        if (!material) {
            progress.setValue((getHiddenOffset() - down) / getHideDistance());
            animateProgress(1, -pixelsPerSecond / getHideDistance(), () -> progress.setValue(1));
            return;
        }
        Spring spring = token.getSpring(scheme.get(), this);
        if (down == to || !Motion.isAnimated(this)) {
            placeShown();
        } else if (spring == null) {
            var settle = Motion.computeSettleDuration(down - to, pixelsPerSecond, area.getWidth(), area.getHeight());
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
        if (!Motion.isAnimated(this)) {
            end.run();
            return;
        }
        // one caught while it fades with cross-fade shows whole
        scroll.setOpacity(1);
        dimFrom = scrim.getOpacity();
        dimTo = dim;
        Spring effects = Motion.Token.DEFAULT_EFFECTS.getSpring(scheme.get(), this);
        dimCurve = Motion.createCurve(effects);
        dimSeconds = Motion.computeDuration(effects).toSeconds();
        slide.setValue(down);
        motionEnd = end;
        motion = slide;
        slide.setOnFinished(e -> finishMotion());
        slide.animateTo(to, spring, pixelsPerSecond);
        if (slide.getStatus() == Animation.Status.STOPPED) {
            finishMotion();
        }
    }

    private void placeSlide(double down) {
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
    static double dampenFling(double pixelsPerSecond, double above) {
        if (pixelsPerSecond <= 0 || above >= DAMPENING_ZONE) {
            return pixelsPerSecond;
        }
        double factor = Math.max(0, above) / DAMPENING_ZONE;
        double dampened = pixelsPerSecond * factor * factor;
        return pixelsPerSecond >= DISMISS_FLING ? Math.max(dampened, DISMISS_FLING) : dampened;
    }

    // In UIKit a sheet with a large() detent reaches up to the status bar for any content (measured). A docked sheet
    // also reaches over the top app bar, but only in a compact width. The card on an iPad has a separate height, see
    // getLargeHeight.
    private boolean hasLargeHeight() {
        return !material && !alert && bottomSheet != null && getEffectiveDetents().contains(BottomSheet.Detent.LARGE)
                && (!docked || area.getWidth() < Shell.MEDIUM_WIDTH);
    }

    // UIKit's regular width and height, such as an iPad's window
    private boolean isRegularSize() {
        return !material && !alert && !docked && bottomSheet != null
                && area.getWidth() >= Shell.MEDIUM_WIDTH && area.getHeight() >= Shell.RAIL_HEIGHT;
    }

    // UIKit's form or page sheet there: a card in the middle, or above the bottom where it has a choice of detents. In a
    // window too narrow for its margins a page sheet with other detents than its content is as an iPhone's, from the
    // form's top edge.
    private boolean isIpadCard() {
        return isRegularSize() && (!isPage() || area.getWidth() >= PAGE_WIDTH + 2 * FORM_MARGIN
                || getEffectiveDetents().equals(List.of(BottomSheet.Detent.CONTENT)));
    }

    private boolean isPage() {
        return bottomSheet.getSizing() == BottomSheet.Sizing.PAGE;
    }

    private boolean isCentered() {
        return isIpadCard() && getEffectiveDetents().size() == 1
                && (getEffectiveDetents().contains(BottomSheet.Detent.CONTENT) || getEffectiveDetents().contains(BottomSheet.Detent.LARGE));
    }

    // UIKit's sheet in compact height, such as a wide phone's landscape, where its other detents are inactive (Apple's
    // docs). One without large() stays at the bottom.
    private boolean isFullScreen() {
        return !docked && hasLargeHeight() && area.getWidth() >= Shell.MEDIUM_WIDTH && area.getHeight() < Shell.RAIL_HEIGHT;
    }

    // [px] of the content above the viewport
    private double getScrollOffset() {
        double range = scroll.getVmax() - scroll.getVmin();
        return range > 0 ? getScrollRange() * Math.clamp((scroll.getVvalue() - scroll.getVmin()) / range, 0, 1) : 0;
    }

    // [px]
    private double getScrollRange() {
        var viewport = scroll.getViewportBounds();
        return viewport == null ? 0 : Math.max(0, content.getHeight() - viewport.getHeight());
    }

    // [px] The min height of the content. While the sheet fills the screen this is the height of the viewport.
    double getMinContentHeight() {
        return hasLargeHeight() ? scroll.getHeight() - scroll.snappedTopInset() - scroll.snappedBottomInset() : 0;
    }

    // UIKit's sheet below large() on an iPhone floats as a card, inset from the sides and the bottom of the screen.
    // Here that is the scroll pane's margin at the sides, since its skin would put the scroll bar into a padding, and
    // its bottom padding. Down to the smallest detent the viewport ends at the card's bottom, and with it the surface.
    // Below that detent the card moves down whole. Above the keyboard the gap replaces the bottom inset. A form sheet's
    // card ends above the bottom by a margin instead, so that the scrim takes the taps below it. Runs in layout, true
    // where its margin changed.
    private boolean fitCard() {
        boolean card = isCard();
        double down = scroll.getTranslateY();
        double inset = card ? scroll.snapSpaceX(computeCardInset(down)) : 0;
        cardBelow = card ? scroll.snapSpaceY(Math.clamp(down, 0, getDetentOffset(getSmallestDetent()))) : 0;
        var padding = new Insets(0, 0, cardBelow + (keyboard > 0 || isIpadCard() ? 0 : inset), 0);
        if (!padding.equals(scroll.getPadding())) {
            scroll.setPadding(padding);
        }
        // in step where only a new height took the inset across zero, such as on a rotation, styled in the next pulse
        styleCard(inset > 0);
        cardSide = inset;
        cardGap = isIpadCard() ? scroll.snapSpaceY(getFormGap()) : 0;
        var margin = inset > 0 ? new Insets(0, inset, cardGap, inset) : null;
        if (Objects.equals(margin, StackPane.getMargin(scroll))) {
            return false;
        }
        StackPane.setMargin(scroll, margin);
        return true;
    }

    // [px] from a form sheet's card down to the bottom of the screen or the keyboard's lift
    private double getFormGap() {
        if (isCentered()) {
            return Math.max(0, (area.getHeight() - scroll.maxHeight(-1)) / 2 - snappedBottomInset());
        }
        return keyboard > 0 ? 0 : FORM_GAP;
    }

    // Updates the look of the card before the CSS pass of the pulse. The look changes when the position of the sheet,
    // the width of the screen, or the keyboard moves the inset across zero. The inset and the padding follow in the
    // layout.
    private void updateCard() {
        styleCard(isCard() && scroll.snapSpaceX(computeCardInset(scroll.getTranslateY())) > 0);
        requestLayout();
    }

    // a new window size can turn an open sheet into a card or back, which needs a different padding for the safe area
    private void onScreenChanged() {
        if (docked || material || !showing) {
            updateCard();
        } else {
            pad();
        }
    }

    private void styleCard(boolean card) {
        boolean form = card && isRegularSize();
        boolean centered = form && isCentered();
        styleCard(scroll, card, form, centered);
        styleCard(content, card, form, centered);
        scroll.pseudoClassStateChanged(WIDE, form && !isIpadCard());
        scroll.pseudoClassStateChanged(FULL_SCREEN, isFullScreen());
        boolean compact = area.getWidth() < Shell.MEDIUM_WIDTH;
        scroll.pseudoClassStateChanged(COMPACT_WIDTH, compact);
        scroll.pseudoClassStateChanged(HOME_INDICATOR, compact && endsAtHomeIndicator());
    }

    // at the bottom of a screen with a safe area there, and with it round corners on an iPhone
    private boolean endsAtHomeIndicator() {
        var safe = Shell.findSafeArea(from);
        return keyboard <= 0 && safe != null && safe.getBottom() > 0 && (!docked || getDockedBottom() >= getScreenHeight() - 0.5);
    }

    private static void styleCard(Node part, boolean card, boolean form, boolean centered) {
        part.pseudoClassStateChanged(CARD, card);
        part.pseudoClassStateChanged(FORM, form);
        part.pseudoClassStateChanged(CENTERED, centered);
    }

    // as UIKit's sheet on an iPhone, docked as its undimmed one, and as its form sheet, see fitCard
    private boolean isCard() {
        return !material && !style.get().isAndroid() && !alert && bottomSheet != null
                && (area.getWidth() < Shell.MEDIUM_WIDTH || isRegularSize());
    }

    // [px] The inset of the card. It shrinks to zero on the way from the next detent below large() to large(). A sheet
    // that only has large() has no inset. On an iPad it is the space on each side of the card.
    private double computeCardInset(double down) {
        if (isIpadCard()) {
            return Math.max(FORM_MARGIN, (area.getWidth() - (isPage() ? PAGE_WIDTH : FORM_WIDTH)) / 2);
        }
        if (!hasLargeHeight()) {
            return CARD_INSETS[0];
        }
        double next = Double.POSITIVE_INFINITY;
        for (var detent : getEffectiveDetents()) {
            double rest = getDetentOffset(detent);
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

    // [px] From the status bar to the bottom of the screen, or for a docked sheet to the bottom of the dock above a
    // floating bar. On an iPad this is the height of the card.
    private double getLargeHeight() {
        if (isCentered()) {
            return Math.min(isPage() ? PAGE_HEIGHT : FORM_HEIGHT, area.getHeight() - 2 * FORM_MARGIN);
        }
        return (docked ? getDockedBottom() : area.getHeight()) - getTopEdge() - (isIpadCard() ? FORM_GAP : 0);
    }

    // [px] the sheet's top at large(), below the status bar
    private double getTopEdge() {
        if (isRegularSize()) {
            return FORM_MARGIN;
        }
        var safe = Shell.findSafeArea(from);
        return safe == null ? 0 : safe.getTop();
    }

    // [px] as tall as a sheet gets with its content
    private double computeMaxSheetHeight() {
        return isRegularSize() ? getLargeHeight() : area.getHeight() * MAX_SHEET_HEIGHT;
    }

    // [px] of the content in the sheet
    private double getContentWidth() {
        return Math.min(area.getWidth() - 2 * cardSide, scroll.maxWidth(-1)) - scroll.snappedLeftInset() - scroll.snappedRightInset();
    }

    // [px] From the top of the shell to the bottom of a docked sheet above a floating bar. This uses the layout
    // positions, so sliding the page does not change it.
    private double getDockedBottom() {
        double below = 0;
        for (Node node = this; node != null && !(node instanceof Shell); node = node.getParent()) {
            below += node.getLayoutY();
        }
        return below + getHeight() - snappedBottomInset();
    }

    // [px] the height of the screen, or of the shell for a docked sheet
    private double getScreenHeight() {
        var shell = docked ? Shell.of(this) : null;
        return shell != null ? shell.getHeight() : area.getHeight();
    }

    // [px] The max height of a docked Material sheet, from the top of the page view to the bottom of the sheet above a
    // floating bar. BottomSheetScaffold in Compose also measures the sheet in the whole scaffold, which starts at the
    // top of the edge-to-edge window.
    private double getScaffoldHeight() {
        return getLayoutY() + getHeight() - snappedBottomInset();
    }

    // [px] the height that the sheet has at CONTENT, which is the height of the content up to computeMaxSheetHeight()
    private double computeContentHeight() {
        double height = scroll.snappedTopInset() + bottomSheet.computeContentHeight(getContentWidth()) + scroll.snappedBottomInset() - cardBelow;
        return Math.min(height, computeMaxSheetHeight());
    }

    // the current height, or the expected height before the first layout
    private double getSheetHeight() {
        return scroll.getHeight() > 0 ? scroll.getHeight() : Math.min(scroll.prefHeight(-1), scroll.maxHeight(-1));
    }

    // to a detent the app selected while the sheet shows, as Compose's expand() and partialExpand() do. On iOS it moves
    // on the sheet spring (not measured)
    private void select(BottomSheet.Detent detent) {
        if (!showing || alert || detent == null || !getEffectiveDetents().contains(detent)) {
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
        double pixelsPerSecond = material || motion != progress ? 0 : -progress.getVelocity() * getHideDistance();
        if (motion != null) {
            motion.stop();
            motion = null;
            motionEnd = null;
        }
        if (!material) {
            // one that fades in with cross-fade shows whole
            scroll.setOpacity(1);
        }
        boolean up = getDetentOffset(detent) < down;
        setCurrentDetent(detent);
        animateToDetent(down, pixelsPerSecond, up ? Motion.Token.DEFAULT_SPATIAL : Motion.Token.FAST_EFFECTS);
    }

    // The app changed the detents while the sheet shows, so the sheet needs a new size. It stays at the current detent,
    // or moves to the largest one if the current detent is gone.
    private void onDetentsChanged() {
        scroll.requestLayout();
        if (!docked) {
            // out of the safe area as its new form needs
            pad();
        }
        if (!getEffectiveDetents().contains(at)) {
            setCurrentDetent(getLargestDetent());
        }
        resized.invalidated(bottomSheet.getDetents());
    }

    // the app set another BottomSheet.Sizing
    void onSizingChanged() {
        if (showing) {
            onDetentsChanged();
        }
    }

    // rests at the detent from here on and tells the app
    private void setCurrentDetent(BottomSheet.Detent detent) {
        at = detent;
        if (bottomSheet != null) {
            bottomSheet.setSelectedDetent(detent);
        }
    }

    private List<BottomSheet.Detent> getEffectiveDetents() {
        return bottomSheet != null && !bottomSheet.getDetents().isEmpty() ? bottomSheet.getDetents() : List.of(BottomSheet.Detent.CONTENT);
    }

    BottomSheet.Detent getLargestDetent() {
        return Collections.max(getEffectiveDetents(), byHeight);
    }

    private BottomSheet.Detent getSmallestDetent() {
        return Collections.min(getEffectiveDetents(), byHeight);
    }

    // the detent at that offset, or the larger one if two have the same height
    private BottomSheet.Detent findDetentAt(double rest) {
        BottomSheet.Detent found = null;
        for (var detent : getEffectiveDetents()) {
            if (getDetentOffset(detent) == rest && (found == null || byHeight.compare(detent, found) > 0)) {
                found = detent;
            }
        }
        return found != null ? found : getLargestDetent();
    }

    // [px] down to where the sheet shows at each detent, from its largest
    private double[] getDetentOffsets() {
        return getEffectiveDetents().stream().mapToDouble(this::getDetentOffset).distinct().sorted().toArray();
    }

    private double getDetentOffset() {
        return getDetentOffset(at);
    }

    /**
     * @return [px] the sheet's translateY at the detent, 0 shows all of it
     */
    private double getDetentOffset(BottomSheet.Detent detent) {
        if (detent == BottomSheet.Detent.LARGE || alert || isFullScreen()) {
            return 0;
        }
        double height = getSheetHeight();
        if (detent == BottomSheet.Detent.CONTENT) {
            return hasLargeHeight() ? snapDetentOffset(height - computeContentHeight()) : 0;
        }
        if (detent != BottomSheet.Detent.MEDIUM) {
            double above = detent.getHeight();
            if (isIpadCard()) {
                // as high as the height, without the safe area (measured on the iPad)
                return snapDetentOffset(height - above);
            }
            if (isCard() && (!docked || getDockedBottom() >= getScreenHeight() - 0.5)) {
                // A custom detent of UIKit on an iPhone is a card that ends 8 pt above the bottom. The height of the
                // card is the given height plus the safe area of the home indicator, scaled to the width of the card.
                // This also applies to a dock that ends at the bottom of the screen.
                var safe = Shell.findSafeArea(from);
                double width = area.getWidth();
                double card = (above + (safe == null ? 0 : safe.getBottom())) * (width - 2 * CARD_INSETS[0]) / width;
                above = card + CARD_INSETS[0];
            } else if (isCard()) {
                // on a dock not ending at the screen's bottom a card as high as the height, as UIKit's is never shorter
                above += CARD_INSETS[0];
            }
            return snapDetentOffset(height - above);
        }
        double screen = area.getHeight();
        double medium;
        if (isRegularSize()) {
            // a narrow page sheet's height counts the gap below its card
            double below = isIpadCard() ? 0 : CARD_INSETS[0];
            medium = below + (getLargeHeight() - below) * FORM_MEDIUM;
        } else if (!material && !docked) {
            // UIKit's medium(), its card's top where the iPhone 14 Pro's is, the only screen measured
            medium = screen * (1 - MEDIUM_TOP);
        } else if (!material && isCard()) {
            // The top of a docked card is where the undimmed sheet of UIKit is on the screen. Above a floating bar the
            // card is shorter, and there is no card if the dock ends above that top.
            medium = Math.max(0, getDockedBottom() - getScreenHeight() * MEDIUM_TOP);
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
        return snapDetentOffset(height - medium);
    }

    // on a whole pixel, as the viewport's clip, below which a row of the content would show
    private double snapDetentOffset(double down) {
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
    static double computeSettleOffset(MobileTheme.AndroidMotion scheme, double[] rests, double hidden, double down, double pixelsPerSecond) {
        double expanded = rests[0];
        double lowest = rests[rests.length - 1];
        if (scheme == null) {
            if (Math.abs(pixelsPerSecond) > DISMISS_VELOCITY) {
                var anchors = DoubleStream.concat(DoubleStream.of(rests), DoubleStream.of(hidden)).toArray();
                return findNextAnchor(anchors, down, pixelsPerSecond > 0);
            }
            return down - lowest > (hidden - lowest) * DISMISS_FRACTION ? hidden : findNearestAnchor(rests, down);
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
            return findNearestAnchor(anchors, down);
        }
        boolean forward = pixelsPerSecond > 0;
        if (Math.abs(pixelsPerSecond) >= DISMISS_FLING) {
            return findNextAnchor(anchors, down, forward);
        }
        double above = findNextAnchor(anchors, down, false);
        double below = findNextAnchor(anchors, down, true);
        boolean past = Math.abs((forward ? above : below) - down) >= DISMISS_DISTANCE;
        return forward == past ? below : above;
    }

    // as DraggableAnchors.closestAnchor in Compose, the later one if two are equally close
    private static double findNearestAnchor(double[] anchors, double down) {
        double nearest = anchors[0];
        for (double anchor : anchors) {
            if (Math.abs(down - anchor) <= Math.abs(down - nearest)) {
                nearest = anchor;
            }
        }
        return nearest;
    }

    // as DraggableAnchors.closestAnchor(position, searchUpwards) in Compose, the nearest one in the direction,
    // otherwise the last one
    private static double findNextAnchor(double[] anchors, double down, boolean downward) {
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
    private final SheetChrome chrome;
    private final ChangeListener<BottomSheet.Detent> selected = (obs, old, detent) -> select(detent);
    // sorts the detents by the actual height in this sheet, the smallest first
    private final Comparator<BottomSheet.Detent> byHeight = BottomSheet.Detent.createHeightComparator(detent -> -getDetentOffset(detent));
    private BottomSheet.Detent at = BottomSheet.Detent.CONTENT;
    private final Region scrim = Scrims.create(() -> dismiss(Double.NaN));
    private final ScrollPane scroll;
    private final FingerScroller.PullHandler pull;
    private final StyleableObjectProperty<Motion.Style> style = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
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
    private final SpringTransition slide = new SpringTransition(SLIDE_PRECISION, this::placeSlide);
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
            moveTo(getDetentOffset());
        }
    };
    // [px] a docked one's bottom and screen height at its last layout, see layoutChildren
    private double restBottom = Double.NaN;
    private double restScreen = Double.NaN;
    private final InvalidationListener detentsChanged = obs -> onDetentsChanged();
    private final InvalidationListener fit = obs -> updateCard();
    private final InvalidationListener pin = obs -> pinFooter();
    private final InvalidationListener padded = obs -> onPaddingChanged();
    private final InvalidationListener screen = obs -> onScreenChanged();
    // [px] the part of the bottom padding that ends a card at the visible bottom, see fitCard
    private double cardBelow;
    // [px] of the scroll pane's margin at either side, see fitCard
    private double cardSide;
    // [px] of the scroll pane's margin below a form sheet's card, see fitCard
    private double cardGap;
    // of a BottomSheet's own list, which the pull drags down too
    private FingerScroller list;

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
    private static final PseudoClass COMPACT_WIDTH = PseudoClass.getPseudoClass("compact-width");
    private static final PseudoClass HOME_INDICATOR = PseudoClass.getPseudoClass("home-indicator");
    static final PseudoClass CONTENT_UNDER = PseudoClass.getPseudoClass("content-under");

    private static final CssMetaData<ModalSheet, Motion.Style> MOTION = Motion.createStyleMetaData(sheet -> sheet.style);
    private static final CssMetaData<ModalSheet, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(sheet -> sheet.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION, SCHEME);

}
