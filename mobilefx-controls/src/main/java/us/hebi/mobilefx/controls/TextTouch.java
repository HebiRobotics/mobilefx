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
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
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
 * or the end of the word as UIKit does. On iOS a long press moves the caret under the finger, unless the finger rests
 * near the caret. On Android a long press selects the word under the finger, or puts the caret on the empty space after
 * the text. A double tap selects the word, and dragging its second tap extends the selection word by word. A triple tap
 * selects the paragraph.
 * <p>
 * The {@link SelectionHandles} drag the ends of a selection. A handle dragged past the other end crosses to the far
 * side, unless -mobile-handles-cross is false. Android's insertion handle, shown for a few seconds after a tap, drags
 * the caret. The {@link Magnifier} shows the text under a held finger and a dragged handle.
 * <p>
 * The {@link TextMenu} comes up when the finger lifts. On iOS it comes up after a long press only where that left
 * the caret in its place, and for a tap on the caret. It goes away with typing, a scroll (on Android while the text
 * moves), a tap elsewhere, and the loss of the focus. A drag past the edge of the text scrolls it.
 * <p>
 * A finger focuses a field when it lifts as a tap, where the stock behavior does at the press. So a scroll that
 * starts on a field leaves the keyboard down. iOS's glass turns a long press into a right press and leaves out the
 * release, so the touch's release ends a gesture too.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class TextTouch {

    /**
     * @param hit the skin's getIndex, in the control's coordinates
     */
    TextTouch(TextInputControl control, SelectionHandles handles, BiFunction<Double, Double, HitInfo> hit,
              ObservableValue<Motion.Style> motion, ObservableValue<Boolean> cross) {
        this.control = control;
        this.handles = handles;
        this.hit = hit;
        this.motion = motion;
        this.cross = cross;
        magnifier = new Magnifier(control, handles.getTextNode());
        longPress.setOnFinished(event -> onLongPress());
        caretMenu = new Delay(() -> {
            if (mode == Mode.NONE && control.getSelection().getLength() == 0) {
                showMenu();
            }
        });
        insertionTimeout = new Delay(() -> handles.setInsertionShown(false));
        menuRest = new Delay(this::restoreMenu);
        edgeScroll.setCycleCount(Animation.INDEFINITE);
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        control.addEventHandler(MouseEvent.MOUSE_RELEASED, onTapped);
        for (Node node = handles.getTextNode().getParent(); node != null && node != control; node = node.getParent()) {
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
     * Android's back ends the selection of the focused text first, as it ends TextView's selection mode. This also
     * applies where the host's editor has none, such as a read-only text or a field focused without the keyboard.
     *
     * @return false where there was none to end
     */
    static boolean endSelectionOnBack(Node focused) {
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
     * -mobile-handles-cross for a text skin's CSS metadata, by default true. A dragged handle then goes past the other
     * one. False stops it one character before, as Android's EditText does.
     *
     * @param property the property of the skin from {@link #createHandlesCrossProperty}, null once the control has a different skin
     */
    static <C extends TextInputControl> CssMetaData<C, Boolean> createCrossMetaData(Function<C, StyleableBooleanProperty> property) {
        return Css.createBoolean("-mobile-handles-cross", true, property);
    }

    static StyleableBooleanProperty createHandlesCrossProperty(Object skin, CssMetaData<? extends Styleable, Boolean> metaData) {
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

    // a handle on the root's layer is not below the control, so the control's filters see nothing of its touch
    private void onHandle(Event event) {
        if (!handles.isOnLayer()) {
            return;
        }
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            onMousePressed((MouseEvent) event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            onMouseDragged((MouseEvent) event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            onMouseReleased((MouseEvent) event);
        } else if (type == TouchEvent.TOUCH_RELEASED) {
            onTouchReleased((TouchEvent) event);
        } else if (type == ContextMenuEvent.CONTEXT_MENU_REQUESTED) {
            onContextMenuRequested((ContextMenuEvent) event);
        }
    }

    private void onMousePressed(MouseEvent event) {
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
        finger = toLocal(event);
        byFinger = event.isSynthesized();
        moved = false;
        long now = nanoTime.getAsLong();
        int count = byFinger ? computeTapCount(event, now) : 1;
        // counts only the taps on the text, because the click count of the scene also includes taps on a handle
        thirdTap = byFinger && countFingerTaps(now) == 3;
        dragged = control.isFocused() ? handles.findHandleAt(event.getPickResult().getIntersectedNode(), finger) : null;
        if (dragged != null) {
            mode = Mode.HANDLE;
            handles.setDragged(dragged);
            fixed = dragged == SelectionHandles.Kind.START ? control.getSelection().getEnd() : control.getSelection().getStart();
            grab = handles.getLineCenter(dragged).subtract(finger);
            updateMagnifier();
            insertionTimeout.stop();
            event.consume();
            cancelOtherGestures();
            return;
        }
        mode = Mode.PRESSED;
        wasFocused = control.isFocused();
        caretBefore = control.getCaretPosition();
        hadRange = control.getSelection().getLength() > 0;
        // The behavior focuses the control at the press, also at one that goes on to scroll the page. A finger's press
        // is kept from the behavior, and the tap focuses. A text area's own scroll pane needs the press. The area's
        // content below the pane keeps the press from the behavior.
        unfocused = event.isSynthesized() && !wasFocused;
        if (unfocused && !(control instanceof TextArea)) {
            event.consume();
        }
        // A second tap that stays down may extend by words. A scroller that saw its drag first would take it.
        secondTap = wasFocused && count == 2;
        if (secondTap) {
            cancelOtherGestures();
        }
        // a held mouse keeps the stock drag selection
        if (event.isSynthesized()) {
            longPress.playFromStart();
        }
    }

    private void onMouseDragged(MouseEvent event) {
        // the behavior did not see the press, so it would select text with the drags
        if (unfocused && !(control instanceof TextArea)) {
            event.consume();
        }
        if (mode == Mode.NONE) {
            return;
        }
        finger = toLocal(event);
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
            moveSelectionToFinger();
        } else {
            updateMagnifier();
        }
    }

    private void onMouseReleased(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        if (liftedByTouch) {
            liftedByTouch = false;
            event.consume();
            suppressNextClick();
        } else if (taken && areaContent == null) {
            // an area's own scroll pane below still needs it, and its behavior leaves the selection alone
            event.consume();
        } else if (mode == Mode.LONG_PRESS || mode == Mode.WORDS || mode == Mode.HANDLE) {
            event.consume();
            suppressNextClick();
            finishGesture();
        } else if (mode == Mode.PRESSED) {
            // The press ends here, because not every release reaches onTapped(). For example, a release on a handle on
            // the layer of the root does not pass through the control.
            stop();
            mode = Mode.NONE;
            tap = true;
            long now = nanoTime.getAsLong();
            taps = computeTapCount(event, now);
            lastTap = start;
            lastTapNanos = now;
        }
    }

    // The larger one of two counts. The scene counts taps within 500 ms and 20 px in Monocle. The separate count of
    // finger taps also includes taps outside of these limits, if each one is within the time and the slop of a double
    // tap from the tap before. Android only uses the separate count with the touch slop, like the text field in Compose
    // (ClicksCounter). The fourth and later taps count as the third (not measured).
    private int computeTapCount(MouseEvent event, long now) {
        return Math.min(3, Math.max(isMaterial() ? 1 : event.getClickCount(), countFingerTaps(now)));
    }

    private int countFingerTaps(long now) {
        double slop = isMaterial() ? Gestures.TOUCH_SLOP : DOUBLE_TAP_SLOP;
        boolean next = lastTap != null && now - lastTapNanos < Gestures.DOUBLE_TAP.toMillis() * 1_000_000 && lastTap.distance(start) < slop;
        return next ? Math.min(3, taps + 1) : 1;
    }

    private void onTouchReleased(TouchEvent event) {
        if (mode == Mode.LONG_PRESS || mode == Mode.WORDS || mode == Mode.HANDLE) {
            liftedByTouch = true;
            finishGesture();
        }
    }

    // The scene also creates a click from the press and release, but this gesture is not a tap. The window consumes the
    // click before the filters of the scene see it. One of them is the keyboard bridge, which would show a keyboard
    // again that the user has hidden.
    private void suppressNextClick() {
        Window window = control.getScene() == null ? null : control.getScene().getWindow();
        if (window != null && clickWindow == null) {
            clickWindow = window;
            window.addEventFilter(MouseEvent.MOUSE_CLICKED, onClicked);
        }
    }

    private void onMouseClicked(MouseEvent event) {
        stopTakingClick();
        event.consume();
    }

    private void stopTakingClick() {
        if (clickWindow != null) {
            clickWindow.removeEventFilter(MouseEvent.MOUSE_CLICKED, onClicked);
            clickWindow = null;
        }
    }

    // Runs after the behavior has placed the caret, which happens on the release with INPUT_TOUCH. The event comes from
    // the control, or from the node below it that consumed the release. The content of TextAreaSkin does this after its
    // behavior.
    private void onTapped(MouseEvent event) {
        boolean focuses = unfocused;
        unfocused = false;
        if (!tap || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        tap = false;
        // what the behavior does at the press and release of a tap that it sees
        if (focuses) {
            control.requestFocus();
            control.positionCaret(findIndex(toLocal(event)));
        }
        if (!control.isFocused()) {
            return;
        }
        // UIKit puts the caret of a tap on an end of the word, and a held finger moves it to a character. Not in a
        // password, whose words a tap would reveal.
        if (!isMaterial() && byFinger && taps == 1 && !(control instanceof PasswordField)) {
            control.positionCaret(findCaretIndexForTap(finger));
        }
        if (taps > 1 && control.getLength() > 0) {
            if (taps == 2) {
                selectWord(findIndex(finger));
            } else {
                selectParagraph(findIndex(finger));
            }
            showMenu();
        } else if (isMaterial()) {
            if (control.getLength() > 0 && control.getSelection().getLength() == 0) {
                showInsertionHandle();
            } else {
                hideInsertionHandle();
            }
        } else if (wasFocused && !hadRange && !menuWasShowing && control.getCaretPosition() == caretBefore) {
            // A tap on the caret, unless a second one makes it a double tap for the word. UIKit's bar comes about
            // 0.45 s after the finger went down.
            caretMenu.start(Gestures.DOUBLE_TAP);
        }
    }

    private void onLongPress() {
        if (mode != Mode.PRESSED || control.isDisabled()) {
            return;
        }
        mode = Mode.LONG_PRESS;
        cancelOtherGestures();
        if (!control.isFocused()) {
            MobileTheme.showKeyboard(control);
        }
        handles.setHeld(true);
        hideInsertionHandle();
        int index = findIndex(finger);
        heldWord = false;
        grab = Point2D.ZERO;
        if (!isMaterial()) {
            // UIKit does not move the caret if the finger rests near it, and a drag then moves the caret by the same
            // distance as the finger. The press of a mouse has already moved the caret, so the caret goes back first.
            Bounds caret = wasFocused && !hadRange ? handles.getLineBounds(caretBefore) : null;
            Bounds line = handles.getLineBounds(index);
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
            // Android's caret on the empty space after the text and in an empty field
            control.positionCaret(index);
        }
        updateMagnifier();
    }

    // The word of a double tap whose second tap drags, extended by words as in Android's hold-drag. The handles and
    // the menu come at the lift, as after the double tap. On both platforms, from the first move past the slop (not
    // measured).
    private void dragWords() {
        longPress.stop();
        mode = Mode.WORDS;
        lastTap = null;
        handles.setHeld(true);
        grab = Point2D.ZERO;
        selectWord(findIndex(control.sceneToLocal(start)));
        wordStart = control.getSelection().getStart();
        wordEnd = control.getSelection().getEnd();
    }

    // The finger was lifted. A tap on the knob or stem of a handle toggles the menu. The insertion handle of Android
    // only shows the menu for such a tap.
    private void finishGesture() {
        var was = mode;
        stop();
        mode = Mode.NONE;
        if (was == Mode.HANDLE && !moved && thirdTap) {
            // UIKit's handles of the word selected by the second tap lie over its ends. A third tap that only touched
            // one goes to the text (not measured).
            taps = 3;
            lastTap = start;
            lastTapNanos = nanoTime.getAsLong();
            selectParagraph(findIndex(control.sceneToLocal(start)));
            showMenu();
        } else if (was == Mode.HANDLE && !moved && !isMaterial() && dragged != SelectionHandles.Kind.INSERTION
                && !handles.isOnDrawn(dragged, control.sceneToLocal(start))) {
            // UIKit's handle targets reach over the text beside them. A tap beside the knob and stem goes to the text.
            // It ends the selection and may start a double tap (not measured).
            taps = 1;
            lastTap = start;
            lastTapNanos = nanoTime.getAsLong();
            Point2D at = control.sceneToLocal(start);
            control.positionCaret(byFinger && !(control instanceof PasswordField) ? findCaretIndexForTap(at) : findIndex(at));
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
            // Android's handles and toolbar come with the lift. At a caret its insertion handle comes with the popup.
            if (control.getSelection().getLength() == 0) {
                showInsertionHandle();
            }
            showMenu();
        } else if (wasFocused && !hadRange && !moved && control.getCaretPosition() == caretBefore) {
            // UIKit's bar after a hold that left the caret where it was
            showMenu();
        }
    }

    // the long press's caret or word, the double tap's word, or the dragged handle, under the finger and past the edge
    private void moveSelectionToFinger() {
        Point2D at = finger.add(grab);
        Point2D onLine = moveToNearestLine(at);
        int index = findIndex(onLine);
        if (mode == Mode.LONG_PRESS && !heldWord || mode == Mode.HANDLE && dragged == SelectionHandles.Kind.INSERTION) {
            control.positionCaret(index);
        } else if (mode != Mode.HANDLE) {
            selectWords(onLine);
        } else {
            // On the other end a handle keeps one character, on the side it came from. Past it the selection is on the
            // far side of that end, and the handle is the other kind, as in UIKit and Android.
            boolean start = dragged == SelectionHandles.Kind.START;
            if (!cross.getValue()) {
                // like EditText (Android 16), the handle stops one character before the other end
                index = start ? Math.min(index, getIndexBesideFixed(true)) : Math.max(index, getIndexBesideFixed(false));
            } else if (index == fixed) {
                index = getIndexBesideFixed(start);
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
        updateMagnifier();
    }

    // The index one character before or after the fixed end. An emoji with a surrogate pair or a letter with combining
    // marks counts as one character.
    private int getIndexBesideFixed(boolean before) {
        var characters = BreakIterator.getCharacterInstance();
        characters.setText(control.getText());
        int beside = before ? characters.preceding(fixed) : characters.following(fixed);
        return beside == BreakIterator.DONE ? fixed + (before ? -1 : 1) : beside;
    }

    // Moves the point up or down to the nearest line. A hit test below the lines only finds the end of the text, but
    // the native controls keep a dragged end at the x position of the finger.
    private Point2D moveToNearestLine(Point2D local) {
        Bounds first = handles.getLineBounds(0);
        Bounds last = handles.getLineBounds(control.getLength());
        if (first == null || last == null) {
            return local;
        }
        return new Point2D(local.getX(), Math.max(first.getCenterY(), Math.min(local.getY(), last.getCenterY())));
    }

    // iOS: the loupe shows above the top of the line, over a held finger and over a dragged end of a selection. While a
    // double tap is dragged it shows over the moving end (not measured).
    // Android: the Magnifier shows above the middle of the line. Over a handle it shows from the press on, and over a
    // held finger from the first move on. It does not show on the empty space beside the text. The drag of a double tap
    // works like a held finger (not measured).
    private void updateMagnifier() {
        boolean material = isMaterial();
        boolean end = mode == Mode.WORDS && !material;
        boolean handle = mode == Mode.HANDLE && (material || dragged != SelectionHandles.Kind.INSERTION);
        boolean held = (mode == Mode.LONG_PRESS || mode == Mode.WORDS) && (!material || moved && isOverText());
        Bounds line = handle ? handles.getLineBounds(dragged)
                : held ? handles.getLineBounds(material ? findIndex(finger) : control.getCaretPosition()) : null;
        if (line == null || !material && isBelowText()) {
            magnifier.hide();
            return;
        }
        Point2D shown = new Point2D(handle || end ? line.getMinX() : finger.getX(), line.getCenterY());
        magnifier.show(shown, material ? shown : new Point2D(shown.getX(), line.getMinY()), handle || end, !material);
    }

    // UIKit drops the loupe when the finger is a line below the text, and keeps it up to 200 pt above the text
    private boolean isBelowText() {
        Bounds last = handles.getLineBounds(control.getLength());
        return last == null || finger.getY() > last.getMaxY() + last.getHeight();
    }

    // sideways, as a finger that slipped off its line is still over it
    private boolean isOverText() {
        Point2D onLine = moveToNearestLine(finger);
        return control.getLength() > 0 && handles.isOnText(onLine, findIndex(onLine));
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
        // iOS's glass would have to read the pasteboard's items to tell, which asks the user to allow the paste. So iOS
        // always offers Paste, as UIKit does when the pasteboard has strings. Glass cannot ask for that.
        boolean paste = editable && (!material || Clipboard.getSystemClipboard().hasString());
        var items = new LinkedHashMap<String, Runnable>();
        if (range) {
            if (editable && !secret) {
                items.put(Messages.get("edit.cut", !material), control::cut);
            }
            if (!secret) {
                items.put(Messages.get("edit.copy", !material), this::copy);
            }
            if (paste) {
                items.put(Messages.get("edit.paste", !material), control::paste);
            }
            // The host's, where the system has them. UIKit has it after Look Up and Translate, which ours lacks.
            if (!material && editable && !secret && control.getProperties().get(WRITING_TOOLS_PROPERTY) instanceof Runnable writingTools) {
                items.put(Messages.get("edit.writing-tools.ios"), writingTools);
            }
            if (material && control.getSelection().getLength() < control.getLength()) {
                items.put(Messages.get("edit.select-all.android"), this::selectAll);
            }
        } else if (material) {
            if (paste) {
                items.put(Messages.get("edit.paste.android"), control::paste);
            }
            if (control.getLength() > 0) {
                items.put(Messages.get("edit.select-all.android"), this::selectAll);
            }
        } else {
            // UIKit's order at a caret
            if (paste) {
                items.put(Messages.get("edit.paste.ios"), control::paste);
            }
            if (control.getLength() > 0) {
                items.put(Messages.get("edit.select.ios"), () -> {
                    selectWord(control.getCaretPosition());
                    showMenu();
                });
                items.put(Messages.get("edit.select-all.ios"), this::selectAll);
            }
        }
        var around = handles.getMenuBounds();
        if (around == null) {
            around = control.getLayoutBounds();
        }
        var line = handles.getSelectionBounds();
        menu.show(control, line != null ? line : around, around, items, !material);
        menuSelection = control.getSelection();
        shownText = control.getText();
    }

    // Android leaves the caret at the end of what it copied. iOS keeps the selection.
    private void copy() {
        control.copy();
        if (isMaterial()) {
            control.positionCaret(control.getSelection().getEnd());
        }
    }

    // The menu after the layout, in which an area scrolls the caret at the end into view, which would hide the menu.
    // Not if a press or another menu came first.
    private void selectAll() {
        control.selectAll();
        var before = mode;
        MobileRoot.runAfterNextLayout(control, () -> {
            if (mode == before && !menu.isShowing()) {
                showMenu();
            }
        });
    }

    // The caret position for a tap on a word. This is the start of the word if the tap is in the first part of the
    // word, and otherwise the end. A word that is narrower than two such parts is split in the middle. On a space it is
    // the start of the next word. The following cases were not measured: punctuation between words counts as a word,
    // and after the text or after the end of a line it is the index at that position.
    private int findCaretIndexForTap(Point2D local) {
        String text = control.getText();
        int index = findIndex(local);
        Bounds caret = handles.getLineBounds(index);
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
        Bounds first = handles.getLineBounds(begin);
        Bounds last = handles.getLineBounds(end);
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

    // A triple tap's paragraph on both platforms: the run between the line breaks around the index, without the
    // breaks. In a field that is all of its text (not measured).
    private void selectParagraph(int index) {
        String text = control.getText();
        int begin = text.lastIndexOf('\n', index - 1) + 1;
        int end = text.indexOf('\n', index);
        control.selectRange(begin, end < 0 ? text.length() : end);
    }

    // Android 16 extends the held word by whole words, to the one under the finger, but not yet from the space next
    // to it (the S20 went by characters). A double tap's drag follows the same rule on both platforms (not measured).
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

    private void showInsertionHandle() {
        handles.setInsertionShown(true);
        shownText = control.getText();
        insertionTimeout.start(INSERTION_SHOWN);
    }

    private void hideInsertionHandle() {
        handles.setInsertionShown(false);
        insertionTimeout.stop();
    }

    // cancels a scroller or the edge swipe that is active for the same finger
    private void cancelOtherGestures() {
        Gestures.fireCanceled(this, pressTarget);
    }

    // shows this menu instead of the stock menu for a right press or a long press on iOS
    private void onContextMenuRequested(ContextMenuEvent event) {
        event.consume();
        if (mode == Mode.NONE) {
            showMenu();
        }
    }

    // Checked after the event, because composing the word at the caret with the keyboard replaces the word with itself.
    private void scheduleEditCheck() {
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
                    hideInsertionHandle();
                }
            });
        }
    }

    // FloatingActionMode on Android hides the toolbar while the text moves and shows it again once the text rests
    // (seen on Android 13). The edit menu of UIKit does the same once the finger has released the page.
    private void onScrolled() {
        if (menu.isShowing() || menuRest.isPending() || menuOffScreen) {
            menuOffScreen = false;
            menuRest.start(isMaterial() ? ANDROID_MENU_REST : IOS_MENU_REST);
        }
        menu.hide();
    }

    // On iOS the menu only returns for a selection. If the selection is off the screen, the menu waits until a later
    // scroll brings it back. This was not measured.
    private void restoreMenu() {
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
            if (handles.getSelectionBounds() == null) {
                menuOffScreen = true;
                return;
            }
        }
        showMenu();
    }

    // a finger on a scroller around the text that holds it still
    private boolean isScrollDragged() {
        for (Node node = handles.getTextNode(); node != null; node = node.getParent()) {
            if (node.getProperties().get(Scrolling.class) instanceof FingerScroller scrolling && scrolling.isDragged()) {
                return true;
            }
        }
        return false;
    }

    private void onFocusChanged() {
        if (!control.isFocused()) {
            stop();
            mode = Mode.NONE;
            menu.hide();
            hideInsertionHandle();
        }
    }

    // Another gesture took over the touch, such as the edge swipe to go back or the scroll of the page. The behavior
    // would treat the release as a tap and move the caret, but native iOS keeps the selection.
    private void onCanceled() {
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

    // past the edge of the text: a field's sides, and also the top and bottom of an area
    private boolean isOutside(Point2D local) {
        return local.getX() < control.snappedLeftInset() || local.getX() > control.getWidth() - control.snappedRightInset()
                || control instanceof TextArea && (local.getY() < control.snappedTopInset()
                || local.getY() > control.getHeight() - control.snappedBottomInset());
    }

    // the event in control coordinates, which also works for events from a handle on the layer of the root
    private Point2D toLocal(MouseEvent event) {
        return control.sceneToLocal(event.getSceneX(), event.getSceneY());
    }

    private int findIndex(Point2D local) {
        int index = hit.apply(local.getX(), local.getY()).getInsertionIndex();
        return Math.max(0, Math.min(index, control.getLength()));
    }

    private boolean isMaterial() {
        return motion.getValue().isAndroid();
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
    private final ObservableValue<Motion.Style> motion;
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
    private final Timeline edgeScroll = new Timeline(new KeyFrame(EDGE_SCROLL_STEP, event -> moveSelectionToFinger()));

    private Mode mode = Mode.NONE;
    private SelectionHandles.Kind dragged;
    // [scene px] where the finger went down
    private Point2D start;
    private Node pressTarget;
    // [control px] the finger now, and the offset from it to the line's middle, at the handle's end or at the caret a
    // held finger left in its place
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
    // whether another gesture took over the press, see onCanceled()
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
    // Whether the release ended the press as a tap. onTapped() handles it after the behavior. The others are the number
    // of taps in a row (at most three), and the position and time of the last tap.
    private boolean tap;
    private int taps;
    private Point2D lastTap;
    private long lastTapNanos;
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private IndexRange menuSelection;
    // whether a scroll moved the selection off the screen while the edit menu of iOS was open, see restoreMenu()
    private boolean menuOffScreen;
    private String shownText;
    private boolean checking;

    private final EventHandler<MouseEvent> onPressed = this::onMousePressed;
    private final EventHandler<MouseEvent> onDragged = this::onMouseDragged;
    private final EventHandler<MouseEvent> onReleased = this::onMouseReleased;
    private final EventHandler<MouseEvent> onTapped = this::onTapped;
    private final EventHandler<MouseEvent> onTappedBelow = event -> {
        if (event.isConsumed()) {
            onTapped(event);
        }
    };
    // an area's press and drags while unfocused, on its content after its scroll pane saw them
    private final EventHandler<MouseEvent> onKeptFromBehavior = event -> {
        if (unfocused) {
            event.consume();
        }
    };
    private final EventHandler<MouseEvent> onClicked = this::onMouseClicked;
    private final EventHandler<TouchEvent> onLifted = this::onTouchReleased;
    private final EventHandler<ContextMenuEvent> onMenuRequested = this::onContextMenuRequested;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final EventHandler<Event> onHandle = this::onHandle;
    private final InvalidationListener edited = obs -> scheduleEditCheck();
    private final InvalidationListener focused = obs -> onFocusChanged();
    private final InvalidationListener scrolled = obs -> onScrolled();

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
    // the caret's line. A radius is not measured.
    private static final double IOS_CARET_REACH = 41;
    // [px] the first part of a word, where a tap puts the caret on its start. The result flips 12 to 16 pt into three
    // words of a UITextField, and 10 to 13 pt into one of a UITextView, on iOS 27.
    private static final double IOS_WORD_START = 14;

    // us.hebi.mobilefx.host.ControlText.WRITING_TOOLS_PROPERTY, the same
    static final String WRITING_TOOLS_PROPERTY = "mobilefx.controls.writingTools";

}
