package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The keyboard keeps a focused field in a side sheet, also one focused while it is up, a popover's bubble and its compact sheet above it, the
 * side sheet at full height, and its hiding restores the layout. Android pans a page that cannot scroll, and its Done keeps the focus.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellKeyboardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void sideSheetScrollsTheFieldAboveIt() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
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
                        .filter(node -> Nodes.getSceneBounds(node).getMaxY() > HEIGHT - KEYBOARD && Nodes.getSceneBounds(node).getMaxY() < Nodes.getSceneBounds(scroll).getMaxY())
                        .findFirst().orElseThrow();
                field.requestFocus();
                assertSame(field, shell.getScene().getFocusOwner());

                MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.millis(250), Motion.STANDARD);
                layOut(shell);
                assertTrue(Nodes.getSceneBounds(field).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard");
                assertTrue(Nodes.getSceneBounds(field).getMinY() >= Nodes.getSceneBounds(scroll).getMinY(), platform + " still in the viewport");
                assertEquals(HEIGHT, panel.getHeight(), platform + " full height");
                assertTrue(Nodes.getSceneBounds(body).getMaxY() <= HEIGHT - KEYBOARD + 0.5, platform + " body above it");

                MobileRoot.of(shell).setKeyboardOverlap(0, Duration.millis(250), Motion.STANDARD);
                layOut(shell);
                assertEquals(bodyHeight, body.getHeight(), platform + " restored");
                assertEquals(HEIGHT, panel.getHeight());
            });
        }
    }

    @FxTest
    public void nextFieldUnderTheKeyboardRises() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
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
                MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                // the next field of a form under the keyboard, below the body that ends above it
                var next = fields.getChildren().stream()
                        .filter(node -> Nodes.getSceneBounds(node).getMinY() > Nodes.getSceneBounds(scroll).getMaxY())
                        .findFirst().orElseThrow();

                next.requestFocus();
                assertSame(next, shell.getScene().getFocusOwner());
                layOut(shell);
                assertTrue(Nodes.getSceneBounds(next).getMaxY() + Shell.KEYBOARD_GAP <= HEIGHT - KEYBOARD + 0.5, platform + " above the keyboard at " + Nodes.getSceneBounds(next));
                assertTrue(Nodes.getSceneBounds(next).getMinY() >= Nodes.getSceneBounds(scroll).getMinY(), platform + " still in the viewport");
            });
        }
    }

    @FxTest
    public void bubbleMovesUpAndShrinks() {
        FxTestToolkit.runAndWait(() -> {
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
            var before = Nodes.getSceneBounds(bubble);
            assertEquals(Nodes.getSceneBounds(anchor).getMaxY() + 13, before.getMinY(), 0.5, "under the anchor");
            assertTrue(before.getMaxY() > HEIGHT - 450, "the keyboard would cover it");
            field.requestFocus();

            MobileRoot.of(shell).setKeyboardOverlap(450, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertTrue(Nodes.getSceneBounds(field).getMaxY() <= HEIGHT - 450, "above the keyboard");
            assertEquals(before.getHeight(), bubble.getHeight(), 0.5, "moved, not shrunk");
            assertFalse(popover.getArrow().isVisible(), "off its anchor");

            // a keyboard over most of the screen leaves it between the margins
            MobileRoot.of(shell).setKeyboardOverlap(600, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(8, Nodes.getSceneBounds(bubble).getMinY(), 0.5);
            assertEquals(HEIGHT - 600 - 8, Nodes.getSceneBounds(bubble).getMaxY(), 0.5);
            // shorter than its content, which scrolls the field into view
            assertTrue(content.getHeight() > bubble.getHeight());
            assertTrue(Nodes.getSceneBounds(field).getMaxY() <= Nodes.getSceneBounds(bubble).getMaxY() + 0.5, "the field shows at " + Nodes.getSceneBounds(field));
            assertTrue(Nodes.getSceneBounds(field).getMinY() >= Nodes.getSceneBounds(bubble).getMinY() - 0.5);

            MobileRoot.of(shell).setKeyboardOverlap(0, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertEquals(before, Nodes.getSceneBounds(bubble));
            assertTrue(popover.getArrow().isVisible());
        });
    }

    @FxTest
    public void compactSheetRises() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, PHONE_WIDTH);
            var field = new TextField("Name");
            var content = new VBox(field);
            content.setPadding(new Insets(16));
            var popover = new Popover(content);
            popover.show(shell.lookup(".top-app-bar"));
            layOut(shell);
            assertTrue(shell.isSheetShowing());
            var before = Nodes.getSceneBounds(field);
            assertTrue(before.getMaxY() > HEIGHT - KEYBOARD, "the keyboard would cover it");
            field.requestFocus();

            MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertTrue(Nodes.getSceneBounds(field).getMaxY() <= HEIGHT - KEYBOARD, "above the keyboard");

            MobileRoot.of(shell).setKeyboardOverlap(0, Duration.millis(250), Motion.STANDARD);
            layOut(shell);
            assertEquals(before, Nodes.getSceneBounds(field));
        });
    }

    // a page's own scroll pane gets its height back with the scroll it had, no farther than its end
    @FxTest
    public void pageRestsAtItsEndAfterTheKeyboard() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, new Page("First", scroll));
                // a second tab, whose bar shows
                shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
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

                MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertTrue(Nodes.getSceneBounds(last).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard at " + Nodes.getSceneBounds(last));
                assertTrue(offset(scroll) > end, platform + " scrolled into the keyboard's room, " + offset(scroll) + " of " + end);

                MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertEquals(end, offset(scroll), 0.5, platform + " at its end");
                // above UITabBar's capsule, which floats over the page's end
                double inset = shell.getCurrentPage().getBottomContentInset();
                assertEquals(platform.isIos(), inset > 0, platform.name());
                assertEquals(Nodes.getSceneBounds(scroll).getMaxY() - scroll.snappedBottomInset() - inset, Nodes.getSceneBounds(last).getMaxY(), 0.5, platform + " no room under the last field");
            });
        }
    }

    // Android's window pans for a field that nothing scrolls above the keyboard, top bar included, UIKit moves
    // nothing. Under reduced motion the frame is there at once, also for the next field.
    @FxTest
    public void pageThatCannotScrollPansOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var first = new TextField("First");
                var space = new Region();
                space.setMinHeight(400);
                var last = new TextField("Last");
                var content = new VBox(first, space, last);
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, new Page("First", content));
                var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).resize(PHONE_WIDTH, HEIGHT);
                layOut(shell);
                var frame = shell.lookup(".frame");
                var bar = shell.getCurrentPage().getTopAppBar();
                last.requestFocus();
                double overlap = Nodes.getSceneBounds(last).getMaxY() - (HEIGHT - KEYBOARD);
                assertTrue(overlap > 0 && Nodes.getSceneBounds(last).getMaxY() < HEIGHT, platform + " where the keyboard will be: " + Nodes.getSceneBounds(last));

                MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                if (platform.isIos()) {
                    assertEquals(0, frame.getTranslateY(), platform.name());
                    assertEquals(0, Nodes.getSceneBounds(bar).getMinY(), platform + " top bar stays");
                    assertTrue(Nodes.getSceneBounds(last).getMaxY() > HEIGHT - KEYBOARD, platform + " under the keyboard at " + Nodes.getSceneBounds(last));
                    return;
                }
                assertEquals(-overlap, frame.getTranslateY(), 0.01, platform + " up by what the keyboard covered");
                assertEquals(HEIGHT - KEYBOARD, Nodes.getSceneBounds(last).getMaxY(), 0.01, platform + " field's bottom on the keyboard");
                assertEquals(-overlap, Nodes.getSceneBounds(bar).getMinY(), 0.01, platform + " top bar along");
                assertEquals(HEIGHT, Nodes.getSceneBounds(shell).getMaxY(), platform + " shell stays");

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
                shell.hideSheets();
                assertSame(last, scene.getFocusOwner(), platform.name());
                assertEquals(-overlap, frame.getTranslateY(), 0.01, platform + " for the page's field again");

                MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertEquals(0, frame.getTranslateY(), platform + " back down");
                assertEquals(0, Nodes.getSceneBounds(bar).getMinY(), platform.name());
            });
        }
    }

    // A UIStackView of six rows of 60 pt with a UITextField last keeps every frame while the keyboard covers the field
    // (iPhone 14 Pro, iOS 27), and the S20's window pans at its full height. So rows that could shrink keep their
    // heights, also while the keyboard leaves after the field lost the focus.
    @FxTest
    public void pageThatCannotScrollKeepsItsRows() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var content = new VBox(8);
                for (int i = 0; i < 6; i++) {
                    var row = new Region();
                    row.setPrefHeight(60);
                    content.getChildren().add(row);
                }
                var last = new TextField("Last");
                content.getChildren().add(last);
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, new Page("First", content));
                var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).resize(PHONE_WIDTH, HEIGHT);
                layOut(shell);
                var frame = shell.lookup(".frame");
                var rows = content.getChildren();
                var rest = rows.stream().map(Nodes::getSceneBounds).toList();
                for (Bounds row : rest.subList(0, 6)) {
                    assertEquals(60, row.getHeight(), platform + " row at its height");
                }
                last.requestFocus();
                double overlap = Nodes.getSceneBounds(last).getMaxY() - (HEIGHT - KEYBOARD);
                assertTrue(overlap > 0 && Nodes.getSceneBounds(last).getMaxY() < HEIGHT, platform + " where the keyboard will be: " + Nodes.getSceneBounds(last));
                double pan = platform.isIos() ? 0 : -overlap;

                // on its way up, up, and on its way down once return gave the focus to the shell
                for (double keyboard : new double[]{KEYBOARD / 2, KEYBOARD, -KEYBOARD / 2}) {
                    if (keyboard < 0) {
                        shell.requestFocus();
                        assertSame(shell, scene.getFocusOwner(), platform.name());
                    }
                    MobileRoot.of(shell).setKeyboardOverlap(Math.abs(keyboard), Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    String message = platform + " with the keyboard at " + keyboard;
                    for (int i = 0; i < rows.size(); i++) {
                        assertEquals(rest.get(i).getHeight(), Nodes.getSceneBounds(rows.get(i)).getHeight(), message + ", height of row " + i);
                        assertEquals(rest.get(i).getMinY() + frame.getTranslateY(), Nodes.getSceneBounds(rows.get(i)).getMinY(), 0.01, message + ", row " + i);
                    }
                    if (keyboard == KEYBOARD) {
                        assertEquals(pan, frame.getTranslateY(), 0.01, message);
                    }
                }

                MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertEquals(0, frame.getTranslateY(), platform + " back down");
                assertEquals(rest, rows.stream().map(Nodes::getSceneBounds).toList(), platform + " as before the keyboard");
            });
        }
    }

    // The tab sidebar and a list beside its detail keep their rows where they are under the keyboard, as the iPad's
    // primary column keeps its rows (iOS 27, iPad Pro 11" simulator, Settings, its scroll indicator ending at the
    // keyboard; its end above the keyboard not seen, a drag dismissed it; Android not measured). The detail keeps a field
    // that shows above the keyboard where it is, through the keyboard's hide after a tap beside the field, cycle after
    // cycle.
    @FxTest
    public void listBesideTheDetailKeepsItsRowsUnderTheKeyboard() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var items = new VBox();
                for (int i = 0; i < 40; i++) {
                    var item = new Region();
                    item.setPrefHeight(44);
                    items.getChildren().add(item);
                }
                var list = Page.createScrollPane(items);
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    fields.getChildren().add(new TextField("Field " + i));
                }
                var form = Page.createScrollPane(fields);
                var detail = new Page("Detail", form);
                var split = new ListDetailPage(new Page("List", list), new Page("", new StackPane()));
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, split);
                shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
                shell.setSidebarExpanded(true);
                var scene = new Scene(new MobileRoot(shell), IPAD_WIDTH, IPAD_HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                shell.setSafeArea(new Insets(24, 0, 20, 0));
                MobileRoot.of(shell).resize(IPAD_WIDTH, IPAD_HEIGHT);
                layOut(shell);
                split.showDetail(detail);
                layOut(shell);
                list.setVvalue(0.5);
                form.setVvalue(0.3);
                layOut(shell);
                var tab = shell.lookup(".rail #tab-second");
                var tabAt = platform.isIos() ? Nodes.getSceneBounds(tab) : null;
                double listAt = offset(list);
                var field = fields.getChildren().get(6);
                double fieldAt = Nodes.getSceneBounds(field).getMinY();
                assertTrue(offset(form) > 0 && Nodes.getSceneBounds(field).getMaxY() < IPAD_HEIGHT - KEYBOARD - 2 * Shell.KEYBOARD_GAP,
                        platform + " a field that shows above the keyboard at " + Nodes.getSceneBounds(field));

                for (int cycle = 0; cycle < 3; cycle++) {
                    String message = platform + " in cycle " + cycle;
                    field.requestFocus();
                    assertSame(field, scene.getFocusOwner(), message);
                    MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    if (platform.isIos()) {
                        assertEquals(tabAt, Nodes.getSceneBounds(tab), message + ", the sidebar's row in place");
                    }
                    assertEquals(listAt, offset(list), 0.5, message + ", the list's rows in place");
                    assertEquals(fieldAt, Nodes.getSceneBounds(field).getMinY(), 0.5, message + ", the field in place");

                    shell.requestFocus();
                    MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    assertEquals(listAt, offset(list), 0.5, message + ", the list's rows in place after the keyboard");
                    assertEquals(fieldAt, Nodes.getSceneBounds(field).getMinY(), 0.5, message + ", the field in place after the keyboard");
                }

                field.requestFocus();
                MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                list.setVvalue(1);
                layOut(shell);
                assertTrue(Nodes.getSceneBounds(items.getChildren().getLast()).getMaxY() <= IPAD_HEIGHT - KEYBOARD,
                        platform + " the list's end above the keyboard at " + Nodes.getSceneBounds(items.getChildren().getLast()));
            });
        }
    }

    // A scroller anywhere in the page keeps the padding, also for a field outside it: a search field over a table
    // ends its rows above the keyboard on both platforms
    @FxTest
    public void fieldAboveAListKeepsThePadding() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var search = new TextField("Search");
                var list = new ListView<String>();
                for (int i = 1; i <= 100; i++) {
                    list.getItems().add("Row " + i);
                }
                VBox.setVgrow(list, Priority.ALWAYS);
                var content = new VBox(search, list);
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, new Page("First", content));
                var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, HEIGHT);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).resize(PHONE_WIDTH, HEIGHT);
                layOut(shell);
                var before = Nodes.getSceneBounds(list);
                assertTrue(before.getMaxY() > HEIGHT - KEYBOARD, platform + " where the keyboard will be: " + before);
                search.requestFocus();
                assertSame(search, scene.getFocusOwner(), platform.name());

                MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertTrue(((Region) shell.lookup(".pages")).getPadding().getBottom() > 0, platform + " pages padded");
                assertTrue(Nodes.getSceneBounds(list).getMaxY() <= HEIGHT - KEYBOARD + 0.5, platform + " list ends above the keyboard at " + Nodes.getSceneBounds(list));
                assertEquals(0, shell.lookup(".frame").getTranslateY(), platform + " no pan");

                MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                layOut(shell);
                assertEquals(before, Nodes.getSceneBounds(list), platform + " as before the keyboard");
            });
        }
    }

    // the page's area under a docked sheet keeps out of the home indicator only below the keyboard's lift, so its
    // scroller ends at the keyboard as on a page under the system bars
    @FxTest
    public void dockedSheetsPageEndsAtTheKeyboard() {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField("Search");
            var scroll = new ScrollPane(field);
            var page = new Page("First", scroll);
            var sheet = new BottomSheet("Places").setDetents(BottomSheet.Detent.height(200));
            page.setBottomSheet(sheet);
            var shell = new Shell(page);
            var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, 852);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
            layOut(shell);
            layOut(shell);
            var dock = ModalSheet.of(sheet);
            assertEquals(818, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "above the home indicator");
            assertEquals(852, Nodes.getSceneBounds(dock).getMaxY(), 0.5, "docked on the screen's bottom");
            field.requestFocus();
            assertSame(field, scene.getFocusOwner());

            MobileRoot.of(shell).setKeyboardOverlap(336, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(852 - 336, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "at the keyboard");
            assertEquals(852 - 336, Nodes.getSceneBounds(dock).getMaxY(), 0.5, "docked on the keyboard");

            MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(818, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "above the home indicator again");
            assertEquals(852, Nodes.getSceneBounds(dock).getMaxY(), 0.5, "on the screen's bottom again");
        });
    }

    // the keyboard covers the home indicator a page without the tab bar scrolls on under, so as UIScrollView's its
    // last row and its floating toolbar end at the keyboard
    @FxTest
    public void pageThatScrollsUnderTheHomeIndicatorEndsAtTheKeyboard() {
        FxTestToolkit.runAndWait(() -> {
            var fields = new VBox(8);
            for (int i = 0; i < 30; i++) {
                fields.getChildren().add(new TextField("Field " + i));
            }
            var scroll = Page.createScrollPane(fields);
            var page = new Page("First", scroll);
            var toolbar = new FloatingToolbar(new IconButton(Icons.EDIT, () -> {
            }));
            page.setFloatingToolbar(toolbar);
            var shell = new Shell(page);
            var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, 852);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
            layOut(shell);
            layOut(shell);
            var last = fields.getChildren().getLast();
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(852, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "on under the home indicator");
            assertEquals(818, Nodes.getSceneBounds(last).getMaxY(), 0.5, "the last row above it");
            last.requestFocus();
            assertSame(last, scene.getFocusOwner());

            MobileRoot.of(shell).setKeyboardOverlap(336, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(852 - 336, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, "at the keyboard");
            assertEquals(852 - 336, Nodes.getSceneBounds(last).getMaxY(), 0.5, "the last row on the keyboard");
            assertEquals(852 - 336 - Chrome.SCREEN_OFFSET, Nodes.getSceneBounds(toolbar).getMaxY(), 0.5, "the toolbar above it");

            MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            scroll.setVvalue(1);
            layOut(shell);
            assertEquals(818, Nodes.getSceneBounds(last).getMaxY(), 0.5, "above the home indicator again");
        });
    }

    @FxTest
    public void pageUnderTheSystemBarsLiftsItsToolbarOnTheKeyboard() {
        FxTestToolkit.runAndWait(() -> {
            var fields = new VBox(8);
            for (int i = 0; i < 30; i++) {
                fields.getChildren().add(new TextField("Field " + i));
            }
            var page = new Page("First", Page.createScrollPane(fields));
            page.setExtendsUnderSystemBars(true);
            var toolbar = new FloatingToolbar(new IconButton(Icons.EDIT, () -> {
            }));
            page.setFloatingToolbar(toolbar);
            var shell = new Shell(page);
            var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, 852);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
            layOut(shell);
            layOut(shell);
            var last = fields.getChildren().getLast();
            last.requestFocus();
            assertSame(last, scene.getFocusOwner());

            MobileRoot.of(shell).setKeyboardOverlap(336, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(852 - 336 - Chrome.SCREEN_OFFSET, Nodes.getSceneBounds(toolbar).getMaxY(), 0.5, "the toolbar above the keyboard");
        });
    }

    @FxTest
    public void fabDrawnOverAPageUnderTheSystemBarsSitsAboveTheKeyboard() {
        FxTestToolkit.runAndWait(() -> {
            var fields = new VBox(8);
            for (int i = 0; i < 30; i++) {
                fields.getChildren().add(new TextField("Field " + i));
            }
            var page = new Page("First", Page.createScrollPane(fields));
            page.setExtendsUnderSystemBars(true);
            page.setFabVisibleWithoutChrome(true);
            var fab = new FloatingActionButton(Icons.ADD, () -> {
            });
            page.setFab(fab);
            var shell = new Shell(page);
            var scene = new Scene(new MobileRoot(shell), PHONE_WIDTH, 852);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
            page.setChromeVisible(false);
            layOut(shell);
            layOut(shell);
            assertTrue(fab.isVisible(), "the FAB is drawn");
            assertEquals(852 - 34 - Chrome.FAB_MARGIN, Nodes.getSceneBounds(fab).getMaxY(), 0.5, "above the home indicator");
            var last = fields.getChildren().getLast();
            last.requestFocus();
            assertSame(last, scene.getFocusOwner());

            MobileRoot.of(shell).setKeyboardOverlap(336, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(852 - 336 - Chrome.FAB_MARGIN, Nodes.getSceneBounds(fab).getMaxY(), 0.5, "above the keyboard");

            MobileRoot.of(shell).setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
            layOut(shell);
            assertEquals(852 - 34 - Chrome.FAB_MARGIN, Nodes.getSceneBounds(fab).getMaxY(), 0.5, "above the home indicator again");
        });
    }

    // the keyboard's height is its overlap of the scene, which a shell above the scene's bottom edge sees less of
    @FxTest
    public void shellAboveTheSceneBottomLiftsByLess() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double below : new double[]{0, 34}) {
                FxTestToolkit.runAndWait(() -> {
                    var shell = new Shell();
                    var content = new StackPane();
                    shell.addTab("First", Icons.CHECK, new Page("First", content));
                    // a second tab, whose bar shows
                    shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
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
                    assertEquals(HEIGHT - below, Nodes.getSceneBounds(shell).getMaxY(), message);
                    assertTrue(Nodes.getSceneBounds(content).getMaxY() < HEIGHT - below, message + " above the tab bar");

                    MobileRoot.of(shell).setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    assertEquals(KEYBOARD - below, shell.getKeyboardOverlap(), message);
                    assertEquals(HEIGHT - KEYBOARD, Nodes.getSceneBounds(content).getMaxY(), 0.5, message + " pages end at the keyboard");
                    assertEquals(HEIGHT - KEYBOARD, Nodes.getSceneBounds(side.getBody()).getMaxY(), 0.5, message + " body ends at the keyboard");

                    // one that ends inside what lies below the shell
                    MobileRoot.of(shell).setKeyboardOverlap(below / 2, Duration.ZERO, Motion.STANDARD);
                    layOut(shell);
                    assertEquals(0, shell.getKeyboardOverlap(), message);
                    assertTrue(Nodes.getSceneBounds(content).getMaxY() < HEIGHT - below, message + " no lift");
                });
            }
        }
    }

    // Each pulse of the keyboard's animation lifts the pages and the frame where the reset to no padding before each
    // pulse did (keyboard-pulses.txt, recorded on c0cac00, Android's again with the 64 dp short navigation bar), with one
    // layout of the shell instead of two. A page that cannot shrink by the padding still takes the reset.
    @FxTest
    public void keyboardPulsesLayTheShellOutOnce() throws Exception {
        var lifts = new StringBuilder();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String page : new String[]{"scroll", "list", "rows", "tall", "below"}) {
                FxTestToolkit.runAndWait(() -> {
                    var layouts = new AtomicInteger();
                    var field = new TextField("Focused");
                    var content = pulsePage(page, field);
                    var shell = new Shell() {
                        @Override
                        protected void layoutChildren() {
                            layouts.incrementAndGet();
                            super.layoutChildren();
                        }
                    };
                    shell.addTab("First", Icons.CHECK, new Page("First", content));
                    // a second tab, whose bar shows
                    shell.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
                    var root = new StackPane(new MobileRoot(shell));
                    root.setPadding(new Insets(0, 0, page.equals("below") ? 34 : 0, 0));
                    var scene = new Scene(root, PHONE_WIDTH, HEIGHT);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    scene.getPreferences().setReducedMotion(true);
                    // the layouts of the keyboard's frame, which end with the root's pre-layout
                    var frameLayouts = new AtomicInteger();
                    scene.addPreLayoutPulseListener(() -> frameLayouts.set(layouts.get()));
                    root.resize(PHONE_WIDTH, HEIGHT);
                    root.applyCss();
                    root.layout();
                    field.requestFocus();
                    layOut(shell);
                    var pages = (Region) shell.lookup(".pages");
                    var frame = shell.lookup(".frame");
                    for (double keyboard : PULSES) {
                        layouts.set(0);
                        MobileRoot.of(shell).setKeyboardOverlap(keyboard, Duration.ZERO, Motion.STANDARD);
                        layOut(shell);
                        String pulse = platform + " " + page + " " + keyboard;
                        assertTrue(frameLayouts.get() <= (page.equals("tall") ? 2 : 1), pulse + ": " + frameLayouts.get() + " layouts of the shell");
                        lifts.append(pulse).append(" padding ").append(pages.getPadding().getBottom())
                                .append(" pan ").append(frame.getTranslateY())
                                .append(" field ").append(Nodes.getSceneBounds(field).getMaxY()).append('\n');
                    }
                });
            }
        }
        try (var in = ShellKeyboardTest.class.getResourceAsStream("keyboard-pulses.txt")) {
            assertEquals(new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n"), lifts.toString());
        }
    }

    // Return or Done, which the host sends as Enter after it put the keyboard down
    @FxTest
    public void enterKeepsTheFocus() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, PHONE_WIDTH);
            var field = new TextField("Field");
            ((StackPane) shell.getCurrentPage().getContent()).getChildren().add(field);
            layOut(shell);
            field.requestFocus();
            Event.fireEvent(field, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
            assertSame(field, shell.getScene().getFocusOwner());
        });
    }

    // a chat's send, which empties the field and swaps its own icon in the tap, before the release reaches the shell
    @FxTest
    public void sendThatSwapsItsIconKeepsTheFocus() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, PHONE_WIDTH);
            var field = new TextField("Hall");
            var send = new IconButton(Icons.SEND, () -> {
            });
            send.setOnAction(event -> {
                field.clear();
                send.setIcon(Icons.ADD);
            });
            ((StackPane) shell.getCurrentPage().getContent()).getChildren().add(new HBox(field, send));
            layOut(shell);
            field.requestFocus();
            FakeTouch.tap(send);
            assertEquals("", field.getText(), "sent");
            assertSame(field, shell.getScene().getFocusOwner());
        });
    }

    // a focused field that the keyboard covers, on a page of each kind
    private static Region pulsePage(String page, TextField field) {
        field.setPrefHeight(PULSE_FIELD);
        return switch (page) {
            case "scroll", "below" -> {
                var fields = new VBox(8);
                for (int i = 0; i < 20; i++) {
                    var other = new TextField("Field " + i);
                    other.setPrefHeight(PULSE_FIELD);
                    fields.getChildren().add(i == 9 ? field : other);
                }
                var scroll = new ScrollPane(fields);
                scroll.setFitToWidth(true);
                yield scroll;
            }
            case "list", "tall" -> {
                var list = new ListView<String>();
                for (int i = 1; i <= 100; i++) {
                    list.getItems().add("Row " + i);
                }
                VBox.setVgrow(list, Priority.ALWAYS);
                var space = new Region();
                space.setMinHeight(page.equals("tall") ? 500 : 0);
                yield new VBox(field, space, list);
            }
            case "rows" -> {
                var rows = new VBox(8);
                for (int i = 0; i < 6; i++) {
                    var row = new Region();
                    row.setPrefHeight(60);
                    rows.getChildren().add(row);
                }
                rows.getChildren().add(field);
                yield rows;
            }
            default -> throw new IllegalArgumentException(page);
        };
    }

    // [px] the keyboard on each pulse of 15 up and 15 down, as the root's timeline sets it
    private static double[] keyboardPulses() {
        int frames = 15;
        var pulses = new double[2 * frames];
        for (int i = 1; i <= frames; i++) {
            pulses[i - 1] = Motion.STANDARD.interpolate(0, KEYBOARD, i / (double) frames);
            pulses[frames + i - 1] = Motion.STANDARD.interpolate(KEYBOARD, 0, i / (double) frames);
        }
        return pulses;
    }

    // under reduced motion, so the keyboard jumps
    private static Shell shell(MobileOs platform, double width) {
        var shell = new Shell();
        var content = new StackPane();
        shell.addTab("First", Icons.CHECK, new Page("First", content));
        var scene = new Scene(new MobileRoot(shell), width, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, HEIGHT);
        MobileRoot.of(shell).layout();
        return shell;
    }

    private static void layOut(Shell shell) {
        FxTestToolkit.runLayoutPulse(shell.getScene());
    }

    // [px] how far the content is scrolled
    private static double offset(ScrollPane scroll) {
        return scroll.getVvalue() * (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    private static final double PHONE_WIDTH = 393;
    private static final double TABLET_WIDTH = 840;
    private static final double HEIGHT = 700;
    // [pt] the iPad Pro 11" in landscape
    private static final double IPAD_WIDTH = 1194;
    private static final double IPAD_HEIGHT = 834;
    private static final double KEYBOARD = 300;
    private static final double[] PULSES = keyboardPulses();
    // [px] a field of the pulse pages, as tall as the iOS theme's System font makes it on Windows, where
    // keyboard-pulses.txt was recorded, and not 2 px shorter as Linux's font does
    private static final double PULSE_FIELD = 46;
}
