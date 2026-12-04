package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The root's overlayShowing: true for a sheet, dialog, popover, an app's own overlay or a menu until it left its
 * layer, false for a snackbar and a tooltip. Each overlay's own showing, onShown, and onHidden. onDismissed fires only
 * when the user closes the overlay.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class OverlayShowingTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void eachCoveringOverlay() {
        FxTester.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            var changes = new ArrayList<Boolean>();
            root.overlayShowingProperty().addListener((obs, old, showing) -> changes.add(showing));
            assertFalse(root.isOverlayShowing());

            var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
            assertTrue(root.isOverlayShowing(), "sheet");
            sheet.hide();
            assertFalse(root.isOverlayShowing(), "sheet hidden");

            var dialog = new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL);
            dialog.show(content, result -> {
            });
            assertTrue(root.isOverlayShowing(), "dialog");
            dialog.hide();
            assertFalse(root.isOverlayShowing(), "dialog canceled");

            var popover = new Popover(new Label("Content"));
            popover.show(button);
            assertTrue(root.isOverlayShowing(), "popover");
            popover.hide();
            assertFalse(root.isOverlayShowing(), "popover hidden");

            var own = new Region();
            root.showOverlay(own);
            assertTrue(root.isOverlayShowing(), "the app's own");
            root.hideOverlay(own);
            assertFalse(root.isOverlayShowing(), "the app's own hidden");

            SceneMenu.show(new ContextMenu(new MenuItem("Copy")), button, 100, 100);
            assertEquals(1, root.getLayer(Layer.MENU).children().size());
            assertTrue(root.isOverlayShowing(), "menu");
            assertTrue(root.back());
            assertTrue(root.getLayer(Layer.MENU).children().isEmpty());
            assertFalse(root.isOverlayShowing(), "menu closed");

            assertEquals(List.of(true, false, true, false, true, false, true, false, true, false), changes);
        });
    }

    // a preview must not blink on every toast
    @FxTest
    public void snackbarsAndTooltipsDoNotCount() {
        FxTester.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            new Snackbar("Deleted").show(content);
            assertEquals(1, root.getLayer(Layer.SNACKBAR).children().size());
            assertFalse(root.isOverlayShowing(), "snackbar");

            var tooltip = new SceneTooltip(new Tooltip("Tip"), button, () -> {
            });
            tooltip.show(root);
            assertTrue(tooltip.isShowing());
            assertFalse(root.isOverlayShowing(), "tooltip");
            tooltip.dismiss();
            assertFalse(root.isOverlayShowing());
        });
    }

    @FxTest
    public void staysTrueWhileAnotherShows() {
        FxTester.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
            var popover = new Popover(new Label("Content"));
            popover.show(button);
            assertTrue(root.isOverlayShowing());
            popover.hide();
            assertTrue(root.isOverlayShowing(), "the sheet still shows");
            sheet.hide();
            assertFalse(root.isOverlayShowing());
        });
    }

    // until the last of stacked sheets left, whichever closes first
    @FxTest
    public void staysTrueUntilTheLastStackedSheet() {
        for (boolean lowerFirst : new boolean[]{false, true}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(content);
                var lower = ModalSheet.show(content, new BottomSheet("Settings"), null);
                var upper = ModalSheet.show(content, new BottomSheet("Rate"), null);
                assertEquals(2, root.getLayer(Layer.SHEET).children().size());
                (lowerFirst ? lower : upper).hide();
                assertTrue(root.isOverlayShowing(), "one still shows");
                (lowerFirst ? upper : lower).hide();
                assertFalse(root.isOverlayShowing());
            });
        }
    }

    // until the sheet left its layer, not as it starts to leave
    @FxTest
    public void falseAfterTheExitAnimation() {
        FxTester.runAndWait(() -> {
            var content = new StackPane();
            var root = root(content);
            root.getScene().getPreferences().setReducedMotion(false);
            var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
            sheet.finishMotion();
            sheet.hide();
            assertFalse(sheet.isShowing());
            assertNotNull(sheet.getParent(), "still closing");
            assertTrue(root.isOverlayShowing(), "while it closes");
            sheet.finishMotion();
            assertNull(sheet.getParent());
            assertFalse(root.isOverlayShowing());
        });
    }

    // the overlays' own showing, onShown and onHidden, as PopupWindow's: onShown once as it shows, before its entrance
    // motion ends, false as it starts to leave, onHidden once after its exit motion
    @FxTest
    public void eachOverlaysShowingOnShownAndOnHidden() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var button = FxTester.runAndWait(() -> new Button("Open"));
            var content = FxTester.runAndWait(() -> new StackPane(button));
            FxTester.showScene(() -> {
                var scene = new Scene(new MobileRoot(content));
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
                return scene;
            }, 393, 700);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                var fromButton = new ActionSheet("Arm", null).action("Share", () -> {
                });
                assertHides(platform + " action sheet", fromButton,
                        () -> fromButton.show(button), fromButton::hide);
                var centered = new ActionSheet("Arm", null).action("Share", () -> {
                });
                centered.setCentered(true);
                assertHides(platform + " centered action sheet", centered,
                        () -> centered.show(button), centered::hide);
                var bottom = new BottomSheet("Sheet");
                assertHides(platform + " bottom sheet", bottom,
                        () -> bottom.show(content), bottom::hide);
                var side = new SideSheet("Filters", new Label("Content"));
                assertHides(platform + " side sheet", side,
                        () -> side.show(content), side::hide);
                var popover = new Popover(new Label("Content"));
                assertHides(platform + " popover", popover,
                        () -> popover.show(button), popover::hide);
                var snackbar = new Snackbar("Saved");
                assertHides(platform + " snackbar", snackbar,
                        () -> snackbar.show(content), snackbar::hide);
                var viewer = new PhotoViewer(List.of(new WritableImage(400, 300)));
                assertHides(platform + " photo viewer", viewer,
                        () -> viewer.show(content), viewer::hide);
                var dialog = new SceneDialog(new DialogPane());
                dialog.getDialogPane().getButtonTypes().add(ButtonType.OK);
                assertHides(platform + " dialog", dialog,
                        () -> dialog.show(content), () -> dialog.close(ButtonType.OK));
                var date = new DatePickerDialog();
                assertHides(platform + " date picker", date,
                        () -> date.show(content), date::hide);
            });
        }
    }

    // onDismissed fires when the user closes the overlay with a scrim tap or back, as Compose's onDismissRequest and
    // UIKit's presentationControllerDidDismiss do. The app's hide() does not fire it
    @FxTest
    public void onDismissedOnlyForTheUsersClose() {
        for (String way : List.of("hide", "scrim", "back")) {
            FxTester.runAndWait(() -> {
                var button = new Button("Open");
                var content = new StackPane(button);
                var root = root(content);
                var bottom = new BottomSheet("Sheet");
                assertDismisses(way + " bottom sheet", root, bottom, () -> bottom.show(content), way);
                var side = new SideSheet("Filters", new Label("Content"));
                assertDismisses(way + " side sheet", root, side, () -> side.show(content), way);
                var popover = new Popover(new Label("Content"));
                assertDismisses(way + " popover", root, popover, () -> popover.show(button), way);
            });
        }
    }

    // an edge swipe that pulls a side sheet in and releases it closed is no dismissal. Swiping the open sheet closed is
    @FxTest
    public void onDismissedOnlyForASideSheetThatHadOpened() {
        FxTester.runAndWait(() -> {
            var content = new StackPane();
            var root = root(content);
            var side = new SideSheet("Filters", new Label("Content"));
            long[] nanos = {0};
            side.nanoTime = () -> nanos[0];
            var events = new ArrayList<String>();
            side.setOnDismissed(() -> events.add("dismissed"));
            side.setOnHidden(() -> events.add("hidden"));

            side.showDragged(content, WIDTH, true);
            root.layout();
            nanos[0] += 1_000_000_000L;
            side.dragTo(WIDTH - 40);
            nanos[0] += 1_000_000_000L;
            side.dragReleased();
            assertNull(side.getParent(), "let go");
            assertEquals(List.of("hidden"), events, "pulled in and let go");

            events.clear();
            side.show(content);
            root.layout();
            side.dragStarted(100, true);
            nanos[0] += 1_000_000_000L;
            side.dragTo(WIDTH);
            nanos[0] += 1_000_000_000L;
            side.dragReleased();
            assertNull(side.getParent(), "swiped closed");
            assertEquals(List.of("dismissed", "hidden"), events, "swiped closed");
        });
    }

    // a side sheet shown by the app counts as opened at once, so a scrim tap while it slides in dismisses it
    @FxTest
    public void onDismissedForASideSheetClosedOnItsWayIn() {
        FxTester.runAndWait(() -> {
            var content = new StackPane();
            var root = root(content);
            root.getScene().getPreferences().setReducedMotion(false);
            var side = new SideSheet("Filters", new Label("Content"));
            var events = new ArrayList<String>();
            side.setOnDismissed(() -> events.add("dismissed"));

            side.show(content);
            root.layout();
            FxTester.advance(Duration.millis(50));
            assertEquals(Animation.Status.RUNNING, side.current.getStatus(), "on its way in");
            assertTrue(side.current.getCurrentTime().greaterThan(Duration.ZERO), "on its way in");
            side.dismiss();
            assertFalse(side.isShowing());
            FxTester.finishTransitions();
            assertEquals(List.of("dismissed"), events);
        });
    }

    private static void assertDismisses(String name, MobileRoot root, Overlay overlay, Runnable show, String way) {
        var events = new ArrayList<String>();
        switch (overlay) {
            case BottomSheet sheet -> sheet.setOnDismissed(() -> events.add("dismissed"));
            case SideSheet sheet -> sheet.setOnDismissed(() -> events.add("dismissed"));
            case Popover popover -> popover.setOnDismissed(() -> events.add("dismissed"));
            default -> fail(name);
        }
        overlay.setOnHidden(() -> events.add("hidden"));
        show.run();
        root.layout();
        switch (way) {
            case "hide" -> overlay.hide();
            case "back" -> assertTrue(root.back(), name);
            default -> Touch.tap(root.lookup(".scrim"), 5, 5);
        }
        assertFalse(overlay.isShowing(), name);
        assertEquals(way.equals("hide") ? List.of("hidden") : List.of("dismissed", "hidden"), events, name);
    }

    private static void assertHides(String name, Overlay overlay, Runnable show, Runnable hide) {
        var showing = overlay.showingProperty();
        var changes = new ArrayList<Boolean>();
        showing.addListener((obs, old, value) -> changes.add(value));
        var shown = new AtomicInteger();
        overlay.setOnShown(() -> shown.incrementAndGet());
        var hidden = new AtomicInteger();
        overlay.setOnHidden(() -> hidden.incrementAndGet());
        assertFalse(showing.get(), name);
        show.run();
        assertEquals(1, shown.get(), name + " shown before its entrance motion ended");
        FxTester.finishTransitions();
        assertTrue(showing.get(), name);
        hide.run();
        assertFalse(showing.get(), name + " as it starts to leave");
        assertEquals(0, hidden.get(), name + " before its exit motion ended");
        FxTester.finishTransitions();
        assertEquals(1, hidden.get(), name + " once it has gone");
        assertEquals(1, shown.get(), name + " shown once");
        assertEquals(List.of(true, false), changes, name);
    }

    // under reduced motion, so an overlay is there and gone at once
    private static MobileRoot root(Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.resize(WIDTH, HEIGHT);
        root.layout();
        return root;
    }

    private static final double WIDTH = 700;
    private static final double HEIGHT = 800;

}
