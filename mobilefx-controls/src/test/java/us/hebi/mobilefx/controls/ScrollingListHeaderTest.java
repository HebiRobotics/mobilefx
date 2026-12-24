package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Translate;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;
import static us.hebi.mobilefx.controls.ScrollingSkinsTest.cell;
import static us.hebi.mobilefx.controls.ScrollingSkinsTest.layOut;
import static us.hebi.mobilefx.controls.ScrollingSkinsTest.list;

/**
 * A header above the rows of a list, such as a large title, takes the scroll before them. It collapses first and
 * expands again once the rows are back at their top
 *
 * @author Florian Enner
 * @since 15 Dec 2026
 */
public class ScrollingListHeaderTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void rowsStartBelowTheHeader() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                var header = withHeader(list, root);
                assertEquals(0, skin(list).getCollapse(), platform.toString());
                assertEquals(bottom(header), top(cell(list, 0)), 0.5, platform.toString());
            }
        });
    }

    @FxTest
    public void headerCollapsesBeforeTheRows() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                withHeader(list, root);
                double before = top(cell(list, 0));
                // 10 px of slop, then 30
                drag(cell(list, 0), 300, 260, root);
                assertEquals(30, skin(list).getCollapse(), 0.5, platform.toString());
                assertEquals(before - 30, top(cell(list, 0)), 0.5, platform + " row 0 moved with the header only");
                assertEquals(0, flow(list).getScrollOffset(), 0.5, platform.toString());
            }
        });
    }

    @FxTest
    public void rowsScrollOnceTheHeaderIsGone() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                withHeader(list, root);
                drag(cell(list, 0), 300, 190, root);
                assertEquals(52, skin(list).getCollapse(), 0.5, platform.toString());
                assertEquals(48, flow(list).getScrollOffset(), 0.5, platform.toString());
            }
        });
    }

    @FxTest
    public void rowsGoBackToTheirTopBeforeTheHeaderExpands() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                withHeader(list, root);
                drag(cell(list, 1), 300, 190, root);
                drag(cell(list, 1), 300, 340, root);
                assertEquals(52, skin(list).getCollapse(), 0.5, platform.toString());
                assertEquals(18, flow(list).getScrollOffset(), 0.5, platform.toString());
                drag(cell(list, 1), 300, 340, root);
                assertEquals(40, skin(list).getCollapse(), 0.5, platform.toString());
                assertEquals(0, flow(list).getScrollOffset(), 0.5, platform.toString());
            }
        });
    }

    @FxTest
    public void dragOnTheHeaderScrolls() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                var header = withHeader(list, root);
                drag(header, 300, 260, root);
                assertEquals(30, skin(list).getCollapse(), 0.5, platform.toString());
            }
        });
    }

    @FxTest
    public void shortListCollapsesItsHeader() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(3);
                var root = layOut(platform, list);
                withHeader(list, root);
                drag(cell(list, 0), 300, 260, root);
                assertEquals(30, skin(list).getCollapse(), 0.5, platform.toString());
            }
        });
    }

    @FxTest
    public void headerFollowsAJumpToARow() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                var header = withHeader(list, root);
                list.scrollTo(20);
                root.layout();
                assertEquals(52, skin(list).getCollapse(), 0.5, platform + " row 20");
                assertEquals(top(list), top(cell(list, 20)), 1, platform.toString());

                list.scrollTo(0);
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform + " row 0");
                assertEquals(bottom(header), top(cell(list, 0)), 0.5, platform.toString());

                // also from rows that are at their top already
                drag(cell(list, 1), 300, 240, root);
                assertEquals(50, skin(list).getCollapse(), 0.5, platform.toString());
                list.scrollTo(0);
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform + " rows at their top");
            }
        });
    }

    @FxTest
    public void lastJumpBeforeALayoutCounts() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                var header = withHeader(list, root);
                list.scrollTo(20);
                list.scrollTo(0);
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform.toString());
                assertEquals(bottom(header), top(cell(list, 0)), 0.5, platform.toString());

                // a row that comes in above is kept out of view, unless the app then scrolls to it
                list.scrollTo(20);
                root.layout();
                list.getItems().add(0, "New");
                list.scrollTo(0);
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform.toString());
                assertEquals(bottom(header), top(cell(list, 0)), 0.5, platform + " the new row");
            }
        });
    }

    @FxTest
    public void headerReopensOverFewerRows() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                var root = layOut(platform, list);
                withHeader(list, root);
                drag(cell(list, 1), 300, 190, root);
                list.getItems().remove(40, 50);
                root.layout();
                assertEquals(52, skin(list).getCollapse(), 0.5, platform + " still overflows");
                list.getItems().remove(3, 40);
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform + " three rows");

                drag(cell(list, 0), 300, 260, root);
                assertEquals(30, skin(list).getCollapse(), 0.5, platform.toString());
                list.getItems().set(0, "Changed");
                list.getItems().add("Added");
                root.layout();
                assertEquals(30, skin(list).getCollapse(), 0.5, platform + " left by the finger");
                list.getItems().clear();
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform + " no rows");
            }
        });
    }

    // rows that overflow by less than the header collapse it only so far
    @FxTest
    public void headerStaysPartlyOpenOverRowsThatNearlyFit() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = list(50);
                list.setFixedCellSize(53);
                var root = layOut(platform, list);
                withHeader(list, root);
                drag(cell(list, 1), 300, 190, root);
                list.getItems().remove(7, 50);
                root.layout();
                double most = 52 + 7 * 53 - (list.getHeight() - list.snappedTopInset() - list.snappedBottomInset());
                assertTrue(most > 0 && most < 52, "room " + most);
                assertEquals(most, skin(list).getCollapse(), 0.5, platform.toString());
                assertEquals(0, flow(list).getScrollOffset(), 0.5, platform.toString());

                list.scrollTo(0);
                root.layout();
                assertEquals(0, skin(list).getCollapse(), platform.toString());
                list.scrollTo(6);
                root.layout();
                assertEquals(most, skin(list).getCollapse(), 0.5, platform + " last row");
                assertEquals(0, flow(list).getScrollOffset(), 0.5, platform.toString());
            }
        });
    }

    // the rubber band moves the header with the rows
    @FxTest
    public void headerFollowsAPullPastTheTopOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var list = list(50);
            var root = layOut(MobileOs.IOS, list);
            var header = withHeader(list, root);
            var row = cell(list, 0);
            press(row, 300, 360, root);
            double shift = header.getTransforms().stream()
                    .filter(Translate.class::isInstance)
                    .mapToDouble(transform -> ((Translate) transform).getY())
                    .sum();
            assertTrue(shift > 0, "header shifted " + shift);
            assertEquals(bottom(header), top(row), 0.5);
        });
    }

    // the finger of ScrollingSkinsTest with a layout after each step, as a pulse lays out between them. The viewport of
    // the flow grows with the collapse. VirtualFlow then places the rows anew from its position.
    private static void drag(Node target, double fromY, double toY, VBox root) {
        press(target, fromY, toY, root);
        ScrollingSkinsTest.fire(target, MouseEvent.MOUSE_RELEASED, toY);
        root.layout();
    }

    // without the release, which would bounce back
    private static void press(Node target, double fromY, double toY, VBox root) {
        ScrollingSkinsTest.fire(target, MouseEvent.MOUSE_PRESSED, fromY);
        double step = Math.signum(toY - fromY) * 10;
        for (double y = fromY + step; Math.abs(y - fromY) <= Math.abs(toY - fromY); y += step) {
            ScrollingSkinsTest.fire(target, MouseEvent.MOUSE_DRAGGED, y);
            root.layout();
        }
    }

    private static Region withHeader(ListView<?> list, VBox root) {
        var header = new Region();
        header.setPrefHeight(52);
        skin(list).setHeader(header);
        root.layout();
        return header;
    }

    private static ScrollingListViewSkin<?> skin(ListView<?> list) {
        return (ScrollingListViewSkin<?>) list.getSkin();
    }

    private static ScrollingVirtualFlow<?> flow(ListView<?> list) {
        return skin(list).getFlow();
    }

    private static double top(Node node) {
        return node.localToScene(0, 0).getY();
    }

    private static double bottom(Region node) {
        return node.localToScene(0, node.getHeight()).getY();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}
