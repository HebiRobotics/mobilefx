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
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The surface, the handle, and the footer of a BottomSheet, which are in the scroll pane and not in the sheet. The tests
 * cover the style classes and stylesheets that they get from the sheet, where they are in a sheet that is not shown, and
 * a sheet inside of the content of another sheet.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class SheetPartsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void ruleForOneSheet() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                shell.getScene().getStylesheets().add(css(".bottom-sheet-scroll.my-sheet > .surface { -fx-background-color: red; }"));
                var other = new BottomSheet("Other");
                var mine = new BottomSheet("Mine");
                mine.getStyleClass().add("my-sheet");
                other.show(shell);
                mine.show(shell);
                waitForIdleAndLayOut(shell);
                assertEquals(Color.RED, fill(part(mine, ".surface")), platform.name());
                assertNotEquals(Color.RED, fill(part(other, ".surface")), platform.name());

                // a stylesheet that is added while the sheet shows
                other.getStyleClass().add("other-sheet");
                other.getStylesheets().add(css(".bottom-sheet-scroll.other-sheet > .surface { -fx-background-color: blue; }"));
                mine.getStyleClass().remove("my-sheet");
                waitForIdleAndLayOut(shell);
                assertEquals(Color.BLUE, fill(part(other, ".surface")), platform.name());
                assertNotEquals(Color.RED, fill(part(mine, ".surface")), platform.name());
            });
        }
    }

    @FxTest
    public void scrollPaneKeepsItsOwnClasses() {
        FxTestToolkit.runAndWait(() -> {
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

    // an app can keep the sheet, so the sheet must not keep a reference to the pane that showed it
    @FxTest
    public void followsTheSheetOnlyWhileItShows() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, 852);
            var sheet = new BottomSheet("Sheet");
            sheet.show(shell);
            waitForIdleAndLayOut(shell);
            var hidden = scroll(sheet);
            sheet.getStyleClass().add("one");
            assertTrue(hidden.getStyleClass().contains("one"));
            sheet.hide();
            waitForIdleAndLayOut(shell);

            sheet.show(shell);
            var replaced = scroll(sheet);
            sheet.show(shell);
            waitForIdleAndLayOut(shell);
            var shown = scroll(sheet);
            sheet.getStyleClass().add("two");
            assertFalse(hidden.getStyleClass().contains("two"), "hidden");
            assertFalse(replaced.getStyleClass().contains("two"), "shown again without a hide");
            assertTrue(shown.getStyleClass().contains("two"));
            sheet.hide();
            waitForIdleAndLayOut(shell);

            var page = shell.getCurrentPage();
            page.setBottomSheet(sheet);
            waitForIdleAndLayOut(shell);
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

    // only on iOS, because Android has no separate color for grouped rows
    @FxTest
    public void groupedColorsTheWholeSheet() {
        for (double[] size : new double[][]{{393, 852}, {1210, 834}, {852, 393}}) {
            FxTestToolkit.runAndWait(() -> {
                String at = size[0] + " x " + size[1];
                var shell = shell(MobileOs.IOS, size[0], size[1]);
                var content = new Region();
                content.setMinHeight(1500);
                var sheet = new BottomSheet("Sheet").add(content).setFooter(new Button("Done"));
                sheet.getStyleClass().add(Styles.GROUPED);
                sheet.show(shell);
                waitForIdleAndLayOut(shell);
                // the look of the footer over content is updated one layout later
                waitForIdleAndLayOut(shell);
                var grouped = Color.web("#f2f2f7");
                assertEquals(grouped, fill(part(sheet, ".surface")), at);
                var footer = part(sheet, ".footer");
                var under = (LinearGradient) fill(footer);
                assertEquals(grouped, under.getStops().getLast().getColor(), at + " over the content");
                assertEquals(Color.color(grouped.getRed(), grouped.getGreen(), grouped.getBlue(), 0), under.getStops().getFirst().getColor(), at);
                scroll(sheet).setVvalue(1);
                waitForIdleAndLayOut(shell);
                assertEquals(grouped, fill(footer), at + " at the end");
                assertEquals(Color.TRANSPARENT, fill(scroll(sheet)), at + " the square pane");
            });
        }
    }

    @FxTest
    public void disabledSheetDisablesItsFooter() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, 852);
            var button = new Button("Done");
            var sheet = new BottomSheet("Sheet").setFooter(button);
            sheet.setDisable(true);
            sheet.show(shell);
            waitForIdleAndLayOut(shell);
            assertTrue(button.isDisabled());
            sheet.setDisable(false);
            assertFalse(button.isDisabled());
            sheet.setDisable(true);
            assertTrue(button.isDisabled());
        });
    }

    // a sheet that is part of a page, and again after it was shown as a modal sheet
    @FxTest
    public void plainSheetHasItsHandleAndFooter() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var button = new Button("Done");
                var sheet = new BottomSheet("Sheet").setFooter(button);
                var holder = new VBox(sheet);
                var page = shell.getCurrentPage();
                ((StackPane) page.getContent()).getChildren().add(holder);
                waitForIdleAndLayOut(shell);
                var before = assertInSheet(sheet, button, platform + " from the start");

                holder.getChildren().clear();
                sheet.show(shell);
                waitForIdleAndLayOut(shell);
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform.name());
                // Moved up and with content behind it. The footer in the page must not keep either.
                sheet.getFooter().setTranslateY(-20);
                sheet.getFooter().pseudoClassStateChanged(PseudoClass.getPseudoClass("content-under"), true);
                sheet.hide();
                waitForIdleAndLayOut(shell);
                holder.getChildren().add(sheet);
                waitForIdleAndLayOut(shell);
                assertEquals(before, assertInSheet(sheet, button, platform + " hidden"));

                holder.getChildren().clear();
                page.setBottomSheet(sheet);
                waitForIdleAndLayOut(shell);
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform.name());
                page.setBottomSheet(null);
                holder.getChildren().add(sheet);
                waitForIdleAndLayOut(shell);
                assertEquals(before, assertInSheet(sheet, button, platform + " undocked"));

                holder.getChildren().clear();
                sheet.show(shell);
                waitForIdleAndLayOut(shell);
                disposeSkin(scroll(sheet));
                assertTrue(isIn(button, sheet), platform + " without the skin");
            });
        }
    }

    // the previous pane keeps its skin, which may be disposed later
    @FxTest
    public void nextPaneKeepsTheHandleAndFooter() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var sheet = new BottomSheet("Sheet").setFooter(new Button("Done"));
                sheet.show(shell);
                waitForIdleAndLayOut(shell);
                var shownFirst = scroll(sheet);
                sheet.show(shell);
                waitForIdleAndLayOut(shell);
                disposeSkin(shownFirst);
                waitForIdleAndLayOut(shell);
                assertSame(scroll(sheet), sheet.getHandle().getParent(), platform + " shown again");
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform + " shown again");
                sheet.hide();
                waitForIdleAndLayOut(shell);

                var page = shell.getCurrentPage();
                page.setBottomSheet(sheet);
                waitForIdleAndLayOut(shell);
                var dockedFirst = scroll(sheet);
                var area = new StackPane();
                var dock = ModalSheet.dock(area, sheet);
                area.getChildren().add(dock);
                ((StackPane) page.getContent()).getChildren().add(area);
                waitForIdleAndLayOut(shell);
                disposeSkin(dockedFirst);
                waitForIdleAndLayOut(shell);
                assertNotSame(dockedFirst, scroll(sheet));
                assertSame(scroll(sheet), sheet.getHandle().getParent(), platform + " docked again");
                assertSame(scroll(sheet), sheet.getFooter().getParent(), platform + " docked again");
            });
        }
    }

    // the inner sheet has a separate size and footer from the sheet around it
    @FxTest
    public void sheetInsideAnotherSheet() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var button = new Button("Done");
                var nested = new BottomSheet("Nested").setFooter(button);
                shell.showSheet(new StackPane(nested));
                waitForIdleAndLayOut(shell);
                assertInSheet(nested, button, platform + " in a region");
                nested.setSizing(BottomSheet.Sizing.PAGE);
                waitForIdleAndLayOut(shell);
                double height = nested.getHeight();
                shell.hideSheets();
                waitForIdleAndLayOut(shell);

                var popover = new Popover(new StackPane(nested));
                popover.show(shell.lookup(".top-app-bar"));
                waitForIdleAndLayOut(shell);
                assertInSheet(nested, button, platform + " in a popover's sheet");
                popover.hide();
                waitForIdleAndLayOut(shell);

                var around = new BottomSheet("Around").add(new VBox(nested)).setFooter(new Button("Around")).setDetents(Detent.LARGE);
                around.show(shell);
                waitForIdleAndLayOut(shell);
                assertInSheet(nested, button, platform + " in another sheet");
                assertEquals(height, nested.getHeight(), platform + " as tall as its content");
                assertSame(scroll(around), around.getFooter().getParent());
                assertEquals(1, ((Color) fill(nested)).getOpacity(), platform + " a surface of its own");
                assertEquals(0, ((Color) fill(around)).getOpacity(), platform + " on the pane's surface");
                around.hide();
                waitForIdleAndLayOut(shell);
            });
        }
    }

    // in Compose the content ends below the handle, and UIKit draws the grabber over the header
    @FxTest
    public void stickyHeaderPinsBelowTheHandleOrUnderIt() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, 852);
                var header = new ListSection("Section");
                header.setSticky(true);
                var rows = new Region();
                rows.setMinHeight(1500);
                var sheet = new BottomSheet("Sheet").add(new VBox(header, rows));
                sheet.show(shell);
                waitForIdleAndLayOut(shell);
                scroll(sheet).setVvalue(0.5);
                waitForIdleAndLayOut(shell);
                var pinned = scroll(sheet).lookup(".list-header.pinned");
                assertTrue(pinned.isVisible(), platform.name());
                double top = platform.isAndroid() ? Nodes.getSceneBounds(sheet.getHandle()).getMaxY()
                        : Nodes.getSceneBounds(scroll(sheet).lookup(".surface")).getMinY();
                assertEquals(top, Nodes.getSceneBounds(pinned).getMinY(), 0.5, platform.name());
                assertTrue(sheet.getHandle().getViewOrder() < pinned.getViewOrder(), platform.name());
            });
        }
    }

    // A new view of the page docks the sheet again while the old view is still laid out. The window is as wide as a
    // tablet, because the card on an iPhone ends at the footer.
    @FxTest
    public void oldDockLeavesTheFooterAlone() {
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 700, 852);
                var content = new Region();
                content.setMinHeight(1500);
                var sheet = new BottomSheet("Sheet").add(content).setFooter(new Button("Done")).setDetents(Detent.height(200), Detent.LARGE);
                var page = shell.getCurrentPage();
                page.setBottomSheet(sheet);
                waitForIdleAndLayOut(shell);
                var old = ModalSheet.of(sheet);
                var area = new StackPane();
                ((StackPane) page.getContent()).getChildren().add(area);
                area.getChildren().add(ModalSheet.dock(area, sheet));
                waitForIdleAndLayOut(shell);
                double up = sheet.getFooter().getTranslateY();
                assertTrue(up < 0, platform + " " + up);
                old.resize(700, 300);
                old.layout();
                assertEquals(up, sheet.getFooter().getTranslateY(), platform.name());
            });
        }
    }

    // removes the content first, because ScrollPaneSkin still listens to it after dispose
    private static void disposeSkin(ScrollPane pane) {
        pane.setContent(null);
        pane.setSkin(null);
    }

    // Checks that the parts are in the sheet, laid out, and styled. Returns the positions.
    private static String assertInSheet(BottomSheet sheet, Button button, String at) {
        var grab = (Region) sheet.lookup(".grab");
        assertNotNull(grab, at);
        assertTrue(isIn(button, sheet), at);
        assertEquals(4, grab.getHeight(), at);
        assertNotNull(grab.getBackground(), at);
        assertTrue(button.getWidth() > 300, at + " " + button.getWidth());
        assertNotNull(sheet.getFooter().getBackground(), at);
        var bounds = Nodes.getSceneBounds(sheet);
        assertTrue(bounds.contains(Nodes.getSceneBounds(grab)), at);
        assertTrue(bounds.contains(Nodes.getSceneBounds(button)), at);
        assertTrue(Nodes.getSceneBounds(button).getMinY() > Nodes.getSceneBounds(sheet.lookup(".title")).getMaxY(), at);
        return sheet.sceneToLocal(Nodes.getSceneBounds(grab)) + " " + sheet.sceneToLocal(Nodes.getSceneBounds(button)) + " " + fill(sheet.getFooter());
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
        FxTestToolkit.runLayoutPulse(scene);
        return shell;
    }

    private static void waitForIdleAndLayOut(Shell shell) {
        FxTestToolkit.waitForIdle();
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
