package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.animation.Animation;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Control;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PopupControl;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.control.skin.DatePickerSkin;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The menus of buttons and boxes under a {@link MobileRoot} show in the scene, on the menu layer of the root. They have
 * the size, rows, and place of the stock menus, but no window. Without a root the same controls keep the stock window
 * ({@link PopupsTest}). Showing a menu, highlighting a row, and closing it does not lay out or restyle the page or
 * another layer, and leaves no listener on the control. The container with its shadow stays cached while a row lights
 * up. A press beside a menu only closes it, except for a ChoiceBox and a ComboBox in the Android theme. Back, Escape,
 * and a navigation close it as well.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Tag("theme-install")
public class SceneMenuTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterEach
    public void hideMenus() {
        FxTestToolkit.runAndWait(() -> {
            List.copyOf(Window.getWindows()).stream().filter(window -> window instanceof PopupWindow).forEach(Window::hide);
            SystemServices.setSystemSafeArea(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    // With a root, a menu shows on the menu layer of the scene. Without a root, it shows in the stock window.
    @FxTest
    public void rootShowsTheMenuInTheSceneAndNoRootInAWindow() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                var what = platform + " " + kind;
                var plain = control(platform, kind);
                FxTestToolkit.showScene(() -> new Scene(new VBox(plain)), 393, 700);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> show(plain));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertNotNull(window(plain), what + ": the stock window without a root");
                    assertTrue(window(plain).isShowing(), what);
                    hide(plain);
                });

                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertTrue(isShowing(control), what);
                    assertNull(window(control), what + ": no window under a root");
                    assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), what);
                    var menu = menu(page.root);
                    assertNotNull(menu, what + ": on the menu layer");
                    assertTrue(menu.isShowing(), what);
                    assertEquals(page.root.getWidth(), menu.getWidth(), what + ": fills the layer");
                    assertEquals(page.root.getHeight(), menu.getHeight(), what);
                    if (control instanceof MenuButton button) {
                        // the stock menu, which only shows without a root, keeps the items of the button
                        assertEquals(button.getItems(), button.getItems().get(0).getParentPopup().getItems(), what);
                        button.getItems().add(new MenuItem("Later"));
                        assertEquals(button.getItems(), button.getItems().get(0).getParentPopup().getItems(), what);
                    }
                    hide(control);
                    assertFalse(isShowing(control), what);
                    assertNull(menu(page.root), what + ": gone with the hide");
                });
            }
        }
    }

    // the container is as large as the one of the stock menu, with the same rows at the same places in it
    @FxTest
    public void sameSizeAndRowsAsTheStockMenu() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var plain = control(platform, kind);
                FxTestToolkit.showScene(() -> {
                    var pane = new Pane(plain);
                    plain.relocate(100, 60);
                    return new Scene(pane);
                }, 393, 700);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> show(plain));
                FxTestToolkit.waitForEvents();
                var stock = FxTestToolkit.runAndWait(() -> {
                    var content = (Region) window(plain).getSkin().getNode();
                    var box = content.localToScreen(content.getLayoutBounds());
                    var shape = new ArrayList<String>();
                    shape.add(describe(box, box));
                    shape.add("padding " + content.getPadding());
                    for (Node row : content.lookupAll(".menu-item")) {
                        shape.add(row.getStyleClass() + " " + describe(row.localToScreen(row.getLayoutBounds()), box) + " " + text(row)
                                + " " + row.getPseudoClassStates().stream().map(Object::toString).filter(STATES::contains).sorted().toList());
                    }
                    for (Node line : content.lookupAll(".separator")) {
                        shape.add("separator " + describe(line.localToScreen(line.getLayoutBounds()), box));
                    }
                    hide(plain);
                    return shape;
                });

                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var card = menu(page.root).getCard();
                    var box = Nodes.getSceneBounds(card);
                    var shape = new ArrayList<String>();
                    shape.add(describe(box, box));
                    shape.add("padding " + card.getPadding());
                    for (Node row : card.lookupAll(".menu-item")) {
                        shape.add(row.getStyleClass() + " " + describe(Nodes.getSceneBounds(row), box) + " " + text(row)
                                + " " + row.getPseudoClassStates().stream().map(Object::toString).filter(STATES::contains).sorted().toList());
                    }
                    for (Node line : card.lookupAll(".separator")) {
                        shape.add("separator " + describe(Nodes.getSceneBounds(line), box));
                    }
                    assertEquals(stock, shape, what);
                    hide(control);
                });
            }
        }
    }

    // Under a root, a ComboBox shows the same list as in a window, with the same size and rows. The container has the
    // fill and shadow of the menu. The box keeps the focus because it would hide the list without it.
    @FxTest
    public void comboBoxListAsInItsWindow() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " ComboBox";
            var plain = (ComboBox<?>) control(platform, "ComboBox");
            FxTestToolkit.showScene(() -> {
                var pane = new Pane(plain);
                plain.relocate(100, 60);
                return new Scene(pane);
            }, 393, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(plain::show);
            FxTestToolkit.waitForEvents();
            var stock = FxTestToolkit.runAndWait(() -> {
                assertNotNull(window(plain), what + ": the stock window without a root");
                var shape = listShape(plain, true);
                plain.hide();
                return shape;
            });

            var combo = (ComboBox<?>) control(platform, "ComboBox");
            var page = page(combo, 100, 60);
            FxTestToolkit.runAndWait(() -> {
                combo.requestFocus();
                combo.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var list = list(combo);
                var menu = menu(page.root);
                assertSame(menu.getCard(), list.getParent(), what + ": the box's own list in the menu");
                assertEquals(stock, listShape(combo, false), what);
                assertEquals(Nodes.getSceneBounds(list), Nodes.getSceneBounds(menu.getCard()), what + ": the container is the list's");
                var surface = (Region) menu.lookup(".menu-surface");
                assertNotNull(surface.getEffect(), what + ": the shadow");
                assertFalse(surface.getBackground().getFills().isEmpty(), what + ": the fill");
                assertEquals(surface.getLayoutBounds(), menu.getCard().getLayoutBounds(), what + ": under the list");
                assertNull(list.getEffect(), what + ": no second shadow");
                assertTrue(list.getBackground() == null || list.getBackground().getFills().stream().allMatch(fill -> Color.TRANSPARENT.equals(fill.getFill())),
                        what + ": no second fill");
                assertSame(combo, page.scene.getFocusOwner(), what + ": the box keeps the focus");
                combo.hide();
                assertNull(menu(page.root), what + ": gone with the hide");
                assertSame(menu.getCard(), list.getParent(), what + ": the list stays the menu's");
            });
        }
    }

    // A box that shows before it has a skin gets the skin of the theme. The skin then shows the list in the menu, like
    // the constructor of the stock skin does with its window.
    @FxTest
    public void comboBoxSkinOnAShowingBox() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " ComboBox";
            var combo = (ComboBox<?>) control(platform, "ComboBox");
            FxTestToolkit.runAndWait(combo::show);
            var page = page(combo, 100, 60);
            FxTestToolkit.runAndWait(() -> {
                assertInstanceOf(ScrollingComboBoxSkin.class, combo.getSkin(), what);
                assertTrue(combo.isShowing(), what);
                var menu = menu(page.root);
                assertNotNull(menu, what + ": a menu in the scene");
                assertSame(menu.getCard(), list(combo).getParent(), what + ": the new skin's list in the menu");
                combo.hide();
                assertNull(menu(page.root), what + ": gone with the hide");
            });
        }
    }

    // A tap on a row picks it and closes the list. The list takes no focus, from the box, an editor or another control.
    @FxTest
    public void comboBoxTapPicksWithoutTheFocus() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (boolean editable : new boolean[]{false, true}) {
                var what = platform + (editable ? " editable" : "") + " ComboBox";
                @SuppressWarnings("unchecked")
                var combo = (ComboBox<String>) control(platform, "ComboBox");
                FxTestToolkit.runAndWait(() -> combo.setEditable(editable));
                var page = page(combo, 100, 60);
                var onArrow = FxTestToolkit.runAndWait(() -> sceneCenter(combo.lookup(".arrow-button")));
                touch(page.scene, platform.isIos(), onArrow, onArrow);
                FxTestToolkit.waitForEvents();
                var focused = FxTestToolkit.runAndWait(() -> {
                    assertTrue(combo.isShowing(), what + ": a tap on the arrow opens");
                    assertNotNull(menu(page.root), what + ": in the scene");
                    assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), what);
                    return page.scene.getFocusOwner();
                });
                var onRow = FxTestToolkit.runAndWait(() -> sceneCenter(cell(list(combo), 2)));
                touch(page.scene, platform.isIos(), onRow, onRow);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertEquals("Three", combo.getValue(), what + ": picked");
                    assertFalse(combo.isShowing(), what + ": closed by the pick");
                    assertNull(menu(page.root), what);
                    assertSame(focused, page.scene.getFocusOwner(), what + ": the focus stayed where it was");
                    assertFalse(list(combo).isFocused(), what);
                    if (editable) {
                        assertEquals("Three", combo.getEditor().getText(), what);
                        assertEquals(5, combo.getEditor().getCaretPosition(), what + ": the caret behind the picked text");
                    }
                });
            }
        }
    }

    // A list with more than ten rows opens at the selected item and is as tall as the room above the keyboard. A finger
    // that scrolls it picks nothing.
    @FxTest
    public void comboBoxListScrollsInItsRoom() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " ComboBox";
            var fired = new ArrayList<String>();
            var combo = (ComboBox<?>) tall(platform, "ComboBox", fired);
            var page = page(combo, 100, 60);
            FxTestToolkit.runAndWait(combo::show);
            FxTestToolkit.waitForEvents();
            var onRow = FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                assertTrue(card.getMinY() >= 0 && card.getMaxY() <= page.root.getHeight(), what + ": inside the root " + card);
                var selected = cell(list(combo), 20);
                assertEquals(card.getMinY() + card.getHeight() / 2, sceneCenter(selected).getY(), selected.getHeight(), what + ": opens on the selected item");
                return sceneCenter(selected);
            });
            FxTestToolkit.runAndWait(() -> {
                long[] nanos = {0};
                ((ScrollingListViewSkin<?>) list(combo).getSkin()).getScroller().nanoTime = () -> nanos[0];
                FakeTouch.press(page.scene, onRow.getX(), onRow.getY());
                for (int i = 1; i <= 10; i++) {
                    nanos[0] += TOUCH_NANOS;
                    FakeTouch.moveTo(page.scene, onRow.getX(), onRow.getY() - 10 * i);
                }
                // held still before the lift, which then flings nothing
                nanos[0] += 200_000_000;
                FakeTouch.release(page.scene, onRow.getX(), onRow.getY() - 100);
                assertTrue(sceneCenter(cell(list(combo), 20)).getY() < onRow.getY() - Gestures.TOUCH_SLOP, what + ": scrolled");
                assertTrue(combo.isShowing(), what + ": open after the drag");
                assertEquals(List.of(), fired, what + ": a drag picks nothing");
                page.root.setKeyboardOverlap(450, Duration.ZERO, null);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                assertTrue(card.getMinY() >= 0 && card.getMaxY() <= page.root.getHeight() - 450 + 0.5, what + ": above the keyboard " + card);
                assertEquals(card.getHeight(), list(combo).getHeight(), 0.5, what + ": the list is as tall as its room");
                page.root.setKeyboardOverlap(0, Duration.ZERO, null);
                combo.hide();
            });
        }
    }

    // A fling took the list past its end. A finger catches it there and picks nothing, and the next tap picks.
    @FxTest
    public void comboBoxListCaughtPastItsEndPicksNothing() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " ComboBox";
            var fired = new ArrayList<String>();
            var combo = (ComboBox<?>) tall(platform, "ComboBox", fired);
            var page = page(combo, 100, 60);
            FxTestToolkit.runAndWait(() -> {
                // the cells go past an end only with motion
                MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
                combo.show();
            });
            var menu = FxTestToolkit.runAndWait(() -> menu(page.root));
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !menu.lookup(".menu-surface").getParent().isCache()));
            FxTestToolkit.runAndWait(() -> {
                var list = list(combo);
                var scrolling = ((ScrollingListViewSkin<?>) list.getSkin()).getScroller();
                var onRow = sceneCenter(cell(list, 20));
                long[] nanos = {0};
                scrolling.nanoTime = () -> nanos[0];
                FakeTouch.press(page.scene, onRow.getX(), onRow.getY());
                var at = onRow;
                for (int i = 1; i <= 8; i++) {
                    nanos[0] += TOUCH_NANOS;
                    at = onRow.add(0, -24 * i);
                    FakeTouch.moveTo(page.scene, at.getX(), at.getY());
                }
                FakeTouch.release(page.scene, at.getX(), at.getY());
                var fling = scrolling.fling;
                assertEquals(Animation.Status.RUNNING, fling.getStatus(), what + ": flung toward the end");
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    assertTrue(t < seconds, what + ": reaches the end");
                    fling.interpolate(t / seconds);
                }
                var bounce = scrolling.bounce;
                assertEquals(Animation.Status.RUNNING, bounce.getStatus(), what + ": goes on past the end");
                // up to the turning point, where the cells stand still past the end
                double cycle = bounce.getCycleDuration().toSeconds();
                double s = 0.001;
                SpringTransitions.interpolate(bounce, s / cycle);
                while (Math.abs(bounce.getVelocity()) > 50) {
                    s += 0.001;
                    assertTrue(s < cycle, what + ": turns");
                    SpringTransitions.interpolate(bounce, s / cycle);
                }
                assertTrue(pastTheEdge(list.lookup(".sheet")) > 0, what + ": past the end at its turn");
                list.layout();
                var card = cardBounds(page.root);
                var onCell = new Point2D(onRow.getX(), card.getMinY() + card.getHeight() / 2);
                FakeTouch.tap(page.scene, onCell.getX(), onCell.getY());
                assertTrue(combo.isShowing(), what + ": open after the catch");
                assertEquals(List.of(), fired, what + ": the catch picks nothing");

                // back at the end
                SpringTransitions.interpolate(bounce, 1);
                bounce.stop();
                assertEquals(0, pastTheEdge(list.lookup(".sheet")), 0, what + ": back at the end");
                FakeTouch.tap(page.scene, onCell.getX(), onCell.getY());
                assertEquals(1, fired.size(), what + ": picked by the next tap");
                assertFalse(combo.isShowing(), what + ": closed by the pick");
                MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
            });
            FxTestToolkit.waitForEvents();
        }
    }

    // PopupsTest.comboBoxKeepsItsWidthWhenItOpens for a list in the scene, which must not change the width of the box
    @FxTest
    public void comboBoxKeepsItsWidthWhenItOpens() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            // a row much wider than the box, and rows about as wide as it
            for (var items : List.of(List.of("Buttons", "Navigation", "A page with a much longer name"), List.of("Apple", "Banana", "Cherry"), List.of("longest"))) {
                // the last case makes the box as wide as its longest item in both themes, so the rows of the list count
                boolean longest = items.size() == 1;
                var combo = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new ComboBox<String>();
                    created.getItems().addAll(longest ? List.of("Buttons", "Navigation", "A page with a much longer name") : items);
                    created.getSelectionModel().select(1);
                    created.setStyle(longest ? "-mobile-sizing-strategy: widest" : null);
                    return created;
                });
                FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new VBox(combo))), 393, 600);
                FxTestToolkit.waitForEvents();
                var what = platform + " " + items;
                double closed = FxTestToolkit.runAndWait(combo::getWidth);
                FxTestToolkit.runAndWait(combo::show);
                FxTestToolkit.waitForEvents();
                // the box is measured again at its next layout, as after a pick
                FxTestToolkit.runAndWait(combo::requestLayout);
                FxTestToolkit.waitForEvents();
                double open = FxTestToolkit.runAndWait(combo::getWidth);
                assertNotNull(FxTestToolkit.runAndWait(() -> menu(MobileRoot.of(combo))), what + ": in the scene");
                // UIMenu is at most 300 pt wide, so the list can be narrower than a box with a longer item
                assertTrue(longest || FxTestToolkit.runAndWait(() -> list(combo).getWidth()) >= closed, what + " a list as wide as the box or wider");
                FxTestToolkit.runAndWait(combo::hide);
                FxTestToolkit.runAndWait(combo::requestLayout);
                FxTestToolkit.waitForEvents();
                assertEquals(closed, open, 1E-6, what + " open");
                assertEquals(closed, FxTestToolkit.runAndWait(combo::getWidth), 1E-6, what + " closed again");
            }
        }
    }

    // A box that moves out of its root shows the same list or calendar in the stock window. Back under the root, it
    // shows in the scene again. The order does not matter.
    @FxTest
    public void listAndCalendarMoveBetweenTheSceneAndTheirWindow() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : List.of("ComboBox", "ComboBox window first", "DatePicker", "DatePicker window first")) {
                if (platform.isAndroid() && kind.startsWith("DatePicker")) {
                    continue;
                }
                boolean windowFirst = kind.endsWith("window first");
                var what = platform + " " + kind;
                var combo = (ComboBoxBase<?>) control(platform, kind.split(" ")[0]);
                var plain = FxTestToolkit.runAndWait(() -> new VBox());
                var rooted = FxTestToolkit.runAndWait(() -> new VBox());
                var root = FxTestToolkit.runAndWait(() -> new MobileRoot(rooted));
                FxTestToolkit.showScene(() -> {
                    var both = new VBox(plain, root);
                    VBox.setVgrow(root, Priority.ALWAYS);
                    (windowFirst ? plain : rooted).getChildren().add(combo);
                    return new Scene(both);
                }, 393, 700);
                FxTestToolkit.waitForEvents();
                var steps = windowFirst ? List.of(plain, rooted, plain, rooted) : List.of(rooted, plain, rooted);
                for (int i = 0; i < steps.size(); i++) {
                    var parent = steps.get(i);
                    var step = what + " step " + i;
                    FxTestToolkit.runAndWait(() -> {
                        if (combo.getParent() != parent) {
                            parent.getChildren().add(combo);
                        }
                    });
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(combo::show);
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        var list = (Region) (combo.getSkin() instanceof DatePickerSkin skin ? skin.getPopupContent() : list((ComboBox<?>) combo));
                        assertTrue(combo.isShowing(), step);
                        assertEquals(parent == plain, window(combo) != null && window(combo).isShowing(), step + ": a window only without a root");
                        assertEquals(parent == rooted, menu(root) != null, step + ": on the menu layer only under a root");
                        assertSame(parent == plain ? window(combo).getScene() : root.getScene(), list.getScene(), step + ": it shows there");
                        assertTrue(list.getWidth() >= combo.getWidth() && list.getHeight() > 2 * combo.getHeight(), step + ": laid out " + list.getLayoutBounds());
                        assertTrue(list.lookupAll(combo instanceof ComboBox ? ".list-cell:filled" : ".day").size() >= 4, step + ": its rows or days");
                        combo.hide();
                        assertFalse(combo.isShowing(), step);
                    });
                    FxTestToolkit.waitForEvents();
                }
            }
        }
    }

    // Under a root, a DatePicker shows the same calendar as in a window, with the same size and place, but with the
    // fill and shadow of the menu. A chevron keeps it open, and a pick sets the date and closes it. The focus stays
    // where it was.
    @FxTest
    public void datePickerCalendarAsInItsWindow() throws Exception {
        for (MobileOs platform : CALENDAR_IN_MENU) {
            var what = platform + " DatePicker";
            var plain = (DatePicker) control(platform, "DatePicker");
            FxTestToolkit.showScene(() -> {
                var pane = new Pane(plain);
                plain.relocate(20, 60);
                return new Scene(pane);
            }, 393, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(plain::show);
            FxTestToolkit.waitForEvents();
            var stock = FxTestToolkit.runAndWait(() -> {
                var calendar = window(plain).getSkin().getNode();
                var shape = describe(calendar.localToScreen(calendar.getLayoutBounds()), plain.localToScreen(plain.getLayoutBounds()));
                plain.hide();
                return shape;
            });

            var date = (DatePicker) control(platform, "DatePicker");
            var page = page(date, 20, 60);
            var other = FxTestToolkit.runAndWait(() -> {
                var created = new ToggleButton("Other");
                page.content.getChildren().add(created);
                created.relocate(20, 600);
                created.requestFocus();
                return created;
            });
            FxTestToolkit.runAndWait(date::show);
            FxTestToolkit.waitForEvents();
            var calendar = FxTestToolkit.runAndWait(() -> {
                var menu = menu(page.root);
                var shown = (CalendarView) menu.getCard().lookup(".calendar-view");
                assertSame(menu.getCard(), shown.getParent(), what + ": the picker's calendar in the menu");
                assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), what + ": no window");
                assertEquals(stock, describe(Nodes.getSceneBounds(shown), Nodes.getSceneBounds(date)), what);
                assertEquals(LocalDate.of(2026, 10, 12), shown.getValue(), what);
                var surface = (Region) menu.lookup(".menu-surface");
                assertNotNull(surface.getEffect(), what + ": the shadow");
                assertFalse(surface.getBackground().getFills().isEmpty(), what + ": the fill");
                assertEquals(surface.getLayoutBounds(), menu.getCard().getLayoutBounds(), what + ": under the calendar");
                assertNull(shown.getEffect(), what + ": no second shadow");
                assertTrue(shown.getBackground() == null || shown.getBackground().getFills().stream().allMatch(fill -> Color.TRANSPARENT.equals(fill.getFill())),
                        what + ": no second fill");
                assertSame(other, page.scene.getFocusOwner(), what + ": the calendar takes no focus");
                return shown;
            });
            var onNext = FxTestToolkit.runAndWait(() -> sceneCenter(calendar.lookup(".next")));
            touch(page.scene, platform.isIos(), onNext, onNext);
            FxTestToolkit.waitForEvents();
            var onDay = FxTestToolkit.runAndWait(() -> {
                assertTrue(date.isShowing(), what + ": a chevron keeps it open");
                assertSame(other, page.scene.getFocusOwner(), what + ": nor does its chevron");
                return sceneCenter(CalendarViewTest.day(calendar, 20));
            });
            touch(page.scene, platform.isIos(), onDay, onDay);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(LocalDate.of(2026, 11, 20), date.getValue(), what + ": picked");
                assertFalse(date.isShowing(), what + ": a pick closes it");
                assertNull(menu(page.root), what);
                assertSame(other, page.scene.getFocusOwner(), what + ": the focus stayed where it was");
            });
        }
    }

    // A calendar cannot shrink in height. Without room above or below its field, it keeps its height and covers the
    // field, inside the root and above the keyboard. In a narrow root, its days shrink to the width of the root without
    // the margins. A picker with a day cell factory keeps the stock calendar in a window.
    @FxTest
    public void datePickerCalendarKeepsItsHeight() throws Exception {
        for (MobileOs platform : CALENDAR_IN_MENU) {
            var what = platform + " DatePicker";
            var date = (DatePicker) control(platform, "DatePicker");
            var page = page(date, 20, 250);
            FxTestToolkit.runAndWait(() -> {
                page.root.setKeyboardOverlap(300, Duration.ZERO, null);
                date.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                var box = Nodes.getSceneBounds(date);
                var calendar = (CalendarView) menu(page.root).getCard().lookup(".calendar-view");
                assertTrue(calendar.prefHeight(-1) > 250 && calendar.prefHeight(-1) <= 400, what + ": no room above or below, but in the area " + calendar.prefHeight(-1));
                assertEquals(calendar.prefHeight(-1), card.getHeight(), 1, what + ": keeps its height");
                assertTrue(card.getMinY() >= 0 && card.getMaxY() <= 400, what + ": inside the root above the keyboard " + card);
                assertTrue(card.getMinY() < box.getMaxY() && card.getMaxY() > box.getMinY(), what + ": over its field " + card);
                page.root.setKeyboardOverlap(0, Duration.ZERO, null);
                date.hide();
            });

            var narrow = (DatePicker) control(platform, "DatePicker");
            FxTestToolkit.showScene(() -> new Scene(new MobileRoot(new Pane(narrow))), 280, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(narrow::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var root = MobileRoot.of(narrow);
                var card = cardBounds(root);
                var calendar = (CalendarView) menu(root).getCard().lookup(".calendar-view");
                assertTrue(calendar.prefWidth(-1) > root.getWidth() - 16, what + ": wider than the root " + calendar.prefWidth(-1) + " in " + root.getWidth());
                assertEquals(8, card.getMinX(), 0.5, what + ": inside the margins");
                assertEquals(root.getWidth() - 8, card.getMaxX(), 0.5, what);
                assertEquals(card.getWidth(), calendar.getWidth(), 0.5, what + ": its days shrink");
                assertEquals(calendar.prefHeight(calendar.getWidth()), card.getHeight(), 1, what + ": as tall as it asks for at that width");
                narrow.hide();
            });

            var factory = (DatePicker) control(platform, "DatePicker");
            var factoryPage = page(factory, 20, 60);
            FxTestToolkit.runAndWait(() -> {
                factory.setDayCellFactory(picker -> new DateCell());
                factory.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(factory.isShowing(), what);
                assertNull(menu(factoryPage.root), what + ": the stock calendar is not in the scene");
                assertTrue(window(factory) != null && window(factory).isShowing(), what + ": but in its window");
                factory.hide();
            });
        }
    }

    // The keyboard stays and the calendar is above it. The dialog on Android hides the keyboard (DatePickerDialogTest).
    @FxTest
    public void calendarStaysAboveTheKeyboard() throws Exception {
        for (MobileOs platform : CALENDAR_IN_MENU) {
            var what = platform + " DatePicker";
            var date = (DatePicker) control(platform, "DatePicker");
            var page = page(date, 20, 200);
            var withoutKeyboard = new ArrayList<Node>();
            FxTestToolkit.runAndWait(() -> {
                // same as the host on a phone, where the keyboard closes for the node
                SystemServices.setOnHideKeyboard(node -> {
                    withoutKeyboard.add(node);
                    page.root.setKeyboardOverlap(0, Duration.ZERO, null);
                });
                date.requestFocus();
                page.root.setKeyboardOverlap(300, Duration.ZERO, null);
                date.show();
            });
            try {
                FxTestToolkit.waitForEvents();
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    var box = Nodes.getSceneBounds(date);
                    assertTrue(date.isShowing(), what + ": open");
                    assertSame(date, page.scene.getFocusOwner(), what + ": the field keeps the focus");
                    if (platform.isAndroid()) {
                        assertEquals(List.of(date), withoutKeyboard, what + ": the keyboard goes for the field");
                        assertEquals(box.getMaxY(), card.getMinY(), 1, what + ": below its field, where the keyboard was " + card);
                        assertTrue(card.getMaxY() > 400 && card.getMaxY() <= page.root.getHeight(), what + ": whole in the root " + card);
                    } else {
                        assertEquals(List.of(), withoutKeyboard, what + ": the keyboard stays");
                        assertTrue(card.getMinY() >= 0 && card.getMaxY() <= 400, what + ": above the keyboard " + card);
                    }
                    page.root.setKeyboardOverlap(0, Duration.ZERO, null);
                    date.hide();
                });
            } finally {
                FxTestToolkit.runAndWait(() -> SystemServices.setOnHideKeyboard(null));
            }
        }
    }

    // A long press on a control with a ContextMenu opens it once in the scene at the finger, even if glass requests it
    // as well. The lift fires nothing. A tap fires the control and opens nothing. A text field uses the long press for
    // its edit menu.
    @FxTest
    public void longPressOpensAControlsContextMenu() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " long press";
            var haptics = new ArrayList<MobileTheme.Haptic>();
            var events = new ArrayList<String>();
            var fired = new ArrayList<String>();
            var button = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                var created = new Button("Held");
                created.setContextMenu(contextMenu(events, fired));
                created.setOnAction(event -> fired.add("action"));
                return created;
            });
            var page = page(button, 100, 300);
            var at = FxTestToolkit.runAndWait(() -> sceneCenter(button));
            touch(page.scene, platform.isIos(), at, at);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of("action"), fired, what + ": a tap fires the button");
                assertNull(menu(page.root), what + ": and opens no menu");
                fired.clear();
                SystemServices.setOnPlayHaptic(haptics::add);
                FakeTouch.press(page.scene, at.getX(), at.getY());
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu(page.root) != null));
            FxTestToolkit.runAndWait(() -> {
                SystemServices.setOnPlayHaptic(null);
                // the haptic of UIContextMenuInteraction and of a long click on a View
                assertEquals(List.of(MobileTheme.Haptic.LONG_PRESS), haptics, what);
                assertEquals(List.of("showing", "shown"), events, what);
                assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), what + ": no window");
                var card = cardBounds(page.root);
                if (platform.isIos()) {
                    var preview = page.root.sceneToLocal(Nodes.getSceneBounds(preview(page.root)));
                    assertEquals(preview.getMaxY() + 8, card.getMinY(), 1, what + ": below the lifted preview");
                } else {
                    assertEquals(at.getX(), card.getMinX(), 1, what + ": from the finger");
                    assertEquals(at.getY(), card.getMinY(), 1, what + ": down in the upper half");
                }
                assertFalse(button.isArmed(), what + ": the button lets go");
                // the request that glass sends for the same touch
                request(button, at);
                assertEquals(List.of("showing", "shown"), events, what + ": once");
                FakeTouch.release(page.scene, at.getX(), at.getY());
                assertEquals(List.of(), fired, what + ": the lift fires nothing");
                assertNotNull(menu(page.root), what + ": and leaves the menu open");
                assertTrue(page.root.back(), what);
                // a right click after it asks as before
                request(button, at);
                assertEquals(List.of("showing", "shown", "hiding", "hidden", "showing", "shown"), events, what + ": the next request shows it again");
                assertTrue(page.root.back(), what);
            });

            var field = FxTestToolkit.runAndWait(() -> {
                var created = new TextField("Text");
                created.setContextMenu(contextMenu(events, fired));
                return created;
            });
            var fieldPage = page(field, 100, 300);
            FxTestToolkit.runAndWait(() -> {
                assertSame(button, page.root.findContextMenuOwner(button), what);
                assertNull(fieldPage.root.findContextMenuOwner(field.lookup(".text")), what + ": a text field's long press is its own");
            });
        }
    }

    // On iOS a long press lifts a picture of the control, or a preview of the app, over the blurred page. The place of
    // the control stays empty, and the menu opens below the preview. The blur is cached. On Android the menu opens over
    // the unchanged page. A tap beside the menu and a chosen row both close it and restore the page.
    @FxTest
    public void longPressLiftsTheControlOnIos() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (boolean custom : new boolean[]{false, true}) {
                var what = platform + (custom ? " app's preview" : " picture");
                var fired = new ArrayList<String>();
                var own = FxTestToolkit.runAndWait(() -> new Label("Preview"));
                var button = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var created = new Button("Held");
                    created.setContextMenu(contextMenu(new ArrayList<>(), fired));
                    Menus.setPreview(created, custom ? own : null);
                    return created;
                });
                var page = page(button, 100, 300);
                var at = FxTestToolkit.runAndWait(() -> sceneCenter(button));
                var beside = new Point2D(380, 690);
                for (boolean picks : new boolean[]{false, true}) {
                    var how = what + (picks ? ", a row" : ", beside");
                    FxTestToolkit.runAndWait(() -> {
                        button.requestFocus();
                        FakeTouch.press(page.scene, at.getX(), at.getY());
                    });
                    FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu(page.root) != null));
                    FxTestToolkit.runAndWait(() -> FakeTouch.release(page.scene, at.getX(), at.getY()));
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        boolean ios = platform.isIos();
                        var preview = preview(page.root);
                        assertEquals(ios, preview != null, how + ": a preview on iOS only");
                        assertSame(button, page.scene.getFocusOwner(), how + ": the control keeps its focus");
                        assertEquals(ios ? 0 : 1, button.getOpacity(), 0, how + ": in place of the control");
                        assertEquals(ios, page.content.getEffect() instanceof GaussianBlur, how + ": the page blurs");
                        assertEquals(ios, page.content.isCache(), how + ": once");
                        if (ios) {
                            assertEquals(ContextMenuLift.BLUR_RADIUS, blurRadius(page.content), 0, how + ": at once without motion");
                            var shown = preview.getChildrenUnmodifiable().get(0);
                            assertTrue(custom ? shown == own : shown instanceof ImageView, how);
                            assertTrue(preview.isCache(), how + ": with its shadow cached");
                            assertEquals(custom ? 1 : ContextMenuLift.LIFT_SCALE, preview.getScaleX(), 1e-9, how + ": lifted");
                            var lifted = Nodes.getSceneBounds(preview);
                            var control = Nodes.getSceneBounds(button);
                            assertEquals(control.getCenterX(), lifted.getCenterX(), 1, how + ": over the control");
                            assertEquals(control.getCenterY(), lifted.getCenterY(), 1, how);
                            assertTrue(cardBounds(page.root).getMinY() > lifted.getMaxY(), how + ": the menu below it");
                        }
                    });
                    var onShare = FxTestToolkit.runAndWait(() -> sceneCenter(rows(page.root).get(1)));
                    touch(page.scene, platform.isIos(), picks ? onShare : beside, picks ? onShare : beside);
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        assertNull(menu(page.root), how + ": closes");
                        assertEquals(picks ? List.of("Share") : List.of(), fired, how);
                        assertEquals(1, button.getOpacity(), 0, how + ": the control is back");
                        assertSame(button, page.scene.getFocusOwner(), how + ": with its focus");
                        assertNull(page.content.getEffect(), how + ": without the blur");
                        assertFalse(page.content.isCache(), how + ": and the cache");
                        assertTrue(button.getTransforms().isEmpty(), how + ": at its size");
                        var rest = button.getTextFill();
                        button.arm();
                        button.applyCss();
                        assertEquals(platform.isIos(), !rest.equals(button.getTextFill()),
                                how + ": its pressed color again on iOS");
                        button.disarm();
                        button.applyCss();
                        assertTrue(!custom || own.getParent() == null, how + ": the app's preview leaves");
                        fired.clear();
                    });
                }
            }
        }
    }

    // A preview of the app that is wider than the root, on a control near the edge. It is as wide as the root and stays
    // inside, with the menu below it.
    @FxTest
    public void wideLiftedPreviewStaysInTheRoot() throws Exception {
        var own = FxTestToolkit.runAndWait(() -> {
            var created = new Region();
            created.setPrefSize(420, 80);
            return created;
        });
        var button = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            var created = new Button("Held");
            created.setContextMenu(contextMenu(new ArrayList<>(), new ArrayList<>()));
            Menus.setPreview(created, own);
            return created;
        });
        var page = page(button, 8, 300);
        var at = FxTestToolkit.runAndWait(() -> sceneCenter(button));
        FxTestToolkit.runAndWait(() -> FakeTouch.press(page.scene, at.getX(), at.getY()));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu(page.root) != null));
        FxTestToolkit.runAndWait(() -> FakeTouch.release(page.scene, at.getX(), at.getY()));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var lifted = page.root.sceneToLocal(Nodes.getSceneBounds(preview(page.root)));
            assertEquals(0, lifted.getMinX(), 1, "at the root's leading edge");
            assertEquals(page.root.getWidth(), lifted.getWidth(), 1, "as wide as the root");
            var card = cardBounds(page.root);
            assertTrue(card.getMinY() > lifted.getMaxY(), "the menu below it");
            assertTrue(card.getMinX() >= 7 && card.getMaxX() <= page.root.getWidth() - 7, "inside the root's margins");
        });
    }

    // With motion on iOS, the control shrinks while the finger rests, and the page blurs as it dims. After the menu
    // closes, the preview springs back into place while the blur and the dim fade, and then the page drops the blur. On
    // Android the control does not change.
    @FxTest
    public void liftedPreviewGoesBackBeforeThePageClears() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " motion";
            var button = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                var created = new Button("Held");
                created.setContextMenu(contextMenu(new ArrayList<>(), new ArrayList<>()));
                return created;
            });
            var page = page(button, 100, 300);
            var at = FxTestToolkit.runAndWait(() -> sceneCenter(button));
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
                FakeTouch.press(page.scene, at.getX(), at.getY());
                assertEquals(platform.isIos() ? 1 : 0, button.getTransforms().size(), what + ": shrinks on iOS");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu(page.root) != null));
            // lifted, once the spring is past its start
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> preview(page.root) == null
                    || preview(page.root).getScaleX() > 1));
            FxTestToolkit.runAndWait(() -> {
                assertTrue(button.getTransforms().isEmpty(), what + ": the preview takes over");
                if (platform.isIos()) {
                    double radius = blurRadius(page.content);
                    assertTrue(radius > 0 && radius < ContextMenuLift.BLUR_RADIUS, what + ": blurs as it dims, " + radius);
                    FxTestToolkit.waitForIdle();
                    assertEquals(ContextMenuLift.BLUR_RADIUS, blurRadius(page.content), 0, what + ": at rest");
                }
                FakeTouch.release(page.scene, at.getX(), at.getY());
                assertTrue(page.root.back(), what);
                if (platform.isIos()) {
                    assertNotNull(preview(page.root), what + ": goes back");
                    assertTrue(page.content.getEffect() instanceof GaussianBlur, what + ": over the blurred page");
                    assertEquals(0, button.getOpacity(), 0, what);
                    FxTestToolkit.advance(Duration.millis(100));
                    double radius = blurRadius(page.content);
                    assertTrue(radius > 0 && radius < ContextMenuLift.BLUR_RADIUS, what + ": clears as it brightens, " + radius);
                }
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu(page.root) == null));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(1, button.getOpacity(), 0, what + ": the control is back, without the fade of its press");
                assertNull(page.content.getEffect(), what + ": without the blur");
                assertFalse(page.content.isCache(), what + ": and the cache");
            });
        }
    }

    // A request on a control with a ContextMenu shows the items in the scene, at the point of the request and without a
    // window. The handlers onShowing, onShown, onHiding, and onHidden of the menu run in this order. Back, a chosen
    // row, and removing the control from the scene close the menu. Without a root the stock window shows.
    @FxTest
    public void contextMenuOfAControlShowsInTheScene() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " ContextMenu";
            var events = new ArrayList<String>();
            var fired = new ArrayList<String>();
            var menu = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                return contextMenu(events, fired);
            });
            var button = FxTestToolkit.runAndWait(() -> {
                var created = new Button("Held");
                created.setContextMenu(menu);
                return created;
            });
            var page = page(button, 100, 300);
            var at = FxTestToolkit.runAndWait(() -> sceneCenter(button));
            FxTestToolkit.runAndWait(() -> {
                request(button, at);
                assertEquals(List.of("showing", "shown"), events, what);
                assertFalse(menu.isShowing(), what + ": its window does not show");
                assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), what + ": no window");
                assertNotNull(menu(page.root), what + ": on the menu layer");
                assertEquals(List.of("Copy", "Share", "Delete"), rows(page.root).stream().map(SceneMenuTest::text).toList(), what);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                assertEquals(at.getX(), card.getMinX(), 1, what + ": from the request's point");
                assertEquals(at.getY(), card.getMinY(), 1, what + ": down in the upper half");
                assertTrue(page.root.back(), what + ": back takes it");
                assertNull(menu(page.root), what);
                assertEquals(List.of("showing", "shown", "hiding", "hidden"), events, what);
                events.clear();
                request(button, at);
            });
            FxTestToolkit.waitForEvents();
            var onShare = FxTestToolkit.runAndWait(() -> sceneCenter(rows(page.root).get(1)));
            touch(page.scene, platform.isIos(), onShare, onShare);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of("Share"), fired, what + ": a row fires its item once");
                assertNull(menu(page.root), what + ": and closes the menu");
                assertEquals(List.of("showing", "shown", "hiding", "hidden"), events, what);
                events.clear();

                // in the lower half it opens upward, and a press beside it only closes it
                button.relocate(100, 600);
            });
            FxTestToolkit.waitForEvents();
            var low = FxTestToolkit.runAndWait(() -> sceneCenter(button));
            FxTestToolkit.runAndWait(() -> request(button, low));
            FxTestToolkit.waitForEvents();
            var beside = FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                assertEquals(low.getY(), card.getMaxY(), 1, what + ": up in the lower half");
                return new Point2D(card.getMaxX() + 10, card.getMinY() - 10);
            });
            touch(page.scene, platform.isIos(), beside, beside);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertNull(menu(page.root), what + ": closed by the press beside it");
                assertEquals(List.of("showing", "shown", "hiding", "hidden"), events, what);
                events.clear();

                // shown again while it is on its way out: hidden before the next showing
                MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
                request(button, low);
                assertTrue(page.root.back(), what);
                assertEquals(List.of("showing", "shown", "hiding"), events, what + ": still fading");
                request(button, low);
                assertEquals(List.of("showing", "shown", "hiding", "hidden", "showing", "shown"), events, what);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                events.clear();
                page.content.getChildren().remove(button);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertNull(menu(page.root), what + ": gone with its control");
                assertEquals(List.of("hiding", "hidden"), events, what);
                events.clear();
            });

            // a text field keeps the request for its edit menu
            var field = FxTestToolkit.runAndWait(() -> {
                var created = new TextField("Text");
                created.setContextMenu(menu);
                page.content.getChildren().add(created);
                created.relocate(100, 100);
                return created;
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                request(field, sceneCenter(field));
                assertNull(menu(page.root), what + ": not a text field's");
                assertEquals(List.of(), events, what);
            });

            var plain = FxTestToolkit.runAndWait(() -> {
                var created = new Button("Held");
                created.setContextMenu(menu);
                return created;
            });
            FxTestToolkit.showScene(() -> new Scene(new VBox(plain)), 393, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> request(plain, sceneCenter(plain)));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(menu.isShowing(), what + ": the stock window without a root");
                menu.hide();
            });
        }
    }

    // The replacement for menu.show(node, x, y). It takes any node below a root and a point in the scene. An empty menu
    // shows nothing, like the stock one. Without a root the stock window shows.
    @FxTest
    public void appShowsAContextMenuInTheScene() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " SceneMenu.show";
            var events = new ArrayList<String>();
            var fired = new ArrayList<String>();
            var menu = FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                return contextMenu(events, fired);
            });
            var holder = FxTestToolkit.runAndWait(() -> new ToggleButton("Row"));
            var page = page(holder, 100, 60);
            FxTestToolkit.runAndWait(() -> {
                // a node that is no control
                var node = holder.lookup(".text");
                SceneMenu.show(menu, node, 90, 200);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                assertEquals(90, card.getMinX(), 0.5, what + ": at the point");
                assertEquals(200, card.getMinY(), 0.5, what);
                assertEquals(List.of("showing", "shown"), events, what);
                assertFalse(menu.isShowing(), what + ": no window");
                // follows its node, as a page that scrolls
                holder.relocate(120, 100);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                assertEquals(110, card.getMinX(), 0.5, what + ": follows its node");
                assertEquals(240, card.getMinY(), 0.5, what);
                assertTrue(page.root.back(), what);
                events.clear();

                SceneMenu.show(new ContextMenu(), holder, 150, 200);
                assertNull(menu(page.root), what + ": nothing for a menu without items");
            });

            var plain = FxTestToolkit.runAndWait(() -> new ToggleButton("Row"));
            FxTestToolkit.showScene(() -> new Scene(new VBox(plain)), 393, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> SceneMenu.show(menu, plain, 20, 30));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(menu.isShowing(), what + ": the stock window without a root");
                assertEquals(List.of("showing", "shown"), events, what);
                menu.hide();
            });
        }
    }

    // A ContextMenu that an app shows at a node lines up with it like the menu of a MenuButton. For a node in the
    // trailing half, UIMenu ends at the trailing edge of the node. The Material menu starts at the leading edge of the
    // node. Without a root the stock window shows below the node.
    @FxTest
    public void appShowsAContextMenuAtANode() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var what = platform + " Menus.show at a node";
            var events = new ArrayList<String>();
            var menu = FxTestToolkit.runAndWait(() -> contextMenu(events, new ArrayList<>()));
            var button = (MenuButton) control(platform, "MenuButton");
            var page = page(button, 240, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            var own = FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                button.hide();
                return card;
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> Menus.show(menu, button));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var box = page.root.sceneToLocal(Nodes.getSceneBounds(button));
                var card = cardBounds(page.root);
                if (platform.isIos()) {
                    assertEquals(box.getMaxX(), card.getMaxX(), 0.5, what + ": ends at its trailing edge");
                    assertEquals(own.getMaxX(), card.getMaxX(), 0.5, what + ": as a MenuButton's");
                } else {
                    assertEquals(box.getMinX(), card.getMinX(), 0.5, what + ": starts at its leading edge");
                    assertEquals(own.getMinX(), card.getMinX(), 0.5, what + ": as a MenuButton's");
                }
                assertEquals(own.getMinY(), card.getMinY(), 0.5, what + ": as a MenuButton's");
                assertEquals(List.of("showing", "shown"), events, what);
                assertFalse(menu.isShowing(), what + ": no window");
                assertTrue(page.root.back(), what);
                events.clear();
            });

            var plain = FxTestToolkit.runAndWait(() -> new ToggleButton("Row"));
            FxTestToolkit.showScene(() -> new Scene(new VBox(plain)), 393, 700);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> Menus.show(menu, plain));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(menu.isShowing(), what + ": the stock window without a root");
                assertEquals(List.of("showing", "shown"), events, what);
                menu.hide();
            });
        }
    }

    // a ContextMenu of an app gives its style classes to the card, so one menu can look different
    @FxTest
    public void contextMenuStyleClassesGoToTheCard() throws Exception {
        var menu = FxTestToolkit.runAndWait(() -> {
            var compact = contextMenu(new ArrayList<>(), new ArrayList<>());
            compact.getStyleClass().add("compact");
            return compact;
        });
        var button = (MenuButton) control(MobileOs.IOS, "MenuButton");
        var page = page(button, 100, 60);
        FxTestToolkit.runAndWait(() -> Menus.show(menu, button));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(menu(page.root).getCard(), page.root.lookup(".context-menu.compact"));
            assertTrue(page.root.back());
            button.show();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertNull(page.root.lookup(".context-menu.compact"), "not on a MenuButton's own menu"));
    }

    // a showing menu neither lays out nor restyles the page or another layer, on real pulses
    @FxTest
    public void menuNeverLaysOutOrRestylesThePageOrAnotherLayer() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                var what = platform + " " + kind;
                // a list that scrolls, so the finger that leaves its row picks none
                var control = kind.equals("ComboBox") ? tall(platform, kind, new ArrayList<>()) : control(platform, kind);
                var page = page(control, 100, 60);
                var other = FxTestToolkit.runAndWait(CountingRegion::new);
                FxTestToolkit.runAndWait(() -> page.root.show(Layer.POPOVER, other));
                FxTestToolkit.waitForEvents();
                // a positive control: both count
                int layouts = page.content.layouts;
                int styled = page.counted.styled;
                FxTestToolkit.runAndWait(() -> {
                    page.content.requestLayout();
                    page.counted.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true);
                });
                FxTestToolkit.waitForEvents();
                assertTrue(page.content.layouts > layouts && page.counted.styled > styled, what + ": the counters count");
                layouts = page.content.layouts;
                styled = page.counted.styled;
                int otherLayouts = other.layouts;
                int otherStyled = other.styled;
                int rootLayouts = page.root.layouts;
                // The :showing state restyles a DatePicker without a layout. This includes the compact date of the iOS
                // theme without an arrow, where the stock skin rounded the padding after each CSS pass.
                boolean restyleLaysOut = false;
                if (kind.equals("DatePicker")) {
                    for (boolean state : new boolean[]{true, false}) {
                        FxTestToolkit.runAndWait(() -> control.pseudoClassStateChanged(PseudoClass.getPseudoClass("showing"), state));
                        FxTestToolkit.waitForEvents();
                    }
                    restyleLaysOut = page.content.layouts > layouts;
                    assertFalse(restyleLaysOut, what + ": its own restyle lays out nothing");
                    assertEquals(styled, page.counted.styled, what);
                    layouts = page.content.layouts;
                    rootLayouts = page.root.layouts;
                }

                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                var row = FxTestToolkit.runAndWait(() -> rows(page.root).get(1));
                var onRow = FxTestToolkit.runAndWait(() -> sceneCenter(row));
                FxTestToolkit.runAndWait(() -> FakeTouch.press(page.scene, onRow.getX(), onRow.getY()));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), what + ": the row under the finger");
                    // the container and its shadow are a separate cached node, and a lit row is not part of it
                    var surface = menu(page.root).lookup(".menu-surface");
                    assertTrue(surface.isCache(), what + ": the shadow stays cached");
                    assertEquals(CacheHint.SPEED, surface.getCacheHint(), what);
                    assertNotNull(surface.getEffect(), what + ": the shadow");
                    assertFalse(((Region) surface).getBackground().getFills().isEmpty(), what + ": the fill");
                    var card = menu(page.root).getCard();
                    assertNull(card.getEffect(), what + ": no shadow on the rows' container");
                    assertFalse(card.isCache(), what + ": not cached at rest");
                    assertFalse(surface.getParent().isCache(), what + ": not cached at rest");
                    assertFalse(isInside(row, surface), what);
                    // off the row and beside the menu, where the lift picks nothing
                    for (int i = 1; i <= 30; i++) {
                        FakeTouch.moveTo(page.scene, onRow.getX(), onRow.getY() + 10 * i);
                    }
                    FakeTouch.release(page.scene, onRow.getX(), onRow.getY() + 300);
                    assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), what);
                    assertTrue(isShowing(control), what);
                });
                FxTestToolkit.waitForEvents();
                var menu = FxTestToolkit.runAndWait(() -> menu(page.root));
                FxTestToolkit.runAndWait(() -> hide(control));
                FxTestToolkit.waitForEvents();

                if (!restyleLaysOut) {
                    assertEquals(layouts, page.content.layouts, what + ": the page was not laid out");
                    assertEquals(rootLayouts, page.root.layouts, what + ": the root was not laid out");
                }
                assertEquals(styled, page.counted.styled, what + ": no CSS pass over the page");
                assertEquals(otherLayouts, other.layouts, what + ": the other layer was not laid out");
                assertEquals(otherStyled, other.styled, what + ": no CSS pass over the other layer");

                // a closed menu has no listeners, but a control that moves asks a showing menu for a layout
                FxTestToolkit.runAndWait(() -> {
                    assertNull(menu.getParent(), what);
                    menu.layout();
                    assertFalse(menu.isNeedsLayout(), what);
                    control.relocate(120, 90);
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    control.getLocalToSceneTransform();
                    assertFalse(menu.isNeedsLayout(), what + ": no listener on the control after the hide");
                    page.root.hide(Layer.POPOVER, other);
                });
            }
        }
    }

    // UIMenu covers the capsule that the iOS theme draws 5 pt inside the control. It opens down from the top of the
    // capsule in the upper half of the root and up from the bottom in the lower half. The Material menu opens below the
    // control, or above it without room. Both follow the control and stay 8 px from the sides of the root, inside the
    // safe area, and above the keyboard.
    @FxTest
    public void placedAtItsControlInsideTheRoot() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                boolean ios = coversItsControl(platform, kind);
                var what = platform + " " + kind;
                // [px] leaves enough room for a calendar, which keeps its height
                double keyboard = kind.equals("DatePicker") ? 200 : 300;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                // upper half, lower half, at the right and at the left edge
                for (Point2D at : List.of(new Point2D(100, 60), new Point2D(100, 600), new Point2D(280, 60), new Point2D(0, 60))) {
                    FxTestToolkit.runAndWait(() -> {
                        control.relocate(at.getX(), at.getY());
                        show(control);
                    });
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        var where = what + " at " + at;
                        var box = Nodes.getSceneBounds(control);
                        var card = cardBounds(page.root);
                        boolean lower = at.getY() > 300;
                        if (ios) {
                            assertEquals(lower ? box.getMaxY() - 5 : box.getMinY() + 5, lower ? card.getMaxY() : card.getMinY(), 0.5, where + ": at the capsule's edge");
                        } else {
                            assertEquals(lower ? box.getMinY() : box.getMaxY(), lower ? card.getMaxY() : card.getMinY(), 0.5, where + ": at the control's edge");
                        }
                        assertTrue(card.getMinX() >= 8 && card.getMaxX() <= page.root.getWidth() - 8, where + ": 8 px from the sides " + card);
                        if (at.getX() == 100) {
                            // a calendar is too wide for that
                            assertEquals(left(box, card, page.root), card.getMinX(), 0.5, where + ": from the control's left");
                            assertTrue(kind.equals("DatePicker") || card.getMinX() == box.getMinX(), where);
                        } else if (ios && at.getX() == 280) {
                            assertEquals(box.getMaxX(), card.getMaxX(), 0.5, where + ": UIMenu ends at the trailing edge of a control in the trailing half");
                        } else {
                            assertEquals(at.getX() == 0 ? 8 : page.root.getWidth() - 8, at.getX() == 0 ? card.getMinX() : card.getMaxX(), 0.5, where);
                        }
                        assertTrue(card.getMinY() >= 0 && card.getMaxY() <= page.root.getHeight(), where + ": inside the root " + card);
                        hide(control);
                    });
                }

                // follows a control that moves, e.g. with a page that scrolls
                FxTestToolkit.runAndWait(() -> {
                    control.relocate(100, 60);
                    show(control);
                });
                FxTestToolkit.waitForEvents();
                var before = FxTestToolkit.runAndWait(() -> cardBounds(page.root));
                FxTestToolkit.runAndWait(() -> control.relocate(130, 100));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var after = cardBounds(page.root);
                    assertEquals(left(Nodes.getSceneBounds(control), after, page.root), after.getMinX(), 0.5, what + ": follows its control");
                    assertTrue(kind.equals("DatePicker") || after.getMinX() == before.getMinX() + 30, what);
                    assertEquals(before.getMinY() + 40, after.getMinY(), 0.5, what);
                    hide(control);
                });

                // the system bars and the keyboard
                FxTestToolkit.runAndWait(() -> {
                    SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(59, 20, 34, 30)));
                    control.relocate(0, 20);
                    show(control);
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    assertEquals(38, card.getMinX(), 0.5, what + ": the margin from the safe area");
                    if (ios) {
                        assertEquals(59, card.getMinY(), 0.5, what + ": below the status bar");
                    }
                    hide(control);
                    // above the keyboard, without room for the menu on either side of the control
                    control.relocate(100, 250);
                    page.root.setKeyboardOverlap(keyboard, Duration.ZERO, null);
                    show(control);
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    assertTrue(card.getMaxY() <= page.root.getHeight() - keyboard, what + ": above the keyboard " + card);
                    assertTrue(card.getMinY() >= 59, what + ": in the safe area " + card);
                    page.root.setKeyboardOverlap(0, Duration.ZERO, null);
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    assertTrue(card.getMaxY() > page.root.getHeight() - keyboard, what + ": back down with the keyboard " + card);
                    hide(control);
                    SystemServices.setSystemSafeArea(null);
                });
            }
        }
    }

    // taller than its room it fills the room, scrolls with a finger that picks nothing, and opens on the selected item
    @FxTest
    public void tallMenuScrollsInItsRoom() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = coversItsControl(platform, kind);
                var what = platform + " " + kind;
                var fired = new ArrayList<String>();
                var control = tall(platform, kind, fired);
                var page = page(control, 100, 200);
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                var row = FxTestToolkit.runAndWait(() -> {
                    var box = Nodes.getSceneBounds(control);
                    var card = cardBounds(page.root);
                    // Compose's menu has the height of the root. Its exposed dropdown menu fills the room below.
                    if (ios || platform.isAndroid() && !passesOn(platform, kind)) {
                        assertEquals(0, card.getMinY(), 0.5, what + ": the root's height");
                        assertEquals(page.root.getHeight(), card.getMaxY(), 0.5, what);
                    } else {
                        assertEquals(box.getMaxY(), card.getMinY(), 0.5, what + ": the room below, which is more");
                        assertEquals(page.root.getHeight(), card.getMaxY(), 0.5, what);
                    }
                    var rows = rows(page.root);
                    assertEquals(40, rows.size(), what);
                    if (control instanceof ChoiceBox) {
                        var selected = rows.get(20).localToScene(rows.get(20).getLayoutBounds());
                        assertTrue(selected.getMinY() >= card.getMinY() && selected.getMaxY() <= card.getMaxY(), what + ": opens on the selected item");
                    }
                    // a visible row in the middle of the menu
                    return rows.stream().filter(candidate -> Math.abs(sceneCenter(candidate).getY() - (card.getMinY() + card.getHeight() / 2)) <= 24)
                            .findFirst().orElseThrow();
                });
                FxTestToolkit.runAndWait(() -> {
                    long[] nanos = {0};
                    scroller(page.root).nanoTime = () -> nanos[0];
                    var onRow = sceneCenter(row);
                    FakeTouch.press(page.scene, onRow.getX(), onRow.getY());
                    for (int i = 1; i <= 10; i++) {
                        nanos[0] += TOUCH_NANOS;
                        FakeTouch.moveTo(page.scene, onRow.getX(), onRow.getY() - 10 * i);
                    }
                    // held still before the lift, which then flings nothing
                    nanos[0] += 200_000_000;
                    FakeTouch.release(page.scene, onRow.getX(), onRow.getY() - 100);
                    assertTrue(isShowing(control), what + ": open after the drag");
                    assertEquals(List.of(), fired, what + ": a drag picks nothing");
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    // measured from where the finger left the touch slop
                    assertEquals(-90, sceneCenter(row).getY() - (cardBounds(page.root).getMinY() + cardBounds(page.root).getHeight() / 2), 25, what + ": followed the finger");
                    hide(control);
                });
            }
        }
    }

    // Without room below or above its control, Compose's menu centers on the top edge of the control where it fits
    // with all its rows. Otherwise it lies 48 px in from the edge of the root, on the side of the control.
    @FxTest
    public void androidMenuWithoutRoomOnEitherSideLiesOverItsControl() throws Exception {
        var control = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var button = new MenuButton("Menu");
            for (int i = 0; i < 6; i++) {
                button.getItems().add(new MenuItem("Item " + i));
            }
            return button;
        });
        var page = FxTestToolkit.runAndWait(() -> new CountedPage(control));
        FxTestToolkit.showScene(() -> new Scene(page.root), 800, 420);
        for (double at : new double[]{210, 100, 270}) {
            FxTestToolkit.runAndWait(() -> control.relocate(100, at));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> show(control));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var box = Nodes.getSceneBounds(control);
                var card = cardBounds(page.root);
                var what = "at " + at + " " + card + " " + box;
                assertEquals(menu(page.root).getCard().prefHeight(-1), card.getHeight(), 0.5, "all rows, no scrolling " + what);
                assertTrue(card.getMinY() >= 48 && card.getMaxY() <= page.root.getHeight() - 48, "48 px inside the root " + what);
                assertTrue(card.getMinX() >= 8 && card.getMaxX() <= page.root.getWidth() - 8, "8 px from the sides " + what);
                assertTrue(card.getMinY() < box.getMaxY() && card.getMaxY() > box.getMinY(), "over its control " + what);
                if (at == 210) {
                    assertEquals(box.getMinY(), card.getMinY() + card.getHeight() / 2, 0.5, "centered on its top edge " + what);
                } else if (at == 100) {
                    assertEquals(48, card.getMinY(), 0.5, "at the top " + what);
                } else {
                    assertEquals(page.root.getHeight() - 48, card.getMaxY(), 0.5, "at the bottom " + what);
                }
                hide(control);
            });
            FxTestToolkit.waitForEvents();
        }
    }

    // Compose's menu keeps all its rows as long as the root has room for them, even inside the 48 px margins. It lies
    // 48 px below the top of the root when the control ends above that
    @FxTest
    public void androidMenuUsesTheRootsHeightBeforeItScrolls() throws Exception {
        var control = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var button = new MenuButton("Menu");
            for (int i = 0; i < 6; i++) {
                button.getItems().add(new MenuItem("Item " + i));
            }
            return button;
        });
        for (int height : new int[]{336, 800}) {
            var page = FxTestToolkit.runAndWait(() -> new CountedPage(control));
            FxTestToolkit.showScene(() -> new Scene(page.root), 800, height);
            FxTestToolkit.runAndWait(() -> control.relocate(100, height == 336 ? 150 : -10));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> show(control));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var card = cardBounds(page.root);
                var what = height + " " + card + " " + Nodes.getSceneBounds(control);
                double all = menu(page.root).getCard().prefHeight(-1);
                assertTrue(height == 800 || all > height - 96 && all < height, "taller than the margins leave " + what);
                assertEquals(all, card.getHeight(), 0.5, "all rows, no scrolling " + what);
                assertEquals(height == 336 ? (height - all) / 2 : 48, card.getMinY(), 0.5, what);
                hide(control);
            });
            FxTestToolkit.waitForEvents();
        }
    }

    // Compose's menu opens below its control only where the menu ends 48 px above the bottom of the root. Otherwise it
    // opens above.
    @FxTest
    public void androidMenuKeepsTheMarginBelowItsControl() throws Exception {
        var control = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var button = new MenuButton("Menu");
            for (int i = 0; i < 6; i++) {
                button.getItems().add(new MenuItem("Item " + i));
            }
            return button;
        });
        var page = FxTestToolkit.runAndWait(() -> new CountedPage(control));
        FxTestToolkit.showScene(() -> new Scene(page.root), 800, 800);
        FxTestToolkit.runAndWait(() -> show(control));
        FxTestToolkit.waitForEvents();
        double height = FxTestToolkit.runAndWait(() -> {
            double card = cardBounds(page.root).getHeight();
            hide(control);
            return card;
        });
        FxTestToolkit.waitForEvents();
        // [px] the room left below the menu
        for (double gap : new double[]{20, 58}) {
            FxTestToolkit.runAndWait(() -> control.relocate(100, 800 - gap - height - control.getHeight()));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> show(control));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var box = Nodes.getSceneBounds(control);
                var card = cardBounds(page.root);
                var what = gap + " px below " + card + " " + box;
                if (gap < 48) {
                    assertEquals(box.getMinY(), card.getMaxY(), 0.5, "above its control " + what);
                } else {
                    assertEquals(box.getMaxY(), card.getMinY(), 0.5, "below its control " + what);
                }
                hide(control);
            });
            FxTestToolkit.waitForEvents();
        }
    }

    // A flick goes on after the lift as far as on a page of the theme, with the decay of UIScrollView or the spline of
    // OverScroller. Like on a page, this includes reduced motion. A slow lift leaves the rows where they are.
    @FxTest
    public void flickCoastsAsFarAsAPage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = platform.isIos();
                var what = platform + " " + kind;
                var fired = new ArrayList<String>();
                var control = tall(platform, kind, fired);
                var page = page(control, 100, 200);
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var rows = menuRows(page.root);
                    var scrolling = scroller(page.root);
                    for (double speed : new double[]{1000, 3000, -1000}) {
                        // from the middle, where either way has room
                        rows.scrollPixels(rows.getMaxScroll() / 2 - rows.getScroll());
                        menu(page.root).layout();
                        var row = rows(page.root).get(20);
                        flick(scrolling, row, sceneCenter(row), speed, 16);
                        double released = rows.getScroll();
                        assertEquals(Animation.Status.RUNNING, scrolling.fling.getStatus(), what + " at " + speed + ": goes on after the lift");
                        scrolling.fling.interpolate(1);
                        double page1 = pageFlingWay(speed, 16);
                        double way = rows.getScroll() - released;
                        // a fast fling ends at the edge of the menu if the menu is too short for it
                        double room = speed > 0 ? rows.getMaxScroll() - released : -released;
                        assertEquals(Math.abs(page1) < Math.abs(room) ? page1 : room, way, 0.5, what + " at " + speed + ": as far as a page");
                        scrolling.stop();
                    }
                    rows.scrollPixels(rows.getMaxScroll() / 2 - rows.getScroll());
                    menu(page.root).layout();
                    var row = rows(page.root).get(20);
                    flick(scrolling, row, sceneCenter(row), ios ? 80 : 40, 40);
                    double released = rows.getScroll();
                    assertTrue(released > rows.getMaxScroll() / 2, what + ": scrolled under the finger");
                    assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), what + ": stays after a slow lift");
                    assertEquals(0, pageFlingWay(ios ? 80 : 40, 40), 0, what + ": as a page");
                    assertEquals(List.of(), fired, what + ": a flick picks nothing");
                    assertTrue(isShowing(control), what + ": open after the flicks");
                    hide(control);
                });
            }
        }
    }

    // A press on moving rows stops them and chooses nothing. The next tap chooses.
    @FxTest
    public void pressCatchesAFlingAndChoosesNothing() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var fired = new ArrayList<String>();
                var control = tall(platform, kind, fired);
                var page = page(control, 100, 200);
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var rows = menuRows(page.root);
                    var scrolling = scroller(page.root);
                    rows.scrollPixels(-rows.getScroll());
                    menu(page.root).layout();
                    var first = rows(page.root).get(3);
                    flick(scrolling, first, sceneCenter(first), 1000, 16);
                    scrolling.fling.interpolate(0.1);
                    assertTrue(scrolling.fling.velocity > 300, what + ": still at " + scrolling.fling.velocity + " px/s");
                    double caught = rows.getScroll();
                    menu(page.root).layout();
                    var card = cardBounds(page.root);
                    // skips the selected row of the ChoiceBox, because choosing it changes no value
                    var row = rows(page.root).stream().filter(candidate -> rows(page.root).indexOf(candidate) != 20
                            && Math.abs(sceneCenter(candidate).getY() - (card.getMinY() + card.getHeight() / 2)) <= 48).findFirst().orElseThrow();
                    var onRow = sceneCenter(row);
                    fire(row, MouseEvent.MOUSE_PRESSED, onRow);
                    assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), what + ": stopped by the press");
                    assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), what + ": no row lit by that press");
                    fire(row, MouseEvent.MOUSE_RELEASED, onRow);
                    assertEquals(caught, rows.getScroll(), 0, what + ": where the press caught them");
                    assertEquals(List.of(), fired, what + ": nothing chosen");
                    assertTrue(isShowing(control), what + ": still open");

                    fire(row, MouseEvent.MOUSE_PRESSED, onRow);
                    assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), what + ": the next press is on the row");
                    fire(row, MouseEvent.MOUSE_RELEASED, onRow);
                    assertEquals(1, fired.size(), what + ": chosen by the next tap");
                    assertFalse(isShowing(control), what + ": closed by the choice");
                });
            }
        }
    }

    // A fling that reaches an end continues past it with the remaining speed and comes back to the end. iOS bounces
    // like UIScrollView, and Android stretches like EdgeEffect.
    @FxTest
    public void flingIntoAnEndBouncesOrStretches() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = platform.isIos();
                var what = platform + " " + kind;
                var control = tall(platform, kind, new ArrayList<>());
                var page = page(control, 100, 200);
                FxTestToolkit.runAndWait(() -> {
                    // the rows go past an end only with motion
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
                    show(control);
                });
                var menu = FxTestToolkit.runAndWait(() -> menu(page.root));
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !menu.lookup(".menu-surface").getParent().isCache()));
                FxTestToolkit.runAndWait(() -> {
                    var rows = menuRows(page.root);
                    var scrolling = scroller(page.root);
                    rows.scrollPixels(200 - rows.getScroll());
                    menu.layout();
                    var row = rows(page.root).get(6);
                    flick(scrolling, row, sceneCenter(row), -2000, 5);
                    var fling = scrolling.fling;
                    assertEquals(Animation.Status.RUNNING, fling.getStatus(), what + ": flung toward the start");
                    assertTrue(rows.getScroll() > 100, what + ": released " + rows.getScroll() + " px before the start");
                    double seconds = fling.getCycleDuration().toSeconds();
                    for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                        assertTrue(t < seconds, what + ": reaches the start");
                        fling.interpolate(t / seconds);
                    }
                    assertEquals(0, rows.getScroll(), 0, what + ": at the start");
                    assertTrue(fling.velocity < -500, what + ": at the speed it has there, " + fling.velocity);

                    var bounce = scrolling.bounce;
                    assertEquals(Animation.Status.RUNNING, bounce.getStatus(), what + ": goes on past the start");
                    double cycle = bounce.getCycleDuration().toSeconds();
                    double peak = 0;
                    boolean cached = false;
                    for (double s = 0; s < cycle; s += 0.001) {
                        SpringTransitions.interpolate(bounce, s / cycle);
                        peak = Math.max(peak, pastTheEdge(rows.getContent()));
                        // caches only the visible rows, the whole list would be too large for a 3x phone
                        for (Node node = rows.getContent(); node != rows; node = node.getParent()) {
                            if (node.isCache()) {
                                cached = true;
                                assertTrue(node.getBoundsInLocal().getHeight() <= rows.getHeight() + 0.5,
                                        what + ": cached " + node.getBoundsInLocal().getHeight() + " px of " + rows.getHeight());
                            }
                        }
                    }
                    assertTrue(peak > (ios ? 10 : 0.005), what + ": " + (ios ? "the rows' way past the start " : "the stretch ") + peak);
                    assertTrue(cached, what + ": cached while past the end");
                    SpringTransitions.interpolate(bounce, 1);
                    assertEquals(0, pastTheEdge(rows.getContent()), 0, what + ": back at the start");
                    assertEquals(0, rows.getScroll(), 0, what);
                    bounce.stop();
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                    hide(control);
                });
                FxTestToolkit.waitForEvents();
            }
        }
    }

    // A tap beside the menu only closes it, and a drag from there does not scroll the page. The menus of a ChoiceBox
    // and a ComboBox in the Android theme pass the touch on, like the exposed dropdown menu
    // (see PopupsTest).
    @FxTest
    public void outsideTapOnlyCloses() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                boolean passesOn = passesOn(platform, kind);
                var clicks = new ArrayList<String>();
                var control = control(platform, kind);
                var toggle = FxTestToolkit.runAndWait(() -> new ToggleButton("Other"));
                var scroll = FxTestToolkit.runAndWait(() -> {
                    toggle.setOnMouseClicked(event -> clicks.add("click"));
                    var above = new Region();
                    above.setMinHeight(150);
                    var below = new Region();
                    below.setMinHeight(1200);
                    return new ScrollPane(new VBox(above, toggle, control, below));
                });
                var scene = FxTestToolkit.showScene(() -> new Scene(new MobileRoot(scroll)), 393, 600);
                FxTestToolkit.waitForEvents();
                var root = FxTestToolkit.runAndWait(() -> MobileRoot.of(scroll));
                for (boolean drag : new boolean[]{false, true}) {
                    var what = platform + " " + kind + (drag ? " drag" : " tap");
                    FxTestToolkit.runAndWait(() -> show(control));
                    FxTestToolkit.waitForEvents();
                    assertNotNull(FxTestToolkit.runAndWait(() -> menu(root)), what + ": open in the scene");
                    var onToggle = FxTestToolkit.runAndWait(() -> sceneCenter(toggle));
                    assertFalse(FxTestToolkit.runAndWait(() -> cardBounds(root).contains(onToggle)), what + ": beside the menu");
                    touch(scene, platform.isIos(), onToggle, drag ? onToggle.add(0, -DRAG) : onToggle);
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        assertFalse(isShowing(control), what + ": closed");
                        assertNull(menu(root), what + ": closed");
                        assertEquals(passesOn && !drag, toggle.isSelected(), what + ": the button under the finger");
                        // the scene makes a click of a drag too
                        assertEquals(passesOn ? List.of("click") : List.of(), clicks, what + ": its click");
                        assertEquals(passesOn && drag, scroll.getVvalue() > 0, what + ": the page scrolled");
                        toggle.setSelected(false);
                        clicks.clear();
                        scroll.setVvalue(0);
                    });
                    FxTestToolkit.waitForEvents();
                    if (passesOn && drag) {
                        // the page is still flinging and would take the next press
                        continue;
                    }
                    var again = FxTestToolkit.runAndWait(() -> sceneCenter(toggle));
                    touch(scene, platform.isIos(), again, again);
                    FxTestToolkit.runAndWait(() -> {
                        assertTrue(toggle.isSelected(), what + ": the next tap acts");
                        toggle.setSelected(false);
                        clicks.clear();
                    });
                }
            }
        }
    }

    // A press 10 px beside the container, over a button of the page. It closes the menu and only reaches the button if
    // the menu passes touches on.
    @FxTest
    public void pressTenPixelsBesideTheMenu() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                boolean passesOn = passesOn(platform, kind);
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                var toggle = FxTestToolkit.runAndWait(() -> {
                    var created = new ToggleButton("Under");
                    page.content.getChildren().add(created);
                    return created;
                });
                FxTestToolkit.runAndWait(() -> show(control));
                FxTestToolkit.waitForEvents();
                var beside = FxTestToolkit.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    if (card.getMaxX() + 100 > page.root.getWidth()) {
                        // a calendar leaves no room at its side
                        toggle.resizeRelocate(card.getMinX() + 20, card.getMaxY(), 100, 48);
                        return new Point2D(card.getMinX() + 70, card.getMaxY() + 10);
                    }
                    toggle.resizeRelocate(card.getMaxX(), card.getMinY() + 60, 100, 48);
                    return new Point2D(card.getMaxX() + 10, card.getMinY() + 84);
                });
                FxTestToolkit.waitForEvents();
                touch(page.scene, platform.isIos(), beside, beside);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertFalse(isShowing(control), what + ": closed");
                    assertEquals(passesOn, toggle.isSelected(), what + ": the button under the press");
                });
            }
        }
    }

    // A tap on the control closes its open menu, and the next tap opens it again. This also works for menus without a
    // scrim.
    @FxTest
    public void tapOnTheBoxOfAnOpenMenuCloses() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                var onBox =FxTestToolkit.runAndWait(() -> sceneCenter(opener(control)));
                FxTestToolkit.runAndWait(() -> glass(page.scene, MouseEvent.MOUSE_MOVED, new Point2D(300, 500)));
                for (String step : List.of("opens", "closes", "opens again", "closes again")) {
                    touch(page.scene, platform.isIos(), onBox, onBox);
                    FxTestToolkit.waitForEvents();
                    assertEquals(step.startsWith("opens"), FxTestToolkit.runAndWait(() -> isShowing(control)), platform + " " + kind + ": a tap on the box " + step);
                    assertEquals(step.startsWith("opens"), FxTestToolkit.runAndWait(() -> menu(page.root) != null), platform + " " + kind + ": " + step);
                }
            }
        }
    }

    // UIMenu opens at the press and follows the same finger. The row under the finger is lit, the row under the lift is
    // chosen, and a lift beside the menu leaves it open. The Android menu opens at the lift on the button. For a
    // SplitMenuButton, the button is its arrow.
    @FxTest
    public void menuButtonTouchTakesTheFinger() throws Exception {
        for (String kind : List.of("MenuButton", "SplitMenuButton")) {
            menuButtonTouchTakesTheFinger(kind);
        }
    }

    private static void menuButtonTouchTakesTheFinger(String kind) throws Exception {
        var fired = new ArrayList<String>();
        var button = (MenuButton) control(MobileOs.IOS, kind);
        FxTestToolkit.runAndWait(() -> {
            button.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
            button.setOnAction(event -> fired.add("action"));
        });
        var page = page(button, 100, 60);
        var onButton = FxTestToolkit.runAndWait(() -> sceneCenter(opener(button)));
        var haptics = new ArrayList<MobileTheme.Haptic>();
        FxTestToolkit.runAndWait(() -> {
            glass(page.scene, MouseEvent.MOUSE_ENTERED, onButton);
            FakeTouch.press(page.scene, onButton.getX(), onButton.getY());
            assertTrue(button.isShowing(), "open at the press");
        });
        // placed in the pulse after the press
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var row = rows(page.root).get(2);
            var onRow = sceneCenter(row);
            SystemServices.setOnPlayHaptic(haptics::add);
            slide(page.scene, onButton, onRow);
            SystemServices.setOnPlayHaptic(null);
            assertEquals(Collections.nCopies(3, MobileTheme.Haptic.SELECTION), haptics, "UIMenu's tick for each row the finger comes onto");
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), "the row under the finger");
            assertFalse(rows(page.root).get(1).getPseudoClassStates().contains(Gestures.ACTIVE), "the row it passed");
            FakeTouch.release(page.scene, onRow.getX(), onRow.getY());
            assertEquals(List.of("Three"), fired, "chosen at the lift, once");
            assertFalse(button.isShowing(), "closed by the choice");
            assertFalse(button.isArmed());
            fired.clear();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var beside = onButton.add(-80, 0);
            FakeTouch.press(page.scene, onButton.getX(), onButton.getY());
            slide(page.scene, onButton, beside);
            FakeTouch.release(page.scene, beside.getX(), beside.getY());
            assertTrue(button.isShowing(), "open after a lift beside the menu");
            assertNotNull(menu(page.root));
            assertEquals(List.of(), fired);
            assertFalse(button.isArmed());
            button.hide();

            FakeTouch.tap(page.scene, onButton.getX(), onButton.getY());
            assertTrue(button.isShowing(), "open after a tap");
            assertEquals(List.of(), fired);
            button.hide();
        });

        var material = (MenuButton) control(MobileOs.ANDROID, kind);
        var materialPage = page(material, 100, 60);
        var onMaterial = FxTestToolkit.runAndWait(() -> sceneCenter(opener(material)));
        FxTestToolkit.runAndWait(() -> {
            glass(materialPage.scene, MouseEvent.MOUSE_MOVED, onMaterial);
            FakeTouch.press(materialPage.scene, onMaterial.getX(), onMaterial.getY());
            assertFalse(material.isShowing(), kind + ": closed while held");
            assertTrue(material.isArmed(), kind + ": pressed while held");
            FakeTouch.release(materialPage.scene, onMaterial.getX(), onMaterial.getY());
            assertTrue(material.isShowing(), kind + ": open at the lift");
            assertNotNull(menu(materialPage.root), kind + ": in the scene");
            material.hide();
        });
    }

    // The label of a SplitMenuButton is a button. It is armed under the finger, fires the action at the lift without
    // opening the menu, and disarms if the finger leaves it. The arrow opens the menu and fires nothing.
    @FxTest
    public void splitMenuButtonLabelFiresItsAction() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var fired = new ArrayList<String>();
            var split = (SplitMenuButton) control(platform, "SplitMenuButton");
            FxTestToolkit.runAndWait(() -> {
                split.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                split.setOnAction(event -> fired.add("action"));
            });
            var page = page(split, 100, 60);
            var onLabel = FxTestToolkit.runAndWait(() -> sceneCenter(split.lookup(".label")));
            var onArrow = FxTestToolkit.runAndWait(() -> sceneCenter(split.lookup(".arrow-button")));
            FxTestToolkit.runAndWait(() -> {
                glass(page.scene, MouseEvent.MOUSE_MOVED, onLabel);
                FakeTouch.press(page.scene, onLabel.getX(), onLabel.getY());
                assertTrue(split.isArmed(), platform + ": pressed while held");
                assertFalse(split.isShowing(), platform + ": the label opens nothing");
                FakeTouch.release(page.scene, onLabel.getX(), onLabel.getY());
                assertEquals(List.of("action"), fired, platform + ": fired at the lift, once");
                assertFalse(split.isArmed(), platform.name());
                assertFalse(split.isShowing(), platform.name());
                assertNull(menu(page.root), platform.name());
                fired.clear();

                var beside = onLabel.add(0, 200);
                FakeTouch.press(page.scene, onLabel.getX(), onLabel.getY());
                slide(page.scene, onLabel, beside);
                assertFalse(split.isArmed(), platform + ": let go beside the button");
                FakeTouch.release(page.scene, beside.getX(), beside.getY());
                assertEquals(List.of(), fired, platform + ": no action after sliding off");
            });
            touch(page.scene, platform.isIos(), onArrow, onArrow);
            FxTestToolkit.waitForEvents();
            var onRow = FxTestToolkit.runAndWait(() -> {
                assertTrue(split.isShowing(), platform + ": the arrow opens the menu");
                assertNotNull(menu(page.root), platform + ": in the scene");
                assertEquals(List.of(), fired, platform + ": the arrow fires nothing");
                return sceneCenter(rows(page.root).get(1));
            });
            touch(page.scene, platform.isIos(), onRow, onRow);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of("Two"), fired, platform + ": the row's own action");
                assertFalse(split.isShowing(), platform + ": closed by the choice");
            });
        }
    }

    // a tap on a row acts once and closes, on a ChoiceBox it selects, and a disabled row does nothing
    @FxTest
    public void tapOnARowChoosesOnce() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var fired = new ArrayList<String>();
            var choice = (ChoiceBox<String>) control(platform, "ChoiceBox");
            FxTestToolkit.runAndWait(() -> choice.valueProperty().addListener((observable, old, value) -> fired.add(value)));
            var page = page(choice, 100, 60);
            FxTestToolkit.runAndWait(choice::show);
            FxTestToolkit.waitForEvents();
            var onRow = FxTestToolkit.runAndWait(() -> sceneCenter(rows(page.root).get(2)));
            touch(page.scene, platform.isIos(), onRow, onRow.add(0, 3));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of("Three"), fired, platform + ": selected once");
                assertEquals(2, choice.getSelectionModel().getSelectedIndex(), platform.name());
                assertFalse(choice.isShowing(), platform + ": closed by the tap");
                assertNull(menu(page.root), platform.name());
                choice.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var rows = rows(page.root);
                assertTrue(rows.get(2).getPseudoClassStates().stream().anyMatch(state -> state.toString().equals("checked")), platform + ": the mark on the new selection");
                assertFalse(rows.get(1).getPseudoClassStates().stream().anyMatch(state -> state.toString().equals("checked")), platform.name());
                choice.hide();
            });

            var button = (MenuButton) control(platform, "MenuButton");
            FxTestToolkit.runAndWait(() -> {
                fired.clear();
                button.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                button.getItems().get(3).setDisable(true);
            });
            var buttonPage = page(button, 100, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            var onDisabled = FxTestToolkit.runAndWait(() -> sceneCenter(rows(buttonPage.root).get(3)));
            touch(buttonPage.scene, platform.isIos(), onDisabled, onDisabled);
            assertTrue(FxTestToolkit.runAndWait(button::isShowing), platform + ": a disabled row keeps the menu");
            var onFirst = FxTestToolkit.runAndWait(() -> sceneCenter(rows(buttonPage.root).get(0)));
            touch(buttonPage.scene, platform.isIos(), onFirst, onFirst);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of("One"), fired, platform + ": fired once");
                assertFalse(button.isShowing(), platform + ": closed by the tap");
            });
        }
    }

    // The title of a section is a lower row in smaller type. A screen reader reads it as text, and a tap on it chooses
    // nothing.
    @FxTest
    public void titleIsACaptionAboveItsRows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var fired = new ArrayList<String>();
            var button = (MenuButton) control(platform, "MenuButton");
            FxTestToolkit.runAndWait(() -> {
                var title = Menus.createTitle("Section");
                title.setOnAction(event -> fired.add(title.getText()));
                button.getItems().add(0, title);
            });
            var page = page(button, 100, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            var onTitle = FxTestToolkit.runAndWait(() -> {
                var title = (Region) rows(page.root).get(0);
                var row = (Region) rows(page.root).get(1);
                assertEquals("Section", text(title), platform.name());
                assertEquals(platform.isIos() ? 28 : 32, title.getHeight(), platform.name());
                assertEquals(platform.isIos() ? 42 : 48, row.getHeight(), platform.name());
                assertTrue(((Label) title.lookup(".label")).getFont().getSize() < ((Label) row.lookup(".label")).getFont().getSize(), platform.name());
                assertEquals(AccessibleRole.TEXT, title.getAccessibleRole(), platform.name());
                assertEquals(AccessibleRole.MENU_ITEM, row.getAccessibleRole(), platform.name());
                return sceneCenter(title);
            });
            touch(page.scene, platform.isIos(), onTitle, onTitle);
            FxTestToolkit.runAndWait(() -> {
                assertTrue(button.isShowing(), platform + ": a tap on the title keeps the menu");
                assertEquals(List.of(), fired, platform.name());
                button.hide();
            });
        }
    }

    // The mark of a checked item. UIMenu has a checkmark 23 pt into the row, before the text. Material has a radio
    // button or check box after the text, and this mark ends 37 dp before the end of the row. In both, the text starts
    // at the same place as the title. A ChoiceBox on Android has no mark.
    @FxTest
    public void marksBeforeTheTextOnIosAndAtTheEndOnAndroid() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var button = (MenuButton) control(platform, "MenuButton");
            FxTestToolkit.runAndWait(() -> {
                var radio = new RadioMenuItem("Radio");
                radio.setSelected(true);
                var check = new CheckMenuItem("Check");
                check.setSelected(true);
                button.getItems().setAll(Menus.createTitle("Section"), radio, check);
            });
            var page = page(button, 100, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var title = Nodes.getSceneBounds(rows(page.root).get(0).lookup(".label"));
                for (int i = 1; i <= 2; i++) {
                    var row = rows(page.root).get(i);
                    var what = platform + " " + text(row);
                    var mark = Nodes.getSceneBounds(row.lookup(i == 1 ? ".radio" : ".check"));
                    var label = Nodes.getSceneBounds(row.lookup(".label"));
                    var box = Nodes.getSceneBounds(row);
                    assertEquals(title.getMinX(), label.getMinX(), 0.5, what + " under the title");
                    if (platform.isIos()) {
                        assertEquals(23, mark.getMinX() - box.getMinX(), 0.5, what);
                        assertTrue(mark.getMaxX() < label.getMinX(), what + " before the text");
                    } else {
                        assertEquals(37, box.getMaxX() - mark.getMaxX(), 0.5, what);
                        assertTrue(mark.getMinX() > label.getMaxX(), what + " after the text");
                    }
                }
                button.hide();
            });
            if (platform.isAndroid()) {
                var choice = control(platform, "ChoiceBox");
                var choicePage = page(choice, 100, 60);
                FxTestToolkit.runAndWait(() -> show(choice));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var row = rows(choicePage.root).get(1);
                    assertEquals(0, row.lookup(".radio").getLayoutBounds().getWidth(), "the choice's mark");
                    hide(choice);
                });
            }
        }
    }

    // The titled groups of a ChoiceBox look like in a menu: a line, then the title as a section title. Without titles
    // (-mobile-group-titles false) only a line separates them, in a band of 4 + 1 + 4 dp like in Material on Android
    // and 10 + 1 + 10 pt like in UIMenu on iOS.
    @FxTest
    public void choiceBoxGroupsBreakAsAMenusOrByTheLineAlone() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var button = (MenuButton) control(platform, "MenuButton");
            FxTestToolkit.runAndWait(() -> button.getItems().setAll(Menus.createTitle("A"), new MenuItem("One"),
                    new SeparatorMenuItem(), Menus.createTitle("B"), new MenuItem("Two")));
            var buttonPage = page(button, 100, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            var menu = FxTestToolkit.runAndWait(() -> {
                var groupBreak = groupBreak(buttonPage.root, buttonPage.root.lookupAll(".scene-menu .menu-item.title > .label"));
                button.hide();
                return groupBreak;
            });
            for (boolean titles : new boolean[]{true, false}) {
                var what = platform + (titles ? " with titles" : " without titles");
                var choice = FxTestToolkit.runAndWait(() -> {
                    MobileTheme.setPlatform(platform);
                    var box = new ChoiceBox<Object>();
                    box.getItems().addAll(choiceTitle("A"), "One", new Separator(), choiceTitle("B"), "Two");
                    if (!titles) {
                        box.setStyle("-mobile-group-titles: false");
                    }
                    return box;
                });
                var page = page(choice, 100, 60);
                FxTestToolkit.runAndWait(() -> show(choice));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var shown = page.root.lookupAll(".scene-menu .label.title");
                    var groupBreak = groupBreak(page.root, shown);
                    assertEquals(1, page.root.lookupAll(".scene-menu .separator .line").size(), what + " lines");
                    if (titles) {
                        assertEquals(List.of("A", "B"), shown.stream().map(title -> ((Label) title).getText()).toList(), what);
                        assertTrue(shown.stream().allMatch(title -> title.isVisible() && title.getLayoutBounds().getHeight() > 0), what);
                        for (int i = 0; i < menu.size(); i++) {
                            assertEquals(menu.get(i), groupBreak.get(i), 0.5, what + " as the menu's " + groupBreak + " " + menu);
                        }
                    } else {
                        assertEquals(Set.of(), shown, what);
                        double band = platform.isIos() ? 10 : 4;
                        assertEquals(band, groupBreak.get(0), 0.5, what + " above the line");
                        assertEquals(1, groupBreak.get(1), 0.5, what + " line");
                        assertEquals(band, groupBreak.get(3), 0.5, what + " below the line");
                    }
                    hide(choice);
                });
            }
        }
    }

    // A caption right after rows, without a SeparatorMenuItem. On iOS it is at the same place as with one, because
    // UIMenu separates inline sections with a line. On Android it follows right under the rows.
    @FxTest
    public void captionAfterRowsStartsASection() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var gaps = new ArrayList<Double>();
            for (boolean separated : new boolean[]{true, false}) {
                var button = (MenuButton) control(platform, "MenuButton");
                FxTestToolkit.runAndWait(() -> {
                    button.getItems().setAll(Menus.createTitle("A"), new MenuItem("One"), Menus.createTitle("B"), new MenuItem("Two"));
                    if (separated) {
                        button.getItems().add(2, new SeparatorMenuItem());
                    }
                });
                var page = page(button, 100, 60);
                FxTestToolkit.runAndWait(button::show);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var one = rows(page.root).stream().filter(row -> "One".equals(text(row))).findFirst().orElseThrow();
                    var titles = List.copyOf(page.root.lookupAll(".scene-menu .menu-item.title > .label"));
                    gaps.add(Nodes.getSceneBounds(titles.get(1).lookup(".text")).getMinY() - Nodes.getSceneBounds(one).getMaxY());
                    button.hide();
                });
            }
            if (platform.isIos()) {
                assertEquals(gaps.get(0), gaps.get(1), 0.5, platform + " as after a separator");
            } else {
                assertTrue(gaps.get(1) < gaps.get(0) - 4, platform + " closer than after a separator " + gaps);
            }
        }
    }

    // [px] from the last row to the line, the height of the line, and from the line to the text of the second title and
    // to the row of the second group
    private static List<Double> groupBreak(MobileRoot root, Set<Node> titles) {
        var rows = rows(root).stream().filter(row -> !row.getStyleClass().contains(SceneMenu.TITLE)).toList();
        var line = Nodes.getSceneBounds(root.lookup(".scene-menu .separator .line"));
        var title = titles.size() < 2 ? null : Nodes.getSceneBounds(List.copyOf(titles).get(1).lookup(".text"));
        return List.of(line.getMinY() - Nodes.getSceneBounds(rows.get(0)).getMaxY(), line.getHeight(),
                title == null ? Double.NaN : title.getMinY() - line.getMaxY(), Nodes.getSceneBounds(rows.get(1)).getMinY() - line.getMaxY());
    }

    // the items of a ChoiceBox can't be a MenuItem, so the title of a group is a label in a separator
    private static SeparatorMenuItem choiceTitle(String text) {
        var label = new Label(text);
        label.getStyleClass().add(SceneMenu.TITLE);
        var title = new SeparatorMenuItem();
        title.setContent(label);
        return title;
    }

    // back and Escape through the root, and a navigation
    @FxTest
    public void backEscapeAndANavigationCloseIt() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxTestToolkit.runAndWait(() -> {
                    show(control);
                    assertTrue(page.root.back(), what + ": back takes it");
                    assertFalse(isShowing(control), what + ": closed by back");
                    assertNull(menu(page.root), what);
                    assertFalse(page.root.back(), what + ": nothing left to close");

                    show(control);
                    var target = page.scene.getFocusOwner() != null ? page.scene.getFocusOwner() : page.scene;
                    Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    assertFalse(isShowing(control), what + ": closed by Escape");
                    assertNull(menu(page.root), what);

                    show(control);
                    page.root.closeForNavigation();
                    assertFalse(isShowing(control), what + ": closed by a navigation");
                    assertNull(menu(page.root), what);
                });
            }
        }
    }

    // a control that leaves the scene takes its menu along, by itself or with the page it is on
    @FxTest
    public void closesWhenItsControlLeavesTheScene() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                for (String leaves : List.of("the control", "its page")) {
                    var what = platform + " " + kind + " without " + leaves;
                    var control = control(platform, kind);
                    var page = page(control, 100, 60);
                    FxTestToolkit.runAndWait(() -> show(control));
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        assertNotNull(menu(page.root), what + ": open");
                        if (leaves.equals("its page")) {
                            page.root.setContent(new Region());
                        } else {
                            page.content.getChildren().remove(control);
                        }
                    });
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.runAndWait(() -> {
                        assertNull(menu(page.root), what + ": gone with it");
                        assertFalse(isShowing(control), what);
                    });
                }
            }
        }
    }

    // without a scene there are no presses to watch for beside an Android dropdown
    @FxTest
    public void showsOnARootWithoutAScene() {
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var opener = new Region();
            var root = new MobileRoot(new Pane(opener));
            var menu = new SceneMenu(opener, true, () -> {
            });
            menu.show(root, List.of(new MenuItem("One"), new MenuItem("Two")), -1, false);
            assertTrue(menu.isShowing());
            assertSame(menu, menu(root));
            menu.hide();
            assertNull(menu(root));
        });
    }

    // On iOS the menu springs from the control and back like UIMenu. The Material menu expands from the edge of the
    // control and fades out. Neither moves under reduced motion.
    @FxTest
    public void opensAndClosesWithMotionUnlessReduced() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : inScene(platform)) {
                boolean ios = platform.isIos();
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxTestToolkit.runAndWait(() -> {
                    show(control);
                    var frame = menu(page.root).lookup(".menu-surface").getParent();
                    assertEquals(1, scale(frame).getY(), 0, what + ": at rest under reduced motion");
                    assertEquals(1, frame.getOpacity(), 0, what);
                    hide(control);
                    assertNull(menu(page.root), what + ": gone at once under reduced motion");
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
                });
                FxTestToolkit.waitForEvents();
                var menu = FxTestToolkit.runAndWait(() -> {
                    show(control);
                    var shown = menu(page.root);
                    var frame = shown.lookup(".menu-surface").getParent();
                    assertEquals(ios ? 0.6 : 0.8, scale(frame).getX(), 1E-9, what + ": grows from its control");
                    assertEquals(ios ? 0.6 : 0.8, scale(frame).getY(), 1E-9, what);
                    assertEquals(0, scale(frame).getPivotY(), 0, what + ": from its edge at the control");
                    assertEquals(0, frame.getOpacity(), 0, what + ": fades in");
                    assertTrue(frame.isCache(), what + ": a texture while it moves");
                    return shown;
                });
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !menu.lookup(".menu-surface").getParent().isCache()));
                FxTestToolkit.runAndWait(() -> {
                    var frame = menu.lookup(".menu-surface").getParent();
                    assertEquals(1, scale(frame).getX(), 0, what + ": at rest");
                    assertEquals(1, scale(frame).getY(), 0, what);
                    assertEquals(1, frame.getOpacity(), 0, what);
                    hide(control);
                    assertFalse(menu.isShowing(), what + ": closed");
                    assertNotNull(menu.getParent(), what + ": still there while it fades");
                    assertTrue(menu.isMouseTransparent(), what + ": takes no touch on its way out");
                    assertFalse(page.root.back(), what + ": back has nothing to close");
                });
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu.getParent() == null));
                FxTestToolkit.runAndWait(() -> {
                    // opens again while the last close still runs
                    show(control);
                    hide(control);
                    show(control);
                    assertSame(menu, menu(page.root), what);
                    assertTrue(menu.isShowing(), what);
                    assertFalse(menu.isMouseTransparent(), what);
                    hide(control);
                    if (!ios) {
                        // the popup of Views unfolds from half its height with the Views scheme
                        MotionScenes.setAndroidMotion(page.scene, MobileTheme.AndroidMotion.VIEWS);
                        page.root.applyCss();
                        show(control);
                        var frame = menu.lookup(".menu-surface").getParent();
                        assertEquals(1, scale(frame).getX(), 1E-9, what + ": views");
                        assertEquals(0.5, scale(frame).getY(), 1E-9, what + ": views");
                        hide(control);
                    }
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                });
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> menu.getParent() == null));
            }
        }
    }

    // the row of a Menu shows the submenu items in place, under a row that leads back
    @FxTest
    public void submenuShowsInPlace() throws Exception {
        var fired = new ArrayList<String>();
        var more = new Menu("More", null, new MenuItem("Inner"), new MenuItem("Other"));
        var button = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            more.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
            return new MenuButton("Menu", null, new MenuItem("One"), new SeparatorMenuItem(), more);
        });
        var page = page(button, 100, 60);
        FxTestToolkit.runAndWait(button::show);
        FxTestToolkit.waitForEvents();
        var onMore = FxTestToolkit.runAndWait(() -> sceneCenter(rows(page.root).get(1)));
        touch(page.scene, true, onMore, onMore);
        FxTestToolkit.waitForEvents();
        var onBack = FxTestToolkit.runAndWait(() -> {
            assertTrue(button.isShowing(), "open with the submenu");
            assertTrue(more.isShowing());
            assertEquals(List.of("More", "Inner", "Other"), rows(page.root).stream().map(SceneMenuTest::text).toList());
            return sceneCenter(rows(page.root).get(0));
        });
        touch(page.scene, true, onBack, onBack);
        FxTestToolkit.waitForEvents();
        var again = FxTestToolkit.runAndWait(() -> {
            assertFalse(more.isShowing());
            assertEquals(List.of("One", "More"), rows(page.root).stream().map(SceneMenuTest::text).toList());
            return sceneCenter(rows(page.root).get(1));
        });
        touch(page.scene, true, again, again);
        FxTestToolkit.waitForEvents();
        var onInner = FxTestToolkit.runAndWait(() -> sceneCenter(rows(page.root).get(1)));
        touch(page.scene, true, onInner, onInner);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of("Inner"), fired);
            assertFalse(button.isShowing(), "closed by the choice");
            assertFalse(more.isShowing());
        });
    }

    // The first row leads back. It is a button with the back glyph of the theme and the title of the submenu. A Menu
    // without items is dimmed and opens nothing, like in UIMenu.
    @FxTest
    public void submenuUnderAHeaderThatLeadsBack() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            boolean ios = platform.isIos();
            var more = new Menu("More", null, new MenuItem("Inner"), new MenuItem("Other"));
            var empty = new Menu("Empty");
            var button = (MenuButton) control(platform, "MenuButton");
            FxTestToolkit.runAndWait(() -> button.getItems().setAll(new MenuItem("One"), more, empty));
            var page = page(button, 100, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var row = rows(page.root).get(2);
                assertTrue(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("disabled")), platform + ": dimmed");
                assertEquals(true, row.queryAccessibleAttribute(AccessibleAttribute.DISABLED), platform.name());
                fire(row);
                assertFalse(empty.isShowing(), platform + ": opens nothing");
                assertEquals(List.of("One", "More", "Empty"), rows(page.root).stream().map(SceneMenuTest::text).toList(), platform.name());
                fire(rows(page.root).get(1));
                page.root.applyCss();
                page.root.layout();
                var rows = rows(page.root);
                assertEquals(List.of("More", "Inner", "Other"), rows.stream().map(SceneMenuTest::text).toList(), platform.name());
                var header = (Region) rows.get(0);
                assertTrue(header.getStyleClass().contains("submenu-header"), platform.name());
                assertEquals(AccessibleRole.BUTTON, header.getAccessibleRole(), platform.name());
                assertEquals("More", header.queryAccessibleAttribute(AccessibleAttribute.TEXT), platform.name());
                assertNull(header.lookup(".arrow"), platform + ": no arrow of its own");
                var glyph = header.lookup(ios ? ".icon-back" : ".icon-arrow_back");
                assertTrue(glyph.isVisible(), platform.name());
                assertFalse(header.lookup(ios ? ".icon-arrow_back" : ".icon-back").isVisible(), platform + ": the other platform's");
                var label = header.lookup(".label");
                assertTrue(Nodes.getSceneBounds(glyph).getMaxX() <= Nodes.getSceneBounds(label).getMinX(), platform + ": the glyph leads");
                // UIMenu has a line and 20 pt between the header row and the first item
                assertEquals(ios ? 42 + 20 : 48, header.getHeight(), platform.name());
                assertEquals(Nodes.getSceneBounds(header).getMinY() + (ios ? 42 + 20 : 48), Nodes.getSceneBounds(rows.get(1)).getMinY(), 0.5, platform.name());
                assertEquals(Nodes.getSceneBounds(header).getMinY() + (ios ? 21 : 24), Nodes.getSceneBounds(glyph).getCenterY(), 0.5, platform + ": the glyph in the row");
                assertEquals(Nodes.getSceneBounds(header).getMinY() + (ios ? 21 : 24), Nodes.getSceneBounds(label.lookup(".text")).getCenterY(), 1, platform + ": the title in the row");
                // without motion the card is immediately as tall as the rows of the submenu
                var card = menu(page.root).getCard();
                double rowsHeight = rows.stream().mapToDouble(node -> ((Region) node).getHeight()).sum();
                assertEquals(card.snappedTopInset() + rowsHeight + card.snappedBottomInset(), card.getHeight(), 0.5, platform.name());
                assertEquals(card.prefHeight(-1), card.getHeight(), 0.5, platform.name());
                fire(header);
                assertEquals(List.of("One", "More", "Empty"), rows(page.root).stream().map(SceneMenuTest::text).toList(), platform + ": back");
                assertFalse(more.isShowing(), platform.name());
                button.hide();
            });
        }
    }

    // the spring of UIMenu takes the card from the height of the menu to the height of the submenu while the rows
    // cross-fade
    @FxTest
    public void submenuRowsCrossFadeAndTheCardFollows() throws Exception {
        var more = new Menu("More", null, IntStream.rangeClosed(1, 6).mapToObj(i -> new MenuItem("Inner " + i)).toArray(MenuItem[]::new));
        var button = (MenuButton) control(MobileOs.IOS, "MenuButton");
        FxTestToolkit.runAndWait(() -> {
            button.getItems().add(more);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
        });
        var page = page(button, 100, 60);
        FxTestToolkit.runAndWait(button::show);
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !menu(page.root).lookup(".menu-surface").getParent().isCache()));
        FxTestToolkit.runAndWait(() -> {
            var menu = menu(page.root);
            var card = menu.getCard();
            double before = card.getHeight();
            fire(rows(page.root).get(4));
            page.root.applyCss();
            page.root.layout();
            assertEquals(before, card.getHeight(), 0.5, "where it was");
            var rows = (Region) card.lookup(".menu-rows");
            var last = rows.getChildrenUnmodifiable().stream().filter(node -> node instanceof ImageView).findFirst().orElseThrow();
            assertEquals(1, last.getOpacity(), 0, "the last rows, still shown");
            SpringTransitions.interpolate((SpringTransition) menu.resize, 1);
            page.root.layout();
            assertEquals(card.prefHeight(-1), card.getHeight(), 0.5, "as tall as the submenu's rows");
            assertTrue(card.getHeight() > before, "taller");
            button.hide();
        });
    }

    @FxTest
    public void rolesForAScreenReader() throws Exception {
        var choice = control(MobileOs.IOS, "ChoiceBox");
        var page = page(choice, 100, 60);
        FxTestToolkit.runAndWait(() -> show(choice));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var menu = menu(page.root);
            assertEquals(AccessibleRole.CONTEXT_MENU, menu.getCard().getAccessibleRole());
            var rows = rows(page.root);
            assertEquals(AccessibleRole.RADIO_MENU_ITEM, rows.get(1).getAccessibleRole());
            assertEquals("Two", rows.get(1).queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals(true, rows.get(1).queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, rows.get(0).queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            var scrim = menu.lookup(".scrim");
            assertEquals(AccessibleRole.BUTTON, scrim.getAccessibleRole());
            assertEquals("Dismiss popup", scrim.getAccessibleText());
            var read = (List<?>) menu.queryAccessibleAttribute(AccessibleAttribute.CHILDREN);
            assertSame(scrim, read.getLast(), "a screen reader comes to it after the rows");
            assertTrue(isInside(rows.getFirst(), (Node) read.getFirst()));
            hide(choice);
        });
    }

    // the double tap of a screen reader (FIRE) chooses a row like a tap, and closes the menu on the scrim
    @FxTest
    public void readerChoosesARowAndDismissesThePopup() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var fired = new ArrayList<String>();
            var more = new Menu("More", null, new MenuItem("Inner"));
            var button = (MenuButton) control(platform, "MenuButton");
            FxTestToolkit.runAndWait(() -> {
                button.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                button.getItems().get(3).setDisable(true);
                more.getItems().get(0).setOnAction(event -> fired.add("Inner"));
                button.getItems().add(more);
            });
            var page = page(button, 100, 60);
            FxTestToolkit.runAndWait(button::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                fire(rows(page.root).get(3));
                assertTrue(button.isShowing(), platform + ": a disabled row keeps the menu");
                fire(rows(page.root).get(4));
                assertEquals(List.of("Inner"), rows(page.root).stream().skip(1).map(SceneMenuTest::text).toList(), platform + ": the submenu");
                fire(rows(page.root).get(1));
                assertEquals(List.of("Inner"), fired, platform + ": fired once");
                assertFalse(button.isShowing(), platform + ": closed by the choice");
                assertNull(menu(page.root), platform.name());
                button.show();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                fire(menu(page.root).lookup(".scrim"));
                assertFalse(button.isShowing(), platform + ": dismissed");
                assertNull(menu(page.root), platform.name());
                assertEquals(List.of("Inner"), fired, platform + ": nothing chosen");
            });

            var choice = (ChoiceBox<String>) control(platform, "ChoiceBox");
            var choicePage = page(choice, 100, 60);
            FxTestToolkit.runAndWait(choice::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                fire(rows(choicePage.root).get(2));
                assertEquals("Three", choice.getValue(), platform.name());
                assertFalse(choice.isShowing(), platform + ": closed by the choice");
            });
        }
    }

    // A disabled item reads as dimmed. The caption of a section is also a disabled item, but does not read as dimmed.
    @FxTest
    public void disabledRowForAScreenReader() throws Exception {
        var button = (MenuButton) control(MobileOs.IOS, "MenuButton");
        FxTestToolkit.runAndWait(() -> {
            button.getItems().get(1).setDisable(true);
            button.getItems().add(0, Menus.createTitle("Section"));
        });
        var page = page(button, 100, 60);
        FxTestToolkit.runAndWait(button::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of(false, false, true, false, false), rows(page.root).stream()
                    .map(row -> row.queryAccessibleAttribute(AccessibleAttribute.DISABLED)).toList());
            button.hide();
        });
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    // four items, the second selected in a ChoiceBox
    private static Control control(MobileOs platform, String kind) {
        return FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            if (kind.equals("ChoiceBox")) {
                var choice = new ChoiceBox<String>();
                choice.getItems().addAll("One", "Two", "Three", "Four");
                choice.getSelectionModel().select(1);
                return choice;
            }
            if (kind.equals("ComboBox")) {
                var combo = new ComboBox<String>();
                combo.getItems().addAll("One", "Two", "Three", "Four");
                combo.getSelectionModel().select(1);
                return combo;
            }
            if (kind.equals("DatePicker")) {
                return new DatePicker(LocalDate.of(2026, 10, 12));
            }
            var button = kind.equals("SplitMenuButton") ? new SplitMenuButton() : new MenuButton();
            button.setText("Menu");
            button.getItems().addAll(new MenuItem("One"), new MenuItem("Two"), new MenuItem("Three"), new MenuItem("Four"));
            return button;
        });
    }

    // forty items, more than fit, the twenty-first selected in a ChoiceBox. An item that is chosen adds its text.
    private static Control tall(MobileOs platform, String kind, List<String> fired) {
        return FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            if (kind.equals("ChoiceBox")) {
                var choice = new ChoiceBox<String>();
                choice.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                choice.getSelectionModel().select(20);
                choice.valueProperty().addListener((observable, old, value) -> fired.add(value));
                return choice;
            }
            if (kind.equals("ComboBox")) {
                var combo = new ComboBox<String>();
                combo.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                combo.getSelectionModel().select(20);
                combo.valueProperty().addListener((observable, old, value) -> fired.add(value));
                return combo;
            }
            var button = kind.equals("SplitMenuButton") ? new SplitMenuButton() : new MenuButton();
            button.setText("Menu");
            for (int i = 0; i < 40; i++) {
                var item = new MenuItem("Item " + i);
                item.setOnAction(event -> fired.add(item.getText()));
                button.getItems().add(item);
            }
            return (Control) button;
        });
    }

    private static MenuRows menuRows(MobileRoot root) {
        return (MenuRows) menu(root).getCard().getChildrenUnmodifiable().get(0);
    }

    // the scroller of the menu rows, so tests can set its clock and play its flings by hand
    private static FingerScroller scroller(MobileRoot root) {
        return (FingerScroller) menuRows(root).getProperties().get(Scrolling.class);
    }

    /**
     * A finger that presses on the node, moves at a steady speed, and lifts with the last drag. The screen reports a
     * drag every 8 ms on the clock of the scroller.
     *
     * @param pixelsPerSecond of the content toward its end, positive for a finger that moves up
     */
    private static void flick(FingerScroller scrolling, Node target, Point2D from, double pixelsPerSecond, int drags) {
        long[] nanos = {0};
        scrolling.nanoTime = () -> nanos[0];
        fire(target, MouseEvent.MOUSE_PRESSED, from);
        var at = from;
        for (int i = 1; i <= drags; i++) {
            nanos[0] = i * TOUCH_NANOS;
            at = from.add(0, -pixelsPerSecond * i * TOUCH_NANOS * 1E-9);
            fire(target, MouseEvent.MOUSE_DRAGGED, at);
        }
        fire(target, MouseEvent.MOUSE_RELEASED, at);
    }

    // [px] how far the same flick takes a page of the theme after the lift
    private static double pageFlingWay(double pixelsPerSecond, int drags) {
        var filler = new Region();
        filler.setMinHeight(20000);
        var scroll = new ScrollPane(filler);
        new Scene(scroll, 300, 400);
        var scrolling = FingerScroller.install(scroll);
        // the first pass creates the skin
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        // from the middle, where either way has room
        scroll.setVvalue(0.5);
        scroll.layout();
        flick(scrolling, filler, new Point2D(150, 300), pixelsPerSecond, drags);
        double released = Scrolling.getVerticalOffset(scroll);
        if (scrolling.fling.getStatus() == Animation.Status.RUNNING) {
            scrolling.fling.interpolate(1);
        }
        return Scrolling.getVerticalOffset(scroll) - released;
    }

    // [px] how far the rubber band moves the rows past an end, or the scale that the stretch adds. 0 at rest.
    private static double pastTheEdge(Node content) {
        double past = 0;
        // checks every parent up to the scroller
        for (Node node = content; node != null && !(node.getProperties().get(Scrolling.class) instanceof FingerScroller); node = node.getParent()) {
            for (var transform : node.getTransforms()) {
                if (transform instanceof Translate shift) {
                    past += Math.abs(shift.getY());
                } else if (transform instanceof Scale stretch) {
                    past += Math.abs(stretch.getY() - 1);
                }
            }
        }
        return past;
    }

    // at the node, synthesized as from a touch
    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene) {
        Event.fireEvent(target, new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // the node that opens the menu with a touch. It is the arrow of a SplitMenuButton and of a DatePicker, whose field
    // is for typing.
    private static Node opener(Control control) {
        return control instanceof SplitMenuButton || control instanceof DatePicker ? control.lookup(".arrow-button") : control;
    }

    // UIMenu covers its control, but opens below a SplitMenuButton, whose label is a separate button. A calendar also
    // opens below its field.
    private static boolean coversItsControl(MobileOs platform, String kind) {
        return platform.isIos() && !kind.equals("SplitMenuButton") && !kind.equals("DatePicker");
    }

    // [px] where the container starts: at the left edge of the control, but at least 8 px inside the sides of the root
    private static double left(Bounds box, Bounds card, MobileRoot root) {
        return Math.max(8, Math.min(box.getMinX(), root.getWidth() - 8 - card.getWidth()));
    }

    // The control at a point of a page that counts its layouts, next to a node that counts its CSS passes. The page is
    // in the root of the scene.
    private static CountedPage page(Control control, double x, double y) throws Exception {
        var page = FxTestToolkit.runAndWait(() -> new CountedPage(control));
        FxTestToolkit.showScene(() -> {
            control.relocate(x, y);
            return new Scene(page.root);
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> {
            page.scene = page.root.getScene();
            page.scene.getStylesheets().add(COUNTED);
        });
        FxTestToolkit.waitForEvents();
        return page;
    }

    private static final class CountedPage {

        CountedPage(Control control) {
            content = new CountingPane();
            counted = new CountingRegion();
            content.getChildren().addAll(counted, control);
            root = new CountingRoot(content);
        }

        final CountingPane content;
        final CountingRegion counted;
        final CountingRoot root;
        Scene scene;

    }

    private static final class CountingPane extends Pane {

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        int layouts;

    }

    private static final class CountingRoot extends MobileRoot {

        CountingRoot(Node content) {
            super(content);
        }

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        int layouts;

    }

    // CssStyleHelper asks for the meta data once per pass over a node that has styles
    private static final class CountingRegion extends Region {

        CountingRegion() {
            getStyleClass().add("counted");
            setPickOnBounds(false);
        }

        @Override
        public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
            styled++;
            return super.getCssMetaData();
        }

        @Override
        protected void layoutChildren() {
            layouts++;
        }

        int styled;
        int layouts;

    }

    private static SceneMenu menu(MobileRoot root) {
        for (Node overlay : root.getLayer(Layer.MENU).getNodes()) {
            if (overlay instanceof SceneMenu menu) {
                return menu;
            }
        }
        return null;
    }

    // the lifted preview of a control, or null
    private static Region preview(MobileRoot root) {
        var menu = menu(root);
        return menu == null ? null : (Region) menu.lookup(".scene-menu > .preview");
    }

    private static Bounds cardBounds(MobileRoot root) {
        var card = menu(root).getCard();
        return root.sceneToLocal(Nodes.getSceneBounds(card));
    }

    // [px] the radius of the blur that the lift puts on a node under the menus
    private static double blurRadius(Node node) {
        return ((GaussianBlur) node.getEffect()).getRadius();
    }


    // the rows of a menu, the filled cells of a list, or the days of the month in a calendar
    private static List<Node> rows(MobileRoot root) {
        var card = menu(root).getCard();
        if (card.lookup(".calendar-view") != null) {
            return card.lookupAll(".day").stream().filter(day -> day.isVisible() && day.getParent().getTranslateX() == 0).toList();
        }
        return List.copyOf(card.lookupAll(card.lookup(".list-view") == null ? ".menu-item" : ".list-cell:filled"));
    }

    // the exposed dropdown menu on Android passes a tap beside it on to the node below
    private static boolean passesOn(MobileOs platform, String kind) {
        return platform.isAndroid() && (kind.equals("ChoiceBox") || kind.equals("ComboBox"));
    }

    // Three items and a separator. They log the fired actions, and the menu logs the same window events as in a stock
    // window.
    private static ContextMenu contextMenu(List<String> events, List<String> fired) {
        var menu = new ContextMenu(new MenuItem("Copy"), new MenuItem("Share"), new SeparatorMenuItem(), new MenuItem("Delete"));
        menu.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
        menu.setOnShowing(event -> events.add("showing"));
        menu.setOnShown(event -> events.add("shown"));
        menu.setOnHiding(event -> events.add("hiding"));
        menu.setOnHidden(event -> events.add("hidden"));
        return menu;
    }

    // a long press or a right click on the node, as the scene sends it
    private static void request(Node target, Point2D scene) {
        Event.fireEvent(target, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, scene.getX(), scene.getY(),
                scene.getX(), scene.getY(), false, null));
    }

    private static ListView<?> list(ComboBox<?> combo) {
        return (ListView<?>) ((ComboBoxListViewSkin<?>) combo.getSkin()).getPopupContent();
    }

    private static ListCell<?> cell(ListView<?> list, int index) {
        for (Node node : list.lookupAll(".list-cell")) {
            if (node instanceof ListCell<?> cell && cell.getIndex() == index && cell.isVisible()
                    && cell.getParent() != null && cell.getParent().getStyleClass().contains("sheet")) {
                return cell;
            }
        }
        throw new AssertionError("no cell " + index);
    }

    // the list and the bounds of its rows relative to it, measured on the screen for a window
    private static List<String> listShape(ComboBox<?> combo, boolean onScreen) {
        var list = list(combo);
        var box = onScreen ? list.localToScreen(list.getLayoutBounds()) : Nodes.getSceneBounds(list);
        var shape = new ArrayList<String>();
        shape.add(describe(box, box));
        shape.add("padding " + list.getPadding());
        for (int i = 0; i < combo.getItems().size(); i++) {
            var cell = cell(list, i);
            shape.add(cell.getStyleClass() + " " + describe(onScreen ? cell.localToScreen(cell.getLayoutBounds()) : Nodes.getSceneBounds(cell), box)
                    + " " + cell.getText() + " " + cell.getFont().getSize() + (cell.isSelected() ? " selected" : ""));
        }
        return shape;
    }

    private static String text(Node row) {
        return ((javafx.scene.control.Label) row.lookup(".label")).getText();
    }

    // Relative to the box. The rounding also removes the sign of a negative zero, which a window position can cause.
    private static String describe(Bounds bounds, Bounds box) {
        return String.format("%.1f,%.1f %.1fx%.1f", tenths(bounds.getMinX() - box.getMinX()), tenths(bounds.getMinY() - box.getMinY()),
                bounds.getWidth(), bounds.getHeight());
    }

    private static double tenths(double value) {
        return Math.round(value * 10) / 10.0 + 0.0;
    }

    private static boolean isInside(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    private static Scale scale(Node frame) {
        return frame.getTransforms().stream().filter(transform -> transform instanceof Scale).map(transform -> (Scale) transform).findFirst().orElseThrow();
    }

    // the stock window with the menu or list of the control, null without one
    private static PopupControl window(Node owner) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == owner
                    || window instanceof PopupControl popup && popup.getSkin() != null && popup.getSkin().getSkinnable() == owner) {
                return (PopupControl) window;
            }
        }
        return null;
    }

    private static void show(Control control) {
        if (control instanceof MenuButton button) {
            button.show();
        } else if (control instanceof ComboBoxBase<?> box) {
            box.show();
        } else {
            ((ChoiceBox<?>) control).show();
        }
    }

    private static void hide(Control control) {
        if (control instanceof MenuButton button) {
            button.hide();
        } else if (control instanceof ComboBoxBase<?> box) {
            box.hide();
        } else {
            ((ChoiceBox<?>) control).hide();
        }
    }

    private static boolean isShowing(Control control) {
        return control instanceof MenuButton button ? button.isShowing()
                : control instanceof ComboBoxBase<?> box ? box.isShowing() : ((ChoiceBox<?>) control).isShowing();
    }

    private static Point2D sceneCenter(Node node) {
        return node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
    }

    // A finger that moves through the scene in steps of 10 px, with the pointer events that Glass sends. On Android the
    // pointer moves to the press and stays there after the lift. On iOS the pointer enters the window at the press and
    // exits it after the lift.
    private static void touch(Scene scene, boolean ios, Point2D from, Point2D to) {
        FxTestToolkit.runAndWait(() -> {
            glass(scene, ios ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED, from);
            FakeTouch.press(scene, from.getX(), from.getY());
            slide(scene, from, to);
            FakeTouch.release(scene, to.getX(), to.getY());
            if (ios) {
                glass(scene, MouseEvent.MOUSE_EXITED, to);
            }
        });
    }

    // a finger that is down, in steps of 10 px
    private static void slide(Scene scene, Point2D from, Point2D to) {
        int steps = (int) Math.ceil(from.distance(to) / 10);
        for (int i = 1; i <= steps; i++) {
            var at = from.add(to.subtract(from).multiply(i / (double) steps));
            FakeTouch.moveTo(scene, at.getX(), at.getY());
        }
    }

    // picked by the scene, which makes the enter and exit events of the nodes, synthesized as from a touch
    private static void glass(Scene scene, EventType<MouseEvent> type, Point2D at) {
        boolean button = type == MouseEvent.MOUSE_PRESSED || type == MouseEvent.MOUSE_DRAGGED || type == MouseEvent.MOUSE_RELEASED;
        boolean down = button && type != MouseEvent.MOUSE_RELEASED;
        double screenX = scene.getWindow().getX() + scene.getX() + at.getX();
        double screenY = scene.getWindow().getY() + scene.getY() + at.getY();
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), screenX, screenY,
                button ? MouseButton.PRIMARY : MouseButton.NONE, 1, false, false, false, false,
                down, false, false, true, false, false, null));
    }

    // without Android's DatePicker, which opens a dialog
    private static List<String> inScene(MobileOs platform) {
        return IN_SCENE.stream().filter(kind -> !platform.isAndroid() || !kind.equals("DatePicker")).toList();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    // the themes whose DatePicker shows its calendar in a menu, Android's opens a dialog (DatePickerDialogTest)
    private static final MobileOs[] CALENDAR_IN_MENU = {MobileOs.IOS};
    // the menus of rows
    private static final List<String> KINDS = List.of("MenuButton", "SplitMenuButton", "ChoiceBox");
    // all controls that show on the menu layer, including the list of a ComboBox and the calendar of a DatePicker
    private static final List<String> IN_SCENE = List.of("MenuButton", "SplitMenuButton", "ChoiceBox", "ComboBox", "DatePicker");
    private static final List<String> STATES = List.of("checked", "disabled");
    private static final double DRAG = 100;
    // between two samples of a touch screen
    private static final long TOUCH_NANOS = 8_000_000;
    private static final double FRAME_SECONDS = 1 / 120.0;
    private static final String COUNTED = "data:text/css,.counted { -fx-opacity: 1; } .counted:test { -fx-opacity: 0.5; }";

}
