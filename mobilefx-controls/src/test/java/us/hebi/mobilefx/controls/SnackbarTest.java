package us.hebi.mobilefx.controls;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * At the bottom on Android and the top on iOS unless -mobile-side says otherwise, clear of a shell's safe area, tab bar,
 * and, at the top on Android, under the top app bar, one per
 * host with the others waiting their turn (the newest alone sending the one showing away with the Views
 * scheme), gone after its duration unless a finger holds it
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SnackbarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void edgeByPlatformOnePerHost() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                // the first one goes at once
                scene.getPreferences().setReducedMotion(true);
                var first = new Snackbar("First");
                first.show(host);
                var second = new Snackbar("Second").action("Undo", () -> {
                });
                second.show(host);
                // which waits its turn
                first.hide();
                host.layout();
                assertEquals(List.of(second), shown(host), platform.name());
                assertEquals(platform == MobileOs.IOS ? Pos.TOP_CENTER : Pos.BOTTOM_CENTER, second.getAlignment());
                var bar = (Region) second.lookup(".bar");
                assertEquals(platform == MobileOs.IOS ? 8 : 16, bar.getLayoutX(), platform.name());
                assertNotNull(second.lookup(".action"));
                // its timeout would hide it during a later test
                second.hide();
            });
        }
    }

    @FxTest
    public void showsAPlainMessage() throws Exception {
        FxTester.runAndWait(() -> {
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var snackbar = Snackbar.show(host, "Saved");
            assertEquals(List.of(snackbar), shown(host));
            assertEquals("Saved", snackbar.getMessage());
            snackbar.hide();
        });
    }

    // as wide as Compose's snackbar or the iPad's banner at most, centered in a wide window, and the width less its
    // margins in a narrow one
    @FxTest
    public void atMostThePlatformsWidthCentered() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double maxWidth = platform == MobileOs.IOS ? 557 : 600;
            double margins = platform == MobileOs.IOS ? 16 : 32;
            for (int width : new int[]{1024, 390}) {
                FxTester.runAndWait(() -> {
                    var host = new MobileRoot();
                    var scene = new Scene(host, width, 768);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    scene.getPreferences().setReducedMotion(true);
                    var snackbar = Snackbar.show(host, "Saved");
                    host.layout();
                    var bar = Nodes.sceneBounds(snackbar.getBar());
                    assertEquals(Math.min(maxWidth, width - margins), bar.getWidth(), platform + " " + width);
                    assertEquals(width / 2.0, bar.getCenterX(), 0.5, platform + " " + width);
                    snackbar.hide();
                });
            }
        }
    }

    // a long message wraps beside the action, which keeps its label
    @FxTest
    public void longMessageKeepsTheAction() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var snackbar = new Snackbar("Log saved: 2026-10-18_01-50-44.175.hebilog, 3 modules, 773.5 kB").action("View", () -> {
                });
                snackbar.show(host);
                host.layout();
                for (String selector : new String[]{".message", ".action"}) {
                    var label = (Label) snackbar.lookup(selector);
                    var rendered = (Text) label.lookup(".text");
                    assertEquals(label.getText(), rendered.getText(), platform.name() + " " + selector);
                }
                snackbar.hide();
            });
        }
    }

    @FxTest
    public void clearOfTheShellsSafeAreaAndTabBar() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
                // a second tab, whose bar shows
                shell.addTab("Other", Icons.REFRESH, new Page("Other", new StackPane()));
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                var snackbar = new Snackbar("Saved");
                snackbar.show(shell);
                MobileRoot.of(shell).layout();
                var bar = (Region) snackbar.lookup(".bar");
                if (platform == MobileOs.IOS) {
                    assertEquals(59, snackbar.getLayoutY() + bar.getLayoutY(), platform.name());
                } else {
                    var tabBar = (Region) shell.lookup(".tab-bar");
                    assertEquals(tabBar.getLayoutY() - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), platform.name());
                }
                // its timeout would play the exit during a later test, which counts the pulses of any animation
                snackbar.hide();
            });
        }
    }

    // -mobile-side puts it at either edge on both platforms, at the top on Android under the page's top app bar and at
    // the bottom on iOS above the tab bar, each with the stylesheet's padding to what it keeps clear of
    @FxTest
    public void eitherSideOnBothPlatforms() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String side : new String[]{"top", "bottom"}) {
                FxTester.runAndWait(() -> {
                    var shell = new Shell();
                    shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
                    shell.addTab("Other", Icons.REFRESH, new Page("Other", new StackPane()));
                    var root = new MobileRoot(shell);
                    var scene = new Scene(root, 393, 700);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    scene.getPreferences().setReducedMotion(true);
                    shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                    root.applyCss();
                    root.layout();
                    var snackbar = new Snackbar("Saved");
                    snackbar.setStyle("-mobile-side: " + side);
                    snackbar.show(shell);
                    root.layout();
                    var bar = Nodes.sceneBounds(snackbar.getBar());
                    String at = platform + " " + side;
                    double gap = platform == MobileOs.IOS ? 8 : 16;
                    if (side.equals("top")) {
                        assertEquals(Pos.TOP_CENTER, snackbar.getAlignment(), at);
                        double above = platform == MobileOs.IOS ? 59 : Nodes.sceneBounds(shell.getCurrentPage().getTopAppBar()).getMaxY() + gap;
                        assertEquals(above, bar.getMinY(), at);
                    } else {
                        assertEquals(Pos.BOTTOM_CENTER, snackbar.getAlignment(), at);
                        assertEquals(Nodes.sceneBounds(shell.lookup(".tab-bar")).getMinY() - gap, bar.getMaxY(), at);
                    }
                    snackbar.hide();
                });
            }
        }
    }

    // the banner slides in from the edge it shows at and leaves toward it
    @FxTest
    public void bannerSlidesInFromItsSide() throws Exception {
        for (String side : new String[]{"top", "bottom"}) {
            FxTester.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                var snackbar = new Snackbar("Saved");
                snackbar.setStyle("-mobile-side: " + side);
                snackbar.show(host);
                var bar = snackbar.getBar();
                double from = bar.getTranslateY();
                assertTrue(side.equals("top") ? from < 0 : from > 0, side + " from " + from);
                FxTester.finishTransitions();
                assertEquals(0, bar.getTranslateY(), side);
                snackbar.hide();
                FxTester.advance(Duration.millis(100));
                double to = bar.getTranslateY();
                assertTrue(side.equals("top") ? to < 0 : to > 0, side + " toward " + to);
                FxTester.finishTransitions();
                assertEquals(List.of(), shown(host), side);
            });
        }
    }

    // without a shell Android's snackbar at the top keeps the 16 px it keeps from the bottom, iOS's banner its 8 px
    @FxTest
    public void topWithoutAShellKeepsItsGap() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var snackbar = new Snackbar("Saved");
                snackbar.setStyle("-mobile-side: top");
                snackbar.show(host);
                host.layout();
                assertEquals(platform == MobileOs.IOS ? 8 : 16, Nodes.sceneBounds(snackbar.getBar()).getMinY(), platform.name());
                snackbar.hide();
            });
        }
    }

    // without a shell, clear of the status bar at the top and the home indicator at the bottom
    @FxTest
    public void withoutAShellClearOfTheSystemsSafeArea() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String side : new String[]{"top", "bottom"}) {
                FxTester.runAndWait(() -> {
                    try (var system = FakeHost.install()) {
                        system.setSafeArea(new Insets(47, 0, 34, 0));
                        var host = new MobileRoot();
                        var scene = new Scene(host, 393, 600);
                        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                        scene.getPreferences().setReducedMotion(true);
                        var snackbar = new Snackbar("Saved");
                        snackbar.setStyle("-mobile-side: " + side);
                        snackbar.show(host);
                        host.layout();
                        var bar = Nodes.sceneBounds(snackbar.getBar());
                        String at = platform + " " + side;
                        // with the stylesheet gap beyond the inset, as in a shell. On iOS the larger of both applies at
                        // the top.
                        if (side.equals("top")) {
                            assertTrue(bar.getMinY() >= 47, at + " " + bar.getMinY());
                        } else {
                            assertTrue(bar.getMaxY() < 600 - 34, at + " " + bar.getMaxY());
                        }
                        snackbar.hide();
                    }
                });
            }
        }
    }

    // Android resizes the window for the keyboard, which covers the tab bar
    @FxTest
    public void aboveTheKeyboardOnAndroid() throws Exception {
        FxTester.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
            shell.addTab("Other", Icons.REFRESH, new Page("Other", new StackPane()));
            var root = new MobileRoot(shell);
            var scene = new Scene(root, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            shell.safeAreaProperty().set(new Insets(24, 0, 48, 0));
            root.applyCss();
            root.layout();
            var snackbar = new Snackbar("Sent");
            snackbar.show(shell);
            root.layout();
            var bar = (Region) snackbar.lookup(".bar");
            for (double overlap : new double[]{300, 0}) {
                root.applyKeyboard(overlap, Duration.ZERO, Motion.STANDARD);
                FxTester.layoutPulse(scene);
                double end = overlap > 0 ? 700 - overlap : shell.lookup(".tab-bar").getLayoutY();
                assertEquals(end - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), "overlap " + overlap);
            }
            snackbar.hide();
        });
    }

    // a page that pans for its field lays no shell out, the snackbar moves with the keyboard all the same. No safe area,
    // as layoutPulse restyles the whole root and the bars' safe area then lays the shell out in every pulse
    @FxTest
    public void aboveTheKeyboardOfAPageThatPans() throws Exception {
        for (boolean showFirst : new boolean[]{false, true}) {
            FxTester.runAndWait(() -> {
                var field = new TextField("Field");
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page", new VBox(field)));
                shell.addTab("Other", Icons.REFRESH, new Page("Other", new StackPane()));
                var root = new MobileRoot(shell);
                var scene = new Scene(root, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                root.applyCss();
                root.layout();
                field.requestFocus();
                FxTester.layoutPulse(scene);
                var snackbar = new Snackbar("Sent");
                if (showFirst) {
                    snackbar.show(shell);
                    FxTester.layoutPulse(scene);
                }
                root.applyKeyboard(300, Duration.ZERO, Motion.STANDARD);
                FxTester.layoutPulse(scene);
                if (!showFirst) {
                    snackbar.show(shell);
                    FxTester.layoutPulse(scene);
                }
                var bar = (Region) snackbar.lookup(".bar");
                String order = showFirst ? "shown first" : "shown with the keyboard";
                assertEquals(700 - 300 - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), order);
                root.applyKeyboard(0, Duration.ZERO, Motion.STANDARD);
                FxTester.layoutPulse(scene);
                double tabBar = shell.lookup(".tab-bar").getLayoutY();
                assertEquals(tabBar - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), order + ", keyboard down");
                snackbar.hide();
            });
        }
    }

    // Views' SnackbarManager with the Views scheme
    @FxTest
    public void newestWaitsUntilTheOneShowingHasGone() throws Exception {
        var host = FxTester.runAndWait(() -> new MobileRoot());
        var scene = FxTester.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 600);
        FxTester.runAndWait(() -> MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.VIEWS));
        var first = FxTester.runAndWait(() -> snackbar("First", Duration.minutes(1)));
        var second = FxTester.runAndWait(() -> snackbar("Second", Duration.minutes(1)));
        var third = FxTester.runAndWait(() -> snackbar("Third", Duration.minutes(1)));
        FxTester.runAndWait(() -> {
            first.show(host);
            second.show(host);
            assertEquals(List.of(first), shown(host), "the first one on its way out");
        });
        FxTester.waitFor(() -> FxTester.runAndWait(() -> shown(host).equals(List.of(second))));
        FxTester.runAndWait(() -> {
            // the newest one takes the waiting place, a closed one that waits never shows
            third.show(host);
            first.show(host);
            first.hide();
            assertEquals(List.of(second), shown(host));
        });
        FxTester.waitFor(() -> FxTester.runAndWait(() -> shown(host).isEmpty()));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertTrue(shown(host).isEmpty(), "none waiting: " + shown(host)));
    }

    // Compose's SnackbarHostState with its motion schemes, and the banner on iOS
    @FxTest
    public void eachWaitsItsTurnBehindTheOneShowing() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.STANDARD);
                scene.getPreferences().setReducedMotion(true);
                var first = snackbar("First", Duration.minutes(1));
                var second = snackbar("Second", Duration.minutes(1));
                var third = snackbar("Third", Duration.minutes(1));
                var fourth = snackbar("Fourth", Duration.minutes(1));
                first.show(host);
                second.show(host);
                third.show(host);
                fourth.show(host);
                assertEquals(List.of(first), shown(host), platform + ": the first one stays");
                assertEquals(1, first.getBar().getOpacity(), platform.name());
                assertTrue(first.isShowing(), platform.name());
                assertFalse(second.isShowing(), platform + ": a waiting one");

                // a waiting one that closes never shows, the others in their order
                third.hide();
                first.hide();
                assertEquals(List.of(second), shown(host), platform.name());
                second.hide();
                assertEquals(List.of(fourth), shown(host), platform.name());
                fourth.hide();
                assertTrue(shown(host).isEmpty(), platform + " none waiting: " + shown(host));
            });
        }
    }

    @FxTest
    public void fingerHoldsIt() throws Exception {
        var host = FxTester.runAndWait(() -> new MobileRoot());
        FxTester.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxTester.runAndWait(() -> snackbar("Saved", Duration.millis(200)));
        FxTester.runAndWait(() -> {
            snackbar.show(host);
            host.layout();
            Touch.press(snackbar.lookup(".bar"));
        });
        FxTester.waitOut(Duration.millis(600));
        FxTester.runAndWait(() -> {
            assertTrue(shown(host).contains(snackbar), "held");
            release(snackbar);
            assertTrue(shown(host).contains(snackbar), "the duration starts over");
        });
        FxTester.waitFor(() -> FxTester.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    @FxTest
    public void goesAwayByItself() throws Exception {
        var host = FxTester.runAndWait(() -> new MobileRoot());
        FxTester.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxTester.runAndWait(() -> snackbar("Saved", Duration.millis(100)));
        FxTester.runAndWait(() -> snackbar.show(host));
        assertTrue(FxTester.runAndWait(() -> shown(host).contains(snackbar)));
        FxTester.waitFor(() -> FxTester.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    // The iPhone: the timeout was a PauseTransition, which pulsed 120 times a second for the 4 s that the bar stood still
    @FxTest
    public void restsWhileItShows() throws Exception {
        var host = FxTester.runAndWait(() -> new MobileRoot());
        var scene = FxTester.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 600);
        FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        Pulses.waitForRest(scene);
        var snackbar = FxTester.runAndWait(() -> snackbar("Saved", Duration.seconds(1)));
        FxTester.runAndWait(() -> snackbar.show(host));
        FxTester.waitForEvents();
        int pulses = Pulses.countPulses(scene, Duration.millis(300));
        assertTrue(FxTester.runAndWait(() -> shown(host).contains(snackbar)), "still there");
        assertTrue(pulses <= 1, pulses + " pulses while it shows");
        FxTester.waitFor(() -> FxTester.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    // Compose's SnackbarResult, for an undo that deletes for good once it went without one, also with motion off where
    // the snackbar left before its action ran
    @FxTest
    public void reportsTheActionOnceAfterItRan() throws Exception {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
            var host = host(level, MobileTheme.AndroidMotion.STANDARD);
            var events = new ArrayList<String>();
            var snackbar = new Snackbar("Deleted").action("Undo", () -> events.add("undo"));
            snackbar.show(host, result -> events.add(result.name()));
            FxTester.finishTransitions();
            var action = snackbar.lookup(".action");
            action.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of("undo", "ACTION_PERFORMED"), events, level.name());
            // a tap while it leaves, and a hide after it went
            action.executeAccessibleAction(AccessibleAction.FIRE);
            FxTester.finishTransitions();
            snackbar.hide();
            assertEquals(List.of("undo", "ACTION_PERFORMED"), events, level.name());
            assertTrue(shown(host).isEmpty(), level.name());
        }
    }

    // the action's text and handler as properties, as FXML sets them
    @FxTest
    public void actionFollowsItsProperties() throws Exception {
        var host = host(MobileTheme.Animations.OFF, MobileTheme.AndroidMotion.STANDARD);
        var sources = new ArrayList<Object>();
        var snackbar = new Snackbar("Deleted");
        assertNull(snackbar.lookup(".action"), "none by default");
        snackbar.setActionText("Undo");
        snackbar.setOnAction(event -> sources.add(event.getSource()));
        snackbar.show(host);
        FxTester.finishTransitions();
        var action = (Label) snackbar.lookup(".action");
        assertEquals("Undo", action.getText());
        action.executeAccessibleAction(AccessibleAction.FIRE);
        assertEquals(List.of(snackbar), sources);
        assertFalse(snackbar.isShowing());
        snackbar.setActionText(null);
    }

    @FxTest
    public void reportsDismissedOnceItGoesAway() throws Exception {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
            var host = host(level, MobileTheme.AndroidMotion.STANDARD);
            var results = new ArrayList<Snackbar.Result>();
            var timedOut = snackbar("Saved", Duration.millis(100)).action("View", () -> fail("not tapped"));
            timedOut.show(host, results::add);
            FxTester.waitFor(() -> !shown(host).contains(timedOut));
            assertEquals(List.of(Snackbar.Result.DISMISSED), results, level.name());

            var hidden = snackbar("Saved", Duration.minutes(1));
            hidden.show(host, results::add);
            hidden.hide();
            hidden.hide();
            FxTester.finishTransitions();
            assertEquals(List.of(Snackbar.Result.DISMISSED, Snackbar.Result.DISMISSED), results, level.name());
        }
    }

    // Compose's Snackbar(withDismissAction = true): the close at the end, also before an action added after it, whose
    // tap reports DISMISSED without the action
    @FxTest
    public void dismissActionReportsDismissed() throws Exception {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
            var host = host(level, MobileTheme.AndroidMotion.STANDARD);
            var events = new ArrayList<String>();
            var snackbar = snackbar("Deleted", Duration.INDEFINITE);
            snackbar.setDismissActionVisible(true);
            snackbar.action("Undo", () -> events.add("undo"));
            snackbar.show(host, result -> events.add(result.name()));
            FxTester.finishTransitions();
            var dismiss = snackbar.lookup(".dismiss");
            assertSame(dismiss, ((Region) snackbar.lookup(".bar")).getChildrenUnmodifiable().getLast(), level.name());
            dismiss.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of("DISMISSED"), events, level.name());
            FxTester.finishTransitions();
            assertTrue(shown(host).isEmpty(), level.name());
        }
    }

    // the banner and the bar keep their height of one line with it
    @FxTest
    public void dismissActionKeepsTheHeight() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var plain = new Snackbar("Saved").action("View", () -> {
                });
                plain.show(host);
                host.layout();
                double height = plain.lookup(".bar").getLayoutBounds().getHeight();
                plain.hide();
                var closing = new Snackbar("Saved").action("View", () -> {
                });
                closing.setDismissActionVisible(true);
                closing.show(host);
                host.layout();
                assertEquals(height, closing.lookup(".bar").getLayoutBounds().getHeight(), platform.name());
                closing.hide();
            });
        }
    }

    // UIKit's close button grows with the text, its target with it once the xmark outgrows the minimum
    @FxTest
    public void iosDismissGrowsWithTheText() throws Exception {
        FxTester.runAndWait(() -> {
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 600);
            scene.getPreferences().setReducedMotion(true);
            var closing = new Snackbar("Saved");
            closing.setDismissActionVisible(true);
            closing.show(host);
            double[] glyphs = new double[2];
            double[] scales = {1, 53 / 17.};
            for (int i = 0; i < scales.length; i++) {
                scene.setUserAgentStylesheet(FontScaleSheet.of(MobileOs.IOS, scales[i]));
                host.applyCss();
                host.layout();
                var dismiss = (Region) closing.lookup(".dismiss");
                var icon = (Region) dismiss.lookup(".icon");
                glyphs[i] = icon.getWidth();
                assertTrue(dismiss.getWidth() >= icon.getWidth() && dismiss.getWidth() >= 44, "holds its xmark at " + scales[i]);
            }
            assertEquals(17, glyphs[0], 0.01, "at Large");
            assertEquals(52.67, glyphs[1], 0.5, "at AX5");
            closing.hide();
        });
    }

    // the one showing sent away and the one waiting dropped, Views' SnackbarManager
    @FxTest
    public void replacedIsDismissed() throws Exception {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
            var host = host(level, MobileTheme.AndroidMotion.VIEWS);
            var events = new ArrayList<String>();
            var first = snackbar("First", Duration.minutes(1));
            var second = snackbar("Second", Duration.minutes(1));
            var third = snackbar("Third", Duration.minutes(1));
            first.show(host, result -> events.add("first " + result));
            second.show(host, result -> events.add("second " + result));
            third.show(host, result -> events.add("third " + result));
            FxTester.finishTransitions();
            assertEquals(List.of(third), shown(host), level.name());
            assertEquals(List.of("first DISMISSED", "second DISMISSED"), events, level.name());
            third.hide();
            FxTester.finishTransitions();
            assertEquals(List.of("first DISMISSED", "second DISMISSED", "third DISMISSED"), events, level.name());
        }
    }

    // from a page that has left, as Compose's gone scope shows nothing. UIKit's view out of the window shows nothing
    // either.
    @FxTest
    public void nodeInNoSceneShowsNothing() throws Exception {
        FxTester.runAndWait(() -> {
            var page = new StackPane();
            var results = new ArrayList<Snackbar.Result>();
            var snackbar = new Snackbar("Saved");
            snackbar.show(page, results::add);
            assertNull(snackbar.getParent());
            assertEquals(List.of(Snackbar.Result.DISMISSED), results);
        });
    }

    // one waiting on a page that has left meanwhile goes without its turn, and the next one shows
    @FxTest
    public void waitingFromANodeThatLeftIsDismissed() throws Exception {
        var host = host(MobileTheme.Animations.OFF, MobileTheme.AndroidMotion.STANDARD);
        FxTester.runAndWait(() -> {
            var page = new StackPane();
            host.setContent(page);
            var events = new ArrayList<String>();
            var first = snackbar("First", Duration.minutes(1));
            var second = snackbar("Second", Duration.minutes(1));
            var third = snackbar("Third", Duration.minutes(1));
            first.show(host, result -> events.add("first " + result));
            second.show(page, result -> events.add("second " + result));
            third.show(host, result -> events.add("third " + result));
            host.setContent(null);
            first.hide();
            assertEquals(List.of(third), shown(host));
            second.hide();
            assertEquals(List.of("second DISMISSED", "first DISMISSED"), events);
            third.hide();
        });
    }

    private static MobileRoot host(MobileTheme.Animations level, MobileTheme.AndroidMotion scheme) throws Exception {
        var host = new MobileRoot();
        var scene = FxTester.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 600);
        MotionScenes.setAnimations(scene, level);
        MotionScenes.setAndroidMotion(scene, scheme);
        return host;
    }

    // on the root's snackbar layer
    private static Snackbar snackbar(String message, Duration duration) {
        var snackbar = new Snackbar(message);
        snackbar.setDuration(duration);
        return snackbar;
    }

    private static List<Node> shown(MobileRoot root) {
        return List.copyOf(root.getLayer(MobileRoot.Layer.SNACKBAR).getChildrenUnmodifiable());
    }

    private static void release(Snackbar snackbar) {
        var bar = snackbar.lookup(".bar");
        var at = bar.localToScene(bar.getLayoutBounds().getCenterX(), bar.getLayoutBounds().getCenterY());
        Touch.release(bar.getScene(), at.getX(), at.getY());
    }

}
