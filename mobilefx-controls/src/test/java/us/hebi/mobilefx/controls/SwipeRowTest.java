package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.NodeOrientation;
import javafx.scene.Node;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SwipeRow: the animation depends on the theme and not on the system. The Android theme has a 200 ms curve, and the iOS
 * theme uses the spring of the sheet, which takes about twice as long. This also works after the theme of a visible
 * scene changes. A flick opens the row based on the speed of the touch samples. The tests control the clock of the row.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SwipeRowTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void animationFollowsTheTheme() throws Exception {
        var row = FxTestToolkit.runAndWait(() -> {
            var created = new ListItem();
            created.setTitle("Row");
            return created;
        });
        var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row).addAction(Icons.CLOSE, "Delete", () -> {
        }, ActionStyle.DESTRUCTIVE));
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new VBox(swipe), 393, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 393, 600);
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform)));
            FxTestToolkit.waitForEvents();
            double width = FxTestToolkit.runAndWait(() -> ((Region) swipe.lookup(".swipe-actions")).getWidth());
            assertTrue(width > 40, platform + " actions " + width + " px wide");
            if (platform.isAndroid()) {
                // Material's row goes out with the flick and comes back after the action
                FxTestToolkit.runAndWait(() -> {
                    flick(row);
                    assertFalse(swipe.isOpen(), platform.name());
                    FxTestToolkit.advance(Duration.millis(OUT_MILLIS + SAMPLE_MILLIS));
                    assertEquals(0, row.getTranslateX(), 0, "back by Material's timelines after " + (OUT_MILLIS + SAMPLE_MILLIS) + " ms");
                });
                continue;
            }

            // a flick to the left opens it
            FxTestToolkit.runAndWait(() -> {
                flick(row);
                assertTrue(swipe.isOpen(), platform + " open after the flick");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> row.getTranslateX() == -width));

            double left = closeAndSample(swipe, row);
            assertTrue(left < -1, "the spring is still " + left + " px out after " + SAMPLE_MILLIS + " ms");
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> row.getTranslateX() == 0));
        }
    }

    // a cell that takes another item closes its row at once
    @FxTest
    public void resetWithoutMotion() throws Exception {
        var row = FxTestToolkit.runAndWait(() -> new ListItem());
        var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row).addAction(Icons.CLOSE, "Delete", () -> {
        }, ActionStyle.DESTRUCTIVE));
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new VBox(swipe), 393, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 393, 600);
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform)));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                flick(row);
                assertEquals(platform.isIos(), swipe.isOpen(), platform + " open, or Material's on its way out");
                FxTestToolkit.advance(Duration.millis(16));
                assertNotEquals(0, row.getTranslateX(), platform + " on the way");
                swipe.closeAtOnce();
                assertFalse(swipe.isOpen(), platform.name());
                assertEquals(0, row.getTranslateX(), platform + " closed at once");
                FxTestToolkit.advance(Duration.millis(SAMPLE_MILLIS));
                assertEquals(0, row.getTranslateX(), platform + " and stays");
            });
        }
    }

    // A dismissed row slides out while its height closes on iOS, and fades before its height closes on Android. Then it
    // is removed.
    @FxTest
    public void dismissClosesTheRowBeforeItGoes() throws Exception {
        var row = FxTestToolkit.runAndWait(() -> {
            var created = new ListItem();
            created.setTitle("Row");
            return created;
        });
        var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row).addAction(Icons.CLOSE, "Delete", () -> {
        }, ActionStyle.DESTRUCTIVE));
        var list = FxTestToolkit.runAndWait(() -> new VBox());
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(list, 393, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 393, 600);
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                list.getChildren().add(swipe);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                double height = swipe.getHeight();
                assertTrue(height > 40, platform + " row " + height + " px high");
                var removed = new AtomicInteger();
                swipe.dismiss(() -> {
                    list.getChildren().remove(swipe);
                    removed.incrementAndGet();
                });
                FxTestToolkit.advance(Duration.millis(DISMISS_MID_MILLIS));
                assertEquals(0, removed.get(), platform + " still there");
                assertTrue(swipe.getHeight() > 0 && swipe.getHeight() < height, platform + " closing at " + swipe.getHeight() + " px");
                if (platform.isIos()) {
                    assertTrue(row.getTranslateX() < 0, platform + " sliding out at " + row.getTranslateX() + " px");
                } else {
                    assertTrue(swipe.getOpacity() < 1, platform + " faded to " + swipe.getOpacity());
                }
                FxTestToolkit.advance(Duration.millis(DISMISS_END_MILLIS));
                assertEquals(1, removed.get(), platform + " removed once");
                assertNull(swipe.getParent(), platform.name());
                assertEquals(1, swipe.getOpacity(), platform + " whole again");
                assertEquals(0, row.getTranslateX(), platform + " closed");
                assertTrue(FxTestToolkit.isIdle(scene), platform + " at rest");
            });
        }
    }

    // An inserted row opens its height with an animation. On iOS it fades in at the same time, and on Android
    // afterwards. Without motion it shows immediately.
    @FxTest
    public void insertOpensTheRowBeforeItShows() throws Exception {
        var row = FxTestToolkit.runAndWait(() -> {
            var created = new ListItem();
            created.setTitle("Row");
            return created;
        });
        var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row).addAction(Icons.CLOSE, "Delete", () -> {
        }, ActionStyle.DESTRUCTIVE));
        var list = FxTestToolkit.runAndWait(() -> new VBox(swipe));
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(list, 393, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 393, 600);
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform)));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                double height = swipe.getHeight();
                assertTrue(height > 40, platform + " row " + height + " px high");
                list.getChildren().remove(swipe);
                swipe.insert(() -> list.getChildren().add(swipe));
                FxTestToolkit.advance(Duration.millis(INSERT_MID_MILLIS));
                assertTrue(swipe.getHeight() > 0 && swipe.getHeight() < height, platform + " opening at " + swipe.getHeight() + " px");
                if (platform.isIos()) {
                    assertTrue(swipe.getOpacity() > 0 && swipe.getOpacity() < 1, platform + " fading in at " + swipe.getOpacity());
                } else {
                    assertEquals(0, swipe.getOpacity(), platform + " not before its height opened");
                }
                FxTestToolkit.advance(Duration.millis(INSERT_END_MILLIS));
                assertEquals(height, swipe.getHeight(), platform + " open");
                assertEquals(1, swipe.getOpacity(), platform + " shown");
                assertFalse(swipe.isMouseTransparent(), platform + " takes touches again");
                assertTrue(FxTestToolkit.isIdle(scene), platform + " at rest");

                scene.getPreferences().setReducedMotion(true);
                list.getChildren().remove(swipe);
                swipe.insert(() -> list.getChildren().add(swipe));
                FxTestToolkit.advance(Duration.millis(16));
                assertEquals(height, swipe.getHeight(), platform + " open at once with reduced motion");
                assertEquals(1, swipe.getOpacity(), platform + " shown at once");
                scene.getPreferences().setReducedMotion(false);
            });
        }
    }

    // a row with a min height above its pref, e.g. one with an overline, keeps the height it ends at while it opens
    @FxTest
    public void insertKeepsTheRowsHeight() throws Exception {
        var row = FxTestToolkit.runAndWait(() -> {
            var created = new ListItem();
            created.setOverline("Overline");
            created.setTitle("Row");
            created.setSubtitle("Subtitle");
            return created;
        });
        var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row).addAction(Icons.CLOSE, "Delete", () -> {
        }, ActionStyle.DESTRUCTIVE));
        var list = FxTestToolkit.runAndWait(() -> new VBox(swipe));
        FxTestToolkit.showScene(() -> {
            var created = new Scene(list, 393, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 393, 600);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(row.minHeight(row.getWidth()) > row.prefHeight(row.getWidth()), "min " + row.minHeight(row.getWidth()) + " above pref " + row.prefHeight(row.getWidth()));
            double height = row.getHeight();
            list.getChildren().remove(swipe);
            swipe.insert(() -> list.getChildren().add(swipe));
            FxTestToolkit.advance(Duration.millis(INSERT_END_MILLIS - 100));
            assertTrue(swipe.getHeight() < height, "opening at " + swipe.getHeight() + " px");
            assertEquals(height, row.getHeight(), "row before the end");
            assertEquals(0, row.getLayoutY(), "row at the top before the end");
            FxTestToolkit.advance(Duration.millis(INSERT_END_MILLIS));
            assertEquals(height, swipe.getHeight(), "open");
            assertEquals(height, row.getHeight(), "row after the end");
            assertEquals(0, row.getLayoutY(), "row at the top after the end");
        });
    }

    // UIKit closes the open row from the touch down anywhere else and that touch does nothing more
    @FxTest
    public void touchElsewhereCloses() throws Exception {
        for (MobileOs platform : UIKIT) {
            var taps = new AtomicInteger();
            var actions = new AtomicInteger();
            var first = FxTestToolkit.runAndWait(() -> new ListItem());
            var second = FxTestToolkit.runAndWait(() -> new ListItem());
            var other = FxTestToolkit.runAndWait(() -> new ListItem());
            var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(first).addAction(Icons.CLOSE, "Delete", actions::incrementAndGet, ActionStyle.DESTRUCTIVE));
            var next = FxTestToolkit.runAndWait(() -> new SwipeRow(second).addAction(Icons.CLOSE, "Delete", () -> {
            }, ActionStyle.DESTRUCTIVE));
            var shown = FxTestToolkit.showScene(() -> {
                other.useGestures().onTap(taps::incrementAndGet);
                var scene = new Scene(new VBox(swipe, next, other), 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // set after the scene is shown, because an installed MobileTheme sets the preferences when it shows
            FxTestToolkit.runAndWait(() -> shown.getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                // a tap on another row
                flick(first);
                assertTrue(swipe.isOpen(), platform + " open");
                fire(other, MouseEvent.MOUSE_PRESSED, 200);
                assertFalse(swipe.isOpen(), platform + " closed from the touch down");
                assertEquals(0, first.getTranslateX(), platform.name());
                fire(other, MouseEvent.MOUSE_RELEASED, 200);
                assertEquals(0, taps.get(), platform + " taps of that touch");
                fire(other, MouseEvent.MOUSE_PRESSED, 200);
                fire(other, MouseEvent.MOUSE_RELEASED, 200);
                assertEquals(1, taps.get(), platform + " the next touch is its own");

                // a swipe on another row
                flick(first);
                flick(second);
                assertFalse(swipe.isOpen(), platform + " closed by the swipe");
                assertFalse(next.isOpen(), platform + " the swipe opened the other row");
                flick(second);
                assertTrue(next.isOpen(), platform + " the next swipe is its own");

                // its actions do not count as a touch elsewhere
                next.reset();
                flick(first);
                assertTrue(swipe.isOpen(), platform.name());
                var delete = (Region) swipe.lookup(".swipe-action");
                fire(delete, MouseEvent.MOUSE_PRESSED, delete.localToScene(delete.getWidth() / 2, 0).getX());
                fire(delete, MouseEvent.MOUSE_RELEASED, delete.localToScene(delete.getWidth() / 2, 0).getX());
                assertEquals(1, actions.get(), platform + " action");
                assertFalse(swipe.isOpen(), platform.name());
            });
        }
    }

    // A full swipe in UIKit: the row follows the finger. Past 0.53 of the width the edge action replaces the
    // other actions, and it runs at the release.
    @FxTest
    public void fullSwipeRunsTheEdgeActionOnIos() throws Exception {
        for (MobileOs platform : UIKIT) {
            var deletes = new AtomicInteger();
            var others = new AtomicInteger();
            var haptics = new ArrayList<MobileTheme.Haptic>();
            var row = FxTestToolkit.runAndWait(() -> new ListItem());
            var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row)
                    .addAction(Icons.CLOSE, "Delete", deletes::incrementAndGet, ActionStyle.DESTRUCTIVE)
                    .addAction(Icons.REFRESH, "Again", others::incrementAndGet));
            var shown = FxTestToolkit.showScene(() -> {
                var scene = new Scene(new VBox(swipe), 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // set after the scene is shown, because an installed MobileTheme sets the preferences when it shows
            FxTestToolkit.runAndWait(() -> shown.getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(haptics::add));
            FxTestToolkit.runAndWait(() -> {
                var actions = (Region) swipe.lookup(".swipe-actions");
                var delete = (Region) swipe.lookup(".swipe-action.destructive");
                var again = action(swipe, "Again");
                double width = actions.getWidth();
                assertEquals(actions.getWidth(), delete.getBoundsInParent().getMaxX(), 0.5, platform + " the first action at the edge");

                // short of the threshold, 0.53 x 393 = 208 px
                drag(row, 380, 180);
                swipe.layout();
                assertEquals(-200, row.getTranslateX(), platform + " with the finger");
                assertEquals(200, actions.getWidth(), 0.5, platform + " the actions fill what the row uncovers");
                assertEquals(200 - again.getWidth(), delete.getWidth(), 0.5, platform + " the edge action stretches");
                assertEquals(width / 2, again.getWidth(), 0.5, platform + " the other one keeps its width");
                assertTrue(again.isVisible(), platform.name());
                fire(row, MouseEvent.MOUSE_RELEASED, 180);
                assertTrue(swipe.isOpen(), platform + " open");
                assertEquals(-width, row.getTranslateX(), platform.name());
                assertEquals(0, deletes.get(), platform.name());
                swipe.reset();

                // past it
                drag(row, 380, 160);
                swipe.layout();
                assertFalse(again.isVisible(), platform + " the edge action alone");
                assertEquals(220, delete.getWidth(), 0.5, platform + " over all that the row uncovers");
                // back and out again
                fire(row, MouseEvent.MOUSE_DRAGGED, 200);
                assertTrue(again.isVisible(), platform.name());
                fire(row, MouseEvent.MOUSE_DRAGGED, 160);
                fire(row, MouseEvent.MOUSE_RELEASED, 160);
                assertEquals(1, deletes.get(), platform + " runs the first action");
                assertEquals(0, others.get(), platform.name());
                assertFalse(swipe.isOpen(), platform.name());
                assertTrue(again.isVisible() && again.isManaged(), platform.name());
                swipe.layout();
                assertEquals(0, row.getTranslateX(), platform.name());
                swipe.reset();

                // a scroll that takes the finger leaves the row as it was
                drag(row, 380, 160);
                row.fireEvent(new Event(Gestures.CANCELED));
                assertEquals(1, deletes.get(), platform.name());
                assertFalse(swipe.isOpen(), platform.name());
                assertTrue(again.isVisible(), platform.name());
                fire(row, MouseEvent.MOUSE_RELEASED, 160);
                assertEquals(1, deletes.get(), platform.name());
                // UIKit's thud at each crossing into the full swipe
                assertEquals(List.of(MobileTheme.Haptic.THRESHOLD, MobileTheme.Haptic.THRESHOLD, MobileTheme.Haptic.THRESHOLD),
                        haptics, platform.name());
                SystemServices.setOnPlayHaptic(null);
            });
        }
    }

    // Leading actions show with a drag from the start edge toward the trailing edge, which is to the left for
    // RIGHT_TO_LEFT. On iOS a full swipe runs the first leading action. Only one side can be open at a time.
    @FxTest
    public void leadingActionsFromTheStartEdge() throws Exception {
        for (MobileOs platform : UIKIT) {
            for (NodeOrientation orientation : new NodeOrientation[]{NodeOrientation.LEFT_TO_RIGHT, NodeOrientation.RIGHT_TO_LEFT}) {
                String where = platform + " " + orientation;
                // the scene px of a drag toward the trailing edge
                double dir = orientation == NodeOrientation.RIGHT_TO_LEFT ? -1 : 1;
                var dones = new AtomicInteger();
                var pins = new AtomicInteger();
                var deletes = new AtomicInteger();
                var only = FxTestToolkit.runAndWait(() -> new ListItem());
                var both = FxTestToolkit.runAndWait(() -> new ListItem());
                var leading = FxTestToolkit.runAndWait(() -> new SwipeRow(only)
                        .addLeadingAction(Icons.CHECK, "Done", dones::incrementAndGet)
                        .addLeadingAction(Icons.ADD, "Pin", pins::incrementAndGet));
                var sides = FxTestToolkit.runAndWait(() -> new SwipeRow(both)
                        .addLeadingAction(Icons.CHECK, "Done", () -> {
                        })
                        .addAction(Icons.CLOSE, "Delete", deletes::incrementAndGet, ActionStyle.DESTRUCTIVE));
                var shown = FxTestToolkit.showScene(() -> {
                    var scene = new Scene(new VBox(leading, sides), 393, 600);
                    scene.getRoot().setNodeOrientation(orientation);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    return scene;
                }, 393, 600);
                // set after the scene is shown, because an installed MobileTheme sets the preferences when it shows
                FxTestToolkit.runAndWait(() -> shown.getPreferences().setReducedMotion(true));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var actions = (Region) leading.lookup(".swipe-actions.leading");
                    var done = action(leading, "Done");
                    var pin = action(leading, "Pin");
                    double width = actions.prefWidth(-1);
                    double start = 200;

                    // toward the leading edge there is nothing
                    swipe(only, start, start - dir * 100, true);
                    assertEquals(0, only.getTranslateX(), where);
                    fire(only, MouseEvent.MOUSE_RELEASED, start - dir * 100);
                    assertEquals(0, only.getTranslateX(), where);
                    assertFalse(leading.isOpen(), where);

                    // past half of the actions it opens, the row moved toward the trailing edge in the scene
                    swipe(only, start, start + dir * (width / 2 + 20), true);
                    assertEquals(dir * (width / 2 + 20), sceneMinX(only) - sceneMinX(leading), 0.5, where + " with the finger");
                    fire(only, MouseEvent.MOUSE_RELEASED, start + dir * (width / 2 + 20));
                    assertTrue(leading.isOpen(), where + " open");
                    leading.layout();
                    assertEquals(dir * width, sceneMinX(only) - sceneMinX(leading), 0.5, where + " moved aside");
                    assertTrue(actions.isVisible(), where);
                    double edge = orientation == NodeOrientation.RIGHT_TO_LEFT
                            ? sceneMaxX(leading) - sceneMaxX(done) : sceneMinX(done) - sceneMinX(leading);
                    assertEquals(0, edge, 0.5, where + " the first action at the leading edge");
                    leading.reset();
                    assertEquals(0, only.getTranslateX(), where);

                    // a full swipe, 0.53 x 393 = 208 px
                    swipe(only, start - dir * 60, start + dir * 180, true);
                    leading.layout();
                    assertFalse(pin.isVisible(), where + " the edge action alone");
                    fire(only, MouseEvent.MOUSE_RELEASED, start + dir * 180);
                    assertEquals(1, dones.get(), where + " runs the first action");
                    assertEquals(0, pins.get(), where);
                    assertFalse(leading.isOpen(), where);
                    assertTrue(pin.isVisible() && pin.isManaged(), where);
                    leading.reset();

                    // a finger that turns back across the start opens the other side alone
                    var trailing = (Region) sides.lookupAll(".swipe-actions").stream()
                            .filter(node -> !node.getStyleClass().contains("leading")).findFirst().orElseThrow();
                    var leadingOfBoth = (Region) sides.lookup(".swipe-actions.leading");
                    swipe(both, start, start + dir * 60, true);
                    assertTrue(both.getTranslateX() > 0, where);
                    assertTrue(leadingOfBoth.isVisible() && !trailing.isVisible(), where);
                    swipe(both, start + dir * 60, start - dir * 80, false);
                    fire(both, MouseEvent.MOUSE_RELEASED, start - dir * 80);
                    assertTrue(sides.isOpen(), where);
                    assertTrue(both.getTranslateX() < 0, where + " trailing");
                    assertTrue(trailing.isVisible() && !leadingOfBoth.isVisible(), where);
                    sides.reset();
                    assertEquals(0, deletes.get(), where);
                });
            }
        }
    }

    // The actions can change at any time, for example if Remove is only offered once a module went offline. A change
    // closes an open row and ends a running swipe. The next swipe shows the new actions.
    @FxTest
    public void actionsFollowTheLists() throws Exception {
        for (MobileOs platform : UIKIT) {
            var removes = new AtomicInteger();
            var row = FxTestToolkit.runAndWait(() -> new ListItem());
            var swipe = FxTestToolkit.runAndWait(() -> new SwipeRow(row).addAction(Icons.REFRESH, "Again", () -> {
            }));
            var remove = new Action(Icons.CLOSE, "Remove", removes::incrementAndGet, ActionStyle.DESTRUCTIVE);
            var shown = FxTestToolkit.showScene(() -> {
                var scene = new Scene(new VBox(swipe), 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // set after the scene is shown, because an installed MobileTheme sets the preferences when it shows
            FxTestToolkit.runAndWait(() -> shown.getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                flick(row);
                assertTrue(swipe.isOpen(), platform.name());
                assertEquals(List.of("Again"), actionTexts(swipe), platform.name());

                // added while open
                swipe.getActions().add(0, remove);
                assertFalse(swipe.isOpen(), platform + " closed by the change");
                assertEquals(0, row.getTranslateX(), platform.name());
                flick(row);
                assertTrue(swipe.isOpen(), platform.name());
                swipe.layout();
                assertEquals(List.of("Again", "Remove"), actionTexts(swipe), platform + " the new one at the edge");
                var removeButton = action(swipe, "Remove");
                fire(removeButton, MouseEvent.MOUSE_PRESSED, removeButton.localToScene(removeButton.getWidth() / 2, 0).getX());
                fire(removeButton, MouseEvent.MOUSE_RELEASED, removeButton.localToScene(removeButton.getWidth() / 2, 0).getX());
                assertEquals(1, removes.get(), platform.name());
                assertFalse(swipe.isOpen(), platform.name());

                // removed during a swipe, which lets go of the row
                drag(row, 380, 300);
                assertTrue(row.getTranslateX() < 0, platform.name());
                swipe.getActions().remove(remove);
                assertEquals(0, row.getTranslateX(), platform + " back with the change");
                fire(row, MouseEvent.MOUSE_DRAGGED, 200);
                fire(row, MouseEvent.MOUSE_RELEASED, 200);
                assertFalse(swipe.isOpen(), platform + " the rest of that swipe does nothing");
                assertEquals(0, row.getTranslateX(), platform.name());
                flick(row);
                assertTrue(swipe.isOpen(), platform.name());
                assertEquals(List.of("Again"), actionTexts(swipe), platform.name());

                // none left, nothing to swipe to
                swipe.getActions().clear();
                assertFalse(swipe.isOpen(), platform.name());
                assertFalse(swipe.getPseudoClassStates().contains(PseudoClass.getPseudoClass("swipeable")), platform.name());
                flick(row);
                assertFalse(swipe.isOpen(), platform.name());
                assertEquals(0, row.getTranslateX(), platform.name());
            });
        }
    }

    // no native swipe action is disabled
    @FxTest
    public void disabledActionsAreRejected() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var swipe = new SwipeRow(new ListItem());
            assertThrows(IllegalArgumentException.class, () -> swipe.addAction(Icons.CLOSE, "Remove", () -> {
            }, ActionStyle.DISABLED));
            assertThrows(IllegalArgumentException.class, () -> swipe.getLeadingActions().add(new Action(Icons.CLOSE, "Remove", () -> {
            }, ActionStyle.DISABLED)));
            assertTrue(swipe.getActions().isEmpty());
            assertTrue(swipe.getLeadingActions().isEmpty());
        });
    }

    // If the finger lifts before half of the actions show, a flick of more than 600 px/s opens the row and a slower one
    // does not. In Material a flick from 125 px/s on is enough to slide the row out, even if it moved less than 56 px.
    @FxTest
    public void flickDecidesByTheSpeedOfTheRelease() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (double[] release : releases(platform)) {
                    var runs = new AtomicInteger();
                    var swipe = swipeRow(platform, runs);
                    flick(swipe, release[0], (int) release[1], 1, 0, 0);
                    assertEquals(release[2] == 1, swiped(swipe, runs), platform + " at " + release[0] + " px/s");
                }
                // a finger that stopped before it lifted has no speed left
                var runs = new AtomicInteger();
                var held = swipeRow(platform, runs);
                flick(held, releases(platform)[1][0], (int) releases(platform)[1][1], 1, 0, STILL_NANOS);
                assertFalse(swiped(held, runs), platform + " held still");
            }
        });
    }

    // JavaFX delivers several touch samples of the screen in one frame, so their handlers run back to back
    @FxTest
    public void queuedDragsFlickAsOneAFrame() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (double[] release : releases(platform)) {
                    for (long gapNanos : new long[]{0, 20_000}) {
                        var runs = new AtomicInteger();
                        var swipe = swipeRow(platform, runs);
                        flick(swipe, release[0], (int) release[1], 3, gapNanos, 0);
                        assertEquals(release[2] == 1, swiped(swipe, runs),
                                platform + " at " + release[0] + " px/s, three drags a frame, " + gapNanos + " ns apart");
                    }
                }
            }
        });
    }

    @FxTest
    public void flicksAtTheSpeedOfTheSystemsSamples() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                double[] slow = releases(platform)[0];
                double[] fast = releases(platform)[1];
                var touch = new TouchSamples[1];
                try {
                    SystemServices.setSystemTouchSamples(() -> touch[0]);
                    // a flick whose drags are all handled with the last one
                    var runs = new AtomicInteger();
                    var swipe = swipeRow(platform, runs);
                    touch[0] = sampled(swipe, fast[0], (int) fast[1], 0);
                    flick(swipe, fast[0], (int) fast[1], (int) fast[1], 0, 0);
                    assertTrue(swiped(swipe, runs), platform + " by the system's samples");

                    // drags handled 20 us apart look like a flick, the system saw a slow finger
                    var queuedRuns = new AtomicInteger();
                    var queued = swipeRow(platform, queuedRuns);
                    touch[0] = sampled(queued, slow[0], (int) slow[1], 0);
                    flick(queued, slow[0], (int) slow[1], 3, 20_000, 0);
                    assertFalse(swiped(queued, queuedRuns), platform + " a slow finger by the system's samples");

                    // the handlers see the flick, the system a finger that rested for 50 ms before it lifted
                    var restedRuns = new AtomicInteger();
                    var rested = swipeRow(platform, restedRuns);
                    touch[0] = sampled(rested, fast[0], (int) fast[1], 50_000_000);
                    flick(rested, fast[0], (int) fast[1], 1, 0, 0);
                    assertFalse(swiped(rested, restedRuns), platform + " after a rest");

                    // the only sample is from a new touch, so the speed comes from the times of the handlers
                    var againRuns = new AtomicInteger();
                    var pressedAgain = swipeRow(platform, againRuns);
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                    flick(pressedAgain, fast[0], (int) fast[1], 1, 0, 0);
                    assertTrue(swiped(pressedAgain, againRuns), platform + " with another finger down");
                } finally {
                    SystemServices.setSystemTouchSamples(null);
                }
            }
        });
    }

    // Like anchoredDraggable in Compose: a row slides out past 56 px or from 125 px/s on, and runs the edge action
    // once. It does not move toward a side without actions.
    @FxTest
    public void materialGoesOutPastItsThresholds() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (double[] release : MATERIAL_DISMISSES) {
                var runs = new AtomicInteger();
                var swipe = swipeRow(MobileOs.ANDROID, runs);
                flick(swipe, release[0], (int) release[1], 1, 0, 0);
                String what = release[0] + " px/s, " + (300 - finger(release[0], (int) release[1])) + " px";
                assertEquals((int) release[2], runs.get(), what);
                assertEquals(0, swipe.getRow().getTranslateX(), what + " back");
                assertFalse(swipe.isOpen(), what);
            }
            var runs = new AtomicInteger();
            var swipe = swipeRow(MobileOs.ANDROID, runs);
            swipe(swipe, 200, 300, true);
            assertEquals(0, swipe.getRow().getTranslateX(), "toward the leading edge there is nothing");
            fire(swipe, MouseEvent.MOUSE_RELEASED, 300);
            assertEquals(0, runs.get());
            assertEquals(0, swipe.getRow().getTranslateX());
        });
    }

    // In Material the row can be dragged past its actions, and only the edge action shows behind it. After the release
    // it slides out with the tween of Compose, runs the action, and comes back if it is still in the list. A new touch
    // on the way out can still change the outcome.
    @FxTest
    public void materialRunsTheEdgeActionAndComesBack() throws Exception {
        var deletes = new AtomicInteger();
        var others = new AtomicInteger();
        var row = FxTestToolkit.runAndWait(() -> new ListItem());
        var swipe = FxTestToolkit.runAndWait(() -> {
            var created = new SwipeRow(row)
                    .addAction(Icons.CLOSE, "Delete", deletes::incrementAndGet, ActionStyle.DESTRUCTIVE)
                    .addAction(Icons.REFRESH, "Again", others::incrementAndGet);
            // the clock stands still, so there is no speed and only the position of the row counts
            created.nanoTime = () -> 0;
            return created;
        });
        var shown = FxTestToolkit.showScene(() -> {
            var scene = new Scene(new VBox(swipe), 393, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        // set after the scene is shown, because an installed MobileTheme sets the preferences when it shows
        FxTestToolkit.runAndWait(() -> shown.getPreferences().setReducedMotion(false));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var actions = (Region) swipe.lookup(".swipe-actions");
            var delete = action(swipe, "Delete");
            var again = action(swipe, "Again");
            assertTrue(actions.prefWidth(-1) < 200, "actions " + actions.prefWidth(-1) + " px wide");

            // past the actions, held still past half of the row
            drag(row, 380, 180);
            swipe.layout();
            assertEquals(-200, row.getTranslateX(), "with the finger");
            assertFalse(again.isVisible(), "the edge action alone");
            assertEquals(200, delete.getWidth(), 0.5, "over all that the row uncovers");
            fire(row, MouseEvent.MOUSE_RELEASED, 180);
            assertFalse(swipe.isOpen());
            FxTestToolkit.advance(Duration.millis(100));
            assertTrue(row.getTranslateX() < -200 && row.getTranslateX() > -393, "going out at " + row.getTranslateX() + " px");
            assertEquals(0, deletes.get(), "not before it is out");
            FxTestToolkit.advance(Duration.millis(OUT_MILLIS));
            assertEquals(1, deletes.get(), "the edge action once it is out");
            assertEquals(0, others.get());
            FxTestToolkit.advance(Duration.millis(SAMPLE_MILLIS));
            assertEquals(0, row.getTranslateX(), "back, as the action left it in its list");
            assertTrue(FxTestToolkit.isIdle(shown), "at rest");

            // caught on its way out and pulled back short of half of the row
            drag(row, 380, 180);
            fire(row, MouseEvent.MOUSE_RELEASED, 180);
            FxTestToolkit.advance(Duration.millis(50));
            double caught = row.getTranslateX();
            fire(row, MouseEvent.MOUSE_PRESSED, 200);
            fire(row, MouseEvent.MOUSE_DRAGGED, 300);
            assertEquals(caught + 100, row.getTranslateX(), 0.5, "with the finger at once");
            fire(row, MouseEvent.MOUSE_RELEASED, 300);
            FxTestToolkit.advance(Duration.millis(OUT_MILLIS + SAMPLE_MILLIS));
            assertEquals(1, deletes.get(), "no action for a row that went back");
            assertEquals(0, row.getTranslateX());
        });
    }

    // A row with a single action. Reduced motion skips the animations, so the result of a release is visible
    // immediately.
    private static SwipeRow swipeRow(MobileOs platform, AtomicInteger runs) {
        var swipe = new SwipeRow(new ListItem()).addAction(Icons.CLOSE, "Delete", runs::incrementAndGet, ActionStyle.DESTRUCTIVE);
        var root = new VBox(swipe);
        var scene = new Scene(root, 393, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        double width = ((Region) swipe.lookup(".swipe-actions")).prefWidth(-1);
        assertTrue(width >= 76, platform + " actions " + width + " px wide");
        return swipe;
    }

    @FxTest
    public void panInTheRowKeepsTheDrag() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var swipe = swipeRow(platform, new AtomicInteger());
                var plot = new Region();
                plot.setPrefSize(100, 40);
                var pans = new ArrayList<Gestures.Pan>();
                Gestures.installUnstyled(plot).onPan(pans::add);
                ((ListItem) swipe.getRow()).setTrailing(plot);
                swipe.getScene().getRoot().applyCss();
                swipe.getScene().getRoot().layout();
                var row = swipe.getRow();
                drag(plot, 300, 140);
                assertEquals(0, row.getTranslateX(), platform + " the row stayed");
                fire(plot, MouseEvent.MOUSE_RELEASED, 140);
                assertTrue(pans.getLast().isEnd(), platform + " " + pans);

                drag(row, 300, 140);
                assertTrue(row.getTranslateX() < 0, platform + " beside the pan the row's");
                fire(row, MouseEvent.MOUSE_RELEASED, 140);
            }
        });
    }

    // the list in the row scrolls as far as it goes, then the row moves
    @FxTest
    public void listInAShutRowHandsTheDragOnAtItsEnd() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var swipe = swipeRow(platform, new AtomicInteger());
                var wide = new Region();
                wide.setMinSize(1200, 40);
                var list = new ScrollPane(wide);
                list.setPrefSize(100, 40);
                FingerScroller.installHorizontal(list);
                ((ListItem) swipe.getRow()).setTrailing(list);
                swipe.getScene().getRoot().applyCss();
                swipe.getScene().getRoot().layout();
                var row = swipe.getRow();
                drag(wide, 300, 140);
                assertTrue(list.getHvalue() > 0, platform + " the list scrolled");
                assertEquals(0, row.getTranslateX(), platform + " the row stayed");
                fire(wide, MouseEvent.MOUSE_RELEASED, 140);

                list.setHvalue(1);
                list.layout();
                drag(wide, 300, 140);
                assertTrue(row.getTranslateX() < 0, platform + " on from the list's end");
                fire(wide, MouseEvent.MOUSE_RELEASED, 140);
            }
        });
    }

    // UIKit's row stays open, Material's runs the action as it goes out and comes back
    private static boolean swiped(SwipeRow swipe, AtomicInteger runs) {
        return swipe.isOpen() || runs.get() == 1 && swipe.getRow().getTranslateX() == 0;
    }

    private static double[][] releases(MobileOs platform) {
        return platform.isIos() ? RELEASES : MATERIAL_RELEASES;
    }

    /**
     * Presses the row and drags it to the left at a steady speed, which the screen reports every 8 ms, then lifts
     *
     * @param batch     drags that the row handles together, when the last of them happens
     * @param gapNanos  between the drags of a batch
     * @param restNanos between the last drag and the lift
     */
    private static void flick(SwipeRow swipe, double pixelsPerSecond, int drags, int batch, long gapNanos, long restNanos) {
        long[] nanos = {0};
        swipe.nanoTime = () -> nanos[0];
        fire(swipe, MouseEvent.MOUSE_PRESSED, finger(pixelsPerSecond, 0));
        for (int i = 1; i <= drags; i++) {
            int last = Math.min(drags, (i + batch - 1) / batch * batch);
            nanos[0] = last * TOUCH_NANOS - (last - i) * gapNanos;
            fire(swipe, MouseEvent.MOUSE_DRAGGED, finger(pixelsPerSecond, i));
        }
        nanos[0] += gapNanos + restNanos;
        fire(swipe, MouseEvent.MOUSE_RELEASED, finger(pixelsPerSecond, drags));
    }

    // [scene px] where the finger of a flick is after a number of drags
    private static double finger(double pixelsPerSecond, int drags) {
        return 300 - pixelsPerSecond * drags * TOUCH_NANOS * 1E-9;
    }

    /**
     * The samples that the system reports for the finger of {@link #flick}, on a separate clock
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(SwipeRow swipe, double pixelsPerSecond, int drags, long restNanos) {
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        for (int i = 0; i <= drags; i++) {
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = finger(pixelsPerSecond, i);
            y[i] = swipe.localToScene(0, swipe.getHeight() / 2).getY();
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
    }

    // a finger from one scene x to the other in steps of 20 px, still down
    private static void drag(Region row, double fromX, double toX) {
        fire(row, MouseEvent.MOUSE_PRESSED, fromX);
        for (double x = fromX - 20; x >= toX; x -= 20) {
            fire(row, MouseEvent.MOUSE_DRAGGED, x);
        }
    }

    // a finger from one scene x to the other in steps of 20 px either way, still down
    private static void swipe(Region row, double fromX, double toX, boolean press) {
        if (press) {
            fire(row, MouseEvent.MOUSE_PRESSED, fromX);
        }
        double step = Math.copySign(20, toX - fromX);
        for (double x = fromX + step; (toX - x) * step > 0; x += step) {
            fire(row, MouseEvent.MOUSE_DRAGGED, x);
        }
        fire(row, MouseEvent.MOUSE_DRAGGED, toX);
    }

    private static Region action(SwipeRow swipe, String text) {
        return (Region) swipe.lookupAll(".swipe-action").stream()
                .filter(action -> text.equals(action.getAccessibleText())).findFirst().orElseThrow();
    }

    // of the trailing actions in the scene from left to right
    private static List<String> actionTexts(SwipeRow swipe) {
        return swipe.lookupAll(".swipe-action").stream().map(Node::getAccessibleText).toList();
    }

    private static double sceneMinX(Node node) {
        return node.localToScene(node.getBoundsInLocal()).getMinX();
    }

    private static double sceneMaxX(Node node) {
        return node.localToScene(node.getBoundsInLocal()).getMaxX();
    }

    // a flick to the left, which opens the row
    private static void flick(Region row) {
        fire(row, MouseEvent.MOUSE_PRESSED, 300);
        for (double x = 290; x >= 270; x -= 10) {
            FxTestToolkit.advance(Duration.millis(16));
            fire(row, MouseEvent.MOUSE_DRAGGED, x);
        }
        FxTestToolkit.advance(Duration.millis(16));
        fire(row, MouseEvent.MOUSE_RELEASED, 270);
    }

    // closes the row and returns its position shortly after the animation of Material would have ended
    private static double closeAndSample(SwipeRow swipe, Region row) {
        swipe.reset();
        FxTestToolkit.advance(Duration.millis(SAMPLE_MILLIS));
        return row.getTranslateX();
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Region target, EventType<MouseEvent> type, double sceneX) {
        double y = target.localToScene(0, target.getHeight() / 2).getY();
        Event.fireEvent(target, new MouseEvent(type, sceneX, y, sceneX, y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // Motion.MEDIUM and a few pulses
    private static final int SAMPLE_MILLIS = 260;
    // Motion.LONG, Compose's tween() that takes Material's row out, and a few pulses
    private static final int OUT_MILLIS = 360;
    // While the height closes: during the 300 ms of UIKit, and in Material during the 250 ms after a fade of 120 ms.
    // The second advance goes well past the end of both.
    private static final int DISMISS_MID_MILLIS = 180;
    private static final int DISMISS_END_MILLIS = 300;
    // into the opening height and past its end on both platforms
    private static final int INSERT_MID_MILLIS = 150;
    private static final int INSERT_END_MILLIS = 300;
    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    // where a swipe leaves the row open, Material's goes out or back
    private static final MobileOs[] UIKIT = {MobileOs.IOS};
    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    // longer than a finger may rest before its lift still counts as a flick
    private static final long STILL_NANOS = 150_000_000;
    // the time on the touch clock of the system when the finger went down, which is not the clock of the row
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // [px/s, drags of 8 ms, 1 when it opens] of fingers that lift 28.8 and 32 px out, short of half of the action
    private static final double[][] RELEASES = {{300, 12, 0}, {800, 5, 1}};
    // [px/s, drags of 8 ms, 1 when it goes out] of fingers that lift 24 px out, short of Material's 56 px
    private static final double[][] MATERIAL_RELEASES = {{100, 30, 0}, {200, 15, 1}};
    // [px/s, drags of 8 ms, actions that run] of slow fingers that lift 70 and 40 px out and a flick of 20 px
    private static final double[][] MATERIAL_DISMISSES = {{100, 88, 1}, {100, 50, 0}, {625, 4, 1}};

}
