package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.BottomSheet.Detent;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A BottomSheet's surface, handle, and footer, which its scroll pane shows beside it: the style classes and stylesheets
 * they take from the sheet, their place in a sheet that nothing shows, and a sheet inside another sheet's content
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class SheetPartsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void ruleForOneSheet() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                shell.getScene().getStylesheets().add(css(".bottom-sheet-scroll.my-sheet > .surface { -fx-background-color: red; }"));
                var other = new BottomSheet("Other");
                var mine = new BottomSheet("Mine");
                mine.getStyleClass().add("my-sheet");
                other.show(shell);
                mine.show(shell);
                settle(shell);
                assertEquals(Color.RED, fill(part(mine, ".surface")), platform.name());
                assertNotEquals(Color.RED, fill(part(other, ".surface")), platform.name());

                // a stylesheet of the sheet, added while it shows
                other.getStyleClass().add("other-sheet");
                other.getStylesheets().add(css(".bottom-sheet-scroll.other-sheet > .surface { -fx-background-color: blue; }"));
                mine.getStyleClass().remove("my-sheet");
                settle(shell);
                assertEquals(Color.BLUE, fill(part(other, ".surface")), platform.name());
                assertNotEquals(Color.RED, fill(part(mine, ".surface")), platform.name());
            });
        }
    }

    @FxTest
    public void scrollPaneKeepsItsOwnClasses() {
        FxTester.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, 852);
            var sheet = new BottomSheet("Sheet");
            sheet.show(shell);
            var classes = scroll(sheet).getStyleClass();
            var own = List.copyOf(classes);
            sheet.getStyleClass().addAll("sheet-scroll", "mine", "bottom-sheet-scroll");
            assertTrue(classes.contains("mine"));
            assertFalse(classes.contains("bottom-sheet"));
            sheet.getStyleClass().removeAll("sheet-scroll", "mine", "bottom-sheet-scroll");
            assertEquals(own, classes);
        });
    }

    // the app may keep the sheet, which must not hold the pane it showed in
    @FxTest
    public void followsTheSheetOnlyWhileItShows() {
        FxTester.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, 852);
            var sheet = new BottomSheet("Sheet");
            sheet.show(shell);
            settle(shell);
            var hidden = scroll(sheet);
            sheet.getStyleClass().add("one");
            assertTrue(hidden.getStyleClass().contains("one"));
            sheet.hide();
            settle(shell);

            sheet.show(shell);
            var replaced = scroll(sheet);
            sheet.show(shell);
            settle(shell);
            var shown = scroll(sheet);
            sheet.getStyleClass().add("two");
            assertFalse(hidden.getStyleClass().contains("two"), "hidden");
            assertFalse(replaced.getStyleClass().contains("two"), "shown again without a hide");
            assertTrue(shown.getStyleClass().contains("two"));
            sheet.hide();
            settle(shell);

            var page = shell.getCurrentPage();
            page.setBottomSheet(sheet);
            settle(shell);
            var docked = scroll(sheet);
            var again = ModalSheet.dock(new StackPane(), sheet);
            sheet.getStyleClass().add("three");
            assertFalse(docked.getStyleClass().contains("three"), "docked again");
            assertTrue(((ScrollPane) again.getChildren().getFirst()).getStyleClass().contains("three"));
            page.setBottomSheet(null);
            sheet.getStyleClass().add("four");
            assertFalse(((ScrollPane) again.getChildren().getFirst()).getStyleClass().contains("four"), "undocked");
        });
    }

    // on iOS, Android has no color of its own for grouped rows
    @FxTest
    public void groupedColorsTheWholeSheet() {
        for (double[] size : new double[][]{{393, 852}, {1210, 834}, {852, 393}}) {
            FxTester.runAndWait(() -> {
                String at = size[0] + " x " + size[1];
                var shell = shell(MobileOs.IOS, size[0], size[1]);
                var content = new Region();
                content.setMinHeight(1500);
                var sheet = new BottomSheet("Sheet").content(content).footer(new Button("Done"));
                sheet.getStyleClass().add(Styles.GROUPED);
                sheet.show(shell);
                settle(shell);
                // the footer's look over content, from the layout before
                settle(shell);
                var grouped = Color.web("#f2f2f7");
                assertEquals(grouped, fill(part(sheet, ".surface")), at);
                var footer = part(sheet, ".footer");
                var under = (LinearGradient) fill(footer);
                assertEquals(grouped, under.getStops().getLast().getColor(), at + " over the content");
                assertEquals(Color.color(grouped.getRed(), grouped.getGreen(), grouped.getBlue(), 0), under.getStops().getFirst().getColor(), at);
                scroll(sheet).setVvalue(1);
                settle(shell);
                assertEquals(grouped, fill(footer), at + " at the end");
                assertEquals(Color.TRANSPARENT, fill(scroll(sheet)), at + " the square pane");
            });
        }
    }

    @FxTest
    public void disabledSheetDisablesItsFooter() {
        FxTester.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, 852);
            var button = new Button("Done");
            var sheet = new BottomSheet("Sheet").footer(button);
            sheet.setDisable(true);
            sheet.show(shell);
            settle(shell);
            assertTrue(button.isDisabled());
            sheet.setDisable(false);
            assertFalse(button.isDisabled());
            sheet.setDisable(true);
            assertTrue(button.isDisabled());
        });
    }

    // in a page, and again once it is no longer a sheet
    @FxTest
    public void plainSheetHasItsHandleAndFooter() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var button = new Button("Done");
                var sheet = new BottomSheet("Sheet").footer(button);
                var holder = new VBox(sheet);
                var page = shell.getCurrentPage();
                ((StackPane) page.getContent()).getChildren().add(holder);
                settle(shell);
                var before = assertInSheet(sheet, button, platform + " from the start");

                holder.getChildren().clear();
                sheet.show(shell);
                settle(shell);
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform.name());
                // moved up and with content under it, neither of which the plain one has
                sheet.getFooter().setTranslateY(-20);
                sheet.getFooter().pseudoClassStateChanged(PseudoClass.getPseudoClass("content-under"), true);
                sheet.hide();
                settle(shell);
                holder.getChildren().add(sheet);
                settle(shell);
                assertEquals(before, assertInSheet(sheet, button, platform + " hidden"));

                holder.getChildren().clear();
                page.setBottomSheet(sheet);
                settle(shell);
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform.name());
                page.setBottomSheet(null);
                holder.getChildren().add(sheet);
                settle(shell);
                assertEquals(before, assertInSheet(sheet, button, platform + " undocked"));

                holder.getChildren().clear();
                sheet.show(shell);
                settle(shell);
                disposeSkin(scroll(sheet));
                assertTrue(isIn(button, sheet), platform + " without the skin");
            });
        }
    }

    // the pane before keeps its skin, which may go later
    @FxTest
    public void nextPaneKeepsTheHandleAndFooter() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var sheet = new BottomSheet("Sheet").footer(new Button("Done"));
                sheet.show(shell);
                settle(shell);
                var shownFirst = scroll(sheet);
                sheet.show(shell);
                settle(shell);
                disposeSkin(shownFirst);
                settle(shell);
                assertSame(scroll(sheet), sheet.getHandle().getParent(), platform + " shown again");
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform + " shown again");
                sheet.hide();
                settle(shell);

                var page = shell.getCurrentPage();
                page.setBottomSheet(sheet);
                settle(shell);
                var dockedFirst = scroll(sheet);
                var area = new StackPane();
                var dock = ModalSheet.dock(area, sheet);
                area.getChildren().add(dock);
                ((StackPane) page.getContent()).getChildren().add(area);
                settle(shell);
                disposeSkin(dockedFirst);
                settle(shell);
                assertNotSame(dockedFirst, scroll(sheet));
                assertSame(scroll(sheet), sheet.getHandle().getParent(), platform + " docked again");
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform + " docked again");
            });
        }
    }

    // its size and footer are its own, not those of the sheet around it
    @FxTest
    public void sheetInsideAnotherSheet() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var button = new Button("Done");
                var nested = new BottomSheet("Nested").footer(button);
                shell.showSheet(new StackPane(nested));
                settle(shell);
                assertInSheet(nested, button, platform + " in a region");
                nested.setSizing(BottomSheet.Sizing.PAGE);
                settle(shell);
                double height = nested.getHeight();
                shell.hideSheet();
                settle(shell);

                var popover = new Popover(new StackPane(nested));
                popover.show(shell.lookup(".top-app-bar"));
                settle(shell);
                assertInSheet(nested, button, platform + " in a popover's sheet");
                popover.hide();
                settle(shell);

                var around = new BottomSheet("Around").content(new VBox(nested)).footer(new Button("Around")).detents(Detent.LARGE);
                around.show(shell);
                settle(shell);
                assertInSheet(nested, button, platform + " in another sheet");
                assertEquals(height, nested.getHeight(), platform + " as tall as its content");
                assertSame(scroll(around), around.getFooter().getParent());
                assertEquals(1, ((Color) fill(nested)).getOpacity(), platform + " a surface of its own");
                assertEquals(0, ((Color) fill(around)).getOpacity(), platform + " on the pane's surface");
                around.hide();
                settle(shell);
            });
        }
    }

    // Compose's content ends below the handle, and UIKit draws the grabber over the header
    @FxTest
    public void stickyHeaderPinsBelowTheHandleOrUnderIt() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var header = new ListSection("Section");
                header.setSticky(true);
                var rows = new Region();
                rows.setMinHeight(1500);
                var sheet = new BottomSheet("Sheet").content(new VBox(header, rows));
                sheet.show(shell);
                settle(shell);
                scroll(sheet).setVvalue(0.5);
                settle(shell);
                var pinned = scroll(sheet).lookup(".list-header.pinned");
                assertTrue(pinned.isVisible(), platform.name());
                double top = platform == MobileOs.ANDROID ? Nodes.sceneBounds(sheet.getHandle()).getMaxY()
                        : Nodes.sceneBounds(scroll(sheet).lookup(".surface")).getMinY();
                assertEquals(top, Nodes.sceneBounds(pinned).getMinY(), 0.5, platform.name());
                assertTrue(sheet.getHandle().getViewOrder() < pinned.getViewOrder(), platform.name());
            });
        }
    }

    // a new view of the page docks the sheet again while the old view is still laid out. As wide as a tablet, since an
    // iPhone's card ends at its footer
    @FxTest
    public void oldDockLeavesTheFooterAlone() {
        for (MobileOs platform : PLATFORMS) {
            FxTester.runAndWait(() -> {
                var shell = shell(platform, 700, 852);
                var content = new Region();
                content.setMinHeight(1500);
                var sheet = new BottomSheet("Sheet").content(content).footer(new Button("Done")).detents(Detent.height(200), Detent.LARGE);
                var page = shell.getCurrentPage();
                page.setBottomSheet(sheet);
                settle(shell);
                var old = ModalSheet.of(sheet);
                var area = new StackPane();
                ((StackPane) page.getContent()).getChildren().add(area);
                area.getChildren().add(ModalSheet.dock(area, sheet));
                settle(shell);
                double up = sheet.getFooter().getTranslateY();
                assertTrue(up < 0, platform + " " + up);
                old.resize(700, 300);
                old.layout();
                assertEquals(up, sheet.getFooter().getTranslateY(), platform.name());
            });
        }
    }

    // without its content before, whose changes ScrollPaneSkin still follows once it is disposed
    private static void disposeSkin(ScrollPane pane) {
        pane.setContent(null);
        pane.setSkin(null);
    }

    // in the sheet, laid out and styled. Returns where they are
    private static String assertInSheet(BottomSheet sheet, Button button, String at) {
        var grab = (Region) sheet.lookup(".grab");
        assertNotNull(grab, at);
        assertTrue(isIn(button, sheet), at);
        assertEquals(4, grab.getHeight(), at);
        assertNotNull(grab.getBackground(), at);
        assertTrue(button.getWidth() > 300, at + " " + button.getWidth());
        assertNotNull(sheet.getFooter().getBackground(), at);
        var bounds = Nodes.sceneBounds(sheet);
        assertTrue(bounds.contains(Nodes.sceneBounds(grab)), at);
        assertTrue(bounds.contains(Nodes.sceneBounds(button)), at);
        assertTrue(Nodes.sceneBounds(button).getMinY() > Nodes.sceneBounds(sheet.lookup(".title")).getMaxY(), at);
        return sheet.sceneToLocal(Nodes.sceneBounds(grab)) + " " + sheet.sceneToLocal(Nodes.sceneBounds(button)) + " " + fill(sheet.getFooter());
    }

    private static boolean isIn(Node node, Node parent) {
        for (var each = node; each != null; each = each.getParent()) {
            if (each == parent) {
                return true;
            }
        }
        return false;
    }

    private static ScrollPane scroll(BottomSheet sheet) {
        return (ScrollPane) ModalSheet.of(sheet).getChildren().getLast();
    }

    private static Region part(BottomSheet sheet, String selector) {
        return (Region) scroll(sheet).lookup(selector);
    }

    private static Paint fill(Region region) {
        return region.getBackground().getFills().getFirst().getFill();
    }

    private static String css(String rules) {
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(rules.getBytes(StandardCharsets.UTF_8));
    }

    private static Shell shell(MobileOs platform, double width, double height) {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(24, 0, 20, 0));
        FxTester.layoutPulse(scene);
        return shell;
    }

    private static void settle(Shell shell) {
        FxTester.finishTransitions();
        FxTester.layoutPulse(shell.getScene());
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
