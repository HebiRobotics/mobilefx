package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A BottomSheet's own content: below what came before, edge to edge across the sheet, and scrolling with the sheet;
 * the footer that stays at the bottom while it scrolls and above the keyboard, and the action beside the title
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class SheetContentTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void belowWhatCameBeforeEdgeToEdge() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                // six cells of 80 px that do not fit one row of the 400 px sheet
                var cells = new FlowPane();
                for (int i = 0; i < 6; i++) {
                    cells.getChildren().add(cell(80, 56));
                }
                var bottomSheet = new BottomSheet("Reaction").message("Pick one").content(cells);
                assertSame(cells, bottomSheet.getChildren().getLast(), platform.name());
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var message = bottomSheet.lookup(".message");
                assertTrue(Nodes.sceneBounds(cells).getMinY() >= Nodes.sceneBounds(message).getMaxY() - 0.5, platform + " below the message");
                assertEquals(Nodes.sceneBounds(bottomSheet).getWidth(), cells.getWidth(), 0.5, platform + " edge to edge");
                assertEquals(112, cells.getHeight(), 0.5, platform + " wraps to a second row");
            });
        }
    }

    @FxTest
    public void scrollsWithTheSheet() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var bottomSheet = new BottomSheet("Tall").content(cell(100, 2000));
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                assertEquals(HEIGHT * 0.92, scroll.getHeight(), 0.5, platform + " up to most of the screen");
                assertTrue(scroll.getContent().getLayoutBounds().getHeight() > scroll.getViewportBounds().getHeight(),
                        platform + " scrolls in the sheet");
            });
        }
    }

    @FxTest
    public void footerStaysAtTheBottomWhileTheContentScrolls() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var add = new Button("Add");
                var bottomSheet = new BottomSheet("Tall").footer(add).content(cell(100, 2000));
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                var footer = (Region) add.getParent();
                double bottom = viewportBottom(scroll) - bottomSheet.snappedBottomInset() - footer.snappedBottomInset();
                assertEquals(bottom, Nodes.sceneBounds(add).getMaxY(), 0.5, platform + " at the bottom of the viewport");
                assertTrue(contentUnder(footer), platform + " over the content");

                scroll.setVvalue(0.5);
                layOut(root);
                assertEquals(bottom, Nodes.sceneBounds(add).getMaxY(), 0.5, platform + " stays while the content scrolls");
                assertTrue(contentUnder(footer), platform.name());

                scroll.setVvalue(scroll.getVmax());
                layOut(root);
                assertEquals(bottom, Nodes.sceneBounds(add).getMaxY(), 0.5, platform + " at the end of the content");
                assertFalse(contentUnder(footer), platform + " with nothing under it");
            });
        }
    }

    @FxTest
    public void footerStaysAboveTheKeyboard() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var add = new Button("Add");
                var bottomSheet = new BottomSheet("Tall").content(cell(100, 2000)).footer(add);
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                root.applyKeyboard(300, Duration.ZERO, null);
                FxTester.layoutPulse(root.getScene());
                var footer = (Region) add.getParent();
                double above = HEIGHT - 300 - Nodes.sceneBounds(add).getMaxY() - footer.snappedBottomInset();
                assertEquals(Shell.KEYBOARD_GAP, above, 0.5, platform + " a gap above the keyboard");
                assertTrue(Nodes.sceneBounds(footer).getMinY() >= Nodes.sceneBounds(scroll(sheet)).getMinY(), platform + " in the sheet");
                root.applyKeyboard(0, Duration.ZERO, null);
                FxTester.layoutPulse(root.getScene());
            });
        }
    }

    @FxTest
    public void footerCoversTheSafeAreaBelowIt() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("One", Icons.CHECK, new Page("One", new StackPane()));
                shell.safeAreaProperty().set(new Insets(24, 0, 48, 0));
                var root = root(platform, shell);
                var add = new Button("Add");
                var bottomSheet = new BottomSheet("Tall").content(cell(100, 2000)).footer(add);
                bottomSheet.show(shell);
                layOut(root);
                var footer = add.getParent();
                double bottom = viewportBottom(scroll(ModalSheet.of(bottomSheet)));
                assertTrue(Nodes.sceneBounds(add).getMaxY() <= bottom - 48, platform + " above the navigation bar");
                assertEquals(bottom, Nodes.sceneBounds(footer).getMaxY(), 0.5, platform + " over the content down to the bottom edge");
                // an iPhone card's rounded surface reaches above it
                assertEquals(footer.getLayoutBounds(), footer.getClip().getBoundsInLocal(), platform + " clipped to itself");
            });
        }
    }

    @FxTest
    public void footerLastWhereverItIsAdded() {
        FxTester.runAndWait(() -> {
            var add = new Button("Add");
            var cell = cell(100, 50);
            var bottomSheet = new BottomSheet("Robot").footer(add).message("Pick one").content(cell);
            var children = bottomSheet.getChildren();
            assertSame(cell, children.get(children.size() - 2), "its place after the content");
            assertTrue(children.indexOf(bottomSheet.lookup(".title")) < children.indexOf(bottomSheet.lookup(".message")));
            var content = new StackPane();
            var root = root(MobileOs.IOS, content);
            var sheet = ModalSheet.show(content, bottomSheet, null);
            layOut(root);
            var parts = scroll(sheet).getChildrenUnmodifiable();
            assertTrue(parts.indexOf(add.getParent()) > parts.indexOf(scroll(sheet).lookup(".viewport")), "read after the content");
            assertTrue(parts.indexOf(scroll(sheet).lookup(".handle")) < parts.indexOf(scroll(sheet).lookup(".viewport")), "read before it");
        });
    }

    @FxTest
    public void headerActionBesideTheTitle() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var done = new Button("Done");
                var bottomSheet = new BottomSheet("Edit").closeAction(() -> {}).headerAction(done).message("Name");
                ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var title = bottomSheet.lookup(".title");
                var close = bottomSheet.lookup(".header > .icon-button");
                var header = title.getParent();
                assertEquals(List.of(close, title, done), header.getChildrenUnmodifiable(), platform + " read in that order");
                assertTrue(Nodes.sceneBounds(close).getMaxX() <= Nodes.sceneBounds(title).getMinX() + 0.5, platform + " close leading");
                assertTrue(Nodes.sceneBounds(done).getMinX() >= Nodes.sceneBounds(title).getMaxX() - 0.5, platform + " action trailing");
                assertEquals(Nodes.sceneBounds(title).getCenterY(), Nodes.sceneBounds(done).getCenterY(), 1, platform + " in the title's row");
                assertSame(header, bottomSheet.getChildren().get(1), platform + " below the handle");
            });
        }
    }

    @FxTest
    public void headerActionAloneTrailing() {
        FxTester.runAndWait(() -> {
            var done = new Button("Done");
            var bottomSheet = new BottomSheet("Edit").headerAction(done);
            var title = bottomSheet.lookup(".title");
            assertEquals(List.of(title, done), title.getParent().getChildrenUnmodifiable());
            var save = new Button("Save");
            bottomSheet.headerAction(save).closeAction(() -> {});
            var close = bottomSheet.lookup(".header > .icon-button");
            assertEquals(List.of(close, title, save), title.getParent().getChildrenUnmodifiable(), "replaced, close leading");
        });
    }

    private static boolean contentUnder(Node footer) {
        return footer.getPseudoClassStates().contains(PseudoClass.getPseudoClass("content-under"));
    }

    private static double viewportBottom(ScrollPane scroll) {
        return scroll.localToScene(0, scroll.snappedTopInset() + scroll.getViewportBounds().getHeight()).getY();
    }

    private static Region cell(double width, double height) {
        var cell = new Region();
        cell.setMinSize(width, height);
        cell.setPrefSize(width, height);
        return cell;
    }

    private static MobileRoot root(MobileOs platform, Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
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

    private static final double WIDTH = 400;
    private static final double HEIGHT = 800;

}
