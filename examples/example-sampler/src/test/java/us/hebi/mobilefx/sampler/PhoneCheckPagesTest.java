package us.hebi.mobilefx.sampler;

import javafx.animation.Interpolator;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.IndexRange;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.testing.Find;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pages for things that only show on a phone. They are tested with the theme and the screen of each phone, below the
 * bar of the phone sampler.
 * <ul>
 * <li>The Shell page pushes a page to swipe back from on iOS, and opens an action sheet over the page.
 * <li>The menus at the bottom are in the lower half of the screen, so they open upward.
 * <li>The stacked overlays open from rows that fit without scrolling, each on the expected layer of the root. Back
 * closes the topmost overlay first, and then the demo.
 * <li>The Text page has rows in three sizes and weights.
 * </ul>
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PhoneCheckPagesTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> {
            // end states, a push and a sheet are there at once
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemSafeArea(null);
            // back to the middle of the screen, where the snapshots after this class open their popups
            if (stage != null) {
                stage.centerOnScreen();
            }
        });
        FxTestToolkit.resetTheme();
    }

    @AfterEach
    public void hidePopups() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @FxTest
    public void shellPushesAPageToGoBackFrom() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Shell navigation");
            FxTestToolkit.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                var first = shell.getCurrentPage();
                assertEquals(phone.height, Nodes.getSceneBounds(shell).getMaxY(),
                        phone + " with the row the shell still reaches the screen's bottom");
                // only on Android, since the stylesheet puts the UITabBar capsule over the home indicator
                for (Node tab : phone.platform.isAndroid() ? shell.lookupAll(".tab-bar .tab") : Set.<Node>of()) {
                    assertTrue(Nodes.getSceneBounds(tab).getMaxY() <= phone.height - phone.safeArea.getBottom(),
                            phone + " its tabs above the system's bar");
                }
                tap(SamplerTests.row(content, "Push a page"));
                FxTestToolkit.waitForIdle();
                var pushed = shell.getCurrentPage();
                assertNotSame(first, pushed, phone.name());
                assertTrue(pushed.getTopAppBar().lookupAll(".label").stream()
                        .anyMatch(label -> "Pushed".equals(((Label) label).getText())), phone + " title");
                assertNotNull(pushed.getTopAppBar().lookup(".back-button"), phone + " back button");
                assertEquals(4, pushed.getContent().lookupAll(".list-item").size(), phone + " rows");
                assertTrue(shell.back(), phone.name());
                assertSame(first, shell.getCurrentPage(), phone.name());
            });
        }
    }

    // the action of the FAB in the top bar shows something on iOS (iPhone)
    @FxTest
    public void shellsFabActionShowsASnackbar() throws Exception {
        var content = showInThePhoneSampler(Phone.IPHONE_14_PRO, "Shell navigation");
        var root = FxTestToolkit.runAndWait(() -> content.getScene().getRoot());
        FxTestToolkit.runAndWait(() -> {
            var shell = (Shell) content.lookup(".shell");
            var add = (IconButton) shell.getCurrentPage().getTopAppBar().lookup(".fab-action");
            assertNull(root.lookup(".snackbar"));
            add.fire();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertNotNull(root.lookup(".snackbar")));
    }

    // The button in the bar opens a popover below it on iOS, and a bottom sheet on Android. Without a source, both open
    // the sheet over the page.
    @FxTest
    public void shellOpensAnActionSheetOverThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Shell navigation");
            FxTestToolkit.runAndWait(() -> actions(content).fire());
            FxTestToolkit.waitForEvents();
            if (phone.platform.isIos()) {
                FxTestToolkit.runAndWait(() -> {
                    var shell = (Shell) content.lookup(".shell");
                    FxTestToolkit.waitForIdle();
                    assertFalse(shell.isSheetShowing(), phone.name());
                    var root = MobileRoot.of(shell);
                    var sheet = (Region) root.lookup(".scene-popover .action-sheet");
                    assertNotNull(sheet, phone + " in a popover");
                    assertEquals(2, sheet.lookupAll(".action").size(), phone.name());
                    var button = actions(content);
                    var shown = Nodes.getSceneBounds(sheet);
                    assertTrue(shown.getMinY() > Nodes.getSceneBounds(button).getMaxY(), phone + " below the button " + shown);
                    assertTrue(root.back(), phone.name());
                    assertNull(root.lookup(".scene-popover .action-sheet"), phone.name());
                });
            } else {
                assertSheetOverThePage(phone, content);
            }
            FxTestToolkit.runAndWait(() -> tap(SamplerTests.row(content, "Action sheet without a source")));
            FxTestToolkit.waitForEvents();
            assertSheetOverThePage(phone, content);
        }
    }

    private static void assertSheetOverThePage(Phone phone, Node content) {
        FxTestToolkit.runAndWait(() -> {
            var shell = (Shell) content.lookup(".shell");
            FxTestToolkit.waitForIdle();
            assertTrue(shell.isSheetShowing(), phone.name());
            var sheet = (Region) MobileRoot.of(shell).lookup(".overlay .action-sheet");
            assertNotNull(sheet, phone + " over the page");
            assertEquals(2, sheet.lookupAll(".action").size(), phone.name());
            var body = sheet.lookup(".body");
            var shown = Nodes.getSceneBounds(body);
            assertTrue(shown.getMinY() >= phone.safeArea.getTop() && shown.getMaxY() <= phone.height - phone.safeArea.getBottom(),
                    phone + " whole below the status bar " + shown);
            assertNotNull(SamplerTests.row(content, "Push a page").getScene(), phone + " the page stays under it");
            assertTrue(shell.back(), phone.name());
            assertFalse(shell.isSheetShowing(), phone.name());
        });
    }

    @FxTest
    public void menusSitInTheLowerHalfAndOpenUpward() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Menus at the bottom");
            var controls = FxTestToolkit.runAndWait(() -> List.of((Control) content.lookup(".menu-button"),
                    (Control) content.lookup(".choice-box"), (Control) content.lookup(".combo-box")));
            FxTestToolkit.runAndWait(() -> {
                var scroll = (ScrollPane) content.getScene().lookup(".scroll-pane");
                assertTrue(content.getHeight() <= scroll.getViewportBounds().getHeight(), phone + " without scrolling");
                for (Control control : controls) {
                    double middle = Nodes.getSceneBounds(control).getCenterY();
                    assertTrue(middle > phone.height / 2, phone + " in the lower half " + control);
                    if (phone == Phone.IPHONE_14_PRO) {
                        // one row: the 640 pt of the page less its padding of 16 and half a control
                        assertEquals(phone.pageTop + 640 - 16 - 23, middle, 1, control.toString());
                    }
                }
            });
            for (Control control : controls) {
                FxTestToolkit.runAndWait(() -> open(control));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var what = phone + " " + control.getClass().getSimpleName();
                    var box = control.localToScreen(control.getLayoutBounds());
                    var menu = menuOnScreen(control);
                    assertTrue(menu.getHeight() > box.getHeight(), what + " open " + menu);
                    assertTrue(menu.getMinY() < box.getMinY() && menu.getMaxY() <= box.getMaxY() + 1, what + " upward " + menu + " from " + box);
                    assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow),
                            what + ": in the scene under the sampler's root");
                    close(control);
                });
                hidePopups();
                FxTestToolkit.waitForEvents();
            }
        }
    }

    // The text rows start at x = 16 on the screen, and Android uses the weights of the bundled Roboto. A row of size 34
    // is wider than the S20, but the page does not scroll sideways.
    @FxTest
    public void textPageHasRowsInThreeSizesAndWeights() throws Exception {
        double[] sizes = {13, 13, 13, 17, 17, 17, 34, 34, 34, 34, 34, 34};
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Text rendering");
            FxTestToolkit.runAndWait(() -> {
                var rows = content.getChildrenUnmodifiable().stream().filter(Text.class::isInstance).map(Text.class::cast).toList();
                assertEquals(sizes.length, rows.size(), phone + " rows");
                double y = phone.pageTop + 16;
                for (int i = 0; i < rows.size(); i++) {
                    double pitch = 2 * sizes[i] + 8;
                    var origin = rows.get(i).localToScene(0, 0);
                    assertEquals(16, origin.getX(), 1e-9, phone + " row " + i);
                    assertEquals(y + pitch / 2, origin.getY(), 1e-9, phone + " row " + i);
                    assertEquals(sizes[i], rows.get(i).getFont().getSize(), phone + " row " + i);
                    y += pitch;
                }
                var names = rows.subList(0, 3).stream().map(row -> row.getFont().getName()).toList();
                if (phone.platform.isAndroid()) {
                    assertEquals(List.of("Roboto", "Roboto Medium", "Roboto Bold"), names, phone + " weights");
                    assertTrue(Nodes.getSceneBounds(rows.get(8)).getMaxX() > phone.width, phone + " past the edge " + Nodes.getSceneBounds(rows.get(8)));
                } else {
                    // 400, 600 and 800 as the desktop resolves them, which has only regular and bold
                    String family = rows.get(0).getFont().getFamily();
                    var weights = List.of(FontWeight.NORMAL, FontWeight.SEMI_BOLD, FontWeight.EXTRA_BOLD).stream()
                            .map(weight -> Font.font(family, weight, sizes[0]).getName()).toList();
                    assertEquals(weights, names, phone + " weights");
                    assertNotEquals(names.get(0), names.get(2), phone + " bold");
                }
                var scroll = (ScrollPane) content.getScene().lookup(".scroll-pane");
                assertEquals(scroll.getViewportBounds().getWidth(), content.getLayoutBounds().getWidth(), phone + " no sideways scroll");
            });
        }
    }

    // at 560 px the list ended below the screen of the S20, with 73 dp of it and of its indicator out of reach
    @FxTest
    public void longListFillsThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var list = showInThePhoneSampler(phone, "Long list");
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var scroll = (ScrollPane) list.getScene().lookup(".scroll-pane");
                var frame = Nodes.getSceneBounds(scroll);
                assertEquals(phone.pageTop, frame.getMinY(), phone + " the page's area");
                assertEquals(phone.height - phone.safeArea.getBottom(), frame.getMaxY(), phone + " the page's area");
                assertEquals(frame.getMinY(), Nodes.getSceneBounds(list).getMinY(), phone + " from the top of the page");
                assertEquals(frame.getMaxY(), Nodes.getSceneBounds(list).getMaxY(), phone + " to its end");
                assertEquals(scroll.getViewportBounds().getHeight(), scroll.getContent().getLayoutBounds().getHeight(),
                        phone + " the page has nothing to scroll");
            });
        }
    }

    // the one place to see the horizontal bar of a ScrollPane on a phone
    @FxTest
    public void scrollPanesHaveAStripToScrollSideways() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Scroll panes");
            FxTestToolkit.runAndWait(() -> {
                var strip = content.lookupAll(".scroll-pane").stream().map(ScrollPane.class::cast)
                        .filter(scroll -> scroll.getContent() instanceof HBox).findFirst().orElseThrow();
                var viewport = strip.getViewportBounds();
                var columns = strip.getContent().getLayoutBounds();
                assertTrue(Nodes.getSceneBounds(strip).getMinX() >= 0 && Nodes.getSceneBounds(strip).getMaxX() <= phone.width, phone + " on the screen " + Nodes.getSceneBounds(strip));
                assertTrue(columns.getWidth() > 2 * viewport.getWidth(), phone + " wider than the phone " + columns);
                assertTrue(columns.getHeight() <= viewport.getHeight(), phone + " only sideways " + columns + " in " + viewport);
            });
        }
    }

    // with both bars allowed, the skin treated the strip as a pane that scrolls up and down, and a finger could not
    // move it
    @FxTest
    public void scrollPanesStripFollowsASidewaysFinger() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Scroll panes");
            FxTestToolkit.runAndWait(() -> {
                var scene = content.getScene();
                var page = (ScrollPane) scene.lookup(".scroll-pane");
                var strip = strip(content);
                double pageAt = page.getVvalue();
                // between two buttons, with iOS's motion a button keeps a finger that rested on it
                var second = Nodes.getSceneBounds(((HBox) strip.getContent()).getChildren().get(1));
                double x = second.getMinX() - 4;
                double y = second.getCenterY();
                FakeTouch.press(scene, x, y);
                for (int i = 1; i <= 8; i++) {
                    FakeTouch.moveTo(scene, x - 10 * i, y);
                }
                assertTrue(strip.getHvalue() > 0, phone + " the strip goes with the finger");
                assertEquals(pageAt, page.getVvalue(), phone + " the page stays");
                FakeTouch.release(scene, x - 80, y);

                double stripAt = strip.getHvalue();
                FakeTouch.press(scene, x, y);
                for (int i = 1; i <= 6; i++) {
                    FakeTouch.moveTo(scene, x, y - 10 * i);
                }
                assertEquals(stripAt, strip.getHvalue(), phone + " up and down is the page's");
                FakeTouch.release(scene, x, y - 60);
            });
        }
    }

    // With a list of 200 px and lines of 160 px, the strip was below the end of the page on the S20. A finger on the
    // list or the lines does not scroll the page.
    @FxTest
    public void scrollPanesFitThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Scroll panes");
            FxTestToolkit.runAndWait(() -> {
                var page = (ScrollPane) content.getScene().lookup(".scroll-pane");
                assertTrue(Nodes.getSceneBounds(strip(content)).getMaxY() <= Nodes.getSceneBounds(page).getMaxY(),
                        phone + " the strip above the page's end " + Nodes.getSceneBounds(strip(content)));
            });
        }
    }

    @FxTest
    public void stackedOverlaysRowsFitWithoutScrolling() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            FxTestToolkit.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                assertEquals(Shell.WidthClass.COMPACT, shell.widthClassProperty().get(), phone.name());
                assertFalse(shell.getCurrentPage().getContent() instanceof ScrollPane, phone + " nothing to scroll");
                var top = shell.getCurrentPage().getTopAppBar();
                double from = Nodes.getSceneBounds(top).getMaxY();
                double to = Nodes.getSceneBounds(shell.lookup(".tab-bar")).getMinY();
                for (String title : STACKED_ROWS) {
                    var row = Nodes.getSceneBounds(SamplerTests.row(content, title));
                    assertTrue(row.getMinY() >= from && row.getMaxY() <= to,
                            phone + " " + title + " whole between the bars " + row + " in " + from + " to " + to);
                    from = row.getMaxY();
                }
            });
        }
    }

    @FxTest
    public void stackedOverlaysRowsOpenOnTheirLayers() throws Exception {
        for (Phone phone : Phone.values()) {
            var closed = showInThePhoneSampler(phone, "Stacked overlays");
            // within one runnable, the snackbar leaves by itself after its time
            FxTestToolkit.runAndWait(() -> {
                var root = MobileRoot.of(closed);
                tap(SamplerTests.row(closed, "Snackbar"));
                var snackbar = root.lookup(".snackbar");
                assertEquals(SNACKBARS, layer(root, snackbar), phone.name());
                assertTrue(back(closed), phone.name());
                assertSame(snackbar, root.lookup(".snackbar"), phone + " back leaves a snackbar alone");
                assertFalse(root.isFullScreenShowing(), phone + " and closes the demo");
                tap(snackbar.lookup(".action"));
                assertNull(root.lookup(".snackbar"), phone + " gone with its action");
            });
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = MobileRoot.of(content);
            String[][] rows = {{"Sheet with field", ".overlay .bottom-sheet"}, {"Dialog with field", ".scene-dialog"},
                    // UIKit's adaptation of a popover on a phone
                    {"Popover", ".overlay .popover-sheet"}, {"Side sheet", ".side-sheet"}};
            for (String[] row : rows) {
                String at = phone + " " + row[0];
                FxTestToolkit.runAndWait(() -> tap(SamplerTests.row(content, row[0])));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var shell = (Shell) content.lookup(".shell");
                    FxTestToolkit.waitForIdle();
                    var overlay = root.lookup(row[1]);
                    assertNotNull(overlay, at);
                    assertEquals(row[0].startsWith("Dialog") ? DIALOGS : SHEETS, layer(root, overlay), at);
                    assertNull(shell.lookup(row[1]), at + " not in the shell");
                    if (!row[0].equals("Popover")) {
                        assertEquals("Name", ((TextField) overlay.lookup(".text-field")).getPromptText(), at);
                    }
                    assertTrue(back(content), at);
                    FxTestToolkit.waitForIdle();
                    assertNull(root.lookup(row[1]), at + " closed by back");
                    assertFalse(overlayOpen(root), at + " nothing else was open");
                });
            }
            FxTestToolkit.runAndWait(() -> {
                assertTrue(back(content), phone.name());
                assertFalse(root.isFullScreenShowing(), phone + " then back closes the demo");
            });
        }
    }

    @FxTest
    public void stackedOverlaysSheetIsBelowItsSnackbarAndItsAlert() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = MobileRoot.of(content);
            FxTestToolkit.runAndWait(() -> tap(SamplerTests.row(content, "Sheet with field")));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                FxTestToolkit.waitForIdle();
                var sheet = root.lookup(".overlay .bottom-sheet");
                button(sheet, "Snackbar").fire();
                var snackbar = root.lookup(".snackbar");
                assertTrue(layer(root, snackbar) > layer(root, sheet), phone + " the snackbar above the sheet");
                assertTrue(shell.isSheetShowing(), phone + " the sheet stays under its snackbar");
                tap(snackbar.lookup(".action"));

                button(sheet, "Alert").fire();
                var dialog = root.lookup(".scene-dialog");
                assertEquals(DIALOGS, layer(root, dialog), phone.name());
                assertTrue(layer(root, dialog) > layer(root, sheet), phone + " the alert above the sheet");
                assertTrue(shell.isSheetShowing(), phone + " the sheet stays under its alert");

                assertTrue(back(content), phone.name());
                assertNull(root.lookup(".scene-dialog"), phone + " back closes the alert first");
                assertTrue(shell.isSheetShowing(), phone + " and leaves the sheet");
                assertTrue(back(content), phone.name());
                FxTestToolkit.waitForIdle();
                assertFalse(shell.isSheetShowing(), phone + " then the sheet");
                assertFalse(overlayOpen(root), phone.name());
            });
        }
    }

    @FxTest
    public void stackedOverlaysPopoverIsBelowItsAlert() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = MobileRoot.of(content);
            FxTestToolkit.runAndWait(() -> tap(SamplerTests.row(content, "Popover")));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                FxTestToolkit.waitForIdle();
                var popover = root.lookup(".overlay .popover-sheet");
                button(popover, "Alert").fire();
                assertTrue(layer(root, root.lookup(".scene-dialog")) > layer(root, popover), phone + " the alert above the popover");
                assertTrue(back(content), phone.name());
                assertNull(root.lookup(".scene-dialog"), phone + " back closes the alert first");
                assertNotNull(root.lookup(".overlay .popover-sheet"), phone + " and leaves the popover");
                assertTrue(back(content), phone.name());
                FxTestToolkit.waitForIdle();
                assertNull(root.lookup(".overlay .popover-sheet"), phone + " then the popover");
                assertFalse(overlayOpen(root), phone.name());
            });
        }
    }

    // The shell on the iPhone and the S20 in landscape. The iPhone had no tab bar and cut off the rows. The tab bar has
    // to stay on the screen like UITabBarController and NavigationSuiteScaffold at a compact height, and the rows have
    // to scroll.
    @FxTest
    public void shellKeepsItsBarAndScrollsInLandscape() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform.isIos();
            double width = ios ? 852 : 800;
            double height = ios ? 393 : 360;
            var safeArea = ios ? new Insets(0, 59, 21, 59) : new Insets(24, 48, 0, 24);
            var content = showInThePhoneSampler(platform, width, height, safeArea, safeArea.getTop() + (ios ? 60 : 74), "Shell navigation");
            FxTestToolkit.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                var bar = shell.lookup(".tab-bar");
                assertTrue(bar.isVisible(), platform + " bar shows");
                var barBounds = Nodes.getSceneBounds(bar);
                assertTrue(barBounds.getMinY() < height && barBounds.getMaxY() <= height, platform + " bar on the screen " + barBounds);
                assertEquals(height, Nodes.getSceneBounds(shell).getMaxY(), platform + " shell to the screen's bottom");
                var rows = (ScrollPane) shell.getCurrentPage().getContent();
                assertTrue(rows.getContent().getLayoutBounds().getHeight() > rows.getViewportBounds().getHeight(),
                        platform + " more rows than fit, which scroll");
                assertTrue(Nodes.getSceneBounds(rows).getMaxY() <= barBounds.getMinY(), platform + " rows end above the bar");
            });
        }
    }

    // The S20 in landscape has the navigation bar on the right and the cutout on the left, with insets read off a
    // screenshot of the sampler. The rows are taller than the area below the bar, but the snackbar still shows above
    // the end of the screen.
    @FxTest
    public void stackedOverlaysSnackbarOnTheScreenInLandscape() throws Exception {
        var safeArea = new Insets(24, 48, 0, 24);
        var content = showInThePhoneSampler(MobileOs.ANDROID, 800, 360, safeArea, 98, "Stacked overlays");
        FxTestToolkit.runAndWait(() -> {
            var shell = (Shell) content.lookup(".shell");
            assertTrue(shell.lookup(".tab-bar").isVisible() && !shell.lookup(".rail").isVisible(), "the bar at a compact height");
            tap(SamplerTests.row(content, "Snackbar"));
            content.getScene().getRoot().applyCss();
            content.getScene().getRoot().layout();
            var bar = Nodes.getSceneBounds(content.getScene().getRoot().lookup(".snackbar .bar"));
            assertTrue(bar.getMinY() >= safeArea.getTop() && bar.getMaxY() <= 360 - safeArea.getBottom(),
                    "the snackbar on the screen " + bar);
        });
    }

    // The bar of the sampler is part of the content of the root like the bars of an app, so the scrim of a calendar or
    // a dialog covers it. While the calendar is open, a press on a switch in the bar only closes the calendar.
    @FxTest
    public void overlaysCoverTheSamplersBar() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Date and time pickers");
            var picker = FxTestToolkit.runAndWait(() -> (DatePicker) content.lookup("#" + Samples.OPEN));
            var chrome = FxTestToolkit.runAndWait(() -> (ToggleButton) content.getScene().lookup("#" + CHROME));
            FxTestToolkit.runAndWait(picker::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var root = MobileRoot.of(picker);
                assertSame(root, MobileRoot.of(chrome), phone + " the bar in the sampler's root");
                assertNotNull(root.lookup(calendarCard(phone) + " .calendar-view"), phone + " calendar in the scene");
                FakeTouch.tap(content.getScene(), Nodes.getSceneBounds(chrome).getCenterX(), Nodes.getSceneBounds(chrome).getCenterY());
                assertFalse(picker.isShowing(), phone + " a press on the bar closes the calendar");
                assertFalse(chrome.isSelected(), phone + " and goes no further");
                FakeTouch.tap(content.getScene(), Nodes.getSceneBounds(chrome).getCenterX(), Nodes.getSceneBounds(chrome).getCenterY());
                assertTrue(chrome.isSelected(), phone + " the next one is the switch's");
            });

            var overlays = showInThePhoneSampler(phone, "Dialogs and snackbars");
            FxTestToolkit.runAndWait(() -> button(overlays, "Open a dialog").fire());
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var root = MobileRoot.of(overlays);
                // not the dialog sample on the page
                var dialog = root.getChildrenUnmodifiable().get(DIALOGS).lookup(".scene-dialog");
                assertNotNull(dialog, phone + " dialog on the sampler's root");
                var bar = Nodes.getSceneBounds(overlays.getScene().lookup("#" + CHROME).getParent());
                assertEquals(phone.safeArea.getTop(), bar.getMinY(), phone + " bar below the status bar");
                assertEquals(phone.pageTop, bar.getMaxY(), phone + " bar above the page");
                assertEquals(Nodes.getSceneBounds(root), Nodes.getSceneBounds(dialog), phone + " dialog with its scrim over the root");
                assertTrue(Nodes.getSceneBounds(dialog).contains(bar), phone + " and so over the bar " + bar);
                var scrim = Nodes.getSceneBounds(dialog.lookup(".scrim"));
                assertEquals(0, scrim.getMinY(), phone + " scrim from the screen's top, over the status bar");
                assertEquals(phone.height, scrim.getMaxY(), phone + " to its end, over the system's bar");
                assertEquals(phone.width, scrim.getWidth(), phone + " scrim's width");
                var card = Nodes.getSceneBounds(dialog.lookup(".dialog-pane"));
                assertEquals(phone.height / 2, card.getCenterY(), 0.5, phone + " card in the middle of the screen");
                assertTrue(back(overlays), phone.name());
            });
        }
    }

    // On the S20, two presses beside the open calendar left it open. Every press beside the card has to close it:
    // above, on either side, below, and on the bar of the sampler. On Android the card belongs to the dialog.
    @FxTest
    public void pressBesideTheCalendarClosesIt() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Date and time pickers");
            var picker = FxTestToolkit.runAndWait(() -> (DatePicker) content.lookup("#" + Samples.OPEN));
            for (int i = 0; i < 7; i++) {
                int point = i;
                FxTestToolkit.runAndWait(picker::show);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var card = Nodes.getSceneBounds(MobileRoot.of(picker).lookup(calendarCard(phone)));
                    // on Android the dialog may also cover the bar of the sampler
                    double top = phone.platform.isIos() ? phone.pageTop : phone.safeArea.getTop();
                    assertTrue(card.getMinY() > top && card.getMaxY() <= phone.height - phone.safeArea.getBottom(),
                            phone + " calendar whole on the page " + card);
                    double[][] beside = {
                            // as on the S20: on the bar of the sampler, and 13 dp above the card near its right edge
                            {300, 100}, {333, card.getMinY() - 13},
                            {card.getCenterX(), card.getMinY() - 2}, {card.getMinX() - 2, card.getCenterY()},
                            {card.getMaxX() + 2, card.getCenterY()}, {phone.width - 1, card.getMinY() + 1},
                            {card.getCenterX(), card.getMaxY() + 2}};
                    var date = picker.getValue();
                    FakeTouch.tap(content.getScene(), beside[point][0], beside[point][1]);
                    assertFalse(picker.isShowing(), phone + " closed by a press at " + beside[point][0] + ", " + beside[point][1] + " beside " + card);
                    assertEquals(date, picker.getValue(), phone + " nothing picked");
                });
            }
        }
    }

    // On the iPhone, the start handle took no press more than 10 pt above the knob. The window of the edit menu was
    // larger than its bar because of the shadow, and it covered the target. The menu is on the menu layer of the root
    // now, where the shadow takes no press, so both handles can be picked anywhere in their targets.
    @FxTest
    public void textHandlesTakeAPressAllOverTheirTargets() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Text fields");
            var field = FxTestToolkit.runAndWait(() -> content.lookupAll(".text-field").stream().map(TextInputControl.class::cast)
                    .filter(control -> "Label".equals(control.getPromptText())).findFirst().orElseThrow());
            var area = FxTestToolkit.runAndWait(() -> (TextInputControl) content.lookup(".text-area"));
            for (TextInputControl control : List.of(field, area)) {
                String name = phone + " " + control.getClass().getSimpleName();
                var picked = new ArrayList<Node>();
                EventHandler<MouseEvent> onPressed = event -> picked.add(event.getPickResult().getIntersectedNode());
                FxTestToolkit.runAndWait(() -> {
                    control.requestFocus();
                    // "Labeled" from the start of the field, and "area"
                    control.selectRange(control == field ? 0 : 5, control == field ? 7 : 9);
                    control.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                });
                FxTestToolkit.waitForEvents();
                // a tap on a handle shows the menu
                FxTestToolkit.runAndWait(() -> {
                    var knob = Nodes.getSceneBounds(shownHandle(control, "start").lookup(".knob"));
                    FakeTouch.tap(control.getScene(), knob.getCenterX(), knob.getCenterY());
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    // on the menu layer of the root, where the shadow of the menu takes no press
                    var bar = control.getScene().getRoot().lookup(".text-menu");
                    assertNotNull(bar, name + " menu in the scene");
                    var targets = List.of(shownHandle(control, "start").lookup(".target"), shownHandle(control, "end").lookup(".target"));
                    var selected = control.lookup(".selection-highlight");
                    assertTrue(bar.localToScreen(bar.getLayoutBounds()).getMaxY() <= selected.localToScreen(selected.getLayoutBounds()).getMinY() - 8,
                            name + " menu above the selected text");
                    // On the S20 the page ends inside the end handle of the area. On the iPhone the left edge of the
                    // screen cuts off the start handle of the field at the first character.
                    var page = Nodes.getSceneBounds(control.getScene().lookup(".scroll-pane"));
                    // consumed before the controls get the events, because on iOS a tap beside the knob ends the
                    // selection
                    EventHandler<MouseEvent> kept = Event::consume;
                    control.getScene().addEventFilter(MouseEvent.ANY, kept);
                    for (Node target : targets) {
                        var inScene = target.localToScene(target.getBoundsInLocal());
                        for (double x = Math.max(inScene.getMinX(), page.getMinX()) + 1; x < inScene.getMaxX(); x += 6) {
                            for (double y = inScene.getMinY() + 1; y < Math.min(inScene.getMaxY(), page.getMaxY()); y += 4) {
                                picked.clear();
                                FakeTouch.tap(control.getScene(), x, y);
                                assertTrue(picked.size() == 1 && picked.get(0).getParent().getStyleClass().contains("text-handle"),
                                        name + " a handle at " + x + ", " + y + " of " + inScene + ": " + picked);
                            }
                        }
                    }
                    control.getScene().removeEventFilter(MouseEvent.ANY, kept);
                    control.getScene().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                });
            }
        }
    }

    // On the iPhone, a double-tapped word in a field showed no handles and a press did not reach one, but the text area
    // on the same page worked. This test does not reproduce the problem: with the 3x pixels of the phone and on a
    // scrolled page above the keyboard, the scene picks the end handle and a drag moves the end of the selection.
    @FxTest
    public void fieldHandlesComeWithADoubleTappedWord() throws Exception {
        var phone = Phone.IPHONE_14_PRO;
        // the plain field and the one with a floating label
        for (String prompt : new String[]{"", "Label"}) {
            String value = prompt.isEmpty() ? "Text" : "Labeled";
            var content = showInThePhoneSampler(phone, "Text fields");
            var field = FxTestToolkit.runAndWait(() -> content.lookupAll(".text-field").stream().map(TextInputControl.class::cast)
                    .filter(control -> value.equals(control.getText()) && prompt.equals(control.getPromptText()))
                    .findFirst().orElseThrow());
            var scene = FxTestToolkit.runAndWait(field::getScene);
            var scroll = FxTestToolkit.runAndWait(() -> (ScrollPane) scene.lookup(".scroll-pane"));
            var picked = new ArrayList<Node>();
            EventHandler<MouseEvent> onPressed = event -> picked.add(event.getPickResult().getIntersectedNode());
            try {
                FxTestToolkit.runAndWait(() -> {
                    stage.setRenderScaleX(3);
                    stage.setRenderScaleY(3);
                    // Scrolls by 20 px, so that the handle of the first field stays below the bar. The value is computed
                    // from pixels because the page grows
                    scroll.setVvalue(20 / (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
                    // the keyboard of the phone sampler, about as high as on the iPhone with the bar of words
                    field.focusedProperty().addListener((obs, old, focused) -> {
                        MobileRoot.of(field).setKeyboardOverlap(focused ? KEYBOARD : 0, Duration.ZERO, Interpolator.LINEAR);
                    });
                });
                FxTestToolkit.waitForEvents();
                // The first tap is in the first word and focuses the field. The double tap is in the last word, because
                // three taps in one place are a triple tap, which selects the paragraph.
                for (boolean first : new boolean[]{true, false}) {
                    FxTestToolkit.runAndWait(() -> {
                        var text = field.lookup(".text");
                        var drawn = text.localToScene(text.getBoundsInLocal());
                        var at = field.sceneToLocal(first ? drawn.getMinX() + 4 : drawn.getMaxX() - 12, drawn.getCenterY());
                        if (first) {
                            FakeTouch.tap(field, at.getX(), at.getY());
                        } else {
                            FakeTouch.doubleTap(field, at.getX(), at.getY());
                        }
                    });
                    FxTestToolkit.waitForEvents();
                }
                int from = value.lastIndexOf(' ') + 1;
                FxTestToolkit.runAndWait(() -> {
                    assertTrue(field.isFocused(), value + " focused");
                    assertEquals(new IndexRange(from, value.length()), field.getSelection(), value + " word");
                    var root = (MobileRoot) scene.getRoot();
                    for (String end : List.of("start", "end")) {
                        var handle = shownHandle(field, end);
                        assertTrue(layer(root, handle) > 0, value + " " + end + " on a layer of the root");
                        var knob = handle.lookup(".knob");
                        var drawn = handle.localToScene(handle.getBoundsInLocal());
                        var dot = knob.localToScene(knob.getBoundsInLocal());
                        assertTrue(dot.getWidth() > 0 && drawn.contains(dot), value + " " + end + " knob " + dot + " drawn in " + drawn);
                    }
                    var knob = shownHandle(field, "end").lookup(".knob");
                    var dot = knob.localToScene(knob.getBoundsInLocal());
                    scene.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                    FakeTouch.press(scene, dot.getCenterX(), dot.getCenterY());
                    assertTrue(picked.size() == 1 && picked.get(0).getParent().getStyleClass().containsAll(List.of("text-handle", "end")),
                            value + " the end's handle under its knob: " + picked);
                    for (int step = 1; step <= 4; step++) {
                        FakeTouch.moveTo(scene, dot.getCenterX() - 5 * step, dot.getCenterY());
                    }
                    FakeTouch.release(scene, dot.getCenterX() - 20, dot.getCenterY());
                    assertEquals(from, field.getSelection().getStart(), value + " start stays");
                    assertTrue(field.getSelection().getEnd() < value.length() && field.getSelection().getLength() > 0,
                            value + " end follows the drag: " + field.getSelection());
                });
            } finally {
                FxTestToolkit.runAndWait(() -> {
                    scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                    stage.setRenderScaleX(1);
                    stage.setRenderScaleY(1);
                });
            }
        }
    }

    // the handle of the focused control, which is on a layer of the root while it shows
    private static Node shownHandle(TextInputControl control, String end) {
        return control.getScene().getRoot().lookupAll(".text-handle." + end).stream().filter(Node::isVisible).findFirst().orElseThrow();
    }

    // Shows the page with the theme of the phone in the root of the phone sampler, at the top of the scroll pane below
    // the bar. The window is at the bottom of the headless screen. For a demo, this opens the demo in full screen over
    // the page and returns its shell.
    private static Region showInThePhoneSampler(Phone phone, String name) throws Exception {
        return showInThePhoneSampler(phone.platform, phone.width, phone.height, phone.safeArea, phone.pageTop, name);
    }

    private static Region showInThePhoneSampler(MobileOs platform, double width, double height, Insets safeArea, double pageTop,
                                                 String name) throws Exception {
        var sample = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            return Samples.getAll().stream().filter(page -> page.getName().equals(name)).findFirst().orElseThrow();
        });
        var content = FxTestToolkit.runAndWait(sample::createContent);
        var scene = FxTestToolkit.showScene(() -> {
            // a switch in place of the page picker and the settings button, which share one row in the sampler
            var chrome = new ToggleButton("Dark");
            chrome.setId(CHROME);
            var bar = new StackPane(chrome);
            bar.setMinHeight(pageTop - safeArea.getTop());
            bar.setMaxHeight(pageTop - safeArea.getTop());
            var page = new StackPane(content);
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            // as in the phone sampler, the root of the scene holds the bar and the page below it, between the system
            // bars
            var frame = new BorderPane();
            SampleLayouts.padPhoneFrame(frame, new SimpleObjectProperty<>(safeArea));
            frame.setTop(bar);
            frame.setCenter(scroll);
            return new Scene(new MobileRoot(frame));
        }, width, height);
        FxTestToolkit.runAndWait(() -> {
            stage = scene.getWindow();
            // the phone screen ends at the end of the headless screen, which is the only edge that the stock placement
            // of a menu knows
            stage.setY(Screen.getPrimary().getVisualBounds().getMaxY() - height);
        });
        FxTestToolkit.waitForEvents();
        if (!sample.isDemo()) {
            return content;
        }
        FxTestToolkit.runAndWait(() -> sample.openDemo(content));
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (Shell) scene.getRoot().lookup(".full-screen-cover .shell"));
    }

    // the pane on the "Scroll panes" page that scrolls sideways
    private static ScrollPane strip(Node content) {
        return content.lookupAll(".scroll-pane").stream().map(ScrollPane.class::cast)
                .filter(scroll -> scroll.getContent() instanceof HBox).findFirst().orElseThrow();
    }

    // the button in the bar of the first page that opens the action sheet
    private static Button actions(Node content) {
        return content.lookupAll(".top-app-bar .button").stream().map(Button.class::cast)
                .filter(button -> "Actions".equals(button.getText())).findFirst().orElseThrow();
    }

    private static Button button(Node content, String text) {
        return (Button) Find.byText(content, text);
    }

    // the back action of the phone sampler
    private static boolean back(Node content) {
        return new Sampler().back((MobileRoot) content.getScene().getRoot());
    }

    // a sheet, dialog, side sheet, popover, or menu that back closes before the demo
    private static boolean overlayOpen(MobileRoot root) {
        return Stream.of(".overlay", ".scene-dialog", ".side-sheet", ".scene-popover", ".scene-menu").anyMatch(selector -> root.lookup(selector) != null);
    }

    // The index of the child of the root that contains the node. The layers come after the content, so a higher index
    // is further on top.
    private static int layer(MobileRoot root, Node node) {
        Node child = node;
        while (child.getParent() != root) {
            child = child.getParent();
        }
        return root.getChildrenUnmodifiable().indexOf(child);
    }

    // iOS's compact calendar in a menu, Android's DatePickerDialog
    private static String calendarCard(Phone phone) {
        return phone.platform.isIos() ? ".scene-menu .combo-box-popup" : ".date-picker-dialog > .dialog-pane";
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

    private static void open(Control control) {
        if (control instanceof MenuButton button) {
            button.show();
        } else if (control instanceof ChoiceBox<?> box) {
            box.show();
        } else {
            ((ComboBox<?>) control).show();
        }
    }

    private static void close(Control control) {
        if (control instanceof MenuButton button) {
            button.hide();
        } else if (control instanceof ChoiceBox<?> box) {
            box.hide();
        } else {
            ((ComboBox<?>) control).hide();
        }
    }

    // the menu or the list itself on the screen, without the shadow around it
    private static Bounds menuOnScreen(Control control) {
        if (control.getSkin() instanceof ComboBoxListViewSkin<?> skin) {
            return skin.getPopupContent().localToScreen(skin.getPopupContent().getLayoutBounds());
        }
        // in the scene, on the layer of the root above the control
        if (MobileRoot.of(control).lookup(".scene-menu .context-menu") instanceof Region card) {
            return card.localToScreen(card.getLayoutBounds());
        }
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == control) {
                Node shown = menu.getSkin().getNode();
                return shown.localToScreen(shown.getLayoutBounds());
            }
        }
        throw new AssertionError("no menu showing");
    }

    // the tests' one stage, once a test moved it
    private static Window stage;

    private static final String CHROME = "chrome";
    // [px] the keyboard of the iPhone 14 Pro with the bar of words above it, from the bottom of the screen
    private static final double KEYBOARD = 336;
    private static final List<String> STACKED_ROWS = List.of("Snackbar", "Sheet with field", "Dialog with field", "Popover", "Side sheet");
    // The indexes of the layers for sheets, dialogs, and snackbars among the children of the root. The content is the
    // first child, followed by the layer for full-screen content.
    private static final int SHEETS = 2;
    private static final int DIALOGS = 3;
    private static final int SNACKBARS = 5;

    // A phone in points or dp: the size of the screen, the parts that the system bars cover, and where the page begins
    // below the bar of the phone sampler
    private enum Phone {

        // one row of the page picker and the settings button, the page as measured on the phone
        IPHONE_14_PRO(MobileOs.IOS, 393, 852, 59, 34, 119),
        // with the navigation bar of three buttons, the page as measured on the phone
        GALAXY_S20(MobileOs.ANDROID, 360, 800, 24, 48, 98);

        Phone(MobileOs platform, double width, double height, double statusBar, double navigationBar, double pageTop) {
            this.platform = platform;
            this.width = width;
            this.height = height;
            this.safeArea = new Insets(statusBar, 0, navigationBar, 0);
            this.pageTop = pageTop;
        }

        final MobileOs platform;
        final double width;
        final double height;
        final Insets safeArea;
        final double pageTop;

    }

}
