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
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A snackbar is at the bottom on Android and at the top on iOS, unless -mobile-snackbar-side says otherwise. It stays clear of
 * the safe area and the tab bar of a shell, and at the top on Android it is below the top app bar. A host shows one at
 * a time while the others wait for their turn. With the Views scheme only the newest one waits, and the one that is
 * showing leaves early. A snackbar closes after its duration unless a finger holds it.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SnackbarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void edgeByPlatformOnePerHost() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                // the first one closes without an animation
                scene.getPreferences().setReducedMotion(true);
                var first = new Snackbar("First");
                first.show(host);
                var second = new Snackbar("Second").setAction("Undo", () -> {
                });
                second.show(host);
                // the second one waits for this
                first.hide();
                host.layout();
                assertEquals(List.of(second), shown(host), platform.name());
                assertEquals(platform.isIos() ? Pos.TOP_CENTER : Pos.BOTTOM_CENTER, second.getAlignment());
                var bar = (Region) second.lookup(".bar");
                assertEquals(platform.isIos() ? 8 : 16, bar.getLayoutX(), platform.name());
                assertNotNull(second.lookup(".action"));
                // its timeout would hide it during a later test
                second.hide();
            });
        }
    }

    @FxTest
    public void showsAPlainMessage() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    // At most as wide as the snackbar in Compose or the banner on an iPad, and centered in a wide window. In a narrow
    // window it is as wide as the window without its margins.
    @FxTest
    public void atMostThePlatformsWidthCentered() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double maxWidth = platform.isIos() ? 557 : 600;
            double margins = platform.isIos() ? 16 : 32;
            for (int width : new int[]{1024, 390}) {
                FxTestToolkit.runAndWait(() -> {
                    var host = new MobileRoot();
                    var scene = new Scene(host, width, 768);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    scene.getPreferences().setReducedMotion(true);
                    var snackbar = Snackbar.show(host, "Saved");
                    host.layout();
                    var bar = Nodes.getSceneBounds(snackbar.getBar());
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
            FxTestToolkit.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var snackbar = new Snackbar("Log saved: 2026-10-18_01-50-44.175.hebilog, 3 modules, 773.5 kB").setAction("View", () -> {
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
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
                // a second tab, so the tab bar is visible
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
                if (platform.isIos()) {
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

    // -mobile-snackbar-side can put it at either edge on both platforms. At the top on Android it is below the top app bar of
    // the page, and at the bottom it is above the tab bar, with the padding of the stylesheet in between.
    @FxTest
    public void eitherSideOnBothPlatforms() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String side : new String[]{"top", "bottom"}) {
                FxTestToolkit.runAndWait(() -> {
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
                    snackbar.setStyle("-mobile-snackbar-side: " + side);
                    snackbar.show(shell);
                    root.layout();
                    var bar = Nodes.getSceneBounds(snackbar.getBar());
                    String at = platform + " " + side;
                    double gap = platform.isIos() ? 8 : 16;
                    if (side.equals("top")) {
                        assertEquals(Pos.TOP_CENTER, snackbar.getAlignment(), at);
                        double above = platform.isIos() ? 59 : Nodes.getSceneBounds(shell.getCurrentPage().getTopAppBar()).getMaxY() + gap;
                        assertEquals(above, bar.getMinY(), at);
                    } else {
                        assertEquals(Pos.BOTTOM_CENTER, snackbar.getAlignment(), at);
                        assertEquals(Nodes.getSceneBounds(shell.lookup(".tab-bar")).getMinY() - gap, bar.getMaxY(), at);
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
            FxTestToolkit.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                var snackbar = new Snackbar("Saved");
                snackbar.setStyle("-mobile-snackbar-side: " + side);
                snackbar.show(host);
                var bar = snackbar.getBar();
                double from = bar.getTranslateY();
                assertTrue(side.equals("top") ? from < 0 : from > 0, side + " from " + from);
                FxTestToolkit.waitForIdle();
                assertEquals(0, bar.getTranslateY(), side);
                snackbar.hide();
                FxTestToolkit.advance(Duration.millis(100));
                double to = bar.getTranslateY();
                assertTrue(side.equals("top") ? to < 0 : to > 0, side + " toward " + to);
                FxTestToolkit.waitForIdle();
                assertEquals(List.of(), shown(host), side);
            });
        }
    }

    // without a shell the gap at the top is 16 px on Android, the same as at the bottom, and 8 px for the banner on iOS
    @FxTest
    public void topWithoutAShellKeepsItsGap() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var snackbar = new Snackbar("Saved");
                snackbar.setStyle("-mobile-snackbar-side: top");
                snackbar.show(host);
                host.layout();
                assertEquals(platform.isIos() ? 8 : 16, Nodes.getSceneBounds(snackbar.getBar()).getMinY(), platform.name());
                snackbar.hide();
            });
        }
    }

    // without a shell, clear of the status bar at the top and the home indicator at the bottom
    @FxTest
    public void withoutAShellClearOfTheSystemsSafeArea() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (String side : new String[]{"top", "bottom"}) {
                FxTestToolkit.runAndWait(() -> {
                    try (var system = FakeHost.install()) {
                        system.setSafeArea(new Insets(47, 0, 34, 0));
                        var host = new MobileRoot();
                        var scene = new Scene(host, 393, 600);
                        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                        scene.getPreferences().setReducedMotion(true);
                        var snackbar = new Snackbar("Saved");
                        snackbar.setStyle("-mobile-snackbar-side: " + side);
                        snackbar.show(host);
                        host.layout();
                        var bar = Nodes.getSceneBounds(snackbar.getBar());
                        String at = platform + " " + side;
                        // The gap of the stylesheet is added to the inset, as in a shell. At the top on iOS only the
                        // larger of the two applies.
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
        FxTestToolkit.runAndWait(() -> {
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
                root.setKeyboardOverlap(overlap, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                double end = overlap > 0 ? 700 - overlap : shell.lookup(".tab-bar").getLayoutY();
                assertEquals(end - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), "overlap " + overlap);
            }
            snackbar.hide();
        });
    }

    // If a page pans for its field, the shell gets no layout, but the snackbar still has to move with the keyboard.
    // There is no safe area here, since runLayoutPulse restyles the whole root and the safe area of the bars would then
    // lay out the shell in every pulse.
    @FxTest
    public void aboveTheKeyboardOfAPageThatPans() throws Exception {
        for (boolean showFirst : new boolean[]{false, true}) {
            FxTestToolkit.runAndWait(() -> {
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
                FxTestToolkit.runLayoutPulse(scene);
                var snackbar = new Snackbar("Sent");
                if (showFirst) {
                    snackbar.show(shell);
                    FxTestToolkit.runLayoutPulse(scene);
                }
                root.setKeyboardOverlap(300, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                if (!showFirst) {
                    snackbar.show(shell);
                    FxTestToolkit.runLayoutPulse(scene);
                }
                var bar = (Region) snackbar.lookup(".bar");
                String order = showFirst ? "shown first" : "shown with the keyboard";
                assertEquals(700 - 300 - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), order);
                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                double tabBar = shell.lookup(".tab-bar").getLayoutY();
                assertEquals(tabBar - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), order + ", keyboard down");
                snackbar.hide();
            });
        }
    }

    // like SnackbarManager in Android Views, with the Views scheme
    @FxTest
    public void newestWaitsUntilTheOneShowingHasGone() throws Exception {
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 600);
        FxTestToolkit.runAndWait(() -> MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.VIEWS));
        var first = FxTestToolkit.runAndWait(() -> snackbar("First", Duration.minutes(1)));
        var second = FxTestToolkit.runAndWait(() -> snackbar("Second", Duration.minutes(1)));
        var third = FxTestToolkit.runAndWait(() -> snackbar("Third", Duration.minutes(1)));
        FxTestToolkit.runAndWait(() -> {
            first.show(host);
            second.show(host);
            assertEquals(List.of(first), shown(host), "the first one on its way out");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> shown(host).equals(List.of(second))));
        FxTestToolkit.runAndWait(() -> {
            // The newest one replaces the one that waits. One that is closed while it waits never shows.
            third.show(host);
            first.show(host);
            first.hide();
            assertEquals(List.of(second), shown(host));
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> shown(host).isEmpty()));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertTrue(shown(host).isEmpty(), "none waiting: " + shown(host)));
    }

    // Compose's SnackbarHostState with its motion schemes, and the banner on iOS
    @FxTest
    public void eachWaitsItsTurnBehindTheOneShowing() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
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

                // one that is closed while it waits never shows, and the others keep their order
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
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxTestToolkit.runAndWait(() -> snackbar("Saved", Duration.millis(200)));
        FxTestToolkit.runAndWait(() -> {
            snackbar.show(host);
            host.layout();
            FakeTouch.press(snackbar.lookup(".bar"));
        });
        FxTestToolkit.waitFor(Duration.millis(600));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(shown(host).contains(snackbar), "held");
            release(snackbar);
            assertTrue(shown(host).contains(snackbar), "the duration starts over");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    @FxTest
    public void goesAwayByItself() throws Exception {
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxTestToolkit.runAndWait(() -> snackbar("Saved", Duration.millis(100)));
        FxTestToolkit.runAndWait(() -> snackbar.show(host));
        assertTrue(FxTestToolkit.runAndWait(() -> shown(host).contains(snackbar)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    // The timeout used to be a PauseTransition, which pulsed 120 times a second on the iPhone for the 4 s that the bar
    // stood still.
    @FxTest
    public void requestsNoPulsesWhileItShows() throws Exception {
        var host = FxTestToolkit.runAndWait(() -> new MobileRoot());
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 600);
        FxTestToolkit.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        Pulses.waitUntilNoPulses(scene);
        var snackbar = FxTestToolkit.runAndWait(() -> snackbar("Saved", Duration.seconds(1)));
        FxTestToolkit.runAndWait(() -> snackbar.show(host));
        FxTestToolkit.waitForEvents();
        int pulses = Pulses.countPulses(scene, Duration.millis(300));
        assertTrue(FxTestToolkit.runAndWait(() -> shown(host).contains(snackbar)), "still there");
        assertTrue(pulses <= 1, pulses + " pulses while it shows");
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    // Similar to SnackbarResult in Compose. For example, an app with an undo can delete for good once the snackbar is
    // gone without one. The order is the same with motion off, where the snackbar leaves immediately.
    @FxTest
    public void reportsTheActionOnceAfterItRan() throws Exception {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
            var host = host(level, MobileTheme.AndroidMotion.STANDARD);
            var events = new ArrayList<String>();
            var snackbar = new Snackbar("Deleted").setAction("Undo", () -> events.add("undo"));
            snackbar.show(host, result -> events.add(result.name()));
            FxTestToolkit.waitForIdle();
            var action = snackbar.lookup(".action");
            action.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of("undo", "ACTION_PERFORMED"), events, level.name());
            // a tap while it leaves and a hide() after it is gone do nothing
            action.executeAccessibleAction(AccessibleAction.FIRE);
            FxTestToolkit.waitForIdle();
            snackbar.hide();
            assertEquals(List.of("undo", "ACTION_PERFORMED"), events, level.name());
            assertTrue(shown(host).isEmpty(), level.name());
        }
    }

    // the text and the handler of the action as properties, as FXML sets them
    @FxTest
    public void actionFollowsItsProperties() throws Exception {
        var host = host(MobileTheme.Animations.OFF, MobileTheme.AndroidMotion.STANDARD);
        var sources = new ArrayList<Object>();
        var snackbar = new Snackbar("Deleted");
        assertNull(snackbar.lookup(".action"), "none by default");
        snackbar.setActionText("Undo");
        snackbar.setOnAction(event -> sources.add(event.getSource()));
        snackbar.show(host);
        FxTestToolkit.waitForIdle();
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
            var timedOut = snackbar("Saved", Duration.millis(100)).setAction("View", () -> fail("not tapped"));
            timedOut.show(host, results::add);
            FxTestToolkit.waitFor(() -> !shown(host).contains(timedOut));
            assertEquals(List.of(Snackbar.Result.DISMISSED), results, level.name());

            var hidden = snackbar("Saved", Duration.minutes(1));
            hidden.show(host, results::add);
            hidden.hide();
            hidden.hide();
            FxTestToolkit.waitForIdle();
            assertEquals(List.of(Snackbar.Result.DISMISSED, Snackbar.Result.DISMISSED), results, level.name());
        }
    }

    // The close button of Snackbar(withDismissAction = true) in Compose. It is at the end, even if an action is added
    // later, and a tap reports DISMISSED without running the action.
    @FxTest
    public void dismissActionReportsDismissed() throws Exception {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.OFF, MobileTheme.Animations.FULL}) {
            var host = host(level, MobileTheme.AndroidMotion.STANDARD);
            var events = new ArrayList<String>();
            var snackbar = snackbar("Deleted", Duration.INDEFINITE);
            snackbar.setDismissActionVisible(true);
            snackbar.setAction("Undo", () -> events.add("undo"));
            snackbar.show(host, result -> events.add(result.name()));
            FxTestToolkit.waitForIdle();
            var dismiss = snackbar.lookup(".dismiss");
            assertSame(dismiss, ((Region) snackbar.lookup(".bar")).getChildrenUnmodifiable().getLast(), level.name());
            dismiss.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of("DISMISSED"), events, level.name());
            FxTestToolkit.waitForIdle();
            assertTrue(shown(host).isEmpty(), level.name());
        }
    }

    // the close button does not change the height of a banner or bar with one line
    @FxTest
    public void dismissActionKeepsTheHeight() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var plain = new Snackbar("Saved").setAction("View", () -> {
                });
                plain.show(host);
                host.layout();
                double height = plain.lookup(".bar").getLayoutBounds().getHeight();
                plain.hide();
                var closing = new Snackbar("Saved").setAction("View", () -> {
                });
                closing.setDismissActionVisible(true);
                closing.show(host);
                host.layout();
                assertEquals(height, closing.lookup(".bar").getLayoutBounds().getHeight(), platform.name());
                closing.hide();
            });
        }
    }

    // As in UIKit, the close button grows with the text. Its touch target grows as well once the xmark is larger than
    // the minimum.
    @FxTest
    public void iosDismissGrowsWithTheText() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var host = new MobileRoot();
            var scene = new Scene(host, 393, 600);
            scene.getPreferences().setReducedMotion(true);
            var closing = new Snackbar("Saved");
            closing.setDismissActionVisible(true);
            closing.show(host);
            double[] glyphs = new double[2];
            double[] scales = {1, 53 / 17.};
            for (int i = 0; i < scales.length; i++) {
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, scales[i]));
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

    // like SnackbarManager in Android Views, the one that is showing leaves and the one that waits is dropped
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
            FxTestToolkit.waitForIdle();
            assertEquals(List.of(third), shown(host), level.name());
            assertEquals(List.of("first DISMISSED", "second DISMISSED"), events, level.name());
            third.hide();
            FxTestToolkit.waitForIdle();
            assertEquals(List.of("first DISMISSED", "second DISMISSED", "third DISMISSED"), events, level.name());
        }
    }

    // Shown from a page that has already left. Compose shows nothing if the scope is gone, and UIKit shows nothing for a
    // view outside of the window.
    @FxTest
    public void nodeInNoSceneShowsNothing() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var page = new StackPane();
            var results = new ArrayList<Snackbar.Result>();
            var snackbar = new Snackbar("Saved");
            snackbar.show(page, results::add);
            assertNull(snackbar.getParent());
            assertEquals(List.of(Snackbar.Result.DISMISSED), results);
        });
    }

    // one that waits is skipped if its page has left in the meantime, and the next one shows
    @FxTest
    public void waitingFromANodeThatLeftIsDismissed() throws Exception {
        var host = host(MobileTheme.Animations.OFF, MobileTheme.AndroidMotion.STANDARD);
        FxTestToolkit.runAndWait(() -> {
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
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(host);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 600);
        MotionScenes.setAnimations(scene, level);
        MotionScenes.setAndroidMotion(scene, scheme);
        return host;
    }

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
        FakeTouch.release(bar.getScene(), at.getX(), at.getY());
    }

}
