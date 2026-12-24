package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The overflow menu of a top app bar. Its button shows while there are items, after the actions and on iOS before the
 * action of the FAB. Android has Material's vertical dots and iOS the ellipsis of SF Symbols, each with the words of
 * the platform.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class TopAppBarOverflowTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void noButtonWithoutItems() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            page.getTopAppBar().getActions().setAll(search);
            shell(page, MobileOs.ANDROID);
            assertEquals(List.of(search), shown(actions(page)));
        });
    }

    @FxTest
    public void lastBeforeTheFabActionOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            page.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            var bar = page.getTopAppBar();
            bar.getActions().setAll(search);
            shell(page, MobileOs.IOS);
            var actions = actions(page);
            var fab = page.getFab().getToolbarButton();
            assertEquals(List.of(search, fab), shown(actions));

            bar.getOverflowItems().addAll(new MenuItem("Export"), new CheckMenuItem("Camera"));
            var overflow = (MenuButton) bar.lookup(".overflow");
            assertNotNull(overflow);
            assertTrue(overflow.getStyleClass().contains("button-icon"));
            assertEquals(List.of(search, overflow, fab), shown(actions));

            // when the page sets new actions, the overflow button keeps its place
            var refresh = new IconButton(Icons.REFRESH, () -> {
            });
            bar.getActions().setAll(search, refresh);
            assertEquals(List.of(search, refresh, overflow, fab), shown(actions));

            bar.getOverflowItems().clear();
            assertEquals(List.of(search, refresh, fab), shown(actions));
        });
    }

    @FxTest
    public void iconAndWordsFollowThePlatform() {
        var platform = FxTestToolkit.runAndWait(MobileTheme::getPlatform);
        try {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setPlatform(MobileOs.ANDROID);
                var page = page();
                page.getTopAppBar().getOverflowItems().add(new MenuItem("Export"));
                shell(page, MobileOs.ANDROID);
                var overflow = (MenuButton) page.getTopAppBar().lookup(".overflow");
                assertTrue(overflow.getGraphic().getStyleClass().contains("icon-more"));
                assertEquals("More options", overflow.getAccessibleText());

                MobileTheme.setPlatform(MobileOs.IOS);
                assertTrue(overflow.getGraphic().getStyleClass().contains("icon-more_horiz"));
                assertEquals("More", overflow.getAccessibleText());
            });
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        }
    }

    @FxTest
    public void itemsReachTheMenu() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            var bar = page.getTopAppBar();
            var export = new MenuItem("Export");
            bar.getOverflowItems().add(export);
            shell(page, MobileOs.ANDROID);
            var overflow = (MenuButton) bar.lookup(".overflow");

            var toggles = new AtomicInteger();
            var camera = new CheckMenuItem("Camera");
            camera.setOnAction(event -> toggles.incrementAndGet());
            bar.getOverflowItems().add(camera);
            assertEquals(List.of(export, camera), overflow.getItems());
            assertSame(overflow, bar.lookup(".overflow"), "the same button");
            overflow.getItems().getLast().fire();
            assertEquals(1, toggles.get());
        });
    }

    // the title keeps 96 px, the overflow button takes the place of a 48 px action
    @FxTest
    public void narrowBarOverflowsTheLastActions() {
        FxTestToolkit.runAndWait(() -> {
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            var refresh = new IconButton(Icons.REFRESH, () -> {
            });
            var edit = new IconButton(Icons.EDIT, () -> {
            });
            var calendar = new IconButton(Icons.CALENDAR, () -> {
            });
            var bar = bar(393, search, refresh, edit, calendar);
            var actions = (Parent) bar.lookup(".actions");
            assertEquals(List.of(search, refresh, edit, calendar), shown(actions));
            double fits = 393 - bar.lookup(".title").getLayoutBounds().getWidth() + 96;

            resize(bar, fits);
            assertEquals(List.of(search, refresh, edit, calendar), shown(actions), "all at their width");

            resize(bar, fits - 1);
            var overflow = (MenuButton) bar.lookup(".overflow");
            assertEquals(List.of(search, refresh, overflow), shown(actions));
            assertEquals(List.of("Edit", "Calendar"), texts(overflow.getItems()), "in their order");
            assertTrue(overflow.getItems().getFirst().getGraphic().getStyleClass().contains("icon-edit"));
            int[] edits = {0};
            edit.setOnAction(event -> edits[0]++);
            overflow.getItems().getFirst().fire();
            assertEquals(1, edits[0]);

            // the same again
            resize(bar, fits - 1);
            assertEquals(List.of(search, refresh, overflow), shown(actions));

            resize(bar, fits);
            assertEquals(List.of(search, refresh, edit, calendar), shown(actions), "back when wide");

            // The items already need the overflow button here, so only the last action has to go. It is listed before
            // the items.
            var export = new MenuItem("Export");
            bar.getOverflowItems().add(export);
            resize(bar, fits);
            assertEquals(List.of(search, refresh, edit, overflow), shown(actions));
            assertEquals("Calendar", overflow.getItems().getFirst().getText());
            assertInstanceOf(SeparatorMenuItem.class, overflow.getItems().get(1));
            assertSame(export, overflow.getItems().getLast());
        });
    }

    // on iOS the FAB is an action in the bar, which takes room only where it shows
    @FxTest
    public void hiddenFabActionTakesNoRoom() {
        FxTestToolkit.runAndWait(() -> {
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            var refresh = new IconButton(Icons.REFRESH, () -> {
            });
            var bar = bar(393, search, refresh);
            var actions = (Parent) bar.lookup(".actions");
            double fits = 393 - bar.lookup(".title").getLayoutBounds().getWidth() + 96;
            var twin = new IconButton(Icons.ADD, () -> {
            });
            Nodes.setShown(twin, false);
            bar.setFabAction(twin);
            resize(bar, fits);
            assertEquals(List.of(search, refresh), shown(actions), "as Android hides it");

            Nodes.setShown(twin, true);
            resize(bar, fits);
            assertEquals(List.of(bar.lookup(".overflow"), twin), shown(actions), "both make room for it");
        });
    }

    @FxTest
    public void maxActions() {
        FxTestToolkit.runAndWait(() -> {
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            var refresh = new IconButton(Icons.REFRESH, () -> {
            });
            var edit = new IconButton(Icons.EDIT, () -> {
            });
            var bar = bar(393, search, refresh, edit);
            var actions = (Parent) bar.lookup(".actions");
            bar.setMaxActions(1);
            resize(bar, 393);
            var overflow = (MenuButton) bar.lookup(".overflow");
            assertEquals(List.of(search, overflow), shown(actions));
            assertEquals(List.of("Refresh", "Edit"), texts(overflow.getItems()));

            bar.setMaxActions(Integer.MAX_VALUE);
            resize(bar, 393);
            assertEquals(List.of(search, refresh, edit), shown(actions));
        });
    }

    @FxTest
    public void togglesFollowTheirCheckItems() {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var favorite = new IconButton(Icons.CHECK, taps::incrementAndGet);
            favorite.setToggleable(true);
            var mute = new ToggleButton("Mute");
            var bar = bar(393, favorite, mute);
            bar.setMaxActions(0);
            resize(bar, 393);
            var overflow = (MenuButton) bar.lookup(".overflow");
            var favoriteItem = (CheckMenuItem) overflow.getItems().get(0);
            var muteItem = (CheckMenuItem) overflow.getItems().get(1);
            assertEquals("Done", favoriteItem.getText());
            assertEquals("Mute", muteItem.getText());

            favorite.setSelected(true);
            assertTrue(favoriteItem.isSelected());
            favoriteItem.setSelected(false);
            assertFalse(favorite.isSelected());
            mute.setSelected(true);
            assertTrue(muteItem.isSelected());
            muteItem.setSelected(false);
            assertFalse(mute.isSelected());

            // the menu flips the check before the action, which leaves it
            favoriteItem.setSelected(true);
            favoriteItem.fire();
            assertEquals(1, taps.get());
            assertTrue(favorite.isSelected());
        });
    }

    // A bound toggle is controlled by the model. Its check item shows the value and fires the action, like a tap on the
    // button does.
    @FxTest
    public void boundToggleFiresFromItsCheckItem() {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var model = new SimpleBooleanProperty(true);
            var favorite = new IconButton(Icons.CHECK, taps::incrementAndGet);
            favorite.setToggleable(true);
            favorite.selectedProperty().bind(model);
            var bar = bar(393, favorite);
            bar.setMaxActions(0);
            resize(bar, 393);
            var item = (CheckMenuItem) ((MenuButton) bar.lookup(".overflow")).getItems().get(0);
            assertTrue(item.isSelected());

            // the menu flips the check before the action
            item.setSelected(false);
            item.fire();
            assertEquals(1, taps.get());
            assertTrue(favorite.isSelected());
            assertTrue(item.isSelected(), "the model's");
            model.set(false);
            assertFalse(item.isSelected());
        });
    }

    @FxTest
    public void nodesWithoutAMenuItemStay() {
        FxTestToolkit.runAndWait(() -> {
            var clock = new Label("12:00");
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            var bar = bar(393, search, clock);
            var actions = (Parent) bar.lookup(".actions");
            bar.setMaxActions(0);
            resize(bar, 393);
            var overflow = (MenuButton) bar.lookup(".overflow");
            assertEquals(List.of(clock, overflow), shown(actions));
            assertEquals(List.of("Search"), texts(overflow.getItems()));

            bar.setMaxActions(Integer.MAX_VALUE);
            resize(bar, 150);
            assertSame(clock, shown(actions).getFirst(), "also when narrow");
        });
    }

    // a pinned action keeps its place, the overflow takes the ones before it
    @FxTest
    public void pinnedActionsStay() {
        FxTestToolkit.runAndWait(() -> {
            var search = new IconButton(Icons.SEARCH, () -> {
            });
            var refresh = new IconButton(Icons.REFRESH, () -> {
            });
            var edit = new IconButton(Icons.EDIT, () -> {
            });
            var close = new IconButton(Icons.CLOSE, () -> {
            });
            TopAppBar.setPinned(close, true);
            var bar = bar(393, search, refresh, edit, close);
            var actions = (Parent) bar.lookup(".actions");
            double fits = 393 - bar.lookup(".title").getLayoutBounds().getWidth() + 96;

            resize(bar, fits - 1);
            var overflow = (MenuButton) bar.lookup(".overflow");
            assertEquals(List.of(search, close, overflow), shown(actions));
            assertEquals(List.of("Refresh", "Edit"), texts(overflow.getItems()));

            bar.setMaxActions(0);
            resize(bar, 393);
            assertEquals(List.of(close, overflow), shown(actions), "also beyond maxActions");

            TopAppBar.setPinned(close, false);
            bar.layout();
            assertFalse(TopAppBar.isPinned(close));
            assertEquals(List.of(overflow), shown(actions), "unpinned");
        });
    }

    // A bar that gets narrower overflows in the frame of the resize, with a styled overflow button. The bar adds its
    // buttons when the actions change, and the layout only shows and hides them.
    @FxTest
    public void overflowsInTheFrameOfAResize() throws Exception {
        var page = FxTestToolkit.runAndWait(() -> {
            var created = page();
            created.getTopAppBar().getActions().setAll(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }), new IconButton(Icons.EDIT, () -> {
            }), new IconButton(Icons.CALENDAR, () -> {
            }));
            return created;
        });
        var scene = FxTestToolkit.showScene(() -> {
            var shell = new Shell();
            shell.addTab("Page", Icons.CHECK, page);
            var created = new Scene(new MobileRoot(shell), 393, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
        FxTestToolkit.waitForEvents();
        var actions = FxTestToolkit.runAndWait(() -> actions(page));
        assertNull(FxTestToolkit.runAndWait(() -> shown(actions).stream().filter(node -> node instanceof MenuButton).findFirst().orElse(null)));
        var frames = new CopyOnWriteArrayList<String>();
        var changes = new CopyOnWriteArrayList<String>();
        boolean[] pulsing = {false};
        Runnable before = () -> pulsing[0] = true;
        Runnable after = () -> {
            pulsing[0] = false;
            frames.add(drawn(actions));
        };
        ListChangeListener<Node> changed = change -> {
            if (pulsing[0]) {
                changes.add(change.toString());
            }
        };
        FxTestToolkit.runAndWait(() -> {
            scene.addPreLayoutPulseListener(before);
            scene.addPostLayoutPulseListener(after);
            actions.getChildrenUnmodifiable().addListener(changed);
            scene.getWindow().setWidth(280);
        });
        FxTestToolkit.waitFor(Duration.millis(500));
        FxTestToolkit.runAndWait(() -> {
            scene.removePreLayoutPulseListener(before);
            scene.removePostLayoutPulseListener(after);
            actions.getChildrenUnmodifiable().removeListener(changed);
        });
        var settled = FxTestToolkit.runAndWait(() -> drawn(actions));
        assertTrue(settled.contains("overflow"), settled);
        assertEquals(settled, frames.getFirst(), "first frame");
        assertEquals(List.of(), changes, "no child added or removed in the CSS or layout pass");
    }

    // the buttons that show, each with its style, size and place
    private static String drawn(Parent actions) {
        var drawn = new StringBuilder();
        for (Node node : shown(actions)) {
            var button = (Region) node;
            drawn.append(button.getStyleClass()).append(' ').append(button.getPadding()).append(' ')
                    .append(Nodes.getSceneBounds(button)).append('\n');
        }
        return drawn.toString();
    }

    private static List<Node> shown(Parent actions) {
        return actions.getChildrenUnmodifiable().stream().filter(Node::isVisible).toList();
    }

    // a bar alone on Android, without a navigation button
    private static TopAppBar bar(double width, Node... actions) {
        var bar = new TopAppBar("Recordings");
        bar.getActions().setAll(actions);
        bar.setManaged(false);
        var scene = new Scene(new Pane(bar), 393, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
        bar.applyCss();
        resize(bar, width);
        return bar;
    }

    private static void resize(TopAppBar bar, double width) {
        bar.applyCss();
        bar.resize(width, bar.prefHeight(width));
        bar.layout();
    }

    private static List<String> texts(List<MenuItem> items) {
        return items.stream().map(MenuItem::getText).toList();
    }

    private static Parent actions(Page page) {
        return (Parent) page.getTopAppBar().lookup(".actions");
    }

    private static Page page() {
        return new Page("Recordings", new StackPane());
    }

    private static Shell shell(Page page, MobileOs platform) {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, page);
        var scene = new Scene(new MobileRoot(shell), 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
        return shell;
    }

}
