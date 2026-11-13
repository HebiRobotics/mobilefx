package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ObservableValue;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.IndexRange;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.text.HitInfo;
import javafx.stage.Window;
import javafx.util.Duration;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * The phones' touch editing over the stock behavior of a text skin. A tap places the caret, on iOS at the start
 * or the end of the word as UIKit does. A long press moves the caret under the finger on iOS, unless it rests near
 * the caret, and on Android selects the word there or puts the caret on the empty space after the text. A double
 * tap selects the word, and dragging its second tap extends the selection word by word. A triple tap selects the
 * paragraph. The {@link SelectionHandles} drag the ends of a selection. A handle dragged past the other end crosses
 * to the far side unless -mobile-handles-cross is false. Android's insertion handle, shown for a few seconds after
 * a tap, drags the caret. The {@link Magnifier} shows the text under a held finger and a dragged handle. The
 * {@link TextMenu} comes up when the finger lifts, on iOS from a long press only where that left the caret in its
 * place, and for a tap on the caret. It goes with typing, a scroll (on Android while the text moves), a tap elsewhere
 * and the loss of the focus. A drag past the edge of the text scrolls it. A finger focuses a field when it lifts as a
 * tap, where the stock behavior does at the press, so a scroll that starts on a field leaves the keyboard down. iOS's
 * glass turns a long press into a right press and leaves out the release, so the touch's release ends a gesture too.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class TextTouch {

    /**
     * @param hit the skin's getIndex, in the control's coordinates
     */
    TextTouch(TextInputControl control, SelectionHandles handles, BiFunction<Double, Double, HitInfo> hit,
              ObservableValue<Motion.Scheme> motion, ObservableValue<Boolean> cross) {
        this.control = control;
        this.handles = handles;
        this.hit = hit;
        this.motion = motion;
        this.cross = cross;
        magnifier = new Magnifier(control, handles.text());
        longPress.setOnFinished(event -> longPressed());
        caretMenu = new Delay(() -> {
            if (mode == Mode.NONE && control.getSelection().getLength() == 0) {
                showMenu();
            }
        });
        insertionTimeout = new Delay(() -> handles.setInsertionShown(false));
        menuRest = new Delay(this::rested);
        edgeScroll.setCycleCount(Animation.INDEFINITE);
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        control.addEventHandler(MouseEvent.MOUSE_RELEASED, onTapped);
        for (Node node = handles.text().getParent(); node != null && node != control; node = node.getParent()) {
            node.addEventHandler(MouseEvent.MOUSE_RELEASED, onTappedBelow);
            below.add(node);
        }
        // an area's content in its scroll pane, where its behavior takes the mouse
        areaContent = below.stream().filter(ScrollPane.class::isInstance).map(pane -> ((ScrollPane) pane).getContent())
                .findFirst().orElse(null);
        if (areaContent != null) {
            areaContent.addEventFilter(MouseEvent.MOUSE_PRESSED, onKeptFromBehavior);
            areaContent.addEventFilter(MouseEvent.MOUSE_DRAGGED, onKeptFromBehavior);
        }
        control.addEventFilter(TouchEvent.TOUCH_RELEASED, onLifted);
        control.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, onMenuRequested);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        handles.setOnHandle(onHandle);
        control.textProperty().addListener(edited);
        control.selectionProperty().addListener(edited);
        control.focusedProperty().addListener(focused);
        control.localToSceneTransformProperty().addListener(scrolled);
        if (control instanceof TextArea area) {
            area.scrollTopProperty().addListener(scrolled);
            area.scrollLeftProperty().addListener(scrolled);
        }
        control.getProperties().put(TextTouch.class, this);
    }

    /**
     * Android's back ends the selection of the focused text first, as it ends TextView's selection mode, also
     * where the host's editor has none: a read-only text or a field focused without the keyboard
     *
     * @return false where there was none to end
     */
    static boolean back(Node focused) {
        return focused instanceof TextInputControl control && control.getProperties().get(TextTouch.class) instanceof TextTouch touch
                && touch.endSelection();
    }

    // at its end, where TextView's caret goes when its selection mode ends
    private boolean endSelection() {
        var selection = control.getSelection();
        if (!isMaterial() || !control.isFocused() || selection.getLength() == 0) {
            return false;
        }
        control.selectRange(selection.getEnd(), selection.getEnd());
        return true;
    }

    /**
     * -mobile-handles-cross for a text skin's CSS metadata, by default true: a dragged handle goes past the
     * other one. False stops it a character before, as Android's EditText does.
     *
     * @param property the skin's own property, from {@link #crossProperty}, null once the control has another skin
     */
    static <C extends TextInputControl> CssMetaData<C, Boolean> crossMetaData(Function<C, StyleableBooleanProperty> property) {
        return new CssMetaData<>("-mobile-handles-cross", StyleConverter.getBooleanConverter(), true) {
            @Override
            public boolean isSettable(C control) {
                var cross = property.apply(control);
                return cross != null && !cross.isBound();
            }

            @Override
            public StyleableProperty<Boolean> getStyleableProperty(C control) {
                var cross = property.apply(control);
                return cross != null ? cross : Skins.detached(this);
            }
        };
    }

    static StyleableBooleanProperty crossProperty(Object skin, CssMetaData<? extends Styleable, Boolean> metaData) {
        return new SimpleStyleableBooleanProperty(metaData, skin, "handlesCross", true);
    }

    void dispose() {
        stop();
        menu.hide();
        stopTakingClick();
        control.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        control.removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        control.removeEventHandler(MouseEvent.MOUSE_RELEASED, onTapped);
        for (Node node : below) {
            node.removeEventHandler(MouseEvent.MOUSE_RELEASED, onTappedBelow);
        }
        if (areaContent != null) {
            areaContent.removeEventFilter(MouseEvent.MOUSE_PRESSED, onKeptFromBehavior);
            areaContent.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onKeptFromBehavior);
        }
        control.removeEventFilter(TouchEvent.TOUCH_RELEASED, onLifted);
        control.removeEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, onMenuRequested);
        control.removeEventFilter(Gestures.CANCELED, onCanceled);
        handles.setOnHandle(null);
        control.textProperty().removeListener(edited);
        control.selectionProperty().removeListener(edited);
        control.focusedProperty().removeListener(focused);
        control.localToSceneTransformProperty().removeListener(scrolled);
        if (control instanceof TextArea area) {
            area.scrollTopProperty().removeListener(scrolled);
            area.scrollLeftProperty().removeListener(scrolled);
        }
        control.getProperties().remove(TextTouch.class, this);
    }

    private enum Mode {NONE, PRESSED, LONG_PRESS, WORDS, HANDLE}

    // a handle on the root's layer is not below the control, whose filters see nothing of its finger
    private void onHandle(Event event) {
        if (!handles.isOnLayer()) {
            return;
        }
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressed((MouseEvent) event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            dragged((MouseEvent) event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            released((MouseEvent) event);
        } else if (type == TouchEvent.TOUCH_RELEASED) {
            lifted((TouchEvent) event);
        } else if (type == ContextMenuEvent.CONTEXT_MENU_REQUESTED) {
            menuRequested((ContextMenuEvent) event);
        }
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            // iOS's right press of a long press, which the behavior would take for a click
            if (mode != Mode.NONE) {
                event.consume();
            }
            return;
        }
        stop();
        liftedByTouch = false;
        taken = false;
        stopTakingClick();
        tap = false;
        menuWasShowing = menu.isShowing();
        menu.hide();
        mode = Mode.NONE;
        if (control.isDisabled()) {
            return;
        }
        start = new Point2D(event.getSceneX(), event.getSceneY());
        pressTarget = event.getTarget() instanceof Node node ? node : control;
        finger = local(event);
        byFinger = event.isSynthesized();
        moved = false;
        long now = nanoTime.getAsLong();
        int count = byFinger ? tapCount(event, now) : 1;
        // by the taps on the text alone, the scene also counts those on a handle
        thirdTap = byFinger && ownTaps(now) == 3;
        dragged = control.isFocused() ? handles.handleAt(event.getPickResult().getIntersectedNode(), finger) : null;
        if (dragged != null) {
            mode = Mode.HANDLE;
            handles.setDragged(dragged);
            fixed = dragged == SelectionHandles.Kind.START ? control.getSelection().getEnd() : control.getSelection().getStart();
            grab = handles.point(dragged).subtract(finger);
            magnify();
            insertionTimeout.stop();
            event.consume();
            cancelOthers();
            return;
        }
        mode = Mode.PRESSED;
        wasFocused = control.isFocused();
        caretBefore = control.getCaretPosition();
        hadRange = control.getSelection().getLength() > 0;
        // The behavior focuses the control at the press, also at one that goes on to scroll the page. A finger's
        // press is kept from it, the tap focuses. An area's own scroll pane needs the press, its content below
        // the pane keeps it from the behavior there.
        unfocused = event.isSynthesized() && !wasFocused;
        if (unfocused && !(control instanceof TextArea)) {
            event.consume();
        }
        // a second tap that stays down may go on by words, which a scroller that saw its drag first would take
        secondTap = wasFocused && count == 2;
        if (secondTap) {
            cancelOthers();
        }
        // a held mouse keeps the stock drag selection
        if (event.isSynthesized()) {
            longPress.playFromStart();
        }
    }

    private void dragged(MouseEvent event) {
        // without its press the behavior would select with them
        if (unfocused && !(control instanceof TextArea)) {
            event.consume();
        }
        if (mode == Mode.NONE) {
            return;
        }
        finger = local(event);
        boolean beyondSlop = start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP;
        if (mode == Mode.PRESSED && beyondSlop && secondTap && control.getLength() > 0) {
            dragWords();
        }
        if (mode == Mode.PRESSED) {
            // scrolling or the behavior's own drag
            if (beyondSlop) {
                longPress.stop();
                mode = Mode.NONE;
            }
            return;
        }
        event.consume();
        if (beyondSlop && !moved) {
            moved = true;
            menu.hide();
        }
        if (moved) {
            follow();
        } else {
            magnify();
        }
    }

    private void released(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        if (liftedByTouch) {
            liftedByTouch = false;
            event.consume();
            takeClick();
        } else if (taken && areaContent == null) {
            // an area's own scroll pane below still needs it, and its behavior leaves the selection
            event.consume();
        } else if (mode == Mode.LONG_PRESS || mode == Mode.WORDS || mode == Mode.HANDLE) {
            event.consume();
            takeClick();
            lifted();
        } else if (mode == Mode.PRESSED) {
            // The press ends here, since not every release comes on to tapped(): one on a handle on the root's layer
            // does not pass the control
            stop();
            mode = Mode.NONE;
            tap = true;
            long now = nanoTime.getAsLong();
            taps = tapCount(event, now);
            lastTap = start;
            lastTapNanos = now;
        }
    }

    // The scene's own count, within Monocle's 500 ms and 20 px, or a finger's next tap that missed those, each within
    // the double tap's time and slop of the one before. On Android only the latter within the touch slop, as Compose's
    // text field counts (ClicksCounter). A fourth tap and on count as the third (not measured).
    private int tapCount(MouseEvent event, long now) {
        return Math.min(3, Math.max(isMaterial() ? 1 : event.getClickCount(), ownTaps(now)));
    }

    private int ownTaps(long now) {
        double slop = isMaterial() ? Gestures.TOUCH_SLOP : DOUBLE_TAP_SLOP;
        boolean next = lastTap != null && now - lastTapNanos < Gestures.DOUBLE_TAP_NANOS && lastTap.distance(start) < slop;
        return next ? Math.min(3, taps + 1) : 1;
    }

    private void lifted(TouchEvent event) {
        if (mode == Mode.LONG_PRESS || mode == Mode.WORDS || mode == Mode.HANDLE) {
            liftedByTouch = true;
            lifted();
        }
    }

    // The click that the scene makes of the press and release is no tap, taken in the window before the scene's
    // filters, such as the keyboard bridge's that brings back a keyboard the user hid
    private void takeClick() {
        Window window = control.getScene() == null ? null : control.getScene().getWindow();
        if (window != null && clickWindow == null) {
            clickWindow = window;
            window.addEventFilter(MouseEvent.MOUSE_CLICKED, onClicked);
        }
    }

    private void clicked(MouseEvent event) {
        stopTakingClick();
        event.consume();
    }

    private void stopTakingClick() {
        if (clickWindow != null) {
            clickWindow.removeEventFilter(MouseEvent.MOUSE_CLICKED, onClicked);
            clickWindow = null;
        }
    }

    // After the behavior placed the caret, which it does on the release with INPUT_TOUCH: on the control, or on the
    // node below it that consumed the release, as TextAreaSkin's content does after its behavior
    private void tapped(MouseEvent event) {
        boolean focuses = unfocused;
        unfocused = false;
        if (!tap || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        tap = false;
        // what the behavior does at the press and release of a tap that it sees
        if (focuses) {
            control.requestFocus();
            control.positionCaret(index(local(event)));
        }
        if (!control.isFocused()) {
            return;
        }
        // UIKit puts the caret of a tap on an end of the word, a held finger takes it to a character (part 28). Not
        // in a password, whose words a tap would show.
        if (!isMaterial() && byFinger && taps == 1 && !(control instanceof PasswordField)) {
            control.positionCaret(wordEdge(finger));
        }
        if (taps > 1 && control.getLength() > 0) {
            if (taps == 2) {
                selectWord(index(finger));
            } else {
                selectParagraph(index(finger));
            }
            showMenu();
        } else if (isMaterial()) {
            showInsertion(control.getLength() > 0 && control.getSelection().getLength() == 0);
        } else if (wasFocused && !hadRange && !menuWasShowing && control.getCaretPosition() == caretBefore) {
            // A tap on the caret, unless a second one makes it a double tap for the word: UIKit's bar comes about
            // 0.45 s after the finger went down (part 28)
            caretMenu.start(Duration.millis(Gestures.DOUBLE_TAP_NANOS / 1e6));
        }
    }

    private void longPressed() {
        if (mode != Mode.PRESSED || control.isDisabled()) {
            return;
        }
        mode = Mode.LONG_PRESS;
        cancelOthers();
        if (!control.isFocused()) {
            MobileTheme.showKeyboard(control);
        }
        handles.setHeld(true);
        showInsertion(false);
        int index = index(finger);
        heldWord = false;
        grab = Point2D.ZERO;
        if (!isMaterial()) {
            // UIKit leaves the caret alone under a finger that rests near it, and a drag then moves the caret by as
            // much as the finger (part 28). A mouse's press has moved it from there.
            Bounds caret = wasFocused && !hadRange ? handles.line(caretBefore) : null;
            Bounds line = handles.line(index);
            boolean near = caret != null && line != null && line.getMinY() == caret.getMinY()
                    && Math.abs(finger.getX() - caret.getMinX()) <= IOS_CARET_REACH;
            control.positionCaret(near ? caretBefore : index);
            if (near) {
                grab = new Point2D(caret.getMinX(), caret.getCenterY()).subtract(finger);
            }
        } else if (control.getLength() > 0 && handles.isOnText(finger, index)) {
            selectWord(index);
            wordStart = control.getSelection().getStart();
            wordEnd = control.getSelection().getEnd();
            heldWord = true;
        } else {
            // Android's caret on the empty space after the text and in an empty field (part 26)
            control.positionCaret(index);
        }
        magnify();
    }

    // The word of a double tap whose second tap drags, and on from it by words as Android's hold-drag, with the
    // handles and the menu at the lift as after the double tap. On both platforms, from the first move past the slop
    // (not measured).
    private void dragWords() {
        longPress.stop();
        mode = Mode.WORDS;
        lastTap = null;
        handles.setHeld(true);
        grab = Point2D.ZERO;
        selectWord(index(control.sceneToLocal(start)));
        wordStart = control.getSelection().getStart();
        wordEnd = control.getSelection().getEnd();
    }

    // the finger's lift, a handle whose knob or stem it only tapped toggles the menu, Android's insertion handle shows
    // it only then
    private void lifted() {
        var was = mode;
        stop();
        mode = Mode.NONE;
        if (was == Mode.HANDLE && !moved && thirdTap) {
            // UIKit's handles of the word that the second tap selected lie over its ends: a third tap that only
            // touched one is the text's (not measured)
            taps = 3;
            lastTap = start;
            lastTapNanos = nanoTime.getAsLong();
            selectParagraph(index(control.sceneToLocal(start)));
            showMenu();
        } else if (was == Mode.HANDLE && !moved && !isMaterial() && dragged != SelectionHandles.Kind.INSERTION
                && !handles.isOnDrawn(dragged, control.sceneToLocal(start))) {
            // UIKit's handle targets reach over the text beside them, where a tap beside the knob and stem is the
            // text's: it ends the selection and may start a double tap (not measured)
            taps = 1;
            lastTap = start;
            lastTapNanos = nanoTime.getAsLong();
            Point2D at = control.sceneToLocal(start);
            control.positionCaret(byFinger && !(control instanceof PasswordField) ? wordEdge(at) : index(at));
        } else if (was == Mode.HANDLE && dragged == SelectionHandles.Kind.INSERTION) {
            insertionTimeout.start(INSERTION_SHOWN);
            if (!moved && !menuWasShowing) {
                showMenu();
            }
        } else if (was != Mode.LONG_PRESS) {
            if (moved || !menuWasShowing) {
                showMenu();
            }
        } else if (isMaterial()) {
            // Android's handles and toolbar come with the lift, at a caret its insertion handle with the popup
            if (control.getSelection().getLength() == 0) {
                showInsertion(true);
            }
            showMenu();
        } else if (wasFocused && !hadRange && !moved && control.getCaretPosition() == caretBefore) {
            // UIKit's bar after a hold that left the caret where it was
            showMenu();
        }
    }

    // the long press's caret or word, the double tap's word, or the dragged handle, under the finger and on past the edge
    private void follow() {
        Point2D at = finger.add(grab);
        Point2D onLine = onLines(at);
        int index = index(onLine);
        if (mode == Mode.LONG_PRESS && !heldWord || mode == Mode.HANDLE && dragged == SelectionHandles.Kind.INSERTION) {
            control.positionCaret(index);
        } else if (mode != Mode.HANDLE) {
            selectWords(onLine);
        } else {
            // On the other end a handle keeps one character, on the side it came from. Past it the selection is on
            // the far side of that end and the handle is the other kind, as UIKit's and Android's (parts 26 and 27).
            boolean start = dragged == SelectionHandles.Kind.START;
            if (!cross.getValue()) {
                // Android's EditText (Android 16): the handle stops a character before the other end
                index = start ? Math.min(index, besideFixed(true)) : Math.max(index, besideFixed(false));
            } else if (index == fixed) {
                index = besideFixed(start);
            }
            // the caret on the moving end, which the skin keeps in view
            control.selectRange(fixed, index);
            var side = index < fixed ? SelectionHandles.Kind.START : SelectionHandles.Kind.END;
            if (side != dragged) {
                dragged = side;
                handles.setDragged(dragged);
            }
        }
        if (isOutside(at)) {
            edgeScroll.play();
        } else {
            edgeScroll.stop();
        }
        magnify();
    }

    // a character before or after the fixed end, an emoji's surrogate pair or a letter with its marks as one
    private int besideFixed(boolean before) {
        var characters = BreakIterator.getCharacterInstance();
        characters.setText(control.getText());
        int beside = before ? characters.preceding(fixed) : characters.following(fixed);
        return beside == BreakIterator.DONE ? fixed + (before ? -1 : 1) : beside;
    }

    // The point at its x on the nearest line. Below the lines a hit test finds only the end of the text, where the
    // platforms keep a dragged end under the finger's x (part 26).
    private Point2D onLines(Point2D local) {
        Bounds first = handles.line(0);
        Bounds last = handles.line(control.getLength());
        if (first == null || last == null) {
            return local;
        }
        return new Point2D(local.getX(), Math.max(first.getCenterY(), Math.min(local.getY(), last.getCenterY())));
    }

    // UIKit's loupe over a held finger and a dragged end of a selection, above the top of their line (part 33).
    // Android's Magnifier over a handle from its press on and over a held finger from its first move on, not on the
    // empty space beside the text, above the line's middle (part 32). A double tap's drag has UIKit's as a dragged
    // end, on the end that moves, and Android's as a held finger (not measured).
    private void magnify() {
        boolean material = isMaterial();
        boolean end = mode == Mode.WORDS && !material;
        boolean handle = mode == Mode.HANDLE && (material || dragged != SelectionHandles.Kind.INSERTION);
        boolean held = (mode == Mode.LONG_PRESS || mode == Mode.WORDS) && (!material || moved && isOverText());
        Bounds line = handle ? handles.line(dragged)
                : held ? handles.line(material ? index(finger) : control.getCaretPosition()) : null;
        if (line == null || !material && isBelowText()) {
            magnifier.hide();
            return;
        }
        Point2D shown = new Point2D(handle || end ? line.getMinX() : finger.getX(), line.getCenterY());
        magnifier.show(shown, material ? shown : new Point2D(shown.getX(), line.getMinY()), handle || end, !material);
    }

    // UIKit drops the loupe with the finger a line below the text (part 27) and keeps it to 200 pt above it (part 35)
    private boolean isBelowText() {
        Bounds last = handles.line(control.getLength());
        return last == null || finger.getY() > last.getMaxY() + last.getHeight();
    }

    // sideways, a finger that slipped off its line is still over it
    private boolean isOverText() {
        Point2D onLine = onLines(finger);
        return control.getLength() > 0 && handles.isOnText(onLine, index(onLine));
    }

    private void showMenu() {
        if (!control.isFocused() || control.getScene() == null) {
            return;
        }
        boolean material = isMaterial();
        boolean range = control.getSelection().getLength() > 0;
        // the platforms offer neither for a password
        boolean secret = control instanceof PasswordField;
        boolean editable = control.isEditable();
        // iOS's glass reads the pasteboard's items to tell, which asks the user to allow the paste, so iOS
        // offers it like UIKit does when the pasteboard has strings, which glass cannot ask for
        boolean paste = editable && (!material || Clipboard.getSystemClipboard().hasString());
        var items = new LinkedHashMap<String, Runnable>();
        if (range) {
            if (editable && !secret) {
                items.put(Strings.get("edit.cut", !material), control::cut);
            }
            if (!secret) {
                items.put(Strings.get("edit.copy", !material), this::copy);
            }
            if (paste) {
                items.put(Strings.get("edit.paste", !material), control::paste);
            }
            // the host's, where the system has them. UIKit has it after Look Up and Translate, which ours lacks
            if (!material && editable && !secret && control.getProperties().get(WRITING_TOOLS_PROPERTY) instanceof Runnable writingTools) {
                items.put(Strings.get("edit.writing-tools.ios"), writingTools);
            }
            if (material && control.getSelection().getLength() < control.getLength()) {
                items.put(Strings.get("edit.select-all.android"), this::selectAll);
            }
        } else if (material) {
            if (paste) {
                items.put(Strings.get("edit.paste.android"), control::paste);
            }
            if (control.getLength() > 0) {
                items.put(Strings.get("edit.select-all.android"), this::selectAll);
            }
        } else {
            // UIKit's order at a caret
            if (paste) {
                items.put(Strings.get("edit.paste.ios"), control::paste);
            }
            if (control.getLength() > 0) {
                items.put(Strings.get("edit.select.ios"), () -> {
                    selectWord(control.getCaretPosition());
                    showMenu();
                });
                items.put(Strings.get("edit.select-all.ios"), this::selectAll);
            }
        }
        var around = handles.anchor();
        if (around == null) {
            around = control.getLayoutBounds();
        }
        var line = handles.lines();
        menu.show(control, line != null ? line : around, around, items, !material);
        menuSelection = control.getSelection();
        shownText = control.getText();
    }

    // Android leaves the caret at the end of what it copied, iOS keeps the selection
    private void copy() {
        control.copy();
        if (isMaterial()) {
            control.positionCaret(control.getSelection().getEnd());
        }
    }

    // the menu after the layout, in which an area scrolls the caret at the end into view, which would take it away;
    // not if a press or another menu came first
    private void selectAll() {
        control.selectAll();
        var before = mode;
        MobileRoot.afterNextLayout(control, () -> {
            if (mode == before && !menu.isShowing()) {
                showMenu();
            }
        });
    }

    // The start of the word under the finger in its first part and its end in the rest, and the start of the next
    // word on the space before it. A word narrower than twice that part is split in its middle, a mark between
    // words counts as a word, and after the text or the end of a line it is the index there (those not measured).
    private int wordEdge(Point2D local) {
        String text = control.getText();
        int index = index(local);
        Bounds caret = handles.line(index);
        if (text == null || text.isEmpty() || caret == null || !handles.isOnText(local, index)) {
            return index;
        }
        int at = local.getX() < caret.getMinX() ? index - 1 : index;
        if (at < 0 || at >= text.length() || text.charAt(at) == '\n') {
            return index;
        }
        var words = BreakIterator.getWordInstance();
        words.setText(text);
        int end = words.following(at);
        if (end == BreakIterator.DONE) {
            end = text.length();
        }
        int begin = words.preceding(end);
        if (Character.isWhitespace(text.charAt(at))) {
            return end;
        }
        Bounds first = handles.line(begin);
        Bounds last = handles.line(end);
        if (first == null || first.getMinY() != caret.getMinY()) {
            return end;
        }
        double part = last != null && last.getMinY() == first.getMinY() ? Math.min(IOS_WORD_START, (last.getMinX() - first.getMinX()) / 2) : IOS_WORD_START;
        return local.getX() - first.getMinX() < part ? begin : end;
    }

    // the word at the index, or the one that ends there
    private void selectWord(int index) {
        String text = control.getText();
        if (text == null || text.isEmpty()) {
            return;
        }
        int at = Math.max(0, Math.min(index, text.length()));
        if (at > 0 && (at == text.length() || !Character.isLetterOrDigit(text.charAt(at))) && Character.isLetterOrDigit(text.charAt(at - 1))) {
            at--;
        }
        at = Math.min(at, text.length() - 1);
        var words = BreakIterator.getWordInstance();
        words.setText(text);
        int end = words.following(at);
        int begin = words.preceding(end);
        control.selectRange(begin, end == BreakIterator.DONE ? text.length() : end);
    }

    // A triple tap's paragraph on both platforms: the run between the line breaks around the index, without them,
    // which is all of a field's text (not measured)
    private void selectParagraph(int index) {
        String text = control.getText();
        int begin = text.lastIndexOf('\n', index - 1) + 1;
        int end = text.indexOf('\n', index);
        control.selectRange(begin, end < 0 ? text.length() : end);
    }

    // Android 16 extends the held word by whole words, to the one under the finger and not yet from the space next
    // to it (part 32, the S20 went by characters). A double tap's drag goes by the same rule on both platforms (not
    // measured).
    private void selectWords(Point2D local) {
        String text = control.getText();
        if (text == null || text.isEmpty()) {
            return;
        }
        int at = Math.max(0, Math.min(hit.apply(local.getX(), local.getY()).getCharIndex(), text.length() - 1));
        var words = BreakIterator.getWordInstance();
        words.setText(text);
        int end = words.following(at);
        int begin = words.preceding(end);
        boolean space = Character.isWhitespace(text.charAt(at));
        if (begin < wordStart) {
            control.selectRange(wordEnd, space ? end : begin);
        } else {
            control.selectRange(wordStart, Math.max(space ? begin : end, wordEnd));
        }
    }

    private void showInsertion(boolean shown) {
        handles.setInsertionShown(shown);
        if (shown) {
            shownText = control.getText();
            insertionTimeout.start(INSERTION_SHOWN);
        } else {
            insertionTimeout.stop();
        }
    }

    // a scroller or the edge swipe under the finger lets go of it
    private void cancelOthers() {
        Gestures.cancel(this, pressTarget);
    }

    // the stock menu of a right press, and of iOS's long press, is this one
    private void menuRequested(ContextMenuEvent event) {
        event.consume();
        if (mode == Mode.NONE) {
            showMenu();
        }
    }

    // Looked at after the event: the keyboard's composition of the word at the caret replaces it with itself
    private void edited() {
        if (!checking) {
            checking = true;
            Platform.runLater(() -> {
                checking = false;
                boolean typed = !Objects.equals(control.getText(), shownText);
                if (typed || mode == Mode.NONE && !control.getSelection().equals(menuSelection)) {
                    menu.hide();
                    menuRest.stop();
                    menuOffScreen = false;
                }
                if (typed || control.getSelection().getLength() > 0) {
                    showInsertion(false);
                }
            });
        }
    }

    // Android's FloatingActionMode hides the toolbar while the text moves and shows it again once it rests (the S20,
    // Android 13), UIKit's edit menu the same once the finger let go of the page
    private void scrolled() {
        if (menu.isShowing() || menuRest.isPending() || menuOffScreen) {
            menuOffScreen = false;
            menuRest.start(isMaterial() ? ANDROID_MENU_REST : IOS_MENU_REST);
        }
        menu.hide();
    }

    // UIKit's only for a selection on the screen, else at the rest that brings it back. Not measured: editmenu sel on
    // iOS 27 scrolled by a tap on a bar button, which itself ends the menu.
    private void rested() {
        if (mode != Mode.NONE || !control.getSelection().equals(menuSelection) || !Objects.equals(control.getText(), shownText)) {
            return;
        }
        if (!isMaterial()) {
            if (menuSelection.getLength() == 0) {
                return;
            }
            if (isScrollDragged()) {
                menuRest.start(IOS_MENU_REST);
                return;
            }
            if (handles.lines() == null) {
                menuOffScreen = true;
                return;
            }
        }
        showMenu();
    }

    // a finger on a scroller around the text that holds it still
    private boolean isScrollDragged() {
        for (Node node = handles.text(); node != null; node = node.getParent()) {
            if (node.getProperties().get(Scrolling.class) instanceof Scrolling scrolling && scrolling.isDragged()) {
                return true;
            }
        }
        return false;
    }

    private void focused() {
        if (!control.isFocused()) {
            stop();
            mode = Mode.NONE;
            menu.hide();
            showInsertion(false);
        }
    }

    // another gesture took the finger, e.g. the edge swipe back or the page's scroll, whose release the behavior
    // would take for a tap that puts the caret there (F.3 on iOS: native keeps the selection)
    private void canceled() {
        if (!Gestures.isCanceling(this)) {
            taken = mode != Mode.NONE;
            stop();
            mode = Mode.NONE;
            // the menu that the press hid comes back once the text rests, as after a drag from beside the field
            if (menuWasShowing) {
                menuRest.start(isMaterial() ? ANDROID_MENU_REST : IOS_MENU_REST);
            }
        }
    }

    // past the edge of the text: a field's sides, also the top and bottom of an area
    private boolean isOutside(Point2D local) {
        return local.getX() < control.snappedLeftInset() || local.getX() > control.getWidth() - control.snappedRightInset()
                || control instanceof TextArea && (local.getY() < control.snappedTopInset()
                || local.getY() > control.getHeight() - control.snappedBottomInset());
    }

    // the event's point in the control's coordinates, also of one that went to a handle on the root's layer
    private Point2D local(MouseEvent event) {
        return control.sceneToLocal(event.getSceneX(), event.getSceneY());
    }

    private int index(Point2D local) {
        int index = hit.apply(local.getX(), local.getY()).getInsertionIndex();
        return Math.max(0, Math.min(index, control.getLength()));
    }

    private boolean isMaterial() {
        return motion.getValue() == Motion.Scheme.ANDROID;
    }

    private void stop() {
        handles.setDragged(null);
        handles.setHeld(false);
        magnifier.hide();
        longPress.stop();
        caretMenu.stop();
        menuRest.stop();
        menuOffScreen = false;
        edgeScroll.stop();
        insertionTimeout.stop();
    }

    private final TextInputControl control;
    private final SelectionHandles handles;
    private final BiFunction<Double, Double, HitInfo> hit;
    private final ObservableValue<Motion.Scheme> motion;
    private final ObservableValue<Boolean> cross;
    // the text's parents inside the control
    private final List<Node> below = new ArrayList<>();
    private final Node areaContent; // null but in an area
    private final TextMenu menu = new TextMenu();
    private final Magnifier magnifier;
    private final PauseTransition longPress = new PauseTransition(Gestures.LONG_PRESS);
    private final Delay insertionTimeout;
    private final Delay caretMenu;
    private final Delay menuRest;
    // the text moved under a finger that holds still past the edge, so the same place is further on
    private final Timeline edgeScroll = new Timeline(new KeyFrame(EDGE_SCROLL_STEP, event -> follow()));

    private Mode mode = Mode.NONE;
    private SelectionHandles.Kind dragged;
    // [scene px] where the finger went down
    private Point2D start;
    private Node pressTarget;
    // [control px] the finger now, and from it to the line's middle at the handle's end or at the caret that a held
    // finger left in its place
    private Point2D finger;
    private Point2D grab;
    // the end of the selection that the dragged handle is not on
    private int fixed;
    private boolean moved;
    // a finger's press, synthesized from its touch, and not a mouse's
    private boolean byFinger;
    // a finger's press on the control without the focus, which the behavior has not seen
    private boolean unfocused;
    private boolean wasFocused;
    private int caretBefore;
    private boolean hadRange;
    private boolean menuWasShowing;
    // a gesture that ended with the touch, whose late mouse release the behavior would take for a tap
    private boolean liftedByTouch;
    // a press that another gesture took, see canceled
    private boolean taken;
    // the one whose next click is taken
    private Window clickWindow;
    // a finger's press as the second or the third tap in a row
    private boolean secondTap;
    private boolean thirdTap;
    // Android's long press selected a word, from which a drag extends
    private boolean heldWord;
    // the held or twice tapped word, which stays selected
    private int wordStart;
    private int wordEnd;
    // a release that ended a press as a tap, for tapped() after the behavior, and which one it was in a row of up to three
    private boolean tap;
    private int taps;
    private Point2D lastTap;
    private long lastTapNanos;
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private IndexRange menuSelection;
    // UIKit's edit menu for a selection that a scroll took off the screen, see rested
    private boolean menuOffScreen;
    private String shownText;
    private boolean checking;

    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<MouseEvent> onTapped = this::tapped;
    private final EventHandler<MouseEvent> onTappedBelow = event -> {
        if (event.isConsumed()) {
            tapped(event);
        }
    };
    // an area's press and drags while unfocused, on its content after its scroll pane saw them
    private final EventHandler<MouseEvent> onKeptFromBehavior = event -> {
        if (unfocused) {
            event.consume();
        }
    };
    private final EventHandler<MouseEvent> onClicked = this::clicked;
    private final EventHandler<TouchEvent> onLifted = this::lifted;
    private final EventHandler<ContextMenuEvent> onMenuRequested = this::menuRequested;
    private final EventHandler<Event> onCanceled = event -> canceled();
    private final EventHandler<Event> onHandle = this::onHandle;
    private final InvalidationListener edited = obs -> edited();
    private final InvalidationListener focused = obs -> focused();
    private final InvalidationListener scrolled = obs -> scrolled();

    // Android's Editor hides its insertion handle after 4 s
    private static final Duration INSERTION_SHOWN = Duration.seconds(4);
    // FloatingActionMode's MOVING_HIDE_DELAY, from the AOSP source (not timed on the S20)
    private static final Duration ANDROID_MENU_REST = Duration.millis(50);
    // a pause past a frame, not measured
    private static final Duration IOS_MENU_REST = Duration.millis(50);
    private static final Duration EDGE_SCROLL_STEP = Duration.millis(50);
    // Our own radius between the taps on iOS, not measured
    private static final double DOUBLE_TAP_SLOP = 32;
    // [px] how far from the caret a held finger leaves it in its place: between 39 and 43 pt on iOS 27, sideways on
    // the caret's line, a radius is not measured
    private static final double IOS_CARET_REACH = 41;
    // [px] the first part of a word, where a tap puts the caret on its start: the result flips 12 to 16 pt into three
    // words of a UITextField and 10 to 13 pt into one of a UITextView on iOS 27
    private static final double IOS_WORD_START = 14;

    // us.hebi.mobilefx.host.ControlText.WRITING_TOOLS_PROPERTY, the same
    static final String WRITING_TOOLS_PROPERTY = "mobilefx.controls.writingTools";

}
