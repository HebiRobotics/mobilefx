package us.hebi.graalvm.mobile.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.animation.Animation;
import javafx.application.Application;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.MobileRoot.Layer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The menus of a MenuButton and a ChoiceBox under a {@link MobileRoot}: in the scene on the root's menu layer
 * with the stock menu's size, rows and place and no window, while the same controls without a root keep the
 * stock window ({@link PopupsTest}). Showing one, lighting a row and closing it lays out and restyles neither
 * the page nor another layer and leaves no listener on the control, the container with its shadow stays
 * cached while a row lights up, a press beside it only closes it except beside a ChoiceBox's in the Android
 * theme, and back, Escape and a navigation close it.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SceneMenuTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterEach
    public void hideMenus() {
        FxPlatform.runAndWait(() -> {
            List.copyOf(Window.getWindows()).stream().filter(window -> window instanceof PopupWindow).forEach(Window::hide);
            MobileTheme.setSystemSafeArea(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    // plan B.57 section 2: the two tests that pin the rule
    @Test
    public void rootShowsTheMenuInTheSceneAndNoRootInAWindow() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var plain = control(platform, kind);
                FxPlatform.showScene(() -> new Scene(new VBox(plain)), 393, 700);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> show(plain));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertNotNull(window(plain), what + ": the stock window without a root");
                    assertTrue(window(plain).isShowing(), what);
                    hide(plain);
                });

                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertTrue(isShowing(control), what);
                    assertNull(window(control), what + ": no window under a root");
                    assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), what);
                    var menu = menu(page.root);
                    assertNotNull(menu, what + ": on the menu layer");
                    assertTrue(menu.isShowing(), what);
                    assertEquals(page.root.getWidth(), menu.getWidth(), what + ": fills the layer");
                    assertEquals(page.root.getHeight(), menu.getHeight(), what);
                    if (control instanceof MenuButton button) {
                        // the skin's stock menu, which shows without a root, keeps the button's items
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

    // the container as large as the stock menu's, at the same place from its control, with the same rows
    @Test
    public void sameSizeRowsAndPlaceAsTheStockMenu() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var plain = control(platform, kind);
                FxPlatform.showScene(() -> {
                    var pane = new Pane(plain);
                    plain.relocate(100, 60);
                    return new Scene(pane);
                }, 393, 700);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> show(plain));
                FxPlatform.waitForEvents();
                var stock = FxPlatform.runAndWait(() -> {
                    var content = (Region) window(plain).getSkin().getNode();
                    var box = plain.localToScreen(plain.getLayoutBounds());
                    var shape = new ArrayList<String>();
                    shape.add(describe(content.localToScreen(content.getLayoutBounds()), box));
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
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var card = menu(page.root).getCard();
                    var box = control.localToScene(control.getLayoutBounds());
                    var shape = new ArrayList<String>();
                    shape.add(describe(card.localToScene(card.getLayoutBounds()), box));
                    shape.add("padding " + card.getPadding());
                    for (Node row : card.lookupAll(".menu-item")) {
                        shape.add(row.getStyleClass() + " " + describe(row.localToScene(row.getLayoutBounds()), box) + " " + text(row)
                                + " " + row.getPseudoClassStates().stream().map(Object::toString).filter(STATES::contains).sorted().toList());
                    }
                    for (Node line : card.lookupAll(".separator")) {
                        shape.add("separator " + describe(line.localToScene(line.getLayoutBounds()), box));
                    }
                    assertEquals(stock, shape, what);
                    hide(control);
                });
            }
        }
    }

    // plan B.57 section 4 (a) to (c) for a menu, on real pulses
    @Test
    public void menuNeverLaysOutOrRestylesThePageOrAnotherLayer() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                var other = FxPlatform.runAndWait(CountingRegion::new);
                FxPlatform.runAndWait(() -> page.root.show(Layer.POPOVER, other));
                FxPlatform.waitForEvents();
                // a positive control: both count
                int layouts = page.content.layouts;
                int styled = page.counted.styled;
                FxPlatform.runAndWait(() -> {
                    page.content.requestLayout();
                    page.counted.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true);
                });
                FxPlatform.waitForEvents();
                assertTrue(page.content.layouts > layouts && page.counted.styled > styled, what + ": the counters count");
                layouts = page.content.layouts;
                styled = page.counted.styled;
                int otherLayouts = other.layouts;
                int otherStyled = other.styled;
                int rootLayouts = page.root.layouts;

                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                var row = FxPlatform.runAndWait(() -> rows(page.root).get(1));
                var onRow = FxPlatform.runAndWait(() -> sceneCenter(row));
                FxPlatform.runAndWait(() -> glass(page.scene, MouseEvent.MOUSE_PRESSED, onRow));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), what + ": the row under the finger");
                    // (e) the container and its shadow are a node of their own, cached, which a lit row is not part of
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
                        glass(page.scene, MouseEvent.MOUSE_DRAGGED, onRow.add(0, 10 * i));
                    }
                    glass(page.scene, MouseEvent.MOUSE_RELEASED, onRow.add(0, 300));
                    assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE), what);
                    assertTrue(isShowing(control), what);
                });
                FxPlatform.waitForEvents();
                var menu = FxPlatform.runAndWait(() -> menu(page.root));
                FxPlatform.runAndWait(() -> hide(control));
                FxPlatform.waitForEvents();

                assertEquals(layouts, page.content.layouts, what + ": the page was not laid out");
                assertEquals(styled, page.counted.styled, what + ": no CSS pass over the page");
                assertEquals(otherLayouts, other.layouts, what + ": the other layer was not laid out");
                assertEquals(otherStyled, other.styled, what + ": no CSS pass over the other layer");
                assertEquals(rootLayouts, page.root.layouts, what + ": the root was not laid out");

                // At rest the menu listens to nothing: a control that moves asks a showing menu for a layout
                FxPlatform.runAndWait(() -> {
                    assertNull(menu.getParent(), what);
                    menu.layout();
                    assertFalse(menu.isNeedsLayout(), what);
                    control.relocate(120, 90);
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    control.getLocalToSceneTransform();
                    assertFalse(menu.isNeedsLayout(), what + ": no listener on the control after the hide");
                    page.root.hide(Layer.POPOVER, other);
                });
            }
        }
    }

    // UIMenu over the capsule that the iOS theme draws 5 pt inside the control, down from its top in the upper half
    // of the root and up from its bottom in the lower half. Material's below the control, above it without room.
    // 8 px from the root's sides, inside the safe area and above the keyboard, and it follows its control.
    @Test
    public void placedAtItsControlInsideTheRoot() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = isOver(platform, kind);
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                // upper half, lower half, at the right and at the left edge
                for (Point2D at : List.of(new Point2D(100, 60), new Point2D(100, 600), new Point2D(280, 60), new Point2D(0, 60))) {
                    FxPlatform.runAndWait(() -> {
                        control.relocate(at.getX(), at.getY());
                        show(control);
                    });
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        var where = what + " at " + at;
                        var box = control.localToScene(control.getLayoutBounds());
                        var card = cardBounds(page.root);
                        boolean lower = at.getY() > 300;
                        if (ios) {
                            assertEquals(lower ? box.getMaxY() - 5 : box.getMinY() + 5, lower ? card.getMaxY() : card.getMinY(), 0.5, where + ": at the capsule's edge");
                        } else {
                            assertEquals(lower ? box.getMinY() : box.getMaxY(), lower ? card.getMaxY() : card.getMinY(), 0.5, where + ": at the control's edge");
                        }
                        assertTrue(card.getMinX() >= 8 && card.getMaxX() <= page.root.getWidth() - 8, where + ": 8 px from the sides " + card);
                        if (at.getX() == 100) {
                            assertEquals(box.getMinX(), card.getMinX(), 0.5, where + ": from the control's left");
                        } else {
                            assertEquals(at.getX() == 0 ? 8 : page.root.getWidth() - 8, at.getX() == 0 ? card.getMinX() : card.getMaxX(), 0.5, where);
                        }
                        assertTrue(card.getMinY() >= 0 && card.getMaxY() <= page.root.getHeight(), where + ": inside the root " + card);
                        hide(control);
                    });
                }

                // follows a control that moves, e.g. with a page that scrolls
                FxPlatform.runAndWait(() -> {
                    control.relocate(100, 60);
                    show(control);
                });
                FxPlatform.waitForEvents();
                var before = FxPlatform.runAndWait(() -> cardBounds(page.root));
                FxPlatform.runAndWait(() -> control.relocate(130, 100));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var after = cardBounds(page.root);
                    assertEquals(before.getMinX() + 30, after.getMinX(), 0.5, what + ": follows its control");
                    assertEquals(before.getMinY() + 40, after.getMinY(), 0.5, what);
                    hide(control);
                });

                // the system bars and the keyboard
                FxPlatform.runAndWait(() -> {
                    MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(59, 20, 34, 30)));
                    control.relocate(0, 20);
                    show(control);
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    assertEquals(38, card.getMinX(), 0.5, what + ": the margin from the safe area");
                    if (ios) {
                        assertEquals(59, card.getMinY(), 0.5, what + ": below the status bar");
                    }
                    hide(control);
                    // above the keyboard as a page keeps it, without room for the menu on either side
                    control.relocate(100, 250);
                    page.root.setKeyboard(300, Duration.ZERO, null);
                    show(control);
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    assertTrue(card.getMaxY() <= page.root.getHeight() - 300, what + ": above the keyboard " + card);
                    assertTrue(card.getMinY() >= 59, what + ": in the safe area " + card);
                    page.root.setKeyboard(0, Duration.ZERO, null);
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    assertTrue(card.getMaxY() > page.root.getHeight() - 300, what + ": back down with the keyboard " + card);
                    hide(control);
                    MobileTheme.setSystemSafeArea(null);
                });
            }
        }
    }

    // taller than its room it fills the room, scrolls with a finger that picks nothing, and opens on the selected item
    @Test
    public void tallMenuScrollsInItsRoom() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = isOver(platform, kind);
                var what = platform + " " + kind;
                var fired = new ArrayList<String>();
                var control = tall(platform, kind, fired);
                var page = page(control, 100, 200);
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                var row = FxPlatform.runAndWait(() -> {
                    var box = control.localToScene(control.getLayoutBounds());
                    var card = cardBounds(page.root);
                    if (ios) {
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
                    // one that shows, in the middle of the menu
                    return rows.stream().filter(candidate -> Math.abs(sceneCenter(candidate).getY() - (card.getMinY() + card.getHeight() / 2)) <= 24)
                            .findFirst().orElseThrow();
                });
                FxPlatform.runAndWait(() -> {
                    long[] nanos = {0};
                    scrolling(page.root).nanoTime = () -> nanos[0];
                    var onRow = sceneCenter(row);
                    glass(page.scene, MouseEvent.MOUSE_PRESSED, onRow);
                    for (int i = 1; i <= 10; i++) {
                        nanos[0] += TOUCH_NANOS;
                        glass(page.scene, MouseEvent.MOUSE_DRAGGED, onRow.add(0, -10 * i));
                    }
                    // held still before the lift, which then flings nothing
                    nanos[0] += 200_000_000;
                    glass(page.scene, MouseEvent.MOUSE_RELEASED, onRow.add(0, -100));
                    assertTrue(isShowing(control), what + ": open after the drag");
                    assertEquals(List.of(), fired, what + ": a drag picks nothing");
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    // from where the finger left the slop
                    assertEquals(-90, sceneCenter(row).getY() - (cardBounds(page.root).getMinY() + cardBounds(page.root).getHeight() / 2), 25, what + ": followed the finger");
                    hide(control);
                });
            }
        }
    }

    // A flick goes on after the lift as far as the same flick takes a page of the theme, UIScrollView's decay or
    // OverScroller's spline, also under reduced motion as a page's. A slow lift leaves the rows where they are.
    @Test
    public void flickCoastsAsFarAsAPage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = platform == MobileOs.IOS;
                var what = platform + " " + kind;
                var fired = new ArrayList<String>();
                var control = tall(platform, kind, fired);
                var page = page(control, 100, 200);
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var rows = menuRows(page.root);
                    var scrolling = scrolling(page.root);
                    for (double speed : new double[]{1000, 3000, -1000}) {
                        // from the middle, where either way has room
                        rows.scrollPixels(rows.maxScroll() / 2 - rows.getScroll());
                        menu(page.root).layout();
                        var row = rows(page.root).get(20);
                        flick(scrolling, row, sceneCenter(row), speed, 16);
                        double released = rows.getScroll();
                        assertEquals(Animation.Status.RUNNING, scrolling.fling.getStatus(), what + " at " + speed + ": goes on after the lift");
                        scrolling.fling.interpolate(1);
                        double page1 = pageFlingWay(speed, 16);
                        double way = rows.getScroll() - released;
                        // a menu shorter than a fast fling's way ends at its edge
                        double room = speed > 0 ? rows.maxScroll() - released : -released;
                        assertEquals(Math.abs(page1) < Math.abs(room) ? page1 : room, way, 0.5, what + " at " + speed + ": as far as a page");
                        scrolling.stop();
                    }
                    rows.scrollPixels(rows.maxScroll() / 2 - rows.getScroll());
                    menu(page.root).layout();
                    var row = rows(page.root).get(20);
                    flick(scrolling, row, sceneCenter(row), ios ? 200 : 40, 40);
                    double released = rows.getScroll();
                    assertTrue(released > rows.maxScroll() / 2, what + ": scrolled under the finger");
                    assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), what + ": stays after a slow lift");
                    assertEquals(0, pageFlingWay(ios ? 200 : 40, 40), 0, what + ": as a page");
                    assertEquals(List.of(), fired, what + ": a flick picks nothing");
                    assertTrue(isShowing(control), what + ": open after the flicks");
                    hide(control);
                });
            }
        }
    }

    // A press on rows that are on their way stops them where they are and chooses nothing, the next tap chooses
    @Test
    public void pressCatchesAFlingAndChoosesNothing() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var fired = new ArrayList<String>();
                var control = tall(platform, kind, fired);
                var page = page(control, 100, 200);
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var rows = menuRows(page.root);
                    var scrolling = scrolling(page.root);
                    rows.scrollPixels(-rows.getScroll());
                    menu(page.root).layout();
                    var first = rows(page.root).get(3);
                    flick(scrolling, first, sceneCenter(first), 1000, 16);
                    scrolling.fling.interpolate(0.1);
                    assertTrue(scrolling.fling.velocity > 300, what + ": still at " + scrolling.fling.velocity + " px/s");
                    double caught = rows.getScroll();
                    menu(page.root).layout();
                    var card = cardBounds(page.root);
                    // not the ChoiceBox's selected one, whose choice changes no value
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

    // A fling that reaches an end carries its speed past it: UIScrollView's bounce on iOS, EdgeEffect's stretch on
    // Android, and back to the end
    @Test
    public void flingIntoAnEndBouncesOrStretches() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = platform == MobileOs.IOS;
                var what = platform + " " + kind;
                var control = tall(platform, kind, new ArrayList<>());
                var page = page(control, 100, 200);
                FxPlatform.runAndWait(() -> {
                    // the rows go past an end only with motion
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
                    show(control);
                });
                var menu = FxPlatform.runAndWait(() -> menu(page.root));
                FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !menu.lookup(".menu-surface").getParent().isCache()));
                FxPlatform.runAndWait(() -> {
                    var rows = menuRows(page.root);
                    var scrolling = scrolling(page.root);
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
                    for (double s = 0; s < cycle; s += 0.001) {
                        bounce.interpolate(s / cycle);
                        peak = Math.max(peak, pastTheEdge(rows.getContent()));
                    }
                    assertTrue(peak > (ios ? 10 : 0.005), what + ": " + (ios ? "the rows' way past the start " : "the stretch ") + peak);
                    bounce.interpolate(1);
                    assertEquals(0, pastTheEdge(rows.getContent()), 0, what + ": back at the start");
                    assertEquals(0, rows.getScroll(), 0, what);
                    bounce.stop();
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                    hide(control);
                });
                FxPlatform.waitForEvents();
            }
        }
    }

    // A tap beside the menu closes it and goes no further, nor does a drag from there scroll the page. A ChoiceBox's
    // in the Android theme passes the tap on, as the exposed dropdown menu does (PopupsTest.outsideTapOnlyCloses).
    @Test
    public void outsideTapOnlyCloses() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean passesOn = platform == MobileOs.ANDROID && kind.equals("ChoiceBox");
                var clicks = new ArrayList<String>();
                var control = control(platform, kind);
                var toggle = FxPlatform.runAndWait(() -> new ToggleButton("Other"));
                var scroll = FxPlatform.runAndWait(() -> {
                    toggle.setOnMouseClicked(event -> clicks.add("click"));
                    var above = new Region();
                    above.setMinHeight(150);
                    var below = new Region();
                    below.setMinHeight(1200);
                    return new ScrollPane(new VBox(above, toggle, control, below));
                });
                var scene = FxPlatform.showScene(() -> new Scene(new MobileRoot(scroll)), 393, 600);
                FxPlatform.waitForEvents();
                var root = FxPlatform.runAndWait(() -> MobileRoot.of(scroll));
                for (boolean drag : new boolean[]{false, true}) {
                    var what = platform + " " + kind + (drag ? " drag" : " tap");
                    FxPlatform.runAndWait(() -> show(control));
                    FxPlatform.waitForEvents();
                    assertNotNull(FxPlatform.runAndWait(() -> menu(root)), what + ": open in the scene");
                    var onToggle = FxPlatform.runAndWait(() -> sceneCenter(toggle));
                    assertFalse(FxPlatform.runAndWait(() -> cardBounds(root).contains(onToggle)), what + ": beside the menu");
                    touch(scene, platform == MobileOs.IOS, onToggle, drag ? onToggle.add(0, -DRAG) : onToggle);
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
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
                    FxPlatform.waitForEvents();
                    if (passesOn && drag) {
                        // the page's fling takes the next press
                        continue;
                    }
                    var again = FxPlatform.runAndWait(() -> sceneCenter(toggle));
                    touch(scene, platform == MobileOs.IOS, again, again);
                    FxPlatform.runAndWait(() -> {
                        assertTrue(toggle.isSelected(), what + ": the next tap acts");
                        toggle.setSelected(false);
                        clicks.clear();
                    });
                }
            }
        }
    }

    // 10 px beside the container, over a button of the page: the press acts on the button or closes the menu,
    // never both and never neither (plan section 4 (d))
    @Test
    public void pressTenPixelsBesideTheMenu() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean passesOn = platform == MobileOs.ANDROID && kind.equals("ChoiceBox");
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                var toggle = FxPlatform.runAndWait(() -> {
                    var created = new ToggleButton("Under");
                    page.content.getChildren().add(created);
                    return created;
                });
                FxPlatform.runAndWait(() -> show(control));
                FxPlatform.waitForEvents();
                var beside = FxPlatform.runAndWait(() -> {
                    var card = cardBounds(page.root);
                    toggle.resizeRelocate(card.getMaxX(), card.getMinY() + 60, 100, 48);
                    return new Point2D(card.getMaxX() + 10, card.getMinY() + 84);
                });
                FxPlatform.waitForEvents();
                touch(page.scene, platform == MobileOs.IOS, beside, beside);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertFalse(isShowing(control), what + ": closed");
                    assertEquals(passesOn, toggle.isSelected(), what + ": the button under the press");
                });
            }
        }
    }

    // The box under a menu without a scrim closes it with its own tap, and opens it with the next
    @Test
    public void tapOnTheBoxOfAnOpenMenuCloses() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                var onBox = FxPlatform.runAndWait(() -> sceneCenter(opener(control)));
                FxPlatform.runAndWait(() -> glass(page.scene, MouseEvent.MOUSE_MOVED, new Point2D(300, 500)));
                for (String step : List.of("opens", "closes", "opens again", "closes again")) {
                    touch(page.scene, platform == MobileOs.IOS, onBox, onBox);
                    FxPlatform.waitForEvents();
                    assertEquals(step.startsWith("opens"), FxPlatform.runAndWait(() -> isShowing(control)), platform + " " + kind + ": a tap on the box " + step);
                    assertEquals(step.startsWith("opens"), FxPlatform.runAndWait(() -> menu(page.root) != null), platform + " " + kind + ": " + step);
                }
            }
        }
    }

    // UIMenu opens at the press and takes that finger: the row it slides over is lit and the one it lifts on chosen,
    // and a lift beside the menu leaves it open (PopupsTest.iosMenuTakesTheFingerThatOpenedIt). Android's opens at
    // the lift on the button. A SplitMenuButton's arrow is that button.
    @Test
    public void menuButtonTouchAsWithTheWindow() throws Exception {
        for (String kind : List.of("MenuButton", "SplitMenuButton")) {
            menuButtonTouchAsWithTheWindow(kind);
        }
    }

    private static void menuButtonTouchAsWithTheWindow(String kind) throws Exception {
        var fired = new ArrayList<String>();
        var button = (MenuButton) control(MobileOs.IOS, kind);
        FxPlatform.runAndWait(() -> {
            button.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
            button.setOnAction(event -> fired.add("action"));
        });
        var page = page(button, 100, 60);
        var onButton = FxPlatform.runAndWait(() -> sceneCenter(opener(button)));
        FxPlatform.runAndWait(() -> {
            glass(page.scene, MouseEvent.MOUSE_ENTERED, onButton);
            glass(page.scene, MouseEvent.MOUSE_PRESSED, onButton);
            assertTrue(button.isShowing(), "open at the press");
            var row = rows(page.root).get(2);
            var onRow = sceneCenter(row);
            slide(page.scene, onButton, onRow);
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), "the row under the finger");
            assertFalse(rows(page.root).get(1).getPseudoClassStates().contains(Gestures.ACTIVE), "the row it passed");
            glass(page.scene, MouseEvent.MOUSE_RELEASED, onRow);
            assertEquals(List.of("Three"), fired, "chosen at the lift, once");
            assertFalse(button.isShowing(), "closed by the choice");
            assertFalse(button.isArmed());
            fired.clear();
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var beside = onButton.add(-80, 0);
            glass(page.scene, MouseEvent.MOUSE_PRESSED, onButton);
            slide(page.scene, onButton, beside);
            glass(page.scene, MouseEvent.MOUSE_RELEASED, beside);
            assertTrue(button.isShowing(), "open after a lift beside the menu");
            assertNotNull(menu(page.root));
            assertEquals(List.of(), fired);
            assertFalse(button.isArmed());
            button.hide();

            glass(page.scene, MouseEvent.MOUSE_PRESSED, onButton);
            glass(page.scene, MouseEvent.MOUSE_RELEASED, onButton);
            assertTrue(button.isShowing(), "open after a tap");
            assertEquals(List.of(), fired);
            button.hide();
        });

        var material = (MenuButton) control(MobileOs.ANDROID, kind);
        var materialPage = page(material, 100, 60);
        var onMaterial = FxPlatform.runAndWait(() -> sceneCenter(opener(material)));
        FxPlatform.runAndWait(() -> {
            glass(materialPage.scene, MouseEvent.MOUSE_MOVED, onMaterial);
            glass(materialPage.scene, MouseEvent.MOUSE_PRESSED, onMaterial);
            assertFalse(material.isShowing(), kind + ": closed while held");
            assertTrue(material.isArmed(), kind + ": pressed while held");
            glass(materialPage.scene, MouseEvent.MOUSE_RELEASED, onMaterial);
            assertTrue(material.isShowing(), kind + ": open at the lift");
            assertNotNull(menu(materialPage.root), kind + ": in the scene");
            material.hide();
        });
    }

    // A SplitMenuButton's label is a button: armed under the finger, it fires the action at the lift and opens no
    // menu, and lets go of a finger that leaves it. The arrow opens the menu and fires nothing.
    @Test
    public void splitMenuButtonLabelFiresItsAction() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var fired = new ArrayList<String>();
            var split = (SplitMenuButton) control(platform, "SplitMenuButton");
            FxPlatform.runAndWait(() -> {
                split.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                split.setOnAction(event -> fired.add("action"));
            });
            var page = page(split, 100, 60);
            var onLabel = FxPlatform.runAndWait(() -> sceneCenter(split.lookup(".label")));
            var onArrow = FxPlatform.runAndWait(() -> sceneCenter(split.lookup(".arrow-button")));
            FxPlatform.runAndWait(() -> {
                glass(page.scene, MouseEvent.MOUSE_MOVED, onLabel);
                glass(page.scene, MouseEvent.MOUSE_PRESSED, onLabel);
                assertTrue(split.isArmed(), platform + ": pressed while held");
                assertFalse(split.isShowing(), platform + ": the label opens nothing");
                glass(page.scene, MouseEvent.MOUSE_RELEASED, onLabel);
                assertEquals(List.of("action"), fired, platform + ": fired at the lift, once");
                assertFalse(split.isArmed(), platform.name());
                assertFalse(split.isShowing(), platform.name());
                assertNull(menu(page.root), platform.name());
                fired.clear();

                var beside = onLabel.add(0, 200);
                glass(page.scene, MouseEvent.MOUSE_PRESSED, onLabel);
                slide(page.scene, onLabel, beside);
                assertFalse(split.isArmed(), platform + ": let go beside the button");
                glass(page.scene, MouseEvent.MOUSE_RELEASED, beside);
                assertEquals(List.of(), fired, platform + ": no action after sliding off");
            });
            touch(page.scene, platform == MobileOs.IOS, onArrow, onArrow);
            FxPlatform.waitForEvents();
            var onRow = FxPlatform.runAndWait(() -> {
                assertTrue(split.isShowing(), platform + ": the arrow opens the menu");
                assertNotNull(menu(page.root), platform + ": in the scene");
                assertEquals(List.of(), fired, platform + ": the arrow fires nothing");
                return sceneCenter(rows(page.root).get(1));
            });
            touch(page.scene, platform == MobileOs.IOS, onRow, onRow);
            FxPlatform.runAndWait(() -> {
                assertEquals(List.of("Two"), fired, platform + ": the row's own action");
                assertFalse(split.isShowing(), platform + ": closed by the choice");
            });
        }
    }

    // a tap on a row acts once and closes, on a ChoiceBox it selects, and a disabled row does nothing
    @Test
    public void tapOnARowChoosesOnce() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var fired = new ArrayList<String>();
            var choice = (ChoiceBox<String>) control(platform, "ChoiceBox");
            FxPlatform.runAndWait(() -> choice.valueProperty().addListener((observable, old, value) -> fired.add(value)));
            var page = page(choice, 100, 60);
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            var onRow = FxPlatform.runAndWait(() -> sceneCenter(rows(page.root).get(2)));
            touch(page.scene, platform == MobileOs.IOS, onRow, onRow.add(0, 3));
            FxPlatform.runAndWait(() -> {
                assertEquals(List.of("Three"), fired, platform + ": selected once");
                assertEquals(2, choice.getSelectionModel().getSelectedIndex(), platform.name());
                assertFalse(choice.isShowing(), platform + ": closed by the tap");
                assertNull(menu(page.root), platform.name());
                choice.show();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var rows = rows(page.root);
                assertTrue(rows.get(2).getPseudoClassStates().stream().anyMatch(state -> state.toString().equals("checked")), platform + ": the mark on the new selection");
                assertFalse(rows.get(1).getPseudoClassStates().stream().anyMatch(state -> state.toString().equals("checked")), platform.name());
                choice.hide();
            });

            var button = (MenuButton) control(platform, "MenuButton");
            FxPlatform.runAndWait(() -> {
                fired.clear();
                button.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
                button.getItems().get(3).setDisable(true);
            });
            var buttonPage = page(button, 100, 60);
            FxPlatform.runAndWait(button::show);
            FxPlatform.waitForEvents();
            var onDisabled = FxPlatform.runAndWait(() -> sceneCenter(rows(buttonPage.root).get(3)));
            touch(buttonPage.scene, platform == MobileOs.IOS, onDisabled, onDisabled);
            assertTrue(FxPlatform.runAndWait(button::isShowing), platform + ": a disabled row keeps the menu");
            var onFirst = FxPlatform.runAndWait(() -> sceneCenter(rows(buttonPage.root).get(0)));
            touch(buttonPage.scene, platform == MobileOs.IOS, onFirst, onFirst);
            FxPlatform.runAndWait(() -> {
                assertEquals(List.of("One"), fired, platform + ": fired once");
                assertFalse(button.isShowing(), platform + ": closed by the tap");
            });
        }
    }

    // back and Escape through the root, and a navigation
    @Test
    public void backEscapeAndANavigationCloseIt() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxPlatform.runAndWait(() -> {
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
    @Test
    public void closesWhenItsControlLeavesTheScene() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                for (String leaves : List.of("the control", "its page")) {
                    var what = platform + " " + kind + " without " + leaves;
                    var control = control(platform, kind);
                    var page = page(control, 100, 60);
                    FxPlatform.runAndWait(() -> show(control));
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        assertNotNull(menu(page.root), what + ": open");
                        if (leaves.equals("its page")) {
                            page.root.setContent(new Region());
                        } else {
                            page.content.getChildren().remove(control);
                        }
                    });
                    FxPlatform.waitForEvents();
                    FxPlatform.runAndWait(() -> {
                        assertNull(menu(page.root), what + ": gone with it");
                        assertFalse(isShowing(control), what);
                    });
                }
            }
        }
    }

    // a root that is in no scene has none to watch for a press beside an Android dropdown
    @Test
    public void showsOnARootWithoutAScene() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            var opener = new Region();
            var root = new MobileRoot(new Pane(opener));
            var menu = new SceneMenu(opener, true, () -> {
            });
            menu.show(root, List.of(new MenuItem("One"), new MenuItem("Two")), -1, false);
            assertTrue(menu.isShowing());
            assertSame(menu, menu(root));
            menu.close();
            assertNull(menu(root));
        });
    }

    // UIMenu's spring from its control and back, Material's expansion from the control's edge and its fade out,
    // none under reduced motion
    @Test
    public void opensAndClosesWithMotionUnlessReduced() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            for (String kind : KINDS) {
                boolean ios = platform == MobileOs.IOS;
                var what = platform + " " + kind;
                var control = control(platform, kind);
                var page = page(control, 100, 60);
                FxPlatform.runAndWait(() -> {
                    show(control);
                    var frame = menu(page.root).lookup(".menu-surface").getParent();
                    assertEquals(1, scale(frame).getY(), 0, what + ": at rest under reduced motion");
                    assertEquals(1, frame.getOpacity(), 0, what);
                    hide(control);
                    assertNull(menu(page.root), what + ": gone at once under reduced motion");
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
                });
                FxPlatform.waitForEvents();
                var menu = FxPlatform.runAndWait(() -> {
                    show(control);
                    var shown = menu(page.root);
                    var frame = shown.lookup(".menu-surface").getParent();
                    assertEquals(ios ? 0.6 : 1, scale(frame).getX(), 1E-9, what + ": grows from its control");
                    assertEquals(ios ? 0.6 : 0.5, scale(frame).getY(), 1E-9, what);
                    assertEquals(0, scale(frame).getPivotY(), 0, what + ": from its edge at the control");
                    assertEquals(0, frame.getOpacity(), 0, what + ": fades in");
                    assertTrue(frame.isCache(), what + ": a texture while it moves");
                    return shown;
                });
                FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !menu.lookup(".menu-surface").getParent().isCache()));
                FxPlatform.runAndWait(() -> {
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
                FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> menu.getParent() == null));
                FxPlatform.runAndWait(() -> {
                    // opens again while the last close still runs
                    show(control);
                    hide(control);
                    show(control);
                    assertSame(menu, menu(page.root), what);
                    assertTrue(menu.isShowing(), what);
                    assertFalse(menu.isMouseTransparent(), what);
                    hide(control);
                    MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
                });
                FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> menu.getParent() == null));
            }
        }
    }

    // a Menu's row shows its items in place, under a row that leads back
    @Test
    public void submenuShowsInPlace() throws Exception {
        var fired = new ArrayList<String>();
        var more = new Menu("More", null, new MenuItem("Inner"), new MenuItem("Other"));
        var button = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.IOS);
            more.getItems().forEach(item -> item.setOnAction(event -> fired.add(item.getText())));
            return new MenuButton("Menu", null, new MenuItem("One"), new SeparatorMenuItem(), more);
        });
        var page = page(button, 100, 60);
        FxPlatform.runAndWait(button::show);
        FxPlatform.waitForEvents();
        var onMore = FxPlatform.runAndWait(() -> sceneCenter(rows(page.root).get(1)));
        touch(page.scene, true, onMore, onMore);
        FxPlatform.waitForEvents();
        var onBack = FxPlatform.runAndWait(() -> {
            assertTrue(button.isShowing(), "open with the submenu");
            assertTrue(more.isShowing());
            assertEquals(List.of("More", "Inner", "Other"), rows(page.root).stream().map(SceneMenuTest::text).toList());
            return sceneCenter(rows(page.root).get(0));
        });
        touch(page.scene, true, onBack, onBack);
        FxPlatform.waitForEvents();
        var again = FxPlatform.runAndWait(() -> {
            assertFalse(more.isShowing());
            assertEquals(List.of("One", "More"), rows(page.root).stream().map(SceneMenuTest::text).toList());
            return sceneCenter(rows(page.root).get(1));
        });
        touch(page.scene, true, again, again);
        FxPlatform.waitForEvents();
        var onInner = FxPlatform.runAndWait(() -> sceneCenter(rows(page.root).get(1)));
        touch(page.scene, true, onInner, onInner);
        FxPlatform.runAndWait(() -> {
            assertEquals(List.of("Inner"), fired);
            assertFalse(button.isShowing(), "closed by the choice");
            assertFalse(more.isShowing());
        });
    }

    @Test
    public void rolesForAScreenReader() throws Exception {
        var choice = control(MobileOs.IOS, "ChoiceBox");
        var page = page(choice, 100, 60);
        FxPlatform.runAndWait(() -> show(choice));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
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
            hide(choice);
        });
    }

    // four items, the second selected in a ChoiceBox
    private static Control control(MobileOs platform, String kind) {
        return FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            if (kind.equals("ChoiceBox")) {
                var choice = new ChoiceBox<String>();
                choice.getItems().addAll("One", "Two", "Three", "Four");
                choice.getSelectionModel().select(1);
                return choice;
            }
            var button = kind.equals("SplitMenuButton") ? new SplitMenuButton() : new MenuButton();
            button.setText("Menu");
            button.getItems().addAll(new MenuItem("One"), new MenuItem("Two"), new MenuItem("Three"), new MenuItem("Four"));
            return button;
        });
    }

    // forty items, more than fit, the twenty-first selected in a ChoiceBox. An item that is chosen adds its text.
    private static Control tall(MobileOs platform, String kind, List<String> fired) {
        return FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            if (kind.equals("ChoiceBox")) {
                var choice = new ChoiceBox<String>();
                choice.getItems().addAll(IntStream.range(0, 40).mapToObj(i -> "Item " + i).toList());
                choice.getSelectionModel().select(20);
                choice.valueProperty().addListener((observable, old, value) -> fired.add(value));
                return choice;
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

    // the scroller of the menu's rows, whose clock a test sets and whose fling it plays by hand
    private static Scrolling scrolling(MobileRoot root) {
        return (Scrolling) menuRows(root).getProperties().get(Scrolling.class);
    }

    /**
     * A finger that goes down on the node at the point, moves at a steady speed in drags that the screen reports
     * every 8 ms on the scroller's clock, and lifts with the last one
     *
     * @param pixelsPerSecond of the content toward its end, so of a finger that moves up
     */
    private static void flick(Scrolling scrolling, Node target, Point2D from, double pixelsPerSecond, int drags) {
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
        var scrolling = Scrolling.install(scroll);
        // the first pass creates the skin
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        // from the middle, where either way has room
        scroll.setVvalue(0.5);
        scroll.layout();
        flick(scrolling, filler, new Point2D(150, 300), pixelsPerSecond, drags);
        double released = Scrolling.getOffset(scroll);
        if (scrolling.fling.getStatus() == Animation.Status.RUNNING) {
            scrolling.fling.interpolate(1);
        }
        return Scrolling.getOffset(scroll) - released;
    }

    // [px] the rubber band shows the rows past an end, or the part the stretch makes them longer by, 0 at rest
    private static double pastTheEdge(Node content) {
        double past = 0;
        for (var transform : content.getTransforms()) {
            if (transform instanceof Translate shift) {
                past += Math.abs(shift.getY());
            } else if (transform instanceof Scale stretch) {
                past += Math.abs(stretch.getY() - 1);
            }
        }
        return past;
    }

    // at the node, synthesized as from a touch
    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene) {
        Event.fireEvent(target, new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // what a finger opens the menu on, a SplitMenuButton's arrow
    private static Node opener(Control control) {
        return control instanceof SplitMenuButton ? control.lookup(".arrow-button") : control;
    }

    // UIMenu lies over its control, but drops below a SplitMenuButton, whose label is a button
    private static boolean isOver(MobileOs platform, String kind) {
        return platform == MobileOs.IOS && !kind.equals("SplitMenuButton");
    }

    // The control at a place of a page that counts its layouts, with a node that counts its CSS passes, in a root
    // that is the scene's
    private static Page page(Control control, double x, double y) throws Exception {
        var page = FxPlatform.runAndWait(() -> new Page(control));
        FxPlatform.showScene(() -> {
            control.relocate(x, y);
            return new Scene(page.root);
        }, 393, 700);
        FxPlatform.runAndWait(() -> {
            page.scene = page.root.getScene();
            page.scene.getStylesheets().add(COUNTED);
        });
        FxPlatform.waitForEvents();
        return page;
    }

    private static final class Page {

        Page(Control control) {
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
        for (Node overlay : root.getLayer(Layer.MENU).children()) {
            if (overlay instanceof SceneMenu menu) {
                return menu;
            }
        }
        return null;
    }

    private static Bounds cardBounds(MobileRoot root) {
        var card = menu(root).getCard();
        return root.sceneToLocal(card.localToScene(card.getLayoutBounds()));
    }

    private static List<Node> rows(MobileRoot root) {
        return List.copyOf(menu(root).getCard().lookupAll(".menu-item"));
    }

    private static String text(Node row) {
        return ((javafx.scene.control.Label) row.lookup(".label")).getText();
    }

    // relative to the control's box
    private static String describe(Bounds bounds, Bounds box) {
        return String.format("%.1f,%.1f %.1fx%.1f", bounds.getMinX() - box.getMinX(), bounds.getMinY() - box.getMinY(), bounds.getWidth(), bounds.getHeight());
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

    // the stock menu's window of the control, null without one
    private static ContextMenu window(Node owner) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == owner) {
                return menu;
            }
        }
        return null;
    }

    private static void show(Control control) {
        if (control instanceof MenuButton button) {
            button.show();
        } else {
            ((ChoiceBox<?>) control).show();
        }
    }

    private static void hide(Control control) {
        if (control instanceof MenuButton button) {
            button.hide();
        } else {
            ((ChoiceBox<?>) control).hide();
        }
    }

    private static boolean isShowing(Control control) {
        return control instanceof MenuButton button ? button.isShowing() : ((ChoiceBox<?>) control).isShowing();
    }

    private static Point2D sceneCenter(Node node) {
        return node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
    }

    // A finger through the scene in steps of 10 px, as the glass makes it: Android's moves the pointer to the press
    // and leaves it at the lift, iOS's enters the window at the press and exits it after the lift
    private static void touch(Scene scene, boolean ios, Point2D from, Point2D to) {
        FxPlatform.runAndWait(() -> {
            glass(scene, ios ? MouseEvent.MOUSE_ENTERED : MouseEvent.MOUSE_MOVED, from);
            glass(scene, MouseEvent.MOUSE_PRESSED, from);
            slide(scene, from, to);
            glass(scene, MouseEvent.MOUSE_RELEASED, to);
            if (ios) {
                glass(scene, MouseEvent.MOUSE_EXITED, to);
            }
        });
    }

    // a finger that is down, in steps of 10 px
    private static void slide(Scene scene, Point2D from, Point2D to) {
        int steps = (int) Math.ceil(from.distance(to) / 10);
        for (int i = 1; i <= steps; i++) {
            glass(scene, MouseEvent.MOUSE_DRAGGED, from.add(to.subtract(from).multiply(i / (double) steps)));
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

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final List<String> KINDS = List.of("MenuButton", "SplitMenuButton", "ChoiceBox");
    private static final List<String> STATES = List.of("checked", "disabled");
    private static final double DRAG = 100;
    // between two samples of a touch screen
    private static final long TOUCH_NANOS = 8_000_000;
    private static final double FRAME_SECONDS = 1 / 120.0;
    private static final String COUNTED = "data:text/css,.counted { -fx-opacity: 1; } .counted:test { -fx-opacity: 0.5; }";

}
