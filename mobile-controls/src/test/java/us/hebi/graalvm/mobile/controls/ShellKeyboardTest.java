package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The keyboard keeps a focused field in a side sheet, also one focused while it is up, a popover's bubble and its compact sheet above it, the
 * side sheet at full height, and its hiding restores the layout. Android pans a page that cannot scroll.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellKeyboardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void sideSheetScrollsTheFieldAboveIt() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = shell(platform, PHONE_WIDTH);
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                var side = new SideSheet("Filters", scroll);
                side.show(shell);
                layOut(shell);
                var panel = side.getPanel();
                var body = side.getBody();
                double bodyHeight = body.getHeight();
                // a field low on the screen, which the keyboard would cover
                var field = fields.getChildren().stream()
                        .filter(node -> bounds(node).getMaxY() > HEIGHT - KEYBOARD && bounds(node).getMaxY() < bounds(scroll).getMaxY())
                        .findFirst().orElseThrow();
                field.requestFocus();
                assertSame(field, shell.getScene().getFocusOwner());

                MobileRoot.of(shell).setKeyboard(KEYBOARD, Duration.millis(250), Motion.STANDARD);
                layOut(shell);
                assertTrue(bounds(field).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard");
                assertTrue(bounds(field).getMinY() >= bounds(scroll).getMinY(), platform + " still in the viewport");
                assertEquals(HEIGHT, panel.getHeight(), platform + " full height");
                assertTrue(bounds(body).getMaxY() <= HEIGHT - KEYBOARD + 0.5, platform + " body above it");

                MobileRoot.of(shell).setKeyboard(0, Duration.millis(250), Motion.STANDARD);
                layOut(shell);
                assertEquals(bodyHeight, body.getHeight(), platform + " restored");
                assertEquals(HEIGHT, panel.getHeight());
            });
        }
    }

    @Test
    public void nextFieldUnderTheKeyboardRises() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = shell(platform, PHONE_WIDTH);
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                var side = new SideSheet("Filters", scroll);
                side.show(shell);
                layOut(shell);
                fields.getChildren().get(0).requestFocus();
                MobileRoot.of(shell).setKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                // the next field of a form under the keyboard, below the body that ends above it
                var next = fields.getChildren().stream()
                        .filter(node -> bounds(node).getMinY() > bounds(scroll).getMaxY())
                        .findFirst().orElseThrow();

                next.requestFocus();
                assertSame(next, shell.getScene().getFocusOwner());
                layOut(shell);
                assertTrue(bounds(next).getMaxY() + Shell.KEYBOARD_GAP <= HEIGHT - KEYBOARD + 0.5, platform + " above the keyboard at " + bounds(next));
                assertTrue(bounds(next).getMinY() >= bounds(scroll).getMinY(), platform + " still in the viewport");
            });
        }
    }

    @Test
    public void bubbleMovesUpAndShrinks() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, TABLET_WIDTH);
            var anchors = new StackPane();
            anchors.setPickOnBounds(false);
            shell.getChildren().add(anchors);
            var anchor = new Region();
            anchor.setManaged(false);
            anchor.resizeRelocate(680, 60, 40, 40);
            anchors.getChildren().add(anchor);
            var spacer = new Region();
            spacer.setPrefSize(240, 160);
            var field = new TextField("Name");
            var content = new VBox(spacer, field);
            var popover = new Popover(content);
            popover.show(anchor);
            layOut(shell);
            var bubble = popover.getBubble();
            var before = bounds(bubble);
            assertEquals(bounds(anchor).getMaxY() + 13, before.getMinY(), 0.5, "under the anchor");
            assertTrue(before.getMaxY() > HEIGHT - 450, "the keyboard would cover it");
            field.requestFocus();

            MobileRoot.of(shell).setKeyboard(450, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertTrue(bounds(field).getMaxY() <= HEIGHT - 450, "above the keyboard");
            assertEquals(before.getHeight(), bubble.getHeight(), 0.5, "moved, not shrunk");
            assertFalse(popover.getArrow().isVisible(), "off its anchor");

            // a keyboard over most of the screen leaves it between the margins
            MobileRoot.of(shell).setKeyboard(600, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(8, bounds(bubble).getMinY(), 0.5);
            assertEquals(HEIGHT - 600 - 8, bounds(bubble).getMaxY(), 0.5);
            // shorter than its content, which scrolls the field into view
            assertTrue(content.getHeight() > bubble.getHeight());
            assertTrue(bounds(field).getMaxY() <= bounds(bubble).getMaxY() + 0.5, "the field shows at " + bounds(field));
            assertTrue(bounds(field).getMinY() >= bounds(bubble).getMinY() - 0.5);

            MobileRoot.of(shell).setKeyboard(0, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertEquals(before, bounds(bubble));
            assertTrue(popover.getArrow().isVisible());
        });
    }

    @Test
    public void compactSheetRises() {
        FxPlatform.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, PHONE_WIDTH);
            var field = new TextField("Name");
            var content = new VBox(field);
            content.setPadding(new Insets(16));
            var popover = new Popover(content);
            popover.show(shell.lookup(".top-bar"));
            layOut(shell);
            assertTrue(shell.isSheetShowing());
            var before = bounds(field);
            assertTrue(before.getMaxY() > HEIGHT - KEYBOARD, "the keyboard would cover it");
            field.requestFocus();

            MobileRoot.of(shell).setKeyboard(KEYBOARD, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertTrue(bounds(field).getMaxY() <= HEIGHT - KEYBOARD, "above the keyboard");

            MobileRoot.of(shell).setKeyboard(0, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertEquals(before, bounds(field));
        });
    }

    // a page's own scroll pane gets its height back with the scroll it had, no farther than its end
    @Test
    public void pageRestsAtItsEndAfterTheKeyboard() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, new Page("First") {
                    @Override
                    public Node getContent() {
                        return scroll;
                    }
                });
                var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).resize(PHONE_WIDTH, HEIGHT);
                layOut(shell);
                double end = fields.getHeight() - scroll.getViewportBounds().getHeight();
                assertTrue(end > 0, platform + " scrolls");
                var last = fields.getChildren().get(fields.getChildren().size() - 1);
                last.requestFocus();
                assertSame(last, scene.getFocusOwner());

                MobileRoot.of(shell).setKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertTrue(bounds(last).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard at " + bounds(last));
                assertTrue(offset(scroll) > end, platform + " scrolled into the keyboard's room, " + offset(scroll) + " of " + end);

                MobileRoot.of(shell).setKeyboard(0, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertEquals(end, offset(scroll), 0.5, platform + " at its end");
                // above UITabBar's capsule, which floats over the page's end
                double inset = shell.getCurrentPage().getContentInset();
                assertEquals(platform == MobileOs.IOS, inset > 0, platform.name());
                assertEquals(bounds(scroll).getMaxY() - scroll.snappedBottomInset() - inset, bounds(last).getMaxY(), 0.5, platform + " no room under the last field");
            });
        }
    }

    // Android's window pans for a field that nothing scrolls above the keyboard, top bar included, UIKit moves
    // nothing. Under reduced motion the frame is there at once, also for the next field.
    @Test
    public void pageThatCannotScrollPansOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var first = new TextField("First");
                var space = new Region();
                space.setMinHeight(400);
                var last = new TextField("Last");
                var content = new VBox(first, space, last);
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, new Page("First") {
                    @Override
                    public Node getContent() {
                        return content;
                    }
                });
                var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).resize(PHONE_WIDTH, HEIGHT);
                layOut(shell);
                var frame = shell.lookup(".frame");
                var bar = shell.getCurrentPage().getTopBar();
                last.requestFocus();
                double overlap = bounds(last).getMaxY() - (HEIGHT - KEYBOARD);
                assertTrue(overlap > 0 && bounds(last).getMaxY() < HEIGHT, platform + " where the keyboard will be: " + bounds(last));

                MobileRoot.of(shell).setKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                if (platform == MobileOs.IOS) {
                    assertEquals(0, frame.getTranslateY(), platform.name());
                    assertEquals(0, bounds(bar).getMinY(), platform + " top bar stays");
                    assertTrue(bounds(last).getMaxY() > HEIGHT - KEYBOARD, platform + " under the keyboard at " + bounds(last));
                    return;
                }
                assertEquals(-overlap, frame.getTranslateY(), 0.01, platform + " up by what the keyboard covered");
                assertEquals(HEIGHT - KEYBOARD, bounds(last).getMaxY(), 0.01, platform + " field's bottom on the keyboard");
                assertEquals(-overlap, bounds(bar).getMinY(), 0.01, platform + " top bar along");
                assertEquals(HEIGHT, bounds(shell).getMaxY(), platform + " shell stays");

                first.requestFocus();
                assertEquals(0, frame.getTranslateY(), platform + " back for a field above the keyboard");
                last.requestFocus();
                assertEquals(-overlap, frame.getTranslateY(), 0.01, platform + " up again");
                // not for a field in a sheet, which the root lifts
                var inSheet = new TextField("Sheet");
                shell.showSheet(new VBox(inSheet));
                inSheet.requestFocus();
                layOut(shell);
                assertEquals(0, frame.getTranslateY(), platform + " not for a sheet's field");
                shell.closeSheet();
                assertSame(last, scene.getFocusOwner(), platform.name());
                assertEquals(-overlap, frame.getTranslateY(), 0.01, platform + " for the page's field again");

                MobileRoot.of(shell).setKeyboard(0, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertEquals(0, frame.getTranslateY(), platform + " back down");
                assertEquals(0, bounds(bar).getMinY(), platform.name());
            });
        }
    }

    // the keyboard's height is its overlap of the scene, which a shell above the scene's bottom edge sees less of
    @Test
    public void shellAboveTheSceneBottomLiftsByLess() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double below : new double[]{0, 34}) {
                FxPlatform.runAndWait(() -> {
                    var shell = new Shell();
                    var content = new StackPane();
                    shell.addTab("First", Icons.CHECK, new Page("First") {
                        @Override
                        public Node getContent() {
                            return content;
                        }
                    });
                    var root = new StackPane(new MobileRoot(shell));
                    root.setPadding(new Insets(0, 0, below, 0));
                    var scene = new Scene(root, PHONE_WIDTH, HEIGHT);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    scene.getPreferences().setReducedMotion(true);
                    root.resize(PHONE_WIDTH, HEIGHT);
                    root.applyCss();
                    root.layout();
                    var side = new SideSheet("Filters", new TextField("Name"));
                    side.show(shell);
                    layOut(shell);
                    String message = platform + " with " + below + " below";
                    assertEquals(HEIGHT - below, bounds(shell).getMaxY(), message);
                    assertTrue(bounds(content).getMaxY() < HEIGHT - below, message + " above the tab bar");

                    MobileRoot.of(shell).setKeyboard(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    assertEquals(KEYBOARD - below, shell.getKeyboard(), message);
                    assertEquals(HEIGHT - KEYBOARD, bounds(content).getMaxY(), 0.5, message + " pages end at the keyboard");
                    assertEquals(HEIGHT - KEYBOARD, bounds(side.getBody()).getMaxY(), 0.5, message + " body ends at the keyboard");

                    // one that ends inside what lies below the shell
                    MobileRoot.of(shell).setKeyboard(below / 2, Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    assertEquals(0, shell.getKeyboard(), message);
                    assertTrue(bounds(content).getMaxY() < HEIGHT - below, message + " no lift");
                });
            }
        }
    }

    // under reduced motion, so the keyboard jumps
    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        var content = new StackPane();
        shell.addTab("First", Icons.CHECK, new Page("First") {
            @Override
            public Node getContent() {
                return content;
            }
        });
        var scene = new Scene(new MobileRoot(shell), width, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, HEIGHT);
        MobileRoot.of(shell).layout();
        return shell;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static Bounds bounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    // [px] how far the content is scrolled
    private static double offset(ScrollPane scroll) {
        return scroll.getVvalue() * (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    private static final double PHONE_WIDTH = 393;
    private static final double TABLET_WIDTH = 840;
    private static final double HEIGHT = 700;
    private static final double KEYBOARD = 300;

}
