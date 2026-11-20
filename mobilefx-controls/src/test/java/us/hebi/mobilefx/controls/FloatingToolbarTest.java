package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The items side by side or stacked in the pill at the theme's thickness, the FAB 8 dp after them, collapsing into
 * the FAB, which grows to Compose's 80 dp on Android, and back, and a relayout as items come and go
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
                    assertSame(container, items.get(i).getParent(), platform.name());
                    var item = inScene(items.get(i));
                    assertEquals(inScene(container).getMinX() + container.snappedLeftInset() + 48 * i, item.getMinX(), platform + " item " + i);
                    assertEquals(48, item.getWidth(), platform + " item " + i);
                    assertEquals(inScene(container).getCenterY(), item.getCenterY(), 0.5, platform + " centered " + i);
                }
            });
        }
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
                    var item = inScene(items.get(i));
                    assertEquals(inScene(container).getMinY() + container.snappedTopInset() + 48 * i, item.getMinY(), platform + " item " + i);
                    assertEquals(inScene(container).getCenterX(), item.getCenterX(), 0.5, platform + " centered " + i);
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
                    toolbar.setFloatingActionButton(fab);
                    toolbar.setOrientation(orientation);
                    layOut(platform, toolbar);
                    String at = platform + " " + orientation;
                    assertTrue(toolbar.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("has-fab")), at);
                    double size = platform == MobileOs.IOS ? 48 : 56;
                    assertEquals(size, fab.getWidth(), at);
                    assertEquals(size, fab.getHeight(), at);
                    var pill = inScene(container(toolbar));
                    var button = inScene(fab);
                    if (orientation == Orientation.HORIZONTAL) {
                        assertEquals(8, button.getMinX() - pill.getMaxX(), at + " the gap");
                        assertEquals(pill.getCenterY(), button.getCenterY(), 0.5, at);
                        assertEquals(pill.getWidth() + 8 + size, toolbar.getWidth(), at);
                    } else {
                        assertEquals(8, button.getMinY() - pill.getMaxY(), at + " the gap");
                        assertEquals(pill.getCenterX(), button.getCenterX(), 0.5, at);
                        assertEquals(pill.getHeight() + 8 + size, toolbar.getHeight(), at);
                    }
                });
            }
        }
    }

    // the pill scales and fades into the FAB and is gone at rest, the FAB stays where the toolbar ends
    @FxTest
    public void collapsesIntoTheFab() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var toolbar = FxTester.runAndWait(() -> toolbar(3));
            var fab = FxTester.runAndWait(() -> new FloatingActionButton(Icons.ADD, () -> {
            }));
            FxTester.runAndWait(() -> toolbar.setFloatingActionButton(fab));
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
                double fabEnd = inScene(fab).getMaxX();

                toolbar.setExpanded(false);
                FxTester.advance(Duration.millis(30));
                String at = platform.name();
                assertTrue(container.isVisible(), at + " on the way");
                assertTrue(container.getScaleX() > 0 && container.getScaleX() < 1, at + " on the way: " + container.getScaleX());
                assertEquals(inScene(fab).getMinX() - 8, inScene(container).getMaxX(), 0.5, at + " its end at the FAB");
                FxTester.finishTransitions();
                assertFalse(container.isVisible(), at);
                assertTrue(fab.isVisible(), at);
                assertEquals(platform == MobileOs.IOS ? expandedFab : 80, fab.getWidth(), at + " the FAB's size");
                assertEquals(fab.getWidth(), fab.getHeight(), at);
                assertEquals(fabEnd, inScene(fab).getMaxX(), 0.5, at + " where the toolbar ends");

                toolbar.setExpanded(true);
                FxTester.advance(Duration.millis(30));
                assertTrue(container.isVisible(), at + " on the way back");
                FxTester.finishTransitions();
                assertEquals(1, container.getScaleX(), at);
                assertEquals(1, container.getOpacity(), at);
                assertEquals(expandedFab, fab.getWidth(), at);
                assertEquals(8, inScene(fab).getMinX() - inScene(container).getMaxX(), 0.5, at);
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
            toolbar.setFloatingActionButton(fab);
            layOut(MobileOs.ANDROID, toolbar);
            var container = container(toolbar);
            double width = container.getWidth();
            var added = new IconButton(Icons.SHARE, () -> {
            });
            toolbar.getItems().add(1, added);
            relayOut(toolbar);
            assertEquals(width + 48, container.getWidth());
            assertEquals(inScene(toolbar.getItems().get(0)).getMaxX(), inScene(added).getMinX(), "in the list's order");
            assertEquals(8, inScene(fab).getMinX() - inScene(container).getMaxX(), 0.5);

            toolbar.getItems().remove(0);
            relayOut(toolbar);
            assertEquals(width, container.getWidth());
            assertNull(toolbar.getItems().stream().filter(item -> item.getParent() != container).findAny().orElse(null));
            assertEquals(inScene(container).getMinX() + container.snappedLeftInset(), inScene(added).getMinX());
        });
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

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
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
