package us.hebi.mobilefx.sampler;

import com.sun.javafx.scene.SceneHelper;
import javafx.animation.Interpolator;
import javafx.application.Application;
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
import javafx.scene.control.DatePicker;
import javafx.scene.control.IndexRange;
import javafx.scene.control.Control;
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
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TestFx;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pages for what only a phone shows, each in its theme on its phone's screen below the phone sampler's bar:
 * the Shell page pushes a page for iOS's swipe back and opens an action sheet over the page, and the menus at
 * the bottom sit in the lower half of the screen, where they open upward, and the stacked overlays open from
 * rows that fit without scrolling, each on its layer of the window's root, where back closes the topmost first and
 * then the demo that they open full screen over the page,
 * and the Text page has the rows of MotionRef's
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PhoneCheckPagesTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            // end states, a push and a sheet are there at once
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.Host.setSystemSafeArea(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
            // in the middle again at every show, where the snapshots after this class open their popups
            if (stage != null) {
                stage.centerOnScreen();
            }
        });
    }

    @AfterEach
    public void hidePopups() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @TestFx
    public void shellPushesAPageToGoBackFrom() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Shell navigation");
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                var first = shell.getCurrentPage();
                assertEquals(phone.height, shell.localToScene(shell.getLayoutBounds()).getMaxY(),
                        phone + " with the row the shell still reaches the screen's bottom");
                // UITabBar's capsule floats over the home indicator where the stylesheet puts it
                for (Node tab : phone.platform == MobileOs.ANDROID ? shell.lookupAll(".tab-bar .tab") : Set.<Node>of()) {
                    assertTrue(tab.localToScene(tab.getLayoutBounds()).getMaxY() <= phone.height - phone.safeArea.getBottom(),
                            phone + " its tabs above the system's bar");
                }
                tap(row(content, "Push a page"));
                FxPlatform.finishTransitions();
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

    // from the bar's button a popover below it on iOS, Android's bottom sheet; without a source the sheet over the page
    @TestFx
    public void shellOpensAnActionSheetOverThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Shell navigation");
            FxPlatform.runAndWait(() -> actions(content).fire());
            FxPlatform.waitForEvents();
            if (phone.platform == MobileOs.IOS) {
                FxPlatform.runAndWait(() -> {
                    var shell = (Shell) content.lookup(".shell");
                    FxPlatform.finishTransitions();
                    assertFalse(shell.isSheetShowing(), phone.name());
                    var root = MobileRoot.of(shell);
                    var sheet = (Region) root.lookup(".scene-popover .action-sheet");
                    assertNotNull(sheet, phone + " in a popover");
                    assertEquals(2, sheet.lookupAll(".action").size(), phone.name());
                    var button = actions(content);
                    var shown = sheet.localToScene(sheet.getLayoutBounds());
                    assertTrue(shown.getMinY() > button.localToScene(button.getLayoutBounds()).getMaxY(), phone + " below the button " + shown);
                    assertTrue(root.back(), phone.name());
                    assertNull(root.lookup(".scene-popover .action-sheet"), phone.name());
                });
            } else {
                assertSheetOverThePage(phone, content);
            }
            FxPlatform.runAndWait(() -> tap(row(content, "Action sheet without a source")));
            FxPlatform.waitForEvents();
            assertSheetOverThePage(phone, content);
        }
    }

    private static void assertSheetOverThePage(Phone phone, Node content) {
        FxPlatform.runAndWait(() -> {
            var shell = (Shell) content.lookup(".shell");
            FxPlatform.finishTransitions();
            assertTrue(shell.isSheetShowing(), phone.name());
            var sheet = (Region) MobileRoot.of(shell).lookup(".overlay .action-sheet");
            assertNotNull(sheet, phone + " over the page");
            assertEquals(2, sheet.lookupAll(".action").size(), phone.name());
            var body = sheet.lookup(".body");
            var shown = body.localToScene(body.getLayoutBounds());
            assertTrue(shown.getMinY() >= phone.safeArea.getTop() && shown.getMaxY() <= phone.height - phone.safeArea.getBottom(),
                    phone + " whole below the status bar " + shown);
            assertNotNull(row(content, "Push a page").getScene(), phone + " the page stays under it");
            assertTrue(shell.back(), phone.name());
            assertFalse(shell.isSheetShowing(), phone.name());
        });
    }

    @TestFx
    public void menusSitInTheLowerHalfAndOpenUpward() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Menus at the bottom");
            var controls = FxPlatform.runAndWait(() -> List.of((Control) content.lookup(".menu-button"),
                    (Control) content.lookup(".choice-box"), (Control) content.lookup(".combo-box")));
            FxPlatform.runAndWait(() -> {
                var scroll = (ScrollPane) content.getScene().lookup(".scroll-pane");
                assertTrue(content.getHeight() <= scroll.getViewportBounds().getHeight(), phone + " without scrolling");
                for (Control control : controls) {
                    double middle = control.localToScene(control.getLayoutBounds()).getCenterY();
                    assertTrue(middle > phone.height / 2, phone + " in the lower half " + control);
                    if (phone == Phone.IPHONE_14_PRO) {
                        // one row: the page's 640 pt less its padding of 16 and half a control
                        assertEquals(phone.pageTop + 640 - 16 - 23, middle, 1, control.toString());
                    }
                }
            });
            for (Control control : controls) {
                FxPlatform.runAndWait(() -> open(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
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
                FxPlatform.waitForEvents();
            }
        }
    }

    // MotionRef's rows from x = 16 on the screen, Android's weights from the bundled Roboto, and a 34 row past the
    // S20's edge without a sideways scroll
    @TestFx
    public void textPageHasMotionRefsRows() throws Exception {
        double[] sizes = {13, 13, 13, 17, 17, 17, 34, 34, 34, 34, 34, 34};
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Text rendering");
            FxPlatform.runAndWait(() -> {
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
                if (phone.platform == MobileOs.ANDROID) {
                    assertEquals(List.of("Roboto", "Roboto Medium", "Roboto Bold"), names, phone + " weights");
                    assertTrue(sceneBounds(rows.get(8)).getMaxX() > phone.width, phone + " past the edge " + sceneBounds(rows.get(8)));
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

    // at 560 px it ended below the S20's screen, 73 dp of it and of its indicator out of reach
    @TestFx
    public void longListFillsThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var list = showInThePhoneSampler(phone, "Long list");
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var scroll = (ScrollPane) list.getScene().lookup(".scroll-pane");
                var frame = sceneBounds(scroll);
                assertEquals(phone.pageTop, frame.getMinY(), phone + " the page's area");
                assertEquals(phone.height - phone.safeArea.getBottom(), frame.getMaxY(), phone + " the page's area");
                assertEquals(frame.getMinY(), sceneBounds(list).getMinY(), phone + " from the top of the page");
                assertEquals(frame.getMaxY(), sceneBounds(list).getMaxY(), phone + " to its end");
                assertEquals(scroll.getViewportBounds().getHeight(), scroll.getContent().getLayoutBounds().getHeight(),
                        phone + " the page has nothing to scroll");
            });
        }
    }

    // the one place to see the horizontal bar of a ScrollPane on a phone
    @TestFx
    public void scrollPanesHaveAStripToScrollSideways() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Scroll panes");
            FxPlatform.runAndWait(() -> {
                var strip = content.lookupAll(".scroll-pane").stream().map(ScrollPane.class::cast)
                        .filter(scroll -> scroll.getContent() instanceof HBox).findFirst().orElseThrow();
                var viewport = strip.getViewportBounds();
                var columns = strip.getContent().getLayoutBounds();
                assertTrue(sceneBounds(strip).getMinX() >= 0 && sceneBounds(strip).getMaxX() <= phone.width, phone + " on the screen " + sceneBounds(strip));
                assertTrue(columns.getWidth() > 2 * viewport.getWidth(), phone + " wider than the phone " + columns);
                assertTrue(columns.getHeight() <= viewport.getHeight(), phone + " only sideways " + columns + " in " + viewport);
            });
        }
    }

    // with both bars allowed its skin took it for a pane that scrolls up and down, and no finger moved it
    @TestFx
    public void scrollPanesStripFollowsASidewaysFinger() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Scroll panes");
            FxPlatform.runAndWait(() -> {
                var scene = content.getScene();
                var page = (ScrollPane) scene.lookup(".scroll-pane");
                var strip = strip(content);
                double pageAt = page.getVvalue();
                // between two buttons, with iOS's motion a button keeps a finger that rested on it
                var second = sceneBounds(((HBox) strip.getContent()).getChildren().get(1));
                double x = second.getMinX() - 4;
                double y = second.getCenterY();
                mouse(scene, MouseEvent.MOUSE_PRESSED, x, y, 1);
                for (int i = 1; i <= 8; i++) {
                    mouse(scene, MouseEvent.MOUSE_DRAGGED, x - 10 * i, y, 1);
                }
                assertTrue(strip.getHvalue() > 0, phone + " the strip goes with the finger");
                assertEquals(pageAt, page.getVvalue(), phone + " the page stays");
                mouse(scene, MouseEvent.MOUSE_RELEASED, x - 80, y, 1);

                double stripAt = strip.getHvalue();
                mouse(scene, MouseEvent.MOUSE_PRESSED, x, y, 1);
                for (int i = 1; i <= 6; i++) {
                    mouse(scene, MouseEvent.MOUSE_DRAGGED, x, y - 10 * i, 1);
                }
                assertEquals(stripAt, strip.getHvalue(), phone + " up and down is the page's");
                mouse(scene, MouseEvent.MOUSE_RELEASED, x, y - 60, 1);
            });
        }
    }

    // with a list of 200 px and lines of 160 px the strip lay below the S20's page, which a finger on either does not scroll
    @TestFx
    public void scrollPanesFitThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Scroll panes");
            FxPlatform.runAndWait(() -> {
                var page = (ScrollPane) content.getScene().lookup(".scroll-pane");
                assertTrue(sceneBounds(strip(content)).getMaxY() <= sceneBounds(page).getMaxY(),
                        phone + " the strip above the page's end " + sceneBounds(strip(content)));
            });
        }
    }

    @TestFx
    public void stackedOverlaysRowsFitWithoutScrolling() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                assertEquals(Shell.WidthClass.COMPACT, shell.widthClassProperty().get(), phone.name());
                assertFalse(shell.getCurrentPage().getContent() instanceof ScrollPane, phone + " nothing to scroll");
                var top = shell.getCurrentPage().getTopAppBar();
                double from = top.localToScene(top.getLayoutBounds()).getMaxY();
                double to = sceneBounds(shell.lookup(".tab-bar")).getMinY();
                for (String title : STACKED_ROWS) {
                    var row = sceneBounds(row(content, title));
                    assertTrue(row.getMinY() >= from && row.getMaxY() <= to,
                            phone + " " + title + " whole between the bars " + row + " in " + from + " to " + to);
                    from = row.getMaxY();
                }
            });
        }
    }

    @TestFx
    public void stackedOverlaysRowsOpenOnTheirLayers() throws Exception {
        for (Phone phone : Phone.values()) {
            var closed = showInThePhoneSampler(phone, "Stacked overlays");
            // within one runnable, the snackbar leaves by itself after its time
            FxPlatform.runAndWait(() -> {
                var root = MobileRoot.of(closed);
                tap(row(closed, "Snackbar"));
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
                FxPlatform.runAndWait(() -> tap(row(content, row[0])));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var shell = (Shell) content.lookup(".shell");
                    FxPlatform.finishTransitions();
                    var overlay = root.lookup(row[1]);
                    assertNotNull(overlay, at);
                    assertEquals(row[0].startsWith("Dialog") ? DIALOGS : SHEETS, layer(root, overlay), at);
                    assertNull(shell.lookup(row[1]), at + " not in the shell");
                    if (!row[0].equals("Popover")) {
                        assertEquals("Name", ((TextField) overlay.lookup(".text-field")).getPromptText(), at);
                    }
                    assertTrue(back(content), at);
                    FxPlatform.finishTransitions();
                    assertNull(root.lookup(row[1]), at + " closed by back");
                    assertFalse(overlayOpen(root), at + " nothing else was open");
                });
            }
            FxPlatform.runAndWait(() -> {
                assertTrue(back(content), phone.name());
                assertFalse(root.isFullScreenShowing(), phone + " then back closes the demo");
            });
        }
    }

    @TestFx
    public void stackedOverlaysSheetIsBelowItsSnackbarAndItsAlert() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = MobileRoot.of(content);
            FxPlatform.runAndWait(() -> tap(row(content, "Sheet with field")));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                FxPlatform.finishTransitions();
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
                FxPlatform.finishTransitions();
                assertFalse(shell.isSheetShowing(), phone + " then the sheet");
                assertFalse(overlayOpen(root), phone.name());
            });
        }
    }

    @TestFx
    public void stackedOverlaysPopoverIsBelowItsAlert() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = MobileRoot.of(content);
            FxPlatform.runAndWait(() -> tap(row(content, "Popover")));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                FxPlatform.finishTransitions();
                var popover = root.lookup(".overlay .popover-sheet");
                button(popover, "Alert").fire();
                assertTrue(layer(root, root.lookup(".scene-dialog")) > layer(root, popover), phone + " the alert above the popover");
                assertTrue(back(content), phone.name());
                assertNull(root.lookup(".scene-dialog"), phone + " back closes the alert first");
                assertNotNull(root.lookup(".overlay .popover-sheet"), phone + " and leaves the popover");
                assertTrue(back(content), phone.name());
                FxPlatform.finishTransitions();
                assertNull(root.lookup(".overlay .popover-sheet"), phone + " then the popover");
                assertFalse(overlayOpen(root), phone.name());
            });
        }
    }

    // The iPhone and the S20 in landscape (iPhone round df1d783: no tab bar and rows cut off): the shell keeps its tab
    // bar or rail on the screen as UITabBarController and Scaffold do, and its rows scroll
    @TestFx
    public void shellKeepsItsBarAndScrollsInLandscape() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform == MobileOs.IOS;
            double width = ios ? 852 : 800;
            double height = ios ? 393 : 360;
            var safeArea = ios ? new Insets(0, 59, 21, 59) : new Insets(24, 48, 0, 24);
            var content = showInThePhoneSampler(platform, width, height, safeArea, safeArea.getTop() + (ios ? 60 : 74), "Shell navigation");
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                var bar = shell.lookup(ios ? ".tab-bar" : ".rail");
                assertTrue(bar.isVisible(), platform + " bar shows");
                var barBounds = sceneBounds(bar);
                assertTrue(barBounds.getMinY() < height && barBounds.getMaxY() <= height, platform + " bar on the screen " + barBounds);
                assertEquals(height, sceneBounds(shell).getMaxY(), platform + " shell to the screen's bottom");
                var rows = (ScrollPane) shell.getCurrentPage().getContent();
                assertTrue(rows.getContent().getLayoutBounds().getHeight() > rows.getViewportBounds().getHeight(),
                        platform + " more rows than fit, which scroll");
                assertTrue(sceneBounds(rows).getMaxY() <= (ios ? barBounds.getMinY() : height), platform + " rows end above the bar");
            });
        }
    }

    // The S20 in landscape, the navigation bar on the right and the cutout on the left (inset read off the
    // sampler's shot): the rows are taller than the area below the bar, the snackbar still shows above the screen's end
    @TestFx
    public void stackedOverlaysSnackbarOnTheScreenInLandscape() throws Exception {
        var safeArea = new Insets(24, 48, 0, 24);
        var content = showInThePhoneSampler(MobileOs.ANDROID, 800, 360, safeArea, 98, "Stacked overlays");
        FxPlatform.runAndWait(() -> {
            var shell = (Shell) content.lookup(".shell");
            assertTrue(shell.lookup(".rail").isVisible() && !shell.lookup(".tab-bar").isVisible(), "the rail in place of the tab bar");
            tap(row(content, "Snackbar"));
            content.getScene().getRoot().applyCss();
            content.getScene().getRoot().layout();
            var bar = sceneBounds(content.getScene().getRoot().lookup(".snackbar .bar"));
            assertTrue(bar.getMinY() >= safeArea.getTop() && bar.getMaxY() <= 360 - safeArea.getBottom(),
                    "the snackbar on the screen " + bar);
        });
    }

    // The sampler's bar is content of its root as an app's own bars, so the scrim of a calendar or a dialog covers
    // it: a press on a switch with the calendar open closes the calendar and switches nothing
    @TestFx
    public void overlaysCoverTheSamplersBar() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Date and time pickers");
            var picker = FxPlatform.runAndWait(() -> (DatePicker) content.lookup("#" + SamplerPages.OPEN));
            var chrome = FxPlatform.runAndWait(() -> (ToggleButton) content.getScene().lookup("#" + CHROME));
            FxPlatform.runAndWait(picker::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var root = MobileRoot.of(picker);
                assertSame(root, MobileRoot.of(chrome), phone + " the bar in the sampler's root");
                assertNotNull(root.lookup(calendarCard(phone) + " .calendar-view"), phone + " calendar in the scene");
                press(content.getScene(), sceneBounds(chrome).getCenterX(), sceneBounds(chrome).getCenterY());
                assertFalse(picker.isShowing(), phone + " a press on the bar closes the calendar");
                assertFalse(chrome.isSelected(), phone + " and goes no further");
                press(content.getScene(), sceneBounds(chrome).getCenterX(), sceneBounds(chrome).getCenterY());
                assertTrue(chrome.isSelected(), phone + " the next one is the switch's");
            });

            var overlays = showInThePhoneSampler(phone, "Dialogs and snackbars");
            FxPlatform.runAndWait(() -> button(overlays, "Open a dialog").fire());
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var root = MobileRoot.of(overlays);
                // not the page's own sample of one
                var dialog = root.getChildrenUnmodifiable().get(DIALOGS).lookup(".scene-dialog");
                assertNotNull(dialog, phone + " dialog on the sampler's root");
                var bar = sceneBounds(overlays.getScene().lookup("#" + CHROME).getParent());
                assertEquals(phone.safeArea.getTop(), bar.getMinY(), phone + " bar below the status bar");
                assertEquals(phone.pageTop, bar.getMaxY(), phone + " bar above the page");
                assertEquals(sceneBounds(root), sceneBounds(dialog), phone + " dialog with its scrim over the root");
                assertTrue(sceneBounds(dialog).contains(bar), phone + " and so over the bar " + bar);
                var scrim = sceneBounds(dialog.lookup(".scrim"));
                assertEquals(0, scrim.getMinY(), phone + " scrim from the screen's top, over the status bar");
                assertEquals(phone.height, scrim.getMaxY(), phone + " to its end, over the system's bar");
                assertEquals(phone.width, scrim.getWidth(), phone + " scrim's width");
                var card = sceneBounds(dialog.lookup(".dialog-pane"));
                assertEquals(phone.height / 2, card.getCenterY(), 0.5, phone + " card in the middle of the screen");
                assertTrue(back(overlays), phone.name());
            });
        }
    }

    // On the S20 two presses beside the open calendar left it open (part 23): each one beside its card closes it,
    // above it, on either side, below it and on the sampler's bar. On Android the card is the dialog's.
    @TestFx
    public void pressBesideTheCalendarClosesIt() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Date and time pickers");
            var picker = FxPlatform.runAndWait(() -> (DatePicker) content.lookup("#" + SamplerPages.OPEN));
            for (int i = 0; i < 7; i++) {
                int point = i;
                FxPlatform.runAndWait(picker::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var card = sceneBounds(MobileRoot.of(picker).lookup(calendarCard(phone)));
                    // the dialog over the sampler's bar as well
                    double top = phone.platform == MobileOs.IOS ? phone.pageTop : phone.safeArea.getTop();
                    assertTrue(card.getMinY() > top && card.getMaxY() <= phone.height - phone.safeArea.getBottom(),
                            phone + " calendar whole on the page " + card);
                    double[][] beside = {
                            // as on the S20: on the sampler's bar, and 13 dp above the card near its right edge
                            {300, 100}, {333, card.getMinY() - 13},
                            {card.getCenterX(), card.getMinY() - 2}, {card.getMinX() - 2, card.getCenterY()},
                            {card.getMaxX() + 2, card.getCenterY()}, {phone.width - 1, card.getMinY() + 1},
                            {card.getCenterX(), card.getMaxY() + 2}};
                    var date = picker.getValue();
                    press(content.getScene(), beside[point][0], beside[point][1]);
                    assertFalse(picker.isShowing(), phone + " closed by a press at " + beside[point][0] + ", " + beside[point][1] + " beside " + card);
                    assertEquals(date, picker.getValue(), phone + " nothing picked");
                });
            }
        }
    }

    // On the iPhone the start handle took no press more than 10 pt above its knob (part 24): the edit menu's window,
    // larger than its bar by the shadow, lay over the target. The menu is on the root's menu layer now and its shadow
    // takes no press: the scene picks a handle all over both targets.
    @TestFx
    public void textHandlesTakeAPressAllOverTheirTargets() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Text fields");
            var field = FxPlatform.runAndWait(() -> content.lookupAll(".text-field").stream().map(TextInputControl.class::cast)
                    .filter(control -> "Label".equals(control.getPromptText())).findFirst().orElseThrow());
            var area = FxPlatform.runAndWait(() -> (TextInputControl) content.lookup(".text-area"));
            for (TextInputControl control : List.of(field, area)) {
                String name = phone + " " + control.getClass().getSimpleName();
                var picked = new ArrayList<Node>();
                EventHandler<MouseEvent> onPressed = event -> picked.add(event.getPickResult().getIntersectedNode());
                FxPlatform.runAndWait(() -> {
                    control.requestFocus();
                    // "Text", from the field's start, and "area"
                    control.selectRange(control == field ? 0 : 5, control == field ? 4 : 9);
                    control.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                });
                FxPlatform.waitForEvents();
                // a tap on a handle shows the menu
                FxPlatform.runAndWait(() -> {
                    var knob = sceneBounds(shownHandle(control, "start").lookup(".knob"));
                    press(control.getScene(), knob.getCenterX(), knob.getCenterY());
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    // on the root's menu layer, where its shadow takes no press
                    var bar = control.getScene().getRoot().lookup(".text-menu");
                    assertNotNull(bar, name + " menu in the scene");
                    var targets = List.of(shownHandle(control, "start").lookup(".target"), shownHandle(control, "end").lookup(".target"));
                    var selected = control.lookup(".selection-highlight");
                    assertTrue(bar.localToScreen(bar.getLayoutBounds()).getMaxY() <= selected.localToScreen(selected.getLayoutBounds()).getMinY() - 8,
                            name + " menu above the selected text");
                    // the S20's page ends in the area's end handle, the screen's left edge cuts the field's start handle at
                    // its first character on the iPhone
                    var page = sceneBounds(control.getScene().lookup(".scroll-pane"));
                    // picked and kept from the controls, since an iOS tap beside the knob ends the selection
                    EventHandler<MouseEvent> kept = Event::consume;
                    control.getScene().addEventFilter(MouseEvent.ANY, kept);
                    for (Node target : targets) {
                        var inScene = target.localToScene(target.getBoundsInLocal());
                        for (double x = Math.max(inScene.getMinX(), page.getMinX()) + 1; x < inScene.getMaxX(); x += 6) {
                            for (double y = inScene.getMinY() + 1; y < Math.min(inScene.getMaxY(), page.getMaxY()); y += 4) {
                                picked.clear();
                                press(control.getScene(), x, y);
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

    // The iPhone showed no handles on a field's double-tapped word and took no press on one (sampler 0fcc0d7), the
    // area's on the same page worked. Not seen here: on the phone's 3x pixels, on a scrolled page above the keyboard,
    // the scene picks the end's handle and a drag moves that end.
    @TestFx
    public void fieldHandlesComeWithADoubleTappedWord() throws Exception {
        var phone = Phone.IPHONE_14_PRO;
        // the plain field and the one with a floating label
        for (String prompt : new String[]{"", "Label"}) {
            String value = "Text";
            var content = showInThePhoneSampler(phone, "Text fields");
            var field = FxPlatform.runAndWait(() -> content.lookupAll(".text-field").stream().map(TextInputControl.class::cast)
                    .filter(control -> "Text".equals(control.getText()) && prompt.equals(control.getPromptText()))
                    .findFirst().orElseThrow());
            var scene = FxPlatform.runAndWait(field::getScene);
            var scroll = FxPlatform.runAndWait(() -> (ScrollPane) scene.lookup(".scroll-pane"));
            var picked = new ArrayList<Node>();
            EventHandler<MouseEvent> onPressed = event -> picked.add(event.getPickResult().getIntersectedNode());
            try {
                FxPlatform.runAndWait(() -> {
                    stage.setRenderScaleX(3);
                    stage.setRenderScaleY(3);
                    // 50 px, by pixels as the page grows (0.07 of it until c9e82cb, which hid the first field's handle)
                    scroll.setVvalue(50 / (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
                    // the phone sampler's keyboard, about the iPhone's with its bar of words
                    field.focusedProperty().addListener((obs, old, focused) -> {
                        MobileRoot.of(field).applyKeyboard(focused ? KEYBOARD : 0, Duration.ZERO, Interpolator.LINEAR);
                    });
                });
                FxPlatform.waitForEvents();
                // the first tap focuses the field, the next two are the double tap in its last word
                // Three in one place are a triple tap, which selects the paragraph: the first is in the first word.
                for (int count : new int[]{0, 1, 2}) {
                    FxPlatform.runAndWait(() -> {
                        var text = field.lookup(".text");
                        var drawn = text.localToScene(text.getBoundsInLocal());
                        tap(scene, count == 0 ? drawn.getMinX() + 4 : drawn.getMaxX() - 12, drawn.getCenterY(), Math.max(1, count));
                    });
                    FxPlatform.waitForEvents();
                }
                int from = value.lastIndexOf(' ') + 1;
                FxPlatform.runAndWait(() -> {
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
                    mouse(scene, MouseEvent.MOUSE_PRESSED, dot.getCenterX(), dot.getCenterY(), 1);
                    assertTrue(picked.size() == 1 && picked.get(0).getParent().getStyleClass().containsAll(List.of("text-handle", "end")),
                            value + " the end's handle under its knob: " + picked);
                    for (int step = 1; step <= 4; step++) {
                        mouse(scene, MouseEvent.MOUSE_DRAGGED, dot.getCenterX() - 5 * step, dot.getCenterY(), 1);
                    }
                    mouse(scene, MouseEvent.MOUSE_RELEASED, dot.getCenterX() - 20, dot.getCenterY(), 1);
                    assertEquals(from, field.getSelection().getStart(), value + " start stays");
                    assertTrue(field.getSelection().getEnd() < value.length() && field.getSelection().getLength() > 0,
                            value + " end follows the drag: " + field.getSelection());
                });
            } finally {
                FxPlatform.runAndWait(() -> {
                    scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
                    stage.setRenderScaleX(1);
                    stage.setRenderScaleY(1);
                });
            }
        }
    }

    // the handle of the focused control, which is on its root's layer while it shows
    private static Node shownHandle(TextInputControl control, String end) {
        return control.getScene().getRoot().lookupAll(".text-handle." + end).stream().filter(Node::isVisible).findFirst().orElseThrow();
    }

    // The page in the phone's theme in the phone sampler's root, below its bar, at the bottom of the headless
    // screen, at the top of the scroll pane. A demo's shell, which its Open shows full screen over the page.
    private static Region showInThePhoneSampler(Phone phone, String name) throws Exception {
        return showInThePhoneSampler(phone.platform, phone.width, phone.height, phone.safeArea, phone.pageTop, name);
    }

    private static Region showInThePhoneSampler(MobileOs platform, double width, double height, Insets safeArea, double pageTop,
                                                 String name) throws Exception {
        var sample = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            MobileTheme.Host.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            return SamplerPages.all().stream().filter(page -> page.getName().equals(name)).findFirst().orElseThrow();
        });
        var content = FxPlatform.runAndWait(sample::create);
        var scene = FxPlatform.showScene(() -> {
            // a switch in place of the picker and the settings button of the sampler's one row
            var chrome = new ToggleButton("Dark");
            chrome.setId(CHROME);
            var bar = new StackPane(chrome);
            bar.setMinHeight(pageTop - safeArea.getTop());
            bar.setMaxHeight(pageTop - safeArea.getTop());
            var page = new StackPane(content);
            page.setAlignment(Pos.TOP_CENTER);
            var scroll = new ScrollPane(page);
            scroll.setFitToWidth(true);
            // the phone sampler's root is the scene's and holds its bar and the page between the system's bars, the
            // page after the bar
            var frame = new BorderPane();
            SamplerPages.padPhoneFrame(frame, new SimpleObjectProperty<>(safeArea));
            frame.setTop(bar);
            frame.setCenter(scroll);
            return new Scene(new MobileRoot(frame));
        }, width, height);
        FxPlatform.runAndWait(() -> {
            stage = scene.getWindow();
            // the phone's screen ends where the headless one does, which is all the stock fix of a menu knows
            stage.setY(Screen.getPrimary().getVisualBounds().getMaxY() - height);
        });
        FxPlatform.waitForEvents();
        if (!sample.isDemo()) {
            return content;
        }
        FxPlatform.runAndWait(() -> sample.openDemo(content));
        FxPlatform.waitForEvents();
        return FxPlatform.runAndWait(() -> (Shell) scene.getRoot().lookup(".full-screen-cover .shell"));
    }

    // the sideways scroll pane of the Lists page
    private static ScrollPane strip(Node content) {
        return content.lookupAll(".scroll-pane").stream().map(ScrollPane.class::cast)
                .filter(scroll -> scroll.getContent() instanceof HBox).findFirst().orElseThrow();
    }

    private static ListItem row(Node content, String title) {
        return content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                .filter(row -> title.equals(row.getTitle())).findFirst().orElseThrow();
    }

    // the button in the first page's bar that opens the action sheet
    private static Button actions(Node content) {
        return content.lookupAll(".top-app-bar .button").stream().map(Button.class::cast)
                .filter(button -> "Actions".equals(button.getText())).findFirst().orElseThrow();
    }

    private static Button button(Node content, String text) {
        return content.lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    // the phone sampler's back, from its area
    private static boolean back(Node content) {
        return new Sampler().back((MobileRoot) content.getScene().getRoot());
    }

    // a sheet, dialog, popover or menu that back would close before the demo
    private static boolean overlayOpen(MobileRoot root) {
        return Stream.of(".overlay", ".scene-dialog", ".side-sheet", ".scene-popover", ".scene-menu").anyMatch(selector -> root.lookup(selector) != null);
    }

    // the index of the root's child that shows the node, its layers lie above its content
    private static int layer(MobileRoot root, Node node) {
        Node child = node;
        while (child.getParent() != root) {
            child = child.getParent();
        }
        return root.getChildrenUnmodifiable().indexOf(child);
    }

    private static Bounds sceneBounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    // a touch that goes down and lifts at the point, picked by the scene as the glass sends it
    // iOS's compact calendar in a menu, Android's DatePickerDialog
    private static String calendarCard(Phone phone) {
        return phone.platform == MobileOs.IOS ? ".scene-menu .combo-box-popup" : ".date-picker-dialog > .dialog-pane";
    }

    private static void press(Scene scene, double x, double y) {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
            SceneHelper.processMouseEvent(scene, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
                    false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
        }
    }

    // a finger's tap, the second of a double tap with the scene's count of 2
    private static void tap(Scene scene, double x, double y, int count) {
        mouse(scene, MouseEvent.MOUSE_PRESSED, x, y, count);
        mouse(scene, MouseEvent.MOUSE_RELEASED, x, y, count);
    }

    private static void mouse(Scene scene, EventType<MouseEvent> type, double x, double y, int count) {
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, count,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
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
    // [px] the iPhone 14 Pro's keyboard with the bar of words above it, from the bottom of the screen
    private static final double KEYBOARD = 336;
    private static final List<String> STACKED_ROWS = List.of("Snackbar", "Sheet with field", "Dialog with field", "Popover", "Side sheet");
    // the root's layers of sheets, dialogs and snackbars among its children, its content is the first, then the
    // full-screen covers
    private static final int SHEETS = 2;
    private static final int DIALOGS = 3;
    private static final int SNACKBARS = 5;

    // A phone in points or dp: its screen, what the system bars cover of it and where the phone sampler's page
    // begins below its bar
    private enum Phone {

        // one row of the page picker and the settings button, the page as measured on the phone (sampler dc75085)
        IPHONE_14_PRO(MobileOs.IOS, 393, 852, 59, 34, 119),
        // with the navigation bar of three buttons, the page as measured on the phone (sampler dc75085)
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
