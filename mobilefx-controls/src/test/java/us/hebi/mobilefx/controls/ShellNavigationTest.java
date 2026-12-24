package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.SetChangeListener;
import javafx.css.PseudoClass;
import javafx.css.TransitionEvent;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The bars, the drawer, and the navigation of a shell. On Android the navigation rail replaces the tab bar from the
 * medium width on. An iPhone in portrait shows the capsule of UITabBar, and other tab bars go from edge to edge. The
 * drawer opens by its button and the edge swipe, and closes by the scrim, back, and a swipe. The tests also cover the
 * side sheet, the order of back, the page transitions with and without reduced motion, the badges of the tabs, what a
 * screen reader sees, the back icon of the theme, and that no field takes the focus by itself.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellNavigationTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void railFromTheMediumWidthOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double width : new double[]{393, 700, 1000}) {
                String what = platform + " at " + width;
                FxTestToolkit.runAndWait(() -> {
                    var shell = shell(platform, width, true);
                    var expected = width < 600 ? Shell.WidthClass.COMPACT : width < 840 ? Shell.WidthClass.MEDIUM : Shell.WidthClass.EXPANDED;
                    assertEquals(expected, shell.widthClassProperty().get(), what);
                    boolean rail = platform.isAndroid() && width >= 600;
                    var railNode = (Region) shell.lookup(".rail");
                    var tabBar = shell.lookup(".tab-bar");
                    var tab = (Region) shell.lookup("#tab-first");
                    var fab = shell.getCurrentPage().getFab();
                    assertEquals(rail, railNode.isVisible(), what);
                    assertEquals(!rail, tabBar.isVisible(), what);
                    assertSame(rail ? railNode.lookup(".items") : tabBar, tab.getParent(), what);
                    assertEquals(platform.isAndroid() && !rail, fab.isVisible(), what + " page's FAB");
                    if (rail) {
                        assertEquals(96, railNode.getWidth(), what);
                        assertEquals(64, tab.getHeight(), what);
                        var railFab = railNode.lookup(".fab");
                        assertNotNull(railFab, what);
                        assertEquals("Add", railFab.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                        assertEquals(AccessibleRole.TAB_ITEM, tab.queryAccessibleAttribute(AccessibleAttribute.ROLE));

                        // a phone again, the tabs go back to the bar
                        layOut(shell, 393);
                        assertFalse(railNode.isVisible(), what);
                        assertTrue(tabBar.isVisible(), what);
                        assertSame(tabBar, tab.getParent(), what);
                        assertTrue(fab.isVisible(), what);
                    }
                });
            }
        }
    }

    @FxTest
    public void oneTabShowsNoTabBarUntilASecond() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (double width : new double[]{393, 700}) {
                String what = platform + " at " + width;
                FxTestToolkit.runAndWait(() -> {
                    var shell = new Shell();
                    var first = page("First");
                    first.setFab(new FloatingActionButton(Icons.ADD, () -> {
                    }));
                    shell.addTab("First", Icons.CHECK, first);
                    show(shell, platform, width, true);
                    var railNode = shell.lookup(".rail");
                    var tabBar = shell.lookup(".tab-bar");
                    assertFalse(tabBar.isVisible(), what);
                    assertFalse(railNode.isVisible(), what);
                    assertEquals(platform.isAndroid(), first.getFab().isVisible(), what + " page's FAB");

                    shell.addTab("Second", Icons.REFRESH, page("Second"));
                    layOut(shell, width);
                    boolean rail = platform.isAndroid() && width >= 600;
                    assertEquals(rail, railNode.isVisible(), what);
                    assertEquals(!rail, tabBar.isVisible(), what);
                });
            }
        }
    }

    @FxTest
    public void shellOfOneStackShowsItsRootWithoutTabs() {
        FxTestToolkit.runAndWait(() -> {
            var root = page("Root");
            var shell = show(new Shell(root), MobileOs.IOS, 393, true);
            assertSame(root, shell.getCurrentPage());
            assertFalse(shell.lookup(".tab-bar").isVisible());
            var pushed = page("Pushed");
            shell.push(pushed);
            layOut(shell, 393);
            assertSame(pushed, shell.getCurrentPage());
            assertFalse(shell.lookup(".tab-bar").isVisible());
            assertTrue(shell.back());
            assertSame(root, shell.getCurrentPage());
            assertFalse(shell.back());
            assertThrows(IllegalStateException.class, () -> shell.addTab("Second", Icons.REFRESH, page("Second")));
        });
    }

    @FxTest
    public void pageKnowsItsShellWhileOnTheStack() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, true);
            var root = shell.getCurrentPage();
            assertSame(shell, root.getShell());
            var pushed = page("Pushed");
            assertNull(pushed.getShell());
            shell.push(pushed);
            assertSame(shell, pushed.getShell());
            shell.back();
            assertNull(pushed.getShell());
            assertSame(shell, root.getShell());
        });
    }

    // the lock of the next page is set in one step as the navigation starts, so landscape to landscape does not turn
    // through portrait
    @FxTest
    public void orientationLockAndKeepScreenOnOfTheNextPage() {
        FxTestToolkit.runAndWait(() -> {
            var locks = new ArrayList<OrientationLock>();
            var screenOn = new ArrayList<Boolean>();
            try {
                var root = page("Root");
                root.setOrientationLock(OrientationLock.LANDSCAPE);
                root.setKeepScreenOn(true);
                var shell = show(new Shell(root), MobileOs.IOS, 393, true);
                SystemServices.setOnOrientationLockChanged(locks::add);
                SystemServices.setOnKeepScreenOnChanged(screenOn::add);
                assertEquals(List.of(OrientationLock.LANDSCAPE), locks, "the current lock when set");
                assertEquals(List.of(true), screenOn);

                var pushed = page("Pushed");
                pushed.setOrientationLock(OrientationLock.LANDSCAPE);
                locks.clear();
                screenOn.clear();
                shell.push(pushed);
                assertEquals(List.of(), locks, "landscape stays");
                assertEquals(List.of(false), screenOn, "the pushed page's alone");

                locks.clear();
                screenOn.clear();
                assertTrue(shell.back());
                assertEquals(List.of(), locks, "landscape stays");
                assertEquals(List.of(true), screenOn, "the root's alone");

                locks.clear();
                root.setOrientationLock(OrientationLock.PORTRAIT);
                assertEquals(List.of(OrientationLock.PORTRAIT), locks, "a change on the page that shows");
                screenOn.clear();
                pushed.setKeepScreenOn(true);
                pushed.setOrientationLock(OrientationLock.ANY);
                root.setKeepScreenOn(false);
                assertEquals(List.of(false), screenOn, "the page that shows, not the one that left");
                assertEquals(List.of(OrientationLock.PORTRAIT), locks);
            } finally {
                SystemServices.setOnOrientationLockChanged(null);
                SystemServices.setOnKeepScreenOnChanged(null);
            }
        });
    }

    // e.g. light status bar icons over the picture of a camera in light mode, similar to preferredStatusBarStyle
    @FxTest
    public void systemBarsAppearanceOfThePageThatShows() {
        FxTestToolkit.runAndWait(() -> {
            var told = new ArrayList<MobileTheme.Appearance>();
            try {
                var root = page("Root");
                var shell = show(new Shell(root), MobileOs.IOS, 393, true);
                SystemServices.setOnAppearanceChanged(told::add);
                var app = MobileTheme.getAppearance();
                assertEquals(List.of(app), told, "the app's when set");

                var camera = page("Camera");
                camera.setSystemBarsAppearance(MobileTheme.Appearance.DARK);
                told.clear();
                shell.push(camera);
                assertEquals(List.of(MobileTheme.Appearance.DARK), told, "the pushed page's");

                told.clear();
                camera.setSystemBarsAppearance(MobileTheme.Appearance.LIGHT);
                assertEquals(List.of(MobileTheme.Appearance.LIGHT), told, "a change on the page that shows");

                told.clear();
                assertTrue(shell.back());
                assertEquals(List.of(app), told, "the app's again");
            } finally {
                SystemServices.setOnAppearanceChanged(null);
            }
        });
    }

    // a shell that is built ahead, e.g. for a cover, turns the phone once it shows and not when it is built
    @FxTest
    public void followsItsPageOnceInAScene() {
        FxTestToolkit.runAndWait(() -> {
            var locks = new ArrayList<OrientationLock>();
            try {
                MobileTheme.setShownPage(page("Any"));
                SystemServices.setOnOrientationLockChanged(locks::add);
                locks.clear();

                var landscape = page("Landscape");
                landscape.setOrientationLock(OrientationLock.LANDSCAPE);
                var shell = new Shell(landscape);
                assertEquals(List.of(), locks, "not in a scene yet");
                show(shell, MobileOs.IOS, 393, true);
                assertEquals(List.of(OrientationLock.LANDSCAPE), locks, "as it joins one");
            } finally {
                SystemServices.setOnOrientationLockChanged(null);
            }
        });
    }

    // e.g. a portrait app whose pages do not set an orientation
    @FxTest
    public void shellLockIsTheDefault() {
        FxTestToolkit.runAndWait(() -> {
            var locks = new ArrayList<OrientationLock>();
            try {
                var root = page("Root");
                root.setOrientationLock(OrientationLock.LANDSCAPE);
                var shell = new Shell(root);
                shell.setOrientationLock(OrientationLock.PORTRAIT);
                show(shell, MobileOs.IOS, 393, true);
                SystemServices.setOnOrientationLockChanged(locks::add);
                locks.clear();

                shell.push(page("Pushed"));
                assertEquals(List.of(OrientationLock.PORTRAIT), locks, "the shell's for a page with none");
            } finally {
                SystemServices.setOnOrientationLockChanged(null);
            }
        });
    }

    @FxTest
    public void pageLockOverridesTheShell() {
        FxTestToolkit.runAndWait(() -> {
            var locks = new ArrayList<OrientationLock>();
            try {
                var shell = new Shell(page("Root"));
                shell.setOrientationLock(OrientationLock.PORTRAIT);
                show(shell, MobileOs.IOS, 393, true);
                SystemServices.setOnOrientationLockChanged(locks::add);
                locks.clear();

                var landscape = page("Landscape");
                landscape.setOrientationLock(OrientationLock.LANDSCAPE);
                shell.push(landscape);
                assertEquals(List.of(OrientationLock.LANDSCAPE), locks, "the page's own");
                assertTrue(shell.back());
                assertEquals(List.of(OrientationLock.LANDSCAPE, OrientationLock.PORTRAIT), locks, "the shell's again");
            } finally {
                SystemServices.setOnOrientationLockChanged(null);
            }
        });
    }

    @FxTest
    public void changingTheShellLockApplies() {
        FxTestToolkit.runAndWait(() -> {
            var locks = new ArrayList<OrientationLock>();
            try {
                var shell = show(new Shell(page("Root")), MobileOs.IOS, 393, true);
                SystemServices.setOnOrientationLockChanged(locks::add);
                locks.clear();

                shell.setOrientationLock(OrientationLock.LANDSCAPE);
                assertEquals(List.of(OrientationLock.LANDSCAPE), locks, "on the page that shows");

                var portrait = page("Portrait");
                portrait.setOrientationLock(OrientationLock.PORTRAIT);
                shell.push(portrait);
                locks.clear();
                shell.setOrientationLock(OrientationLock.ALL);
                assertEquals(List.of(), locks, "a page with its own keeps it");
            } finally {
                SystemServices.setOnOrientationLockChanged(null);
            }
        });
    }

    // an app that locks to portrait once at the start keeps that lock, because pages with the default values do not
    // change it
    @FxTest
    public void defaultsLeaveTheAppsOwnLock() {
        FxTestToolkit.runAndWait(() -> {
            var locks = new ArrayList<OrientationLock>();
            var screenOn = new ArrayList<Boolean>();
            try {
                var shell = show(new Shell(page("Root")), MobileOs.IOS, 393, true);
                SystemServices.setOnOrientationLockChanged(locks::add);
                SystemServices.setOnKeepScreenOnChanged(screenOn::add);
                locks.clear();
                screenOn.clear();

                var pushed = page("Pushed");
                shell.push(pushed);
                assertTrue(shell.back());
                assertEquals(List.of(), locks, "a navigation between pages with the defaults");
                assertEquals(List.of(), screenOn);

                pushed.setKeepScreenOn(true);
                shell.push(pushed);
                assertTrue(shell.back());
                assertEquals(List.of(true, false), screenOn, "a page that asks for it");
                assertEquals(List.of(), locks);
            } finally {
                SystemServices.setOnOrientationLockChanged(null);
                SystemServices.setOnKeepScreenOnChanged(null);
            }
        });
    }

    // UITabBar of iOS 27 as measured on an iPhone 14 Pro, whose points the JVM lays out on whole pixels
    @FxTest
    public void tabBarFloatsAsCapsuleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var shell = phone(MobileOs.IOS, 393, 852, new Insets(59, 0, 34, 0));
            var tabBar = (Region) shell.lookup(".tab-bar");
            var capsule = fill(tabBar);
            assertEquals(21, capsule.getMinX(), "from the left");
            assertEquals(393 - 21, capsule.getMaxX(), "from the right");
            assertEquals(852 - 21, capsule.getMaxY(), "over the home indicator");
            assertEquals(62, capsule.getHeight());
            assertEquals(999, tabBar.getBackground().getFills().getLast().getRadii().getTopLeftHorizontalRadius());
            assertEquals(0, tabBar.snappedTopInset() - tabBar.getPadding().getTop(), "no hairline");
            // the pages lie under the capsule, content that does not scroll rests above it
            assertEquals(852, Nodes.getSceneBounds(shell.lookup(".pages")).getMaxY());
            assertEquals(capsule.getMinY(), Nodes.getSceneBounds(shell.getCurrentPage().getContent()).getMaxY());

            var one = (Region) shell.lookup("#tab-one");
            var two = (Region) shell.lookup("#tab-two");
            var selected = fill(one);
            assertEquals(21 + 4, selected.getMinX(), 1, "inside the capsule");
            assertEquals(95.67, selected.getWidth(), 1, "into the next item");
            assertEquals(capsule.getMinY() + 4, selected.getMinY());
            assertEquals(54, selected.getHeight());
            assertNull(two.getBackground(), "only the selected one");
            assertEquals(82.33, Nodes.getSceneBounds(two).getCenterX() - Nodes.getSceneBounds(one).getCenterX(), 1, "four share the capsule");
            var icon = Nodes.getSceneBounds(one.lookup(".icon"));
            assertEquals(30, icon.getWidth(), "a round glyph is 24.3 pt in it, as UITabBar's symbol");
            assertEquals(30, icon.getHeight());
            assertEquals(selected.getCenterX(), icon.getCenterX(), 1);
            assertEquals(selected.getMinY() + 20, icon.getCenterY(), 1);
            assertEquals(selected.getMinY() + 35, Nodes.getSceneBounds(one.lookup(".label")).getMinY(), 1, "where it was under the box of 26 pt");

            fire(two);
            MobileRoot.of(shell).applyCss();
            assertEquals("Two", shell.getSelectedTab().getText());
            assertNull(one.getBackground());
            assertEquals(95.67, fill(two).getWidth(), 1);
        });
    }

    // Material's bar and the bar of an iPhone in landscape, from edge to edge above the safe area
    @FxTest
    public void tabBarFromEdgeToEdge() {
        FxTestToolkit.runAndWait(() -> {
            var android = phone(MobileOs.ANDROID, 393, 852, new Insets(59, 0, 34, 0));
            var bar = (Region) android.lookup(".tab-bar");
            assertEquals(Nodes.getSceneBounds(bar), fill(bar));
            assertEquals(393, bar.getWidth());
            assertEquals(34, bar.getPadding().getBottom(), "the safe area");

            var landscape = phone(MobileOs.IOS, 852, 393, new Insets(0, 59, 21, 59));
            bar = (Region) landscape.lookup(".tab-bar");
            assertEquals(Nodes.getSceneBounds(bar), fill(bar));
            assertEquals(59, Nodes.getSceneBounds(bar).getMinX());
            assertEquals(852 - 59, Nodes.getSceneBounds(bar).getMaxX());
            assertEquals(393, Nodes.getSceneBounds(bar).getMaxY());
            assertEquals(21, bar.getPadding().getBottom(), "the safe area");
            assertEquals(1, bar.snappedTopInset() - bar.getPadding().getTop(), "the hairline");
            var one = (Region) landscape.lookup("#tab-one");
            assertEquals(one.getLayoutBounds(), one.getBoundsInLocal(), "no capsule into the next item");
            assertEquals(64, ((Region) one.lookup(".pill")).getWidth(), "the pill behind the icon");
        });
    }

    // A system safe area whose bottom changes after the first layout, which the host sends on every insets dispatch
    @FxTest
    public void tabBarFollowsALaterSystemBottom() {
        FxTestToolkit.runAndWait(() -> {
            var system = new SimpleObjectProperty<>(new Insets(41, 0, 0, 0));
            try {
                SystemServices.setSystemSafeArea(system);
                var shell = phone(MobileOs.ANDROID, 393, 862, null);
                var bar = (Region) shell.lookup(".tab-bar");
                assertEquals(0, bar.getPadding().getBottom(), "the theme's without it");
                system.set(new Insets(41, 0, 42, 0));
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                assertEquals(42, bar.getPadding().getBottom(), "the navigation bar's");
                assertEquals(862 - 42, Nodes.getSceneBounds(bar).getMaxY() - bar.getPadding().getBottom(), "its items above it");
            } finally {
                SystemServices.setSystemSafeArea(null);
            }
        });
    }

    // The indicator of NavigationBar in Compose is 56 x 32 dp. With the standard and expressive schemes it grows from
    // its middle on FastSpatial for the selected item. The Views scheme only fades it.
    @FxTest
    public void androidIndicatorGrowsFromTheMiddle() throws Exception {
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            var shell = FxTestToolkit.runAndWait(() -> {
                var created = new Shell();
                created.addTab("One", Icons.CHECK, page("One"));
                created.addTab("Two", Icons.REFRESH, page("Two"));
                return created;
            });
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                return scene;
            }, 393, 700);
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(shell.getScene(), MobileTheme.Animations.FULL);
                MotionScenes.setAndroidMotion(shell.getScene(), scheme);
            });
            FxTestToolkit.waitForEvents();
            var events = new ArrayList<TransitionEvent>();
            var two = FxTestToolkit.runAndWait(() -> (Region) shell.lookup("#tab-two .pill"));
            // the change of the insets that the new scheme causes
            double collapsed = scheme == MobileTheme.AndroidMotion.VIEWS ? 0 : 28;
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(
                    () -> Math.abs(two.getBackground().getFills().getLast().getInsets().getLeft() - collapsed) < 0.01));
            FxTestToolkit.waitForIdle();
            FxTestToolkit.runAndWait(() -> {
                var one = (Region) shell.lookup("#tab-one .pill");
                assertEquals(56, one.getWidth(), scheme.name());
                assertEquals(32, one.getHeight(), scheme.name());
                assertEquals(0, one.getBackground().getFills().getLast().getInsets().getLeft(), scheme.name() + " selected");
                assertEquals(collapsed, two.getBackground().getFills().getLast().getInsets().getLeft(),
                        scheme.name() + " not selected");
                two.addEventHandler(TransitionEvent.END, events::add);
                select(shell, "Two");
            });
            if (scheme != MobileTheme.AndroidMotion.VIEWS) {
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> events.stream()
                        .anyMatch(event -> event.getPropertyName().equals("-fx-background-insets"))));
                FxTestToolkit.runAndWait(() -> {
                    var grown = events.stream().filter(event -> event.getPropertyName().equals("-fx-background-insets"))
                            .findFirst().orElseThrow();
                    assertEquals(Duration.millis(scheme == MobileTheme.AndroidMotion.STANDARD ? 165 : 350), grown.getElapsedTime(),
                            scheme.name());
                    assertEquals(0, two.getBackground().getFills().getLast().getInsets().getLeft(), scheme.name() + " grown");
                    MotionScenes.setAndroidMotion(shell.getScene(), MobileTheme.AndroidMotion.VIEWS);
                });
                // with the Views scheme the indicator is whole again, even one that was still shrinking
                var one = FxTestToolkit.runAndWait(() -> (Region) shell.lookup("#tab-one .pill"));
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(
                        () -> one.getBackground().getFills().getLast().getInsets().getLeft() < 0.01));
            }
        }
    }

    // Compose's ShortNavigationBar as NavigationSuiteScaffold shows it on a phone: 64 dp above the system bar, the
    // indicator 6 dp below the top, the label 4 dp below the indicator and 6 dp above the bottom
    @FxTest
    public void androidTabBarIsComposesShortNavigationBar() {
        FxTestToolkit.runAndWait(() -> {
            var shell = phone(MobileOs.ANDROID, 393, 852, new Insets(41, 0, 24, 0));
            var bar = Nodes.getSceneBounds(shell.lookup(".tab-bar"));
            var pill = Nodes.getSceneBounds(shell.lookup("#tab-one .pill"));
            var label = Nodes.getSceneBounds(shell.lookup("#tab-one .label"));
            assertEquals(64 + 24, bar.getHeight());
            assertEquals(6, pill.getMinY() - bar.getMinY());
            assertEquals(32, pill.getHeight());
            assertEquals(4, label.getMinY() - pill.getMaxY());
            assertEquals(6, bar.getMinY() + 64 - label.getMaxY());
        });
    }

    // At the font scale 2.0 on the S20, NavigationRail in Compose is as wide as its widest label (100.3 dp for
    // "Modules"), so the whole label shows. At 1.0 the rail has the 96 dp of WideNavigationRail.
    @FxTest
    public void railWidensForItsLabels() {
        for (double scale : new double[]{1, 2}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                for (String name : new String[]{"Modules", "Charts", "Settings"}) {
                    shell.addTab(name, Icons.CHECK, page(name));
                }
                new Scene(new MobileRoot(shell), 840, 700).setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, scale));
                layOut(shell, 840);
                var rail = Nodes.getSceneBounds(shell.lookup(".rail"));
                for (String name : new String[]{"Modules", "Charts", "Settings"}) {
                    var label = shell.lookup("#tab-" + name.toLowerCase() + " .label");
                    assertEquals(name, ((Text) label.lookup(".text")).getText(), scale + " whole");
                    assertTrue(rail.contains(Nodes.getSceneBounds(label)), scale + " in the rail: " + name);
                }
                if (scale == 1) {
                    assertEquals(96, rail.getWidth());
                }
                assertTrue(Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMinX() >= rail.getMaxX(), scale + " the page beside it");
            });
        }
    }

    // NavigationBarItem(alwaysShowLabel = false): only the selected tab shows its label, and the other tabs have their
    // icon in the middle of the item. Selecting another tab swaps this. UITabBar keeps its labels.
    @FxTest
    public void onlyTheSelectedTabsLabel() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
                boolean android = platform.isAndroid();
                var shell = phone(platform, 393, 852, new Insets(59, 0, 34, 0));
                shell.setAlwaysShowTabLabels(false);
                MobileRoot.of(shell).layout();
                var one = (Region) shell.lookup("#tab-one");
                var two = (Region) shell.lookup("#tab-two");
                assertEquals(1, one.lookup(".label").getOpacity(), platform + " selected");
                assertEquals(android ? 0 : 1, two.lookup(".label").getOpacity(), platform.toString());
                if (android) {
                    assertEquals(Nodes.getSceneBounds(two).getMinY() + (two.snappedTopInset() + two.getHeight() - two.snappedBottomInset()) / 2,
                            Nodes.getSceneBounds(two.lookup(".pill")).getCenterY(), 0.5, "in the middle of the bar");
                    assertTrue(Nodes.getSceneBounds(one.lookup(".pill")).getCenterY() < Nodes.getSceneBounds(one).getCenterY() - 5, "above its label");
                }

                fire(two);
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                assertEquals(android ? 0 : 1, one.lookup(".label").getOpacity(), platform + " after the select");
                assertEquals(1, two.lookup(".label").getOpacity(), platform + " after the select");
                assertEquals(Nodes.getSceneBounds(one.lookup(".pill")).getCenterY(), Nodes.getSceneBounds(two.lookup(".pill")).getCenterY()
                        + (android ? (Nodes.getSceneBounds(two.lookup(".label")).getHeight() + ((VBox) two).getSpacing()) / 2 : 0), 1, platform.toString());

                shell.setAlwaysShowTabLabels(true);
                MobileRoot.of(shell).layout();
                assertEquals(1, one.lookup(".label").getOpacity(), platform + " all again");
                assertEquals(Nodes.getSceneBounds(one.lookup(".pill")).getCenterY(), Nodes.getSceneBounds(two.lookup(".pill")).getCenterY(), platform + " all again");
            }
        });
    }

    // A shell without a height before its first layout must not count as a phone in landscape. Otherwise the theme
    // would fade the bars from their landscape look into the portrait one at every start.
    @FxTest
    public void compactHeightOnlyOnceLaidOutInLandscape() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (boolean landscape : new boolean[]{false, true}) {
                String what = platform + (landscape ? " landscape" : " portrait");
                // every state since it was created
                var compact = new ArrayList<Boolean>();
                var shell = FxTestToolkit.runAndWait(() -> {
                    var created = new Shell();
                    compact.add(isCompactHeight(created));
                    created.getPseudoClassStates().addListener((SetChangeListener<PseudoClass>) change -> compact.add(isCompactHeight(created)));
                    created.addTab("One", Icons.CHECK, page("One"));
                    created.addTab("Two", Icons.CHECK, page("Two"));
                    return created;
                });
                // inside another node, so the stylesheet reaches it before it has a size
                double width = landscape ? 852 : 393;
                double height = landscape ? 393 : 852;
                FxTestToolkit.showScene(() -> {
                    var scene = new Scene(new StackPane(shell), width, height);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return scene;
                }, width, height);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertEquals(landscape, shell.getHeight() < 520, what + " laid out at " + shell.getHeight());
                    assertEquals(landscape, shell.compactHeightProperty().get(), what);
                    assertEquals(landscape, isCompactHeight(shell), what);
                    assertFalse(compact.get(0), what + " when created");
                    if (!landscape) {
                        assertFalse(compact.contains(true), what + " at any time");
                    }
                });
            }
        }
    }

    // A resize of the scene sets the size classes before the pulse. The rail, the tab bar, and the bar of the page show
    // in the new class in the frame of the resize, and no pseudo-class of the shell changes in the CSS or layout pass.
    @FxTest
    public void sizeClassesShowInTheFrameOfAResize() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> {
            var created = new Shell();
            created.addTab("First", Icons.CHECK, page("First"));
            created.addTab("Second", Icons.REFRESH, page("Second"));
            return created;
        });
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new MobileRoot(shell), 393, 852);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 852);
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
        FxTestToolkit.waitForEvents();
        for (double[] size : new double[][]{{700, 852}, {700, 400}, {393, 852}}) {
            String what = size[0] + " x " + size[1];
            var frames = new CopyOnWriteArrayList<String>();
            var changes = new CopyOnWriteArrayList<String>();
            boolean[] pulsing = {false};
            Runnable before = () -> pulsing[0] = true;
            Runnable after = () -> {
                pulsing[0] = false;
                frames.add(drawn(shell));
            };
            SetChangeListener<PseudoClass> changed = change -> {
                if (pulsing[0]) {
                    changes.add(change.wasAdded() ? "+" + change.getElementAdded() : "-" + change.getElementRemoved());
                }
            };
            FxTestToolkit.runAndWait(() -> {
                scene.addPreLayoutPulseListener(before);
                scene.addPostLayoutPulseListener(after);
                shell.getPseudoClassStates().addListener(changed);
                scene.getWindow().setWidth(size[0]);
                scene.getWindow().setHeight(size[1]);
            });
            FxTestToolkit.waitFor(Duration.millis(500));
            FxTestToolkit.runAndWait(() -> {
                scene.removePreLayoutPulseListener(before);
                scene.removePostLayoutPulseListener(after);
                shell.getPseudoClassStates().removeListener(changed);
            });
            var settled = FxTestToolkit.runAndWait(() -> drawn(shell));
            assertEquals(size[0] >= 600 ? Shell.WidthClass.MEDIUM : Shell.WidthClass.COMPACT,
                    FxTestToolkit.runAndWait(() -> shell.widthClassProperty().get()), what);
            assertEquals(size[1] < 520, FxTestToolkit.runAndWait(() -> shell.compactHeightProperty().get()), what);
            assertEquals(settled, frames.getFirst(), what + " first frame");
            assertEquals(List.of(), changes, what + " no pseudo-class set in the CSS or layout pass");
        }
    }

    // the pseudo-classes of the shell, and the style and place of the rail, the tab bar, the bar of the page, and a tab
    private static String drawn(Shell shell) {
        var drawn = new StringBuilder(shell.getPseudoClassStates().toString()).append('\n');
        for (Node node : List.of(shell.lookup(".rail"), shell.lookup(".tab-bar"), shell.getCurrentPage().getTopAppBar(),
                shell.lookup("#tab-first"))) {
            var bar = (Region) node;
            drawn.append(bar.getStyleClass()).append(' ').append(bar.isVisible()).append(' ').append(bar.getPadding())
                    .append(' ').append(Nodes.getSceneBounds(bar)).append('\n');
        }
        return drawn.toString();
    }

    @FxTest
    public void drawerByButtonScrimBackAndSwipes() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, true);
                var drawer = drawer(shell);
                var page = shell.getCurrentPage();
                var menu = page.getTopAppBar().lookup(".icon-button");
                assertEquals("Menu", menu.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                fire(menu);
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertTrue(drawer.isShowing(), platform.name());
                var panel = drawer.getPanel();
                if (platform.isAndroid()) {
                    assertEquals(220, panel.getWidth(), "the modal rail's least width for short labels");
                } else {
                    assertEquals(280, panel.getWidth(), "the iPad's sidebar column");
                }
                assertEquals(0, panel.getTranslateX(), 1e-9, "jumps under reduced motion");
                tap(drawer.lookup(".scrim"));
                assertClosed(shell, drawer);

                shell.showDrawer();
                assertTrue(shell.back());
                assertClosed(shell, drawer);
                assertSame(page, shell.getCurrentPage());

                // a swipe towards the start edge on the panel, over its whole width, so it closes even without a speed
                shell.showDrawer();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                var item = drawer.lookup("#drawer-second");
                var start = item.localToScene(100, 10);
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() - 30, start.getY()));
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() - 30 - panel.getWidth(), start.getY()));
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(item, mouse(MouseEvent.MOUSE_RELEASED, start.getX() - 30 - panel.getWidth(), start.getY()));
                assertClosed(shell, drawer);
                assertEquals("First", shell.getSelectedTab().getText(), "the item under the finger let go");

                // On iOS the drawer opens from the start edge of the first page of a tab. The modal rail of Compose
                // only opens with its button.
                boolean ios = platform.isIos();
                var content = page.getContent();
                double y = content.localToScene(0, 20).getY();
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_PRESSED, 5, y));
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_DRAGGED, 40, y));
                assertEquals(ios, drawer.getParent() != null, platform.name());
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_DRAGGED, 200, y));
                if (ios) {
                    assertTrue(panel.getTranslateX() < 0, "follows the finger");
                }
                FxTestToolkit.advance(Duration.millis(16));
                Event.fireEvent(content, mouse(MouseEvent.MOUSE_RELEASED, 200, y));
                assertEquals(ios, drawer.isShowing(), platform.name());
                if (ios) {
                    assertEquals(0, panel.getTranslateX(), 1e-9);
                }
                drawer.hide();

                // not on a pushed page, where iOS swipes back
                shell.push(page("Detail"));
                var detail = shell.getCurrentPage().getContent();
                Event.fireEvent(detail, mouse(MouseEvent.MOUSE_PRESSED, 5, y));
                Event.fireEvent(detail, mouse(MouseEvent.MOUSE_DRAGGED, 200, y));
                Event.fireEvent(detail, mouse(MouseEvent.MOUSE_RELEASED, 200, y));
                assertNull(drawer.getParent());
            });
        }
    }

    // DrawerLayout: a release of 400 dp/s or more goes on that way, a slower one to the nearer end, for the drawer of the
    // Views scheme on Android
    @FxTest
    public void sideSheetSwipesDecideByTheSpeedOfTheRelease() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                for (double[] release : RELEASES) {
                    boolean flung = release[2] == 1;
                    String what = platform + " at " + release[0] + " px/s";
                    assertEquals(flung, swipesTheDrawerOpen(platform, release, 1, 0), what + " from the edge");

                    // towards its edge on the open drawer
                    var shell = shell(platform, 393, true);
                    MotionScenes.setAndroidMotion(shell.getScene(), MobileTheme.AndroidMotion.VIEWS);
                    var drawer = drawer(shell);
                    layOut(shell, 393);
                    shell.showDrawer();
                    FxTestToolkit.runLayoutPulse(shell.getScene());
                    long[] nanos = {0};
                    drawer.nanoTime = () -> nanos[0];
                    var item = drawer.lookup("#drawer-second");
                    var start = item.localToScene(100, 10);
                    swipe(item, nanos, start.getX(), start.getY(), -release[0], (int) release[1], 1, 0);
                    assertEquals(!flung, drawer.isShowing(), what + " on the open drawer");

                    // a swipe away from the start edge closes a side sheet with any scheme, because the side sheet is
                    // at the end
                    var sheetShell = shell(platform, 393, true);
                    var side = new SideSheet("Filters", new Label("Content"));
                    side.show(sheetShell);
                    FxTestToolkit.runLayoutPulse(sheetShell.getScene());
                    side.nanoTime = () -> nanos[0];
                    var at = side.getPanel().localToScene(20, 100);
                    swipe(side.getPanel(), nanos, at.getX(), at.getY(), release[0], (int) release[1], 1, 0);
                    assertEquals(!flung, side.isShowing(), what + " on the side sheet");
                }
            });
        }
    }

    // JavaFX delivers several touch samples of the screen in one frame, so their handlers run back to back
    @FxTest
    public void queuedDragsSwipeTheDrawerAsOneAFrame() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                for (double[] release : RELEASES) {
                    for (long gapNanos : new long[]{0, 20_000}) {
                        assertEquals(release[2] == 1, swipesTheDrawerOpen(platform, release, 3, gapNanos),
                                platform + " at " + release[0] + " px/s, three drags a frame, " + gapNanos + " ns apart");
                    }
                }
            });
        }
    }

    @FxTest
    public void drawerSwipesAtTheSpeedOfTheSystemsSamples() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                double[] slow = RELEASES[0];
                double[] fast = RELEASES[1];
                // a quick release whose drags are all handled with the last one tells the handlers no speed
                assertFalse(swipesTheDrawerOpen(platform, fast, (int) fast[1], 0), platform + " by the handlers' times");

                var touch = new TouchSamples[1];
                try {
                    SystemServices.setSystemTouchSamples(() -> touch[0]);
                    touch[0] = sampled(fast, 0);
                    assertTrue(swipesTheDrawerOpen(platform, fast, (int) fast[1], 0), platform + " by the system's samples");

                    // drags handled 20 us apart look like a fling, the system saw a slow finger
                    touch[0] = sampled(slow, 0);
                    assertFalse(swipesTheDrawerOpen(platform, slow, 3, 20_000), platform + " a slow finger by the system's samples");

                    // the handlers see the quick release, the system a finger that rested for 50 ms before it lifted
                    touch[0] = sampled(fast, 50_000_000);
                    assertFalse(swipesTheDrawerOpen(platform, fast, 1, 0), platform + " after a rest");

                    // the only sample is from a new touch, so the speed comes from the times of the handlers
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                    assertTrue(swipesTheDrawerOpen(platform, fast, 1, 0), platform + " with another finger down");
                } finally {
                    SystemServices.setSystemTouchSamples(null);
                }
            });
        }
    }

    /**
     * Swipes from the start edge of the first page of a tab. Reduced motion is on, so the drawer is at rest right after
     * the release. Android uses the Views scheme, because only its DrawerLayout opens by a swipe.
     *
     * @param release  [px/s, drags of 8 ms] of the finger
     * @param batch    drags that are handled together, when the last of them happens
     * @param gapNanos between the drags of a batch
     * @return whether it leaves the drawer open
     */
    private static boolean swipesTheDrawerOpen(MobileOs platform, double[] release, int batch, long gapNanos) {
        var shell = shell(platform, 393, true);
        MotionScenes.setAndroidMotion(shell.getScene(), MobileTheme.AndroidMotion.VIEWS);
        var drawer = drawer(shell);
        layOut(shell, 393);
        long[] nanos = {0};
        drawer.nanoTime = () -> nanos[0];
        var content = shell.getCurrentPage().getContent();
        swipe(content, nanos, EDGE, EDGE_Y, release[0], (int) release[1], batch, gapNanos);
        return drawer.isShowing();
    }

    /**
     * Presses the target and drags it sideways at a steady speed, which the screen reports every 8 ms, then
     * lifts with the last drag
     *
     * @param nanos           the clock of what follows the finger
     * @param pixelsPerSecond of the finger, positive to the right
     */
    private static void swipe(Node target, long[] nanos, double sceneX, double sceneY, double pixelsPerSecond, int drags, int batch, long gapNanos) {
        nanos[0] = 0;
        Event.fireEvent(target, mouse(MouseEvent.MOUSE_PRESSED, sceneX, sceneY));
        for (int i = 1; i <= drags; i++) {
            int last = Math.min(drags, (i + batch - 1) / batch * batch);
            nanos[0] = last * TOUCH_NANOS - (last - i) * gapNanos;
            Event.fireEvent(target, mouse(MouseEvent.MOUSE_DRAGGED, sceneX + pixelsPerSecond * i * TOUCH_NANOS * 1E-9, sceneY));
        }
        nanos[0] += gapNanos;
        Event.fireEvent(target, mouse(MouseEvent.MOUSE_RELEASED, sceneX + pixelsPerSecond * drags * TOUCH_NANOS * 1E-9, sceneY));
    }

    /**
     * The samples that the system reports for the finger of a swipe from the start edge, on a separate clock
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(double[] release, long restNanos) {
        int drags = (int) release[1];
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        for (int i = 0; i <= drags; i++) {
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = EDGE + release[0] * i * TOUCH_NANOS * 1E-9;
            y[i] = EDGE_Y;
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
    }

    // On Android only the Views scheme (DrawerLayout) opens the drawer by a swipe from the edge. The standard and
    // expressive schemes use Compose's ModalWideNavigationRail, which opens by its button only. iOS opens the drawer
    // from the edge as well. A swipe from the middle of the page never opens it.
    @FxTest
    public void drawerSwipesOpenFromTheEdgeWithoutComposesSchemes() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var scheme : MobileTheme.AndroidMotion.values()) {
                FxTestToolkit.runAndWait(() -> {
                    var shell = shell(platform, 393, true);
                    var drawer = drawer(shell);
                    MotionScenes.setAndroidMotion(shell.getScene(), scheme);
                    layOut(shell, 393);
                    String what = platform + " " + scheme;
                    boolean edge = platform.isIos() || scheme == MobileTheme.AndroidMotion.VIEWS;
                    var content = (StackPane) shell.getCurrentPage().getContent();
                    assertFalse(swipes(drawer, content, 150, null), what + " from the middle");
                    drawer.hide();
                    assertEquals(edge, swipes(drawer, content, EDGE, null), what + " from the edge");
                    drawer.hide();
                });
            }
        }
    }

    // The modal rail in Compose goes in the direction of a release of 125 dp/s or more
    // (AnchoredDraggableMinFlingVelocity), and a drag on the scrim does nothing. The scrim fades on DefaultEffects
    // independently of the panel. It stays full until the panel passes half of its width
    // (WideNavigationRail.kt:688-700, :1319-1324, :1386-1391).
    @FxTest
    public void androidDrawerDragsAsTheModalRail() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            long[] nanos = {0};
            drawer.nanoTime = () -> nanos[0];
            var panel = drawer.getPanel();
            shell.showDrawer();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var item = drawer.lookup("#drawer-second");
            var start = item.localToScene(100, 10);
            // about 48 px, which is less than half of the 220 px of the panel
            swipe(item, nanos, start.getX(), start.getY(), -200, 30, 1, 0);
            assertFalse(drawer.isShowing(), "a flick of 200 dp/s");

            shell.showDrawer();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var scrim = drawer.lookup(".scrim");
            swipe(scrim, nanos, 350, 300, -600, 20, 1, 0);
            assertTrue(drawer.isShowing(), "a drag on the scrim");
            assertEquals(0, panel.getTranslateX(), 1e-9);
            drawer.hide();

            drawer.nanoTime = ControlClock::nanos;
            shell.getScene().getPreferences().setReducedMotion(false);
            shell.showDrawer();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            FxTestToolkit.advance(Duration.millis(50));
            double shown = 1 + panel.getTranslateX() / panel.getWidth();
            assertTrue(scrim.getOpacity() > shown + 0.1, "fades in faster than the panel: " + scrim.getOpacity() + " at " + shown);
            FxTestToolkit.waitForIdle();
            assertEquals(1, scrim.getOpacity(), 1e-9);

            item = drawer.lookup("#drawer-second");
            start = item.localToScene(100, 10);
            double x = start.getX() - 20;
            double y = start.getY();
            Event.fireEvent(item, mouse(MouseEvent.MOUSE_PRESSED, start.getX(), y));
            FxTestToolkit.advance(Duration.millis(16));
            Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, x, y));
            FxTestToolkit.advance(Duration.millis(16));
            Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, x - 0.4 * panel.getWidth(), y));
            FxTestToolkit.advance(Duration.millis(100));
            assertTrue(panel.getTranslateX() < 0, "follows the finger");
            assertEquals(1, scrim.getOpacity(), 1e-9, "full while more than half shows");
            Event.fireEvent(item, mouse(MouseEvent.MOUSE_DRAGGED, x - 0.6 * panel.getWidth(), y));
            FxTestToolkit.advance(Duration.millis(50));
            assertTrue(scrim.getOpacity() < 0.9 && scrim.getOpacity() > 0, "fades past half at " + scrim.getOpacity());
            FxTestToolkit.advance(Duration.millis(300));
            Event.fireEvent(item, mouse(MouseEvent.MOUSE_RELEASED, x - 0.6 * panel.getWidth(), y));
            FxTestToolkit.waitForIdle();
            assertNull(drawer.getParent(), "past half");
        });
    }

    // swipes to the right across a third of the page with events picked on the node, and returns whether the drawer is
    // open
    private static boolean swipes(NavigationDrawer drawer, Node node, double sceneX, Node picked) {
        double y = node.localToScene(0, 20).getY();
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_PRESSED, sceneX, y, picked));
        for (int i = 1; i <= 10; i++) {
            FxTestToolkit.advance(Duration.millis(16));
            Event.fireEvent(node, mouse(MouseEvent.MOUSE_DRAGGED, sceneX + i * 15, y, picked));
        }
        FxTestToolkit.advance(Duration.millis(16));
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_RELEASED, sceneX + 150, y, picked));
        return drawer.isShowing();
    }

    @FxTest
    public void edgeSwipeLeavesASliderAlone() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var slider = new Slider(0, 100, 0);
            StackPane.setAlignment(slider, Pos.TOP_LEFT);
            ((StackPane) shell.getCurrentPage().getContent()).getChildren().add(slider);
            layOut(shell, 393);
            var track = slider.lookup(".track");
            var start = track.localToScene(2, track.getLayoutBounds().getHeight() / 2);
            assertTrue(start.getX() < 20, "in the edge's strip at " + start.getX());
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY(), track));
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() + 40, start.getY(), track));
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_DRAGGED, start.getX() + 100, start.getY(), track));
            Event.fireEvent(track, mouse(MouseEvent.MOUSE_RELEASED, start.getX() + 100, start.getY(), track));
            assertNull(drawer.getParent(), "no drawer");
            assertTrue(slider.getValue() > 10, "the slider followed to " + slider.getValue());
        });
    }

    @FxTest
    public void backOrder() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var pushed = page("Detail");
            shell.push(pushed);

            shell.showSheet(new StackPane(new Label("Sheet")));
            shell.showDrawer();
            assertFalse(shell.isSheetShowing(), "the drawer takes the sheet's place");
            var results = new ArrayList<ButtonType>();
            new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL).show(shell, results::add);
            assertTrue(shell.back());
            assertEquals(ButtonType.CANCEL, results.get(0), "the dialog first");
            assertTrue(drawer.isShowing());
            assertTrue(shell.back());
            assertFalse(drawer.isShowing(), "then the drawer");
            assertSame(pushed, shell.getCurrentPage());

            shell.showSheet(new StackPane(new Label("Sheet")));
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            assertTrue(shell.back());
            assertFalse(side.isShowing(), "the side sheet over the sheet");
            assertTrue(shell.isSheetShowing());
            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing());
            assertSame(pushed, shell.getCurrentPage());
            assertTrue(shell.back());
            assertNotSame(pushed, shell.getCurrentPage());
        });
    }

    @FxTest
    public void sheetShowingProperty() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var seen = new ArrayList<Boolean>();
            shell.sheetShowingProperty().addListener((obs, old, value) -> seen.add(value == shell.isSheetShowing() ? value : null));
            shell.showSheet(new StackPane(new Label("Lower")));
            shell.showSheet(new StackPane(new Label("Upper")));
            assertEquals(List.of(true), seen, "once for both");
            shell.hideSheets();
            assertEquals(List.of(true, false), seen);
            assertFalse(shell.isSheetShowing());
        });
    }

    @FxTest
    public void drawerShowingProperty() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var seen = new ArrayList<Boolean>();
            shell.drawerShowingProperty().addListener((obs, old, value) -> seen.add(value == shell.isDrawerShowing() ? value : null));
            var drawer = drawer(shell);
            shell.showDrawer();
            fire(drawer.lookup("#drawer-second"));
            assertEquals(List.of(true, false), seen, "closed by the tap");
            shell.showDrawer();
            shell.setDrawer(null);
            assertEquals(List.of(true, false, true, false), seen, "none without a drawer");
            shell.hideDrawer();
            drawer.hide();
            assertEquals(4, seen.size(), "the old drawer no longer counts");
        });
    }

    @FxTest
    public void chromeVisibleProperty() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var root = shell.getCurrentPage();
            var seen = new ArrayList<Boolean>();
            shell.chromeVisibleProperty().addListener((obs, old, value) -> seen.add(value == shell.isChromeVisible() ? value : null));
            root.setChromeVisible(false);
            root.setChromeVisible(true);
            assertEquals(List.of(false, true), seen);
            root.setChromeVisible(false);
            shell.push(page("Detail"));
            assertEquals(List.of(false, true, false, true), seen, "the pushed page's");
            assertTrue(shell.back());
            assertEquals(List.of(false, true, false, true, false), seen, "the root's again");
        });
    }

    // e.g. a full screen plot that stays full screen under a pushed page
    @FxTest
    public void chromeFollowsThePage() {
        FxTestToolkit.runAndWait(() -> {
            var plot = page("Plot");
            plot.setChromeVisible(false);
            var shell = shell(MobileOs.ANDROID, 393, true);
            var tabBar = shell.lookup(".tab-bar");
            shell.push(plot);
            assertFalse(shell.isChromeVisible());
            assertFalse(plot.getTopAppBar().isVisible(), "hidden as it shows");
            assertFalse(tabBar.isVisible());

            var detail = page("Detail");
            shell.push(detail);
            assertTrue(shell.isChromeVisible());
            assertTrue(detail.getTopAppBar().isVisible(), "the default shows it");
            assertTrue(tabBar.isVisible());

            plot.setChromeVisible(true);
            plot.setChromeVisible(false);
            assertTrue(shell.isChromeVisible(), "a page that does not show changes nothing");
            assertTrue(tabBar.isVisible());

            assertTrue(shell.back());
            assertFalse(shell.isChromeVisible());
            assertFalse(plot.getTopAppBar().isVisible(), "hidden again on the way back");
            assertFalse(tabBar.isVisible());

            plot.setChromeVisible(true);
            assertTrue(plot.getTopAppBar().isVisible(), "at once while it shows");
            assertTrue(tabBar.isVisible());
        });
    }

    // e.g. a deep link to the page that already shows, or a second tap before the first push has moved the row away
    @FxTest
    public void pushOfThePageThatShowsChangesNothing() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, true);
            var root = shell.getCurrentPage();
            var pushed = page("Detail");
            shell.push(pushed);
            shell.push(pushed);
            assertSame(pushed, shell.getCurrentPage());
            assertTrue(shell.back());
            assertSame(root, shell.getCurrentPage(), "one back to the root");
            assertFalse(shell.back(), "nothing left to go back to");
        });
    }

    // only the current tab is popped, like by a tap on its item, and the other tabs keep their pages
    @FxTest
    public void popToRootPopsTheCurrentTab() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var first = page("First detail");
            shell.push(first);
            select(shell, "Second");
            var second = shell.getCurrentPage();
            shell.push(page("Second detail"));
            shell.popToRoot();
            assertSame(second, shell.getCurrentPage());
            select(shell, "First");
            assertSame(first, shell.getCurrentPage());
        });
    }

    // a page pushed again or swapped back in keeps the back button of its first push
    @FxTest
    public void pushReusesThePagesBackButton() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, 393, true);
            var root = shell.getCurrentPage();
            var pushed = page("Detail");
            var sibling = page("Sibling");
            shell.push(pushed);
            var button = pushed.getTopAppBar().lookup(".back-button");
            assertNotNull(button);
            assertTrue(shell.back());
            shell.push(pushed);
            assertSame(button, pushed.getTopAppBar().lookup(".back-button"), "pushed again");
            shell.replace(sibling, Shell.SlideDirection.NEXT);
            shell.replace(pushed, Shell.SlideDirection.PREVIOUS);
            assertSame(button, pushed.getTopAppBar().lookup(".back-button"), "swapped back in");
            button.executeAccessibleAction(AccessibleAction.FIRE);
            assertSame(root, shell.getCurrentPage(), "and it still goes back");
        });
    }

    @FxTest
    public void navigationClosesTheSideSheet() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            shell.push(page("Detail"));
            assertClosed(shell, side);
            side.show(shell);
            shell.replace(page("Next"), Shell.SlideDirection.NEXT);
            assertClosed(shell, side);
            side.show(shell);
            shell.popToRoot();
            assertClosed(shell, side);
            side.show(shell);
            select(shell, "Second");
            assertClosed(shell, side);
        });
    }

    // only for a page that left its stack, and not for a page under a pushed page or in another tab
    @FxTest
    public void onRemovedOnceOffTheStack() {
        FxTestToolkit.runAndWait(() -> {
            var removed = new ArrayList<String>();
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, removable("First", removed));
            shell.addTab("Second", Icons.REFRESH, removable("Second", removed));
            show(shell, MobileOs.IOS, 393, false);

            shell.push(removable("Pushed", removed));
            FxTestToolkit.waitForIdle();
            assertEquals(List.of(), removed, "the covered page stays");
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
            assertEquals(List.of("Pushed"), removed, "the popped page alone");

            removed.clear();
            select(shell, "Second");
            FxTestToolkit.waitForIdle();
            select(shell, "First");
            FxTestToolkit.waitForIdle();
            assertEquals(List.of(), removed, "a tab switch");

            shell.push(removable("A", removed));
            FxTestToolkit.waitForIdle();
            shell.push(removable("B", removed));
            FxTestToolkit.waitForIdle();
            shell.popToRoot();
            FxTestToolkit.waitForIdle();
            assertEquals(List.of("A", "B"), removed.stream().sorted().toList(), "each popped page");

            removed.clear();
            shell.push(removable("Replaced", removed));
            FxTestToolkit.waitForIdle();
            shell.replace(removable("Next", removed), Shell.SlideDirection.NEXT);
            FxTestToolkit.waitForIdle();
            assertEquals(List.of("Replaced"), removed, "the replaced page");
        });
    }

    // e.g. a shell in a full screen cover that closes with its pages still on the stack
    @FxTest
    public void onRemovedOnceTheShellLeavesTheScene() {
        FxTestToolkit.runAndWait(() -> {
            var removed = new ArrayList<String>();
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, removable("First", removed));
            shell.addTab("Second", Icons.REFRESH, removable("Second", removed));
            show(shell, MobileOs.IOS, 393, false);
            select(shell, "Second");
            FxTestToolkit.waitForIdle();
            shell.push(removable("Pushed", removed));
            FxTestToolkit.waitForIdle();

            MobileRoot.of(shell).setContent(null);
            assertEquals(List.of("First", "Pushed", "Second"), removed.stream().sorted().toList(), "each page that showed");
            removed.clear();
            assertTrue(shell.back());
            FxTestToolkit.waitForIdle();
            assertEquals(List.of(), removed, "not again");
        });
    }

    @FxTest
    public void slidesUnlessReducedMotion() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, true);
                var drawer = drawer(shell);
                var preferences = shell.getScene().getPreferences();
                var panel = drawer.getPanel();
                preferences.setReducedMotion(false);
                shell.showDrawer();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertTrue(panel.getTranslateX() < 0, platform + " slides in from the left");
                preferences.setReducedMotion(true);
                shell.showDrawer();
                assertEquals(0, panel.getTranslateX(), 1e-9, platform + " jumps the rest of the way");

                preferences.setReducedMotion(false);
                drawer.hide();
                assertFalse(drawer.isShowing());
                assertNotNull(drawer.getParent(), platform + " slides out");

                var side = new SideSheet("Filters", new Label("Content"));
                side.show(shell);
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertNull(drawer.getParent(), "the side sheet replaced it");
                assertTrue(side.getPanel().getTranslateX() > 0, platform + " slides in from the right");
                assertEquals(393 - side.getPanel().getWidth(), side.getPanel().getLayoutX(), platform + " at the end edge");

                preferences.setReducedMotion(true);
                side.hide();
                assertNull(side.getParent(), platform + " jumps");
            });
        }
    }

    // DrawerLayout as measured on the S20. The drawer closes with the same deceleration as after a release and reaches
    // the last pixel after about 400 ms. The side sheet keeps the exit of SideSheetDialog.
    @FxTest
    public void androidDrawerClosesAsMeasured() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, false);
            MotionScenes.setAndroidMotion(shell.getScene(), MobileTheme.AndroidMotion.VIEWS);
            var drawer = drawer(shell);
            shell.showDrawer();
            FxTestToolkit.runLayoutPulse(shell.getScene());
            assertEquals(Motion.SIDE_SHEET_OPEN, drawer.current.getCycleDuration(), "SideSheetDialog's enter");
            FxTestToolkit.waitForIdle();
            drawer.hide();
            Animation out = drawer.current;
            assertEquals(512, out.getCycleDuration().toMillis(), "ViewDragHelper's settle over the whole width");
            var panel = drawer.getPanel();
            double[] millis = {25, 50, 75, 100, 150, 200, 250, 300};
            double[] measured = {0.20, 0.38, 0.53, 0.65, 0.81, 0.91, 0.96, 0.99};
            for (int i = 0; i < millis.length; i++) {
                out.jumpTo(Duration.millis(millis[i]));
                assertEquals(measured[i], -panel.getTranslateX() / panel.getWidth(), 0.025, "of the way after " + millis[i] + " ms");
            }
            out.jumpTo(Duration.millis(400));
            assertEquals(panel.getWidth(), -panel.getTranslateX(), 1, "within the last pixel after 400 ms");
            FxTestToolkit.waitForIdle();
            assertNull(drawer.getParent());

            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            FxTestToolkit.runLayoutPulse(shell.getScene());
            FxTestToolkit.waitForIdle();
            side.hide();
            assertEquals(Motion.SIDE_SHEET_CLOSE, side.current.getCycleDuration(), "the side sheet");
        });
    }

    // With the spring schemes the drawer is Compose's ModalWideNavigationRail with hideOnCollapse, so it opens and
    // closes on DefaultSpatial after a tap. Compose has no side sheet, so the side sheet keeps the motion of
    // SideSheetDialog.
    @FxTest
    public void androidDrawerSpringsWithComposeSchemes() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, false);
            for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
                MotionScenes.setAndroidMotion(shell.getScene(), scheme);
                var drawer = drawer(shell);
                shell.showDrawer();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertEquals(Motion.computeDuration(Motion.Token.DEFAULT_SPATIAL.getSpring(scheme, false)), drawer.current.getCycleDuration(), scheme + " in");
                FxTestToolkit.waitForIdle();
                assertEquals(0, drawer.getPanel().getTranslateX(), 0, scheme + " open");
                drawer.hide();
                assertEquals(Motion.computeDuration(Motion.Token.DEFAULT_SPATIAL.getSpring(scheme, false)), drawer.current.getCycleDuration(), scheme + " out");
                FxTestToolkit.waitForIdle();
                assertNull(drawer.getParent(), scheme + " closed");

                var side = new SideSheet("Filters", new Label("Content"));
                side.show(shell);
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertEquals(Motion.SIDE_SHEET_OPEN, side.current.getCycleDuration(), scheme + " the side sheet");
                FxTestToolkit.waitForIdle();
                side.hide();
                assertEquals(Motion.SIDE_SHEET_CLOSE, side.current.getCycleDuration(), scheme + " the side sheet");
                FxTestToolkit.waitForIdle();
            }
        });
    }

    @FxTest
    public void slidesAndFadesEndInPlace() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform, 393, false);
                var drawer = drawer(shell);
                var panel = drawer.getPanel();
                shell.showDrawer();
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertTrue(panel.getTranslateX() < 0, platform + " on its way in");
                FxTestToolkit.waitForIdle();
                assertEquals(0, panel.getTranslateX(), 1e-9, platform + " in place");
                assertEquals(1, drawer.lookup(".scrim").getOpacity(), 1e-9, platform + " scrim");
                drawer.hide();
                assertNotNull(drawer.getParent(), platform + " on its way out");
                FxTestToolkit.waitForIdle();
                assertNull(drawer.getParent(), platform + " gone");

                var side = new SideSheet("Filters", new Label("Content"));
                side.show(shell);
                FxTestToolkit.runLayoutPulse(shell.getScene());
                assertTrue(side.getPanel().getTranslateX() > 0, platform + " side sheet on its way in");
                FxTestToolkit.waitForIdle();
                assertEquals(0, side.getPanel().getTranslateX(), 1e-9, platform + " side sheet in place");
                side.hide();
                FxTestToolkit.waitForIdle();
                assertNull(side.getParent(), platform + " side sheet gone");

                // the fade of a popover
                MobileRoot.of(shell).resize(840, 700);
                MobileRoot.of(shell).layout();
                var popover = new Popover(new StackPane(new Label("Content")));
                popover.show(shell.getCurrentPage().getTopAppBar());
                FxTestToolkit.waitForIdle();
                assertEquals(1, popover.getOpacity(), 1e-9, platform + " popover shows");
                popover.hide();
                assertNotNull(popover.getParent(), platform + " popover fades out");
                FxTestToolkit.waitForIdle();
                assertNull(popover.getParent(), platform + " popover gone");
            });
        }
    }

    // the fade through in Material scales the incoming tab as a cached texture, and draws it live again at the end
    @FxTest
    public void fadeThroughScalesACachedPage() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> shell(MobileOs.ANDROID, 393, false));
        var view = FxTestToolkit.runAndWait(() -> {
            select(shell, "Second");
            var incoming = shell.getCurrentPage().getTopAppBar().getParent();
            assertTrue(incoming.getScaleX() < 1, "on its way in");
            assertTrue(incoming.isCache(), "a texture while it scales");
            assertEquals(CacheHint.SCALE, incoming.getCacheHint());
            return incoming;
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> shown(view.getParent()).size() == 1));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, view.getScaleX(), "there");
            assertFalse(view.isCache(), "not cached at rest");
            assertEquals(CacheHint.DEFAULT, view.getCacheHint());

            select(shell, "First");
            var incoming = shell.getCurrentPage().getTopAppBar().getParent();
            assertTrue(incoming.isCache(), "a texture while it scales");
            FxTestToolkit.waitForIdle();
            assertEquals(1, incoming.getScaleX(), "there");
            assertFalse(incoming.isCache(), "not cached once there");
            assertEquals(CacheHint.DEFAULT, incoming.getCacheHint());
        });
    }

    // the page under a pushed page stays in the scene but hidden, so that going back does not match its styles again
    @FxTest
    public void pageUnderStaysInTheScene() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var root = page("Root");
                var shell = show(new Shell(root), platform, 393, true);
                var view = root.getTopAppBar().getParent();
                var scenes = new AtomicInteger();
                root.getTopAppBar().sceneProperty().addListener(obs -> scenes.incrementAndGet());
                shell.push(page("Pushed"));
                FxTestToolkit.waitForIdle();
                assertFalse(view.isVisible(), platform + " hidden under the pushed page");
                assertFalse(view.isManaged(), platform + " laid out by nobody");

                assertTrue(shell.back());
                FxTestToolkit.waitForIdle();
                assertSame(view, root.getTopAppBar().getParent(), platform + " the same view");
                assertTrue(view.isVisible(), platform.name());
                assertEquals(0, scenes.get(), platform + " never out of the scene");
                assertEquals(List.of(view), shown(view.getParent()), platform + " alone");
            }
        });
    }

    // what a page changes while it is hidden under a pushed one shows, laid out, when it comes back
    @FxTest
    public void pageChangedWhileHiddenShowsOnBack() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var text = new Label("Short");
                var root = page("Root", new VBox(text));
                var shell = show(new Shell(root), platform, 393, true);
                shell.push(page("Pushed"));
                FxTestToolkit.waitForIdle();

                text.setText("A much longer text than before");
                var content = new VBox(new Label("New content"));
                root.setContent(content);
                assertTrue(shell.back());
                FxTestToolkit.waitForIdle();
                layOut(shell, 393);
                assertSame(root.getTopAppBar().getParent(), content.getParent().getParent(), platform + " the new content in the kept view");
                assertNull(text.getScene(), platform + " the old content out");
                assertEquals(((Region) root.getTopAppBar().getParent()).getWidth(), content.getWidth(), 0.5, platform + " laid out to the view's width");
                assertTrue(content.getWidth() > 0, platform.name());
                assertTrue(content.getHeight() > 0, platform.name());

                root.setContent(new VBox(text));
                text.setText("Short");
                layOut(shell, 393);
                double shortWidth = text.getWidth();
                shell.push(page("Pushed again"));
                FxTestToolkit.waitForIdle();
                text.setText("A much longer text than before");
                assertTrue(shell.back());
                FxTestToolkit.waitForIdle();
                layOut(shell, 393);
                assertTrue(text.getWidth() > shortWidth, platform + " the label sized to the text set while hidden");
            }
        });
    }

    // a FAB that the page of a tab sets in onShow joins the view that fades in, without interrupting the fade
    @FxTest
    public void fabSetOnShowKeepsTheFade() {
        FxTestToolkit.runAndWait(() -> {
            var fab = new FloatingActionButton(Icons.ADD, () -> {
            });
            var content = new StackPane();
            var shown = new Page("Shown", content) {
                @Override
                public void onShow() {
                    setFab(fab);
                }
            };
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, page("First"));
            shell.addTab("Second", Icons.REFRESH, shown);
            show(shell, MobileOs.ANDROID, 393, false);
            select(shell, "Second");
            var incoming = shown.getTopAppBar().getParent();
            assertTrue(incoming.getScaleX() < 1, "still on its way in");
            assertEquals(2, incoming.getParent().getChildrenUnmodifiable().size(), "the old tab fades out");
            assertTrue(isIn(fab, incoming), "the FAB in the incoming view");
            FxTestToolkit.waitForIdle();
            assertEquals(1, incoming.getScaleX(), "there");
            assertEquals(List.of(incoming), shown(incoming.getParent()), "the old tab hidden under it");
            assertTrue(isIn(fab, incoming));

            shown.setFab(null);
            assertFalse(isIn(fab, incoming), "taken out of the shown view");
        });
    }

    @FxTest
    public void selectsItsOwnTabs() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var selected = new ArrayList<Shell.Tab>();
            shell.selectedTabProperty().addListener((obs, old, tab) -> selected.add(tab));
            var first = shell.addTab("First", Icons.CHECK, page("First"));
            var second = shell.addTab("Second", Icons.REFRESH, page("Second"));
            assertSame(first, shell.getSelectedTab(), "the first one added");
            shell.select(second);
            assertEquals("Second", shell.getCurrentPage().getTopAppBar().getTitle());
            assertEquals(List.of(first, second), selected);
            var other = new Shell().addTab("Other", Icons.CHECK, page("Other"));
            assertThrows(IllegalArgumentException.class, () -> shell.select(other));
        });
    }

    // the contextual top app bar in Material has an X in place of the back button, which comes back together with its
    // action
    @FxTest
    public void contextualCloseInPlaceOfBack() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, page("First"));
            var selection = page("Selection");
            shell.push(selection);
            var bar = selection.getTopAppBar();
            var back = bar.getNavigationIcon();
            var closed = new AtomicInteger();
            bar.setOnContextualClose(event -> closed.incrementAndGet());

            bar.setContextual(true);
            var close = (IconButton) bar.lookup(".navigation > .icon-button");
            assertEquals(Icons.CLOSE, close.getIcon());
            assertSame(back, bar.getNavigationIcon(), "kept behind it");
            shell.push(page("Detail"));
            shell.back();
            assertSame(selection, shell.getCurrentPage());
            assertSame(close, bar.lookup(".navigation > .icon-button"), "still closes after a pop to it");

            fire(close);
            assertFalse(bar.isContextual());
            assertEquals(1, closed.get());
            assertSame(back, bar.lookup(".navigation > .icon-button"));
            fire(back);
            assertEquals("First", shell.getCurrentPage().getTopAppBar().getTitle(), "the back button's own action");
        });
    }

    // Back leaves selection mode before the page sees it or anything pops, on both platforms
    @FxTest
    public void backEndsTheContextualBarFirst() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var shell = shell(platform, 393, true);
                var root = shell.getCurrentPage();
                var pageBacks = new AtomicInteger();
                var selection = new Page("Selection", new StackPane()) {
                    @Override
                    public boolean onBack() {
                        pageBacks.incrementAndGet();
                        return false;
                    }
                };
                shell.push(selection);
                var bar = selection.getTopAppBar();
                var closed = new AtomicInteger();
                bar.setOnContextualClose(event -> closed.incrementAndGet());
                bar.setContextual(true);

                assertTrue(shell.back(), platform.name());
                assertFalse(bar.isContextual(), platform.name());
                assertEquals(1, closed.get(), platform + " the close handler");
                assertEquals(0, pageBacks.get(), platform + " before the page");
                assertSame(selection, shell.getCurrentPage(), platform + " nothing popped");

                assertTrue(shell.back(), platform.name());
                assertEquals(1, closed.get(), platform.name());
                assertEquals(1, pageBacks.get(), platform.name());
                assertSame(root, shell.getCurrentPage(), platform + " then it pops");
            }
        });
    }

    // pop leaves a page even if its onBack would keep it, as for a discard button, and stops at the root
    @FxTest
    public void popLeavesWithoutAskingThePage() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var root = shell.getCurrentPage();
            var pageBacks = new AtomicInteger();
            var form = new Page("Form", new StackPane()) {
                @Override
                public boolean onBack() {
                    pageBacks.incrementAndGet();
                    return true;
                }
            };
            shell.push(form);

            assertTrue(shell.back());
            assertEquals(1, pageBacks.get(), "back asks the page");
            assertSame(form, shell.getCurrentPage(), "which keeps it");

            assertTrue(shell.pop());
            assertEquals(1, pageBacks.get(), "pop does not ask");
            assertSame(root, shell.getCurrentPage());
            assertFalse(shell.pop(), "nothing under the root");
            assertSame(root, shell.getCurrentPage());
        });
    }

    // a root page is created when its tab is first selected, so it can already open a tab that was added later
    @FxTest
    public void rootPageOnTheFirstSelect() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            var later = new Shell.Tab[1];
            var created = new ArrayList<Shell.Tab>();
            shell.addTab("First", Icons.CHECK, tab -> {
                created.add(tab);
                return page("First");
            });
            assertEquals(1, created.size(), "the first one shows at once");
            var second = shell.addTab("Second", Icons.REFRESH, tab -> {
                created.add(tab);
                var third = later[0];
                assertNotNull(third, "added before this page");
                var page = page("Second");
                page.getTopAppBar().getActions().setAll(new IconButton(Icons.SEARCH, () -> shell.select(third)));
                return page;
            });
            later[0] = shell.addTab("Third", Icons.SEARCH, page("Third"));
            assertEquals(1, created.size(), "none for a tab that was not selected");

            shell.select(second);
            assertSame(second, created.get(1), "its own tab");
            fire(shell.getCurrentPage().getTopAppBar().getActions().getFirst());
            assertSame(later[0], shell.getSelectedTab());
            shell.select(second);
            assertEquals(2, created.size(), "once");
        });
    }

    // The badge of a tab is at the top trailing corner of the icon, also under RTL, like badgeValue of UITabBarItem and
    // BadgedBox in NavigationBarItem in Compose. "" shows a dot. The text for screen readers includes the badge.
    // Measured on iOS: 5 pt inside the right edge of the icon view, which is 1.67 pt wider than this icon on each side,
    // and 2 pt below the top of the item.
    @FxTest
    public void tabBadges() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                boolean ios = platform.isIos();
                var shell = new Shell();
                shell.addTab("First", Icons.CHECK, page("First"));
                var tab = shell.addTab("Second", Icons.REFRESH, page("Second"));
                show(shell, platform, 393, true);
                var second = (Region) shell.lookup("#tab-second");
                assertNull(second.lookup(".badge-count"), platform.toString());

                tab.setBadge("3");
                layOut(shell, 393);
                var count = (Label) second.lookup(".badge-count");
                assertEquals("3", count.getText());
                var icon = Nodes.getSceneBounds(second.lookup(".icon"));
                var bounds = Nodes.getSceneBounds(count);
                assertEquals(ios ? 18.33 : 16, count.getMinHeight(), platform.toString());
                assertEquals(icon.getMaxX() - (ios ? 3.33 : 12), bounds.getMinX(), 0.01, platform.toString());
                assertEquals(icon.getMinY() + (ios ? 15.33 : 14), bounds.getMaxY(), 0.01, platform.toString());
                if (ios) {
                    assertEquals(Nodes.getSceneBounds(second).getMinY() + 2, bounds.getMinY(), 0.01);
                }
                assertEquals("Second, 3", second.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                tab.setBadge("");
                layOut(shell, 393);
                assertNull(second.lookup(".badge-count"));
                assertEquals(ios ? 18.33 : 6, Nodes.getSceneBounds(second.lookup(".badge-dot")).getWidth(), 0.01, platform.toString());
                assertEquals("Second, new items", second.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                tab.setBadge(null);
                layOut(shell, 393);
                assertNull(second.lookup(".badge-dot"));
                assertEquals("Second", second.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                tab.setBadge("3");
                shell.getScene().getRoot().setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
                layOut(shell, 393);
                icon = Nodes.getSceneBounds(second.lookup(".icon"));
                bounds = Nodes.getSceneBounds(second.lookup(".badge-count"));
                assertEquals(icon.getMinX() + (ios ? 3.33 : 12), bounds.getMaxX(), 0.01, platform + " mirrored");
            }
        });
    }

    // The badge of a tab is the same on Material's rail as on the bar. An item of a modal drawer that is bound to it
    // shows the badge at the icon, like on the expanded rail, and adds it to the text for screen readers. Each change
    // of the badge shows in both.
    @FxTest
    public void tabBadgeOnTheRailAndTheDrawer() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 700, true);
            shell.setDrawerTileable(false);
            var drawer = drawer(shell);
            var tab = shell.getTabs().get(1);
            var item = drawer.getItems().get(1);
            item.badgeProperty().bind(tab.badgeProperty());
            var second = (Region) shell.lookup(".rail #tab-second");
            var row = (Region) drawer.lookup("#drawer-second");
            assertNotNull(second);
            assertNull(row.lookup(".badge-count"));

            tab.setBadge("3");
            shell.showDrawer();
            layOut(shell, 700);
            for (var at : new Region[]{second, row}) {
                var count = Nodes.getSceneBounds(at.lookup(".badge-count"));
                var icon = Nodes.getSceneBounds(at.lookup(".icon"));
                assertEquals(icon.getMaxX() - 12, count.getMinX(), 0.01, at.getId());
                assertEquals(icon.getMinY() + 14, count.getMaxY(), 0.01, at.getId());
            }
            assertEquals("3", ((Label) row.lookup(".badge-count")).getText());
            assertEquals("Second, 3", row.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            tab.setBadge("12");
            assertEquals("12", ((Label) second.lookup(".badge-count")).getText());
            assertEquals("12", ((Label) row.lookup(".badge-count")).getText());
            assertEquals("Second, 12", row.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            tab.setBadge("");
            layOut(shell, 700);
            assertNull(row.lookup(".badge-count"));
            var dot = Nodes.getSceneBounds(row.lookup(".badge-dot"));
            var railDot = Nodes.getSceneBounds(second.lookup(".badge-dot"));
            assertEquals(railDot.getMaxX() - Nodes.getSceneBounds(second.lookup(".icon")).getMaxX(),
                    dot.getMaxX() - Nodes.getSceneBounds(row.lookup(".icon")).getMaxX(), 0.01, "at the icon's corner as on the rail");
            assertEquals(railDot.getWidth(), dot.getWidth(), 0.01);
            assertEquals("Second, new items", row.queryAccessibleAttribute(AccessibleAttribute.TEXT));

            tab.setBadge(null);
            assertNull(row.lookup(".badge-dot"));
            assertNull(second.lookup(".badge-dot"));
            assertEquals("Second", row.queryAccessibleAttribute(AccessibleAttribute.TEXT));
        });
    }

    // A disabled tab can't be selected by a tap or a screen reader, in the bar and on the rail, like
    // UITabBarItem.isEnabled and enabled of NavigationBarItem. Code can still select it, and it takes taps again once
    // it is enabled.
    @FxTest
    public void disabledTabTakesNoTaps() {
        FxTestToolkit.runAndWait(() -> {
            for (var form : new Object[][]{{MobileOs.IOS, 393.0}, {MobileOs.ANDROID, 393.0}, {MobileOs.ANDROID, 700.0}}) {
                var platform = (MobileOs) form[0];
                double width = (double) form[1];
                String what = platform + " at " + width;
                var shell = shell(platform, width, true);
                var first = shell.getTabs().get(0);
                var tab = shell.getTabs().get(1);
                var second = shell.lookup("#tab-second");
                assertFalse(tab.isDisabled(), what);

                tab.setDisable(true);
                assertTrue(tab.isDisable(), what);
                assertTrue(tab.isDisabled(), what);
                assertTrue(second.getPseudoClassStates().contains(PseudoClass.getPseudoClass("disabled")), what);
                assertEquals(true, second.queryAccessibleAttribute(AccessibleAttribute.DISABLED), what);
                tap(second);
                fire(second);
                assertSame(first, shell.getSelectedTab(), what + " after a tap");

                shell.select(tab);
                assertSame(tab, shell.getSelectedTab(), what + " from code");
                assertTrue(second.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")), what);
                shell.select(first);

                tab.setDisable(false);
                shell.setDisable(true);
                assertTrue(tab.isDisabled(), what + " in a disabled shell");
                shell.setDisable(false);
                assertFalse(second.getPseudoClassStates().contains(PseudoClass.getPseudoClass("disabled")), what);
                tap(second);
                assertSame(tab, shell.getSelectedTab(), what + " enabled again");
            }
        });
    }

    // a tap on a drawer item selects it and closes the drawer, select(item) only marks it and does not run its action
    @FxTest
    public void drawerItemsAsHandles() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var opened = new AtomicInteger();
            var search = drawer.addItem("Search", Icons.SEARCH, opened::incrementAndGet);
            assertEquals(List.of("First", "Second", "Search"), drawer.getItems().stream().map(NavigationDrawer.Item::getText).toList());
            assertSame(Icons.SEARCH, search.getIcon());
            assertThrows(UnsupportedOperationException.class, () -> drawer.getItems().remove(search));
            assertEquals("First", drawer.getSelectedItem().getText());

            drawer.select(search);
            assertSame(search, drawer.getSelectedItem());
            assertEquals(0, opened.get(), "runs no action");
            assertTrue(drawer.lookup("#drawer-search").getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));
            assertFalse(drawer.lookup("#drawer-first").getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));

            shell.showDrawer();
            fire(drawer.lookup("#drawer-second"));
            assertEquals("Second", drawer.getSelectedItem().getText());
            assertFalse(shell.isDrawerShowing(), "closed by the tap");
            shell.showDrawer();
            assertTrue(shell.isDrawerShowing());
            shell.hideDrawer();
            assertFalse(shell.isDrawerShowing());
            drawer.select(null);
            assertNull(drawer.getSelectedItem());
        });
    }

    @FxTest
    public void accessibility() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            var opened = new AtomicInteger();
            drawer.addItem("Search", Icons.SEARCH, opened::incrementAndGet);
            shell.showDrawer();
            var first = drawer.lookup("#drawer-first");
            var second = drawer.lookup("#drawer-second");
            assertEquals(AccessibleRole.TAB_ITEM, first.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Second", second.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals(true, first.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, second.queryAccessibleAttribute(AccessibleAttribute.SELECTED));

            fire(second);
            assertEquals("Second", shell.getSelectedTab().getText());
            assertEquals(true, second.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, first.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertFalse(drawer.isShowing());

            shell.showDrawer();
            fire(drawer.lookup("#drawer-search"));
            assertEquals(1, opened.get());

            var scrim = drawer.lookup(".scrim");
            assertNotEquals(AccessibleRole.BUTTON, scrim.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertFalse(scrim.getStyleClass().contains(Gestures.TAPPABLE), "not a touch target");

            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            MobileRoot.of(shell).layout();
            var close = side.lookup(".icon-button");
            assertEquals(AccessibleRole.BUTTON, close.queryAccessibleAttribute(AccessibleAttribute.ROLE));
            assertEquals("Close", close.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            fire(close);
            assertFalse(side.isShowing());
        });
    }

    @FxTest
    public void safeAreaPadsThePanel() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            shell.safeAreaProperty().set(new javafx.geometry.Insets(24, 0, 48, 0));
            shell.showDrawer();
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            assertEquals(new javafx.geometry.Insets(24, 0, 48, 0), drawer.getPanel().getPadding());
        });
    }

    @FxTest
    public void systemSafeAreaWithoutTheShellsOwn() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, 393, true);
            var drawer = drawer(shell);
            shell.showDrawer();
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).layout();
            var none = drawer.getPanel().getPadding();
            var system = new SimpleObjectProperty<>(new javafx.geometry.Insets(24, 0, 48, 0));
            try {
                SystemServices.setSystemSafeArea(system);
                assertPadding(new javafx.geometry.Insets(24, 0, 48, 0), shell, drawer, "the system's");
                system.set(new javafx.geometry.Insets(0, 24, 0, 24));
                assertPadding(new javafx.geometry.Insets(0, 0, 0, 24), shell, drawer, "follows it, e.g. a rotation");
                shell.safeAreaProperty().set(new javafx.geometry.Insets(30, 0, 40, 0));
                assertPadding(new javafx.geometry.Insets(30, 0, 40, 0), shell, drawer, "the app's wins");
                shell.safeAreaProperty().set(javafx.geometry.Insets.EMPTY);
                assertPadding(new javafx.geometry.Insets(0, 0, 0, 24), shell, drawer, "the system's for an empty one");
                shell.safeAreaProperty().set(null);
                assertPadding(new javafx.geometry.Insets(0, 0, 0, 24), shell, drawer, "the system's again");
            } finally {
                SystemServices.setSystemSafeArea(null);
            }
            assertPadding(none, shell, drawer, "none without either");
        });
    }

    // JavaFX focuses the first control of a scene that has no focus owner, also when the focus owner left with its
    // page. In an app with a search field on the first tab, this opened the keyboard at every start and return to the
    // tab.
    @FxTest
    public void noFieldTakesTheFocusByItself() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var search = new SearchBar();
            var button = new Button("Second");
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, page("First", new VBox(search, new TextField("First"))));
            shell.addTab("Second", Icons.REFRESH, page("Second", button));
            var scene = FxTestToolkit.showScene(() -> {
                var created = new Scene(new MobileRoot(shell), 393, 700);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return created;
            }, 393, 700);
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " after the start");

            select(shell, "Second");
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " on the second tab");
            // as a click on the desktop
            button.requestFocus();
            select(shell, "First");
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " back on the first tab");

            shell.push(page("Pushed", new TextField("Pushed")));
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " after a push");
            shell.back();
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " after a pop");

            search.getEditor().requestFocus();
            assertSame(search.getEditor(), scene.getFocusOwner(), platform + " a tap still focuses it");
            shell.push(page("Pushed", new TextField("Pushed")));
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " after a push from the field");
            shell.back();
            FxTestToolkit.waitForIdle();
            assertNoFieldFocused(scene, platform + " after a pop to the field");
            // the Tab key on the desktop still goes on from there
            Event.fireEvent(scene.getFocusOwner(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            assertTrue(scene.getFocusOwner().isFocusTraversable(), platform + " traversed to " + scene.getFocusOwner());
        }
    }

    private static void assertNoFieldFocused(Scene scene, String message) {
        assertFalse(scene.getFocusOwner() instanceof TextInputControl, message + ": " + scene.getFocusOwner());
    }

    // The back icon is the chevron of UIKit in the iOS theme and the arrow of Material in the Android theme. This also
    // works if the shell is not the root of the scene, and after the theme of the scene changed.
    @FxTest
    public void backIconFollowsTheTheme() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("First", Icons.CHECK, page("First"));
            var root = new StackPane(shell);
            var scene = new Scene(root, 393, 700);
            scene.getPreferences().setReducedMotion(true);
            var pushed = page("Detail");
            shell.push(pushed);
            for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS, MobileOs.ANDROID}) {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                var chevron = pushed.getTopAppBar().lookup(".navigation .icon-back");
                var arrow = pushed.getTopAppBar().lookup(".navigation .icon-arrow_back");
                assertNotNull(chevron, platform + " chevron");
                assertNotNull(arrow, platform + " arrow");
                assertEquals(platform.isIos(), chevron.isVisible(), platform + " chevron");
                assertEquals(platform.isAndroid(), arrow.isVisible(), platform + " arrow");
            }
        });
    }

    private static void assertPadding(javafx.geometry.Insets expected, Shell shell, NavigationDrawer drawer, String message) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
        assertEquals(expected, drawer.getPanel().getPadding(), message);
    }

    private static void assertClosed(Shell shell, SideSheet side) {
        assertFalse(side.isShowing());
        assertNull(side.getParent());
    }

    private static NavigationDrawer drawer(Shell shell) {
        var drawer = new NavigationDrawer("Title");
        drawer.select(drawer.addItem("First", Icons.CHECK, () -> select(shell, "First")));
        drawer.addItem("Second", Icons.REFRESH, () -> select(shell, "Second"));
        shell.setDrawer(drawer);
        return drawer;
    }

    private static Shell shell(MobileOs platform, double width, boolean reducedMotion) {
        var shell = new Shell();
        var first = page("First");
        first.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        shell.addTab("First", Icons.CHECK, first);
        shell.addTab("Second", Icons.REFRESH, page("Second"));
        return show(shell, platform, width, reducedMotion);
    }

    private static Shell show(Shell shell, MobileOs platform, double width, boolean reducedMotion) {
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        layOut(shell, width);
        return shell;
    }

    // four tabs on the screen of a phone with its safe area
    private static Shell phone(MobileOs platform, double width, double height, Insets safeArea) {
        var shell = new Shell();
        for (String name : new String[]{"One", "Two", "Three", "Four"}) {
            shell.addTab(name, Icons.CHECK, page(name));
        }
        var scene = new Scene(new MobileRoot(shell), width, height);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        shell.safeAreaProperty().set(safeArea);
        // the chrome that changed with the height of the first layout
        for (int i = 0; i < 2; i++) {
            MobileRoot.of(shell).applyCss();
            MobileRoot.of(shell).resize(width, height);
            MobileRoot.of(shell).layout();
        }
        return shell;
    }

    private static boolean isCompactHeight(Shell shell) {
        return shell.getPseudoClassStates().contains(PseudoClass.getPseudoClass("compact-height"));
    }

    // the views that show, the pages under them stay hidden
    private static List<Node> shown(Parent pages) {
        return pages.getChildrenUnmodifiable().stream().filter(Node::isVisible).toList();
    }

    private static boolean isIn(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    // what the topmost fill of its background covers, in the scene
    private static Bounds fill(Region region) {
        var bounds = Nodes.getSceneBounds(region);
        var insets = region.getBackground().getFills().getLast().getInsets();
        return new BoundingBox(bounds.getMinX() + insets.getLeft(), bounds.getMinY() + insets.getTop(),
                bounds.getWidth() - insets.getLeft() - insets.getRight(), bounds.getHeight() - insets.getTop() - insets.getBottom());
    }

    private static void layOut(Shell shell, double width) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).resize(width, 700);
        MobileRoot.of(shell).layout();
        // the chrome that changed with the width class
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    private static Page page(String title) {
        return page(title, new StackPane());
    }

    private static Page page(String title, Node content) {
        return new Page(title, content);
    }

    private static Page removable(String title, List<String> removed) {
        return new Page(title, new StackPane()) {
            @Override
            public void onRemoved() {
                removed.add(title);
            }
        };
    }

    // as a tap on the tab
    private static void select(Shell shell, String tab) {
        fire(shell.lookup("#tab-" + tab.toLowerCase()));
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static void tap(Node node) {
        var at = node.localToScene(node.getLayoutBounds().getWidth() - 5, 5);
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_PRESSED, at.getX(), at.getY()));
        Event.fireEvent(node, mouse(MouseEvent.MOUSE_RELEASED, at.getX(), at.getY()));
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double sceneX, double sceneY) {
        return mouse(type, sceneX, sceneY, null);
    }

    // with the node as the pick result, so the filters of the shell see it like a real press
    private static MouseEvent mouse(EventType<MouseEvent> type, double sceneX, double sceneY, Node picked) {
        return new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                picked == null ? null : new PickResult(picked, sceneX, sceneY));
    }

    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    // the time on the touch clock of the system when the finger went down, which is not the clock of the drawer
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // [scene px] where a swipe from the start edge goes down
    private static final double EDGE = 5;
    private static final double EDGE_Y = 200;
    // [px/s, drags of 8 ms, 1 for a fling] of fingers that lift about 40 px from where they left the touch slop
    private static final double[][] RELEASES = {{300, 20, 0}, {520, 12, 1}};

}
