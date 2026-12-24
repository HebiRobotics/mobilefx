package us.hebi.mobilefx.controls;

import com.sun.javafx.tk.Toolkit;
import javafx.animation.Animation;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.IndexRange;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.TextInputDialog;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Text editing by touch, using the mouse events that JavaFX synthesizes from touch:
 * <ul>
 * <li>A tap or a long press focuses a field, but a drag that starts on the field does not.</li>
 * <li>A long press moves the caret on iOS and selects a word on Android. A double tap selects a word on both.</li>
 * <li>Handles move the ends of a selection. Android also has an insertion handle that moves the caret.</li>
 * <li>The edit menu has the same items as on the platform and uses the clipboard. It closes on typing, when the field
 * loses the focus, and on back.</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class TextTouchTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
        saved = FxTestToolkit.runAndWait(() -> Clipboard.getSystemClipboard().getString());
    }

    @AfterAll
    public static void restoreClipboard() {
        FxTestToolkit.runAndWait(() -> putClipboard(saved));
    }

    @BeforeEach
    public void clipboardWithText() {
        FxTestToolkit.runAndWait(() -> putClipboard("clip"));
    }

    @AfterEach
    public void hidePopups() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    // In UITextField on iOS 27, a long press far from the caret moves the caret to the finger and shows the loupe.
    // There is no menu after the finger lifts.
    @FxTest
    public void iosLongPressFarFromTheCaretMovesIt() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 0);
        startLongPress(scene, field, at(field, 8));
        assertEquals(new IndexRange(8, 8), FxTestToolkit.runAndWait(field::getSelection));
        // the caret follows the finger, while a drag with the mouse would select text
        drag(field, at(field, 2));
        assertEquals(new IndexRange(2, 2), FxTestToolkit.runAndWait(field::getSelection));
        drag(field, at(field, 10));
        release(field, at(field, 10));
        assertEquals(new IndexRange(10, 10), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(menuItems().isEmpty(), "no menu after the caret moved");
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)));
    }

    // A new skin is created while the control still contains the nodes of the old skin. The handles and the highlight
    // must use the text of the new skin.
    @FxTest
    public void handlesOfASecondSkinAreOnItsOwnText() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        FxTestToolkit.runAndWait(() -> field.setSkin(new CaretTextFieldSkin(field)));
        FxTestToolkit.waitForEvents();
        select(field, 4, 12);
        FxTestToolkit.runAndWait(() -> {
            var text = field.lookup(".text");
            var highlight = field.lookup(".selection-highlight");
            assertNotNull(highlight, "the highlight of the text that shows");
            assertSame(text.getParent(), highlight.getParent());
            var knob = shownHandle(scene, "end").lookup(".knob");
            var last = (Bounds[]) field.queryAccessibleAttribute(AccessibleAttribute.BOUNDS_FOR_RANGE, 11, 11);
            assertEquals(field.screenToLocal(last[0]).getMaxX(), field.sceneToLocal(Nodes.getSceneBounds(knob)).getCenterX(), 1, "the end's knob on the end of the word");
        });
    }

    @FxTest
    public void iosLongPressFarFromTheCaretShowsNoMenu() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 0);
        startLongPress(scene, field, at(field, 8));
        release(field, at(field, 8));
        assertEquals(new IndexRange(8, 8), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(menuItems().isEmpty(), "without a drag either");
    }

    // In UITextField on iOS 27, a long press within about 41 pt of the caret does not move the caret, and the menu
    // shows after the finger lifts. A long press farther away moves the caret to the finger. Only the distance
    // matters, so it makes no difference whether the finger and the caret are in the same word.
    @FxTest
    public void iosLongPressNearTheCaretShowsTheMenu() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 6);
        assertTrue(at(field, 9).getX() - at(field, 6).getX() < 39, "near");
        startLongPress(scene, field, at(field, 9));
        assertEquals(new IndexRange(6, 6), FxTestToolkit.runAndWait(field::getSelection), "the caret stays under the loupe");
        release(field, at(field, 9));
        assertEquals(new IndexRange(6, 6), FxTestToolkit.runAndWait(field::getSelection));
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems(), "at the lift");
        hidePopups();

        // near, but in the next word
        focus(field, 3);
        startLongPress(scene, field, at(field, 6));
        release(field, at(field, 6));
        assertEquals(new IndexRange(3, 3), FxTestToolkit.runAndWait(field::getSelection), "also from the next word");
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems());
        hidePopups();

        // far, but in the same word
        focus(field, 4);
        assertTrue(at(field, 12).getX() - at(field, 4).getX() > 43, "far");
        startLongPress(scene, field, at(field, 12));
        release(field, at(field, 12));
        assertEquals(new IndexRange(12, 12), FxTestToolkit.runAndWait(field::getSelection), "not by the word");
        assertTrue(menuItems().isEmpty());

        // on the empty space after the text
        focus(field, 12);
        startLongPress(scene, field, at(field, 12).add(30, 0));
        release(field, at(field, 12).add(30, 0));
        assertEquals(new IndexRange(12, 12), FxTestToolkit.runAndWait(field::getSelection));
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems(), "after the text");
        hidePopups();

        FxTestToolkit.runAndWait(field::clear);
        FxTestToolkit.waitForEvents();
        startLongPress(scene, field, at(field, 0));
        release(field, at(field, 0));
        assertEquals(List.of("Paste"), menuItems(), "in an empty field");
        hidePopups();
    }

    // After a long press near the caret, a drag moves the caret by the same distance as the finger. For example, if the
    // caret is at 6 and the finger is 21.5 pt to the right, -20 pt moves the caret to 4 and +20 pt moves it to 9. There
    // is no menu after a drag.
    @FxTest
    public void iosDragAfterALongPressNearTheCaretMovesItByAsMuch() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 6);
        Point2D finger = at(field, 9);
        startLongPress(scene, field, finger);
        assertEquals(6, FxTestToolkit.runAndWait(field::getCaretPosition));
        drag(field, finger.add(at(field, 4).getX() - at(field, 6).getX(), 0));
        assertEquals(new IndexRange(4, 4), FxTestToolkit.runAndWait(field::getSelection), "two characters to the left of where it was");
        drag(field, finger.add(at(field, 9).getX() - at(field, 6).getX(), 0));
        assertEquals(new IndexRange(9, 9), FxTestToolkit.runAndWait(field::getSelection), "three to the right");
        // back where it started
        drag(field, finger);
        release(field, finger);
        assertEquals(new IndexRange(6, 6), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(menuItems().isEmpty(), "no menu after a drag");
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)));
    }

    @FxTest
    public void iosLongPressOnAnUnfocusedFieldShowsNoMenu() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var other = FxTestToolkit.runAndWait(() -> new Button("other"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(16, field, other)));
        FxTestToolkit.runAndWait(other::requestFocus);
        FxTestToolkit.waitForEvents();
        startLongPress(scene, field, at(field, 8));
        assertSame(field, FxTestToolkit.runAndWait(scene::getFocusOwner), "focused by the hold");
        assertEquals(new IndexRange(8, 8), FxTestToolkit.runAndWait(field::getSelection), "the caret under the finger");
        release(field, at(field, 8));
        assertEquals(new IndexRange(8, 8), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(menuItems().isEmpty());
    }

    @FxTest
    public void iosLongPressOnARangePlacesTheCaret() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        select(field, 4, 12);
        startLongPress(scene, field, at(field, 6));
        assertEquals(new IndexRange(6, 6), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookupAll(".text-handle").stream().noneMatch(Node::isVisible)));
        release(field, at(field, 6));
        assertEquals(new IndexRange(6, 6), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(menuItems().isEmpty());
    }

    @FxTest
    public void iosLongPressEndsWithTheTouch() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 6);
        startLongPress(scene, field, at(field, 9));
        // on iOS, glass sends the touch event for the release, but not the mouse event
        FxTestToolkit.runAndWait(() -> touchReleased(field, at(field, 9)));
        FxTestToolkit.waitForEvents();
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems());
        assertEquals(6, FxTestToolkit.runAndWait(field::getCaretPosition));
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)));
    }

    // In an EditText on the S20, the word is highlighted under the magnifier while the finger is down. The handles and
    // the toolbar show when the finger lifts.
    @FxTest
    public void androidLongPressShowsHandlesAndMenuAtTheLift() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 0);
        startLongPress(scene, field, at(field, 6));
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookupAll(".text-handle").stream().noneMatch(Node::isVisible)), "no handle under the finger");
        assertTrue(menuItems().isEmpty(), "nor the toolbar");
        // a drag extends the selection by whole words
        drag(field, at(field, 1));
        assertEquals(new IndexRange(0, 12), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookupAll(".text-handle").stream().noneMatch(Node::isVisible)), "nor while it moves");
        assertTrue(menuItems().isEmpty());
        release(field, at(field, 1));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(shownHandle(scene, "start").isVisible() && shownHandle(scene, "end").isVisible(), "at the lift");
            assertNull(lens(scene));
        });
        assertEquals(List.of("Cut", "Copy", "Paste"), menuItems(), "all of it is selected");
    }

    // In an EditText on Android 16, a drag after a long press only selects whole words. A word gets added once the
    // finger is inside the word, but not yet on the space next to it.
    @FxTest
    public void androidLongPressDragExtendsByWord() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace wrote"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 0);
        startLongPress(scene, field, at(field, 6));
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection));
        // {index of a character, finger in px from the start of the character, start and end of the selection}
        double[][] moves = {{2, 1, 0, 12}, {1, 0, 0, 12}, {3, 1, 4, 12}, {4, -1, 4, 12}, {8, 0, 4, 12}, {12, 1, 4, 12},
                {13, -1, 4, 12}, {15, 1, 4, 18}, {12, -1, 4, 12}, {0, 1, 0, 12}};
        for (double[] move : moves) {
            drag(field, at(field, (int) move[0]).add(move[1], 0));
            assertEquals(new IndexRange((int) move[2], (int) move[3]), FxTestToolkit.runAndWait(field::getSelection),
                    "the finger " + move[1] + " px into character " + (int) move[0]);
        }
        release(field, at(field, 0));
        assertTrue(FxTestToolkit.runAndWait(() -> shownHandle(scene, "start").isVisible() && shownHandle(scene, "end").isVisible()));
        hidePopups();
    }

    // A long press on the empty space after the text places the caret, and a drag moves it. The insertion handle and
    // the menu with Paste show when the finger lifts.
    @FxTest
    public void androidLongPressAfterTheTextPutsACaret() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 0);
        Point2D after = at(field, 12).add(60, 0);
        startLongPress(scene, field, after);
        assertEquals(new IndexRange(12, 12), FxTestToolkit.runAndWait(field::getSelection), "a caret, not the last word");
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookupAll(".text-handle").stream().noneMatch(Node::isVisible)));
        assertTrue(menuItems().isEmpty());
        release(field, after);
        assertTrue(FxTestToolkit.runAndWait(() -> shownHandle(scene, "insertion").isVisible()), "the insertion handle at the lift");
        assertEquals(List.of("Paste", "Select all"), menuItems());
        hidePopups();

        startLongPress(scene, field, after);
        drag(field, at(field, 3));
        assertEquals(new IndexRange(3, 3), FxTestToolkit.runAndWait(field::getSelection), "the caret follows");
        release(field, at(field, 3));
        assertTrue(FxTestToolkit.runAndWait(() -> shownHandle(scene, "insertion").isVisible()));
        assertEquals(List.of("Paste", "Select all"), menuItems());
        hidePopups();

        // a long press right beside the last letter still selects the word
        startLongPress(scene, field, at(field, 12).add(4, 0));
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection));
        release(field, at(field, 12).add(4, 0));
        hidePopups();
    }

    @FxTest
    public void androidLongPressInAnEmptyField() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField());
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(field)));
        focus(field, 0);
        startLongPress(scene, field, at(field, 0));
        assertTrue(menuItems().isEmpty(), "nothing before the lift");
        release(field, at(field, 0));
        assertEquals(new IndexRange(0, 0), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(FxTestToolkit.runAndWait(() -> shownHandle(scene, "insertion").isVisible()), "the insertion handle");
        assertEquals(List.of("Paste"), menuItems());
    }

    // the native control can drag the selected text, but this is not implemented
    @FxTest
    public void androidHoldOnTheSelectedWordKeepsIt() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(field)));
        select(field, 4, 12);
        startLongPress(scene, field, at(field, 6));
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookupAll(".text-handle").stream().noneMatch(Node::isVisible)), "handles gone under the finger");
        release(field, at(field, 6));
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection));
        assertTrue(FxTestToolkit.runAndWait(() -> shownHandle(scene, "start").isVisible() && shownHandle(scene, "end").isVisible()));
        assertEquals(List.of("Cut", "Copy", "Paste", "Select all"), menuItems());
    }

    @FxTest
    public void heldMouseIsNoLongPress() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        show(MobileOs.ANDROID, field);
        focus(field, 0);
        Point2D point = at(field, 6);
        FxTestToolkit.runAndWait(() -> click(field, MouseEvent.MOUSE_PRESSED, point));
        FxTestToolkit.waitFor(Gestures.LONG_PRESS);
        FxTestToolkit.waitForEvents();
        assertEquals(0, FxTestToolkit.runAndWait(() -> field.getSelection().getLength()));
        assertTrue(menuItems().isEmpty());
        // the behavior puts the caret at the press, with touch input at the release
        FxTestToolkit.runAndWait(() -> click(field, MouseEvent.MOUSE_RELEASED, point));
        assertEquals(new IndexRange(6, 6), FxTestToolkit.runAndWait(field::getSelection), "the press came");
    }

    @FxTest
    public void doubleTapSelectsTheWord() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            show(platform, field);
            long[] nanos = clock(field);
            focus(field, 0);
            tap(field, at(field, 9));
            tap(field, at(field, 9));
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform.name());
            assertEquals(platform.isIos() ? List.of("Cut", "Copy", "Paste") : List.of("Cut", "Copy", "Paste", "Select all"),
                    menuItems(), platform.name());
            // a double tap at the end of a word selects the word before the space
            nanos[0] += LATER_TAP_NANOS;
            tap(field, at(field, 3));
            tap(field, at(field, 3));
            assertEquals(new IndexRange(0, 3), FxTestToolkit.runAndWait(field::getSelection), platform + " Ada");
            hidePopups();
        }
    }

    // In a Compose text field, a second tap within the touch slop of the first one is a double tap (ClicksCounter). On
    // iOS the limit is 32 px, which is not a measured value.
    @FxTest
    public void doubleTapWithinTheSlop() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            show(platform, field);
            long[] nanos = clock(field);
            focus(field, 0);
            tap(field, at(field, 8));
            tap(field, at(field, 8).add(6, 0));
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " 6 px apart");
            hidePopups();
            nanos[0] += LATER_TAP_NANOS;
            FxTestToolkit.runAndWait(() -> field.positionCaret(0));
            tap(field, at(field, 8));
            tap(field, at(field, 8).add(20, 0));
            assertEquals(platform.isIos() ? 8 : 0, FxTestToolkit.runAndWait(() -> field.getSelection().getLength()), platform + " 20 px apart");
            hidePopups();
        }
    }

    // On iOS the menu has Writing Tools after Paste if a range of an editable text is selected and the host offers
    // them for the field.
    @FxTest
    public void iosWritingToolsOfTheHost() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var password = FxTestToolkit.runAndWait(() -> new PasswordField());
            var fixed = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var offered = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            int[] shown = {0};
            FxTestToolkit.runAndWait(() -> {
                password.setText("secret");
                fixed.setEditable(false);
                for (TextField control : new TextField[]{field, password, fixed}) {
                    control.getProperties().put(TextTouch.WRITING_TOOLS_PROPERTY, (Runnable) () -> shown[0]++);
                }
            });
            // 375 pt, the narrowest iPhone
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, field, password, fixed, offered)), 375);
            clock(field);
            focus(field, 0);
            tap(field, at(field, 9));
            tap(field, at(field, 9));
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform.name());
            if (platform.isIos()) {
                assertEquals(List.of("Cut", "Copy", "Paste", "Writing Tools"), menuItems());
                FxTestToolkit.runAndWait(() -> {
                    var bar = textMenu();
                    var bounds = Nodes.getSceneBounds(bar);
                    assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= scene.getWidth(), "inside the scene: " + bounds);
                });
                tapItem("Writing Tools");
                assertEquals(1, shown[0], "once");
                assertTrue(menuItems().isEmpty(), "the menu goes");
            } else {
                assertEquals(List.of("Cut", "Copy", "Paste", "Select all"), menuItems(), "Android has none");
            }
            hidePopups();

            for (TextField control : new TextField[]{password, fixed, offered}) {
                select(control, 0, 3);
                FxTestToolkit.runAndWait(() -> Event.fireEvent(control, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                        0, 0, 0, 0, true, null)));
                var items = menuItems();
                assertFalse(items.isEmpty(), platform + " " + control.getText() + " a menu");
                assertFalse(items.contains("Writing Tools"), platform + " " + control.getText() + " " + items);
                hidePopups();
            }
            assertEquals(platform.isIos() ? 1 : 0, shown[0], platform.name());
        }
    }

    // If the second tap stays down and moves, the selection grows by whole words and always includes the tapped word.
    // It follows the same rule as a drag after a long press on Android. The handles and the menu show when the finger
    // lifts. This is the known behavior of the platforms, but it was not measured.
    @FxTest
    public void doubleTapDragExtendsByWord() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace wrote"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(field)));
            long[] nanos = clock(field);
            focus(field, 0);
            Point2D down = at(field, 6).add(2, 0);
            tap(field, down);
            FxTestToolkit.runAndWait(() -> fire(field, MouseEvent.MOUSE_PRESSED, down));
            // {index of a character, finger in px from the start of the character, start and end of the selection}
            double[][] moves = {{15, 1, 4, 18}, {12, 1, 4, 12}, {1, 0, 0, 12}, {3, 1, 4, 12}, {8, 0, 4, 12}, {15, 1, 4, 18}};
            for (double[] move : moves) {
                drag(field, at(field, (int) move[0]).add(move[1], 0));
                assertEquals(new IndexRange((int) move[2], (int) move[3]), FxTestToolkit.runAndWait(field::getSelection),
                        platform + " the finger " + move[1] + " px into character " + (int) move[0]);
                assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookupAll(".text-handle").stream().noneMatch(Node::isVisible)),
                        platform + " no handle under the finger");
                assertTrue(menuItems().isEmpty(), platform + " nor the menu");
            }
            release(field, at(field, 15));
            assertEquals(new IndexRange(4, 18), FxTestToolkit.runAndWait(field::getSelection), platform + " at the lift");
            FxTestToolkit.runAndWait(() -> {
                assertTrue(shownHandle(scene, "start").isVisible() && shownHandle(scene, "end").isVisible(), platform + " at the lift");
                assertNull(lens(scene), platform.name());
            });
            assertEquals(platform.isIos() ? List.of("Cut", "Copy", "Paste") : List.of("Cut", "Copy", "Paste", "Select all"),
                    menuItems(), platform.name());
            hidePopups();
            nanos[0] += LATER_TAP_NANOS;

            // a second tap that moves within the slop is still a double tap
            tap(field, down);
            FxTestToolkit.runAndWait(() -> {
                fire(field, MouseEvent.MOUSE_PRESSED, down);
                fire(field, MouseEvent.MOUSE_DRAGGED, down.add(3, 2));
                assertNull(lens(scene), platform + " no lens within the slop");
                fire(field, MouseEvent.MOUSE_RELEASED, down.add(3, 2));
            });
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " within the slop");
            assertEquals(platform.isIos() ? List.of("Cut", "Copy", "Paste") : List.of("Cut", "Copy", "Paste", "Select all"),
                    menuItems(), platform.name());
            hidePopups();
            nanos[0] += LATER_TAP_NANOS;

            // a drag of the first tap does not select words
            FxTestToolkit.runAndWait(() -> {
                field.positionCaret(0);
                fire(field, MouseEvent.MOUSE_PRESSED, down);
                fire(field, MouseEvent.MOUSE_DRAGGED, at(field, 15));
                assertNull(lens(scene), platform + " no lens over a first tap's drag");
                fire(field, MouseEvent.MOUSE_RELEASED, at(field, 15));
            });
            assertNotEquals(new IndexRange(4, 18), FxTestToolkit.runAndWait(field::getSelection), platform + " a first tap's drag");
            assertTrue(menuItems().isEmpty(), platform + " a first tap's drag");
            hidePopups();
        }
    }

    // On iOS the loupe is over the end that moves and 20.8 pt above the line, the same as for a dragged handle. On
    // Android the lens is over the finger from the first move on, but only over text, the same as for a long press.
    // Neither was measured for this gesture.
    @FxTest
    public void doubleTapDragShowsTheLens() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace wrote"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                // leaves space for half of the loupe between the side of the root and the start of the text
                box.setPadding(new Insets(150, 20, 20, 80));
                return box;
            }));
            clock(field);
            focus(field, 0);
            Point2D down = at(field, 6).add(2, 3);
            Point2D finger = at(field, 15).add(1, 3);
            tap(field, down);
            FxTestToolkit.runAndWait(() -> {
                var line = Nodes.getSceneBounds(field.lookup(".text"));
                fire(field, MouseEvent.MOUSE_PRESSED, down);
                assertNull(lens(scene), platform + " none at the press");
                fire(field, MouseEvent.MOUSE_DRAGGED, finger);
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(new IndexRange(4, 18), field.getSelection(), platform.name());
                var lens = lens(scene);
                assertNotNull(lens, platform + " with the first move");
                var copy = (Text) lens.lookup("Text");
                assertEquals(4, copy.getSelectionStart(), platform.name());
                assertEquals(18, copy.getSelectionEnd(), platform.name());
                if (platform.isIos()) {
                    assertTrue(lens.getPseudoClassStates().contains(PseudoClass.getPseudoClass("handle")), "as a dragged end's");
                    assertEquals(at(field, 18).getX(), drawn(lens).getCenterX(), 1, "over the end that moves");
                    assertEquals(line.getMinY() - 20.8, drawn(lens).getMaxY(), 0.51, "above the line");
                    fire(field, MouseEvent.MOUSE_DRAGGED, at(field, 1).add(0, 9));
                    FxTestToolkit.runLayoutPulse(scene);
                    assertEquals(new IndexRange(0, 12), field.getSelection());
                    assertEquals(at(field, 0).getX(), drawn(lens).getCenterX(), 1, "over the start that moves");
                    assertEquals(line.getMinY() - 20.8, drawn(lens).getMaxY(), 0.51, "not the finger's height");
                } else {
                    assertEquals(finger.getX(), drawn(lens).getCenterX(), 1, "over the finger");
                    assertEquals(line.getCenterY() - 19, drawn(lens).getMaxY(), 1, "above the line");
                    Point2D beside = at(field, 18).add(60, 3);
                    fire(field, MouseEvent.MOUSE_DRAGGED, beside);
                    assertEquals(new IndexRange(4, 18), field.getSelection());
                    assertNull(lens(scene), "none over the empty space after the text");
                    fire(field, MouseEvent.MOUSE_DRAGGED, finger);
                    assertSame(lens, lens(scene), "back over the text");
                }
                fire(field, MouseEvent.MOUSE_RELEASED, finger);
                assertNull(lens(scene), platform + " gone at the lift");
            });
            hidePopups();
        }
    }

    // A scroller above the field gets the drag first. It has the same slop, so without special handling it would
    // scroll.
    @FxTest
    public void doubleTapDragDoesNotScrollThePage() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace wrote"));
            var scroll = FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(200, 20, 20, 20));
                box.setMinHeight(1200);
                var pane = new ScrollPane(box);
                pane.setFitToWidth(true);
                return pane;
            });
            showInRoot(platform, scroll);
            long[] nanos = clock(field);
            focus(field, 0);
            Point2D down = at(field, 6).add(2, 0);
            tap(field, down);
            FxTestToolkit.runAndWait(() -> {
                fire(field, MouseEvent.MOUSE_PRESSED, down);
                fire(field, MouseEvent.MOUSE_DRAGGED, down.add(0, -40));
                fire(field, MouseEvent.MOUSE_DRAGGED, down.add(0, -80));
                assertEquals(new IndexRange(4, 12), field.getSelection(), platform + " the word");
                assertEquals(0, scroll.getVvalue(), platform + " the page stays");
                fire(field, MouseEvent.MOUSE_RELEASED, down.add(0, -80));
            });
            hidePopups();
            nanos[0] += LATER_TAP_NANOS;

            // the same drag with the first tap scrolls the page
            FxTestToolkit.runAndWait(() -> {
                fire(field, MouseEvent.MOUSE_PRESSED, down);
                fire(field, MouseEvent.MOUSE_DRAGGED, down.add(0, -40));
                fire(field, MouseEvent.MOUSE_DRAGGED, down.add(0, -80));
                assertTrue(scroll.getVvalue() > 0, platform + " a first tap's drag scrolls");
                fire(field, MouseEvent.MOUSE_RELEASED, down.add(0, -80));
            });
            hidePopups();
        }
    }

    // a text area with text that scrolls with the finger also stays in place, like a UITextView or a Compose text field
    @FxTest
    public void doubleTapDragDoesNotScrollAnAreasText() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            String text = lines(40);
            var area = FxTestToolkit.runAndWait(() -> {
                var created = new TextArea(text);
                created.setPrefHeight(200);
                return created;
            });
            showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(area)));
            long[] nanos = clock(area);
            focus(area, 0);
            var content = FxTestToolkit.runAndWait(() -> area.lookup(".content"));
            int word = text.indexOf("line 3 ") + 7;
            Point2D down = at(area, word + 2);
            tap(content, down);
            FxTestToolkit.runAndWait(() -> {
                fire(content, MouseEvent.MOUSE_PRESSED, down);
                fire(content, MouseEvent.MOUSE_DRAGGED, down.add(0, -40));
                fire(content, MouseEvent.MOUSE_DRAGGED, down.add(0, -80));
                assertTrue(area.getSelection().getLength() > 5, platform + " by words: " + area.getSelection());
                assertEquals(0, area.getScrollTop(), platform + " the text stays");
                fire(content, MouseEvent.MOUSE_RELEASED, down.add(0, -80));
            });
            hidePopups();
            nanos[0] += LATER_TAP_NANOS;

            FxTestToolkit.runAndWait(() -> {
                fire(content, MouseEvent.MOUSE_PRESSED, down);
                fire(content, MouseEvent.MOUSE_DRAGGED, down.add(0, -40));
                fire(content, MouseEvent.MOUSE_DRAGGED, down.add(0, -80));
                assertTrue(area.getScrollTop() > 0, platform + " a first tap's drag scrolls the text");
                fire(content, MouseEvent.MOUSE_RELEASED, down.add(0, -80));
            });
            hidePopups();
        }
    }

    // A third tap selects the text between two line breaks, which is the whole text in a text field. It shows the same
    // handles and menu as a double tap, and a fourth tap changes nothing. This is the known behavior of the platforms,
    // but it was not measured.
    @FxTest
    public void tripleTapSelectsTheParagraph() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean area : new boolean[]{false, true}) {
                String name = platform + (area ? " TextArea" : " TextField");
                // The area has the same words as the field in the second paragraph, which starts at this offset.
                int line = area ? 9 : 0;
                TextInputControl control = FxTestToolkit.runAndWait(() -> area ? new TextArea("One line\nAda Lovelace wrote\nand a third")
                        : new TextField("Ada Lovelace wrote"));
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(control);
                    box.setPadding(new Insets(60, 20, 20, 20));
                    return box;
                }));
                long[] nanos = clock(control);
                focus(control, 0);
                Point2D point = at(control, line + 9);
                tap(control, point);
                tap(control, point);
                assertEquals(new IndexRange(line + 4, line + 12), FxTestToolkit.runAndWait(control::getSelection), name + " the word");
                // the toolbar on Android has "Select all" for an area, because there are more paragraphs to select
                var items = platform.isAndroid() && area ? List.of("Cut", "Copy", "Paste", "Select all") : List.of("Cut", "Copy", "Paste");
                for (String tap : List.of("third", "fourth")) {
                    tap(control, point);
                    assertEquals(new IndexRange(line, line + 18), FxTestToolkit.runAndWait(control::getSelection), name + " the " + tap + " tap");
                    assertTrue(FxTestToolkit.runAndWait(() -> shownHandle(scene, "start").isVisible() && shownHandle(scene, "end").isVisible()),
                            name + " handles after the " + tap + " tap");
                    assertEquals(items, menuItems(), name + " the " + tap + " tap");
                }
                hidePopups();
                nanos[0] += LATER_TAP_NANOS;

                // taps behind the end of a line select the paragraph of that line
                if (area) {
                    Point2D after = at(control, 7).add(40, 0);
                    tap(control, after);
                    tap(control, after);
                    tap(control, after);
                    assertEquals(new IndexRange(0, 8), FxTestToolkit.runAndWait(control::getSelection), name + " the first paragraph");
                    hidePopups();
                    nanos[0] += LATER_TAP_NANOS;
                }

                // a tap elsewhere or later starts over
                tap(control, at(control, line + 15));
                assertEquals(0, FxTestToolkit.runAndWait(() -> control.getSelection().getLength()), name + " a tap elsewhere");
                hidePopups();
            }

            // a password works the same way, and a double tap selects a word in it as well
            var password = FxTestToolkit.runAndWait(() -> new PasswordField());
            FxTestToolkit.runAndWait(() -> password.setText("Ada Lovelace"));
            showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(password)));
            clock(password);
            focus(password, 0);
            Point2D point = at(password, 9);
            tap(password, point);
            tap(password, point);
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(password::getSelection), platform + " a password's word");
            tap(password, point);
            assertEquals(new IndexRange(0, 12), FxTestToolkit.runAndWait(password::getSelection), platform + " a password");
            assertEquals(List.of("Paste"), menuItems(), platform + " a password");
            hidePopups();
        }
    }

    // On iOS, the handles that show after the second tap cover the ends of the word, so the scene picks a handle for
    // the third tap. The tap still has to count for the text.
    @FxTest
    public void tripleTapOnAHandleOfTheWordSelectsTheParagraph() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace wrote"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(60, 20, 20, 20));
                return box;
            }));
            clock(field);
            focus(field, 0);
            Point2D point = at(field, 11);
            Runnable tap = () -> {
                FxTestToolkit.runAndWait(() -> {
                    touch(scene, MouseEvent.MOUSE_PRESSED, point);
                    touch(scene, MouseEvent.MOUSE_RELEASED, point);
                });
                FxTestToolkit.waitForEvents();
            };
            tap.run();
            tap.run();
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " the word");
            if (platform.isIos()) {
                var target = FxTestToolkit.runAndWait(() -> shownHandle(scene, "end").lookup(".target"));
                assertTrue(FxTestToolkit.runAndWait(() -> target.localToScene(target.getBoundsInLocal()).contains(point)), "on the end's handle");
            }
            tap.run();
            assertEquals(new IndexRange(0, 18), FxTestToolkit.runAndWait(field::getSelection), platform + " the paragraph");
            assertEquals(List.of("Cut", "Copy", "Paste"), menuItems(), platform.name());
            assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), platform + " no lens of a handle");
            hidePopups();
        }
    }

    // On iOS the touch targets of the handles reach over the next word. A tap beside the knob ends the selection, like
    // a tap anywhere else on the text.
    @FxTest
    public void iosTapOnAHandlesTargetPlacesTheCaret() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        long[] nanos = clock(field);
        // {index of a character, tap in px from the start of the character, expected caret}
        int[][] taps = {{1, 0, 0}, {2, 6, 3}};
        for (int[] tap : taps) {
            nanos[0] += LATER_TAP_NANOS;
            select(field, 4, 12);
            Point2D point = at(field, tap[0]).add(tap[1], 0);
            var target = FxTestToolkit.runAndWait(() -> shownHandle(scene, "start").lookup(".target"));
            assertTrue(FxTestToolkit.runAndWait(() -> target.localToScene(target.getBoundsInLocal()).contains(point)), "on the start's handle");
            FxTestToolkit.runAndWait(() -> {
                touch(scene, MouseEvent.MOUSE_PRESSED, point);
                touch(scene, MouseEvent.MOUSE_RELEASED, point);
            });
            FxTestToolkit.waitForEvents();
            assertEquals(new IndexRange(tap[2], tap[2]), FxTestToolkit.runAndWait(field::getSelection), tap[1] + " px into the character at " + tap[0]);
            assertTrue(menuItems().isEmpty(), "no menu");
        }
    }

    @FxTest
    public void handlesDragTheEnds() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
            FxTestToolkit.runAndWait(() -> {
                field.requestFocus();
                field.selectRange(4, 8);
            });
            FxTestToolkit.waitForEvents();
            dragHandle(field, "end", at(field, 8), at(field, 12));
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " end");
            assertFalse(menuItems().isEmpty(), platform + " the menu after the drag");
            dragHandle(field, "start", at(field, 4), at(field, 0));
            assertEquals(new IndexRange(0, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " start");
            // drags the start onto the other end, which is the end of the text
            dragHandle(field, "start", at(field, 0), at(field, 12));
            assertEquals(new IndexRange(11, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " one character left");
            hidePopups();
        }
    }

    // As in UITextField and EditText, a handle can be dragged past the other end, which stays in place. The start
    // handle then becomes the end handle and vice versa. At least one character stays selected, so there is never just
    // a caret.
    @FxTest
    public void handlesCross() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(60, 20, 20, 20));
                return box;
            }));
            var seen = new ArrayList<IndexRange>();
            FxTestToolkit.runAndWait(() -> field.selectionProperty().addListener((obs, old, selection) -> seen.add(selection)));

            // drags the end to the left, past the start at 4
            select(field, 4, 8);
            seen.clear();
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                dragTo(scene, field, grab, 8, 6);
                assertEquals(new IndexRange(4, 6), field.getSelection(), platform + " toward the start");
                dragTo(scene, field, grab, 8, 4);
                assertEquals(new IndexRange(4, 5), field.getSelection(), platform + " one character on the start");
                dragTo(scene, field, grab, 8, 3);
                assertEquals(new IndexRange(3, 4), field.getSelection(), platform + " past the start");
                assertEquals(3, field.getCaretPosition(), platform + " the caret on the dragged end");
                assertTrue(isGrown(scene, "start") == platform.isAndroid() && !isGrown(scene, "end"), platform + " now the start's handle");
                dragTo(scene, field, grab, 8, 0);
                assertEquals(new IndexRange(0, 4), field.getSelection(), platform + " on to the left");
                // and back
                dragTo(scene, field, grab, 8, 4);
                assertEquals(new IndexRange(3, 4), field.getSelection(), platform + " one character on its way back");
                dragTo(scene, field, grab, 8, 10);
                assertEquals(new IndexRange(4, 10), field.getSelection(), platform + " the end's again");
                assertTrue(isGrown(scene, "end") == platform.isAndroid() && !isGrown(scene, "start"), platform + " the end's handle again");
                dragTo(scene, field, grab, 8, 1);
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(field, 1).getX() - at(field, 8).getX(), 0));
                assertEquals(new IndexRange(1, 4), field.getSelection(), platform + " at the lift");
                assertFalse(isGrown(scene, "start") || isGrown(scene, "end"), platform + " after the lift");
            });
            assertFalse(menuItems().isEmpty(), platform + " the menu after the drag");
            hidePopups();

            // drags the start to the right, past the end at 8
            select(field, 4, 8);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "start").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                dragTo(scene, field, grab, 4, 8);
                assertEquals(new IndexRange(7, 8), field.getSelection(), platform + " one character on the end");
                dragTo(scene, field, grab, 4, 11);
                assertEquals(new IndexRange(8, 11), field.getSelection(), platform + " past the end");
                assertEquals(11, field.getCaretPosition(), platform.name());
                assertTrue(isGrown(scene, "end") == platform.isAndroid() && !isGrown(scene, "start"), platform + " now the end's handle");
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(field, 11).getX() - at(field, 4).getX(), 0));
                assertEquals(new IndexRange(8, 11), field.getSelection(), platform + " at the lift");
            });
            hidePopups();
            assertTrue(seen.stream().noneMatch(selection -> selection.getLength() == 0), platform + " never a caret: " + seen);
        }
    }

    // With "-mobile-handles-cross: false" a handle stops one character before the other handle, as in an EditText on
    // Android 16. The start handle stays the start handle, and the end handle stays the end handle.
    @FxTest
    public void handlesStopBeforeEachOtherWhenTheyMayNotCross() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> {
                var created = new TextField("Ada Lovelace");
                created.setStyle("-mobile-handles-cross: false;");
                return created;
            });
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(60, 20, 20, 20));
                return box;
            }));
            var seen = new ArrayList<IndexRange>();
            FxTestToolkit.runAndWait(() -> field.selectionProperty().addListener((obs, old, selection) -> seen.add(selection)));

            // drags the end to the left, past the start at 4
            select(field, 4, 8);
            seen.clear();
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                dragTo(scene, field, grab, 8, 6);
                assertEquals(new IndexRange(4, 6), field.getSelection(), platform + " toward the start");
                dragTo(scene, field, grab, 8, 4);
                assertEquals(new IndexRange(4, 5), field.getSelection(), platform + " one character on the start");
                dragTo(scene, field, grab, 8, 3);
                assertEquals(new IndexRange(4, 5), field.getSelection(), platform + " past the start");
                dragTo(scene, field, grab, 8, 0);
                assertEquals(new IndexRange(4, 5), field.getSelection(), platform + " on to the left");
                assertEquals(5, field.getCaretPosition(), platform + " the caret on the dragged end");
                assertTrue(isGrown(scene, "end") == platform.isAndroid() && !isGrown(scene, "start"), platform + " still the end's handle");
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(field, 0).getX() - at(field, 8).getX(), 0));
                assertEquals(new IndexRange(4, 5), field.getSelection(), platform + " at the lift");
            });
            hidePopups();
            assertTrue(seen.stream().allMatch(selection -> selection.getStart() == 4 && selection.getLength() > 0), platform + " the start stays: " + seen);

            // drags the start to the right, past the end at 8
            select(field, 4, 8);
            seen.clear();
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "start").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                dragTo(scene, field, grab, 4, 8);
                assertEquals(new IndexRange(7, 8), field.getSelection(), platform + " one character on the end");
                dragTo(scene, field, grab, 4, 11);
                assertEquals(new IndexRange(7, 8), field.getSelection(), platform + " past the end");
                assertEquals(7, field.getCaretPosition(), platform.name());
                assertTrue(isGrown(scene, "start") == platform.isAndroid() && !isGrown(scene, "end"), platform + " still the start's handle");
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(field, 11).getX() - at(field, 4).getX(), 0));
                assertEquals(new IndexRange(7, 8), field.getSelection(), platform + " at the lift");
            });
            hidePopups();
            assertTrue(seen.stream().allMatch(selection -> selection.getEnd() == 8 && selection.getLength() > 0), platform + " the end stays: " + seen);
        }
    }

    // If the finger on a handle slips above or below the field, the dragged end stays on the nearest line and follows
    // the finger horizontally, as in an EditText. It must not jump to the end of the text (seen on Android 13).
    @FxTest
    public void dragBesideTheLinesStaysOnTheNearestLine() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean area : new boolean[]{false, true}) {
                // The area has the same words as the field in the last line, which starts at this offset.
                int line = area ? 9 : 0;
                TextInputControl control = FxTestToolkit.runAndWait(() -> area ? new TextArea("One line\nAda Lovelace wrote")
                        : new TextField("Ada Lovelace wrote"));
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(control);
                    box.setPadding(new Insets(60, 20, 20, 20));
                    return box;
                }));
                long[] nanos = clock(control);
                for (double dy : area ? new double[]{100} : new double[]{100, -50}) {
                    String name = platform + (area ? " TextArea " : " TextField ") + dy;
                    select(control, line + 4, line + 8);
                    FxTestToolkit.runAndWait(() -> {
                        Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                        touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                        touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(control, line + 10).getX() - at(control, line + 8).getX(), dy));
                        assertEquals(new IndexRange(line + 4, line + 10), control.getSelection(), name + " the end under the finger's x");
                        touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(control, line + 2).getX() - at(control, line + 8).getX(), dy));
                        assertEquals(new IndexRange(line + 2, line + 4), control.getSelection(), name + " past the start");
                        touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(control, line + 2).getX() - at(control, line + 8).getX(), dy));
                    });
                    hidePopups();

                    // a drag after a long press moves the caret on iOS and extends the selection by words on Android
                    focus(control, 0);
                    startLongPress(scene, control, at(control, line + 6));
                    drag(control, at(control, line + 15).add(0, dy));
                    assertEquals(platform.isIos() ? new IndexRange(line + 15, line + 15) : new IndexRange(line + 4, line + 18),
                            FxTestToolkit.runAndWait(control::getSelection), name + " long press");
                    release(control, at(control, line + 15).add(0, dy));
                    hidePopups();
                    if (!platform.isAndroid()) {
                        continue;
                    }
                    FxTestToolkit.runAndWait(() -> control.positionCaret(line + 4));
                    FxTestToolkit.runAndWait(() -> {
                        touch(scene, MouseEvent.MOUSE_PRESSED, at(control, line + 4));
                        touch(scene, MouseEvent.MOUSE_RELEASED, at(control, line + 4));
                    });
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        Point2D grab = center(shownHandle(scene, "insertion").lookup(".knob"));
                        touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                        touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(control, line + 10).getX() - at(control, line + 4).getX(), dy));
                        assertEquals(new IndexRange(line + 10, line + 10), control.getSelection(), name + " the insertion handle");
                        touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(control, line + 10).getX() - at(control, line + 4).getX(), dy));
                    });
                    hidePopups();
                    nanos[0] += LATER_TAP_NANOS;
                }
            }
        }
    }

    // a finger above the first line of an area counts as if it were on the first line, as in the hit test of the text
    @FxTest
    public void dragAboveAnAreasFirstLineStaysOnIt() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var area = FxTestToolkit.runAndWait(() -> new TextArea("Ada Lovelace wrote\nseveral lines"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(area);
                box.setPadding(new Insets(60, 20, 20, 20));
                return box;
            }));
            select(area, 4, 8);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(area, 10).getX() - at(area, 8).getX(), -50));
                assertEquals(new IndexRange(4, 10), area.getSelection(), platform.name());
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(area, 10).getX() - at(area, 8).getX(), -50));
            });
            hidePopups();
        }
    }

    // if the last selected character is an emoji, the whole emoji stays selected instead of half of the surrogate pair
    @FxTest
    public void handlesKeepAWholeEmojiOnTheOtherEnd() throws Exception {
        for (boolean cross : new boolean[]{true, false}) {
            var field = FxTestToolkit.runAndWait(() -> {
                var created = new TextField("Hi 👋 ok");
                created.setStyle("-mobile-handles-cross: " + cross + ";");
                return created;
            });
            var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(60, 20, 20, 20));
                return box;
            }));
            for (String end : List.of("start", "end")) {
                boolean start = end.equals("start");
                select(field, 3, 5);
                FxTestToolkit.runAndWait(() -> {
                    Point2D grab = center(shownHandle(scene, end).lookup(".knob"));
                    touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                    dragTo(scene, field, grab, start ? 3 : 5, start ? 5 : 3);
                    assertEquals(new IndexRange(3, 5), field.getSelection(), "cross " + cross + " " + end + " onto the other end");
                    touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(field, start ? 5 : 3).getX() - at(field, start ? 3 : 5).getX(), 0));
                });
                hidePopups();
            }
        }
    }

    // drags a handle along the line from one character index to another
    private static void dragTo(Scene scene, TextInputControl control, Point2D grab, int from, int to) {
        touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(control, to).getX() - at(control, from).getX(), 0));
    }

    // whether the knob is larger than at rest, as for a dragged handle on Android
    private static boolean isGrown(Scene scene, String end) {
        FxTestToolkit.waitForIdle();
        return shownHandle(scene, end).lookup(".knob").getScaleX() > 1;
    }

    @FxTest
    public void handleTargetsAreTouchSized() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
            FxTestToolkit.runAndWait(() -> {
                field.requestFocus();
                field.selectRange(4, 8);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                for (String end : List.of("start", "end")) {
                    String name = platform + " " + end;
                    var handle = field.getScene().getRoot().lookup(".text-handle." + end);
                    var target = handle.lookup(".target").getBoundsInParent();
                    var knob = handle.lookup(".knob").getBoundsInParent();
                    assertEquals(knob.getCenterX(), target.getCenterX(), 0.5, name + " beside the knob");
                    if (platform.isAndroid()) {
                        // The touch target of an EditText on the S20 (Android 13) starts at the top of the knob, 11 dp
                        // above the middle, and ends 21 dp below the middle.
                        assertEquals(44, target.getWidth(), name);
                        assertEquals(33, target.getHeight(), name);
                        assertEquals(knob.getMinY(), target.getMinY(), 0.51, name + " from the knob's top");
                        assertEquals(knob.getCenterY() + 21.5, target.getMaxY(), 0.01, name + " to below the knob");
                        continue;
                    }
                    // The touch target of a UITextField on iOS 27 reaches from the middle of the knob 8.5 pt away from
                    // the text and 33.5 pt over the text.
                    var stem = handle.lookup(".stem").getBoundsInParent();
                    double sign = end.equals("start") ? 1 : -1;
                    assertEquals(61, target.getWidth(), name);
                    assertEquals(42, target.getHeight(), name);
                    assertEquals(knob.getCenterY() + sign * 12.5, target.getCenterY(), 0.01, name + " along the stem");
                    assertEquals(33.5 - knob.getHeight() / 2, end.equals("start") ? target.getMaxY() - stem.getMinY() : stem.getMaxY() - target.getMinY(),
                            0.01, name + " over the stem " + stem + " in " + target);
                    assertTrue(target.getMinY() <= knob.getMinY() + 0.01 && target.getMaxY() >= knob.getMaxY() - 0.01,
                            name + " over the knob " + knob + " in " + target);
                }
            });
        }
    }

    // The insertion handle of an EditText on the S20 (Android 13) is a teardrop of 20 x 24 dp. The touch target is 30
    // dp wide and reaches from the tip to 21 dp below the middle of the circle.
    @FxTest
    public void androidInsertionHandleIsSmaller() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        focus(field, 0);
        tap(field, at(field, 4));
        FxTestToolkit.runAndWait(() -> {
            var handle = field.getScene().getRoot().lookup(".text-handle.insertion");
            assertTrue(handle.isVisible());
            var knob = (Region) handle.lookup(".knob");
            assertEquals(20, knob.getWidth());
            assertEquals(20, knob.getHeight());
            // the drop is a rotated square, and one corner is the tip at the lower end of the caret
            var drop = knob.getBoundsInParent();
            double tip = drop.getMinY();
            double middle = drop.getCenterY();
            assertEquals(24.1, 10 + middle - tip, 0.1, "the circle and its tip");
            var target = handle.lookup(".target").getBoundsInParent();
            assertEquals(30, target.getWidth());
            assertEquals(33, target.getHeight());
            assertEquals(drop.getCenterX(), target.getCenterX(), 0.01);
            assertEquals(middle + 21, target.getMaxY(), 0.01);
            assertTrue(target.getMinY() >= tip, "not over the line, where a tap is the text's");
        });
    }

    // On the S20 the knob of a dragged selection handle grows from 22 to 32 dp, and the tip stays in place. The knob
    // of the insertion handle keeps its size, as on Android 16. On the S20 this knob grows from 20
    // to 30 dp as well.
    @FxTest
    public void androidKnobGrowsWhileDragged() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean motion : new boolean[]{false, true}) {
                String name = platform + (motion ? " with motion" : " with reduced motion");
                var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(field);
                    box.setPadding(new Insets(60, 20, 20, 20));
                    return box;
                }));
                var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
                FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(!motion));
                select(field, 4, 8);
                FxTestToolkit.runAndWait(() -> {
                    for (String end : List.of("start", "end")) {
                        var knob = shownHandle(scene, end).lookup(".knob");
                        var rest = knob.getBoundsInParent();
                        double point = end.equals("start") ? rest.getMaxX() : rest.getMinX();
                        Point2D grab = center(knob);
                        touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                        if (motion) {
                            assertTrue(knob.getBoundsInParent().getWidth() < 32, name + " " + end + " on its way");
                            FxTestToolkit.waitForIdle();
                        }
                        var grown = knob.getBoundsInParent();
                        if (platform.isIos()) {
                            assertEquals(rest, grown, name + " " + end + " UIKit's dot keeps its size");
                        } else {
                            assertEquals(32, grown.getWidth(), 0.01, name + " " + end);
                            assertEquals(32, grown.getHeight(), 0.01, name + " " + end);
                            assertEquals(point, end.equals("start") ? grown.getMaxX() : grown.getMinX(), 0.01, name + " " + end + " point on the end");
                            assertEquals(rest.getMinY(), grown.getMinY(), 0.01, name + " " + end + " under the line");
                        }
                        touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                        if (motion) {
                            FxTestToolkit.waitForIdle();
                        }
                        assertEquals(rest, knob.getBoundsInParent(), name + " " + end + " back after the lift");
                    }
                });
                hidePopups();
                if (!platform.isAndroid()) {
                    continue;
                }
                FxTestToolkit.runAndWait(() -> field.positionCaret(4));
                FxTestToolkit.runAndWait(() -> {
                    Point2D caret = at(field, 4);
                    touch(scene, MouseEvent.MOUSE_PRESSED, caret);
                    touch(scene, MouseEvent.MOUSE_RELEASED, caret);
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    FxTestToolkit.waitForIdle();
                    var knob = shownHandle(scene, "insertion").lookup(".knob");
                    var rest = knob.getBoundsInParent();
                    Point2D grab = center(knob);
                    touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                    FxTestToolkit.waitForIdle();
                    assertEquals(rest, knob.getBoundsInParent(), name + " insertion keeps its size");
                    touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(field, 8).getX() - at(field, 4).getX(), 0));
                    FxTestToolkit.waitForIdle();
                    assertEquals(8, field.getCaretPosition());
                    assertEquals(rest, knob.getBoundsInParent(), name + " insertion while it is dragged");
                    touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                    FxTestToolkit.waitForIdle();
                    assertEquals(rest, knob.getBoundsInParent(), name + " insertion back after the lift");
                });
                hidePopups();
            }
        }
    }

    // On iOS, glass sends a right press and a context menu request for a long press, also on a knob. With a root, the
    // knob is not a child of the field.
    @FxTest
    public void longPressOnAHandleOpensNoContextMenu() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(60, 20, 20, 20));
                return box;
            }));
            select(field, 4, 8);
            FxTestToolkit.runAndWait(() -> {
                var requests = new ArrayList<Event>();
                EventHandler<ContextMenuEvent> onRequest = requests::add;
                scene.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED, onRequest);
                var target = shownHandle(scene, "end").lookup(".target");
                Point2D grab = center(target);
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                Event.fireEvent(target, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, grab.getX(), grab.getY(),
                        grab.getX(), grab.getY(), false, new PickResult(target, grab.getX(), grab.getY())));
                scene.removeEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED, onRequest);
                assertTrue(requests.isEmpty(), platform + " the handle keeps the request");
                assertTrue(((MobileRoot) scene.getRoot()).getLayer(MobileRoot.Layer.MENU).getNodes().isEmpty(), platform.name());
                // the handle still follows the finger
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(30, 0));
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(200, 0));
                assertEquals(new IndexRange(4, 12), field.getSelection(), platform.name());
            });
            assertTrue(menuItems().isEmpty(), platform + " no menu under the held finger");
            FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_RELEASED, at(field, 12)));
            hidePopups();
        }
    }

    // For a short word, the touch targets of both handles overlap between the knobs. The scene picks the end handle
    // there, because it is the later node, but the nearer handle has to move.
    @FxTest
    public void nearerKnobTakesAPressOnBothTargets() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        // keeps the handle away from the left edge of the scene, where it would be cut off on iOS
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(16, new Label("above"), field);
            box.setPadding(new Insets(0, 0, 0, 40));
            return box;
        }));
        FxTestToolkit.runAndWait(field::requestFocus);
        FxTestToolkit.waitForEvents();
        int[] contested = new int[2];
        for (int dx = -36; dx <= 66; dx += 6) {
            for (int dy = -12; dy <= 60; dy += 6) {
                Point2D offset = new Point2D(dx, dy);
                FxTestToolkit.runAndWait(() -> {
                    field.selectRange(0, 3);
                    FxTestToolkit.runLayoutPulse(scene);
                    Node[] knobs ={scene.getRoot().lookup(".text-handle.start > .knob"), scene.getRoot().lookup(".text-handle.end > .knob")};
                    Node[] targets = {scene.getRoot().lookup(".text-handle.start > .target"), scene.getRoot().lookup(".text-handle.end > .target")};
                    Point2D finger = center(knobs[0]).add(offset);
                    boolean onStart = targets[0].localToScene(targets[0].getBoundsInLocal()).contains(finger);
                    boolean onEnd = targets[1].localToScene(targets[1].getBoundsInLocal()).contains(finger);
                    double toStart = center(knobs[0]).distance(finger);
                    double toEnd = center(knobs[1]).distance(finger);
                    if (!onStart && !onEnd || onStart && onEnd && Math.abs(toStart - toEnd) < 1) {
                        return;
                    }
                    boolean start = onStart && (!onEnd || toStart < toEnd);
                    // the selection after a drag to the right shows which handle moved
                    touch(scene, MouseEvent.MOUSE_PRESSED, finger);
                    touch(scene, MouseEvent.MOUSE_DRAGGED, finger.add(20, 0));
                    touch(scene, MouseEvent.MOUSE_DRAGGED, finger.add(40, 0));
                    var dragged = field.getSelection();
                    touch(scene, MouseEvent.MOUSE_RELEASED, finger.add(40, 0));
                    assertEquals(start ? "start" : "end", dragged.getStart() > 0 ? "start" : dragged.getEnd() > 3 ? "end" : "none",
                            offset + " from the start's knob, " + toStart + " from it and " + toEnd + " from the end's: " + dragged);
                    if (onStart && onEnd) {
                        contested[start ? 0 : 1]++;
                    }
                });
            }
        }
        assertTrue(contested[0] >= 8 && contested[1] >= 8, "on both targets: " + contested[0] + " nearer to the start, " + contested[1] + " to the end");
    }

    @FxTest
    public void handleDragScrollsTheField() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> {
            var control = new TextField("A rather long text that scrolls inside the field");
            control.setPrefWidth(160);
            control.setMaxWidth(160);
            return control;
        });
        showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(2, 8);
        });
        FxTestToolkit.waitForEvents();
        var handle = FxTestToolkit.runAndWait(() -> field.getScene().getRoot().lookup(".text-handle.end").lookup(".target"));
        Point2D grab = FxTestToolkit.runAndWait(() -> center(handle));
        Point2D past = FxTestToolkit.runAndWait(() -> field.localToScene(field.getWidth() + 20, field.getHeight() / 2));
        FxTestToolkit.runAndWait(() -> fire(handle, MouseEvent.MOUSE_PRESSED, grab));
        FxTestToolkit.runAndWait(() -> fire(handle, MouseEvent.MOUSE_DRAGGED, past));
        int first = FxTestToolkit.runAndWait(() -> field.getSelection().getEnd());
        // the text keeps scrolling while the finger rests past the edge
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> field.getSelection().getEnd() > first + 3));
        FxTestToolkit.runAndWait(() -> fire(handle, MouseEvent.MOUSE_RELEASED, past));
        int last = FxTestToolkit.runAndWait(() -> field.getSelection().getEnd());
        // long enough for a few scroll steps of 50 ms
        FxTestToolkit.waitFor(Duration.millis(200));
        assertEquals(last, FxTestToolkit.runAndWait(() -> field.getSelection().getEnd()), "stops with the lift");
    }

    @FxTest
    public void androidInsertionHandleAfterATap() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        long[] nanos = clock(field);
        focus(field, 0);
        tap(field, at(field, 4));
        var insertion = FxTestToolkit.runAndWait(() -> field.getScene().getRoot().lookup(".text-handle.insertion"));
        assertTrue(FxTestToolkit.runAndWait(insertion::isVisible), "after the tap");
        assertTrue(menuItems().isEmpty(), "without the menu");
        FxTestToolkit.runAndWait(() -> assertEquals(field.sceneToLocal(at(field, 4)).getX(), insertion.getLayoutX(), 1, "under the caret"));
        dragHandle(field, "insertion", at(field, 4), at(field, 12));
        assertEquals(new IndexRange(12, 12), FxTestToolkit.runAndWait(field::getSelection), "dragged to the end");
        nanos[0] += LATER_TAP_NANOS;
        // a tap on the handle itself shows the menu
        var target = FxTestToolkit.runAndWait(() -> insertion.lookup(".target"));
        Point2D on = FxTestToolkit.runAndWait(() -> center(target));
        FxTestToolkit.runAndWait(() -> {
            fire(target, MouseEvent.MOUSE_PRESSED, on);
            fire(target, MouseEvent.MOUSE_RELEASED, on);
        });
        assertEquals(List.of("Paste", "Select all"), menuItems());
        FxTestToolkit.runAndWait(() -> field.insertText(12, "!"));
        FxTestToolkit.waitForEvents();
        assertFalse(FxTestToolkit.runAndWait(insertion::isVisible), "hidden on typing");
        assertTrue(menuItems().isEmpty(), "the menu too");
    }

    // The handle stays for 4 s. The wait must not be a PauseTransition, because that causes a pulse in every frame.
    @FxTest
    public void androidInsertionHandleRequestsNoPulsesUntilItGoes() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        focus(field, 0);
        tap(field, at(field, 4));
        var insertion = FxTestToolkit.runAndWait(() -> field.getScene().getRoot().lookup(".text-handle.insertion"));
        Pulses.waitUntilNoPulses(scene);
        int pulses = Pulses.countPulses(scene, Duration.millis(300));
        assertTrue(FxTestToolkit.runAndWait(insertion::isVisible), "still shown");
        // allows for a step of the blinking caret
        assertTrue(pulses <= 2, pulses + " pulses while the handle stays");
        FxTestToolkit.waitFor(() -> !FxTestToolkit.runAndWait(insertion::isVisible));
    }

    // The first tap shows the handle below the caret. The touch target of the handle starts below the line, so the
    // second tap still goes to the text.
    @FxTest
    public void androidDoubleTapOnTheInsertionHandleSelectsTheWord() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        long[] nanos = clock(field);
        focus(field, 0);
        var insertion = FxTestToolkit.runAndWait(() -> field.getScene().getRoot().lookup(".text-handle.insertion"));
        var target = FxTestToolkit.runAndWait(() -> insertion.lookup(".target"));
        tap(field, at(field, 9));
        assertTrue(FxTestToolkit.runAndWait(insertion::isVisible), "after the first tap");
        // a tap on the line picks the text instead of the handle
        FxTestToolkit.runAndWait(() -> {
            Point2D line = at(field, 9);
            assertFalse(target.localToScene(target.getBoundsInLocal()).contains(line), "the line at " + line + " is the text's");
            touch(scene, MouseEvent.MOUSE_PRESSED, line);
            touch(scene, MouseEvent.MOUSE_RELEASED, line);
        });
        FxTestToolkit.waitForEvents();
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection));
        assertEquals(List.of("Cut", "Copy", "Paste", "Select all"), menuItems());
        hidePopups();

        // a later press on the handle still drags the caret
        nanos[0] += LATER_TAP_NANOS;
        FxTestToolkit.runAndWait(() -> field.positionCaret(4));
        tap(field, at(field, 4));
        nanos[0] += LATER_TAP_NANOS;
        dragHandle(field, "insertion", at(field, 4), at(field, 12));
        assertEquals(new IndexRange(12, 12), FxTestToolkit.runAndWait(field::getSelection), "dragged to the end");
    }

    @FxTest
    public void noInsertionHandleInATextThatCannotBeTyped() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        FxTestToolkit.runAndWait(() -> field.setEditable(false));
        showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
        focus(field, 0);
        tap(field, at(field, 4));
        var insertion = FxTestToolkit.runAndWait(() -> field.getScene().getRoot().lookup(".text-handle.insertion"));
        assertFalse(FxTestToolkit.runAndWait(insertion::isVisible), "e.g. a spinner's value");
        FxTestToolkit.runAndWait(() -> {
            field.setEditable(true);
            FxTestToolkit.runLayoutPulse(field.getScene());
        });
        assertTrue(FxTestToolkit.runAndWait(insertion::isVisible), "once it can be typed");
    }

    @FxTest
    public void handlesAndLongPressAreNoTap() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, field)));
            FxTestToolkit.runAndWait(() -> {
                field.requestFocus();
                field.selectRange(4, 8);
            });
            FxTestToolkit.waitForEvents();
            dragHandle(field, "end", at(field, 8), at(field, 12));
            var handle = FxTestToolkit.runAndWait(() -> field.getScene().getRoot().lookup(".text-handle.end").lookup(".target"));
            assertFalse(clickReachesScene(handle, FxTestToolkit.runAndWait(() -> center(handle))), platform + " handle drag");
            hidePopups();
            longPress(field, 2);
            release(field, at(field, 2));
            assertFalse(clickReachesScene(field, at(field, 2)), platform + " long press");
            hidePopups();
            tap(field, at(field, 6));
            assertTrue(clickReachesScene(field, at(field, 6)), platform + " tap");
            hidePopups();
        }
    }

    @FxTest
    public void iosTapOnTheCaretTogglesTheMenu() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        show(MobileOs.IOS, field);
        long[] nanos = clock(field);
        focus(field, 4);
        tap(field, at(field, 4));
        awaitMenu();
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems());
        nanos[0] += LATER_TAP_NANOS;
        tap(field, at(field, 4));
        assertTrue(menuItems().isEmpty(), "the second tap closes it");
        nanos[0] += LATER_TAP_NANOS;
        tap(field, at(field, 9));
        assertTrue(menuItems().isEmpty(), "a tap elsewhere moves the caret");
        assertEquals(12, FxTestToolkit.runAndWait(field::getCaretPosition), "to the end of the word");
    }

    @FxTest
    public void menuActionsGoThroughTheClipboard() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            String all = platform.isIos() ? "Select All" : "Select all";
            var from = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var to = FxTestToolkit.runAndWait(() -> new TextField());
            showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, from, to)));
            clock(from);
            long[] nanos = clock(to);
            focus(from, 0);
            tap(from, at(from, 6));
            tap(from, at(from, 6));
            tapItem("Copy");
            assertEquals("Lovelace", FxTestToolkit.runAndWait(() -> Clipboard.getSystemClipboard().getString()), platform.name());
            assertTrue(menuItems().isEmpty(), platform + " closed by the action");
            // the other field is empty, so the menu only has Paste
            focus(to, 0);
            longPress(to, 0);
            release(to, at(to, 0));
            assertEquals(List.of("Paste"), menuItems(), platform + " empty");
            tapItem("Paste");
            assertEquals("Lovelace", FxTestToolkit.runAndWait(() -> to.getText()), platform + " pasted");
            // Selects all and cuts. The menu opens with a tap on the caret. On iOS the caret has to be at the end of
            // the word, because a tap can't move it inside a word.
            nanos[0] += LATER_TAP_NANOS;
            int caret = platform.isIos() ? 8 : 3;
            FxTestToolkit.runAndWait(() -> to.positionCaret(caret));
            tap(to, at(to, caret));
            if (platform.isAndroid()) {
                var target = FxTestToolkit.runAndWait(() -> to.getScene().getRoot().lookup(".text-handle.insertion").lookup(".target"));
                Point2D on = FxTestToolkit.runAndWait(() -> center(target));
                FxTestToolkit.runAndWait(() -> {
                    fire(target, MouseEvent.MOUSE_PRESSED, on);
                    fire(target, MouseEvent.MOUSE_RELEASED, on);
                });
            }
            tapItem(all);
            assertEquals(new IndexRange(0, 8), FxTestToolkit.runAndWait(to::getSelection), platform + " all");
            assertEquals(List.of("Cut", "Copy", "Paste"), menuItems(), platform + " the menu again for the selection");
            FxTestToolkit.runAndWait(() -> putClipboard("other"));
            tapItem("Cut");
            assertEquals("", FxTestToolkit.runAndWait(() -> to.getText()), platform + " cut");
            assertEquals("Lovelace", FxTestToolkit.runAndWait(() -> Clipboard.getSystemClipboard().getString()), platform + " cut");
            hidePopups();
        }
    }

    @FxTest
    public void passwordOffersNeitherCutNorCopy() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var password = FxTestToolkit.runAndWait(() -> {
                var field = new PasswordField();
                field.setText("secret words");
                return field;
            });
            show(platform, password);
            clock(password);
            focus(password, 0);
            tap(password, at(password, 2));
            tap(password, at(password, 2));
            assertEquals(new IndexRange(0, 6), FxTestToolkit.runAndWait(password::getSelection), platform.name());
            assertEquals(platform.isIos() ? List.of("Paste") : List.of("Paste", "Select all"), menuItems(), platform.name());
            hidePopups();
        }
    }

    @FxTest
    public void pasteOnlyWithTextOnTheClipboard() throws Exception {
        FxTestToolkit.runAndWait(() -> Clipboard.getSystemClipboard().clear());
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        show(MobileOs.ANDROID, field);
        focus(field, 4);
        longPress(field, 0);
        release(field, at(field, 0));
        assertEquals(List.of("Cut", "Copy", "Select all"), menuItems());
        hidePopups();
        // iOS always shows Paste, because a check of the clipboard would ask the user to allow the paste
        show(MobileOs.IOS, field);
        focus(field, 4);
        tap(field, at(field, 4));
        awaitMenu();
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems());
    }

    @FxTest
    public void menuGoesOnTypingFocusLossAndBack() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var other = FxTestToolkit.runAndWait(() -> new TextField("other"));
        var scene = show(MobileOs.IOS, field, other);
        long[] nanos = clock(field);
        focus(field, 0);
        tap(field, at(field, 6));
        tap(field, at(field, 6));
        assertFalse(menuItems().isEmpty());
        FxTestToolkit.runAndWait(() -> field.replaceSelection("Byron"));
        FxTestToolkit.waitForEvents();
        assertTrue(menuItems().isEmpty(), "typing");
        nanos[0] += LATER_TAP_NANOS;
        tap(field, at(field, 6));
        tap(field, at(field, 6));
        assertFalse(menuItems().isEmpty());
        FxTestToolkit.runAndWait(other::requestFocus);
        FxTestToolkit.waitForEvents();
        assertTrue(menuItems().isEmpty(), "focus loss");
        focus(field, 0);
        nanos[0] += LATER_TAP_NANOS;
        tap(field, at(field, 6));
        tap(field, at(field, 6));
        assertFalse(menuItems().isEmpty());
        assertTrue(FxTestToolkit.runAndWait(() -> MobileTheme.hidePopup(scene.getWindow())), "back");
        assertTrue(menuItems().isEmpty(), "back");
        assertEquals(new IndexRange(4, 9), FxTestToolkit.runAndWait(field::getSelection), "back keeps the selection");
    }

    @FxTest
    public void textAreaSelectsAndDragsAcrossLines() throws Exception {
        var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
        showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, area)));
        focus(area, 0);
        longPress(area, 2);
        assertEquals(new IndexRange(0, 7), FxTestToolkit.runAndWait(area::getSelection));
        release(area, at(area, 2));
        assertEquals(List.of("Cut", "Copy", "Paste", "Select all"), menuItems());
        // "of text" on the second line starts at 14. The drag ends at the t instead of the space before it, because
        // with Roboto JavaFX mistakes the left edge of that space for the right half.
        dragHandle(area, "end", at(area, 7), at(area, 17));
        assertEquals(new IndexRange(0, 17), FxTestToolkit.runAndWait(area::getSelection));
    }

    // the hit test of TextAreaSkin uses the coordinates of the content, which moves when the area scrolls
    @FxTest
    public void scrolledTextAreaHitsTheLineUnderTheFinger() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            String text = lines(40);
            int alpha = text.indexOf("line 13 ") + 8;
            int beta = alpha + 6;
            var area = FxTestToolkit.runAndWait(() -> {
                var created = new TextArea(text);
                created.setPrefHeight(200);
                return created;
            });
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(area)));
            focus(area, text.indexOf("line 15 "));
            assertTrue(FxTestToolkit.runAndWait(area::getScrollTop) > 0, platform + " scrolled");

            if (platform.isIos()) {
                tap(area, at(area, beta).add(2, 0));
                assertEquals(new IndexRange(beta, beta), FxTestToolkit.runAndWait(area::getSelection), platform + " tap");
            } else {
                longPress(area, alpha + 2);
                assertEquals(new IndexRange(alpha, alpha + 5), FxTestToolkit.runAndWait(area::getSelection), platform + " long press");
                release(area, at(area, alpha + 2));
            }
            hidePopups();

            select(area, alpha, alpha + 5);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                dragTo(scene, area, grab, alpha + 5, beta + 4);
                assertEquals(new IndexRange(alpha, beta + 4), area.getSelection(), platform + " handle");
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(at(area, beta + 4).getX() - at(area, alpha + 5).getX(), 0));
            });
            hidePopups();
        }
    }

    // after selecting everything, the area scrolls to the caret at the end, but the menu for the selection stays open
    @FxTest
    public void selectAllThatScrollsKeepsTheMenu() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            String text = lines(40);
            var area = FxTestToolkit.runAndWait(() -> {
                var created = new TextArea(text);
                created.setPrefHeight(200);
                return created;
            });
            show(platform, area);
            focus(area, 0);
            if (platform.isIos()) {
                tap(area, at(area, 0));
                tapItem("Select All");
            } else {
                longPress(area, 2);
                release(area, at(area, 2));
                tapItem("Select all");
            }
            assertEquals(new IndexRange(0, text.length()), FxTestToolkit.runAndWait(area::getSelection), platform + " all");
            assertTrue(FxTestToolkit.runAndWait(area::getScrollTop) > 0, platform + " scrolled to the end");
            assertEquals(List.of("Cut", "Copy", "Paste"), menuItems(), platform + " the menu for the selection");
            hidePopups();
        }
    }

    // as in a UITextView, the handles move with the text, also when the text is pulled past the top
    @FxTest
    public void handlesFollowTheTextPastTheTop() throws Exception {
        var area = FxTestToolkit.runAndWait(() -> {
            var created = new TextArea(lines(40));
            created.setPrefHeight(200);
            return created;
        });
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(area)));
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
        long[] nanos = clock(area);
        FxTestToolkit.runAndWait(() -> ((FingerScroller) area.lookup(".scroll-pane").getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0]);
        select(area, 7, 12);
        Point2D finger = at(area, area.getText().indexOf("line 5"));
        FxTestToolkit.runAndWait(() -> {
            var knob = shownHandle(scene, "end").lookup(".knob");
            double handle = center(knob).getY();
            double word = at(area, 12).getY();
            var content = area.lookup(".content");
            fire(content, MouseEvent.MOUSE_PRESSED, finger);
            for (double dy = 10; dy <= 60; dy += 10) {
                nanos[0] += 8_000_000;
                fire(content, MouseEvent.MOUSE_DRAGGED, finger.add(0, dy));
            }
            assertEquals(new IndexRange(7, 12), area.getSelection(), "the finger scrolls");
            double moved = at(area, 12).getY() - word;
            assertTrue(moved > 10, "past the top by " + moved);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(moved, center(knob).getY() - handle, 0.5, "the end's handle with the text");
            fire(content, MouseEvent.MOUSE_RELEASED, finger.add(0, 60));
        });
        hidePopups();
    }

    // if the text ends with a line break, the caret can be on the empty last line
    @FxTest
    public void caretOnAnEmptyLastLine() throws Exception {
        String text = "Ada Lovelace wrote\nd\n";
        var android = FxTestToolkit.runAndWait(() -> new TextArea(text));
        showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> new VBox(16, android)));
        focus(android, 0);
        double lineHeight = at(android, 19).getY() - at(android, 0).getY();
        tap(android, at(android, 0).add(4, 2 * lineHeight));
        assertEquals(text.length(), FxTestToolkit.runAndWait(android::getCaretPosition), "Android tap on the empty line");
        var handle = FxTestToolkit.runAndWait(() -> android.getScene().getRoot().lookup(".text-handle.insertion"));
        assertTrue(FxTestToolkit.runAndWait(() -> handle.isVisible() && handle.localToScene(0, 0).getY() > at(android, 19).getY()),
                "Android insertion handle under the empty line");
        hidePopups();

        var ios = FxTestToolkit.runAndWait(() -> new TextArea(text));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new VBox(ios)));
        focus(ios, 0);
        startLongPress(scene, ios, at(ios, 15));
        drag(ios, at(ios, 1).add(0, 3 * lineHeight));
        release(ios, at(ios, 1).add(0, 3 * lineHeight));
        assertEquals(text.length(), FxTestToolkit.runAndWait(ios::getCaretPosition), "iOS held caret dragged below the text");
        hidePopups();
    }

    // numbered lines, starting with "line 0 alpha beta"
    private static String lines(int count) {
        var text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(i == 0 ? "" : "\n").append("line ").append(i).append(" alpha beta");
        }
        return text.toString();
    }

    // ComboBox and Spinner keep the focus, but the editor inside behaves like any other text field
    @FxTest
    public void editorsOfComboBoxAndSpinner() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean spinner : new boolean[]{false, true}) {
                String name = platform + (spinner ? " Spinner" : " ComboBox");
                Control owner = FxTestToolkit.runAndWait(() -> spinner ? editableSpinner() : editableComboBox());
                TextField editor = FxTestToolkit.runAndWait(() -> owner instanceof Spinner<?> stepper ? stepper.getEditor()
                        : ((ComboBox<?>) owner).getEditor());
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, new TextField("other"), owner)));
                clock(editor);
                tap(editor, at(editor, 9));
                assertSame(owner, FxTestToolkit.runAndWait(scene::getFocusOwner), name + " has the focus");
                // in UIKit the caret goes to the end of the word
                int caret = platform.isIos() ? 12 : 9;
                assertEquals(new IndexRange(caret, caret), FxTestToolkit.runAndWait(editor::getSelection), name + " caret");
                tap(editor, at(editor, 9));
                assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(editor::getSelection), name + " double tap");
                assertEquals(platform.isIos() ? List.of("Cut", "Copy", "Paste") : List.of("Cut", "Copy", "Paste", "Select all"),
                        menuItems(), name);
                dragHandle(editor, "start", at(editor, 4), at(editor, 0));
                assertEquals(new IndexRange(0, 12), FxTestToolkit.runAndWait(editor::getSelection), name + " start handle");
                dragHandle(editor, "end", at(editor, 12), at(editor, 3));
                assertEquals(new IndexRange(0, 3), FxTestToolkit.runAndWait(editor::getSelection), name + " end handle");
                tapItem("Cut");
                assertEquals(" Lovelace", FxTestToolkit.runAndWait(() -> editor.getText()), name + " cut");
                longPress(editor, 8);
                release(editor, at(editor, 8));
                assertEquals(platform.isIos() ? new IndexRange(8, 8) : new IndexRange(1, 9),
                        FxTestToolkit.runAndWait(editor::getSelection), name + " long press");
                // iOS has no menu here, because the long press moved the caret
                assertEquals(platform.isIos(), menuItems().isEmpty(), name + " the menu on the lift");
                if (owner instanceof ComboBox<?> combo) {
                    assertFalse(FxTestToolkit.runAndWait(combo::isShowing), name + " keeps its list closed");
                }
                hidePopups();
            }
        }
    }

    // The content of TextAreaSkin consumes the release, so the release never reaches the area. The area still has to
    // detect the tap. Otherwise, a second tap does not count as a double tap, and the long press fires about 0.45 s
    // after the finger lifted (seen on the iPhone).
    @FxTest
    public void tapPickedByTheSceneEndsThePress() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("TextField", "TextArea", "ComboBox", "Spinner")) {
                String name = platform + " " + kind;
                Control owner = FxTestToolkit.runAndWait(() -> switch (kind) {
                    case "TextArea" -> new TextArea("Ada Lovelace\nof text");
                    case "ComboBox" -> editableComboBox();
                    case "Spinner" -> editableSpinner();
                    default -> new TextField("Ada Lovelace");
                });
                TextInputControl editor = FxTestToolkit.runAndWait(() -> switch (owner) {
                    case ComboBox<?> combo -> combo.getEditor();
                    case Spinner<?> spinner -> spinner.getEditor();
                    default -> (TextInputControl) owner;
                });
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, new TextField("other"), owner)));
                long[] nanos = clock(editor);
                Point2D point = at(editor, 9);
                Runnable tap = () -> {
                    FxTestToolkit.runAndWait(() -> {
                        touch(scene, MouseEvent.MOUSE_PRESSED, point);
                        touch(scene, MouseEvent.MOUSE_RELEASED, point);
                    });
                    FxTestToolkit.waitForEvents();
                };
                tap.run();
                assertSame(owner, FxTestToolkit.runAndWait(scene::getFocusOwner), name + " has the focus");
                // in UIKit the caret goes to the end of the word
                int caret = platform.isIos() ? 12 : 9;
                assertEquals(new IndexRange(caret, caret), FxTestToolkit.runAndWait(editor::getSelection), name + " caret");
                // wait until the long press and the multi-click time of the scene are over
                Duration multiClick = FxTestToolkit.runAndWait(() -> Duration.millis(Toolkit.getToolkit().getMultiClickTime()));
                FxTestToolkit.waitFor(multiClick.greaterThan(Gestures.LONG_PRESS) ? multiClick : Gestures.LONG_PRESS);
                FxTestToolkit.waitForEvents();
                nanos[0] += LATER_TAP_NANOS;
                assertEquals(new IndexRange(caret, caret), FxTestToolkit.runAndWait(editor::getSelection), name + " no long press after the lift");
                assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), name + " nor its lens");
                tap.run();
                tap.run();
                assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(editor::getSelection), name + " double tap");
                assertEquals(platform.isIos() ? List.of("Cut", "Copy", "Paste") : List.of("Cut", "Copy", "Paste", "Select all"),
                        menuItems(), name);
                FxTestToolkit.waitFor(Gestures.LONG_PRESS);
                FxTestToolkit.waitForEvents();
                assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(editor::getSelection), name + " kept after the lift");
                hidePopups();
            }
        }
    }

    // The stock behavior already focuses a field on the press. Scrolling a page by dragging on a field would then open
    // the keyboard.
    @FxTest
    public void fingerFocusesWithATapNotADrag() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String kind : List.of("TextField", "ComboBox", "Spinner", "DatePicker")) {
                String name = platform + " " + kind;
                Control owner = FxTestToolkit.runAndWait(() -> switch (kind) {
                    case "ComboBox" -> editableComboBox();
                    case "Spinner" -> editableSpinner();
                    case "DatePicker" -> new DatePicker(LocalDate.of(2026, 10, 12));
                    default -> new TextField("Ada Lovelace");
                });
                TextField editor = FxTestToolkit.runAndWait(() -> switch (owner) {
                    case ComboBox<?> combo -> combo.getEditor();
                    case Spinner<?> spinner -> spinner.getEditor();
                    case DatePicker picker -> picker.getEditor();
                    default -> (TextField) owner;
                });
                var other = FxTestToolkit.runAndWait(() -> new TextField("other"));
                var scene = show(platform, other, owner);
                FxTestToolkit.runAndWait(other::requestFocus);
                Point2D point = at(editor, 3);
                FxTestToolkit.runAndWait(() -> {
                    fire(editor, MouseEvent.MOUSE_PRESSED, point);
                    assertSame(other, scene.getFocusOwner(), name + " at the press");
                    fire(editor, MouseEvent.MOUSE_DRAGGED, point.add(0, 30));
                    fire(editor, MouseEvent.MOUSE_RELEASED, point.add(0, 30));
                    assertSame(other, scene.getFocusOwner(), name + " after the drag");
                    assertEquals(0, editor.getSelection().getLength(), name + " the drag selects nothing");
                });
                tap(editor, point);
                assertSame(owner, FxTestToolkit.runAndWait(scene::getFocusOwner), name + " a tap focuses");
                // The tap is on the space before a word, so in UIKit the caret goes to the start of the word. The
                // medium date on iOS ("Oct 12, 2026") also has a space there. The short date on Android has none.
                int caret = platform.isIos() ? 4 : 3;
                assertEquals(new IndexRange(caret, caret), FxTestToolkit.runAndWait(editor::getSelection), name + " and puts the caret");
                // a long press also focuses the field
                FxTestToolkit.runAndWait(other::requestFocus);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> fire(editor, MouseEvent.MOUSE_PRESSED, point));
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> scene.getFocusOwner() == owner));
                assertEquals(platform.isAndroid(), FxTestToolkit.runAndWait(() -> editor.getSelection().getLength() > 0),
                        name + " Android's long press selects the word");
                release(editor, point);
                hidePopups();
            }
        }
    }

    // An area must not get the focus on the press either. Otherwise, a drag opens the keyboard, which can cover the
    // end of the area (seen on the Android 16 phone).
    @FxTest
    public void fingerFocusesAnAreaWithATapNotADrag() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            String text = lines(40);
            var area = FxTestToolkit.runAndWait(() -> {
                var created = new TextArea(text);
                created.setPrefHeight(200);
                return created;
            });
            var other = FxTestToolkit.runAndWait(() -> new TextField("other"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(16, other, area)));
            long[] nanos = clock(area);
            FxTestToolkit.runAndWait(() -> ((FingerScroller) area.lookup(".scroll-pane").getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0]);
            FxTestToolkit.runAndWait(other::requestFocus);
            // on the content of the area, but beside the text of the line
            Point2D finger = at(area, text.indexOf("\n", text.indexOf("line 3 "))).add(40, 0);
            Runnable scroll = () -> FxTestToolkit.runAndWait(() -> {
                var before = scene.getFocusOwner();
                touch(scene, MouseEvent.MOUSE_PRESSED, finger);
                assertSame(before, scene.getFocusOwner(), platform + " at the press");
                for (double dy = 10; dy <= 60; dy += 10) {
                    nanos[0] += 8_000_000;
                    touch(scene, MouseEvent.MOUSE_DRAGGED, finger.subtract(0, dy));
                }
                touch(scene, MouseEvent.MOUSE_RELEASED, finger.subtract(0, 60));
            });
            scroll.run();
            FxTestToolkit.waitForEvents();
            assertSame(other, FxTestToolkit.runAndWait(scene::getFocusOwner), platform + " after the drag");
            assertEquals(0, FxTestToolkit.runAndWait(() -> area.getSelection().getLength()), platform + " the drag selects nothing");
            assertTrue(FxTestToolkit.runAndWait(area::getScrollTop) > 0, platform + " the drag scrolls the area");

            nanos[0] += LATER_TAP_NANOS;
            int beta = text.indexOf("beta", text.indexOf("line 5 "));
            FxTestToolkit.runAndWait(() -> {
                Point2D on = at(area, beta - 1);
                touch(scene, MouseEvent.MOUSE_PRESSED, on);
                touch(scene, MouseEvent.MOUSE_RELEASED, on);
            });
            FxTestToolkit.waitForEvents();
            assertSame(area, FxTestToolkit.runAndWait(scene::getFocusOwner), platform + " a tap focuses the area itself");
            // the tap is on the space before the word, so in UIKit the caret goes to the start of the word
            int caret = platform.isIos() ? beta : beta - 1;
            assertEquals(new IndexRange(caret, caret), FxTestToolkit.runAndWait(area::getSelection), platform + " and puts the caret");

            FxTestToolkit.runAndWait(other::requestFocus);
            FxTestToolkit.waitForEvents();
            nanos[0] += LATER_TAP_NANOS;
            Point2D held = at(area, beta + 2);
            FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, held));
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> scene.getFocusOwner() == area));
            assertEquals(platform.isAndroid() ? new IndexRange(beta, beta + 4) : new IndexRange(beta + 2, beta + 2),
                    FxTestToolkit.runAndWait(area::getSelection), platform + " a long press focuses, Android's selects the word");
            if (platform.isIos()) {
                assertNull(FxTestToolkit.runAndWait(TextTouchTest::textMenu), platform + " no menu");
            }
            FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_RELEASED, held));
            hidePopups();

            select(area, beta, beta + 4);
            nanos[0] += LATER_TAP_NANOS;
            double top = FxTestToolkit.runAndWait(area::getScrollTop);
            scroll.run();
            FxTestToolkit.waitForEvents();
            assertEquals(new IndexRange(beta, beta + 4), FxTestToolkit.runAndWait(area::getSelection), platform + " a focused area keeps its selection");
            assertTrue(FxTestToolkit.runAndWait(area::getScrollTop) > top, platform + " and scrolls");
            hidePopups();
        }
    }

    // A knob hangs out of the field, so a node after the field could cover the knob and take the press (seen on
    // Android 13). With a root, the handles are above the whole app.
    @FxTest
    public void handlesTakeAPressOverALaterSibling() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var neighbor = FxTestToolkit.runAndWait(() -> {
                var region = new Region();
                region.setMinHeight(80);
                return region;
            });
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(field, neighbor)));
            select(field, 4, 8);
            FxTestToolkit.runAndWait(() -> {
                var knob = Nodes.getSceneBounds(shownHandle(scene, "end").lookup(".knob"));
                var box = Nodes.getSceneBounds(field);
                // a point below the field that is on the knob or on the touch target
                Point2D grab = new Point2D(knob.getCenterX(), Math.max(knob.getCenterY(), box.getMaxY() + 2));
                assertTrue(Nodes.getSceneBounds(shownHandle(scene, "end").lookup(".target")).contains(grab), platform + " target below the field at " + grab);
                assertTrue(Nodes.getSceneBounds(neighbor).contains(grab), platform + " over the neighbor at " + grab);
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(30, 0));
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(200, 0));
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(200, 0));
                assertEquals(new IndexRange(4, 12), field.getSelection(), platform + " the end went with the finger");
                assertSame(field, scene.getFocusOwner(), platform.name());
            });
            hidePopups();
        }
    }

    // The handles must not be children of the field. Otherwise, the field also gets picked between the two touch
    // targets, and a tap beside a knob below the field moves the caret (seen on Android 13).
    @FxTest
    public void pressBesideAHandleOutsideTheFieldKeepsTheSelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            // there is only the page below the field
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(field)));
            select(field, 4, 12);
            FxTestToolkit.runAndWait(() -> {
                var start = Nodes.getSceneBounds(shownHandle(scene, "start").lookup(".target"));
                var end = Nodes.getSceneBounds(shownHandle(scene, "end").lookup(".target"));
                double y = Nodes.getSceneBounds(field).getMaxY() + 2;
                assertTrue(y < Math.max(start.getMaxY(), end.getMaxY()), platform + " a target reaches below the field");
                // a point below the field and between the outer sides of the touch targets, but on neither of them
                Point2D beside = null;
                for (double x = Math.min(start.getMinX(), end.getMinX()) + 1; x < Math.max(start.getMaxX(), end.getMaxX()) && beside == null; x += 2) {
                    if (!start.contains(x, y) && !end.contains(x, y)) {
                        beside = new Point2D(x, y);
                    }
                }
                assertNotNull(beside, platform + " room beside the targets " + start + " and " + end);
                touch(scene, MouseEvent.MOUSE_PRESSED, beside);
                touch(scene, MouseEvent.MOUSE_RELEASED, beside);
            });
            FxTestToolkit.waitForEvents();
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " selection kept");
            assertSame(field, FxTestToolkit.runAndWait(scene::getFocusOwner), platform.name());
            hidePopups();
        }
    }

    // A drag that starts on a label beside a text scrolls the page and keeps the selection, the focus, and the
    // keyboard. This matches an EditText and a selectable TextView in a ScrollView on the S20 (Android 13), as well as
    // UIKit and SwiftUI on the iPhone (iOS 27). A tap on the label takes the focus away from the text.
    @FxTest
    public void dragFromALabelKeepsTheSelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean editable : new boolean[]{true, false}) {
                String name = platform + (editable ? " a field" : " a read-only text");
                TextInputControl text = FxTestToolkit.runAndWait(() -> {
                    var created = editable ? new TextField("Ada Lovelace") : new TextArea("Ada Lovelace");
                    created.setEditable(editable);
                    // with more rows, the label would be below the scene of 400 px on iOS
                    if (created instanceof TextArea area) {
                        area.setPrefRowCount(2);
                    }
                    return created;
                });
                var label = FxTestToolkit.runAndWait(() -> new Label("Label"));
                var scroll = FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(40, text, label);
                    box.setPadding(new Insets(100, 20, 20, 20));
                    box.setMinHeight(1200);
                    var pane = new ScrollPane(box);
                    // same as in the native captures, which used the keyboardDismissMode none in UIKit
                    InputTraits.setKeyboardDismissMode(pane, KeyboardDismissMode.NONE);
                    pane.setFitToWidth(true);
                    return pane;
                });
                var scene = showInRoot(platform, scroll);
                select(text, 4, 12);
                FxTestToolkit.runAndWait(() -> {
                    Point2D from = center(label);
                    touch(scene, MouseEvent.MOUSE_PRESSED, from);
                    for (int dy = 10; dy <= 100; dy += 10) {
                        touch(scene, MouseEvent.MOUSE_DRAGGED, from.add(0, -dy));
                    }
                    touch(scene, MouseEvent.MOUSE_RELEASED, from.add(0, -100));
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertTrue(Scrolling.getVerticalOffset(scroll) > 50, name + " the page scrolled to " + Scrolling.getVerticalOffset(scroll));
                    assertSame(text, scene.getFocusOwner(), name + " keeps the focus");
                    assertEquals(new IndexRange(4, 12), text.getSelection(), name + " keeps the selection");
                    // Stop the fling and scroll back. A press during a fling only stops it, and the label may be out
                    // of view.
                    ((FingerScroller) scroll.getProperties().get(Scrolling.class)).stop();
                    scroll.setVvalue(0);
                    scroll.layout();
                    Point2D at = center(label);
                    touch(scene, MouseEvent.MOUSE_PRESSED, at);
                    touch(scene, MouseEvent.MOUSE_RELEASED, at);
                    assertSame(scroll, scene.getFocusOwner(), name + " a tap takes it");
                });
                hidePopups();
            }
        }
    }

    // A drag that starts inside a field, but beside the text, also scrolls the page and keeps the selection (UIKit on
    // the iPhone, iOS 27). The menu comes back once the page rests. A tap at the same place ends the selection. This
    // only works with touch input, because the behavior for the desktop already sets the caret on the press.
    @FxTest
    public void dragFromBesideTheTextKeepsTheSelection() throws Exception {
        assumeTrue(FxTestToolkit.isTouch(), "the desktop's behavior puts the caret at the press");
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scroll = FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(100, 20, 20, 20));
                box.setMinHeight(1200);
                var pane = new ScrollPane(box);
                // same as in the native captures, which used the keyboardDismissMode none in UIKit
                InputTraits.setKeyboardDismissMode(pane, KeyboardDismissMode.NONE);
                pane.setFitToWidth(true);
                return pane;
            });
            var scene = showInRoot(platform, scroll);
            select(field, 4, 12);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            });
            awaitMenu();
            Point2D beside = FxTestToolkit.runAndWait(() -> field.localToScene(field.getWidth() - 20, field.getHeight() / 2));
            FxTestToolkit.runAndWait(() -> {
                touch(scene, MouseEvent.MOUSE_PRESSED, beside);
                for (int dy = 10; dy <= 100; dy += 10) {
                    touch(scene, MouseEvent.MOUSE_DRAGGED, beside.add(0, -dy));
                }
                touch(scene, MouseEvent.MOUSE_RELEASED, beside.add(0, -100));
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(Scrolling.getVerticalOffset(scroll) > 50, platform + " the page scrolled to " + Scrolling.getVerticalOffset(scroll));
                assertSame(field, scene.getFocusOwner(), platform + " keeps the focus");
                assertEquals(new IndexRange(4, 12), field.getSelection(), platform + " keeps the selection");
                // The fling may have moved the field off the screen, and iOS only shows the menu once the field is
                // back.
                ((FingerScroller) scroll.getProperties().get(Scrolling.class)).stop();
                scroll.setVvalue(0);
                scroll.layout();
            });
            awaitMenu();
            tap(field, FxTestToolkit.runAndWait(() -> field.localToScene(field.getWidth() - 20, field.getHeight() / 2)));
            assertEquals(0, FxTestToolkit.runAndWait(() -> field.getSelection().getLength()), platform + " a tap ends it");
            hidePopups();
        }
    }

    @FxTest
    public void handlesLeaveTheLayerWithTheFocus() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var other = FxTestToolkit.runAndWait(() -> new Button("other"));
            var page = FxTestToolkit.runAndWait(() -> new VBox(16, field, other));
            var scene = showInRoot(platform, page);
            var layer = FxTestToolkit.runAndWait(() -> ((MobileRoot) scene.getRoot()).getLayer(MobileRoot.Layer.TEXT_HANDLE));
            // moves the focus away from the field, because the scene focuses the first control when it shows
            FxTestToolkit.runAndWait(other::requestFocus);
            FxTestToolkit.waitForEvents();
            assertTrue(FxTestToolkit.runAndWait(() -> layer.getNodes().stream().noneMatch(Node::isVisible)), platform + " empty without a focused text");
            assertNull(FxTestToolkit.runAndWait(() -> field.lookup(".text-handle")), platform + " none below the field");

            select(field, 4, 12);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(3, layer.getNodes().size(), platform + " start, end and insertion");
                assertNull(field.lookup(".text-handle"), platform + " not below the field");
                for (Node handle : layer.getNodes()) {
                    assertEquals(!handle.getStyleClass().contains("insertion"), handle.isVisible(), platform + " " + handle.getStyleClass());
                    assertTrue(handle.getBoundsInParent().getWidth() < 100, platform + " not stretched over the layer");
                }
                // the handles don't change the bounds of the field
                assertTrue(Nodes.getSceneBounds(field).getHeight() <= field.getHeight() + 0.5, platform + " " + Nodes.getSceneBounds(field));
                var knob = layer.lookup(".text-handle.start > .knob");
                assertEquals(Math.rint(knob.getParent().getLayoutX()), knob.getParent().getLayoutX(), 1e-9, platform + " on a pixel");
            });

            FxTestToolkit.runAndWait(other::requestFocus);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(layer.getNodes().stream().noneMatch(Node::isVisible), platform + " gone with the focus");
                assertFalse(layer.lookup(".text-handle.start").isVisible(), platform.name());
            });

            // the focused field is removed, e.g., because the page was popped
            select(field, 4, 12);
            assertEquals(3, FxTestToolkit.runAndWait(() -> layer.getNodes().size()), platform.name());
            FxTestToolkit.runAndWait(() -> page.getChildren().remove(field));
            FxTestToolkit.waitForEvents();
            assertTrue(FxTestToolkit.runAndWait(() -> layer.getNodes().stream().noneMatch(Node::isVisible)), platform + " gone with the field");
            hidePopups();
        }
    }

    @FxTest
    public void handlesFollowAScrolledPage() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scroll = FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(120, 20, 20, 20));
                box.setMinHeight(1200);
                var pane = new ScrollPane(box);
                pane.setFitToWidth(true);
                return pane;
            });
            var scene = showInRoot(platform, scroll);
            select(field, 4, 12);
            var before = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(shownHandle(scene, "end").lookup(".knob")));
            double fieldBefore = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(field).getMinY());
            FxTestToolkit.runAndWait(() -> scroll.setVvalue(60 / (1200 - scroll.getViewportBounds().getHeight())));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                double moved = Nodes.getSceneBounds(field).getMinY() - fieldBefore;
                assertEquals(-60, moved, 1, platform + " the page scrolled");
                var knob = Nodes.getSceneBounds(shownHandle(scene, "end").lookup(".knob"));
                assertEquals(before.getMinY() + moved, knob.getMinY(), 1, platform + " the knob went with its line");
                assertEquals(before.getMinX(), knob.getMinX(), 1e-9, platform.name());
            });
            hidePopups();
        }
    }

    // A knob below the line stays visible when the line itself has just left the viewport at the top. On Android the
    // whole knob shows, because native handles are windows. On iOS it is cut off at the edge of the scroll view. The
    // handles disappear together with the field.
    @FxTest
    public void handlesHideWithTheFieldOutOfTheViewport() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scroll = FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(120, 20, 20, 20));
                box.setMinHeight(1200);
                var pane = new ScrollPane(box);
                pane.setFitToWidth(true);
                return pane;
            });
            // the page is below a bar, so a knob can overlap the bar
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var bar = new Region();
                bar.setMinHeight(60);
                var page = new VBox(bar, scroll);
                VBox.setVgrow(scroll, Priority.ALWAYS);
                return page;
            }));
            select(field, 4, 12);
            var layer = FxTestToolkit.runAndWait(() -> ((MobileRoot) scene.getRoot()).getLayer(MobileRoot.Layer.TEXT_HANDLE));
            var end = FxTestToolkit.runAndWait(() -> layer.lookup(".text-handle.end"));
            assertTrue(FxTestToolkit.runAndWait(end::isVisible), platform + " shown in view");
            double range = FxTestToolkit.runAndWait(() -> 1200 - scroll.getViewportBounds().getHeight());
            double top = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(scroll).getMinY());

            // The knob of the end handle is below the line on both platforms. Scroll until only the lowest 6 px of the
            // knob are inside the viewport.
            double knobBottom = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(end.lookup(".knob")).getMaxY());
            FxTestToolkit.runAndWait(() -> scroll.setVvalue((knobBottom - top - 6) / range));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var knob = Nodes.getSceneBounds(end.lookup(".knob"));
                assertEquals(top + 6, knob.getMaxY(), 1.5, platform + " the knob's last pixels in view");
                assertTrue(knob.getMinY() < top, platform + " and the rest over the bar");
                assertTrue(end.isVisible(), platform + " shown with its line above the viewport");
                var targets = new ArrayList<Object>();
                EventHandler<MouseEvent> onPressed = event -> targets.add(event.getTarget());
                scene.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                for (double y : new double[]{top - 3, top + 3}) {
                    Point2D point = new Point2D(knob.getCenterX(), y);
                    touch(scene, MouseEvent.MOUSE_PRESSED, point);
                    touch(scene, MouseEvent.MOUSE_RELEASED, point);
                }
                scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                boolean above = targets.get(0) instanceof Node node && node.getParent() == end;
                assertTrue(targets.get(1) instanceof Node node && node.getParent() == end, platform + " taken in view: " + targets);
                if (platform.isAndroid()) {
                    assertNull(end.getClip(), platform + " drawn whole");
                    assertTrue(above, platform + " and taken over the bar: " + targets);
                } else {
                    assertEquals(top, end.localToScene(end.getClip().getBoundsInParent()).getMinY(), 1e-6, platform + " cut at the viewport's top");
                    assertFalse(above, platform + " the cut part takes no press: " + targets);
                }
            });
            hidePopups();

            FxTestToolkit.runAndWait(() -> scroll.setVvalue((knobBottom - top + 20) / range));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertFalse(end.isVisible(), platform + " gone with the field");
                assertFalse(layer.lookup(".text-handle.start").isVisible(), platform.name());
                assertSame(field, scene.getFocusOwner(), platform.name());
            });

            FxTestToolkit.runAndWait(() -> scroll.setVvalue(0));
            FxTestToolkit.waitForEvents();
            assertTrue(FxTestToolkit.runAndWait(end::isVisible), platform + " back with the field");
            hidePopups();
        }
    }

    // The layer with the handles is above the layers for dialogs and sheets. The handles also follow a sheet that
    // slides.
    @FxTest
    public void fieldInADialogOrSheetShowsItsHandles() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var opener = FxTestToolkit.runAndWait(() -> new Button("Open"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> new VBox(opener)));
            var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
            var layer = FxTestToolkit.runAndWait(() -> root.getLayer(MobileRoot.Layer.TEXT_HANDLE));

            var input = FxTestToolkit.runAndWait(() -> new TextInputDialog("Ada Lovelace"));
            var dialog = FxTestToolkit.runAndWait(() -> SceneDialog.show(opener, input, result -> {
            }));
            FxTestToolkit.waitForEvents();
            select(input.getEditor(), 4, 8);
            FxTestToolkit.runAndWait(() -> {
                assertSame(root, MobileRoot.of(input.getEditor()), platform + " the dialog is in the root");
                assertEquals(3, layer.getNodes().size(), platform + " on the root's layer");
                Point2D grab = center(layer.lookup(".text-handle.end > .knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(30, 0));
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(200, 0));
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(200, 0));
                assertEquals(new IndexRange(4, 12), input.getEditor().getSelection(), platform + " taken above the dialog");
                dialog.hide();
            });
            FxTestToolkit.waitForEvents();
            hidePopups();
            // the handles disappear with the focus, which the dialog only returns once it has closed
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> layer.getNodes().stream().noneMatch(Node::isVisible)));

            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var sheet = FxTestToolkit.runAndWait(() -> ModalSheet.show(opener, new VBox(field), null));
            FxTestToolkit.waitForEvents();
            select(field, 4, 12);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(3, layer.getNodes().size(), platform + " a sheet's field on the root's layer");
                var knob = layer.lookup(".text-handle.end > .knob");
                var before = Nodes.getSceneBounds(knob);
                // one frame of a sliding sheet
                sheet.setTranslateY(sheet.getTranslateY() + 37);
                FxTestToolkit.runLayoutPulse(sheet.getScene());
                var moved = Nodes.getSceneBounds(knob);
                assertEquals(before.getMinY() + 37, moved.getMinY(), 1, platform + " the knob slides with the sheet");
                assertEquals(before.getMinX(), moved.getMinX(), 1e-9, platform.name());
                sheet.setTranslateY(sheet.getTranslateY() - 37);
                sheet.hide();
            });
            FxTestToolkit.waitForEvents();
            hidePopups();
        }
    }

    // With a root, the menu is a node on the menu layer. A window would need a margin for the shadow, and this margin
    // would take the presses on a handle beside the menu. Without a root, the menu is a Popup.
    @FxTest
    public void editMenuIsOnTheMenuLayerUnderARoot() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(150, 20, 20, 20));
                return box;
            }));
            select(field, 4, 8);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "start").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            });
            assertFalse(menuItems().isEmpty(), platform + " menu shown");
            FxTestToolkit.runAndWait(() -> {
                assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), platform + " no window");
                var layer = ((MobileRoot) scene.getRoot()).getLayer(MobileRoot.Layer.MENU);
                assertEquals(1, layer.getNodes().size(), platform + " on the menu layer");
                var bar = layer.lookup(".text-menu");
                assertNotNull(bar, platform.name());
                assertFalse(layer.getNodes().get(0).isPickOnBounds(), platform + " picked on the bar only");
                // the knob of the end handle beside the bar still takes a press
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                assertTrue(layer.getNodes().isEmpty(), platform + " hidden under a finger on a handle");
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(30, 0));
                touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(200, 0));
                touch(scene, MouseEvent.MOUSE_RELEASED, grab.add(200, 0));
                assertEquals(new IndexRange(4, 12), field.getSelection(), platform.name());
                assertSame(bar, layer.lookup(".text-menu"), platform + " back at the lift");
                // the shadow of the bar takes no press
                var targets = new ArrayList<Object>();
                EventHandler<MouseEvent> onPressed = event -> targets.add(event.getTarget());
                scene.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                Point2D shadow = new Point2D(Nodes.getSceneBounds(bar).getCenterX(), Nodes.getSceneBounds(bar).getMaxY() + 2);
                touch(scene, MouseEvent.MOUSE_PRESSED, shadow);
                touch(scene, MouseEvent.MOUSE_RELEASED, shadow);
                scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                for (Node node = (Node) targets.get(0); node != null; node = node.getParent()) {
                    assertNotSame(bar, node, platform + " a press under the bar is not the bar's");
                }
            });

            // the same menu without a root
            var plain = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            show(platform, plain);
            select(plain, 4, 8);
            // There are no handles without a root, so this requests the menu like a long press from glass.
            FxTestToolkit.runAndWait(() -> Event.fireEvent(plain, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                    0, 0, 0, 0, true, null)));
            assertFalse(menuItems().isEmpty(), platform + " menu without a root");
            assertTrue(FxTestToolkit.runAndWait(() -> Window.getWindows().stream().anyMatch(window -> window instanceof Popup popup
                    && popup.isShowing() && popup.getScene().getRoot().lookup(".text-menu") != null)), platform + " in a Popup");
            hidePopups();
        }
    }

    // The edit menu in UIKit (iOS 27) is 44 pt high. It is 14.67 pt above the line and at least 1 pt above the start
    // handle. Without enough room above, it is 15 pt below the line, but not above the lower edge of the end handle.
    // The toolbar on Android 16 is 8 dp above the line. Without enough room above, it is 37 dp below the line and at
    // least 9.8 dp below the knobs.
    @FxTest
    public void editMenuKeepsItsDistances() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform.isIos();
            for (boolean above : new boolean[]{true, false}) {
                for (boolean word : new boolean[]{true, false}) {
                    String name = platform + (above ? " above" : " below") + (word ? " a word" : " a caret");
                    var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
                    var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                        var box = new VBox(field);
                        box.setPadding(new Insets(above ? 150 : 0, 20, 20, 20));
                        return box;
                    }));
                    if (word) {
                        select(field, 4, 12);
                        FxTestToolkit.runAndWait(() -> {
                            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                        });
                    } else {
                        focus(field, 4);
                        tap(field, at(field, 4));
                        if (!ios) {
                            FxTestToolkit.runAndWait(() -> {
                                Point2D grab = center(shownHandle(scene, "insertion").lookup(".knob"));
                                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                                touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                            });
                        }
                    }
                    awaitMenu();
                    FxTestToolkit.runAndWait(() -> {
                        FxTestToolkit.waitForIdle();
                        var bar = Nodes.getSceneBounds(textMenu());
                        var line = Nodes.getSceneBounds(field.lookup(".text"));
                        double top = line.getMinY();
                        double bottom = line.getMaxY();
                        for (Node handle : scene.getRoot().lookupAll(".text-handle")) {
                            if (handle.isVisible()) {
                                var box = handle.localToScene(handle.getBoundsInLocal());
                                top = Math.min(top, box.getMinY());
                                bottom = Math.max(bottom, box.getMaxY());
                            }
                        }
                        if (ios) {
                            assertEquals(44, bar.getHeight(), 0.01, name);
                        }
                        if (above) {
                            assertEquals(ios ? Math.min(line.getMinY() - 14.67, top - 1) : line.getMinY() - 8, bar.getMaxY(), 0.51, name);
                        } else {
                            assertEquals(ios ? Math.max(line.getMaxY() + 15, bottom) : Math.max(line.getMaxY() + 37, bottom + 9.8), bar.getMinY(), 0.51, name);
                        }
                        assertTrue(bar.getMinX() >= 8 && bar.getMaxX() <= scene.getWidth() - 8, name + " inside the root's margins");
                    });
                }
            }
        }
    }

    // The menu position depends on the part of the selection that is above the keyboard, as on the S20 (Android 13)
    // and the iPhone (iOS 27). If the selection reaches from the top of the screen to the keyboard, the menu covers
    // the selection. The toolbar on Android is then 16 dp below the top of the window, as in One UI 5.1. The menu on
    // iOS is in the middle of the visible selection, and UIKit also shows it within the visible selection. If the
    // selection is behind the keyboard, the menu is right above the keyboard.
    @FxTest
    public void editMenuStaysAboveTheKeyboard() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform.isIos();
            for (boolean area : new boolean[]{true, false}) {
                String name = platform + (area ? " a notes area" : " a field under the keyboard");
                TextInputControl text = FxTestToolkit.runAndWait(() -> area
                        ? new TextArea(String.join("\n", Collections.nCopies(14, "Ada Lovelace")))
                        : new TextField("Ada Lovelace"));
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(text);
                    VBox.setVgrow(text, Priority.ALWAYS);
                    box.setPadding(new Insets(area ? 0 : 320, 20, 20, 20));
                    return box;
                }));
                FxTestToolkit.runAndWait(() -> ((MobileRoot) scene.getRoot()).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD));
                select(text, area ? 0 : 4, area ? text.getLength() : 12);
                FxTestToolkit.runAndWait(() -> {
                    Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                    touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                    touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                });
                awaitMenu();
                FxTestToolkit.runAndWait(() -> {
                    FxTestToolkit.waitForIdle();
                    var bar = Nodes.getSceneBounds(textMenu());
                    double keyboardTop = scene.getHeight() - KEYBOARD;
                    if (area && ios) {
                        double shown = Math.max(0, Nodes.getSceneBounds(text.lookup(".text")).getMinY());
                        assertEquals((shown + keyboardTop) / 2, bar.getCenterY(), 0.51, name + " in the shown selection's middle");
                    } else if (area) {
                        assertEquals(16, bar.getMinY(), 0.51, name + " pinned under the top");
                    } else {
                        assertEquals(keyboardTop - (ios ? 14.67 : 8), bar.getMaxY(), 0.51, name + " on the keyboard");
                    }
                    assertTrue(bar.getMaxY() <= keyboardTop - 8, name + " above the keyboard at " + bar);
                });
                FxTestToolkit.runAndWait(() -> ((MobileRoot) scene.getRoot()).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD));
            }
        }
    }

    // After Select All in a UITextView, the edit menu is 26 pt above the first line (iOS 27). If the start of the
    // selection is scrolled out of view, the menu is above the visible part of the selection. If it only used the line
    // at the end of the selection, it would cover the lines above.
    @FxTest
    public void iosEditMenuAboveTheShownPartOfAnAreasSelection() throws Exception {
        for (boolean scrolled : new boolean[]{false, true}) {
            String name = scrolled ? "start scrolled out" : "all in view";
            var area = FxTestToolkit.runAndWait(() -> {
                var created = new TextArea(String.join("\n", Collections.nCopies(scrolled ? 17 : 2, "Add")));
                created.setPrefRowCount(3);
                return created;
            });
            var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(area);
                box.setPadding(new Insets(150, 20, 20, 20));
                return box;
            }));
            select(area, 0, FxTestToolkit.runAndWait(area::getLength));
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            });
            awaitMenu();
            FxTestToolkit.runAndWait(() -> {
                FxTestToolkit.waitForIdle();
                var bar = Nodes.getSceneBounds(textMenu());
                var viewport = Nodes.getSceneBounds(area.lookup(".viewport"));
                double top = Math.max(viewport.getMinY(), Nodes.getSceneBounds(area.lookup(".text")).getMinY());
                assertEquals(scrolled, Nodes.getSceneBounds(area.lookup(".text")).getMinY() < viewport.getMinY(), name);
                assertEquals(top - 26, bar.getMaxY(), 0.51, name + " above the selection in view");
            });
            hidePopups();
        }
    }

    // FloatingToolbar in AOSP keeps 16 dp to the sides of the screen (15 to 16 dp measured on the S20). The menu on iOS
    // keeps 8 px, which is not a measured value.
    @FxTest
    public void editMenuKeepsClearOfTheSides() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double side = platform.isIos() ? 8 : 16;
            for (boolean left : new boolean[]{true, false}) {
                String name = platform + (left ? " left" : " right");
                var field = FxTestToolkit.runAndWait(() -> {
                    var created = new TextField("Ada Lovelace");
                    created.setAlignment(left ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
                    return created;
                });
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(field);
                    box.setPadding(new Insets(150, 0, 20, 0));
                    return box;
                }), 600);
                if (left) {
                    select(field, 0, 3);
                } else {
                    select(field, 4, 12);
                }
                FxTestToolkit.runAndWait(() -> {
                    Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                    touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                    touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                });
                awaitMenu();
                FxTestToolkit.runAndWait(() -> {
                    var bar = Nodes.getSceneBounds(textMenu());
                    if (left) {
                        assertEquals(side, bar.getMinX(), 0.51, name);
                    } else {
                        assertEquals(scene.getWidth() - side, bar.getMaxX(), 0.51, name);
                    }
                });
            }
        }
    }

    @FxTest
    public void editMenuClosesWithATapElsewhereTypingScrollingFocusLossNavigationAndBack() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var other = FxTestToolkit.runAndWait(() -> new Button("other"));
            var scroll = FxTestToolkit.runAndWait(() -> {
                var box = new VBox(40, field, other);
                box.setPadding(new Insets(150, 20, 20, 20));
                box.setMinHeight(1200);
                var pane = new ScrollPane(box);
                pane.setFitToWidth(true);
                return pane;
            });
            // a bar below the page that can't get the focus
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var bar = new Region();
                bar.setMinHeight(60);
                var page = new VBox(scroll, bar);
                VBox.setVgrow(scroll, Priority.ALWAYS);
                return page;
            }));
            var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
            Runnable open = () -> {
                select(field, 4, 12);
                FxTestToolkit.runAndWait(() -> {
                    Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                    touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                    touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                });
                assertFalse(menuItems().isEmpty(), platform + " menu shown");
            };

            open.run();
            FxTestToolkit.runAndWait(() -> {
                Point2D beside = new Point2D(scene.getWidth() - 30, scene.getHeight() - 30);
                touch(scene, MouseEvent.MOUSE_PRESSED, beside);
                touch(scene, MouseEvent.MOUSE_RELEASED, beside);
            });
            assertTrue(menuItems().isEmpty(), platform + " a tap elsewhere");
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " which leaves the selection");

            open.run();
            FxTestToolkit.runAndWait(() -> field.replaceSelection("x"));
            assertTrue(menuItems().isEmpty(), platform + " typing");
            FxTestToolkit.runAndWait(() -> field.setText("Ada Lovelace"));

            open.run();
            // the menu comes back once the page rests, see editMenuAfterAScroll
            assertNull(FxTestToolkit.runAndWait(() -> {
                scroll.setVvalue(0.02);
                scroll.layout();
                return textMenu();
            }), platform + " scrolling");
            FxTestToolkit.runAndWait(() -> {
                scroll.setVvalue(0);
                field.deselect();
            });

            open.run();
            FxTestToolkit.runAndWait(other::requestFocus);
            assertTrue(menuItems().isEmpty(), platform + " the focus loss");

            open.run();
            FxTestToolkit.runAndWait(root::closeForNavigation);
            assertTrue(menuItems().isEmpty(), platform + " a navigation");

            open.run();
            assertTrue(FxTestToolkit.runAndWait(root::back), platform + " back takes it");
            assertTrue(menuItems().isEmpty(), platform + " back");
            assertFalse(FxTestToolkit.runAndWait(root::back), platform + " and nothing else");
        }
    }

    // The floating toolbar on the S20 (Android 13) hides while the page moves and comes back above the selection once
    // the page rests. This also applies to a drag that starts beside the field. The menu on iOS does the same, but for
    // UIKit this is from memory and was not checked.
    @FxTest
    public void editMenuAfterAScroll() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var label = FxTestToolkit.runAndWait(() -> new Label("Label"));
            var scroll = FxTestToolkit.runAndWait(() -> {
                var box = new VBox(40, field, label);
                box.setPadding(new Insets(150, 20, 20, 20));
                box.setMinHeight(1200);
                var pane = new ScrollPane(box);
                // same as in the native captures, which used the keyboardDismissMode none in UIKit
                InputTraits.setKeyboardDismissMode(pane, KeyboardDismissMode.NONE);
                pane.setFitToWidth(true);
                return pane;
            });
            var scene = showInRoot(platform, scroll);
            select(field, 4, 12);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            });
            assertFalse(menuItems().isEmpty(), platform + " menu shown");
            double above = FxTestToolkit.runAndWait(() -> {
                FxTestToolkit.waitForIdle();
                return Nodes.getSceneBounds(field.lookup(".text")).getMinY() - Nodes.getSceneBounds(textMenu()).getMaxY();
            });

            assertNull(FxTestToolkit.runAndWait(() -> {
                scroll.setVvalue(60 / (1200 - scroll.getViewportBounds().getHeight()));
                scroll.layout();
                return textMenu();
            }), platform + " hidden while the page moves");
            awaitMenu();
            FxTestToolkit.runAndWait(() -> {
                FxTestToolkit.waitForIdle();
                var line = Nodes.getSceneBounds(field.lookup(".text"));
                assertEquals(line.getMinY() - above, Nodes.getSceneBounds(textMenu()).getMaxY(), 0.51, platform + " back above the selection where it rests");
            });

            FxTestToolkit.runAndWait(() -> {
                Point2D from = center(label);
                touch(scene, MouseEvent.MOUSE_PRESSED, from);
                for (int dy = 10; dy <= 60; dy += 10) {
                    touch(scene, MouseEvent.MOUSE_DRAGGED, from.add(0, -dy));
                }
                assertNull(textMenu(), platform + " hidden under a drag from beside the field");
                touch(scene, MouseEvent.MOUSE_RELEASED, from.add(0, -60));
                ((FingerScroller) scroll.getProperties().get(Scrolling.class)).stop();
            });
            awaitMenu();
            assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), platform + " with the selection");
            hidePopups();
        }
    }

    // The edit menu in UIKit only comes back after the finger lifts, and only if the selection is on the screen.
    // Otherwise, it waits until the selection has been scrolled back into view and the page rests.
    @FxTest
    public void iosEditMenuAfterAScrollWaitsForTheLiftAndTheSelection() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var label = FxTestToolkit.runAndWait(() -> new Label("Label"));
        var scroll = FxTestToolkit.runAndWait(() -> {
            var box = new VBox(40, field, label);
            box.setPadding(new Insets(150, 20, 20, 20));
            box.setMinHeight(1200);
            var pane = new ScrollPane(box);
            // same as in the native captures, which used the keyboardDismissMode none in UIKit
            InputTraits.setKeyboardDismissMode(pane, KeyboardDismissMode.NONE);
            pane.setFitToWidth(true);
            return pane;
        });
        var scene = showInRoot(MobileOs.IOS, scroll);
        select(field, 4, 12);
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
        });
        awaitMenu();

        Point2D from = FxTestToolkit.runAndWait(() -> center(label));
        FxTestToolkit.runAndWait(() -> {
            touch(scene, MouseEvent.MOUSE_PRESSED, from);
            for (int dy = 10; dy <= 60; dy += 10) {
                touch(scene, MouseEvent.MOUSE_DRAGGED, from.add(0, -dy));
            }
        });
        FxTestToolkit.waitFor(Duration.millis(300));
        assertTrue(menuItems().isEmpty(), "hidden while the finger holds the page");
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_RELEASED, from.add(0, -60)));
        awaitMenu();
        assertEquals(new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection), "back with the selection after the lift");

        // scrolls the field out of view at the top and back again
        double range = FxTestToolkit.runAndWait(() -> 1200 - scroll.getViewportBounds().getHeight());
        FxTestToolkit.runAndWait(() -> {
            scroll.setVvalue(400 / range);
            scroll.layout();
        });
        FxTestToolkit.waitFor(Duration.millis(300));
        assertTrue(menuItems().isEmpty(), "not for a selection off the screen");
        FxTestToolkit.runAndWait(() -> {
            scroll.setVvalue(0);
            scroll.layout();
        });
        awaitMenu();
        hidePopups();
    }

    // On Android, back first ends the selection before it closes the keyboard, and the caret goes to the end of the
    // selection (TextInput in mobilefx-host). This also hides the toolbar and the handles, but the field keeps the
    // focus, as with onKeyPreIme in TextView.
    @FxTest
    public void androidSelectionEndedByBackTakesTheMenuAndHandles() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        select(field, 4, 12);
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
        });
        assertFalse(menuItems().isEmpty(), "menu shown");
        FxTestToolkit.runAndWait(() -> field.selectRange(12, 12));
        assertTrue(menuItems().isEmpty(), "the menu");
        FxTestToolkit.runAndWait(() -> {
            assertTrue(scene.getRoot().lookupAll(".text-handle").stream().noneMatch(handle -> handle.isVisible() && !handle.getStyleClass().contains("insertion")), "the handles");
            assertTrue(field.isFocused(), "the focus stays");
            assertFalse(((MobileRoot) scene.getRoot()).back(), "nothing left for the app's back");
        });
    }

    // The host can't end the selection of a read-only text, or of a focused field without an open keyboard. On Android
    // the back action of the app ends it instead, like the first back in a TextView. On iOS the selection stays,
    // because the platform has no back action that ends a selection.
    @FxTest
    public void backEndsTheSelectionTheHostDoesNotHave() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean android = platform.isAndroid();
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            FxTestToolkit.runAndWait(() -> field.setEditable(false));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(150, 20, 20, 20));
                return box;
            }));
            var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
            select(field, 4, 12);
            FxTestToolkit.runAndWait(() -> {
                Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            });
            assertEquals("Copy", menuItems().get(0), platform + " menu shown");
            assertTrue(FxTestToolkit.runAndWait(root::back), platform + " back takes it");
            assertTrue(menuItems().isEmpty(), platform + " the menu");
            assertEquals(android ? new IndexRange(12, 12) : new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection),
                    platform + " the selection");
            FxTestToolkit.runAndWait(() -> {
                assertEquals(!android, scene.getRoot().lookupAll(".text-handle").stream().anyMatch(Node::isVisible), platform + " the handles");
                assertTrue(field.isFocused(), platform + " the focus stays");
                assertFalse(root.back(), platform + " nothing left for the app's back");
            });

            // the same without an open menu
            select(field, 4, 12);
            assertEquals(android, FxTestToolkit.runAndWait(root::back), platform + " back without the menu");
            assertEquals(android ? new IndexRange(12, 12) : new IndexRange(4, 12), FxTestToolkit.runAndWait(field::getSelection),
                    platform + " the selection without the menu");
        }
    }

    // After a tap on the caret, the menu in UIKit fades in about 0.45 s after the finger went down. Here it waits
    // until a double tap is no longer possible, so a double tap selects the word without showing the menu for the
    // caret first.
    @FxTest
    public void iosCaretMenuWaitsOutADoubleTap() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
        long[] nanos = clock(field);
        focus(field, 4);
        Point2D caret = at(field, 4);
        FxTestToolkit.runAndWait(() -> {
            fire(field, MouseEvent.MOUSE_PRESSED, caret);
            fire(field, MouseEvent.MOUSE_RELEASED, caret);
            assertNull(textMenu(), "not with the tap");
        });
        awaitMenu();
        assertEquals(List.of("Paste", "Select", "Select All"), menuItems());
        FxTestToolkit.runAndWait(() -> {
            FxTestToolkit.waitForIdle();
            assertEquals(1, textMenu().getOpacity());
            // a tap elsewhere closes the menu
            touch(scene, MouseEvent.MOUSE_PRESSED, new Point2D(150, 350));
            touch(scene, MouseEvent.MOUSE_RELEASED, new Point2D(150, 350));
            assertNull(textMenu());
        });

        // two taps on the caret
        nanos[0] += LATER_TAP_NANOS;
        FxTestToolkit.runAndWait(() -> {
            fire(field, MouseEvent.MOUSE_PRESSED, caret);
            fire(field, MouseEvent.MOUSE_RELEASED, caret);
            assertNull(textMenu(), "not with the first tap");
            fire(field, MouseEvent.MOUSE_PRESSED, caret);
            fire(field, MouseEvent.MOUSE_RELEASED, caret);
            assertEquals(new IndexRange(4, 12), field.getSelection(), "the word");
            // the menu for the word starts to fade in immediately
            assertEquals(0, textMenu().getOpacity(), "faint at first");
            FxTestToolkit.waitForIdle();
            assertEquals(1, textMenu().getOpacity());
        });
        assertEquals(List.of("Cut", "Copy", "Paste"), menuItems());
        // the menu for the caret also does not show after the wait for a double tap is over
        FxTestToolkit.waitFor(Duration.millis(300));
        assertEquals(List.of("Cut", "Copy", "Paste"), menuItems());
    }

    // The menu waits for 300 ms. The wait must not be a PauseTransition, because that causes a pulse in every frame.
    @FxTest
    public void iosCaretMenuWaitsWithoutPulsing() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = show(MobileOs.IOS, field);
        clock(field);
        Point2D caret = at(field, 4);
        Pulses.waitUntilNoPulses(scene);
        focus(field, 4);
        tap(field, caret);
        // short enough to end before the first blink of the caret, which is 500 ms after the focus
        int pulses = Pulses.countPulses(scene, Duration.millis(200));
        assertTrue(pulses <= 1, pulses + " pulses while the menu waits");
        awaitMenu();
    }

    // the toolbar in Material shows immediately
    @FxTest
    public void androidEditMenuDoesNotFade() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
        select(field, 4, 12);
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            assertEquals(1, textMenu().getOpacity());
        });
    }

    // The loupe in UIKit (iOS 27) is a capsule of 117 x 86 pt that shows as soon as a knob is pressed. It rises from
    // the line and is centered over the dragged end, with the lower edge 20.8 pt above the top of the line. The
    // dragged end is in the middle of the loupe.
    @FxTest
    public void iosMagnifierOverADraggedEnd() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var page = FxTestToolkit.runAndWait(() -> {
            var box = new Counting(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        });
        var scene = showInRoot(MobileOs.IOS, page);
        var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
        select(field, 4, 8);
        int layouts = page.layouts;
        var text = FxTestToolkit.runAndWait(() -> (Text) field.lookup(".text"));
        Point2D grab = FxTestToolkit.runAndWait(() -> center(shownHandle(scene, "end").lookup(".knob")));
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), "none before a press");
        FxTestToolkit.runAndWait(() -> {
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            FxTestToolkit.runLayoutPulse(scene);
            var lens = lens(scene);
            assertNotNull(lens, "at the press of a knob");
            assertTrue(lens.getParent().isMouseTransparent(), "takes no touch");
            assertTrue(lens.getPseudoClassStates().contains(PseudoClass.getPseudoClass("handle")));
            assertTrue(lens.getScaleX() < 0.5 && lens.getOpacity() < 0.5, "small and faint at first: " + lens.getScaleX());
            var first = drawn(lens);
            assertEquals(at(field, 8).getX(), first.getCenterX(), 1, "first on the dragged end");
            assertEquals(Nodes.getSceneBounds(text).getCenterY(), first.getCenterY(), 1, "on its line");
            FxTestToolkit.waitForIdle();
            assertEquals(1, lens.getScaleX());
            assertEquals(1, lens.getOpacity());
            var bounds = drawn(lens);
            assertEquals(117, bounds.getWidth(), 0.01);
            assertEquals(86, bounds.getHeight(), 0.01);
            assertEquals(at(field, 8).getX(), bounds.getCenterX(), 1, "over the dragged end");
            assertEquals(Nodes.getSceneBounds(text).getMinY() - 20.8, bounds.getMaxY(), 0.51, "above the line");
            assertEquals(86, ((Rectangle) lens.getChildrenUnmodifiable().get(0).getClip()).getArcWidth(), 0.01, "a capsule");

            // the lens shows a magnified copy of the text with the selection, and the dragged end is in the middle
            var copy = (Text) lens.lookup("Text");
            assertEquals("Ada Lovelace", copy.getText());
            assertEquals(text.getFont(), copy.getFont());
            assertEquals(4, copy.getSelectionStart());
            assertEquals(8, copy.getSelectionEnd());
            assertFalse(((Path) lens.lookup(".highlight")).getElements().isEmpty(), "the highlight");
            assertTrue(((Path) lens.lookup(".caret")).getElements().isEmpty(), "no caret in a selection");
            assertEquals(1.25 * Nodes.getSceneBounds(text).getHeight(), Nodes.getSceneBounds(copy).getHeight(), 0.01, "magnified");
            Point2D end = new Point2D(at(field, 8).getX(), Nodes.getSceneBounds(text).getCenterY());
            Point2D drawn = copy.localToScene(text.sceneToLocal(end));
            assertEquals(bounds.getCenterX(), drawn.getX(), 1, "the end in the middle");
            assertEquals(bounds.getCenterY(), drawn.getY(), 1, "its line in the middle");
            assertEquals(bounds.getCenterY(), Nodes.getSceneBounds(copy).getCenterY(), 1, "where the copy draws it");
        });
        FxTestToolkit.waitForEvents();
        assertEquals(layouts, page.layouts, "the lens laid out nothing of the app");

        FxTestToolkit.runAndWait(() -> {
            var lens = lens(scene);
            var copy = (Text) lens.lookup("Text");
            // the lens follows the finger
            touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(at(field, 11).getX() - at(field, 8).getX(), 6));
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(new IndexRange(4, 11), field.getSelection());
            var bounds = drawn(lens);
            assertEquals(at(field, 11).getX(), bounds.getCenterX(), 1, "follows the end");
            assertEquals(Nodes.getSceneBounds(text).getMinY() - 20.8, bounds.getMaxY(), 0.51, "not the finger's height");
            assertEquals(11, copy.getSelectionEnd());

            // the lens hides while the finger is more than a line below the text
            touch(scene, MouseEvent.MOUSE_DRAGGED, grab.add(0, 2 * Nodes.getSceneBounds(text).getHeight() + 10));
            assertNull(lens(scene), "gone below the text");
            touch(scene, MouseEvent.MOUSE_DRAGGED, grab);
            assertSame(lens, lens(scene), "back on the text");
            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
            assertNull(lens(scene), "gone at the lift");
        });
        hidePopups();
    }

    // The loupe in UIKit (iOS 27) starts on the line, faint and at a quarter of the final size, and then rises and
    // grows. It has half of the final width after 0.1 s and 90 % after 0.25 s. The width overshoots for a while, but
    // the height does not. The Magnifier on Android shows immediately at the final position.
    @FxTest
    public void magnifierRisesFromTheLine() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                var box = new VBox(field);
                box.setPadding(new Insets(150, 20, 20, 20));
                return box;
            }));
            Point2D end = at(field, 8);
            FxTestToolkit.runAndWait(() -> {
                scene.getPreferences().setReducedMotion(false);
                var text = (Text) field.lookup(".text");
                var line = Nodes.getSceneBounds(text);
                var magnifier = new Magnifier(field, text);
                boolean ios = platform.isIos();
                Point2D point = field.sceneToLocal(end.getX(), line.getCenterY());
                Point2D at = field.sceneToLocal(end.getX(), ios ? line.getMinY() : line.getCenterY());
                magnifier.show(point, at, true, ios);
                FxTestToolkit.runLayoutPulse(scene);
                var lens = lens(scene);
                var first = drawn(lens);
                if (!ios) {
                    assertEquals(Animation.Status.STOPPED, magnifier.growth.getStatus(), "no motion");
                    assertEquals(1, lens.getOpacity());
                    assertEquals(100, first.getWidth(), 0.01, "at its size at once");
                    assertEquals(end.getX(), first.getCenterX(), 1, "over the point");
                    assertEquals(line.getCenterY() - 19, first.getMaxY(), 1, "above the line");
                    magnifier.hide();
                    return;
                }
                assertEquals(0.25 * 117, first.getWidth(), 0.01, "a quarter wide");
                assertEquals(0.25 * 86, first.getHeight(), 0.01, "and high");
                assertEquals(0, lens.getOpacity(), "faint");
                assertEquals(end.getX(), first.getCenterX(), 1, "on the end");
                assertEquals(line.getCenterY(), first.getCenterY(), 1, "on its line");

                double widest = 0, highest = 0, top = first.getMinY();
                for (int millis = 10; millis <= 1500; millis += 10) {
                    magnifier.rise.jumpTo(Duration.millis(millis));
                    magnifier.growth.jumpTo(Duration.millis(millis));
                    var bounds = drawn(lens);
                    if (millis == 100) {
                        assertTrue(bounds.getWidth() > 0.5 * 117, "half its width after 0.1 s: " + bounds.getWidth());
                        assertEquals(1, lens.getOpacity(), "opaque after 0.1 s");
                    } else if (millis == 250) {
                        assertTrue(bounds.getWidth() > 0.9 * 117, "90 % after 0.25 s: " + bounds.getWidth());
                    }
                    assertEquals(end.getX(), bounds.getCenterX(), 1, "over the end at " + millis + " ms");
                    widest = Math.max(widest, bounds.getWidth());
                    highest = Math.max(highest, bounds.getHeight());
                    top = Math.min(top, bounds.getMinY());
                }
                assertTrue(widest > 1.05 * 117, "wider than its width for a while: " + widest);
                assertEquals(86, highest, 0.01, "not higher than its height");
                FxTestToolkit.waitForIdle();
                var rest = drawn(lens);
                assertEquals(117, rest.getWidth(), 0.01);
                assertEquals(86, rest.getHeight(), 0.01);
                assertEquals(1, lens.getOpacity());
                assertEquals(end.getX(), rest.getCenterX(), 1, "over the end");
                assertEquals(line.getMinY() - 20.8, rest.getMaxY(), 0.51, "above the line");
                assertEquals(rest.getMinY(), top, 0.51, "not past its place");
                magnifier.hide();
            });
        }
    }

    // During a long press, the loupe in UIKit is centered over the finger. The lower edge is 20.8 pt above the top of
    // the line with the caret, and the loupe shows this line.
    @FxTest
    public void iosMagnifierOverAHeldFinger() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var other = FxTestToolkit.runAndWait(() -> new Button("other"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(16, field, other);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        focus(field, 0);
        Point2D finger = at(field, 8).add(0, 3);
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)));
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, finger));
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), "not at the press");
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> lens(scene) != null));
        FxTestToolkit.runAndWait(() -> {
            var lens = lens(scene);
            FxTestToolkit.waitForIdle();
            var text = (Text) field.lookup(".text");
            assertEquals(8, field.getCaretPosition());
            assertFalse(lens.getPseudoClassStates().contains(PseudoClass.getPseudoClass("handle")));
            var bounds = drawn(lens);
            assertEquals(117, bounds.getWidth(), 0.01);
            assertEquals(finger.getX(), bounds.getCenterX(), 1, "over the finger");
            assertEquals(Nodes.getSceneBounds(text).getMinY() - 20.8, bounds.getMaxY(), 0.51, "above the line");
            assertTrue(((Path) lens.lookup(".highlight")).getElements().isEmpty());
            assertFalse(((Path) lens.lookup(".caret")).getElements().isEmpty(), "the caret");
            Point2D drawn = lens.lookup("Text").localToScene(text.sceneToLocal(new Point2D(finger.getX(), Nodes.getSceneBounds(text).getCenterY())));
            assertEquals(bounds.getCenterY(), drawn.getY(), 1, "the caret's line in the middle");
            assertEquals(bounds.getCenterY(), Nodes.getSceneBounds(lens.lookup("Text")).getCenterY(), 1, "where the copy draws it");
            // the caret and the loupe follow the finger
            Point2D moved = at(field, 11).add(0, 9);
            touch(scene, MouseEvent.MOUSE_DRAGGED, moved);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(11, field.getCaretPosition());
            assertEquals(moved.getX(), drawn(lens).getCenterX(), 1);
            assertEquals(Nodes.getSceneBounds(text).getMinY() - 20.8, drawn(lens).getMaxY(), 0.51);
            // the finger is at the side of the root
            touch(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(scene.getWidth() - 4, moved.getY()));
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(scene.getWidth(), drawn(lens).getMaxX(), 0.01, "kept inside the root");
            // another gesture takes over
            Event.fireEvent(field, new Event(Gestures.CANCELED));
            assertNull(lens(scene), "gone with the gesture");
            touch(scene, MouseEvent.MOUSE_RELEASED, moved);
        });
        hidePopups();

        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, finger));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> lens(scene) != null));
        FxTestToolkit.runAndWait(other::requestFocus);
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), "gone with the focus");
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_RELEASED, finger));
        hidePopups();

        focus(field, 0);
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, finger));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> lens(scene) != null));
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_RELEASED, finger));
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), "gone at the lift");
        hidePopups();
    }

    // In a UITextField on iOS 27, the lower edge of the loupe stays 20.8 pt above the top of the line while the finger
    // is between 10 pt above and 17 pt below the middle of the line. This is the same for a dragged handle and a long
    // press.
    @FxTest
    public void iosMagnifierKeepsItsHeightAboveTheLine() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        double[] offsets = {0, -10, 17, 2, -5};
        select(field, 4, 8);
        var line = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(field.lookup(".text")));
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(line.getMinY() - 20.8, drawn(lens(scene)).getMaxY(), 0.51, "at the press of the knob");
            for (double offset : offsets) {
                touch(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(grab.getX(), line.getCenterY() + offset));
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(new IndexRange(4, 8), field.getSelection());
                assertEquals(line.getMinY() - 20.8, drawn(lens(scene)).getMaxY(), 0.51, "a dragged end with the finger at " + offset);
            }
            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
        });
        hidePopups();

        focus(field, 0);
        Point2D finger = new Point2D(at(field, 8).getX(), line.getCenterY());
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, finger));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> lens(scene) != null));
        FxTestToolkit.runAndWait(() -> {
            for (double offset : offsets) {
                touch(scene, MouseEvent.MOUSE_DRAGGED, finger.add(0, offset));
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(8, field.getCaretPosition());
                assertEquals(line.getMinY() - 20.8, drawn(lens(scene)).getMaxY(), 0.51, "a held finger at " + offset);
            }
            touch(scene, MouseEvent.MOUSE_RELEASED, finger);
        });
        hidePopups();
    }

    // In a UITextField on iOS 27, the loupe stays in place while the finger is 20 to 200 pt above the middle of the
    // line. It hides when the finger is a line below the text. This is the same for a dragged handle and a long press.
    @FxTest
    public void iosMagnifierStaysWithTheFingerAboveTheText() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.IOS, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(260, 20, 20, 20));
            return box;
        }));
        double[] above = {40, 120, 200};
        select(field, 4, 8);
        var line = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(field.lookup(".text")));
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            var lens = lens(scene);
            var place = drawn(lens);
            for (double offset : above) {
                touch(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(grab.getX(), line.getCenterY() - offset));
                assertEquals(new IndexRange(4, 8), field.getSelection());
                assertSame(lens, lens(scene), "a dragged end with the finger " + offset + " above");
                assertEquals(place, drawn(lens), "a dragged end with the finger " + offset + " above");
            }
            touch(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(grab.getX(), line.getMaxY() + line.getHeight() + 10));
            assertNull(lens(scene), "gone below the text");
            touch(scene, MouseEvent.MOUSE_RELEASED, grab);
        });
        hidePopups();

        focus(field, 0);
        Point2D finger = new Point2D(at(field, 8).getX(), line.getCenterY());
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, finger));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> lens(scene) != null));
        FxTestToolkit.runAndWait(() -> {
            var lens = lens(scene);
            FxTestToolkit.waitForIdle();
            var place = drawn(lens);
            for (double offset : above) {
                touch(scene, MouseEvent.MOUSE_DRAGGED, finger.add(0, -offset));
                assertEquals(8, field.getCaretPosition());
                assertSame(lens, lens(scene), "a held finger " + offset + " above");
                assertEquals(place, drawn(lens), "a held finger " + offset + " above");
            }
            touch(scene, MouseEvent.MOUSE_DRAGGED, new Point2D(finger.getX(), line.getMaxY() + line.getHeight() + 10));
            assertNull(lens(scene), "gone below the text");
            touch(scene, MouseEvent.MOUSE_RELEASED, finger);
        });
        hidePopups();
    }

    // android.widget.Magnifier on Android 16 shows the same box for a handle as for a long press. It shows as soon as
    // the handle is pressed, and it is centered over the position of the handle in the text instead of the finger. The
    // box contains the highlight or the caret, but no knob.
    @FxTest
    public void androidMagnifierOverADraggedHandle() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
        select(field, 4, 8);
        double line = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(field.lookup(".text")).getCenterY());
        assertNull(FxTestToolkit.runAndWait(() -> lens(scene)), "none before a press");
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            FxTestToolkit.runLayoutPulse(scene);
            var lens = lens(scene);
            assertNotNull(lens, "at the press of a knob");
            assertTrue(lens.getPseudoClassStates().contains(PseudoClass.getPseudoClass("handle")));
            assertEquals(1, lens.getScaleX(), "at once");
            var bounds = drawn(lens);
            assertEquals(100, bounds.getWidth(), 0.01);
            assertEquals(48, bounds.getHeight(), 0.01);
            assertEquals(at(field, 8).getX(), bounds.getCenterX(), 1, "over the dragged end");
            assertEquals(line - 19, bounds.getMaxY(), 1, "above the line");
            assertFalse(((Path) lens.lookup(".highlight")).getElements().isEmpty(), "the highlight");
            assertTrue(((Path) lens.lookup(".caret")).getElements().isEmpty(), "no caret in a selection");
            assertTrue(lens.lookupAll(".knob").isEmpty(), "nor a knob");
            // the finger moves past the end of the text and below the line
            Point2D moved = grab.add(at(field, 12).getX() - at(field, 8).getX() + 60, 12);
            touch(scene, MouseEvent.MOUSE_DRAGGED, moved);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(new IndexRange(4, 12), field.getSelection());
            assertEquals(at(field, 12).getX(), drawn(lens).getCenterX(), 1, "on the end, not on the finger");
            assertEquals(line - 19, drawn(lens).getMaxY(), 1, "on the line");
            assertEquals(12, ((Text) lens.lookup("Text")).getSelectionEnd());
            touch(scene, MouseEvent.MOUSE_RELEASED, moved);
            assertNull(lens(scene), "gone at the lift");
        });
        hidePopups();

        FxTestToolkit.runAndWait(() -> field.positionCaret(4));
        FxTestToolkit.runAndWait(() -> {
            touch(scene, MouseEvent.MOUSE_PRESSED, at(field, 4));
            touch(scene, MouseEvent.MOUSE_RELEASED, at(field, 4));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(shownHandle(scene, "insertion").lookup(".knob"));
            touch(scene, MouseEvent.MOUSE_PRESSED, grab);
            FxTestToolkit.runLayoutPulse(scene);
            var lens = lens(scene);
            assertNotNull(lens, "over the insertion handle that is held still");
            assertEquals(at(field, 4).getX(), drawn(lens).getCenterX(), 1, "over the caret");
            assertEquals(line - 19, drawn(lens).getMaxY(), 1, "above the line");
            assertTrue(((Path) lens.lookup(".highlight")).getElements().isEmpty());
            assertFalse(((Path) lens.lookup(".caret")).getElements().isEmpty(), "the caret");
            assertTrue(lens.lookupAll(".knob").isEmpty(), "no knob");
            Point2D moved = grab.add(at(field, 8).getX() - at(field, 4).getX(), 12);
            touch(scene, MouseEvent.MOUSE_DRAGGED, moved);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(8, field.getCaretPosition());
            assertEquals(at(field, 8).getX(), drawn(lens).getCenterX(), 1, "follows the caret");
            assertEquals(line - 19, drawn(lens).getMaxY(), 1, "on the line");
            touch(scene, MouseEvent.MOUSE_RELEASED, moved);
            assertNull(lens(scene), "gone at the lift");
        });
        hidePopups();
    }

    // During a long press on the S20, android.widget.Magnifier is a box of 100 x 48 dp that is centered over the
    // finger and 19 dp above the middle of the line. It shows without an animation. On the S20 and the Android 16
    // phone it does not show while the finger holds still, or over the empty space after the text. Here it shows with
    // the first move.
    @FxTest
    public void androidMagnifierOverAHeldFinger() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = showInRoot(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> {
            var box = new VBox(field);
            box.setPadding(new Insets(150, 20, 20, 20));
            return box;
        }));
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(false));
        focus(field, 0);
        Point2D down = at(field, 9).add(0, 3);
        Point2D finger = at(field, 6).add(0, 3);
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, down));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> field.getSelection().getLength() > 0));
        FxTestToolkit.runAndWait(() -> {
            assertNull(lens(scene), "none over a finger that holds still");
            touch(scene, MouseEvent.MOUSE_DRAGGED, down.add(2, 1));
            assertNull(lens(scene), "nor one that only shakes");
            touch(scene, MouseEvent.MOUSE_DRAGGED, finger);
            FxTestToolkit.runLayoutPulse(scene);
            var lens = lens(scene);
            assertNotNull(lens, "with the first move");
            var text = (Text) field.lookup(".text");
            assertEquals(new IndexRange(4, 12), field.getSelection(), "the word");
            assertEquals(1, lens.getScaleX(), "at once");
            assertEquals(1, lens.getOpacity());
            var bounds = drawn(lens);
            assertEquals(100, bounds.getWidth(), 0.01);
            assertEquals(48, bounds.getHeight(), 0.01);
            assertEquals(16, ((Rectangle) lens.getChildrenUnmodifiable().get(0).getClip()).getArcWidth(), 0.01, "corners of 8 dp");
            double line = Nodes.getSceneBounds(text).getCenterY();
            assertEquals(finger.getX(), bounds.getCenterX(), 1, "over the finger");
            assertEquals(line - 19, bounds.getMaxY(), 1, "above the line");
            var copy = (Text) lens.lookup("Text");
            assertEquals(4, copy.getSelectionStart());
            assertEquals(12, copy.getSelectionEnd());
            assertFalse(((Path) lens.lookup(".highlight")).getElements().isEmpty(), "the highlight");
            assertEquals(1.25 * Nodes.getSceneBounds(text).getHeight(), Nodes.getSceneBounds(copy).getHeight(), 0.01, "magnified");
            Point2D drawn = copy.localToScene(text.sceneToLocal(new Point2D(finger.getX(), line)));
            assertEquals(bounds.getCenterX(), drawn.getX(), 1, "the text under the finger in the middle");
            assertEquals(bounds.getCenterY(), drawn.getY(), 1, "its line in the middle");
            assertEquals(bounds.getCenterY(), Nodes.getSceneBounds(copy).getCenterY(), 1, "where the copy draws it");
            // the finger leaves the line, but the lens stays above the line
            Point2D moved = at(field, 2).add(0, 40);
            touch(scene, MouseEvent.MOUSE_DRAGGED, moved);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(moved.getX(), drawn(lens).getCenterX(), 1, "with the finger sideways");
            assertEquals(line - 19, drawn(lens).getMaxY(), 1, "on the line");
            // the lens stays when the finger rests after a move, but hides over the empty space after the text
            touch(scene, MouseEvent.MOUSE_DRAGGED, moved.add(0.5, 0));
            assertSame(lens, lens(scene), "over the finger that rests again");
            Point2D beside = at(field, 12).add(60, 3);
            touch(scene, MouseEvent.MOUSE_DRAGGED, beside);
            assertEquals(new IndexRange(4, 12), field.getSelection());
            assertNull(lens(scene), "none over the empty space after the text");
            touch(scene, MouseEvent.MOUSE_DRAGGED, beside.add(40, 0));
            assertNull(lens(scene), "nor further on");
            touch(scene, MouseEvent.MOUSE_DRAGGED, finger);
            assertSame(lens, lens(scene), "back over the text");
            touch(scene, MouseEvent.MOUSE_RELEASED, finger);
            assertNull(lens(scene), "gone at the lift");
        });
        hidePopups();

        // a long press on the empty space after the text puts the caret at the end of the text
        focus(field, 0);
        Point2D after = at(field, 12).add(60, 3);
        FxTestToolkit.runAndWait(() -> touch(scene, MouseEvent.MOUSE_PRESSED, after));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> field.getCaretPosition() == 12));
        FxTestToolkit.runAndWait(() -> {
            assertNull(lens(scene), "none over the empty space");
            touch(scene, MouseEvent.MOUSE_DRAGGED, after.add(40, 0));
            assertEquals(12, field.getCaretPosition());
            assertNull(lens(scene), "nor while the finger moves there");
            touch(scene, MouseEvent.MOUSE_RELEASED, after.add(40, 0));
        });
        hidePopups();
    }

    // If a field is right below the status bar, the lens stays below the status bar and covers the line. The Magnifier
    // on Android stays inside the window in the same way.
    @FxTest
    public void magnifierStaysBelowTheStatusBar() throws Exception {
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(30, 0, 0, 0))));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
                var scene = showInRoot(platform, FxTestToolkit.runAndWait(() -> {
                    var box = new VBox(field);
                    box.setPadding(new Insets(34, 20, 20, 20));
                    return box;
                }));
                var root = FxTestToolkit.runAndWait(() -> (MobileRoot) scene.getRoot());
                select(field, 4, 8);
                FxTestToolkit.runAndWait(() -> {
                    Point2D grab = center(shownHandle(scene, "end").lookup(".knob"));
                    touch(scene, MouseEvent.MOUSE_PRESSED, grab);
                    FxTestToolkit.runLayoutPulse(scene);
                    FxTestToolkit.waitForIdle();
                    var lens = lens(scene);
                    assertNotNull(lens, platform.toString());
                    assertEquals(30, drawn(lens).getMinY(), 0.51, platform + " at the status bar's lower edge");
                    assertEquals(at(field, 8).getX(), drawn(lens).getCenterX(), 1, platform + " over the dragged end");
                    touch(scene, MouseEvent.MOUSE_RELEASED, grab);
                });
                hidePopups();
            }
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemSafeArea(null));
        }
    }

    // The lens is on a layer of the root. Without a root there is no lens, but text editing still works.
    @FxTest
    public void noMagnifierWithoutARoot() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
            var scene = show(platform, field);
            focus(field, 0);
            longPress(field, 8);
            drag(field, at(field, 2));
            release(field, at(field, 2));
            select(field, 4, 8);
            assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookup(".text-handle") == null), platform + " nor handles to drag");
            assertTrue(FxTestToolkit.runAndWait(() -> scene.getRoot().lookup(".text-magnifier") == null), platform.name());
            hidePopups();
        }
    }

    // In UITextField and UITextView on iOS 27, a tap never puts the caret inside a word. A tap on the first 12 to 16
    // pt of a word puts it at the start of the word, and a tap on the rest puts it at the end. A tap on a space puts
    // it at the start of the next word.
    @FxTest
    public void iosTapPutsTheCaretOnAWordsEnd() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace, I wrote"));
        show(MobileOs.IOS, field);
        focus(field, 0);
        // {index of a character, tap in px from the start of the character, expected caret}. Every tap is far away
        // from the tap before, so there are no double taps.
        int[][] taps = {
                {4, 5, 4}, {16, 5, 16}, {0, 4, 0}, {16, 20, 21}, {4, 17, 12}, {0, 17, 3}, {8, 0, 12}, {2, 3, 3}, {11, 3, 12},
                // the space before Lovelace
                {3, 2, 4},
                // punctuation and short words are split in the middle
                {12, 1, 12}, {4, 11, 4}, {12, 3, 13}, {0, 10, 0}, {14, 1, 14}, {5, 0, 4}, {14, 3, 15},
        };
        for (int[] tap : taps) {
            tap(field, at(field, tap[0]).add(tap[1], 0));
            assertEquals(new IndexRange(tap[2], tap[2]), FxTestToolkit.runAndWait(field::getSelection),
                    tap[1] + " px into the character at " + tap[0]);
        }
        // after the text
        tap(field, at(field, 21).add(60, 0));
        assertEquals(21, FxTestToolkit.runAndWait(field::getCaretPosition), "the end of the text");

        // a mouse puts the caret at the exact character, and so does a finger on Android or in a password
        FxTestToolkit.runAndWait(() -> {
            Point2D point = at(field, 9);
            click(field, MouseEvent.MOUSE_PRESSED, point);
            click(field, MouseEvent.MOUSE_RELEASED, point);
            assertEquals(9, field.getCaretPosition(), "a mouse");
        });
        var password = FxTestToolkit.runAndWait(() -> new PasswordField());
        FxTestToolkit.runAndWait(() -> password.setText("Ada Lovelace"));
        show(MobileOs.IOS, password);
        focus(password, 0);
        tap(password, at(password, 9));
        assertEquals(9, FxTestToolkit.runAndWait(password::getCaretPosition), "a password's characters");
        var android = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace, I wrote"));
        show(MobileOs.ANDROID, android);
        focus(android, 0);
        tap(android, at(android, 9));
        assertEquals(9, FxTestToolkit.runAndWait(android::getCaretPosition), "Android");
        hidePopups();

        // a word on the second line of an area
        var area = FxTestToolkit.runAndWait(() -> new TextArea("Several lines\nof text"));
        show(MobileOs.IOS, area);
        focus(area, 0);
        tap(area, at(area, 17).add(4, 0));
        assertEquals(17, FxTestToolkit.runAndWait(area::getCaretPosition), "the start of text");
        tap(area, at(area, 12).add(50, 0));
        assertEquals(13, FxTestToolkit.runAndWait(area::getCaretPosition), "after the first line");
        tap(area, at(area, 20).add(2, 0));
        assertEquals(21, FxTestToolkit.runAndWait(area::getCaretPosition), "its end");
    }

    private static ComboBox<String> editableComboBox() {
        var combo = new ComboBox<>(FXCollections.observableArrayList("Ada Lovelace", "Grace Hopper"));
        combo.setEditable(true);
        combo.setValue("Ada Lovelace");
        return combo;
    }

    private static Spinner<String> editableSpinner() {
        var spinner = new Spinner<String>(FXCollections.observableArrayList("Ada Lovelace", "Grace Hopper"));
        spinner.setEditable(true);
        return spinner;
    }

    private static void focus(TextInputControl control, int caret) {
        FxTestToolkit.runAndWait(() -> {
            control.requestFocus();
            control.positionCaret(caret);
        });
        FxTestToolkit.waitForEvents();
    }

    private static void select(TextInputControl control, int from, int to) {
        FxTestToolkit.runAndWait(() -> {
            control.requestFocus();
            control.selectRange(from, to);
        });
        FxTestToolkit.waitForEvents();
    }

    // the visible handle of the focused control
    private static Node shownHandle(Scene scene, String end) {
        return scene.getRoot().lookupAll(".text-handle." + end).stream().filter(Node::isVisible).findFirst().orElseThrow();
    }

    // the lens over the text, or null while the lens is hidden
    private static Region lens(Scene scene) {
        var lenses = ((MobileRoot) scene.getRoot()).getLayer(MobileRoot.Layer.MAGNIFIER).getNodes();
        return lenses.isEmpty() || !lenses.get(0).isVisible() ? null : (Region) lenses.get(0);
    }

    // the bounds of the lens as drawn, without the shadow
    private static Bounds drawn(Region lens) {
        double width = lens.getWidth() * lens.getScaleX();
        double height = lens.getHeight() * lens.getScaleY();
        return new BoundingBox(lens.getLayoutX() + lens.getTranslateX() + (lens.getWidth() - width) / 2,
                lens.getLayoutY() + lens.getTranslateY() + (lens.getHeight() - height) / 2, width, height);
    }

    // a page that counts how often it gets laid out
    private static final class Counting extends VBox {

        Counting(Node... children) {
            super(children);
        }

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        volatile int layouts;

    }

    // Holds a finger down until the long press starts. On iOS this waits for the lens, so the control needs a root.
    // Android shows nothing at that point, so this waits for the duration of a long press.
    private static void startLongPress(Scene scene, Node target, Point2D point) throws Exception {
        FxTestToolkit.runAndWait(() -> fire(target, MouseEvent.MOUSE_PRESSED, point));
        if (MobileTheme.getStylesheet(MobileOs.ANDROID).equals(scene.getUserAgentStylesheet())) {
            FxTestToolkit.waitFor(Gestures.LONG_PRESS);
        } else {
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> lens(scene) != null));
        }
        FxTestToolkit.waitForEvents();
    }

    // holds a finger down for the duration of a long press
    private static void longPress(TextInputControl control, int index) throws Exception {
        Point2D point = at(control, index);
        FxTestToolkit.runAndWait(() -> fire(control, MouseEvent.MOUSE_PRESSED, point));
        FxTestToolkit.waitFor(Gestures.LONG_PRESS);
        FxTestToolkit.waitForEvents();
    }

    // Replaces the clock that detects double taps with the returned value. The time stands still until the test
    // changes the value, so taps at the same place keep counting as double taps.
    private static long[] clock(TextInputControl control) {
        long[] nanos = {0};
        FxTestToolkit.runAndWait(() -> {
            var touch = switch (control.getSkin()) {
                case CaretTextFieldSkin skin -> skin.getTextTouch();
                case CaretTextAreaSkin skin -> skin.getTextTouch();
                default -> throw new IllegalArgumentException("no touch skin: " + control.getSkin());
            };
            touch.nanoTime = () -> nanos[0];
        });
        return nanos;
    }

    private static void tap(Node node, Point2D scene) {
        FxTestToolkit.runAndWait(() -> {
            fire(node, MouseEvent.MOUSE_PRESSED, scene);
            fire(node, MouseEvent.MOUSE_RELEASED, scene);
        });
        FxTestToolkit.waitForEvents();
    }

    private static void drag(Node node, Point2D scene) {
        FxTestToolkit.runAndWait(() -> fire(node, MouseEvent.MOUSE_DRAGGED, scene));
        FxTestToolkit.waitForEvents();
    }

    private static void release(Node node, Point2D scene) {
        FxTestToolkit.runAndWait(() -> fire(node, MouseEvent.MOUSE_RELEASED, scene));
        FxTestToolkit.waitForEvents();
    }

    // drags the touch target of the handle by the distance between the two points
    private static void dragHandle(TextInputControl control, String end, Point2D from, Point2D to) {
        FxTestToolkit.runAndWait(() -> {
            var handle = control.getScene().getRoot().lookup(".text-handle." + end);
            assertTrue(handle.isVisible(), end + " handle shown");
            var target = handle.lookup(".target");
            Point2D grab = center(target);
            Point2D moved = grab.add(to.subtract(from));
            fire(target, MouseEvent.MOUSE_PRESSED, grab);
            fire(target, MouseEvent.MOUSE_DRAGGED, grab.midpoint(moved));
            fire(target, MouseEvent.MOUSE_DRAGGED, moved);
            fire(target, MouseEvent.MOUSE_RELEASED, moved);
        });
        FxTestToolkit.waitForEvents();
    }

    // Whether the click after a press and release reaches a filter on the scene. The keyboard bridge uses such a
    // filter to open the keyboard again.
    private static boolean clickReachesScene(Node target, Point2D scene) {
        return FxTestToolkit.runAndWait(() -> {
            var reached = new boolean[1];
            EventHandler<MouseEvent> handler = event -> reached[0] = true;
            target.getScene().addEventFilter(MouseEvent.MOUSE_CLICKED, handler);
            try {
                fire(target, MouseEvent.MOUSE_CLICKED, scene);
            } finally {
                target.getScene().removeEventFilter(MouseEvent.MOUSE_CLICKED, handler);
            }
            return reached[0];
        });
    }

    // the bar of the edit menu in a Popup or on the menu layer of a root, or null while the menu is hidden
    private static Node textMenu() {
        for (Window window : Window.getWindows()) {
            if (window.isShowing() && window.getScene() != null && window.getScene().getRoot().lookup(".text-menu") instanceof Node bar) {
                return bar;
            }
        }
        return null;
    }

    // The visible items of the edit menu, or an empty list while the menu is hidden. The overflow button on Android is
    // listed as "more".
    private static List<String> menuItems() {
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> textMenu() instanceof Parent bar ? bar.getChildrenUnmodifiable().stream()
                .filter(node -> node instanceof Label && node.isVisible())
                .map(node -> node.getStyleClass().contains("more") ? "more" : ((Label) node).getText())
                .toList() : List.<String>of());
    }

    // Waits until the menu shows. For example, after a tap on the caret iOS first waits for a possible double tap.
    private static void awaitMenu() throws Exception {
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> textMenu() != null));
        // the menu gets its position after the layout of the pulse in which it shows
        FxTestToolkit.waitForEvents();
    }

    private static void tapItem(String text) {
        try {
            awaitMenu();
        } catch (Exception e) {
            throw new AssertionError("no menu with " + text, e);
        }
        var item = FxTestToolkit.runAndWait(() -> {
            if (textMenu() instanceof Parent bar) {
                for (Node node : bar.getChildrenUnmodifiable()) {
                    if (node instanceof Label label && label.isVisible() && text.equals(label.getText())) {
                        return label;
                    }
                }
            }
            throw new AssertionError("no " + text + " in " + menuItems());
        });
        tap(item, FxTestToolkit.runAndWait(() -> center(item)));
    }

    // The point in the scene at the leading edge of a character and in the middle of the line. An index at the end of
    // the text returns the trailing edge of the last character.
    private static Point2D at(TextInputControl control, int index) {
        return FxTestToolkit.runAndWait(() -> {
            int length = control.getLength();
            if (length == 0) {
                return control.localToScene(control.snappedLeftInset() + 1, control.getHeight() / 2);
            }
            int character = Math.min(index, length - 1);
            var parts = (Bounds[]) control.queryAccessibleAttribute(AccessibleAttribute.BOUNDS_FOR_RANGE, character, character);
            Bounds screen = parts[0];
            double x = index >= length ? screen.getMaxX() : screen.getMinX();
            return control.localToScene(control.screenToLocal(x, screen.getCenterY()));
        });
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    // fires a mouse event on the node that is marked as synthesized, like the ones that JavaFX creates from touch
    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene) {
        double x = scene.getX(), y = scene.getY();
        var window = target.getScene().getWindow();
        double screenX = x + window.getX() + target.getScene().getX();
        double screenY = y + window.getY() + target.getScene().getY();
        Event.fireEvent(target, new MouseEvent(type, x, y, screenX, screenY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                new PickResult(target, x, y)));
    }

    // fires an event from a real mouse, which is not synthesized from touch
    private static void click(Node target, EventType<MouseEvent> type, Point2D scene) {
        double x = scene.getX(), y = scene.getY();
        var window = target.getScene().getWindow();
        Event.fireEvent(target, new MouseEvent(type, x, y, x + window.getX() + target.getScene().getX(), y + window.getY() + target.getScene().getY(),
                MouseButton.PRIMARY, 1, false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, false, false, false,
                new PickResult(target, x, y)));
    }

    // sends a finger event through the scene like glass does, so the scene picks the target
    private static void touch(Scene scene, EventType<MouseEvent> type, Point2D at) {
        if (type == MouseEvent.MOUSE_PRESSED) {
            FakeTouch.press(scene, at.getX(), at.getY());
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            FakeTouch.moveTo(scene, at.getX(), at.getY());
        } else {
            FakeTouch.release(scene, at.getX(), at.getY());
        }
    }

    private static void touchReleased(Node target, Point2D scene) {
        var window = target.getScene().getWindow();
        double screenX = scene.getX() + window.getX() + target.getScene().getX();
        double screenY = scene.getY() + window.getY() + target.getScene().getY();
        var point = new TouchPoint(1, TouchPoint.State.RELEASED, scene.getX(), scene.getY(), screenX, screenY, target,
                new PickResult(target, scene.getX(), scene.getY()));
        Event.fireEvent(target, new TouchEvent(TouchEvent.TOUCH_RELEASED, point, List.of(point), 1, false, false, false, false));
    }

    private static void putClipboard(String text) {
        if (text == null) {
            Clipboard.getSystemClipboard().clear();
            return;
        }
        var content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static Scene show(MobileOs platform, Node... controls) throws Exception {
        var root = FxTestToolkit.runAndWait(() -> new VBox(16, controls));
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(root, WIDTH, 400);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            created.getPreferences().setColorScheme(ColorScheme.LIGHT);
            created.getPreferences().setReducedMotion(true);
            return created;
        }, WIDTH, 400);
        FxTestToolkit.waitForEvents();
        return scene;
    }

    // shows the content in a MobileRoot like in an app, which adds the layer for the text handles
    private static Scene showInRoot(MobileOs platform, Node content) throws Exception {
        return showInRoot(platform, content, WIDTH);
    }

    private static Scene showInRoot(MobileOs platform, Node content, double width) throws Exception {
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new MobileRoot(content), width, 400);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            created.getPreferences().setColorScheme(ColorScheme.LIGHT);
            return created;
        }, width, 400);
        // Set after the scene is shown. If an earlier test installed MobileTheme, the theme sets the preference of the
        // platform when the scene shows.
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        FxTestToolkit.waitForEvents();
        return scene;
    }

    private static String saved;
    // [px] the width of the S20 (360 dp), so all four items of the edit menu on Android fit in one row
    private static final double WIDTH = 360;
    // longer than the 300 ms that a double tap may take from one tap to the next
    private static final long LATER_TAP_NANOS = 400_000_000L;
    // [px] how much of the scene is covered by the keyboard, out of 400 px
    private static final double KEYBOARD = 150;

}
