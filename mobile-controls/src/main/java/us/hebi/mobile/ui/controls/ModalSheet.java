package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import us.hebi.mobile.ui.controls.motion.Spring;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A sheet over a scrim on the root's sheet layer ("overlay"), as {@link Shell#showSheet} shows it: the
 * content in a ScrollPane ("sheet-scroll") at the bottom, or in the middle for UIAlertController's action
 * sheet. It slides up over the fading scrim and can be dragged down, as the platform moves its own (see
 * {@link Motion}), the action sheet's card moves as the alert instead. It takes the focus while it shows and
 * stays a gap above the keyboard.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class ModalSheet extends StackPane implements Overlay {

    /**
     * Shows the content over the root above the node, in place of a sheet that shows there
     *
     * @param onClose runs when the sheet goes away, also when another sheet replaces it, null for none
     */
    static ModalSheet show(Node from, Region content, Runnable onClose) {
        var host = MobileRoot.host(MobileRoot.Layer.SHEET, from);
        var overlays = host.children();
        Node focusBefore = null;
        for (Node node : List.copyOf(overlays)) {
            if (node instanceof ModalSheet previous) {
                // the new sheet gives the focus back in its place, also for one that is still on its way out
                focusBefore = previous.focusBefore;
                previous.focusBefore = null;
                previous.finishMotion();
                previous.closed();
                if (previous.getParent() != null) {
                    overlays.remove(previous);
                }
            }
        }
        if (focusBefore == null) {
            focusBefore = MobileRoot.focusOwner(host);
        }
        var sheet = new ModalSheet(from, host, content, onClose);
        sheet.focusBefore = focusBefore;
        host.show(sheet);
        sheet.applyCss();
        sheet.appear();
        return sheet;
    }

    /**
     * The sheet that shows the node, null when it is in none
     */
    static ModalSheet of(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof ModalSheet sheet) {
                return sheet;
            }
        }
        return null;
    }

    private ModalSheet(Node from, MobileRoot.LayerRegion host, Region content, Runnable onClose) {
        this.from = from;
        this.host = host;
        this.content = content;
        this.onClose = onClose;
        getStyleClass().add("overlay");
        scrim.getStyleClass().add("scrim");
        Gestures.install(scrim).onTap(this::close);
        // scrolls when taller than the screen, e.g. the action sheet on a phone in landscape
        scroll = new ScrollPane(content) {
            @Override
            protected double computePrefHeight(double width) {
                // the skin asks the content without a width, which counts a wrapped message as one line
                double contentWidth = Math.min(host.getWidth(), MAX_SHEET_WIDTH) - snappedLeftInset() - snappedRightInset();
                return snappedTopInset() + content.prefHeight(contentWidth) + snappedBottomInset();
            }

            @Override
            protected double computeMaxHeight(double width) {
                // as tall as the sheet, a fixed maximum would stretch it and leave the sheet at its top
                return Math.min(computePrefHeight(width), host.getHeight() * MAX_SHEET_HEIGHT);
            }
        };
        scroll.getStyleClass().add("sheet-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMaxWidth(MAX_SHEET_WIDTH);
        pull = new Scrolling.Pull() {

            @Override
            public void pulled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                if (motion != null) {
                    // caught on its way, the finger takes it from where it is
                    motion.stop();
                    motion = null;
                    motionEnd = null;
                    double down = material ? scroll.getTranslateY() : (1 - progress.getValue()) * travel();
                    caught = Math.max(0, down - pixels);
                    if (!material) {
                        // one caught while it fades with cross-fade shows whole
                        scroll.setOpacity(1);
                    }
                }
                if (pixels == 0 && caught > 0) {
                    // the finger went back above where it caught the sheet and scrolls the content now
                    double down = caught;
                    caught = 0;
                    settle(down, 0);
                    return;
                }
                if (material) {
                    scroll.setTranslateY(pixels + caught);
                } else {
                    progress.set(1 - (pixels + caught) / travel());
                }
            }

            @Override
            public void released(double pixels, double pixelsPerSecond) {
                if (!showing || alert) {
                    return;
                }
                double down = pixels + caught;
                caught = 0;
                boolean dismiss = material ? dismisses(scheme.get(), down, pixelsPerSecond, scroll.getHeight())
                        : down > scroll.getHeight() * DISMISS_FRACTION || pixelsPerSecond > DISMISS_VELOCITY;
                if (dismiss) {
                    close(pixelsPerSecond);
                } else {
                    settle(down, pixelsPerSecond);
                }
            }

            @Override
            public void canceled(double pixels) {
                if (!showing || alert) {
                    return;
                }
                // back up however far it was down, a dismiss needs the finger to let go
                double down = pixels + caught;
                caught = 0;
                settle(down, 0);
            }

            // back up to where it shows, also the fade of a sheet that was caught while it came up
            private void settle(double down, double pixelsPerSecond) {
                if (material) {
                    var settle = Motion.settleDuration(down, pixelsPerSecond, host.getWidth(), host.getHeight());
                    play(ModalSheet.this::placeShown, new Timeline(new KeyFrame(settle, new KeyValue(scroll.translateYProperty(), 0, Motion.QUINTIC_OUT),
                            new KeyValue(scroll.opacityProperty(), 1, Motion.QUINTIC_OUT),
                            new KeyValue(scrim.opacityProperty(), 1, Motion.QUINTIC_OUT))));
                } else {
                    spring(1, -pixelsPerSecond / travel(), () -> progress.set(1));
                }
            }

            // [px] the sheet was already down when a finger caught it on its way
            double caught;

        };
        Scrolling.install(scroll).onPullDown(pull);
        // a sheet with a list of its own fits the screen, only the list scrolls
        if (content instanceof BottomSheet bottomSheet && bottomSheet.getScrollArea() != null) {
            scroll.setFitToHeight(true);
            list = Scrolling.install(bottomSheet.getScrollArea()).onPullDown(pull);
        }
        getChildren().addAll(scrim, scroll);
    }

    @Override
    public void close() {
        close(Double.NaN);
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
        Object pane = MobileRoot.pane(attribute, title == null || title.isBlank() ? "Bottom Sheet" : title);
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
        if (height <= 0 && getPadding().getTop() == 0 && getPadding().getBottom() == 0) {
            return;
        }
        if (showing) {
            // the padding that pad styled a moment ago, the skin adds its content to the scene
            scroll.applyCss();
        }
        double sheetPadding = showing ? content.snappedBottomInset() : 0;
        var safe = Shell.safeArea(from);
        double statusBar = height <= 0 || safe == null ? 0 : safe.getTop();
        setPadding(new Insets(statusBar, 0, height <= 0 ? 0 : Math.max(0, height - sheetPadding + Shell.KEYBOARD_GAP), 0));
    }

    // jumps a running slide to its end, for Shell.finishTransitions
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
        material = style.get() == Motion.Style.ANDROID;
        // UIAlertController's action sheet of iOS 27 without a source is a card in the middle
        alert = content instanceof ActionSheet && !material;
        StackPane.setAlignment(scroll, alert ? Pos.CENTER : Pos.BOTTOM_CENTER);
        var root = MobileRoot.of(host);
        keyboard = root == null ? 0 : root.getKeyboard();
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
        } else if (material) {
            // the dialog's window comes up a little and fades in over its dim, only fades with cross-fade
            scrim.setOpacity(0);
            scroll.setOpacity(0);
            scroll.setTranslateY(Motion.isCrossFade(this) ? 0 : host.getHeight() * OPEN_SLIDE);
            play(this::placeShown, new Timeline(
                    new KeyFrame(Motion.SHEET_OPEN, new KeyValue(scroll.translateYProperty(), 0, Motion.ENTER),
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
    private void close(double fingerPixelsPerSecond) {
        if (!showing) {
            return;
        }
        showing = false;
        // the page underneath takes taps while the sheet is on its way out
        setMouseTransparent(true);
        if (motion != null) {
            motion.stop();
            motion = null;
        }
        boolean dragged = !Double.isNaN(fingerPixelsPerSecond);
        boolean fades = Motion.isCrossFade(this) && !dragged;
        if (alert) {
            alert(0, 1, this::remove);
        } else if (fades && !material) {
            // from where it is, e.g. while still fading in. A dragged one leaves with the finger as without cross-fade.
            // TODO: compare a drag to dismiss under Prefer Cross-Fade Transitions on iOS 27
            fade(0, this::remove);
        } else if (!material) {
            // from where it is with the speed it has, e.g. while still coming up
            spring(0, dragged ? -fingerPixelsPerSecond / travel() : progress.getVelocity(), this::remove);
        } else if (dragged) {
            // the sheet settles out of the screen while the dialog's dim fades
            var settle = Motion.settleDuration(scroll.getHeight() - scroll.getTranslateY(), fingerPixelsPerSecond, host.getWidth(), host.getHeight());
            play(this::remove, new Timeline(
                    new KeyFrame(settle, new KeyValue(scroll.translateYProperty(), scroll.getHeight(), Motion.QUINTIC_OUT)),
                    scrimFrame(0, Motion.SCRIM_OUT)));
        } else {
            double down = fades ? 0 : host.getHeight() * CLOSE_SLIDE;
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
        var closed = onClose;
        onClose = null;
        if (closed != null) {
            closed.run();
        }
    }

    private void remove() {
        if (getParent() != null) {
            host.children().remove(this);
            MobileRoot.returnFocus(host, focusBefore, style.get());
        }
        // a sheet that the app keeps would hold on to the page's node
        focusBefore = null;
        // a BottomSheet that the app keeps would drag the sheet that went
        if (list != null) {
            list.removePull(pull);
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

    // 1 shows the sheet, 0 has it just below the screen, and the scrim follows it
    private void place(double progress) {
        scroll.setTranslateY((1 - progress) * travel());
        scrim.setOpacity(Math.max(0, Math.min(1, progress)));
    }

    private void placeShown() {
        scrim.setOpacity(1);
        scroll.setOpacity(1);
        scroll.setTranslateY(0);
        scroll.setScaleX(1);
        scroll.setScaleY(1);
    }

    // the screen's height until the first layout
    private double travel() {
        return scroll.getHeight() > 0 ? scroll.getHeight() : host.getHeight();
    }

    /**
     * Whether Android's sheet goes away where a drag let go of it. With the spring schemes as Compose's
     * ModalBottomSheet: a fling decides, a slower finger takes it on in its direction past the positional threshold,
     * one at rest to the nearer end (AnchoredDraggable's computeTarget). With the easing scheme as BottomSheetBehavior
     * (onViewReleased, shouldHide), whose peek height is the sheet's here.
     *
     * @param down            [px] from where it shows
     * @param pixelsPerSecond downward at the release
     * @param height          of the sheet
     */
    static boolean dismisses(MobileTheme.AndroidMotion scheme, double down, double pixelsPerSecond, double height) {
        if (scheme == MobileTheme.AndroidMotion.EASING) {
            return pixelsPerSecond >= 0 && (down > height / 2
                    || pixelsPerSecond > HIDE_VELOCITY && down + HIDE_FRICTION * pixelsPerSecond > height / 2);
        }
        if (Math.abs(pixelsPerSecond) >= DISMISS_FLING) {
            return pixelsPerSecond > 0;
        }
        if (pixelsPerSecond > 0) {
            return down >= DISMISS_DISTANCE;
        }
        if (pixelsPerSecond < 0) {
            return height - down < DISMISS_DISTANCE;
        }
        return down > height / 2;
    }

    private final Node from;
    // the root's layer, whose size is the screen's
    private final MobileRoot.LayerRegion host;
    private final Region content;
    private final Region scrim = new Region();
    private final ScrollPane scroll;
    private final Scrolling.Pull pull;
    private final StyleableObjectProperty<Motion.Style> style = Motion.styleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.schemeProperty(this, SCHEME);
    private Runnable onClose;
    private boolean showing = true;
    private boolean material;
    // the action sheet's card in the middle on iOS, which moves as UIAlertController's alert and is not dragged
    private boolean alert;
    // [px] the keyboard's overlap of the root
    private double keyboard;
    // the scene's focus owner when it was shown, until it has gone
    private Node focusBefore;
    // on the way in or out, also for the tests
    Animation motion;
    private SpringTransition progress;
    private Runnable motionEnd;
    // of a BottomSheet's own list, which the pull drags down too
    private Scrolling list;

    private static final double MAX_SHEET_HEIGHT = 0.92;
    private static final double MAX_SHEET_WIDTH = 600;
    private static final double PRECISION = 0.001;
    // the card's scale as it comes in, measured on UIAlertController's action sheet without a source
    private static final double ALERT_FROM = 1.2;
    // Android's dialog window comes 15 % of the screen up and leaves 12 % down
    private static final double OPEN_SLIDE = 0.15;
    private static final double CLOSE_SLIDE = 0.12;
    // a drag that dismisses the sheet on iOS
    private static final double DISMISS_FRACTION = 0.25;
    private static final double DISMISS_VELOCITY = 1000;
    // Compose's BottomSheetDefaults.PositionalThreshold [dp] and AnchoredDraggableMinFlingVelocity [dp/s]
    private static final double DISMISS_DISTANCE = 56;
    private static final double DISMISS_FLING = 125;
    // BottomSheetBehavior's DEFAULT_SIGNIFICANT_VEL_THRESHOLD, in the device's pixels there, and its HIDE_FRICTION [s]
    private static final double HIDE_VELOCITY = 500;
    private static final double HIDE_FRICTION = 0.1;

    private static final CssMetaData<ModalSheet, Motion.Style> MOTION = Motion.styleMetaData(sheet -> sheet.style);
    private static final CssMetaData<ModalSheet, MobileTheme.AndroidMotion> SCHEME = Motion.schemeMetaData(sheet -> sheet.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(StackPane.getClassCssMetaData());
        list.add(MOTION);
        list.add(SCHEME);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}
