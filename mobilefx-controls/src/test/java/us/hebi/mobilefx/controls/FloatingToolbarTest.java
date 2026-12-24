package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The items are side by side or stacked, at the thickness of the theme and with the FAB 8 dp after them. The pill can
 * narrow into the FAB, which grows to 80 dp on Android as in Compose. Also covers the 5 pt inset of a control inside
 * the iOS capsule and the layout after items come and go.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class FloatingToolbarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void itemsInARow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var toolbar = toolbar(3);
                layOut(platform, toolbar);
                var container = container(toolbar);
                double thickness = platform.isIos() ? 48 : 64;
                assertEquals(thickness, container.getHeight(), platform.name());
                assertEquals(container.snappedLeftInset() + 3 * 48 + container.snappedRightInset(), container.getWidth(), platform.name());
                var items = toolbar.getItems();
                for (int i = 0; i < items.size(); i++) {
                    assertSame(container, items.get(i).getParent().getParent(), platform.name());
                    var item = Nodes.getSceneBounds(items.get(i));
                    assertEquals(Nodes.getSceneBounds(container).getMinX() + container.snappedLeftInset() + 48 * i, item.getMinX(), platform + " item " + i);
                    assertEquals(48, item.getWidth(), platform + " item " + i);
                    assertEquals(Nodes.getSceneBounds(container).getCenterY(), item.getCenterY(), 0.5, platform + " centered " + i);
                }
            });
        }
    }

    // as in UIToolbar, a segmented control is 5 pt inside the capsule, followed by the icon item at the end
    @FxTest
    public void controlInsideTheCapsuleOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var segmented = new SegmentedControl("Home", "Top", "Side");
                var icon = new IconButton(Icons.EDIT, () -> {
                });
                var toolbar = new FloatingToolbar(segmented, icon);
                layOut(platform, toolbar);
                var container = container(toolbar);
                double inset = platform.isIos() ? 5 : container.snappedLeftInset();
                var pill = Nodes.getSceneBounds(container);
                var control = Nodes.getSceneBounds(segmented);
                var item = Nodes.getSceneBounds(icon);
                assertEquals(inset, control.getMinX() - pill.getMinX(), platform + " the control's start");
                assertEquals(item.getMinX(), control.getMaxX(), platform + " the icon right after it");
                assertEquals(48, item.getWidth(), platform + " the icon's size");
                assertEquals(container.snappedRightInset(), pill.getMaxX() - item.getMaxX(), platform + " the icon at the end");
                assertEquals(inset + segmented.getWidth() + 48 + container.snappedRightInset(), container.getWidth(), platform.name());

                toolbar.getItems().setAll(icon, segmented);
                relayOut(toolbar);
                double endInset = platform.isIos() ? 5 : container.snappedRightInset();
                assertEquals(container.snappedLeftInset(), Nodes.getSceneBounds(icon).getMinX() - Nodes.getSceneBounds(container).getMinX(), platform + " the icon at the start");
                assertEquals(endInset, Nodes.getSceneBounds(container).getMaxX() - Nodes.getSceneBounds(segmented).getMaxX(), platform + " the control's end");
            });
        }
    }

    // UIToolbar shows a segmented control at the 48 pt of the capsule with a full radius. On Android it keeps its
    // height.
    @FxTest
    public void segmentedControlAtTheItemHeightOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var segmented = new SegmentedControl("Home", "Top", "Side");
                var toolbar = new FloatingToolbar(segmented);
                layOut(platform, toolbar);
                if (platform.isIos()) {
                    assertEquals(48, segmented.getHeight(), "the item height");
                    var radii = segmented.getBackground().getFills().getFirst().getRadii();
                    assertTrue(radii.isUniform() && radii.getTopLeftHorizontalRadius() >= 24, "a full radius");
                } else {
                    assertEquals(segmented.prefHeight(-1), segmented.getHeight(), "its own height");
                    assertTrue(segmented.getHeight() < 48, platform.name());
                }
            });
        }
    }

    // The segments of a UIToolbar go edge to edge. Each one fits the widest label in 15 pt Regular plus 9 pt on each
    // side, and the selection is 4 pt inside the segment.
    @FxTest
    public void segmentsEdgeToEdgeOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var segmented = new SegmentedControl("Front", "Top", "Iso");
            segmented.setSelectedIndex(2);
            var toolbar = new FloatingToolbar(segmented);
            layOut(MobileOs.IOS, toolbar);
            var front = segmented.getSegments().getFirst();
            var iso = segmented.getSegments().getLast();
            assertEquals(0, front.getLayoutX(), "no track inset");
            assertEquals(segmented.getWidth(), iso.getLayoutX() + iso.getWidth(), 0.5, "no track inset");
            assertEquals(9, front.snappedLeftInset(), "the label 9 pt inside its segment");
            assertEquals(9, front.snappedRightInset(), "the label 9 pt inside its segment");
            assertEquals(15, iso.getFont().getSize());
            assertEquals(front.getFont(), iso.getFont(), "the selected label in the same weight");
            var indicator = (Region) segmented.lookup(".indicator");
            assertEquals(4, indicator.getBackground().getFills().getFirst().getInsets().getLeft());
        });
    }

    // The floating bar of UIToolbar splits its items at a spacer into capsules across the width, 28 pt inside its ends.
    // Compose keeps them in one pill.
    @FxTest
    public void spacerSplitsTheCapsulesOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var segmented = new SegmentedControl("Home", "Top", "Side");
                var spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                var icon = new IconButton(Icons.EDIT, () -> {
                });
                var toolbar = new FloatingToolbar(segmented, spacer, icon);
                layOut(platform, toolbar);
                var container = container(toolbar);
                var groups = toolbar.lookupAll(".group").stream().map(Region.class::cast).toList();
                assertEquals(2, groups.size(), platform.name());
                if (platform.isIos()) {
                    assertEquals(393, toolbar.getWidth(), "across the width");
                    assertTrue(container.getBackground() == null || container.getBackground().isEmpty(), "no pill behind the groups");
                    var left = Nodes.getSceneBounds(groups.get(0));
                    var right = Nodes.getSceneBounds(groups.get(1));
                    assertEquals(28, left.getMinX(), "the first capsule's start");
                    assertEquals(5 + segmented.getWidth() + 5, left.getWidth(), "the control 5 pt inside its ends");
                    assertEquals(left.getMinX() + 5, Nodes.getSceneBounds(segmented).getMinX());
                    assertEquals(48, left.getHeight());
                    assertEquals(48, right.getWidth());
                    assertEquals(48, right.getHeight());
                    assertEquals(393 - 28, right.getMaxX(), "the last capsule at the end");
                    assertEquals(right, Nodes.getSceneBounds(icon));
                    assertTrue(right.getMinX() - left.getMaxX() > 0, "a gap between them");
                    for (var group : groups) {
                        assertFalse(group.getBackground().isEmpty(), "a capsule of its own");
                    }

                    var behind = new Region();
                    behind.setPickOnBounds(true);
                    ((StackPane) toolbar.getScene().getRoot()).getChildren().addFirst(behind);
                    relayOut(toolbar);
                    var gap = (left.getMaxX() + right.getMinX()) / 2;
                    assertSame(behind, FakeTouch.tap(toolbar.getScene(), gap, left.getCenterY()), "a touch between the capsules reaches the content below");
                } else {
                    var pill = Nodes.getSceneBounds(container);
                    assertFalse(container.getBackground().isEmpty(), "one pill");
                    assertEquals(toolbar.prefWidth(-1), toolbar.getWidth(), "at its preferred width");
                    assertEquals(container.snappedLeftInset() + segmented.getWidth() + 48 + container.snappedRightInset(), pill.getWidth());
                    assertEquals(Nodes.getSceneBounds(segmented).getMaxX(), Nodes.getSceneBounds(icon).getMinX(), "the spacer at its preferred width");
                    for (var group : groups) {
                        assertTrue(group.getBackground() == null || group.getBackground().isEmpty(), "no capsules");
                    }
                }

                toolbar.getItems().remove(spacer);
                relayOut(toolbar);
                assertFalse(spacer.isMouseTransparent(), platform + " the spacer's own mouse transparency back");
                assertTrue(toolbar.lookupAll(".group").isEmpty(), platform + " no groups without a spacer");
                assertEquals(toolbar.prefWidth(-1), toolbar.getWidth(), platform + " one capsule at its preferred width");
                assertEquals(Nodes.getSceneBounds(toolbar).getCenterX(), 393 / 2.0, 0.5, platform + " centered");
                assertFalse(container.getBackground().isEmpty(), platform + " one capsule");
            });
        }
    }

    // only an empty region splits the groups, a control that grows stays in its capsule
    @FxTest
    public void growingControlIsNoSpacerOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var field = new TextField();
            HBox.setHgrow(field, Priority.ALWAYS);
            var icon = new IconButton(Icons.EDIT, () -> {
            });
            var toolbar = new FloatingToolbar(field, icon);
            layOut(MobileOs.IOS, toolbar);
            var container = container(toolbar);
            assertTrue(toolbar.lookupAll(".group").isEmpty(), "no groups");
            assertFalse(container.getBackground().isEmpty(), "one capsule");
            assertTrue(Nodes.getSceneBounds(container).contains(Nodes.getSceneBounds(field)), "the field inside it");
            assertFalse(field.isMouseTransparent());
        });
    }

    @FxTest
    public void itemsInAColumn() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var toolbar = toolbar(2);
                toolbar.setOrientation(Orientation.VERTICAL);
                layOut(platform, toolbar);
                var container = container(toolbar);
                double thickness = platform.isIos() ? 48 : 64;
                assertEquals(thickness, container.getWidth(), platform.name());
                assertEquals(container.snappedTopInset() + 2 * 48 + container.snappedBottomInset(), container.getHeight(), platform.name());
                var items = toolbar.getItems();
                for (int i = 0; i < items.size(); i++) {
                    var item = Nodes.getSceneBounds(items.get(i));
                    assertEquals(Nodes.getSceneBounds(container).getMinY() + container.snappedTopInset() + 48 * i, item.getMinY(), platform + " item " + i);
                    assertEquals(Nodes.getSceneBounds(container).getCenterX(), item.getCenterX(), 0.5, platform + " centered " + i);
                }
            });
        }
    }

    @FxTest
    public void fabAfterTheItems() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var orientation : Orientation.values()) {
                FxTestToolkit.runAndWait(() -> {
                    var toolbar = toolbar(3);
                    var fab = new FloatingActionButton(Icons.ADD, () -> {
                    });
                    toolbar.setFab(fab);
                    toolbar.setOrientation(orientation);
                    layOut(platform, toolbar);
                    String at = platform + " " + orientation;
                    assertTrue(toolbar.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("has-fab")), at);
                    double size = platform.isIos() ? 48 : 56;
                    assertEquals(size, fab.getWidth(), at);
                    assertEquals(size, fab.getHeight(), at);
                    var pill = Nodes.getSceneBounds(container(toolbar));
                    var button = Nodes.getSceneBounds(fab);
                    double across = platform.isIos() ? 48 : 80;
                    if (orientation == Orientation.HORIZONTAL) {
                        assertEquals(8, button.getMinX() - pill.getMaxX(), at + " the gap");
                        assertEquals(pill.getCenterY(), button.getCenterY(), 0.5, at);
                        assertEquals(pill.getWidth() + 8 + size, toolbar.getWidth(), at);
                        assertEquals(across, toolbar.getHeight(), at + " the collapsed FAB's size across");
                    } else {
                        assertEquals(8, button.getMinY() - pill.getMaxY(), at + " the gap");
                        assertEquals(pill.getCenterX(), button.getCenterX(), 0.5, at);
                        assertEquals(pill.getHeight() + 8 + size, toolbar.getHeight(), at);
                        assertEquals(across, toolbar.getWidth(), at + " the collapsed FAB's size across");
                    }
                });
            }
        }
    }

    // The pill narrows toward the FAB with its shadow and rim until it is gone, while a rectangle clips the items. The
    // FAB grows from the end of the toolbar, and the toolbar keeps its size.
    @FxTest
    public void collapsesIntoTheFab() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var toolbar = FxTestToolkit.runAndWait(() -> toolbar(3));
            var fab = FxTestToolkit.runAndWait(() -> new FloatingActionButton(Icons.ADD, () -> {
            }));
            FxTestToolkit.runAndWait(() -> toolbar.setFab(fab));
            FxTestToolkit.showScene(() -> {
                var root = new StackPane(toolbar);
                StackPane.setAlignment(toolbar, Pos.CENTER_RIGHT);
                var scene = new Scene(root, 393, 400);
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1));
                scene.getPreferences().setReducedMotion(false);
                return scene;
            }, 393, 400);
            FxTestToolkit.runAndWait(() -> {
                FxTestToolkit.waitForIdle();
                var container = container(toolbar);
                double expandedFab = fab.getWidth();
                double fabEnd = Nodes.getSceneBounds(fab).getMaxX();
                double pillWidth = container.getWidth();
                double pillEnd = Nodes.getSceneBounds(container).getMaxX();
                double firstItem = Nodes.getSceneBounds(toolbar.getItems().getFirst()).getMinX() - Nodes.getSceneBounds(container).getMinX();
                Bounds size = Nodes.getSceneBounds(toolbar);

                toolbar.setExpanded(false);
                FxTestToolkit.advance(Duration.millis(30));
                String at = platform.name();
                assertTrue(container.isVisible(), at + " on the way");
                assertTrue(container.getWidth() > 0 && container.getWidth() < pillWidth, at + " on the way: " + container.getWidth());
                assertEquals(1, container.getScaleX(), at + " not scaled");
                assertEquals(1, container.getOpacity(), at + " not faded");
                assertEquals(pillEnd, Nodes.getSceneBounds(container).getMaxX(), 0.5, at + " its end stays");
                assertEquals(firstItem, Nodes.getSceneBounds(toolbar.getItems().getFirst()).getMinX() - Nodes.getSceneBounds(container).getMinX(), 0.5, at + " the items from its start");
                assertNull(container.getClip(), at + " the pill unclipped");
                assertFalse(container.getBackground().isEmpty(), at + " its background");
                assertEquals(platform.isAndroid(), container.getEffect() != null, at + " its shadow");
                var itemsPane = (Region) toolbar.getItems().getFirst().getParent();
                assertInstanceOf(Rectangle.class, itemsPane.getClip(), at + " the items clipped");
                var clip = (Rectangle) itemsPane.getClip();
                assertEquals(0, clip.getArcWidth(), at + " by a plain rectangle");
                assertEquals(container.getWidth() - container.snappedLeftInset() - container.snappedRightInset(), clip.getWidth(), at);
                assertEquals(container.getHeight() - container.snappedTopInset() - container.snappedBottomInset(), clip.getHeight(), at);
                assertEquals(fabEnd, Nodes.getSceneBounds(fab).getMaxX(), 0.5, at + " the FAB's end stays");
                assertEquals(size, Nodes.getSceneBounds(toolbar), at + " the toolbar's size");
                FxTestToolkit.waitForIdle();
                assertFalse(container.isVisible(), at);
                assertTrue(fab.isVisible(), at);
                assertEquals(platform.isIos() ? expandedFab : 80, fab.getWidth(), at + " the FAB's size");
                assertEquals(fab.getWidth(), fab.getHeight(), at);
                assertEquals(fabEnd, Nodes.getSceneBounds(fab).getMaxX(), 0.5, at + " where the toolbar ends");
                assertEquals(size, Nodes.getSceneBounds(toolbar), at + " the toolbar's size");

                toolbar.setExpanded(true);
                FxTestToolkit.advance(Duration.millis(30));
                assertTrue(container.isVisible(), at + " on the way back");
                assertTrue(container.getWidth() > 0 && container.getWidth() < pillWidth, at + " on the way back: " + container.getWidth());
                FxTestToolkit.waitForIdle();
                assertEquals(pillWidth, container.getWidth(), at);
                assertNull(toolbar.getItems().getFirst().getParent().getClip(), at + " unclipped at rest");
                assertEquals(expandedFab, fab.getWidth(), at);
                assertEquals(8, Nodes.getSceneBounds(fab).getMinX() - Nodes.getSceneBounds(container).getMaxX(), 0.5, at);
            });
        }
    }

    @FxTest
    public void collapsedWithoutAFabKeepsTheItems() {
        FxTestToolkit.runAndWait(() -> {
            var toolbar = toolbar(3);
            toolbar.setExpanded(false);
            layOut(MobileOs.ANDROID, toolbar);
            var container = container(toolbar);
            assertTrue(container.isVisible());
            assertEquals(1, container.getScaleX());
            assertEquals(container.getWidth(), toolbar.getWidth());
        });
    }

    @FxTest
    public void relaysOutAsItemsChange() {
        FxTestToolkit.runAndWait(() -> {
            var toolbar = toolbar(2);
            var fab = new FloatingActionButton(Icons.ADD, () -> {
            });
            toolbar.setFab(fab);
            layOut(MobileOs.ANDROID, toolbar);
            var container = container(toolbar);
            double width = container.getWidth();
            var added = new IconButton(Icons.SHARE, () -> {
            });
            toolbar.getItems().add(1, added);
            relayOut(toolbar);
            assertEquals(width + 48, container.getWidth());
            assertEquals(Nodes.getSceneBounds(toolbar.getItems().get(0)).getMaxX(), Nodes.getSceneBounds(added).getMinX(), "in the list's order");
            assertEquals(8, Nodes.getSceneBounds(fab).getMinX() - Nodes.getSceneBounds(container).getMaxX(), 0.5);

            toolbar.getItems().remove(0);
            relayOut(toolbar);
            assertEquals(width, container.getWidth());
            assertNull(toolbar.getItems().stream().filter(item -> item.getParent().getParent() != container).findAny().orElse(null));
            assertEquals(Nodes.getSceneBounds(container).getMinX() + container.snappedLeftInset(), Nodes.getSceneBounds(added).getMinX());
        });
    }

    // The capsules of UIToolbar are 28 pt above the bottom of the screen, inside the safe area of 34 pt. The toolbar in
    // Compose is 16 dp above the safe area.
    @FxTest
    public void bottomOffsetInTheSafeArea() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var page = new Page("Notes");
                var toolbar = toolbar(3);
                page.setFloatingToolbar(toolbar);
                page.setExtendsUnderSystemBars(true);
                page.setTabBarVisible(false);
                var shell = new Shell();
                shell.addTab("One", Icons.CHECK, page);
                var scene = new Scene(new MobileRoot(shell), 393, 800);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                shell.safeAreaProperty().set(new Insets(47, 0, 34, 0));
                for (int i = 0; i < 2; i++) {
                    MobileRoot.of(shell).applyCss();
                    MobileRoot.of(shell).resize(393, 800);
                    MobileRoot.of(shell).layout();
                }
                double above = platform.isIos() ? 28 : 16 + 34;
                assertEquals(above, 800 - Nodes.getSceneBounds(container(toolbar)).getMaxY(), 0.5, platform.name());
            });
        }
    }

    private static FloatingToolbar toolbar(int items) {
        var toolbar = new FloatingToolbar();
        Icons[] icons = {Icons.EDIT, Icons.DELETE, Icons.FILTER, Icons.SORT};
        for (int i = 0; i < items; i++) {
            toolbar.getItems().add(new IconButton(icons[i], () -> {
            }));
        }
        return toolbar;
    }

    private static Region container(FloatingToolbar toolbar) {
        return (Region) toolbar.lookup(".container");
    }

    private static void layOut(MobileOs platform, FloatingToolbar toolbar) {
        var root = new StackPane(toolbar);
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1));
        relayOut(toolbar);
    }

    // the first pass creates the skin
    private static void relayOut(FloatingToolbar toolbar) {
        var root = toolbar.getScene().getRoot();
        root.applyCss();
        root.applyCss();
        root.layout();
    }

}
