package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Side;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The bubble opens below, above, or beside its node. On iOS an arrow points at the node. A tap outside, back, the
 * dismiss action of a screen reader, and a navigation close it. At the compact width it is a bottom sheet, even if the
 * width changes while it is open. Content taller than the room scrolls.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class PopoverTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // Shown from a page that has already left. Compose shows nothing if the scope is gone, and UIKit shows nothing for
    // a view outside of the window.
    @FxTest
    public void nodeInNoSceneShowsNothing() {
        FxTestToolkit.runAndWait(() -> {
            var popover = new Popover(new StackPane());
            popover.show(new StackPane());
            assertFalse(popover.isShowing());
            assertFalse(popover.showingProperty().get());
            assertNull(popover.getParent());
        });
    }

    @FxTest
    public void placementAndArrow() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var anchors = new StackPane();
            anchors.setMouseTransparent(true);
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var popover = new Popover(content(240, 200));

            // the anchor is near the top, so the popover is below it with the arrow up at the middle of the anchor
            var top = anchor(anchors, 700, 80);
            popover.show(top);
            layOut(shell);
            var bubble = popover.getBubble();
            var arrow = popover.getArrow();
            assertEquals(Side.TOP, popover.getArrowSide());
            assertEquals(26, arrow.getWidth());
            assertEquals(13, arrow.getHeight());
            assertEquals(Nodes.getSceneBounds(top).getMaxY() + 13, Nodes.getSceneBounds(bubble).getMinY(), 0.5, "the arrow's height under the anchor");
            assertEquals(Nodes.getSceneBounds(top).getCenterX(), Nodes.getSceneBounds(arrow).getCenterX(), 0.5, "points at the middle");
            assertEquals(Nodes.getSceneBounds(top).getMaxY(), Nodes.getSceneBounds(arrow).getMinY(), 1.5, "the tip at the anchor");
            assertTrue(Nodes.getSceneBounds(bubble).getMaxX() <= TABLET_WIDTH - 8, "inside the margin");
            assertEquals(240, bubble.getWidth());

            // near the bottom, above it with the arrow down
            var bottom = anchor(anchors, 300, 640);
            popover.show(bottom);
            layOut(shell);
            assertEquals(Side.BOTTOM, popover.getArrowSide());
            assertEquals(Nodes.getSceneBounds(bottom).getMinY() - 13, Nodes.getSceneBounds(bubble).getMaxY(), 0.5);
            assertEquals(180, arrow.getRotate());
            assertEquals(Nodes.getSceneBounds(bottom).getCenterX(), Nodes.getSceneBounds(arrow).getCenterX(), 0.5);

            // no room above or below, beside it with the arrow on the left
            var tall = new Popover(content(240, 400));
            var middle = anchor(anchors, 100, 350);
            tall.show(middle);
            layOut(shell);
            assertNull(popover.getParent(), "replaced");
            assertEquals(Side.LEFT, tall.getArrowSide());
            assertEquals(Nodes.getSceneBounds(middle).getMaxX() + 13, Nodes.getSceneBounds(tall.getBubble()).getMinX(), 0.5);
            assertEquals(Nodes.getSceneBounds(middle).getCenterY(), Nodes.getSceneBounds(tall.getArrow()).getCenterY(), 0.5);
            assertEquals(-90, tall.getArrow().getRotate());

            // at the right edge, beside it on the left with the arrow on its right
            var right = anchor(anchors, 780, 350);
            tall.show(right);
            layOut(shell);
            assertEquals(Side.RIGHT, tall.getArrowSide());
            assertEquals(Nodes.getSceneBounds(right).getMinX() - 13, Nodes.getSceneBounds(tall.getBubble()).getMaxX(), 0.5);

            // for a node at the corner, the arrow stays off the rounded corner of the bubble
            var corner = anchor(anchors, 820, 40);
            popover.show(corner);
            layOut(shell);
            assertEquals(Side.TOP, popover.getArrowSide());
            assertTrue(Nodes.getSceneBounds(arrow).getMaxX() <= Nodes.getSceneBounds(bubble).getMaxX() - 13, "beside the corner");
        });
    }

    @FxTest
    public void tallContentScrolls() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var anchors = new StackPane();
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var anchor = anchor(anchors, 400, 80);
            var content = content(240, 1200);
            var popover = new Popover(content);
            popover.show(anchor);
            layOut(shell);
            var bubble = popover.getBubble();
            var scroll = (ScrollPane) bubble.lookup(".popover-scroll");
            assertEquals(700 - 8 - Nodes.getSceneBounds(anchor).getMaxY() - 13, bubble.getHeight(), 0.5, "down to the margin");
            assertEquals(bubble.getHeight(), scroll.getHeight(), 0.5);
            assertEquals(1200, content.getHeight(), "its own height");
            assertEquals(Nodes.getSceneBounds(bubble).getMinY(), Nodes.getSceneBounds(content).getMinY(), 0.5, "from the top");

            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(Nodes.getSceneBounds(bubble).getMaxY(), Nodes.getSceneBounds(content).getMaxY(), 0.5, "scrolled to its end");

            // again from the top, and a short one as tall as its content
            popover.show(anchor);
            layOut(shell);
            assertEquals(Nodes.getSceneBounds(bubble).getMinY(), Nodes.getSceneBounds(content).getMinY(), 0.5);
            var small = new Popover(content(240, 20));
            small.show(anchor);
            layOut(shell);
            assertEquals(20, small.getBubble().getHeight(), 0.5);
        });
    }

    @FxTest
    public void menuSurfaceWithoutArrowOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, TABLET_WIDTH);
            var anchors = new StackPane();
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var top = anchor(anchors, 700, 80);
            var popover = new Popover(content(240, 200));
            popover.show(top);
            layOut(shell);
            assertEquals(Side.TOP, popover.getArrowSide());
            assertEquals(0, popover.getArrow().getHeight());
            assertEquals(Nodes.getSceneBounds(top).getMaxY(), Nodes.getSceneBounds(popover.getBubble()).getMinY(), 0.5, "right under the anchor");
        });
    }

    @FxTest
    public void tapOutsideBackAndScreenReaderClose() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var anchors = new StackPane();
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var anchor = anchor(anchors, 400, 80);
            var popover = new Popover(content(240, 200));

            popover.show(anchor);
            layOut(shell);
            assertTrue(popover.isShowing());
            var scrim = popover.lookup(".scrim");
            tap(scrim, 50, 600);
            assertFalse(popover.isShowing());
            assertNull(popover.getParent(), "gone at once under reduced motion");

            popover.show(anchor);
            layOut(shell);
            // a tap on the content keeps it
            tap(popover.getContent(), 0, 0);
            assertTrue(popover.isShowing());
            assertTrue(shell.back());
            assertFalse(popover.isShowing());

            popover.show(anchor);
            layOut(shell);
            assertEquals(AccessibleRole.BUTTON, scrim.getAccessibleRole());
            assertEquals("Dismiss popup", scrim.getAccessibleText());
            var read = (List<?>) popover.queryAccessibleAttribute(AccessibleAttribute.CHILDREN);
            assertSame(scrim, read.getLast(), "a screen reader comes to it after the content");
            assertEquals(2, read.size());
            scrim.executeAccessibleAction(AccessibleAction.FIRE);
            assertFalse(popover.isShowing());
        });
    }

    // e.g. a list that makes its rows anew
    @FxTest
    public void anchorLeavingTheRootClosesIt() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var anchors = new StackPane();
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var anchor = anchor(anchors, 400, 80);
            var popover = new Popover(content(240, 200));
            popover.show(anchor);
            layOut(shell);
            anchor.setTranslateY(20);
            assertTrue(popover.isShowing(), "follows a move");
            anchors.getChildren().clear();
            assertFalse(popover.isShowing());
            assertNull(popover.getParent());
        });
    }

    @FxTest
    public void navigationClosesIt() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var popover = new Popover(content(240, 200));
            popover.show(shell.lookup(".top-app-bar"));
            assertTrue(popover.isShowing());
            var detail = new StackPane();
            shell.push(new Page("Detail", detail));
            assertNull(popover.getParent(), "pushed");

            popover.show(shell.getCurrentPage().getTopAppBar());
            shell.popToRoot();
            assertNull(popover.getParent(), "popped to the root");
        });
    }

    @FxTest
    public void sheetAtTheCompactWidth() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393);
            var content = content(240, 200);
            var popover = new Popover(content);
            popover.show(shell.lookup(".top-app-bar"));
            assertTrue(shell.isSheetShowing());
            assertTrue(popover.isShowing());
            assertNull(popover.getArrowSide());
            assertNull(popover.getParent());
            assertTrue(content.getParent().getStyleClass().contains("popover-sheet"));
            var fill = ((Region) content.getParent()).getBackground().getFills().getFirst().getFill();
            assertEquals(1, ((Color) fill).getOpacity(), "a surface of its own");

            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing());
            assertFalse(popover.isShowing(), "the sheet's close counts");

            popover.show(shell.lookup(".top-app-bar"));
            popover.hide();
            assertFalse(shell.isSheetShowing());
        });
    }

    @FxTest
    public void adaptsToAWidthChange() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var content = content(240, 200);
            var popover = new Popover(content);
            var anchor = shell.lookup(".top-app-bar");
            popover.show(anchor);
            layOut(shell);
            assertNotNull(popover.getParent());

            // e.g. a rotation or a window resize
            resize(shell, 393);
            assertTrue(popover.isShowing());
            assertTrue(shell.isSheetShowing(), "in a sheet at the compact width");
            assertNull(popover.getParent());
            assertNull(popover.getArrowSide());
            assertTrue(content.getParent().getStyleClass().contains("popover-sheet"));

            resize(shell, TABLET_WIDTH);
            assertTrue(popover.isShowing());
            assertFalse(shell.isSheetShowing(), "the bubble again");
            assertNotNull(popover.getParent());
            assertSame(Side.TOP, popover.getArrowSide());
            assertEquals(200, content.getHeight());

            resize(shell, 700);
            assertNotNull(popover.getParent(), "medium keeps the bubble");

            // a closed one stays closed
            popover.hide();
            resize(shell, 393);
            assertFalse(shell.isSheetShowing());
            assertFalse(popover.isShowing());
            resize(shell, TABLET_WIDTH);
            assertNull(popover.getParent());
        });
    }

    @FxTest
    public void leavingSheetKeepsItsHeight() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var shell = shell(platform, 393);
                var popover = new Popover(content(240, 200));
                popover.show(shell.lookup(".top-app-bar"));
                layOut(shell);
                var sheet = (Region) MobileRoot.of(shell).lookup(".sheet-scroll");
                double height = sheet.getHeight();
                assertTrue(height > 200, platform.name());

                // back in the bubble without motion, while the sheet still animates out
                shell.getScene().getPreferences().setReducedMotion(false);
                resize(shell, TABLET_WIDTH);
                assertNotNull(popover.getParent(), platform + " the bubble");
                assertNotNull(sheet.getScene(), platform + " the sheet on its way out");
                assertEquals(height, sheet.getHeight(), 0.5, platform + " at its height");
            }
        });
    }

    // the frame and its shadow are cached as a texture while they grow and shrink, like in SceneMenu, but not at rest
    @FxTest
    public void frameCachedWhileItGrows() throws Exception {
        var popover = FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
            var anchors = new StackPane();
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var shown = new Popover(content(240, 200));
            shown.grows = true;
            shown.show(anchor(anchors, 400, 80));
            layOut(shell);
            var frame = shown.getBubble().getParent();
            assertTrue(frame.isCache(), "a texture while it grows");
            assertEquals(CacheHint.SCALE, frame.getCacheHint());
            return shown;
        });
        var frame = popover.getBubble().getParent();
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !frame.isCache()));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(popover.isShowing(), "at rest");
            assertEquals(CacheHint.DEFAULT, frame.getCacheHint());
            popover.hide();
            assertTrue(frame.isCache(), "a texture while it shrinks");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> popover.getParent() == null));
        FxTestToolkit.runAndWait(() -> assertFalse(frame.isCache(), "after the hide"));
    }

    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        var content = new StackPane();
        shell.addTab("First", Icons.CHECK, new Page("First", content));
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, 700);
        MobileRoot.of(shell).layout();
        return shell;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static void resize(Shell shell, double width) {
        MobileRoot.of(shell).resize(width, 700);
        layOut(shell);
    }

    private static Region content(double width, double height) {
        var content = new Region();
        content.setPrefSize(width, height);
        return content;
    }

    // a 40 x 40 button centered at x, y
    private static Region anchor(StackPane layer, double x, double y) {
        var anchor = new Region();
        anchor.setManaged(false);
        anchor.resizeRelocate(x - 20, y - 20, 40, 40);
        layer.getChildren().add(anchor);
        return anchor;
    }

    private static void tap(Node node, double x, double y) {
        var at = node.localToScene(x, y);
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_PRESSED, at.getX(), at.getY()));
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_RELEASED, at.getX(), at.getY()));
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double sceneX, double sceneY) {
        return new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null);
    }

    private static final double TABLET_WIDTH = 840;

}
