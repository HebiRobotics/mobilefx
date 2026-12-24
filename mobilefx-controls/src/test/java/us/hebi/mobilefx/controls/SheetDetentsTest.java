package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The detents of a BottomSheet. By default a sheet is as tall as its content, and with several detents it opens at the
 * smallest one. A drag or fling moves it between the detents, and closes it from the smallest. A drag up moves the
 * sheet before its content scrolls, and a drag down scrolls the content back before the sheet follows. Also covers back
 * with the Compose schemes, a detent that is selected by the app, the handle for screen readers, and the footer, which
 * stays at the bottom of the screen at each detent.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class SheetDetentsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void contentAloneByDefault() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet();
                assertEquals(List.of(Detent.CONTENT), bottomSheet.getDetents(), kind.name());
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                assertEquals(Detent.CONTENT, bottomSheet.getSelectedDetent(), kind.name());
                assertEquals(0, scroll.getTranslateY(), kind + " shows whole");
                assertEquals(HEIGHT * 0.92, scroll.getHeight(), 0.5, kind + " up to most of the screen");

                // a drag up scrolls the content and leaves the sheet
                var nanos = clock(scroll);
                double y = drag(scroll, nanos, 600, -200, 10);
                assertEquals(0, scroll.getTranslateY(), kind.name());
                assertTrue(scroll.getVvalue() > 0, kind + " the content scrolls");
                release(scroll, nanos, y, 400);
                assertTrue(sheet.isShowing(), kind.name());
            });
        }
    }

    // UIKit's large() reaches up to the status bar whatever the content. Compose's ModalBottomSheet is as tall as its
    // content
    @FxTest
    public void shortSheetAtLargeFillsTheScreenOnlyOnIos() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
                var scene = new Scene(new MobileRoot(shell), WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                FxTestToolkit.runLayoutPulse(scene);
                var done = new Button("Done");
                var bottomSheet = new BottomSheet("Short").add(new Label("One line")).setFooter(done).setDetents(Detent.LARGE);
                bottomSheet.show(shell);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(scene);
                var scroll = (ScrollPane) scene.getRoot().lookup(".sheet-scroll");
                if (platform.isIos()) {
                    assertEquals(59, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "from the status bar");
                    assertEquals(59, Nodes.getSceneBounds(bottomSheet).getMinY(), 0.5, "its surface from the status bar");
                    assertEquals(HEIGHT, Nodes.getSceneBounds(bottomSheet).getMaxY(), 0.5, "its surface to the bottom");
                    double footerPadding = ((Region) done.getParent()).snappedBottomInset();
                    assertEquals(HEIGHT - bottomSheet.snappedBottomInset() - footerPadding, Nodes.getSceneBounds(done).getMaxY(), 0.5,
                            "its footer at the bottom");
                    ((MobileRoot) scene.getRoot()).setKeyboardOverlap(300, Duration.ZERO, null);
                    FxTestToolkit.runLayoutPulse(scene);
                    assertEquals(Shell.KEYBOARD_GAP, HEIGHT - 300 - Nodes.getSceneBounds(done).getMaxY() - footerPadding, 0.5,
                            "its footer a gap above the keyboard");
                } else {
                    assertEquals(scroll.prefHeight(WIDTH), scroll.getHeight(), 0.5, "as tall as its content");
                    assertTrue(scroll.getHeight() < HEIGHT / 2, "short");
                }
            });
        }
    }

    // CONTENT returns the height of the content, which is a custom detent in UIKit. With MEDIUM alone the sheet is as
    // tall as its content too. The footer also stays above the keyboard.
    @FxTest
    public void shortSheetStaysAsTallAsItsContent() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var detents : List.of(List.of(Detent.CONTENT), List.of(Detent.MEDIUM))) {
                FxTestToolkit.runAndWait(() -> {
                    var shell = shell(platform);
                    var done = new Button("Done");
                    var bottomSheet = new BottomSheet("Short").add(new Label("One line")).setFooter(done)
                            .setDetents(detents.toArray(Detent[]::new));
                    bottomSheet.show(shell);
                    FxTestToolkit.waitForIdle();
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                    String name = platform + " " + detents;
                    assertEquals(scroll.prefHeight(WIDTH), scroll.getHeight(), 0.5, name + " as tall as its content");
                    assertTrue(scroll.getHeight() < HEIGHT / 2, name + " short");
                    if (platform.isAndroid() && detents.contains(Detent.MEDIUM)) {
                        // half of it shows, as with Compose's PartiallyExpanded
                        return;
                    }
                    assertEquals(HEIGHT, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, name + " at the bottom");
                    ((MobileRoot) shell.getScene().getRoot()).setKeyboardOverlap(300, Duration.ZERO, null);
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    double footerPadding = ((Region) done.getParent()).snappedBottomInset();
                    assertEquals(Shell.KEYBOARD_GAP, HEIGHT - 300 - Nodes.getSceneBounds(done).getMaxY() - footerPadding, 0.5,
                            name + " its footer a gap above the keyboard");
                });
            }
        }
    }

    // in UIKit medium() and large() use their full heights if a sheet has both, whatever its content is
    @FxTest
    public void shortSheetAtMediumAndLargeOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS);
            var bottomSheet = new BottomSheet("Short").add(new Label("One line")).setDetents(Detent.MEDIUM, Detent.LARGE);
            bottomSheet.show(shell);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            assertEquals(Detent.MEDIUM, bottomSheet.getSelectedDetent());
            assertEquals(HEIGHT * MEDIUM, HEIGHT - Nodes.getSceneBounds(scroll).getMinY(), 0.5, "at the iPhone's medium");
            bottomSheet.setSelectedDetent(Detent.LARGE);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertEquals(59, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "from the status bar");
            assertEquals(HEIGHT, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "to the bottom");
        });
    }

    // At CONTENT the sheet is as tall as its content. LARGE fills the screen on iOS, and changes nothing on Android.
    @FxTest
    public void contentBelowLarge() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform);
                var bottomSheet = new BottomSheet("Short").add(new Label("One line")).setDetents(Detent.CONTENT, Detent.LARGE);
                bottomSheet.show(shell);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                double shown = HEIGHT - Nodes.getSceneBounds(scroll).getMinY();
                assertEquals(Detent.CONTENT, bottomSheet.getSelectedDetent(), platform.name());
                assertTrue(shown < HEIGHT / 2, platform + " short: " + shown);
                bottomSheet.setSelectedDetent(Detent.LARGE);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertEquals(platform.isIos() ? 59 : HEIGHT - shown, Nodes.getSceneBounds(scroll).getMinY(), 0.5, platform.name());
            });
        }
    }

    // New detents resize the sheet while it shows. It moves to the largest one if its detent is gone. Nothing is
    // selected once the sheet has closed.
    @FxTest
    public void detentsChangedWhileItShows() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS);
            var bottomSheet = new BottomSheet("Short").add(new Label("One line"));
            bottomSheet.show(shell);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            double shown = HEIGHT - Nodes.getSceneBounds(scroll).getMinY();
            assertTrue(shown < HEIGHT / 2, "as tall as its content: " + shown);

            bottomSheet.setDetents(Detent.MEDIUM, Detent.LARGE);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertEquals(Detent.LARGE, bottomSheet.getSelectedDetent(), "at the largest");
            assertEquals(59, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "fills the screen");
            assertEquals(HEIGHT, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "to the bottom");

            bottomSheet.setDetents(Detent.MEDIUM, Detent.CONTENT);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertEquals(Detent.CONTENT, bottomSheet.getSelectedDetent(), "at the largest again");
            assertEquals(shown, HEIGHT - Nodes.getSceneBounds(scroll).getMinY(), 0.5, "as tall as its content again");
            assertEquals(HEIGHT, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "at the bottom");

            bottomSheet.hide();
            bottomSheet.setDetents(Detent.LARGE);
            assertNull(bottomSheet.getSelectedDetent(), "closed");
        });
    }

    // a card in the middle of an iPad, and not a column
    @FxTest
    public void wideSheetStaysAsTallAsItsContentOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
            var scene = new Scene(new MobileRoot(shell), 1024, 1366);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            shell.safeAreaProperty().set(new Insets(24, 0, 20, 0));
            FxTestToolkit.runLayoutPulse(scene);
            new BottomSheet("Short").add(new Label("One line")).show(shell);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(scene);
            var scroll = (ScrollPane) scene.getRoot().lookup(".sheet-scroll");
            assertEquals(scroll.prefHeight(1024), scroll.getHeight(), 0.5, "as tall as its content");
            assertTrue(scroll.getHeight() < 1366 / 2.0, "short");
            assertEquals(1366 / 2.0, Nodes.getSceneBounds(scroll).getCenterY(), 0.5, "in the middle");
        });
    }

    @FxTest
    public void opensAtTheSmallestAtThePlatformsMediumHeight() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                assertEquals(Detent.MEDIUM, bottomSheet.getSelectedDetent(), kind.name());
                assertEquals(kind.medium, HEIGHT - Nodes.getSceneBounds(scroll).getMinY(), 0.5, kind + " shows its medium height");
                assertEquals(1, sheet.lookup(".scrim").getOpacity(), kind + " dims as at the largest");
            });
        }
    }

    @FxTest
    public void dragUpExpandsBeforeTheContentScrolls() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                double rest = scroll.getTranslateY();
                var nanos = clock(scroll);

                // a drag that is shorter than the way to the largest detent only moves the sheet
                double y = drag(scroll, nanos, 700, -100, 10);
                assertEquals(rest - 100, scroll.getTranslateY(), 0.5, kind + " the sheet follows the finger");
                assertEquals(0, scroll.getVvalue(), kind + " the content stays");

                // Further up past the largest detent, so the content starts to scroll. Each step gets a layout, since
                // the card of an iPhone follows the sheet in its viewport.
                y = moveInFrames(root, scroll, nanos, y, -(rest - 100 + 50), 7);
                assertEquals(0, scroll.getTranslateY(), kind + " at its largest");
                double scrolled = scroll.getVvalue() * (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
                assertEquals(50, scrolled, 0.5, kind + " the content scrolls with the rest of the finger");
                assertEquals(Detent.LARGE, bottomSheet.getSelectedDetent(), kind.name());

                // on the way down, the content scrolls back to its top before the sheet moves
                y = moveInFrames(root, scroll, nanos, y, 90, 10);
                assertEquals(0, scroll.getVvalue(), kind + " the content at its top");
                assertEquals(40, scroll.getTranslateY(), 0.5, kind + " the sheet follows");
                release(scroll, nanos, y, 400);
                assertEquals(0, scroll.getTranslateY(), kind + " back at its largest");
                assertTrue(sheet.isShowing(), kind.name());
            });
        }
    }

    @FxTest
    public void dragBetweenDetentsAndAwayFromTheSmallest() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var dismissed = new AtomicInteger();
                bottomSheet.setOnDismissed(dismissed::incrementAndGet);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                double rest = scroll.getTranslateY();
                var nanos = clock(scroll);

                // dragged up most of the way and released at rest
                double y = drag(scroll, nanos, 700, -(rest - 20), 10);
                release(scroll, nanos, y, 400);
                assertEquals(Detent.LARGE, bottomSheet.getSelectedDetent(), kind.name());
                assertEquals(0, scroll.getTranslateY(), kind.name());

                // a fling down from the largest goes to the medium one
                y = drag(scroll, nanos, 300, 60, 30);
                release(scroll, nanos, y, 0);
                assertEquals(Detent.MEDIUM, bottomSheet.getSelectedDetent(), kind.name());
                assertEquals(rest, scroll.getTranslateY(), 0.5, kind.name());
                assertTrue(sheet.isShowing(), kind.name());
                assertEquals(0, dismissed.get(), kind.name());

                // another fling from there closes it
                y = drag(scroll, nanos, 600, 150, 30);
                release(scroll, nanos, y, 0);
                assertFalse(sheet.isShowing(), kind + " gone from its smallest detent");
                assertEquals(1, dismissed.get(), kind + " dismissed by the drag");
            });
        }
    }

    // [px] at the release of a sheet whose detents rest at 0 and 300 of 700
    @FxTest
    public void releasedAsThePlatform() {
        double[] rests = {0, 300};
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            assertEquals(300, ModalSheet.computeSettleOffset(scheme, rests, 700, 100, 200), scheme + ": a fling to the next one down");
            assertEquals(0, ModalSheet.computeSettleOffset(scheme, rests, 700, 100, -200), scheme + ": up");
            assertEquals(700, ModalSheet.computeSettleOffset(scheme, rests, 700, 350, 200), scheme + ": away below the smallest");
            assertEquals(0, ModalSheet.computeSettleOffset(scheme, rests, 700, 20, 100), scheme + ": a slow finger short of 56 dp");
            assertEquals(300, ModalSheet.computeSettleOffset(scheme, rests, 700, 70, 100), scheme + ": past it");
            assertEquals(300, ModalSheet.computeSettleOffset(scheme, rests, 700, 290, -100), scheme + ": slowly up short of it");
            assertEquals(0, ModalSheet.computeSettleOffset(scheme, rests, 700, 240, -100), scheme + ": past it");
            assertEquals(300, ModalSheet.computeSettleOffset(scheme, rests, 700, 200, 0), scheme + ": at rest to the nearest");
        }
        var views = MobileTheme.AndroidMotion.VIEWS;
        assertEquals(0, ModalSheet.computeSettleOffset(views, rests, 700, 290, -10), "up expands");
        assertEquals(300, ModalSheet.computeSettleOffset(views, rests, 700, 100, 50), "down collapses");
        assertEquals(300, ModalSheet.computeSettleOffset(views, rests, 700, 200, 0), "at rest to the nearer");
        assertEquals(300, ModalSheet.computeSettleOffset(views, rests, 700, 400, 0), "short of half the peek height below it");
        assertEquals(700, ModalSheet.computeSettleOffset(views, rests, 700, 550, 0), "past it and low");
        assertEquals(300, ModalSheet.computeSettleOffset(views, rests, 700, 320, 1000), "a fling short of it 0.1 s ahead");
        assertEquals(700, ModalSheet.computeSettleOffset(views, rests, 700, 320, 2500), "past it");
        assertEquals(300, ModalSheet.computeSettleOffset(null, rests, 700, 100, 1500), "iOS: a fast finger to the next one down");
        assertEquals(700, ModalSheet.computeSettleOffset(null, rests, 700, 310, 1500), "iOS: away below the smallest");
        assertEquals(0, ModalSheet.computeSettleOffset(null, rests, 700, 100, -1500), "iOS: up");
        assertEquals(700, ModalSheet.computeSettleOffset(null, rests, 700, 505, 0), "iOS: past half of the smallest below it");
        assertEquals(300, ModalSheet.computeSettleOffset(null, rests, 700, 495, 0), "iOS: short of it to the nearest");
        assertEquals(0, ModalSheet.computeSettleOffset(null, rests, 700, 140, 0), "iOS: the nearest");
    }

    @FxTest
    public void backStepsDownWithComposesSchemes() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                bottomSheet.setSelectedDetent(Detent.LARGE);
                var dismissed = new AtomicInteger();
                bottomSheet.setOnDismissed(dismissed::incrementAndGet);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                assertEquals(0, scroll(sheet).getTranslateY(), kind + " opens at the selected one");
                assertTrue(root.back());
                if (kind == Kind.COMPOSE) {
                    assertTrue(sheet.isShowing(), kind.name());
                    assertEquals(0, dismissed.get(), kind + ": a step down is no dismissal");
                    assertEquals(Detent.MEDIUM, bottomSheet.getSelectedDetent(), kind.name());
                    assertEquals(kind.rest(), scroll(sheet).getTranslateY(), 0.5, kind.name());
                    assertTrue(root.back());
                }
                assertFalse(sheet.isShowing(), kind.name());
                assertEquals(1, dismissed.get(), kind.name());
            });
        }
    }

    @FxTest
    public void appAndScreenReaderMoveIt() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                bottomSheet.setSelectedDetent(Detent.LARGE);
                assertEquals(0, scroll.getTranslateY(), kind + " the app's");
                bottomSheet.setSelectedDetent(Detent.MEDIUM);
                assertEquals(kind.rest(), scroll.getTranslateY(), 0.5, kind.name());

                // the grabber in UIKit says the current detent, and the handle in Compose says what a double tap does
                var platform = MobileTheme.getPlatform();
                MobileTheme.setPlatform(kind.platform);
                try {
                    boolean ios = kind.platform.isIos();
                    var grab = scroll.lookup(".grab");
                    assertEquals(ios ? "Sheet grabber" : "Expand sheet", grab.getAccessibleText(), kind.name());
                    assertEquals(ios ? "Half screen" : null, grab.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING), kind.name());
                    grab.executeAccessibleAction(AccessibleAction.FIRE);
                    assertEquals(Detent.LARGE, bottomSheet.getSelectedDetent(), kind.name());
                    assertEquals(0, scroll.getTranslateY(), kind.name());
                    assertEquals(ios ? "Sheet grabber" : "Close sheet", grab.getAccessibleText(), kind.name());
                    assertEquals(ios ? "Full screen" : null, grab.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING), kind.name());
                    grab.executeAccessibleAction(AccessibleAction.FIRE);
                    assertFalse(sheet.isShowing(), kind.name());
                } finally {
                    MobileTheme.setPlatform(platform);
                }
            });
        }
    }

    // as Compose's show(), also for a sheet that closed at another detent
    @FxTest
    public void reopensAtTheSmallest() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                bottomSheet.setSelectedDetent(Detent.LARGE);
                sheet.hide();
                assertNull(bottomSheet.getSelectedDetent(), kind.name());
                var again = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                assertEquals(Detent.MEDIUM, bottomSheet.getSelectedDetent(), kind.name());
                assertEquals(kind.rest(), scroll(again).getTranslateY(), 0.5, kind.name());
            });
        }
    }

    // the sheet stays at the finger, and the release moves it to the detent of the app instead of the nearest one
    @FxTest
    public void appsDetentWhileAFingerHoldsItWinsOnRelease() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                var nanos = clock(scroll);
                double y = drag(scroll, nanos, 700, -50, 10);
                bottomSheet.setSelectedDetent(Detent.LARGE);
                assertNull(sheet.motion, kind + " no settle under the finger");
                assertEquals(kind.rest() - 50, scroll.getTranslateY(), 0.5, kind.name());
                y = move(scroll, nanos, y, -10, 10);
                assertEquals(kind.rest() - 60, scroll.getTranslateY(), 0.5, kind + " follows the finger");
                release(scroll, nanos, y, 400);
                assertEquals(Detent.LARGE, bottomSheet.getSelectedDetent(), kind + " the app's");
                assertEquals(0, scroll.getTranslateY(), 0.5, kind.name());
            });
        }
    }

    // a finger that catches the sheet while it comes up can drag it from that point up to the largest detent
    @FxTest
    public void caughtOnItsWay() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                root.getScene().getPreferences().setReducedMotion(false);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                assertNotNull(sheet.motion, kind + " on its way");
                double comingUp = scroll.getTranslateY();
                var nanos = clock(scroll);
                double y = drag(scroll, nanos, 700, -30, 10);
                assertNull(sheet.motion, kind + " caught");
                assertEquals(comingUp - 20, scroll.getTranslateY(), 0.5, kind + " the first step takes it");
                move(scroll, nanos, y, -comingUp, 10);
                assertEquals(Detent.LARGE, bottomSheet.getSelectedDetent(), kind + " up at its largest");
                sheet.finishMotion();
                assertEquals(0, scroll.getTranslateY(), kind.name());
            });
        }
    }

    // e.g. a rotation, or the keyboard that shortens the sheet
    @FxTest
    public void mediumFollowsTheScreensHeight() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var sheet = ModalSheet.show(content, tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE), null);
                layOut(root);
                root.resize(WIDTH, 600);
                root.layout();
                double medium = switch (kind) {
                    case IOS -> 600 * MEDIUM;
                    case COMPOSE -> 600 * 0.92 / 2;
                    case VIEWS -> 600 - WIDTH * 9 / 16;
                };
                assertEquals(medium, 600 - Nodes.getSceneBounds(scroll(sheet)).getMinY(), 0.5, kind.name());
            });
        }
    }

    // a sheet that fades in with Prefer Cross-Fade Transitions in UIKit is fully visible once it is moved during the
    // fade
    @FxTest
    public void crossFadeMovedWhileItFadesInShowsWhole() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(Kind.IOS, content);
            root.pseudoClassStateChanged(MobileTheme.MOTION_REDUCED, true);
            root.pseudoClassStateChanged(MobileTheme.MOTION_CROSS_FADE, true);
            var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
            var sheet = ModalSheet.show(content, bottomSheet, null);
            layOut(root);
            var scroll = scroll(sheet);
            assertTrue(scroll.getOpacity() < 1, "fades in");
            bottomSheet.setSelectedDetent(Detent.LARGE);
            sheet.finishMotion();
            assertEquals(1, scroll.getOpacity());
            assertEquals(0, scroll.getTranslateY());
        });
    }

    // fixed heights, as in the custom detents of UIKit and the peek height of Compose, sorted with the other detents by
    // their height on the screen
    @FxTest
    public void stopsAtAFixedHeightDetent() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var bottomSheet = tallSheet().setDetents(Detent.LARGE, Detent.height(600), Detent.MEDIUM, Detent.height(200));
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                // The card of an iPhone is scaled to its width, which is 8 pt in from the sides, and is 8 pt above the
                // bottom. There is no safe area here.
                double scale = kind == Kind.IOS ? (WIDTH - 16) / WIDTH : 1;
                double below = kind == Kind.IOS ? 8 : 0;
                assertEquals(Detent.height(200), bottomSheet.getSelectedDetent(), kind + " opens at the smallest");
                assertEquals(200 * scale + below, HEIGHT - Nodes.getSceneBounds(scroll).getMinY(), 0.5, kind + " shows that high");
                bottomSheet.setSelectedDetent(Detent.height(600));
                assertEquals(600 * scale + below, HEIGHT - Nodes.getSceneBounds(scroll).getMinY(), 0.5, kind.name());
                assertEquals(Detent.LARGE, sheet.getLargestDetent(), kind.name());

                // A fling down goes to the next lower detent, which is the medium one. BottomSheetBehavior goes to its
                // collapsed state, which is the smallest detent.
                var nanos = clock(scroll);
                double y = drag(scroll, nanos, 300, 60, 30);
                release(scroll, nanos, y, 0);
                boolean views = kind == Kind.VIEWS;
                assertEquals(views ? Detent.height(200) : Detent.MEDIUM, bottomSheet.getSelectedDetent(), kind.name());
                assertEquals(views ? 200 : kind.medium, HEIGHT - Nodes.getSceneBounds(scroll).getMinY(), 0.5, kind.name());
            });
        }
    }

    // A fixed height that is taller than the sheet shows the whole sheet. If there is also a LARGE, LARGE is the
    // largest detent.
    @FxTest
    public void fixedHeightAtMostTheWholeSheet() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(Kind.IOS, content);
            var bottomSheet = tallSheet().setDetents(Detent.height(2000), Detent.height(300));
            var sheet = ModalSheet.show(content, bottomSheet, null);
            layOut(root);
            bottomSheet.setSelectedDetent(Detent.height(2000));
            assertEquals(0, scroll(sheet).getTranslateY());
            assertEquals(Detent.height(2000), sheet.getLargestDetent());
            bottomSheet.setDetents(Detent.height(2000), Detent.LARGE);
            assertEquals(Detent.LARGE, sheet.getLargestDetent(), "the larger of two as high");
        });
    }

    @FxTest
    public void detentsByHeight() {
        assertEquals(Detent.height(120), Detent.height(120));
        assertNotEquals(Detent.height(120), Detent.height(121));
        assertEquals("height(120.0)", Detent.height(120).toString());
        assertEquals("MEDIUM", Detent.MEDIUM.toString());
        assertTrue(Double.isNaN(Detent.LARGE.getHeight()));
        assertTrue(Double.isNaN(Detent.CONTENT.getHeight()));
        for (double invalid : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> Detent.height(invalid), String.valueOf(invalid));
        }
        // on a screen of 800, MEDIUM at half and LARGE at all of it
        var order = Detent.createHeightComparator(detent -> detent == Detent.LARGE ? 800 : detent == Detent.MEDIUM ? 400 : detent.getHeight());
        var detents = new java.util.ArrayList<>(List.of(Detent.LARGE, Detent.height(800), Detent.height(500), Detent.MEDIUM,
                Detent.height(400), Detent.height(100)));
        detents.sort(order);
        assertEquals(List.of(Detent.height(100), Detent.height(400), Detent.MEDIUM, Detent.height(500), Detent.height(800),
                Detent.LARGE), detents);
        assertEquals(List.of(Detent.height(50), Detent.MEDIUM), FxTestToolkit.runAndWait(() -> new BottomSheet()
                .setDetents(Detent.height(50), Detent.MEDIUM, Detent.height(50)).getDetents()), "each once");
    }

    @FxTest
    public void footerAtTheBottomOfTheScreenAtEachDetent() {
        for (var kind : Kind.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(kind, content);
                var add = new Button("Add");
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE).setFooter(add);
                ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                double bottom = HEIGHT - bottomSheet.snappedBottomInset() - ((Region) add.getParent()).snappedBottomInset();
                // the card of an iPhone ends above the bottom
                double card = kind == Kind.IOS ? 8 : 0;
                assertEquals(bottom - card, Nodes.getSceneBounds(add).getMaxY(), 0.5, kind + " at the medium detent");
                bottomSheet.setSelectedDetent(Detent.LARGE);
                layOut(root);
                assertEquals(bottom, Nodes.getSceneBounds(add).getMaxY(), 0.5, kind + " at the large one");
            });
        }
    }

    // Below large() on an iPhone the sheet of UIKit floats as a card, 8 pt in from the sides and the bottom. At
    // medium() its top is where it is on the iPhone 14 Pro, and at large() it fills the width. The sheet in Compose
    // always fills the width.
    @FxTest
    public void floatsAsACardBelowLargeOnIos() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform);
                var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
                bottomSheet.show(shell);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                var card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
                if (platform.isAndroid()) {
                    assertEquals(0, card.getMinX(), 0.5, "the whole width");
                    assertEquals(WIDTH, card.getMaxX(), 0.5, "the whole width");
                    assertTrue(card.getMaxY() > HEIGHT, "on below the screen");
                    return;
                }
                assertEquals(8, card.getMinX(), 0.5, "8 pt from the left");
                assertEquals(WIDTH - 8, card.getMaxX(), 0.5, "and from the right");
                assertEquals(HEIGHT - 8, card.getMaxY(), 0.5, "and above the bottom");
                assertEquals(HEIGHT * (1 - MEDIUM), card.getMinY(), 0.5, "its top as on the iPhone 14 Pro");
                bottomSheet.setSelectedDetent(Detent.LARGE);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
                assertEquals(0, card.getMinX(), 0.5, "the whole width at large");
                assertEquals(WIDTH, card.getMaxX(), 0.5, "the whole width at large");
                assertEquals(HEIGHT, card.getMaxY(), 0.5, "down to the bottom at large");
            });
        }
    }

    // its inset closes on the way up from medium() to large() as on the iPhone 14 Pro, 4.1 pt half way and 0.6 at 0.9
    @FxTest
    public void cardWidensOnItsWayToLarge() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(Kind.IOS, content);
            var sheet = ModalSheet.show(content, tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE), null);
            layOut(root);
            var scroll = scroll(sheet);
            double rest = scroll.getTranslateY();
            var nanos = clock(scroll);
            double y = drag(scroll, nanos, 700, -rest / 2, 10);
            layOut(root);
            var card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
            assertEquals(rest / 2, scroll.getTranslateY(), 0.5, "half way up");
            assertEquals(4.1, card.getMinX(), 0.5, "from the left");
            assertEquals(WIDTH - 4.1, card.getMaxX(), 0.5, "from the right");
            assertEquals(HEIGHT - 4.1, card.getMaxY(), 0.5, "above the bottom");
            move(scroll, nanos, y, -rest * 0.4, 10);
            layOut(root);
            card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
            assertEquals(0.6, card.getMinX(), 0.5, "at 0.9 of the way");
            assertEquals(HEIGHT - 0.6, card.getMaxY(), 0.5, "at 0.9 of the way");
        });
    }

    // custom detents in UIKit float like the medium one, both with a fixed height and with the height of the content
    @FxTest
    public void customDetentsFloatAsCardsOnIos() {
        for (var detent : List.of(Detent.height(300), Detent.CONTENT)) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.IOS);
                var bottomSheet = detent == Detent.CONTENT ? new BottomSheet("Short").add(new Label("One line"))
                        : tallSheet().setDetents(detent);
                bottomSheet.show(shell);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                var card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
                assertEquals(8, card.getMinX(), 0.5, detent + " 8 pt from the left");
                assertEquals(WIDTH - 8, card.getMaxX(), 0.5, detent + " and from the right");
                assertEquals(HEIGHT - 8, card.getMaxY(), 0.5, detent + " and above the bottom");
                if (detent == Detent.CONTENT) {
                    assertEquals(Nodes.getSceneBounds(bottomSheet).getHeight(), card.getHeight(), 0.5, "as tall as its content");
                } else {
                    double high = (300 + 34) * (WIDTH - 16) / WIDTH;
                    assertEquals(HEIGHT - 8 - high, card.getMinY(), 0.5, "its top 8 pt above the card's height");
                    assertEquals(high, card.getHeight(), 0.5, "the height and the safe area scaled to its width");
                }
            });
        }
    }

    // on the iPhone 14 Pro the card is as high as the detent and the 34 pt safe area scaled from 393 to its 377 pt
    @FxTest
    public void customDetentOnAnIphone() {
        for (double height : new double[]{200, 300, 450}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.IOS, 393, 852);
                tallSheet().setDetents(Detent.height(height)).show(shell);
                FxTestToolkit.waitForIdle();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
                var card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
                assertEquals((height + 34) * 377 / 393, card.getHeight(), 0.5, height + " as high as UIKit's");
                assertEquals(852 - 8, card.getMaxY(), 0.5, height + " 8 pt above the bottom");
            });
        }
    }

    // the card gets its inset in the same pulse that lays out the new height of the sheet, e.g. back from landscape,
    // where it filled the width
    @FxTest
    public void cardFitsANewHeightInOnePulse() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS);
            var bottomSheet = tallSheet().setDetents(Detent.MEDIUM, Detent.LARGE);
            bottomSheet.show(shell);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var root = (Region) shell.getScene().getRoot();
            var scroll = (ScrollPane) root.lookup(".sheet-scroll");
            root.resize(HEIGHT, WIDTH);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            root.resize(WIDTH, HEIGHT);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var card = Nodes.getSceneBounds(scroll.lookup(".viewport"));
            assertEquals(8, card.getMinX(), 0.5, "8 pt from the left");
            assertEquals(WIDTH - 8, card.getMaxX(), 0.5, "and from the right");
            assertEquals(HEIGHT - 8, card.getMaxY(), 0.5, "and above the bottom");
        });
    }

    // a sheet at the height of its content follows the content while it shows, as with invalidateDetents in UIKit
    @FxTest
    public void contentFollowsItsHeight() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS);
            var bottomSheet = tallSheet().setDetents(Detent.CONTENT, Detent.LARGE);
            var rows = List.copyOf(bottomSheet.getChildren().subList(bottomSheet.getChildren().size() - 38, bottomSheet.getChildren().size()));
            bottomSheet.show(shell);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var scroll = (ScrollPane) shell.getScene().getRoot().lookup(".sheet-scroll");
            double tall = Nodes.getSceneBounds(scroll).getMinY();
            assertEquals(Detent.CONTENT, bottomSheet.getSelectedDetent());

            var shortShell = shell(MobileOs.IOS);
            var shortSheet = tallSheet().setDetents(Detent.CONTENT, Detent.LARGE);
            shortSheet.getChildren().remove(shortSheet.getChildren().size() - 38, shortSheet.getChildren().size());
            shortSheet.show(shortShell);
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runLayoutPulse(shortShell.getScene());
            double low = Nodes.getSceneBounds(shortShell.getScene().getRoot().lookup(".sheet-scroll")).getMinY();
            assertTrue(low > HEIGHT / 2, "two rows near the bottom: " + low);

            bottomSheet.getChildren().removeAll(rows);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertEquals(low, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "down to two rows");
            assertEquals(HEIGHT - 8, Nodes.getSceneBounds(scroll.lookup(".viewport")).getMaxY(), 0.5, "a card above the bottom");
            assertEquals(Detent.CONTENT, bottomSheet.getSelectedDetent(), "still at its content");

            bottomSheet.getChildren().addAll(rows);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertEquals(tall, Nodes.getSceneBounds(scroll).getMinY(), 0.5, "up again with all rows");
        });
    }

    // the app may keep the BottomSheet of a closed sheet, which must not change it anymore, even if the size of the
    // screen changes
    @FxTest
    public void hiddenSheetIgnoresTheScreen() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(Kind.IOS, content);
            var bottomSheet = tallSheet();
            var sheet = ModalSheet.show(content, bottomSheet, null);
            layOut(root);
            assertTrue(bottomSheet.getPseudoClassStates().contains(PseudoClass.getPseudoClass("card")), "a card while it shows");
            sheet.hide();
            FxTestToolkit.waitForIdle();
            assertFalse(sheet.isShowing());
            root.resize(WIDTH - 10, HEIGHT);
            root.layout();
            assertFalse(bottomSheet.getPseudoClassStates().contains(PseudoClass.getPseudoClass("card")), "no card once it went");
        });
    }

    @FxTest
    public void needsADetent() {
        assertThrows(IllegalArgumentException.class, () -> FxTestToolkit.runAndWait(() -> new BottomSheet().setDetents()));
        assertEquals(List.of(Detent.MEDIUM), FxTestToolkit.runAndWait(() -> new BottomSheet().setDetents(Detent.MEDIUM).getDetents()));
    }

    // The medium height on a screen of 400 x 800. The whole sheet has the height of the screen on iOS and 736 px (92 %)
    // on Android.
    private enum Kind {
        IOS(MobileOs.IOS, null, HEIGHT * MEDIUM),
        // half the sheet, at most half the screen
        COMPOSE(MobileOs.ANDROID, MobileTheme.AndroidMotion.STANDARD, 368),
        // the peek height of BottomSheetBehavior, 800 - 400 * 9 / 16
        VIEWS(MobileOs.ANDROID, MobileTheme.AndroidMotion.VIEWS, 575);

        Kind(MobileOs platform, MobileTheme.AndroidMotion scheme, double medium) {
            this.platform = platform;
            this.scheme = scheme;
            this.medium = medium;
        }

        double sheet() {
            return platform.isIos() ? HEIGHT : HEIGHT * 0.92;
        }

        double rest() {
            return sheet() - medium;
        }

        final MobileOs platform;
        final MobileTheme.AndroidMotion scheme;
        final double medium;
    }

    private static BottomSheet tallSheet() {
        var sheet = new BottomSheet("Sheet");
        for (int i = 0; i < 40; i++) {
            var row = new Region();
            row.setPrefHeight(60);
            row.setMinHeight(60);
            sheet.getChildren().add(row);
        }
        return sheet;
    }

    // a phone screen with a status bar and a home indicator
    private static Shell shell(MobileOs platform) {
        return shell(platform, WIDTH, HEIGHT);
    }

    private static Shell shell(MobileOs platform, double width, double height) {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        FxTestToolkit.runLayoutPulse(scene);
        return shell;
    }

    private static MobileRoot root(Kind kind, Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(kind.platform));
        if (kind.scheme != null) {
            MotionScenes.setAndroidMotion(scene, kind.scheme);
        }
        scene.getPreferences().setReducedMotion(true);
        layOut(root);
        return root;
    }

    private static void layOut(MobileRoot root) {
        root.applyCss();
        root.resize(WIDTH, HEIGHT);
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static ScrollPane scroll(ModalSheet sheet) {
        return (ScrollPane) sheet.lookup(".sheet-scroll");
    }

    private static long[] clock(ScrollPane scroll) {
        var nanos = new long[]{1};
        ((FingerScroller) scroll.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Presses at y in the scene and drags by the pixels, past the touch slop first
     *
     * @param step [px] every 16 ms
     * @return where the finger is
     */
    private static double drag(ScrollPane scroll, long[] nanos, double y, double pixels, double step) {
        fire(scroll, MouseEvent.MOUSE_PRESSED, y);
        y += Math.signum(pixels) * step;
        fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
        return move(scroll, nanos, y, pixels, step);
    }

    // continues the drag
    private static double move(ScrollPane scroll, long[] nanos, double y, double pixels, double step) {
        for (double left = Math.abs(pixels); left > 0; left -= step) {
            nanos[0] += 16_000_000;
            y += Math.signum(pixels) * Math.min(step, left);
            fire(scroll, MouseEvent.MOUSE_DRAGGED, y);
        }
        return y;
    }

    // continues the drag, with a layout after each step
    private static double moveInFrames(MobileRoot root, ScrollPane scroll, long[] nanos, double y, double pixels, double step) {
        for (double left = Math.abs(pixels); left > 0; left -= step) {
            y = move(scroll, nanos, y, Math.signum(pixels) * Math.min(step, left), step);
            root.layout();
        }
        return y;
    }

    /**
     * Releases the finger after the pause. Without a pause (0) it is a fling with the speed of the drag.
     */
    private static void release(ScrollPane scroll, long[] nanos, double y, long pauseMillis) {
        nanos[0] += pauseMillis * 1_000_000;
        fire(scroll, MouseEvent.MOUSE_RELEASED, y);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final double WIDTH = 400;
    private static final double HEIGHT = 800;
    // of the screen below the top of UIKit's medium() card on the iPhone 14 Pro, 403.69 of 852 pt
    private static final double MEDIUM = 1 - 403.69 / 852;

}
