package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FloatingActionButton: the sizes in Material, the ripple, and the place above the tab bar and the safe area. On
 * Android a snackbar shows above it, and the button hides with the chrome. On iOS it is a button in the top bar. A page
 * with a bottom app bar shows that bar instead of the tab bar, with the FAB above it on Android and the action in the
 * toolbar on iOS.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class FloatingActionButtonTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void sizesAndRipple() {
        FxTestToolkit.runAndWait(() -> {
            var small = new FloatingActionButton(Icons.ADD, () -> {
            });
            small.setSize(FloatingActionButton.Size.SMALL);
            var regular = new FloatingActionButton(Icons.ADD, () -> {
            });
            assertEquals(FloatingActionButton.Size.REGULAR, regular.getSize());
            assertEquals(List.of("button", "fab"), regular.getStyleClass(), "no size style class");
            var medium = new FloatingActionButton(Icons.ADD, () -> {
            });
            medium.setSize(FloatingActionButton.Size.MEDIUM);
            var large = new FloatingActionButton(Icons.ADD, () -> {
            });
            large.setSize(FloatingActionButton.Size.LARGE);
            var extended = new FloatingActionButton(Icons.ADD, "Record", () -> {
            });
            var root = new VBox(small, regular, medium, large, extended);
            var scene = new Scene(root, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            root.layout();
            assertEquals(48, small.getHeight(), "the target around the small one");
            assertEquals(4, small.getBackground().getFills().get(0).getInsets().getTop());
            assertEquals(56, regular.getWidth());
            assertEquals(56, regular.getHeight());
            assertEquals(16, regular.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius());
            assertEquals(80, medium.getHeight());
            assertEquals(20, medium.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius());
            assertEquals(96, large.getHeight());
            assertEquals(56, extended.getHeight());
            assertTrue(extended.getWidth() > 56, "the label after the icon");
            assertInstanceOf(RippleButtonSkin.class, regular.getSkin());
            assertNotNull(regular.getEffect(), "elevation");
            assertTrue(regular.isCache(), "the shadow drawn once");
        });
    }

    // the colors of .fab must not override the ones of .button:disabled, which happened on Android
    @FxTest
    public void aDisabledFabLooksDisabled() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var enabled = new FloatingActionButton(Icons.ADD, () -> {
                });
                var disabled = new FloatingActionButton(Icons.ADD, () -> {
                });
                disabled.setDisable(true);
                var root = new VBox(enabled, disabled);
                var scene = new Scene(root, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                assertNotEquals(enabled.getBackground(), disabled.getBackground(), platform + " fill");
                assertNull(disabled.getEffect(), platform + " shadow");
            }
        });
    }

    @FxTest
    public void aDisabledFabLooksDisabledInAVibrantToolbar() {
        FxTestToolkit.runAndWait(() -> {
            var enabled = new FloatingActionButton(Icons.ADD, () -> {
            });
            var disabled = new FloatingActionButton(Icons.ADD, () -> {
            });
            disabled.setDisable(true);
            var standalone = new FloatingActionButton(Icons.ADD, () -> {
            });
            standalone.setDisable(true);
            var enabledBar = new FloatingToolbar();
            enabledBar.setFab(enabled);
            var disabledBar = new FloatingToolbar();
            disabledBar.setFab(disabled);
            for (var bar : List.of(enabledBar, disabledBar)) {
                bar.getStyleClass().add(Styles.VIBRANT);
            }
            var root = new VBox(enabledBar, disabledBar, standalone);
            var scene = new Scene(root, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            assertNotEquals(enabled.getBackground(), disabled.getBackground());
            assertEquals(standalone.getBackground(), disabled.getBackground());
            assertNotNull(enabled.getEffect());
            assertNull(disabled.getEffect());
        });
    }

    // Compose's ExtendedFloatingActionButton with expanded false, the icon alone at the regular size, the width moving
    // between them
    @FxTest
    public void collapsesToTheIcon() throws Exception {
        var fab = FxTestToolkit.runAndWait(() -> new FloatingActionButton(Icons.ADD, "Record", () -> {
        }));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(fab), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> {
            FxTestToolkit.waitForIdle();
            double extended = fab.getWidth();
            assertTrue(extended > 56);
            assertTrue(fab.isExpanded());

            fab.setExpanded(false);
            FxTestToolkit.advance(Duration.millis(50));
            assertTrue(fab.getWidth() < extended && fab.getWidth() > 56, "on the way: " + fab.getWidth());
            assertTrue(fab.getStyleClass().contains("extended"), "the label still fading");
            FxTestToolkit.waitForIdle();
            assertFalse(fab.getStyleClass().contains("extended"));
            assertEquals(56, fab.getWidth());
            assertEquals(56, fab.getHeight());
            assertEquals(ContentDisplay.GRAPHIC_ONLY, fab.getContentDisplay());
            assertEquals("Record", text(fab), "the label still said");

            fab.setExpanded(true);
            assertTrue(fab.getStyleClass().contains("extended"), "at once");
            FxTestToolkit.advance(Duration.millis(30));
            assertTrue(fab.getWidth() > 56 && fab.getWidth() < extended, "on the way: " + fab.getWidth());
            FxTestToolkit.waitForIdle();
            assertEquals(extended, fab.getWidth());
            assertEquals(1, fab.lookup(".text").getOpacity());
            assertFalse(fab.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("collapsed")));
        });
    }

    // In the Compose sample the button is expanded while the list shows its first item. Here it is expanded while the
    // ScrollPane of the page is at the top.
    @FxTest
    public void collapsesOnScrollOnAndroid() {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTestToolkit.runAndWait(() -> {
                var rows = new Region();
                rows.setPrefHeight(2000);
                var scroll = new ScrollPane(rows);
                var page = new Page("Recordings", scroll);
                var fab = new FloatingActionButton(Icons.ADD, "Record", () -> {
                });
                page.setFab(fab);
                var shell = shell(page, platform);
                scroll.setVvalue(0.5);
                assertTrue(fab.isExpanded(), platform + " off by default");
                scroll.setVvalue(0);

                fab.setCollapsesOnScroll(true);
                scroll.setVvalue(0.5);
                boolean android = platform.isAndroid();
                assertEquals(!android, fab.isExpanded(), platform.name());
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                assertEquals(!android, fab.getStyleClass().contains("extended"), platform.name());
                if (android) {
                    assertEquals(56, fab.getWidth());
                    assertEquals(393 - 16, inShell(fab).getMaxX(), "at the end still");
                }
                scroll.setVvalue(0);
                assertTrue(fab.isExpanded(), platform + " back at the top");

                // without collapsesOnScroll the app sets the state
                scroll.setVvalue(0.5);
                fab.setCollapsesOnScroll(false);
                fab.setExpanded(true);
                scroll.setVvalue(0.6);
                assertTrue(fab.isExpanded(), platform.name());
            });
        }
    }

    @FxTest
    public void accessibleText() {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var icon = new FloatingActionButton(Icons.ADD, taps::incrementAndGet);
            var extended = new FloatingActionButton(Icons.ADD, "Record", taps::incrementAndGet);
            var root = new VBox(icon, extended);
            new Scene(root, 393, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            root.layout();
            assertEquals(AccessibleRole.BUTTON, icon.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Add", text(icon));
            assertEquals("Record", text(extended));
            icon.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(1, taps.get());
            assertEquals("Record", text(extended.getToolbarButton()));
            icon.setAccessibleText("New recording");
            assertEquals("New recording", text(icon));
        });
    }

    @FxTest
    public void toolbarAndRailButtonsFollowTheFab() {
        FxTestToolkit.runAndWait(() -> {
            var fab = new FloatingActionButton(Icons.ADD, "Record", () -> {
            });
            var toolbarButton = fab.getToolbarButton();
            var railButton = fab.getRailButton();
            assertEquals("Record", text(toolbarButton));
            assertEquals("Record", text(railButton));

            fab.setIcon(Icons.REFRESH);
            fab.setText("");
            assertEquals(Icons.REFRESH, toolbarButton.getIcon());
            assertEquals(Icons.REFRESH, railButton.getIcon());
            assertEquals("Refresh", text(toolbarButton), "the icon's text without a label");
            assertEquals("Refresh", text(railButton));

            fab.setText("Again");
            assertEquals("Again", text(toolbarButton));
            fab.setAccessibleText("Record again");
            assertEquals("Record again", text(toolbarButton));
            assertEquals("Record again", text(railButton));
        });
    }

    @FxTest
    public void overThePageClearOfTabBarAndSafeArea() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            var shell = shell(page, MobileOs.ANDROID);
            var fab = page.getFab();
            var tabBar = (Region) shell.lookup(".tab-bar");
            var bounds = inShell(fab);
            assertTrue(fab.isVisible());
            assertEquals(tabBar.getLayoutY() - 16, bounds.getMaxY());
            assertEquals(393 - 16, bounds.getMaxX());
            assertFalse(page.getFab().getToolbarButton().isVisible());
            page.setChromeVisible(false);
            assertFalse(fab.isVisible(), "hidden with the chrome");
            page.setChromeVisible(true);
            assertTrue(fab.isVisible());

            // without the tab bar, above the gesture area
            var fullScreen = new Page("Full screen", new StackPane());
            fullScreen.setTabBarVisible(false);
            fullScreen.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            shell.push(fullScreen);
            FxTestToolkit.waitForIdle();
            shell.layout();
            assertEquals(700 - 34 - 16, inShell(fullScreen.getFab()).getMaxY());
        });
    }

    // for example a record button above a full screen plot
    @FxTest
    public void keptWhileTheChromeHides() {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxTestToolkit.runAndWait(() -> {
                var page = new Page("Live", new StackPane());
                page.setFabVisibleWithoutChrome(true);
                page.setFab(new FloatingActionButton(Icons.ADD, "Record", () -> {
                }));
                var shell = shell(page, platform);
                var fab = page.getFab();
                page.setChromeVisible(false);
                shell.layout();
                assertTrue(fab.isVisible(), platform + " over the content");
                assertEquals(700 - 34 - 16, inShell(fab).getMaxY(), platform + " above the home indicator");
                assertFalse(page.getTopAppBar().isVisible(), platform + " the bar with the iOS twin hidden");
                page.setChromeVisible(true);
                assertEquals(platform.isAndroid(), fab.isVisible(), platform + " back as before");
            });
        }
        // On Android also with a bottom bar that hides during scrolling. The FAB is above the bar while the chrome
        // shows, and above the home indicator without it. The order of hiding the chrome and scrolling must not matter.
        for (boolean scrolledFirst : new boolean[]{true, false}) {
            FxTestToolkit.runAndWait(() -> {
                var rows = new VBox();
                for (int i = 0; i < 30; i++) {
                    var row = new Region();
                    row.setPrefHeight(60);
                    rows.getChildren().add(row);
                }
                var scroll = new ScrollPane(rows);
                scroll.setFitToWidth(true);
                var page = new Page("Live", scroll);
                page.setFabVisibleWithoutChrome(true);
                page.setFab(new FloatingActionButton(Icons.ADD, () -> {
                }));
                var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
                }));
                bar.setScrollBehavior(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
                page.setBottomAppBar(bar);
                var shell = shell(page, MobileOs.ANDROID);
                var fab = page.getFab();
                String order = scrolledFirst ? "scrolled, then hidden" : "hidden, then scrolled";
                if (scrolledFirst) {
                    scrollTo(shell, scroll, 400);
                }
                page.setChromeVisible(false);
                scrollTo(shell, scroll, 400);
                assertTrue(fab.isVisible(), order);
                assertEquals(700 - 34 - 16, inShell(fab).getMaxY(), order + " above the home indicator");
                scrollTo(shell, scroll, 800);
                assertEquals(700 - 34 - 16, inShell(fab).getMaxY(), order + " not moved by the scroll");
                page.setChromeVisible(true);
                scrollTo(shell, scroll, 700);
                assertEquals(inShell(bar.lookup(".items")).getMinY() - 16, inShell(fab).getMaxY(), order + " above the bar again");
            });
        }
    }

    private static void scrollTo(Shell shell, ScrollPane scroll, double pixels) {
        scroll.setVvalue(pixels / (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    @FxTest
    public void setWhileThePageShows() {
        FxTestToolkit.runAndWait(() -> {
            var page = new Page("Recordings", new StackPane());
            var shell = shell(page, MobileOs.ANDROID);
            var fab = new FloatingActionButton(Icons.ADD, () -> {
            });
            page.setFab(fab);
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertTrue(fab.isVisible());
            assertEquals(393 - 16, inShell(fab).getMaxX());
            assertEquals(shell.lookup(".tab-bar").getLayoutY() - 16, inShell(fab).getMaxY());

            // above a bottom bar and below the snackbar, like in a Scaffold in Compose
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }));
            page.setBottomAppBar(bar);
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertNull(shell.lookup(".tab-bar"));
            assertNotSame(bar.lookup(".items"), fab.getParent());
            assertTrue(fab.isVisible());
            assertEquals(393 - 16, inShell(fab).getMaxX());
            assertEquals(inShell(bar).getMinY() - 16, inShell(fab).getMaxY());
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            MobileRoot.of(shell).layout();
            assertEquals(inShell(fab).getMinY() - 16, inShell(snackbar.lookup(".bar")).getMaxY());
            snackbar.hide();
            page.setFab(null);
            assertNull(fab.getParent());
            assertNull(fab.getScene());
        });
    }

    @FxTest
    public void snackbarAboveTheFabOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            var shell = shell(page, MobileOs.ANDROID);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            MobileRoot.of(shell).layout();
            var bar = inShell(snackbar.lookup(".bar"));
            assertEquals(inShell(page.getFab()).getMinY() - 16, bar.getMaxY());
        });
    }

    @FxTest
    public void topBarActionOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var page = page();
            page.getTopAppBar().getActions().setAll(new IconButton(Icons.SEARCH, () -> {
            }));
            page.setFab(new FloatingActionButton(Icons.ADD, taps::incrementAndGet));
            var shell = shell(page, MobileOs.IOS);
            var action = page.getFab().getToolbarButton();
            assertFalse(page.getFab().isVisible());
            assertTrue(action.isVisible());
            var actions = (Parent) page.getTopAppBar().lookup(".actions");
            assertSame(actions, action.getParent());
            assertSame(action, actions.getChildrenUnmodifiable().getLast(), "the last action");
            assertEquals(AccessibleRole.BUTTON, action.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Add", text(action));
            action.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(1, taps.get());

            // the button stays when the page sets other actions
            page.getTopAppBar().getActions().setAll(new IconButton(Icons.REFRESH, () -> {
            }));
            assertSame(action, actions.getChildrenUnmodifiable().getLast());
        });
    }

    @FxTest
    public void bottomAppBarInPlaceOfTheTabBar() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var page = page();
                var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
                }), new IconButton(Icons.REFRESH, () -> {
                }));
                page.setBottomAppBar(bar);
                var shell = shell(page, platform);
                assertNull(shell.lookup(".tab-bar"), platform.name());
                assertEquals(700, inShell(bar).getMaxY(), platform.name());
                boolean ios = platform.isIos();
                // UIKit's items float over the home indicator, Material's bar ends above it
                assertEquals(ios ? 0 : 34, bar.getPadding().getBottom(), platform.name());
                var items = (Region) bar.lookup(".items");
                assertEquals(ios ? 83 : 64, items.getHeight(), platform.name());
                var shown = ios ? page.getFab().getToolbarButton() : page.getFab();
                assertTrue(shown.isVisible(), platform.name());
                assertEquals(ios, items == shown.getParent(), platform.name());
                assertFalse((ios ? page.getFab() : page.getFab().getToolbarButton()).isVisible(), platform.name());
                assertNotSame(page.getTopAppBar().lookup(".actions"), page.getFab().getToolbarButton().getParent(), platform.name());
                // On iOS the action of the FAB is the last item of the toolbar and the items are spread out. On Android
                // the FAB is above the bar and the items start and end 16 dp from the edges.
                assertEquals(ios ? 393 - 28 : 393 - 16, inShell(shown).getMaxX(), platform.name());
                var buttons = items.getChildrenUnmodifiable().stream().filter(node -> node instanceof IconButton).toList();
                if (ios) {
                    assertTrue(inShell(buttons.get(1)).getMinX() > 393 / 3.0, "spread");
                } else {
                    assertEquals(inShell(bar).getMinY() - 16, inShell(shown).getMaxY(), "above the bar");
                    assertEquals(16, inShell(buttons.get(0)).getMinX(), "the first at the start");
                    assertEquals(393 - 16, inShell(buttons.get(1)).getMaxX(), "the last at the end");
                }
            });
        }
    }

    // UIToolbar of iOS 27 as measured on an iPhone 14 Pro, whose points the JVM lays out on whole pixels
    @FxTest
    public void toolbarItemsOnDiscsOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }), new IconButton(Icons.CHECK, () -> {
            }));
            page.setBottomAppBar(bar);
            var shell = shell(page, MobileOs.IOS, 852);
            var discs = bar.lookupAll(".icon-button").stream().filter(Node::isVisible).map(FloatingActionButtonTest::inShell).toList();
            assertEquals(4, discs.size(), "the actions and the FAB's");
            double[] centers = {52, 148.33, 244.67, 341};
            for (int i = 0; i < 4; i++) {
                assertEquals(48, discs.get(i).getWidth(), "disc " + i);
                assertEquals(48, discs.get(i).getHeight(), "disc " + i);
                assertEquals(centers[i], discs.get(i).getCenterX(), 1, "disc " + i);
                assertEquals(852 - 52, discs.get(i).getCenterY(), "disc " + i);
            }
            var disc = (Region) bar.lookup(".icon-button");
            assertEquals(999, disc.getBackground().getFills().getFirst().getRadii().getTopLeftHorizontalRadius());
            assertEquals(0, bar.snappedTopInset(), "no hairline");
            // the page ends at the same place as over the capsule of a UITabBar
            assertEquals(852 - 83, inShell(bar).getMinY());
        });
    }

    // a bar item with a title as UIKit shows one, e.g. a running recording time, in the toolbar
    @FxTest
    public void textAsTheTitleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var bottom = page();
            bottom.setBottomAppBar(new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            })));
            var shell = shell(bottom, MobileOs.IOS);
            var fab = bottom.getFab();
            var action = fab.getToolbarButton();
            var title = (Label) action.lookup(".title");
            assertFalse(title.isVisible(), "an icon alone without a text");
            double iconOnly = action.getWidth();

            fab.setText("00:42");
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertTrue(title.isVisible());
            assertEquals("00:42", title.getText());
            var icon = action.lookup(".icon");
            assertTrue(inShell(title).getMinX() >= inShell(icon).getMaxX(), "after the icon");
            assertTrue(inShell(title).getMaxX() <= inShell(action).getMaxX(), "inside the capsule");
            assertTrue(action.getWidth() > iconOnly);

            fab.setText("00:43");
            assertEquals("00:43", title.getText());
            assertEquals("00:43", text(action));
            fab.setText("");
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertFalse(title.isVisible());
            assertEquals(iconOnly, action.getWidth());
        });
    }

    // The top bar only shows the icon, next to the overflow icon. A screen reader reads the text.
    @FxTest
    public void iconAloneInTheTopBarOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = page();
            var shell = shell(page, MobileOs.IOS);
            var fab = page.getFab();
            var action = fab.getToolbarButton();
            double iconOnly = action.getWidth();

            fab.setText("Record");
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertSame(page.getTopAppBar().lookup(".actions"), action.getParent());
            assertFalse(action.getPseudoClassStates().contains(PseudoClass.getPseudoClass("titled")), "no capsule");
            assertEquals(iconOnly, action.getWidth());
            assertEquals("Record", text(action));
        });
    }

    private static Page page() {
        var page = new Page("Recordings", new StackPane());
        page.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        return page;
    }

    private static Shell shell(Page page, MobileOs platform) {
        return shell(page, platform, 700);
    }

    private static Shell shell(Page page, MobileOs platform, double height) {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, page);
        // a second tab, so the tab bar is visible
        shell.addTab("Other", Icons.REFRESH, new Page("Other", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), 393, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
        return shell;
    }

    private static Bounds inShell(Node node) {
        var shell = node.getScene().getRoot();
        return shell.sceneToLocal(Nodes.getSceneBounds(node));
    }

    private static String text(Node node) {
        return (String) node.queryAccessibleAttribute(AccessibleAttribute.TEXT);
    }

}
