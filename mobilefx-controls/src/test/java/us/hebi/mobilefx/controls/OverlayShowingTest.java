package us.hebi.mobilefx.controls;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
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
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The root's overlayShowing: true for a sheet, dialog, popover, an app's own overlay or a menu until it left its
 * layer, false for a snackbar and a tooltip. Each overlay's own showing and onHidden.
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
            dialog.cancel();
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

    // the overlays' own showing and onHidden, as PopupWindow's: false as it starts to leave, onHidden once after its
    // exit motion
    @FxTest
    public void eachOverlaysShowingAndOnHidden() throws Exception {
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
                assertHides(platform + " action sheet", fromButton.showingProperty(), fromButton::setOnHidden,
                        () -> fromButton.show(button), fromButton::hide);
                var centered = new ActionSheet("Arm", null).action("Share", () -> {
                });
                centered.setCentered(true);
                assertHides(platform + " centered action sheet", centered.showingProperty(), centered::setOnHidden,
                        () -> centered.show(button), centered::hide);
                var bottom = new BottomSheet("Sheet");
                assertHides(platform + " bottom sheet", bottom.showingProperty(), bottom::setOnHidden,
                        () -> bottom.show(content), bottom::hide);
                var side = new SideSheet("Filters", new Label("Content"));
                assertHides(platform + " side sheet", side.showingProperty(), side::setOnHidden,
                        () -> side.show(content), side::hide);
                var popover = new Popover(new Label("Content"));
                assertHides(platform + " popover", popover.showingProperty(), popover::setOnHidden,
                        () -> popover.show(button), popover::hide);
                var snackbar = new Snackbar("Saved");
                assertHides(platform + " snackbar", snackbar.showingProperty(), snackbar::setOnHidden,
                        () -> snackbar.show(content), snackbar::hide);
                var viewer = new PhotoViewer(List.of(new WritableImage(400, 300)));
                assertHides(platform + " photo viewer", viewer.showingProperty(), viewer::setOnHidden,
                        () -> viewer.show(content), viewer::hide);
                var dialog = new SceneDialog(new DialogPane());
                dialog.getDialogPane().getButtonTypes().add(ButtonType.OK);
                assertHides(platform + " dialog", dialog.showingProperty(), dialog::setOnHidden,
                        () -> dialog.show(content), () -> dialog.close(ButtonType.OK));
                var date = new DatePickerDialog();
                assertHides(platform + " date picker", date.showingProperty(), date::setOnHidden,
                        () -> date.show(content), date::cancel);
            });
        }
    }

    private static void assertHides(String name, ReadOnlyBooleanProperty showing, Consumer<EventHandler<ActionEvent>> onHidden,
            Runnable show, Runnable hide) {
        var changes = new ArrayList<Boolean>();
        showing.addListener((obs, old, value) -> changes.add(value));
        var hidden = new AtomicInteger();
        onHidden.accept(event -> hidden.incrementAndGet());
        assertFalse(showing.get(), name);
        show.run();
        FxTester.finishTransitions();
        assertTrue(showing.get(), name);
        hide.run();
        assertFalse(showing.get(), name + " as it starts to leave");
        assertEquals(0, hidden.get(), name + " before its exit motion ended");
        FxTester.finishTransitions();
        assertEquals(1, hidden.get(), name + " once it has gone");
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
