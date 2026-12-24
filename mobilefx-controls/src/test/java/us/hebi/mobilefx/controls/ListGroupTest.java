package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ListGroup: the rows know if they are first or last, also after changes and inside a SwipeRow. The outer corners and
 * the gaps of the platform depend on it. A press anywhere on a row reaches the row, and on Android its corners morph
 * while it is pressed or selected. The header only shows with a text, and the first group in a list has the same space
 * above its header as the next ones.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public class ListGroupTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void firstAndLast() {
        var one = row("One");
        var two = row("Two");
        var three = row("Three");
        var group = new ListGroup("Group", one);
        assertPositions(group, "both");

        group.getRows().add(two);
        assertPositions(group, "first", "last");

        group.getRows().add(three);
        assertPositions(group, "first", "none", "last");

        group.getRows().remove(two);
        assertPositions(group, "first", "last");
        assertPosition(two, "none");

        group.getRows().remove(three);
        assertPositions(group, "both");
        assertPosition(three, "none");

        group.getRows().addFirst(three);
        assertPositions(group, "first", "last");
        assertEquals(List.of(three, one), group.getRows());
    }

    @FxTest
    public void header() {
        var group = new ListGroup();
        var header = (ListSection) group.lookup(".list-header");
        assertNull(group.getHeader());
        assertFalse(header.isVisible());
        assertFalse(header.isManaged());

        group.setHeader("Look");
        assertTrue(header.isVisible());
        assertTrue(header.isManaged());
        assertEquals("Look", header.getText());

        group.setHeader("");
        assertFalse(header.isVisible());
        assertFalse(header.isManaged());

        assertEquals(List.of("list-header", "rows", "list-footer"), group.getChildrenUnmodifiable().stream()
                .map(node -> node.getStyleClass().getLast()).toList());
        assertTrue(new ListGroup("Motion").lookup(".list-header").isVisible());
    }

    // The footer under the rows only shows if it has a text. The text wraps at the margin of the header.
    @FxTest
    public void footer() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var group = new ListGroup("Developer", row("Test pages"));
            var footer = (Label) group.lookup(".list-footer");
            assertFalse(footer.isManaged());

            group.setFooter("Single-behavior pages that the automated tests open. Some look bare on purpose.");
            layOut(platform, group);
            assertTrue(footer.isVisible());
            assertTrue(footer.isManaged());
            assertTrue(footer.isWrapText());
            assertTrue(footer.getStyleClass().contains(TextRole.FOOTNOTE.getStyleClass()));
            assertEquals(bottom(group.getRows().getLast()), top(footer), 0.5, platform.name());
            assertEquals(6, footer.getPadding().getTop(), 0.5, platform.name());
            assertEquals(16, footer.getPadding().getLeft(), 0.5, platform.name());
            assertEquals(16, footer.getPadding().getRight(), 0.5, platform.name());

            group.footerProperty().set("");
            assertFalse(footer.isManaged());
        }
    }

    // The first header has the same space above it as a header after another group. Android 16 also has that space
    // below a bar. A group after a different node counts as a first one.
    @FxTest
    public void firstHeaderHasTheSameSpaceAsTheOthers() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var first = new ListGroup("First", row("One"));
            var second = new ListGroup("Second", row("Two"));
            var after = new ListGroup("After", row("Three"));
            var list = new VBox(first, second, new Label("Between"), after);
            layOut(platform, list);
            assertTrue(first.getPseudoClassStates().contains(FIRST), platform.name());
            assertFalse(second.getPseudoClassStates().contains(FIRST), platform.name());
            assertTrue(after.getPseudoClassStates().contains(FIRST), platform + " after another node");
            double above = top(first.lookup(".list-header")) - top(list);
            double between = top(second.lookup(".list-header")) - bottom(first.getRows().getLast());
            assertEquals(isIos(platform) ? 24 : 16, between, 0.5, platform.name());
            assertEquals(between, above, 0.5, platform.name());
            list.getChildren().remove(first);
            assertTrue(second.getPseudoClassStates().contains(FIRST), platform + " once it is the first");
        }
    }

    // iOS's rows without a gap on one card with 26 pt corners, Compose's 16 dp outer and 4 dp inner corners 2 dp apart
    @FxTest
    public void corners() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform.isIos();
            var first = row("First");
            var middle = row("Middle");
            var last = row("Last");
            var group = new ListGroup("Group", first, middle, last);
            layOut(platform, group);
            if (ios) {
                assertCorners((Region) group.lookup(".rows"), 26, 26, platform);
                for (var row : List.of(first, middle, last)) {
                    assertTrue(row.getBackground().getFills().stream().allMatch(fill -> Color.TRANSPARENT.equals(fill.getFill())),
                            "only a press or a selection fills a row on " + platform);
                }
            } else {
                assertCorners(first, 16, 4, platform);
                assertCorners(middle, 4, 4, platform);
                assertCorners(last, 4, 16, platform);
            }
            assertEquals(16, first.localToScene(0, 0).getX(), 0.5, platform.name());
            assertEquals(393 - 16, first.localToScene(first.getWidth(), 0).getX(), 0.5, platform.name());
            assertEquals(ios ? 0 : 2, middle.getBoundsInParent().getMinY() - first.getBoundsInParent().getMaxY(), 0.5, platform.name());
            assertEquals(ios, first.lookup(".divider").isVisible(), platform.name() + " between rows on iOS only");
            assertFalse(last.lookup(".divider").isVisible(), platform.name() + " none under the last row");
        }
    }

    // Rows inside a SwipeRow also need the corners of the group. They keep an opaque fill, because the row has to cover
    // the swipe actions.
    @FxTest
    public void cornersOfRowsInSwipeRows() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var first = row("First");
            var middle = row("Middle");
            var last = row("Last");
            layOut(platform, new ListGroup("Group", new SwipeRow(first), new SwipeRow(middle), new SwipeRow(last)));
            for (var row : List.of(first, middle, last)) {
                assertTrue(row.getBackground().getFills().stream().noneMatch(fill -> Color.TRANSPARENT.equals(fill.getFill())),
                        "a row covers its swipe actions on " + platform);
            }
            if (platform.isIos()) {
                assertCorners(first, 26, 0, platform);
                assertCorners(middle, 0, 0, platform);
                assertCorners(last, 0, 26, platform);
                assertTrue(first.lookup(".divider").isVisible(), platform.name() + " between rows");
            } else {
                assertCorners(first, 16, 4, platform);
                assertCorners(middle, 4, 4, platform);
                assertCorners(last, 4, 16, platform);
            }
            assertFalse(last.lookup(".divider").isVisible(), platform.name() + " none under the last row");
        }
    }

    // The actions of an open first or last row must not paint over the rounded corner. A closed row clips with a plain
    // rectangle, which does not need a mask.
    @FxTest
    public void swipeActionsTakeTheCardsCornersOnlyWhileTheyShow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var first = row("First");
            var swipe = new SwipeRow(first).addAction(null, "Delete", () -> {}, ActionStyle.DESTRUCTIVE);
            layOut(platform, new ListGroup("Group", swipe, new SwipeRow(row("Last"))));
            assertInstanceOf(Rectangle.class, swipe.getClip(), platform.name() + " at rest");
            first.setTranslateX(-80);
            var clip = assertInstanceOf(Region.class, swipe.getClip(), platform.name() + " open");
            assertEquals(first.getBackground().getFills().get(0).getRadii(), clip.getBackground().getFills().get(0).getRadii(), platform.name());
            assertEquals(swipe.getWidth(), clip.getWidth(), platform.name());
            assertEquals(swipe.getHeight(), clip.getHeight(), platform.name());
            first.setTranslateX(0);
            assertInstanceOf(Rectangle.class, swipe.getClip(), platform.name() + " closed");
        }
    }

    // an open row that becomes the first one after the row above is removed gets the corners of the card without moving
    @FxTest
    public void openSwipeRowTakesTheCornersOfItsNewPlace() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var above = new SwipeRow(row("Above"));
            var second = row("Second");
            var swipe = new SwipeRow(second).addAction(null, "Delete", () -> {}, ActionStyle.DESTRUCTIVE);
            var group = new ListGroup("Group", above, swipe, new SwipeRow(row("Last")));
            layOut(platform, group);
            second.setTranslateX(-80);
            group.getRows().remove(above);
            group.applyCss();
            group.layout();
            var clip = assertInstanceOf(Region.class, swipe.getClip(), platform.name());
            assertEquals(second.getBackground().getFills().get(0).getRadii(), clip.getBackground().getFills().get(0).getRadii(), platform.name());
        }
    }

    // a press on the empty part of a row on iOS's card goes to the row, not to the card behind it
    @FxTest
    public void iosRowTakesAPressOnItsEmptyPart() throws Exception {
        var row = row("Title");
        int[] actions = {0};
        row.setOnAction(event -> actions[0]++);
        var group = new ListGroup("Group", row);
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new MobileRoot(group), 393, 400);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return created;
        }, 393, 400);
        FxTestToolkit.waitForIdle();
        var at = row.localToScene(row.getWidth() - 24, row.getHeight() / 2);
        var picked = FakeTouch.tap(scene, at.getX(), at.getY());
        assertTrue(isInside(picked, row), "picked " + picked);
        assertEquals(1, actions[0]);
    }

    // Like the segmented list item in Compose: all corners change to CornerLarge while the row is pressed or selected,
    // animated with FastSpatial. The clip of the ripple follows.
    @FxTest
    public void androidPressedAndSelectedCornersMorph() throws Exception {
        var first = row("First");
        var middle = row("Middle");
        var last = row("Last");
        first.setOnAction(event -> {
        });
        var group = new ListGroup("Group", first, middle, last);
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new MobileRoot(group), 393, 400);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return created;
        }, 393, 400);
        MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL);
        MotionScenes.setAndroidMotion(scene, MobileTheme.AndroidMotion.STANDARD);
        FxTestToolkit.waitForIdle();
        assertCorners(first, 16, 4, MobileOs.ANDROID);

        first.fireEvent(mouse(first, MouseEvent.MOUSE_PRESSED));
        FxTestToolkit.advance(Duration.millis(50));
        double bottom = bottomRadius(first);
        assertTrue(bottom > 4 && bottom < 16, "on its way: " + bottom);
        assertEquals(bottom, rippleBottomRadius(first), 1e-6, "the ripple's clip follows");
        FxTestToolkit.waitForIdle();
        assertCorners(first, 16, 16, MobileOs.ANDROID);
        assertEquals(16, rippleBottomRadius(first), 1e-6);

        first.fireEvent(mouse(first, MouseEvent.MOUSE_RELEASED));
        FxTestToolkit.advance(Duration.millis(50));
        bottom = bottomRadius(first);
        assertTrue(bottom > 4 && bottom < 16, "on its way back: " + bottom);
        FxTestToolkit.waitForIdle();
        assertCorners(first, 16, 4, MobileOs.ANDROID);
        assertEquals(4, rippleBottomRadius(first), 1e-6);

        middle.setSelected(true);
        FxTestToolkit.waitForIdle();
        assertCorners(middle, 16, 16, MobileOs.ANDROID);
        middle.setSelected(false);
        FxTestToolkit.waitForIdle();
        assertCorners(middle, 4, 4, MobileOs.ANDROID);
    }

    private static double bottomRadius(Region row) {
        return row.getBackground().getFills().getFirst().getRadii().getBottomLeftHorizontalRadius();
    }

    // the arc of a plain rectangle if the corners are even, or the fill of a region if the corners differ
    private static double rippleBottomRadius(Region row) {
        var clip = row.lookup(".ripple").getClip();
        return clip instanceof Rectangle rectangle ? rectangle.getArcWidth() / 2 : bottomRadius((Region) clip);
    }

    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var scene = node.localToScene(10, 10);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static void layOut(MobileOs platform, Region group) {
        var root = new StackPane(group);
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

    private static void assertCorners(Region row, double top, double bottom, MobileOs platform) {
        CornerRadii radii = row.getBackground().getFills().getFirst().getRadii();
        assertEquals(top, radii.getTopLeftHorizontalRadius(), platform + " " + row);
        assertEquals(top, radii.getTopRightHorizontalRadius(), platform + " " + row);
        assertEquals(bottom, radii.getBottomLeftHorizontalRadius(), platform + " " + row);
        assertEquals(bottom, radii.getBottomRightHorizontalRadius(), platform + " " + row);
    }

    private static void assertPositions(ListGroup group, String... places) {
        assertEquals(places.length, group.getRows().size());
        for (int i = 0; i < places.length; i++) {
            assertPosition(group.getRows().get(i), places[i]);
        }
    }

    // first, last, both or none
    private static void assertPosition(Node row, String place) {
        boolean first = row.getPseudoClassStates().contains(FIRST);
        boolean last = row.getPseudoClassStates().contains(LAST);
        assertEquals(place, first && last ? "both" : first ? "first" : last ? "last" : "none", row.toString());
    }

    private static boolean isInside(Node node, Node ancestor) {
        for (Node inside = node; inside != null; inside = inside.getParent()) {
            if (inside == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIos(MobileOs platform) {
        return platform.isIos();
    }

    private static double top(Node node) {
        return Nodes.getSceneBounds(node).getMinY();
    }

    private static double bottom(Node node) {
        return Nodes.getSceneBounds(node).getMaxY();
    }

    private static ListItem row(String title) {
        var row = new ListItem();
        row.setTitle(title);
        return row;
    }

    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");

}
