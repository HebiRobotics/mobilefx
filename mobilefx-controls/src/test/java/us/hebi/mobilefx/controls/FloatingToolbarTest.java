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
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The items side by side or stacked in the pill at the theme's thickness, the FAB 8 dp after them, the pill narrowing
 * into the FAB, which grows to Compose's 80 dp on Android, and back, a control 5 pt inside the iOS capsule's end and a
 * relayout as items come and go
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class FloatingToolbarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void itemsInARow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var toolbar = toolbar(3);
                layOut(platform, toolbar);
                var container = container(toolbar);
                double thickness = platform == MobileOs.IOS ? 48 : 64;
                assertEquals(thickness, container.getHeight(), platform.name());
                assertEquals(container.snappedLeftInset() + 3 * 48 + container.snappedRightInset(), container.getWidth(), platform.name());
                var items = toolbar.getItems();
                for (int i = 0; i < items.size(); i++) {
                    assertSame(container, items.get(i).getParent().getParent(), platform.name());
                    var item = Nodes.sceneBounds(items.get(i));
                    assertEquals(Nodes.sceneBounds(container).getMinX() + container.snappedLeftInset() + 48 * i, item.getMinX(), platform + " item " + i);
                    assertEquals(48, item.getWidth(), platform + " item " + i);
                    assertEquals(Nodes.sceneBounds(container).getCenterY(), item.getCenterY(), 0.5, platform + " centered " + i);
                }
            });
        }
    }

    // UIToolbar's segmented control 5 pt inside its capsule, the icon item after it at its end
    @FxTest
    public void controlInsideTheCapsuleOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var segmented = new SegmentedControl("Home", "Top", "Side");
                var icon = new IconButton(Icons.EDIT, () -> {
                });
                var toolbar = new FloatingToolbar(segmented, icon);
                layOut(platform, toolbar);
                var container = container(toolbar);
                double inset = platform == MobileOs.IOS ? 5 : container.snappedLeftInset();
                var pill = Nodes.sceneBounds(container);
                var control = Nodes.sceneBounds(segmented);
                var item = Nodes.sceneBounds(icon);
                assertEquals(inset, control.getMinX() - pill.getMinX(), platform + " the control's start");
                assertEquals(item.getMinX(), control.getMaxX(), platform + " the icon right after it");
                assertEquals(48, item.getWidth(), platform + " the icon's size");
                assertEquals(container.snappedRightInset(), pill.getMaxX() - item.getMaxX(), platform + " the icon at the end");
                assertEquals(inset + segmented.getWidth() + 48 + container.snappedRightInset(), container.getWidth(), platform.name());

                toolbar.getItems().setAll(icon, segmented);
                relayOut(toolbar);
                double endInset = platform == MobileOs.IOS ? 5 : container.snappedRightInset();
                assertEquals(container.snappedLeftInset(), Nodes.sceneBounds(icon).getMinX() - Nodes.sceneBounds(container).getMinX(), platform + " the icon at the start");
                assertEquals(endInset, Nodes.sceneBounds(container).getMaxX() - Nodes.sceneBounds(segmented).getMaxX(), platform + " the control's end");
            });
        }
    }

    // UIToolbar's segmented control at the capsule's 48 pt with a full radius, Compose's keeps its own
    @FxTest
    public void segmentedControlAtTheItemHeightOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var segmented = new SegmentedControl("Home", "Top", "Side");
                var toolbar = new FloatingToolbar(segmented);
                layOut(platform, toolbar);
                if (platform == MobileOs.IOS) {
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

    // UIToolbar's segments edge to edge, the widest label in 15 pt Regular plus 9 pt on each side, the selection 4 pt
    // inside its segment
    @FxTest
    public void segmentsEdgeToEdgeOnIos() {
        FxTester.runAndWait(() -> {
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

    // UIToolbar's floating bar splits its items at a spacer into capsules across the width, 28 pt inside its ends,
    // Compose's keeps the one pill
    @FxTest
    public void spacerSplitsTheCapsulesOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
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
                if (platform == MobileOs.IOS) {
                    assertEquals(393, toolbar.getWidth(), "across the width");
                    assertTrue(container.getBackground() == null || container.getBackground().isEmpty(), "no pill behind the groups");
                    var left = Nodes.sceneBounds(groups.get(0));
                    var right = Nodes.sceneBounds(groups.get(1));
                    assertEquals(28, left.getMinX(), "the first capsule's start");
                    assertEquals(5 + segmented.getWidth() + 5, left.getWidth(), "the control 5 pt inside its ends");
                    assertEquals(left.getMinX() + 5, Nodes.sceneBounds(segmented).getMinX());
                    assertEquals(48, left.getHeight());
                    assertEquals(48, right.getWidth());
                    assertEquals(48, right.getHeight());
                    assertEquals(393 - 28, right.getMaxX(), "the last capsule at the end");
                    assertEquals(right, Nodes.sceneBounds(icon));
                    assertTrue(right.getMinX() - left.getMaxX() > 0, "a gap between them");
                    for (var group : groups) {
                        assertFalse(group.getBackground().isEmpty(), "a capsule of its own");
                    }

                    var behind = new Region();
                    behind.setPickOnBounds(true);
                    ((StackPane) toolbar.getScene().getRoot()).getChildren().addFirst(behind);
                    relayOut(toolbar);
                    var gap = (left.getMaxX() + right.getMinX()) / 2;
                    assertSame(behind, Touch.tap(toolbar.getScene(), gap, left.getCenterY()), "a touch between the capsules reaches the content below");
                } else {
                    var pill = Nodes.sceneBounds(container);
                    assertFalse(container.getBackground().isEmpty(), "one pill");
                    assertEquals(toolbar.prefWidth(-1), toolbar.getWidth(), "at its preferred width");
                    assertEquals(container.snappedLeftInset() + segmented.getWidth() + 48 + container.snappedRightInset(), pill.getWidth());
                    assertEquals(Nodes.sceneBounds(segmented).getMaxX(), Nodes.sceneBounds(icon).getMinX(), "the spacer at its preferred width");
                    for (var group : groups) {
                        assertTrue(group.getBackground() == null || group.getBackground().isEmpty(), "no capsules");
                    }
                }

                toolbar.getItems().remove(spacer);
                relayOut(toolbar);
                assertFalse(spacer.isMouseTransparent(), platform + " the spacer's own mouse transparency back");
                assertTrue(toolbar.lookupAll(".group").isEmpty(), platform + " no groups without a spacer");
                assertEquals(toolbar.prefWidth(-1), toolbar.getWidth(), platform + " one capsule at its preferred width");
                assertEquals(Nodes.sceneBounds(toolbar).getCenterX(), 393 / 2.0, 0.5, platform + " centered");
                assertFalse(container.getBackground().isEmpty(), platform + " one capsule");
            });
        }
    }

    // only an empty region splits the groups, a control that grows stays in its capsule
    @FxTest
    public void growingControlIsNoSpacerOnIos() {
        FxTester.runAndWait(() -> {
            var field = new TextField();
            HBox.setHgrow(field, Priority.ALWAYS);
            var icon = new IconButton(Icons.EDIT, () -> {
            });
            var toolbar = new FloatingToolbar(field, icon);
            layOut(MobileOs.IOS, toolbar);
            var container = container(toolbar);
            assertTrue(toolbar.lookupAll(".group").isEmpty(), "no groups");
            assertFalse(container.getBackground().isEmpty(), "one capsule");
            assertTrue(Nodes.sceneBounds(container).contains(Nodes.sceneBounds(field)), "the field inside it");
            assertFalse(field.isMouseTransparent());
        });
    }

    @FxTest
    public void itemsInAColumn() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var toolbar = toolbar(2);
                toolbar.setOrientation(Orientation.VERTICAL);
                layOut(platform, toolbar);
                var container = container(toolbar);
                double thickness = platform == MobileOs.IOS ? 48 : 64;
                assertEquals(thickness, container.getWidth(), platform.name());
                assertEquals(container.snappedTopInset() + 2 * 48 + container.snappedBottomInset(), container.getHeight(), platform.name());
                var items = toolbar.getItems();
                for (int i = 0; i < items.size(); i++) {
                    var item = Nodes.sceneBounds(items.get(i));
                    assertEquals(Nodes.sceneBounds(container).getMinY() + container.snappedTopInset() + 48 * i, item.getMinY(), platform + " item " + i);
                    assertEquals(Nodes.sceneBounds(container).getCenterX(), item.getCenterX(), 0.5, platform + " centered " + i);
                }
            });
        }
    }

    @FxTest
    public void fabAfterTheItems() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            for (var orientation : Orientation.values()) {
                FxTester.runAndWait(() -> {
                    var toolbar = toolbar(3);
                    var fab = new FloatingActionButton(Icons.ADD, () -> {
                    });
                    toolbar.setFab(fab);
                    toolbar.setOrientation(orientation);
                    layOut(platform, toolbar);
                    String at = platform + " " + orientation;
                    assertTrue(toolbar.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("has-fab")), at);
                    double size = platform == MobileOs.IOS ? 48 : 56;
                    assertEquals(size, fab.getWidth(), at);
                    assertEquals(size, fab.getHeight(), at);
                    var pill = Nodes.sceneBounds(container(toolbar));
                    var button = Nodes.sceneBounds(fab);
                    double across = platform == MobileOs.IOS ? 48 : 80;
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

    // the pill narrows toward the FAB with its shadow and rim, the items clipped by a rectangle, and is gone at rest,
    // the FAB grows from where the toolbar ends and the toolbar keeps its size
    @FxTest
    public void collapsesIntoTheFab() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var toolbar = FxTester.runAndWait(() -> toolbar(3));
            var fab = FxTester.runAndWait(() -> new FloatingActionButton(Icons.ADD, () -> {
            }));
            FxTester.runAndWait(() -> toolbar.setFab(fab));
            FxTester.showScene(() -> {
                var root = new StackPane(toolbar);
                StackPane.setAlignment(toolbar, Pos.CENTER_RIGHT);
                var scene = new Scene(root, 393, 400);
                scene.setUserAgentStylesheet(FontScaleSheet.of(platform, 1));
                scene.getPreferences().setReducedMotion(false);
                return scene;
            }, 393, 400);
            FxTester.runAndWait(() -> {
                FxTester.finishTransitions();
                var container = container(toolbar);
                double expandedFab = fab.getWidth();
                double fabEnd = Nodes.sceneBounds(fab).getMaxX();
                double pillWidth = container.getWidth();
                double pillEnd = Nodes.sceneBounds(container).getMaxX();
                double firstItem = Nodes.sceneBounds(toolbar.getItems().getFirst()).getMinX() - Nodes.sceneBounds(container).getMinX();
                Bounds size = Nodes.sceneBounds(toolbar);

                toolbar.setExpanded(false);
                FxTester.advance(Duration.millis(30));
                String at = platform.name();
                assertTrue(container.isVisible(), at + " on the way");
                assertTrue(container.getWidth() > 0 && container.getWidth() < pillWidth, at + " on the way: " + container.getWidth());
                assertEquals(1, container.getScaleX(), at + " not scaled");
                assertEquals(1, container.getOpacity(), at + " not faded");
                assertEquals(pillEnd, Nodes.sceneBounds(container).getMaxX(), 0.5, at + " its end stays");
                assertEquals(firstItem, Nodes.sceneBounds(toolbar.getItems().getFirst()).getMinX() - Nodes.sceneBounds(container).getMinX(), 0.5, at + " the items from its start");
                assertNull(container.getClip(), at + " the pill unclipped");
                assertFalse(container.getBackground().isEmpty(), at + " its background");
                assertEquals(platform == MobileOs.ANDROID, container.getEffect() != null, at + " its shadow");
                var itemsPane = (Region) toolbar.getItems().getFirst().getParent();
                assertInstanceOf(Rectangle.class, itemsPane.getClip(), at + " the items clipped");
                var clip = (Rectangle) itemsPane.getClip();
                assertEquals(0, clip.getArcWidth(), at + " by a plain rectangle");
                assertEquals(container.getWidth() - container.snappedLeftInset() - container.snappedRightInset(), clip.getWidth(), at);
                assertEquals(container.getHeight() - container.snappedTopInset() - container.snappedBottomInset(), clip.getHeight(), at);
                assertEquals(fabEnd, Nodes.sceneBounds(fab).getMaxX(), 0.5, at + " the FAB's end stays");
                assertEquals(size, Nodes.sceneBounds(toolbar), at + " the toolbar's size");
                FxTester.finishTransitions();
                assertFalse(container.isVisible(), at);
                assertTrue(fab.isVisible(), at);
                assertEquals(platform == MobileOs.IOS ? expandedFab : 80, fab.getWidth(), at + " the FAB's size");
                assertEquals(fab.getWidth(), fab.getHeight(), at);
                assertEquals(fabEnd, Nodes.sceneBounds(fab).getMaxX(), 0.5, at + " where the toolbar ends");
                assertEquals(size, Nodes.sceneBounds(toolbar), at + " the toolbar's size");

                toolbar.setExpanded(true);
                FxTester.advance(Duration.millis(30));
                assertTrue(container.isVisible(), at + " on the way back");
                assertTrue(container.getWidth() > 0 && container.getWidth() < pillWidth, at + " on the way back: " + container.getWidth());
                FxTester.finishTransitions();
                assertEquals(pillWidth, container.getWidth(), at);
                assertNull(toolbar.getItems().getFirst().getParent().getClip(), at + " unclipped at rest");
                assertEquals(expandedFab, fab.getWidth(), at);
                assertEquals(8, Nodes.sceneBounds(fab).getMinX() - Nodes.sceneBounds(container).getMaxX(), 0.5, at);
            });
        }
    }

    @FxTest
    public void collapsedWithoutAFabKeepsTheItems() {
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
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
            assertEquals(Nodes.sceneBounds(toolbar.getItems().get(0)).getMaxX(), Nodes.sceneBounds(added).getMinX(), "in the list's order");
            assertEquals(8, Nodes.sceneBounds(fab).getMinX() - Nodes.sceneBounds(container).getMaxX(), 0.5);

            toolbar.getItems().remove(0);
            relayOut(toolbar);
            assertEquals(width, container.getWidth());
            assertNull(toolbar.getItems().stream().filter(item -> item.getParent().getParent() != container).findAny().orElse(null));
            assertEquals(Nodes.sceneBounds(container).getMinX() + container.snappedLeftInset(), Nodes.sceneBounds(added).getMinX());
        });
    }

    // UIToolbar's capsules sit 28 pt above the screen's bottom with a 34 pt safe area, Compose's 16 dp above it
    @FxTest
    public void bottomOffsetInTheSafeArea() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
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
                double above = platform == MobileOs.IOS ? 28 : 16 + 34;
                assertEquals(above, 800 - Nodes.sceneBounds(container(toolbar)).getMaxY(), 0.5, platform.name());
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
        scene.setUserAgentStylesheet(FontScaleSheet.of(platform, 1));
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
