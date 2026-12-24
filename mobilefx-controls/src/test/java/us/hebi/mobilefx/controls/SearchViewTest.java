package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tap or typing starts the search, not the focus alone. An active search bar's row moves into the search view
 * on its root with the field's focus, which back, Escape, a navigation, Android's back arrow and iOS's cancel
 * button end, the cancel button also clearing the text.
 * Android's view is Compose's full screen search bar, iOS's lifts the shell's page under the field and is only
 * for an app bar's search.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class SearchViewTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void tapExpandsWithTheFieldStillFocused() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTestToolkit.runAndWait(SearchBar::new);
            var scene = platform.isIos()
                    ? showInShell(platform, FxTestToolkit.runAndWait(() -> searchPage(bar, new Label("Below")))).getScene()
                    : showInRoot(platform, new VBox(new Label("Above"), bar));
            FxTestToolkit.runAndWait(() -> {
                bar.setText("arm");
                tap(bar.getEditor());
                // in the same pulse, so the keyboard stays with the node
                assertTrue(bar.isExpanded(), platform.name());
                assertSame(bar.getEditor(), scene.getFocusOwner(), platform.name());
                var view = view(scene);
                assertNotNull(view, platform.name());
                assertSame(view, row(bar).getParent(), platform + " the row is in the view");
                // the bar keeps its place
                assertEquals(platform.isIos() ? 44 : 56, bar.getHeight(), platform.name());
            });
        }
    }

    @FxTest
    public void androidIsComposesFullScreenSearchBar() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var results = FxTestToolkit.runAndWait(() -> new VBox(new Label("Arm")));
        var scene = showInRoot(MobileOs.ANDROID, new VBox(new Label("Above"), bar));
        FxTestToolkit.runAndWait(() -> {
            bar.setResults(results);
            bar.setExpanded(true);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var view = view(scene);
            var top = Shell.findSafeArea(bar) == null ? 0 : Shell.findSafeArea(bar).getTop();
            // The field covers the whole width, 8 dp below the status bar. The HorizontalDivider of Compose is 8 dp
            // below the field.
            assertBounds(0, top + 8, 393, 56, Nodes.getSceneBounds(row(bar)), "row");
            assertBounds(0, top + 72, 393, 1, Nodes.getSceneBounds(view.lookup(".divider")), "divider");
            assertTrue(view.lookup(".divider").isVisible());
            var container = view.lookup(".container").getBoundsInParent();
            assertEquals(393, container.getWidth());
            assertEquals(852, container.getHeight());
            // shown at once, while there is no text yet
            assertTrue(view.lookup(".results").isVisible());
            assertEquals(top + 73, Nodes.getSceneBounds(results).getMinY(), 0.5);
            // Compose's back arrow in place of the magnifying glass
            assertTrue(bar.getEditor().getParent().lookup(".back").isVisible());
            assertFalse(bar.getEditor().getParent().lookup(".search-icon").isVisible());
        });
    }

    @FxTest
    public void backEndsTheSearchAndKeepsTheTextOnAndroid() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        // back by the root, Escape and the back arrow
        for (int way = 0; way < 3; way++) {
            int by = way;
            FxTestToolkit.runAndWait(() -> {
                bar.setText("arm");
                tap(bar.getEditor());
                // the first back would end a selection (TextTouch)
                bar.getEditor().deselect();
                assertTrue(bar.isExpanded());
                switch (by) {
                    case 0 -> assertTrue(MobileRoot.of(bar).back());
                    case 1 -> Event.fireEvent(bar.getEditor(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    default -> fire(bar.getEditor().getParent().lookup(".back"));
                }
                String of = "way " + by;
                assertFalse(bar.isExpanded(), of);
                assertEquals("arm", bar.getText(), of);
                assertNull(view(scene), of);
                assertSame(bar, row(bar).getParent(), of + " the row is back in the bar");
                assertNotSame(bar.getEditor(), scene.getFocusOwner(), of);
                scene.getRoot().applyCss();
                assertFalse(bar.getEditor().getParent().lookup(".back").isVisible(), of);
            });
        }
    }

    @FxTest
    public void cancelEndsTheSearchAndClearsTheTextOnIos() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInRoot(MobileOs.IOS, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            bar.setText("arm");
            tap(bar.getEditor());
            var cancel = row(bar).lookup(".cancel");
            fire(cancel);
            assertFalse(bar.isExpanded());
            assertEquals("", bar.getText());
            assertNull(view(scene));
            assertNotSame(bar.getEditor(), scene.getFocusOwner());
            scene.getRoot().applyCss();
            assertFalse(bar.getEditor().getParent().lookup(".back").isVisible(), "iOS has no back arrow");
        });
    }

    // UIKit's results controller shows once there is text, Compose's content whenever the bar is expanded
    @FxTest
    public void resultsOnIosOnlyWithText() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInShell(MobileOs.IOS, FxTestToolkit.runAndWait(() -> searchPage(bar))).getScene();
        FxTestToolkit.runAndWait(() -> {
            bar.setResults(new Label("Arm"));
            bar.setExpanded(true);
            var results = view(scene).lookup(".results");
            assertFalse(results.isVisible());
            bar.setText("a");
            assertTrue(results.isVisible());
            bar.setResults(null);
            assertFalse(results.isVisible());
        });
    }

    // a screen reader reads only the search view on Android, on iOS once its results cover the page
    @FxTest
    public void modalForAScreenReader() throws Exception {
        for (var os : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTestToolkit.runAndWait(SearchBar::new);
            var scene = os.isIos()
                    ? showInShell(os, FxTestToolkit.runAndWait(() -> searchPage(bar))).getScene()
                    : showInRoot(os, new VBox(bar));
            FxTestToolkit.runAndWait(() -> {
                bar.setResults(new Label("Arm"));
                bar.setExpanded(true);
                var view = (SearchView) view(scene);
                assertEquals(os.isAndroid(), view.isModal(), os + " without text");
                bar.setText("a");
                assertTrue(view.isModal(), os + " with results");
                bar.setExpanded(false);
                assertFalse(view.isModal(), os + " collapsed");
            });
        }
    }

    @FxTest
    public void iosLiftsTheShellsPageUnderTheField() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var page = FxTestToolkit.runAndWait(() -> searchPage(bar, new Label("Below")));
        var shell = showInShell(MobileOs.IOS, page);
        FxTestToolkit.runAndWait(() -> {
            var scene = shell.getScene();
            scene.getRoot().layout();
            double before = Nodes.getSceneBounds(bar).getMinY();
            var pageView = shell.findPageView(bar);
            assertTrue(before > 54, "below the bar at " + before);
            bar.setExpanded(true);
            scene.getRoot().layout();
            var top = Shell.findSafeArea(bar) == null ? 0 : Shell.findSafeArea(bar).getTop();
            // The field moves up to the top of the 54 pt bar below the status bar, and the page moves up by the same
            // distance (iPhone 14 Pro, iOS 27).
            assertEquals(top, Nodes.getSceneBounds(row(bar)).getMinY(), 0.5);
            assertEquals(top - before, pageView.getTranslateY(), 0.5);
            assertEquals(Nodes.getSceneBounds(row(bar)).getMinY(), Nodes.getSceneBounds(bar).getMinY(), 0.5, "the bar's place under the row");
            var container = view(scene).lookup(".container");
            assertTrue(container.isVisible());
            assertEquals(0, container.getBoundsInParent().getMinY());
            assertEquals(top + 54, container.getBoundsInParent().getMaxY(), 0.5);
            // the tab bar stays over the results
            assertTrue(page.getBottomContentInset() > 0);
            assertEquals(852 - page.getBottomContentInset(), view(scene).lookup(".results").getBoundsInParent().getMaxY(), 0.5);
            bar.setExpanded(false);
            assertEquals(0, pageView.getTranslateY());
        });
    }

    @FxTest
    public void enterKeepsTheSearchActive() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var page = FxTestToolkit.runAndWait(() -> page(new VBox(bar)));
        var shell = showInShell(MobileOs.ANDROID, page);
        FxTestToolkit.runAndWait(() -> {
            tap(bar.getEditor());
            Event.fireEvent(bar.getEditor(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
            // the host puts the keyboard down, the focus and the results stay
            assertSame(bar.getEditor(), shell.getScene().getFocusOwner());
            assertTrue(bar.isExpanded());
            assertNotNull(view(shell.getScene()));
        });
    }

    @FxTest
    public void navigationEndsTheSearch() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var page = FxTestToolkit.runAndWait(() -> searchPage(bar));
        var shell = showInShell(MobileOs.IOS, page);
        FxTestToolkit.runAndWait(() -> {
            bar.setExpanded(true);
            shell.push(page(new VBox()));
            FxTestToolkit.waitForIdle();
            assertFalse(bar.isExpanded());
            assertNull(view(shell.getScene()));
        });
    }

    // without a root the search only shows as the open cancel button, an expanded bar shows its view once it has one
    @FxTest
    public void withoutARootTheBarStays() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var holder = FxTestToolkit.runAndWait(() -> new StackPane(bar));
        var scene = FxTestToolkit.showScene(() -> {
            var result = new Scene(new StackPane(holder));
            result.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            result.getPreferences().setReducedMotion(true);
            return result;
        }, 393, 852);
        FxTestToolkit.runAndWait(() -> {
            tap(bar.getEditor());
            assertTrue(bar.isExpanded());
            assertSame(bar, row(bar).getParent());
            var root = new MobileRoot();
            scene.setRoot(root);
            root.setContent(holder);
            root.applyCss();
            assertNotNull(view(scene), "shows once the bar is under a root");
            assertNotSame(bar, row(bar).getParent());
        });
    }

    // UIKit's inline UISearchBar in a page's content: the cancel button opens, nothing moves
    @FxTest
    public void iosInlineBarsStay() throws Exception {
        var upper = FxTestToolkit.runAndWait(SearchBar::new);
        var lower = FxTestToolkit.runAndWait(SearchBar::new);
        var shell = showInShell(MobileOs.IOS, FxTestToolkit.runAndWait(() -> inlinePage(upper, lower)));
        for (var bar : List.of(upper, lower)) {
            var other = bar == upper ? lower : upper;
            FxTestToolkit.runAndWait(() -> {
                var scene = shell.getScene();
                var otherBefore = Nodes.getSceneBounds(other);
                double before = Nodes.getSceneBounds(bar).getMinY();
                tap(bar.getEditor());
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                String of = bar == upper ? "upper" : "lower";
                assertTrue(bar.isExpanded(), of);
                assertSame(bar.getEditor(), scene.getFocusOwner(), of);
                assertNull(view(scene), of);
                assertSame(bar, row(bar).getParent(), of + " the row stays in the bar");
                assertEquals(0, shell.findPageView(bar).getTranslateY(), of);
                assertEquals(before, Nodes.getSceneBounds(row(bar)).getMinY(), 0.5, of);
                assertEquals(otherBefore, Nodes.getSceneBounds(other), of + " the other bar");
                assertTrue(row(bar).lookup(".cancel").getLayoutBounds().getWidth() > 0, of + " the cancel button opens");
                bar.setExpanded(false);
            });
        }
    }

    // Compose's SearchBar expands to the full screen wherever it sits
    @FxTest
    public void androidInlineBarShowsTheView() throws Exception {
        var upper = FxTestToolkit.runAndWait(SearchBar::new);
        var lower = FxTestToolkit.runAndWait(SearchBar::new);
        var shell = showInShell(MobileOs.ANDROID, FxTestToolkit.runAndWait(() -> inlinePage(upper, lower)));
        FxTestToolkit.runAndWait(() -> {
            lower.setExpanded(true);
            assertNotNull(view(shell.getScene()));
            assertSame(view(shell.getScene()), row(lower).getParent());
        });
    }

    // JavaFX focuses the scene's first control when its window shows, which must not start the search
    @FxTest
    public void focusAloneDoesNotExpandTypingDoes() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            bar.getEditor().requestFocus();
            assertSame(bar.getEditor(), scene.getFocusOwner());
            assertFalse(bar.isExpanded());
            assertNull(view(scene));
            bar.getEditor().replaceSelection("a");
            assertTrue(bar.isExpanded());
            assertNotNull(view(scene));
            assertSame(bar.getEditor(), scene.getFocusOwner());
        });
    }

    // TextFieldBehavior selects all on the window's focus, which comes after a search expanded before the window showed
    @FxTest
    public void caretAtTheEndWhenTheWindowFocusesLater() throws Exception {
        var bar = FxTestToolkit.runAndWait(() -> {
            var result = new SearchBar();
            result.setText("Module 1");
            result.setExpanded(true);
            return result;
        });
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNotNull(view(scene));
            assertSame(bar.getEditor(), scene.getFocusOwner());
            assertEquals(0, bar.getEditor().getSelection().getLength());
            assertEquals(8, bar.getEditor().getCaretPosition());
        });
    }

    @FxTest
    public void screenReaderLabels() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            var field = bar.getEditor().getParent();
            assertEquals("Back", field.lookup(".back").queryAccessibleAttribute(AccessibleAttribute.TEXT));
            assertEquals("Close", field.getParent().lookup(".cancel").queryAccessibleAttribute(AccessibleAttribute.TEXT));
        });
    }

    // Under full motion the view moves on its way, also on the way out
    @FxTest
    public void movesOnItsWayInAndOut() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTestToolkit.runAndWait(SearchBar::new);
            var page = FxTestToolkit.runAndWait(() -> platform.isIos() ? searchPage(bar, new Label("Below"))
                    : page(new VBox(new Label("Above"), bar)));
            var shell = showInShell(platform, page);
            FxTestToolkit.runAndWait(() -> {
                var scene = shell.getScene();
                MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                double before = Nodes.getSceneBounds(bar).getMinY();
                bar.setExpanded(true);
                var view = (SearchView) view(scene);
                assertNotNull(view.motion, platform + " on its way");
                scene.getRoot().layout();
                assertEquals(before, Nodes.getSceneBounds(row(bar)).getMinY(), 0.5, platform + " starts at the bar");
                FxTestToolkit.waitForIdle();
                scene.getRoot().layout();
                assertNull(view.motion, platform.name());
                assertTrue(Nodes.getSceneBounds(row(bar)).getMinY() < before, platform + " moved up");

                bar.setExpanded(false);
                assertSame(view, view(scene), platform + " on its way out");
                assertNotNull(view.motion, platform.name());
                FxTestToolkit.waitForIdle();
                assertNull(view(scene), platform.name());
                assertSame(bar, row(bar).getParent(), platform.name());
                assertEquals(0, shell.findPageView(bar).getTranslateY(), platform.name());
            });
        }
    }

    // Compose's SlowSpatial in and DefaultSpatial out of the scheme, Views' 300 and 250 ms with the Views scheme,
    // UISearchController's spring on iOS
    @FxTest
    public void motionPerScheme() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
            for (var scheme : MobileTheme.AndroidMotion.values()) {
                MotionScenes.setAndroidMotion(scene, scheme);
                scene.getRoot().applyCss();
                bar.setExpanded(true);
                var view = (SearchView) view(scene);
                var in = scheme == MobileTheme.AndroidMotion.VIEWS ? Motion.SEARCH_VIEW_SHOW
                        : Motion.computeDuration(Motion.Token.SLOW_SPATIAL.getSpring(scheme, false));
                assertEquals(in, view.motion.getTotalDuration(), scheme + " in");
                view.finishMotion();
                bar.setExpanded(false);
                var out = scheme == MobileTheme.AndroidMotion.VIEWS ? Motion.SEARCH_VIEW_HIDE
                        : Motion.computeDuration(Motion.Token.DEFAULT_SPATIAL.getSpring(scheme, false));
                assertEquals(out, view.motion.getTotalDuration(), scheme + " out");
                view.finishMotion();
                assertNull(view(scene));
            }
        });
        var iosBar = FxTestToolkit.runAndWait(SearchBar::new);
        var iosScene = showInShell(MobileOs.IOS, FxTestToolkit.runAndWait(() -> searchPage(iosBar))).getScene();
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(iosScene, MobileTheme.Animations.FULL);
            iosScene.getRoot().applyCss();
            iosBar.setExpanded(true);
            assertEquals(Motion.computeDuration(Motion.SEARCH), ((SearchView) view(iosScene)).motion.getTotalDuration());
        });
    }

    // UIKit's spring passes the field's place by about 1.5 % of the travel and settles onto it, Compose's container must not
    @FxTest
    public void iosPageSpringsPastItsPlace() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var shell = showInShell(MobileOs.IOS, FxTestToolkit.runAndWait(() -> searchPage(bar, new Label("Below"))));
        FxTestToolkit.runAndWait(() -> {
            var scene = shell.getScene();
            MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            double before = Nodes.getSceneBounds(bar).getMinY();
            var top = Shell.findSafeArea(bar) == null ? 0 : Shell.findSafeArea(bar).getTop();
            double travel = top - before;
            bar.setExpanded(true);
            // whose layout starts the motion
            FxTestToolkit.runLayoutPulse(scene);
            var view = (SearchView) view(scene);
            var pageView = shell.findPageView(bar);
            view.motion.jumpTo(Duration.seconds(0.25));
            scene.getRoot().layout();
            double expected = travel * (1 - Motion.SEARCH.computeDisplacement(1, 0, 0.25));
            assertEquals(expected, pageView.getTranslateY(), 0.01);
            double overshoot = (pageView.getTranslateY() - travel) / travel;
            assertTrue(overshoot > 0.01 && overshoot < 0.02, "past its place by " + overshoot + " of the travel");
            view.motion.jumpTo(view.motion.getTotalDuration());
            scene.getRoot().layout();
            assertEquals(travel, pageView.getTranslateY(), 1E-6);
        });
    }

    // the row's style and layout cost is before the motion's clock starts, so the first pulse does not skip ahead
    @FxTest
    public void iosStylesAndLaysOutBeforeTheClockStarts() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var shell = showInShell(MobileOs.IOS, FxTestToolkit.runAndWait(() -> searchPage(bar, new Label("Below"))));
        FxTestToolkit.runAndWait(() -> {
            var scene = shell.getScene();
            MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            double before = Nodes.getSceneBounds(bar).getMinY();
            var top = Shell.findSafeArea(bar) == null ? 0 : Shell.findSafeArea(bar).getTop();
            double travel = top - before;
            bar.setExpanded(true);
            var view = (SearchView) view(scene);
            assertNotEquals(Animation.Status.RUNNING, view.motion.getStatus(), "not before the pulse");
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(Animation.Status.RUNNING, view.motion.getStatus(), "after its layout");
            // the page is where the spring has it after the first frame
            view.motion.jumpTo(Duration.millis(33));
            scene.getRoot().layout();
            assertEquals(travel * (1 - Motion.SEARCH.computeDisplacement(1, 0, 0.033)), shell.findPageView(bar).getTranslateY(), 0.01);
        });
    }

    @FxTest
    public void jumpsWithoutAnimations() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInRoot(MobileOs.ANDROID, new VBox(new Label("Above"), bar));
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF);
            scene.getRoot().applyCss();
            bar.setExpanded(true);
            scene.getRoot().layout();
            var view = (SearchView) view(scene);
            assertNull(view.motion);
            assertEquals(8, Nodes.getSceneBounds(row(bar)).getMinY(), 0.5);
            bar.setExpanded(false);
            assertNull(view(scene));
        });
    }

    // a search started again while the last one leaves takes the row from it at once
    @FxTest
    public void startedAgainOnTheWayOut() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
            scene.getRoot().applyCss();
            bar.setExpanded(true);
            bar.setExpanded(false);
            var leaving = view(scene);
            bar.setExpanded(true);
            var views = scene.getRoot().lookupAll(".search-view");
            assertEquals(1, views.size());
            assertNotSame(leaving, view(scene));
            assertSame(view(scene), row(bar).getParent());
        });
    }

    // UISearchBar's scope bar below the field on iOS, single-choice filter chips above the results on Android, from
    // two titles on, the selection both ways
    @FxTest
    public void scopes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var bar = FxTestToolkit.runAndWait(SearchBar::new);
            var page = FxTestToolkit.runAndWait(() -> platform.isIos() ? searchPage(bar) : page(new VBox(bar)));
            var shell = showInShell(platform, page);
            FxTestToolkit.runAndWait(() -> {
                var scene = shell.getScene();
                bar.getScopes().setAll("All");
                bar.setResults(new VBox(new Label("Arm")));
                bar.setText("a");
                bar.setExpanded(true);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertNull(view(scene).lookup(".scopes"), platform + " not for one title");

                bar.getScopes().setAll("All", "Connected", "Offline");
                bar.setSelectedScope(1);
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                var scopes = (Region) view(scene).lookup(".scopes");
                String of = platform.name();
                if (platform.isIos()) {
                    assertInstanceOf(SegmentedControl.class, scopes, of);
                    assertEquals(1, ((SegmentedControl) scopes).getSelectedIndex(), of);
                    // the scopes are below the field, and the results are below the scopes
                    assertTrue(Nodes.getSceneBounds(scopes).getMinY() >= Nodes.getSceneBounds(row(bar)).getMaxY(), of);
                    assertTrue(Nodes.getSceneBounds(view(scene).lookup(".results")).getMinY() >= Nodes.getSceneBounds(scopes).getMaxY(), of);
                } else {
                    var chips = scopes.lookupAll(".chip");
                    assertEquals(3, chips.size(), of);
                    assertTrue(((FilterChip) scopes.getChildrenUnmodifiable().get(1)).isSelected(), of);
                    // the chips are between the divider and the results
                    assertTrue(Nodes.getSceneBounds(scopes).getMinY() >= Nodes.getSceneBounds(view(scene).lookup(".divider")).getMaxY(), of);
                    assertEquals(Nodes.getSceneBounds(scopes).getMaxY(), Nodes.getSceneBounds(view(scene).lookup(".results")).getMinY(), 0.5, of);
                }
                var toggles = scopes instanceof SegmentedControl segments ? List.copyOf(segments.getSegments())
                        : scopes.getChildrenUnmodifiable().stream().map(node -> (ToggleButton) node).toList();
                toggles.get(2).setSelected(true);
                assertEquals(2, bar.getSelectedScope(), of + " chosen");
                // a tap on the selected one keeps it
                toggles.get(2).setSelected(false);
                assertTrue(toggles.get(2).isSelected(), of);
                bar.setSelectedScope(0);
                assertTrue(toggles.get(0).isSelected(), of + " set by the app");
            });
        }
    }

    // the clear button and an app's trailing node do their own, as Compose's trailing icons
    @FxTest
    public void tapOnTheClearButtonOrATrailingNodeKeepsItCollapsed() throws Exception {
        var mic = FxTestToolkit.runAndWait(() -> new IconButton(Icons.MORE, () -> {
        }));
        // the text before the window shows, which focuses the field, where text that grows would start the search
        var bar = FxTestToolkit.runAndWait(() -> {
            var result = new SearchBar();
            result.getActions().add(mic);
            result.setText("arm");
            return result;
        });
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var clear = bar.getEditor().getParent().lookup(".clear");
            tap(clear);
            assertFalse(bar.isExpanded(), "clear");
            tap(mic);
            assertFalse(bar.isExpanded(), "trailing");
            assertNull(view(scene));
            tap(bar.getEditor());
            assertTrue(bar.isExpanded(), "the field");
        });
    }

    // Compose's InputField expands when the text grew, not on the app's own reset of the query
    @FxTest
    public void appResettingTheQueryKeepsItCollapsed() throws Exception {
        var bar = FxTestToolkit.runAndWait(() -> {
            var result = new SearchBar();
            result.setText("arm");
            return result;
        });
        var scene = showInRoot(MobileOs.ANDROID, new VBox(bar));
        FxTestToolkit.runAndWait(() -> {
            bar.getEditor().requestFocus();
            assertSame(bar.getEditor(), scene.getFocusOwner());
            bar.setText("");
            assertFalse(bar.isExpanded());
            assertNull(view(scene));
        });
    }

    // A view that left before its window gave the field the focus moves no caret afterwards
    @FxTest
    public void viewThatLeftUnfocusedLeavesNoListener() throws Exception {
        var bar = FxTestToolkit.runAndWait(() -> {
            var result = new SearchBar();
            result.setText("Module 1");
            return result;
        });
        var scene = FxTestToolkit.runAndWait(() -> {
            var root = new MobileRoot(new VBox(bar));
            var result = new Scene(root, 393, 852);
            result.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            result.getPreferences().setReducedMotion(true);
            root.applyCss();
            bar.setExpanded(true);
            assertNotNull(view(result));
            assertFalse(bar.getEditor().isFocused(), "no window yet");
            bar.setExpanded(false);
            assertNull(view(result));
            return result;
        });
        FxTestToolkit.showScene(() -> scene, 393, 852);
        FxTestToolkit.runAndWait(() -> bar.getEditor().requestFocus());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(bar.getEditor().isFocused());
            assertFalse(bar.isExpanded());
            // TextFieldBehavior's select-all of a focus that no click gave stays
            assertEquals(8, bar.getEditor().getSelection().getLength());
        });
    }

    // UIKit's overlays drop what overshoots under Reduce Motion
    @FxTest
    public void reducedMotionWithoutTheOvershootOnIos() throws Exception {
        var bar = FxTestToolkit.runAndWait(SearchBar::new);
        var scene = showInShell(MobileOs.IOS, FxTestToolkit.runAndWait(() -> searchPage(bar))).getScene();
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(scene, MobileTheme.Animations.REDUCED);
            scene.getRoot().applyCss();
            bar.setExpanded(true);
            var view = (SearchView) view(scene);
            assertNotNull(view.motion);
            assertEquals(Motion.computeDuration(Motion.SEARCH_REDUCED), view.motion.getTotalDuration());
            assertNotEquals(Motion.computeDuration(Motion.SEARCH), view.motion.getTotalDuration());
        });
    }

    private static Scene showInRoot(MobileOs platform, Region content) throws Exception {
        var scene = FxTestToolkit.showScene(() -> {
            var result = new Scene(new MobileRoot(content));
            result.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return result;
        }, 393, 852);
        motionOff(scene);
        return scene;
    }

    private static Shell showInShell(MobileOs platform, Page page) throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> {
            var result = new Shell();
            result.addTab("First", Icons.CHECK, page);
            // a second tab, whose bar shows
            result.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            return result;
        });
        motionOff(FxTestToolkit.showScene(() -> {
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return scene;
        }, 393, 852));
        // from the root, which sizes the shell to the window also when no pulse ran since the window showed
        FxTestToolkit.runAndWait(() -> {
            shell.getScene().getRoot().applyCss();
            shell.getScene().getRoot().layout();
        });
        return shell;
    }

    // once shown, as a MobileTheme that an earlier test class installed gives a shown scene its level
    private static void motionOff(Scene scene) {
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
    }

    static Page page(Node content) {
        return new Page("Modules", content);
    }

    // the search of the page's app bar, on iOS under the large title above the content
    static Page searchPage(SearchBar bar, Node... content) {
        var page = page(new ScrollPane(new VBox(content)));
        page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        page.getTopAppBar().setSearch(bar);
        return page;
    }

    // two bars in the page's scrolled content, as on the sampler's text field page
    private static Page inlinePage(SearchBar upper, SearchBar lower) {
        var column = new VBox(filler(), upper, filler(), lower, filler());
        var scroll = new ScrollPane(column);
        scroll.setFitToWidth(true);
        return page(scroll);
    }

    private static Region filler() {
        var result = new Region();
        result.setMinHeight(200);
        return result;
    }

    static Region view(Scene scene) {
        return (Region) scene.getRoot().lookup(".search-view");
    }

    static Region row(SearchBar bar) {
        return (Region) bar.getEditor().getParent().getParent();
    }

    // a click that did not move, after the press that focused the field
    static void tap(Node node) {
        var bounds = Nodes.getSceneBounds(node);
        double x = bounds.getCenterX();
        double y = bounds.getCenterY();
        node.requestFocus();
        Event.fireEvent(node, new MouseEvent(MouseEvent.MOUSE_CLICKED, x, y, x, y, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, false, false, true, null));
    }

    static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static void assertBounds(double x, double y, double width, double height, Bounds bounds, String what) {
        assertEquals(x, bounds.getMinX(), 0.5, what + " x");
        assertEquals(y, bounds.getMinY(), 0.5, what + " y");
        assertEquals(width, bounds.getWidth(), 0.5, what + " width");
        assertEquals(height, bounds.getHeight(), 0.5, what + " height");
    }

}
