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
 * A tap or typing starts the search, but the focus alone does not. The row of an active search bar moves into the
 * search view on the root, and the field keeps the focus. The search ends on back, Escape, a navigation, the back
 * arrow on Android, and the cancel button on iOS. The cancel button also clears the text.
 * <p>
 * The view on Android is the full screen search bar from Compose. On iOS the page moves up with the field, and there is
 * only a view for a search bar inside an app bar.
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
                // expanded within the same pulse, so the keyboard stays open for the field
                assertTrue(bar.isExpanded(), platform.name());
                assertSame(bar.getEditor(), scene.getFocusOwner(), platform.name());
                var view = view(scene);
                assertNotNull(view, platform.name());
                assertSame(view, row(bar).getParent(), platform + " the row is in the view");
                // the bar still takes up the same space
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
            // the results show immediately, even without text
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
        // the back action of the root, the Escape key, and the back arrow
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

    // the results controller in UIKit only shows once there is text, but Compose shows the content for any expanded bar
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

    // On Android a screen reader only reads the search view. On iOS this starts once the results cover the page.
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
            // the host closes the keyboard, but the focus and the results stay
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

    // Without a root there is no search view, and an expanded bar only shows the cancel button. The view opens as soon
    // as the bar is added to a root.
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

    // a search bar in the content of a page only opens the cancel button and does not move, like a UISearchBar in UIKit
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

    // SearchBar in Compose always expands to the full screen, also inside the content of a page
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

    // JavaFX focuses the first control of a scene when the window shows, and this must not start the search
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

    // TextFieldBehavior selects all when the window gets the focus. If the search was expanded before the window
    // showed, the caret still has to end up behind the text.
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

    // with full animations the view moves when it opens and when it closes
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

    // With the Compose schemes the view opens with SlowSpatial and closes with DefaultSpatial. With the Views scheme it
    // takes 300 ms to open and 250 ms to close. iOS uses the spring of UISearchController.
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

    // The spring in UIKit overshoots by about 1.5 % of the travel and then comes back. The container in Compose must
    // not overshoot.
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
            // the motion starts in the layout of this pulse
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

    // The clock of the motion starts after the row is styled and laid out. Otherwise, the time for the styling and
    // layout would make the first pulse skip ahead.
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
            // after 33 ms the page is at the position given by the spring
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

    // if a search starts while the view of the previous search is still closing, the new view gets the row immediately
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

    // On iOS the scopes are a scope bar below the field, as in UISearchBar. On Android they are single-choice filter
    // chips above the results. A single scope does not show. The user and the app can both change the selection.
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
                // a tap on the selected scope keeps it selected
                toggles.get(2).setSelected(false);
                assertTrue(toggles.get(2).isSelected(), of);
                bar.setSelectedScope(0);
                assertTrue(toggles.get(0).isSelected(), of + " set by the app");
            });
        }
    }

    // the clear button and trailing nodes of the app handle the tap themselves, like the trailing icons in Compose
    @FxTest
    public void tapOnTheClearButtonOrATrailingNodeKeepsItCollapsed() throws Exception {
        var mic = FxTestToolkit.runAndWait(() -> new IconButton(Icons.MORE, () -> {
        }));
        // The text has to be set before the window shows. The window focuses the field, and adding text to a focused
        // field would start the search.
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

    // like InputField in Compose, the bar expands when the text gets longer, but not when the app resets the query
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

    // If the view closes before the window gives the field the focus, the view must not move the caret afterwards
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
            // TextFieldBehavior selects all if the focus did not come from a click, and the selection has to stay
            assertEquals(8, bar.getEditor().getSelection().getLength());
        });
    }

    // overlays in UIKit don't overshoot with Reduce Motion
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
            // a second tab, so the tab bar is visible
            result.addTab("Second", Icons.REFRESH, new Page("Second", new StackPane()));
            return result;
        });
        motionOff(FxTestToolkit.showScene(() -> {
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return scene;
        }, 393, 852));
        // The layout starts at the root, because the root sizes the shell to the window. There may not have been a
        // pulse since the window showed.
        FxTestToolkit.runAndWait(() -> {
            shell.getScene().getRoot().applyCss();
            shell.getScene().getRoot().layout();
        });
        return shell;
    }

    // called after the scene is shown, because a MobileTheme installed by another test sets the level when it shows
    private static void motionOff(Scene scene) {
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
    }

    static Page page(Node content) {
        return new Page("Modules", content);
    }

    // A page with the search bar in the app bar. On iOS the search bar is between the large title and the content.
    static Page searchPage(SearchBar bar, Node... content) {
        var page = page(new ScrollPane(new VBox(content)));
        page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        page.getTopAppBar().setSearch(bar);
        return page;
    }

    // two search bars in the scrolling content of a page, as on the text field page of the sampler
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

    // focuses the node like a press does and then clicks it without moving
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
