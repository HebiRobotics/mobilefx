package us.hebi.graalvm.mobile.controls.sampler;

import javafx.animation.Interpolator;
import javafx.application.Application;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.ListRow;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;
import us.hebi.graalvm.mobile.controls.Shell;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The overlays of the "Stacked overlays" page with a focused field while the phone's keyboard comes up, in the
 * phone sampler's frame: its bar above its root, which is padded by the safe area and holds the page's own root.
 * The keyboard moves with motion on, as the phone sends it to both roots. Both roots stay where they are, the
 * sheet, the dialog's field and buttons and the side sheet's body end above the keyboard, the page keeps its top
 * bar, and everything is back in its place once the keyboard has gone.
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
            MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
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

    @Test
    public void sheetStaysAboveTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone);
            var open = sampler.openAndFocus("Sheet with field", ".overlay .sheet-scroll");
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var sheet = bounds(sampler.root.lookup(".overlay .sheet-scroll"));
                assertTrue(sheet.getMinY() >= phone.pageTop && sheet.getMaxY() <= phone.keyboardTop(),
                        phone + " sheet between the sampler's bar and the keyboard " + sheet);
                var field = bounds(sampler.field(".overlay"));
                assertTrue(field.getMinY() >= sheet.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the sheet above the keyboard " + field);
            });
            sampler.hideKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(open, bounds(sampler.root.lookup(".overlay .sheet-scroll")), phone + " back down"));
        }
    }

    @Test
    public void dialogStaysAboveTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone);
            var open = sampler.openAndFocus("Dialog with field", ".scene-dialog .dialog-pane");
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var card = bounds(sampler.root.lookup(".scene-dialog .dialog-pane"));
                assertTrue(card.getMinY() >= phone.pageTop && card.getMinY() < open.getMinY(), phone + " card up, below the sampler's bar " + card);
                var field = bounds(sampler.field(".scene-dialog"));
                assertTrue(field.getMinY() >= card.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the card above the keyboard " + field);
                for (Node button : sampler.root.lookupAll(".scene-dialog .button-bar .button")) {
                    assertTrue(bounds(button).getMaxY() <= phone.keyboardTop(), phone + " button above the keyboard " + bounds(button));
                }
                if (phone == Phone.IPHONE_14_PRO) {
                    // the S20 leaves 192 dp between the sampler's bar and the keyboard, less than the card and its margins
                    assertTrue(card.getMaxY() <= phone.keyboardTop(), phone + " whole card above the keyboard " + card);
                }
            });
            sampler.hideKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(open, bounds(sampler.root.lookup(".scene-dialog .dialog-pane")), phone + " back down"));
        }
    }

    @Test
    public void sideSheetEndsAtTheKeyboard() throws Exception {
        for (Phone phone : Phone.values()) {
            var sampler = new PhoneSampler(phone);
            var open = sampler.openAndFocus("Side sheet", ".side-sheet .body");
            sampler.showKeyboard();
            FxPlatform.runAndWait(() -> {
                sampler.assertRootsAndPageInPlace();
                var body = bounds(sampler.root.lookup(".side-sheet .body"));
                assertEquals(phone.pageTop, body.getMinY(), phone + " body from the sampler's bar");
                assertEquals(phone.keyboardTop(), body.getMaxY(), 0.5, phone + " to the keyboard");
                var field = bounds(sampler.field(".side-sheet"));
                assertTrue(field.getMinY() >= body.getMinY() && field.getMaxY() <= phone.keyboardTop(),
                        phone + " field in the body above the keyboard " + field);
            });
            sampler.hideKeyboard();
            FxPlatform.runAndWait(() -> assertEquals(open, bounds(sampler.root.lookup(".side-sheet .body")), phone + " back down"));
        }
    }

    // MobileSampler's scene with the page in the phone's theme: the bar on top and its root in the centre of a
    // BorderPane that is padded by the safe area, the page's own root as that root's content
    private static final class PhoneSampler {

        PhoneSampler(Phone phone) throws Exception {
            this.phone = phone;
            root = (MobileRoot) FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(phone.platform);
                MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(phone.safeArea));
                return SamplerPages.all().stream().filter(page -> page.getName().equals("Stacked overlays")).findFirst().orElseThrow().create();
            });
            shell = (Shell) FxPlatform.runAndWait(() -> root.lookup(".shell"));
            area = FxPlatform.runAndWait(() -> new MobileRoot(root));
            FxPlatform.showScene(() -> {
                var bar = new Region();
                bar.setMinHeight(phone.pageTop - phone.safeArea.getTop());
                shell.setPrefSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                shell.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
                var frame = new BorderPane(area, bar, null, null, null);
                frame.setPadding(phone.safeArea);
                return new Scene(frame);
            }, phone.width, phone.height);
            FxPlatform.waitForEvents();
        }

        // taps the row, lets the overlay come in and focuses its field as a tap on it does
        Bounds openAndFocus(String row, String selector) throws Exception {
            FxPlatform.runAndWait(() -> tap(row(root, row)));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(shell::finishTransitions);
            // a dialog scales and fades in by itself
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> {
                var shown = root.lookup(selector);
                return shown.getScaleY() == 1 && shown.getOpacity() == 1;
            }));
            FxPlatform.waitForEvents();
            return FxPlatform.runAndWait(() -> {
                assertEquals(phone.pageTop, bounds(root).getMinY(), phone + " page below the sampler's bar");
                assertEquals(phone.height - phone.safeArea.getBottom(), bounds(root).getMaxY(), phone + " to the system's bar");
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

        // as MobileSampler passes the system's animation on to both roots, until it is over
        private void moveKeyboard(double height) throws Exception {
            double covered = Math.max(0, height - phone.safeArea.getBottom());
            FxPlatform.runAndWait(() -> {
                area.setKeyboard(height, KEYBOARD_DURATION, phone.keyboardCurve);
                root.setKeyboard(height, KEYBOARD_DURATION, phone.keyboardCurve);
            });
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() ->
                    height > 0 ? root.getKeyboard() >= covered : root.getKeyboard() == 0));
            FxPlatform.waitForEvents();
        }

        TextField field(String overlay) {
            var field = (TextField) root.lookup(overlay + " .text-field");
            assertSame(field, field.getScene().getFocusOwner(), phone + " field keeps the focus");
            return field;
        }

        // neither root grows below the scene for the page, which cannot shrink above the keyboard
        void assertRootsAndPageInPlace() {
            double bottom = phone.height - phone.safeArea.getBottom();
            for (MobileRoot each : new MobileRoot[]{area, root}) {
                assertEquals(phone.pageTop, bounds(each).getMinY(), phone + " root below the sampler's bar");
                assertEquals(bottom, bounds(each).getMaxY(), phone + " root to the system's bar");
                assertEquals(phone.keyboard - phone.safeArea.getBottom(), each.getKeyboard(), phone + " keyboard over the root");
            }
            assertEquals(bottom, bounds(shell).getMaxY(), phone + " shell to the system's bar");
            assertEquals(phone.pageTop, bounds(shell.getCurrentPage().getTopBar()).getMinY(), phone + " top bar stays at the page's top");
        }

        final Phone phone;
        // the phone sampler's root
        final MobileRoot area;
        // the page's
        final MobileRoot root;
        final Shell shell;

    }

    private static ListRow row(Node content, String title) {
        return content.lookupAll(".list-row").stream().map(ListRow.class::cast)
                .filter(row -> title.equals(row.getTitle().getText())).findFirst().orElseThrow();
    }

    private static Bounds bounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static void tap(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED));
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

        // the page picker and two rows of switches of 44 pt, 8 pt apart and around
        IPHONE_14_PRO(MobileOs.IOS, 393, 852, 59, 34, 59 + 4 * 8 + 3 * 44, 336, Interpolator.SPLINE(0.38, 0.7, 0.125, 1)),
        // with the navigation bar of three buttons, page and keyboard as measured on the phone (part 17)
        GALAXY_S20(MobileOs.ANDROID, 360, 800, 24, 48, 266, 342, Interpolator.SPLINE(0.2, 0, 0, 1));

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
