package us.hebi.mobile.ui.controls;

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

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Material's sizes and the ripple, over the bottom right of a shell's page clear of the tab bar and
 * the safe area with a snackbar above it on Android and hidden with the chrome, a button of the top
 * bar on iOS; the bottom app bar in place of the tab bar with the FAB inset, or a toolbar with the
 * FAB's action on iOS, its items on discs as UIToolbar's of iOS 27
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class FloatingActionButtonTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void sizesAndRipple() {
        FxPlatform.runAndWait(() -> {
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

    // Compose's ExtendedFloatingActionButton with expanded false, the icon alone at the regular size, the width moving
    // between them
    @TestFx
    public void collapsesToTheIcon() throws Exception {
        var fab = FxPlatform.runAndWait(() -> new FloatingActionButton(Icons.ADD, "Record", () -> {
        }));
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(fab), 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 700);
        FxPlatform.runAndWait(() -> {
            FxPlatform.finishTransitions();
            double extended = fab.getWidth();
            assertTrue(extended > 56);
            assertTrue(fab.isExpanded());

            fab.setExpanded(false);
            FxPlatform.advance(Duration.millis(50));
            assertTrue(fab.getWidth() < extended && fab.getWidth() > 56, "on the way: " + fab.getWidth());
            assertTrue(fab.getStyleClass().contains("extended"), "the label still fading");
            FxPlatform.finishTransitions();
            assertFalse(fab.getStyleClass().contains("extended"));
            assertEquals(56, fab.getWidth());
            assertEquals(56, fab.getHeight());
            assertEquals(ContentDisplay.GRAPHIC_ONLY, fab.getContentDisplay());
            assertEquals("Record", text(fab), "the label still said");

            fab.setExpanded(true);
            assertTrue(fab.getStyleClass().contains("extended"), "at once");
            FxPlatform.advance(Duration.millis(30));
            assertTrue(fab.getWidth() > 56 && fab.getWidth() < extended, "on the way: " + fab.getWidth());
            FxPlatform.finishTransitions();
            assertEquals(extended, fab.getWidth());
            assertEquals(1, fab.lookup(".text").getOpacity());
            assertFalse(fab.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("collapsed")));
        });
    }

    // Compose's sample, expanded while the list shows its first item, here while the page's ScrollPane is at its top
    @TestFx
    public void collapsesOnScrollOnAndroid() {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxPlatform.runAndWait(() -> {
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
                boolean android = platform == MobileOs.ANDROID;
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

                // the app's own again
                scroll.setVvalue(0.5);
                fab.setCollapsesOnScroll(false);
                fab.setExpanded(true);
                scroll.setVvalue(0.6);
                assertTrue(fab.isExpanded(), platform.name());
            });
        }
    }

    @TestFx
    public void accessibleText() {
        FxPlatform.runAndWait(() -> {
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
            assertEquals("Record", text(extended.toolbarButton()));
            icon.setAccessibleText("New recording");
            assertEquals("New recording", text(icon));
        });
    }

    @TestFx
    public void toolbarAndRailButtonsFollowTheFab() {
        FxPlatform.runAndWait(() -> {
            var fab = new FloatingActionButton(Icons.ADD, "Record", () -> {
            });
            var toolbarButton = fab.toolbarButton();
            var railButton = fab.railButton();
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

    @TestFx
    public void overThePageClearOfTabBarAndSafeArea() {
        FxPlatform.runAndWait(() -> {
            var page = page();
            var shell = shell(page, MobileOs.ANDROID);
            var fab = page.getFab();
            var tabBar = (Region) shell.lookup(".tab-bar");
            var bounds = inShell(fab);
            assertTrue(fab.isVisible());
            assertEquals(tabBar.getLayoutY() - 16, bounds.getMaxY());
            assertEquals(393 - 16, bounds.getMaxX());
            assertFalse(page.getFab().toolbarButton().isVisible());
            shell.setChromeVisible(false);
            assertFalse(fab.isVisible(), "hidden with the chrome");
            shell.setChromeVisible(true);
            assertTrue(fab.isVisible());

            // without the tab bar, above the gesture area
            var fullScreen = new Page("Full screen") {
                @Override
                public Node getContent() {
                    return content;
                }

                @Override
                public boolean isFullScreen() {
                    return true;
                }

                private final Node content = new StackPane();
            };
            fullScreen.setFab(new FloatingActionButton(Icons.ADD, () -> {
            }));
            shell.push(fullScreen);
            FxPlatform.finishTransitions();
            shell.layout();
            assertEquals(700 - 34 - 16, inShell(fullScreen.getFab()).getMaxY());
        });
    }

    // a camera's shutter over a full screen plot
    @TestFx
    public void keptWhileTheChromeHides() {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            FxPlatform.runAndWait(() -> {
                var page = new Page("Live") {
                    @Override
                    public Node getContent() {
                        return content;
                    }

                    @Override
                    public boolean keepsFab() {
                        return true;
                    }

                    private final Node content = new StackPane();
                };
                page.setFab(new FloatingActionButton(Icons.ADD, "Record", () -> {
                }));
                var shell = shell(page, platform);
                var fab = page.getFab();
                shell.setChromeVisible(false);
                shell.layout();
                assertTrue(fab.isVisible(), platform + " over the content");
                assertEquals(700 - 34 - 16, inShell(fab).getMaxY(), platform + " above the home indicator");
                assertFalse(page.getTopAppBar().isVisible(), platform + " the bar with the iOS twin hidden");
                shell.setChromeVisible(true);
                assertEquals(platform == MobileOs.ANDROID, fab.isVisible(), platform + " back as before");
            });
        }
    }

    @TestFx
    public void setWhileThePageShows() {
        FxPlatform.runAndWait(() -> {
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

            // into the bottom bar, and gone with it
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }));
            page.setBottomBar(bar);
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertNull(shell.lookup(".tab-bar"));
            assertSame(bar.lookup(".items"), fab.getParent());
            page.setFab(null);
            assertNull(fab.getParent());
            assertNull(fab.getScene());
        });
    }

    @TestFx
    public void snackbarAboveTheFabOnAndroid() {
        FxPlatform.runAndWait(() -> {
            var page = page();
            var shell = shell(page, MobileOs.ANDROID);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            MobileRoot.of(shell).layout();
            var bar = inShell(snackbar.lookup(".bar"));
            assertEquals(inShell(page.getFab()).getMinY() - 16, bar.getMaxY());
        });
    }

    @TestFx
    public void topBarActionOnIos() {
        FxPlatform.runAndWait(() -> {
            var taps = new AtomicInteger();
            var page = page();
            page.getTopAppBar().getActions().setAll(new IconButton(Icons.SEARCH, () -> {
            }));
            page.setFab(new FloatingActionButton(Icons.ADD, taps::incrementAndGet));
            var shell = shell(page, MobileOs.IOS);
            var action = page.getFab().toolbarButton();
            assertFalse(page.getFab().isVisible());
            assertTrue(action.isVisible());
            var actions = (Parent) page.getTopAppBar().lookup(".actions");
            assertSame(actions, action.getParent());
            assertSame(action, actions.getChildrenUnmodifiable().getLast(), "the last action");
            assertEquals(AccessibleRole.BUTTON, action.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Add", text(action));
            action.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(1, taps.get());

            // the page's own actions keep it
            page.getTopAppBar().getActions().setAll(new IconButton(Icons.REFRESH, () -> {
            }));
            assertSame(action, actions.getChildrenUnmodifiable().getLast());
        });
    }

    @TestFx
    public void bottomAppBarInPlaceOfTheTabBar() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var page = page();
                var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
                }), new IconButton(Icons.REFRESH, () -> {
                }));
                page.setBottomBar(bar);
                var shell = shell(page, platform);
                assertNull(shell.lookup(".tab-bar"), platform.name());
                assertEquals(700, inShell(bar).getMaxY(), platform.name());
                boolean ios = platform == MobileOs.IOS;
                // UIKit's items float over the home indicator, Material's bar ends above it
                assertEquals(ios ? 0 : 34, bar.getPadding().getBottom(), platform.name());
                var items = (Region) bar.lookup(".items");
                assertEquals(ios ? 83 : 80, items.getHeight(), platform.name());
                var shown = ios ? page.getFab().toolbarButton() : page.getFab();
                assertTrue(shown.isVisible(), platform.name());
                assertSame(items, shown.getParent(), platform.name());
                assertFalse((ios ? page.getFab() : page.getFab().toolbarButton()).isVisible(), platform.name());
                assertNotSame(page.getTopAppBar().lookup(".actions"), page.getFab().toolbarButton().getParent(), platform.name());
                // the FAB at the end, Material's actions at the start and UIKit's spread
                var end = inShell(shown).getMaxX();
                assertEquals(ios ? 393 - 28 : 393 - 16, end, platform.name());
                var second = inShell(items.getChildrenUnmodifiable().stream()
                        .filter(node -> node instanceof IconButton).skip(1).findFirst().orElseThrow());
                if (ios) {
                    assertTrue(second.getMinX() > 393 / 3.0, "spread");
                } else {
                    assertEquals(4 + 48, second.getMinX(), "next to the first");
                }
            });
        }
    }

    // UIToolbar of iOS 27 as measured on an iPhone 14 Pro, whose points the JVM lays out on whole pixels
    @TestFx
    public void toolbarItemsOnDiscsOnIos() {
        FxPlatform.runAndWait(() -> {
            var page = page();
            var bar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }), new IconButton(Icons.CHECK, () -> {
            }));
            page.setBottomBar(bar);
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
            // the page ends where it does over UITabBar's capsule
            assertEquals(852 - 83, inShell(bar).getMinY());
        });
    }

    // a bar item with a title as UIKit shows one, e.g. Scope's running recording time, in the toolbar
    @TestFx
    public void textAsTheTitleOnIos() {
        FxPlatform.runAndWait(() -> {
            var bottom = page();
            bottom.setBottomBar(new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
            })));
            var shell = shell(bottom, MobileOs.IOS);
            var fab = bottom.getFab();
            var action = fab.toolbarButton();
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

    // the icon alone in the top bar, next to the overflow's symbol, the text as what a screen reader says
    @TestFx
    public void iconAloneInTheTopBarOnIos() {
        FxPlatform.runAndWait(() -> {
            var page = page();
            var shell = shell(page, MobileOs.IOS);
            var fab = page.getFab();
            var action = fab.toolbarButton();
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
        var page = new Page("Recordings") {
            @Override
            public Node getContent() {
                return content;
            }

            private final Node content = new StackPane();
        };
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
        return shell.sceneToLocal(node.localToScene(node.getLayoutBounds()));
    }

    private static String text(Node node) {
        return (String) node.queryAccessibleAttribute(AccessibleAttribute.TEXT);
    }

}
