package us.hebi.mobilefx.sampler;

import javafx.animation.Interpolator;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The overlays of the "Stacked overlays" demo while the system keyboard comes up for a focused field. The demo is open
 * in full screen in the frame of the phone sampler, whose root covers the whole screen. The keyboard moves with an
 * animation as on the phone. The root and the top bar of the page stay where they are. The sheet, the field and buttons
 * of the dialog, and the body of the side sheet end above the keyboard. Everything is back in place once the keyboard
 * is gone.
 * <p>
 * The "Keyboard pan" page cannot scroll. If the keyboard covers a field, the Galaxy S20 moves the page up together with
 * the bars like a native window that pans, and the iPhone does not move anything. A sheet or dialog returns the focus
 * to the field, but on the S20 without the keyboard. An alert on the S20 keeps the focus in the field, the keyboard
 * open, and the page panned.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PhoneKeyboardOverlaysTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemSafeArea(null));
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void sheetStaysAboveTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Stacked overlays");
            var open = sampler.openAndFocus("Sheet with field", ".overlay .sheet-scroll");
            sampler.showKeyboard();
            FxTestToolkit.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var sheet = Nodes.getSceneBounds(sampler.root.lookup(".overlay .sheet-scroll"));
                // its padding for the home indicator goes under the keyboard
                double homeIndicator = ((Region) sampler.root.lookup(".overlay .bottom-sheet")).snappedBottomInset();
                assertTrue(sheet.getMinY() >= phone.safeArea.getTop() && sheet.getMaxY() - homeIndicator <= phone.keyboardTop(),
                        phone + " sheet between the status bar and the keyboard " + sheet);
                var field = Nodes.getSceneBounds(sampler.field(".overlay"));
                assertTrue(field.getMinY() >= sheet.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the sheet above the keyboard " + field);
            });
            sampler.hideKeyboard();
            FxTestToolkit.runAndWait(() -> assertEquals(open, Nodes.getSceneBounds(sampler.root.lookup(".overlay .sheet-scroll")), phone + " back down"));
        }
    }

    @FxTest
    public void dialogStaysAboveTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Stacked overlays");
            var open = sampler.openAndFocus("Dialog with field", ".scene-dialog .dialog-pane");
            FxTestToolkit.runAndWait(() -> {
                var title = Nodes.getSceneBounds(sampler.root.lookup(".scene-dialog .header-panel .label"));
                var field = Nodes.getSceneBounds(sampler.field(".scene-dialog"));
                assertTrue(field.getMinY() >= title.getMaxY(), phone + " field below the title " + field + " under " + title);
                assertTrue(field.getMinX() > open.getMinX() && field.getMaxX() < open.getMaxX(), phone + " inside the card's sides " + field);
            });
            sampler.showKeyboard();
            FxTestToolkit.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var card = Nodes.getSceneBounds(sampler.root.lookup(".scene-dialog .dialog-pane"));
                assertEquals(open.getHeight(), card.getHeight(), phone + " card keeps its height");
                assertTrue(card.getMinY() < open.getMinY() && card.getMaxY() <= phone.keyboardTop(), phone + " whole card up, above the keyboard " + card);
                assertTrue(card.getMinY() >= phone.safeArea.getTop(), phone + " card below the status bar " + card);
                var field = Nodes.getSceneBounds(sampler.field(".scene-dialog"));
                assertTrue(field.getMinY() >= card.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the card above the keyboard " + field);
                for (Node button : sampler.root.lookupAll(".scene-dialog .button-bar .button")) {
                    assertTrue(Nodes.getSceneBounds(button).getMinY() >= field.getMaxY() && Nodes.getSceneBounds(button).getMaxY() <= card.getMaxY(),
                            phone + " button below the field, in the card " + Nodes.getSceneBounds(button));
                }
            });
            sampler.hideKeyboard();
            FxTestToolkit.runAndWait(() -> assertEquals(open, Nodes.getSceneBounds(sampler.root.lookup(".scene-dialog .dialog-pane")), phone + " back down"));
        }
    }

    @FxTest
    public void sideSheetEndsAtTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Stacked overlays");
            var open = sampler.openAndFocus("Side sheet", ".side-sheet .body");
            sampler.showKeyboard();
            FxTestToolkit.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var body = Nodes.getSceneBounds(sampler.root.lookup(".side-sheet .body"));
                assertEquals(phone.safeArea.getTop(), body.getMinY(), phone + " body from the status bar");
                assertEquals(phone.keyboardTop(), body.getMaxY(), 0.5, phone + " to the keyboard");
                var field = Nodes.getSceneBounds(sampler.field(".side-sheet"));
                assertTrue(field.getMinY() >= body.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the body above the keyboard " + field);
            });
            sampler.hideKeyboard();
            FxTestToolkit.runAndWait(() -> assertEquals(open, Nodes.getSceneBounds(sampler.root.lookup(".side-sheet .body")), phone + " back down"));
        }
    }

    // The S20 moves the page up just enough that the bottom of the focused field is on the keyboard, including the top
    // bar and the tab bar. The page moves back when the keyboard closes or a field above the keyboard gets the focus.
    @FxTest
    public void androidPansAPageThatCannotScroll() throws Exception {
        var phone = Phone.GALAXY_S20;
        var sampler = new PhoneSampler(phone, "Keyboard pan");
        var frame = FxTestToolkit.runAndWait(() -> sampler.shell.lookup(".frame"));
        var bar = FxTestToolkit.runAndWait(() -> sampler.shell.getCurrentPage().getTopAppBar());
        var tabs = FxTestToolkit.runAndWait(() -> sampler.shell.lookup(".tab-bar"));
        var note = sampler.focus("Note");
        var rest = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(note));
        var barRest = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(bar));
        var tabsRest = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(tabs));
        double overlap = rest.getMaxY() - phone.keyboardTop();
        assertTrue(overlap > 0 && rest.getMaxY() <= tabsRest.getMinY(), phone + " field on the page, where the keyboard will be " + rest);

        sampler.showKeyboard();
        FxTestToolkit.runAndWait(() -> {
            sampler.assertRootsInPlace();
            assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " up by what the keyboard covered of the field");
            assertEquals(phone.keyboardTop(), Nodes.getSceneBounds(note).getMaxY(), 0.01, phone + " field's bottom on the keyboard");
            assertEquals(barRest.getMinY() - overlap, Nodes.getSceneBounds(bar).getMinY(), 0.01, phone + " top bar along");
            // the page keeps its height and gets no padding, so the tab bar moves along like the one of a native window
            assertEquals(tabsRest.getMinY() - overlap, Nodes.getSceneBounds(tabs).getMinY(), 0.01, phone + " tab bar along");
            assertTrue(Nodes.getSceneBounds(tabs).getMinY() >= phone.keyboardTop(), phone + " tab bar under the keyboard " + Nodes.getSceneBounds(tabs));
        });

        // The keyboard stays open for the next field, which is above it. A touch on the panned field has to reach the
        // field, because the bar of the sampler used to take it.
        var name = FxTestToolkit.runAndWait(() -> {
            var field = sampler.root.lookupAll(".text-field").stream().map(TextField.class::cast)
                    .filter(each -> "Name".equals(each.getPromptText())).findFirst().orElseThrow();
            var shown = Nodes.getSceneBounds(field);
            assertTrue(shown.getMinY() > phone.safeArea.getTop() && shown.getMinY() < barRest.getMaxY(), phone + " Name panned over the top bar's place " + shown);
            FakeTouch.tap(field.getScene(), shown.getCenterX(), shown.getCenterY());
            assertSame(field, field.getScene().getFocusOwner(), phone + " a touch on Name focuses it");
            return field;
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> frame.getTranslateY() == 0));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(barRest.getMinY(), Nodes.getSceneBounds(bar).getMinY(), phone + " top bar back");
            assertTrue(Nodes.getSceneBounds(name).getMaxY() <= phone.keyboardTop(), phone + " needs no pan " + Nodes.getSceneBounds(name));
        });
        sampler.focus("Note");
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> Math.abs(frame.getTranslateY() + overlap) < 0.01));

        sampler.hideKeyboard();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(0, frame.getTranslateY(), phone + " back down");
            assertEquals(rest, Nodes.getSceneBounds(note), phone + " back down");
            assertEquals(tabsRest, Nodes.getSceneBounds(tabs), phone + " back down");
        });

        sampler.focus("Name");
        sampler.showKeyboard();
        FxTestToolkit.runAndWait(() -> {
            sampler.assertRootsAndPageInPlace();
            assertEquals(0, frame.getTranslateY(), phone + " no pan for a field above the keyboard");
        });
    }

    // a page that scrolls brings the field above the keyboard by scrolling instead of panning, and UIKit moves nothing
    @FxTest
    public void scrollingPageAndIosDoNotPan() throws Exception {
        var scrolling = new PhoneSampler(Phone.GALAXY_S20, "Shell navigation");
        FxTestToolkit.runAndWait(() -> {
            scrolling.shell.lookupAll(".tab-bar .tab").stream().filter(tab -> "Large title".equals(((Label) tab.lookup(".label")).getText()))
                    .findFirst().orElseThrow().executeAccessibleAction(AccessibleAction.FIRE);
            FxTestToolkit.waitForIdle();
        });
        var scrolled = scrolling.focus("Note");
        scrolling.showKeyboard();
        FxTestToolkit.runAndWait(() -> {
            scrolling.assertRootsAndPageInPlace();
            assertEquals(0, scrolling.shell.lookup(".frame").getTranslateY(), scrolling.phone + " a page that scrolls");
            assertTrue(Nodes.getSceneBounds(scrolled).getMaxY() <= scrolling.phone.keyboardTop(), scrolling.phone + " scrolled above the keyboard " + Nodes.getSceneBounds(scrolled));
        });

        var ios = new PhoneSampler(Phone.IPHONE_14_PRO, "Keyboard pan");
        var covered = ios.focus("Note");
        ios.showKeyboard();
        FxTestToolkit.runAndWait(() -> {
            ios.assertRootsAndPageInPlace();
            assertEquals(0, ios.shell.lookup(".frame").getTranslateY(), ios.phone.name());
            assertTrue(Nodes.getSceneBounds(covered).getMaxY() > ios.phone.keyboardTop(), ios.phone + " field stays under the keyboard " + Nodes.getSceneBounds(covered));
        });
    }

    // On the S20, a MaterialAlertDialog without a field keeps the keyboard open and the window panned. The field keeps
    // the focus while the alert shows above the keyboard and after OK, and the platform library gets no focus change.
    @FxTest
    public void androidAlertLeavesTheKeyboardAndThePan() throws Exception {
        var phone = Phone.GALAXY_S20;
        var sampler = new PhoneSampler(phone, "Keyboard pan");
        var frame = FxTestToolkit.runAndWait(() -> sampler.shell.lookup(".frame"));
        var withKeyboard = new ArrayList<Node>();
        FxTestToolkit.runAndWait(() -> SystemServices.setOnShowKeyboard(node -> {
            withKeyboard.add(node);
            node.requestFocus();
        }));
        try {
            var note = sampler.focus("Note");
            double overlap = FxTestToolkit.runAndWait(() -> Nodes.getSceneBounds(note).getMaxY()) - phone.keyboardTop();
            sampler.showKeyboard();
            FxTestToolkit.runAndWait(() -> assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " panned for the field"));

            FxTestToolkit.runAndWait(() -> FakeTouch.tap(SamplerTests.row(sampler.root, "Dialog")));
            FxTestToolkit.waitForEvents();
            // it scales and fades in by itself
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> {
                var card = sampler.root.lookup(".scene-dialog .dialog-pane");
                return card.getScaleY() == 1 && card.getOpacity() == 1;
            }));
            FxTestToolkit.runAndWait(() -> {
                assertSame(note, note.getScene().getFocusOwner(), phone + " field keeps the focus under the alert");
                sampler.assertRootsInPlace();
                assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " page stays panned");
                var card = Nodes.getSceneBounds(sampler.root.lookup(".scene-dialog .dialog-pane"));
                var ok = Nodes.getSceneBounds(sampler.root.lookup(".scene-dialog .button-bar .button"));
                assertTrue(card.getMinY() >= phone.safeArea.getTop() && card.getMaxY() <= phone.keyboardTop(), phone + " card between the status bar and the keyboard " + card);
                assertTrue(ok.getMaxY() <= card.getMaxY(), phone + " OK in the card " + ok + " in " + card);
                FakeTouch.tap(note.getScene(), ok.getCenterX(), ok.getCenterY());
                assertSame(note, note.getScene().getFocusOwner(), phone + " a press on OK leaves the focus");
            });
            // it fades out by itself
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> sampler.root.lookup(".scene-dialog") == null));
            FxTestToolkit.runAndWait(() -> {
                assertSame(note, note.getScene().getFocusOwner(), phone + " after OK");
                assertEquals(List.of(), withKeyboard, phone + " no focus change for the platform library");
                sampler.assertRootsInPlace();
                assertEquals(-overlap, frame.getTranslateY(), 0.01, phone + " still panned");
                assertEquals(phone.keyboardTop(), Nodes.getSceneBounds(note).getMaxY(), 0.01, phone + " field's bottom on the keyboard");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setOnShowKeyboard(null));
        }
    }

    // A tap on a row keeps the focus in the field. The sheet or dialog takes the focus and gives it back when it
    // closes. On the S20 this is a normal focus change, so the keyboard stays closed until a tap on the field. On the
    // iPhone it goes through the hook of the app into the platform library, which opens the keyboard again. The alert
    // on the S20 never takes the focus.
    @FxTest
    public void focusComesBackToTheFieldUnderASheet() throws Exception {
        for (Phone phone : Phone.values()) {
            for (String overlay : phone.platform.isAndroid() ? new String[]{"Sheet"} : new String[]{"Sheet", "Dialog"}) {
                var sampler = new PhoneSampler(phone, "Keyboard pan");
                var withKeyboard = new ArrayList<Node>();
                FxTestToolkit.runAndWait(() -> SystemServices.setOnShowKeyboard(node -> {
                    withKeyboard.add(node);
                    node.requestFocus();
                }));
                try {
                    var note = sampler.focus("Note");
                    sampler.showKeyboard();
                    FxTestToolkit.runAndWait(() -> FakeTouch.tap(SamplerTests.row(sampler.root, overlay)));
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> assertNotSame(note, note.getScene().getFocusOwner(), phone + " " + overlay + " took the focus"));
                    // the keyboard closes when the field loses the focus
                    sampler.hideKeyboard();
                    FxTestToolkit.runAndWait(() -> {
                        assertTrue(sampler.root.back(), phone + " " + overlay);
                        FxTestToolkit.waitForIdle();
                    });
                    // a dialog fades out by itself
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> note.getScene().getFocusOwner() == note));
                    FxTestToolkit.runAndWait(() -> {
                        assertEquals(phone.platform.isAndroid() ? List.of() : List.of(note), withKeyboard, phone + " " + overlay);
                        assertEquals(0, sampler.shell.lookup(".frame").getTranslateY(), phone + " " + overlay + " page in place");
                    });
                } finally {
                    FxTestToolkit.runAndWait(() -> SystemServices.setOnShowKeyboard(null));
                }
            }
        }
    }

    // Hides the keyboard on a page where nothing scrolls. A tap beside the controls takes the focus from the field,
    // which closes the keyboard. A drag keeps it open, like a drag on a page that scrolls.
    @FxTest
    public void tapBesideTheRowsHidesTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone, "Keyboard pan");
            var note = sampler.focus("Note");
            sampler.showKeyboard();
            FxTestToolkit.runAndWait(() -> {
                var scene = note.getScene();
                double x = phone.width / 2, y = Nodes.getSceneBounds(SamplerTests.row(sampler.root, "Dialog")).getMaxY() + 60;
                assertTrue(y < Nodes.getSceneBounds(note).getMinY() && y < phone.keyboardTop(), phone + " between the rows and Note " + y);
                FakeTouch.press(scene, x, y);
                for (int dy = 10; dy <= 40; dy += 10) {
                    FakeTouch.moveTo(scene, x, y - dy);
                }
                FakeTouch.release(scene, x, y - 40);
                assertSame(note, scene.getFocusOwner(), phone + " a drag keeps the focus");
                FakeTouch.tap(scene, x, y);
                assertSame(sampler.shell, scene.getFocusOwner(), phone + " a tap takes it");
                note.requestFocus();
                var row = Nodes.getSceneBounds(SamplerTests.row(sampler.root, "Sheet"));
                FakeTouch.tap(scene, row.getCenterX(), row.getCenterY());
                assertNotNull(sampler.root.lookup(".overlay .sheet-scroll"), phone + " a tap on a row is the row's");
            });
        }
    }

    // the "Edit menu" page in the scroll pane of the sampler, which takes the focus at a tap beside the field
    @FxTest
    public void tapBesideAFieldInTheScrollHidesTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var scroll = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(phone.platform);
                var page = new StackPane(Samples.getAll().stream().filter(sample -> sample.getName().equals("Edit menu"))
                        .findFirst().orElseThrow().createContent());
                var pane = new ScrollPane(page);
                pane.setFitToWidth(true);
                return pane;
            });
            var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(scroll)), phone.width, phone.height);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var field = (TextField) scroll.lookup(".text-field");
                var area = (TextArea) scroll.lookup(".text-area");
                field.requestFocus();
                var at = Nodes.getSceneBounds(field);
                FakeTouch.tap(scene, at.getMaxX() + 8, at.getCenterY());
                assertSame(scroll, scene.getFocusOwner(), phone + " a tap beside the field takes the focus");
                field.requestFocus();
                var text = Nodes.getSceneBounds(area);
                FakeTouch.tap(scene, text.getCenterX(), text.getMinY() + 40);
                assertSame(area, scene.getFocusOwner(), phone + " a tap on the text area focuses it");
            });
        }
    }

    // The scene of the sampler with the page of the demo in the theme of the phone. The content of the root is the bar
    // with the page below it, between the system bars. The demo is open in full screen over it.
    private static final class PhoneSampler {

        PhoneSampler(Phone phone, String page) throws Exception {
            this.phone = phone;
            var sample = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(phone.platform);
                SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(phone.safeArea));
                return Samples.getAll().stream().filter(each -> each.getName().equals(page)).findFirst().orElseThrow();
            });
            var intro = FxTestToolkit.runAndWait(sample::createContent);
            root = FxTestToolkit.runAndWait(() -> new MobileRoot());
            FxTestToolkit.showScene(() -> {
                var bar = new Region();
                bar.setMinHeight(phone.pageTop - phone.safeArea.getTop());
                var frame = new BorderPane();
                SampleLayouts.padPhoneFrame(frame, new SimpleObjectProperty<>(phone.safeArea));
                frame.setTop(bar);
                frame.setCenter(new ScrollPane(intro));
                root.setContent(frame);
                return new Scene(root);
            }, phone.width, phone.height);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> sample.openDemo(intro));
            FxTestToolkit.waitForIdle();
            FxTestToolkit.waitForEvents();
            shell = FxTestToolkit.runAndWait(() -> (Shell) root.lookup(".full-screen-cover .shell"));
        }

        // taps the row, lets the overlay come in and focuses its field as a tap on it does
        Bounds openAndFocus(String row, String selector) throws Exception {
            FxTestToolkit.runAndWait(() -> FakeTouch.tap(SamplerTests.row(root, row)));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.waitForIdle();
            // a dialog scales and fades in by itself
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> {
                var shown = root.lookup(selector);
                return shown.getScaleY() == 1 && shown.getOpacity() == 1;
            }));
            FxTestToolkit.waitForEvents();
            return FxTestToolkit.runAndWait(() -> {
                assertEquals(0, Nodes.getSceneBounds(shell).getMinY(), phone + " demo from the screen's top");
                assertEquals(phone.height, Nodes.getSceneBounds(shell).getMaxY(), phone + " to the screen's bottom");
                root.lookup(selector).getParent().lookup(".text-field").requestFocus();
                return Nodes.getSceneBounds(root.lookup(selector));
            });
        }

        void showKeyboard() throws Exception {
            moveKeyboard(phone.keyboard);
        }

        void hideKeyboard() throws Exception {
            moveKeyboard(0);
        }

        // passes the system animation on to the root like the host, and waits until the animation is over
        private void moveKeyboard(double height) throws Exception {
            double covered = height;
            FxTestToolkit.runAndWait(() -> root.setKeyboardOverlap(height, KEYBOARD_DURATION, phone.keyboardCurve));
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() ->
                    height > 0 ? root.getKeyboardOverlap() >= covered : root.getKeyboardOverlap() == 0));
            FxTestToolkit.waitForEvents();
        }

        TextField field(String overlay) {
            var field = (TextField) root.lookup(overlay + " .text-field");
            assertSame(field, field.getScene().getFocusOwner(), phone + " field keeps the focus");
            return field;
        }

        // focuses the field of the page that has the prompt text, like a tap on the field
        TextField focus(String prompt) {
            return FxTestToolkit.runAndWait(() -> {
                var field = root.lookupAll(".text-field").stream().map(TextField.class::cast)
                        .filter(each -> prompt.equals(each.getPromptText())).findFirst().orElseThrow();
                field.requestFocus();
                assertSame(field, field.getScene().getFocusOwner(), phone + " " + prompt);
                return field;
            });
        }

        void assertRootsAndPageInPlace() {
            assertRootsInPlace();
            assertEquals(0, Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinY(), phone + " top bar stays at the screen's top");
        }

        // neither the root nor the demo grows below the scene for the page, which cannot shrink above the keyboard
        void assertRootsInPlace() {
            assertEquals(0, Nodes.getSceneBounds(root).getMinY(), phone + " sampler's root from the screen's top");
            assertEquals(phone.height, Nodes.getSceneBounds(root).getMaxY(), phone + " to its end");
            assertEquals(phone.keyboard, root.getKeyboardOverlap(), phone + " keyboard over the sampler's root");
            assertEquals(0, Nodes.getSceneBounds(shell).getMinY(), phone + " demo from the screen's top");
            assertEquals(phone.height, Nodes.getSceneBounds(shell).getMaxY(), phone + " demo to the screen's bottom");
        }

        final Phone phone;
        // the root of the phone sampler, which also shows the overlays of the demo
        final MobileRoot root;
        // the shell of the demo, open over the page
        final Shell shell;

    }

    private static final Duration KEYBOARD_DURATION = Duration.millis(250);

    // A phone in points or dp: the size of the screen, the parts that the system bars cover, where the page begins
    // below the bar of the phone sampler, and the height of the keyboard with the curve from the platform library
    private enum Phone {

        // one row of the page picker and the settings button, the page as measured on the phone
        IPHONE_14_PRO(MobileOs.IOS, 393, 852, 59, 34, 119, 336, Interpolator.SPLINE(0.38, 0.7, 0.125, 1)),
        // with the navigation bar of three buttons, the page and the keyboard as measured on the phone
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
