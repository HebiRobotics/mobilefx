package us.hebi.mobile.ui.sampler;

import com.sun.javafx.scene.SceneHelper;
import javafx.animation.Interpolator;
import javafx.application.Application;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.ListItem;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.controls.TestFx;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The overlays of the "Stacked overlays" demo with a focused field while the phone's keyboard comes up, the demo open
 * full screen over its page in the phone sampler's frame, whose root covers the whole screen.
 * The keyboard moves with motion on, as the phone sends it to the root. The root stays where it is, the
 * sheet, the dialog's field and buttons and the side sheet's body end above the keyboard, the page keeps its top
 * bar, and everything is back in its place once the keyboard has gone. For a field of the "Keyboard pan" page,
 * which cannot scroll, the Galaxy S20 moves the page up with its bars as its window pans, the iPhone nothing,
 * and the field has the focus back from a sheet or dialog over it, on the S20 without the keyboard. An alert
 * on the S20 leaves the field its focus, the keyboard up and the page panned.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PhoneKeyboardOverlaysTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @TestFx
    public void sheetStaysAboveTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Stacked overlays");
            var open = sampler.openAndFocus("Sheet with field", ".overlay .sheet-scroll");
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var sheet = bounds(sampler.root.lookup(".overlay .sheet-scroll"));
                // its padding for the home indicator goes under the keyboard
                double homeIndicator = ((Region) sampler.root.lookup(".overlay .bottom-sheet")).snappedBottomInset();
                assertTrue(sheet.getMinY() >= phone.safeArea.getTop() && sheet.getMaxY() - homeIndicator <= phone.keyboardTop(),
                        phone + " sheet between the status bar and the keyboard " + sheet);
                var field = bounds(sampler.field(".overlay"));
                assertTrue(field.getMinY() >= sheet.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the sheet above the keyboard " + field);
            });
            sampler.hideKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(open, bounds(sampler.root.lookup(".overlay .sheet-scroll")), phone + " back down"));
        }
    }

    @TestFx
    public void dialogStaysAboveTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Stacked overlays");
            var open = sampler.openAndFocus("Dialog with field", ".scene-dialog .dialog-pane");
            FxPlatform.runAndWait(() -> {
                var title = bounds(sampler.root.lookup(".scene-dialog .header-panel .label"));
                var field = bounds(sampler.field(".scene-dialog"));
                assertTrue(field.getMinY() >= title.getMaxY(), phone + " field below the title " + field + " under " + title);
                assertTrue(field.getMinX() > open.getMinX() && field.getMaxX() < open.getMaxX(), phone + " inside the card's sides " + field);
            });
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var card = bounds(sampler.root.lookup(".scene-dialog .dialog-pane"));
                assertEquals(open.getHeight(), card.getHeight(), phone + " card keeps its height");
                assertTrue(card.getMinY() < open.getMinY() && card.getMaxY() <= phone.keyboardTop(), phone + " whole card up, above the keyboard " + card);
                assertTrue(card.getMinY() >= phone.safeArea.getTop(), phone + " card below the status bar " + card);
                var field = bounds(sampler.field(".scene-dialog"));
                assertTrue(field.getMinY() >= card.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the card above the keyboard " + field);
                for (Node button : sampler.root.lookupAll(".scene-dialog .button-bar .button")) {
                    assertTrue(bounds(button).getMinY() >= field.getMaxY() && bounds(button).getMaxY() <= card.getMaxY(),
                            phone + " button below the field, in the card " + bounds(button));
                }
            });
            sampler.hideKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(open, bounds(sampler.root.lookup(".scene-dialog .dialog-pane")), phone + " back down"));
        }
    }

    @TestFx
    public void sideSheetEndsAtTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Stacked overlays");
            var open = sampler.openAndFocus("Side sheet", ".side-sheet .body");
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var body = bounds(sampler.root.lookup(".side-sheet .body"));
                assertEquals(phone.safeArea.getTop(), body.getMinY(), phone + " body from the status bar");
                assertEquals(phone.keyboardTop(), body.getMaxY(), 0.5, phone + " to the keyboard");
                var field = bounds(sampler.field(".side-sheet"));
                assertTrue(field.getMinY() >= body.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the body above the keyboard " + field);
            });
            sampler.hideKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(open, bounds(sampler.root.lookup(".side-sheet .body")), phone + " back down"));
        }
    }

    // The S20's window pans by just enough that the focused field's bottom sits on the keyboard, top bar and tab bar
    // included, and back when the keyboard goes or a field above it takes the focus
    @TestFx
    public void androidPansAPageThatCannotScroll() throws Exception {
        var phone = Phone.GALAXY_S20;
        var sampler = new PhoneSampler(phone, "Keyboard pan");
        var frame = FxPlatform.runAndWait(() -> sampler.shell.lookup(".frame"));
        var bar = FxPlatform.runAndWait(() -> sampler.shell.getCurrentPage().getTopAppBar());
        var tabs = FxPlatform.runAndWait(() -> sampler.shell.lookup(".tab-bar"));
        var note = sampler.focus("Note");
        var rest = FxPlatform.runAndWait(() -> bounds(note));
        var barRest = FxPlatform.runAndWait(() -> bounds(bar));
        var tabsRest = FxPlatform.runAndWait(() -> bounds(tabs));
        double overlap = rest.getMaxY() - phone.keyboardTop();
        assertTrue(overlap > 0 && rest.getMaxY() <= tabsRest.getMinY(), phone + " field on the page, where the keyboard will be " + rest);

        sampler.showKeyboard();
        FxPlatform.runAndWait(() -> {
            sampler.assertRootsInPlace();
            assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " up by what the keyboard covered of the field");
            assertEquals(phone.keyboardTop(), bounds(note).getMaxY(), 0.01, phone + " field's bottom on the keyboard");
            assertEquals(barRest.getMinY() - overlap, bounds(bar).getMinY(), 0.01, phone + " top bar along");
            // the page keeps its height and nothing pads it, so the tab bar comes along as the window's own would
            assertEquals(tabsRest.getMinY() - overlap, bounds(tabs).getMinY(), 0.01, phone + " tab bar along");
            assertTrue(bounds(tabs).getMinY() >= phone.keyboardTop(), phone + " tab bar under the keyboard " + bounds(tabs));
        });

        // The keyboard stays up for the next field, which is above it, and a touch on the panned field is the field's
        // (part 23: the sampler's bar took it)
        var name = FxPlatform.runAndWait(() -> {
            var field = sampler.root.lookupAll(".text-field").stream().map(TextField.class::cast)
                    .filter(each -> "Name".equals(each.getPromptText())).findFirst().orElseThrow();
            var shown = bounds(field);
            assertTrue(shown.getMinY() > phone.safeArea.getTop() && shown.getMinY() < barRest.getMaxY(), phone + " Name panned over the top bar's place " + shown);
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                SceneHelper.processMouseEvent(field.getScene(), new MouseEvent(type, shown.getCenterX(), shown.getCenterY(),
                        shown.getCenterX(), shown.getCenterY(), MouseButton.PRIMARY, 1, false, false, false, false,
                        type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
            }
            assertSame(field, field.getScene().getFocusOwner(), phone + " a touch on Name focuses it");
            return field;
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> frame.getTranslateY() == 0));
        FxPlatform.runAndWait(() -> {
            assertEquals(barRest.getMinY(), bounds(bar).getMinY(), phone + " top bar back");
            assertTrue(bounds(name).getMaxY() <= phone.keyboardTop(), phone + " needs no pan " + bounds(name));
        });
        sampler.focus("Note");
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> Math.abs(frame.getTranslateY() + overlap) < 0.01));

        sampler.hideKeyboard();
        FxPlatform.runAndWait(() -> {
            assertEquals(0, frame.getTranslateY(), phone + " back down");
            assertEquals(rest, bounds(note), phone + " back down");
            assertEquals(tabsRest, bounds(tabs), phone + " back down");
        });

        sampler.focus("Name");
        sampler.showKeyboard();
        FxPlatform.runAndWait(() -> {
            sampler.assertRootsAndPageInPlace();
            assertEquals(0, frame.getTranslateY(), phone + " no pan for a field above the keyboard");
        });
    }

    // a page that scrolls is lifted and scrolls its field above the keyboard, and UIKit moves nothing
    @TestFx
    public void scrollingPageAndIosDoNotPan() throws Exception {
        var scrolling = new PhoneSampler(Phone.GALAXY_S20, "Shell");
        FxPlatform.runAndWait(() -> {
            scrolling.shell.lookupAll(".tab-bar .tab").stream().filter(tab -> "Large title".equals(((Label) tab.lookup(".label")).getText()))
                    .findFirst().orElseThrow().executeAccessibleAction(AccessibleAction.FIRE);
            FxPlatform.finishTransitions();
        });
        var scrolled = scrolling.focus("Note");
        scrolling.showKeyboard();
        FxPlatform.runAndWait(() -> {
            scrolling.assertRootsAndPageInPlace();
            assertEquals(0, scrolling.shell.lookup(".frame").getTranslateY(), scrolling.phone + " a page that scrolls");
            assertTrue(bounds(scrolled).getMaxY() <= scrolling.phone.keyboardTop(), scrolling.phone + " scrolled above the keyboard " + bounds(scrolled));
        });

        var ios = new PhoneSampler(Phone.IPHONE_14_PRO, "Keyboard pan");
        var covered = ios.focus("Note");
        ios.showKeyboard();
        FxPlatform.runAndWait(() -> {
            ios.assertRootsAndPageInPlace();
            assertEquals(0, ios.shell.lookup(".frame").getTranslateY(), ios.phone.name());
            assertTrue(bounds(covered).getMaxY() > ios.phone.keyboardTop(), ios.phone + " field stays under the keyboard " + bounds(covered));
        });
    }

    // MaterialAlertDialog without a field leaves the IME up and the window panned (S20): the field keeps the focus
    // while the alert shows above the keyboard and after OK, and the platform library hears of no focus change
    @TestFx
    public void androidAlertLeavesTheKeyboardAndThePan() throws Exception {
        var phone = Phone.GALAXY_S20;
        var sampler = new PhoneSampler(phone, "Keyboard pan");
        var frame = FxPlatform.runAndWait(() -> sampler.shell.lookup(".frame"));
        var withoutKeyboard = new ArrayList<Node>();
        FxPlatform.runAndWait(() -> MobileTheme.setSystemFocusWithoutKeyboard(node -> {
            withoutKeyboard.add(node);
            node.requestFocus();
        }));
        try {
            var note = sampler.focus("Note");
            double overlap = FxPlatform.runAndWait(() -> bounds(note).getMaxY()) - phone.keyboardTop();
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " panned for the field"));

            FxPlatform.runAndWait(() -> tap(row(sampler.root, "Dialog")));
            FxPlatform.waitForEvents();
            // it scales and fades in by itself
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> {
                var card = sampler.root.lookup(".scene-dialog .dialog-pane");
                return card.getScaleY() == 1 && card.getOpacity() == 1;
            }));
            FxPlatform.runAndWait(() -> {
                assertSame(note, note.getScene().getFocusOwner(), phone + " field keeps the focus under the alert");
                sampler.assertRootsInPlace();
                assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " page stays panned");
                var card = bounds(sampler.root.lookup(".scene-dialog .dialog-pane"));
                var ok = bounds(sampler.root.lookup(".scene-dialog .button-bar .button"));
                assertTrue(card.getMinY() >= phone.safeArea.getTop() && card.getMaxY() <= phone.keyboardTop(), phone + " card between the status bar and the keyboard " + card);
                assertTrue(ok.getMaxY() <= card.getMaxY(), phone + " OK in the card " + ok + " in " + card);
                for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                    SceneHelper.processMouseEvent(note.getScene(), new MouseEvent(type, ok.getCenterX(), ok.getCenterY(),
                            ok.getCenterX(), ok.getCenterY(), MouseButton.PRIMARY, 1, false, false, false, false,
                            type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
                }
                assertSame(note, note.getScene().getFocusOwner(), phone + " a press on OK leaves the focus");
            });
            // it fades out by itself
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> sampler.root.lookup(".scene-dialog") == null));
            FxPlatform.runAndWait(() -> {
                assertSame(note, note.getScene().getFocusOwner(), phone + " after OK");
                assertEquals(List.of(), withoutKeyboard, phone + " no focus change for the platform library");
                sampler.assertRootsInPlace();
                assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " still panned");
                assertEquals(phone.keyboardTop(), bounds(note).getMaxY(), 0.01, phone + " field's bottom on the keyboard");
            });
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.setSystemFocusWithoutKeyboard(null));
        }
    }

    // A tap on a row leaves the focus with the field, the sheet or dialog takes it and gives it back when it closes:
    // on the S20 through the app's hook into the platform library, which leaves the keyboard down until a tap on the
    // field, on the iPhone as any focus, which brings the keyboard back. The S20's alert never takes it.
    @TestFx
    public void focusComesBackToTheFieldUnderASheet() throws Exception {
        for (Phone phone : Phone.values()) {
            for (String overlay : phone.platform == MobileOs.ANDROID ? new String[]{"Sheet"} : new String[]{"Sheet", "Dialog"}) {
                var sampler = new PhoneSampler(phone, "Keyboard pan");
                var withoutKeyboard = new ArrayList<Node>();
                FxPlatform.runAndWait(() -> MobileTheme.setSystemFocusWithoutKeyboard(node -> {
                    withoutKeyboard.add(node);
                    node.requestFocus();
                }));
                try {
                    var note = sampler.focus("Note");
                    sampler.showKeyboard();
                    FxPlatform.runAndWait(() -> tap(row(sampler.root, overlay)));
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> assertNotSame(note, note.getScene().getFocusOwner(), phone + " " + overlay + " took the focus"));
                    // the keyboard goes with the field's focus
                    sampler.hideKeyboard();
                    FxPlatform.runAndWait(() -> {
                        assertTrue(sampler.root.back(), phone + " " + overlay);
                        FxPlatform.finishTransitions();
                    });
                    // a dialog fades out by itself
                    FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> note.getScene().getFocusOwner() == note));
                    FxPlatform.runAndWait(() -> {
                        assertEquals(phone.platform == MobileOs.ANDROID ? List.of(note) : List.of(), withoutKeyboard, phone + " " + overlay);
                        assertEquals(0, sampler.shell.lookup(".frame").getTranslateY(), phone + " " + overlay + " page in place");
                    });
                } finally {
                    FxPlatform.runAndWait(() -> MobileTheme.setSystemFocusWithoutKeyboard(null));
                }
            }
        }
    }

    // The library's dismissal where nothing scrolls (fable-decisions-5, 6a): a tap beside the controls takes the focus
    // from the field, which hides the keyboard, a drag there keeps it as a drag on a page that scrolls does
    @TestFx
    public void tapBesideTheRowsHidesTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Keyboard pan");
            var note = sampler.focus("Note");
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                var scene = note.getScene();
                double x = phone.width / 2, y = bounds(row(sampler.root, "Dialog")).getMaxY() + 60;
                assertTrue(y < bounds(note).getMinY() && y < phone.keyboardTop(), phone + " between the rows and Note " + y);
                touch(scene, MouseEvent.MOUSE_PRESSED, x, y);
                for (int dy = 10; dy <= 40; dy += 10) {
                    touch(scene, MouseEvent.MOUSE_DRAGGED, x, y - dy);
                }
                touch(scene, MouseEvent.MOUSE_RELEASED, x, y - 40);
                assertSame(note, scene.getFocusOwner(), phone + " a drag keeps the focus");
                touch(scene, MouseEvent.MOUSE_PRESSED, x, y);
                touch(scene, MouseEvent.MOUSE_RELEASED, x, y);
                assertSame(sampler.shell, scene.getFocusOwner(), phone + " a tap takes it");
                note.requestFocus();
                var row = bounds(row(sampler.root, "Sheet"));
                touch(scene, MouseEvent.MOUSE_PRESSED, row.getCenterX(), row.getCenterY());
                touch(scene, MouseEvent.MOUSE_RELEASED, row.getCenterX(), row.getCenterY());
                assertNotNull(sampler.root.lookup(".overlay .sheet-scroll"), phone + " a tap on a row is the row's");
            });
        }
    }

    // The "Edit menu" page in Sampler's scroll, whose pane takes the focus at a tap beside the field
    @TestFx
    public void tapBesideAFieldInTheScrollHidesTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var scroll = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(phone.platform);
                var page = new StackPane(SamplerPages.all().stream().filter(sample -> sample.getName().equals("Edit menu"))
                        .findFirst().orElseThrow().create());
                var pane = new ScrollPane(page);
                pane.setFitToWidth(true);
                return pane;
            });
            var scene = FxPlatform.showScene(() -> new Scene(new MobileRoot(scroll)), phone.width, phone.height);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var field = (TextField) scroll.lookup(".text-field");
                var area = (TextArea) scroll.lookup(".text-area");
                field.requestFocus();
                var at = bounds(field);
                touch(scene, MouseEvent.MOUSE_PRESSED, at.getMaxX() + 8, at.getCenterY());
                touch(scene, MouseEvent.MOUSE_RELEASED, at.getMaxX() + 8, at.getCenterY());
                assertSame(scroll, scene.getFocusOwner(), phone + " a tap beside the field takes the focus");
                field.requestFocus();
                var text = bounds(area);
                touch(scene, MouseEvent.MOUSE_PRESSED, text.getCenterX(), text.getMinY() + 40);
                touch(scene, MouseEvent.MOUSE_RELEASED, text.getCenterX(), text.getMinY() + 40);
                assertSame(area, scene.getFocusOwner(), phone + " a tap on the text area focuses it");
            });
        }
    }

    // Sampler's scene with the demo's page in the phone's theme: its root as the scene's, with the bar and after it
    // the page between the system's bars as that root's content, and the demo open full screen over it
    private static final class PhoneSampler {

        PhoneSampler(Phone phone, String page) throws Exception {
            this.phone = phone;
            var sample = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(phone.platform);
                MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(phone.safeArea));
                return SamplerPages.all().stream().filter(each -> each.getName().equals(page)).findFirst().orElseThrow();
            });
            var intro = FxPlatform.runAndWait(sample::create);
            root = FxPlatform.runAndWait(() -> new MobileRoot());
            FxPlatform.showScene(() -> {
                var bar = new Region();
                bar.setMinHeight(phone.pageTop - phone.safeArea.getTop());
                var frame = new BorderPane();
                SamplerPages.padPhoneFrame(frame, new SimpleObjectProperty<>(phone.safeArea));
                frame.setTop(bar);
                frame.setCenter(new ScrollPane(intro));
                root.setContent(frame);
                return new Scene(root);
            }, phone.width, phone.height);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> sample.openDemo(intro));
            FxPlatform.finishTransitions();
            FxPlatform.waitForEvents();
            shell = FxPlatform.runAndWait(() -> (Shell) root.lookup(".full-screen-cover .shell"));
        }

        // taps the row, lets the overlay come in and focuses its field as a tap on it does
        Bounds openAndFocus(String row, String selector) throws Exception {
            FxPlatform.runAndWait(() -> tap(row(root, row)));
            FxPlatform.waitForEvents();
            FxPlatform.finishTransitions();
            // a dialog scales and fades in by itself
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> {
                var shown = root.lookup(selector);
                return shown.getScaleY() == 1 && shown.getOpacity() == 1;
            }));
            FxPlatform.waitForEvents();
            return FxPlatform.runAndWait(() -> {
                assertEquals(0, bounds(shell).getMinY(), phone + " demo from the screen's top");
                assertEquals(phone.height, bounds(shell).getMaxY(), phone + " to the screen's bottom");
                root.lookup(selector).getParent().lookup(".text-field").requestFocus();
                return bounds(root.lookup(selector));
            });
        }

        void showKeyboard() throws Exception {
            moveKeyboard(phone.keyboard);
        }

        void hideKeyboard() throws Exception {
            moveKeyboard(0);
        }

        // as the host passes the system's animation on to the root, until it is over
        private void moveKeyboard(double height) throws Exception {
            double covered = height;
            FxPlatform.runAndWait(() -> root.applyKeyboard(height, KEYBOARD_DURATION, phone.keyboardCurve));
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() ->
                    height > 0 ? root.getKeyboard() >= covered : root.getKeyboard() == 0));
            FxPlatform.waitForEvents();
        }

        TextField field(String overlay) {
            var field = (TextField) root.lookup(overlay + " .text-field");
            assertSame(field, field.getScene().getFocusOwner(), phone + " field keeps the focus");
            return field;
        }

        // the page's field with the prompt text, focused as a tap on it does
        TextField focus(String prompt) {
            return FxPlatform.runAndWait(() -> {
                var field = root.lookupAll(".text-field").stream().map(TextField.class::cast)
                        .filter(each -> prompt.equals(each.getPromptText())).findFirst().orElseThrow();
                field.requestFocus();
                assertSame(field, field.getScene().getFocusOwner(), phone + " " + prompt);
                return field;
            });
        }

        void assertRootsAndPageInPlace() {
            assertRootsInPlace();
            assertEquals(0, bounds(shell.getCurrentPage().getTopAppBar()).getMinY(), phone + " top bar stays at the screen's top");
        }

        // neither the root nor the demo grows below the scene for the page, which cannot shrink above the keyboard
        void assertRootsInPlace() {
            assertEquals(0, bounds(root).getMinY(), phone + " sampler's root from the screen's top");
            assertEquals(phone.height, bounds(root).getMaxY(), phone + " to its end");
            assertEquals(phone.keyboard, root.getKeyboard(), phone + " keyboard over the sampler's root");
            assertEquals(0, bounds(shell).getMinY(), phone + " demo from the screen's top");
            assertEquals(phone.height, bounds(shell).getMaxY(), phone + " demo to the screen's bottom");
        }

        final Phone phone;
        // the phone sampler's, which shows the demo's overlays too
        final MobileRoot root;
        // the demo's, open over the page
        final Shell shell;

    }

    private static ListItem row(Node content, String title) {
        return content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                .filter(row -> title.equals(row.getTitle())).findFirst().orElseThrow();
    }

    private static Bounds bounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static void tap(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED));
    }

    // a finger at the scene's point, synthesized and picked as JavaFX does for touch
    private static void touch(Scene scene, EventType<MouseEvent> type, double x, double y) {
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1, false, false, false, false,
                type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // synthesized, as JavaFX makes them from touch
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null);
    }

    private static final Duration KEYBOARD_DURATION = Duration.millis(250);

    // A phone in points or dp: its screen, what the system bars cover of it, where the phone sampler's page begins
    // below its bar, and its keyboard's overlap of the screen with the curve the platform library reports
    private enum Phone {

        // one row of the page picker and the settings button, the page as measured on the phone (sampler dc75085)
        IPHONE_14_PRO(MobileOs.IOS, 393, 852, 59, 34, 119, 336, Interpolator.SPLINE(0.38, 0.7, 0.125, 1)),
        // with the navigation bar of three buttons, the page as measured on the phone (sampler dc75085), the keyboard
        // as measured in part 17
        GALAXY_S20(MobileOs.ANDROID, 360, 800, 24, 48, 98, 342, Interpolator.SPLINE(0.2, 0, 0, 1));

        Phone(MobileOs platform, double width, double height, double statusBar, double navigationBar, double pageTop,
              double keyboard, Interpolator keyboardCurve) {
            this.platform = platform;
            this.width = width;
            this.height = height;
            this.safeArea = new Insets(statusBar, 0, navigationBar, 0);
            this.pageTop = pageTop;
            this.keyboard = keyboard;
            this.keyboardCurve = keyboardCurve;
        }

        double keyboardTop() {
            return height - keyboard;
        }

        final MobileOs platform;
        final double width;
        final double height;
        final Insets safeArea;
        final double pageTop;
        final double keyboard;
        final Interpolator keyboardCurve;

    }

}
