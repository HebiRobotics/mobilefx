package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The indicator of a pulled list moves down at half the speed of the finger and stays at the threshold during a
 * refresh.
 * <p>
 * iOS: The indicator is a plain spinner like UIRefreshControl, which only turns while it is visible. The list moves
 * down together with the indicator.
 * <p>
 * Android: The indicator is the disc with an arrow from Material. The list stays in place, as in a SwipeRefreshLayout.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PullToRefreshTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // UIRefreshControl of iOS 27 (r2-check/r2-184644-001.txt): a spoke of 3.67 x 10 pt that ends 15 pt from the middle
    @FxTest
    public void iosIndicatorIsThePlainSpinner() throws Exception {
        var pull = shown(MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> {
            var indicator = (Region) pull.lookup(".pull-indicator");
            var spinner = (ProgressIndicator) indicator.lookup(".progress-indicator");
            var skin = assertInstanceOf(CupertinoProgressIndicatorSkin.class, spinner.getSkin());
            assertFalse(indicator.isVisible(), "at rest");
            assertFalse(skin.isAnimating(), "at rest");

            // past the threshold, where all the spokes show
            pull.onPulled(160);
            pull.applyCss();
            pull.layout();
            assertTrue(indicator.isVisible());
            assertTrue(indicator.getBackground() == null || indicator.getBackground().isEmpty(), "no disc");
            assertNull(indicator.getEffect(), "no shadow");
            assertFalse(indicator.lookup(".icon").isVisible(), "no arrow");
            assertTrue(spinner.isVisible());
            assertEquals(30, spinner.getWidth());
            assertEquals(30, spinner.getHeight());
            var spokes = spinner.lookupAll(".spoke").stream().filter(Node::isVisible).map(Region.class::cast).toList();
            assertEquals(8, spokes.size());
            for (Region spoke : spokes) {
                assertEquals(3.67, spoke.getWidth(), 0.5);
                assertEquals(10, spoke.getHeight(), 0.5);
            }
            assertTrue(skin.isAnimating(), "turns while it shows");
            assertNotEquals(0, indicator.getRotate());
            assertEquals(0, indicator.getRotate() + spinner.getRotate(), "the spokes stay upright");

            pull.onPulled(0);
            assertFalse(indicator.isVisible());
            assertFalse(skin.isAnimating(), "no frames at rest");
        });
    }

    // As in UIRefreshControl, the spokes appear one by one during the pull, clockwise from the top, and don't turn
    // until the last one is visible. Here the last spoke appears when the pull is far enough to refresh. Where it
    // appears in UIRefreshControl was not measured.
    @FxTest
    public void iosSpokesComeWithThePull() throws Exception {
        var pull = shown(MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> {
            var spinner = (ProgressIndicator) pull.lookup(".pull-indicator > .progress-indicator");
            var skin = (CupertinoProgressIndicatorSkin) spinner.getSkin();
            var spokes = spinner.getChildrenUnmodifiable().stream().filter(node -> node.getStyleClass().contains("spoke")).toList();
            assertEquals(8, spokes.size());
            // {pull of the finger in px, number of visible spokes}. The indicator moves at half the speed of the
            // finger, so it reaches the threshold of 64 px at 128 px.
            int[][] pulls = {{10, 0}, {16, 1}, {40, 2}, {64, 4}, {100, 6}, {127, 7}, {128, 8}, {300, 8}, {40, 2}};
            for (int[] pulled : pulls) {
                String what = "pulled " + pulled[0] + " px";
                pull.onPulled(pulled[0]);
                pull.layout();
                assertEquals(pulled[1], spokes.stream().filter(Node::isVisible).count(), what);
                for (int i = 0; i < pulled[1]; i++) {
                    assertTrue(spokes.get(i).isVisible(), what + ", spoke " + i);
                    assertEquals(45 * i, spokes.get(i).getRotate(), what + ", clockwise from the top");
                }
                if (pulled[1] < 8) {
                    assertEquals(0, skin.getHead(), what + ", stands still");
                    assertEquals(1, spokes.get(0).getOpacity(), what);
                }
            }

            // all spokes are visible during a refresh, also if the page started it
            pull.showTurning();
            assertEquals(8, spokes.stream().filter(Node::isVisible).count(), "while it refreshes");
            pull.motion.stop();
            pull.onPulled(0);
        });
    }

    @FxTest
    public void androidIndicatorIsTheDiscWithTheArrow() throws Exception {
        var pull = shown(MobileOs.ANDROID);
        FxTestToolkit.runAndWait(() -> {
            var indicator = (Region) pull.lookup(".pull-indicator");
            pull.onPulled(100);
            pull.applyCss();
            pull.layout();
            assertTrue(indicator.isVisible());
            assertEquals(40, indicator.getWidth());
            assertEquals(40, indicator.getHeight());
            assertEquals(20, indicator.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius(), "the disc");
            assertNotNull(indicator.getEffect(), "its shadow");
            assertTrue(indicator.lookup(".icon").isVisible(), "the arrow");
            var spinner = indicator.lookup(".progress-indicator");
            assertFalse(spinner.isVisible());
            assertFalse(spinner.isManaged());
        });
    }

    @FxTest
    public void listFollowsOnIosAndStaysOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var rows = new VBox(new Label("First"), new Label("Second"));
                var scroll = new ScrollPane(rows);
                var refreshes = new AtomicInteger();
                var pull = new PullToRefresh(scroll, () -> refreshes.incrementAndGet() > 0);
                var scene = new Scene(pull, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                // the first pass creates the skin
                pull.applyCss();
                pull.applyCss();
                pull.layout();
                assertInstanceOf(ScrollingScrollPaneSkin.class, scroll.getSkin(), platform.name());
                Node indicator = pull.lookup(".pull-indicator");
                boolean follows = platform.isIos();
                assertFalse(indicator.isVisible(), platform + " at rest");

                pull.onPulled(100);
                assertTrue(indicator.isVisible(), platform.name());
                assertEquals(50 - 40, indicator.getTranslateY(), platform + " indicator, 40 px high");
                assertEquals(follows ? 50 : 0, rows.getTranslateY(), platform + " list");
                pull.onPulled(0);
                assertFalse(indicator.isVisible(), platform + " let go of");
                assertEquals(0, rows.getTranslateY(), platform.name());

                // After a pull past the threshold of 64 px, the indicator goes back to the threshold and turns there.
                pull.onPulled(160);
                assertEquals(follows ? 80 : 0, rows.getTranslateY(), platform + " list");
                pull.onReleased(160, 0);
                assertEquals(1, refreshes.get(), platform.name());
                pull.motion.jumpTo(Duration.millis(450));
                assertEquals(64 - 40, indicator.getTranslateY(), 1E-9, platform + " indicator while it refreshes");
                assertEquals(follows ? 64 : 0, rows.getTranslateY(), 1E-9, platform + " list while it refreshes");
                pull.motion.stop();
            });
        }
    }

    @FxTest
    public void listViewFollowsOnIosAndStaysOnAndroid() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var list = new ListView<>(FXCollections.observableArrayList("First", "Second"));
                var refreshes = new AtomicInteger();
                var pull = new PullToRefresh(list, () -> refreshes.incrementAndGet() > 0);
                var scene = new Scene(pull, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                pull.applyCss();
                pull.applyCss();
                pull.layout();
                assertInstanceOf(ScrollingListViewSkin.class, list.getSkin(), platform.name());
                boolean follows = platform.isIos();

                pull.onPulled(100);
                assertEquals(follows ? 50 : 0, list.getTranslateY(), platform + " list");
                pull.onPulled(160);
                pull.onReleased(160, 0);
                assertEquals(1, refreshes.get(), platform.name());
                pull.motion.stop();
            });
        }
    }

    @FxTest
    public void runnableRefreshShowsRefreshing() {
        FxTestToolkit.runAndWait(() -> {
            var refreshes = new AtomicInteger();
            var pull = new PullToRefresh(new ScrollPane(new VBox(new Label("First"))), () -> {
                refreshes.incrementAndGet();
            });
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            pull.applyCss();
            pull.layout();
            pull.onPulled(160);
            pull.onReleased(160, 0);
            assertEquals(1, refreshes.get());
            assertTrue(pull.isRefreshing());
            pull.motion.stop();
        });
    }

    // a void method resolves to the Runnable form and a boolean one to the BooleanSupplier form, without a cast
    @FxTest
    public void voidAndBooleanRefreshesResolve() {
        FxTestToolkit.runAndWait(() -> {
            new PullToRefresh(new ScrollPane(), this::booleanRefresh);
            new PullToRefresh(new ListView<String>(), this::voidRefresh);
            var started = new PullToRefresh(new ScrollPane(new VBox()), this::voidRefresh);
            var declined = new PullToRefresh(new ListView<String>(), this::booleanRefresh);
            for (var pull : List.of(started, declined)) {
                pull.onPulled(160);
                pull.onReleased(160, 0);
                pull.motion.stop();
            }
            assertTrue(started.isRefreshing(), "void counts as started");
            assertFalse(declined.isRefreshing(), "false springs back");
        });
    }

    private void voidRefresh() {
    }

    private boolean booleanRefresh() {
        return false;
    }

    @FxTest
    public void listViewKeepsThePullAcrossSkins() {
        FxTestToolkit.runAndWait(() -> {
            var list = new ListView<>(FXCollections.observableArrayList("First", "Second"));
            var pull = new PullToRefresh(list, () -> true);
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            pull.applyCss();
            var first = assertInstanceOf(ScrollingListViewSkin.class, list.getSkin());
            assertSame(pull, first.getScroller().getPull());

            var second = new ScrollingListViewSkin<>(list);
            list.setSkin(second);
            assertSame(pull, second.getScroller().getPull(), "the new skin's");
            assertNull(first.getScroller().getPull(), "not the old one's");
        });
    }

    @FxTest
    public void pageScrollerIsTheListView() {
        FxTestToolkit.runAndWait(() -> {
            var list = new ListView<String>();
            assertSame(list, Shell.findScroller(new PullToRefresh(list, () -> true)));
            var scroll = new ScrollPane();
            assertSame(scroll, Shell.findScroller(new PullToRefresh(scroll, () -> true)));
        });
    }

    @FxTest
    public void thresholdTicksOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var haptics = new ArrayList<MobileTheme.Haptic>();
                SystemServices.setOnPlayHaptic(haptics::add);
                try {
                    var rows = new VBox(new Label("First"), new Label("Second"));
                    var scroll = new ScrollPane(rows);
                    var pull = new PullToRefresh(scroll, () -> true);
                    var scene = new Scene(pull, 393, 600);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    pull.applyCss();
                    pull.applyCss();
                    pull.layout();
                    // The indicator moves half as far, to 50, 70, and 80 px. The threshold is 64 px.
                    pull.onPulled(100);
                    pull.onPulled(140);
                    pull.onPulled(160);
                    pull.onReleased(160, 0);
                    pull.motion.stop();
                    // UIRefreshControl has a haptic at the threshold, SwipeRefreshLayout has none (S20 and Android 16
                    // phone)
                    assertEquals(platform.isIos() ? List.of(MobileTheme.Haptic.THRESHOLD) : List.of(), haptics, platform.name());
                } finally {
                    SystemServices.setOnPlayHaptic(null);
                }
            });
        }
    }

    // with reduced motion the list jumps, but the progress indicator still turns
    @FxTest
    public void listJumpsWithReducedMotion() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Label("First"), new Label("Second"));
            var scroll = new ScrollPane(rows);
            var busy = new AtomicBoolean();
            var pull = new PullToRefresh(scroll, () -> true, busy::get);
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            pull.applyCss();
            pull.applyCss();
            Node indicator = pull.lookup(".pull-indicator");

            pull.onPulled(100);
            pull.onReleased(100, 0);
            assertEquals(0, rows.getTranslateY(), "back at once");
            assertFalse(indicator.isVisible());

            busy.set(true);
            pull.onPulled(160);
            pull.onReleased(160, 0);
            assertEquals(64, rows.getTranslateY(), "at the threshold at once");
            assertEquals(64 - 40, indicator.getTranslateY());
            assertEquals(Animation.Status.RUNNING, pull.motion.getStatus(), "turns while it refreshes");
            busy.set(false);
            pull.motion.jumpTo(pull.motion.getTotalDuration());
            pull.motion.stop();
            pull.motion.getOnFinished().handle(null);
            assertEquals(0, rows.getTranslateY(), "back at once after the refresh");
            assertFalse(indicator.isVisible());
        });
    }

    // like beginRefreshing, endRefreshing, and isRefreshing of UIRefreshControl
    @FxTest
    public void refreshingFromThePageAndFromAPull() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Label("First"), new Label("Second"));
            var busy = new AtomicBoolean();
            var pull = new PullToRefresh(new ScrollPane(rows), () -> true, busy::get);
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            pull.applyCss();
            Node indicator = pull.lookup(".pull-indicator");

            pull.setRefreshing(true);
            assertEquals(64, rows.getTranslateY(), "at the threshold without a pull");
            assertTrue(indicator.isVisible());
            for (int i = 0; i < 3; i++) {
                finishTurn(pull);
                assertEquals(Animation.Status.RUNNING, pull.motion.getStatus(), "turns until the page ends it");
                assertTrue(pull.isRefreshing());
            }
            pull.setRefreshing(false);
            assertEquals(0, rows.getTranslateY(), "back at once");
            assertFalse(indicator.isVisible());

            pull.onPulled(160);
            pull.onReleased(160, 0);
            assertTrue(pull.isRefreshing(), "a pull that refreshes");
            finishTurn(pull);
            assertFalse(pull.isRefreshing(), "until it is no longer busy");
            assertFalse(indicator.isVisible());
        });
    }

    // the refresh runs until the app calls setRefreshing(false), as in SwipeRefreshLayout and UIRefreshControl
    @FxTest
    public void runnableRefreshTurnsUntilTheAppEndsIt() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Label("First"), new Label("Second"));
            var refreshes = new AtomicInteger();
            var pull = new PullToRefresh(new ScrollPane(rows), () -> {
                refreshes.incrementAndGet();
            });
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            pull.applyCss();
            Node indicator = pull.lookup(".pull-indicator");

            pull.onPulled(160);
            pull.onReleased(160, 0);
            assertEquals(1, refreshes.get());
            for (int i = 0; i < 3; i++) {
                finishTurn(pull);
                assertEquals(Animation.Status.RUNNING, pull.motion.getStatus(), "turns until the app ends it");
                assertTrue(pull.isRefreshing());
            }
            pull.setRefreshing(false);
            assertEquals(0, rows.getTranslateY(), "back at once");
            assertFalse(indicator.isVisible());
        });
    }

    @FxTest
    public void busyRefreshEndedByTheApp() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Label("First"), new Label("Second"));
            var pull = new PullToRefresh(new ScrollPane(rows), () -> true, () -> true);
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
            pull.applyCss();
            Node indicator = pull.lookup(".pull-indicator");

            pull.onPulled(160);
            pull.onReleased(160, 0);
            finishTurn(pull);
            assertTrue(pull.isRefreshing(), "while busy");
            pull.setRefreshing(false);
            assertFalse(pull.isRefreshing(), "ended though still busy");
            assertEquals(0, rows.getTranslateY());
            assertFalse(indicator.isVisible());
        });
    }

    // If the app ends the refresh in the middle of a turn, the indicator starts to move back immediately. This is the
    // same for a refresh started by a pull and for one started by the page.
    @FxTest
    public void appEndsTheRefreshMidTurn() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Label("First"), new Label("Second"));
            var pull = new PullToRefresh(new ScrollPane(rows), () -> {
            });
            var scene = new Scene(pull, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            pull.applyCss();

            pull.onPulled(160);
            pull.onReleased(160, 0);
            endMidTurn(pull, rows);

            pull.setRefreshing(true);
            endMidTurn(pull, rows);
        });
    }

    private static void endMidTurn(PullToRefresh pull, VBox rows) {
        var turn = pull.motion;
        turn.jumpTo(turn.getTotalDuration().subtract(Duration.millis(250)));
        assertEquals(64, rows.getTranslateY(), "at the threshold mid-turn");
        pull.setRefreshing(false);
        assertFalse(pull.isRefreshing());
        assertNotSame(turn, pull.motion, "back without finishing the turn");
        assertEquals(Animation.Status.STOPPED, turn.getStatus());
        assertEquals(Animation.Status.RUNNING, pull.motion.getStatus(), "slides back");
        pull.motion.jumpTo(pull.motion.getTotalDuration());
        pull.motion.stop();
        assertEquals(0, rows.getTranslateY());
    }

    private static void finishTurn(PullToRefresh pull) {
        var turn = pull.motion;
        turn.jumpTo(turn.getTotalDuration());
        turn.stop();
        turn.getOnFinished().handle(null);
    }

    @FxTest
    public void stopsTurningOffTheScene() {
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Label("First"), new Label("Second"));
            var busy = new AtomicBoolean(true);
            var pull = new PullToRefresh(new ScrollPane(rows), () -> true, busy::get);
            var scene = new Scene(pull, 393, 600);
            scene.getPreferences().setReducedMotion(false);
            pull.onPulled(160);
            pull.onReleased(160, 0);
            var turn = pull.motion;

            // the page leaves the scene during the refresh
            scene.setRoot(new StackPane());
            turn.jumpTo(turn.getTotalDuration());
            turn.stop();
            turn.getOnFinished().handle(null);
            assertSame(turn, pull.motion, "no next turn");

            scene.setRoot(pull);
            assertNotSame(turn, pull.motion, "turns again once it is back");
            assertEquals(Animation.Status.RUNNING, pull.motion.getStatus());
            pull.motion.stop();
        });
    }

    // The indicator is above the large title and the search bar. Both move down with the list, as in Mail on iOS.
    @FxTest
    public void aboveTheLargeTitleAndSearchOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new RefreshPage(TopAppBar.TitleSize.LARGE);
            page.getTopAppBar().setSearch(page.search);
            shell(MobileOs.IOS, page);
            var large = page.getTopAppBar().getLargeTitle();
            assertTrue(large.isVisible(), "the large title");
            assertSame(page.scroll.getContent(), large.getParent());
            assertNotNull(page.search.getParent(), "the search bar");
            assertSame(page.scroll.getContent(), page.search.getParent().getParent(), "below the title");
            double title = large.localToScene(0, 0).getY();
            double search = page.search.localToScene(0, 0).getY();

            page.pull.onPulled(100);
            var indicator = (Region) page.pull.lookup(".pull-indicator");
            assertEquals(title + 50, large.localToScene(0, 0).getY(), 0.5, "the title goes down with the list");
            assertEquals(search + 50, page.search.localToScene(0, 0).getY(), 0.5, "the search bar too");
            // compares the middle, because the indicator is rotated around it (40 px high)
            assertEquals(title + 50 - 20, indicator.localToScene(20, 20).getY(), 0.5, "the indicator above them");
            page.pull.onPulled(0);
            assertEquals(title, large.localToScene(0, 0).getY(), 0.5);
        });
    }

    // Like PullToRefreshBox in Compose, the indicator is below the expanded title of a medium or large top app bar. A
    // search bar replaces the large title, so the indicator is then right below the app bar.
    @FxTest
    public void belowTheExpandedTitleOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            for (var size : new TopAppBar.TitleSize[]{TopAppBar.TitleSize.MEDIUM, TopAppBar.TitleSize.LARGE}) {
                for (boolean search : new boolean[]{false, true}) {
                    String of = size + (search ? " with search" : "");
                    var page = new RefreshPage(size);
                    page.getTopAppBar().setSearch(search ? page.search : null);
                    shell(MobileOs.ANDROID, page);
                    var large = page.getTopAppBar().getLargeTitle();
                    assertEquals(!search, large.isVisible(), of + " the large title");
                    double rows = page.rows.localToScene(0, 0).getY();
                    double top = search ? page.scroll.localToScene(0, 0).getY() : large.localToScene(0, large.getHeight()).getY();

                    page.pull.onPulled(100);
                    var indicator = (Region) page.pull.lookup(".pull-indicator");
                    assertEquals(rows, page.rows.localToScene(0, 0).getY(), 0.5, of + " the list stays");
                    assertEquals(top + 50 - 20, indicator.localToScene(20, 20).getY(), 0.5, of + " the indicator's middle");
                    assertTrue(indicator.isVisible(), of);
                    page.pull.onPulled(0);
                }
            }
        });
    }

    private static Shell shell(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        // a second pass, because the shell only sets the paddings and the Material bar once it has a scene (see
        // Shell.applyChrome)
        root.applyCss();
        root.layout();
        return shell;
    }

    private static class RefreshPage extends Page {

        RefreshPage(TopAppBar.TitleSize size) {
            super("Modules");
            getTopAppBar().setTitleSize(size);
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            setContent(pull);
        }

        final SearchBar search = new SearchBar();
        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);
        final PullToRefresh pull = new PullToRefresh(scroll, () -> true);

    }

    private static PullToRefresh shown(MobileOs platform) throws Exception {
        var pull = FxTestToolkit.runAndWait(() -> {
            var rows = new VBox(new Region());
            rows.setMinHeight(600);
            return new PullToRefresh(new ScrollPane(rows), () -> true);
        });
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(pull);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return scene;
        }, 393, 400);
        FxTestToolkit.waitForEvents();
        return pull;
    }

}
